package com.fireengineer.shuttlerun.shared

import org.junit.Assert.*
import org.junit.Test

class DynamicStagesTest {

    @Test fun generate20m_hasMaxLevels() {
        val stages = DynamicStages.generate(20)
        assertEquals(DynamicStages.MAX_LEVELS, stages.size)
    }

    @Test fun generate20m_level1_speed8kmh() {
        val stage = DynamicStages.generate(20)[0]
        assertEquals(8.0, stage.speedKmh, 0.01)
    }

    @Test fun generate20m_level1_interval_fromAudio() {
        val stage = DynamicStages.generate(20)[0]
        // WHY: 실측 간격 기반 — (132.41-77.28)/6 ≈ 9.19s (수학적 9.0과 약간 다름)
        val actualIntervals = ShuttleRunStages.getActualIntervals()
        val expectedInterval = actualIntervals.find { it.first == 1 }!!.second
        assertEquals(expectedInterval, stage.secondsPerRep, 0.01)
    }

    @Test fun generate20m_level1_has7reps() {
        assertEquals(7, DynamicStages.generate(20)[0].reps)
    }

    @Test fun generate20m_level2_speed9kmh() {
        assertEquals(9.0, DynamicStages.generate(20)[1].speedKmh, 0.01)
    }

    @Test fun generate15m_shorterInterval() {
        val stage20 = DynamicStages.generate(20)[0]
        val stage15 = DynamicStages.generate(15)[0]
        assertTrue(stage15.secondsPerRep < stage20.secondsPerRep)
        // WHY: 15m = 20m 실측 간격 × (15/20) = 0.75배
        assertEquals(stage20.secondsPerRep * 0.75, stage15.secondsPerRep, 0.01)
    }

    @Test fun generate30m_longerInterval() {
        val stage20 = DynamicStages.generate(20)[0]
        val stage30 = DynamicStages.generate(30)[0]
        assertTrue(stage30.secondsPerRep > stage20.secondsPerRep)
    }

    @Test fun generate_cumulativeReps_consistent() {
        val stages = DynamicStages.generate(20)
        var cumulative = 0
        for (stage in stages) {
            cumulative += stage.reps
            assertEquals(cumulative, stage.cumulativeReps)
        }
    }

    @Test fun getStateAtTime_start_level1rep1() {
        val state = DynamicStages.getStateAtTime(0.5, 20)
        assertEquals(1, state.level)
        assertEquals(1, state.repInStage)
        assertFalse(state.isFinished)
    }

    @Test fun getStateAtTime_pastEnd_isFinished() {
        val state = DynamicStages.getStateAtTime(99999.0, 20)
        assertTrue(state.isFinished)
    }

    @Test fun generate_distanceAffectsDistance() {
        val stages20 = DynamicStages.generate(20)
        val stages30 = DynamicStages.generate(30)
        // Same reps, different cumulative distance
        assertEquals(stages20[0].cumulativeReps, stages30[0].cumulativeReps)
        assertTrue(stages30[0].distanceMeters > stages20[0].distanceMeters)
    }
}
