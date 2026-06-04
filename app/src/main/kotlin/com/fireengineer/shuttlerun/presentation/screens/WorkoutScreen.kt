package com.fireengineer.shuttlerun.presentation.screens

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.components.CircularProgress
import com.fireengineer.shuttlerun.presentation.components.HrBadge
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.service.ShuttleRunEngine
import com.fireengineer.shuttlerun.util.formatScore

/**
 * 운동 화면 — 준비 중 / 운동 중 / 일시정지 세 상태.
 *
 * WHY(v2.2.9): Box 절대위치 → Column SpaceBetween + weight(1f) 전면 교체.
 * Box+BottomCenter/TopCenter 절대 배치는 화면 크기(Watch 8 = ~230dp, Watch Ultra = ~261dp 등)에
 * 따라 버튼과 텍스트가 겹침. Column 비율 기반 레이아웃은 모든 워치 크기에 자동 적응.
 */
@Composable
fun WorkoutScreen(
    workoutState: ShuttleRunEngine.WorkoutState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentAlignment = Alignment.Center
    ) {
        when (workoutState.state) {
            ShuttleRunEngine.State.COUNTDOWN -> CountdownView(
                seconds = workoutState.countdownSeconds,
                heartRate = workoutState.heartRate,
                onPause = onPause,
                onStop = onStop
            )
            ShuttleRunEngine.State.RUNNING -> RunningView(workoutState, onPause, onStop)
            ShuttleRunEngine.State.PAUSED -> PausedView(workoutState, onResume, onStop)
            else -> {}
        }
    }
}

/**
 * 준비 중 — HR 배지 → 히어로 텍스트 → 2버튼, SpaceBetween으로 화면 분할.
 */
@Composable
private fun CountdownView(
    seconds: Int,
    heartRate: Int,
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WatchDimensions.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 상단: HR 배지
        Box(
            modifier = Modifier.padding(top = WatchDimensions.md),
            contentAlignment = Alignment.Center
        ) {
            HrBadge(hr = heartRate)
        }

        // 중앙: 히어로 텍스트 (weight 없이 자연 크기 — SpaceBetween이 나머지 분배)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "준비",
                style = WatchTypography.heroMedium,
                color = Primary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(
                text = "시작선에서 대기",
                style = WatchTypography.bodyMedium,
                color = OnBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(
                text = "${seconds}초 후 시작",
                style = WatchTypography.labelSmall,
                color = FireYellow,
                textAlign = TextAlign.Center
            )
        }

        // 하단: 2버튼
        Row(
            modifier = Modifier.padding(bottom = WatchDimensions.md),
            horizontalArrangement = Arrangement.spacedBy(WatchDimensions.md)
        ) {
            CompactControlButton("⏸", "일시정지", onPause, Surface, Primary)
            CompactControlButton("✕", "종료", onStop, Surface, Alert)
        }
    }
}

/**
 * 운동 중 — Arc 진행 링 + Column 3구역(상단HR / 중앙회차 / 하단버튼).
 * weight(1f) 중앙 구역이 남은 공간 모두 차지 → 어떤 화면 크기도 겹침 없음.
 */
