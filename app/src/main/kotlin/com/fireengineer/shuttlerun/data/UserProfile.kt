package com.fireengineer.shuttlerun.data

import android.content.Context
import android.content.SharedPreferences
import com.fireengineer.shuttlerun.shared.ScoringTable
import com.fireengineer.shuttlerun.shared.SettingsBundle

class UserProfile(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("shuttle_run_prefs", Context.MODE_PRIVATE).also { p ->
            // WHY: 구 키("shuttle_distance") → 신 키("shuttle_distance_m") 마이그레이션
            if (p.contains("shuttle_distance") && !p.contains("shuttle_distance_m")) {
                p.edit()
                    .putInt("shuttle_distance_m", p.getInt("shuttle_distance", 20))
                    .remove("shuttle_distance")
                    .apply()
            }
        }

    var gender: ScoringTable.Gender
        get() = if (prefs.getString("gender", "MALE") == "FEMALE")
            ScoringTable.Gender.FEMALE else ScoringTable.Gender.MALE
        set(value) = prefs.edit().putString("gender", value.name).apply()

    var age: Int
        get() = prefs.getInt("age", 30)
        set(value) = prefs.edit().putInt("age", value).apply()

    var targetScore: Int
        get() = prefs.getInt("target_score", 10)
        set(value) = prefs.edit().putInt("target_score", value).apply()

    var shuttleDistanceM: Int
        get() = prefs.getInt("shuttle_distance_m", 20)
        set(value) = prefs.edit().putInt("shuttle_distance_m", value).apply()

    var bodyWeightKg: Int
        get() = prefs.getInt("body_weight", 70)
        set(value) = prefs.edit().putInt("body_weight", value).apply()

    /** 신장 (cm) — 보폭 추정·BMI. v2.2.9 추가. */
    var heightCm: Int
        get() = prefs.getInt("height_cm", 175)
        set(value) = prefs.edit().putInt("height_cm", value).apply()

    /** 안정시 심박 (bpm) — 회복률 계산 기준. v2.2.9 추가. */
    var restingHr: Int
        get() = prefs.getInt("resting_hr", 60)
        set(value) = prefs.edit().putInt("resting_hr", value).apply()

    /** 목표 레벨 (1~20, 0=미설정) — 목표 달성률 시각화. v2.2.9 추가. */
    var targetBeepLevel: Int
        get() = prefs.getInt("target_beep_level", 0)
        set(value) = prefs.edit().putInt("target_beep_level", value).apply()

    /** 목표 시험일 (epoch ms, 0=미설정) — 페리오다이제이션 역산. v2.2.9 추가. */
    var targetExamDateMs: Long
        get() = prefs.getLong("target_exam_date_ms", 0L)
        set(value) = prefs.edit().putLong("target_exam_date_ms", value).apply()

    /** 부상 이력 CSV (예: "ankle_L,knee_R"). v2.2.9 추가. */
    var injuryFlags: String
        get() = prefs.getString("injury_flags", "") ?: ""
        set(value) = prefs.edit().putString("injury_flags", value).apply()

    var totalXp: Int
        get() = prefs.getInt("total_xp", 0)
        set(value) = prefs.edit().putInt("total_xp", value).apply()

    /** 비프음 진동 ON/OFF */
    var beepVibrationEnabled: Boolean
        get() = prefs.getBoolean("beep_vibration", true)
        set(value) = prefs.edit().putBoolean("beep_vibration", value).apply()

    /** 음원 재생 위치: "watch" / "phone" / "off" */
    var audioPlaybackTarget: String
        get() = prefs.getString("audio_target", "phone") ?: "phone"
        set(value) = prefs.edit().putString("audio_target", value).apply()

    /** 턴 거리 (m) — 기본 20m */
    var turnDistanceM: Int
        get() = prefs.getInt("turn_distance", 20)
        set(value) = prefs.edit().putInt("turn_distance", value).apply()

    /** 비프 안내 모드: "tts" / "vibration" / "off" */
    var beepGuideMode: String
        get() = prefs.getString("beep_guide_mode", "tts") ?: "tts"
        set(value) = prefs.edit().putString("beep_guide_mode", value).apply()

    /** 빠른시작 (51초 seek) ON/OFF */
    var quickStartEnabled: Boolean
        get() = prefs.getBoolean("quick_start", false)
        set(value) = prefs.edit().putBoolean("quick_start", value).apply()

    var lastWorkoutDate: Long
        get() = prefs.getLong("last_workout_date", 0L)
        set(value) = prefs.edit().putLong("last_workout_date", value).apply()

    var weeklyStreak: Int
        get() = prefs.getInt("weekly_streak", 0)
        set(value) = prefs.edit().putInt("weekly_streak", value).apply()

    var weeklyTurnCount: Int
        get() {
            // Reset on Monday
            val lastReset = prefs.getLong("weekly_turn_reset", 0L)
            val now = System.currentTimeMillis()
            val cal = java.util.Calendar.getInstance()
            cal.set(java.util.Calendar.DAY_OF_WEEK, java.util.Calendar.MONDAY)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
            cal.set(java.util.Calendar.MINUTE, 0)
            val mondayMs = cal.timeInMillis
            if (lastReset < mondayMs) {
                prefs.edit().putInt("weekly_turns", 0).putLong("weekly_turn_reset", now).apply()
                return 0
            }
            return prefs.getInt("weekly_turns", 0)
        }
        set(value) = prefs.edit().putInt("weekly_turns", value).apply()

    var lastFullTestDate: Long
        get() = prefs.getLong("last_full_test_date", 0L)
        set(value) = prefs.edit().putLong("last_full_test_date", value).apply()

    var weeklyTurnLimit: Int
        get() = prefs.getInt("weekly_turn_limit", 80)
        set(value) = prefs.edit().putInt("weekly_turn_limit", value).apply()

    /** 온보딩 완료 여부 */
    var onboardingComplete: Boolean
        get() = prefs.getBoolean("onboarding_complete", false)
        set(value) = prefs.edit().putBoolean("onboarding_complete", value).apply()

    /** 충격 보정팩터 (손목→경골, 1.8~3.5, Dos'Santos 2018) */
    var impactCorrectionFactor: Float
        get() = prefs.getFloat("impact_correction", 2.5f)
        set(value) = prefs.edit().putFloat("impact_correction", value.coerceIn(1.8f, 3.5f)).apply()

    var estimatedMaxHr: Int
        get() = prefs.getInt("estimated_max_hr", 220 - age)
        set(value) = prefs.edit().putInt("estimated_max_hr", value).apply()

    fun addTurns(count: Int) {
        weeklyTurnCount = weeklyTurnCount + count
    }

    fun toBundle(): SettingsBundle = SettingsBundle(
        gender = gender.name,
        age = age,
        bodyWeightKg = bodyWeightKg,
        heightCm = heightCm,
        restingHr = restingHr,
        maxHr = if (prefs.contains("estimated_max_hr")) estimatedMaxHr else 0,
        shuttleDistanceM = shuttleDistanceM,
        targetScore = targetScore,
        targetBeepLevel = targetBeepLevel,
        targetExamDateMs = targetExamDateMs,
        injuryFlags = injuryFlags,
        quickStartEnabled = quickStartEnabled,
        audioPlaybackTarget = audioPlaybackTarget,
        beepVibrationEnabled = beepVibrationEnabled
    )

    fun applyBundle(bundle: SettingsBundle) {
        // WHY(v2.2.9): 폰이 관리하는 프로필 11개 동기화.
        // quickStart/audioTarget/beepVibration은 워치 전용 → 동기화 시 덮어쓰지 않음.
        val ed = prefs.edit()
            .putString("gender", bundle.gender)
            .putInt("age", bundle.age)
            .putInt("body_weight", bundle.bodyWeightKg)
            .putInt("height_cm", bundle.heightCm)
            .putInt("resting_hr", bundle.restingHr)
            .putInt("shuttle_distance_m", bundle.shuttleDistanceM)
            .putInt("target_score", bundle.targetScore)
            .putInt("target_beep_level", bundle.targetBeepLevel)
            .putLong("target_exam_date_ms", bundle.targetExamDateMs)
            .putString("injury_flags", bundle.injuryFlags)
        // maxHr=0 → 자동 계산 유지, >0 → 사용자 지정값 저장
        if (bundle.maxHr > 0) ed.putInt("estimated_max_hr", bundle.maxHr)
        ed.apply()
    }
}
