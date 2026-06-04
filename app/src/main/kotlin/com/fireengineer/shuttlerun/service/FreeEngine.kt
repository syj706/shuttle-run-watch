package com.fireengineer.shuttlerun.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 자유 달리기 세션 엔진 (워치 측).
 * 오디오/레벨 개념 없음. HR + cadence + step 수집만.
 */
class FreeEngine(
    private val hapticManager: HapticManager
) {
    enum class Phase { IDLE, RUNNING, PAUSED, FINISHED }

    data class FreeState(
        val phase: Phase = Phase.IDLE,
        val elapsedSeconds: Int = 0,
        val heartRate: Int = 0,
        val hrMax: Int = 0,
        val hrSum: Long = 0,
        val hrSamples: Int = 0,
        val cadenceSpm: Int = 0,
        val stepCount: Int = 0,
        val estimatedDistanceM: Int = 0   // cadence × elapsed × avgStride
    )

    private val _state = MutableStateFlow(FreeState())
    val freeState: StateFlow<FreeState> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var elapsedTickRunnable: Runnable? = null

    fun start() {
        _state.value = FreeState(phase = Phase.RUNNING)
        hapticManager.roundStart()
        startElapsedTick()
        Log.d(TAG, "Free run session started")
    }

    fun pause() {
        stopElapsedTick()
        _state.value = _state.value.copy(phase = Phase.PAUSED)
    }

    fun resume() {
        _state.value = _state.value.copy(phase = Phase.RUNNING)
        startElapsedTick()
    }

    fun stop() {
        stopElapsedTick()
        _state.value = _state.value.copy(phase = Phase.FINISHED)
        hapticManager.testComplete()
        Log.d(TAG, "Free run session finished")
    }

    fun reset() {
        stopElapsedTick()
        _state.value = FreeState()
    }

    fun updateHeartRate(hr: Int) {
        val s = _state.value
        _state.value = s.copy(
            heartRate = hr,
            hrMax = maxOf(s.hrMax, hr),
            hrSum = s.hrSum + hr,
            hrSamples = s.hrSamples + 1
        )
    }

    fun updateStepCount(steps: Int) {
        val s = _state.value
        val elapsed = s.elapsedSeconds.coerceAtLeast(1)
        val cadence = (steps * 60 / elapsed)                         // steps per minute
        val avgStrideM = 0.75                                        // 일반 러닝 평균 보폭 가정
        val distanceM = (steps * avgStrideM).toInt()
        _state.value = s.copy(
            stepCount = steps,
            cadenceSpm = cadence,
            estimatedDistanceM = distanceM
        )
    }

    fun averageHr(): Int = with(_state.value) {
        if (hrSamples > 0) (hrSum / hrSamples).toInt() else 0
    }

    private fun startElapsedTick() {
        stopElapsedTick()
        elapsedTickRunnable = object : Runnable {
            override fun run() {
                if (_state.value.phase != Phase.RUNNING) return
                _state.value = _state.value.copy(
                    elapsedSeconds = _state.value.elapsedSeconds + 1
                )
                handler.postDelayed(this, 1000)
            }
        }.also { handler.postDelayed(it, 1000) }
    }

    private fun stopElapsedTick() {
        elapsedTickRunnable?.let { handler.removeCallbacks(it) }
        elapsedTickRunnable = null
    }

    companion object {
        private const val TAG = "FreeEngine"
    }
}
