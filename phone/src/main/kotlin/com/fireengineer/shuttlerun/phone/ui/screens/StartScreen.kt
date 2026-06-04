@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.fireengineer.shuttlerun.phone.ui.screens

import android.content.Context
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fireengineer.shuttlerun.phone.AudioStateHolder
import com.fireengineer.shuttlerun.phone.PhoneAudioController
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import com.fireengineer.shuttlerun.phone.ui.theme.AccentOrange
import com.fireengineer.shuttlerun.phone.ui.theme.CardDark
import com.fireengineer.shuttlerun.phone.ui.theme.CardShape
import com.fireengineer.shuttlerun.phone.ui.theme.SurfaceDark
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.ShuttleRunStages
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * "시작" 탭 — P3A 메인 플레이어 + P3B 바텀시트 구조.
 *
 * P3A (메인): Now Playing / 프로그레스바 / A-B 마커 / 상태 pill / Live 인디 / 플레이백 컨트롤
 * P3B (시트): 반복·속도·레벨·시작 옵션 (상태 pill 탭 시 오픈)
 *
 * 목업: docs/mockup-phone-loop.html (P3A + P3B)
 */

private const val AUDIO_TOTAL_MS = 891_000          // 14:51 실제 음원 길이
private val ErrorRed = Color(0xFFE74C3C)

/** 13단계 레벨 시작 위치(ms) — ShuttleRunStages 실측 데이터 */
private val LEVEL_MARKERS: List<Pair<Int, Int>> = (1..13).map { lv ->
    lv to (ShuttleRunStages.getStageStartTimeAbs(lv) * 1000).toInt()
}

/** ms 위치 → 해당 레벨 (없으면 null) */
private fun levelAt(ms: Int): Int? =
    LEVEL_MARKERS.lastOrNull { (_, t) -> ms >= t }?.first

