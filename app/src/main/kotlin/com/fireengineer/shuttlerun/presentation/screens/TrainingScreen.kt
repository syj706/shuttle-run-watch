package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.analysis.RecoveryMonitor
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.service.TrainingEngine
import com.fireengineer.shuttlerun.service.TrainingEngine.Phase
import com.fireengineer.shuttlerun.service.TrainingEngine.TrainingMode

@Composable
fun TrainingScreen(
    trainingState: TrainingEngine.TrainingState,
    recoveryState: RecoveryMonitor.State,
    recoveryElapsedS: Int,
    recoveryTargetHr: Int,
    onSelectMode: (TrainingMode) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onEndRound: () -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().background(DarkBackground),
        contentAlignment = Alignment.Center
    ) {
        when (trainingState.phase) {
            Phase.IDLE -> ModeSelectionView(onSelectMode, onBack)
            Phase.COUNTDOWN -> CountdownView()
            Phase.RUNNING -> RunningView(trainingState, onPause, onEndRound, onStop)
            Phase.REST -> RestView(trainingState)
            Phase.RECOVERING -> RecoveringView(trainingState, recoveryElapsedS, recoveryTargetHr, recoveryState, onStop)
            Phase.PAUSED -> PausedView(trainingState, onResume, onStop)
            Phase.FINISHED -> FinishedView(trainingState, onBack)
        }
    }
}

@Composable
private fun ModeSelectionView(onSelectMode: (TrainingMode) -> Unit, onBack: () -> Unit) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        item {
            Text(
                "훈련 모드",
                style = WatchTypography.titleLarge,
                color = CoolGreen,
                modifier = Modifier.padding(bottom = WatchDimensions.sm)
            )
        }

        item {
            Chip(
                onClick = { onSelectMode(TrainingMode.REPEAT_ROUNDS) },
                label = { Text("반복 라운드", style = WatchTypography.bodyMedium) },
                secondaryLabel = { Text("전력 → HR 회복 → 재시작", style = WatchTypography.labelSmall, color = TextDim) },
                colors = ChipDefaults.chipColors(backgroundColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth(0.9f)
            )
        }

        item {
            Chip(
                onClick = { onSelectMode(TrainingMode.YOYO_IR1) },
                label = { Text("Yo-Yo IR1", style = WatchTypography.bodyMedium) },
                secondaryLabel = { Text("2×20m + 10초 휴식", style = WatchTypography.labelSmall, color = TextDim) },
                colors = ChipDefaults.chipColors(backgroundColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth(0.9f)
            )
        }

        item {
            Chip(
                onClick = { onSelectMode(TrainingMode.EXTENDED_40M) },
                label = { Text("40m 턴", style = WatchTypography.bodyMedium) },
                secondaryLabel = { Text("20m 멈춤 / 40m 턴 (충격↓)", style = WatchTypography.labelSmall, color = TextDim) },
                colors = ChipDefaults.chipColors(backgroundColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth(0.9f)
            )
        }

        item {
            Chip(
                onClick = { onSelectMode(TrainingMode.SHUTTLE_LADDER) },
                label = { Text("래더 훈련", style = WatchTypography.bodyMedium) },
                secondaryLabel = { Text("5→10→15→20m 점진", style = WatchTypography.labelSmall, color = TextDim) },
                colors = ChipDefaults.chipColors(backgroundColor = SurfaceDark),
                modifier = Modifier.fillMaxWidth(0.9f)
            )
        }

        // WHY(audit 2026-06-03): A-B 구간반복은 폰(StartScreen)에서 시작 → 워치 IntervalLoopScreen 자동 진입.
        // 기존 INTERVAL_LOOP 칩은 trainingEngine 스텁(UI 없음)이라 제거.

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
private fun CountdownView() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("준비", style = WatchTypography.heroMedium, color = FireOrange)
    }
}

@Composable
private fun RunningView(
    state: TrainingEngine.TrainingState,
    onPause: () -> Unit,
    onEndRound: () -> Unit,
    onStop: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(WatchDimensions.sm)
    ) {
        val modeLabel = when (state.mode) {
            TrainingMode.REPEAT_ROUNDS -> "라운드 ${state.currentRound}/${state.maxRounds}"
            TrainingMode.YOYO_IR1 -> "Yo-Yo IR1"
            TrainingMode.EXTENDED_40M -> "40m 턴"
            TrainingMode.SHUTTLE_LADDER -> "래더 ${state.currentRound}/4"
            TrainingMode.INTERVAL_LOOP -> "A-B 구간반복"
        }
        Text(modeLabel, style = WatchTypography.titleMedium, color = CoolGreen)

        Spacer(modifier = Modifier.height(WatchDimensions.xs))

        Text(
            text = "레벨 ${state.currentLevel}",
            style = WatchTypography.heroMedium,
            color = FireOrange
        )

        if (state.heartRate > 0) {
            Text("HR ${state.heartRate}", style = WatchTypography.bodyMedium, color = FireRed)
        }

        if (state.paceLagMs > 500) {
            val lagColor = if (state.paceLagMs > 2000) FireRed else FireYellow
            Text(
                "%.1f초 늦음".format(state.paceLagMs / 1000.0),
                style = WatchTypography.bodySmall,
                color = lagColor
            )
        }

        if (state.mode == TrainingMode.EXTENDED_40M) {
            if (state.isBeepPoint) {
                Text("멈춤!", style = WatchTypography.bodySmall, color = FireYellow)
            } else if (state.isTurnPoint) {
                Text("턴!", style = WatchTypography.titleMedium, color = FireOrange)
            }
        }

        if (state.limitLevel > 0) {
            Text(
                "한계: 레벨 ${state.limitLevel}",
                style = WatchTypography.bodySmall,
                color = FireRed
            )
        }

        Spacer(modifier = Modifier.height(WatchDimensions.sm))

        Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.sm)) {
            if (state.mode == TrainingMode.REPEAT_ROUNDS) {
                Button(
                    onClick = onEndRound,
                    modifier = Modifier.size(WatchDimensions.primaryButtonHeight),
                    colors = ButtonDefaults.buttonColors(backgroundColor = FireYellow)
                ) { Text("▶", style = WatchTypography.bodySmall) }
            }
            Button(
                onClick = onPause,
                modifier = Modifier.size(WatchDimensions.primaryButtonHeight),
                colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceDark)
            ) { Text("||", style = WatchTypography.bodySmall) }
            Button(
                onClick = onStop,
                modifier = Modifier.size(WatchDimensions.primaryButtonHeight),
                colors = ButtonDefaults.buttonColors(backgroundColor = FireRed)
            ) { Text("✕", style = WatchTypography.bodySmall) }
        }
    }
}

