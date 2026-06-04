package com.fireengineer.shuttlerun.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.fireengineer.shuttlerun.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground Service — 운동 중 백그라운드 유지.
 *
 * Phase 2: SensorHub + HealthServicesManager + SessionCollector를 소유.
 * Activity(NavGraph)에서 bind → sensorHub/healthServices/sessionCollector 접근.
 */
class ExerciseService : Service() {

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    // 센서 시스템 (서비스 생명주기 = 센서 생명주기)
    lateinit var sensorHub: SensorHub
        private set
    lateinit var healthServicesManager: HealthServicesManager
        private set

    inner class LocalBinder : Binder() {
        fun getService(): ExerciseService = this@ExerciseService
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        // 센서 시스템 초기화
        sensorHub = SensorHub(this)
        healthServicesManager = HealthServicesManager(this)

        Log.d(TAG, "ExerciseService 생성: 센서=${sensorHub.availableSensors()}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, createNotification())

        // Health Services 운동 세션 시작
        serviceScope.launch {
            try {
                healthServicesManager.startExercise()
                Log.d(TAG, "Health Services 운동 시작")
            } catch (e: Exception) {
                Log.w(TAG, "Health Services 시작 실패 (폴백 모드): ${e.message}")
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        // WHY(v2.1.0): runBlocking 완전 제거 — 메인 스레드 ANR 방지.
        // Health Services 정리는 별도 스코프에서 best-effort fire-and-forget.
        sensorHub.stop()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(500) {
                    healthServicesManager.stopExercise()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Health Services stop best-effort failed: ${e.message}")
            }
        }
        serviceScope.cancel()
        super.onDestroy()
        Log.d(TAG, "ExerciseService destroyed")
    }

    /** SessionCollector 팩토리 (SensorHub + HealthServices + Haptic + Profile 주입) */
    fun createSessionCollector(
        hapticManager: HapticManager? = null,
        profile: com.fireengineer.shuttlerun.data.UserProfile? = null
    ): SessionCollector {
        return SessionCollector(
            context = this,
            sensorHub = sensorHub,
            healthServicesManager = healthServicesManager,
            hapticManager = hapticManager,
            profile = profile ?: com.fireengineer.shuttlerun.data.UserProfile(this)
        )
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "왕복오래달리기",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "셔틀런 운동 중"
        }
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("왕복오래달리기")
            .setContentText("운동 진행 중...")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "ExerciseService"
        const val CHANNEL_ID = "shuttle_run_channel"
        const val NOTIFICATION_ID = 1
    }
}
