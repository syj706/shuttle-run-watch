package com.fireengineer.shuttlerun.shared

/**
 * Wearable MessageClient 경로 정의.
 * 워치 ↔ 폰 통신 프로토콜.
 */
object MessagePaths {
    // 워치 → 폰 (제어 명령)
    const val CMD_START = "/shuttle/start"           // 1단계부터 시작
    const val CMD_START_QUICK = "/shuttle/start_quick" // 51초 seek 시작
    const val CMD_PAUSE = "/shuttle/pause"
    const val CMD_RESUME = "/shuttle/resume"
    const val CMD_STOP = "/shuttle/stop"

    // 폰 → 워치 (상태 동기화)
    const val SYNC_POSITION = "/shuttle/position"    // 재생 위치 (ms) — 1초마다
    const val SYNC_STATE = "/shuttle/state"          // PLAYING / PAUSED / STOPPED

    /** 빠른시작 seek 위치 (밀리초) — 음원 앞부분 설명 멘트 스킵 */
    const val QUICK_START_POSITION_MS = 51_000

    /** 공식 음원 프리앰블 길이 (밀리초) — 77.28초 지점에서 첫 비프 */
    const val AUDIO_PREAMBLE_MS = 77_280

    // Settings sync (bidirectional)
    const val SETTINGS_SYNC = "/shuttle/settings_sync"  // JSON bundle

    // Group test coordination
    const val GROUP_JOIN = "/shuttle/group/join"        // participant → host
    const val GROUP_STATE = "/shuttle/group/state"      // host → participants
    const val GROUP_RESULTS = "/shuttle/group/results"  // participant → host

    // v2.2.0 — 세션 타입 통합
    /**
     * 폰 → 워치: A-B 구간반복 세션 시작.
     * payload JSON: { "a_ms": Int, "b_ms": Int, "repeat": Int, "level_preset": Int? }
     * repeat = 0 → 무한. level_preset = 레벨 프리셋 번호 (수동 A-B면 null).
     */
    const val CMD_LOOP_START = "/shuttle/loop/start"
    /** 폰 → 워치: 한 반복 사이클 완료 알림 (진동 + 카운트 증가) */
    const val CMD_LOOP_CYCLE = "/shuttle/loop/cycle"
    /** 폰 → 워치: 구간반복 세션 종료 */
    const val CMD_LOOP_STOP = "/shuttle/loop/stop"

    /**
     * 워치 → 폰: 자유 달리기 세션 시작 (오디오 없음).
     * 워치 단독으로 센서만 수집. 폰은 상태 표시만.
     */
    const val CMD_FREE_START = "/shuttle/free/start"
    const val CMD_FREE_STOP = "/shuttle/free/stop"

    /** 워치 → 폰: 실시간 HR 동기화 (200~1000ms 주기, Int bpm) */
    const val SYNC_HR = "/shuttle/hr"
}
