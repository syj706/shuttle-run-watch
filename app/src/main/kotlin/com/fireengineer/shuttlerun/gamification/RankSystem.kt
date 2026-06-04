package com.fireengineer.shuttlerun.gamification

/**
 * 소방관 등급 시스템.
 * XP 기반 승진: 소방사 → 소방교 → 소방장 → 소방위 → 소방경 → 소방령 → 소방정 → 소방준감 → 소방감 → 소방정감
 */
object RankSystem {

    data class Rank(
        val name: String,
        val minXp: Int,
        val icon: String
    )

    val ranks = listOf(
        Rank("소방사",   0,     "🔥"),
        Rank("소방교",   100,   "🔥🔥"),
        Rank("소방장",   300,   "⭐"),
        Rank("소방위",   600,   "⭐⭐"),
        Rank("소방경",   1000,  "🌟"),
        Rank("소방령",   1500,  "🌟🌟"),
        Rank("소방정",   2200,  "🏅"),
        Rank("소방준감", 3000,  "🏅🏅"),
        Rank("소방감",   4000,  "🎖️"),
        Rank("소방정감", 5500,  "🎖️🎖️"),
    )

    /** 현재 XP에 해당하는 등급 */
    fun getRank(totalXp: Int): Rank {
        return ranks.lastOrNull { totalXp >= it.minXp } ?: ranks.first()
    }

    /** 다음 등급까지 남은 XP */
    fun getXpToNextRank(totalXp: Int): Int {
        val currentIndex = ranks.indexOfLast { totalXp >= it.minXp }
        val nextRank = ranks.getOrNull(currentIndex + 1) ?: return 0
        return nextRank.minXp - totalXp
    }

    /** 다음 등급 진행률 (0.0 ~ 1.0) */
    fun getProgress(totalXp: Int): Float {
        val currentIndex = ranks.indexOfLast { totalXp >= it.minXp }
        val currentRank = ranks.getOrNull(currentIndex) ?: return 0f
        val nextRank = ranks.getOrNull(currentIndex + 1) ?: return 1f
        val range = nextRank.minXp - currentRank.minXp
        val progress = totalXp - currentRank.minXp
        return (progress.toFloat() / range).coerceIn(0f, 1f)
    }

    /**
     * 운동 결과에서 XP 계산.
     * - 기본: 왕복 횟수 × 1 XP
     * - 보너스: PR 달성 +50, 목표 점수 달성 +30, 풀 테스트 완료 +20
     */
    fun calculateXp(
        totalReps: Int,
        isNewPR: Boolean = false,
        targetScoreAchieved: Boolean = false,
        isFullTest: Boolean = false
    ): Int {
        var xp = totalReps
        if (isNewPR) xp += 50
        if (targetScoreAchieved) xp += 30
        if (isFullTest) xp += 20
        return xp
    }
}
