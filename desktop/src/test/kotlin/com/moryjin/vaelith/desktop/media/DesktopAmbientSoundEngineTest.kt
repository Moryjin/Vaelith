package com.moryjin.vaelith.desktop.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.abs

class DesktopAmbientSoundEngineTest {

    @Test
    fun proceduralGeneratorProducesNonSilentBoundedPcmForAllActivePresets() {
        DesktopAmbientSoundEngine().use { engine ->
            val offSamples = engine.generatePcmBlock(DesktopAmbientPreset.OFF, frameCount = 2048, volume = 0.8f, seed = 42L)
            assertEquals(2048, offSamples.size)
            assertTrue("OFF preset must produce silence", offSamples.all { it == 0.toShort() })

            val activePresets = DesktopAmbientPreset.entries.filter { it != DesktopAmbientPreset.OFF }
            assertEquals(13, activePresets.size)
            for (preset in activePresets) {
                val silent = engine.generatePcmBlock(preset, frameCount = 2048, volume = 0f, seed = 42L)
                assertTrue("$preset at volume=0 must be silent", silent.all { it == 0.toShort() })

                val samples = engine.generatePcmBlock(preset, frameCount = 4096, volume = 0.7f, seed = 42L)
                assertEquals(4096, samples.size)
                val peak = samples.maxOf { abs(it.toInt()) }
                assertTrue("$preset must produce audible non-zero signal (peak=$peak)", peak > 200)
                assertTrue("$preset must stay strictly within 16-bit PCM bounds (peak=$peak)", peak <= Short.MAX_VALUE.toInt())
            }
        }
    }

    @Test
    fun mediaPlayerHandlesMissingOrUnsupportedFileGracefullyWithErrorState() {
        WindowsMediaFoundationPlayer().use { player ->
            val missing = Files.createTempDirectory("vaelith-audio-missing").resolve("does-not-exist.m4a")
            player.play(missing)
            val st = player.state.value
            assertFalse("Missing file must not report isPlaying=true", st.isPlaying)
            assertNotNull("Missing file must set a descriptive errorMessage", st.errorMessage)
        }
    }

    @Test
    fun ttsEngineRejectsBlankTextCleanlyAndCloseIsIdempotent() {
        val tts = WindowsSapiTtsEngine()
        tts.speak("   \n\t ")
        assertFalse(tts.isSpeaking.value)
        tts.stop()
        tts.close()
        tts.close() // idempotent
    }

    @Test
    fun audioRecorderCreatesValidWavHeaderForPcmPayload() {
        val pcmPayload = ByteArray(44100 * 2) { (it % 127).toByte() } // 0.5 sec 44.1kHz 16-bit mono
        val wavBytes = DesktopAudioRecorder.wrapPcmAsWav(
            pcmData = pcmPayload,
            sampleRate = 44100,
            channels = 1,
            bitsPerSample = 16,
        )
        assertEquals(44 + pcmPayload.size, wavBytes.size)
        assertEquals("RIFF", String(wavBytes, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wavBytes, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wavBytes, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wavBytes, 36, 4, Charsets.US_ASCII))
        val riffChunkSize = ByteBuffer.wrap(wavBytes, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val dataChunkSize = ByteBuffer.wrap(wavBytes, 40, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(36 + pcmPayload.size, riffChunkSize)
        assertEquals(pcmPayload.size, dataChunkSize)
    }
}
