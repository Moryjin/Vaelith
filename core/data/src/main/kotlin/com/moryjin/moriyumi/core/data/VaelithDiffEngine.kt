package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

enum class DiffKind {
    EQUAL,
    ADDED,
    REMOVED,
}

data class DiffSegment(
    val text: String,
    val kind: DiffKind,
)

data class DiffReport(
    val segments: List<DiffSegment>,
    val addedWords: Int,
    val removedWords: Int,
    val truncated: Boolean = false,
)

/**
 * Pure-Kotlin Offline Visual Diff & Scrivener-Style Book Compiler Engine.
 * Zero external dependencies, deterministic, bounded memory for ultra-long chapters.
 */
object VaelithDiffEngine {
    private const val MAX_TOKENS = 650

    /**
     * Computes a clean word-level visual diff between [oldText] (snapshot) and [newText] (current draft).
     */
    fun diffWords(oldText: String, newText: String): DiffReport {
        if (oldText == newText) {
            return DiffReport(
                segments = if (newText.isEmpty()) emptyList() else listOf(DiffSegment(newText, DiffKind.EQUAL)),
                addedWords = 0,
                removedWords = 0,
            )
        }
        val tokenRegex = Regex("""\S+\s*|\s+""")
        val allOld = tokenRegex.findAll(oldText).map { it.value }.toList()
        val allNew = tokenRegex.findAll(newText).map { it.value }.toList()

        // Trim common prefix & suffix first for massive speedups on long documents
        var prefix = 0
        val minLen = minOf(allOld.size, allNew.size)
        while (prefix < minLen && allOld[prefix] == allNew[prefix]) prefix++

        var suffix = 0
        while (suffix < (minLen - prefix) && allOld[allOld.size - 1 - suffix] == allNew[allNew.size - 1 - suffix]) {
            suffix++
        }

        val midOldFull = allOld.subList(prefix, allOld.size - suffix)
        val midNewFull = allNew.subList(prefix, allNew.size - suffix)
        val truncated = midOldFull.size > MAX_TOKENS || midNewFull.size > MAX_TOKENS
        val midOld = if (midOldFull.size > MAX_TOKENS) midOldFull.take(MAX_TOKENS) else midOldFull
        val midNew = if (midNewFull.size > MAX_TOKENS) midNewFull.take(MAX_TOKENS) else midNewFull

        // Standard LCS DP over bounded middle window
        val m = midOld.size
        val n = midNew.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (midOld[i] == midNew[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val raw = mutableListOf<DiffSegment>()
        if (prefix > 0) {
            val prefixStr = allOld.take(prefix).joinToString("")
            val compactPrefix = if (prefixStr.length > 260) "…" + prefixStr.takeLast(220) else prefixStr
            raw.add(DiffSegment(compactPrefix, DiffKind.EQUAL))
        }

        var i = 0
        var j = 0
        var added = 0
        var removed = 0
        while (i < m && j < n) {
            when {
                midOld[i] == midNew[j] -> {
                    raw.add(DiffSegment(midOld[i], DiffKind.EQUAL))
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> {
                    raw.add(DiffSegment(midOld[i], DiffKind.REMOVED))
                    if (midOld[i].isNotBlank()) removed++
                    i++
                }
                else -> {
                    raw.add(DiffSegment(midNew[j], DiffKind.ADDED))
                    if (midNew[j].isNotBlank()) added++
                    j++
                }
            }
        }
        while (i < m) {
            raw.add(DiffSegment(midOld[i], DiffKind.REMOVED))
            if (midOld[i].isNotBlank()) removed++
            i++
        }
        while (j < n) {
            raw.add(DiffSegment(midNew[j], DiffKind.ADDED))
            if (midNew[j].isNotBlank()) added++
            j++
        }

        if (truncated) {
            val omittedMax = maxOf(
                (midOldFull.size - MAX_TOKENS).coerceAtLeast(0),
                (midNewFull.size - MAX_TOKENS).coerceAtLeast(0),
            )
            raw.add(DiffSegment("\n… [+$omittedMax] …\n", DiffKind.EQUAL))
        }

        if (suffix > 0) {
            val suffixStr = allOld.takeLast(suffix).joinToString("")
            val compactSuffix = if (suffixStr.length > 260) suffixStr.take(220) + "…" else suffixStr
            raw.add(DiffSegment(compactSuffix, DiffKind.EQUAL))
        }

        // Coalesce adjacent segments of identical kind for smooth Compose rendering
        val merged = mutableListOf<DiffSegment>()
        for (seg in raw) {
            val last = merged.lastOrNull()
            if (last != null && last.kind == seg.kind) {
                merged[merged.lastIndex] = last.copy(text = last.text + seg.text)
            } else {
                merged.add(seg)
            }
        }

        return DiffReport(
            segments = merged,
            addedWords = added,
            removedWords = removed,
            truncated = truncated,
        )
    }

    /**
     * Scrivener-style Book Compiler: merges ordered chapter notes into a single publication-ready
     * Markdown manuscript with Cover Metadata, automatic Table of Contents, and numbered Chapters.
     */
    fun compileBookManuscript(
        bookTitle: String,
        authorName: String,
        chapters: List<NoteItem>,
    ): String {
        val cleanBookTitle = bookTitle.trim().ifBlank { tr("مخطوطة فاليث") }
        val cleanAuthor = authorName.trim()
        val totalWords = chapters.sumOf { countWords(it.content) }
        val sb = StringBuilder(chapters.sumOf { it.content.length } + 1024)

        sb.append("# ").append(cleanBookTitle).append("\n\n")
        if (cleanAuthor.isNotEmpty()) {
            sb.append(trf("> تأليف: %1\$s", cleanAuthor)).append("\n")
        }
        sb.append(trf("> %1\$s فصل · %2\$s كلمة إجمالاً", chapters.size, totalWords)).append("\n\n")
        sb.append("---\n\n")

        sb.append(tr("## فهرس الفصول")).append("\n\n")
        chapters.forEachIndexed { idx, ch ->
            val chTitle = deriveDisplayTitle(ch.title, ch.content)
            val chWords = countWords(ch.content)
            sb.append(trf("%1\$s. %2\$s (%3\$s كلمة)", idx + 1, chTitle, chWords)).append("\n")
        }
        sb.append("\n---\n\n")

        chapters.forEachIndexed { idx, ch ->
            val chTitle = deriveDisplayTitle(ch.title, ch.content)
            sb.append(trf("## الفصل %1\$s: %2\$s", idx + 1, chTitle)).append("\n\n")
            if (ch.content.isNotBlank()) {
                sb.append(ch.content.trim()).append("\n\n")
            }
            if (ch.checklistItems.isNotEmpty()) {
                ch.checklistItems.forEach { item ->
                    sb.append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append("\n")
                }
                sb.append("\n")
            }
            if (idx < chapters.lastIndex) {
                sb.append("---\n\n")
            }
        }
        return sb.toString().trim()
    }
}
