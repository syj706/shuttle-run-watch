package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.components.*
import com.fireengineer.shuttlerun.presentation.theme.*

/**
 * 홈 화면 — mockup-home-v2 기반 재설계.
 *
 * WHY: 기존 2행 CompactChip 그리드는 워치 원형에서 터치 타겟이 작고,
 * 시각 계층이 약함. 목업 v2는 히어로 CTA + 세로 풀폭 메뉴 4개로
 * Fitts' Law(자주 쓰는 버튼 크게) 적용 + 하단 스크롤 자연스러움.
 *
 * 디버그 진입점은 SettingsScreen으로 이동 (홈 첫인상 정리).
 */
@Composable
fun HomeScreen(
    quickStartEnabled: Boolean,
    onQuickStartToggle: (Boolean) -> Unit,
    onStart: (quickStart: Boolean) -> Unit,
    onCalibration: () -> Unit,
    onSettings: () -> Unit,
    onHistory: () -> Unit,
    onDebug: () -> Unit = {},  // NavGraph에서 전달받아 SettingsScreen으로 넘김 (HomeScreen 내부 미사용)
    onTraining: () -> Unit = {},
    weeklyTurns: Int = 0,
    weeklyTurnLimit: Int = 80,
    fatigueScore: Int = 0,
    acwr: Double = 0.0,
    acwrRisk: String = "",
    workoutInProgress: Boolean = false,
    onResumeWorkout: () -> Unit = {}
) {
    ScalingLazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WatchDimensions.xs),
        contentPadding = PaddingValues(
            top = WatchDimensions.xl,
            bottom = WatchDimensions.xl
        ),
        autoCentering = AutoCenteringParams(itemIndex = 1)
    ) {
        // 브랜드 서브라벨 — JetBrains Mono 느낌 (모노스페이스 + 넓은 자간)
        item {
            Text(
                text = "CB · SHUTTLE RUN HELPER",
                style = WatchTypography.labelSmall.copy(letterSpacing = 2.sp),
                color = OnSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 앱 타이틀
        item {
            Text(
                text = "CB 셔틀런 헬퍼",
                style = WatchTypography.titleLarge,
                color = Primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = WatchDimensions.sm)
            )
        }

        // 진행 중 운동 복귀 (있을 때만)
        if (workoutInProgress) {
            item {
                HeroButton(
                    text = "운동 계속하기",
                    onClick = onResumeWorkout,
                    color = Alert
                )
            }
        }

        // 시작 CTA
        item {
            HeroButton(
                text = if (quickStartEnabled) "▶ 빠른시작" else "▶ 시작",
                onClick = { onStart(quickStartEnabled) },
                enabled = !workoutInProgress
            )
        }

        // 빠른시작 토글
        item {
            ToggleChip(
                checked = quickStartEnabled,
                onCheckedChange = onQuickStartToggle,
                label = { Text("빠른시작 (51초~)", style = WatchTypography.labelSmall) },
                toggleControl = {
                    Icon(
                        imageVector = ToggleChipDefaults.switchIcon(checked = quickStartEnabled),
                        contentDescription = "빠른시작"
                    )
                },
                modifier = Modifier.fillMaxWidth(WatchDimensions.chipWideFraction)
            )
        }

        // 피로도/ACWR 요약 한 줄
        item {
            if (fatigueScore > 0 || acwr > 0.1) {
                val fatigueColor = when {
                    fatigueScore >= 80 -> Alert
                    fatigueScore >= 50 -> FireYellow
                    else -> Success
                }
                val summary = buildString {
                    append("● 피로 $fatigueScore%")
                    if (acwr > 0.1) append(" · 부하 ${"%.1f".format(acwr)}")
                    if (acwrRisk.isNotEmpty() && acwrRisk != "NORMAL") append(" · $acwrRisk")
                }
                Text(
                    text = summary,
                    style = WatchTypography.labelSmall,
                    color = fatigueColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = "이번 주 턴: $weeklyTurns/$weeklyTurnLimit",
                    style = WatchTypography.labelSmall,
                    color = if (weeklyTurns >= weeklyTurnLimit) Alert else OnSurface,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 구분선 (가로 50%, 미세)
        item {
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
            ShuttleDivider()
            Spacer(modifier = Modifier.height(WatchDimensions.xs))
        }

        // 메뉴 — 세로 풀폭 (한 단에 하나씩 스크롤)
        item {
            HomeMenuChip(
                label = "훈련",
                iconEmoji = "▶",
                onClick = onTraining,
                color = Success,
                contentColor = Color.Black
            )
        }
        item {
            HomeMenuChip(
                label = "기록",
                iconEmoji = "\uD83D\uDCCB",  // 📋
                onClick = onHistory
            )
        }
        item {
            HomeMenuChip(
                label = "거리측정",
                iconEmoji = "\uD83D\uDCCD",  // 📍
                onClick = onCalibration
            )
        }
        item {
            HomeMenuChip(
                label = "설정",
                iconEmoji = "⚙",
                onClick = onSettings
            )
        }
    }
}

/**
 * 홈 전용 메뉴 칩 — 풀폭(84%) · 48dp · 왼쪽 아이콘 + 라벨 + 오른쪽 화살표.
 *
 * WHY: 목업 v2 세로 메뉴 요구사항. 기존 WideChip은 secondaryLabel 중심이라
 *      아이콘/화살표 분리 패턴에 맞지 않음. 홈에만 쓰이는 표현이라 private.
 *      (추후 다른 화면도 쓰면 ShuttleComponents.kt로 승격)
 */
@Composable
private fun HomeMenuChip(
    label: String,
    onClick: () -> Unit,
    iconEmoji: String? = null,
    color: Color = Surface,
    contentColor: Color = OnBackground
) {
    Chip(
        onClick = onClick,
        label = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = WatchTypography.bodyMedium,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "→",
                    style = WatchTypography.bodyMedium,
                    color = if (contentColor == Color.Black) Color.Black.copy(alpha = 0.5f)
                            else OnSurface
                )
            }
        },
        icon = iconEmoji?.let {
            {
                Text(
                    text = it,
                    style = WatchTypography.bodyMedium,
                    color = contentColor
                )
            }
        },
        colors = ChipDefaults.chipColors(
            backgroundColor = color,
            contentColor = contentColor
        ),
        modifier = Modifier
            .fillMaxWidth(WatchDimensions.chipWideFraction)
            .height(WatchDimensions.primaryButtonHeight)
    )
}
