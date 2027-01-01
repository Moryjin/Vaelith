package com.moryjin.vaelith.desktop.media

import com.moryjin.vaelith.desktop.platform.LinuxProcessUtil
import java.nio.file.Path
import java.util.Locale

/**
 * Pure-JVM command builders for offline Linux audio playback and Text-to-Speech.
 * Uses strict `ProcessBuilder` argument arrays with `--` terminators (never `sh -c`).
 */
object LinuxMediaSupport {

    private val PAPLAY_SUPPORTED_EXTENSIONS = setOf("wav", "ogg", "flac")

    fun buildAudioPlayCommand(
        file: Path,
        toolResolver: (String) -> String? = LinuxProcessUtil::resolveExecutable,
    ): List<String>? {
        val rawPath = file.toString()
        val ext = file.fileName?.toString()?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()

        toolResolver("ffplay")?.let { bin ->
            return listOf(bin, "-nodisp", "-autoexit", "-loglevel", "quiet", "--", rawPath)
        }
        toolResolver("mpv")?.let { bin ->
            return listOf(bin, "--no-video", "--really-quiet", "--", rawPath)
        }
        toolResolver("gst-play-1.0")?.let { bin ->
            return listOf(bin, "--quiet", "--", rawPath)
        }
        if (ext in PAPLAY_SUPPORTED_EXTENSIONS) {
            toolResolver("paplay")?.let { bin ->
                return listOf(bin, "--", rawPath)
            }
        }
        return null
    }

    fun buildTtsCommand(
        text: String,
        toolResolver: (String) -> String? = LinuxProcessUtil::resolveExecutable,
    ): List<String>? {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return null
        val lang = if (containsArabicScript(cleaned)) "ar" else "en"

        toolResolver("spd-say")?.let { bin ->
            return listOf(bin, "-w", "-l", lang, "--", cleaned)
        }
        toolResolver("espeak-ng")?.let { bin ->
            return listOf(bin, "-v", lang, "--", cleaned)
        }
        toolResolver("espeak")?.let { bin ->
            return listOf(bin, "-v", lang, "--", cleaned)
        }
        return null
    }

    internal fun containsArabicScript(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (
                code in 0x0600..0x06FF ||
                code in 0x0750..0x077F ||
                code in 0x08A0..0x08FF ||
                code in 0xFB50..0xFDFF ||
                code in 0xFE70..0xFEFF
            ) {
                return true
            }
        }
        return false
    }
}
