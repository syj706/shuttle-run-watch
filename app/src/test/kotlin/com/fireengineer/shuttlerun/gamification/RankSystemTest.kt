package com.fireengineer.shuttlerun.gamification

import org.junit.Assert.*
import org.junit.Test

class RankSystemTest {

    @Test fun rank_0xp_fireman() = assertEquals("소방사", RankSystem.getRank(0).name)
    @Test fun rank_99xp_fireman() = assertEquals("소방사", RankSystem.getRank(99).name)
    @Test fun rank_100xp_corporal() = assertEquals("소방교", RankSystem.getRank(100).name)
    @Test fun rank_5500xp_chief() = assertEquals("소방정감", RankSystem.getRank(5500).name)
    @Test fun rank_9999xp_chief() = assertEquals("소방정감", RankSystem.getRank(9999).name)

    @Test fun xpToNext_0xp_is100() = assertEquals(100, RankSystem.getXpToNextRank(0))
    @Test fun xpToNext_99xp_is1() = assertEquals(1, RankSystem.getXpToNextRank(99))
    @Test fun xpToNext_maxRank_is0() = assertEquals(0, RankSystem.getXpToNextRank(5500))

    @Test fun progress_0xp_is0() = assertEquals(0f, RankSystem.getProgress(0), 0.01f)
    @Test fun progress_50xp_is0p5() = assertEquals(0.5f, RankSystem.getProgress(50), 0.01f)
    @Test fun progress_maxRank_is1() = assertEquals(1f, RankSystem.getProgress(5500), 0.01f)

    @Test fun calculateXp_basicReps() = assertEquals(50, RankSystem.calculateXp(50))
    @Test fun calculateXp_withPR() = assertEquals(100, RankSystem.calculateXp(50, isNewPR = true))
    @Test fun calculateXp_allBonuses() = assertEquals(150, RankSystem.calculateXp(50, true, true, true))
}
