package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import com.moryjin.moriyumi.core.model.AudioTimestampMarker
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.FlashcardGrade
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.SolarPlanetDef
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.moriyumi.core.model.TocHeading
import com.moryjin.moriyumi.core.model.WorldCountry
import com.moryjin.moriyumi.core.model.WorldCountryDirectory
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.UUID
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * ColorNote-grade interactive checklist engine with auto-sorting completed items to the bottom.
 */
object ChecklistEngine {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun addItem(items: List<ChecklistItem>, text: String): List<ChecklistItem> {
        val clean = text.trim()
        if (clean.isEmpty()) return items
        val next = items + ChecklistItem(
            id = UUID.randomUUID().toString(),
            text = clean,
            isDone = false,
            sortOrder = items.size,
        )
        return normalizeOrder(next)
    }

    fun toggleItem(items: List<ChecklistItem>, id: String): List<ChecklistItem> {
        val toggled = items.map { if (it.id == id) it.copy(isDone = !it.isDone) else it }
        return normalizeOrder(toggled)
    }

    fun removeItem(items: List<ChecklistItem>, id: String): List<ChecklistItem> =
        normalizeOrder(items.filterNot { it.id == id })

    fun moveItem(items: List<ChecklistItem>, id: String, delta: Int): List<ChecklistItem> {
        val list = items.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return items
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (target == idx) return items
        val moved = list.removeAt(idx)
        list.add(target, moved)
        return list.mapIndexed { i, item -> item.copy(sortOrder = i) }
    }

    fun clearCompleted(items: List<ChecklistItem>): List<ChecklistItem> =
        normalizeOrder(items.filterNot { it.isDone })

    fun progress(items: List<ChecklistItem>): Pair<Int, Int> =
        items.count { it.isDone } to items.size

    fun isFullyCompleted(items: List<ChecklistItem>): Boolean =
        items.isNotEmpty() && items.all { it.isDone }

    fun decodeSafe(rawJson: String?): List<ChecklistItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<ChecklistItem>>(rawJson) }.getOrDefault(emptyList())
    }

    fun encode(items: List<ChecklistItem>): String = json.encodeToString(items)

    private fun normalizeOrder(items: List<ChecklistItem>): List<ChecklistItem> {
        val pending = items.filterNot { it.isDone }
        val done = items.filter { it.isDone }
        return (pending + done).mapIndexed { i, item -> item.copy(sortOrder = i) }
    }
}

/**
 * Jnotes-grade normalized (0..1) vector ink & Study Tape engine shared between
 * Ink Notebook Studio and PDF Annotation layers.
 */
