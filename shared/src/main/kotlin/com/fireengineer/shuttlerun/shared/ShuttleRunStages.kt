package com.fireengineer.shuttlerun.shared

/**
 * 소방공무원 왕복오래달리기 공식 음원 분석 기반 13단계 타이밍 데이터.
 * 음원: "소방공무원 체력검사(왕복오래달리기).mp3"
 */
data class Stage(
    val level: Int,
    val reps: Int,           // 이 단계의 왕복 횟수
    val secondsPerRep: Double, // 1회 왕복 시간 (초)
    val speedKmh: Double,    // 속도 (km/h)
    val cumulativeReps: Int, // 이 단계까지 누적 왕복 횟수
    val durationSeconds: Int, // 이 단계 소요 시간 (초)
    val cumulativeSeconds: Int, // 이 단계까지 누적 시간 (초)
    val distanceMeters: Int  // 이 단계까지 누적 거리 (m), 20m 기준
)

/**
 * 소방공무원 왕복오래달리기 공식 음원 분석 기반 타이밍 데이터.
 *
 * 음원: "소방공무원 체력검사(왕복오래달리기).mp3"
 * 분석: librosa FFT (275Hz beep detection), 2026-04-08
 * 프로토콜: Leger et al., 1988 — 표준 21레벨 중 13레벨 사용
 *
 * 핵심 변경 (v2.0):
 * - 이전: 수학적 계산 간격 + 잘못된 reps (120회)
 * - 현재: MP3에서 추출한 실제 비프 절대 시간 127개
 * - L4: 9→8회, L6: 10→9회, L8: 11→10회, L13: 3→13회 수정
 *
 * 보정 (2026-06-03 음원 재분석, ffmpeg+numpy/scipy):
 * - 음원 = 표준 20m MSFT 확정(측정 속도 L1~L16+ 가 표준값과 일치).
 * - L13 꼬리 5개 시각이 ~8초 간격으로 14.5km/h와 모순 → 851.58초 이후 음원 이상치 구간 오검출.
 *   검증된 앞 8개 유지 + 9~13번째를 실측 케이던스(5.09초)로 재생성(개수 13 불변).
 * - L14~L21은 음원에 존재하나(앱은 13레벨 사용) 851~896초 이상치 + 채점범위(≤L10) 밖이라 미반영.
 */
object ShuttleRunStages {

    /** 공식 음원 첫 비프 절대 위치 (초) */
    const val AUDIO_PREAMBLE_S = 77.28

    /** MP3에서 추출한 비프 절대 시간 (초) — 127개 */
    val BEEP_TIMES = doubleArrayOf(
        // L1: 7 reps, ~9.0s interval, 8.0 km/h
        77.28, 87.48, 96.58, 105.45, 114.43, 123.37, 132.41,
        // L2: 8 reps, ~8.0s interval, 9.0 km/h
        141.48, 149.43, 157.34, 165.34, 173.35, 181.37, 189.36, 197.38,
        // L3: 8 reps, ~7.6s interval, 9.5 km/h
        205.36, 213.03, 220.57, 228.11, 235.65, 243.19, 250.73, 258.58,
        // L4: 8 reps, ~7.2s interval, 10.0 km/h
        266.05, 273.26, 280.47, 287.67, 294.88, 302.09, 309.30, 316.51,
        // L5: 9 reps, ~6.9s interval, 10.5 km/h
        323.71, 330.95, 337.65, 344.60, 351.20, 358.14, 365.09, 372.03, 378.97,
        // L6: 9 reps, ~6.6s interval, 11.0 km/h
        385.60, 392.64, 399.26, 405.79, 412.33, 418.54, 425.35, 431.89, 438.43,
        // L7: 10 reps, ~6.3s interval, 11.5 km/h
        444.97, 451.51, 457.98, 464.12, 470.36, 476.70, 482.98, 489.24, 495.53, 501.83,
        // L8: 10 reps, ~6.1s interval, 12.0 km/h
        508.13, 514.41, 520.75, 526.81, 532.82, 538.57, 544.64, 550.65, 556.65, 562.66,
        // L9: 11 reps, ~5.8s interval, 12.5 km/h
        568.66, 574.67, 580.67, 586.75, 592.39, 598.13, 603.87, 609.54, 615.38, 621.12, 626.86,
        // L10: 11 reps, ~5.6s interval, 13.0 km/h
        632.60, 638.33, 644.20, 650.08, 655.52, 661.03, 666.53, 672.03, 677.55, 683.04, 688.62,
        // L11: 11 reps, ~5.4s interval, 13.5 km/h
        694.22, 699.73, 705.24, 710.87, 716.21, 721.55, 726.89, 732.23, 737.56, 742.91, 748.25,
        // L12: 12 reps, ~5.2s interval, 14.0 km/h
        753.59, 758.93, 764.27, 769.60, 775.17, 780.04, 785.37, 790.51, 795.65, 800.66, 805.66, 810.84,
        // L13: 13 reps, ~5.09s interval, 14.5 km/h.
        // WHY(audit 2026-06-03 음원 재분석): 기존 꼬리 5개(858.87/866.88/874.89/882.88/891.29)는 ~8초 간격이라
        // 14.5km/h(이론 4.97초)와 모순이었음. 851.58초 이후 음원에 ~44초 이상치 구간(발소리·음성, 강한 비프 단절)이
        // 있어 원 librosa가 그 잡음을 비프로 오검출한 것(L14는 896.3초부터 재개). 검증된 앞 8개(815.97~851.58,
        // 실측 평균 ~5.09초)는 유지하고 9~13번째는 실측 케이던스(5.09초)로 일관 재생성. (상세: docs/AUDIT-2026-06-03.md 3.5)
        815.97, 821.19, 826.36, 831.52, 836.80, 841.57, 846.57, 851.58, 856.67, 861.76, 866.85, 871.94, 877.03
    )

