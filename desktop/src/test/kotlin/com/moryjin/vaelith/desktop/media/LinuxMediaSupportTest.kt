package com.moryjin.vaelith.desktop.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Path

class LinuxMediaSupportTest {

    @Test
    fun buildAudioPlayCommand_prefersFfplayThenMpvThenGstPlayAndPassesExactPath() {
        val sample = Path.of("/home/mori/ملاحظات صوتية/voice -note.m4a")

        val ffplayCmd = LinuxMediaSupport.buildAudioPlayCommand(sample) { tool ->
            when (tool) {
                "ffplay", "mpv", "gst-play-1.0" -> "/usr/bin/$tool"
                else -> null
            }
        }
        assertEquals(
            listOf("/usr/bin/ffplay", "-nodisp", "-autoexit", "-loglevel", "quiet", "--", sample.toString()),
            ffplayCmd,
        )

        val mpvCmd = LinuxMediaSupport.buildAudioPlayCommand(sample) { tool ->
            when (tool) {
                "mpv", "gst-play-1.0" -> "/usr/bin/$tool"
                else -> null
            }
        }
        assertEquals(
            listOf("/usr/bin/mpv", "--no-video", "--really-quiet", "--", sample.toString()),
            mpvCmd,
        )

        val gstCmd = LinuxMediaSupport.buildAudioPlayCommand(sample) { tool ->
            if (tool == "gst-play-1.0") "/usr/bin/gst-play-1.0" else null
        }
        assertEquals(
            listOf("/usr/bin/gst-play-1.0", "--quiet", "--", sample.toString()),
            gstCmd,
        )

        val paplayOnM4a = LinuxMediaSupport.buildAudioPlayCommand(sample) { tool ->
            if (tool == "paplay") "/usr/bin/paplay" else null
        }
        assertNull("paplay cannot decode .m4a directly and should not be selected for .m4a", paplayOnM4a)

        val oggSample = Path.of("/home/mori/note.ogg")
        val paplayOnOgg = LinuxMediaSupport.buildAudioPlayCommand(oggSample) { tool ->
            if (tool == "paplay") "/usr/bin/paplay" else null
        }
        assertEquals(
            listOf("/usr/bin/paplay", "--", oggSample.toString()),
            paplayOnOgg,
        )

        val noneCmd = LinuxMediaSupport.buildAudioPlayCommand(sample) { null }
        assertNull(noneCmd)
    }

    @Test
    fun buildTtsCommand_selectsArabicLanguageForArabicTextAndEnglishForLatin() {
        val arabicText = "-v مرحباً بك في خزنة فاليث"
        val englishText = "-v Welcome to Vaelith vault"

        val spdAr = LinuxMediaSupport.buildTtsCommand(arabicText) { tool ->
            if (tool == "spd-say") "/usr/bin/spd-say" else null
        }
        assertEquals(listOf("/usr/bin/spd-say", "-w", "-l", "ar", "--", arabicText), spdAr)

        val spdEn = LinuxMediaSupport.buildTtsCommand(englishText) { tool ->
            if (tool == "spd-say") "/usr/bin/spd-say" else null
        }
        assertEquals(listOf("/usr/bin/spd-say", "-w", "-l", "en", "--", englishText), spdEn)

        val espeakNgAr = LinuxMediaSupport.buildTtsCommand(arabicText) { tool ->
            if (tool == "espeak-ng") "/usr/bin/espeak-ng" else null
        }
        assertEquals(listOf("/usr/bin/espeak-ng", "-v", "ar", "--", arabicText), espeakNgAr)

        val espeakEn = LinuxMediaSupport.buildTtsCommand(englishText) { tool ->
            if (tool == "espeak") "/usr/bin/espeak" else null
        }
        assertEquals(listOf("/usr/bin/espeak", "-v", "en", "--", englishText), espeakEn)

        val ddIdx = espeakNgAr!!.indexOf("--")
        assertTrue(ddIdx in 1 until espeakNgAr.lastIndex)
        assertEquals(arabicText, espeakNgAr[ddIdx + 1])

        assertNull(LinuxMediaSupport.buildTtsCommand("   ") { "/usr/bin/spd-say" })
        assertNull(LinuxMediaSupport.buildTtsCommand(arabicText) { null })
    }
}
