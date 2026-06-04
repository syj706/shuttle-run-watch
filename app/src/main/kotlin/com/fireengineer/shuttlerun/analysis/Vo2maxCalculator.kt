package com.fireengineer.shuttlerun.analysis

import com.fireengineer.shuttlerun.shared.ShuttleRunStages

/**
 * VO2max 계산 — 비프테스트(20m 셔틀런) 공인 공식.
 * Léger et al. (1988) 공식 기반.
 *
 * VO2max = 31.025 + 3.238 × speed − 3.248 × age + 0.1536 × speed × age
 * speed = 최종 단계의 속도 (km/h)
 *
 * 간이 공식: VO2max ≈ 3.46 × (maxLevel + shuttlesInLevel / totalShuttlesAtLevel − 1) + 12.2
 */
object Vo2maxCalculator {

    /** Léger 공식으로 VO2max 추정 */
    fun calculate(maxLevel: Int, repInLevel: Int, age: Int): Double {
        val stage = ShuttleRunStages.stages.getOrNull(maxLevel - 1) ?: return 0.0
        val speed = stage.speedKmh

        // 부분 레벨 반영: 속도를 보간 (다음 단계 속도와의 중간값)
        val nextStage = ShuttleRunStages.stages.getOrNull(maxLevel)
        val fraction = (repInLevel - 1).toDouble() / stage.reps
        val adjustedSpeed = if (nextStage != null) {
            speed + (nextStage.speedKmh - speed) * fraction
        } else {
            speed
        }

        // Léger et al. 공식 (부분 레벨 보간된 속도 사용)
        val vo2max = 31.025 + 3.238 * adjustedSpeed - 3.248 * age + 0.1536 * adjustedSpeed * age

        return vo2max.coerceIn(15.0, 80.0)
    }

    /** 간이 공식 (나이 무관) */
    fun calculateSimple(maxLevel: Int, repInLevel: Int): Double {
        val stage = ShuttleRunStages.stages.getOrNull(maxLevel - 1) ?: return 0.0
        val fractional = maxLevel + (repInLevel - 1).toDouble() / stage.reps - 1
        return (3.46 * fractional + 12.2).coerceIn(15.0, 80.0)
    }

    /** VO2max 등급 */
    fun getRating(vo2max: Double, age: Int, isMale: Boolean): String {
        // 간이 등급표 (남성 30대 기준, 다른 연령대는 보정 필요)
        return when {
            vo2max >= 55 -> "우수"
            vo2max >= 45 -> "양호"
            vo2max >= 35 -> "보통"
            vo2max >= 25 -> "미흡"
            else -> "부족"
        }
    }
}
