package com.fireengineer.shuttlerun.util

import org.junit.Assert.*
import org.junit.Test

class FormatUtilsTest {

    @Test fun formatScore_1digit() = assertEquals("3.1", formatScore(3.14159, 1))
    @Test fun formatScore_2digits() = assertEquals("3.14", formatScore(3.14159, 2))

    @Test fun formatTime_0sec() = assertEquals("0:00", formatTime(0))
    @Test fun formatTime_90sec() = assertEquals("1:30", formatTime(90))
    @Test fun formatTime_758sec() = assertEquals("12:38", formatTime(758))

    @Test fun maxHr_age30_is190() = assertEquals(190, estimateMaxHr(30))
    @Test fun maxHr_age0_clampedAt220() = assertEquals(220, estimateMaxHr(0))
    @Test fun maxHr_age100_clampedAt140() = assertEquals(140, estimateMaxHr(100))
}
