package com.fireengineer.shuttlerun.analysis

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import kotlin.math.roundToInt

/**
 * CB Fatigue Index (CBFI) — 복합 피로도 0-100.
 *
 * 세 가지 과학적 근거 기반:
 *
 * 1. 기계적 부하 (40%):
 *    GRF 정규화 원리 — 가속도 × 체중 = 실제 관절 부하
 *    출처: Mullineaux et al., J Biomech, 2006 (PubMed 23348130)
 *    Catapult PlayerLoad 방식에 체중 반영 추가
 *
 * 2. 심혈관 부하 (40%):
 *    TRIMP (Training Impulse) — HR 기반 내적 부하
 *    출처: Banister, 1991; Stagno et al., 2007
 *    이미 DerivedMetrics.trimpScore로 산출됨
 *
 * 3. 회복 결핍 (20%):
 *    HRV + 안정시HR + 수면 복합
 *    출처: Plews et al., 2013 (HRV-guided training)
 *    Health Connect ConditionScore 활용
 *
 * ACWR (Acute:Chronic Workload Ratio):
 *    7일 부하 / 28일 평균
 *    출처: Gabbett, Br J Sports Med, 2016
 *    0.8~1.3 안전, 1.3~1.5 주의, ≥1.5 위험 (OR 2.3~3.0)
 *    ⚠ 참고지표 — Impellizzeri & Tenan (2020)은 ACWR의 수학적 커플링/허위상관
 *      문제를 지적했다. 부상 예측의 단정 근거로 쓰지 말고 보조 신호로만 사용.
 */
