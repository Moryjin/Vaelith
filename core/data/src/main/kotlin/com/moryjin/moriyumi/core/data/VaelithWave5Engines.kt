package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.HabitTrackerItem
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.ReadingBookTrackerItem
import com.moryjin.moriyumi.core.model.SmartFolderRule
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import kotlin.random.Random

/**
 * VÆLITH 1.2 «NEON» — Wave W5 Shared Pure-Kotlin Engines.
 * 1. PowerSearchQueryParser + SmartFolderEvaluator (100% H1-compliant: reads NoteSummary only!).
 * 2. OfflineQrNoteCodec (DEFLATE + Base64Url + CRC32 compact payload <= 2,200 chars).
 * 3. TrackersAndSparkEngine (Reading progress, Habit streaks, Random Spark serendipity).
 */

data class ParsedPowerQuery(
    val requiredTags: List<String> = emptyList(),
    val folderFilter: String? = null,
    val onlyPinned: Boolean = false,
    val onlyFavorites: Boolean = false,
    val onlyChecklists: Boolean = false,
    val onlyWithLinks: Boolean = false,
    val excludedTerms: List<String> = emptyList(),
    val exactPhrases: List<String> = emptyList(),
    val freeTerms: List<String> = emptyList(),
)

object PowerSearchQueryParser {
    private val tokenRegex = Regex(""""([^"]+)"|(\S+)""")

    fun parse(rawQuery: String): ParsedPowerQuery {
        val tags = mutableListOf<String>()
        var folder: String? = null
        var onlyPinned = false
        var onlyFav = false
        var onlyChecklist = false
        var onlyLinks = false
        val excluded = mutableListOf<String>()
        val phrases = mutableListOf<String>()
        val free = mutableListOf<String>()

        tokenRegex.findAll(rawQuery.trim()).forEach { m ->
            val quoted = m.groupValues[1]
            val token = m.groupValues[2]
            if (quoted.isNotBlank()) {
                phrases += quoted.lowercase()
                return@forEach
            }
            val lower = token.lowercase()
            when {
                lower.startsWith("tag:") -> {
                    val t = lower.removePrefix("tag:").removePrefix("#").trim()
                    if (t.isNotBlank()) tags += t
                }
                lower.startsWith("#") && lower.length > 1 -> {
                    tags += lower.removePrefix("#")
                }
                lower.startsWith("folder:") -> {
                    val f = lower.removePrefix("folder:").trim()
                    if (f.isNotBlank()) folder = f
                }
                lower == "is:pinned" || lower == "is:pin" -> onlyPinned = true
                lower == "is:fav" || lower == "is:favorite" -> onlyFav = true
                lower == "has:checklist" || lower == "has:tasks" -> onlyChecklist = true
                lower == "has:links" || lower == "has:backlinks" -> onlyLinks = true
                lower.startsWith("-") && lower.length > 1 -> excluded += lower.removePrefix("-")
                else -> free += lower
            }
        }
        return ParsedPowerQuery(
            requiredTags = tags.distinct(),
            folderFilter = folder,
            onlyPinned = onlyPinned,
            onlyFavorites = onlyFav,
            onlyChecklists = onlyChecklist,
            onlyWithLinks = onlyLinks,
            excludedTerms = excluded,
            exactPhrases = phrases,
            freeTerms = free,
        )
    }

