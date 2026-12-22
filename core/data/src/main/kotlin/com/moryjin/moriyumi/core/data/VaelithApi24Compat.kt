package com.moryjin.moriyumi.core.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin Android API 24+ compatibility & hardening helpers for `:core:data`.
 * Replaces API 26+ `java.util.Base64`, `java.time.LocalDate`, and `java.nio.file.Files`
 * so Android 7.0/7.1 devices never hit `NoClassDefFoundError`.
 */
internal object VaelithApi24Compat {
    private const val STD_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val URL_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private val STD_DECODE = IntArray(128) { -1 }.apply {
        for (i in STD_ALPHABET.indices) this[STD_ALPHABET[i].code] = i
    }
    private val URL_DECODE = IntArray(128) { -1 }.apply {
        for (i in URL_ALPHABET.indices) this[URL_ALPHABET[i].code] = i
    }

    fun encodeBase64(input: ByteArray): String = encodeBase64Internal(input, STD_ALPHABET, pad = true)

    fun decodeBase64(input: String): ByteArray = decodeBase64Internal(input, STD_DECODE)

    fun encodeBase64UrlNoPadding(input: ByteArray): String = encodeBase64Internal(input, URL_ALPHABET, pad = false)

    fun decodeBase64Url(input: String): ByteArray = decodeBase64Internal(input, URL_DECODE)

    private fun encodeBase64Internal(input: ByteArray, alphabet: String, pad: Boolean): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val has1 = i + 1 < input.size
            val has2 = i + 2 < input.size
            val b1 = if (has1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) input[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2

            out.append(alphabet[(triple ushr 18) and 0x3F])
            out.append(alphabet[(triple ushr 12) and 0x3F])
            if (has1) {
                out.append(alphabet[(triple ushr 6) and 0x3F])
            } else if (pad) {
                out.append('=')
            }
            if (has2) {
                out.append(alphabet[triple and 0x3F])
            } else if (pad) {
                out.append('=')
            }
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64Internal(input: String, table: IntArray): ByteArray {
        val cleaned = buildString(input.length) {
            for (ch in input) {
                if (!ch.isWhitespace()) append(ch)
            }
        }.trimEnd('=')
        if (cleaned.isEmpty()) return ByteArray(0)
        require(cleaned.length % 4 != 1) { "Invalid Base64 length" }
        val out = ByteArrayOutputStream((cleaned.length * 3) / 4)
        var i = 0
        while (i < cleaned.length) {
            val c0 = decodeChar(cleaned[i], table)
            val c1 = decodeChar(cleaned[i + 1], table)
            val has2 = i + 2 < cleaned.length
            val has3 = i + 3 < cleaned.length
            val c2 = if (has2) decodeChar(cleaned[i + 2], table) else 0
            val c3 = if (has3) decodeChar(cleaned[i + 3], table) else 0
            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out.write((triple ushr 16) and 0xFF)
            if (has2) out.write((triple ushr 8) and 0xFF)
            if (has3) out.write(triple and 0xFF)
            i += 4
        }
        return out.toByteArray()
    }

    private fun decodeChar(ch: Char, table: IntArray): Int {
        val code = ch.code
        val v = if (code in 0..127) table[code] else -1
        require(v >= 0) { "Illegal Base64 character: $ch" }
        return v
    }

    /**
     * Parses a strict `YYYY-MM-DD` key into a UTC [Calendar] (API 24+ safe replacement for `LocalDate.parse`).
     */
    fun parseIsoDateKeyUtc(dateKey: String): Calendar? {
        val parts = dateKey.trim().split('-')
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (y !in 1900..9999 || m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            isLenient = false
            clear()
            set(y, m - 1, d, 12, 0, 0)
        }
        return runCatching {
            cal.timeInMillis
            cal
        }.getOrNull()
    }

    fun formatIsoDateKeyUtc(cal: Calendar): String =
        String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )

    /**
     * API 24-safe symlink check without `java.nio.file.Files`:
     * compares the file's canonical path against `<canonical(parent)>/<name>`.
     */
    fun isLikelySymbolicLink(file: File): Boolean {
        return runCatching {
            val canonParent = file.parentFile?.canonicalFile
            val expected = if (canonParent != null) File(canonParent, file.name) else file.absoluteFile
            file.canonicalFile != expected.canonicalFile || file.canonicalPath != expected.path
        }.getOrDefault(true)
    }

    /**
     * Safely drains a skipped [ZipInputStream] entry up to [maxBytes].
     * Returns the number of bytes drained, or `-1L` if the entry exceeded [maxBytes]
     * (caller MUST abort/close the stream immediately without calling `closeEntry()`).
     */
    fun drainZipEntryBounded(zis: ZipInputStream, maxBytes: Long): Long {
        if (maxBytes <= 0L) return -1L
        val buf = ByteArray(8192)
        var drained = 0L
        while (true) {
            val read = zis.read(buf)
            if (read <= 0) break
            drained += read
            if (drained > maxBytes) return -1L
        }
        return drained
    }
}
