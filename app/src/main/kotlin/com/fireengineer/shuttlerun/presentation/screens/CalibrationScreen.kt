package com.fireengineer.shuttlerun.presentation.screens

import android.annotation.SuppressLint
import android.location.Location
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.theme.*
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * 거리 캘리브레이션 화면.
 * 1. "시작 지점에서 시작 누르세요" → GPS 기록 시작
 * 2. "20m 지점까지 걸어가세요" → 실시간 거리 표시
 * 3. "돌아오세요" → 왕복 거리 측정
 * 4. 실측 결과 표시 + 설정 거리와 비교
 */
@SuppressLint("MissingPermission")
@Composable
fun CalibrationScreen(
    targetDistanceM: Int,
    onDone: (measuredDistanceM: Double) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val fusedClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    var phase by remember { mutableStateOf(CalPhase.READY) }
    var startLocation by remember { mutableStateOf<Location?>(null) }
    var currentDistance by remember { mutableDoubleStateOf(0.0) }
    var locations by remember { mutableStateOf(listOf<Location>()) }
    // WHY(v2.1.0): GPS 60초 타임아웃 — 미획득 시 배터리 소모 방지
    var gpsTimedOut by remember { mutableStateOf(false) }

    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                // WHY(v2.1.0): 정확도 5m 이상 나쁜 포인트 필터링 — 20m 측정에 25% 오차 방지
                if (loc.hasAccuracy() && loc.accuracy > 5f) return
                locations = locations + loc
                startLocation?.let { sl ->
                    currentDistance = sl.distanceTo(loc).toDouble()
                }
            }
        }
    }

    // GPS 시작/중지
    DisposableEffect(phase) {
        if (phase == CalPhase.MEASURING) {
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
                .setMinUpdateIntervalMillis(500)
                .build()
            fusedClient.requestLocationUpdates(request, locationCallback, context.mainLooper)
        }
        onDispose {
            fusedClient.removeLocationUpdates(locationCallback)
        }
    }

    // WHY(v2.1.0): 60초 GPS 타임아웃 — 실내 등 GPS 미획득 시 안내
    LaunchedEffect(phase) {
        if (phase == CalPhase.MEASURING) {
            kotlinx.coroutines.delay(60_000)
            if (startLocation == null) {
                gpsTimedOut = true
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentAlignment = Alignment.Center
    ) {
        when (phase) {
            CalPhase.READY -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(WatchDimensions.lg)
                ) {
                    Text(text = "거리 측정", style = WatchTypography.titleLarge, color = FireOrange)
                    Spacer(modifier = Modifier.height(WatchDimensions.sm))
                    Text(
                        text = "시작 지점에 서서\n아래 버튼을 누르세요",
                        style = WatchTypography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(WatchDimensions.md))
                    Button(
                        onClick = {
                            locations = emptyList()
                            currentDistance = 0.0
                            phase = CalPhase.MEASURING
                            // 첫 위치를 시작점으로
                            fusedClient.lastLocation.addOnSuccessListener { loc ->
                                if (loc != null) startLocation = loc
                            }
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = FireOrange)
                    ) {
                        Text("시작", style = WatchTypography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(WatchDimensions.sm))
                    Chip(
                        onClick = onBack,
                        label = { Text("취소") },
                        colors = ChipDefaults.secondaryChipColors()
                    )
                }
            }

            CalPhase.MEASURING -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(WatchDimensions.lg)
                ) {
                    Text(text = "${targetDistanceM}m 지점까지", style = WatchTypography.titleMedium, color = TextSecondary)
                    Text(text = "걸어갔다 오세요", style = WatchTypography.titleMedium, color = TextSecondary)
                    Spacer(modifier = Modifier.height(WatchDimensions.md))

                    // 실시간 거리
                    Text(
                        text = "%.1f m".format(currentDistance),
                        style = WatchTypography.heroMedium,
                        color = if (currentDistance >= targetDistanceM) CoolGreen else FireOrange
                    )
                    Text(text = "시작점까지 거리", style = WatchTypography.labelSmall, color = TextDim)
                    // WHY(v2.1.0): GPS 정확도 실시간 표시 — 낮으면 사용자가 안정화 대기 판단
                    val lastAccuracy = locations.lastOrNull()?.accuracy
                    if (lastAccuracy != null) {
                        Text(
                            text = "GPS ±${"%.1f".format(lastAccuracy)}m",
                            style = WatchTypography.labelSmall,
                            color = if (lastAccuracy > 3f) FireYellow else CoolGreen
                        )
                    }
                    if (gpsTimedOut && startLocation == null) {
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Text(text = "GPS 신호 없음", style = WatchTypography.labelSmall, color = FireRed)
                    }

                    Spacer(modifier = Modifier.height(WatchDimensions.md))

                    // 총 이동 거리 (궤적 합)
                    val totalPath = calculatePathDistance(locations)
                    Text(
                        text = "이동: %.1f m".format(totalPath),
                        style = WatchTypography.bodyMedium,
                        color = TextSecondary
                    )

                    Spacer(modifier = Modifier.height(WatchDimensions.md))
                    Button(
                        onClick = {
                            phase = CalPhase.DONE
                        },
                        colors = ButtonDefaults.buttonColors(backgroundColor = CoolGreen)
                    ) {
                        Text("완료", style = WatchTypography.titleMedium)
                    }
                }
            }

            CalPhase.DONE -> {
                val totalPath = calculatePathDistance(locations)
                val halfDistance = totalPath / 2.0
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(WatchDimensions.lg)
                ) {
                    Text(text = "측정 완료", style = WatchTypography.titleLarge, color = CoolGreen)
                    Spacer(modifier = Modifier.height(WatchDimensions.sm))
                    Text(
                        text = "총 이동: %.1f m".format(totalPath),
                        style = WatchTypography.heroMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "설정 거리: ${targetDistanceM}m (왕복 ${targetDistanceM * 2}m)",
                        style = WatchTypography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(WatchDimensions.xs))
                    Text(
                        text = "편도: %.1f m".format(halfDistance),
                        style = WatchTypography.bodySmall,
                        color = TextSecondary
                    )

                    // GPS quality indicator
                    val quality = when {
                        locations.size < 5 -> "GPS 신호 부족"
                        locations.size < 15 -> "보통"
                        else -> "양호"
                    }
                    Text(
                        text = "GPS 품질: $quality (${locations.size}점)",
                        style = WatchTypography.labelSmall,
                        color = if (locations.size < 5) FireRed else TextDim
                    )

                    Spacer(modifier = Modifier.height(WatchDimensions.sm))

                    // Apply to settings button
                    Button(
                        onClick = { onDone(halfDistance) },
                        colors = ButtonDefaults.buttonColors(backgroundColor = CoolGreen)
                    ) {
                        Text("설정에 반영", style = WatchTypography.bodySmall)
                    }

                    Spacer(modifier = Modifier.height(WatchDimensions.xs))

                    Chip(
                        onClick = { onDone(-1.0) },
                        label = { Text("반영 없이 닫기", style = WatchTypography.labelSmall) },
                        colors = ChipDefaults.secondaryChipColors()
                    )
                }
            }
        }
    }
}

private enum class CalPhase { READY, MEASURING, DONE }

/** GPS 위치 리스트에서 총 이동 거리 (궤적) 계산 */
private fun calculatePathDistance(locations: List<Location>): Double {
    if (locations.size < 2) return 0.0
    var total = 0.0
    for (i in 1 until locations.size) {
        total += locations[i - 1].distanceTo(locations[i])
    }
    return total
}
