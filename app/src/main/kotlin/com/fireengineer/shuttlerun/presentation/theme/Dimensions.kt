package com.fireengineer.shuttlerun.presentation.theme

import androidx.compose.ui.unit.dp

/**
 * 디자인 토큰 — 워치 전체 화면 통일 사양.
 *
 * Galaxy Watch 8: 480×480px, ~1.5인치 원형.
 * 출처: Android Developers Wear OS Design Guidelines
 *   - 9.38% 유니버설 마진
 *   - 48dp 최소 터치 타겟
 *   - 원형 안전 영역: 중앙 ~70-80%
 *
 * WHY(v2.1.0): 전문가 합의 — 11종 스페이싱 → 5종, 버튼 3종, 칩 2종으로 통일.
 */
object WatchDimensions {

    // === 스페이싱 (5종만 — 이 외 dp 직접 사용 금지) ===
    val xs = 4.dp      // 아이콘-텍스트, 인라인 간격
    val sm = 8.dp      // 관련 아이템 사이
    val md = 12.dp     // 섹션 내 그룹 간격
    val lg = 24.dp     // 원형 좌우 안전 마진, 섹션 구분
    val xl = 40.dp     // 상하 데드존 (원형 곡선 최대 잘림 영역)

    // === 화면 레이아웃 ===
    /** ScalingLazyColumn 상하 패딩 — 원형 데드존 */
    val screenPaddingVertical = xl
    /** 콘텐츠 최대 폭 비율 */
    const val contentWidthFraction = 0.85f

    // === 버튼 3종 ===
    /** 히어로 CTA (시작, 확인) — Chip 스타일 */
    val heroButtonHeight = 52.dp
    const val heroButtonWidthFraction = 0.65f
    /** 주요 조작 (운동 중 일시정지/종료) */
    val primaryButtonHeight = 48.dp
    const val primaryButtonWidthFraction = 0.8f
    /** 아이콘 버튼 (토글, 메뉴) */
    val iconButtonSize = 44.dp

    // === 칩 2종 ===
    /** 넓은 칩 (설정 항목, 모드 선택) */
    const val chipWideFraction = 0.8f
    /** 컴팩트 칩 (메뉴 그리드, 태그) */
    const val chipCompactFraction = 0.6f
}