object InkNotebookEngine {
    fun ensurePage(notebook: InkNotebook, pageIndex: Int): InkNotebook {
        val safeIdx = pageIndex.coerceAtLeast(0)
        if (notebook.pages.any { it.pageIndex == safeIdx }) return notebook
        val updatedPages = (notebook.pages + InkPage(pageIndex = safeIdx)).sortedBy { it.pageIndex }
        return notebook.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())
    }

    fun addNewPage(notebook: InkNotebook): Pair<InkNotebook, Int> {
        val nextIdx = (notebook.pages.maxOfOrNull { it.pageIndex } ?: -1) + 1
        val updated = ensurePage(notebook, nextIdx).copy(lastPageIndex = nextIdx)
        return updated to nextIdx
    }

    fun appendStroke(notebook: InkNotebook, pageIndex: Int, stroke: InkStroke): InkNotebook {
        if (stroke.points.isEmpty()) return notebook
        val ensured = ensurePage(notebook, pageIndex)
        val clampedStroke = stroke.copy(
            points = stroke.points.map { pt ->
                pt.copy(x = pt.x.coerceIn(0f, 1f), y = pt.y.coerceIn(0f, 1f), pressure = pt.pressure.coerceIn(0.2f, 2f))
            },
        )
        val pages = ensured.pages.map { page ->
            if (page.pageIndex == pageIndex) page.copy(strokes = page.strokes + clampedStroke) else page
        }
        return ensured.copy(pages = pages, lastPageIndex = pageIndex, updatedAtMs = System.currentTimeMillis())
    }

    fun undoLastStroke(notebook: InkNotebook, pageIndex: Int): InkNotebook {
        val pages = notebook.pages.map { page ->
            if (page.pageIndex == pageIndex && page.strokes.isNotEmpty()) {
                page.copy(strokes = page.strokes.dropLast(1))
            } else page
        }
        return notebook.copy(pages = pages, updatedAtMs = System.currentTimeMillis())
    }

    private fun pointToSegmentDistSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float,
    ): Float {
        val abx = bx - ax
        val aby = by - ay
        val abLenSq = abx * abx + aby * aby
        if (abLenSq <= 1e-10f) {
            val dx = px - ax
            val dy = py - ay
            return dx * dx + dy * dy
        }
        val t = (((px - ax) * abx + (py - ay) * aby) / abLenSq).coerceIn(0f, 1f)
        val cx = ax + t * abx
        val cy = ay + t * aby
        val dx = px - cx
        val dy = py - cy
        return dx * dx + dy * dy
    }

    fun eraseStrokesNear(notebook: InkNotebook, pageIndex: Int, nx: Float, ny: Float, radius: Float = 0.032f): InkNotebook {
        val rSq = radius * radius
        var changed = false
        val pages = notebook.pages.map { page ->
            if (page.pageIndex == pageIndex) {
                val remaining = page.strokes.filterNot { stroke ->
                    val pts = stroke.points
                    when {
                        pts.isEmpty() -> false
                        pts.size == 1 -> {
                            val dx = pts[0].x - nx
                            val dy = pts[0].y - ny
                            dx * dx + dy * dy <= rSq
                        }
                        else -> {
                            var hit = false
                            for (i in 0 until pts.lastIndex) {
                                if (pointToSegmentDistSq(nx, ny, pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y) <= rSq) {
                                    hit = true
                                    break
                                }
                            }
                            hit
                        }
                    }
                }
                if (remaining.size != page.strokes.size) {
                    changed = true
                    page.copy(strokes = remaining)
                } else {
                    page
                }
            } else page
        }
        if (!changed) return notebook
        return notebook.copy(pages = pages, updatedAtMs = System.currentTimeMillis())
    }

    fun addStudyTape(notebook: InkNotebook, pageIndex: Int, strip: StudyTapeStrip): InkNotebook {
        val ensured = ensurePage(notebook, pageIndex)
        val safeStrip = strip.copy(
            x = strip.x.coerceIn(0f, 0.96f),
            y = strip.y.coerceIn(0f, 0.96f),
            width = strip.width.coerceIn(0.05f, 1f),
            height = strip.height.coerceIn(0.025f, 0.5f),
        )
        val pages = ensured.pages.map { page ->
            if (page.pageIndex == pageIndex) page.copy(studyTapes = page.studyTapes + safeStrip) else page
        }
        return ensured.copy(pages = pages, updatedAtMs = System.currentTimeMillis())
    }

    fun toggleStudyTapeAt(notebook: InkNotebook, pageIndex: Int, nx: Float, ny: Float): InkNotebook {
        val pages = notebook.pages.map { page ->
            if (page.pageIndex == pageIndex) {
                val targetId = page.studyTapes.lastOrNull { s ->
                    nx in s.x..(s.x + s.width) && ny in s.y..(s.y + s.height)
                }?.id
                if (targetId == null) page
                else page.copy(
                    studyTapes = page.studyTapes.map { s ->
                        if (s.id == targetId) s.copy(isRevealed = !s.isRevealed) else s
                    },
                )
            } else page
        }
        return notebook.copy(pages = pages, updatedAtMs = System.currentTimeMillis())
    }

    fun removeStudyTape(notebook: InkNotebook, pageIndex: Int, stripId: String): InkNotebook {
        val pages = notebook.pages.map { page ->
            if (page.pageIndex == pageIndex) page.copy(studyTapes = page.studyTapes.filterNot { it.id == stripId })
            else page
        }
        return notebook.copy(pages = pages, updatedAtMs = System.currentTimeMillis())
    }

    fun toggleBookmark(notebook: InkNotebook, pageIndex: Int): InkNotebook {
        val set = notebook.bookmarkedPages.toMutableSet()
        if (!set.add(pageIndex)) set.remove(pageIndex)
        return notebook.copy(bookmarkedPages = set.sorted(), updatedAtMs = System.currentTimeMillis())
    }
}

/**
 * RemNote/Anki-style SuperMemo-2 (SM-2) Spaced Repetition Flashcards Engine.
 * Extracts "Question :: Answer" lines from any note automatically while preserving review history.
 */
object FlashcardSm2Engine {
    private const val DAY_MS: Long = 86_400_000L
    private const val REQUEUE_DELAY_MS: Long = 60_000L

    private fun isCodeIdentifierChar(ch: Char): Boolean =
        ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '_' || ch == ':'

