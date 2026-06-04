package com.fireengineer.shuttlerun.phone.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireengineer.shuttlerun.phone.data.ConditionData
import com.fireengineer.shuttlerun.phone.data.HealthConnectManager
import com.fireengineer.shuttlerun.phone.data.SleepData
import com.fireengineer.shuttlerun.phone.ui.theme.AccentOrange
import com.fireengineer.shuttlerun.phone.ui.theme.CardDark
import com.fireengineer.shuttlerun.phone.ui.theme.CardShape
import com.fireengineer.shuttlerun.phone.ui.theme.SurfaceDark

/**
 * 컨디션 탭 — Health Connect 기반 readiness 점수 표시.
 * WHY: Samsung Health → Health Connect → 폰 앱 경로로 수면/HR/체중/체지방 가져와
 *      오늘 운동 강도 판단. Privileged SDK 필요한 ECG/AGEs/체수분/내장지방은 제외.
 */
@Composable
fun ConditionScreen() {
    val context = LocalContext.current
    val manager = remember { HealthConnectManager(context) }
    var condition by remember { mutableStateOf<ConditionData?>(null) }
    var bodyFat by remember { mutableStateOf<Double?>(null) }
    var loading by remember { mutableStateOf(true) }
    var available by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }

    LaunchedEffect(refreshTick) {
        loading = true
        available = manager.isAvailable()
        if (available) {
            manager.initialize()
            condition = manager.getConditionScore()
            bodyFat = manager.getLatestBodyFat()
        }
        loading = false
    }

    if (loading) {
        Box(
            modifier = Modifier.fillMaxSize().background(SurfaceDark),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = AccentOrange)
        }
        return
    }

    if (!available) {
        HealthConnectNotAvailable()
        return
    }

    val cond = condition
    if (cond == null) {
        NoDataView(onRefresh = { refreshTick++ })
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(SurfaceDark).padding(horizontal = 16.dp),
        contentPadding = WindowInsets.systemBars.asPaddingValues(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "컨디션",
                    style = MaterialTheme.typography.headlineMedium
                )
                TextButton(onClick = { refreshTick++ }) {
                    Text("새로고침", color = AccentOrange)
                }
            }
        }
        item { ScoreCard(cond.score, cond.recommendation) }
        item { cond.sleepData?.let { SleepCard(it) } }
        item { BodyMetricsGrid(cond, bodyFat) }
        item { FactorsCard(cond.factors) }
    }
}

@Composable
private fun ScoreCard(score: Int, recommendation: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.15f)),
        shape = CardShape
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "오늘 컨디션",
                style = MaterialTheme.typography.labelMedium,
                color = AccentOrange
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$score",
                fontSize = 56.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.labelSmall,
                color = AccentOrange.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = recommendation,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SleepCard(sleep: SleepData) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "수면",
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatBig("시간", "%.1fh".format(sleep.sleepHours))
                StatBig("딥슬립", "%.0f%%".format(sleep.deepSleepPct))
                StatBig("점수", "${sleep.sleepScore}")
            }
        }
    }
}

@Composable
private fun BodyMetricsGrid(cond: ConditionData, bodyFat: Double?) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "안정 HR",
                value = if (cond.restingHr > 0) "${cond.restingHr}" else "-",
                unit = "bpm"
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "체중",
                value = if (cond.bodyWeightKg > 0) "%.1f".format(cond.bodyWeightKg) else "-",
                unit = "kg"
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "체지방률",
                value = bodyFat?.let { "%.1f".format(it) } ?: "-",
                unit = "%"
            )
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    unit: String
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun StatBig(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun FactorsCard(factors: List<String>) {
    if (factors.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "분석 요소",
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.height(8.dp))
            factors.forEach { factor ->
                Text(
                    text = "• $factor",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun NoDataView(onRefresh: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(SurfaceDark),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = "데이터가 없습니다",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Samsung Health 앱에서 측정 후 Health Connect에 동기화하세요",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRefresh) {
                Text("새로고침")
            }
        }
    }
}

@Composable
private fun HealthConnectNotAvailable() {
    val context = LocalContext.current
    Box(
        modifier = Modifier.fillMaxSize().background(SurfaceDark),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = "Health Connect 필요",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "컨디션 분석에는 Health Connect 앱이 필요합니다.\nGoogle Play에서 설치 후 Samsung Health와 연결하세요.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        data = Uri.parse("market://details?id=com.google.android.apps.healthdata")
                    }
                    context.startActivity(intent)
                } catch (e: Exception) {
                    try {
                        val fallback = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata")
                        }
                        context.startActivity(fallback)
                    } catch (_: Exception) { /* ignore */ }
                }
            }) {
                Text("Play Store 열기")
            }
        }
    }
}
