package com.fireengineer.shuttlerun.service

import android.content.Context
import android.util.Log
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.SessionPaths
import com.fireengineer.shuttlerun.shared.SettingsBundle
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.nio.ByteBuffer

/**
 * 워치 → 폰 통신 클라이언트.
 * 폰에 음원 재생 명령 전송 + 폰에서 오는 재생 위치 수신.
 *
 * v2.0.4 변경:
 *  - sendMessage(private)에도 success/failure 콜백 + null guard
 *  - send 실패 시 phoneNodeId 자동 무효화 + 백그라운드 재탐색
 */
class PhoneMessageClient(private val context: Context) : MessageClient.OnMessageReceivedListener {

    private val _phonePositionMs = MutableStateFlow(0)
    val phonePositionMs = _phonePositionMs.asStateFlow()

    private val _phoneConnected = MutableStateFlow(false)
    val phoneConnected = _phoneConnected.asStateFlow()

    private val _phoneState = MutableStateFlow("STOPPED")
    val phoneState = _phoneState.asStateFlow()

    /** v2.0.5: 폰에서 동기화 받은 설정 카운터 — UI가 collect하면 새로고침 가능 */
    private val _settingsSyncedAt = MutableStateFlow(0L)
    val settingsSyncedAt = _settingsSyncedAt.asStateFlow()

    /** 폰이 세션 JSON 저장 완료 후 보내는 ACK 수신 시각 */
    private val _sessionSavedAt = MutableStateFlow(0L)
    val sessionSavedAt = _sessionSavedAt.asStateFlow()

    fun resetSessionAck() { _sessionSavedAt.value = 0L }

    // WHY(v2.2.8): 콜백 hook — IntervalEngine/FreeEngine 실제 연결은 MainActivity/NavGraph에서 setter로 주입.
    // 기존 TODO-only 핸들러 → 실행 가능한 이벤트 디스패치로 교체. 엔진 미주입 시에도 안전하게 no-op.
    /** CMD_LOOP_START 수신. 폰이 구간반복 시작을 알릴 때 호출. (aMs, bMs, repeat, levelPreset) */
    var onLoopStart: ((aMs: Int, bMs: Int, repeat: Int, levelPreset: Int?) -> Unit)? = null
    /** CMD_LOOP_CYCLE 수신. 폰이 한 사이클 완료를 알릴 때. */
    var onLoopCycle: (() -> Unit)? = null
    /** CMD_LOOP_STOP 수신. 폰이 구간반복 종료를 알릴 때. */
    var onLoopStop: (() -> Unit)? = null
    /** CMD_FREE_START 수신. 자유 달리기 시작. */
    var onFreeStart: (() -> Unit)? = null
    /** CMD_FREE_STOP 수신. 자유 달리기 종료. */
    var onFreeStop: (() -> Unit)? = null

    // WHY(v2.2.8): 수신 즉시 손목 진동으로 사용자 피드백. 엔진 미주입 상태에서도 "받았음"이 전달됨.
    var hapticManager: HapticManager? = null

    @Volatile
    private var phoneNodeId: String? = null