@Composable
private fun RunningView(
    state: ShuttleRunEngine.WorkoutState,
    onPause: () -> Unit,
    onStop: () -> Unit
) {
    val playback = state.playback
    val repProgress = playback.repInStage.toFloat() / playback.totalRepsInStage
    val batteryPct = rememberBatteryLevel()
    var showStopConfirm by remember { mutableStateOf(false) }

    CircularProgress(
        progress = repProgress,
        progressColor = if (state.isPR) Success else Primary,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = WatchDimensions.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 상단: HR 배지 + 저배터리 경고
            Row(
                modifier = Modifier.padding(top = WatchDimensions.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(WatchDimensions.sm)
            ) {
                HrBadge(hr = state.heartRate)
                if (batteryPct <= 20) {
                    Text(
                        text = "${batteryPct}%",
                        style = WatchTypography.labelSmall,
                        color = if (batteryPct <= 10) Alert else FireYellow
                    )
                }
            }

            // 중앙: 레벨 + 회차 — weight(1f)로 남은 공간 전부 차지
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                // WHY(v2.0.9): prelude = 음원 로드 중, repInStage/totalReps 모두 0
                val isPrelude = playback.repInStage == 0 && playback.totalReps == 0
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (isPrelude) {
                        Text(
                            text = "준비 중",
                            style = WatchTypography.heroMedium,
                            color = Primary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Text(
                            text = "음원 시작 대기",
                            style = WatchTypography.bodyMedium,
                            color = OnSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Text(
                            text = "총 ${state.totalRepsTarget}회",
                            style = WatchTypography.labelSmall,
                            color = OnSurface
                        )
                    } else {
                        Text(
                            text = "LEVEL ${playback.level}",
                            style = WatchTypography.labelSmall,
                            color = Primary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${playback.repInStage}",
                                style = WatchTypography.heroLarge,
                                color = OnBackground
                            )
                            Text(
                                text = " / ${playback.totalRepsInStage}",
                                style = WatchTypography.titleLarge,
                                color = OnSurface,
                                modifier = Modifier.padding(bottom = WatchDimensions.xs)
                            )
                        }
                        if (state.isPR) {
                            Text(
                                text = "NEW PR!",
                                style = WatchTypography.labelSmall,
                                color = Success
                            )
                        }
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(WatchDimensions.sm)
                        ) {
                            Text(
                                text = "${formatScore(state.finalScore)}점",
                                style = WatchTypography.bodySmall,
                                color = Primary
                            )
                            Text("·", style = WatchTypography.bodySmall, color = OnSurface)
                            Text(
                                text = "${playback.totalReps}/${state.totalRepsTarget}",
                                style = WatchTypography.bodySmall,
                                color = OnSurface
                            )
                        }
                    }
                }
            }

            // 하단: 컨트롤 (종료 확인 or 일반 버튼)
            Box(
                modifier = Modifier.padding(bottom = WatchDimensions.md),
                contentAlignment = Alignment.Center
            ) {
                if (showStopConfirm) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "정말 종료?",
                            style = WatchTypography.labelSmall,
                            color = Alert
                        )
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.sm)) {
                            CompactControlButton("OK", "종료 확인", onStop, Alert, OnBackground)
                            CompactControlButton("취소", "취소", { showStopConfirm = false }, Surface, OnBackground)
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.md)) {
                        CompactControlButton("⏸", "일시정지", onPause, Surface, Primary)
                        CompactControlButton("✕", "종료", { showStopConfirm = true }, Surface, Alert)
                    }
                }
            }
        }
    }
}

/**
 * 일시정지 — 중앙 상태텍스트 + 하단 2버튼, SpaceBetween.
 */
@Composable
private fun PausedView(
    state: ShuttleRunEngine.WorkoutState,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = WatchDimensions.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(WatchDimensions.lg))

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "일시정지",
                style = WatchTypography.heroMedium,
                color = Primary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(
                text = "${state.playback.level}단계 ${state.playback.repInStage}회",
                style = WatchTypography.titleMedium,
                color = OnBackground,
                textAlign = TextAlign.Center
            )
        }

        Row(
            modifier = Modifier.padding(bottom = WatchDimensions.md),
            horizontalArrangement = Arrangement.spacedBy(WatchDimensions.md)
        ) {
            CompactControlButton("계속", "계속하기", onResume, Success, OnBackground)
            CompactControlButton("종료", "운동 종료", onStop, Alert, OnBackground)
        }
    }
}

/**
 * 48dp 원형 컨트롤 버튼 — Wear OS 최소 터치 타겟 48dp 준수.
 */
@Composable
private fun CompactControlButton(
    label: String,
    description: String,
    onClick: () -> Unit,
    color: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = description },
        colors = ButtonDefaults.buttonColors(
            backgroundColor = color,
            contentColor = contentColor
        )
    ) {
        Text(
            text = label,
            style = WatchTypography.titleMedium,
            color = contentColor
        )
    }
}

/** 배터리 잔량(%) — 30초마다 갱신. */
@Composable
private fun rememberBatteryLevel(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(getBatteryPct(context)) }
    LaunchedEffect(Unit) {
        while (kotlinx.coroutines.currentCoroutineContext().get(kotlinx.coroutines.Job)?.isActive == true) {
            level = getBatteryPct(context)
            kotlinx.coroutines.delay(30_000)
        }
    }
    return level
}

private fun getBatteryPct(context: Context): Int {
    val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    val batteryStatus = context.registerReceiver(null, filter)
    val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    return if (scale > 0) (level * 100 / scale) else 100
}
