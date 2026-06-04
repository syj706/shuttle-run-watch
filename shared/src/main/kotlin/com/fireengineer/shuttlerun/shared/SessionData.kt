package com.fireengineer.shuttlerun.shared

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

/**
 * 운동 세션 전체 데이터 — JSON 직렬화.
 * 워치에서 수집 → 폰으로 전송 → JSON 파일 저장.
 * PC에서 이 JSON을 읽어서 분석.
 */
data class SessionData(
    val schemaVersion: Int = 2,
    val sessionId: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),

    // 사용자 프로필 (PC 분석에서 점수 재계산용)
    val gender: String = "MALE",
    val age: Int = 30,
    val targetScore: Int = 10,
    val appVersion: String = "1.0.0",

    // 설정
    val shuttleDistanceM: Int = 20,
    val quickStart: Boolean = false,
    val audioTarget: String = "watch",

    // 결과
    val maxLevel: Int = 0,
    val maxRepInLevel: Int = 0,
    val totalReps: Int = 0,
    val totalDistanceM: Int = 0,
    val totalTimeS: Int = 0,
    val rawScore: Int = 0,
    val finalScore: Double = 0.0,
    val vo2maxBeep: Double = 0.0,

    // HR 시계열
    val hrSamples: MutableList<Int> = mutableListOf(),        // 1초 간격 BPM
    val ibiSamples: MutableList<Int> = mutableListOf(),       // R-R 간격 (ms)
    val hrAvg: Int = 0,
    val hrMax: Int = 0,
    val recovery30s: Int = 0,
    val recovery60s: Int = 0,
    val hrvPreRmssd: Double = 0.0,
    val hrvPostRmssd: Double = 0.0,

    // 가속도계 — 턴 상세 (매 회차)
    val turns: MutableList<TurnData> = mutableListOf(),
    val cadenceByLevel: MutableList<Int> = mutableListOf(),   // 단계별 평균 케이던스 (spm)

    // 신체
    val skinTempStart: Double = 0.0,
    val skinTempEnd: Double = 0.0,
    val spo2Pre: Int = 0,
    val spo2Post: Int = 0,
    val bodyFatPct: Double = 0.0,
    val muscleMassKg: Double = 0.0,

    // 환경
    val shiftStatus: String = "off_duty",  // "on_duty" / "off_duty"
    val tempC: Double = 0.0,
    val humidityPct: Int = 0,
    val altitudeM: Double = 0.0,

    // 회복 (전날 데이터)
    val sleepHours: Double = 0.0,
    val deepSleepPct: Double = 0.0,
    val restingHr: Int = 0,
    val readinessScore: Int = 0,
    val daysSinceLast: Int = 0,

    // 주관적
    val rpe: Int = 0,           // 운동자각도 1-10
    val motivation: Int = 0,    // 동기 1-5
    val muscleSoreness: Int = 0, // 근육통 1-5
    val stress: Int = 0,         // 스트레스 1-5

    // === Phase 2: 센서 융합 확장 ===

    // 보행 역학 (GaitAnalyzer 산출)
    val gaitMetrics: GaitMetrics = GaitMetrics(),

    // 파생 지표 (DerivedMetrics 산출)
    val derivedMetrics: DerivedMetricsData = DerivedMetricsData(),

    // 부상 위험 분석 (InjuryPreventionEngine 산출)
    val injuryRisk: InjuryRiskData = InjuryRiskData(),

    // 레벨별 상세 (per-level 시계열)
    val levelDetails: MutableList<LevelDetail> = mutableListOf(),

    // Recovery HR tracking
    val recoveryData: RecoveryData = RecoveryData(),

    // Fatigue analysis
    val fatigueData: FatigueData = FatigueData(),

    // Level prediction
    val predictionData: PredictionData = PredictionData(),

    // Gait confidence metadata
    val gaitConfidence: GaitConfidence = GaitConfidence(),

    // Training mode data
    val trainingMode: String = "",  // empty = official test
    val roundDetails: MutableList<RoundDetail> = mutableListOf()
)

/** 부상 위험 분석 데이터 */
data class InjuryRiskData(
    val riskLevel: String = "LOW",           // LOW / MODERATE / HIGH
    val totalAlerts: Int = 0,                // 총 경고 횟수
    val highImpactCount: Int = 0,            // 고충격 경고
    val asymmetryAlerts: Int = 0,            // 비대칭 경고
    val gctDriftAlerts: Int = 0,             // GCT 드리프트 경고
    val stepInstabilityAlerts: Int = 0,      // 스텝 불안정 경고
    val turnDecelAlerts: Int = 0,            // 턴 감속 이상 경고
    val cumulativeLoadAU: Double = 0.0,      // 누적 충격부하 (AU)
    val peakImpactCorrectedG: Double = 0.0,  // 보정된 최대 충격 (g)
    val recoveryRecommendation: String = ""  // 회복 권고
)

