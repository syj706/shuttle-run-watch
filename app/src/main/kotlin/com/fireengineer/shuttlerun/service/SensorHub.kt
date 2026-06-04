package com.fireengineer.shuttlerun.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * 센서 중앙 관리 허브.
 * 가속도계, 자이로스코프, 기압계를 단일 지점에서 등록/해제하고
 * 구독자(GaitAnalyzer, SessionCollector 등)에게 데이터를 분배한다.
 *
 * WHY: SessionCollector가 직접 센서를 등록하면 다른 분석기와 센서 충돌 발생.
 * SensorHub가 센서 생명주기를 소유하고 Flow로 데이터를 방출한다.
 */
class SensorHub(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    // 센서 인스턴스 (null = 하드웨어 미지원)
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val barometer = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

    // --- 데이터 스트림 ---

    data class AccelSample(
        val x: Float, val y: Float, val z: Float,
        val timestampNs: Long
    )

    data class GyroSample(
        val x: Float, val y: Float, val z: Float,  // rad/s
        val timestampNs: Long
    )

    data class PressureSample(
        val hPa: Float,
        val altitudeM: Float,  // 상대 고도
        val timestampNs: Long
    )

    // WHY: 버퍼 256 = 50Hz 기준 5초 여유. DROP_OLDEST로 오래된 데이터만 유실. (감사 #3)
    private val _accelFlow = MutableSharedFlow<AccelSample>(
        extraBufferCapacity = 256,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val accelFlow: SharedFlow<AccelSample> = _accelFlow.asSharedFlow()

    private val _gyroFlow = MutableSharedFlow<GyroSample>(
        extraBufferCapacity = 256,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val gyroFlow: SharedFlow<GyroSample> = _gyroFlow.asSharedFlow()

    private val _pressureFlow = MutableSharedFlow<PressureSample>(
        extraBufferCapacity = 32,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val pressureFlow: SharedFlow<PressureSample> = _pressureFlow.asSharedFlow()

    // 기압 기준선 (상대 고도 계산용)
    private var baselinePressure: Float? = null
    private var baselineAltitude: Float? = null

    // 최신값 캐시 (동기 접근용)
    // WHY: UI thread에서 읽고 sensor thread에서 쓰므로 @Volatile 필수
    @Volatile
    var latestAltitudeM: Float = 0f
        private set
    @Volatile
    var latestPressureHpa: Float = 0f
        private set

    @Volatile
    private var isRunning = false

    fun start() {
        if (isRunning) return
        isRunning = true
        baselinePressure = null
        baselineAltitude = null

        // 가속도계: SENSOR_DELAY_GAME ≈ 50Hz
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            Log.d(TAG, "가속도계 등록 (50Hz)")
        }

        // 자이로: SENSOR_DELAY_UI ≈ 15Hz (턴 감지에 충분, 배터리 절약) (감사 #7)
        gyroscope?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            isGyroRunning = true
            Log.d(TAG, "자이로스코프 등록 (15Hz)")
        }

        // 기압계: SENSOR_DELAY_NORMAL ≈ 5Hz (전력 효율)
        barometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
            Log.d(TAG, "기압계 등록 (5Hz)")
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false
        isGyroRunning = false
        sensorManager.unregisterListener(this)
        Log.d(TAG, "모든 센서 해제")
    }

    // WHY(2.2): 래더/컨디셔닝 모드에서는 턴 감지 불필요 → 자이로 끄면 배터리 절약
    @Volatile
    private var isGyroRunning = false

    fun stopGyro() {
        if (!isGyroRunning) return
        gyroscope?.let { sensorManager.unregisterListener(this, it) }
        isGyroRunning = false
        Log.d(TAG, "자이로 해제 (배터리 절약)")
    }

    fun startGyro() {
        if (isGyroRunning || !isRunning) return
        gyroscope?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
            isGyroRunning = true
            Log.d(TAG, "자이로 재등록")
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                _accelFlow.tryEmit(
                    AccelSample(
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2],
                        timestampNs = event.timestamp
                    )
                )
            }

            Sensor.TYPE_GYROSCOPE -> {
                _gyroFlow.tryEmit(
                    GyroSample(
                        x = event.values[0],
                        y = event.values[1],
                        z = event.values[2],
                        timestampNs = event.timestamp
                    )
                )
            }

            Sensor.TYPE_PRESSURE -> {
                val hPa = event.values[0]
                val currentAlt = SensorManager.getAltitude(
                    SensorManager.PRESSURE_STANDARD_ATMOSPHERE, hPa
                )
                if (baselinePressure == null) {
                    baselinePressure = hPa
                    baselineAltitude = currentAlt
                }
                val relativeAlt = currentAlt - (baselineAltitude ?: 0f)

                latestAltitudeM = relativeAlt
                latestPressureHpa = hPa

                _pressureFlow.tryEmit(
                    PressureSample(
                        hPa = hPa,
                        altitudeM = relativeAlt,
                        timestampNs = event.timestamp
                    )
                )
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    /** 사용 가능한 센서 목록 확인 */
    fun availableSensors(): Map<String, Boolean> = mapOf(
        "accelerometer" to (accelerometer != null),
        "gyroscope" to (gyroscope != null),
        "barometer" to (barometer != null)
    )

    companion object {
        private const val TAG = "SensorHub"
    }
}
