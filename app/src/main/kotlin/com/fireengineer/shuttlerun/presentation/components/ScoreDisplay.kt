package com.fireengineer.shuttlerun.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Text
import com.fireengineer.shuttlerun.presentation.theme.CoolGreen
import com.fireengineer.shuttlerun.presentation.theme.FireOrange
import com.fireengineer.shuttlerun.presentation.theme.TextSecondary
import com.fireengineer.shuttlerun.presentation.theme.WatchTypography

/**
 * 점수 표시 컴포넌트 — 측정점수 + 보정점수.
 */
@Composable
fun ScoreDisplay(
    rawScore: Int,
    finalScore: Double,
    targetScore: Int = 0,
    modifier: Modifier = Modifier
) {
    val achieved = rawScore >= targetScore && targetScore > 0
    val scoreColor = if (achieved) CoolGreen else FireOrange

    Column(
        modifier = modifier.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "${finalScore.format(1)}점",
            style = WatchTypography.titleMedium,
            color = scoreColor,
            textAlign = TextAlign.Center
        )
        if (targetScore > 0) {
            Text(
                text = "목표 $targetScore",
                style = WatchTypography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

private fun Double.format(digits: Int) = "%.${digits}f".format(this)
