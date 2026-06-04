package com.fireengineer.shuttlerun.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.fireengineer.shuttlerun.analysis.RecoveryMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Training engine for 4 shuttle run training modes.
 *
 * Modes:
 * - REPEAT_ROUNDS: Full test -> HR recovery -> restart at (max level - 2)
 * - YOYO_IR1: 2x20m shuttle + 10s walk rest between each
 * - EXTENDED_40M: Beep every 20m, but turn only at 40m (half the turns)
 * - SHUTTLE_LADDER: 5m->10m->15m->20m progressive distance
 */
class TrainingEngine(
    private val hapticManager: HapticManager,
    val recoveryMonitor: RecoveryMonitor = RecoveryMonitor(),
    ttsManager: BeepTtsManager? = null
) {
    // WHY: BeepGenerator 인스턴스 분리 — ShuttleRunEngine과 콜백 충돌 방지
    private val beepGenerator = BeepGenerator().apply {
        this.ttsManager = ttsManager
    }

    enum class TrainingMode {
        REPEAT_ROUNDS,
        YOYO_IR1,
        EXTENDED_40M,
        SHUTTLE_LADDER,
        INTERVAL_LOOP  // v2.2.2: A-B 구간반복 (폰에서 설정 후 실행)
    }

    enum class Phase {
        IDLE,
        COUNTDOWN,
        RUNNING,
        REST,         // Yo-Yo 10s rest or recovery between rounds
        RECOVERING,   // HR recovery (repeat rounds)
        PAUSED,
        FINISHED
    }

    data class TrainingState(
        val mode: TrainingMode = TrainingMode.REPEAT_ROUNDS,
        val phase: Phase = Phase.IDLE,
        val currentRound: Int = 0,
        val maxRounds: Int = 3,
        val currentLevel: Int = 1,
        val currentRep: Int = 0,
        val totalReps: Int = 0,
        val heartRate: Int = 0,
        val paceLagMs: Long = 0,           // ms behind beep
        val limitLevel: Int = 0,           // level where user fell 2s+ behind
        val restCountdownS: Int = 0,       // Yo-Yo rest countdown
        val recoveryTargetHr: Int = 120,
        val elapsedSeconds: Int = 0,
        val isBeepPoint: Boolean = false,  // 40m mode: 20m stop point
        val isTurnPoint: Boolean = false,  // 40m mode: 40m turn point
        val roundResults: List<RecoveryMonitor.RoundResult> = emptyList()
    )

    private val _state = MutableStateFlow(TrainingState())
    val trainingState: StateFlow<TrainingState> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var distanceM = 20
    private var beepCount = 0  // for 40m mode: track 20m beeps
    private var lastBeepTimeMs = 0L
    private var lastTurnTimeMs = 0L
    // WHY(audit 2026-06-03): HR 미수신 시 회복 단계 데드락 방지용 타임아웃 핸들
    private var recoveryTimeoutRunnable: Runnable? = null

    // === Lifecycle ===

    fun start(mode: TrainingMode, distanceM: Int, maxRounds: Int = 3) {
        this.distanceM = distanceM
        recoveryMonitor.reset()

        _state.value = TrainingState(
            mode = mode,
            phase = Phase.COUNTDOWN,
            maxRounds = maxRounds,
            recoveryTargetHr = recoveryMonitor.targetHr
        )

        when (mode) {
            TrainingMode.REPEAT_ROUNDS -> startRepeatRound(1)
            TrainingMode.YOYO_IR1 -> startYoYo()
            TrainingMode.EXTENDED_40M -> start40mMode()
            TrainingMode.SHUTTLE_LADDER -> startLadder()
            TrainingMode.INTERVAL_LOOP -> startIntervalLoop()
        }
    }

    fun pause() {
        beepGenerator.pause()
        _state.value = _state.value.copy(phase = Phase.PAUSED)
    }

    fun resume() {
        beepGenerator.resume()
        _state.value = _state.value.copy(phase = Phase.RUNNING)
    }

    fun stop() {
        beepGenerator.stop()
        handler.removeCallbacksAndMessages(null)
        _state.value = _state.value.copy(
            phase = Phase.FINISHED,
            roundResults = recoveryMonitor.getRoundResults()
        )
    }

    fun reset() {
        beepGenerator.stop()
        handler.removeCallbacksAndMessages(null)
        recoveryMonitor.reset()
        _state.value = TrainingState()
    }

    fun updateHeartRate(hr: Int) {
        _state.value = _state.value.copy(heartRate = hr)

        if (_state.value.phase == Phase.RECOVERING) {
            recoveryMonitor.addHrSample(hr)
        }
    }

    // === Pace Lag Detection ===

    /** Called when StepDetector detects a turn */
    fun onTurnDetected() {
        lastTurnTimeMs = System.currentTimeMillis()

        if (lastBeepTimeMs > 0) {
            val lagMs = lastTurnTimeMs - lastBeepTimeMs
            _state.value = _state.value.copy(paceLagMs = lagMs)

            when {
                lagMs > 2000 -> {
                    // 2s+ behind = limit reached
                    hapticManager.limitReached()
                    _state.value = _state.value.copy(limitLevel = _state.value.currentLevel)
                    Log.d(TAG, "Limit reached at level ${_state.value.currentLevel}, lag=${lagMs}ms")
                }
                lagMs > 500 -> {
                    // 0.5-2s behind = pace warning
                    hapticManager.paceLag()
                }
            }
        }
    }

    // === Mode: Repeat Rounds ===

    private fun startRepeatRound(roundNumber: Int) {
        val startLevel = if (roundNumber == 1) 1 else recoveryMonitor.getRestartLevel()

        _state.value = _state.value.copy(
            phase = Phase.RUNNING,
            currentRound = roundNumber,
            currentLevel = startLevel,
            currentRep = 0,
            paceLagMs = 0,
            limitLevel = 0
        )

        beepGenerator.onBeep = { level, rep, totalReps ->
            lastBeepTimeMs = System.currentTimeMillis()
            _state.value = _state.value.copy(
                currentLevel = level,
                currentRep = rep,
                totalReps = totalReps
            )
            hapticManager.turnaroundConfirm()
        }

        beepGenerator.onLevelChange = { newLevel ->
            hapticManager.newStage()
            _state.value = _state.value.copy(currentLevel = newLevel)
        }

        beepGenerator.onFinished = {
            onRoundComplete()
        }

        hapticManager.roundStart()
        beepGenerator.start(distanceM, startLevel)
    }

    /** Called when user falls 2s+ behind OR beep sequence ends */
    fun endCurrentRound() {
        beepGenerator.stop()
        onRoundComplete()
    }

    private fun onRoundComplete() {
        val state = _state.value
        val hr = state.heartRate

        if (state.currentRound >= state.maxRounds) {
            // All rounds done
            _state.value = state.copy(
                phase = Phase.FINISHED,
                roundResults = recoveryMonitor.getRoundResults()
            )
            hapticManager.testComplete()
            return
        }

        // Start HR recovery
        recoveryMonitor.startRecovery(
            currentHr = hr,
            roundNumber = state.currentRound,
            maxLevel = if (state.limitLevel > 0) state.limitLevel else state.currentLevel,
            maxRep = state.currentRep
        )

        recoveryMonitor.onRecoveryReady = {
            // WHY(audit 2026-06-03): 실제 HR 회복 감지 시 타임아웃 폴백 취소(이중 시작 방지)
            recoveryTimeoutRunnable?.let { handler.removeCallbacks(it) }
            recoveryTimeoutRunnable = null
            hapticManager.recoveryReady()
            // Auto-start next round after 10s delay
            handler.postDelayed({
                hapticManager.roundStart()
                startRepeatRound(state.currentRound + 1)
            }, 10_000)
        }

        recoveryMonitor.onFatigueWarning = { recoveryTimeS, firstTimeS ->
            hapticManager.injuryWarning()
            Log.d(TAG, "Fatigue warning: ${recoveryTimeS}s vs first ${firstTimeS}s")
        }

        _state.value = state.copy(phase = Phase.RECOVERING)

        // WHY(audit 2026-06-03): HR이 연동/수신되지 않으면 recoveryMonitor가 영원히 RECOVERING에
        // 멈춰 다음 라운드가 시작되지 않는 데드락이 있었음. 최대 휴식시간 경과 시 HR 없이도 진행.
        recoveryTimeoutRunnable?.let { handler.removeCallbacks(it) }
        recoveryTimeoutRunnable = Runnable {
            if (_state.value.phase == Phase.RECOVERING) {
                Log.d(TAG, "Recovery timeout — proceeding without HR")
                hapticManager.recoveryReady()
                startRepeatRound(state.currentRound + 1)
            }
        }.also { handler.postDelayed(it, MAX_RECOVERY_MS) }
    }

    // === Mode: Yo-Yo IR1 ===

    private fun startYoYo() {
        _state.value = _state.value.copy(phase = Phase.RUNNING, currentRound = 1)
        beepCount = 0

        beepGenerator.onBeep = { level, rep, totalReps ->
            lastBeepTimeMs = System.currentTimeMillis()
            beepCount++

            _state.value = _state.value.copy(
                currentLevel = level,
                currentRep = rep,
                totalReps = totalReps
            )

            // Every 2 beeps (1 full 2x20m shuttle) -> 10s rest
            if (beepCount % 2 == 0) {
                beepGenerator.pause()
                startYoYoRest()
            } else {
                hapticManager.turnaroundConfirm()
            }
        }

        beepGenerator.onLevelChange = { newLevel ->
            hapticManager.newStage()
        }

        beepGenerator.onFinished = {
            _state.value = _state.value.copy(phase = Phase.FINISHED)
            hapticManager.testComplete()
        }

        beepGenerator.start(distanceM, 1)
    }

    private fun startYoYoRest() {
        hapticManager.restStart()
        _state.value = _state.value.copy(phase = Phase.REST, restCountdownS = YOYO_REST_S)

        var remaining = YOYO_REST_S
        val restRunnable = object : Runnable {
            override fun run() {
                remaining--
                _state.value = _state.value.copy(restCountdownS = remaining)

                if (remaining <= 0) {
                    hapticManager.roundStart()
                    _state.value = _state.value.copy(phase = Phase.RUNNING)
                    beepGenerator.resume()
                } else {
                    handler.postDelayed(this, 1000)
                }
            }
        }
        handler.postDelayed(restRunnable, 1000)
    }

    // === Mode: 40m Turn ===

    private fun start40mMode() {
        _state.value = _state.value.copy(phase = Phase.RUNNING)
        beepCount = 0

        beepGenerator.onBeep = { level, rep, totalReps ->
            lastBeepTimeMs = System.currentTimeMillis()
            beepCount++

            _state.value = _state.value.copy(
                currentLevel = level,
                currentRep = rep,
                totalReps = totalReps
            )

            if (beepCount % 2 == 0) {
                // 40m point -> TURN
                hapticManager.turnaroundConfirm()
                _state.value = _state.value.copy(isTurnPoint = true, isBeepPoint = false)
            } else {
                // 20m point -> STOP (no turn, same direction)
                hapticManager.stopPoint()
                _state.value = _state.value.copy(isBeepPoint = true, isTurnPoint = false)
            }
        }

        beepGenerator.onLevelChange = { hapticManager.newStage() }
        beepGenerator.onFinished = {
            _state.value = _state.value.copy(phase = Phase.FINISHED)
            hapticManager.testComplete()
        }

        beepGenerator.start(distanceM, 1)
    }

    // === Mode: Shuttle Ladder ===

    private fun startLadder() {
        _state.value = _state.value.copy(phase = Phase.RUNNING, currentRound = 1)
        startLadderDistance(LADDER_DISTANCES[0], 0)
    }

    private fun startLadderDistance(distance: Int, index: Int) {
        if (index >= LADDER_DISTANCES.size) {
            _state.value = _state.value.copy(phase = Phase.FINISHED)
            hapticManager.testComplete()
            return
        }

        _state.value = _state.value.copy(currentRound = index + 1)
        var repsInDistance = 0

        beepGenerator.onBeep = { _, _, totalReps ->
            lastBeepTimeMs = System.currentTimeMillis()
            repsInDistance++
            _state.value = _state.value.copy(totalReps = totalReps, currentRep = repsInDistance)
            hapticManager.turnaroundConfirm()

            if (repsInDistance >= LADDER_REPS_PER_DISTANCE) {
                beepGenerator.stop()
                // 10s rest then next distance
                if (index + 1 < LADDER_DISTANCES.size) {
                    hapticManager.restStart()
                    _state.value = _state.value.copy(phase = Phase.REST, restCountdownS = 10)
                    handler.postDelayed({
                        hapticManager.roundStart()
                        _state.value = _state.value.copy(phase = Phase.RUNNING)
                        startLadderDistance(LADDER_DISTANCES[index + 1], index + 1)
                    }, 10_000)
                } else {
                    _state.value = _state.value.copy(phase = Phase.FINISHED)
                    hapticManager.testComplete()
                }
            }
        }

        beepGenerator.onLevelChange = { hapticManager.newStage() }
        beepGenerator.start(distance, 1)
    }

    // === Mode: Interval Loop (A-B 구간반복, 폰 주도) ===

    private fun startIntervalLoop() {
        // WHY(v2.2.2): A-B 구간반복은 폰이 음원·반복 관리 주도.
        // 워치는 HR/센서 수집 + 진동 반응만 담당.
        // TODO(v2.2.3): 실제 로직은 IntervalEngine으로 위임 예정, 현재는 상태 전환만.
        _state.value = _state.value.copy(
            phase = Phase.RUNNING,
            currentRound = 1,
            currentLevel = 0,
            currentRep = 0
        )
        hapticManager.roundStart()
        // 폰에서 CMD_LOOP_CYCLE 수신 시마다 진동은 PhoneMessageClient가 처리.
    }

    companion object {
        private const val TAG = "TrainingEngine"
        private const val YOYO_REST_S = 10
        // WHY(audit 2026-06-03): HR 미수신 시 회복 최대 대기(3분) 후 HR 없이도 다음 라운드 진행
        private const val MAX_RECOVERY_MS = 180_000L
        private val LADDER_DISTANCES = intArrayOf(5, 10, 15, 20)
        // WHY(3.6): 3회는 적응 부족. 실제 프로토콜 기준 6~8회 권장 (래더 훈련 문헌)
        private const val LADDER_REPS_PER_DISTANCE = 6
    }
}
