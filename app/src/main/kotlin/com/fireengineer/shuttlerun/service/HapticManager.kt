package com.fireengineer.shuttlerun.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * 햅틱 코칭 — 6종 진동 패턴.
 *
 * | 패턴 | 의미 |
 * |------|------|
 * | 짧은 1회 | 턴어라운드 감지 확인 |
 * | 더블 펄스 | 새 단계 시작 |
 * | 리듬 펄스 | 왕복 중간지점 페이싱 |
 * | 3연속 빠른 | PR 레벨 접근 |
 * | 길고 강한 1회 | 테스트 완료 |
 * | 약한 1회 | 카운트다운 틱 |
 */
class HapticManager(context: Context) {

    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    var enabled: Boolean = true

    /** 턴어라운드 감지 확인 — 짧은 1회 */
    fun turnaroundConfirm() {
        if (!enabled) return
        vibrate(50, VibrationEffect.DEFAULT_AMPLITUDE)
    }

    /** 새 단계 시작 — 더블 펄스 */
    fun newStage() {
        if (!enabled) return
        val timings = longArrayOf(0, 80, 100, 80)
        val amplitudes = intArrayOf(0, 200, 0, 200)
        vibratePattern(timings, amplitudes)
    }

    /** 왕복 중간지점 페이싱 — 리듬 펄스 */
    fun pacingPulse() {
        if (!enabled) return
        vibrate(30, 100)
    }

    /** PR 레벨 접근 — 3연속 빠른 펄스 */
    fun approachingPR() {
        if (!enabled) return
        val timings = longArrayOf(0, 50, 50, 50, 50, 50)
        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
        vibratePattern(timings, amplitudes)
    }

    /** 테스트 완료 — 길고 강한 1회 */
    fun testComplete() {
        if (!enabled) return
        vibrate(500, 255)
    }

    /** 카운트다운 틱 — 약한 1회 */
    fun countdownTick() {
        if (!enabled) return
        vibrate(20, 80)
    }

    /** 부상 위험 경고 — 강한 3연속 긴 펄스 (운동 패턴과 구분되는 독특한 패턴) */
    fun injuryWarning() {
        val timings = longArrayOf(0, 200, 100, 200, 100, 200)
        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
        vibratePattern(timings, amplitudes)
    }

    // === Training Mode Patterns ===

    /** HR recovery complete — soft double pulse */
    fun recoveryReady() {
        if (!enabled) return
        val timings = longArrayOf(0, 60, 80, 60)
        val amplitudes = intArrayOf(0, 120, 0, 120)
        vibratePattern(timings, amplitudes)
    }

    /** Round start — strong single pulse */
    fun roundStart() {
        if (!enabled) return
        vibrate(300, 255)
    }

    /** Pace lag warning (0.5-2s behind beep) — soft single */
    fun paceLag() {
        if (!enabled) return
        vibrate(40, 100)
    }

    /** Limit reached (2s+ behind beep) — strong triple */
    fun limitReached() {
        if (!enabled) return
        val timings = longArrayOf(0, 150, 80, 150, 80, 150)
        val amplitudes = intArrayOf(0, 255, 0, 255, 0, 255)
        vibratePattern(timings, amplitudes)
    }

    /** Yo-Yo rest start — double pulse (distinct from newStage) */
    fun restStart() {
        if (!enabled) return
        val timings = longArrayOf(0, 100, 150, 100)
        val amplitudes = intArrayOf(0, 150, 0, 150)
        vibratePattern(timings, amplitudes)
    }

    /** 20m stop point in 40m mode — soft single (distinct from turn) */
    fun stopPoint() {
        if (!enabled) return
        vibrate(30, 80)
    }

    // === 비프 안내 진동 모드 패턴 ===

    /** 매 회차 안내 — 짧고 가벼운 1회 (비프 진동과 구분: 더 짧고 약함) */
    fun vibrationRepTick() {
        vibrate(30, 100)
    }

    /** 레벨 변경 안내 — 더블 펄스 (newStage()보다 강하고 명확) */
    fun vibrationLevelChange() {
        val timings = longArrayOf(0, 100, 80, 100)
        val amplitudes = intArrayOf(0, 255, 0, 255)
        vibratePattern(timings, amplitudes)
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        val effect = VibrationEffect.createOneShot(durationMs, amplitude)
        vibrator.vibrate(effect)
    }

    private fun vibratePattern(timings: LongArray, amplitudes: IntArray) {
        val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
        vibrator.vibrate(effect)
    }

    fun cancel() {
        vibrator.cancel()
    }
}
