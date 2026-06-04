package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.data.WorkoutRecord
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.util.formatScore
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HistoryScreen(
    records: List<WorkoutRecord>,
    prReps: Int = 0,
    onBack: () -> Unit
) {
    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(DarkBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        item {
            Text(text = "운동 기록", style = WatchTypography.titleLarge, color = FireOrange, modifier = Modifier.padding(bottom = WatchDimensions.sm))
        }

        if (prReps > 0) {
            item {
                Text(text = "PR: ${prReps}회", style = WatchTypography.titleMedium, color = CoolGreen, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(WatchDimensions.sm))
            }
        }

        if (records.isEmpty()) {
            item {
                Text(
                    text = "아직 기록이 없습니다\n첫 테스트를 시작해보세요!",
                    style = WatchTypography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center
                )
            }
        } else {
            items(records.size) { index -> RecordItem(records[index]) }
        }

        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            Chip(
                onClick = onBack,
                label = { Text("돌아가기", style = WatchTypography.bodySmall) },
                colors = ChipDefaults.secondaryChipColors()
            )
        }
    }
}

@Composable
private fun RecordItem(record: WorkoutRecord) {
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
    val dateStr = dateFormat.format(Date(record.timestamp))

    Chip(
        onClick = {},
        label = {
            Text("${record.maxLevel}단계 ${record.maxRepInLevel}회", style = WatchTypography.titleMedium, color = TextPrimary)
        },
        secondaryLabel = {
            Text("$dateStr · ${record.totalReps}회", style = WatchTypography.bodySmall, color = TextSecondary)
        },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = Modifier.fillMaxWidth().padding(vertical = WatchDimensions.xs)
    )
}
