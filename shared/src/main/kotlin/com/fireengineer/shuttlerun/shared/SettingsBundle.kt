package com.fireengineer.shuttlerun.shared

import org.json.JSONObject

/**
 * Watch <-> Phone settings synchronization bundle.
 * JSON serializable for Wearable DataLayer transport.
 */
data class SettingsBundle(
    // ── Body ──
    val gender: String = "MALE",
    val age: Int = 30,
    val bodyWeightKg: Int = 70,
    // v2.2.9: 확장 프로필
    val heightCm: Int = 175,              // 보폭 추정·BMI 계산
    val restingHr: Int = 60,              // 회복 HR 기준
    val maxHr: Int = 0,                   // 0 = 220-age 자동 계산
    // ── Test ──
    val shuttleDistanceM: Int = 20,
    val targetScore: Int = 10,
    val targetBeepLevel: Int = 0,         // 0 = 미설정
    val targetExamDateMs: Long = 0L,      // 0 = 미설정
    val injuryFlags: String = "",         // CSV: "ankle_L,knee_R" 등
    // ── Watch-only ──
    val quickStartEnabled: Boolean = false,
    val audioPlaybackTarget: String = "phone",
    val beepVibrationEnabled: Boolean = true,
    // ── Meta ──
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): String = JSONObject().apply {
        put("gender", gender)
        put("age", age)
        put("body_weight_kg", bodyWeightKg)
        put("height_cm", heightCm)
        put("resting_hr", restingHr)
        put("max_hr", maxHr)
        put("shuttle_distance_m", shuttleDistanceM)
        put("target_score", targetScore)
        put("target_beep_level", targetBeepLevel)
        put("target_exam_date_ms", targetExamDateMs)
        put("injury_flags", injuryFlags)
        put("quick_start", quickStartEnabled)
        put("audio_target", audioPlaybackTarget)
        put("beep_vibration", beepVibrationEnabled)
        put("updated_at_ms", updatedAtMs)
    }.toString()

    companion object {
        fun fromJson(json: String): SettingsBundle {
            val obj = JSONObject(json)
            return SettingsBundle(
                gender = obj.optString("gender", "MALE"),
                age = obj.optInt("age", 30),
                bodyWeightKg = obj.optInt("body_weight_kg", 70),
                heightCm = obj.optInt("height_cm", 175),
                restingHr = obj.optInt("resting_hr", 60),
                maxHr = obj.optInt("max_hr", 0),
                shuttleDistanceM = obj.optInt("shuttle_distance_m", 20),
                targetScore = obj.optInt("target_score", 10),
                targetBeepLevel = obj.optInt("target_beep_level", 0),
                targetExamDateMs = obj.optLong("target_exam_date_ms", 0L),
                injuryFlags = obj.optString("injury_flags", ""),
                quickStartEnabled = obj.optBoolean("quick_start", false),
                audioPlaybackTarget = obj.optString("audio_target", "phone"),
                beepVibrationEnabled = obj.optBoolean("beep_vibration", true),
                updatedAtMs = obj.optLong("updated_at_ms", System.currentTimeMillis())
            )
        }
    }
}
