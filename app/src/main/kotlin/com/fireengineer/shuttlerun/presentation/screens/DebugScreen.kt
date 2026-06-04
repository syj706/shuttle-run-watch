package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.analysis.StepDetector
import com.fireengineer.shuttlerun.analysis.StepDetector.Companion.INITIAL_STEP_THRESHOLD
import com.fireengineer.shuttlerun.analysis.StepDetector.Companion.TURN_THRESHOLD_DEG_PER_SEC
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.service.HealthServicesManager
import com.fireengineer.shuttlerun.service.SensorHub
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 디버그 화면 — 센서값 실시간 모니터링.
 * 실기기에서 임계값 튜닝에 사용.
 */
@Composable
fun DebugScreen(
    sensorHub: SensorHub,
    stepDetector: StepDetector,
    healthServicesManager: HealthServicesManager?,
    onBack: () -> Unit
) {
    var isRunning by remember { mutableStateOf(false) }

    // 센서 최신값
    var accelX by remember { mutableFloatStateOf(0f) }
    var accelY by remember { mutableFloatStateOf(0f) }
    var accelZ by remember { mutableFloatStateOf(0f) }
    var accelMag by remember { mutableFloatStateOf(0f) }
    var gyroZ by remember { mutableFloatStateOf(0f) }
    var gyroDeg by remember { mutableFloatStateOf(0f) }
    var pressureHpa by remember { mutableFloatStateOf(0f) }
    var altitudeM by remember { mutableFloatStateOf(0f) }
    var hrBpm by remember { mutableIntStateOf(0) }

    // 이벤트 카운터
    val stepCount by stepDetector.stepCount.collectAsState()
    val turnCount by stepDetector.turnCount.collectAsState()

    // 센서 수집
    LaunchedEffect(isRunning) {
        if (isRunning) {
            sensorHub.start()
            launch {
                sensorHub.accelFlow.collect { s ->
                    accelX = s.x; accelY = s.y; accelZ = s.z
                    accelMag = sqrt(s.x * s.x + s.y * s.y + s.z * s.z)
                }
            }
            launch {
                sensorHub.gyroFlow.collect { s ->
                    gyroZ = s.z
                    gyroDeg = abs(s.z) * 57.2958f
                }
            }
            launch {
                sensorHub.pressureFlow.collect { s ->
                    pressureHpa = s.hPa; altitudeM = s.altitudeM
                }
            }
            healthServicesManager?.let { hsm ->
                launch {
                    hsm.hrFlow.collect { hr -> hrBpm = hr.bpm.toInt() }
                }
            }
        } else {
            sensorHub.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose { sensorHub.stop() }
    }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(DarkBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams()
    ) {
        item {
            Text("SENSOR DEBUG", style = WatchTypography.titleLarge, color = FireOrange)
        }

        // Start/Stop
        item {
            Chip(
                onClick = { isRunning = !isRunning },
                label = { Text(if (isRunning) "STOP" else "START") },
                colors = ChipDefaults.chipColors(
                    backgroundColor = if (isRunning) DebugStop else DebugStart
                ),
                modifier = Modifier.fillMaxWidth(WatchDimensions.chipWideFraction)
            )
        }

        // === Accelerometer ===
        item { SectionLabel("ACCEL (50Hz)") }
        item {
            // WHY: ScalingLazyColumn item은 Composable 1개만 기대 — Column으로 감싸지 않으면 겹쳐 그려짐
            Column(modifier = Modifier.fillMaxWidth()) {
                // WHY(v2.0.4): StepDetector 단일 정의 참조 (이전엔 3.0f 하드코딩)
                val highlight = accelMag > INITIAL_STEP_THRESHOLD
                SensorRow("X", "%.2f".format(accelX), TextPrimary)
                SensorRow("Y", "%.2f".format(accelY), TextPrimary)
                SensorRow("Z", "%.2f".format(accelZ), TextPrimary)
                SensorRow("MAG", "%.2f".format(accelMag),
                    if (highlight) FireOrange else TextPrimary)
            }
        }
        item {
            ThresholdLabel("Step: >${INITIAL_STEP_THRESHOLD}  |  GCT: 0.5")
        }

        // === Gyroscope ===
        item { SectionLabel("GYRO (15Hz)") }
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                val isTurn = gyroDeg > TURN_THRESHOLD_DEG_PER_SEC
                SensorRow("Z rad/s", "%.2f".format(gyroZ), TextPrimary)
                SensorRow("YAW deg/s", "%.0f".format(gyroDeg),
                    if (isTurn) FireRed else TextPrimary)
            }
        }
        item { ThresholdLabel("Turn: >${TURN_THRESHOLD_DEG_PER_SEC.toInt()} deg/s") }

        // === Barometer ===
        item { SectionLabel("BARO (5Hz)") }
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SensorRow("hPa", "%.1f".format(pressureHpa), TextPrimary)
                SensorRow("Alt", "%.1f m".format(altitudeM), TextPrimary)
            }
        }

        // === Heart Rate ===
        item { SectionLabel("HR (Health Services)") }
        item {
            SensorRow("BPM", if (hrBpm > 0) "$hrBpm" else "N/A",
                if (hrBpm > 0) FireRed else TextDim)
        }

        // === Events ===
        item { SectionLabel("EVENTS") }
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                SensorRow("Steps", "$stepCount", CoolGreen)
                SensorRow("Turns", "$turnCount", CoolBlue)
            }
        }

        // 돌아가기
        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            Chip(
                onClick = onBack,
                label = { Text("돌아가기", style = WatchTypography.bodySmall) },
                colors = ChipDefaults.secondaryChipColors()
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text, style = WatchTypography.labelSmall, color = CoolBlue,
        modifier = Modifier.padding(top = WatchDimensions.sm, bottom = WatchDimensions.xs)
    )
}

@Composable
private fun SensorRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = WatchDimensions.sm, vertical = WatchDimensions.xs),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = WatchTypography.bodySmall, color = TextSecondary)
        Text(value, style = WatchTypography.bodyMedium, color = valueColor)
    }
}

@Composable
private fun ThresholdLabel(text: String) {
    Text(
        text, style = WatchTypography.labelSmall, color = TextDim,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = WatchDimensions.xs)
    )
}
