package com.moryjin.moriyumi.core.model

/**
 * Pure, zero-dependency per-paragraph text alignment codec & live editor line-index remapper.
 *
 * Stores per-paragraph alignment overrides in a single trailing Markdown/HTML comment
 * (`\n<!--vaelith-align:0=c,3=l-->`) ONLY when at least one paragraph has an explicit override.
 * - Zero Room DB schema migration required (100% upgrade-safe across all versions).
 * - Zero visual markup clutter inside the editor (editor always edits pure clean text with
 *   [androidx.compose.ui.text.input.OffsetMapping.Identity]).
 * - Automatically strips cleanly for word count, display titles, excerpts, plain-text export,
 *   and renders natively per paragraph in Edit Mode, Reading/Preview Mode, and PDF export.
 */
object VaelithParagraphAlignCodec {
    private const val PREFIX = "<!--vaelith-align:"
    private const val SUFFIX = "-->"
    private val TRAILING_BLOCK_REGEX = Regex("""(?:\r?\n)?<!--vaelith-align:([0-9a-z,=]+)-->\s*$""")

    data class DecodedAlignedText(
        val text: String,
        val alignments: Map<Int, WritingTextAlign>,
    )

    fun stripMetadata(raw: String): String {
        if (!raw.contains(PREFIX)) return raw
        return raw.replace(TRAILING_BLOCK_REGEX, "")
    }

    fun decode(raw: String): DecodedAlignedText {
        if (!raw.contains(PREFIX)) return DecodedAlignedText(raw, emptyMap())
        val match = TRAILING_BLOCK_REGEX.find(raw) ?: return DecodedAlignedText(raw, emptyMap())
        val cleanText = raw.substring(0, match.range.first)
        val lineCount = countLines(cleanText)
        val payload = match.groupValues[1]
        val parsed = LinkedHashMap<Int, WritingTextAlign>()
        for (entry in payload.split(',')) {
            val eq = entry.indexOf('=')
            if (eq <= 0 || eq >= entry.lastIndex) continue
            val lineIdx = entry.substring(0, eq).toIntOrNull() ?: continue
            if (lineIdx < 0 || lineIdx >= lineCount) continue
            val align = codeToAlign(entry.substring(eq + 1)) ?: continue
            parsed[lineIdx] = align
        }
        return DecodedAlignedText(cleanText, parsed)
    }

    fun encode(cleanText: String, alignments: Map<Int, WritingTextAlign>): String {
        val stripped = stripMetadata(cleanText)
        if (alignments.isEmpty()) return stripped
        val lineCount = countLines(stripped)
        val valid = alignments.entries
            .filter { (idx, al) -> idx in 0 until lineCount && al != WritingTextAlign.START }
            .sortedBy { it.key }
        if (valid.isEmpty()) return stripped
        val serialized = valid.joinToString(",") { (idx, al) -> "$idx=${alignToCode(al)}" }
        return "$stripped\n$PREFIX$serialized$SUFFIX"
    }

    fun lineIndexAtOffset(text: String, offset: Int): Int {
        val clamped = offset.coerceIn(0, text.length)
        var line = 0
        for (i in 0 until clamped) {
            if (text[i] == '\n') line++
        }
        return line
    }

    fun lineRangeForSelection(text: String, selectionStart: Int, selectionEnd: Int): IntRange {
        val lo = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val hi = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val startLine = lineIndexAtOffset(text, lo)
        // If user dragged selection right up to the start of the next line (ending right after '\n'),
        // don't accidentally include that next untouched line — standard Word/Docs behavior.
        val effectiveHi = if (hi > lo && hi > 0 && text[hi - 1] == '\n') hi - 1 else hi
        val endLine = lineIndexAtOffset(text, effectiveHi)
        return startLine..maxOf(startLine, endLine)
    }

    fun applyAlignmentToSelection(
        text: String,
        alignments: Map<Int, WritingTextAlign>,
        selStart: Int,
        selEnd: Int,
        align: WritingTextAlign,
    ): Map<Int, WritingTextAlign> {
        val range = lineRangeForSelection(text, selStart, selEnd)
        val next = LinkedHashMap(alignments)
        for (lineIdx in range) {
            if (align == WritingTextAlign.START) {
                next.remove(lineIdx)
            } else {
                next[lineIdx] = align
            }
        }
        return next
    }

