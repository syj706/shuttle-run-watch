package com.fireengineer.shuttlerun.phone.ui.screens.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fireengineer.shuttlerun.phone.data.InsightColor
import com.fireengineer.shuttlerun.phone.data.ReportViewModel
import com.fireengineer.shuttlerun.phone.data.WeeklyStats
import com.fireengineer.shuttlerun.phone.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

/**
 * 추이 탭 — 크로스 세션 대시보드 (v2.3.0).
 * 40-30-20-10 구조:
 *  40% 히어로: D-Day 게이지 + ACWR Traffic Light
 *  30% 보조: VO2max 최근값 + 주간 요약
 *  20% 트렌드: VO2max 스파크라인
 *  10% 인사이트 카드
 */
@Composable
fun OverviewReport(viewModel: ReportViewModel) {
    val acwr       by viewModel.acwr.collectAsState()
    val vo2Series  by viewModel.vo2maxSeries.collectAsState()
    val thisWeek   by viewModel.thisWeek.collectAsState()
    val lastWeek   by viewModel.lastWeek.collectAsState()
    val insights   by viewModel.insights.collectAsState()
    val isLoading  by viewModel.isLoading.collectAsState()

    // 시험일 — phone SharedPreferences에서 직접 읽기
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("phone_settings", android.content.Context.MODE_PRIVATE) }
    val examDateMs = prefs.getLong("target_exam_date_ms", 0L)
    val targetBeepLevel = prefs.getInt("target_beep_level", 0)

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentOrange)
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // ══════════ 40% — 히어로 ══════════

        // D-Day 게이지
        if (examDateMs > 0L) {
            DDayCard(examDateMs)
            Spacer(modifier = Modifier.height(12.dp))
        }

        // ACWR Traffic Light
        AcwrCard(acwr)

        Spacer(modifier = Modifier.height(16.dp))

        // ══════════ 30% — 보조 KPI ══════════

        // VO2max 최근값
        val latestVo2 = vo2Series.firstOrNull()?.second ?: 0.0
        if (latestVo2 > 0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OverviewKpi(
                    "최근 VO₂max",
                    "%.1f".format(latestVo2),
                    "ml/kg/min ±4.4",
                    AccentBlue,
                    Modifier.weight(1f)
                )
                if (targetBeepLevel > 0) {
                    OverviewKpi(
                        "목표 레벨",
                        "$targetBeepLevel",
                        "단계",
                        AccentOrange,
                        Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        // 주간 리포트
        if (thisWeek != null) {
            WeeklyCard(thisWeek = thisWeek!!, lastWeek = lastWeek)
            Spacer(modifier = Modifier.height(16.dp))
        }

        // ══════════ 20% — VO2max 스파크라인 ══════════

        if (vo2Series.size >= 2) {
            ReportSectionHeader("VO₂max 추이")
            ReportCard {
                Vo2Sparkline(series = vo2Series)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // ══════════ 10% — 인사이트 카드 ══════════

        if (insights.isNotEmpty()) {
            ReportSectionHeader("코치 인사이트")
            insights.forEach { insight ->
                val color = when (insight.accentColor) {
                    InsightColor.SUCCESS -> SuccessGreen
                    InsightColor.WARNING -> WarningAmber
                    InsightColor.INFO    -> AccentBlue
                }
                InsightBanner(insight.message, color)
                Spacer(modifier = Modifier.height(8.dp))
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (vo2Series.isEmpty() && thisWeek == null && insights.isEmpty()) {
            EmptyTabReport(
                icon = Icons.Default.TrendingUp,
                title = "추이 리포트",
                message = "실전 세션을 3회 이상 완료하면 추이 분석을 볼 수 있습니다."
            )
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

// ─── D-Day 게이지 ───
@Composable
private fun DDayCard(examDateMs: Long) {
    val now = System.currentTimeMillis()
    val daysLeft = ((examDateMs - now) / 86_400_000L).toInt().coerceAtLeast(0)
    val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.KOREAN).format(Date(examDateMs))

    val progress = when {
        daysLeft > 90 -> 0.1f
        daysLeft > 60 -> 0.3f
        daysLeft > 30 -> 0.6f
        daysLeft > 14 -> 0.8f
        else          -> 0.95f
    }
    val urgencyColor = when {
        daysLeft > 60 -> SuccessGreen
        daysLeft > 30 -> WarningAmber
        else          -> ErrorRed
    }

    ReportCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("목표 시험일", style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
                    Text(dateStr, style = MaterialTheme.typography.bodyLarge)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "D-$daysLeft",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold, color = urgencyColor
                        )
                    )
                    Text("일 남음", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                }
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = urgencyColor,
                trackColor = DividerColor
            )
        }
    }
}

// ─── ACWR Traffic Light ───
@Composable
private fun AcwrCard(acwr: Float?) {
    val (label, desc, color) = when {
        acwr == null       -> Triple("데이터 부족", "세션을 2주 이상 쌓으면 부하 상태를 확인할 수 있습니다.", TextTertiary)
        acwr < 0.8f        -> Triple("훈련 부족", "급성 부하가 만성 대비 낮습니다. 훈련량을 점진적으로 늘리세요.", AccentBlue)
        acwr <= 1.3f       -> Triple("최적 구간", "급성:만성 부하 비율이 안전 범위(0.8–1.3)입니다.", SuccessGreen)
        acwr <= 1.5f       -> Triple("주의", "부하 증가 속도가 빠릅니다. 내일 강도를 낮추세요.", WarningAmber)
        else               -> Triple("과부하 위험", "급성 부하 과다(${String.format("%.2f", acwr)}). 오늘은 가벼운 회복 러닝을 권장합니다.", ErrorRed)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Traffic light circle
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(color.copy(alpha = 0.15f), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (acwr != null) String.format("%.2f", acwr) else "—",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = color)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("ACWR · $label", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, color = color))
                Text(desc, style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary))
            }
        }
    }
}