    fun extractFromNote(
        noteId: String,
        content: String,
        existingForNote: List<FlashcardItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<FlashcardItem> {
        val existingByKey = existingForNote.associateBy { "${it.front.trim()}::${it.back.trim()}" }
        val result = mutableListOf<FlashcardItem>()
        var inCodeFence = false
        content.lineSequence().forEach { rawLine ->
            val stripped = rawLine.trimStart()
            if (stripped.startsWith("```") || stripped.startsWith("~~~")) {
                inCodeFence = !inCodeFence
                return@forEach
            }
            if (inCodeFence) return@forEach
            val trimmed = rawLine.trim().trimStart('-', '*', '•', ' ')
            // Prefer spaced ` :: ` separator to avoid matching C++/Rust/Kotlin `Foo::bar`, CSS `::before`, or IPv6 `::`
            val spacedIdx = trimmed.indexOf(" :: ")
            val sepIdx = if (spacedIdx > 0) {
                spacedIdx + 1
            } else {
                val rawIdx = trimmed.indexOf("::")
                if (rawIdx > 0 && rawIdx < trimmed.length - 2) {
                    val before = trimmed[rawIdx - 1]
                    val after = trimmed[rawIdx + 2]
                    val looksLikeCode = isCodeIdentifierChar(before) && isCodeIdentifierChar(after)
                    val looksLikeCssPseudo = before.isWhitespace() && isCodeIdentifierChar(after)
                    if (looksLikeCode || looksLikeCssPseudo) -1 else rawIdx
                } else -1
            }
            if (sepIdx > 0 && sepIdx < trimmed.length - 2) {
                val front = trimmed.substring(0, sepIdx).trim()
                val back = trimmed.substring(sepIdx + 2).trim()
                if (front.isNotEmpty() && back.isNotEmpty()) {
                    val key = "$front::$back"
                    val prev = existingByKey[key]
                    result += prev ?: FlashcardItem(
                        id = UUID.randomUUID().toString(),
                        noteId = noteId,
                        front = front,
                        back = back,
                        nextReviewAtMs = nowMs,
                        createdAtMs = nowMs,
                    )
                }
            }
        }
        return result.distinctBy { "${it.front}::${it.back}" }
    }

    fun review(card: FlashcardItem, grade: FlashcardGrade, nowMs: Long = System.currentTimeMillis()): FlashcardItem {
        val q = grade.quality
        val newEase = max(1.3, card.easeFactor + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
        if (q < 3) {
            return card.copy(
                repetitions = 0,
                intervalDays = 0,
                easeFactor = newEase,
                lastReviewedAtMs = nowMs,
                nextReviewAtMs = nowMs + REQUEUE_DELAY_MS,
            )
        }
        val reps = card.repetitions + 1
        val interval = when (reps) {
            1 -> when (grade) {
                FlashcardGrade.HARD -> 1
                FlashcardGrade.GOOD -> 2
                FlashcardGrade.EASY -> 4
                else -> 1
            }
            2 -> when (grade) {
                FlashcardGrade.HARD -> 4
                FlashcardGrade.GOOD -> 6
                FlashcardGrade.EASY -> 9
                else -> 6
            }
            else -> {
                val base = card.intervalDays.coerceAtLeast(1)
                val mult = when (grade) {
                    FlashcardGrade.HARD -> 1.2
                    FlashcardGrade.EASY -> newEase * 1.3
                    else -> newEase
                }
                (base * mult).toInt().coerceAtLeast(base + 1)
            }
        }
        return card.copy(
            repetitions = reps,
            intervalDays = interval,
            easeFactor = newEase,
            lastReviewedAtMs = nowMs,
            nextReviewAtMs = nowMs + interval * DAY_MS,
        )
    }

    fun dueCards(cards: List<FlashcardItem>, nowMs: Long = System.currentTimeMillis()): List<FlashcardItem> =
        cards.filter { it.nextReviewAtMs <= nowMs }.sortedBy { it.nextReviewAtMs }
}

/**
 * Synced Audio Timestamp Marker Engine (`[⏱ MM:SS]`).
 */
object AudioMarkerParser {
    private val MARKER_REGEX = Regex("""\[⏱\s*(\d{1,3}):(\d{2})\]""")

    fun formatTag(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val mm = safe / 60
        val ss = safe % 60
        return String.format(java.util.Locale.US, "[⏱ %02d:%02d]", mm, ss)
    }

    fun extractMarkers(content: String): List<AudioTimestampMarker> =
        MARKER_REGEX.findAll(content).map { m ->
            val mm = m.groupValues[1].toIntOrNull() ?: 0
            val ss = m.groupValues[2].toIntOrNull() ?: 0
            AudioTimestampMarker(
                rawTag = m.value,
                seconds = mm * 60 + ss,
                startIndex = m.range.first,
            )
        }.toList()

    fun appendMarker(content: String, seconds: Int): String {
        val tag = formatTag(seconds)
        return if (content.isBlank()) "$tag " else "$content\n$tag "
    }
}

data class CollapsibleSectionBlock(
    val title: String,
    val body: String,
    val level: Int,
)

/**
 * Auto TOC, Nested Hierarchical Tags (`#جامعة/فيزياء/فصل1`), Collapsible Sections,
 * Visual Markdown Table Builder, and Bionic Reading word anchor splitter.
 */
object NoteTextPowerEngine {
    private val NESTED_TAG_REGEX = Regex("""(?<![\p{L}\p{N}_#])#([\p{L}\p{N}_-]+(?:/[\p{L}\p{N}_-]+)*)""")

    private fun isHexColorToken(tag: String): Boolean {
        if (tag.contains('/')) return false
        if (tag.length != 3 && tag.length != 6 && tag.length != 8) return false
        return tag.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }

    fun extractTocHeadings(content: String): List<TocHeading> {
        val headings = mutableListOf<TocHeading>()
        var offset = 0
        var lineIdx = 0
        var inCodeFence = false
        val n = content.length
        while (offset <= n) {
            var lineEnd = offset
            while (lineEnd < n && content[lineEnd] != '\n' && content[lineEnd] != '\r') {
                lineEnd++
            }
            val line = content.substring(offset, lineEnd)
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCodeFence = !inCodeFence
            } else if (!inCodeFence) {
                val hashes = trimmed.takeWhile { it == '#' }.length
                if (hashes in 1..6 && trimmed.length > hashes && trimmed[hashes] == ' ') {
                    val title = trimmed.substring(hashes + 1).trim()
                    if (title.isNotEmpty()) {
                        headings += TocHeading(level = hashes, title = title, lineIndex = lineIdx, charOffset = offset)
                    }
                }
            }
            if (lineEnd >= n) break
            offset = if (content[lineEnd] == '\r' && lineEnd + 1 < n && content[lineEnd + 1] == '\n') {
                lineEnd + 2
            } else {
                lineEnd + 1
            }
            lineIdx++
        }
        return headings
    }

    fun extractNestedTags(content: String): List<String> =
        NESTED_TAG_REGEX.findAll(content)
            .map { it.groupValues[1] }
            .filter { tag -> tag.any { !it.isDigit() } && !isHexColorToken(tag) }
            .distinct()
            .toList()

    fun groupNestedTagsByRoot(tags: List<String>): Map<String, List<String>> =
        tags.groupBy { it.substringBefore('/') }

    fun splitCollapsibleSections(content: String): List<CollapsibleSectionBlock> {
        val blocks = mutableListOf<CollapsibleSectionBlock>()
        var currentTitle = ""
        var currentLevel = 0
        val currentBody = StringBuilder()
        var inCodeFence = false

        fun flush() {
            val bodyStr = currentBody.toString().trim()
            if (currentTitle.isNotEmpty() || bodyStr.isNotEmpty()) {
                blocks += CollapsibleSectionBlock(
                    title = currentTitle.ifBlank { tr("المقدمة") },
                    body = bodyStr,
                    level = currentLevel,
                )
            }
            currentBody.clear()
        }

        content.lines().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                inCodeFence = !inCodeFence
                currentBody.appendLine(line)
                return@forEach
            }
            val hashes = if (!inCodeFence) trimmed.takeWhile { it == '#' }.length else 0
            if (hashes in 1..6 && trimmed.length > hashes && trimmed[hashes] == ' ') {
                flush()
                currentTitle = trimmed.substring(hashes + 1).trim()
                currentLevel = hashes
            } else {
                currentBody.appendLine(line)
            }
        }
        flush()
        return blocks
    }

    private fun escapeTableCell(raw: String): String =
        raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').replace("|", "\\|").trim()

    fun buildMarkdownTable(headers: List<String>, rows: List<List<String>>): String {
        val safeHeaders = headers.map { escapeTableCell(it).ifBlank { tr("عمود") } }
        if (safeHeaders.isEmpty()) return ""
        val sb = StringBuilder()
        sb.appendLine("| " + safeHeaders.joinToString(" | ") + " |")
        sb.appendLine("| " + safeHeaders.joinToString(" | ") { "---" } + " |")
        rows.forEach { row ->
            val padded = safeHeaders.indices.map { i -> escapeTableCell(row.getOrNull(i).orEmpty()) }
            sb.appendLine("| " + padded.joinToString(" | ") + " |")
        }
        return sb.toString().trimEnd()
    }

    fun isCursiveScript(word: String): Boolean = word.any { ch ->
        ch in '\u0600'..'\u06FF' ||
            ch in '\u0750'..'\u077F' ||
            ch in '\u08A0'..'\u08FF' ||
            ch in '\uFB50'..'\uFDFF' ||
            ch in '\uFE70'..'\uFEFF'
    }

    /**
     * Returns a grapheme-cluster-safe UTF-16 range `[start, endExclusive)` inside [token] to emphasize
     * for non-cursive scripts (Latin/Cyrillic/Greek). Returns `null` for Arabic/cursive tokens so
     * HarfBuzz cursive joining, `لا` ligatures, and diacritics (Harakaat) are never broken mid-word.
     */
    fun bionicSplitRange(token: String): IntRange? {
        if (token.isEmpty() || isCursiveScript(token)) return null
        val bi = java.text.BreakIterator.getCharacterInstance()
        bi.setText(token)
        val boundaries = mutableListOf<Int>()
        var start = bi.first()
        var end = bi.next()
        while (end != java.text.BreakIterator.DONE) {
            boundaries.add(start)
            start = end
            end = bi.next()
        }
        boundaries.add(token.length)
        val clusterCount = (boundaries.size - 1).coerceAtLeast(0)
        if (clusterCount == 0) return null

        // Skip leading punctuation / Markdown markers (e.g. `**`, `(`, `«`)
        var firstLetterCluster = 0
        while (firstLetterCluster < clusterCount) {
            val cp = token.codePointAt(boundaries[firstLetterCluster])
            if (Character.isLetterOrDigit(cp)) break
            firstLetterCluster++
        }
        if (firstLetterCluster >= clusterCount) return null

        var lastLetterCluster = clusterCount - 1
        while (lastLetterCluster > firstLetterCluster) {
            val cp = token.codePointAt(boundaries[lastLetterCluster])
            if (Character.isLetterOrDigit(cp)) break
            lastLetterCluster--
        }
        val letterClusters = (lastLetterCluster - firstLetterCluster) + 1
        val anchorClusters = when {
            letterClusters <= 1 -> 1
            letterClusters <= 3 -> 1
            letterClusters <= 5 -> 2
            letterClusters <= 8 -> 3
            else -> (letterClusters * 0.42f).toInt().coerceAtLeast(3)
        }.coerceAtMost(letterClusters)

        val startUtf16 = boundaries[firstLetterCluster]
        val endUtf16 = boundaries[firstLetterCluster + anchorClusters]
        return if (endUtf16 > startUtf16) startUtf16 until endUtf16 else null
    }

    fun bionicAnchorLength(word: String): Int {
        if (word.isEmpty() || isCursiveScript(word)) return 0
        val range = bionicSplitRange(word) ?: return 0
        return range.last + 1
    }
}

