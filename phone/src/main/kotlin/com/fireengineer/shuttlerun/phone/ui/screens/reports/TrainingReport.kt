package com.fireengineer.shuttlerun.phone.ui.screens.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fireengineer.shuttlerun.phone.data.SessionDetail
import com.fireengineer.shuttlerun.phone.ui.components.HrTimelineChart
import com.fireengineer.shuttlerun.phone.ui.components.HrZoneDonutChart
import com.fireengineer.shuttlerun.phone.ui.components.LevelProgressionChart
import com.fireengineer.shuttlerun.phone.ui.theme.*

private val SUB_MODE_LABELS = mapOf(
    "REPEAT_ROUNDS"   to "반복 라운드",
    "YOYO_IR1"        to "Yo-Yo IR1",
    "EXTENDED_40M"    to "40m 턴 훈련",
    "SHUTTLE_LADDER"  to "래더 훈련",
)

/**
 * 훈련 모드 리포트 (v2.3.0).
 * 서브모드(반복라운드/Yo-Yo/40m턴/래더)에 따라 맞춤 섹션 표시.
 * 공통 상단(히어로·HR타임라인·HR존) + 모드별 특화 섹션.
 */
@Composable
fun TrainingReport(session: SessionDetail?, subMode: String?) {
    if (session == null) {
        EmptyTabReport(
            icon = Icons.Default.DirectionsRun,
            title = "훈련 리포트",
            message = "훈련 세션을 완료하면 여기서 상세 분석을 볼 수 있습니다."
        )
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

        // ── 공통 히어로 ──
        val modeLabel = SUB_MODE_LABELS[subMode] ?: "훈련"
        ReportCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(modeLabel, style = MaterialTheme.typography.labelMedium.copy(color = AccentOrange))
                    Text(
                        "총 ${session.totalTimeS / 60}분 ${session.totalTimeS % 60}초",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("칼로리", style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
                    Text(
                        "%.0f".format(session.caloriesKcal),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold, color = AccentOrange
                        )
                    )
                    Text("kcal", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ── 공통 KPI ──
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniKpi("평균 HR",   "${session.hrAvg}",             "bpm",      AccentOrange,   Modifier.weight(1f))
            MiniKpi("HR Max",    "${session.hrMax}",             "bpm",      ErrorRed,       Modifier.weight(1f))
            MiniKpi("TRIMP",     "%.0f".format(session.trimpScore), "AU",    WarningAmber,   Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── 공통 HR 타임라인 ──
        if (session.hrSamples.isNotEmpty()) {
            ReportSectionHeader("HR 타임라인")
            ReportCard {
                HrTimelineChart(hrSamples = session.hrSamples)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // ── 모드별 특화 섹션 ──
        when (subMode) {
            "REPEAT_ROUNDS"  -> RepeatRoundsSection(session)
            "YOYO_IR1"       -> YoyoSection(session)
            "EXTENDED_40M"   -> FortyMSection(session)
            "SHUTTLE_LADDER" -> LadderSection(session)
            else             -> GenericTrainingSection(session)
        }

        // ── 공통 HR 존 ──
        if (session.hrZoneDistribution.isNotEmpty()) {
            ReportSectionHeader("심박존 분포")
            ReportCard {
                HrZoneDonutChart(zones = session.hrZoneDistribution)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

// ─── 반복 라운드 ───
@Composable
private fun RepeatRoundsSection(session: SessionDetail) {
    val hrr1 = session.recoveryHrr1
    ReportSectionHeader("회복 분석")
    ReportCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1분 회복 심박", style = MaterialTheme.typography.bodyLarge)
                Text("${hrr1} bpm↓", style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = if (hrr1 >= 20) SuccessGreen else if (hrr1 >= 12) WarningAmber else ErrorRed
                ))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("HRV (RMSSD)", style = MaterialTheme.typography.bodyLarge)
                Text("%.1f ms".format(session.hrvPostRmssd), style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold, color = AccentBlue
                ))
            }
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    val (rating, ratingColor) = when {
        hrr1 >= 20 -> "우수" to SuccessGreen
        hrr1 >= 12 -> "양호" to WarningAmber
        else       -> "개선 필요" to ErrorRed
    }
    InsightBanner("1분 회복 ${hrr1}bpm 감소 — 심폐 회복 $rating", ratingColor)
    Spacer(modifier = Modifier.height(16.dp))
}

// ─── Yo-Yo IR1 ───
@Composable
private fun YoyoSection(session: SessionDetail) {
    if (session.levelDetails.isEmpty()) return

    ReportSectionHeader("Yo-Yo 레벨 진행")
    ReportCard {
        LevelProgressionChart(levelDetails = session.levelDetails)
    }
    Spacer(modifier = Modifier.height(12.dp))

    // VO2max 추정 (Bangsbo 공식: VO2max = 31.025 + 3.238×speed - 3.248×age + 0.1536×speed×age / simplified)
    val vo2 = session.vo2max
    val peakLevel = session.maxLevel
    if (vo2 > 0) {
        InsightBanner(
            text = "레벨 ${peakLevel} 도달 — VO₂max 추정 ${"%.1f".format(vo2)} ml/kg/min (Bangsbo 공식)",
            accentColor = AccentBlue
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

// ─── 40m 턴 훈련 ───
@Composable
private fun FortyMSection(session: SessionDetail) {
    ReportSectionHeader("충격 분석")
    ReportCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricRow("누적 충격 부하",  "%.1f AU".format(session.totalImpactLoad), WarningAmber)
            MetricRow("피크 충격",       "%.1f g".format(session.peakImpactG),      ErrorRed)
            MetricRow("비대칭",          "%.1f%%".format(session.asymmetryPct),       if (session.asymmetryPct > 10) ErrorRed else SuccessGreen)
            MetricRow("GCT 페이드",      "%.1f%%".format(session.gctFadePct),          if (session.gctFadePct > 5) WarningAmber else TextSecondary)
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    val consistency = if (session.asymmetryPct < 5) "안정" else "불안정"
    InsightBanner("좌우 비대칭 ${session.asymmetryPct.toInt()}% — 감속 일관성 $consistency", if (session.asymmetryPct < 5) SuccessGreen else WarningAmber)
    Spacer(modifier = Modifier.height(16.dp))
}

// ─── 래더 ───
@Composable
private fun LadderSection(session: SessionDetail) {
    if (session.levelDetails.size >= 2) {
        ReportSectionHeader("단계별 진행")
        ReportCard {
            LevelProgressionChart(levelDetails = session.levelDetails)
        }
        Spacer(modifier = Modifier.height(12.dp))
        val first = session.levelDetails.first().avgHr
        val last = session.levelDetails.last().avgHr
        val hrIncreasePct = if (first > 0) ((last - first).toDouble() / first * 100) else 0.0
        InsightBanner(
            text = "첫 단계 대비 마지막 단계 HR +${"%.0f".format(hrIncreasePct)}% — 거리별 부하 비율 ${if (hrIncreasePct < 20) "정상" else "높음"}",
            accentColor = if (hrIncreasePct < 20) SuccessGreen else WarningAmber
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

// ─── 서브모드 미분류 ───
@Composable
private fun GenericTrainingSection(session: SessionDetail) {
    if (session.levelDetails.isNotEmpty()) {
        ReportSectionHeader("레벨별 진행")
        ReportCard {
            LevelProgressionChart(levelDetails = session.levelDetails)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun MetricRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, color = valueColor))
    }
}