// ─── 주간 카드 ───
@Composable
private fun WeeklyCard(thisWeek: WeeklyStats, lastWeek: WeeklyStats?) {
    ReportSectionHeader("이번 주 요약")
    ReportCard {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            WeeklyStatItem(
                label = "세션",
                value = "${thisWeek.sessionCount}회",
                delta = if (lastWeek != null) thisWeek.sessionCount - lastWeek.sessionCount else null
            )
            WeeklyStatItem(
                label = "총 거리",
                value = if (thisWeek.totalDistanceM >= 1000) "${"%.1f".format(thisWeek.totalDistanceM / 1000.0)}km"
                        else "${thisWeek.totalDistanceM}m",
                delta = if (lastWeek != null) (thisWeek.totalDistanceM - lastWeek.totalDistanceM) / 100 else null,
                deltaUnit = "00m"
            )
            WeeklyStatItem(
                label = "최대 왕복",
                value = "${thisWeek.maxReps}회",
                delta = if (lastWeek != null) thisWeek.maxReps - lastWeek.maxReps else null
            )
        }
    }
}

@Composable
private fun WeeklyStatItem(label: String, value: String, delta: Int?, deltaUnit: String = "") {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        if (delta != null && delta != 0) {
            val sign = if (delta > 0) "+" else ""
            Text(
                "$sign$delta$deltaUnit",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (delta > 0) SuccessGreen else ErrorRed
                )
            )
        }
    }
}

// ─── VO2max 스파크라인 (간단 Canvas) ───
@Composable
private fun Vo2Sparkline(series: List<Pair<Long, Double>>) {
    if (series.size < 2) {
        Text("데이터가 더 쌓이면 추이를 볼 수 있습니다.", style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary))
        return
    }

    val recent = series.sortedBy { it.first }.takeLast(10)
    val maxVo2 = recent.maxOf { it.second }
    val minVo2 = recent.minOf { it.second }.coerceAtMost(maxVo2 - 1.0)
    val rangeVo2 = (maxVo2 - minVo2).coerceAtLeast(1.0)
    val latestVo2 = recent.last().second
    val firstVo2 = recent.first().second
    val totalDelta = latestVo2 - firstVo2

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("%.1f".format(latestVo2), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = AccentBlue))
            Text("ml/kg/min", style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
        }
        val deltaColor = if (totalDelta >= 0) SuccessGreen else ErrorRed
        val sign = if (totalDelta >= 0) "+" else ""
        Text(
            "${sign}${"%.1f".format(totalDelta)} (${recent.size}세션)",
            style = MaterialTheme.typography.bodyMedium.copy(color = deltaColor)
        )
    }

    Spacer(modifier = Modifier.height(12.dp))

    androidx.compose.foundation.Canvas(
        modifier = Modifier.fillMaxWidth().height(80.dp)
    ) {
        val w = size.width
        val h = size.height
        val stepX = w / (recent.size - 1).toFloat()
        val points = recent.mapIndexed { i, (_, vo2) ->
            val x = i * stepX
            val y = h - ((vo2 - minVo2) / rangeVo2 * h).toFloat()
            androidx.compose.ui.geometry.Offset(x, y.coerceIn(0f, h))
        }

        // 연결선
        for (i in 0 until points.size - 1) {
            drawLine(
                color = AccentBlue.copy(alpha = 0.6f),
                start = points[i],
                end = points[i + 1],
                strokeWidth = 3.dp.toPx()
            )
        }
        // 데이터 점
        points.forEach { pt ->
            drawCircle(color = AccentBlue, radius = 5.dp.toPx(), center = pt)
        }
    }
}

// ─── 공통 KPI 위젯 ───
@Composable
private fun OverviewKpi(label: String, value: String, unit: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = color))
            Text(unit, style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
        }
    }
}

