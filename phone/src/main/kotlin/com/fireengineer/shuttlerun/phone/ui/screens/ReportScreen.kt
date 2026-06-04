package com.fireengineer.shuttlerun.phone.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.collectAsState
import com.fireengineer.shuttlerun.phone.data.ReportViewModel
import com.fireengineer.shuttlerun.phone.data.SessionDetail
import com.fireengineer.shuttlerun.phone.data.SessionRepository
import com.fireengineer.shuttlerun.phone.ui.components.HrTimelineChart
import com.fireengineer.shuttlerun.phone.ui.components.HrZoneDonutChart
import com.fireengineer.shuttlerun.phone.ui.components.LevelProgressionChart
import com.fireengineer.shuttlerun.phone.ui.screens.reports.FreeReport
import com.fireengineer.shuttlerun.phone.ui.screens.reports.IntervalReport
import com.fireengineer.shuttlerun.phone.ui.screens.reports.OverviewReport
import com.fireengineer.shuttlerun.phone.ui.screens.reports.TrainingReport
import com.fireengineer.shuttlerun.phone.ui.theme.*

// WHY(audit 2026-06-03): 손목 IMU 보행/부상 지표 표시 토글. 손목=팔스윙이라 보행역학(GCT·비대칭·
// 경골충격) 측정 타당성이 낮음(연구 다수). 오해 소지로 기본 숨김. 재표시하려면 true.
private const val SHOW_WRIST_GAIT_METRICS = false

/**
 * 리포트 화면 — 세션 타입별 리포트 스위처.
 * 세그먼트 탭으로 실전/구간/훈련/자유 리포트 전환.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(viewModel: ReportViewModel) {
    var selectedType by remember { mutableStateOf("REAL") }

    val latestRealSession by viewModel.latestRealSession.collectAsState()
    val latestIntervalSession by viewModel.latestIntervalSession.collectAsState()
    val latestTrainingSession by viewModel.latestTrainingSession.collectAsState()
    val latestTrainingSubMode by viewModel.latestTrainingSubMode.collectAsState()
    val latestFreeSession by viewModel.latestFreeSession.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
    ) {
        // 5탭: 실전 / 구간 / 훈련 / 자유 / 추이
        val types  = listOf("REAL", "INTERVAL", "TRAINING", "FREE", "TREND")
        val labels = listOf("실전",  "구간",     "훈련",     "자유", "추이")
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            labels.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = selectedType == types[idx],
                    onClick = { selectedType = types[idx] },
                    shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        when (selectedType) {
            "REAL"     -> RealReport(latestRealSession)
            "INTERVAL" -> IntervalReport(latestIntervalSession)
            "TRAINING" -> TrainingReport(latestTrainingSession, latestTrainingSubMode)
            "FREE"     -> FreeReport(latestFreeSession)
            "TREND"    -> OverviewReport(viewModel)
        }
    }
}

/**
 * 실전 리포트 — 삼성헬스 스타일.
 * 구조: 요약 히어로 → KPI 카드 그리드 → HR 존 → 보행역학 → 피로분석 → 부상위험
 */
