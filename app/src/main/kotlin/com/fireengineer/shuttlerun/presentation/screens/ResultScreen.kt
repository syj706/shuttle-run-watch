package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.components.*
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.service.ShuttleRunEngine
import com.fireengineer.shuttlerun.util.formatScore
import com.fireengineer.shuttlerun.util.formatTime

/**
 * 결과 화면 — 목업 매핑:
 * - RESULT 라벨 (OnSurface, labelSmall uppercase)
 * - 히어로 "N단계 N회" (Primary heroMedium)
 * - 점수 "N.N점" (OnBackground titleLarge)
 * - 3열 메트릭 (총 회수 / VO2max / 시간)
 * - 폰으로 전송 (SecondaryButton)
 * - 확인 (HeroButton Primary)
 *
 * WHY(v2.1.1): 기존 "1단계 0회 거대 타이틀" → 목업의 계층형 스토리 구조로 재정렬.
 */
@Composable
fun ResultScreen(
    workoutState: ShuttleRunEngine.WorkoutState,
    vo2max: Double = 0.0,
    xpEarned: Int = 0,
    rankName: String = "",
    phoneConnected: Boolean = false,
    sessionSaved: Boolean = false,
    onSendToPhone: () -> Unit = {},
    onDone: () -> Unit
) {
    var sent by remember { mutableStateOf(false) }
    val playback = workoutState.playback

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(DarkBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WatchDimensions.xs),
        contentPadding = PaddingValues(
            top = WatchDimensions.xl,
            bottom = WatchDimensions.xl
        ),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        // NEW RECORD (PR 시에만)
        if (workoutState.isPR) {
            item {
                Text(
                    text = "NEW RECORD!",
                    style = WatchTypography.labelSmall,
                    color = Success,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // RESULT 라벨 (목업 상단 eyebrow)
            item {
                Text(
                    text = "RESULT",
                    style = WatchTypography.labelSmall,
                    color = OnSurface,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 히어로: N단계 N회 (Primary heroMedium)
        item {
            Text(
                text = "${playback.level}단계 ${playback.repInStage}회",
                style = WatchTypography.heroMedium,
                color = Primary,
                textAlign = TextAlign.Center
            )
        }

        // 점수 (OnBackground titleLarge) — "5.2점"
        item {
            Text(
                text = "${formatScore(workoutState.finalScore)}점",
                style = WatchTypography.titleLarge,
                color = OnBackground,
                textAlign = TextAlign.Center
            )
        }

        // 구분 공백
        item { Spacer(modifier = Modifier.height(WatchDimensions.sm)) }

        // 3열 메트릭
        item {
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                MetricDisplay(
                    label = "총 회수",
                    value = "${playback.totalReps}",
                    modifier = Modifier.weight(1f)
                )
                MetricDisplay(
                    label = "VO2max",
                    value = if (vo2max > 0) formatScore(vo2max) else "--",
                    modifier = Modifier.weight(1f)
                )
                MetricDisplay(
                    label = "시간",
                    value = formatTime(workoutState.elapsedSeconds),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // XP / 등급 (있을 때만)
        if (xpEarned > 0) {
            item {
                Spacer(modifier = Modifier.height(WatchDimensions.xs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(WatchDimensions.lg),
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MetricDisplay("XP", "+$xpEarned")
                    if (rankName.isNotEmpty()) MetricDisplay("등급", rankName)
                }
            }
        }

        // 페이스 분석 (옵션)
        if (workoutState.paceRecords.isNotEmpty()) {
            item { SectionHeader("페이스 분석") }

            item {
                val paces = workoutState.paceRecords
                val avgPace = paces.average()
                val slowest = paces.maxOrNull() ?: 0.0
                val fastest = paces.minOrNull() ?: 0.0

                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                    MetricDisplay("평균", "${formatScore(avgPace)}초", modifier = Modifier.weight(1f))
                    MetricDisplay("최빠름", "${formatScore(fastest)}초", modifier = Modifier.weight(1f))
                    MetricDisplay("최느림", "${formatScore(slowest)}초", modifier = Modifier.weight(1f))
                }
            }

            item {
                val paces = workoutState.paceRecords
                if (paces.size >= 6) {
                    val firstHalf = paces.subList(0, paces.size / 2).average()
                    val secondHalf = paces.subList(paces.size / 2, paces.size).average()
                    // WHY(v2.2.8): firstHalf == 0 (평균 0초 페이스는 이론상 불가능하나, 테스트/버그 시 Infinity 방지)
                    val dropPct = if (firstHalf > 0.0) ((secondHalf - firstHalf) / firstHalf * 100) else 0.0

                    val color = when {
                        dropPct < 5 -> Success
                        dropPct < 15 -> FireYellow
                        else -> Alert
                    }
                    Spacer(modifier = Modifier.height(WatchDimensions.xs))
                    Text(
                        text = "후반 페이스 ${if (dropPct > 0) "+" else ""}${formatScore(dropPct)}%",
                        style = WatchTypography.bodyMedium,
                        color = color
                    )
                }
            }
        }

        // 폰 전송 (secondary chip)
        if (phoneConnected) {
            item {
                Spacer(modifier = Modifier.height(WatchDimensions.sm))
                SecondaryButton(
                    text = when {
                        sessionSaved -> "저장됨 ✓"
                        sent -> "전송 중..."
                        else -> "폰으로 전송"
                    },
                    onClick = { if (!sent && !sessionSaved) { onSendToPhone(); sent = true } }
                )
            }
        }

        // 확인 CTA (Hero Primary)
        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            HeroButton(text = "확인", onClick = onDone)
        }
    }
}