    /**
     * Evaluates a power query purely against NoteSummary (H1 safe — zero disk body reads).
     */
    fun filterSummaries(
        summaries: List<NoteSummary>,
        rawQuery: String,
        folders: List<FolderItem> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        tags: List<com.moryjin.moriyumi.core.model.TagItem> = emptyList(),
    ): List<NoteSummary> {
        val visible = summaries.filter {
            !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        if (rawQuery.isBlank()) return visible
        val q = parse(rawQuery)
        val folderNameById = folders.associate { it.id to it.name.lowercase() }
        val tagNameById = tags.associate { it.id to it.name.trim().lowercase().removePrefix("#") }

        return visible.filter { note ->
            if (q.onlyPinned && !note.isPinned) return@filter false
            if (q.onlyFavorites && !note.isFavorite) return@filter false
            if (q.onlyChecklists && note.cachedChecklistTotal <= 0) return@filter false
            if (q.onlyWithLinks && note.cachedLinkCount <= 0) return@filter false

            if (q.folderFilter != null) {
                val fName = note.folderId?.let { folderNameById[it] }.orEmpty()
                if (!fName.contains(q.folderFilter)) return@filter false
            }

            if (q.requiredTags.isNotEmpty()) {
                val noteTags = buildSet {
                    note.cachedInlineTags.forEach { add(it.lowercase().removePrefix("#")) }
                    note.tagIds.forEach { id -> tagNameById[id]?.takeIf { it.isNotEmpty() }?.let(::add) }
                }
                if (!q.requiredTags.all { req -> noteTags.any { it.contains(req) } }) return@filter false
            }

            val haystack = if (note.isSecretLocked) {
                note.displayTitle.lowercase()
            } else {
                "${note.title}\n${note.excerpt}".lowercase()
            }

            if (q.excludedTerms.any { haystack.contains(it) }) return@filter false
            if (!q.exactPhrases.all { haystack.contains(it) }) return@filter false
            if (!q.freeTerms.all { haystack.contains(it) }) return@filter false
            true
        }
    }

    fun evaluateSmartFolder(
        rule: SmartFolderRule,
        summaries: List<NoteSummary>,
        nowMs: Long = System.currentTimeMillis(),
        tags: List<com.moryjin.moriyumi.core.model.TagItem> = emptyList(),
    ): List<NoteSummary> {
        val tagNameById = tags.associate { it.id to it.name.trim().lowercase().removePrefix("#") }
        return summaries.filter { note ->
            if (note.isSecretLocked) return@filter false
            if ((note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) return@filter false
            if (rule.onlyPinned && !note.isPinned) return@filter false
            if (rule.onlyFavorites && !note.isFavorite) return@filter false
            if (rule.onlyWithChecklists && note.cachedChecklistTotal <= 0) return@filter false
            if (rule.onlyWithLinks && note.cachedLinkCount <= 0) return@filter false
            val reqColor = rule.requiredColorHex
            if (!reqColor.isNullOrBlank() &&
                !note.colorHex.equals(reqColor, ignoreCase = true)
            ) return@filter false
            val reqTagRaw = rule.requiredTag
            if (!reqTagRaw.isNullOrBlank()) {
                val req = reqTagRaw.lowercase().removePrefix("#")
                val hasTag = note.cachedInlineTags.any { it.lowercase().removePrefix("#") == req } ||
                    note.tagIds.any { id -> tagNameById[id] == req }
                if (!hasTag) return@filter false
            }
            if (rule.textQuery.isNotBlank()) {
                val hay = if (note.isSecretLocked) note.displayTitle else "${note.title} ${note.excerpt}"
                if (!hay.contains(rule.textQuery, ignoreCase = true)) return@filter false
            }
            true
        }
    }
}

/**
 * Offline QR Sharing codec: compresses title + body via DEFLATE + Base64Url + CRC32 checksum.
 * Payload format: `VQ1:<8-hex-crc>:<base64url>` capped at 2,200 characters for reliable QR scanning.
 */
data class QrNotePayload(
    val title: String,
    val content: String,
    val truncated: Boolean = false,
)

object OfflineQrNoteCodec {
    private const val PREFIX = "VQ1:"
    const val MAX_QR_CHARS = 2_200

    fun encode(title: String, content: String): Result<String> {
        val cleanTitle = title.replace("\n", " ").trim().take(120)
        var candidateBody = content.trim()
        var wasTruncated = false

        while (true) {
            val rawPayload = buildString {
                append(if (wasTruncated) "T|" else "F|")
                append(cleanTitle)
                append('\u001E')
                append(candidateBody)
            }.toByteArray(Charsets.UTF_8)

            val deflated = deflate(rawPayload)
            val crcHex = crc32Hex(deflated)
            val b64 = VaelithApi24Compat.encodeBase64UrlNoPadding(deflated)
            val full = "$PREFIX$crcHex:$b64"
            if (full.length <= MAX_QR_CHARS) {
                return Result.success(full)
            }
            if (candidateBody.length <= 40) {
                return Result.failure(IllegalArgumentException("النص كبير جداً حتى بعد الضغط."))
            }
            wasTruncated = true
            var nextLen = (candidateBody.length * 0.72).toInt().coerceAtLeast(1)
            if (nextLen < candidateBody.length && Character.isHighSurrogate(candidateBody[nextLen - 1])) {
                nextLen -= 1
            }
            candidateBody = candidateBody.take(nextLen.coerceAtLeast(1))
        }
    }

    fun decode(qrText: String): Result<QrNotePayload> {
        val trimmed = qrText.trim()
        if (trimmed.length > MAX_QR_CHARS * 2) {
            return Result.failure(IllegalArgumentException("حجم رمز QR يتجاوز الحد الآمن."))
        }
        if (!trimmed.startsWith(PREFIX)) {
            return Result.failure(IllegalArgumentException("هذا الرمز ليس رمز VÆLITH QR صالحاً."))
        }
        val rest = trimmed.removePrefix(PREFIX)
        val colon = rest.indexOf(':')
        if (colon != 8) {
            return Result.failure(IllegalArgumentException("ترويسة التحقق في رمز QR غير صالحة."))
        }
        val expectedCrc = rest.substring(0, 8)
        val b64 = rest.substring(9)
        val compressed = runCatching { VaelithApi24Compat.decodeBase64Url(b64) }.getOrElse {
            return Result.failure(IllegalArgumentException("فشل فك ترميز رمز QR."))
        }
        val actualCrc = crc32Hex(compressed)
        if (!actualCrc.equals(expectedCrc, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("رمز QR تالف أو تم تعديله (فشل فحص السلامة)."))
        }
        val inflated = runCatching { inflateBounded(compressed, maxBytes = 64 * 1024) }.getOrElse {
            return Result.failure(IllegalArgumentException("فشل فك ضغط محتوى رمز QR."))
        }
        val text = inflated.toString(Charsets.UTF_8)
        val truncated = text.startsWith("T|")
        val stripped = if (text.startsWith("T|") || text.startsWith("F|")) text.drop(2) else text
        val sep = stripped.indexOf('\u001E')
        if (sep < 0) return Result.failure(IllegalArgumentException("بنية محتوى QR غير مكتملة."))
        return Result.success(
            QrNotePayload(
                title = stripped.substring(0, sep),
                content = stripped.substring(sep + 1),
                truncated = truncated,
            ),
        )
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateBounded(input: ByteArray, maxBytes: Int): ByteArray {
        val inflater = Inflater()
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count == 0) {
                    require(inflater.finished()) { "Invalid or truncated QR compressed stream" }
                    break
                }
                total += count
                require(total <= maxBytes) { "QR payload exceeded safe inflation limit" }
                out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }

    private fun crc32Hex(bytes: ByteArray): String {
        val crc = CRC32()
        crc.update(bytes)
        return crc.value.toString(16).padStart(8, '0')
    }
}

/**
 * Reading Tracker, Habit Streaks & Random Spark Serendipity Engine.
 */
data class ReadingSummaryStats(
    val totalBooks: Int,
    val finishedBooks: Int,
    val readingBooks: Int,
    val totalPagesRead: Int,
    val averageCompletionPercent: Int,
)

object TrackersAndSparkEngine {
    fun summarizeReading(books: List<ReadingBookTrackerItem>): ReadingSummaryStats {
        if (books.isEmpty()) return ReadingSummaryStats(0, 0, 0, 0, 0)
        val finished = books.count { it.status.equals("FINISHED", ignoreCase = true) || it.progressRatio >= 1f }
        val reading = books.count { it.status.equals("READING", ignoreCase = true) && it.progressRatio < 1f }
        val pagesRead = books.sumOf { it.currentPage.coerceAtLeast(0) }
        val avgPct = (books.map { it.progressRatio }.average() * 100.0).toInt().coerceIn(0, 100)
        return ReadingSummaryStats(
            totalBooks = books.size,
            finishedBooks = finished,
            readingBooks = reading,
            totalPagesRead = pagesRead,
            averageCompletionPercent = avgPct,
        )
    }

    /**
     * Computes consecutive daily streak up to [todayKey] (`YYYY-MM-DD`).
     */
    fun computeHabitStreak(habit: HabitTrackerItem, todayKey: String): Int {
        val cursor = VaelithApi24Compat.parseIsoDateKeyUtc(todayKey) ?: return 0
        val completed = habit.completedDateKeys.toSet()
        if (todayKey !in completed) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (VaelithApi24Compat.formatIsoDateKeyUtc(cursor) in completed) {
            streak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
            if (streak > 3650) break
        }
        return streak
    }

    /**
     * Picks a non-secret, non-empty random note for "Random Spark" serendipity recall.
     */
    fun pickRandomSpark(summaries: List<NoteSummary>, seed: Long = System.currentTimeMillis(), nowMs: Long = System.currentTimeMillis()): NoteSummary? {
        val eligible = summaries.filter {
            !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                (it.title.isNotBlank() || it.excerpt.isNotBlank())
        }
        if (eligible.isEmpty()) return null
        return eligible[Random(seed).nextInt(eligible.size)]
    }
}