/** 보행 역학 데이터 (세션 전체 집계) */
data class GaitMetrics(
    val avgGctMs: Double = 0.0,             // 평균 지면접촉시간 (ms)
    val avgVerticalOscCm: Double = 0.0,     // 평균 수직진동 (cm)
    val avgStrideLengthM: Double = 0.0,     // 평균 보폭 (m)
    val asymmetryPct: Double = 0.0,         // 좌우 비대칭 (%)
    val totalImpactLoad: Double = 0.0,      // 누적 충격부하 (g·reps)
    val avgTurnEfficiencyMs: Int = 0,       // 평균 턴 효율 (ms) — 감속→회전→재가속
    val gctFadePct: Double = 0.0,           // GCT 페이드 (초반→후반 증가율 %)
    val strideFadePct: Double = 0.0,        // 보폭 페이드 (초반→후반 감소율 %)
    val cadenceFadePct: Double = 0.0,       // 케이던스 페이드 %
    val peakImpactG: Double = 0.0           // 최대 단일 충격 (g)
)

/** 파생 지표 (HR + IMU + 환경 복합) */
data class DerivedMetricsData(
    val epocMl: Double = 0.0,               // EPOC (ml O2/kg)
    val trimpScore: Double = 0.0,           // TRIMP 트레이닝 임펄스
    val runningPowerW: Double = 0.0,        // 평균 러닝파워 (W)
    val peakPowerW: Double = 0.0,           // 최대 러닝파워 (W)
    val fatigueIndex: Double = 0.0,         // 복합 피로지수 (0-100)
    val cardiacDriftPct: Double = 0.0,      // 심박 드리프트 (%)
    val runningEconomyFirst: Double = 0.0,  // 러닝이코노미 전반 (HR/speed)
    val runningEconomyLast: Double = 0.0,   // 러닝이코노미 후반
    val predictedMaxLevel: Double = 0.0,    // 실시간 예측 최대 레벨
    val caloriesKcal: Double = 0.0,         // 칼로리 소모 (kcal)
    val hrZoneDistribution: MutableList<Double> = mutableListOf(), // Zone1~5 체류비율 (%)
    // WHY(audit 2026-06-03): neuromuscularFatigueScore 제거 — fatigueIndex와 동일 값(중복 필드)이었음.
    val altitudeCorrectionFactor: Double = 1.0   // 고도 보정 계수
)

/** 레벨별 상세 데이터 */
data class LevelDetail(
    val level: Int,
    val avgHr: Int = 0,
    val avgCadence: Int = 0,
    val avgGctMs: Double = 0.0,
    val avgStrideLengthM: Double = 0.0,
    val avgTurnEfficiencyMs: Int = 0,
    val runningEconomy: Double = 0.0,       // HR / speed 비율
    val avgImpactG: Double = 0.0,
    val powerW: Double = 0.0
)

/** Recovery HR tracking data */
data class RecoveryData(
    val peakHr: Int = 0,
    val hrAt30s: Int = 0,
    val hrAt60s: Int = 0,
    val hrr1: Int = 0,           // 1-min recovery HR (peakHr - hrAt60s)
    val recoveryRating: String = "",  // 우수/양호/보통/미흡
    val recoveryCurve: List<Int> = emptyList()  // 60 samples, 1/sec
)

/** Fatigue analysis data */
data class FatigueData(
    val type: String = "UNKNOWN",      // GRADUAL_FADE / CLIFF_EDGE / UNKNOWN
    val description: String = "",
    val recommendation: String = "",
    val firstHalfHrRise: Int = 0,
    val secondHalfHrRise: Int = 0
)

/** Level prediction data */
data class PredictionData(
    val predictedMaxLevel: Double = 0.0,
    val confidence: Double = 0.0,      // 0-1
    val basedOnRecords: Int = 0        // number of past records used
)

/** Confidence metadata for gait metrics (wrist sensor limitation) */
data class GaitConfidence(
    val source: String = "wrist_imu",
    val note: String = "Estimated from wrist-worn accelerometer. Not clinically validated.",
    val gctConfidence: String = "moderate",      // low/moderate/high
    val strideConfidence: String = "low",
    val impactConfidence: String = "moderate",
    val asymmetryConfidence: String = "low"
)