/** "M:SS" 또는 "MM:SS" → ms 변환. 파싱 실패 시 null. */
private fun parseTimeInput(s: String): Int? {
    val clean = s.trim()
    return if (':' in clean) {
        val parts = clean.split(':')
        if (parts.size == 2) {
            val m = parts[0].toIntOrNull() ?: return null
            val sec = parts[1].toIntOrNull() ?: return null
            if (sec >= 60) return null
            (m * 60 + sec) * 1000
        } else null
    } else {
        clean.toIntOrNull()?.let { it * 1000 }   // 초 단위 raw 입력
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 세션 타입
    var selectedType by remember { mutableStateOf("REAL") }

    // 공통 상태
    var quickStart by remember { mutableStateOf(true) }
    // WHY(v2.2.3): ms 단위 저장 — 드래그 시 초 단위 양자화(뚝뚝 끊김) 제거
    var aMs by remember { mutableStateOf(201_000) }     // 3:21
    var bMs by remember { mutableStateOf(522_000) }     // 8:42
    var repeatCount by remember { mutableStateOf(3) }
    var playbackSpeed by remember { mutableStateOf(1.0f) }
    var selectedLevel by remember { mutableStateOf<Int?>(5) }
    var trainingMode by remember { mutableStateOf("YOYO_IR1") }

    // UI 상태
    var sheetOpen by remember { mutableStateOf(false) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    // 커스텀 음원 (v2.2.2)
    var customAudioName by remember { mutableStateOf<String?>(null) }
    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) { /* provider 미지원 */ }
            PhoneAudioController.customAudioUri = it
            customAudioName = it.lastPathSegment?.substringAfterLast('/')
                ?.substringAfterLast(':') ?: "사용자 음원"
        }
    }

    // WHY(v2.2.6): StateFlow.collectAsState() — LiveData.observeAsState()보다
    // Compose 스냅샷 시스템과 통합이 좋아 불필요한 recomposition 방지.
    val isPlaying by AudioStateHolder.isPlaying.collectAsState()
    val positionMs by AudioStateHolder.positionMs.collectAsState()

    // feedbackMsg 3초 후 자동 클리어
    LaunchedEffect(feedbackMsg) {
        if (feedbackMsg != null) {
            kotlinx.coroutines.delay(3_000)
            feedbackMsg = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
    ) {
        // 상단 세그먼트 탭
        SegmentHeader(selectedType) { selectedType = it }

        // P3A 메인 컨텐츠 (스크롤)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NowPlayingCard(selectedType, customAudioName)

            if (selectedType == "REAL" || selectedType == "INTERVAL") {
                ProgressSection(
                    positionMs = positionMs,
                    totalMs = AUDIO_TOTAL_MS,
                    aMs = if (selectedType == "INTERVAL") aMs else null,
                    bMs = if (selectedType == "INTERVAL") bMs else null,
                    levelMarkers = if (selectedType == "INTERVAL") LEVEL_MARKERS else emptyList(),
                    onSeek = { ms -> PhoneAudioController.seekTo(ms) },
                    onAChange = { ms -> aMs = ms.coerceIn(0, bMs - 500) },
                    onBChange = { ms -> bMs = ms.coerceIn(aMs + 500, AUDIO_TOTAL_MS) }
                )
            }

            if (selectedType == "INTERVAL") {
                ABMarkerRow(
                    aMs = aMs, onAChange = { aMs = it.coerceIn(0, bMs - 500) },
                    bMs = bMs, onBChange = { bMs = it.coerceIn(aMs + 500, AUDIO_TOTAL_MS) },
                    level = selectedLevel
                )
            }

            StatusPillRow(
                type = selectedType,
                repeatCount = repeatCount,
                playbackSpeed = playbackSpeed,
                selectedLevel = selectedLevel,
                quickStart = quickStart,
                onClick = { sheetOpen = true }
            )

            if (isPlaying) {
                LiveRecordingBar(hr = 0)
            }

            feedbackMsg?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    shape = CardShape
                ) {
                    Text(
                        msg,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = AccentOrange
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
        }

        // 플레이백 컨트롤 (하단 고정)
        PlaybackControls(
            isPlaying = isPlaying,
            onPlayPause = {
                if (isPlaying) {
                    PhoneAudioController.pausePlayback(context)
                } else if (!PhoneAudioController.isInitialized) {
                    // WHY(v2.2.5): mediaPlayer null이면 resumePlayback no-op → 버튼 무반응.
                    // 초기화 안 됐으면 startSolo로 fresh 재생 시작.
                    startSolo(context, selectedType, quickStart, aMs, bMs, repeatCount) { feedbackMsg = it }
                } else {
                    PhoneAudioController.resumePlayback(context)
                }
            },
            onStop = { PhoneAudioController.stopPlayback(context) },
            onPrev = { /* 레벨 이전 — 향후 */ },
            onNext = { /* 레벨 다음 — 향후 */ },
            onRewind = { /* -10s — 향후 */ },
            onForward = { /* +10s — 향후 */ }
        )
    }

    // P3B 바텀시트
    if (sheetOpen) {
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            containerColor = SurfaceDark
        ) {
            StartOptionsSheet(
                selectedType = selectedType,
                quickStart = quickStart, onQuickStartChange = { quickStart = it },
                aMs = aMs, onAChange = { aMs = it },
                bMs = bMs, onBChange = { bMs = it },
                repeatCount = repeatCount, onRepeatChange = { repeatCount = it },
                playbackSpeed = playbackSpeed, onSpeedChange = { playbackSpeed = it },
                selectedLevel = selectedLevel,
                onLevelSelect = { lv, a, b ->
                    selectedLevel = lv
                    if (lv != null) {
                        aMs = a
                        bMs = b
                    }
                },
                trainingMode = trainingMode, onTrainingModeChange = { trainingMode = it },
                customAudioName = customAudioName,
                onPickAudio = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                onResetAudio = {
                    PhoneAudioController.customAudioUri = null
                    customAudioName = null
                },
                onStartWithWatch = {
                    sheetOpen = false
                    startWithWatch(
                        context, scope, selectedType,
                        quickStart, aMs, bMs, repeatCount, trainingMode
                    ) { feedbackMsg = it }
                },
                onStartSolo = {
                    sheetOpen = false
                    startSolo(
                        context, selectedType,
                        quickStart, aMs, bMs, repeatCount
                    ) { feedbackMsg = it }
                }
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────
// P3A 컴포저블
// ────────────────────────────────────────────────────────────────────

@Composable
private fun SegmentHeader(selected: String, onChange: (String) -> Unit) {
    val types = listOf("REAL", "INTERVAL", "TRAINING", "FREE")
    val labels = listOf("실전", "구간", "훈련", "자유")
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        labels.forEachIndexed { idx, label ->
            SegmentedButton(
                selected = selected == types[idx],
                onClick = { onChange(types[idx]) },
                shape = SegmentedButtonDefaults.itemShape(idx, labels.size),
                label = { Text(label, fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun NowPlayingCard(type: String, customAudioName: String? = null) {
    val subtitle = when (type) {
        "REAL" -> "Level 1~13 · 총 14:51"
        "INTERVAL" -> "A-B 구간반복 · 사용자 지정"
        "TRAINING" -> "훈련 프로토콜 · 워치 주도"
        "FREE" -> "센서 기록 · 오디오 없음"
        else -> ""
    }
    val title = customAudioName ?: "소방공무원 체력검정\n셔틀런 공식음원"
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "NOW PLAYING",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange,
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 20.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProgressSection(
    positionMs: Int,
    totalMs: Int,
    aMs: Int?,
    bMs: Int?,
    levelMarkers: List<Pair<Int, Int>> = emptyList(),
    onSeek: (Int) -> Unit = {},
    onAChange: (Int) -> Unit = {},
    onBChange: (Int) -> Unit = {}
) {
    var widthPx by remember { mutableStateOf(0f) }

    // WHY(v2.2.3): rememberUpdatedState — pointerInput 키에 aMs/bMs 넣으면
    // 드래그 중 값 바뀔 때마다 블록 재시작 → 제스처 cancel → 뚝뚝 끊김.
    // 키는 Unit/totalMs 고정, 값은 latestXxx로 항상 최신값 읽는 패턴.
    val latestAMs by rememberUpdatedState(aMs)
    val latestBMs by rememberUpdatedState(bMs)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnA by rememberUpdatedState(onAChange)
    val latestOnB by rememberUpdatedState(onBChange)

    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CardDark)
                .onSizeChanged { widthPx = it.width.toFloat() }
                // WHY(v2.2.6): pointerInput(Unit) — totalMs는 컴파일타임 상수이므로
                // key로 사용해도 블록이 재시작되지 않지만, Unit이 의도를 더 명확히 표현.
                .pointerInput(Unit) {
                    var draggingHandle: String? = null
                    // WHY(v2.2.5): INTERVAL 모드에서 빈 공간 드래그 시 A/B 범위를
                    // 앵커→현재 위치로 동적 업데이트. 사용자가 "드래그 = 구간 선택"으로 인식하기 때문.
                    var rangeAnchorMs = 0
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (widthPx <= 0f) return@detectDragGestures
                            val total = totalMs.toFloat()
                            val a = latestAMs
                            val b = latestBMs
                            val x = offset.x
                            val aX = a?.let { it / total * widthPx } ?: -9999f
                            val bX = b?.let { it / total * widthPx } ?: -9999f
                            val hit = 60f  // 터치 영역 넓힘 (40→60)
                            val startMs = (x / widthPx * totalMs).toInt().coerceIn(0, totalMs)
                            draggingHandle = when {
                                a != null && kotlin.math.abs(x - aX) < hit -> "A"
                                b != null && kotlin.math.abs(x - bX) < hit -> "B"
                                a != null && b != null -> {
                                    // 빈 공간 드래그 → RANGE 모드 (구간 설정)
                                    rangeAnchorMs = startMs
                                    "RANGE"
                                }
                                else -> "SEEK"
                            }
                        },
                        onDragEnd = { draggingHandle = null },
                        onDragCancel = { draggingHandle = null }
                    ) { change, _ ->
                        change.consume()  // 부모 스크롤 가로채기 차단
                        if (widthPx <= 0f) return@detectDragGestures
                        val x = change.position.x.coerceIn(0f, widthPx)
                        val ms = (x / widthPx * totalMs).toInt().coerceIn(0, totalMs)
                        when (draggingHandle) {
                            "A" -> {
                                val maxA = ((latestBMs ?: totalMs) - 500).coerceAtLeast(0)
                                latestOnA(ms.coerceAtMost(maxA))
                            }
                            "B" -> {
                                val minB = ((latestAMs ?: 0) + 500).coerceAtMost(totalMs)
                                latestOnB(ms.coerceAtLeast(minB))
                            }
                            "RANGE" -> {
                                val newA = minOf(rangeAnchorMs, ms).coerceIn(0, totalMs - 500)
                                val newB = maxOf(rangeAnchorMs, ms).coerceIn(newA + 500, totalMs)
                                latestOnA(newA)
                                latestOnB(newB)
                            }
                            "SEEK" -> latestOnSeek(ms)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (widthPx <= 0f) return@detectTapGestures
                        val x = offset.x.coerceIn(0f, widthPx)
                        val ms = (x / widthPx * totalMs).toInt().coerceIn(0, totalMs)
                        latestOnSeek(ms)
                    }
                }
        ) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                // WHY(v2.2.4): 레벨 라벨 공간 위해 barTop 높임 (h*0.3→0.45)
                val barTop = h * 0.45f
                val barH = h * 0.38f

                // 배경 트랙
                drawRect(
                    color = androidx.compose.ui.graphics.Color(0xFF2A2A2A),
                    topLeft = Offset(0f, barTop),
                    size = Size(w, barH)
                )

                // ── 레벨 눈금선 (Canvas) ─────────────────────────────────
                levelMarkers.forEach { (_, startMs) ->
                    val x = w * startMs / totalMs.toFloat()
                    drawLine(
                        color = AccentOrange.copy(alpha = 0.4f),
                        start = Offset(x, barTop),
                        end = Offset(x, barTop + barH),
                        strokeWidth = 1.5f
                    )
                }
                // ─────────────────────────────────────────────────────

                // A-B 하이라이트
                if (aMs != null && bMs != null && bMs > aMs) {
                    val aX = w * aMs / totalMs.toFloat()
                    val bX = w * bMs / totalMs.toFloat()
                    drawRect(
                        color = AccentOrange.copy(alpha = 0.35f),
                        topLeft = Offset(aX, barTop),
                        size = Size(bX - aX, barH)
                    )
                    // A 핸들
                    drawLine(AccentOrange, Offset(aX, 0f), Offset(aX, h), strokeWidth = 3f)
                    drawCircle(AccentOrange, radius = 14f, center = Offset(aX, h / 2f))
                    // B 핸들
                    drawLine(AccentOrange, Offset(bX, 0f), Offset(bX, h), strokeWidth = 3f)
                    drawCircle(AccentOrange, radius = 14f, center = Offset(bX, h / 2f))
                }

                // playhead (흰색)
                val playX = w * positionMs.coerceAtLeast(0) / totalMs.toFloat()
                drawLine(
                    color = androidx.compose.ui.graphics.Color.White,
                    start = Offset(playX, barTop),
                    end = Offset(playX, barTop + barH),
                    strokeWidth = 3f
                )
                drawCircle(
                    color = androidx.compose.ui.graphics.Color.White,
                    radius = 6f,
                    center = Offset(playX, h / 2f)
                )
            }
            // ── 레벨 번호 라벨 (Canvas 위 오버레이) ─────────────────────
            if (widthPx > 0f) {
                levelMarkers.forEach { (level, startMs) ->
                    val x = widthPx * startMs / totalMs.toFloat()
                    Text(
                        text = "$level",
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset((x - 8).toInt(), 6) },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentOrange.copy(alpha = 0.85f)
                    )
                }
            }
            // ───────────────────────────────────────────────────────────
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                msToMinSec(positionMs),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange
            )
            Text(
                msToMinSec(totalMs),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ABMarkerRow(
    aMs: Int, onAChange: (Int) -> Unit,
    bMs: Int, onBChange: (Int) -> Unit,
    level: Int?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ABCard(
            modifier = Modifier.weight(1f),
            title = "A · 시작",
            timeMs = aMs,
            hint = levelAt(aMs)?.let { "Level $it" } ?: "Level -",
            onTimeChange = { ms -> onAChange(ms.coerceIn(0, bMs - 500)) }
        )
        ABCard(
            modifier = Modifier.weight(1f),
            title = "B · 끝",
            timeMs = bMs,
            hint = levelAt(bMs)?.let { "Level $it" } ?: "Level -",
            onTimeChange = { ms -> onBChange(ms.coerceIn(aMs + 500, AUDIO_TOTAL_MS)) }
        )
    }
}

@Composable
private fun ABCard(
    modifier: Modifier,
    title: String,
    timeMs: Int,
    hint: String,
    onTimeChange: (Int) -> Unit = {}
) {
    var showDialog by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }

    if (showDialog) {
        Dialog(onDismissRequest = { showDialog = false; inputText = "" }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(title, fontWeight = FontWeight.Bold, color = AccentOrange)
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("시간 (분:초)", fontSize = 11.sp) },
                        placeholder = { Text(msToMinSec(timeMs)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "예: 3:29  또는  209(초)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = { showDialog = false; inputText = "" }) { Text("취소") }
                        Button(
                            onClick = {
                                parseTimeInput(inputText)?.let { onTimeChange(it) }
                                showDialog = false
                                inputText = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                        ) { Text("확인", color = Color.Black) }
                    }
                }
            }
        }
    }

    Card(
        modifier = modifier.clickable {
            inputText = msToMinSec(timeMs)
            showDialog = true
        },
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape,
        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                title,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    msToMinSec(timeMs),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange
                )
                Text(
                    " ✎",
                    fontSize = 11.sp,
                    color = AccentOrange.copy(alpha = 0.6f)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                hint,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusPillRow(
    type: String,
    repeatCount: Int,
    playbackSpeed: Float,
    selectedLevel: Int?,
    quickStart: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (type) {
            "REAL" -> {
                Pill("모드", if (quickStart) "빠른시작" else "전체")
                Pill("속도", "${playbackSpeed}×")
            }
            "INTERVAL" -> {
                Pill("반복", if (repeatCount == 0) "∞" else "${repeatCount}회")
                Pill("속도", "${playbackSpeed}×")
                Pill("시작", "LV${selectedLevel ?: "-"}")
            }
            "TRAINING" -> Pill("모드", "워치 진입")
            "FREE" -> Pill("센서", "기록만")
        }
    }
}

@Composable
private fun Pill(k: String, v: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = CardDark,
        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                k,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(6.dp))
            Text(
                v,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = AccentOrange
            )
            Text(
                " ▾",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LiveRecordingBar(hr: Int) {
    Surface(
        shape = CardShape,
        color = ErrorRed.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(ErrorRed)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "워치 기록 중",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (hr > 0) {
                Text(
                    " · ",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "HR $hr",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentOrange
                )
            }
        }
    }
}

@Composable
private fun PlaybackControls(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRewind: () -> Unit,
    onForward: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBtn(onPrev, Icons.Default.SkipPrevious, 52.dp)
        IconBtn(onRewind, Icons.Default.Replay10, 48.dp)
        FilledIconButton(
            onClick = onPlayPause,
            modifier = Modifier.size(76.dp),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = AccentOrange)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "일시정지" else "재생",
                modifier = Modifier.size(36.dp),
                tint = Color.Black
            )
        }
        IconBtn(onForward, Icons.Default.Forward10, 48.dp)
        IconBtn(onNext, Icons.Default.SkipNext, 52.dp)
    }
}

