package com.fireengineer.shuttlerun.phone.ui.screens.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fireengineer.shuttlerun.phone.data.SessionDetail
import com.fireengineer.shuttlerun.phone.ui.components.HrTimelineChart
import com.fireengineer.shuttlerun.phone.ui.components.HrZoneDonutChart
import com.fireengineer.shuttlerun.phone.ui.theme.*

/**
 * 자유 달리기 세션 리포트 (v2.3.0).
 * 섹션: 히어로 → KPI 그리드 → HR 타임라인 → HR 존 도넛 → 인사이트
 */
@Composable
fun FreeReport(session: SessionDetail?) {
    if (session == null) {
        EmptyTabReport(
            icon = Icons.Default.DirectionsWalk,
            title = "자유 러닝 리포트",
            message = "자유 달리기 세션을 완료하면 여기서 상세 분석을 볼 수 있습니다."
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
                    Text("자유 달리기", style = MaterialTheme.typography.labelMedium.copy(color = TextTertiary))
                    Text(
                        "${session.totalTimeS / 60}분 ${session.totalTimeS % 60}초",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "${session.totalDistanceM}m 추정",
                        style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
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

        // ── KPI 그리드 ──
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniKpi("평균 HR",   "${session.hrAvg}",             "bpm",     AccentOrange,   Modifier.weight(1f))
            MiniKpi("HR Max",    "${session.hrMax}",             "bpm",     ErrorRed,       Modifier.weight(1f))
            MiniKpi("칼로리",    "%.0f".format(session.caloriesKcal), "kcal", AccentBlue,  Modifier.weight(1f))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val avgStrideCm = (session.avgStrideLengthM * 100).toInt()
            MiniKpi("평균 보폭", "${avgStrideCm}", "cm",         TextSecondary,  Modifier.weight(1f))
            MiniKpi("EPOC",      "%.1f".format(session.epocMl), "ml O₂/kg", AccentBlue, Modifier.weight(1f))
            MiniKpi("TRIMP",     "%.0f".format(session.trimpScore), "AU",   WarningAmber, Modifier.weight(1f))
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

        // ── 인사이트 ──
        val dominantZone = session.hrZoneDistribution
            .mapIndexed { idx, pct -> idx to pct }
            .maxByOrNull { it.second }?.first ?: 2

        val (zoneLabel, insightText, insightColor) = when (dominantZone) {
            0, 1 -> Triple("Z1–2", "가벼운 회복 러닝 — 지방 연소 위주", SuccessGreen)
            2    -> Triple("Z3",   "유산소 구간 — 심폐 기초 체력 향상에 최적", AccentBlue)
            3    -> Triple("Z4",   "무산소 임계 — 고강도 인터벌 효과", WarningAmber)
            else -> Triple("Z5",   "최대 강도 — 경쟁력 있는 세션", ErrorRed)
        }
        InsightBanner("주력 심박존 $zoneLabel — $insightText", insightColor)

        Spacer(modifier = Modifier.height(32.dp))
    }
}
