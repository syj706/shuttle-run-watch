package com.fireengineer.shuttlerun.navigation

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.fireengineer.shuttlerun.analysis.Vo2maxCalculator
import com.fireengineer.shuttlerun.data.AppDatabase
import com.fireengineer.shuttlerun.data.UserProfile
import com.fireengineer.shuttlerun.data.WorkoutRecord
import com.fireengineer.shuttlerun.gamification.RankSystem
import com.fireengineer.shuttlerun.presentation.screens.*
import com.fireengineer.shuttlerun.service.ExerciseService
import com.fireengineer.shuttlerun.service.SessionCollector
import com.fireengineer.shuttlerun.service.FreeEngine
import com.fireengineer.shuttlerun.service.IntervalEngine
import com.fireengineer.shuttlerun.service.ShuttleRunEngine
import com.fireengineer.shuttlerun.service.TrainingEngine
import com.fireengineer.shuttlerun.analysis.FatigueScorer
import com.fireengineer.shuttlerun.analysis.RecoveryMonitor
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

object Routes {
    const val PERMISSION = "permission"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val WORKOUT = "workout"
    const val RESULT = "result"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val CALIBRATION = "calibration"
    const val DEBUG = "debug"
    const val TRAINING = "training"
    const val RECOVERY = "recovery"
    const val INTERVAL = "interval"
    const val FREE = "free"
}

