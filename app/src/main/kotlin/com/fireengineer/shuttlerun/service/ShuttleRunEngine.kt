package com.fireengineer.shuttlerun.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.fireengineer.shuttlerun.shared.DynamicStages
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.PlaybackState
import com.fireengineer.shuttlerun.shared.ScoringTable
import com.fireengineer.shuttlerun.shared.ShuttleRunStages
import com.fireengineer.shuttlerun.data.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 셔틀런 엔진 v2.
 *
 * 음원 재생 소스: 워치(ShuttleAudioManager) / 폰(PhoneMessageClient) / 끄기
 * 비프 진동: 매 왕복마다 진동 (음원과 독립 ON/OFF)
 * 빠른시작: 51초 seek
 * 페이스 기록: 매 회차 실제 시간 기록
 */
class ShuttleRunEngine(private val context: Context, val profile: UserProfile = UserProfile(context)) {

    enum class State { IDLE, COUNTDOWN, RUNNING, PAUSED, FINISHED }
    // WHY: GENERATED는 커스텀 거리(≠20m)에서 비프 간격을 동적 생성
    enum class AudioTarget { WATCH, PHONE, OFF, GENERATED }

    data class WorkoutState(
        val state: State = State.IDLE,
        val countdownSeconds: Int = 3,
        val playback: PlaybackState = PlaybackState(1, 0, 7, 0, 8.0, 9.0, 0.0, false),
        val rawScore: Int = 0,
        val finalScore: Double = 0.0,
        val elapsedSeconds: Int = 0,
        val heartRate: Int = 0,
        // WHY(audit 2026-06-03): 이전엔 저장 시 avg=max=마지막 순간 HR 하나로 박혔음.
        // 세션 동안 누적 계산한 진짜 평균/최대를 노출한다.
        val avgHeartRate: Int = 0,
        val maxHeartRate: Int = 0,
        val distanceMeters: Int = 0,
        val isPR: Boolean = false,
        val prReps: Int = 0,
        val audioTarget: AudioTarget = AudioTarget.WATCH,
        val paceRecords: List<Double> = emptyList(), // 매 회차 실제 소요시간(초)
        val paceLagMs: Long = 0,        // ms behind beep (0 = on pace)
        val limitLevel: Int = 0,        // level where 2s+ lag detected
        val totalRepsTarget: Int = 127  // WHY(v2.2.8): 거리/소스에 따른 전체 회수. 20m 공식음원=127, 동적=DynamicStages 합계
    )

    private val _workoutState = MutableStateFlow(WorkoutState())
    val workoutState: StateFlow<WorkoutState> = _workoutState.asStateFlow()

    // WHY(audit 2026-06-03): UI에 1회성 안내(토스트) 전달용. NavGraph가 collect → Toast → consume.
    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()
    fun consumeUserMessage() { _userMessage.value = null }

    val audioManager: ShuttleAudioManager = ShuttleAudioManager(context)
    val beepGenerator = BeepGenerator()
    val hapticManager = HapticManager(context)
    val phoneClient = PhoneMessageClient(context).also { it.hapticManager = hapticManager }
    val ttsManager = BeepTtsManager(context)
    var sessionCollector: SessionCollector? = null

    // WHY(v2.2.8): 구간반복/자유주행 엔진 — 폰에서 CMD_LOOP_*/CMD_FREE_* 수신 시 동작.
    // PhoneMessageClient 콜백에 연결하여 HR/진동/카운트 추적.
    val intervalEngine = IntervalEngine(hapticManager)
    val freeEngine = FreeEngine(hapticManager)

    init {
        phoneClient.onLoopStart = { aMs, bMs, repeat, levelPreset ->
            intervalEngine.start(aMs, bMs, repeat, levelPreset)
        }
        phoneClient.onLoopCycle = { intervalEngine.onRepeatCompleted() }
        phoneClient.onLoopStop = { intervalEngine.stop() }
        phoneClient.onFreeStart = { freeEngine.start() }
        phoneClient.onFreeStop = { freeEngine.stop() }
    }

