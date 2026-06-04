package com.fireengineer.shuttlerun.presentation.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 타이포그래피 — M3 Wear OS 6역할 기반, lineHeight 1.1배.
 *
 * 출처: Android Developers - Type scale tokens for Wear OS
 * WHY(v2.1.0): lineHeight 추가 (M3 권장 1.1배), numeralLarge 추가 (tabular-nums).
 *
 * 사용 규칙:
 * - heroLarge(48sp): 운동 중 핵심 메트릭만
 * - heroMedium(36sp): 결과 히어로만
 * - titleLarge(20sp): 페이지 제목, 보조 운동 데이터
 * - titleMedium(16sp): 버튼 라벨, 카드 제목
 * - bodyMedium(14sp): 설명, 지시사항
 * - bodySmall(12sp): 섹션 헤더 (전 화면 통일, OnSurface 색상)
 * - labelSmall(10sp): 타임스탬프, 미세 텍스트만
 */
object WatchTypography {
    val heroLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1).sp
    )
    val heroMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    )
    val titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 22.sp
    )
    val titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 18.sp
    )
    val bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 16.sp
    )
    val bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 14.sp
    )
    val labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.5.sp
    )
}
