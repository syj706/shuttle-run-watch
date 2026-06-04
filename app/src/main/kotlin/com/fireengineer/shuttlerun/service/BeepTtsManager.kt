package com.fireengineer.shuttlerun.service

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

/**
 * 비프 테스트 안내 매니저 — TTS 음성 / 진동 / 끄기 3모드.
 *
 * 공식 20m 음원에는 이미 레벨/회차 안내가 포함되므로,
 * BeepGenerator(합성 비프)를 쓸 때만 활성화된다.
 *
 * 모드별 동작:
 * | 이벤트 | TTS | 진동 |
 * |--------|-----|------|
 * | 매 회차 | "1", "2", "3"... | 짧은 1회 (30ms) |
 * | 레벨 변경 | "레벨 N" | 더블 펄스 (80+80ms) |
 * | 종료 | "종료. N단계 M회" | 길게 1회 (300ms) |
 */
class BeepTtsManager(private val context: Context) {

    enum class Mode { TTS, VIBRATION, OFF }

    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val hapticManager = HapticManager(context)
    // WHY(v2.1.0): TTS 엔진 초기화 완료 전 발화 요청 큐 (최대 3개, 초과 시 버림)
    private val pendingQueue = ArrayDeque<Pair<String, String>>(3)

    var mode: Mode = Mode.TTS

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale.KOREAN)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.ENGLISH)
                    Log.w(TAG, "Korean TTS unavailable, using English")
                }
                // WHY(v2.1.0): 코치 톤 — speechRate 0.85 + pitch 1.05 (전문가 합의)
                tts?.setSpeechRate(0.85f)
                tts?.setPitch(1.05f)
                isTtsReady = true
                Log.d(TAG, "TTS ready, flushing ${pendingQueue.size} queued utterances")
                // 큐에 쌓인 발화 flush
                while (pendingQueue.isNotEmpty()) {
                    val (text, id) = pendingQueue.removeFirst()
                    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, id)
                }
            } else {
                Log.w(TAG, "TTS init failed: $status")
            }
        }
    }

    /**
     * 매 회차 비프 후 호출.
     * 레벨 첫 회차(isLevelStart=true)일 때는 레벨 안내가 우선이므로 건너뜀.
     */
    fun announceRep(rep: Int, isLevelStart: Boolean) {
        if (mode == Mode.OFF || isLevelStart) return

        when (mode) {
            Mode.TTS -> speak(toKoreanCounting(rep), "rep_$rep")
            Mode.VIBRATION -> hapticManager.vibrationRepTick()
            else -> {}
        }
    }

    /** 레벨 변경 시 호출. */
    fun announceLevel(level: Int) {
        if (mode == Mode.OFF) return

        when (mode) {
            Mode.TTS -> speak(
                context.getString(com.fireengineer.shuttlerun.R.string.tts_level, level),
                "level_$level"
            )
            Mode.VIBRATION -> hapticManager.vibrationLevelChange()
            else -> {}
        }
    }

    /** 종료 안내. */
    fun announceFinished(totalReps: Int, maxLevel: Int) {
        if (mode == Mode.OFF) return

        when (mode) {
            Mode.TTS -> speak(
                context.getString(com.fireengineer.shuttlerun.R.string.tts_finished, maxLevel, totalReps),
                "finished"
            )
            Mode.VIBRATION -> hapticManager.testComplete()
            else -> {}
        }
    }

    private fun speak(text: String, utteranceId: String) {
        if (!isTtsReady) {
            // WHY(v2.1.0): 초기화 전 발화는 큐에 쌓음 (최대 3개 — 초과 시 오래된 것 버림)
            if (pendingQueue.size >= 3) pendingQueue.removeFirst()
            pendingQueue.addLast(text to utteranceId)
            return
        }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isTtsReady = false
    }

    companion object {
        private const val TAG = "BeepTtsManager"

        fun modeFromString(s: String): Mode = when (s) {
            "tts" -> Mode.TTS
            "vibration" -> Mode.VIBRATION
            else -> Mode.OFF
        }

        // WHY(v2.1.0): 고유어 카운팅 — 체력검정 현장에서 자연스러운 한국어
        // 1~10 고유어, 11+ 한자어 (전문가 합의)
        private val KOREAN_NATIVE = arrayOf(
            "", "하나", "둘", "셋", "넷", "다섯",
            "여섯", "일곱", "여덟", "아홉", "열"
        )

        fun toKoreanCounting(n: Int): String = when {
            n in 1..10 -> KOREAN_NATIVE[n]
            else -> n.toString()
        }
    }
}
