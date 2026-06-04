package com.fireengineer.shuttlerun.phone.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.fireengineer.shuttlerun.phone.BuildConfig
import com.fireengineer.shuttlerun.phone.data.ConditionData
import com.fireengineer.shuttlerun.phone.data.HealthConnectManager
import com.fireengineer.shuttlerun.phone.ui.theme.*
import com.fireengineer.shuttlerun.shared.MessagePaths
import com.fireengineer.shuttlerun.shared.SettingsBundle
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

/**
 * 설정 화면 — v2.2.9 재설계.
 *
 * 디자인 원칙 (리서치 기반):
 *  - M3 카드 그룹핑 + Progressive Disclosure
 *  - 편집은 ModalBottomSheet (단일 필드는 자동 저장, 복합은 Save 버튼)
 *  - 파생값(BMI, 최대심박)은 AssistChip 읽기전용
 *  - 오렌지 강조는 10%만 (활성 칩/CTA)
 *  - 부상 이력은 FilterChip 멀티셀렉트
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val prefs = remember {
        context.getSharedPreferences(
            com.fireengineer.shuttlerun.phone.PhoneSessionStorage.PREFS_SETTINGS,
            android.content.Context.MODE_PRIVATE
        )
    }

    // ── 신체 정보 ──
    var gender by remember { mutableStateOf(prefs.getString("gender", "MALE") ?: "MALE") }
    var age by remember { mutableIntStateOf(prefs.getInt("age", 30)) }
    var heightCm by remember { mutableIntStateOf(prefs.getInt("height_cm", 175)) }
    var bodyWeight by remember { mutableIntStateOf(prefs.getInt("body_weight_kg", 70)) }
    var restingHr by remember { mutableIntStateOf(prefs.getInt("resting_hr", 60)) }
    var maxHr by remember { mutableIntStateOf(prefs.getInt("max_hr", 0)) }

    // ── 테스트 설정 ──
    var shuttleDistance by remember { mutableIntStateOf(prefs.getInt("shuttle_distance_m", 20)) }
    var targetScore by remember { mutableIntStateOf(prefs.getInt("target_score", 10)) }
    var targetBeepLevel by remember { mutableIntStateOf(prefs.getInt("target_beep_level", 0)) }
    var targetExamDateMs by remember { mutableLongStateOf(prefs.getLong("target_exam_date_ms", 0L)) }

    // ── 건강 ──
    var injuryFlags by remember { mutableStateOf(prefs.getString("injury_flags", "") ?: "") }

    var syncStatus by remember { mutableStateOf("") }

    fun saveAll() {
        prefs.edit()
            .putString("gender", gender)
            .putInt("age", age)
            .putInt("height_cm", heightCm)
            .putInt("body_weight_kg", bodyWeight)
            .putInt("resting_hr", restingHr)
            .putInt("max_hr", maxHr)
            .putInt("shuttle_distance_m", shuttleDistance)
            .putInt("target_score", targetScore)
            .putInt("target_beep_level", targetBeepLevel)
            .putLong("target_exam_date_ms", targetExamDateMs)
            .putString("injury_flags", injuryFlags)
            .putLong("updated_at_ms", System.currentTimeMillis())
            .apply()
    }

    // ── 편집 모달 상태 (1개만 동시 열림) ──
    var editing by remember { mutableStateOf<EditTarget?>(null) }

    // ── Health Connect ──
    var conditionData by remember { mutableStateOf<ConditionData?>(null) }
    var healthConnectAvailable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val hcm = HealthConnectManager(context)
        healthConnectAvailable = hcm.isAvailable()
        if (healthConnectAvailable) {
            hcm.initialize()
            conditionData = hcm.getConditionScore()
        }
    }

    val effectiveMaxHr = if (maxHr > 0) maxHr else (220 - age)
    val bmi = if (heightCm > 0) bodyWeight / ((heightCm / 100.0) * (heightCm / 100.0)) else 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("설정", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "프로필이 정확할수록 VO₂max·부하 계산이 정확해집니다",
            style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary)
        )
        Spacer(modifier = Modifier.height(20.dp))

        // ═══ 신체 정보 ═══
        SectionCard(title = "신체 정보", icon = Icons.Default.Person) {
            // 성별 (Segmented)
            FieldRow(label = "성별") {
                SegmentedChoice(
                    options = listOf("MALE" to "남성", "FEMALE" to "여성"),
                    selected = gender,
                    onSelect = { gender = it; saveAll() }
                )
            }
            DividerLine()
            EditableField(label = "나이", value = "${age}세") { editing = EditTarget.AGE }
            DividerLine()
            EditableField(label = "신장", value = "${heightCm}cm") { editing = EditTarget.HEIGHT }
            DividerLine()
            EditableField(label = "체중", value = "${bodyWeight}kg") { editing = EditTarget.WEIGHT }
            DividerLine()
            EditableField(label = "안정시 심박", value = "${restingHr}bpm") { editing = EditTarget.RESTING_HR }
            DividerLine()
            EditableField(
                label = "최대 심박",
                value = if (maxHr > 0) "${maxHr}bpm" else "자동 (${effectiveMaxHr})"
            ) { editing = EditTarget.MAX_HR }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 자동 계산 (읽기 전용 칩) ═══
        DerivedMetricsCard(
            bmi = bmi,
            effectiveMaxHr = effectiveMaxHr,
            zone2Lo = ((effectiveMaxHr - restingHr) * 0.60 + restingHr).toInt(),
            zone2Hi = ((effectiveMaxHr - restingHr) * 0.70 + restingHr).toInt()
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 훈련 목표 ═══
        SectionCard(title = "훈련 목표", icon = Icons.Default.Flag) {
            EditableField(
                label = "목표 시험일",
                value = if (targetExamDateMs > 0L) formatDate(targetExamDateMs) + " (D-${daysUntil(targetExamDateMs)})" else "미설정"
            ) { editing = EditTarget.EXAM_DATE }
            DividerLine()
            EditableField(
                label = "목표 점수",
                value = "${targetScore}점"
            ) { editing = EditTarget.TARGET_SCORE }
            DividerLine()
            EditableField(
                label = "목표 레벨",
                value = if (targetBeepLevel > 0) "${targetBeepLevel}단계" else "미설정"
            ) { editing = EditTarget.TARGET_LEVEL }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 건강 상태 ═══
        SectionCard(title = "건강 상태", icon = Icons.Default.MonitorHeart) {
            Text(
                "현재 통증 또는 최근 부상 부위를 선택하면 충격 보정과 훈련량을 조절합니다",
                style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            InjuryChipGrid(
                selectedCsv = injuryFlags,
                onChange = { injuryFlags = it; saveAll() }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 테스트 설정 ═══
        SectionCard(title = "테스트 설정", icon = Icons.Default.Tune) {
            EditableField(
                label = "셔틀 거리",
                value = "${shuttleDistance}m",
                subtitle = distanceHint(shuttleDistance)
            ) { editing = EditTarget.SHUTTLE_DISTANCE }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 워치 동기화 ═══
        SectionCard(title = "동기화", icon = Icons.Default.Sync) {
            Button(
                onClick = {
                    syncStatus = "전송중..."
                    scope.launch {
                        try {
                            val bundle = SettingsBundle(
                                gender = gender, age = age,
                                bodyWeightKg = bodyWeight, heightCm = heightCm,
                                restingHr = restingHr, maxHr = maxHr,
                                shuttleDistanceM = shuttleDistance,
                                targetScore = targetScore,
                                targetBeepLevel = targetBeepLevel,
                                targetExamDateMs = targetExamDateMs,
                                injuryFlags = injuryFlags
                            )
                            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
                            if (nodes.isEmpty()) {
                                syncStatus = "워치 연결 없음"; return@launch
                            }
                            val data = bundle.toJson().toByteArray(Charsets.UTF_8)
                            nodes.forEach { node ->
                                Wearable.getMessageClient(context)
                                    .sendMessage(node.id, MessagePaths.SETTINGS_SYNC, data).await()
                            }
                            syncStatus = "✓ ${nodes.size}개 기기 동기화 완료"
                        } catch (e: Exception) {
                            syncStatus = "실패: ${e.message}"
                            Log.e("Settings", "Sync failed: ${e.message}")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                shape = CardShape
            ) {
                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("워치로 설정 동기화", style = MaterialTheme.typography.titleMedium)
            }
            if (syncStatus.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    syncStatus,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (syncStatus.startsWith("✓")) SuccessGreen else TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 워치 원격 시작 (배터리 최적화) ═══
        // WHY(audit 2026-06-03): 삼성 Freecess 등 OEM 절전이 백그라운드 메시지 수신을 막아
        // 워치 '빠른시작' → 폰 재생이 안 되는 근본 원인. 사용자가 직접 예외 등록하도록 안내.
        val powerManager = remember { context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager }
        var batteryExempt by remember { mutableStateOf(powerManager.isIgnoringBatteryOptimizations(context.packageName)) }
        SectionCard(title = "워치 원격 시작", icon = Icons.Default.Watch) {
            Text(
                "워치에서 '빠른시작'을 눌러도 폰 음원이 안 나오면, 폰 절전 기능이 백그라운드 수신을 막는 경우입니다. 이 앱을 배터리 최적화에서 제외하면 폰 화면이 꺼져 있어도 워치로 시작할 수 있습니다.",
                style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            if (batteryExempt) {
                Text(
                    "✓ 배터리 최적화 제외됨",
                    style = MaterialTheme.typography.bodyMedium.copy(color = SuccessGreen)
                )
            } else {
                Button(
                    onClick = {
                        try {
                            context.startActivity(
                                android.content.Intent(
                                    android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    android.net.Uri.parse("package:${context.packageName}")
                                )
                            )
                        } catch (e: Exception) {
                            try {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                )
                            } catch (_: Exception) {
                                Log.e("Settings", "battery opt settings unavailable: ${e.message}")
                            }
                        }
                        batteryExempt = powerManager.isIgnoringBatteryOptimizations(context.packageName)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = CardShape
                ) {
                    Icon(Icons.Default.BatteryAlert, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("배터리 최적화에서 제외", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 컨디션 (Health Connect) ═══
        SectionCard(title = "오늘의 컨디션", icon = Icons.Default.Insights) {
            ConditionContent(healthConnectAvailable, conditionData)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 훈련 모드 안내 ═══
        SectionCard(title = "훈련 모드 안내", icon = Icons.Default.School) {
            TrainingModeInfo("반복 라운드", "전력 질주 → 심박 회복 대기 → 반복. 무산소 지구력.")
            TrainingModeInfo("Yo-Yo IR1", "20m 왕복 2회 + 10초 휴식. 축구/농구 체력검정 표준.")
            TrainingModeInfo("40m 턴", "20m 멈춤 신호 + 40m 방향전환. 관절 충격 감소 훈련.")
            TrainingModeInfo("래더", "5→10→15→20m 점진 증가. 워밍업·스피드 훈련.")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ═══ 앱 정보 ═══
        SectionCard(title = "앱 정보", icon = Icons.Default.Info) {
            FieldRow(label = "버전") {
                Text(
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium.copy(color = TextSecondary)
                )
            }
            DividerLine()
            FieldRow(label = "데이터 저장 위치") {
                Text("Documents/ShuttleRun/", style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary))
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    // ── 편집 모달 디스패치 ──
    editing?.let { target ->
        EditSheet(target = target, onDismiss = { editing = null },
            age = age, heightCm = heightCm, bodyWeight = bodyWeight,
            restingHr = restingHr, maxHr = maxHr,
            shuttleDistance = shuttleDistance,
            targetScore = targetScore, targetBeepLevel = targetBeepLevel,
            targetExamDateMs = targetExamDateMs,
            onApply = { updated ->
                when (updated) {
                    is EditResult.Age -> { age = updated.v; saveAll() }
                    is EditResult.Height -> { heightCm = updated.v; saveAll() }
                    is EditResult.Weight -> { bodyWeight = updated.v; saveAll() }
                    is EditResult.RestingHr -> { restingHr = updated.v; saveAll() }
                    is EditResult.MaxHr -> { maxHr = updated.v; saveAll() }
                    is EditResult.ShuttleDistance -> { shuttleDistance = updated.v; saveAll() }
                    is EditResult.TargetScore -> { targetScore = updated.v; saveAll() }
                    is EditResult.TargetLevel -> { targetBeepLevel = updated.v; saveAll() }
                    is EditResult.ExamDate -> { targetExamDateMs = updated.v; saveAll() }
                }
            }
        )
    }
}

// ═════════════════════════════════════════════════════════
// 편집 타겟 정의
// ═════════════════════════════════════════════════════════

private enum class EditTarget { AGE, HEIGHT, WEIGHT, RESTING_HR, MAX_HR, SHUTTLE_DISTANCE, TARGET_SCORE, TARGET_LEVEL, EXAM_DATE }

private sealed interface EditResult {
    data class Age(val v: Int) : EditResult
    data class Height(val v: Int) : EditResult
    data class Weight(val v: Int) : EditResult
    data class RestingHr(val v: Int) : EditResult
    data class MaxHr(val v: Int) : EditResult
    data class ShuttleDistance(val v: Int) : EditResult
    data class TargetScore(val v: Int) : EditResult
    data class TargetLevel(val v: Int) : EditResult
    data class ExamDate(val v: Long) : EditResult
}

// ═════════════════════════════════════════════════════════
// BottomSheet 편집 모달 (통합 디스패처)
// ═════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(
    target: EditTarget,
    age: Int, heightCm: Int, bodyWeight: Int,
    restingHr: Int, maxHr: Int,
    shuttleDistance: Int, targetScore: Int, targetBeepLevel: Int,
    targetExamDateMs: Long,
    onApply: (EditResult) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardDark,
        dragHandle = { BottomSheetDefaults.DragHandle(color = TextTertiary) }
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            when (target) {
                EditTarget.AGE -> NumericSheet(
                    title = "나이", unit = "세", initial = age, min = 18, max = 70, step = 1,
                    hint = "체력검정 연령 보정: 31세 이하 +0.8점, 32~54세 1세당 +0.8점, 55세 이상 +20점",
                    onSave = { onApply(EditResult.Age(it)); onDismiss() }
                )
                EditTarget.HEIGHT -> NumericSheet(
                    title = "신장", unit = "cm", initial = heightCm, min = 140, max = 210, step = 1,
                    hint = "보폭 추정·BMI 계산에 사용됩니다",
                    onSave = { onApply(EditResult.Height(it)); onDismiss() }
                )
                EditTarget.WEIGHT -> NumericSheet(
                    title = "체중", unit = "kg", initial = bodyWeight, min = 40, max = 150, step = 1,
                    hint = "VO₂max·칼로리·충격 부하 계산에 사용됩니다",
                    onSave = { onApply(EditResult.Weight(it)); onDismiss() }
                )
                EditTarget.RESTING_HR -> NumericSheet(
                    title = "안정시 심박", unit = "bpm", initial = restingHr, min = 35, max = 90, step = 1,
                    hint = "아침 기상 직후 누워서 측정한 값이 가장 정확합니다 (40~70bpm 일반)",
                    onSave = { onApply(EditResult.RestingHr(it)); onDismiss() }
                )
                EditTarget.MAX_HR -> NumericSheet(
                    title = "최대 심박", unit = "bpm", initial = if (maxHr > 0) maxHr else (220 - age),
                    min = 0, max = 220, step = 1,
                    hint = "0으로 설정 시 220-나이 공식 자동 계산. 실측값이 있으면 수동 입력이 더 정확합니다",
                    allowZeroAsAuto = true,
                    onSave = { onApply(EditResult.MaxHr(it)); onDismiss() }
                )
                EditTarget.SHUTTLE_DISTANCE -> NumericSheet(
                    title = "셔틀 거리", unit = "m", initial = shuttleDistance, min = 10, max = 50, step = 1,
                    hint = "공식 소방 체력검정: 20m  |  학교 체력검사: 15m  |  미 군사: 25m",
                    onSave = { onApply(EditResult.ShuttleDistance(it)); onDismiss() }
                )
                EditTarget.TARGET_SCORE -> NumericSheet(
                    title = "목표 점수", unit = "점", initial = targetScore, min = 1, max = 20, step = 1,
                    hint = "체력검정 왕복오래달리기 최대 20점. 남성 13회부터 1점, 86회 이상 20점",
                    onSave = { onApply(EditResult.TargetScore(it)); onDismiss() }
                )
                EditTarget.TARGET_LEVEL -> NumericSheet(
                    title = "목표 레벨", unit = "단계", initial = targetBeepLevel, min = 0, max = 20, step = 1,
                    hint = "Léger 비프테스트 단계. 0=미설정. 소방 공채 합격선 대략 11~13단계",
                    allowZeroAsAuto = false,
                    zeroLabel = "미설정",
                    onSave = { onApply(EditResult.TargetLevel(it)); onDismiss() }
                )
                EditTarget.EXAM_DATE -> ExamDateSheet(
                    initialMs = targetExamDateMs,
                    onSave = { onApply(EditResult.ExamDate(it)); onDismiss() },
                    onClear = { onApply(EditResult.ExamDate(0L)); onDismiss() }
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

// ═════════════════════════════════════════════════════════
// 숫자 편집 시트 — 슬라이더 + 스텝퍼
// ═════════════════════════════════════════════════════════

@Composable
private fun NumericSheet(
    title: String, unit: String,
    initial: Int, min: Int, max: Int, step: Int,
    hint: String,
    allowZeroAsAuto: Boolean = false,
    zeroLabel: String = "자동",
    onSave: (Int) -> Unit
) {
    var value by remember { mutableIntStateOf(initial.coerceIn(min, max)) }
    Column {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(20.dp))

        // 큰 숫자 디스플레이 + 스텝퍼
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepperButton(icon = Icons.Default.Remove, enabled = value > min) {
                value = (value - step).coerceAtLeast(min)
            }
            Spacer(modifier = Modifier.width(24.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (allowZeroAsAuto && value == 0) zeroLabel else "$value",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (allowZeroAsAuto && value == 0) TextSecondary else AccentOrange
                    )
                )
                if (!(allowZeroAsAuto && value == 0)) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(unit, style = MaterialTheme.typography.titleMedium.copy(color = TextSecondary), modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            Spacer(modifier = Modifier.width(24.dp))
            StepperButton(icon = Icons.Default.Add, enabled = value < max) {
                value = (value + step).coerceAtMost(max)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // 슬라이더 (탐색용)
        Slider(
            value = value.toFloat(),
            onValueChange = { value = it.toInt() },
            valueRange = min.toFloat()..max.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = AccentOrange,
                activeTrackColor = AccentOrange,
                inactiveTrackColor = DividerColor
            )
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$min", style = MaterialTheme.typography.labelSmall)
            Text("$max", style = MaterialTheme.typography.labelSmall)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 힌트 박스
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardElevated, RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Default.Info, contentDescription = null,
                    tint = TextTertiary, modifier = Modifier.size(16.dp).padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(hint, style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary))
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = { onSave(value) },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
            shape = CardShape
        ) {
            Text("저장", style = MaterialTheme.typography.titleMedium)
        }
    }
}

// ═════════════════════════════════════════════════════════
// 목표 시험일 DatePicker
// ═════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamDateSheet(initialMs: Long, onSave: (Long) -> Unit, onClear: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = if (initialMs > 0) initialMs else System.currentTimeMillis()
    )
    Column {
        Text("목표 시험일", style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        DatePicker(
            state = state,
            title = null,
            headline = {
                Text(
                    state.selectedDateMillis?.let { formatDate(it) } ?: "날짜 선택",
                    style = MaterialTheme.typography.titleLarge.copy(color = AccentOrange),
                    modifier = Modifier.padding(start = 24.dp, bottom = 8.dp)
                )
            },
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                containerColor = CardDark,
                selectedDayContainerColor = AccentOrange,
                todayDateBorderColor = AccentOrange,
                todayContentColor = AccentOrange
            )
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onClear,
                modifier = Modifier.weight(1f).height(50.dp),
                shape = CardShape
            ) {
                Text("지우기", color = TextSecondary)
            }
            Button(
                onClick = { state.selectedDateMillis?.let(onSave) },
                modifier = Modifier.weight(2f).height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                shape = CardShape,
                enabled = state.selectedDateMillis != null
            ) {
                Text("저장", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// ═════════════════════════════════════════════════════════
// 재사용 컴포넌트
// ═════════════════════════════════════════════════════════

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = AccentOrange, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
            }
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun FieldRow(label: String, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        content()
    }
}

@Composable
private fun EditableField(label: String, value: String, subtitle: String? = null, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = AccentOrange
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Default.ChevronRight, contentDescription = "편집", tint = TextTertiary, modifier = Modifier.size(20.dp))
                }
            }
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = TextTertiary),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun DividerLine() {
    HorizontalDivider(thickness = 0.5.dp, color = DividerColor.copy(alpha = 0.5f))
}

@Composable
private fun SegmentedChoice(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(value) },
                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AccentOrange,
                    selectedLabelColor = Color.Black,
                    containerColor = CardElevated
                ),
                shape = ChipShape,
                border = null
            )
        }
    }
}

@Composable
private fun StepperButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bg = if (enabled) CardElevated else CardElevated.copy(alpha = 0.4f)
    val tint = if (enabled) AccentOrange else TextTertiary
    Surface(
        onClick = onClick, enabled = enabled,
        color = bg,
        shape = androidx.compose.foundation.shape.CircleShape,
        modifier = Modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun DerivedMetricsCard(bmi: Double, effectiveMaxHr: Int, zone2Lo: Int, zone2Hi: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        shape = CardShape,
        border = androidx.compose.foundation.BorderStroke(0.5.dp, DividerColor)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "자동 계산",
                    style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary, fontWeight = FontWeight.Medium)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DerivedChip("BMI", String.format("%.1f", bmi), bmiLabel(bmi))
                DerivedChip("최대심박", "$effectiveMaxHr", "bpm")
                DerivedChip("지방연소존", "$zone2Lo~$zone2Hi", "bpm")
            }
        }
    }
}

@Composable
private fun DerivedChip(label: String, value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = TextTertiary))
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, color = TextPrimary))
        Text(unit, style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary))
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun InjuryChipGrid(selectedCsv: String, onChange: (String) -> Unit) {
    val selected = remember(selectedCsv) {
        selectedCsv.split(",").filter { it.isNotBlank() }.toMutableSet()
    }
    val parts = listOf(
        "ankle_L" to "왼 발목", "ankle_R" to "오른 발목",
        "shin_L" to "왼 정강이", "shin_R" to "오른 정강이",
        "knee_L" to "왼 무릎", "knee_R" to "오른 무릎",
        "hamstring" to "햄스트링", "lower_back" to "허리",
        "hip" to "고관절", "achilles" to "아킬레스건"
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        parts.forEach { (flag, label) ->
            val isOn = flag in selected
            FilterChip(
                selected = isOn,
                onClick = {
                    if (isOn) selected.remove(flag) else selected.add(flag)
                    onChange(selected.joinToString(","))
                },
                label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                leadingIcon = if (isOn) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ErrorRed.copy(alpha = 0.25f),
                    selectedLabelColor = ErrorRed,
                    selectedLeadingIconColor = ErrorRed,
                    containerColor = CardElevated,
                    labelColor = TextSecondary
                ),
                shape = ChipShape,
                border = null
            )
        }
    }
}

@Composable
private fun TrainingModeInfo(title: String, description: String) {
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        Text(description, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ConditionContent(available: Boolean, data: ConditionData?) {
    when {
        !available -> Text(
            "Health Connect 미설치 또는 미지원",
            style = MaterialTheme.typography.bodyMedium.copy(color = TextTertiary)
        )
        data == null -> Text(
            "데이터 로딩중...",
            style = MaterialTheme.typography.bodyMedium.copy(color = TextTertiary)
        )
        else -> {
            val scoreColor = when {
                data.score >= 80 -> SuccessGreen
                data.score >= 60 -> AccentBlue
                data.score >= 40 -> AccentOrange
                else -> ErrorRed
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("컨디션 점수", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${data.score}/100",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = scoreColor)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            data.sleepData?.let {
                FieldRow(label = "수면") {
                    Text("${String.format("%.1f", it.sleepHours)}시간", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (data.restingHr > 0) {
                FieldRow(label = "안정시 심박") {
                    Text("${data.restingHr} bpm", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(data.recommendation, style = MaterialTheme.typography.bodySmall.copy(color = scoreColor))
            data.factors.forEach { Text("- $it", style = MaterialTheme.typography.labelSmall) }
        }
    }
}

// ═════════════════════════════════════════════════════════
// 헬퍼
// ═════════════════════════════════════════════════════════

private fun bmiLabel(bmi: Double): String = when {
    bmi < 18.5 -> "저체중"
    bmi < 23.0 -> "정상"
    bmi < 25.0 -> "과체중"
    else -> "비만"
}

private fun distanceHint(d: Int): String = when (d) {
    20 -> "공식 소방 체력검정"
    15 -> "학교 체력검사 PAPS"
    25 -> "미 군사 테스트"
    else -> "커스텀 거리"
}

private fun formatDate(ms: Long): String =
    SimpleDateFormat("yyyy. M. d.", Locale.KOREA).format(Date(ms))

private fun daysUntil(ms: Long): Int {
    val diff = ms - System.currentTimeMillis()
    return (diff / (1000L * 60 * 60 * 24)).toInt()
}

// FlowRow (M3) import wrapper
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FlowRow(
    horizontalArrangement: Arrangement.Horizontal,
    verticalArrangement: Arrangement.Vertical,
    content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = verticalArrangement,
        content = content
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1600, name = "Settings v2.2.9")
@Composable
private fun SettingsScreenPreview() {
    com.fireengineer.shuttlerun.phone.ui.theme.ShuttleRunPhoneTheme { SettingsScreen() }
}
