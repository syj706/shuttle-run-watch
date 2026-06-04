package com.fireengineer.shuttlerun.service

import android.content.Context
import android.media.MediaPlayer
import com.fireengineer.shuttlerun.R
import com.fireengineer.shuttlerun.shared.ShuttleRunStages

/**
 * 공식 왕복오래달리기 음원 재생 관리.
 * MediaPlayer로 mp3 재생 + seek(빠른시작)
 */
class ShuttleAudioManager(private val context: Context) {

    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared = false

    /**
     * 재생할 음원 resource id.
     * WHY(오픈소스화 2026-06-04): 저작권 있는 공식 음원은 repo에서 제거됨.
     * 사용자가 `res/raw/shuttle_run_official.mp3`(또는 .ogg/.m4a)를 직접 넣으면 그걸 쓰고,
     * 없으면 BEEP_TIMES로 합성한 로열티프리 비프(`shuttle_run_beeps.ogg`)를 쓴다. README 참조.
     */
    private fun audioResId(): Int {
        val official = context.resources.getIdentifier("shuttle_run_official", "raw", context.packageName)
        return if (official != 0) official else R.raw.shuttle_run_beeps
    }

    /** 음원 준비 */
    fun prepare() {
        release()
        val mp = MediaPlayer.create(context, audioResId())
        if (mp == null) {
            android.util.Log.e("AudioManager", "MediaPlayer.create() returned null — audio resource missing or load failed")
            isPrepared = false
            return
        }
        mediaPlayer = mp.apply {
            setOnCompletionListener { isPrepared = false }
            isPrepared = true
        }
    }

    /** 1단계부터 시작 */
    fun play() {
        ensurePrepared()
        mediaPlayer?.start()
    }

    /** 특정 위치로 seek (밀리초) */
    fun seekTo(positionMs: Int) {
        ensurePrepared()
        mediaPlayer?.seekTo(positionMs)
    }

    /** 특정 단계부터 빠른시작 */
    fun playFromLevel(level: Int) {
        ensurePrepared()
        val seekMs = ShuttleRunStages.getStageStartTime(level) * 1000
        mediaPlayer?.apply {
            seekTo(seekMs)
            start()
        }
    }

    fun pause() {
        mediaPlayer?.takeIf { it.isPlaying }?.pause()
    }

    fun resume() {
        mediaPlayer?.start()
    }

    fun stop() {
        mediaPlayer?.apply {
            if (isPlaying) stop()
            isPrepared = false
        }
    }

    /** 현재 재생 위치 (밀리초) */
    fun getCurrentPositionMs(): Int {
        return mediaPlayer?.currentPosition ?: 0
    }

    /** 현재 재생 위치 (초) */
    fun getCurrentPositionSec(): Double {
        return getCurrentPositionMs() / 1000.0
    }

    /** 재생 중인지 */
    fun isPlaying(): Boolean {
        return mediaPlayer?.isPlaying == true
    }

    /** 총 재생 시간 (밀리초) */
    fun getDurationMs(): Int {
        return mediaPlayer?.duration ?: 0
    }

    fun release() {
        mediaPlayer?.release()
        mediaPlayer = null
        isPrepared = false
    }

    private fun ensurePrepared() {
        if (!isPrepared) prepare()
    }
}
