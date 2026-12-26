package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.data.AmbientSoundKind
import com.moryjin.moriyumi.media.AmbientFocusSoundEngine
import com.moryjin.moriyumi.media.AmbientSoundPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientSoundAssetsContractTest {

    @Test
    fun allNonOffPresets_haveRealBundledOggRawResource() {
        val activePresets = AmbientSoundPreset.entries.filter { it != AmbientSoundPreset.OFF }
        assertEquals("Expected all 13 offline focus soundscapes", 13, activePresets.size)
        for (preset in activePresets) {
            assertNotNull(
                "Preset ${preset.name} must bind a real res/raw/*.ogg asset instead of synthetic noise",
                preset.rawResId,
            )
            assertEquals(preset, AmbientFocusSoundEngine.presetForKind(preset.kind))
        }
    }

    @Test
    fun multiTrackGainNormalization_preventsClippingAcross1To3Layers() {
        val g1 = AmbientFocusSoundEngine.computeChannelGain(1f, 0.86f, AmbientFocusSoundEngine.layerMixHeadroom(1), 1f)
        val g2 = AmbientFocusSoundEngine.computeChannelGain(1f, 0.86f, AmbientFocusSoundEngine.layerMixHeadroom(2), 1f)
        val g3 = AmbientFocusSoundEngine.computeChannelGain(1f, 0.86f, AmbientFocusSoundEngine.layerMixHeadroom(3), 1f)
        assertTrue(g1 > g2 && g2 > g3)
        assertTrue(g3 in 0.5f..0.7f)
        assertEquals(
            0f,
            AmbientFocusSoundEngine.computeChannelGain(0.8f, 0.86f, 1f, 0f),
            0.0001f,
        )
    }
}
