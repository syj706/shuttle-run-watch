package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.components.CircularProgress
import com.fireengineer.shuttlerun.presentation.components.HrBadge
import com.fireengineer.shuttlerun.presentation.components.SecondaryButton
import com.fireengineer.shuttlerun.presentation.theme.*

/**
 * 회복심박(HRR1) 측정 화면 — 테스트 종료 후 60초간 심박 하강을 측정.
 *
 * HRR1 = 종료 직후 HR − 60초 후 HR. >40 우수 / 30~40 양호 / 20~30 보통 / <20 미흡.
 *
 * WHY(audit 2026-06-03): 종료 즉시 ExerciseService를 내리면 HR 스트림이 끊겨
 * HRR1을 측정할 수 없었음(기능이 코드만 있고 죽어 있었음). 이 화면이 60초 동안
 * HR을 유지·공급하며 측정한 뒤 결과 화면으로 넘긴다. (NavGraph가 호출 전에
 * sessionCollector.startRecoveryTracking()으로 추적 시작)
 */
@Composable
fun RecoveryScreen(
    currentHr: Int,
    peakHr: Int,
    onComplete: () -> Unit
) {
    var remaining by remember { mutableIntStateOf(RECOVERY_SECONDS) }
    var done by remember { mutableStateOf(false) }

    fun finish() {
        if (!done) {
            done = true
            onComplete()
        }
    }

    LaunchedEffect(Unit) {
        while (remaining > 0) {
            kotlinx.coroutines.delay(1000)
            remaining--
        }
        finish()
    }

    val drop = (peakHr - currentHr).coerceAtLeast(0)
    val progress = 1f - remaining.toFloat() / RECOVERY_SECONDS

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentAlignment = Alignment.Center
    ) {
        CircularProgress(
            progress = progress,
            progressColor = Primary,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = WatchDimensions.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 상단: 현재 HR
                Box(modifier = Modifier.padding(top = WatchDimensions.md)) {
                    HrBadge(hr = currentHr)
                }

                // 중앙: 카운트다운 + 실시간 HRR
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "회복 측정",
                        style = WatchTypography.labelSmall,
                        color = OnSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(WatchDimensions.xs))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$remaining",
                            style = WatchTypography.heroLarge,
                            color = Primary
                        )
                        Text(
                            text = "초",
                            style = WatchTypography.bodyMedium,
                            color = OnSurface,
                            modifier = Modifier.padding(bottom = WatchDimensions.xs)
                        )
                    }
                    Spacer(modifier = Modifier.height(WatchDimensions.xs))
                    Text(
                        text = "↓ $drop bpm",
                        style = WatchTypography.titleMedium,
                        color = Success
                    )
                    Text(
                        text = "가만히 서서 호흡",
                        style = WatchTypography.labelSmall,
                        color = OnSurface,
                        textAlign = TextAlign.Center
                    )
                }

                // 하단: 건너뛰기
                Box(modifier = Modifier.padding(bottom = WatchDimensions.md)) {
                    SecondaryButton(text = "건너뛰기", onClick = { finish() })
                }
            }
        }
    }
}

private const val RECOVERY_SECONDS = 60
