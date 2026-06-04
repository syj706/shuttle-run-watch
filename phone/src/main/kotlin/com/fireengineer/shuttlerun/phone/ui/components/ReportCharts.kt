package com.fireengineer.shuttlerun.phone.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireengineer.shuttlerun.phone.data.LevelDetailDto
import com.fireengineer.shuttlerun.phone.ui.theme.*
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottomAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStartAxis
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.data.lineSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.cartesian.layer.LineCartesianLayer

// ============================================================
// Chart 1: HR Timeline Line Chart
// ============================================================

private val hrLineColor = Color(0xFFFF6B6B)
private val hrAreaColor = Color(0xFFFF6B6B).copy(alpha = 0.25f)

@Composable
fun HrTimelineChart(hrSamples: List<Int>) {
    if (hrSamples.size < 2) return

    // WHY(4.6): 480+ 포인트를 그대로 Vico에 넘기면 렌더링 과부하.
    // 매 5초 평균으로 다운샘플링 → ~96개 포인트.
    val downsampled = remember(hrSamples) {
        if (hrSamples.size <= 100) hrSamples
        else hrSamples.chunked(5) { chunk -> chunk.average().toInt() }
    }

    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(downsampled) {
        modelProducer.runTransaction {
            lineSeries {
                series(
                    x = downsampled.indices.map { it.toNumber() },
                    y = downsampled.map { it.toNumber() }
                )
            }
        }
    }

    val bottomFormatter = remember {
        CartesianValueFormatter { value, _, _ ->
            val sec = value.toInt()
            val min = sec / 60
            "${min}m"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "HR Timeline",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(8.dp))

            CartesianChartHost(
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = LineCartesianLayer.LineProvider.series(
                            rememberLine(
                                fill = LineCartesianLayer.LineFill.single(fill(hrLineColor)),
                                areaFill = LineCartesianLayer.AreaFill.single(fill(hrAreaColor)),
                            )
                        )
                    ),
                    startAxis = rememberStartAxis(),
                    bottomAxis = rememberBottomAxis(
                        valueFormatter = bottomFormatter,
                    ),
                ),
                modelProducer = modelProducer,
                scrollState = rememberVicoScrollState(scrollEnabled = true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
            )
        }
    }
}

// WHY: Int.toNumber() avoids ambiguity with series(vararg Number) overload
private fun Int.toNumber(): Number = this

// ============================================================
// Chart 2: Level Progression Grouped Bar Chart
// ============================================================

private val barHrColor = Color(0xFFEF5350)
private val barCadenceColor = Color(0xFF4FC3F7)

@Composable
fun LevelProgressionChart(levelDetails: List<LevelDetailDto>) {
    if (levelDetails.size < 2) return

    val modelProducer = remember { CartesianChartModelProducer() }

    LaunchedEffect(levelDetails) {
        modelProducer.runTransaction {
            columnSeries {
                series(y = levelDetails.map<LevelDetailDto, Number> { it.avgHr })
                series(y = levelDetails.map<LevelDetailDto, Number> { it.avgCadence })
            }
        }
    }

    val bottomFormatter = remember(levelDetails) {
        CartesianValueFormatter { value, _, _ ->
            val idx = value.toInt()
            if (idx in levelDetails.indices) "Lv${levelDetails[idx].level}" else ""
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "Level Progression",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(modifier = Modifier.height(4.dp))

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                LegendDot(barHrColor, "Avg HR (bpm)")
                LegendDot(barCadenceColor, "Avg Cadence (spm)")
            }
            Spacer(modifier = Modifier.height(8.dp))

            CartesianChartHost(
                chart = rememberCartesianChart(
                    rememberColumnCartesianLayer(
                        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                            rememberLineComponent(color = barHrColor, thickness = 12.dp),
                            rememberLineComponent(color = barCadenceColor, thickness = 12.dp),
                        )
                    ),
                    startAxis = rememberStartAxis(),
                    bottomAxis = rememberBottomAxis(
                        valueFormatter = bottomFormatter,
                    ),
                ),
                modelProducer = modelProducer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(modifier = Modifier.size(8.dp)) {
            drawCircle(color = color)
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

// ============================================================
// Chart 3: HR Zone Donut Chart (Canvas-based)
// ============================================================

private val zoneColors = listOf(HrZone1, HrZone2, HrZone3, HrZone4, HrZone5)
private val zoneLabels = listOf("Zone 1\n워밍업", "Zone 2\n지방연소", "Zone 3\n유산소", "Zone 4\n무산소", "Zone 5\n최대")

@Composable
fun HrZoneDonutChart(zones: List<Double>) {
    if (zones.size < 5) return

    val total = zones.sum().coerceAtLeast(0.01)
    val dominantIdx = zones.indices.maxByOrNull { zones[it] } ?: 0
    val dominantPct = zones[dominantIdx]

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 32.dp.toPx()
                    val radius = (size.minDimension - strokeWidth) / 2f
                    val topLeft = Offset(
                        (size.width - radius * 2) / 2f,
                        (size.height - radius * 2) / 2f
                    )
                    val arcSize = Size(radius * 2, radius * 2)
                    var startAngle = -90f

                    zones.forEachIndexed { i, pct ->
                        if (pct > 0) {
                            val sweep = (pct / total * 360f).toFloat()
                            drawArc(
                                color = zoneColors[i],
                                startAngle = startAngle,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                            )
                            startAngle += sweep
                        }
                    }
                }

                // Center text
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Zone ${dominantIdx + 1}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = zoneColors[dominantIdx]
                    )
                    Text(
                        "%.0f%%".format(dominantPct),
                        fontSize = 14.sp,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Zone legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                zones.forEachIndexed { i, pct ->
                    if (pct > 0.5) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Canvas(modifier = Modifier.size(10.dp)) {
                                drawCircle(color = zoneColors[i])
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                zoneLabels[i],
                                style = MaterialTheme.typography.labelSmall,
                                textAlign = TextAlign.Center,
                                lineHeight = 12.sp
                            )
                            Text(
                                "%.0f%%".format(pct),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = zoneColors[i]
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
