package com.glassroom.music

import com.glassroom.music.data.remote.AppUpdateChecker
import com.glassroom.music.playback.AudioEqualizerController
import com.glassroom.music.playback.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateAndEqualizerTest {

    @Test
    fun versionComparison_detectsNewerSemanticVersionsAccurately() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.1.0"))
        assertTrue(AppUpdateChecker.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.1", "1.1.0-debug"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.0", "1.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.9", "1.1.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.1.0", "1.1.0-debug"))
    }

    @Test
    fun equalizerMillibelMapping_clampsCleanlyAcrossRange() {
        assertEquals(0.toShort(), AudioEqualizerController.normalizedToMillibels(0f, -1500, 1500))
        assertEquals(1500.toShort(), AudioEqualizerController.normalizedToMillibels(1f, -1500, 1500))
        assertEquals((-1500).toShort(), AudioEqualizerController.normalizedToMillibels(-1f, -1500, 1500))
        assertEquals(750.toShort(), AudioEqualizerController.normalizedToMillibels(0.5f, -1500, 1500))
        assertEquals(1500.toShort(), AudioEqualizerController.normalizedToMillibels(2.5f, -1500, 1500))
    }

    @Test
    fun equalizerController_appliesPresetsAndCustomBands() {
        val controller = AudioEqualizerController()
        controller.selectPreset(EqualizerPreset.BASS_BOOST)
        assertTrue(controller.state.value.isEnabled)
        assertEquals(EqualizerPreset.BASS_BOOST, controller.state.value.activePreset)
        assertTrue(controller.state.value.bassBoostStrength > 0.5f)

        controller.setBandLevel(0, 0.9f)
        assertEquals(EqualizerPreset.CUSTOM, controller.state.value.activePreset)
        assertEquals(0.9f, controller.state.value.bands[0].normalizedLevel, 0.001f)

        controller.resetFlat()
        assertEquals(EqualizerPreset.FLAT, controller.state.value.activePreset)
        assertEquals(0f, controller.state.value.bassBoostStrength, 0.001f)
    }
}
