package com.fireengineer.shuttlerun.phone

import android.content.Context
import android.os.Environment
import android.util.Log
import com.fireengineer.shuttlerun.shared.SessionPaths
import com.fireengineer.shuttlerun.shared.SettingsBundle
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 폰 측 세션/설정 저장 헬퍼 — 싱글톤.
 *
 * WHY(v2.0.9): WatchListenerService와 PhoneMainActivity 양쪽이 같은 저장 로직 공유.
 * Samsung Freecess가 background WatchListenerService를 freeze 시켜 SESSION_DATA가 폰에 저장 안 되던 문제 해결.
 * Activity가 떠 있으면 in-process listener가 직접 호출 → 저장 보장.
 */
object PhoneSessionStorage {
    private const val TAG = "PhoneSessionStorage"
    const val PREFS_SETTINGS = "phone_settings"

    // WHY(v2.2.8): 비구조적 CoroutineScope(Dispatchers.IO).launch 제거.
    // 싱글톤 수명 동안 공유되는 SupervisorScope — 하나 실패해도 다른 save 계속 진행.
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 세션 JSON을 폰 저장소에 저장 + Room DB 메타데이터 기록 */
    fun saveSessionData(context: Context, data: ByteArray) {
        // WHY(감사 #8): 비정상 크기 데이터 차단 (1MB 이상은 비정상)
        if (data.size > 1_000_000) {
            Log.w(TAG, "Session data too large: ${data.size} bytes, rejected")
            return
        }
        try {
            val json = String(data, Charsets.UTF_8)

            // 저장 경로: Documents/ShuttleRun/2026/04/2026-04-10_143000.json
            val now = Date()
            val yearMonth = SimpleDateFormat("yyyy/MM", Locale.getDefault()).format(now)
            val fileName = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.getDefault()).format(now) + ".json"

            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),
                "ShuttleRun/$yearMonth"
            )
            dir.mkdirs()

            val file = File(dir, fileName)
            file.writeText(json, Charsets.UTF_8)

            Log.d(TAG, "Session saved: ${file.absolutePath} (${data.size} bytes)")

            // 워치에 저장 확인 ACK 전송 (fire-and-forget)
            PhoneAudioController.getWatchNodeId()?.let { nodeId ->
                try {
                    Wearable.getMessageClient(context)
                        .sendMessage(nodeId, SessionPaths.SESSION_ACK, byteArrayOf())
                } catch (_: Exception) {}
            }

            // Room DB에도 메타데이터 저장 (트렌드 쿼리용)
            // WHY(v2.1.0): 실패 시 1회 재시도 — JSON은 저장됐으므로 앱 재시작 시 migrateJsonToRoom에서 복구 가능
            // WHY(v2.2.8): ApplicationContext 캡처 — Activity context 누수 방지.
            val appCtx = context.applicationContext
            ioScope.launch {
                try {
                    val repo = com.fireengineer.shuttlerun.phone.data.SessionRepository(appCtx)
                    repo.insertToRoom(json, file.absolutePath)
                } catch (e: Exception) {
                    Log.w(TAG, "Room insert failed, retrying once: ${e.message}")
                    try {
                        kotlinx.coroutines.delay(500)
                        val repo = com.fireengineer.shuttlerun.phone.data.SessionRepository(appCtx)
                        repo.insertToRoom(json, file.absolutePath)
                    } catch (e2: Exception) {
                        Log.e(TAG, "Room insert retry also failed — will recover on next app start: ${e2.message}")
                    }
                }
            }

            AudioStateHolder.lastSavedFile.value = file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save session: ${e.message}")
        }
    }

    /** 워치에서 받은 설정을 폰 SharedPreferences에 저장 */
    fun handleSettingsSync(context: Context, data: ByteArray) {
        try {
            val json = String(data, Charsets.UTF_8)
            val bundle = SettingsBundle.fromJson(json)
            val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("gender", bundle.gender)
                .putInt("age", bundle.age)
                .putInt("body_weight_kg", bundle.bodyWeightKg)
                .putInt("shuttle_distance_m", bundle.shuttleDistanceM)
                .putInt("target_score", bundle.targetScore)
                .putBoolean("quick_start", bundle.quickStartEnabled)
                .putString("audio_target", bundle.audioPlaybackTarget)
                .putBoolean("beep_vibration", bundle.beepVibrationEnabled)
                .putLong("updated_at_ms", bundle.updatedAtMs)
                .apply()
            Log.d(TAG, "Settings synced: distance=${bundle.shuttleDistanceM}m")
            AudioStateHolder.settingsSynced.value = true
        } catch (e: Exception) {
            Log.e(TAG, "Settings sync failed: ${e.message}")
        }
    }
}