    private val handler = Handler(Looper.getMainLooper())
    // WHY(v2.1.0): finish() 2회 호출 방지 — playback.isFinished와 !audioManager.isPlaying() 동시 true 시
    private var hasFinished = false
    private var lastLevel = 0
    private var lastRep = 0
    private var prReps = 0
    private var lastRepTimestamp = 0L
    private val paceList = mutableListOf<Double>()
    private var lastDebugLogSec = -1

    // WHY(audit 2026-06-03): 진짜 평균/최대 HR 누적
    private var hrSum = 0L
    private var hrCount = 0
    private var hrMax = 0

    // WHY(audit 2026-06-03): 폰 음원 시작 견고화 — 재시도/폴백/종료감지용 상태
    private var lastQuickStart = false
    private var phonePlayConfirmed = false

    private val updateRunnable = object : Runnable {
        override fun run() {
            if (_workoutState.value.state == State.RUNNING) {
                updateState()
                handler.postDelayed(this, 100)
            }
        }
    }

    fun setPersonalBest(reps: Int) { prReps = reps }

    fun start(quickStart: Boolean = false) {
        // WHY: 20m 이외 거리에서는 공식 음원 사용 불가 → 자동 비프 생성
        val isCustomDistance = profile.shuttleDistanceM != 20
        // WHY(v2.1.0): 폰 미연결 시 WATCH 폴백 — 무음 테스트 방지 (전문가 합의 Phase 1)
        val audioTarget = when {
            isCustomDistance && profile.audioPlaybackTarget != "off" -> AudioTarget.GENERATED
            profile.audioPlaybackTarget == "phone" -> {
                if (phoneClient.isPhoneConnected()) AudioTarget.PHONE
                else {
                    Log.w(TAG, "Phone audio requested but phone not connected — falling back to WATCH")
                    AudioTarget.WATCH
                }
            }
            profile.audioPlaybackTarget == "off" -> AudioTarget.OFF
            else -> AudioTarget.WATCH
        }

        hapticManager.enabled = profile.beepVibrationEnabled
        lastLevel = 1
        lastRep = 0
        lastRepTimestamp = 0L
        paceList.clear()
        // WHY(audit 2026-06-03): 세션 시작 시 HR 누적 + 폰 상태 초기화
        hrSum = 0L; hrCount = 0; hrMax = 0
        lastQuickStart = quickStart
        phonePlayConfirmed = false

        // WHY(audit 2026-06-03): 폰 음원이면 카운트다운(3초) 동안 폰 앱을 미리 깨워둔다.
        // 삼성 Freecess가 백그라운드 WatchListenerService를 freeze해도, 폰 Activity가
        // foreground면 in-process 리스너가 시작 명령을 확실히 받는다.
        if (audioTarget == AudioTarget.PHONE) launchPhoneApp()

        // WHY(v2.2.8): 거리/소스별 전체 회수 계산. 20m 공식음원=127, 동적 생성=DynamicStages 마지막 cumulativeReps.
        val totalRepsTarget = if (profile.shuttleDistanceM == 20 &&
            (audioTarget == AudioTarget.WATCH || audioTarget == AudioTarget.PHONE)) {
            ShuttleRunStages.totalReps
        } else {
            DynamicStages.generate(profile.shuttleDistanceM).lastOrNull()?.cumulativeReps ?: 127
        }

        _workoutState.value = WorkoutState(
            state = State.COUNTDOWN,
            countdownSeconds = 3,
            prReps = prReps,
            audioTarget = audioTarget,
            totalRepsTarget = totalRepsTarget
        )

        countdownTick(3, quickStart, audioTarget)
    }

    private fun countdownTick(remaining: Int, quickStart: Boolean, audioTarget: AudioTarget) {
        if (remaining <= 0) {
            _workoutState.value = _workoutState.value.copy(state = State.RUNNING)
            startAudio(quickStart, audioTarget)
            lastRepTimestamp = System.currentTimeMillis()
            handler.post(updateRunnable)
            return
        }
        _workoutState.value = _workoutState.value.copy(countdownSeconds = remaining)
        hapticManager.countdownTick()
        handler.postDelayed({ countdownTick(remaining - 1, quickStart, audioTarget) }, 1000)
    }

