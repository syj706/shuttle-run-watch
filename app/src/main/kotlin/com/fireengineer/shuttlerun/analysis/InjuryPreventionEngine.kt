package com.fireengineer.shuttlerun.analysis

import android.util.Log
import com.fireengineer.shuttlerun.shared.InjuryRiskData
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 실시간 부상 위험 감지 엔진 — StepDetector 이벤트 구독자.
 *
 * WHY(리팩토링): 이전 버전은 SensorHub.accelFlow를 직접 수집하여
 * GaitAnalyzer와 스텝 감지를 중복 구현했음. 이제 StepDetector 이벤트만 구독.
 *
 * 학술 근거:
 * - 경골 충격 >8g: Davis et al., Br J Sports Med, 2016
 * - 좌우 비대칭 >15%: Meardon et al., 2020
 * - 스텝 타이밍 CV >8%: 보행 불안정
 * - GCT 드리프트 >10%: 신경근 피로
 * - 턴 감속 >2σ: ACL 위험 (Hewett et al., 2005)
 */
class InjuryPreventionEngine(
    private val stepDetector: StepDetector,
    private val onAlert: (AlertType) -> Unit,
    // WHY(3.7): 손목→경골 보정팩터는 속도/착용위치별 1.8~3.5 (Dos'Santos 2018)
    private val wristToTibiaFactor: Float = DEFAULT_WRIST_TO_TIBIA
) {
    enum class AlertType {
        HIGH_IMPACT, ASYMMETRY_HIGH, FATIGUE_GCT_DRIFT,
        STEP_INSTABILITY, TURN_DECEL_SPIKE, CUMULATIVE_OVERLOAD
    }

    enum class RiskLevel { LOW, MODERATE, HIGH }

    private val _riskLevel = MutableStateFlow(RiskLevel.LOW)
    val riskLevel: StateFlow<RiskLevel> = _riskLevel.asStateFlow()

    // 충격 추적
    private var cumulativeLoad = 0.0
    private var peakImpactCorrected = 0.0
    // WHY(audit 2026-06-03): 누적합(cumulativeLoad)은 걸음 수(=시간)에 비례해 커져서
    // 완주만 해도 임계(700/800)를 넘어 "72h 회복"·과부하 알림이 항상 떴음(포화).
    // 걸음당 평균 보정충격(g)으로 정규화하면 시간과 무관한 '강도' 신호가 된다.
    private var totalStepCount = 0

    // 비대칭 (최근 N스텝)
    private val recentLeftPeaks = ArrayDeque<Float>(ASYMMETRY_WINDOW)
    private val recentRightPeaks = ArrayDeque<Float>(ASYMMETRY_WINDOW)

    // 스텝 타이밍 안정성
    private val recentStepIntervals = ArrayDeque<Long>(STEP_WINDOW)

    // GCT 드리프트
    private var baselineGctMs = 0.0
    private var baselineGctCount = 0
    private var recentGctSum = 0.0
    private var recentGctCount = 0

    // 턴 감속 통계
    private var turnDecelSum = 0.0
    private var turnDecelSumSq = 0.0
    private var turnDecelCount = 0
    private var lastTurnPeakAccel = 0f

    // 쿨다운
    private val alertCooldowns = mutableMapOf<AlertType, Long>()
    val alertHistory = mutableListOf<Pair<AlertType, Long>>()

    // WHY(v2.0.6): 분석 코드의 예외가 앱 전체를 죽이지 않도록 격리.
    // v2.0.5에서 ArrayDeque<Float>.average() NPE로 워치 앱 크래시 → 음원도 같이 끊긴 사례.
    private val handler = CoroutineExceptionHandler { _, e ->
        Log.e("InjuryEngine", "uncaught in coroutine: ${e.message}", e)
    }

    fun start(scope: CoroutineScope) {
        reset()

        // 스텝 이벤트 → 충격, 비대칭, 타이밍 안정성 체크
        scope.launch(handler) {
            stepDetector.stepEvents
                .catch { e -> Log.e("InjuryEngine", "stepEvents flow error: ${e.message}", e) }
                .collect { event -> runCatching { onStep(event) }.onFailure { Log.e("InjuryEngine", "onStep error: ${it.message}", it) } }
        }

        // GCT 이벤트 → 드리프트 체크
        scope.launch(handler) {
            stepDetector.gctEvents
                .catch { e -> Log.e("InjuryEngine", "gctEvents flow error: ${e.message}", e) }
                .collect { event -> runCatching { onGct(event) }.onFailure { Log.e("InjuryEngine", "onGct error: ${it.message}", it) } }
        }

        // 턴 이벤트 → 감속 스파이크 체크
        scope.launch(handler) {
            stepDetector.turnEvents
                .catch { e -> Log.e("InjuryEngine", "turnEvents flow error: ${e.message}", e) }
                .collect { runCatching { onTurn() }.onFailure { Log.e("InjuryEngine", "onTurn error: ${it.message}", it) } }
        }

        // 턴 직후 가속 피크 추적 (원시 가속도에서)
        scope.launch(handler) {
            stepDetector.accelSnapshots
                .catch { e -> Log.e("InjuryEngine", "accelSnapshots flow error: ${e.message}", e) }
                .collect { snap ->
                    runCatching {
                        if (stepDetector.isTurning && snap.magnitude > lastTurnPeakAccel) {
                            lastTurnPeakAccel = snap.magnitude
                        }
                    }.onFailure { Log.e("InjuryEngine", "accelSnapshots collect error: ${it.message}", it) }
                }
        }
    }

    fun reset() {
        cumulativeLoad = 0.0; peakImpactCorrected = 0.0; totalStepCount = 0
        recentLeftPeaks.clear(); recentRightPeaks.clear()
        recentStepIntervals.clear()
        baselineGctMs = 0.0; baselineGctCount = 0
        recentGctSum = 0.0; recentGctCount = 0
        turnDecelSum = 0.0; turnDecelSumSq = 0.0; turnDecelCount = 0
        lastTurnPeakAccel = 0f
        alertCooldowns.clear(); alertHistory.clear()
        consecutiveHarshBrakes = 0
        _riskLevel.value = RiskLevel.LOW
    }

    private fun onStep(event: StepDetector.StepEvent) {
        // 충격 (손목→경골 보정 ×2.5)
        val correctedG = (event.peakAccelMagnitude / 9.81f * wristToTibiaFactor).toDouble()
        cumulativeLoad += correctedG
        totalStepCount++
        if (correctedG > peakImpactCorrected) peakImpactCorrected = correctedG
        if (correctedG > IMPACT_WARNING_G) fireAlert(AlertType.HIGH_IMPACT)
        // WHY(audit 2026-06-03): 누적합이 아닌 '걸음당 평균 보정충격'이 높을 때만 과부하로 본다.
        // (raw 누적합은 오래 달리기만 해도 포화 → 시간 무관 강도로 전환). 충분한 걸음 이후에만 판정.
        if (totalStepCount >= OVERLOAD_MIN_STEPS && cumulativeLoad / totalStepCount > AVG_IMPACT_HIGH_G) {
            fireAlert(AlertType.CUMULATIVE_OVERLOAD)
        }

        // 비대칭
        if (event.totalSteps % 2 == 0) {
            recentLeftPeaks.addLast(event.peakAccelMagnitude)
            if (recentLeftPeaks.size > ASYMMETRY_WINDOW) recentLeftPeaks.removeFirst()
        } else {
            recentRightPeaks.addLast(event.peakAccelMagnitude)
            if (recentRightPeaks.size > ASYMMETRY_WINDOW) recentRightPeaks.removeFirst()
        }
        checkAsymmetry()

        // 스텝 타이밍 안정성
        if (event.intervalMs > 0) {
            recentStepIntervals.addLast(event.intervalMs)
            if (recentStepIntervals.size > STEP_WINDOW) recentStepIntervals.removeFirst()
            checkStepStability()
        }
    }

    private fun onGct(event: StepDetector.GctEvent) {
        if (baselineGctCount < BASELINE_SAMPLES) {
            baselineGctMs = (baselineGctMs * baselineGctCount + event.gctMs) / (baselineGctCount + 1)
            baselineGctCount++
        } else {
            recentGctSum += event.gctMs
            recentGctCount++
            if (recentGctCount >= 20 && baselineGctMs > 0) {
                val drift = (recentGctSum / recentGctCount - baselineGctMs) / baselineGctMs * 100.0
                if (drift > GCT_DRIFT_THRESHOLD_PCT) fireAlert(AlertType.FATIGUE_GCT_DRIFT)
                recentGctSum = 0.0; recentGctCount = 0
            }
        }
    }

    private fun onTurn() {
        if (lastTurnPeakAccel > 0) {
            val decelG = lastTurnPeakAccel / 9.81f
            turnDecelSum += decelG; turnDecelSumSq += decelG * decelG; turnDecelCount++
            if (turnDecelCount >= TURN_DECEL_MIN_SAMPLES) {
                val mean = turnDecelSum / turnDecelCount
                val variance = (turnDecelSumSq / turnDecelCount) - (mean * mean)
                val sd = if (variance > 0) sqrt(variance.toDouble()) else 0.0
                if (decelG > mean + 2 * sd && sd > 0.1) fireAlert(AlertType.TURN_DECEL_SPIKE)
            }
        }
        lastTurnPeakAccel = 0f
    }

    private fun checkAsymmetry() {
        if (recentLeftPeaks.size < ASYMMETRY_MIN_SAMPLES || recentRightPeaks.size < ASYMMETRY_MIN_SAMPLES) return
        // WHY(v2.0.6): ArrayDeque + average() + R8 minify에서 NPE (Number.floatValue() on null) 발생.
        // toList()로 즉시 스냅샷 → element boxing 안전화 + 동시 수정 race 차단.
        // 추가로 빈 리스트 + NaN 가드.
        val leftSnapshot = recentLeftPeaks.toList()
        val rightSnapshot = recentRightPeaks.toList()
        if (leftSnapshot.isEmpty() || rightSnapshot.isEmpty()) return
        val leftAvg = leftSnapshot.average()
        val rightAvg = rightSnapshot.average()
        if (leftAvg.isNaN() || rightAvg.isNaN()) return
        val maxAvg = maxOf(leftAvg, rightAvg)
        if (maxAvg > 0 && abs(leftAvg - rightAvg) / maxAvg * 100.0 > ASYMMETRY_THRESHOLD_PCT) {
            fireAlert(AlertType.ASYMMETRY_HIGH)
        }
    }

    private fun checkStepStability() {
        if (recentStepIntervals.size < STEP_CV_MIN_SAMPLES) return
        // WHY(v2.0.6): 같은 race 패턴 — toList() 스냅샷
        val snapshot = recentStepIntervals.toList()
        if (snapshot.isEmpty()) return
        val mean = snapshot.average()
        if (mean.isNaN()) return
        val variance = snapshot.map { (it - mean) * (it - mean) }.average()
        val cv = if (mean > 0) sqrt(variance) / mean * 100.0 else 0.0
        if (cv > STEP_CV_THRESHOLD_PCT) fireAlert(AlertType.STEP_INSTABILITY)
    }

    private fun fireAlert(type: AlertType) {
        val now = System.currentTimeMillis()
        if (now - (alertCooldowns[type] ?: 0L) < ALERT_COOLDOWN_MS) return
        alertCooldowns[type] = now
        alertHistory.add(type to now)
        if (alertHistory.size > MAX_ALERT_HISTORY) alertHistory.removeFirst()
        onAlert(type)
        updateRiskLevel()
        Log.d(TAG, "Injury alert: $type (total ${alertHistory.size})")
    }

    private fun updateRiskLevel() {
        val recent = alertHistory.count { System.currentTimeMillis() - it.second < 120_000 }
        _riskLevel.value = when {
            recent >= 3 -> RiskLevel.HIGH
            recent >= 1 -> RiskLevel.MODERATE
            else -> RiskLevel.LOW
        }
    }

    fun computeInjuryRiskData(): InjuryRiskData = InjuryRiskData(
        riskLevel = _riskLevel.value.name,
        totalAlerts = alertHistory.size,
        highImpactCount = alertHistory.count { it.first == AlertType.HIGH_IMPACT },
        asymmetryAlerts = alertHistory.count { it.first == AlertType.ASYMMETRY_HIGH },
        gctDriftAlerts = alertHistory.count { it.first == AlertType.FATIGUE_GCT_DRIFT },
        stepInstabilityAlerts = alertHistory.count { it.first == AlertType.STEP_INSTABILITY },
        turnDecelAlerts = alertHistory.count { it.first == AlertType.TURN_DECEL_SPIKE },
        cumulativeLoadAU = cumulativeLoad,
        peakImpactCorrectedG = peakImpactCorrected,
        // WHY(audit 2026-06-03): 손목 IMU 기반 거친 추정(임상 미검증·임계 미보정) → 'rough estimate' 명시.
        // 누적합 임계(700/400)는 완주만 해도 포화했으므로 폐기 → 위험도(알림 패턴)+걸음당 평균충격으로 판정.
        recoveryRecommendation = run {
            val avgImpactPerStepG = if (totalStepCount > 0) cumulativeLoad / totalStepCount else 0.0
            when {
                _riskLevel.value == RiskLevel.HIGH ->
                    "Rough wrist estimate: high strain. 48-72h recovery + eccentric calf protocol + lower-body stretching."
                _riskLevel.value == RiskLevel.MODERATE || avgImpactPerStepG > AVG_IMPACT_HIGH_G ->
                    "Rough wrist estimate: moderate strain. 24-48h, light recovery jogging."
                else ->
                    "Normal range (rough wrist estimate). Standard stretching sufficient."
            }
        }
    )

    /** Grade deceleration quality: A (smooth) to D (dangerous) */
    fun computeDecelerationGrade(): String {
        if (turnDecelCount < 3) return "N/A"
        val mean = turnDecelSum / turnDecelCount
        val variance = (turnDecelSumSq / turnDecelCount) - (mean * mean)
        val sd = if (variance > 0) sqrt(variance) else 0.0
        val lastDecel = lastTurnPeakAccel / 9.81f

        return when {
            lastDecel < mean -> "A"              // Below average = smooth
            lastDecel < mean + sd -> "B"         // Within 1σ = normal
            lastDecel < mean + 2 * sd -> "C"     // 1-2σ = harsh braking
            else -> "D"                           // >2σ = dangerous
        }
    }

    /** Count of consecutive harsh brakes (C or D grade) */
    private var consecutiveHarshBrakes = 0

    fun checkDecelerationPattern() {
        val grade = computeDecelerationGrade()
        if (grade == "C" || grade == "D") {
            consecutiveHarshBrakes++
            if (consecutiveHarshBrakes >= 3) {
                fireAlert(AlertType.TURN_DECEL_SPIKE)
                consecutiveHarshBrakes = 0
            }
        } else {
            consecutiveHarshBrakes = 0
        }
    }

    companion object {
        private const val TAG = "InjuryPrevention"
        const val DEFAULT_WRIST_TO_TIBIA = 2.5f
        private const val IMPACT_WARNING_G = 8.0
        // WHY(audit 2026-06-03): 누적합 임계(CUMULATIVE_LOAD_LIMIT 800/700/400) 폐기 — 시간 비례 포화.
        // 대신 '걸음당 평균 보정충격(g)'이 충분한 걸음 이후에도 높으면 과부하로 판정.
        // ⚠ 두 값 모두 손목 IMU 기반 미보정 휴리스틱(실측 캘리브레이션 없음). 보조 신호로만 사용.
        private const val AVG_IMPACT_HIGH_G = 7.0
        private const val OVERLOAD_MIN_STEPS = 100
        private const val ASYMMETRY_WINDOW = 20
        private const val ASYMMETRY_MIN_SAMPLES = 10
        private const val ASYMMETRY_THRESHOLD_PCT = 15.0
        private const val STEP_WINDOW = 20
        private const val STEP_CV_MIN_SAMPLES = 10
        private const val STEP_CV_THRESHOLD_PCT = 8.0
        private const val BASELINE_SAMPLES = 20
        private const val GCT_DRIFT_THRESHOLD_PCT = 10.0
        private const val TURN_DECEL_MIN_SAMPLES = 5
        private const val ALERT_COOLDOWN_MS = 30_000L
        private const val MAX_ALERT_HISTORY = 200
    }
}