@Composable
private fun RestView(state: TrainingEngine.TrainingState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("휴식", style = WatchTypography.titleLarge, color = CoolBlue)
        Spacer(modifier = Modifier.height(WatchDimensions.sm))
        Text(
            "${state.restCountdownS}",
            style = WatchTypography.heroLarge,
            color = TextPrimary
        )
        Text("초", style = WatchTypography.bodyMedium, color = TextDim)
    }
}

@Composable
private fun RecoveringView(
    state: TrainingEngine.TrainingState,
    recoveryElapsedS: Int,
    recoveryTargetHr: Int,
    recoveryState: RecoveryMonitor.State,
    onStop: () -> Unit
) {
    // WHY(2.4): HR 1초 갱신은 수치가 들쭉날쭉 → 3초 이동평균으로 시각적 안정
    // WHY(v2.0.4): SnapshotStateList + LaunchedEffect로 안티패턴 수정
    //   기존: remember(hr) 안에서 mutate → side effect in derivation, recomposition trigger 누락
    //   현재: LaunchedEffect로 side effect 분리, SnapshotStateList가 recomposition 트리거
    val hrBuffer = remember { androidx.compose.runtime.mutableStateListOf<Int>() }
    LaunchedEffect(state.heartRate) {
        if (state.heartRate > 0) {
            hrBuffer.add(state.heartRate)
            if (hrBuffer.size > 3) hrBuffer.removeAt(0)
        }
    }
    val smoothedHr = if (hrBuffer.isEmpty()) state.heartRate else hrBuffer.average().toInt()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(WatchDimensions.md)
    ) {
        Text("회복 중", style = WatchTypography.titleLarge, color = CoolBlue)
        Spacer(modifier = Modifier.height(WatchDimensions.sm))

        Text(
            "HR $smoothedHr",
            style = WatchTypography.heroMedium,
            color = if (smoothedHr <= recoveryTargetHr) CoolGreen else FireOrange
        )
        Text(
            "목표 $recoveryTargetHr",
            style = WatchTypography.bodySmall,
            color = TextDim
        )

        Spacer(modifier = Modifier.height(WatchDimensions.xs))

        val min = recoveryElapsedS / 60
        val sec = recoveryElapsedS % 60
        Text(
            "%d:%02d".format(min, sec),
            style = WatchTypography.titleMedium,
            color = TextSecondary
        )

        if (recoveryState == RecoveryMonitor.State.FATIGUED) {
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(
                "회복 속도 저하",
                style = WatchTypography.bodySmall,
                color = FireRed
            )
            Text(
                "종료 권장",
                style = WatchTypography.labelSmall,
                color = FireRed
            )
        }

        Text(
            "다음: 레벨 ${(state.limitLevel.coerceAtLeast(state.currentLevel)) - 2}부터",
            style = WatchTypography.labelSmall,
            color = TextDim
        )

        Spacer(modifier = Modifier.height(WatchDimensions.sm))
        Button(
            onClick = onStop,
            modifier = Modifier.size(WatchDimensions.primaryButtonHeight),
            colors = ButtonDefaults.buttonColors(backgroundColor = FireRed)
        ) { Text("종료", style = WatchTypography.labelSmall) }
    }
}

