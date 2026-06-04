package com.fireengineer.shuttlerun.analysis

import org.junit.Test
import kotlin.test.assertEquals

class FatigueAnalyzerTest {
    @Test
    fun `cliff edge when second half HR rise is 2x first`() {
        // First half: 120→135 (rise=15), Second half: 135→175 (rise=40, >15*2=30)
        val samples = (120..135).toList() + (135..175 step 2).toList()
        val result = FatigueAnalyzer.analyze(samples, 8)
        assertEquals(FatigueAnalyzer.FatigueType.CLIFF_EDGE, result.type)
    }

    @Test
    fun `gradual fade when HR rises evenly`() {
        val samples = (120..160 step 2).toList()
        val result = FatigueAnalyzer.analyze(samples, 8)
        assertEquals(FatigueAnalyzer.FatigueType.GRADUAL_FADE, result.type)
    }

    @Test
    fun `unknown when too few samples`() {
        val result = FatigueAnalyzer.analyze(listOf(120, 130, 140), 5)
        assertEquals(FatigueAnalyzer.FatigueType.UNKNOWN, result.type)
    }
}
