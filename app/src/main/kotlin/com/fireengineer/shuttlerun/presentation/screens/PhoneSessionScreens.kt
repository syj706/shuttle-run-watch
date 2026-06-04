package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.components.HrBadge
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.service.FreeEngine
import com.fireengineer.shuttlerun.service.IntervalEngine
import com.fireengineer.shuttlerun.util.formatTime

/**
 * 폰 주도 세션(A-B 구간반복 / 자유 달리기)의 워치 표시 화면.
 *
 * WHY(audit 2026-06-03): 폰(StartScreen)에서 시작 → CMD_LOOP / CMD_FREE 메시지가 워치로 오면
 * ShuttleRunEngine.intervalEngine/freeEngine 이 동작하지만 **워치 UI가 없어 안 보였음**(죽은 기능).
 * 이 화면이 진행 상태(반복·시간·HR)를 표시하고 종료 버튼을 제공한다. (NavGraph가 phase RUNNING 시 자동 진입)
 */
@Composable
fun IntervalLoopScreen(state: IntervalEngine.IntervalState, onStop: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = WatchDimensions.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.padding(top = WatchDimensions.md)) { HrBadge(hr = state.heartRate) }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("A-B 구간반복", style = WatchTypography.labelSmall, color = OnSurface, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            val reps = if (state.totalRepeats > 0) "${state.currentRepeat}/${state.totalRepeats}" else "${state.currentRepeat}"
            Text(reps, style = WatchTypography.heroLarge, color = Primary)
            Text("반복", style = WatchTypography.bodyMedium, color = OnSurface)
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(formatTime(state.elapsedSeconds), style = WatchTypography.titleMedium, color = OnBackground)
        }

        Box(modifier = Modifier.padding(bottom = WatchDimensions.md)) { StopButton(onStop) }
    }
}

@Composable
fun FreeRunScreen(state: FreeEngine.FreeState, onStop: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(horizontal = WatchDimensions.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.padding(top = WatchDimensions.md)) { HrBadge(hr = state.heartRate) }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("자유 달리기", style = WatchTypography.labelSmall, color = OnSurface, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            Text(formatTime(state.elapsedSeconds), style = WatchTypography.heroLarge, color = Primary)
            if (state.heartRate > 0) {
                Spacer(modifier = Modifier.height(WatchDimensions.xs))
                Text("HR ${state.heartRate} · 평균 ${avg(state)}", style = WatchTypography.bodySmall, color = OnSurface)
            }
        }

        Box(modifier = Modifier.padding(bottom = WatchDimensions.md)) { StopButton(onStop) }
    }
}

private fun avg(state: FreeEngine.FreeState): Int =
    if (state.hrSamples > 0) (state.hrSum / state.hrSamples).toInt() else 0

@Composable
private fun StopButton(onStop: () -> Unit) {
    Button(
        onClick = onStop,
        modifier = Modifier.size(48.dp),
        colors = ButtonDefaults.buttonColors(backgroundColor = Surface, contentColor = Alert)
    ) {
        Text("✕", style = WatchTypography.titleMedium, color = Alert)
    }
}