@Composable
private fun IconBtn(onClick: () -> Unit, icon: ImageVector, size: Dp) {
    Surface(
        shape = CircleShape,
        color = CardDark,
        modifier = Modifier.size(size)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(size * 0.45f)
            )
        }
    }
}

// ────────────────────────────────────────────────────────────────────
// P3B 바텀시트
// ────────────────────────────────────────────────────────────────────

@Composable
private fun StartOptionsSheet(
    selectedType: String,
    quickStart: Boolean, onQuickStartChange: (Boolean) -> Unit,
    aMs: Int, onAChange: (Int) -> Unit,
    bMs: Int, onBChange: (Int) -> Unit,
    repeatCount: Int, onRepeatChange: (Int) -> Unit,
    playbackSpeed: Float, onSpeedChange: (Float) -> Unit,
    selectedLevel: Int?, onLevelSelect: (lv: Int?, aMs: Int, bMs: Int) -> Unit,
    trainingMode: String, onTrainingModeChange: (String) -> Unit,
    customAudioName: String? = null,
    onPickAudio: () -> Unit = {},
    onResetAudio: () -> Unit = {},
    onStartWithWatch: () -> Unit,
    onStartSolo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "시작 옵션",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = AccentOrange
        )

        // 음원 선택 (모든 타입 공통, TRAINING/FREE 제외)
        if (selectedType == "REAL" || selectedType == "INTERVAL") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CardDark,
                border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPickAudio() }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("♪", fontSize = 20.sp, color = AccentOrange)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("음원 선택", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            customAudioName ?: "기본 공식음원 사용 중",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (customAudioName != null) {
                        TextButton(onClick = onResetAudio) {
                            Text("기본", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        when (selectedType) {
            "REAL" -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = quickStart, onCheckedChange = onQuickStartChange)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("빠른시작 (51초 스킵)")
                        Text(
                            "프리앰블 안내멘트 건너뛰기",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                SpeedStepper(playbackSpeed, onSpeedChange)
            }
            "INTERVAL" -> {
                Stepper("A 지점 (분:초)", aMs, 0, 890_000) { onAChange(it) }
                Stepper("B 지점 (분:초)", bMs, aMs + 10_000, 891_000) { onBChange(it) }
                StepperWithInfinite("반복 횟수", repeatCount, 1, 99, onRepeatChange)
                SpeedStepper(playbackSpeed, onSpeedChange)
                LevelChipRow(selectedLevel, onLevelSelect)
            }
            "TRAINING" -> {
                Text(
                    "훈련 모드",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                val modes = listOf(
                    "YOYO_IR1" to "Yo-Yo IR1 — 10초 휴식 인터벌",
                    "EXTENDED_40M" to "40m 턴 — 20m 비프, 40m 턴",
                    "SHUTTLE_LADDER" to "래더 — 5/10/15/20m 점진",
                    "REPEAT_ROUNDS" to "반복 라운드 — 풀테스트 × 3"
                )
                modes.forEach { (key, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = trainingMode == key,
                            onClick = { onTrainingModeChange(key) }
                        )
                        Text(label, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Text(
                    "※ v2.2.0에선 워치에서 훈련 메뉴 진입하여 시작하세요.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            "FREE" -> {
                Text(
                    "자유 달리기",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "오디오 없이 센서만 기록합니다.\nHR · cadence · 예상 거리를 워치에서 실시간 수집.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // 시작 버튼
        Button(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            onClick = onStartWithWatch,
            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
        ) {
            Text(
                "▶ 워치와 함께 시작",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Black
            )
        }
        OutlinedButton(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            onClick = onStartSolo
        ) {
            Text("♪ 폰 단독 재생", fontSize = 14.sp)
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SpeedStepper(value: Float, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("재생 속도", modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - 0.1f).coerceAtLeast(0.5f)) }) {
            Icon(Icons.Default.Remove, "-")
        }
        Text(
            "%.1f×".format(value),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 60.dp),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = { onChange((value + 0.1f).coerceAtMost(2.0f)) }) {
            Icon(Icons.Default.Add, "+")
        }
    }
}

@Composable
private fun LevelChipRow(
    selectedLevel: Int?,
    onLevelSelect: (lv: Int?, aMs: Int, bMs: Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("시작 레벨", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(
            "선택 시 A·B 자동 세팅",
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedLevel == null,
                onClick = { onLevelSelect(null, 0, 0) },
                label = { Text("수동", fontSize = 11.sp) }
            )
            (1..13).forEach { lv ->
                FilterChip(
                    selected = selectedLevel == lv,
                    onClick = {
                        val a = (ShuttleRunStages.getStageStartTimeAbs(lv) * 1000).toInt()
                        val b = if (lv < 13)
                            (ShuttleRunStages.getStageStartTimeAbs(lv + 1) * 1000).toInt()
                        else AUDIO_TOTAL_MS
                        onLevelSelect(lv, a, b)
                    },
                    label = { Text("LV$lv", fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit) {
    // WHY(v2.2.3): A/B 지점용 — value는 ms, step 1000ms. 드래그와 정합.
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - 1000).coerceAtLeast(min)) }) {
            Icon(Icons.Default.Remove, "-")
        }
        Text(
            msToMinSec(value),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 60.dp),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = { onChange((value + 1000).coerceAtMost(max)) }) {
            Icon(Icons.Default.Add, "+")
        }
    }
}

@Composable
private fun StepperWithInfinite(
    label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }) {
            Icon(Icons.Default.Remove, "-")
        }
        Text(
            if (value == 0) "∞" else "$value",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.widthIn(min = 48.dp),
            textAlign = TextAlign.Center
        )
        IconButton(onClick = { onChange((value + 1).coerceAtMost(max)) }) {
            Icon(Icons.Default.Add, "+")
        }
        TextButton(onClick = { onChange(0) }) { Text("∞") }
    }
}

// ────────────────────────────────────────────────────────────────────
// 유틸 + 시작 로직 (기존 함수 유지)
// ────────────────────────────────────────────────────────────────────

private fun msToMinSec(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private fun startWithWatch(
    context: Context,
    scope: CoroutineScope,
    type: String,
    quickStart: Boolean,
    aMs: Int, bMs: Int, repeatCount: Int,
    trainingMode: String,
    onFeedback: (String) -> Unit
) {
    scope.launch {
        try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            val node = nodes.firstOrNull()
            if (node == null) {
                onFeedback("연결된 워치 없음 — 폰 단독 재생으로 전환합니다.")
                startSolo(context, type, quickStart, aMs, bMs, repeatCount, onFeedback)
                return@launch
            }
            val client = Wearable.getMessageClient(context)
            when (type) {
                "REAL" -> {
                    val path = if (quickStart)
                        MessagePaths.CMD_START_QUICK else MessagePaths.CMD_START
                    client.sendMessage(node.id, path, ByteArray(0)).await()
                    PhoneAudioController.startPlayback(
                        context,
                        seekMs = if (quickStart) MessagePaths.QUICK_START_POSITION_MS else 0
                    )
                    onFeedback("실전 세션 시작 — 워치 + 폰 동시 재생")
                }
                "INTERVAL" -> {
                    val payload = JSONObject().apply {
                        put("a_ms", aMs)
                        put("b_ms", bMs)
                        put("repeat", repeatCount)
                    }.toString().toByteArray()
                    client.sendMessage(node.id, MessagePaths.CMD_LOOP_START, payload).await()
                    PhoneAudioController.startInterval(
                        context, aMs, bMs, repeatCount
                    )
                    onFeedback(
                        "구간반복 시작 — A=${msToMinSec(aMs)}, B=${msToMinSec(bMs)}, " +
                            "반복=${if (repeatCount == 0) "∞" else repeatCount.toString()}"
                    )
                }
                "FREE" -> {
                    client.sendMessage(node.id, MessagePaths.CMD_FREE_START, ByteArray(0)).await()
                    onFeedback("자유 달리기 시작 — 워치에서 센서 수집 중")
                }
                "TRAINING" -> {
                    onFeedback("훈련 모드는 워치의 훈련 메뉴에서 진입해주세요 (v2.2.0).")
                }
            }
        } catch (e: Exception) {
            Log.e("StartScreen", "startWithWatch failed", e)
            onFeedback("시작 실패: ${e.message}")
        }
    }
}

private fun startSolo(
    context: Context,
    type: String,
    quickStart: Boolean,
    aMs: Int, bMs: Int, repeatCount: Int,
    onFeedback: (String) -> Unit = {}
) {
    when (type) {
        "REAL" -> {
            PhoneAudioController.startPlayback(
                context,
                seekMs = if (quickStart) MessagePaths.QUICK_START_POSITION_MS else 0
            )
            onFeedback("폰 단독 재생 시작 (실전)")
        }
        "INTERVAL" -> {
            PhoneAudioController.startInterval(
                context, aMs, bMs, repeatCount
            )
            onFeedback("폰 단독 구간반복 시작 — A=${msToMinSec(aMs)}, B=${msToMinSec(bMs)}")
        }
        "FREE" -> onFeedback("자유 달리기는 워치 없이 단독 실행 불가 (센서 필요).")
        "TRAINING" -> onFeedback("훈련 모드는 워치에서 진입해주세요.")
    }
}
