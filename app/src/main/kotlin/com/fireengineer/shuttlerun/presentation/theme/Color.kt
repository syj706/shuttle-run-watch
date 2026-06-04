package com.fireengineer.shuttlerun.presentation.theme

import androidx.compose.ui.graphics.Color

/**
 * 색상 시스템 — 6역할 + HR존 + 동적 배경.
 *
 * WHY(v2.1.0): 전문가 합의 — 10색 자유 사용 → 6역할 시맨틱 + alias.
 * 화면에서 직접 사용하는 건 시맨틱 역할 6개만.
 * CoolBlue, FireYellow 등은 alias로 남기되 새 코드에서는 시맨틱 역할 사용.
 */

// === 6 시맨틱 역할 (전 화면 통일) ===
val Primary = Color(0xFFFF8C00)         // CTA, 브랜드, 시작 버튼
val Alert = Color(0xFFFF4444)           // 위험, 정지, 고HR존
val Success = Color(0xFF66BB6A)         // 완료, 통과, 저HR존
val Surface = Color(0xFF2D2D2D)         // 카드, 칩, 올림 배경
val OnBackground = Color(0xFFF0F0F0)    // 주 텍스트
val OnSurface = Color(0xFF808080)       // 보조 텍스트, 라벨, 비활성

val DarkBackground = Color(0xFF1A1A1A)  // 화면 배경 (직접 사용 최소화)

// === 레거시 alias (기존 코드 호환, 점진적 교체) ===
val FireRed = Alert
val FireOrange = Primary
val FireYellow = Color(0xFFFFD700)      // 경고 전용 — 새 코드에서는 Alert 우선
val CoolBlue = Color(0xFF4FC3F7)        // 레거시 섹션 헤더 — 새 코드에서는 OnSurface 사용
val CoolGreen = Success
val SurfaceDark = Surface
val TextPrimary = OnBackground
val TextSecondary = Color(0xFFB0B0B0)   // → OnSurface로 점진 교체
val TextDim = OnSurface

// === 디버그 전용 ===
val DebugStop = Color(0xFF8B0000)
val DebugStart = Color(0xFF2E7D32)

// === 심박존 (기능적, 3단계로 단순화) ===
val HrZone1 = Color(0xFF9E9E9E)  // 회복 (Grey)
val HrZone2 = Color(0xFF42A5F5)  // 유산소 (Blue)
val HrZone3 = Success             // 템포 (Green)
val HrZone4 = Primary             // 역치 (Orange)
val HrZone5 = Alert               // 최대 (Red)

/** 단계별 배경 그라데이션 (1=차가운 → 13=뜨거운) */
fun stageBackgroundColor(level: Int): Color {
    val fraction = ((level - 1) / 12f).coerceIn(0f, 1f)
    return Color(
        red = (0.1f + fraction * 0.5f).coerceIn(0f, 1f),
        green = (0.1f + (1f - fraction) * 0.15f).coerceIn(0f, 1f),
        blue = (0.15f + (1f - fraction) * 0.2f).coerceIn(0f, 1f),
        alpha = 1f
    )
}

/** HR존 색상 — 3단계 (success/primary/alert) */
fun heartRateZoneColor(hr: Int, maxHr: Int = 190): Color {
    if (hr <= 0) return OnSurface
    val pct = hr.toFloat() / maxHr
    return when {
        pct < 0.7f -> Success
        pct < 0.85f -> Primary
        else -> Alert
    }
}
