package com.fireengineer.shuttlerun.phone

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.google.android.gms.wearable.Wearable

/**
 * 음원 재생 컨트롤러 — 싱글톤.
 *
 * WHY(v2.0.8): WatchListenerService와 PhoneMainActivity 양쪽에서 공유.
 * 일부 Samsung 기기에서 Freecess가 background service를 freeze 시켜
 * WatchListenerService.onMessageReceived가 호출되지 않음 → 음원 재생 트리거 안 됨.
 * PhoneMainActivity가 떠있는 동안은 in-process MessageClient.addListener로
 * 메시지를 직접 받아 이 컨트롤러에 위임 → WearableListenerService 우회.
 */
object PhoneAudioController {
    private const val TAG = "PhoneAudio"

    private var mediaPlayer: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var sourceNodeId: String? = null

    // WHY(v2.2.6): 네임드 Runnable — pausePlayback/resumePlayback에서
    // 정확한 Runnable 참조로 취소·재시작. anonymous Runnable은 removeCallbacks 불가.
    private var syncRunnable: Runnable? = null

    /**
     * 커스텀 음원 URI — null이면 번들 기본 음원 사용(defaultAudioResId).
     * WHY(v2.2.2): 사용자가 임의 mp3/m4a 파일 선택 가능하도록 (StartScreen 파일 선택).
     */
    @Volatile
    var customAudioUri: android.net.Uri? = null

    /**
     * 번들 기본 음원 resource id.
     * WHY(오픈소스화 2026-06-04): 저작권 공식 음원은 repo에서 제거됨.
     * `res/raw/shuttle_run_official.*`가 있으면 그걸, 없으면 합성 비프(`shuttle_run_beeps.ogg`)를 쓴다.
     * (사용자는 StartScreen 파일 선택으로 외부 음원을 직접 지정할 수도 있음.) README 참조.
     */
    private fun defaultAudioResId(context: Context): Int {
        val official = context.resources.getIdentifier("shuttle_run_official", "raw", context.packageName)
        return if (official != 0) official else R.raw.shuttle_run_beeps
    }

    /** WHY(v2.2.5): resumePlayback이 mediaPlayer==null이면 no-op → 재생 버튼 무반응.
     *  호출자가 이 값으로 start/resume 분기. */
    val isInitialized: Boolean get() = mediaPlayer != null

    fun seekTo(positionMs: Int) {
        if (positionMs < 0) return
        mediaPlayer?.let { mp ->
            try {
                mp.seekTo(positionMs)
                AudioStateHolder.positionMs.value = positionMs
            } catch (e: Exception) {
                Log.e(TAG, "seekTo failed: ${e.message}")
            }
        }
    }

    private fun createMediaPlayer(context: Context): MediaPlayer? {
        val uri = customAudioUri
        return if (uri != null) {
            val mp = MediaPlayer()
            try {
                mp.setDataSource(context, uri)
                mp.prepare()
                mp
            } catch (e: Exception) {
                Log.e(TAG, "Custom URI load failed, falling back: ${e.message}")
                try { mp.release() } catch (_: Exception) {}
                MediaPlayer.create(context, defaultAudioResId(context))
            }
        } else {
            MediaPlayer.create(context, defaultAudioResId(context))
        }
    }

    /** 200ms 간격 포지션 sync 루프를 시작. 재생 중지 시 자동 종료. */
    private fun startSyncLoop(context: Context) {
        stopSyncLoop()
        val runnable = object : Runnable {
            override fun run() {
                val p = mediaPlayer ?: return
                if (!p.isPlaying) return
                val pos = p.currentPosition
                AudioStateHolder.positionMs.value = pos
                val nodeId = sourceNodeId
                if (nodeId != null) {
                    val data = java.nio.ByteBuffer.allocate(4).putInt(pos).array()
                    try {
                        Wearable.getMessageClient(context)
                            .sendMessage(nodeId, MessagePaths.SYNC_POSITION, data)
                    } catch (_: Exception) {}
                }
                handler.postDelayed(this, 200L)
            }
        }
        syncRunnable = runnable
        handler.post(runnable)
    }

    private fun stopSyncLoop() {
        syncRunnable?.let { handler.removeCallbacks(it) }
        syncRunnable = null
    }

    fun getWatchNodeId(): String? = sourceNodeId

    fun setSourceNodeId(nodeId: String?) {
        sourceNodeId = nodeId
    }