@Composable
fun ShuttleRunNavGraph() {
    val navController = rememberSwipeDismissableNavController()
    val context = LocalContext.current
    val profile = remember { UserProfile(context) }
    val engine = remember { ShuttleRunEngine(context, profile) }
    val trainingEngine = remember {
        TrainingEngine(
            hapticManager = engine.hapticManager,
            recoveryMonitor = RecoveryMonitor(maxHr = profile.estimatedMaxHr),
            ttsManager = engine.ttsManager
        )
    }
    val fatigueScorer = remember { FatigueScorer(context) }
    val db = remember { AppDatabase.getInstance(context) }
    val scope = rememberCoroutineScope()

    // WHY(감사 #3): ExerciseService가 SensorHub/HealthServicesManager를 단일 소유.
    // NavGraph는 Service bind로 SessionCollector를 획득한다.
    var exerciseService by remember { mutableStateOf<ExerciseService?>(null) }
    var sessionCollector by remember { mutableStateOf<SessionCollector?>(null) }

    // WHY(B1): pendingStart로 경쟁조건 해소 — engine.start()를 onServiceConnected 후 실행
    var pendingQuickStart by remember { mutableStateOf<Boolean?>(null) }

    val serviceConnection = remember {
        object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val service = (binder as ExerciseService.LocalBinder).getService()
                exerciseService = service
                val collector = service.createSessionCollector(engine.hapticManager, profile)
                sessionCollector = collector
                engine.sessionCollector = collector
                // 서비스 바인드 완료 후 엔진 시작 (경쟁조건 해소)
                pendingQuickStart?.let { qs ->
                    engine.start(quickStart = qs)
                    pendingQuickStart = null
                }
            }
            override fun onServiceDisconnected(name: ComponentName?) {
                exerciseService = null
                sessionCollector = null
            }
        }
    }

    val workoutState by engine.workoutState.collectAsState()

    LaunchedEffect(Unit) {
        val prReps = db.workoutDao().getPersonalBestReps() ?: 0
        engine.setPersonalBest(prReps)
        engine.phoneClient.register()
        engine.phoneClient.findPhone()
    }

    val phoneConnected by engine.phoneClient.phoneConnected.collectAsState()
    val sessionSavedAt by engine.phoneClient.sessionSavedAt.collectAsState()

    // WHY(audit 2026-06-03): 엔진의 1회성 안내(폰 무응답 폴백 등)를 토스트로 표시
    val userMessage by engine.userMessage.collectAsState()
    LaunchedEffect(userMessage) {
        userMessage?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            engine.consumeUserMessage()
        }
    }

    // WHY(audit 2026-06-03): HR을 엔진에 연결하는 유일한 다리. (워치 HR 배지·기록·LevelPredictor)
    // + 폰 주도 세션(구간반복/자유)이 활성이면 해당 엔진에도 HR 공급.
    LaunchedEffect(exerciseService) {
        val svc = exerciseService ?: return@LaunchedEffect
        svc.healthServicesManager.hrFlow.collect { hr ->
            val bpm = hr.bpm.toInt()
            engine.updateHeartRate(bpm)
            if (engine.intervalEngine.intervalState.value.phase == IntervalEngine.Phase.RUNNING) engine.intervalEngine.updateHeartRate(bpm)
            if (engine.freeEngine.freeState.value.phase == FreeEngine.Phase.RUNNING) engine.freeEngine.updateHeartRate(bpm)
        }
    }

    // WHY(audit 2026-06-03): 폰(StartScreen)에서 구간반복/자유 세션 시작 → CMD가 워치로 와서
    // intervalEngine/freeEngine 이 RUNNING 됨 → 자동으로 해당 화면 진입 + 센서/HR용 서비스 기동.
    val intervalPhase = engine.intervalEngine.intervalState.collectAsState().value.phase
    val freePhase = engine.freeEngine.freeState.collectAsState().value.phase

    fun startPhoneSessionService() {
        if (exerciseService != null) return
        val intent = Intent(context, ExerciseService::class.java)
        context.startForegroundService(intent)
        context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
    }
    fun endPhoneSessionService() {
        try { context.unbindService(serviceConnection) } catch (_: Exception) {}
        context.stopService(Intent(context, ExerciseService::class.java))
        exerciseService = null
    }

    LaunchedEffect(intervalPhase) {
        if (workoutState.state != ShuttleRunEngine.State.IDLE) return@LaunchedEffect
        when (intervalPhase) {
            IntervalEngine.Phase.RUNNING -> { startPhoneSessionService(); navController.navigate(Routes.INTERVAL) }
            IntervalEngine.Phase.FINISHED -> {
                endPhoneSessionService()
                navController.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
            }
            else -> {}
        }
    }
    LaunchedEffect(freePhase) {
        if (workoutState.state != ShuttleRunEngine.State.IDLE) return@LaunchedEffect
        when (freePhase) {
            FreeEngine.Phase.RUNNING -> { startPhoneSessionService(); navController.navigate(Routes.FREE) }
            FreeEngine.Phase.FINISHED -> {
                endPhoneSessionService()
                navController.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = true } }
            }
            else -> {}
        }
    }

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = Routes.PERMISSION
    ) {
        composable(Routes.PERMISSION) {
            PermissionScreen(
                onGranted = {
                    val dest = if (profile.onboardingComplete) Routes.HOME else Routes.ONBOARDING
                    navController.navigate(dest) {
                        popUpTo(Routes.PERMISSION) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.ONBOARDING) {
            OnboardingScreen(
                profile = profile,
                onComplete = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HOME) {
            // WHY: ToggleChip 즉시 반영을 위해 state hoisting (profile은 SharedPreferences라 recomposition 안 됨)
            var quickStart by remember { mutableStateOf(profile.quickStartEnabled) }
            // v2.0.5: 운동 진행 여부 — 사용자가 우측 스와이프로 실수로 나간 경우 복귀용
            val isWorkoutInProgress = workoutState.state == ShuttleRunEngine.State.RUNNING ||
                                       workoutState.state == ShuttleRunEngine.State.PAUSED ||
                                       workoutState.state == ShuttleRunEngine.State.COUNTDOWN
            HomeScreen(
                quickStartEnabled = quickStart,
                onQuickStartToggle = { enabled ->
                    quickStart = enabled
                    profile.quickStartEnabled = enabled
                },
                onStart = { qs ->
                    // WHY(v2.0.7): 이전 세션의 잔재 state 초기화.
                    // 사용자가 Result에서 onDone 안 누르고 swipe-back으로 나간 경우
                    // engine.state == FINISHED 잔존 → WORKOUT 재진입 시 LaunchedEffect 즉시 발화 → finalize() → 전체 종료.
                    // 음원 1.5초 끊김의 진짜 원인이었음 (NPE 아님).
                    engine.reset()

                    // Service 시작 + 바인드 → SessionCollector 획득
                    val intent = Intent(context, ExerciseService::class.java)
                    context.startForegroundService(intent)
                    context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)

                    // B1: engine.start()는 onServiceConnected에서 실행 (경쟁조건 방지)
                    pendingQuickStart = qs
                    navController.navigate(Routes.WORKOUT)
                },
                workoutInProgress = isWorkoutInProgress,
                onResumeWorkout = {
                    // 이미 engine은 RUNNING 상태이므로 라우트만 다시 진입
                    navController.navigate(Routes.WORKOUT)
                },
                onCalibration = { navController.navigate(Routes.CALIBRATION) },
                onSettings = { navController.navigate(Routes.SETTINGS) },
                onHistory = { navController.navigate(Routes.HISTORY) },
                onDebug = { navController.navigate(Routes.DEBUG) },
                onTraining = { navController.navigate(Routes.TRAINING) },
                weeklyTurns = profile.weeklyTurnCount,
                weeklyTurnLimit = profile.weeklyTurnLimit,
                // WHY(v2.1.0): DB 에러 시 NPE 방지 — 기본값 0으로 폴백
                fatigueScore = try { fatigueScorer.getWeeklySummary().weeklyFatigueTotal.coerceIn(0, 100) } catch (_: Exception) { 0 },
                acwr = try { fatigueScorer.calculateACWR() } catch (_: Exception) { 0.0 },
                acwrRisk = try { fatigueScorer.getACWRRisk().name } catch (_: Exception) { "" }
            )
        }

        composable(Routes.WORKOUT) {
            WorkoutScreen(
                workoutState = workoutState,
                onPause = { engine.pause() },
                onResume = { engine.resume() },
                onStop = { engine.stop() }
            )

            // SessionCollector 준비되면 수집 시작
            LaunchedEffect(sessionCollector) {
                sessionCollector?.startCollecting()
            }

            // WHY(v2.0.7): snapshotFlow + drop(1) — 컴포저블 진입 시 초기값(잔재 FINISHED)으로 발화하지 않고
            // 오직 RUNNING→FINISHED 같은 진짜 transition에만 finalize 실행.
            // 음원 1.5초 끊김의 진짜 원인이었음 (NPE 아님).
            LaunchedEffect(Unit) {
                androidx.compose.runtime.snapshotFlow { workoutState.state }
                    .drop(1)
                    .filter { it == ShuttleRunEngine.State.FINISHED }
                    .collect {
                        val playback = workoutState.playback
                        val vo2max = Vo2maxCalculator.calculate(playback.level, playback.repInStage, profile.age)
                        val xp = RankSystem.calculateXp(
                            totalReps = playback.totalReps,
                            isNewPR = workoutState.isPR,
                            targetScoreAchieved = workoutState.rawScore >= profile.targetScore
                        )
                        profile.totalXp += xp
                        profile.lastWorkoutDate = System.currentTimeMillis()

                        val record = WorkoutRecord(
                            maxLevel = playback.level,
                            maxRepInLevel = playback.repInStage,
                            totalReps = playback.totalReps,
                            rawScore = workoutState.rawScore,
                            finalScore = workoutState.finalScore,
                            durationSeconds = workoutState.elapsedSeconds,
                            distanceMeters = workoutState.distanceMeters,
                            shuttleDistanceM = profile.shuttleDistanceM,
                            startLevel = if (profile.quickStartEnabled) 0 else 1,
                            avgHeartRate = workoutState.avgHeartRate,
                            maxHeartRate = workoutState.maxHeartRate,
                            vo2max = vo2max,
                            gender = profile.gender.name,
                            age = profile.age,
                            xpEarned = xp
                        )
                        db.workoutDao().insert(record)

                        // WHY(audit 2026-06-03): HR이 측정 중이면 종료 후 60초 회복심박(HRR1) 측정 화면으로.
                        // HR이 없으면(센서 미지원 등) 측정 의미가 없어 바로 결과로. finalize/teardown은 회복 후 실행.
                        if (workoutState.heartRate > 0) {
                            sessionCollector?.startRecoveryTracking()
                            navController.navigate(Routes.RECOVERY) {
                                popUpTo(Routes.WORKOUT) { inclusive = true }
                            }
                        } else {
                            sessionCollector?.finalize(
                                maxLevel = playback.level,
                                maxRepInLevel = playback.repInStage,
                                totalReps = playback.totalReps,
                                totalTimeS = workoutState.elapsedSeconds,
                                rawScore = workoutState.rawScore,
                                finalScore = workoutState.finalScore,
                                vo2maxBeep = vo2max
                            )
                            try { context.unbindService(serviceConnection) } catch (_: Exception) {}
                            context.stopService(Intent(context, ExerciseService::class.java))
                            navController.navigate(Routes.RESULT) {
                                popUpTo(Routes.WORKOUT) { inclusive = true }
                            }
                        }
                    }
            }
        }

        composable(Routes.RECOVERY) {
            // WHY(audit 2026-06-03): 종료 후 60초 회복심박(HRR1) 측정. HR이 살아있는 동안만 의미.
            val playback = workoutState.playback
            val vo2max = Vo2maxCalculator.calculate(playback.level, playback.repInStage, profile.age)
            RecoveryScreen(
                currentHr = workoutState.heartRate,
                peakHr = sessionCollector?.recoveryTracker?.getPeakHr() ?: 0,
                onComplete = {
                    sessionCollector?.finalize(
                        maxLevel = playback.level,
                        maxRepInLevel = playback.repInStage,
                        totalReps = playback.totalReps,
                        totalTimeS = workoutState.elapsedSeconds,
                        rawScore = workoutState.rawScore,
                        finalScore = workoutState.finalScore,
                        vo2maxBeep = vo2max
                    )
                    try { context.unbindService(serviceConnection) } catch (_: Exception) {}
                    context.stopService(Intent(context, ExerciseService::class.java))
                    navController.navigate(Routes.RESULT) {
                        popUpTo(Routes.RECOVERY) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.RESULT) {
            val playback = workoutState.playback
            val vo2max = Vo2maxCalculator.calculate(playback.level, playback.repInStage, profile.age)
            val rank = RankSystem.getRank(profile.totalXp)

            ResultScreen(
                workoutState = workoutState,
                vo2max = vo2max,
                xpEarned = RankSystem.calculateXp(
                    playback.totalReps, workoutState.isPR, workoutState.rawScore >= profile.targetScore
                ),
                rankName = rank.name,
                phoneConnected = phoneConnected,
                sessionSaved = sessionSavedAt > 0L,
                onSendToPhone = {
                    scope.launch { sessionCollector?.sendToPhone() }
                },
                onDone = {
                    engine.reset()
                    sessionCollector = null
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.HISTORY) {
            val records by db.workoutDao().getRecent(20).collectAsState(initial = emptyList())
            var prReps by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { prReps = db.workoutDao().getPersonalBestReps() ?: 0 }

            HistoryScreen(
                records = records,
                prReps = prReps,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                profile = profile,
                phoneConnected = phoneConnected,
                onBack = { navController.popBackStack() },
                onDebug = { navController.navigate(Routes.DEBUG) }
            )
        }

        composable(Routes.DEBUG) {
            // 디버그용 독립 SensorHub (운동 중이 아닐 때 사용)
            val debugSensorHub = remember { com.fireengineer.shuttlerun.service.SensorHub(context) }
            val debugStepDetector = remember { com.fireengineer.shuttlerun.analysis.StepDetector(debugSensorHub) }
            DebugScreen(
                sensorHub = debugSensorHub,
                stepDetector = debugStepDetector,
                healthServicesManager = exerciseService?.healthServicesManager,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.CALIBRATION) {
            CalibrationScreen(
                targetDistanceM = profile.shuttleDistanceM,
                onDone = { measuredM ->
                    if (measuredM > 0) {
                        profile.shuttleDistanceM = measuredM.toInt()
                    }
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.INTERVAL) {
            val st by engine.intervalEngine.intervalState.collectAsState()
            IntervalLoopScreen(
                state = st,
                onStop = {
                    engine.phoneClient.sendStop()   // 폰 오디오 루프도 정지
                    engine.intervalEngine.stop()    // → FINISHED → 위 LaunchedEffect가 정리+홈
                }
            )
        }

        composable(Routes.FREE) {
            val st by engine.freeEngine.freeState.collectAsState()
            FreeRunScreen(
                state = st,
                onStop = { engine.freeEngine.stop() }   // → FINISHED → 정리+홈
            )
        }

        composable(Routes.TRAINING) {
            val tState by trainingEngine.trainingState.collectAsState()
            val rState by trainingEngine.recoveryMonitor.state.collectAsState()
            val rElapsed by trainingEngine.recoveryMonitor.recoveryElapsedS.collectAsState()

            TrainingScreen(
                trainingState = tState,
                recoveryState = rState,
                recoveryElapsedS = rElapsed,
                recoveryTargetHr = trainingEngine.recoveryMonitor.targetHr,
                onSelectMode = { mode ->
                    trainingEngine.start(mode, profile.shuttleDistanceM)
                },
                onPause = { trainingEngine.pause() },
                onResume = { trainingEngine.resume() },
                onEndRound = { trainingEngine.endCurrentRound() },
                onStop = {
                    profile.addTurns(tState.totalReps)
                    trainingEngine.stop()
                },
                onBack = {
                    trainingEngine.reset()
                    navController.popBackStack()
                }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.release()
            sessionCollector?.stopCollecting()
            try { context.unbindService(serviceConnection) } catch (_: Exception) {}
        }
    }
}
