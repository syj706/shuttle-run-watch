package com.fireengineer.shuttlerun.service

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.fireengineer.shuttlerun.shared.DynamicStages
import com.fireengineer.shuttlerun.shared.Stage
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * 거리에 맞는 비프음을 실시간 생성하여 재생.
 *
 * 발전프로토콜 리서치 결과:
 * - 싱글 비프 (매 왕복): 275Hz, 100ms — 공식 음원 실측 주파수
 * - 트리플 비프 (레벨 전환): 275Hz × 3회, 100ms on + 80ms off
 * - 카운트다운 (시작 전 5초): 440Hz × 4회 + 275Hz × 1회(출발)
 * - 종료: 낮은 톤 440Hz, 500ms
 *
 * 출처: 공식 비프테스트 프로���콜 (Léger, 1988)
 *       https://beeptestacademy.com/beep-test-download/
 *
 * WHY: 공식 음원은 20m 전용. 커스텀 거리(10-50m)에서는 비프 간격이 달라져야 하므로
 * 프로그래밍적으로 생성해야 한다.
 */
class BeepGenerator {

    /** Configurable beep parameters */
    data class BeepConfig(
        val frequency: Int = 275,
        val durationMs: Int = 100,
        val countdownFreq: Int = 440
    )

    var config = BeepConfig()
        set(value) {
            field = value
            regenerateBuffers()
        }

    private val handler = Handler(Looper.getMainLooper())
    // WHY(v2.1.0): @Volatile — scheduleNextBeep(Handler)과 getElapsedSeconds(Main) 간 가시성 보장
    @Volatile private var isRunning = false
    private var stages: List<Stage> = emptyList()
    @Volatile private var currentStageIndex = 0
    @Volatile private var currentRepInStage = 0
    @Volatile private var startTimeMs = 0L

    // 콜백: 엔진에 현재 상태 알림
    var onBeep: ((level: Int, rep: Int, totalReps: Int) -> Unit)? = null
    var onLevelChange: ((newLevel: Int) -> Unit)? = null
    var onFinished: (() -> Unit)? = null

    // TTS 매니저: 커스텀 거리/훈련 모드에서 회차 번호 + 레벨 안내
    var ttsManager: BeepTtsManager? = null

    // 오디오 버퍼 (사전 생성하여 지연 최소화)
    private var singleBeepBuffer = generateTone(BEEP_FREQ, BEEP_DURATION_MS)
    private var tripleBeepBuffer = generateTripleBeep()
    private var countdownBeepBuffer = generateTone(COUNTDOWN_FREQ, BEEP_DURATION_MS)
    private var startBeepBuffer = generateTone(BEEP_FREQ, 200)
    private var endBeepBuffer = generateTone(END_FREQ, 500)

    private fun regenerateBuffers() {
        singleBeepBuffer = generateTone(config.frequency.toDouble(), config.durationMs)
        tripleBeepBuffer = generateTripleBeep(config.frequency.toDouble(), config.durationMs)
        countdownBeepBuffer = generateTone(config.countdownFreq.toDouble(), config.durationMs)
        startBeepBuffer = generateTone(config.frequency.toDouble(), 200)
        endBeepBuffer = generateTone(END_FREQ, 500)
    }

    /**
     * 비프 시퀀스 시작.
     * @param distanceM 셔틀 거리 (m)
     * @param startFromLevel 시작 레벨 (빠��� 시작용, 기본 1)
     */
    fun start(distanceM: Int, startFromLevel: Int = 1) {
        stages = DynamicStages.generate(distanceM)
        currentStageIndex = (startFromLevel - 1).coerceIn(0, stages.size - 1)
        currentRepInStage = 0
        isRunning = true

        Log.d(TAG, "Beep start: ${distanceM}m, ${stages.size} levels, from Level $startFromLevel")

        // 5초 카운트다운 → 시작
        scheduleCountdown()
    }

