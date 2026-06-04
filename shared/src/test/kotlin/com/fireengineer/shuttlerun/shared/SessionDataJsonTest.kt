package com.fireengineer.shuttlerun.shared

import org.json.JSONObject
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * SessionData.toJson() 스냅샷 테스트.
 * Wave 1 리팩토링(MutableList→List 등) 전 회귀 방어선.
 * JSON 구조(키 존재 + 타입)를 검증하여 폰 파서 호환성을 보장.
 */
class SessionDataJsonTest {

    private fun createFullSession(): SessionData = SessionData(
        schemaVersion = 2,
        sessionId = "test-session-001",
        timestamp = 1712500000000L,
        gender = "MALE",
        age = 35,
        targetScore = 15,
        appVersion = "2.0.0",
        shuttleDistanceM = 20,
        quickStart = false,
        audioTarget = "watch",
        maxLevel = 7,
        maxRepInLevel = 5,
        totalReps = 55,
        totalDistanceM = 1100,
        totalTimeS = 360,
        rawScore = 12,
        finalScore = 15.2,
        vo2maxBeep = 42.5,
        hrSamples = mutableListOf(80, 95, 110, 130, 150, 165, 170),
        ibiSamples = mutableListOf(750, 631, 545, 461, 400, 363, 352),
        hrAvg = 128,
        hrMax = 172,
        recovery30s = 150,
        recovery60s = 135,
        hrvPreRmssd = 45.2,
        hrvPostRmssd = 22.1,
        turns = mutableListOf(
            TurnData(rep = 1, timeS = 9.0, turnTimeMs = 850, peakDecel = 12.5, cadenceSpm = 160),
            TurnData(rep = 2, timeS = 8.8, turnTimeMs = 820, peakDecel = 11.8, cadenceSpm = 162)
        ),
        cadenceByLevel = mutableListOf(155, 158, 162, 165, 168, 170, 172),
        skinTempStart = 33.5,
        skinTempEnd = 35.2,
        spo2Pre = 98,
        spo2Post = 95,
        bodyFatPct = 18.5,
        muscleMassKg = 62.0,
        shiftStatus = "off_duty",
        tempC = 22.0,
        humidityPct = 55,
        altitudeM = 45.0,
        sleepHours = 7.5,
        deepSleepPct = 22.0,
        restingHr = 62,
        readinessScore = 78,
        daysSinceLast = 3,
        rpe = 7,
        motivation = 4,
        muscleSoreness = 2,
        stress = 3,
        gaitMetrics = GaitMetrics(
            avgGctMs = 245.0, avgVerticalOscCm = 8.5, avgStrideLengthM = 1.2,
            asymmetryPct = 5.3, totalImpactLoad = 450.0, avgTurnEfficiencyMs = 820,
            gctFadePct = 8.5, strideFadePct = -3.2, cadenceFadePct = -2.1, peakImpactG = 6.8
        ),
        derivedMetrics = DerivedMetricsData(
            epocMl = 35.2, trimpScore = 85.0, runningPowerW = 280.0, peakPowerW = 420.0,
            fatigueIndex = 42.5, cardiacDriftPct = 8.3,
            runningEconomyFirst = 1.2, runningEconomyLast = 1.5,
            predictedMaxLevel = 8.2, caloriesKcal = 320.0,
            hrZoneDistribution = mutableListOf(5.0, 15.0, 30.0, 35.0, 15.0),
            altitudeCorrectionFactor = 1.003
        ),
        injuryRisk = InjuryRiskData(
            riskLevel = "MODERATE", totalAlerts = 3, highImpactCount = 1,
            asymmetryAlerts = 1, gctDriftAlerts = 1, stepInstabilityAlerts = 0,
            turnDecelAlerts = 0, cumulativeLoadAU = 520.0, peakImpactCorrectedG = 7.2,
            recoveryRecommendation = "48h rest recommended"
        ),
        levelDetails = mutableListOf(
            LevelDetail(level = 1, avgHr = 95, avgCadence = 155, avgGctMs = 240.0,
                avgStrideLengthM = 1.15, avgTurnEfficiencyMs = 850, runningEconomy = 1.1,
                avgImpactG = 5.2, powerW = 250.0),
            LevelDetail(level = 2, avgHr = 110, avgCadence = 158, avgGctMs = 242.0,
                avgStrideLengthM = 1.18, avgTurnEfficiencyMs = 830, runningEconomy = 1.15,
                avgImpactG = 5.5, powerW = 270.0)
        ),
        recoveryData = RecoveryData(
            peakHr = 172, hrAt30s = 150, hrAt60s = 135, hrr1 = 37,
            recoveryRating = "양호", recoveryCurve = (172 downTo 135).toList()
        ),
        fatigueData = FatigueData(
            type = "GRADUAL_FADE", description = "점진적 체력 저하",
            recommendation = "유산소 기초 강화", firstHalfHrRise = 40, secondHalfHrRise = 25
        ),
        predictionData = PredictionData(
            predictedMaxLevel = 8.2, confidence = 0.75, basedOnRecords = 5
        ),
        gaitConfidence = GaitConfidence(
            source = "wrist_imu",
            note = "Estimated from wrist-worn accelerometer. Not clinically validated.",
            gctConfidence = "moderate", strideConfidence = "low",
            impactConfidence = "moderate", asymmetryConfidence = "low"
        ),
        trainingMode = "REPEAT_ROUNDS",
        roundDetails = mutableListOf(
            RoundDetail(roundNumber = 1, maxLevel = 7, maxRep = 5, recoveryTimeS = 180,
                recoveryStartHr = 170, recoveryEndHr = 120, decelerationGrade = "B")
        )
    )