@Composable
private fun RealReport(latestSession: SessionDetail?) {
    if (latestSession == null) {
        EmptyReportScreen()
        return
    }

    val session = latestSession
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // === 히어로 섹션 ===
        HeroCard(session)

        Spacer(modifier = Modifier.height(16.dp))

        // === KPI 그리드 (2열) ===
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard("VO2max", "%.1f".format(session.vo2max), "ml/kg/min ±4.4", AccentBlue, Modifier.weight(1f))
            KpiCard("칼로리", "%.0f".format(session.caloriesKcal), "kcal", AccentOrange, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard("러닝파워", "%.0f".format(session.runningPowerW), "W", AccentBlue, Modifier.weight(1f))
            KpiCard("EPOC", "%.1f".format(session.epocMl), "ml O₂/kg", AccentOrange, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard("TRIMP", "%.0f".format(session.trimpScore), "점", Color(0xFF9C27B0), Modifier.weight(1f))
            KpiCard("심박드리프트", "%.1f".format(session.cardiacDriftPct), "%", warningColor(session.cardiacDriftPct, 5.0), Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // === HR 존 분포 ===
        SectionHeader("심박 존 분포")
        HrZoneDonutChart(session.hrZoneDistribution)

        Spacer(modifier = Modifier.height(24.dp))

        // === 심박 통계 ===
        SectionHeader("심박")
        SectionCard {
            StatRow("평균 심박", "${session.hrAvg} bpm")
            StatRow("최대 심박", "${session.hrMax} bpm")
            StatRow("회복심박 (30초)", "${session.recovery30s} bpm")
            StatRow("회복심박 (60초)", "${session.recovery60s} bpm")
            StatRow("HRV (RMSSD)", "%.1f ms".format(session.hrvPostRmssd))
        }

        // === HR Timeline Chart ===
        if (session.hrSamples.size >= 2) {
            Spacer(modifier = Modifier.height(12.dp))
            HrTimelineChart(session.hrSamples)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // WHY(audit 2026-06-03): 손목 IMU 보행/부상 지표 — 측정 타당성 낮아 기본 숨김(SHOW_WRIST_GAIT_METRICS).
        if (SHOW_WRIST_GAIT_METRICS) {
        // === 보행 역학 ===
        SectionHeader("보행 역학")
        SectionCard {
            StatRow("지면접촉시간 (GCT)", "≈ %.0f ms".format(session.avgGctMs))
            // WHY(3.5): 손목 센서 GCT는 131개 연구 중 10% 미만 검증 (Sports Med 2022)
            Text(
                text = "손목 센서 추정값 (±40%). 임상 검증되지 않음.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
            StatRow("수직진동", "%.1f cm".format(session.avgVerticalOscCm))
            StatRow("평균 보폭", "%.2f m".format(session.avgStrideLengthM))
            StatRow("턴 효율", "${session.avgTurnEfficiencyMs} ms")
            StatRow("좌우 비대칭", "%.1f%%".format(session.asymmetryPct),
                valueColor = warningColor(session.asymmetryPct, 10.0))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // === 피로 분석 ===
        SectionHeader("피로 분석")
        SectionCard {
            // WHY(audit 2026-06-03): "신경근 피로" 게이지 제거 — "복합 피로지수"와 동일 값(중복)이었음.
            FatigueGauge("복합 피로지수", session.fatigueIndex, 100.0)
            Spacer(modifier = Modifier.height(16.dp))
            StatRow("GCT 페이드", "%.1f%%".format(session.gctFadePct),
                valueColor = warningColor(session.gctFadePct, 15.0))
            StatRow("보폭 감소", "%.1f%%".format(session.strideFadePct),
                valueColor = warningColor(session.strideFadePct, 10.0))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // === 부상 위험 ===
        SectionHeader("부상 위험 분석")
        InjuryRiskCard(session)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // === 회복 심박 ===
        if (session.recoveryHrr1 > 0 || session.recoveryCurve.isNotEmpty()) {
            SectionHeader("회복 심박")
            RecoveryHrCard(session)
            Spacer(modifier = Modifier.height(24.dp))
        }

        // === 피로 유형 분석 ===
        if (session.fatigueType.isNotEmpty()) {
            SectionHeader("피로 유형 분석")
            FatigueTypeCard(session)
            Spacer(modifier = Modifier.height(24.dp))
        }

        // === 레벨별 상세 ===
        if (session.levelDetails.isNotEmpty()) {
            SectionHeader("레벨별 상세")
            if (session.levelDetails.size >= 2) {
                LevelProgressionChart(session.levelDetails)
                Spacer(modifier = Modifier.height(12.dp))
            }
            LevelDetailsTable(session)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // === 보행 데이터 신뢰도 ===
        if (SHOW_WRIST_GAIT_METRICS) GaitConfidenceDisclaimer(session.gaitConfidenceNote)

        Spacer(modifier = Modifier.height(16.dp))

        // === CSV 내보내기 ===
        val context = LocalContext.current
        CsvExportButton(context, session)

        Spacer(modifier = Modifier.height(32.dp))
    }
}

// IntervalReport / TrainingReport / FreeReport / OverviewReport
// → phone/ui/screens/reports/ 디렉토리의 개별 파일로 이동 (v2.3.0)

// === 컴포넌트 ===

@Composable
private fun HeroCard(session: SessionDetail) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardElevated),
        shape = CardShape
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("최종 결과", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "Level ${session.maxLevel}",
                    fontSize = 48.sp, fontWeight = FontWeight.Bold, color = AccentOrange
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "${session.totalReps}회",
                    fontSize = 24.sp, color = TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "%.1f점  |  ${session.totalDistanceM}m  |  ${formatTime(session.totalTimeS)}".format(session.finalScore),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(session.timestamp.take(16), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun KpiCard(label: String, value: String, unit: String, accentColor: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = accentColor)
            Text(unit, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun StatRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, color = valueColor))
    }
}

@Composable
private fun HrZoneBar(zones: List<Double>) {
    if (zones.size < 5) return
    val zoneColors = listOf(HrZone1, HrZone2, HrZone3, HrZone4, HrZone5)
    val zoneLabels = listOf("워밍업", "지방연소", "유산소", "무산소", "최대")

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 수평 스택 바
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(SmallCardShape)
            ) {
                zones.forEachIndexed { i, pct ->
                    if (pct > 0) {
                        Box(
                            modifier = Modifier
                                .weight(pct.toFloat().coerceAtLeast(0.01f))
                                .fillMaxHeight()
                                .background(zoneColors[i])
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            zones.forEachIndexed { i, pct ->
                if (pct > 0.5) {
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(zoneColors[i])
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Zone ${i + 1} ${zoneLabels[i]}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text("%.0f%%".format(pct), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun FatigueGauge(label: String, value: Double, max: Double) {
    val ratio = (value / max).coerceIn(0.0, 1.0).toFloat()
    val color = when {
        value < 30 -> FatigueGood
        value < 60 -> FatigueModerate
        else -> FatigueSevere
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("%.0f / %.0f".format(value, max), style = MaterialTheme.typography.labelMedium.copy(color = color))
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { ratio },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(SmallCardShape),
            color = color,
            trackColor = DividerColor,
        )
    }
}

@Composable
private fun InjuryRiskCard(session: SessionDetail) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 비대칭 경고
            InjuryItem(
                label = "좌우 비대칭",
                value = session.asymmetryPct,
                threshold = 10.0,
                unit = "%",
                warningMsg = "10% 초과 시 부상 위험 증가 (Meardon et al.)"
            )
            Spacer(modifier = Modifier.height(12.dp))
            // 충격부하
            InjuryItem(
                label = "최대 충격",
                value = session.peakImpactG,
                threshold = 8.0,
                unit = "g",
                warningMsg = "8g 초과 시 경골 스트레스 프랙처 위험"
            )
            Spacer(modifier = Modifier.height(12.dp))
            // GCT 페이드 (신경근 피로)
            InjuryItem(
                label = "GCT 페이드",
                value = session.gctFadePct,
                threshold = 20.0,
                unit = "%",
                warningMsg = "20% 초과 시 신경근 피로 — 관절 보호 기능 저하"
            )
            Spacer(modifier = Modifier.height(12.dp))
            // 총 충격부하
            StatRow("누적 충격부하", "%.0f g·reps".format(session.totalImpactLoad))
        }
    }
}

@Composable
private fun InjuryItem(label: String, value: Double, threshold: Double, unit: String, warningMsg: String) {
    val isWarning = value > threshold
    val color = if (isWarning) ErrorRed else SuccessGreen
    val statusText = if (isWarning) "주의" else "정상"

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (isWarning) {
                Text(warningMsg, style = MaterialTheme.typography.bodySmall.copy(color = ErrorRed))
            }
        }
        Text(
            "%.1f%s (%s)".format(value, unit, statusText),
            style = MaterialTheme.typography.labelMedium.copy(color = color)
        )
    }
}

@Composable
private fun LevelDetailsTable(session: SessionDetail) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 헤더
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("Lv", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.8f))
                Text("HR", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("SPM", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("GCT", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("턴", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            }
            HorizontalDivider(color = DividerColor, modifier = Modifier.padding(vertical = 8.dp))

            session.levelDetails.forEach { ld ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text("${ld.level}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(0.8f))
                    Text("${ld.avgHr}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text("${ld.avgCadence}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text("%.0f".format(ld.avgGctMs), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                    Text("${ld.avgTurnEfficiencyMs}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun EmptyReportScreen() {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // 히어로 카드 (빈 상태)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = CardElevated),
            shape = CardShape
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("최종 결과", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Text("- -", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = AccentOrange.copy(alpha = 0.3f))
                Spacer(modifier = Modifier.height(8.dp))
                Text("워치에서 테스트 후 결과를 전송하면\n여기에 상세 리포트가 표시됩니다",
                    style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // KPI 빈 카드
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EmptyKpiCard("VO2max", "ml/kg/min", Modifier.weight(1f))
            EmptyKpiCard("칼로리", "kcal", Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EmptyKpiCard("러닝파워", "W", Modifier.weight(1f))
            EmptyKpiCard("EPOC", "ml O₂/kg", Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(24.dp))

        // 빈 섹션들
        EmptySectionCard("심박 존 분포")
        Spacer(modifier = Modifier.height(16.dp))
        EmptySectionCard("보행 역학")
        Spacer(modifier = Modifier.height(16.dp))
        EmptySectionCard("피로 분석")
        Spacer(modifier = Modifier.height(16.dp))
        EmptySectionCard("부상 위험 분석")

        Spacer(modifier = Modifier.height(32.dp))
    }
}

@Composable
private fun EmptyKpiCard(label: String, unit: String, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            Text("--", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TextTertiary)
            Text(unit, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun EmptySectionCard(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("데이터 없음", style = MaterialTheme.typography.bodyMedium.copy(color = TextTertiary))
        }
    }
}

@Composable
private fun RecoveryHrCard(session: SessionDetail) {
    val ratingColor = when (session.recoveryRating) {
        "우수" -> SuccessGreen
        "양호" -> AccentBlue
        "보통" -> AccentOrange
        "미흡" -> ErrorRed
        else -> TextSecondary
    }
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("HRR1 (1분 회복심박)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${session.recoveryHrr1} bpm",
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, color = ratingColor
                )
            }
            if (session.recoveryRating.isNotEmpty()) {
                Surface(
                    color = ratingColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        session.recoveryRating,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge.copy(color = ratingColor)
                    )
                }
            }
        }
        if (session.recoveryCurve.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text("회복 곡선 (60초)", style = MaterialTheme.typography.bodySmall)
            Spacer(modifier = Modifier.height(4.dp))
            // Simple text representation of recovery curve
            val curveText = session.recoveryCurve.mapIndexed { i, hr ->
                "${i * (60 / session.recoveryCurve.size)}s:$hr"
            }.joinToString("  ")
            Text(curveText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun FatigueTypeCard(session: SessionDetail) {
    val typeLabel = when (session.fatigueType) {
        "CLIFF_EDGE" -> "절벽형 피로"
        "GRADUAL_FADE" -> "점진적 페이드"
        else -> session.fatigueType
    }
    val typeColor = when (session.fatigueType) {
        "CLIFF_EDGE" -> ErrorRed
        "GRADUAL_FADE" -> AccentOrange
        else -> TextSecondary
    }
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = typeColor.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    typeLabel,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelLarge.copy(color = typeColor, fontWeight = FontWeight.Bold)
                )
            }
        }
        if (session.fatigueDescription.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(session.fatigueDescription, style = MaterialTheme.typography.bodyMedium)
        }
        if (session.fatigueRecommendation.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                session.fatigueRecommendation,
                style = MaterialTheme.typography.bodySmall.copy(color = AccentBlue)
            )
        }
    }
}

@Composable
private fun GaitConfidenceDisclaimer(note: String) {
    val displayNote = note.ifEmpty { "Estimated from wrist-worn sensor. Not clinically validated." }
    Text(
        displayNote,
        style = MaterialTheme.typography.bodySmall.copy(
            fontStyle = FontStyle.Italic,
            color = TextTertiary
        ),
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun CsvExportButton(context: Context, session: SessionDetail) {
    val repo = remember { SessionRepository(context) }
    Button(
        onClick = {
            val csv = repo.exportToCsv(session)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_TEXT, csv)
                putExtra(Intent.EXTRA_SUBJECT, "CB Shuttle Run - ${session.timestamp.take(10)}")
            }
            context.startActivity(Intent.createChooser(intent, "CSV Export"))
        },
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
        shape = CardShape
    ) {
        Icon(Icons.Default.Share, contentDescription = "CSV 내보내기", modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("CSV Export")
    }
}

private fun warningColor(value: Double, threshold: Double): Color =
    if (value > threshold) ErrorRed else SuccessGreen

private fun formatTime(seconds: Int): String {
    val min = seconds / 60
    val sec = seconds % 60
    return "${min}:${sec.toString().padStart(2, '0')}"
}

// === Android Studio Preview ===

// ReportScreen Preview는 ViewModel 의존성으로 인해 개별 탭 파일에서 관리.