class FatigueScorer(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("fatigue_data", Context.MODE_PRIVATE)

    // === Session CBFI Calculation ===

    /**
     * Calculate CB Fatigue Index for a single session.
     *
     * @param cumulativeLoadAU Raw accelerometer cumulative load (from InjuryPreventionEngine)
     * @param bodyWeightKg User body weight
     * @param trimpScore TRIMP from DerivedMetrics
     * @param conditionScore 0-100 readiness (from HealthConnectManager, 50 if unavailable)
     * @return CBFI 0-100
     *
     * ⚠ KNOWN ISSUE(audit 2026-06-03): cumulativeLoadAU는 걸음 수(=시간)에 비례하는 raw 누적합이라
     * 완주 세션이면 MECHANICAL_MAX(1000)에 쉽게 도달 → mechanicalPct가 거의 항상 100%로 포화한다.
     * (InjuryPreventionEngine의 회복권고/과부하 알림은 '걸음당 평균충격'으로 정규화해 이미 수정했으나,
     *  CBFI의 기계적부하 입력은 아직 raw 누적합 그대로다.) 시간 무관 강도(걸음당 평균 g)로 바꾸려면
     * 실기기 캘리브레이션이 필요해 보류. 또한 CBFI는 손목 IMU + 기본 conditionScore=50 기반 거친 추정.
     */
    fun calculateSessionCBFI(
        cumulativeLoadAU: Double,
        bodyWeightKg: Int,
        trimpScore: Double,
        conditionScore: Int = 50
    ): Int {
        // 1. Mechanical load: accelerometer load × body weight normalization
        // Reference person: 70kg. Heavier = more joint stress per impact.
        val weightFactor = bodyWeightKg / REFERENCE_WEIGHT_KG
        val mechanicalLoad = (cumulativeLoadAU * weightFactor)
            .coerceIn(0.0, MECHANICAL_MAX)
        val mechanicalPct = (mechanicalLoad / MECHANICAL_MAX * 100).coerceIn(0.0, 100.0)

        // 2. Cardiovascular load: TRIMP normalized to 0-100
        val cardiovascularPct = (trimpScore / TRIMP_MAX * 100).coerceIn(0.0, 100.0)

        // 3. Recovery deficit: inverse of condition score
        val recoveryDeficitPct = (100 - conditionScore).coerceIn(0, 100).toDouble()

        // Weighted composite
        val cbfi = (mechanicalPct * WEIGHT_MECHANICAL
                + cardiovascularPct * WEIGHT_CARDIOVASCULAR
                + recoveryDeficitPct * WEIGHT_RECOVERY)

        val result = cbfi.roundToInt().coerceIn(0, 100)

        Log.d(TAG, "CBFI=$result (mech=${mechanicalPct.toInt()}% cardio=${cardiovascularPct.toInt()}% recovery=${recoveryDeficitPct.toInt()}%)")
        return result
    }

    // === Daily CBFI History (for ACWR) ===

    /** Record today's session CBFI */
    fun recordDailyCBFI(cbfi: Int) {
        val history = getDailyHistory().toMutableList()
        val today = daysSinceEpoch()

        // Add or update today's entry (sum if multiple sessions)
        val existingIndex = history.indexOfFirst { it.first == today }
        if (existingIndex >= 0) {
            val existing = history[existingIndex]
            history[existingIndex] = existing.first to (existing.second + cbfi)
        } else {
            history.add(today to cbfi)
        }

        // Keep only last 35 days (28 + buffer)
        val cutoff = today - 35
        history.removeAll { it.first < cutoff }

        saveDailyHistory(history)
    }

    /**
     * ACWR (Acute:Chronic Workload Ratio).
     *
     * Gabbett 2016: 7-day load / 28-day average
     * Safe: 0.8-1.3, Caution: 1.3-1.5, Danger: ≥1.5
     */
    fun calculateACWR(): Double {
        val history = getDailyHistory()
        if (history.isEmpty()) return 0.0
        val today = daysSinceEpoch()

        // WHY(audit 2026-06-03): 이전엔 chronic을 무조건 /4.0(4주 보유 가정)로 나눠서,
        // 데이터가 28일 미만인 신규 사용자에게 ACWR이 ~4.0으로 부풀려져 거짓 "고위험"이 떴음.
        // 14일 미만은 계산 보류(0.0 = INSUFFICIENT_DATA), 14~28일은 실제 보유 주수로 정규화한다.
        val earliestDay = history.minOf { it.first }
        val daysOfData = today - earliestDay + 1
        if (daysOfData < MIN_DAYS_FOR_ACWR) return 0.0

        val acute = history
            .filter { it.first > today - 7 }
            .sumOf { it.second }

        val chronic = history
            .filter { it.first > today - 28 }
            .sumOf { it.second }

        val chronicWindowDays = minOf(daysOfData, 28)
        val chronicAvg = if (chronicWindowDays > 0) chronic / (chronicWindowDays / 7.0) else 0.0

        return if (chronicAvg > 0) acute / chronicAvg else 0.0
    }

    /** Get ACWR risk level */
    fun getACWRRisk(): ACWRRisk {
        val acwr = calculateACWR()
        return when {
            acwr < 0.1 -> ACWRRisk.INSUFFICIENT_DATA
            acwr < 0.8 -> ACWRRisk.UNDERTRAINING
            acwr <= 1.3 -> ACWRRisk.SAFE
            acwr <= 1.5 -> ACWRRisk.CAUTION
            else -> ACWRRisk.DANGER
        }
    }

    /** Get weekly fatigue summary for home screen */
    fun getWeeklySummary(): WeeklySummary {
        val history = getDailyHistory()
        val today = daysSinceEpoch()

        val weekTotal = history
            .filter { it.first > today - 7 }
            .sumOf { it.second }

        val acwr = calculateACWR()
        val risk = getACWRRisk()

        return WeeklySummary(
            weeklyFatigueTotal = weekTotal,
            acwr = acwr,
            risk = risk,
            recommendation = when (risk) {
                ACWRRisk.INSUFFICIENT_DATA -> "Data collecting (need 2+ weeks)"
                ACWRRisk.UNDERTRAINING -> "Training volume low. Safe to increase."
                ACWRRisk.SAFE -> "Good balance. Continue current load."
                ACWRRisk.CAUTION -> "Load spike detected. Consider lighter session."
                ACWRRisk.DANGER -> "High injury risk! Rest or very light activity only."
            }
        )
    }

    // === Persistence ===

    private fun getDailyHistory(): List<Pair<Int, Int>> {
        val json = prefs.getString("daily_cbfi", "[]") ?: "[]"
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val entry = arr.getJSONArray(i)
                entry.getInt(0) to entry.getInt(1)
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun saveDailyHistory(history: List<Pair<Int, Int>>) {
        val arr = JSONArray()
        history.forEach { (day, cbfi) ->
            val entry = JSONArray().put(day).put(cbfi)
            arr.put(entry)
        }
        prefs.edit().putString("daily_cbfi", arr.toString()).apply()
    }

    private fun daysSinceEpoch(): Int =
        (System.currentTimeMillis() / 86_400_000).toInt()

    // === Data Classes ===

    enum class ACWRRisk {
        INSUFFICIENT_DATA,
        UNDERTRAINING,
        SAFE,
        CAUTION,
        DANGER
    }

    data class WeeklySummary(
        val weeklyFatigueTotal: Int,
        val acwr: Double,
        val risk: ACWRRisk,
        val recommendation: String
    )

    companion object {
        private const val TAG = "FatigueScorer"

        // Weights (sum = 1.0)
        private const val WEIGHT_MECHANICAL = 0.40
        private const val WEIGHT_CARDIOVASCULAR = 0.40
        private const val WEIGHT_RECOVERY = 0.20

        // Normalization constants
        private const val REFERENCE_WEIGHT_KG = 70.0  // Reference person
        private const val MECHANICAL_MAX = 1000.0      // ~800 AU × 1.14 (80kg) ≈ max expected
        private const val TRIMP_MAX = 300.0            // High-intensity 30min session max

        // WHY(audit 2026-06-03): ACWR은 최소 2주 데이터가 있어야 의미. 그 전엔 계산 보류(거짓 위험 방지).
        private const val MIN_DAYS_FOR_ACWR = 14
    }
}
