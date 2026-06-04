package com.fireengineer.shuttlerun.analysis

import com.fireengineer.shuttlerun.service.SensorHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 단일 스텝/턴 감지기.
 *
 * WHY: GaitAnalyzer와 InjuryPreventionEngine이 각각 독립적으로 스텝/턴을 감지하고 있었음.
 * 동일한 magnitude 계산, 동일한 피크 감지, 동일한 임계값 — 코드 중복 + CPU 2배 낭비.
 * StepDetector가 한 번만 감지하고 이벤트를 방출하면 구독자들이 각자 분석만 한다.
 *
 * 알고리즘:
 * - 스텝: 가속도 magnitude 동적 임계값 피크 감지 (200ms 최소 간격)
 * - 턴: 자이로 Z축 >200°/s (Borg et al., 2018)
 * - GCT: Y축 영점교차 (Norris et al., 2021), 턴 중 억제 + 50ms 디바운스
 */
class StepDetector(private val sensorHub: SensorHub) {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val singleThread = Dispatchers.Default.limitedParallelism(1)

    // === 이벤트 스트림 (구독자: GaitAnalyzer, InjuryPreventionEngine) ===

    data class StepEvent(
        val totalSteps: Int,
        val peakAccelMagnitude: Float,  // m/s² (보정 전 원시값)
        val intervalMs: Long,           // 이전 스텝 이후 시간
        val timestampNs: Long
    )

    data class TurnEvent(
        val durationMs: Int,
        val totalTurns: Int,
        val timestampNs: Long
    )

    data class GctEvent(
        val gctMs: Double,
        val timestampNs: Long
    )

    // 원시 가속도 샘플 (구독자가 추가 분석에 필요할 때)
    data class AccelSnapshot(
        val x: Float, val y: Float, val z: Float,
        val magnitude: Float,
        val timestampNs: Long
    )

    private val _stepEvents = MutableSharedFlow<StepEvent>(extraBufferCapacity = 32)
    val stepEvents: SharedFlow<StepEvent> = _stepEvents.asSharedFlow()

    private val _turnEvents = MutableSharedFlow<TurnEvent>(extraBufferCapacity = 16)
    val turnEvents: SharedFlow<TurnEvent> = _turnEvents.asSharedFlow()

    private val _gctEvents = MutableSharedFlow<GctEvent>(extraBufferCapacity = 32)
    val gctEvents: SharedFlow<GctEvent> = _gctEvents.asSharedFlow()

    private val _accelSnapshots = MutableSharedFlow<AccelSnapshot>(extraBufferCapacity = 64)
    val accelSnapshots: SharedFlow<AccelSnapshot> = _accelSnapshots.asSharedFlow()

    // 공개 카운터
    private val _stepCount = MutableStateFlow(0)
    val stepCount: StateFlow<Int> = _stepCount.asStateFlow()
    private val _turnCount = MutableStateFlow(0)
    val turnCount: StateFlow<Int> = _turnCount.asStateFlow()
    val isTurning: Boolean get() = _isTurning

    // === 내부 상태 ===

    // 스텝 감지
    private val accelBuffer = ArrayDeque<Float>(BUFFER_SIZE)
    private var lastStepTimeNs = 0L
    private var totalStepCount = 0
    private var dynamicThreshold = INITIAL_STEP_THRESHOLD
    private var currentStepPeak = 0f

    // 턴 감지
    private var _isTurning = false
    private var turnStartNs = 0L
    private var totalTurnCount = 0

    // GCT 감지
    private var isInContactPhase = false
    private var contactStartNs = 0L
    private var lastGctEndNs = 0L

    fun start(scope: CoroutineScope) {
        reset()
        scope.launch(singleThread) {
            sensorHub.accelFlow.collect { sample ->
                processAccel(sample)
            }
        }
        scope.launch(singleThread) {
            sensorHub.gyroFlow.collect { sample ->
                processGyro(sample)
            }
        }
    }

    fun reset() {
        accelBuffer.clear()
        lastStepTimeNs = 0L
        totalStepCount = 0
        currentStepPeak = 0f
        _isTurning = false
        turnStartNs = 0L
        totalTurnCount = 0
        isInContactPhase = false
        contactStartNs = 0L
        lastGctEndNs = 0L
        dynamicThreshold = INITIAL_STEP_THRESHOLD
        _stepCount.value = 0
        _turnCount.value = 0
    }

    // === 가속도 처리 ===

