package com.fireengineer.shuttlerun.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.theme.*

/**
 * 공통 컴포넌트 라이브러리 — 전 화면에서 재사용.
 *
 * WHY(v2.1.0): 화면마다 버튼/칩/메트릭을 재구현하던 패턴 → 통일.
 * 모든 크기는 WatchDimensions 토큰 사용.
 */

// === 버튼 ===

/** 히어로 CTA — 시작, 확인 등 화면의 주 행동 */
@Composable
fun HeroButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Primary
) {
    Chip(
        onClick = onClick,
        label = { Text(text, style = WatchTypography.titleMedium) },
        colors = ChipDefaults.chipColors(backgroundColor = color),
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth(WatchDimensions.heroButtonWidthFraction)
            .height(WatchDimensions.heroButtonHeight)
    )
}

/** 주요 조작 버튼 — 운동 중 일시정지/종료, 설정 저장 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Primary
) {
    Chip(
        onClick = onClick,
        label = { Text(text, style = WatchTypography.bodyMedium) },
        colors = ChipDefaults.chipColors(backgroundColor = color),
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth(WatchDimensions.primaryButtonWidthFraction)
            .height(WatchDimensions.primaryButtonHeight)
    )
}

/** 보조 버튼 — 취소, 뒤로가기 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Chip(
        onClick = onClick,
        label = { Text(text, style = WatchTypography.bodySmall) },
        colors = ChipDefaults.secondaryChipColors(),
        modifier = modifier.fillMaxWidth(WatchDimensions.chipCompactFraction)
    )
}

// === 칩 ===

/** 넓은 칩 — 설정 항목, 모드 선택 */
@Composable
fun WideChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    selected: Boolean = false,
    color: Color = Surface
) {
    Chip(
        onClick = onClick,
        label = { Text(label, style = WatchTypography.bodyMedium) },
        secondaryLabel = secondaryLabel?.let {
            { Text(it, style = WatchTypography.labelSmall, color = OnSurface) }
        },
        colors = if (selected) ChipDefaults.primaryChipColors()
                 else ChipDefaults.chipColors(backgroundColor = color),
        modifier = modifier.fillMaxWidth(WatchDimensions.chipWideFraction)
    )
}

// === 섹션 헤더 (전 화면 통일) ===

/** 섹션 헤더 — bodySmall + OnSurface, 대문자 */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Spacer(modifier = Modifier.height(WatchDimensions.md))
    Text(
        text = text.uppercase(),
        style = WatchTypography.bodySmall,
        color = OnSurface,
        modifier = modifier.padding(bottom = WatchDimensions.sm)
    )
}

// === 메트릭 표시 ===

/** 라벨 위 + 값 아래 메트릭 */
@Composable
fun MetricDisplay(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = OnBackground
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = WatchTypography.labelSmall,
            color = OnSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = value,
            style = WatchTypography.titleMedium,
            color = valueColor,
            textAlign = TextAlign.Center
        )
    }
}

/** 히어로 메트릭 — 운동 결과 핵심 숫자 */
@Composable
fun HeroMetric(
    value: String,
    modifier: Modifier = Modifier,
    color: Color = Primary,
    style: androidx.compose.ui.text.TextStyle = WatchTypography.heroMedium
) {
    Text(
        text = value,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

// === HR 배지 ===

/** 심박수 배지 — 존 색상 자동 적용 */
@Composable
fun HrBadge(
    hr: Int,
    maxHr: Int = 190,
    modifier: Modifier = Modifier
) {
    val zoneColor = heartRateZoneColor(hr, maxHr)
    Text(
        text = if (hr > 0) "♥ $hr" else "♥ --",
        style = WatchTypography.bodySmall,
        color = OnBackground,
        modifier = modifier
            .background(
                color = zoneColor.copy(alpha = 0.3f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
            )
            .padding(horizontal = WatchDimensions.sm, vertical = WatchDimensions.xs)
    )
}

// === 구분선 ===

@Composable
fun ShuttleDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth(WatchDimensions.chipCompactFraction)
            .height(1.dp)
            .background(OnSurface.copy(alpha = 0.2f))
    )
}
