package com.fireengineer.shuttlerun.analysis

import android.util.Log
import com.fireengineer.shuttlerun.shared.GaitMetrics
import com.fireengineer.shuttlerun.shared.LevelDetail
import com.fireengineer.shuttlerun.shared.ShuttleRunStages
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 보행 역학 분석기 — StepDetector 이벤트 구독자.
 *
 * WHY(리팩토링): 이전 버전은 SensorHub.accelFlow를 직접 수집하여
 * InjuryPreventionEngine과 스텝/턴 감지를 각각 구현했음 (코드 중복 + CPU 낭비).
 * 이제 StepDetector가 감지를 전담하고, GaitAnalyzer는 통계 집계만 한다.
 *
 * 수집 지표: GCT, 수직진동, 보폭, 비대칭, 충격, 턴효율, 페이드%
 */
class GaitAnalyzer(
    private val stepDetector: StepDetector,
    private val shuttleDistanceM: Int = 20
) {
    // 공개 카운터 (DebugScreen용) — StepDetector에서 직접 노출
    val stepCountFlow: StateFlow<Int> get() = stepDetector.stepCount
    val turnCountFlow: StateFlow<Int> get() = stepDetector.turnCount

    // === GCT — 러닝 통계 ===
    private val gctStats = RunningStats()
    private val gctFirstHalf = RunningStats()
    private val gctSecondHalf = RunningStats()
    private var isSecondHalf = false

    // === 수직진동 ===
    private var verticalVelocity = 0.0
    private var verticalDisplacement = 0.0
    private var maxDisplacementInStep = 0.0
    private val vertOscStats = RunningStats()

    // === 비대칭 ===
    private var positiveSwingPeak = 0f
    private var negativeSwingPeak = 0f
    private val leftSwingStats = RunningStats()
    private val rightSwingStats = RunningStats()

    // === 충격 ===
    private val impactStats = RunningStats()
    private var peakImpactG = 0.0

    // === 턴 효율 ===
    private val turnStats = RunningStats()

    // === 레벨별 집계 ===
    private var currentLevel = 1
    private var currentRep = 0
    private var repStepCount = 0
    private val levelGctStats = mutableMapOf<Int, RunningStats>()
    private val levelStrideStats = mutableMapOf<Int, RunningStats>()
    private val levelImpactStats = mutableMapOf<Int, RunningStats>()
    private val levelTurnStats = mutableMapOf<Int, RunningStats>()
    private val levelCadences = mutableMapOf<Int, MutableList<Int>>()
    private val levelHrSamples = mutableMapOf<Int, MutableList<Int>>()

    // 페이드용 전반/후반
    private val cadenceFirstHalf = RunningStats()
    private val cadenceSecondHalf = RunningStats()
    private val strideFirstHalf = RunningStats()
    private val strideSecondHalf = RunningStats()

    private var lastSampleNs = 0L

    // WHY(v2.0.6): collect 람다 안 예외가 앱 크래시로 번지지 않도록 격리
    private val handler = CoroutineExceptionHandler { _, e ->
        Log.e("GaitAnalyzer", "uncaught: ${e.message}", e)
    }

    /** StepDetector 이벤트를 구독하여 통계 집계 시작 */
    fun start(scope: CoroutineScope) {
        reset()

        // 스텝 이벤트 → 충격, 비대칭, 수직진동 기록
        scope.launch(handler) {
            stepDetector.stepEvents
                .catch { e -> Log.e("GaitAnalyzer", "stepEvents flow: ${e.message}", e) }
                .collect { event -> runCatching { onStep(event) }.onFailure { Log.e("GaitAnalyzer", "onStep: ${it.message}", it) } }
        }

        // 턴 이벤트 → 턴 효율 기록
        scope.launch(handler) {
            stepDetector.turnEvents
                .catch { e -> Log.e("GaitAnalyzer", "turnEvents flow: ${e.message}", e) }
                .collect { event ->
                    runCatching {
                        turnStats.add(event.durationMs.toDouble())
                        levelTurnStats.getOrPut(currentLevel) { RunningStats() }.add(event.durationMs.toDouble())
                    }.onFailure { Log.e("GaitAnalyzer", "turnEvents collect: ${it.message}", it) }
                }
        }

        // GCT 이벤트 → GCT 통계
        scope.launch(handler) {
            stepDetector.gctEvents
                .catch { e -> Log.e("GaitAnalyzer", "gctEvents flow: ${e.message}", e) }
                .collect { event ->
                    runCatching {
                        gctStats.add(event.gctMs)
                        levelGctStats.getOrPut(currentLevel) { RunningStats() }.add(event.gctMs)
                        if (isSecondHalf) gctSecondHalf.add(event.gctMs) else gctFirstHalf.add(event.gctMs)
                    }.onFailure { Log.e("GaitAnalyzer", "gctEvents collect: ${it.message}", it) }
                }
        }

        // 원시 가속도 → 수직진동, 비대칭 피크 추적
        scope.launch(handler) {
            stepDetector.accelSnapshots
                .catch { e -> Log.e("GaitAnalyzer", "accelSnapshots flow: ${e.message}", e) }
                .collect { snap -> runCatching { processAccelSnapshot(snap) }.onFailure { Log.e("GaitAnalyzer", "accelSnapshot: ${it.message}", it) } }
        }
    }

    fun reset() {
        gctStats.reset(); gctFirstHalf.reset(); gctSecondHalf.reset()
        vertOscStats.reset()
        leftSwingStats.reset(); rightSwingStats.reset()
        impactStats.reset(); peakImpactG = 0.0
        turnStats.reset()
        levelGctStats.clear(); levelStrideStats.clear()
        levelImpactStats.clear(); levelTurnStats.clear()
        levelCadences.clear(); levelHrSamples.clear()
        cadenceFirstHalf.reset(); cadenceSecondHalf.reset()
        strideFirstHalf.reset(); strideSecondHalf.reset()
        currentLevel = 1; currentRep = 0; repStepCount = 0
        isSecondHalf = false
        verticalVelocity = 0.0; verticalDisplacement = 0.0
        maxDisplacementInStep = 0.0
        positiveSwingPeak = 0f; negativeSwingPeak = 0f
        lastSampleNs = 0L
    }

    private fun onStep(event: StepDetector.StepEvent) {
        repStepCount++

        // 충격
        val impactG = (event.peakAccelMagnitude / 9.81f).toDouble()
        impactStats.add(impactG)
        levelImpactStats.getOrPut(currentLevel) { RunningStats() }.add(impactG)
        if (impactG > peakImpactG) peakImpactG = impactG

        // 수직진동 (스텝 경계에서 최대값 기록 후 리셋)
        if (maxDisplacementInStep > 0.5) {
            vertOscStats.add(maxDisplacementInStep)
        }
        maxDisplacementInStep = 0.0

        // 비대칭 (좌우 교대)
        val swingAmp = abs(positiveSwingPeak - negativeSwingPeak).toDouble()
        if (event.totalSteps % 2 == 0) leftSwingStats.add(swingAmp) else rightSwingStats.add(swingAmp)
        positiveSwingPeak = 0f; negativeSwingPeak = 0f
    }

    private fun processAccelSnapshot(snap: StepDetector.AccelSnapshot) {
        val dt = if (lastSampleNs > 0) {
            (snap.timestampNs - lastSampleNs) / 1_000_000_000.0
        } else 0.02
        lastSampleNs = snap.timestampNs

        // 수직진동 (Z축 이중적분 + 하이패스)
        verticalVelocity = verticalVelocity * HIGH_PASS_DECAY + snap.z * dt
        verticalDisplacement = verticalDisplacement * HIGH_PASS_DECAY + verticalVelocity * dt
        val dispCm = abs(verticalDisplacement) * 100.0
        if (dispCm > maxDisplacementInStep) maxDisplacementInStep = dispCm

        // 비대칭 피크
        if (snap.x > positiveSwingPeak) positiveSwingPeak = snap.x
        if (snap.x < negativeSwingPeak) negativeSwingPeak = snap.x
    }

    /** 레벨/회차 변경 알림 */
    fun onRepChange(rep: Int, level: Int) {
        if (repStepCount > 0 && currentRep > 0) {
            val strideLength = shuttleDistanceM.toDouble() / repStepCount
            levelStrideStats.getOrPut(currentLevel) { RunningStats() }.add(strideLength)
            if (isSecondHalf) strideSecondHalf.add(strideLength) else strideFirstHalf.add(strideLength)
        }

        // 케이던스 (스텝 이벤트의 intervalMs 기반)
        // repStepCount / repDuration 으로 계산은 SessionCollector에서 처리

        currentLevel = level
        currentRep = rep
        repStepCount = 0
    }

    fun markSecondHalf() { isSecondHalf = true }

    fun addHrSample(hr: Int) {
        if (hr > 0) levelHrSamples.getOrPut(currentLevel) { mutableListOf() }.add(hr)
    }

    fun addCadence(level: Int, cadence: Int) {
        levelCadences.getOrPut(level) { mutableListOf() }.add(cadence)
        if (isSecondHalf) cadenceSecondHalf.add(cadence.toDouble()) else cadenceFirstHalf.add(cadence.toDouble())
    }

    // === 결과 산출 ===

    fun computeGaitMetrics(): GaitMetrics {
        val leftAvg = leftSwingStats.mean()
        val rightAvg = rightSwingStats.mean()
        val maxSwing = maxOf(leftAvg, rightAvg)
        val asymmetry = if (maxSwing > 0) abs(leftAvg - rightAvg) / maxSwing * 100.0 else 0.0

        return GaitMetrics(
            avgGctMs = gctStats.mean(),
            avgVerticalOscCm = vertOscStats.mean(),
            avgStrideLengthM = levelStrideStats.values.let { stats ->
                if (stats.isEmpty()) 0.0 else stats.sumOf { it.sum } / stats.sumOf { it.count }.coerceAtLeast(1)
            },
            asymmetryPct = asymmetry,
            totalImpactLoad = impactStats.sum,
            avgTurnEfficiencyMs = turnStats.mean().toInt(),
            gctFadePct = computeFade(gctFirstHalf, gctSecondHalf, increasing = true),
            strideFadePct = computeFade(strideFirstHalf, strideSecondHalf, increasing = false),
            cadenceFadePct = computeFade(cadenceFirstHalf, cadenceSecondHalf, increasing = false),
            peakImpactG = peakImpactG
        )
    }

    fun computeLevelDetails(): List<LevelDetail> {
        return (1..currentLevel).map { level ->
            val speedKmh = ShuttleRunStages.stages.getOrNull(level - 1)?.speedKmh ?: 0.0
            val avgHr = levelHrSamples[level]?.average() ?: 0.0
            LevelDetail(
                level = level,
                avgHr = avgHr.toInt(),
                avgCadence = levelCadences[level]?.average()?.toInt() ?: 0,
                avgGctMs = levelGctStats[level]?.mean() ?: 0.0,
                avgStrideLengthM = levelStrideStats[level]?.mean() ?: 0.0,
                avgTurnEfficiencyMs = levelTurnStats[level]?.mean()?.toInt() ?: 0,
                runningEconomy = if (speedKmh > 0 && avgHr > 0) avgHr / speedKmh else 0.0,
                avgImpactG = levelImpactStats[level]?.mean() ?: 0.0,
                powerW = 0.0
            )
        }
    }

    private fun computeFade(first: RunningStats, second: RunningStats, increasing: Boolean): Double {
        if (first.count < 5 || second.count < 5) return 0.0
        val firstMean = first.mean()
        val secondMean = second.mean()
        if (firstMean == 0.0) return 0.0
        val change = (secondMean - firstMean) / firstMean * 100.0
        return if (increasing) change else -change
    }

    /** 메모리 효율적 러닝 통계 */
    class RunningStats {
        var count: Int = 0; private set
        var sum: Double = 0.0; private set
        private var sumSq: Double = 0.0

        fun add(value: Double) { count++; sum += value; sumSq += value * value }
        fun mean(): Double = if (count > 0) sum / count else 0.0
        fun variance(): Double = if (count > 1) (sumSq - sum * sum / count) / (count - 1) else 0.0
        fun stdDev(): Double = kotlin.math.sqrt(variance())
        fun reset() { count = 0; sum = 0.0; sumSq = 0.0 }
    }

    companion object {
        private const val HIGH_PASS_DECAY = 0.98
    }
}
