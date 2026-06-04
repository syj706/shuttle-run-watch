package com.fireengineer.shuttlerun.service

import android.content.Context
import android.util.Log
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await

/**
 * Health Services ExerciseClient 래퍼.
 * 실시간 HR, 케이던스, 속도, 거리, 고도를 ExerciseClient에서 수신.
 *
 * WHY: SensorManager의 TYPE_HEART_RATE는 불안정하고 배터리 소모 큼.
 * Health Services는 OS 레벨에서 최적화된 센서 퓨전을 제공.
 */
class HealthServicesManager(private val context: Context) {

    private val healthClient = HealthServices.getClient(context)
    private val exerciseClient = healthClient.exerciseClient

    // --- 데이터 스트림 ---
    data class HrSample(val bpm: Double, val timestampBootNs: Long)

    private val _hrFlow = MutableStateFlow(HrSample(0.0, 0))
    val hrFlow: StateFlow<HrSample> = _hrFlow.asStateFlow()

    private val _cadenceFlow = MutableStateFlow(0.0)  // steps/min
    val cadenceFlow: StateFlow<Double> = _cadenceFlow.asStateFlow()

    private val _speedFlow = MutableStateFlow(0.0)  // m/s
    val speedFlow: StateFlow<Double> = _speedFlow.asStateFlow()

    private val _distanceFlow = MutableStateFlow(0.0)  // meters (cumulative)
    val distanceFlow: StateFlow<Double> = _distanceFlow.asStateFlow()

    private val _isExerciseActive = MutableStateFlow(false)
    val isExerciseActive: StateFlow<Boolean> = _isExerciseActive.asStateFlow()

    private val _hrAvailability = MutableStateFlow(false)
    val hrAvailability: StateFlow<Boolean> = _hrAvailability.asStateFlow()

    /** 디바이스 지원 DataType 확인 */
    suspend fun checkCapabilities(): Set<DataType<*, *>> {
        return try {
            val capabilities = exerciseClient.getCapabilitiesAsync().await()
            val runningCaps = capabilities.getExerciseTypeCapabilities(ExerciseType.RUNNING)
            runningCaps.supportedDataTypes.also {
                Log.d(TAG, "지원 DataType: ${it.map { dt -> dt.name }}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Capabilities 확인 실패: ${e.message}")
            emptySet()
        }
    }

    /** 운동 시작 (ExerciseClient) */
    suspend fun startExercise() {
        try {
            val supportedTypes = checkCapabilities()

            // 지원하는 DataType만 요청
            val requestedTypes = mutableSetOf<DataType<*, *>>()
            val wantedTypes = listOf(
                DataType.HEART_RATE_BPM,
                DataType.STEPS_PER_MINUTE,
                DataType.SPEED,
                DataType.STEPS_TOTAL,
                DataType.DISTANCE_TOTAL,
                DataType.CALORIES_TOTAL,
            )

            for (dt in wantedTypes) {
                if (dt in supportedTypes) {
                    requestedTypes.add(dt)
                }
            }

            // WHY: health-services:1.1.0-alpha03 uses builder pattern (감사 #2)
            val config = ExerciseConfig.builder(ExerciseType.RUNNING)
                .setDataTypes(requestedTypes)
                .setIsAutoPauseAndResumeEnabled(false)
                .setIsGpsEnabled(false)
                .build()

            exerciseClient.setUpdateCallback(exerciseCallback)
            exerciseClient.startExerciseAsync(config).await()

            _isExerciseActive.value = true
            Log.d(TAG, "운동 시작: ${requestedTypes.map { it.name }}")

        } catch (e: Exception) {
            Log.e(TAG, "운동 시작 실패: ${e.message}")
        }
    }

    /** 운동 일시정지 */
    suspend fun pauseExercise() {
        try {
            exerciseClient.pauseExerciseAsync().await()
        } catch (e: Exception) {
            Log.w(TAG, "일시정지 실패: ${e.message}")
        }
    }

    /** 운동 재개 */
    suspend fun resumeExercise() {
        try {
            exerciseClient.resumeExerciseAsync().await()
        } catch (e: Exception) {
            Log.w(TAG, "재개 실패: ${e.message}")
        }
    }

    /** 운동 종료 */
    suspend fun stopExercise() {
        try {
            exerciseClient.endExerciseAsync().await()
            _isExerciseActive.value = false
            exerciseClient.clearUpdateCallbackAsync(exerciseCallback).await()
            Log.d(TAG, "운동 종료")
        } catch (e: Exception) {
            Log.w(TAG, "종료 실패: ${e.message}")
            _isExerciseActive.value = false
        }
    }

    /** 현재 HR (BPM) 동기 접근 */
    fun getCurrentHr(): Int = _hrFlow.value.bpm.toInt()

    // --- ExerciseUpdateCallback ---

    private val exerciseCallback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val metrics = update.latestMetrics

            // Heart Rate — SampleDataPoint
            try {
                val hrPoints = metrics.getData(DataType.HEART_RATE_BPM)
                for (point in hrPoints) {
                    _hrFlow.value = HrSample(
                        bpm = point.value,
                        timestampBootNs = point.timeDurationFromBoot.toNanos()
                    )
                }
            } catch (e: Exception) { Log.w(TAG, "HR parse: ${e.message}") }

            // Cadence (steps/min)
            try {
                val cadencePoints = metrics.getData(DataType.STEPS_PER_MINUTE)
                for (point in cadencePoints) {
                    _cadenceFlow.value = point.value.toDouble()
                }
            } catch (e: Exception) { Log.w(TAG, "Cadence parse: ${e.message}") }

            // Speed (m/s)
            try {
                val speedPoints = metrics.getData(DataType.SPEED)
                for (point in speedPoints) {
                    _speedFlow.value = point.value.toDouble()
                }
            } catch (e: Exception) { Log.w(TAG, "Speed parse: ${e.message}") }
        }

        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {
            Log.d(TAG, "랩 요약 수신")
        }

        override fun onRegistered() {
            Log.d(TAG, "ExerciseCallback 등록 완료")
        }

        override fun onRegistrationFailed(throwable: Throwable) {
            Log.e(TAG, "ExerciseCallback 등록 실패: ${throwable.message}")
        }

        override fun onAvailabilityChanged(
            dataType: DataType<*, *>,
            availability: Availability
        ) {
            if (dataType == DataType.HEART_RATE_BPM) {
                // WHY: 문자열 비교는 라이브러리 버전에 따라 깨짐 (감사 #6)
                _hrAvailability.value = availability is androidx.health.services.client.data.DataTypeAvailability &&
                    availability == androidx.health.services.client.data.DataTypeAvailability.AVAILABLE
                Log.d(TAG, "HR 가용성: $availability")
            }
        }
    }

    companion object {
        private const val TAG = "HealthServicesManager"
    }
}