    // WHY(v2.0.4): send 실패 → 자동 재탐색용 백그라운드 스코프
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** 폰 노드 탐색 */
    suspend fun findPhone(): Boolean {
        return try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            // WHY(audit 2026-06-03): 직접 연결(nearby)된 노드 우선 — 멀티 노드/클라우드 릴레이 환경 견고화
            phoneNodeId = nodes.firstOrNull { it.isNearby }?.id ?: nodes.firstOrNull()?.id
            _phoneConnected.value = phoneNodeId != null
            Log.d("PhoneMsg", "findPhone: nodes=${nodes.size}, phoneNodeId=$phoneNodeId, connected=${_phoneConnected.value}")
            phoneNodeId != null
        } catch (e: Exception) {
            Log.w("PhoneMsg", "Phone not found: ${e.message}")
            _phoneConnected.value = false
            false
        }
    }

    /** 메시지 수신 등록 */
    fun register() {
        Wearable.getMessageClient(context).addListener(this)
    }

    fun unregister() {
        Wearable.getMessageClient(context).removeListener(this)
    }

    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            MessagePaths.SYNC_POSITION -> {
                val ms = ByteBuffer.wrap(event.data).int
                _phonePositionMs.value = ms
            }
            MessagePaths.SYNC_STATE -> {
                _phoneState.value = String(event.data)
            }
            MessagePaths.SETTINGS_SYNC -> {
                // WHY(v2.0.5): 폰 → 워치 설정 동기화 이전엔 핸들러 자체가 없어서 silent drop이었음
                try {
                    val json = String(event.data, Charsets.UTF_8)
                    val bundle = SettingsBundle.fromJson(json)
                    com.fireengineer.shuttlerun.data.UserProfile(context).applyBundle(bundle)
                    _settingsSyncedAt.value = System.currentTimeMillis()
                    Log.d("PhoneMsg", "SETTINGS_SYNC received & applied: gender=${bundle.gender}, age=${bundle.age}, bw=${bundle.bodyWeightKg}, dist=${bundle.shuttleDistanceM}")
                } catch (e: Exception) {
                    Log.e("PhoneMsg", "SETTINGS_SYNC parse failed: ${e.message}", e)
                }
            }
            // ── v2.2.0 구간반복 / 자유주행 세션 제어 (v2.2.8 완성) ──
            MessagePaths.CMD_LOOP_START -> {
                try {
                    val json = String(event.data, Charsets.UTF_8)
                    val obj = JSONObject(json)
                    val aMs = obj.optInt("a_ms", 0)
                    val bMs = obj.optInt("b_ms", 0)
                    val repeat = obj.optInt("repeat", 0)
                    val levelPreset = if (obj.has("level_preset") && !obj.isNull("level_preset")) {
                        obj.optInt("level_preset")
                    } else null
                    Log.d("PhoneMsg", "CMD_LOOP_START a=$aMs b=$bMs repeat=$repeat level=$levelPreset")
                    hapticManager?.roundStart()
                    onLoopStart?.invoke(aMs, bMs, repeat, levelPreset)
                } catch (e: Exception) {
                    Log.e("PhoneMsg", "CMD_LOOP_START parse failed: ${e.message}", e)
                }
            }
            MessagePaths.CMD_LOOP_CYCLE -> {
                Log.d("PhoneMsg", "CMD_LOOP_CYCLE received")
                hapticManager?.turnaroundConfirm()
                onLoopCycle?.invoke()
            }
            MessagePaths.CMD_LOOP_STOP -> {
                Log.d("PhoneMsg", "CMD_LOOP_STOP received")
                hapticManager?.testComplete()
                onLoopStop?.invoke()
            }
            MessagePaths.CMD_FREE_START -> {
                Log.d("PhoneMsg", "CMD_FREE_START received")
                hapticManager?.roundStart()
                onFreeStart?.invoke()
            }
            MessagePaths.CMD_FREE_STOP -> {
                Log.d("PhoneMsg", "CMD_FREE_STOP received")
                hapticManager?.testComplete()
                onFreeStop?.invoke()
            }
            SessionPaths.SESSION_ACK -> {
                _sessionSavedAt.value = System.currentTimeMillis()
                Log.d("PhoneMsg", "Session ACK received — saved on phone")
            }
        }
    }

    /**
     * 폰에 메시지 전송 — 모든 send의 단일 진입점.
     * 실패 시 phoneNodeId 무효화 + 백그라운드 재탐색.
     */
    private fun sendInternal(path: String, data: ByteArray) {
        val nodeId = phoneNodeId
        if (nodeId == null) {
            Log.w("PhoneMsg", "send($path) skipped: phoneNodeId is null — triggering re-discovery")
            scope.launch { findPhone() }
            return
        }
        Wearable.getMessageClient(context)
            .sendMessage(nodeId, path, data)
            .addOnSuccessListener {
                Log.d("PhoneMsg", "send($path) → node=$nodeId OK (id=$it, ${data.size}B)")
            }
            .addOnFailureListener { e ->
                Log.e("PhoneMsg", "send($path) → node=$nodeId FAILED: ${e.message}", e)
                // WHY(v2.0.4): API_NOT_AVAILABLE / TARGET_NODE_NOT_CONNECTED 등 → 노드 stale 가능성. 무효화 + 재탐색
                phoneNodeId = null
                _phoneConnected.value = false
                scope.launch { findPhone() }
            }
    }

    fun sendSettings(bundle: SettingsBundle) {
        val data = bundle.toJson().toByteArray(Charsets.UTF_8)
        sendInternal(MessagePaths.SETTINGS_SYNC, data)
    }

    /** 폰 연결 여부 — 오디오 라우팅 폴백 판단용 */
    fun isPhoneConnected(): Boolean = phoneNodeId != null

    fun sendStart() = sendInternal(MessagePaths.CMD_START, byteArrayOf())
    fun sendStartQuick() = sendInternal(MessagePaths.CMD_START_QUICK, byteArrayOf())
    fun sendPause() = sendInternal(MessagePaths.CMD_PAUSE, byteArrayOf())
    fun sendResume() = sendInternal(MessagePaths.CMD_RESUME, byteArrayOf())
    fun sendStop() = sendInternal(MessagePaths.CMD_STOP, byteArrayOf())
}
