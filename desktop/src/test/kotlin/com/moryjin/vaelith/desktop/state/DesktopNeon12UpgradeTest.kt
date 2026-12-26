package com.moryjin.vaelith.desktop.state

import com.moryjin.moriyumi.core.data.AmbientSoundKind
import com.moryjin.vaelith.desktop.app.extractMoriPathFromArgs
import com.moryjin.vaelith.desktop.app.extractVaelithPackagePathFromArgs
import com.moryjin.vaelith.desktop.media.DesktopAmbientPreset
import com.moryjin.vaelith.desktop.media.DesktopAmbientSoundEngine
import com.moryjin.vaelith.desktop.win32.WindowsBackdropMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopNeon12UpgradeTest {

    @Test
    fun desktopAmbientEngineSupportsAll13SoundscapesAndThreeTrackMixer() {
        val engine = DesktopAmbientSoundEngine()
        try {
            val activePresets = DesktopAmbientPreset.entries.filter { it != DesktopAmbientPreset.OFF }
            assertEquals(13, activePresets.size)
            assertTrue(activePresets.any { it == DesktopAmbientPreset.VINTAGE_AC })
            assertTrue(activePresets.any { it == DesktopAmbientPreset.CEILING_FAN })
            assertTrue(activePresets.any { it == DesktopAmbientPreset.NIGHT_TRAIN })
            assertTrue(activePresets.any { it == DesktopAmbientPreset.QUIET_TYPEWRITER })

            // Toggle 4 layers -> capped cleanly at 3 simultaneous tracks
            engine.toggleLayer(DesktopAmbientPreset.VINTAGE_AC, 0.8f)
            engine.toggleLayer(DesktopAmbientPreset.RAIN, 0.6f)
            engine.toggleLayer(DesktopAmbientPreset.FIREPLACE, 0.5f)
            assertEquals(3, engine.activeLayers.value.size)

            engine.toggleLayer(DesktopAmbientPreset.NIGHT_TRAIN, 0.7f)
            assertEquals(3, engine.activeLayers.value.size)
            assertTrue(engine.activeLayers.value.any { it.kind == AmbientSoundKind.NIGHT_TRAIN })

            engine.setLayerVolume(AmbientSoundKind.SOFT_RAIN, 0.35f)
            val rainLayer = engine.activeLayers.value.first { it.kind == AmbientSoundKind.SOFT_RAIN }
            assertEquals(0.35f, rainLayer.volume, 0.001f)

            engine.setSleepTimerMinutes(30)
            assertEquals(1800, engine.sleepRemainingSec.value)

            engine.stop()
            assertTrue(engine.activeLayers.value.isEmpty())
            assertNull(engine.sleepRemainingSec.value)
        } finally {
            engine.close()
        }
    }

    @Test
    fun launchArgParsersHandleMoriAndVaelithPackagesWithArabicPaths() {
        val args = listOf("--minimized", "\"C:\\Users\\موري\\ملاحظاتي\\الفصل_الأول.vaelith\"")
        val pkgPath = extractVaelithPackagePathFromArgs(args)
        assertNotNull(pkgPath)
        assertTrue(pkgPath!!.fileName.toString().endsWith(".vaelith"))
        assertNull(extractMoriPathFromArgs(args))

        val moriArgs = listOf("C:\\Backups\\vault_2026.mori")
        assertNotNull(extractMoriPathFromArgs(moriArgs))
        assertNull(extractVaelithPackagePathFromArgs(moriArgs))
    }

    @Test
    fun windows11BackdropModesMapToOfficialDwmConstants() {
        assertEquals(2, WindowsBackdropMode.MICA.dwmValue)
        assertEquals(4, WindowsBackdropMode.MICA_ALT.dwmValue)
        assertEquals(3, WindowsBackdropMode.ACRYLIC.dwmValue)
        assertEquals(1, WindowsBackdropMode.SOLID.dwmValue)
    }
}
