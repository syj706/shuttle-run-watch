package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.BuildConfig
import com.fireengineer.shuttlerun.shared.ScoringTable
import com.fireengineer.shuttlerun.data.UserProfile
import com.fireengineer.shuttlerun.gamification.RankSystem
import com.fireengineer.shuttlerun.presentation.theme.*

@Composable
fun SettingsScreen(
    profile: UserProfile,
    phoneConnected: Boolean,
    onBack: () -> Unit,
    onDebug: () -> Unit = {}
) {
    var gender by remember { mutableStateOf(profile.gender) }
    var age by remember { mutableIntStateOf(profile.age) }
    var targetScore by remember { mutableIntStateOf(profile.targetScore) }
    var shuttleDistance by remember { mutableIntStateOf(profile.shuttleDistanceM) }
    var audioTarget by remember { mutableStateOf(profile.audioPlaybackTarget) }
    var beepVibration by remember { mutableStateOf(profile.beepVibrationEnabled) }
    var beepGuideMode by remember { mutableStateOf(profile.beepGuideMode) }
    var bodyWeight by remember { mutableIntStateOf(profile.bodyWeightKg) }
    var impactFactor by remember { mutableStateOf(profile.impactCorrectionFactor) }
    var weeklyTurnLimit by remember { mutableIntStateOf(profile.weeklyTurnLimit) }
    var maxHr by remember { mutableIntStateOf(profile.estimatedMaxHr) }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize().background(DarkBackground),
        horizontalAlignment = Alignment.CenterHorizontally,
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        item {
            Text(text = "설정", style = WatchTypography.titleLarge, color = FireOrange, modifier = Modifier.padding(bottom = WatchDimensions.sm))
        }

        // 음원 재생 위치
        item {
            SettingRow("음원 재생") {
                val options = listOf("watch" to "워치", "phone" to "폰", "off" to "끄기")
                Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.xs)) {
                    options.forEach { (value, label) ->
                        val enabled = value != "phone" || phoneConnected
                        Chip(
                            onClick = {
                                if (enabled) { audioTarget = value; profile.audioPlaybackTarget = value }
                            },
                            label = { Text(label, style = WatchTypography.labelSmall) },
                            colors = if (audioTarget == value) ChipDefaults.primaryChipColors()
                                     else ChipDefaults.secondaryChipColors(),
                            enabled = enabled
                        )
                    }
                }
                if (!phoneConnected && audioTarget == "phone") {
                    Text("폰 미연결", style = WatchTypography.labelSmall, color = FireRed)
                }
            }
        }

        // 비프 진동
        item {
            ToggleChip(
                checked = beepVibration,
                onCheckedChange = { beepVibration = it; profile.beepVibrationEnabled = it },
                label = { Text("비프 진동", style = WatchTypography.bodyMedium) },
                secondaryLabel = { Text("매 왕복마다 진동", style = WatchTypography.labelSmall, color = TextDim) },
                toggleControl = {
                    Icon(imageVector = ToggleChipDefaults.switchIcon(checked = beepVibration), contentDescription = "진동 토글")
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = WatchDimensions.sm)
            )
        }

        // 비프 안내 (커스텀 거리/훈련용)
        item {
            SettingRow("비프 안내") {
                Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.xs)) {
                    Chip(
                        onClick = { beepGuideMode = "tts"; profile.beepGuideMode = "tts" },
                        label = { Text("음성", style = WatchTypography.labelSmall) },
                        colors = if (beepGuideMode == "tts") ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
                    )
                    Chip(
                        onClick = { beepGuideMode = "vibration"; profile.beepGuideMode = "vibration" },
                        label = { Text("진동", style = WatchTypography.labelSmall) },
                        colors = if (beepGuideMode == "vibration") ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
                    )
                    Chip(
                        onClick = { beepGuideMode = "off"; profile.beepGuideMode = "off" },
                        label = { Text("끄기", style = WatchTypography.labelSmall) },
                        colors = if (beepGuideMode == "off") ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
                    )
                }
            }
        }

        // ─── 프로필 ───
        item {
            Text("프로필", style = WatchTypography.labelSmall, color = CoolBlue,
                modifier = Modifier.padding(start = WatchDimensions.md, top = WatchDimensions.sm))
        }

        // 성별
        item {
            SettingRow("성별") {
                Row(horizontalArrangement = Arrangement.spacedBy(WatchDimensions.sm)) {
                    Chip(
                        onClick = { gender = ScoringTable.Gender.MALE; profile.gender = gender },
                        label = { Text("남") },
                        colors = if (gender == ScoringTable.Gender.MALE) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
                    )
                    Chip(
                        onClick = { gender = ScoringTable.Gender.FEMALE; profile.gender = gender },
                        label = { Text("여") },
                        colors = if (gender == ScoringTable.Gender.FEMALE) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors()
                    )
                }
            }
        }

        // 나이
        item {
            SettingRow("나이") {
                NumberStepper(value = age, onValueChange = { age = it; profile.age = it }, range = 20..65)
            }
        }

        // 목표 점수
        item {
            SettingRow("목표 점수") {
                NumberStepper(value = targetScore, onValueChange = { targetScore = it; profile.targetScore = it }, range = 1..20)
            }
        }

        // 왕복 거리
        item {
            SettingRow("왕복 거리") {
                NumberStepper(value = shuttleDistance, onValueChange = { shuttleDistance = it; profile.shuttleDistanceM = it }, range = 10..50, suffix = "m")
            }
        }

        // 체중
        item {
            SettingRow("체중") {
                NumberStepper(value = bodyWeight, onValueChange = { bodyWeight = it; profile.bodyWeightKg = it }, range = 40..150, suffix = "kg")
            }
        }

        // ─── 훈련 ───
        item {
            Text("훈련", style = WatchTypography.labelSmall, color = CoolBlue,
                modifier = Modifier.padding(start = WatchDimensions.md, top = WatchDimensions.sm))
        }

        // 주간 턴 제한
        item {
            SettingRow("주간 턴 제한") {
                NumberStepper(value = weeklyTurnLimit, onValueChange = { weeklyTurnLimit = it; profile.weeklyTurnLimit = it }, range = 20..200, suffix = "회")
            }
        }

        // 충격 보정팩터
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = WatchDimensions.sm)) {
                Text("충격 보정", style = WatchTypography.bodyMedium, color = TextPrimary)
                Text(
                    "${"%.1f".format(impactFactor)}배 (1.8~3.5)",
                    style = WatchTypography.labelSmall, color = TextDim
                )
                InlineSlider(
                    value = impactFactor,
                    onValueChange = { impactFactor = it; profile.impactCorrectionFactor = it },
                    valueRange = 1.8f..3.5f,
                    steps = 16,
                    decreaseIcon = { Text("-") },
                    increaseIcon = { Text("+") },
                    segmented = false
                )
            }
        }

        // 최대 심박수
        item {
            SettingRow("최대 심박수") {
                NumberStepper(value = maxHr, onValueChange = { maxHr = it; profile.estimatedMaxHr = it }, range = 150..220, suffix = "bpm")
            }
        }

        // 등급
        item {
            val rank = RankSystem.getRank(profile.totalXp)
            val xpToNext = RankSystem.getXpToNextRank(profile.totalXp)
            Spacer(modifier = Modifier.height(WatchDimensions.lg))
            Card(
                onClick = {},
                backgroundPainter = CardDefaults.cardBackgroundPainter(
                    startBackgroundColor = SurfaceDark,
                    endBackgroundColor = SurfaceDark
                ),
                modifier = Modifier.fillMaxWidth(0.9f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "${rank.icon} ${rank.name}", style = WatchTypography.titleMedium, color = FireOrange)
                    if (xpToNext > 0) {
                        Spacer(modifier = Modifier.height(WatchDimensions.xs))
                        Text(text = "다음 등급까지 ${xpToNext} XP", style = WatchTypography.bodySmall, color = TextSecondary)
                    }
                }
            }
        }

        // ─── 앱 정보 ───
        item {
            Text("앱 정보", style = WatchTypography.labelSmall, color = CoolBlue,
                modifier = Modifier.padding(start = WatchDimensions.md, top = WatchDimensions.sm))
        }
        item {
            SettingRow("버전") {
                Text(
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = WatchTypography.bodyMedium,
                    color = TextPrimary
                )
            }
        }

        // ─── 개발자 도구 ───
        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            Text("개발자", style = WatchTypography.labelSmall, color = TextDim,
                modifier = Modifier.padding(start = WatchDimensions.md))
        }
        item {
            Chip(
                onClick = onDebug,
                label = { Text("디버그", style = WatchTypography.bodySmall) },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(WatchDimensions.chipWideFraction)
            )
        }

        item {
            Spacer(modifier = Modifier.height(WatchDimensions.lg))
            Chip(onClick = onBack, label = { Text("돌아가기", style = WatchTypography.bodySmall) }, colors = ChipDefaults.secondaryChipColors())
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
        }
    }
}

@Composable
private fun SettingRow(label: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = WatchDimensions.xs), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = WatchTypography.labelSmall, color = TextSecondary)
        Spacer(modifier = Modifier.height(WatchDimensions.xs))
        content()
    }
}

@Composable
private fun NumberStepper(value: Int, onValueChange: (Int) -> Unit, range: IntRange, suffix: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Button(
            onClick = { if (value > range.first) onValueChange(value - 1) },
            modifier = Modifier.size(40.dp),
            colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceDark)
        ) { Text("-", style = WatchTypography.titleMedium) }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = "$value$suffix", style = WatchTypography.titleMedium, color = TextPrimary)
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = { if (value < range.last) onValueChange(value + 1) },
            modifier = Modifier.size(40.dp),
            colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceDark)
        ) { Text("+", style = WatchTypography.titleMedium) }
    }
}
