package com.fireengineer.shuttlerun.presentation.theme

import androidx.compose.runtime.Composable
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Colors

private val ShuttleRunColors = Colors(
    primary = FireOrange,
    primaryVariant = FireRed,
    secondary = CoolBlue,
    secondaryVariant = CoolGreen,
    background = DarkBackground,
    surface = SurfaceDark,
    error = FireRed,
    onPrimary = TextPrimary,
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onError = TextPrimary
)

@Composable
fun ShuttleRunTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = ShuttleRunColors,
        content = content
    )
}