    // --- 최상위 키 구조 검증 ---

    @Test
    fun toJson_hasAllTopLevelKeys() {
        val json = JSONObject(createFullSession().toJson())
        val expectedKeys = listOf(
            "schema_version", "session_id", "timestamp", "type",
            "user", "config", "result", "hr", "accel",
            "body", "environment", "recovery", "subjective",
            "gait", "derived", "injury_risk", "recovery_tracking",
            "fatigue", "prediction", "gait_confidence",
            "training", "level_details"
        )
        expectedKeys.forEach { key ->
            assertTrue(json.has(key), "Missing top-level key: $key")
        }
    }

    @Test
    fun toJson_trainingOmittedWhenEmpty() {
        val session = SessionData(trainingMode = "")
        val json = JSONObject(session.toJson())
        assertFalse(json.has("training"), "training should be absent when mode is empty")
    }

    // --- user 섹션 ---

    @Test
    fun toJson_userSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("user")
        assertEquals("MALE", json.getString("gender"))
        assertEquals(35, json.getInt("age"))
        assertEquals(15, json.getInt("target_score"))
        assertEquals("2.0.0", json.getString("app_version"))
    }

    // --- result 섹션 ---

    @Test
    fun toJson_resultSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("result")
        assertEquals(7, json.getInt("max_level"))
        assertEquals(55, json.getInt("total_reps"))
        assertEquals(1100, json.getInt("total_distance_m"))
        assertEquals(360, json.getInt("total_time_s"))
        assertEquals(12, json.getInt("raw_score"))
        assertEquals(15.2, json.getDouble("final_score"), 0.01)
        assertEquals(42.5, json.getDouble("vo2max_beep"), 0.01)
    }

    // --- hr 섹션 ---

    @Test
    fun toJson_hrSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("hr")
        assertEquals(7, json.getJSONArray("samples").length())
        assertEquals(7, json.getJSONArray("ibi_ms").length())
        assertEquals(128, json.getInt("avg"))
        assertEquals(172, json.getInt("max"))
    }

    // --- accel 섹션 ---

    @Test
    fun toJson_accelSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("accel")
        val turns = json.getJSONArray("turns")
        assertEquals(2, turns.length())
        assertEquals(1, turns.getJSONObject(0).getInt("rep"))
        assertEquals(850, turns.getJSONObject(0).getInt("turn_time_ms"))
        assertEquals(7, json.getJSONArray("cadence_by_level").length())
    }

    // --- gait 섹션 ---

    @Test
    fun toJson_gaitSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("gait")
        val expectedKeys = listOf(
            "avg_gct_ms", "avg_vertical_osc_cm", "avg_stride_length_m",
            "asymmetry_pct", "total_impact_load", "avg_turn_efficiency_ms",
            "gct_fade_pct", "stride_fade_pct", "cadence_fade_pct", "peak_impact_g"
        )
        expectedKeys.forEach { assertTrue(json.has(it), "gait missing: $it") }
        assertEquals(245.0, json.getDouble("avg_gct_ms"), 0.01)
    }

    // --- derived 섹션 ---

    @Test
    fun toJson_derivedSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("derived")
        val expectedKeys = listOf(
            "epoc_ml", "trimp", "running_power_w", "peak_power_w",
            "fatigue_index", "cardiac_drift_pct", "running_economy_first",
            "running_economy_last", "predicted_max_level", "calories_kcal",
            "hr_zone_distribution", "altitude_correction"
        )
        expectedKeys.forEach { assertTrue(json.has(it), "derived missing: $it") }
        assertEquals(5, json.getJSONArray("hr_zone_distribution").length())
    }

    // --- injury_risk 섹션 ---

    @Test
    fun toJson_injuryRiskSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("injury_risk")
        assertEquals("MODERATE", json.getString("risk_level"))
        assertEquals(3, json.getInt("total_alerts"))
        assertTrue(json.has("cumulative_load_au"))
        assertTrue(json.has("peak_impact_corrected_g"))
    }

    // --- recovery_tracking 섹션 ---

    @Test
    fun toJson_recoveryTrackingSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("recovery_tracking")
        assertEquals(172, json.getInt("peak_hr"))
        assertEquals(37, json.getInt("hrr1"))
        assertTrue(json.getJSONArray("recovery_curve").length() > 0)
    }

    // --- training 섹션 ---

    @Test
    fun toJson_trainingSection() {
        val json = JSONObject(createFullSession().toJson()).getJSONObject("training")
        assertEquals("REPEAT_ROUNDS", json.getString("mode"))
        val rounds = json.getJSONArray("rounds")
        assertEquals(1, rounds.length())
        assertEquals(7, rounds.getJSONObject(0).getInt("max_level"))
        assertEquals("B", rounds.getJSONObject(0).getString("deceleration_grade"))
    }

    // --- level_details 섹션 ---

    @Test
    fun toJson_levelDetailsSection() {
        val json = JSONObject(createFullSession().toJson())
        val levels = json.getJSONArray("level_details")
        assertEquals(2, levels.length())
        val l1 = levels.getJSONObject(0)
        assertEquals(1, l1.getInt("level"))
        assertEquals(95, l1.getInt("avg_hr"))
        assertTrue(l1.has("power_w"))
    }

    // --- 기본값 세션 (빈 데이터) ---

    @Test
    fun toJson_defaultSession_producesValidJson() {
        val json = JSONObject(SessionData().toJson())
        assertEquals(2, json.getInt("schema_version"))
        assertEquals("beep_test", json.getString("type"))
        assertEquals(0, json.getJSONObject("hr").getJSONArray("samples").length())
        assertEquals(0, json.getJSONObject("accel").getJSONArray("turns").length())
        assertFalse(json.has("training"), "empty training mode should not produce training key")
    }

    // --- 라운드트립: 값 정확성 ---

    @Test
    fun toJson_roundtripValueAccuracy() {
        val session = createFullSession()
        val json = JSONObject(session.toJson())

        // 스칼라 값
        assertEquals(session.schemaVersion, json.getInt("schema_version"))
        assertEquals(session.sessionId, json.getString("session_id"))

        // 중첩 값
        val result = json.getJSONObject("result")
        assertEquals(session.finalScore, result.getDouble("final_score"), 0.001)
        assertEquals(session.vo2maxBeep, result.getDouble("vo2max_beep"), 0.001)

        // 배열 값
        val hrSamples = json.getJSONObject("hr").getJSONArray("samples")
        assertEquals(session.hrSamples.size, hrSamples.length())
        for (i in session.hrSamples.indices) {
            assertEquals(session.hrSamples[i], hrSamples.getInt(i))
        }
    }
}
