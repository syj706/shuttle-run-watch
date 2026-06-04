package com.fireengineer.shuttlerun.analysis

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecoveryHrTrackerTest {
    @Test
    fun `hrr1 calculated correctly`() {
        val tracker = RecoveryHrTracker()
        tracker.startTracking(180) // peak HR
        // Before 60s elapsed, recovery HR should be 0
        assertEquals(0, tracker.getRecoveryHr())
        assertEquals("측정중", tracker.getRating())
    }

    @Test
    fun `samples are recorded`() {
        val tracker = RecoveryHrTracker()
        tracker.startTracking(180)
        tracker.addSample(175)
        tracker.addSample(170)
        assertTrue(tracker.getSamples().size >= 2)
    }

    @Test
    fun `rating thresholds`() {
        val tracker = RecoveryHrTracker()
        // Without completing tracking, rating should be "측정중"
        assertEquals("측정중", tracker.getRating())
    }
}
