package com.fireengineer.shuttlerun.service

import android.content.Context
import android.util.Log
import com.fireengineer.shuttlerun.BuildConfig
import com.fireengineer.shuttlerun.analysis.DerivedMetrics
import com.fireengineer.shuttlerun.analysis.FatigueScorer
import com.fireengineer.shuttlerun.analysis.FatigueAnalyzer
import com.fireengineer.shuttlerun.analysis.GaitAnalyzer
import com.fireengineer.shuttlerun.analysis.InjuryPreventionEngine
import com.fireengineer.shuttlerun.analysis.LevelPredictor
import com.fireengineer.shuttlerun.analysis.RecoveryHrTracker
import com.fireengineer.shuttlerun.analysis.StepDetector
import com.fireengineer.shuttlerun.data.UserProfile
import com.fireengineer.shuttlerun.shared.FatigueData
import com.fireengineer.shuttlerun.shared.RecoveryData
import com.fireengineer.shuttlerun.shared.SessionData
import com.fireengineer.shuttlerun.shared.SessionPaths
import com.fireengineer.shuttlerun.shared.TurnData
import com.fireengineer.shuttlerun.shared.toJson
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * 운동 세션 조율자.
 *
 * WHY(리팩토링): 이전 버전은 GaitAnalyzer와 InjuryPreventionEngine을 직접 소유하고
 * SensorHub도 직접 구독했음 (God Object). 이제 파이프라인이 명확:
 *
 *   SensorHub → StepDetector → GaitAnalyzer (통계 집계)
 *                            → InjuryEngine (위험 판정)
 *                            → SessionCollector (HR/기압 + 결과 조합)
 */