@Composable
private fun PausedView(
    state: TrainingEngine.TrainingState,
    onResume: () -> Unit,
    onStop: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("일시정지", style = WatchTypography.titleLarge, color = FireYellow)
        Spacer(modifier = Modifier.height(WatchDimensions.sm))
        Text("레벨 ${state.currentLevel}", style = WatchTypography.titleMedium, color = TextSecondary)
        Spacer(modifier = Modifier.height(WatchDimensions.md))
        Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.md)) {
            Button(
                onClick = onResume,
                colors = ButtonDefaults.buttonColors(backgroundColor = CoolGreen)
            ) { Text("계속") }
            Button(
                onClick = onStop,
                colors = ButtonDefaults.buttonColors(backgroundColor = FireRed)
            ) { Text("종료") }
        }
    }
}

@Composable
private fun FinishedView(
    state: TrainingEngine.TrainingState,
    onBack: () -> Unit
) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        item {
            Text("훈련 완료!", style = WatchTypography.titleLarge, color = CoolGreen)
        }

        if (state.roundResults.isNotEmpty()) {
            state.roundResults.forEach { round ->
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WatchDimensions.md, vertical = WatchDimensions.xs),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("R${round.roundNumber}", style = WatchTypography.bodySmall, color = TextSecondary)
                        Text("L${round.maxLevel}", style = WatchTypography.bodySmall, color = FireOrange)
                        Text(
                            "${round.recoveryTimeS}s",
                            style = WatchTypography.bodySmall,
                            color = if (round.recoveryTimeS > 180) FireRed else TextSecondary
                        )
                        Text(
                            round.decelerationGrade.ifEmpty { "-" },
                            style = WatchTypography.bodySmall,
                            color = when (round.decelerationGrade) {
                                "A" -> CoolGreen; "B" -> TextSecondary; "C" -> FireYellow; "D" -> FireRed; else -> TextDim
                            }
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            Text(
                "총 ${state.totalReps}회",
                style = WatchTypography.titleMedium,
                color = TextPrimary
            )
        }

        item {
            Spacer(modifier = Modifier.height(WatchDimensions.md))
            Chip(
                onClick = onBack,
                label = { Text("완료", style = WatchTypography.bodySmall) },
                colors = ChipDefaults.primaryChipColors()
            )
        }
    }
}