    /**
     * Keeps per-line alignment indices synchronized with the exact paragraphs when the user
     * inserts or deletes newlines (Enter, Backspace across lines, paste, undo).
     * Fast O(1) no-op when the edit does not add or remove any `\n`.
     */
    fun remapAfterTextEdit(
        oldText: String,
        newText: String,
        oldAlignments: Map<Int, WritingTextAlign>,
    ): Map<Int, WritingTextAlign> {
        if (oldAlignments.isEmpty() || oldText == newText) return oldAlignments

        var prefix = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var oldEnd = oldText.length
        var newEnd = newText.length
        while (oldEnd > prefix && newEnd > prefix && oldText[oldEnd - 1] == newText[newEnd - 1]) {
            oldEnd--
            newEnd--
        }

        val removedNewlines = countNewlines(oldText, prefix, oldEnd)
        val addedNewlines = countNewlines(newText, prefix, newEnd)
        if (removedNewlines == 0 && addedNewlines == 0) return oldAlignments

        val editStartLine = countNewlines(oldText, 0, prefix)
        val editEndOldLine = editStartLine + removedNewlines
        val delta = addedNewlines - removedNewlines
        val newLineCount = countLines(newText)
        val atLineStart = prefix == 0 || oldText[prefix - 1] == '\n'
        val pureLeadingNewlineEdit = atLineStart &&
            (oldEnd == prefix || oldText.substring(prefix, oldEnd).all { it == '\n' }) &&
            (newEnd == prefix || newText.substring(prefix, newEnd).all { it == '\n' })

        val next = LinkedHashMap<Int, WritingTextAlign>(oldAlignments.size + addedNewlines)
        if (pureLeadingNewlineEdit) {
            // Pure newline insert/delete at a line boundary (e.g. pressing Enter at end of previous line
            // or Backspace deleting a blank line): every line from editEndOldLine onward shifts by delta.
            for ((idx, align) in oldAlignments) {
                when {
                    idx < editStartLine -> {
                        if (idx in 0 until newLineCount) next[idx] = align
                    }
                    idx >= editEndOldLine -> {
                        val shifted = idx + delta
                        if (shifted in 0 until newLineCount) next[shifted] = align
                    }
                }
            }
            if (addedNewlines > 0 && editStartLine > 0) {
                val prevAlign = oldAlignments[editStartLine - 1]
                if (prevAlign != null) {
                    for (k in 0 until addedNewlines) {
                        val targetLine = editStartLine + k
                        if (targetLine in 0 until newLineCount) next[targetLine] = prevAlign
                    }
                }
            }
        } else {
            val inheritedAlign = oldAlignments[editStartLine]
            for ((idx, align) in oldAlignments) {
                when {
                    idx <= editStartLine -> {
                        if (idx in 0 until newLineCount) next[idx] = align
                    }
                    idx > editEndOldLine -> {
                        val shifted = idx + delta
                        if (shifted in 0 until newLineCount) next[shifted] = align
                    }
                }
            }
            if (inheritedAlign != null && addedNewlines > 0) {
                for (k in 1..addedNewlines) {
                    val targetLine = editStartLine + k
                    if (targetLine in 0 until newLineCount) next[targetLine] = inheritedAlign
                }
            }
        }
        return next
    }

    private fun countLines(text: String): Int = countNewlines(text, 0, text.length) + 1

    private fun countNewlines(text: String, start: Int, end: Int): Int {
        var c = 0
        for (i in start until end) {
            if (text[i] == '\n') c++
        }
        return c
    }

    private fun alignToCode(align: WritingTextAlign): String = when (align) {
        WritingTextAlign.RIGHT -> "r"
        WritingTextAlign.CENTER -> "c"
        WritingTextAlign.LEFT -> "l"
        WritingTextAlign.JUSTIFY -> "j"
        WritingTextAlign.START -> "s"
    }

    private fun codeToAlign(code: String): WritingTextAlign? = when (code) {
        "r" -> WritingTextAlign.RIGHT
        "c" -> WritingTextAlign.CENTER
        "l" -> WritingTextAlign.LEFT
        "j" -> WritingTextAlign.JUSTIFY
        else -> null
    }
}