    private fun startAudio(quickStart: Boolean, target: AudioTarget) {
        when (target) {
            AudioTarget.WATCH -> {
                audioManager.prepare()
                if (quickStart) {
                    audioManager.seekTo(MessagePaths.QUICK_START_POSITION_MS)
                    audioManager.play()
                } else {
                    audioManager.play()
                }
            }
            AudioTarget.PHONE -> {
                // WHY(audit 2026-06-03): 1회 전송으로 끝내지 않고, 폰이 "재생 중"을 알릴 때까지
                // 재시도. 끝까지 무응답이면 워치 음원으로 자동 폴백(무음 워크아웃 방지).
                sendPhoneStart(quickStart)
                schedulePhoneStartRetry(quickStart, attempt = 1)
            }
            AudioTarget.GENERATED -> {
                // 커스텀 거리용 비프 생성 + 회차/레벨 안내 (TTS or 진동)
                ttsManager.mode = BeepTtsManager.modeFromString(profile.beepGuideMode)
                beepGenerator.ttsManager = ttsManager
                val startLevel = if (quickStart) 5 else 1
                beepGenerator.start(profile.shuttleDistanceM, startLevel)
            }
            AudioTarget.OFF -> {
                // 음원 없이 타이머만 — 시간 기반으로 단계 추적
                // 진동만으로 페이스 안내
            }
        }
    }

    private fun sendPhoneStart(quickStart: Boolean) {
        if (quickStart) phoneClient.sendStartQuick() else phoneClient.sendStart()
    }

    /** 폰이 재생 중인지 — SYNC_STATE=PLAYING 이거나 위치가 움직였으면 true */
    private fun isPhonePlaying(): Boolean =
        phoneClient.phoneState.value == "PLAYING" || phoneClient.phonePositionMs.value > 0

    /**
     * WHY(audit 2026-06-03): 폰 앱이 foreground로 올라오는 데 시간이 걸리므로 시작 명령을
     * 1초 간격으로 재전송. 폰이 재생을 확인하면 중단. 최대 재시도 후에도 무응답이면 폴백.
     */
    private fun schedulePhoneStartRetry(quickStart: Boolean, attempt: Int) {
        handler.postDelayed({
            val st = _workoutState.value
            if (st.state != State.RUNNING || st.audioTarget != AudioTarget.PHONE) return@postDelayed
            if (isPhonePlaying()) { phonePlayConfirmed = true; return@postDelayed }
            if (attempt <= PHONE_START_RETRIES) {
                Log.w(TAG, "Phone audio no ack — retry $attempt/$PHONE_START_RETRIES")
                sendPhoneStart(quickStart)
                schedulePhoneStartRetry(quickStart, attempt + 1)
            } else {
                fallbackToWatch(quickStart)
            }
        }, PHONE_START_RETRY_MS)
    }

    /** 폰 무응답 → 워치 자체 음원으로 전환 + 사용자 안내 */
    private fun fallbackToWatch(quickStart: Boolean) {
        if (_workoutState.value.audioTarget != AudioTarget.PHONE) return
        Log.w(TAG, "Phone audio unresponsive — falling back to WATCH")
        // 뒤늦게 폰이 재생을 시작해 이중 음원이 되는 것 방지
        try { phoneClient.sendStop() } catch (_: Exception) {}
        _userMessage.value = "폰 무응답 — 워치로 재생합니다"
        _workoutState.value = _workoutState.value.copy(audioTarget = AudioTarget.WATCH)
        audioManager.prepare()
        if (quickStart) audioManager.seekTo(MessagePaths.QUICK_START_POSITION_MS)
        audioManager.play()
    }

    /**
     * WHY(audit 2026-06-03): RemoteActivityHelper로 폰의 PhoneMainActivity를 deep link로 띄움.
     * 실패해도 best-effort — 안 떠도 재시도/폴백이 워크아웃을 보장한다.
     */
    private fun launchPhoneApp() {
        try {
            val intent = Intent(Intent.ACTION_VIEW)
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .setData(Uri.parse("shuttlerun://open"))
            RemoteActivityHelper(context).startRemoteActivity(intent)
            Log.d(TAG, "Requested phone app launch (RemoteActivityHelper)")
        } catch (e: Exception) {
            Log.w(TAG, "launchPhoneApp failed: ${e.message}")
        }
    }