/** Training round detail (for repeat rounds mode) */
data class RoundDetail(
    val roundNumber: Int = 0,
    val maxLevel: Int = 0,
    val maxRep: Int = 0,
    val recoveryTimeS: Int = 0,
    val recoveryStartHr: Int = 0,
    val recoveryEndHr: Int = 0,
    val decelerationGrade: String = ""
)

data class TurnData(
    val rep: Int,               // 회차 번호
    val timeS: Double,          // 이 회차 실제 소요시간 (초)
    val turnTimeMs: Int,        // 턴 소요시간 (ms)
    val peakDecel: Double,      // 최대 감속도 (m/s^2)
    val cadenceSpm: Int         // 이 회차 케이던스 (steps/min)
)

/** SessionData → JSON 문자열 */
fun SessionData.toJson(): String {
    val dateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())

    return JSONObject().apply {
        put("schema_version", schemaVersion)
        put("session_id", sessionId)
        put("timestamp", dateFormat.format(Date(timestamp)))
        put("type", "beep_test")

        put("user", JSONObject().apply {
            put("gender", gender)
            put("age", age)
            put("target_score", targetScore)
            put("app_version", appVersion)
        })

        put("config", JSONObject().apply {
            put("shuttle_distance_m", shuttleDistanceM)
            put("quick_start", quickStart)
            put("audio_target", audioTarget)
        })

        put("result", JSONObject().apply {
            put("max_level", maxLevel)
            put("max_rep_in_level", maxRepInLevel)
            put("total_reps", totalReps)
            put("total_distance_m", totalDistanceM)
            put("total_time_s", totalTimeS)
            put("raw_score", rawScore)
            put("final_score", finalScore)
            put("vo2max_beep", vo2maxBeep)
        })

        put("hr", JSONObject().apply {
            put("samples", JSONArray(hrSamples))
            put("ibi_ms", JSONArray(ibiSamples))
            put("avg", hrAvg)
            put("max", hrMax)
            put("recovery_30s", recovery30s)
            put("recovery_60s", recovery60s)
            put("hrv_pre_rmssd", hrvPreRmssd)
            put("hrv_post_rmssd", hrvPostRmssd)
        })

        put("accel", JSONObject().apply {
            put("turns", JSONArray().apply {
                turns.forEach { t ->
                    put(JSONObject().apply {
                        put("rep", t.rep)
                        put("time_s", t.timeS)
                        put("turn_time_ms", t.turnTimeMs)
                        put("peak_decel", t.peakDecel)
                        put("cadence_spm", t.cadenceSpm)
                    })
                }
            })
            put("cadence_by_level", JSONArray(cadenceByLevel))
        })

        put("body", JSONObject().apply {
            put("skin_temp_start", skinTempStart)
            put("skin_temp_end", skinTempEnd)
            put("spo2_pre", spo2Pre)
            put("spo2_post", spo2Post)
            put("body_fat_pct", bodyFatPct)
            put("muscle_mass_kg", muscleMassKg)
        })

        put("environment", JSONObject().apply {
            put("shift_status", shiftStatus)
            put("temp_c", tempC)
            put("humidity_pct", humidityPct)
            put("altitude_m", altitudeM)
        })

        put("recovery", JSONObject().apply {
            put("sleep_hours", sleepHours)
            put("deep_sleep_pct", deepSleepPct)
            put("resting_hr", restingHr)
            put("readiness_score", readinessScore)
            put("days_since_last", daysSinceLast)
        })

        put("subjective", JSONObject().apply {
            put("rpe", rpe)
            put("motivation", motivation)
            put("muscle_soreness", muscleSoreness)
            put("stress", stress)
        })

        put("gait", JSONObject().apply {
            put("avg_gct_ms", gaitMetrics.avgGctMs)
            put("avg_vertical_osc_cm", gaitMetrics.avgVerticalOscCm)
            put("avg_stride_length_m", gaitMetrics.avgStrideLengthM)
            put("asymmetry_pct", gaitMetrics.asymmetryPct)
            put("total_impact_load", gaitMetrics.totalImpactLoad)
            put("avg_turn_efficiency_ms", gaitMetrics.avgTurnEfficiencyMs)
            put("gct_fade_pct", gaitMetrics.gctFadePct)
            put("stride_fade_pct", gaitMetrics.strideFadePct)
            put("cadence_fade_pct", gaitMetrics.cadenceFadePct)
            put("peak_impact_g", gaitMetrics.peakImpactG)
        })

        put("derived", JSONObject().apply {
            put("epoc_ml", derivedMetrics.epocMl)
            put("trimp", derivedMetrics.trimpScore)
            put("running_power_w", derivedMetrics.runningPowerW)
            put("peak_power_w", derivedMetrics.peakPowerW)
            put("fatigue_index", derivedMetrics.fatigueIndex)
            put("cardiac_drift_pct", derivedMetrics.cardiacDriftPct)
            put("running_economy_first", derivedMetrics.runningEconomyFirst)
            put("running_economy_last", derivedMetrics.runningEconomyLast)
            put("predicted_max_level", derivedMetrics.predictedMaxLevel)
            put("calories_kcal", derivedMetrics.caloriesKcal)
            put("hr_zone_distribution", JSONArray(derivedMetrics.hrZoneDistribution))
            put("altitude_correction", derivedMetrics.altitudeCorrectionFactor)
        })

        put("injury_risk", JSONObject().apply {
            put("risk_level", injuryRisk.riskLevel)
            put("total_alerts", injuryRisk.totalAlerts)
            put("high_impact_count", injuryRisk.highImpactCount)
            put("asymmetry_alerts", injuryRisk.asymmetryAlerts)
            put("gct_drift_alerts", injuryRisk.gctDriftAlerts)
            put("step_instability_alerts", injuryRisk.stepInstabilityAlerts)
            put("turn_decel_alerts", injuryRisk.turnDecelAlerts)
            put("cumulative_load_au", injuryRisk.cumulativeLoadAU)
            put("peak_impact_corrected_g", injuryRisk.peakImpactCorrectedG)
            put("recovery_recommendation", injuryRisk.recoveryRecommendation)
        })

        put("recovery_tracking", JSONObject().apply {
            put("peak_hr", recoveryData.peakHr)
            put("hr_at_30s", recoveryData.hrAt30s)
            put("hr_at_60s", recoveryData.hrAt60s)
            put("hrr1", recoveryData.hrr1)
            put("recovery_rating", recoveryData.recoveryRating)
            put("recovery_curve", JSONArray(recoveryData.recoveryCurve))
        })

        put("fatigue", JSONObject().apply {
            put("type", fatigueData.type)
            put("description", fatigueData.description)
            put("recommendation", fatigueData.recommendation)
            put("first_half_hr_rise", fatigueData.firstHalfHrRise)
            put("second_half_hr_rise", fatigueData.secondHalfHrRise)
        })

        put("prediction", JSONObject().apply {
            put("predicted_max_level", predictionData.predictedMaxLevel)
            put("confidence", predictionData.confidence)
            put("based_on_records", predictionData.basedOnRecords)
        })

        put("gait_confidence", JSONObject().apply {
            put("source", gaitConfidence.source)
            put("note", gaitConfidence.note)
            put("gct_confidence", gaitConfidence.gctConfidence)
            put("stride_confidence", gaitConfidence.strideConfidence)
            put("impact_confidence", gaitConfidence.impactConfidence)
            put("asymmetry_confidence", gaitConfidence.asymmetryConfidence)
        })

        if (trainingMode.isNotEmpty()) {
            put("training", JSONObject().apply {
                put("mode", trainingMode)
                put("rounds", JSONArray().apply {
                    roundDetails.forEach { rd ->
                        put(JSONObject().apply {
                            put("round", rd.roundNumber)
                            put("max_level", rd.maxLevel)
                            put("max_rep", rd.maxRep)
                            put("recovery_time_s", rd.recoveryTimeS)
                            put("recovery_start_hr", rd.recoveryStartHr)
                            put("recovery_end_hr", rd.recoveryEndHr)
                            put("deceleration_grade", rd.decelerationGrade)
                        })
                    }
                })
            })
        }

        put("level_details", JSONArray().apply {
            levelDetails.forEach { ld ->
                put(JSONObject().apply {
                    put("level", ld.level)
                    put("avg_hr", ld.avgHr)
                    put("avg_cadence", ld.avgCadence)
                    put("avg_gct_ms", ld.avgGctMs)
                    put("avg_stride_length_m", ld.avgStrideLengthM)
                    put("avg_turn_efficiency_ms", ld.avgTurnEfficiencyMs)
                    put("running_economy", ld.runningEconomy)
                    put("avg_impact_g", ld.avgImpactG)
                    put("power_w", ld.powerW)
                })
            }
        })
    }.toString(2)
}

/** JSON byte array → SessionData 전송용 경로 */
object SessionPaths {
    const val SESSION_DATA = "/shuttle/session_data"  // 워치 → 폰 세션 데이터 전송
    const val SESSION_ACK  = "/shuttle/session_ack"   // 폰 → 워치 저장 확인
}
