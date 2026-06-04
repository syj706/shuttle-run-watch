package com.fireengineer.shuttlerun.phone.ui.screens.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fireengineer.shuttlerun.phone.data.SessionDetail
import com.fireengineer.shuttlerun.phone.ui.components.HrTimelineChart
import com.fireengineer.shuttlerun.phone.ui.components.HrZoneDonutChart
import com.fireengineer.shuttlerun.phone.ui.theme.*

/**
 * 구간반복(A-B) 세션 리포트 (v2.3.0).
 * 섹션: 히어로 → KPI 그리드 → HR 타임라인 → HR 존 도넛 → 인사이트
 */
@Composable
fun IntervalReport(session: SessionDetail?) {
    if (session == null) {
        EmptyTabReport(
            icon = Icons.Default.Repeat,
            title = "구간 리포트",
            message = "구간반복(A-B) 세션을 완료하면 여기서 상세 분석을 볼 수 있습니다."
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

        // ── 히어로 ──
        ReportCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("구간 반복", style = MaterialTheme.typography.labelMedium.copy(color = TextTertiary))
                    Text(
                        "총 ${session.totalTimeS / 60}분 ${session.totalTimeS % 60}초",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("HR 최고", style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
                    Text(
                        "${session.hrMax}",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold, color = AccentOrange
                        )
                    )
                    Text("bpm", style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // ── KPI 그리드 ──
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniKpi("평균 HR", "${session.hrAvg}", "bpm", AccentOrange, Modifier.weight(1f))
            MiniKpi("HR Max", "${session.hrMax}", "bpm", ErrorRed, Modifier.weight(1f))
            MiniKpi("칼로리", "%.0f".format(session.caloriesKcal), "kcal", AccentBlue, Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniKpi("HRV", "%.0f".format(session.hrvPostRmssd), "ms", AccentBlue, Modifier.weight(1f))
            MiniKpi("회복 1분", "${session.recoveryHrr1}", "bpm↓", SuccessGreen, Modifier.weight(1f))
            MiniKpi("TRIMP", "%.0f".format(session.trimpScore), "AU", WarningAmber, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ── HR 타임라인 ──
        if (session.hrSamples.isNotEmpty()) {
            ReportSectionHeader("HR 타임라인")
            ReportCard {
                HrTimelineChart(hrSamples = session.hrSamples)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // ── HR 존 도넛 ──
        if (session.hrZoneDistribution.isNotEmpty()) {
            ReportSectionHeader("심박존 분포")
            ReportCard {
                HrZoneDonutChart(zones = session.hrZoneDistribution)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // ── 회복 인사이트 ──
        val hrr1 = session.recoveryHrr1
        if (hrr1 > 0) {
            val (rating, color) = when {
                hrr1 >= 20 -> "우수" to SuccessGreen
                hrr1 >= 12 -> "양호" to WarningAmber
                else       -> "개선 필요" to ErrorRed
            }
            InsightBanner(
                text = "1분 회복 심박 ${hrr1}bpm 감소 — 심폐 회복 ${rating}",
                accentColor = color
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}
