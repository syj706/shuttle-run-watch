package com.fireengineer.shuttlerun.presentation.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Text
import com.fireengineer.shuttlerun.presentation.theme.OnSurface
import com.fireengineer.shuttlerun.presentation.theme.WatchTypography
import com.fireengineer.shuttlerun.presentation.theme.heartRateZoneColor

/**
 * 심박수 + 심박존 색상 표시 컴포넌트.
 */
@Composable
fun HeartRateDisplay(
    heartRate: Int,
    modifier: Modifier = Modifier
) {
    val color = heartRateZoneColor(heartRate)
    val zoneName = getZoneName(heartRate)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "♥",
            style = WatchTypography.bodyMedium,
            color = color
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (heartRate > 0) "$heartRate" else "--",
            style = WatchTypography.titleMedium,
            color = color,
            textAlign = TextAlign.Center
        )
        if (heartRate > 0) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = zoneName,
                style = WatchTypography.labelSmall,
                color = OnSurface
            )
        }
    }
}

private fun getZoneName(hr: Int, maxHr: Int = 190): String {
    if (hr <= 0) return ""
    val pct = hr.toFloat() / maxHr
    return when {
        pct < 0.6f -> "회복"
        pct < 0.7f -> "유산소"
        pct < 0.8f -> "템포"
        pct < 0.9f -> "역치"
        else -> "최대"
    }
}
