package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import com.moryjin.moriyumi.core.model.NoteItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WikiLinkRef(
    val raw: String,
    val targetTitle: String,
    val displayLabel: String,
)

data class ActiveWikiQuery(
    val replaceStart: Int,
    val replaceEnd: Int,
    val query: String,
)

data class BacklinkMatch(
    val sourceNote: NoteItem,
    val snippet: String,
)

data class UnlinkedMentionMatch(
    val sourceNote: NoteItem,
    val snippet: String,
)

data class OutlineHeading(
    val level: Int,
    val text: String,
    val lineIndex: Int,
)

enum class CalloutKind(val key: String, val labelAr: String) {
    NOTE("note", "ملاحظة"),
    TIP("tip", "نصيحة"),
    IMPORTANT("important", "مهم"),
    WARNING("warning", "تنبيه"),
    QUOTE("quote", "اقتباس"),
    ;

    companion object {
        fun fromKey(raw: String): CalloutKind =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) } ?: NOTE
    }
}

sealed interface ReadingBlock {
    val align: com.moryjin.moriyumi.core.model.WritingTextAlign? get() = null

    data class Heading(
        val level: Int,
        val text: String,
        override val align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) : ReadingBlock
    data class Callout(val kind: CalloutKind, val title: String, val bodyLines: List<String>) : ReadingBlock
    data class CodeBlock(val language: String, val code: String) : ReadingBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : ReadingBlock
    data class Quote(
        val text: String,
        override val align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) : ReadingBlock
    data class ChecklistItem(
        val lineIndex: Int,
        val checked: Boolean,
        val text: String,
        override val align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) : ReadingBlock
    data class BulletItem(
        val text: String,
        override val align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) : ReadingBlock
    data object Divider : ReadingBlock
    data class Paragraph(
        val text: String,
        override val align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) : ReadingBlock
}

enum class TemplateCategory(val labelAr: String) {
    NOVEL("الرواية والأدب"),
    STUDY("الدراسة والعلم"),
    WORK("العمل والمشاريع"),
    LIFE("اليوميات والحياة"),
    CREATIVE("المحتوى والإبداع"),
}

data class NoteTemplate(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val defaultTitle: String,
    val bodyTemplate: String,
    val badge: String,
    val category: TemplateCategory = TemplateCategory.LIFE,
)

data class HeatmapCell(
    val dateKey: String,
    val noteCount: Int,
    val wordCount: Int,
    val intensity: Int,
)

enum class GraphFilter(val labelAr: String) {
    ALL("الكل"),
    CONNECTED("المترابطة"),
    PINNED("المثبّتة"),
    ORPHANS("منفردة"),
}

enum class GraphEdgeKind {
    WIKILINK,
    SHARED_TAG,
}

data class GraphNode(
    val noteId: String,
    val title: String,
    val connectionCount: Int,
    val wordCount: Int,
    val isPinned: Boolean,
    val folderId: String?,
    val isDaily: Boolean,
)

data class GraphEdge(
    val fromId: String,
    val toId: String,
    val kind: GraphEdgeKind,
)

data class KnowledgeGraphData(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
)

/**
 * Moriyumi v3.0 Second-Brain Knowledge Engine (Obsidian-inspired, 100% offline & deterministic).
 */
object MoriyumiKnowledgeEngine {
    private val wikiLinkRegex = Regex("""\[\[([^\]\n]+)\]\]""")
    private val inlineTagRegex = Regex("""(?<![\p{L}\p{N}_#])#([\p{L}\p{N}_-]{2,32})""")
    private val checklistRegex = Regex("""^\s*[-*]\s*\[([ xX])\]\s*(.*)$""")
    private val headingRegex = Regex("""^\s*(#{1,6})\s+(.+)$""")
    private val calloutHeaderRegex = Regex("""^>\s*\[!([A-Za-z]+)\]\s*(.*)$""")
    private val dividerRegex = Regex("""^\s*(-{3,}|\*{3,}|_{3,})\s*$""")

