package com.fireengineer.shuttlerun.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.data.UserProfile
import com.fireengineer.shuttlerun.presentation.theme.*
import com.fireengineer.shuttlerun.shared.ScoringTable

/**
 * 온보딩 화면 — 첫 사용 시 프로필 설정.
 * ScalingLazyColumn 수직 스크롤 (HorizontalPager 금지 — Wear OS 제스처 충돌).
 */
@Composable
fun OnboardingScreen(
    profile: UserProfile,
    onComplete: () -> Unit
) {
    var gender by remember { mutableStateOf(profile.gender) }
    var age by remember { mutableIntStateOf(profile.age) }
    var bodyWeight by remember { mutableIntStateOf(profile.bodyWeightKg) }
    var shuttleDistance by remember { mutableIntStateOf(profile.shuttleDistanceM) }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(WatchDimensions.sm),
        // WHY: 둥근 워치 화면 safe area
        contentPadding = PaddingValues(top = WatchDimensions.xl, bottom = WatchDimensions.xl),
        autoCentering = AutoCenteringParams(itemIndex = 0)
    ) {
        // 1. 앱 소개
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = WatchDimensions.lg, vertical = WatchDimensions.sm)
            ) {
                Text(
                    text = "CB 셔틀런 헬퍼",
                    style = WatchTypography.titleLarge,
                    color = FireOrange,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(WatchDimensions.xs))
                Text(
                    text = "소방공무원 체력시험\n왕복오래달리기 도우미",
                    style = WatchTypography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
            }
        }

        // 2. 성별
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = WatchDimensions.md)
            ) {
                Text("성별", style = WatchTypography.bodyMedium, color = TextPrimary)
                Spacer(modifier = Modifier.height(WatchDimensions.xs))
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

        // 3. 나이
        item {
            OnboardingRow("나이") {
                OnboardingStepper(age, { age = it; profile.age = it }, 20..65)
            }
        }

        // 4. 체중
        item {
            OnboardingRow("체중") {
                OnboardingStepper(bodyWeight, { bodyWeight = it; profile.bodyWeightKg = it }, 40..150, "kg")
            }
        }

        // 5. 왕복 거리
        item {
            OnboardingRow("왕복 거리") {
                OnboardingStepper(shuttleDistance, { shuttleDistance = it; profile.shuttleDistanceM = it }, 10..50, "m")
            }
        }

        // 6. 시작하기
        item {
            Spacer(modifier = Modifier.height(WatchDimensions.sm))
            Chip(
                onClick = {
                    profile.onboardingComplete = true
                    onComplete()
                },
                label = {
                    Text(
                        "시작하기",
                        style = WatchTypography.titleMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                colors = ChipDefaults.chipColors(backgroundColor = CoolGreen),
                modifier = Modifier.fillMaxWidth().padding(horizontal = WatchDimensions.lg)
            )
        }
    }
}

@Composable
private fun OnboardingRow(label: String, content: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = WatchDimensions.md)
    ) {
        Text(label, style = WatchTypography.bodyMedium, color = TextPrimary)
        Spacer(modifier = Modifier.height(WatchDimensions.xs))
        content()
    }
}

@Composable
private fun OnboardingStepper(value: Int, onChange: (Int) -> Unit, range: IntRange, suffix: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Button(
            onClick = { if (value > range.first) onChange(value - 1) },
            modifier = Modifier.size(40.dp),
            colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceDark)
        ) { Text("-", style = WatchTypography.titleMedium) }
        Spacer(modifier = Modifier.width(8.dp))
        Text("$value$suffix", style = WatchTypography.titleMedium, color = TextPrimary)
        Spacer(modifier = Modifier.width(8.dp))
        Button(
            onClick = { if (value < range.last) onChange(value + 1) },
            modifier = Modifier.size(40.dp),
            colors = ButtonDefaults.buttonColors(backgroundColor = SurfaceDark)
        ) { Text("+", style = WatchTypography.titleMedium) }
    }
}
