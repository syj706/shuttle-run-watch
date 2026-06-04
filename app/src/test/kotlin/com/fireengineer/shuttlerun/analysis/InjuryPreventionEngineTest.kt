package com.fireengineer.shuttlerun.analysis

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InjuryPreventionEngineTest {
    @Test
    fun `InjuryRiskData returns valid defaults`() {
        val data = com.fireengineer.shuttlerun.shared.InjuryRiskData()
        assertEquals("LOW", data.riskLevel)
        assertEquals(0, data.totalAlerts)
        assertTrue(data.recoveryRecommendation.isEmpty())
    }

    @Test
    fun `alert types are all defined`() {
        val types = InjuryPreventionEngine.AlertType.values()
        assertEquals(6, types.size)
        assertTrue(types.any { it.name == "HIGH_IMPACT" })
        assertTrue(types.any { it.name == "CUMULATIVE_OVERLOAD" })
    }
}