    private fun isPublicKnowledgeNote(note: NoteItem, nowMs: Long = System.currentTimeMillis()): Boolean =
        !note.isTrashed &&
            !note.isSecretLocked &&
            !note.isLockedContentUnavailable &&
            (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs

    val BUILT_IN_TEMPLATES: List<NoteTemplate>
        get() = VaelithTemplateLibrary.ALL_TEMPLATES

    fun normalizeTitle(title: String): String =
        title.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    fun extractWikiLinks(text: String): List<WikiLinkRef> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<WikiLinkRef>()
        wikiLinkRegex.findAll(text).forEach { match ->
            val inner = match.groupValues[1].trim()
            if (inner.isBlank()) return@forEach
            val pipeIdx = inner.indexOf('|')
            val target = (if (pipeIdx >= 0) inner.substring(0, pipeIdx) else inner).trim()
            val label = (if (pipeIdx >= 0) inner.substring(pipeIdx + 1) else target).trim().ifBlank { target }
            if (target.isNotBlank() && seen.add(normalizeTitle(target))) {
                result.add(WikiLinkRef(raw = match.value, targetTitle = target, displayLabel = label))
            }
        }
        return result
    }

    fun detectActiveWikiQuery(text: String, cursorPos: Int): ActiveWikiQuery? {
        val safeCursor = cursorPos.coerceIn(0, text.length)
        val before = text.substring(0, safeCursor)
        val openIdx = before.lastIndexOf("[[")
        if (openIdx < 0) return null
        val segment = before.substring(openIdx + 2)
        if (segment.contains("]]") || segment.contains('\n') || segment.contains('|')) return null
        return ActiveWikiQuery(
            replaceStart = openIdx,
            replaceEnd = safeCursor,
            query = segment.trim(),
        )
    }

    fun resolveTargetNote(
        targetTitle: String,
        notes: List<NoteItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): NoteItem? {
        val norm = normalizeTitle(targetTitle)
        if (norm.isBlank()) return null
        return notes.firstOrNull { isPublicKnowledgeNote(it, nowMs) && normalizeTitle(it.title) == norm }
    }

    fun extractInlineTags(text: String): List<String> {
        val seen = LinkedHashSet<String>()
        inlineTagRegex.findAll(text).forEach { match ->
            val tag = match.groupValues[1].trim()
            if (tag.isNotBlank() && tag.any { !it.isDigit() }) {
                seen.add(tag)
            }
        }
        return seen.toList()
    }