    fun startPlayback(context: Context, seekMs: Int) {
        Log.d(TAG, "startPlayback(seekMs=$seekMs)")
        stopPlayback(context)
        val mp = createMediaPlayer(context) ?: run {
            Log.e(TAG, "MediaPlayer.create() returned null")
            sendStateToWatch(context, "ERROR_MEDIA")
            AudioStateHolder.isPlaying.value = false
            return
        }
        mediaPlayer = mp.apply {
            if (seekMs > 0) seekTo(seekMs)
            setOnCompletionListener {
                Log.d(TAG, "OnCompletion — natural end")
                stopSyncLoop()
                AudioStateHolder.isPlaying.value = false
                AudioStateHolder.positionMs.value = 0
                sendStateToWatch(context, "STOPPED")
            }
            setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaPlayer error: what=$what extra=$extra")
                sendStateToWatch(context, "ERROR_PLAYBACK")
                true
            }
            start()
        }
        Log.d(TAG, "Playback started: seekMs=$seekMs, duration=${mp.duration}")
        AudioStateHolder.isPlaying.value = true
        AudioStateHolder.positionMs.value = seekMs
        sendStateToWatch(context, "PLAYING")
        startSyncLoop(context)
    }

    fun pausePlayback(context: Context) {
        Log.d(TAG, "pausePlayback")
        mediaPlayer?.takeIf { it.isPlaying }?.pause()
        stopSyncLoop()
        AudioStateHolder.isPlaying.value = false
        sendStateToWatch(context, "PAUSED")
    }

    fun resumePlayback(context: Context) {
        Log.d(TAG, "resumePlayback")
        val mp = mediaPlayer
        if (mp == null) {
            Log.w(TAG, "resumePlayback called but mediaPlayer is null")
            sendStateToWatch(context, "STOPPED")
            return
        }
        mp.start()
        AudioStateHolder.isPlaying.value = true
        sendStateToWatch(context, "PLAYING")
        // WHY(v2.2.6): pausePlayback이 stopSyncLoop()를 호출하므로 재개 시 루프 재시작 필수.
        // 이 누락으로 pause→resume 후 프로그레스바가 멈춰 보이던 버그 수정.
        startSyncLoop(context)
    }

    fun stopPlayback(context: Context) {
        Log.d(TAG, "stopPlayback")
        stopSyncLoop()
        mediaPlayer?.apply {
            try { if (isPlaying) stop() } catch (_: Exception) {}
            release()
        }
        mediaPlayer = null
        AudioStateHolder.isPlaying.value = false
        AudioStateHolder.positionMs.value = 0
        sendStateToWatch(context, "STOPPED")
    }

    private fun sendStateToWatch(context: Context, state: String) {
        val nodeId = sourceNodeId ?: return
        try {
            Wearable.getMessageClient(context)
                .sendMessage(nodeId, MessagePaths.SYNC_STATE, state.toByteArray())
        } catch (e: Exception) {
            Log.w(TAG, "sendStateToWatch failed: ${e.message}")
        }
    }

    // ───────── A-B 구간반복 ─────────

    fun startInterval(
        context: Context,
        aMs: Int,
        bMs: Int,
        repeatCount: Int,
        onCycle: (cycle: Int) -> Unit = {},
        onFinished: () -> Unit = {}
    ) {
        require(bMs > aMs) { "bMs($bMs) must be > aMs($aMs)" }
        Log.d(TAG, "startInterval a=${aMs}ms b=${bMs}ms repeat=$repeatCount")
        stopPlayback(context)

        val mp = createMediaPlayer(context) ?: run {
            Log.e(TAG, "MediaPlayer.create() returned null (interval)")
            sendStateToWatch(context, "ERROR_MEDIA")
            return
        }
        mediaPlayer = mp.apply {
            seekTo(aMs)
            setOnErrorListener { _, what, extra ->
                Log.e(TAG, "interval MediaPlayer error: $what/$extra")
                sendStateToWatch(context, "ERROR_PLAYBACK")
                true
            }
            start()
        }
        AudioStateHolder.isPlaying.value = true
        sendStateToWatch(context, "PLAYING")

        var cycle = 0
        val loopRunnable = object : Runnable {
            override fun run() {
                val p = mediaPlayer ?: return
                if (!p.isPlaying) return
                val pos = p.currentPosition
                AudioStateHolder.positionMs.value = pos
                val nodeId = sourceNodeId
                if (nodeId != null) {
                    val data = java.nio.ByteBuffer.allocate(4).putInt(pos).array()
                    try {
                        Wearable.getMessageClient(context)
                            .sendMessage(nodeId, MessagePaths.SYNC_POSITION, data)
                    } catch (_: Exception) {}
                }
                if (pos >= bMs) {
                    cycle += 1
                    onCycle(cycle)
                    if (nodeId != null) {
                        try {
                            Wearable.getMessageClient(context)
                                .sendMessage(nodeId, MessagePaths.CMD_LOOP_CYCLE, ByteArray(0))
                        } catch (_: Exception) {}
                    }
                    if (repeatCount > 0 && cycle >= repeatCount) {
                        Log.d(TAG, "interval finished after $cycle cycles")
                        stopPlayback(context)
                        if (nodeId != null) {
                            try {
                                Wearable.getMessageClient(context)
                                    .sendMessage(nodeId, MessagePaths.CMD_LOOP_STOP, ByteArray(0))
                            } catch (_: Exception) {}
                        }
                        onFinished()
                        return
                    }
                    p.seekTo(aMs)
                }
                handler.postDelayed(this, 100L)
            }
        }
        syncRunnable = loopRunnable
        handler.post(loopRunnable)
    }
}
