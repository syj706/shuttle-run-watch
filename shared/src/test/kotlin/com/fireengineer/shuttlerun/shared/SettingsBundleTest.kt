package com.fireengineer.shuttlerun.shared

import org.junit.Test
import kotlin.test.assertEquals

class SettingsBundleTest {
    @Test
    fun `roundtrip serialization`() {
        val original = SettingsBundle(
            gender = "FEMALE",
            age = 35,
            bodyWeightKg = 65,
            shuttleDistanceM = 25,
            targetScore = 15,
            quickStartEnabled = true,
            audioPlaybackTarget = "phone",
            beepVibrationEnabled = false
        )
        val json = original.toJson()
        val restored = SettingsBundle.fromJson(json)
        assertEquals(original.gender, restored.gender)
        assertEquals(original.age, restored.age)
        assertEquals(original.bodyWeightKg, restored.bodyWeightKg)
        assertEquals(original.shuttleDistanceM, restored.shuttleDistanceM)
        assertEquals(original.targetScore, restored.targetScore)
        assertEquals(original.quickStartEnabled, restored.quickStartEnabled)
        assertEquals(original.audioPlaybackTarget, restored.audioPlaybackTarget)
        assertEquals(original.beepVibrationEnabled, restored.beepVibrationEnabled)
    }

    @Test
    fun `default values on missing fields`() {
        val bundle = SettingsBundle.fromJson("{}")
        assertEquals("MALE", bundle.gender)
        assertEquals(30, bundle.age)
        assertEquals(20, bundle.shuttleDistanceM)
    }
}
