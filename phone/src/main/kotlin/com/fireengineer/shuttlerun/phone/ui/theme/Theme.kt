package com.fireengineer.shuttlerun.phone.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 삼성헬스 스타일 다크 테마.
 * 디자인 토큰: 카드 bg #1E1E1E, 페이지 bg #121212, 강조 Orange #FF8C00
 */

// --- Colors ---
val SurfaceDark = Color(0xFF121212)       // 페이지 배경
val CardDark = Color(0xFF1E1E1E)          // 카드 배경
val CardElevated = Color(0xFF252525)      // 상위 카드
val AccentOrange = Color(0xFFFF8C00)      // 주 강조
val AccentBlue = Color(0xFF4FC3F7)        // 보조 강조
val TextPrimary = Color(0xFFE8E8E8)
val TextSecondary = Color(0xFFB0B0B0)
val TextTertiary = Color(0xFF707070)
val DividerColor = Color(0xFF2A2A2A)
val SuccessGreen = Color(0xFF66BB6A)
val WarningAmber = Color(0xFFFFB74D)
val ErrorRed = Color(0xFFEF5350)

// HR Zone 컬러 (삼성헬스 동일)
val HrZone1 = Color(0xFF90CAF9)  // Zone 1 (워밍업)
val HrZone2 = Color(0xFF66BB6A)  // Zone 2 (지방연소)
val HrZone3 = Color(0xFFFFEB3B)  // Zone 3 (유산소)
val HrZone4 = Color(0xFFFF9800)  // Zone 4 (무산소)
val HrZone5 = Color(0xFFF44336)  // Zone 5 (최대)

// 피로 등급
val FatigueGood = Color(0xFF4CAF50)
val FatigueModerate = Color(0xFFFF9800)
val FatigueSevere = Color(0xFFF44336)

private val DarkColorScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.Black,
    secondary = AccentBlue,
    background = SurfaceDark,
    surface = CardDark,
    surfaceVariant = CardElevated,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = DividerColor,
    error = ErrorRed,
)

// --- Shapes ---
val CardShape = RoundedCornerShape(16.dp)
val ChipShape = RoundedCornerShape(20.dp)
val SmallCardShape = RoundedCornerShape(12.dp)

@Composable
fun ShuttleRunPhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography(
            headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, color = TextPrimary),
            headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TextPrimary),
            headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
            titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
            titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = TextPrimary),
            bodyLarge = TextStyle(fontSize = 16.sp, color = TextPrimary),
            bodyMedium = TextStyle(fontSize = 14.sp, color = TextSecondary),
            bodySmall = TextStyle(fontSize = 12.sp, color = TextTertiary),
            labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
            labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = TextSecondary),
            labelSmall = TextStyle(fontSize = 10.sp, color = TextTertiary),
        ),
        content = content
    )
}