class SessionCollector(
    private val context: Context,
    private val sensorHub: SensorHub,
    private val healthServicesManager: HealthServicesManager? = null,
    private val hapticManager: HapticManager? = null,
    private val profile: UserProfile = UserProfile(context)
) {
    /** 래더/컨디셔닝 모드에서 자이로 해제 (턴 감지 불필요, 배터리 절약) */
    fun disableGyro() = sensorHub.stopGyro()
    fun enableGyro() = sensorHub.startGyro()
    var session = SessionData()
        private set

    // 파이프라인: StepDetector → 구독자들
    val stepDetector = StepDetector(sensorHub)
    val gaitAnalyzer = GaitAnalyzer(stepDetector, profile.shuttleDistanceM)
    val injuryEngine = InjuryPreventionEngine(
        stepDetector = stepDetector,
        onAlert = { alertType ->
            hapticManager?.injuryWarning()
            Log.d(TAG, "Injury alert: $alertType")
        },
        wristToTibiaFactor = profile.impactCorrectionFactor
    )
    val recoveryTracker = RecoveryHrTracker()

    private var collectorScope: CoroutineScope? = null
    private var lastTurnTimeMs = 0L
    private var currentRep = 0
    // WHY(audit 2026-06-03): 종료 후 회복심박(HRR1) 측정 활성 플래그. true일 때 HR을 recoveryTracker에도 공급.
    @Volatile
    private var recoveryActive = false

    // WHY(v2.0.6): 분석 collect 안에서 예외 발생 시 앱 크래시 방지.
    // SupervisorJob은 형제 코루틴 격리만 하고, child의 uncaught exception은 여전히 fatal.
    private val collectorHandler = CoroutineExceptionHandler { _, e ->
        Log.e(TAG, "uncaught in SessionCollector coroutine: ${e.message}", e)
    }

    fun startCollecting() {
        session = SessionData(
            appVersion = BuildConfig.VERSION_NAME,
            shuttleDistanceM = profile.shuttleDistanceM,
            quickStart = profile.quickStartEnabled,
            audioTarget = profile.audioPlaybackTarget
        )
        lastTurnTimeMs = System.currentTimeMillis()
        currentRep = 0

        sensorHub.start()

        // WHY(v2.0.4): 로컬 변수에 새 스코프 생성 후 멤버에 할당 — !! 제거 + race 방지
        // WHY(v2.0.6): + collectorHandler로 uncaught 격리
        val scope = CoroutineScope(Dispatchers.Default + SupervisorJob() + collectorHandler)
        collectorScope = scope

        // 단일 파이프라인: StepDetector가 감지, 나머지는 구독
        stepDetector.start(scope)
        gaitAnalyzer.start(scope)
        injuryEngine.start(scope)

        // HR (Health Services → hrSamples + GaitAnalyzer)
        healthServicesManager?.let { hsm ->
            scope.launch {
                hsm.hrFlow
                    .catch { e -> Log.e(TAG, "hrFlow error: ${e.message}", e) }
                    .collect { hrSample ->
                        runCatching {
                            val bpm = hrSample.bpm.toInt()
                            if (bpm > 0) {
                                session.hrSamples.add(bpm)
                                gaitAnalyzer.addHrSample(bpm)
                                // WHY(audit 2026-06-03): 회복 측정 중이면 HRR1 추적기에도 공급
                                if (recoveryActive) recoveryTracker.addSample(bpm)
                            }
                        }.onFailure { Log.e(TAG, "hrFlow collect error: ${it.message}", it) }
                    }
            }
        }

        // 기압계 → 고도
        scope.launch {
            sensorHub.pressureFlow
                .catch { e -> Log.e(TAG, "pressureFlow error: ${e.message}", e) }
                .collect { sample ->
                    runCatching {
                        if (session.altitudeM == 0.0 && sample.altitudeM != 0f) {
                            session = session.copy(altitudeM = sample.altitudeM.toDouble())
                        }
                    }.onFailure { Log.e(TAG, "pressureFlow collect error: ${it.message}", it) }
                }
        }

        Log.d(TAG, "Collecting: sensors=${sensorHub.availableSensors()}")
    }

    /** HR 폴백 (Health Services 미사용 시) */
    fun addHrSample(bpm: Int) {
        if (bpm > 0 && healthServicesManager == null) {
            session.hrSamples.add(bpm)
            gaitAnalyzer.addHrSample(bpm)
        }
    }

    fun addIbiSample(ibiMs: Int) {
        if (ibiMs > 0) session.ibiSamples.add(ibiMs)
    }

    fun onRepChange(rep: Int, level: Int) {
        val now = System.currentTimeMillis()
        if (currentRep > 0 && lastTurnTimeMs > 0) {
            val repDuration = (now - lastTurnTimeMs) / 1000.0
            session.turns.add(TurnData(rep = currentRep, timeS = repDuration, turnTimeMs = 0, peakDecel = 0.0, cadenceSpm = 0))
        }

        gaitAnalyzer.onRepChange(rep, level)
        currentRep = rep
        lastTurnTimeMs = now
    }

    fun finalize(
        maxLevel: Int, maxRepInLevel: Int, totalReps: Int,
        totalTimeS: Int, rawScore: Int, finalScore: Double, vo2maxBeep: Double
    ) { try {
        val actualHrAvg = if (session.hrSamples.isNotEmpty()) session.hrSamples.average().toInt() else 0
        val actualHrMax = session.hrSamples.maxOrNull() ?: 0
        val hrvPostRmssd = computeRmssd(session.ibiSamples)

        val gaitMetrics = gaitAnalyzer.computeGaitMetrics()
        val levelDetails = gaitAnalyzer.computeLevelDetails()
        val injuryRisk = injuryEngine.computeInjuryRiskData()

        val derived = DerivedMetrics.compute(
            hrSamples = session.hrSamples.toList(),
            gaitMetrics = gaitMetrics,
            levelDetails = levelDetails,
            bodyWeightKg = profile.bodyWeightKg.toDouble(),
            age = profile.age,
            isMale = profile.gender.name == "MALE",
            maxLevel = maxLevel,
            totalTimeSec = totalTimeS,
            altitudeM = sensorHub.latestAltitudeM.toDouble()
        )

        // Recovery HR tracking
        val recoveryData = if (recoveryTracker.isComplete()) {
            RecoveryData(
                peakHr = recoveryTracker.getPeakHr(),
                hrAt30s = 0, // not tracked separately yet
                hrAt60s = recoveryTracker.getHrAt60s(),
                hrr1 = recoveryTracker.getRecoveryHr(),
                recoveryRating = recoveryTracker.getRating(),
                recoveryCurve = recoveryTracker.getSamples().map { it.second }
            )
        } else RecoveryData()

        // Fatigue analysis
        val fatigueResult = FatigueAnalyzer.analyze(session.hrSamples.toList(), maxLevel)
        val fatigueData = FatigueData(
            type = fatigueResult.type.name,
            description = fatigueResult.description,
            recommendation = fatigueResult.recommendation,
            firstHalfHrRise = session.hrSamples.let { samples ->
                if (samples.size >= 4) {
                    val mid = samples.size / 2
                    samples[mid - 1] - samples[0]
                } else 0
            },
            secondHalfHrRise = session.hrSamples.let { samples ->
                if (samples.size >= 4) {
                    val mid = samples.size / 2
                    samples.last() - samples[mid]
                } else 0
            }
        )

        session = session.copy(
            maxLevel = maxLevel, maxRepInLevel = maxRepInLevel, totalReps = totalReps,
            totalDistanceM = totalReps * profile.shuttleDistanceM,
            totalTimeS = totalTimeS, rawScore = rawScore, finalScore = finalScore,
            vo2maxBeep = vo2maxBeep, hrAvg = actualHrAvg, hrMax = actualHrMax,
            gender = profile.gender.name, age = profile.age, targetScore = profile.targetScore,
            hrvPostRmssd = hrvPostRmssd, altitudeM = sensorHub.latestAltitudeM.toDouble(),
            gaitMetrics = gaitMetrics, derivedMetrics = derived, injuryRisk = injuryRisk,
            levelDetails = levelDetails.toMutableList(),
            recoveryData = recoveryData,
            fatigueData = fatigueData
        )

        // WHY(감사 #7): copy() 후에도 MutableList가 공유되므로, 새 리스트로 교체
        session.cadenceByLevel.clear()
        session.cadenceByLevel.addAll(levelDetails.map { it.avgCadence })

        // CB Fatigue Index — record to daily history
        try {
            val fatigueScorer = FatigueScorer(context)
            val cbfi = fatigueScorer.calculateSessionCBFI(
                cumulativeLoadAU = injuryRisk.cumulativeLoadAU,
                bodyWeightKg = profile.bodyWeightKg,
                trimpScore = derived.trimpScore,
                conditionScore = 50  // default; Health Connect data on phone side
            )
            fatigueScorer.recordDailyCBFI(cbfi)
            Log.d(TAG, "CBFI recorded: $cbfi")
        } catch (e: Exception) {
            Log.w(TAG, "CBFI recording failed: ${e.message}")
        }

        Log.d(TAG, "Finalized: GCT=${gaitMetrics.avgGctMs}ms, alerts=${injuryRisk.totalAlerts}")
    } catch (e: Exception) {
        Log.e(TAG, "finalize() failed: ${e.message}", e)
    } finally {
        // WHY(v2.1.0): 예외 발생해도 센서/코루틴 반드시 정리
        stopCollecting()
    } }

    private fun computeRmssd(ibiSamples: List<Int>): Double {
        if (ibiSamples.size < 2) return 0.0
        var sumSqDiff = 0.0
        for (i in 1 until ibiSamples.size) {
            val diff = (ibiSamples[i] - ibiSamples[i - 1]).toDouble()
            sumSqDiff += diff * diff
        }
        return kotlin.math.sqrt(sumSqDiff / (ibiSamples.size - 1))
    }

    suspend fun sendToPhone() {
        try {
            val json = session.toJson()
            val data = json.toByteArray(Charsets.UTF_8)
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val phoneNode = nodes.firstOrNull() ?: return
            Wearable.getMessageClient(context).sendMessage(phoneNode.id, SessionPaths.SESSION_DATA, data).await()
            Log.d(TAG, "Sent to phone: ${data.size} bytes")
        } catch (e: Exception) {
            Log.e(TAG, "Send failed: ${e.message}")
        }
    }

    fun stopCollecting() {
        recoveryActive = false
        sensorHub.stop()
        collectorScope?.cancel()
        collectorScope = null
    }

    fun startRecoveryTracking() {
        val currentHr = session.hrSamples.lastOrNull() ?: return
        recoveryTracker.startTracking(currentHr)
        recoveryActive = true
    }

    fun addRecoveryHrSample(bpm: Int) {
        recoveryTracker.addSample(bpm)
    }

    companion object {
        private const val TAG = "SessionCollector"
    }
}
