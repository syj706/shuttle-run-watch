package com.fireengineer.shuttlerun.phone.ui.screens

import com.fireengineer.shuttlerun.phone.data.LevelDetailDto
import com.fireengineer.shuttlerun.phone.data.SessionDetail
import com.fireengineer.shuttlerun.phone.data.SessionSummary

/**
 * Preview용 샘플 데이터.
 * 실제 Level 8까지 도달한 소방관의 전형적인 세션.
 */
object PreviewData {

    val sampleSession = SessionDetail(
        timestamp = "2026-04-06T14:30:00",
        gender = "MALE",
        age = 32,
        shuttleDistanceM = 20,
        maxLevel = 8,
        totalReps = 67,
        totalDistanceM = 1340,
        totalTimeS = 480,
        finalScore = 12.8,
        vo2max = 42.5,
        hrSamples = generateHrCurve(),
        hrAvg = 158,
        hrMax = 186,
        recovery30s = 18,
        recovery60s = 32,
        hrvPostRmssd = 24.5,
        // Gait
        avgGctMs = 245.0,
        avgVerticalOscCm = 8.2,
        avgStrideLengthM = 1.45,
        asymmetryPct = 7.3,
        totalImpactLoad = 385.0,
        avgTurnEfficiencyMs = 620,
        gctFadePct = 12.5,
        strideFadePct = 8.2,
        peakImpactG = 6.8,
        // Derived
        epocMl = 45.2,
        trimpScore = 82.0,
        runningPowerW = 285.0,
        fatigueIndex = 42.0,
        cardiacDriftPct = 6.8,
        caloriesKcal = 320.0,
        hrZoneDistribution = listOf(5.0, 15.0, 30.0, 35.0, 15.0),
        levelDetails = sampleLevelDetails(),
    )

    val sampleSessions = listOf(
        SessionSummary("", "2026-04-06T14:30:00", 8, 67, 12.8, 42.5, 186, 158, 480, 1340),
        SessionSummary("", "2026-04-04T09:15:00", 7, 58, 11.2, 38.9, 178, 152, 420, 1160),
        SessionSummary("", "2026-04-01T16:00:00", 9, 78, 14.5, 46.2, 190, 162, 540, 1560),
        SessionSummary("", "2026-03-28T10:30:00", 7, 55, 10.8, 37.5, 175, 148, 400, 1100),
        SessionSummary("", "2026-03-25T14:00:00", 8, 65, 12.4, 41.8, 184, 156, 470, 1300),
    )

    private fun generateHrCurve(): List<Int> {
        // 전형적인 비프테스트 HR 곡선: 완만 상승 → 급격 상승 → 최대
        val samples = mutableListOf<Int>()
        for (i in 0 until 480) {
            val ratio = i.toDouble() / 480
            val hr = when {
                ratio < 0.1 -> 85 + (ratio / 0.1 * 40).toInt()      // 워밍업 85→125
                ratio < 0.5 -> 125 + ((ratio - 0.1) / 0.4 * 35).toInt()  // 완만 125→160
                ratio < 0.8 -> 160 + ((ratio - 0.5) / 0.3 * 20).toInt()  // 가파름 160→180
                else -> 180 + ((ratio - 0.8) / 0.2 * 6).toInt()     // 최대 180→186
            }
            samples.add(hr + (-2..2).random())  // 약간의 노이즈
        }
        return samples
    }

    private fun sampleLevelDetails(): List<LevelDetailDto> = listOf(
        LevelDetailDto(1, 118, 158, 220.0, 1.55, 580, 14.8, 4.2, 180.0),
        LevelDetailDto(2, 132, 162, 225.0, 1.52, 590, 14.7, 4.5, 210.0),
        LevelDetailDto(3, 142, 164, 230.0, 1.50, 600, 14.8, 4.8, 230.0),
        LevelDetailDto(4, 152, 168, 238.0, 1.47, 610, 14.7, 5.2, 255.0),
        LevelDetailDto(5, 160, 170, 245.0, 1.44, 625, 15.0, 5.5, 275.0),
        LevelDetailDto(6, 168, 172, 255.0, 1.40, 640, 15.1, 5.9, 300.0),
        LevelDetailDto(7, 176, 174, 268.0, 1.36, 660, 15.2, 6.3, 320.0),
        LevelDetailDto(8, 184, 170, 280.0, 1.30, 690, 15.3, 6.8, 345.0),
    )
}