    fun collectVaultTagCounts(
        notes: List<NoteItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Pair<String, Int>> {
        val counts = LinkedHashMap<String, Int>()
        notes.filter { isPublicKnowledgeNote(it, nowMs) }.forEach { note ->
            extractInlineTags("${note.title}\n${note.content}").forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
    }

    fun findBacklinks(
        targetNote: NoteItem,
        allNotes: List<NoteItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<BacklinkMatch> {
        if (!isPublicKnowledgeNote(targetNote, nowMs)) return emptyList()
        val targetNorm = normalizeTitle(targetNote.title)
        if (targetNorm.isBlank()) return emptyList()
        return allNotes.asSequence()
            .filter { isPublicKnowledgeNote(it, nowMs) && it.id != targetNote.id }
            .mapNotNull { candidate ->
                val links = extractWikiLinks(candidate.content)
                val linked = links.any { normalizeTitle(it.targetTitle) == targetNorm }
                if (!linked) return@mapNotNull null
                val matchingLine = candidate.content.lines()
                    .firstOrNull { line ->
                        extractWikiLinks(line).any { normalizeTitle(it.targetTitle) == targetNorm }
                    }?.trim().orEmpty()
                BacklinkMatch(
                    sourceNote = candidate,
                    snippet = matchingLine.ifBlank { candidate.content.trim().take(120) },
                )
            }
            .toList()
    }

    fun findUnlinkedMentions(
        targetNote: NoteItem,
        allNotes: List<NoteItem>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<UnlinkedMentionMatch> {
        if (!isPublicKnowledgeNote(targetNote, nowMs)) return emptyList()
        val rawTitle = targetNote.title.trim()
        val targetNorm = normalizeTitle(rawTitle)
        if (rawTitle.length < 3 || targetNorm.isBlank()) return emptyList()
        return allNotes.asSequence()
            .filter { isPublicKnowledgeNote(it, nowMs) && it.id != targetNote.id }
            .mapNotNull { candidate ->
                val alreadyLinked = extractWikiLinks(candidate.content)
                    .any { normalizeTitle(it.targetTitle) == targetNorm }
                if (alreadyLinked) return@mapNotNull null
                val matchingLine = candidate.content.lines().firstOrNull { line ->
                    val stripped = wikiLinkRegex.replace(line, "")
                    stripped.contains(rawTitle, ignoreCase = true)
                }?.trim() ?: return@mapNotNull null
                UnlinkedMentionMatch(
                    sourceNote = candidate,
                    snippet = matchingLine.take(140),
                )
            }
            .toList()
    }

    fun linkFirstUnlinkedMention(content: String, targetTitle: String): String {
        val cleanTitle = targetTitle.trim()
        if (cleanTitle.isBlank()) return content
        val escaped = Regex.escape(cleanTitle)
        val regex = Regex(escaped, RegexOption.IGNORE_CASE)
        val protectedRanges = wikiLinkRegex.findAll(content).map { it.range }.toList()
        val match = regex.findAll(content).firstOrNull { m ->
            protectedRanges.none { r -> m.range.first >= r.first && m.range.last <= r.last }
        } ?: return content
        return content.substring(0, match.range.first) +
            "[[${cleanTitle}]]" +
            content.substring(match.range.last + 1)
    }

    fun extractOutline(content: String): List<OutlineHeading> {
        val headings = mutableListOf<OutlineHeading>()
        var inCodeFence = false
        content.lines().forEachIndexed { idx, line ->
            if (line.trimStart().startsWith("```")) {
                inCodeFence = !inCodeFence
                return@forEachIndexed
            }
            if (inCodeFence) return@forEachIndexed
            val match = headingRegex.find(line) ?: return@forEachIndexed
            val level = match.groupValues[1].length.coerceIn(1, 6)
            val text = match.groupValues[2].trim()
            if (text.isNotBlank()) {
                headings.add(OutlineHeading(level = level, text = text, lineIndex = idx))
            }
        }
        return headings
    }

    fun parseReadingBlocks(content: String): List<ReadingBlock> {
        val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(content)
        val lines = decoded.text.lines()
        val lineAligns = decoded.alignments
        val blocks = mutableListOf<ReadingBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isBlank()) {
                i++
                continue
            }
            // Fenced code block
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++
                blocks.add(ReadingBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
                continue
            }
            // Obsidian Callout: > [!tip] Title
            val calloutMatch = calloutHeaderRegex.find(trimmed)
            if (calloutMatch != null) {
                val kind = CalloutKind.fromKey(calloutMatch.groupValues[1])
                val title = calloutMatch.groupValues[2].trim().ifBlank { tr(kind.labelAr) }
                val body = mutableListOf<String>()
                i++
                while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                    val bodyLine = lines[i].trimStart().removePrefix(">").trimStart()
                    body.add(bodyLine)
                    i++
                }
                blocks.add(ReadingBlock.Callout(kind = kind, title = title, bodyLines = body))
                continue
            }
            // Horizontal rule
            if (dividerRegex.matches(trimmed)) {
                blocks.add(ReadingBlock.Divider)
                i++
                continue
            }
            // Heading (H1–H6)
            val headingMatch = headingRegex.find(line)
            if (headingMatch != null) {
                blocks.add(
                    ReadingBlock.Heading(
                        level = headingMatch.groupValues[1].length.coerceIn(1, 6),
                        text = headingMatch.groupValues[2].trim(),
                        align = lineAligns[i],
                    ),
                )
                i++
                continue
            }
            // Interactive checklist item
            val checkMatch = checklistRegex.find(line)
            if (checkMatch != null) {
                val checked = checkMatch.groupValues[1].equals("x", ignoreCase = true)
                blocks.add(
                    ReadingBlock.ChecklistItem(
                        lineIndex = i,
                        checked = checked,
                        text = checkMatch.groupValues[2].trim(),
                        align = lineAligns[i],
                    ),
                )
                i++
                continue
            }
            // Markdown pipe table (header row + separator row + 0..N body rows)
            if (trimmed.contains('|') && i + 1 < lines.size && isMarkdownTableSeparator(lines[i + 1].trim())) {
                val headers = parseMarkdownTableRow(trimmed)
                if (headers.isNotEmpty()) {
                    i += 2
                    val rows = mutableListOf<List<String>>()
                    while (i < lines.size) {
                        val rowTrimmed = lines[i].trim()
                        if (rowTrimmed.isBlank() || !rowTrimmed.contains('|')) break
                        val cells = parseMarkdownTableRow(rowTrimmed)
                        val normalized = List(headers.size) { col -> cells.getOrElse(col) { "" } }
                        rows.add(normalized)
                        i++
                    }
                    blocks.add(ReadingBlock.Table(headers = headers, rows = rows))
                    continue
                }
            }
            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteStartLine = i
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trimStart().startsWith(">") && calloutHeaderRegex.find(lines[i].trim()) == null) {
                    quoteLines.add(lines[i].trimStart().removePrefix(">").trim())
                    i++
                }
                blocks.add(ReadingBlock.Quote(quoteLines.joinToString("\n"), align = lineAligns[quoteStartLine]))
                continue
            }
            // Bullet list item
            if ((trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) && checklistRegex.find(line) == null) {
                blocks.add(ReadingBlock.BulletItem(trimmed.drop(2).trim(), align = lineAligns[i]))
                i++
                continue
            }
            // Standard paragraph
            blocks.add(ReadingBlock.Paragraph(trimmed, align = lineAligns[i]))
            i++
        }
        return blocks
    }

    private fun isMarkdownTableSeparator(line: String): Boolean {
        if (!line.contains('-')) return false
        val stripped = line.trim().removePrefix("|").removeSuffix("|")
        val parts = stripped.split('|')
        if (parts.isEmpty()) return false
        return parts.all { cell ->
            val t = cell.trim()
            t.length >= 3 && t.all { it == '-' || it == ':' } && t.count { it == '-' } >= 3
        }
    }

    private fun parseMarkdownTableRow(line: String): List<String> {
        val trimmed = line.trim()
        val inner = buildString {
            val start = if (trimmed.startsWith("|")) 1 else 0
            val end = if (trimmed.endsWith("|") && !trimmed.endsWith("\\|") && trimmed.length > start) {
                trimmed.length - 1
            } else {
                trimmed.length
            }
            append(trimmed, start, end)
        }
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < inner.length) {
            val ch = inner[i]
            if (ch == '\\' && i + 1 < inner.length && inner[i + 1] == '|') {
                cur.append('|')
                i += 2
            } else if (ch == '|') {
                cells.add(cur.toString().trim())
                cur.clear()
                i++
            } else {
                cur.append(ch)
                i++
            }
        }
        cells.add(cur.toString().trim())
        return cells
    }

    fun expandTemplate(
        template: String,
        title: String,
        dateKey: String,
        timeLabel: String,
        dayNameAr: String,
    ): String = template
        .replace("{{date}}", dateKey)
        .replace("{{time}}", timeLabel)
        .replace("{{day}}", dayNameAr)
        .replace("{{title}}", title.ifBlank { tr("ملاحظة جديدة") })

    fun dailyNoteTitle(dateKey: String): String = trf("يوميات %1\$s", dateKey)

    fun isDailyNote(note: NoteItem): Boolean {
        val trimmed = note.title.trim()
        if (trimmed.startsWith(tr("يوميات ")) || trimmed.startsWith("يوميات ")) return true
        val dateKey = note.calendarDateKey?.trim()
        return !dateKey.isNullOrBlank() && trimmed.contains(dateKey)
    }

    fun buildHeatmap(
        notes: List<NoteItem>,
        dateKeys: List<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<HeatmapCell> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val statsByDate = HashMap<String, Pair<Int, Int>>()
        notes.filter { isPublicKnowledgeNote(it, nowMs) }.forEach { note ->
            val key = fmt.format(Date(note.updatedAtMs))
            val prev = statsByDate[key] ?: (0 to 0)
            statsByDate[key] = (prev.first + 1) to (prev.second + note.wordCount)
        }
        return dateKeys.map { key ->
            val (count, words) = statsByDate[key] ?: (0 to 0)
            val intensity = when {
                count == 0 -> 0
                words < 40 -> 1
                words < 120 -> 2
                words < 280 -> 3
                else -> 4
            }
            HeatmapCell(dateKey = key, noteCount = count, wordCount = words, intensity = intensity)
        }
    }

    fun buildGraph(
        notes: List<NoteItem>,
        filter: GraphFilter = GraphFilter.ALL,
        tagFilter: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): KnowledgeGraphData {
        val active = notes.filter { isPublicKnowledgeNote(it, nowMs) }.let { list ->
            if (tagFilter.isNullOrBlank()) {
                list
            } else {
                list.filter { note ->
                    extractInlineTags("${note.title}\n${note.content}")
                        .any { it.equals(tagFilter, ignoreCase = true) }
                }
            }
        }
        val byNormTitle = active.associateBy { normalizeTitle(it.title) }
        val edgeSet = LinkedHashSet<Triple<String, String, GraphEdgeKind>>()
        val degreeMap = HashMap<String, Int>()

        // 1. Explicit [[WikiLinks]]
        active.forEach { source ->
            extractWikiLinks(source.content).forEach { ref ->
                val target = byNormTitle[normalizeTitle(ref.targetTitle)] ?: return@forEach
                if (target.id == source.id) return@forEach
                val a = minOf(source.id, target.id)
                val b = maxOf(source.id, target.id)
                if (edgeSet.add(Triple(a, b, GraphEdgeKind.WIKILINK))) {
                    degreeMap[a] = (degreeMap[a] ?: 0) + 1
                    degreeMap[b] = (degreeMap[b] ?: 0) + 1
                }
            }
        }

        // 2. Shared inline #tags (only when not already linked directly by WikiLink)
        val tagBuckets = HashMap<String, MutableList<String>>()
        active.forEach { note ->
            extractInlineTags("${note.title}\n${note.content}").forEach { tag ->
                tagBuckets.getOrPut(tag.lowercase(Locale.ROOT)) { mutableListOf() }.add(note.id)
            }
        }
        tagBuckets.values.forEach { ids ->
            val capped = ids.distinct().take(12)
            for (i in capped.indices) {
                for (j in i + 1 until capped.size) {
                    val a = minOf(capped[i], capped[j])
                    val b = maxOf(capped[i], capped[j])
                    val alreadyWiki = Triple(a, b, GraphEdgeKind.WIKILINK) in edgeSet
                    if (!alreadyWiki && edgeSet.add(Triple(a, b, GraphEdgeKind.SHARED_TAG))) {
                        degreeMap[a] = (degreeMap[a] ?: 0) + 1
                        degreeMap[b] = (degreeMap[b] ?: 0) + 1
                    }
                }
            }
        }

        val allNodes = active.map { note ->
            GraphNode(
                noteId = note.id,
                title = note.title.ifBlank { tr("بدون عنوان") },
                connectionCount = degreeMap[note.id] ?: 0,
                wordCount = note.wordCount,
                isPinned = note.isPinned,
                folderId = note.folderId,
                isDaily = isDailyNote(note),
            )
        }

        val filteredNodes = when (filter) {
            GraphFilter.ALL -> allNodes
            GraphFilter.CONNECTED -> allNodes.filter { it.connectionCount > 0 }
            GraphFilter.PINNED -> allNodes.filter { it.isPinned }
            GraphFilter.ORPHANS -> allNodes.filter { it.connectionCount == 0 }
        }
        val visibleIds = filteredNodes.map { it.noteId }.toSet()
        val visibleEdges = edgeSet.asSequence()
            .filter { it.first in visibleIds && it.second in visibleIds }
            .map { GraphEdge(fromId = it.first, toId = it.second, kind = it.third) }
            .toList()

        return KnowledgeGraphData(nodes = filteredNodes, edges = visibleEdges)
    }

    fun buildLocalGraph(
        centerNoteId: String,
        allNotes: List<NoteItem>,
        depth: Int = 1,
        nowMs: Long = System.currentTimeMillis(),
    ): KnowledgeGraphData {
        val full = buildGraph(allNotes, GraphFilter.ALL, nowMs = nowMs)
        val visited = LinkedHashSet<String>()
        var frontier = setOf(centerNoteId)
        visited.add(centerNoteId)
        repeat(depth.coerceIn(1, 2)) {
            val next = LinkedHashSet<String>()
            full.edges.forEach { e ->
                if (e.fromId in frontier && visited.add(e.toId)) next.add(e.toId)
                if (e.toId in frontier && visited.add(e.fromId)) next.add(e.fromId)
            }
            frontier = next
        }
        return KnowledgeGraphData(
            nodes = full.nodes.filter { it.noteId in visited },
            edges = full.edges.filter { it.fromId in visited && it.secondIn(visited) },
        )
    }

    private fun GraphEdge.secondIn(set: Set<String>): Boolean = toId in set
}
