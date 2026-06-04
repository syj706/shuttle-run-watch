package com.fireengineer.shuttlerun.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireengineer.shuttlerun.phone.data.SessionSummary
import com.fireengineer.shuttlerun.phone.ui.theme.*

private val SESSION_FILTER_LABELS = listOf("전체", "실전", "구간", "훈련", "자유")
private val SESSION_FILTER_TYPES  = listOf("ALL", "REAL", "INTERVAL", "TRAINING", "FREE")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(sessions: List<SessionSummary>) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    val filtered = if (selectedFilter == "ALL") sessions
                   else sessions.filter { it.sessionType == selectedFilter }

    if (sessions.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(SurfaceDark),
            contentAlignment = Alignment.Center
        ) {
            Text("기록이 없습니다", style = MaterialTheme.typography.headlineSmall)
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .padding(horizontal = 16.dp),
        // WHY(v2.0.4): WindowInsets로 시스템 바(상태바/네비) 영역 회피 — 노치/홈바 기기 대응
        contentPadding = WindowInsets.systemBars.asPaddingValues().let { sysBars ->
            PaddingValues(
                top = sysBars.calculateTopPadding() + 16.dp,
                bottom = sysBars.calculateBottomPadding() + 16.dp
            )
        },
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "테스트 기록",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Text(
                "총 ${filtered.size}회",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 세션 타입 필터
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SESSION_FILTER_LABELS.forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedFilter == SESSION_FILTER_TYPES[idx],
                        onClick  = { selectedFilter = SESSION_FILTER_TYPES[idx] },
                        shape    = SegmentedButtonDefaults.itemShape(idx, SESSION_FILTER_LABELS.size),
                        label    = { Text(label, fontSize = 11.sp) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        // 최고 기록 하이라이트
        val bestSession = filtered.maxByOrNull { it.totalReps }
        if (bestSession != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.15f)),
                    shape = CardShape
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("최고 기록", style = MaterialTheme.typography.labelMedium.copy(color = AccentOrange))
                            Text("Level ${bestSession.maxLevel}  |  ${bestSession.totalReps}회",
                                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                        }
                        Text("%.1f점".format(bestSession.finalScore),
                            fontSize = 24.sp, fontWeight = FontWeight.Bold, color = AccentOrange)
                    }
                }
            }
        }

        items(filtered) { session ->
            SessionCard(session)
        }
    }
}

@Composable
private fun SessionCard(session: SessionSummary) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Level ${session.maxLevel}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange
                )
                Text(
                    "%.1f점".format(session.finalScore),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatMini("왕복", "${session.totalReps}회")
                StatMini("VO2max", "%.1f".format(session.vo2max))
                StatMini("HR", "${session.hrMax} bpm")
                StatMini("거리", "${session.totalDistanceM}m")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                session.timestamp.take(16).replace("T", "  "),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun StatMini(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.labelLarge)
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844, name = "History")
@Composable
private fun HistoryScreenPreview() {
    com.fireengineer.shuttlerun.phone.ui.theme.ShuttleRunPhoneTheme {
        HistoryScreen(sessions = PreviewData.sampleSessions)
    }
}