    /** 현재 재생 위치(초) — 소스에 따라 다르게 취득 */
    private fun getCurrentPositionSec(): Double {
        return when (_workoutState.value.audioTarget) {
            AudioTarget.WATCH -> audioManager.getCurrentPositionSec()
            AudioTarget.PHONE -> phoneClient.phonePositionMs.value / 1000.0
            AudioTarget.GENERATED -> beepGenerator.getElapsedSeconds()
            AudioTarget.OFF -> {
                // 음원 없을 때: 엔진 시작부터 경과 시간
                val elapsed = (System.currentTimeMillis() - lastRepTimestamp) / 1000.0
                _workoutState.value.elapsedSeconds + elapsed
            }
        }
    }

    private fun updateState() {
        val elapsedSec = getCurrentPositionSec()
        // WHY: 공식 음원(20m) + WATCH/PHONE은 음원 절대시간으로 동기화, 그 외는 DynamicStages
        val playback = when {
            // Official audio (watch or phone) with 20m = use audio-synced beep times
            profile.shuttleDistanceM == 20 &&
            (_workoutState.value.audioTarget == AudioTarget.WATCH || _workoutState.value.audioTarget == AudioTarget.PHONE) -> {
                ShuttleRunStages.getStateAtAudioTime(elapsedSec)
            }
            // Everything else = calculated timing
            else -> DynamicStages.getStateAtTime(elapsedSec, profile.shuttleDistanceM)
        }
        // WHY(v2.0.9): 회차/레벨 표시 갱신 안 되는 진단용 — 매 5초마다 한 번씩만 로그
        if (elapsedSec.toInt() % 5 == 0 && elapsedSec.toInt() != lastDebugLogSec) {
            lastDebugLogSec = elapsedSec.toInt()
            Log.d(TAG, "tick: elapsed=${"%.1f".format(elapsedSec)}s, " +
                "audioTarget=${_workoutState.value.audioTarget}, " +
                "L${playback.level} R${playback.repInStage}/${playback.totalRepsInStage}, " +
                "totalReps=${playback.totalReps}, isFinished=${playback.isFinished}, " +
                "phonePosMs=${phoneClient.phonePositionMs.value}")
        }

        // WHY(audit 2026-06-03): 폰 재생 확인 플래그 갱신 (자연 종료 감지용)
        if (_workoutState.value.audioTarget == AudioTarget.PHONE && isPhonePlaying()) {
            phonePlayConfirmed = true
        }

        val rawScore = ScoringTable.getRawScore(playback.totalReps, profile.gender)
        val finalScore = ScoringTable.getFinalScore(playback.totalReps, profile.gender, profile.age)

        // 단계 전환 감지
        if (playback.level != lastLevel) {
            hapticManager.newStage()
            lastLevel = playback.level
        }

        // 회차 전환 감지 → 비프 진동 + 페이스 기록 + SessionCollector 알림
        // WHY: 프리앰블(rep=0) 중에는 회차 전환 트리거하지 않음
        if (playback.repInStage > 0 && playback.repInStage != lastRep) {
            if (profile.beepVibrationEnabled) {
                hapticManager.turnaroundConfirm()
            }
            val now = System.currentTimeMillis()
            if (lastRepTimestamp > 0) {
                val repDuration = (now - lastRepTimestamp) / 1000.0
                paceList.add(repDuration)
            }
            lastRepTimestamp = now
            lastRep = playback.repInStage

            // SessionCollector에 회차 전환 알림 (턴 데이터 수집)
            sessionCollector?.onRepChange(playback.totalReps, playback.level)
        }

        // PR 접근
        val isPR = prReps > 0 && playback.totalReps >= prReps - 3 && playback.totalReps < prReps
        if (isPR && playback.totalReps == prReps - 1) {
            hapticManager.approachingPR()
        }

        val distance = playback.totalReps * profile.shuttleDistanceM

        // WHY(v2.1.0): paceLagMs 계산 — 마지막 회차 실제 시간 vs 기대 시간
        val currentLag = if (paceList.isNotEmpty()) {
            ((paceList.last() - playback.secondsPerRep) * 1000).toLong().coerceAtLeast(0)
        } else 0L
        // 2초 이상 뒤처진 최초 레벨 기록
        val currentLimitLevel = if (currentLag >= 2000 && _workoutState.value.limitLevel == 0) {
            playback.level
        } else {
            _workoutState.value.limitLevel
        }

        _workoutState.value = _workoutState.value.copy(
            playback = playback,
            rawScore = rawScore,
            finalScore = finalScore,
            elapsedSeconds = elapsedSec.toInt(),
            distanceMeters = distance,
            isPR = playback.totalReps > prReps && prReps > 0,
            prReps = prReps,
            paceRecords = paceList.toList(),
            paceLagMs = currentLag,
            limitLevel = currentLimitLevel
        )

        // 완료 감지 — hasFinished 가드로 2회 호출 방지
        if (!hasFinished && playback.isFinished) {
            finish()
        } else if (!hasFinished && _workoutState.value.audioTarget == AudioTarget.WATCH && !audioManager.isPlaying()) {
            finish()
        } else if (!hasFinished && _workoutState.value.audioTarget == AudioTarget.PHONE &&
            phonePlayConfirmed && phoneClient.phoneState.value == "STOPPED") {
            // WHY(audit 2026-06-03): 폰 음원이 자연 종료(STOPPED)되면 워치도 종료.
            // 이전엔 위치 sync가 끝부분에 끊기면 워치가 RUNNING에 남을 수 있었음.
            finish()
        }
    }

