package com.fireengineer.shuttlerun.analysis

import org.junit.Assert.*
import org.junit.Test

class Vo2maxCalculatorTest {

    @Test fun level1_rep1_age30_clampedToMin() {
        // Léger 공식: Level1(8km/h), age30 → 음수 → 15.0 클램핑
        val result = Vo2maxCalculator.calculate(1, 1, 30)
        assertEquals(15.0, result, 0.01)
    }

    @Test fun level13_rep3_highVo2max() {
        val result = Vo2maxCalculator.calculate(13, 3, 25)
        assertTrue(result > 50.0)
    }

    @Test fun result_clampedMin15() {
        val result = Vo2maxCalculator.calculate(1, 1, 70)
        assertTrue(result >= 15.0)
    }

    @Test fun result_clampedMax80() {
        val result = Vo2maxCalculator.calculate(13, 3, 15)
        assertTrue(result <= 80.0)
    }

    @Test fun youngerAge_higherVo2max() {
        val young = Vo2maxCalculator.calculate(8, 5, 20)
        val old = Vo2maxCalculator.calculate(8, 5, 50)
        assertTrue(young > old)
    }

    @Test fun simpleFormula_returnsPositive() {
        val result = Vo2maxCalculator.calculateSimple(8, 5)
        assertTrue(result > 15.0)
    }

    @Test fun rating_excellent() = assertEquals("우수", Vo2maxCalculator.getRating(60.0, 30, true))
    @Test fun rating_good() = assertEquals("양호", Vo2maxCalculator.getRating(50.0, 30, true))
    @Test fun rating_average() = assertEquals("보통", Vo2maxCalculator.getRating(40.0, 30, true))
    @Test fun rating_belowAvg() = assertEquals("미흡", Vo2maxCalculator.getRating(30.0, 30, true))
    @Test fun rating_poor() = assertEquals("부족", Vo2maxCalculator.getRating(20.0, 30, true))

    @Test fun invalidLevel_returns0() = assertEquals(0.0, Vo2maxCalculator.calculate(0, 1, 30), 0.001)
}