/**
 * Longform Manuscript Compiler (Scrivener / Obsidian Longform style):
 * Compiles a Folder or Idea Tree into one cohesive formatted book with automatic Table of Contents.
 */
object BookCompilerEngine {
    fun compileToMarkdown(bookTitle: String, authorName: String, chapters: List<NoteItem>): String {
        val cleanTitle = bookTitle.trim().ifBlank { tr("مخطوطة فاليث") }
        val sb = StringBuilder()
        sb.appendLine("# $cleanTitle")
        if (authorName.isNotBlank()) {
            sb.appendLine(trf("> تأليف: %1\$s", authorName))
        }
        sb.appendLine()
        sb.appendLine(tr("## فهرس الفصول"))
        chapters.forEachIndexed { idx, note ->
            val chTitle = note.title.trim().ifBlank { trf("الفصل %1\$s", idx + 1) }
            sb.appendLine(trf("%1\$s. %2\$s (%3\$s كلمة)", idx + 1, chTitle, note.wordCount))
        }
        sb.appendLine()
        sb.appendLine("---")
        chapters.forEachIndexed { idx, note ->
            val chTitle = note.title.trim().ifBlank { trf("الفصل %1\$s", idx + 1) }
            sb.appendLine()
            sb.appendLine(trf("## الفصل %1\$s: %2\$s", idx + 1, chTitle))
            sb.appendLine()
            val trimmedBody = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(note.content).trim()
            if (trimmedBody.isNotEmpty()) {
                sb.appendLine(trimmedBody)
            }
            if (note.checklistItems.isNotEmpty()) {
                if (trimmedBody.isNotEmpty()) sb.appendLine()
                note.checklistItems.forEach { item ->
                    sb.appendLine("${if (item.isDone) "- [x]" else "- [ ]"} ${item.text.trim()}")
                }
            }
            sb.appendLine()
        }
        return sb.toString().trim()
    }
}

