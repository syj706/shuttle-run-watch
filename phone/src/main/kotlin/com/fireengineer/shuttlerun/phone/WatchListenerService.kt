package com.fireengineer.shuttlerun.phone

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.SessionPaths
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * 워치에서 오는 명령을 수신 → PhoneAudioController / PhoneSessionStorage에 위임.
 *
 * WHY(v2.0.8): 재생 로직을 PhoneAudioController 싱글톤으로 분리.
 * Samsung Freecess freeze 대응 — PhoneMainActivity가 포그라운드일 때는
 * in-process MessageClient.addListener가 이 서비스 대신 메시지를 가로채므로
 * 이 서비스는 백그라운드 fallback 역할만 한다.
 *
 * WHY(v2.2.6): saveSessionData / handleSettingsSync 등 private 메서드 제거.
 * v2.0.9 리팩토링 후 PhoneSessionStorage로 이전됐지만 구 코드가 남아있던 dead code.
 */
class WatchListenerService : WearableListenerService() {

    // WHY: onDestroy에서 handler 콜백 정리 용. 재생 타이밍 콜백이 남으면 고스트 sync 발생.
    private val handler = Handler(Looper.getMainLooper())

    override fun onMessageReceived(event: MessageEvent) {
        PhoneAudioController.setSourceNodeId(event.sourceNodeId)
        Log.d("WatchListener", "Message: ${event.path} (${event.data.size} bytes)")
        when (event.path) {
            // WHY(audit 2026-06-03): 워치가 시작 명령을 재시도하므로 이미 재생 중이면 무시(재시작 방지)
            MessagePaths.CMD_START       -> if (!AudioStateHolder.isPlaying.value) PhoneAudioController.startPlayback(this, seekMs = 0)
            MessagePaths.CMD_START_QUICK -> if (!AudioStateHolder.isPlaying.value) PhoneAudioController.startPlayback(this, seekMs = MessagePaths.QUICK_START_POSITION_MS)
            MessagePaths.CMD_PAUSE       -> PhoneAudioController.pausePlayback(this)
            MessagePaths.CMD_RESUME      -> PhoneAudioController.resumePlayback(this)
            MessagePaths.CMD_STOP        -> PhoneAudioController.stopPlayback(this)
            MessagePaths.SETTINGS_SYNC   -> PhoneSessionStorage.handleSettingsSync(this, event.data)
            SessionPaths.SESSION_DATA    -> PhoneSessionStorage.saveSessionData(this, event.data)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
