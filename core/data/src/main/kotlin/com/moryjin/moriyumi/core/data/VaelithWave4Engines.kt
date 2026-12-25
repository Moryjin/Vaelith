package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.PersistentUndoEntry
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * VÆLITH 1.2 «NEON» — Wave W4 Shared Pure-Kotlin Engines.
 * 1. UniversalImporterEngine: Google Keep JSON, Obsidian MD (YAML frontmatter + #tags),
 *    Notion MD/CSV, plain .txt, and ZIP export archives with Zip-Slip & Zip-Bomb guards.
 * 2. PersistentUndoJournalEngine: Bounded 30-step crash-safe Undo/Redo journal.
 * 3. DecoyAndFolderLockPolicy: Decoy Vault PIN isolation & per-folder lock / widget redaction.
 */

data class UniversalImportResult(
    val sourceFormat: String,
    val notes: List<NoteItem>,
    val skippedFiles: Int = 0,
    val warnings: List<String> = emptyList(),
)

object UniversalImporterEngine {
    private const val MAX_ZIP_ENTRIES = 1_500
    private const val MAX_TOTAL_BYTES = 32L * 1024L * 1024L // 32 MB uncompressed cap
    private const val MAX_SINGLE_FILE_BYTES = 2 * 1024 * 1024 // 2 MB per note

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun importFile(fileName: String, bytes: ByteArray): UniversalImportResult =
        importFileInternal(fileName, bytes, allowZip = true)

    private fun importFileInternal(fileName: String, bytes: ByteArray, allowZip: Boolean): UniversalImportResult {
        if (bytes.size.toLong() > MAX_TOTAL_BYTES) {
            return UniversalImportResult("Too Large", emptyList(), 1, listOf("تم تجاوز الحد الأقصى لحجم الاستيراد (32 MB): $fileName"))
        }
        val lower = fileName.lowercase()
        val isZipMagic = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
        // Route .docx directly to MoriyumiDocxEngine BEFORE generic ZIP sniffing
        if (lower.endsWith(".docx")) {
            val docxRes = MoriyumiDocxEngine.importDocx(ByteArrayInputStream(bytes), fileName)
            return docxRes.fold(
                onSuccess = { doc ->
                    val now = System.currentTimeMillis()
                    UniversalImportResult(
                        sourceFormat = "Word (.docx)",
                        notes = listOf(
                            NoteItem(
                                id = UUID.randomUUID().toString(),
                                title = doc.title,
                                content = doc.content,
                                createdAtMs = now,
                                updatedAtMs = now,
                            ),
                        ),
                    )
                },
                onFailure = { err ->
                    UniversalImportResult("Word (.docx)", emptyList(), 1, listOf(err.message ?: "تعذر قراءة ملف Word: $fileName"))
                },
            )
        }
        if (lower.endsWith(".zip") || isZipMagic) {
            if (!allowZip) {
                return UniversalImportResult("Nested ZIP Rejected", emptyList(), 1, listOf("تم رفض أرشيف متداخل غير آمن: $fileName"))
            }
            return importZipBundle(bytes)
        }
        if (bytes.any { it == 0.toByte() }) {
            return UniversalImportResult("Binary Rejected", emptyList(), 1, listOf("تم تجاهل ملف ثنائي غير نصي: $fileName"))
        }
        val text = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF')
        val trimmedStart = text.trimStart()
        return when {
            lower.endsWith(".json") || (trimmedStart.startsWith("{") && (trimmedStart.contains("\"textContent\"") || trimmedStart.contains("\"listContent\""))) ->
                importGoogleKeepJson(fileName, text)
            lower.endsWith(".csv") -> importCsvTable(fileName, text)
            lower.endsWith(".md") || lower.endsWith(".markdown") ->
                importMarkdownNote(fileName, text)
            lower.endsWith(".html") || lower.endsWith(".htm") ||
                trimmedStart.startsWith("<!DOCTYPE html", ignoreCase = true) ||
                trimmedStart.startsWith("<html", ignoreCase = true) ->
                importHtmlNote(fileName, text)
            else -> importPlainTextNote(fileName, text)
        }
    }

    fun importGoogleKeepJson(fileName: String, jsonText: String): UniversalImportResult {
        val parsed = runCatching { lenientJson.parseToJsonElement(jsonText) }.getOrNull()
            ?: return UniversalImportResult("Keep JSON", emptyList(), 1, listOf("ملف JSON غير صالح: $fileName"))

        val notes = mutableListOf<NoteItem>()
        when (parsed) {
            is JsonObject -> parseSingleKeepObject(fileName, parsed)?.let(notes::add)
            is JsonArray -> {
                parsed.forEachIndexed { idx, el ->
                    (el as? JsonObject)?.let { parseSingleKeepObject("$fileName#$idx", it) }?.let(notes::add)
                }
            }
            else -> Unit
        }
        return UniversalImportResult(
            sourceFormat = "Google Keep JSON",
            notes = notes,
            skippedFiles = if (notes.isEmpty()) 1 else 0,
        )
    }

    private fun parseSingleKeepObject(fallbackName: String, obj: JsonObject): NoteItem? {
        // Reject arbitrary non-Keep JSON config files (e.g. Obsidian app.json / workspace.json)
        val hasKeepPayloadKey = obj.containsKey("textContent") || obj.containsKey("listContent")
        if (!hasKeepPayloadKey) return null
        val isTrashed = obj["isTrashed"]?.jsonPrimitive?.booleanOrNull == true
        if (isTrashed) return null
        val isArchived = obj["isArchived"]?.jsonPrimitive?.booleanOrNull == true
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            .ifBlank { fallbackName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.') }
        val textContent = obj["textContent"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val isPinned = obj["isPinned"]?.jsonPrimitive?.booleanOrNull == true
        val createdUsec = obj["createdTimestampUsec"]?.jsonPrimitive?.longOrNull
        val updatedUsec = obj["userEditedTimestampUsec"]?.jsonPrimitive?.longOrNull
        val now = System.currentTimeMillis()
        val createdMs = createdUsec?.div(1000L)?.takeIf { it > 0L } ?: now
        val updatedMs = updatedUsec?.div(1000L)?.takeIf { it > 0L } ?: createdMs

        val labels = (obj["labels"] as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
        }.orEmpty().filter { it.isNotBlank() }.toMutableList()
        if (isArchived && labels.none { it.equals("مؤرشف", ignoreCase = true) || it.equals("archived", ignoreCase = true) }) {
            labels += "مؤرشف"
        }

        val checklist = (obj["listContent"] as? JsonArray)?.mapNotNull { item ->
            val io = item as? JsonObject ?: return@mapNotNull null
            val text = io["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (text.isBlank()) return@mapNotNull null
            val checked = io["isChecked"]?.jsonPrimitive?.booleanOrNull == true
            ChecklistItem(id = UUID.randomUUID().toString(), text = text, isDone = checked)
        }.orEmpty()

        val tagLine = if (labels.isNotEmpty()) {
            "\n\n" + labels.distinct().joinToString(" ") { "#${it.replace(' ', '_')}" }
        } else {
            ""
        }
        // Do NOT duplicate listContent items into body text when checklistItems already stores them
        val body = buildString {
            append(textContent.trim())
            append(tagLine)
        }.trim()

        return NoteItem(
            id = UUID.randomUUID().toString(),
            title = title,
            content = body,
            isPinned = isPinned,
            noteKind = if (checklist.isNotEmpty()) NoteKind.CHECKLIST else NoteKind.TEXT,
            checklistItems = checklist,
            createdAtMs = createdMs,
            updatedAtMs = updatedMs,
        )
    }

    /**
     * Parses Obsidian / Notion / Bear / Standard Markdown files,
     * extracting YAML frontmatter (`title`, `tags`, `aliases`) cleanly.
     */
    fun importMarkdownNote(fileName: String, rawMarkdown: String): UniversalImportResult {
        val normalized = rawMarkdown.replace("\r\n", "\n").replace("\r", "\n")
        var body = normalized
        var fmTitle: String? = null
        val fmTags = mutableListOf<String>()

        if (normalized.startsWith("---\n")) {
            val nlEnd = normalized.indexOf("\n---\n", startIndex = 4)
            val eofEnd = if (nlEnd < 0 && normalized.endsWith("\n---")) normalized.length - 4 else -1
            val endIdx = if (nlEnd > 4) nlEnd else eofEnd
            if (endIdx > 4) {
                val yaml = normalized.substring(4, endIdx)
                val looksLikeYaml = yaml.lines().any { line ->
                    val t = line.trim()
                    t.isNotEmpty() && Regex("""^[A-Za-z0-9_-]+\s*:""").containsMatchIn(t)
                }
                if (looksLikeYaml) {
                    body = if (nlEnd > 4) normalized.substring(endIdx + 5).trimStart('\n') else ""
                    var inTagsList = false
                    yaml.lines().forEach { line ->
                        val trimmed = line.trim()
                        when {
                            trimmed.startsWith("title:", ignoreCase = true) -> {
                                inTagsList = false
                                fmTitle = trimmed.substringAfter(':').trim().trim('"', '\'')
                            }
                            trimmed.startsWith("tags:", ignoreCase = true) -> {
                                inTagsList = true
                                val rawTags = trimmed.substringAfter(':').trim().trim('[', ']')
                                rawTags.split(',', ' ').map { it.trim().trim('"', '\'', '#') }
                                    .filter { it.isNotBlank() }
                                    .forEach(fmTags::add)
                            }
                            trimmed.startsWith("- ") && inTagsList -> {
                                trimmed.removePrefix("- ").trim().trim('"', '\'', '#')
                                    .takeIf { it.isNotBlank() }?.let(fmTags::add)
                            }
                            trimmed.contains(':') && !trimmed.startsWith("-") -> {
                                inTagsList = false
                            }
                        }
                    }
                }
            }
        }

        val h1Title = body.lines().firstOrNull { it.trimStart().startsWith("# ") }
            ?.trimStart()?.removePrefix("# ")?.trim()
        val cleanFileName = fileName.substringAfterLast('/').substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace(Regex("""\s+[0-9a-fA-F]{32}$"""), "") // Strip Notion UUID suffix
            .trim()
        val finalTitle = fmTitle?.takeIf { it.isNotBlank() }
            ?: h1Title?.takeIf { it.isNotBlank() }
            ?: cleanFileName.ifBlank { "ملاحظة مستوردة" }

        val tagsSuffix = if (fmTags.isNotEmpty()) {
            val existingLower = body.lowercase()
            val missing = fmTags.distinct().filterNot { existingLower.contains("#${it.lowercase()}") }
            if (missing.isNotEmpty()) "\n\n" + missing.joinToString(" ") { "#$it" } else ""
        } else ""

        val checklist = parseMarkdownChecklists(body)
        val isChecklistNote = checklist.size >= 2
        // Prevent duplicating tasks in both `content` and `checklistItems` (which doubled tasks on export)
        val cleanedBody = if (isChecklistNote) stripMarkdownChecklistLines(body) else body
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = UUID.randomUUID().toString(),
            title = finalTitle,
            content = (cleanedBody.trim() + tagsSuffix).trim(),
            noteKind = if (isChecklistNote) NoteKind.CHECKLIST else NoteKind.TEXT,
            checklistItems = if (isChecklistNote) checklist else emptyList(),
            createdAtMs = now,
            updatedAtMs = now,
        )
        return UniversalImportResult(sourceFormat = "Obsidian / Notion Markdown", notes = listOf(note))
    }

    fun importCsvTable(fileName: String, csvText: String): UniversalImportResult {
        val rows = parseCsvRecords(csvText.trimStart('\uFEFF')).filter { row -> row.any { it.isNotEmpty() } }
        if (rows.isEmpty()) return UniversalImportResult("CSV", emptyList(), 1)
        val header = rows.first()
        fun escapeCell(raw: String): String = raw.replace("\r\n", "\n").replace("\n", "<br>").replace("|", "\\|").trim()
        val mdTable = buildString {
            append("| ").append(header.joinToString(" | ") { escapeCell(it) }).append(" |\n")
            append("| ").append(header.joinToString(" | ") { "---" }).append(" |\n")
            rows.drop(1).forEach { r ->
                val padded = (0 until header.size).map { i -> escapeCell(r.getOrElse(i) { "" }) }
                append("| ").append(padded.joinToString(" | ")).append(" |\n")
            }
        }.trim()
        val title = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
        val now = System.currentTimeMillis()
        return UniversalImportResult(
            sourceFormat = "Notion / CSV Table",
            notes = listOf(
                NoteItem(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { "جدول مستورد" },
                    content = mdTable,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            ),
        )
    }

    private fun decodeHtmlEntities(raw: String): String {
        val numericDecoded = Regex("""&#(x[0-9a-fA-F]{1,6}|\d{1,7});""").replace(raw) { m ->
            val body = m.groupValues[1]
            val code = if (body.startsWith("x", ignoreCase = true)) {
                body.drop(1).toIntOrNull(16)
            } else {
                body.toIntOrNull(10)
            }
            if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
        }
        return numericDecoded
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    }

    fun importHtmlNote(fileName: String, html: String): UniversalImportResult {
        val titleMatch = Regex("""<title>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.let(::decodeHtmlEntities)
        val stripped = html
            .replace(Regex("""<title[\s\S]*?</title>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<script[\s\S]*?</script>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<style[\s\S]*?</style>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</(p|div|li|h[1-6])>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""<[^>]+>"""), "")
        val plain = decodeHtmlEntities(stripped)
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
        val now = System.currentTimeMillis()
        val title = titleMatch?.takeIf { it.isNotBlank() }
            ?: fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
        return UniversalImportResult(
            sourceFormat = "HTML / Keep Note",
            notes = listOf(
                NoteItem(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { "ملاحظة مستوردة" },
                    content = plain,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            ),
        )
    }

    fun importPlainTextNote(fileName: String, text: String): UniversalImportResult {
        val title = fileName.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.')
            .ifBlank { "ملاحظة نصية" }
        val now = System.currentTimeMillis()
        return UniversalImportResult(
            sourceFormat = "Plain Text",
            notes = listOf(
                NoteItem(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    content = text.replace("\r\n", "\n").trim(),
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            ),
        )
    }

    private val IGNORED_ARCHIVE_DIRS = setOf(".obsidian", ".trash", ".git", "__macosx")

    private fun isUnsafeZipPath(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.startsWith("\\") || name.contains(':') || name.contains('\u0000')) {
            return true
        }
        return name.split('/', '\\').any { it == ".." }
    }

    private fun isIgnoredArchivePath(name: String): Boolean {
        val segments = name.split('/', '\\').filter { it.isNotEmpty() }
        // Ignore system/config/trash folders (e.g. .obsidian/, .trash/, __MACOSX/) and AppleDouble dotfiles (._*)
        val dirSegments = if (segments.size > 1) segments.dropLast(1) else emptyList()
        if (dirSegments.any { it.lowercase() in IGNORED_ARCHIVE_DIRS }) return true
        val fileSeg = segments.lastOrNull().orEmpty()
        return fileSeg.startsWith("._") || fileSeg.equals(".ds_store", ignoreCase = true)
    }

    fun importZipBundle(zipBytes: ByteArray): UniversalImportResult {
        val bufferedEntries = mutableListOf<Pair<String, ByteArray>>()
        val warnings = mutableListOf<String>()
        var skipped = 0
        var totalBytes = 0L
        var entryCount = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    warnings += "تم إيقاف الاستيراد عند الحد الآمن ($MAX_ZIP_ENTRIES ملف)."
                    break
                }
                val name = entry.name
                // Segment-based Zip-Slip check (allows legitimate filenames like `انتظر....md`)
                if (isUnsafeZipPath(name)) {
                    skipped++
                    warnings += "تم رفض مسار غير آمن داخل الأرشيف: $name"
                    val skipBudget = (MAX_TOTAL_BYTES - totalBytes).coerceAtLeast(0L)
                    val drained = VaelithApi24Compat.drainZipEntryBounded(zis, skipBudget)
                    if (drained < 0L) {
                        warnings += "تم إيقاف فك الضغط لحماية الجهاز من أرشيف مضغوط بشكل غير آمن."
                        break
                    }
                    totalBytes += drained
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }
                if (!entry.isDirectory) {
                    val lower = name.lowercase()
                    val supported = lower.endsWith(".md") || lower.endsWith(".markdown") ||
                        lower.endsWith(".txt") || lower.endsWith(".json") ||
                        lower.endsWith(".csv") || lower.endsWith(".html") || lower.endsWith(".htm") ||
                        lower.endsWith(".docx")
                    if (supported && !isIgnoredArchivePath(name)) {
                        val remainingBudget = (MAX_TOTAL_BYTES - totalBytes).coerceAtLeast(0L)
                        val entryCap = minOf(MAX_SINGLE_FILE_BYTES.toLong(), remainingBudget).toInt()
                        val contentBytes = if (entryCap > 0) readBounded(zis, entryCap) else null
                        if (contentBytes == null) {
                            skipped++
                            val drainBudget = (remainingBudget - entryCap).coerceAtLeast(0L)
                            val drained = VaelithApi24Compat.drainZipEntryBounded(zis, drainBudget)
                            if (drained < 0L) {
                                warnings += "تم تجاوز ملف كبير جداً وإيقاف القراءة لحماية الذاكرة: $name"
                                // Do NOT call closeEntry() on a zip-bomb entry — abort stream safely.
                                break
                            }
                            totalBytes += entryCap + drained
                            warnings += "تم تجاوز ملف أكبر من الحد المسموح للملف الواحد (2 MB): $name"
                        } else {
                            totalBytes += contentBytes.size
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                warnings += "تم الوصول للحد الأقصى لحجم الاستيراد (32 MB)."
                                break
                            }
                            bufferedEntries += name to contentBytes
                        }
                    } else {
                        skipped++
                        val skipBudget = (MAX_TOTAL_BYTES - totalBytes).coerceAtLeast(0L)
                        val drained = VaelithApi24Compat.drainZipEntryBounded(zis, skipBudget)
                        if (drained < 0L) {
                            warnings += "تم الوصول للحد الأقصى لحجم الاستيراد (32 MB)."
                            break
                        }
                        totalBytes += drained
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // Google Keep Takeout deduplication: when both `<dir>/<stem>.json` and `<dir>/<stem>.html` exist, keep only JSON
        val jsonBaseKeys = bufferedEntries
            .asSequence()
            .map { it.first.replace('\\', '/').lowercase() }
            .filter { it.endsWith(".json") }
            .map { it.removeSuffix(".json") }
            .toHashSet()

        val importedNotes = mutableListOf<NoteItem>()
        for ((name, contentBytes) in bufferedEntries) {
            val normLower = name.replace('\\', '/').lowercase()
            if (normLower.endsWith(".html") && normLower.removeSuffix(".html") in jsonBaseKeys) {
                skipped++
                continue
            }
            if (normLower.endsWith(".htm") && normLower.removeSuffix(".htm") in jsonBaseKeys) {
                skipped++
                continue
            }
            val sub = importFileInternal(name, contentBytes, allowZip = false)
            importedNotes += sub.notes
            skipped += sub.skippedFiles
            warnings += sub.warnings
        }

        return UniversalImportResult(
            sourceFormat = "ZIP Archive (Obsidian / Notion / Keep)",
            notes = importedNotes,
            skippedFiles = skipped,
            warnings = warnings,
        )
    }

    private val checklistLineRegex = Regex("""^\s*[-*]\s+\[([ xX])\]\s+(.+)$""")

    private fun parseMarkdownChecklists(body: String): List<ChecklistItem> {
        return body.lines().mapNotNull { line ->
            val m = checklistLineRegex.matchEntire(line) ?: return@mapNotNull null
            ChecklistItem(
                id = UUID.randomUUID().toString(),
                text = m.groupValues[2].trim(),
                isDone = m.groupValues[1].equals("x", ignoreCase = true),
            )
        }
    }

    private fun stripMarkdownChecklistLines(body: String): String =
        body.lines()
            .filterNot { checklistLineRegex.matches(it) }
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()

    private fun parseCsvRecords(raw: String): List<List<String>> {
        val text = raw.replace("\r\n", "\n").replace("\r", "\n")
        val records = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '"' && inQuotes && i + 1 < text.length && text[i + 1] == '"' -> {
                    cell.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    row += cell.toString().trim()
                    cell.clear()
                }
                ch == '\n' && !inQuotes -> {
                    row += cell.toString().trim()
                    cell.clear()
                    records += row
                    row = mutableListOf()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row += cell.toString().trim()
            records += row
        }
        return records
    }

    private fun readBounded(zis: ZipInputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

/**
 * Bounded 30-step crash-safe Undo / Redo Journal persisted per note.
 */
class PersistentUndoJournalEngine(
    private val maxEntries: Int = 30,
) {
    private val undoStack = ArrayDeque<PersistentUndoEntry>()
    private val redoStack = ArrayDeque<PersistentUndoEntry>()

    private val json = Json { ignoreUnknownKeys = true }

    fun pushState(content: String, summary: String = "", timestampMs: Long = System.currentTimeMillis()) {
        if (undoStack.lastOrNull()?.content == content) return
        undoStack.addLast(PersistentUndoEntry(timestampMs = timestampMs, content = content, summary = summary))
        while (undoStack.size > maxEntries) undoStack.removeFirst()
        redoStack.clear()
    }

    fun canUndo(): Boolean = undoStack.size > 1
    fun canRedo(): Boolean = redoStack.isNotEmpty()
    fun undoCount(): Int = (undoStack.size - 1).coerceAtLeast(0)
    fun redoCount(): Int = redoStack.size

    fun undo(): PersistentUndoEntry? {
        if (undoStack.size <= 1) return null
        val popped = undoStack.removeLast()
        redoStack.addLast(popped)
        return undoStack.lastOrNull()
    }

    fun redo(): PersistentUndoEntry? {
        if (redoStack.isEmpty()) return null
        val restored = redoStack.removeLast()
        undoStack.addLast(restored)
        return restored
    }

    fun snapshotEntries(): List<PersistentUndoEntry> = undoStack.toList()

    fun serialize(): String = json.encodeToString(undoStack.toList())

    fun restoreFromJson(serialized: String) {
        undoStack.clear()
        redoStack.clear()
        val decoded = runCatching { json.decodeFromString<List<PersistentUndoEntry>>(serialized) }
            .getOrDefault(emptyList())
        decoded.takeLast(maxEntries).forEach(undoStack::addLast)
    }
}

/**
 * Security & privacy policy for Decoy Vault PIN isolation, per-folder locks, and widget redaction.
 */
object DecoyAndFolderLockPolicy {
    const val PRIMARY_VAULT_DB = "vaelith_vault.db"
    const val DECOY_VAULT_DB = "vaelith_decoy.db"

    sealed interface VaultUnlockRoute {
        data object PrimaryVault : VaultUnlockRoute
        data object DecoyVault : VaultUnlockRoute
        data object Rejected : VaultUnlockRoute
    }

    fun validateDecoyPinSetup(primaryPin: String, decoyPin: String): String? {
        val p = primaryPin.trim()
        val d = decoyPin.trim()
        if (d.length < 4) return "يجب أن يكون رمز الخزنة البديلة 4 أرقام على الأقل."
        if (!d.all { it.isDigit() }) return "رمز الخزنة البديلة يجب أن يحتوي على أرقام فقط."
        if (d == p) return "لا يمكن أن يطابق رمز الخزنة البديلة الرمز الأساسي."
        return null
    }

    fun resolveUnlockRoute(
        enteredPin: String,
        primaryPinMatches: Boolean,
        decoyPinEnabled: Boolean,
        decoyPinMatches: Boolean,
    ): VaultUnlockRoute {
        if (enteredPin.isBlank()) return VaultUnlockRoute.Rejected
        if (primaryPinMatches) return VaultUnlockRoute.PrimaryVault
        if (decoyPinEnabled && decoyPinMatches) return VaultUnlockRoute.DecoyVault
        return VaultUnlockRoute.Rejected
    }

    fun shouldRedactWidgetSnippet(
        isVaultLocked: Boolean,
        isSecretNote: Boolean,
        isFolderLocked: Boolean,
    ): Boolean = isVaultLocked || isSecretNote || isFolderLocked

    fun safeWidgetPreview(
        rawTitle: String,
        rawSnippet: String,
        isVaultLocked: Boolean,
        isSecretNote: Boolean,
        isFolderLocked: Boolean,
    ): Pair<String, String> {
        if (shouldRedactWidgetSnippet(isVaultLocked, isSecretNote, isFolderLocked)) {
            return "🔒 ملاحظة محمية" to "افتح VÆLITH لعرض المحتوى المحمي"
        }
        return rawTitle.ifBlank { "ملاحظة بدون عنوان" } to rawSnippet.take(120)
    }
}
