package com.fireengineer.shuttlerun.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A-B 구간반복 세션 엔진 (워치 측).
 * 음원 재생은 폰 PhoneAudioController가 담당, 워치는 HR/센서 수집 + 반복 진행만 추적.
 */
class IntervalEngine(
    private val hapticManager: HapticManager
) {
    enum class Phase {
        IDLE, COUNTDOWN, RUNNING, PAUSED, FINISHED
    }

    data class IntervalState(
        val phase: Phase = Phase.IDLE,
        val currentRepeat: Int = 0,       // 현재 반복 인덱스 (0-based)
        val totalRepeats: Int = 3,        // 목표 반복 횟수 (0 = 무한)
        val aMs: Int = 0,                 // 구간 시작 ms
        val bMs: Int = 0,                 // 구간 끝 ms
        val levelPreset: Int? = null,     // 레벨 프리셋 (null = 수동 A-B)
        val heartRate: Int = 0,
        val hrMax: Int = 0,               // 세션 중 최대 HR
        val hrSum: Long = 0,              // 평균 계산용
        val hrSamples: Int = 0,
        val elapsedSeconds: Int = 0,
        val currentPositionMs: Int = 0    // 폰에서 동기화된 재생 위치
    )

    private val _state = MutableStateFlow(IntervalState())
    val intervalState: StateFlow<IntervalState> = _state.asStateFlow()

    private val handler = Handler(Looper.getMainLooper())
    private var elapsedTickRunnable: Runnable? = null

    /** 세션 시작 */
    fun start(aMs: Int, bMs: Int, repeatCount: Int, levelPreset: Int? = null) {
        _state.value = IntervalState(
            phase = Phase.COUNTDOWN,
            totalRepeats = repeatCount,
            aMs = aMs, bMs = bMs,
            levelPreset = levelPreset
        )
        hapticManager.roundStart()
        _state.value = _state.value.copy(phase = Phase.RUNNING)
        startElapsedTick()
        Log.d(TAG, "Interval session started: A=$aMs B=$bMs reps=$repeatCount level=$levelPreset")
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
        Log.d(TAG, "Interval session finished")
    }

    fun reset() {
        stopElapsedTick()
        _state.value = IntervalState()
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

    /** 폰이 한 반복 완료 알림 → 진동 + 카운트 증가, 목표 반복 도달 시 종료 */
    fun onRepeatCompleted() {
        val s = _state.value
        val next = s.currentRepeat + 1
        hapticManager.turnaroundConfirm()
        if (s.totalRepeats > 0 && next >= s.totalRepeats) {
            stop()
        } else {
            _state.value = s.copy(currentRepeat = next)
        }
    }

    /** 폰에서 재생 위치 동기화 */
    fun updatePosition(positionMs: Int) {
        _state.value = _state.value.copy(currentPositionMs = positionMs)
    }

    /** 평균 HR 계산 */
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
        private const val TAG = "IntervalEngine"
    }
}
