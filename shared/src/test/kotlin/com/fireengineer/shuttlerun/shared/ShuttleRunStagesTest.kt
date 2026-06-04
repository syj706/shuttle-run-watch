package com.fireengineer.shuttlerun.shared

import org.junit.Assert.*
import org.junit.Test

class ShuttleRunStagesTest {

    @Test fun has13stages() = assertEquals(13, ShuttleRunStages.stages.size)

    @Test fun totalReps_127() = assertEquals(127, ShuttleRunStages.totalReps)

    @Test fun beepTimes_has127entries() = assertEquals(127, ShuttleRunStages.BEEP_TIMES.size)

    @Test fun totalDuration_about800s() {
        // L13 꼬리 손상 정정 후: 877.03 - 77.28 = 799.75 → 799 (audit 2026-06-03)
        assertEquals(799, ShuttleRunStages.totalDurationSeconds)
    }

    @Test fun level4_has8reps() = assertEquals(8, ShuttleRunStages.stages[3].reps)
    @Test fun level6_has9reps() = assertEquals(9, ShuttleRunStages.stages[5].reps)
    @Test fun level8_has10reps() = assertEquals(10, ShuttleRunStages.stages[7].reps)
    @Test fun level13_has13reps() = assertEquals(13, ShuttleRunStages.stages[12].reps)

    @Test fun level1_speed8kmh() = assertEquals(8.0, ShuttleRunStages.stages[0].speedKmh, 0.01)
    @Test fun level13_speed14p5kmh() = assertEquals(14.5, ShuttleRunStages.stages[12].speedKmh, 0.01)

    // getStateAtTime (backward compat — elapsed from first beep)
    @Test fun stateAtTime0_level1rep1() {
        val state = ShuttleRunStages.getStateAtTime(0.5)
        assertEquals(1, state.level)
        assertEquals(1, state.repInStage)
        assertEquals(1, state.totalReps)
    }

    @Test fun stateAtTime_finished() {
        val state = ShuttleRunStages.getStateAtTime(820.0)
        assertTrue(state.isFinished)
    }

    // getStateAtAudioTime — uses absolute MP3 position
    @Test fun audioTime_beforeFirstBeep_preparing() {
        val state = ShuttleRunStages.getStateAtAudioTime(50.0)
        assertEquals(1, state.level)
        assertEquals(0, state.repInStage)
        assertEquals(0, state.totalReps)
        assertFalse(state.isFinished)
    }

    @Test fun audioTime_atFirstBeep_level1rep1() {
        val state = ShuttleRunStages.getStateAtAudioTime(77.28)
        assertEquals(1, state.level)
        assertEquals(1, state.repInStage)
        assertEquals(1, state.totalReps)
    }

    @Test fun audioTime_level2_firstBeep() {
        // L2 first beep at 141.48
        val state = ShuttleRunStages.getStateAtAudioTime(141.50)
        assertEquals(2, state.level)
        assertEquals(1, state.repInStage)
        assertEquals(8, state.totalReps)  // 7 (L1) + 1
    }

    @Test fun audioTime_afterLastBeep_finished() {
        val state = ShuttleRunStages.getStateAtAudioTime(892.0)
        assertTrue(state.isFinished)
        assertEquals(127, state.totalReps)
    }

    @Test fun stageStartTime_level1_is0() = assertEquals(0, ShuttleRunStages.getStageStartTime(1))

    @Test fun stageStartTime_level2() {
        // L2 starts at 141.48, preamble 77.28 → 141.48 - 77.28 = 64.2 → int 64
        assertEquals(64, ShuttleRunStages.getStageStartTime(2))
    }

    @Test fun repsBeforeStage_level1_is0() = assertEquals(0, ShuttleRunStages.getRepsBeforeStage(1))
    @Test fun repsBeforeStage_level2_is7() = assertEquals(7, ShuttleRunStages.getRepsBeforeStage(2))
    @Test fun repsBeforeStage_level3_is15() = assertEquals(15, ShuttleRunStages.getRepsBeforeStage(3))

    @Test fun cumulativeReps_consistent() {
        var cumulative = 0
        for (stage in ShuttleRunStages.stages) {
            cumulative += stage.reps
            assertEquals(cumulative, stage.cumulativeReps)
        }
        assertEquals(127, cumulative)
    }

    @Test fun audioPreamble_is77p28() {
        assertEquals(77.28, ShuttleRunStages.AUDIO_PREAMBLE_S, 0.001)
    }

    @Test fun actualIntervals_has13levels() {
        val intervals = ShuttleRunStages.getActualIntervals()
        assertEquals(13, intervals.size)
        // L1 interval should be roughly 9.2s (132.41-77.28)/6
        assertTrue(intervals[0].second > 8.0 && intervals[0].second < 10.0)
    }
}
