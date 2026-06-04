package com.fireengineer.shuttlerun.analysis

import org.junit.Assert.*
import org.junit.Test

class RunningStatsTest {

    @Test fun empty_meanIs0() = assertEquals(0.0, GaitAnalyzer.RunningStats().mean(), 0.001)
    @Test fun empty_countIs0() = assertEquals(0, GaitAnalyzer.RunningStats().count)
    @Test fun empty_varianceIs0() = assertEquals(0.0, GaitAnalyzer.RunningStats().variance(), 0.001)

    @Test fun singleValue_meanEqualsValue() {
        val stats = GaitAnalyzer.RunningStats()
        stats.add(42.0)
        assertEquals(42.0, stats.mean(), 0.001)
        assertEquals(1, stats.count)
    }

    @Test fun singleValue_varianceIs0() {
        val stats = GaitAnalyzer.RunningStats()
        stats.add(42.0)
        assertEquals(0.0, stats.variance(), 0.001)
    }

    @Test fun knownSequence_correctMean() {
        val stats = GaitAnalyzer.RunningStats()
        listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0).forEach { stats.add(it) }
        assertEquals(5.0, stats.mean(), 0.001)
    }

    @Test fun knownSequence_correctStdDev() {
        val stats = GaitAnalyzer.RunningStats()
        listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0).forEach { stats.add(it) }
        assertEquals(2.0, stats.stdDev(), 0.15)  // sample stddev ~2.0
    }

    @Test fun sumTracked() {
        val stats = GaitAnalyzer.RunningStats()
        stats.add(10.0)
        stats.add(20.0)
        assertEquals(30.0, stats.sum, 0.001)
    }

    @Test fun reset_clearsAll() {
        val stats = GaitAnalyzer.RunningStats()
        stats.add(100.0)
        stats.reset()
        assertEquals(0, stats.count)
        assertEquals(0.0, stats.mean(), 0.001)
    }
}