    fun updateHeartRate(hr: Int) {
        // WHY(audit 2026-06-03): 0(센서 미측정) 제외하고 평균/최대 누적
        if (hr > 0) {
            hrSum += hr
            hrCount++
            if (hr > hrMax) hrMax = hr
        }
        val avg = if (hrCount > 0) (hrSum / hrCount).toInt() else 0
        _workoutState.value = _workoutState.value.copy(
            heartRate = hr,
            avgHeartRate = avg,
            maxHeartRate = hrMax
        )
    }

    fun pause() {
        when (_workoutState.value.audioTarget) {
            AudioTarget.WATCH -> audioManager.pause()
            AudioTarget.PHONE -> phoneClient.sendPause()
            AudioTarget.GENERATED -> beepGenerator.pause()
            AudioTarget.OFF -> {}
        }
        handler.removeCallbacks(updateRunnable)
        _workoutState.value = _workoutState.value.copy(state = State.PAUSED)
    }

    fun resume() {
        when (_workoutState.value.audioTarget) {
            AudioTarget.WATCH -> audioManager.resume()
            AudioTarget.PHONE -> phoneClient.sendResume()
            AudioTarget.GENERATED -> beepGenerator.resume()
            AudioTarget.OFF -> {}
        }
        _workoutState.value = _workoutState.value.copy(state = State.RUNNING)
        handler.post(updateRunnable)
    }

    fun stop() {
        when (_workoutState.value.audioTarget) {
            AudioTarget.WATCH -> audioManager.stop()
            AudioTarget.PHONE -> phoneClient.sendStop()
            AudioTarget.GENERATED -> beepGenerator.stop()
            AudioTarget.OFF -> {}
        }
        handler.removeCallbacks(updateRunnable)
        finish()
    }

    private fun finish() {
        hasFinished = true
        handler.removeCallbacks(updateRunnable)
        hapticManager.testComplete()
        _workoutState.value = _workoutState.value.copy(state = State.FINISHED)
    }

    fun reset() {
        handler.removeCallbacks(updateRunnable)
        audioManager.stop()
        beepGenerator.stop()
        hapticManager.cancel()
        hasFinished = false
        lastLevel = 0
        lastRep = 0
        paceList.clear()
        hrSum = 0L; hrCount = 0; hrMax = 0
        phonePlayConfirmed = false
        phoneClient.resetSessionAck()
        _workoutState.value = WorkoutState()
    }

    fun release() {
        handler.removeCallbacks(updateRunnable)
        audioManager.release()
        beepGenerator.stop()
        ttsManager.release()
        hapticManager.cancel()
        phoneClient.unregister()
    }

    companion object {
        private const val TAG = "ShuttleRunEngine"
        // WHY(audit 2026-06-03): 폰 시작 명령 재시도 간격/횟수 (총 ~3~4초 후 워치 폴백)
        private const val PHONE_START_RETRY_MS = 1000L
        private const val PHONE_START_RETRIES = 3
    }
}
