package com.fireengineer.shuttlerun.analysis

/**
 * 피로 시그니처 분석.
 * 점진적 페이드: 유산소 한계 → Zone 2 훈련 필요
 * 절벽형: 젖산역치 한계 → 템포 훈련 필요
 */
object FatigueAnalyzer {

    enum class FatigueType {
        GRADUAL_FADE,   // 점진적 페이드 — 유산소 기반 부족
        CLIFF_EDGE,     // 절벽형 — 젖산역치 도달 후 급격 하락
        UNKNOWN
    }

    data class FatigueResult(
        val type: FatigueType,
        val description: String,
        val recommendation: String
    )

    /**
     * HR 샘플 리스트와 최종 레벨로 피로 유형 판별.
     * HR 상승률이 후반에 급격히 올라가면 절벽형, 일정하면 점진적.
     */
    fun analyze(hrSamples: List<Int>, maxLevel: Int): FatigueResult {
        if (hrSamples.size < 10) {
            return FatigueResult(FatigueType.UNKNOWN, "데이터 부족", "더 많은 테스트 필요")
        }

        // 전반부/후반부 HR 상승률 비교
        val midpoint = hrSamples.size / 2
        val firstHalf = hrSamples.subList(0, midpoint)
        val secondHalf = hrSamples.subList(midpoint, hrSamples.size)

        val firstHalfRise = if (firstHalf.size >= 2) firstHalf.last() - firstHalf.first() else 0
        val secondHalfRise = if (secondHalf.size >= 2) secondHalf.last() - secondHalf.first() else 0

        // 후반부 HR 상승이 전반부의 2배 이상이면 절벽형
        return if (secondHalfRise > firstHalfRise * 2 && secondHalfRise > 15) {
            FatigueResult(
                type = FatigueType.CLIFF_EDGE,
                description = "젖산역치 도달 후 급격 피로",
                recommendation = "주 2회 템포 달리기 (HR Zone 4, 10-20분) 추천"
            )
        } else {
            FatigueResult(
                type = FatigueType.GRADUAL_FADE,
                description = "유산소 지구력 한계",
                recommendation = "주 2-3회 Zone 2 장거리 달리기 (30-45분) 추천"
            )
        }
    }
}