data class OrbitPoint2D(val x: Float, val y: Float)
data class MoonOrbit3D(val dx: Float, val dy: Float, val dz: Float)
data class GeoPoint(val latDeg: Float, val lonDeg: Float)
data class JournalHeatmapCell(val dateKey: String, val words: Int, val level: Int)

/**
 * Kepler Orbital Physics, 3D Moon Sub-Orbits, Great-Circle SLERP + Van Wijk Altitude Curve,
 * Country Search & Cross-Country WikiLink Arcs.
 */
object SolarWorldKeplerEngine {
    private const val DEG_TO_RAD = (PI / 180.0)
    private const val RAD_TO_DEG = (180.0 / PI)

    fun planetPosition2D(
        planet: SolarPlanetDef,
        elapsedSec: Float,
        maxOrbitRadiusPx: Float,
        tiltYFactor: Float = 0.46f,
    ): OrbitPoint2D {
        if (planet.isSun || planet.orbitDistance <= 0.01f) return OrbitPoint2D(0f, 0f)
        val angle = planet.initialAngleRad + elapsedSec * planet.keplerAngularSpeed
        val a = planet.orbitDistance * maxOrbitRadiusPx
        val b = a * sqrt((1f - planet.eccentricity * planet.eccentricity).coerceIn(0.3f, 1f))
        val focalShift = a * planet.eccentricity * 0.45f
        val x = (cos(angle.toDouble()) * a - focalShift).toFloat()
        val y = (sin(angle.toDouble()) * b * tiltYFactor).toFloat()
        return OrbitPoint2D(x, y)
    }