    /** 레벨 정의 — Leger 표준 (음원 실측 기반 수정) */
    private val LEVEL_REPS = intArrayOf(7, 8, 8, 8, 9, 9, 10, 10, 11, 11, 11, 12, 13)
    private val LEVEL_SPEEDS = doubleArrayOf(8.0, 9.0, 9.5, 10.0, 10.5, 11.0, 11.5, 12.0, 12.5, 13.0, 13.5, 14.0, 14.5)

    /** Stage 리스트 (하위 호환) — 실측 데이터 기반 재생성 */
    val stages: List<Stage> by lazy {
        var beepIdx = 0
        var cumulativeReps = 0
        var cumulativeSeconds = 0

        LEVEL_REPS.mapIndexed { i, reps ->
            val level = i + 1
            val speed = LEVEL_SPEEDS[i]

            // Calculate actual interval from beep times
            val levelBeeps = BEEP_TIMES.slice(beepIdx until beepIdx + reps)
            val avgInterval = if (reps > 1) {
                (levelBeeps.last() - levelBeeps.first()) / (reps - 1)
            } else levelBeeps[0] - AUDIO_PREAMBLE_S

            val durationSec = (avgInterval * reps).toInt()
            cumulativeReps += reps
            cumulativeSeconds += durationSec
            beepIdx += reps

            Stage(
                level = level,
                reps = reps,
                secondsPerRep = avgInterval,
                speedKmh = speed,
                cumulativeReps = cumulativeReps,
                durationSeconds = durationSec,
                cumulativeSeconds = cumulativeSeconds,
                distanceMeters = cumulativeReps * 20
            )
        }
    }

    val totalReps: Int get() = BEEP_TIMES.size  // 127
    val totalDurationSeconds: Int get() = (BEEP_TIMES.last() - AUDIO_PREAMBLE_S).toInt()