    private fun processAccel(sample: SensorHub.AccelSample) {
        val magnitude = sqrt(
            sample.x * sample.x + sample.y * sample.y + sample.z * sample.z
        )

        // 원시 스냅샷 방출 (GaitAnalyzer 수직진동/비대칭 등에 사용)
        _accelSnapshots.tryEmit(AccelSnapshot(
            sample.x, sample.y, sample.z, magnitude, sample.timestampNs
        ))

        // 스텝 피크 추적
        if (magnitude > currentStepPeak) currentStepPeak = magnitude

        // 동적 임계값 업데이트
        accelBuffer.addLast(magnitude)
        if (accelBuffer.size > BUFFER_SIZE) accelBuffer.removeFirst()

        if (accelBuffer.size >= MIN_BUFFER_FOR_THRESHOLD) {
            val avg = accelBuffer.average().toFloat()
            val std = accelBuffer.map { (it - avg) * (it - avg) }.average().let { sqrt(it).toFloat() }
            dynamicThreshold = (avg + std * 0.8f).coerceIn(MIN_STEP_THRESHOLD, MAX_STEP_THRESHOLD)
        }

        // 스텝 감지
        val timeSinceLastStep = if (lastStepTimeNs > 0) {
            (sample.timestampNs - lastStepTimeNs) / 1_000_000
        } else {
            Long.MAX_VALUE
        }

        if (magnitude > dynamicThreshold && timeSinceLastStep > MIN_STEP_INTERVAL_MS) {
            totalStepCount++
            _stepCount.value = totalStepCount

            _stepEvents.tryEmit(StepEvent(
                totalSteps = totalStepCount,
                peakAccelMagnitude = currentStepPeak,
                intervalMs = if (lastStepTimeNs > 0) timeSinceLastStep else 0,
                timestampNs = sample.timestampNs
            ))

            lastStepTimeNs = sample.timestampNs
            currentStepPeak = 0f
        }

        // GCT 감지 (턴 중 억제)
        if (!_isTurning) {
            detectGCT(sample.y, sample.timestampNs)
        }
    }

    private fun detectGCT(forwardAccel: Float, timestampNs: Long) {
        if (!isInContactPhase && forwardAccel > GCT_ZERO_CROSSING_THRESHOLD) {
            val sinceLastGct = (timestampNs - lastGctEndNs) / 1_000_000
            if (sinceLastGct > GCT_DEBOUNCE_MS) {
                isInContactPhase = true
                contactStartNs = timestampNs
            }
        } else if (isInContactPhase && forwardAccel < -GCT_ZERO_CROSSING_THRESHOLD) {
            val gctMs = (timestampNs - contactStartNs) / 1_000_000.0
            if (gctMs in GCT_MIN_MS..GCT_MAX_MS) {
                _gctEvents.tryEmit(GctEvent(gctMs, timestampNs))
            }
            isInContactPhase = false
            lastGctEndNs = timestampNs
        }
    }

    // === 자이로 처리 ===

    private fun processGyro(sample: SensorHub.GyroSample) {
        val yawDeg = abs(sample.z) * RAD_TO_DEG

        if (!_isTurning && yawDeg > TURN_THRESHOLD_DEG_PER_SEC) {
            _isTurning = true
            turnStartNs = sample.timestampNs
        } else if (_isTurning && yawDeg < TURN_END_THRESHOLD_DEG_PER_SEC) {
            val turnMs = ((sample.timestampNs - turnStartNs) / 1_000_000).toInt()
            if (turnMs in TURN_MIN_MS..TURN_MAX_MS) {
                totalTurnCount++
                _turnCount.value = totalTurnCount
                _turnEvents.tryEmit(TurnEvent(turnMs, totalTurnCount, sample.timestampNs))
            }
            _isTurning = false
        }
    }

    companion object {
        private const val BUFFER_SIZE = 25
        private const val MIN_BUFFER_FOR_THRESHOLD = 10
        // WHY(v2.0.4): Debug 화면에서도 동일 임계값 표시 → internal로 노출 (단일 정의)
        internal const val INITIAL_STEP_THRESHOLD = 3.0f
        private const val MIN_STEP_THRESHOLD = 1.5f
        private const val MAX_STEP_THRESHOLD = 8.0f
        private const val MIN_STEP_INTERVAL_MS = 200L
        private const val GCT_ZERO_CROSSING_THRESHOLD = 0.5f
        private const val GCT_MIN_MS = 100.0
        private const val GCT_MAX_MS = 400.0
        private const val GCT_DEBOUNCE_MS = 50L
        internal const val TURN_THRESHOLD_DEG_PER_SEC = 200.0
        private const val TURN_END_THRESHOLD_DEG_PER_SEC = 50.0
        private const val TURN_MIN_MS = 200
        private const val TURN_MAX_MS = 3000
        private const val RAD_TO_DEG = 57.2958f
    }
}
