package com.fireengineer.shuttlerun.phone

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fireengineer.shuttlerun.phone.data.ReportViewModel
import com.fireengineer.shuttlerun.phone.data.SessionRepository
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.SessionPaths
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.fireengineer.shuttlerun.phone.ui.screens.ConditionScreen
import com.fireengineer.shuttlerun.phone.ui.screens.HistoryScreen
import com.fireengineer.shuttlerun.phone.ui.screens.ReportScreen
import com.fireengineer.shuttlerun.phone.ui.screens.SettingsScreen
import com.fireengineer.shuttlerun.phone.ui.screens.StartScreen
import com.fireengineer.shuttlerun.phone.ui.theme.ShuttleRunPhoneTheme

class PhoneMainActivity : ComponentActivity(), MessageClient.OnMessageReceivedListener {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = SessionRepository(this)

        // WHY(v2.2.6): lifecycleScope 사용 — 이전에 bare CoroutineScope를 썼는데
        // Activity 소멸 후에도 코루틴이 살아있는 누수 가능성이 있었음. lifecycleScope는 자동 취소.
        lifecycleScope.launch(Dispatchers.IO) {
            repository.migrateJsonToRoom()
        }

        setContent {
            ShuttleRunPhoneTheme {
                PhoneApp(repository)
            }
        }
    }

    // WHY(v2.0.8): in-process MessageClient.addListener — PhoneMainActivity가 떠있는 동안
    // WatchListenerService를 우회하고 직접 메시지 수신. Samsung Freecess가 background service를
    // freeze해도 Activity는 foreground라 freeze 안 됨. 음원 재생이 확실히 트리거됨.
    override fun onResume() {
        super.onResume()
        Wearable.getMessageClient(this).addListener(this)
        Log.d("PhoneMainActivity", "MessageClient listener registered")
    }

    override fun onPause() {
        super.onPause()
        Wearable.getMessageClient(this).removeListener(this)
        Log.d("PhoneMainActivity", "MessageClient listener unregistered")
    }

    override fun onMessageReceived(event: MessageEvent) {
        PhoneAudioController.setSourceNodeId(event.sourceNodeId)
        Log.d("PhoneMainActivity", "Message: ${event.path} (${event.data.size} bytes)")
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
}

sealed class Screen(val route: String, val label: String) {
    data object Start     : Screen("start",     "시작")
    data object Report    : Screen("report",    "리포트")
    data object History   : Screen("history",   "기록")
    data object Condition : Screen("condition", "컨디션")
    data object Settings  : Screen("settings",  "설정")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneApp(repository: SessionRepository) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val screens = listOf(Screen.Start, Screen.Report, Screen.History, Screen.Condition, Screen.Settings)

    // WHY(v2.0.4): produceState로 IO 작업을 컴포지션 외부에서 비동기 처리 — 메인 스레드 ANR 방지
    val sessions by produceState<List<com.fireengineer.shuttlerun.phone.data.SessionSummary>>(initialValue = emptyList()) {
        value = repository.getAllSessions()
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
            ) {
                val currentDestination by navController.currentBackStackEntryAsState()
                screens.forEach { screen ->
                    val selected = currentDestination?.destination?.hierarchy?.any {
                        it.route == screen.route
                    } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            when (screen) {
                                Screen.Start     -> Icon(Icons.Default.PlayArrow, screen.label)
                                Screen.Report    -> Icon(Icons.Default.Analytics, screen.label)
                                Screen.History   -> Icon(Icons.Default.History,   screen.label)
                                Screen.Condition -> Icon(Icons.Default.Favorite,  screen.label)
                                Screen.Settings  -> Icon(Icons.Default.Settings,  screen.label)
                            }
                        },
                        label = { Text(screen.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                        )
                    )
                }
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = Screen.Start.route,
            modifier = Modifier.padding(paddingValues)
        ) {
            composable(Screen.Start.route) { StartScreen() }
            composable(Screen.Report.route) {
                val reportViewModel: ReportViewModel = viewModel()
                ReportScreen(viewModel = reportViewModel)
            }
            composable(Screen.History.route)   { HistoryScreen(sessions = sessions) }
            composable(Screen.Condition.route) { ConditionScreen() }
            composable(Screen.Settings.route)  { SettingsScreen() }
        }
    }
}