    fun stop() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
        releaseAudio()
    }

    fun pause() {
        isRunning = false
        handler.removeCallbacksAndMessages(null)
    }

    fun resume() {
        if (currentStageIndex < stages.size) {
            isRunning = true
            scheduleNextBeep()
        }
    }

    /** 현재 경과 시간 (초) — 엔진 동기화용 */
    fun getElapsedSeconds(): Double {
        if (startTimeMs <= 0) return 0.0
        return (System.currentTimeMillis() - startTimeMs) / 1000.0
    }

    // === 스케줄링 ===

    private fun scheduleCountdown() {
        // 5, 4, 3, 2, 1 카운트
        for (i in 0 until 4) {
            handler.postDelayed({ playBuffer(countdownBeepBuffer) }, i * 1000L)
        }
        // 출발 비프 (5초째)
        handler.postDelayed({
            playBuffer(startBeepBuffer)
            startTimeMs = System.currentTimeMillis()
            scheduleNextBeep()
        }, 4000L)
    }

    // WHY(v2.1.0): @Synchronized — currentStageIndex + currentRepInStage 동시 업데이트 보호
    @Synchronized
    private fun scheduleNextBeep() {
        if (!isRunning) return
        if (currentStageIndex >= stages.size) {
            // 종료
            playBuffer(endBeepBuffer)
            isRunning = false
            val lastStage = stages.lastOrNull()
            ttsManager?.announceFinished(
                totalReps = lastStage?.cumulativeReps ?: 0,
                maxLevel = lastStage?.level ?: 0
            )
            onFinished?.invoke()
            return
        }

        val stage = stages[currentStageIndex]
        val intervalMs = (stage.secondsPerRep * 1000).toLong()

        // 현재 비프 재생
        currentRepInStage++
        val totalReps = if (currentStageIndex > 0) {
            stages[currentStageIndex - 1].cumulativeReps + currentRepInStage
        } else {
            currentRepInStage
        }

        val isLevelStart = currentRepInStage == 1 && currentStageIndex > 0
        if (isLevelStart) {
            // 레벨 전환: 트리플 비프 + TTS "레벨 N"
            playBuffer(tripleBeepBuffer)
            onLevelChange?.invoke(stage.level)
            ttsManager?.announceLevel(stage.level)
        } else {
            // 일반 비프 + TTS 회차 번호
            playBuffer(singleBeepBuffer)
        }
        onBeep?.invoke(stage.level, currentRepInStage, totalReps)
        ttsManager?.announceRep(currentRepInStage, isLevelStart)

        // 다음 비프 스케줄
        if (currentRepInStage >= stage.reps) {
            // 이 레벨 완료 → 다음 레벨
            currentStageIndex++
            currentRepInStage = 0
        }

        handler.postDelayed({ scheduleNextBeep() }, intervalMs)
    }

    // === 오디오 생성 ===

    // WHY(감사 #5): Thread-per-beep → 단일 스레드 실행기. 고속 레벨에서 스레드 폭발 방지.
    private val audioExecutor = Executors.newSingleThreadExecutor()

    // WHY(2.5): AudioTrack 풀링 — 매번 생성/해제하면 GC 압력.
    // 2개 AudioTrack을 교대 사용 (A/B 더블 버퍼링).
    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val audioFormat = AudioFormat.Builder()
        .setSampleRate(SAMPLE_RATE)
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    // 최대 버퍼 크기로 할당 (tripleBeep이 가장 큼)
    private val maxBufferBytes: Int by lazy { tripleBeepBuffer.size * 2 }
    private val pooledTracks: Array<AudioTrack?> = arrayOfNulls(2)
    private var currentTrackIdx = 0

    private fun getOrCreateTrack(bufferBytes: Int): AudioTrack {
        val idx = currentTrackIdx
        currentTrackIdx = (currentTrackIdx + 1) % 2

        val existing = pooledTracks[idx]
        if (existing != null && existing.bufferSizeInFrames * 2 >= bufferBytes) {
            try { existing.stop() } catch (_: Exception) {}
            return existing
        }

        // 기존 트랙이 작거나 없으면 새로 생성 (최대 크기로)
        existing?.release()
        val track = AudioTrack.Builder()
            .setAudioAttributes(audioAttrs)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(maxBufferBytes.coerceAtLeast(bufferBytes))
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        pooledTracks[idx] = track
        return track
    }

    private fun playBuffer(buffer: ShortArray) {
        audioExecutor.execute {
            try {
                val bufferBytes = buffer.size * 2
                val track = getOrCreateTrack(bufferBytes)
                track.write(buffer, 0, buffer.size)
                track.play()

                Thread.sleep((buffer.size.toLong() * 1000 / SAMPLE_RATE) + 50)
                track.stop()
            } catch (e: Exception) {
                Log.w(TAG, "비프 재생 실패: ${e.message}")
            }
        }
    }

    fun releaseAudio() {
        pooledTracks.forEachIndexed { i, track ->
            try { track?.stop() } catch (_: Exception) {}
            track?.release()
            pooledTracks[i] = null
        }
        audioExecutor.shutdown()
    }

    companion object {
        private const val TAG = "BeepGenerator"
        private const val SAMPLE_RATE = 22050
        private const val BEEP_FREQ = 275.0     // Hz — 공식 음원 실측 비프 주파수
        private const val COUNTDOWN_FREQ = 440.0 // Hz — 카운트다운용 낮은 톤
        private const val END_FREQ = 440.0       // Hz — 종료 톤
        private const val BEEP_DURATION_MS = 100  // 싱글 비프 길이
        private const val BEEP_AMPLITUDE = 0.8    // 볼륨 (0-1)

        /** 사인파 톤 버퍼 생성 */
        private fun generateTone(freqHz: Double, durationMs: Int): ShortArray {
            val numSamples = SAMPLE_RATE * durationMs / 1000
            val samples = ShortArray(numSamples)

            // 페이드인/아웃: 첫 5ms + 마지막 5ms (클릭 방지)
            val fadeSamples = SAMPLE_RATE * 5 / 1000

            for (i in 0 until numSamples) {
                val angle = 2.0 * PI * freqHz * i / SAMPLE_RATE
                var amplitude = BEEP_AMPLITUDE

                // 페이드인
                if (i < fadeSamples) {
                    amplitude *= i.toDouble() / fadeSamples
                }
                // 페이드아웃
                if (i > numSamples - fadeSamples) {
                    amplitude *= (numSamples - i).toDouble() / fadeSamples
                }

                samples[i] = (sin(angle) * amplitude * Short.MAX_VALUE).toInt().toShort()
            }
            return samples
        }

        /** 트리플 비프: on + 80ms off × 3회 */
        private fun generateTripleBeep(
            freqHz: Double = BEEP_FREQ,
            durationMs: Int = 100
        ): ShortArray {
            val onSamples = SAMPLE_RATE * durationMs / 1000
            val offSamples = SAMPLE_RATE * 80 / 1000
            val totalSamples = (onSamples + offSamples) * 3
            val result = ShortArray(totalSamples)
            val singleBeep = generateTone(freqHz, durationMs)

            var offset = 0
            repeat(3) {
                System.arraycopy(singleBeep, 0, result, offset, singleBeep.size)
                offset += onSamples + offSamples  // 무음 구간은 0으로 유지
            }
            return result
        }
    }
}