    fun moonPosition3D(moon: SolarMoonDef, elapsedSec: Float, hostRadiusPx: Float): MoonOrbit3D {
        val angle = moon.phaseOffsetRad + elapsedSec * moon.speedFactor
        val r = hostRadiusPx * moon.orbitRadiusFactor
        val dx = (cos(angle.toDouble()) * r).toFloat()
        val dz = (sin(angle.toDouble()) * r).toFloat()
        val dy = (sin(angle.toDouble()) * r * 0.28).toFloat()
        return MoonOrbit3D(dx = dx, dy = dy, dz = dz)
    }

    fun searchCountries(query: String): List<WorldCountry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return WorldCountryDirectory.COUNTRIES
        return WorldCountryDirectory.COUNTRIES.filter { c ->
            tr(c.nameAr).lowercase().contains(q) || c.code.lowercase().contains(q)
        }
    }

    private fun isPublicCosmosNote(note: NoteItem, nowMs: Long): Boolean =
        !note.isTrashed &&
            !note.isSecretLocked &&
            !note.isLockedContentUnavailable &&
            (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs

    fun groupNoteCountsByPlanet(notes: List<NoteItem>, nowMs: Long = System.currentTimeMillis()): Map<String, Int> =
        notes.filter { isPublicCosmosNote(it, nowMs) }
            .groupingBy { it.planetId.ifBlank { DefaultSolarSystem.EARTH_ID } }
            .eachCount()

    fun groupNoteCountsByMoon(
        notes: List<NoteItem>,
        planetId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Map<String, Int> =
        notes.filter { isPublicCosmosNote(it, nowMs) && it.planetId == planetId && !it.moonId.isNullOrBlank() }
            .groupingBy { it.moonId.orEmpty() }
            .eachCount()

    fun groupNotesByCountry(notes: List<NoteItem>, nowMs: Long = System.currentTimeMillis()): Map<String, List<NoteItem>> =
        notes.filter { isPublicCosmosNote(it, nowMs) && !it.countryCode.isNullOrBlank() }
            .groupBy { it.countryCode.orEmpty().uppercase() }

    /**
     * Resolves an Earth note's geographic coordinates without exposing any country names in UI.
     * Explicit geoLat/geoLon take precedence; legacy countryCode notes fall back silently to
     * their stored coordinate center so upgraded vaults keep every Earth pin intact.
     */
    fun resolveEarthCoordinates(note: NoteItem): GeoPoint? {
        val lat = note.geoLat
        val lon = note.geoLon
        if (lat != null && lon != null) return GeoPoint(latDeg = lat, lonDeg = lon)
        val legacy = WorldCountryDirectory.byCode(note.countryCode) ?: return null
        return GeoPoint(latDeg = legacy.latDeg, lonDeg = legacy.lonDeg)
    }

    /**
     * Finds coordinate-based orbital arcs between [[WikiLink]]-connected notes placed on Earth.
     */
    fun computeEarthNoteArcs(notes: List<NoteItem>, nowMs: Long = System.currentTimeMillis()): List<Pair<GeoPoint, GeoPoint>> {
        val active = notes.filter {
            !it.isTrashed &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                it.planetId == DefaultSolarSystem.EARTH_ID &&
                it.moonId == null
        }
        val byTitle = active.associateBy { it.title.trim().lowercase() }
        val arcs = mutableListOf<Pair<GeoPoint, GeoPoint>>()
        val seen = mutableSetOf<String>()
        val wikiRegex = Regex("""\[\[([^\]|]+)(?:\|[^\]]+)?\]\]""")

        active.forEach { src ->
            val srcPt = resolveEarthCoordinates(src) ?: return@forEach
            wikiRegex.findAll(src.content).forEach { m ->
                val targetNote = byTitle[m.groupValues[1].trim().lowercase()] ?: return@forEach
                if (targetNote.id == src.id) return@forEach
                val dstPt = resolveEarthCoordinates(targetNote) ?: return@forEach
                if (angularDistanceRad(srcPt.latDeg, srcPt.lonDeg, dstPt.latDeg, dstPt.lonDeg) > 0.02f) {
                    val key = listOf(src.id, targetNote.id).sorted().joinToString("-")
                    if (seen.add(key)) {
                        arcs += srcPt to dstPt
                    }
                }
            }
        }
        return arcs
    }

    /**
     * Finds pairs of distinct countries connected via [[WikiLinks]] between notes.
     */
    fun computeCrossCountryArcs(notes: List<NoteItem>, nowMs: Long = System.currentTimeMillis()): List<Pair<WorldCountry, WorldCountry>> {
        val active = notes.filter {
            !it.isTrashed &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val byTitle = active.associateBy { it.title.trim().lowercase() }
        val arcs = mutableListOf<Pair<WorldCountry, WorldCountry>>()
        val seen = mutableSetOf<String>()
        val wikiRegex = Regex("""\[\[([^\]|]+)(?:\|[^\]]+)?\]\]""")

        active.forEach { src ->
            val srcCountry = WorldCountryDirectory.byCode(src.countryCode) ?: return@forEach
            wikiRegex.findAll(src.content).forEach { m ->
                val targetNote = byTitle[m.groupValues[1].trim().lowercase()] ?: return@forEach
                val dstCountry = WorldCountryDirectory.byCode(targetNote.countryCode) ?: return@forEach
                if (srcCountry.code != dstCountry.code) {
                    val key = listOf(srcCountry.code, dstCountry.code).sorted().joinToString("-")
                    if (seen.add(key)) {
                        arcs += srcCountry to dstCountry
                    }
                }
            }
        }
        return arcs
    }

    /**
     * Great-Circle Spherical Linear Interpolation (SLERP) between two geographic coordinates.
     * Guarantees shortest path across the globe without antimeridian wrapping glitches.
     */
    fun greatCircleInterpolate(
        fromLatDeg: Float,
        fromLonDeg: Float,
        toLatDeg: Float,
        toLonDeg: Float,
        t: Float,
    ): GeoPoint {
        val clamped = t.coerceIn(0f, 1f).toDouble()
        val lat1 = fromLatDeg * DEG_TO_RAD
        val lon1 = fromLonDeg * DEG_TO_RAD
        val lat2 = toLatDeg * DEG_TO_RAD
        val lon2 = toLonDeg * DEG_TO_RAD

        val x1 = cos(lat1) * cos(lon1)
        val y1 = cos(lat1) * sin(lon1)
        val z1 = sin(lat1)

        val x2 = cos(lat2) * cos(lon2)
        val y2 = cos(lat2) * sin(lon2)
        val z2 = sin(lat2)

        val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
        val omega = acos(dot)
        if (omega < 1e-4) {
            return GeoPoint(
                latDeg = (fromLatDeg + (toLatDeg - fromLatDeg) * clamped).toFloat(),
                lonDeg = (fromLonDeg + (toLonDeg - fromLonDeg) * clamped).toFloat(),
            )
        }
        val sinOmega = sin(omega)
        if (kotlin.math.abs(sinOmega) < 1e-6) {
            // Antipodal guard: pick a deterministic orthogonal unit vector to trace a valid great circle
            var ox = -y1
            var oy = x1
            var oz = 0.0
            val oLen = hypot(ox, oy)
            if (oLen < 1e-6) {
                ox = 0.0; oy = -z1; oz = y1
            } else {
                ox /= oLen; oy /= oLen
            }
            val angle = clamped * PI
            val x = cos(angle) * x1 + sin(angle) * ox
            val y = cos(angle) * y1 + sin(angle) * oy
            val z = cos(angle) * z1 + sin(angle) * oz
            val lat = atan2(z, hypot(x, y)) * RAD_TO_DEG
            val lon = atan2(y, x) * RAD_TO_DEG
            return GeoPoint(lat.toFloat(), lon.toFloat())
        }
        val w1 = sin((1.0 - clamped) * omega) / sinOmega
        val w2 = sin(clamped * omega) / sinOmega

        val x = w1 * x1 + w2 * x2
        val y = w1 * y1 + w2 * y2
        val z = w1 * z1 + w2 * z2

        val lat = atan2(z, hypot(x, y)) * RAD_TO_DEG
        val lon = atan2(y, x) * RAD_TO_DEG
        return GeoPoint(lat.toFloat(), lon.toFloat())
    }

    /**
     * Angular distance in radians between two geographic points (0..PI).
     */
    fun angularDistanceRad(fromLatDeg: Float, fromLonDeg: Float, toLatDeg: Float, toLonDeg: Float): Float {
        val lat1 = fromLatDeg * DEG_TO_RAD
        val lon1 = fromLonDeg * DEG_TO_RAD
        val lat2 = toLatDeg * DEG_TO_RAD
        val lon2 = toLonDeg * DEG_TO_RAD
        val dot = (sin(lat1) * sin(lat2) + cos(lat1) * cos(lat2) * cos(lon2 - lon1)).coerceIn(-1.0, 1.0)
        return acos(dot).toFloat()
    }

    /**
     * Van Wijk & Nuij-inspired parabolic zoom-out altitude multiplier during globe flight:
     * short hops stay close; intercontinental flights lift smoothly up to reveal the globe curvature.
     */
    fun vanWijkAltitudeZoomFactor(distanceRad: Float, t: Float, baseZoom: Float = 1.08f): Float {
        val normalizedDist = (distanceRad / PI.toFloat()).coerceIn(0f, 1f)
        val liftDepth = (0.34f * normalizedDist).coerceIn(0.04f, 0.36f)
        val arc = sin(t.coerceIn(0f, 1f) * PI.toFloat())
        return (baseZoom - liftDepth * arc).coerceIn(0.68f, 1.5f)
    }
}

/**
 * On This Day memories + GitHub-style 12-week Writing Activity Heatmap.
 */
object JournalAnalyticsEngine {
    fun findOnThisDayMemories(notes: List<NoteItem>, nowMs: Long = System.currentTimeMillis()): List<NoteItem> {
        val today = Calendar.getInstance().apply { timeInMillis = nowMs }
        val curYear = today.get(Calendar.YEAR)
        val curMonth = today.get(Calendar.MONTH)
        val curDay = today.get(Calendar.DAY_OF_MONTH)

        return notes.filter { note ->
            if (note.isTrashed || note.isSecretLocked || (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) return@filter false
            val cal = Calendar.getInstance().apply { timeInMillis = note.createdAtMs }
            cal.get(Calendar.DAY_OF_MONTH) == curDay &&
                (cal.get(Calendar.YEAR) < curYear || cal.get(Calendar.MONTH) != curMonth)
        }.sortedByDescending { it.createdAtMs }
    }

    fun buildHeatmapCells(
        dailyWordsHistory: Map<String, Int>,
        dailyWordGoal: Int,
        todayMs: Long = System.currentTimeMillis(),
        daysCount: Int = 84,
    ): List<JournalHeatmapCell> {
        val goal = dailyWordGoal.coerceAtLeast(50)
        val cal = Calendar.getInstance().apply { timeInMillis = todayMs }
        cal.add(Calendar.DAY_OF_YEAR, -(daysCount - 1))
        val cells = mutableListOf<JournalHeatmapCell>()
        repeat(daysCount) {
            val key = String.format(
                java.util.Locale.US,
                "%04d-%02d-%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
            )
            val words = dailyWordsHistory[key] ?: 0
            val level = when {
                words <= 0 -> 0
                words < goal / 4 -> 1
                words < goal / 2 -> 2
                words < goal -> 3
                else -> 4
            }
            cells += JournalHeatmapCell(dateKey = key, words = words, level = level)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cells
    }
}
