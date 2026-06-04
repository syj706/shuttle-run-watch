package com.fireengineer.shuttlerun.analysis

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * HR-based recovery monitor for interval training.
 *
 * ACSM guideline: recover to 40-50% of maxHR before next interval.
 * We use 65% of maxHR as target (more practical for repeated shuttles).
 * Minimum rest: 2 minutes (even if HR recovers faster).
 *
 * Fatigue detection: if recovery time doubles vs first round -> warning.
 */
class RecoveryMonitor(private val maxHr: Int = 200) {

    enum class State { IDLE, RECOVERING, READY, FATIGUED }

    data class RoundResult(
        val roundNumber: Int,
        val maxLevel: Int,
        val maxRep: Int,
        val recoveryTimeS: Int,
        val recoveryStartHr: Int,
        val recoveryEndHr: Int,
        val decelerationGrade: String = ""
    )

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _currentHr = MutableStateFlow(0)
    val currentHr: StateFlow<Int> = _currentHr.asStateFlow()

    private val _recoveryElapsedS = MutableStateFlow(0)
    val recoveryElapsedS: StateFlow<Int> = _recoveryElapsedS.asStateFlow()

    val targetHr: Int get() = (maxHr * TARGET_HR_PCT).toInt()

    private val roundResults = mutableListOf<RoundResult>()
    private var currentRound = 0
    private var recoveryStartTimeMs = 0L
    private var recoveryStartHr = 0
    private var firstRoundRecoveryTimeS = 0

    var onRecoveryReady: (() -> Unit)? = null
    var onFatigueWarning: ((recoveryTimeS: Int, firstRoundTimeS: Int) -> Unit)? = null

    fun startRecovery(currentHr: Int, roundNumber: Int, maxLevel: Int, maxRep: Int) {
        _state.value = State.RECOVERING
        currentRound = roundNumber
        recoveryStartTimeMs = System.currentTimeMillis()
        recoveryStartHr = currentHr
        _currentHr.value = currentHr
        _recoveryElapsedS.value = 0

        // Store round info (recovery time filled when complete)
        roundResults.add(RoundResult(
            roundNumber = roundNumber,
            maxLevel = maxLevel,
            maxRep = maxRep,
            recoveryTimeS = 0,
            recoveryStartHr = currentHr,
            recoveryEndHr = 0
        ))

        Log.d(TAG, "Recovery started: HR=$currentHr, target=$targetHr, round=$roundNumber")
    }

    /** Call with each HR sample during recovery (1/sec) */
    fun addHrSample(hr: Int) {
        if (_state.value != State.RECOVERING) return
        _currentHr.value = hr

        val elapsedS = ((System.currentTimeMillis() - recoveryStartTimeMs) / 1000).toInt()
        _recoveryElapsedS.value = elapsedS

        // Check recovery target
        if (hr <= targetHr && elapsedS >= MIN_REST_S) {
            completeRecovery(hr, elapsedS)
        }
    }

    private fun completeRecovery(hr: Int, elapsedS: Int) {
        // Update last round result
        if (roundResults.isNotEmpty()) {
            val last = roundResults.removeAt(roundResults.size - 1)
            roundResults.add(last.copy(recoveryTimeS = elapsedS, recoveryEndHr = hr))
        }

        // Fatigue check: compare to first round
        if (firstRoundRecoveryTimeS == 0) {
            firstRoundRecoveryTimeS = elapsedS
        } else if (elapsedS >= firstRoundRecoveryTimeS * FATIGUE_RATIO) {
            _state.value = State.FATIGUED
            onFatigueWarning?.invoke(elapsedS, firstRoundRecoveryTimeS)
            Log.d(TAG, "Fatigue detected: ${elapsedS}s vs first ${firstRoundRecoveryTimeS}s")
        }

        if (_state.value != State.FATIGUED) {
            _state.value = State.READY
        }
        onRecoveryReady?.invoke()
        Log.d(TAG, "Recovery complete: ${elapsedS}s, HR $recoveryStartHr->$hr")
    }

    /** Get restart level for next round (max level - 2) */
    fun getRestartLevel(): Int {
        val lastMax = roundResults.lastOrNull()?.maxLevel ?: 1
        return (lastMax - 2).coerceAtLeast(1)
    }

    fun getRoundResults(): List<RoundResult> = roundResults.toList()

    fun reset() {
        _state.value = State.IDLE
        _currentHr.value = 0
        _recoveryElapsedS.value = 0
        roundResults.clear()
        currentRound = 0
        firstRoundRecoveryTimeS = 0
    }

    companion object {
        private const val TAG = "RecoveryMonitor"
        private const val TARGET_HR_PCT = 0.65  // 65% of maxHR (ACSM)
        private const val MIN_REST_S = 120      // Minimum 2 minutes rest
        private const val FATIGUE_RATIO = 2.0   // Recovery time 2x first round = fatigued
    }
}