    /**
     * 음원 절대 재생 위치(초) → PlaybackState.
     * 0~77초 = 프리앰블 (준비 중), 77.28초~ = Level 1 시작.
     */
    fun getStateAtAudioTime(audioPositionSec: Double): PlaybackState {
        // Before first beep = preparing
        if (audioPositionSec < BEEP_TIMES[0]) {
            return PlaybackState(
                level = 1, repInStage = 0, totalRepsInStage = LEVEL_REPS[0],
                totalReps = 0, speedKmh = LEVEL_SPEEDS[0],
                secondsPerRep = 0.0, timeInRep = 0.0, isFinished = false
            )
        }

        // After last beep = finished
        if (audioPositionSec >= BEEP_TIMES.last()) {
            return PlaybackState(
                level = 13, repInStage = LEVEL_REPS[12], totalRepsInStage = LEVEL_REPS[12],
                totalReps = BEEP_TIMES.size, speedKmh = LEVEL_SPEEDS[12],
                secondsPerRep = 0.0, timeInRep = 0.0, isFinished = true
            )
        }

        // Find which beep we're at or past
        var beepIndex = BEEP_TIMES.indexOfLast { it <= audioPositionSec }
        if (beepIndex < 0) beepIndex = 0

        // Map beep index to level/rep
        var levelIdx = 0
        var repInLevel = beepIndex
        var cumReps = 0
        for (i in LEVEL_REPS.indices) {
            if (repInLevel < LEVEL_REPS[i]) {
                levelIdx = i
                break
            }
            repInLevel -= LEVEL_REPS[i]
            cumReps += LEVEL_REPS[i]
            levelIdx = i + 1
        }
        if (levelIdx >= LEVEL_REPS.size) levelIdx = LEVEL_REPS.size - 1

        val level = levelIdx + 1
        val rep = repInLevel + 1  // 1-based
        val totalRepsNow = cumReps + rep

        // Time within current rep
        val currentBeepTime = BEEP_TIMES[beepIndex]
        val nextBeepTime = if (beepIndex + 1 < BEEP_TIMES.size) BEEP_TIMES[beepIndex + 1] else currentBeepTime + 5.0
        val timeInRep = audioPositionSec - currentBeepTime
        val secondsPerRep = nextBeepTime - currentBeepTime

        return PlaybackState(
            level = level,
            repInStage = rep,
            totalRepsInStage = LEVEL_REPS[levelIdx],
            totalReps = totalRepsNow,
            speedKmh = LEVEL_SPEEDS[levelIdx],
            secondsPerRep = secondsPerRep,
            timeInRep = timeInRep,
            isFinished = false
        )
    }

    /**
     * 논리적 경과 시간(첫 비프=0초) → PlaybackState.
     * GENERATED/OFF 모드용 (기존 getStateAtTime 호환).
     */
    fun getStateAtTime(elapsedSeconds: Double): PlaybackState {
        return getStateAtAudioTime(elapsedSeconds + AUDIO_PREAMBLE_S)
    }

    /** 특정 단계의 음원 절대 시작 시간(초) */
    fun getStageStartTimeAbs(level: Int): Double {
        if (level <= 1) return BEEP_TIMES[0]
        var idx = 0
        for (i in 0 until (level - 1).coerceAtMost(LEVEL_REPS.size)) {
            idx += LEVEL_REPS[i]
        }
        return if (idx < BEEP_TIMES.size) BEEP_TIMES[idx] else BEEP_TIMES.last()
    }

    /** 하위 호환: 특정 단계의 논리적 시작 시간(초) */
    fun getStageStartTime(level: Int): Int {
        return (getStageStartTimeAbs(level) - AUDIO_PREAMBLE_S).toInt()
    }

    fun getRepsBeforeStage(level: Int): Int {
        if (level <= 1) return 0
        var total = 0
        for (i in 0 until (level - 1).coerceAtMost(LEVEL_REPS.size)) {
            total += LEVEL_REPS[i]
        }
        return total
    }

    /** 실측 간격 배열 — DynamicStages에서 거리 비례 보정에 사용 */
    fun getActualIntervals(): List<Pair<Int, Double>> {
        val result = mutableListOf<Pair<Int, Double>>()
        var beepIdx = 0
        for (i in LEVEL_REPS.indices) {
            val reps = LEVEL_REPS[i]
            if (beepIdx + reps <= BEEP_TIMES.size && reps > 1) {
                val first = BEEP_TIMES[beepIdx]
                val last = BEEP_TIMES[beepIdx + reps - 1]
                val avgInterval = (last - first) / (reps - 1)
                result.add(i + 1 to avgInterval)  // level to interval
            }
            beepIdx += reps
        }
        return result
    }
}

data class PlaybackState(
    val level: Int,
    val repInStage: Int,
    val totalRepsInStage: Int,
    val totalReps: Int,
    val speedKmh: Double,
    val secondsPerRep: Double,
    val timeInRep: Double,
    val isFinished: Boolean
)
