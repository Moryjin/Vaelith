package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * VÆLITH 1.2 «NEON» — Wave W3 Pure-Kotlin Novel Studio, Prose Radar, EPUB 3, Fountain & Transclusion Engines.
 * Shared across Android and Windows Desktop with zero external dependencies and zero network access.
 */

data class ProseRadarReport(
    val wordCount: Int,
    val sentenceCount: Int,
    val averageSentenceWords: Float,
    val longSentenceCount: Int,
    val repeatedWordWarnings: List<String>,
    val dialogueLineCount: Int,
    val readabilityScore: Int, // 0..100
)

object ProseRadarAnalyzer {

    fun analyze(text: String): ProseRadarReport {
        val normalized = text.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) {
            return ProseRadarReport(0, 0, 0f, 0, emptyList(), 0, 100)
        }
        val words = normalized.split(Regex("""[\s.,،؛؟!:"«»()\[\]\-—]+""")).filter { it.isNotBlank() }
        val sentences = normalized.split(Regex("""[.!؟?\n]+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val sentenceWordCounts = sentences.map { s -> s.split(Regex("""\s+""")).count { it.isNotBlank() } }
        val longSentences = sentenceWordCounts.count { it > 32 }
        val avgLen = if (sentences.isEmpty()) 0f else words.size.toFloat() / sentences.size.toFloat()

        // Detect close-proximity repeated content words (within 4-word window, length >= 4)
        val repeats = LinkedHashSet<String>()
        for (i in words.indices) {
            val w = words[i].lowercase()
            if (w.length < 4) continue
            val end = (i + 4).coerceAtMost(words.lastIndex)
            for (j in (i + 1)..end) {
                if (words[j].lowercase() == w) {
                    repeats.add(words[i])
                    break
                }
            }
        }

        val dialogueLines = normalized.lineSequence().count { line ->
            val t = line.trimStart()
            t.startsWith("—") || t.startsWith("-") || t.startsWith("«") || t.startsWith("\"")
        }

        val penalty = (longSentences * 6 + repeats.size * 4 + (if (avgLen > 24f) 10 else 0)).coerceAtMost(70)
        val score = (100 - penalty).coerceIn(25, 100)
        return ProseRadarReport(
            wordCount = words.size,
            sentenceCount = sentences.size,
            averageSentenceWords = avgLen,
            longSentenceCount = longSentences,
            repeatedWordWarnings = repeats.take(12),
            dialogueLineCount = dialogueLines,
            readabilityScore = score,
        )
    }
}

data class ProjectReplaceResult(
    val affectedNoteIds: List<String>,
    val totalReplacements: Int,
    val updatedNotes: List<NoteItem>,
)

object ProjectFindReplaceEngine {
    /** Count-only preview across eligible notes without allocating replaced content strings. */
    fun previewAcrossNotes(
        notes: List<NoteItem>,
        query: String,
        ignoreCase: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
    ): Pair<Int, Int> {
        if (query.isEmpty()) return 0 to 0
        var totalHits = 0
        var affectedNotes = 0
        val regex = Regex(Regex.escape(query), if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
        for (note in notes) {
            if (note.isTrashed || note.isSecretLocked || note.isLockedContentUnavailable) continue
            if ((note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) continue
            val cleanContent = VaelithParagraphAlignCodec.stripMetadata(note.content)
            val hits = regex.findAll(cleanContent).count()
            if (hits > 0) {
                totalHits += hits
                affectedNotes++
            }
        }
        return totalHits to affectedNotes
    }

    fun replaceAcrossNotes(
        notes: List<NoteItem>,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
    ): ProjectReplaceResult {
        if (query.isEmpty()) return ProjectReplaceResult(emptyList(), 0, emptyList())
        val affectedIds = mutableListOf<String>()
        val updated = mutableListOf<NoteItem>()
        var totalHits = 0
        val nowMs = System.currentTimeMillis()
        val regex = Regex(Regex.escape(query), if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet())
        val escapedReplacement = Regex.escapeReplacement(replacement)
        for (note in notes) {
            if (note.isTrashed || note.isSecretLocked || note.isLockedContentUnavailable) continue
            if ((note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) continue
            val decoded = VaelithParagraphAlignCodec.decode(note.content)
            val hits = regex.findAll(decoded.text).count()
            if (hits > 0) {
                val replacedClean = regex.replace(decoded.text, escapedReplacement)
                if (replacedClean == decoded.text) continue
                val remappedAligns = VaelithParagraphAlignCodec.remapAfterTextEdit(
                    oldText = decoded.text,
                    newText = replacedClean,
                    oldAlignments = decoded.alignments,
                )
                val encodedContent = VaelithParagraphAlignCodec.encode(replacedClean, remappedAligns)
                totalHits += hits
                affectedIds += note.id
                updated += note.copy(
                    content = encodedContent,
                    updatedAtMs = System.currentTimeMillis(),
                )
            }
        }
        return ProjectReplaceResult(affectedIds, totalHits, updated)
    }
}

/**
 * Standard Offline EPUB 3 Compiler (`W3.4`) with full Arabic RTL (`dir="rtl"`) & LTR support.
 * Zero external libraries — generates a spec-compliant `.epub` ZIP archive ready for Apple Books,
 * Kindle, Kobo, and Play Books.
 */
object VaelithEpub3Compiler {

    private fun escapeXml(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch.isHighSurrogate()) {
                if (i + 1 < s.length && s[i + 1].isLowSurrogate()) {
                    sb.append(ch).append(s[i + 1])
                    i += 2
                    continue
                }
                i++
                continue
            }
            if (ch.isLowSurrogate() || ch == '\uFFFE' || ch == '\uFFFF') {
                i++
                continue
            }
            val code = ch.code
            // Strip illegal XML 1.0 control chars while preserving \t (0x09), \n (0x0A), \r (0x0D)
            if (code < 0x20 && code != 0x09 && code != 0x0A && code != 0x0D) {
                i++
                continue
            }
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun countRtlChars(text: String): Int =
        text.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' || it in '\u0590'..'\u05FF' }

    private fun countLatinChars(text: String): Int =
        text.count { it in 'A'..'Z' || it in 'a'..'z' }

    private fun formatInlineMarkdownXhtml(line: String): String {
        val escaped = escapeXml(line)
        // Process bold+italic (***) first, then bold (**), then italic (*) without crossing XML tags
        // so EPUB 3 XHTML stays strictly well-formed (no overlapping `<strong><em>...</strong></em>`).
        val boldItalic = Regex("""\*\*\*(?!\s)([^<>]+?)(?<!\s)\*\*\*""")
            .replace(escaped) { "<strong><em>${it.groupValues[1]}</em></strong>" }
        val bolded = Regex("""\*\*(?!\s)([^<>]+?)(?<!\s)\*\*""")
            .replace(boldItalic) { "<strong>${it.groupValues[1]}</strong>" }
        return Regex("""(?<!\*)\*(?!\s)([^<>*]+?)(?<!\s)\*(?!\*)""")
            .replace(bolded) { "<em>${it.groupValues[1]}</em>" }
    }

    fun compileToBytes(
        book: BookProjectRecord,
        chapterNotes: List<NoteItem>,
    ): ByteArray {
        val rtlCount = countRtlChars(book.title) + chapterNotes.sumOf {
            countRtlChars(it.title) + countRtlChars(it.content.take(400)) + it.checklistItems.sumOf { c -> countRtlChars(c.text) }
        }
        val latinCount = countLatinChars(book.title) + chapterNotes.sumOf {
            countLatinChars(it.title) + countLatinChars(it.content.take(400)) + it.checklistItems.sumOf { c -> countLatinChars(c.text) }
        }
        val rawLang = book.languageTag.trim()
        val langIndicatesRtl = rawLang.startsWith("ar", ignoreCase = true) ||
            rawLang.startsWith("fa", ignoreCase = true) ||
            rawLang.startsWith("ur", ignoreCase = true) ||
            rawLang.startsWith("he", ignoreCase = true)
        val predominantlyRtl = rtlCount > 0 && rtlCount >= latinCount
        val predominantlyLatin = latinCount > 0 && latinCount > rtlCount * 4
        val isRtl = when {
            rawLang.isNotBlank() && !langIndicatesRtl -> rtlCount > latinCount * 2
            langIndicatesRtl -> !predominantlyLatin
            else -> predominantlyRtl
        }
        val safeLang = when {
            rawLang.isNotBlank() && !langIndicatesRtl && !isRtl -> rawLang
            isRtl && !langIndicatesRtl -> "ar"
            !isRtl && langIndicatesRtl -> "en"
            rawLang.isNotBlank() -> rawLang
            else -> if (isRtl) "ar" else "en"
        }
        val dirAttr = if (isRtl) "rtl" else "ltr"
        val pageProgression = if (isRtl) "rtl" else "ltr"
        val safeTitle = escapeXml(book.title.ifBlank { "VÆLITH Book" })
        val safeAuthor = escapeXml(book.author.ifBlank { "VÆLITH Author" })
        val canonicalUuid = java.util.UUID.nameUUIDFromBytes(
            book.id.ifBlank { "vaelith-book" }.toByteArray(Charsets.UTF_8),
        ).toString()
        val bookUid = "urn:uuid:$canonicalUuid"
        val modifiedIsoUtc = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }.format(java.util.Date())

        return ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                // 1. Spec-mandated uncompressed first entry: `mimetype`
                val mimeBytes = "application/epub+zip".toByteArray(Charsets.US_ASCII)
                val mimeEntry = ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = mimeBytes.size.toLong()
                    compressedSize = mimeBytes.size.toLong()
                    crc = CRC32().apply { update(mimeBytes) }.value
                }
                zos.putNextEntry(mimeEntry)
                zos.write(mimeBytes)
                zos.closeEntry()

                // 2. META-INF/container.xml
                writeEntry(
                    zos,
                    "META-INF/container.xml",
                    """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>""",
                )

                val cfg = book.typesetting
                val bodySizePt = cfg.bodyFontSizePt.coerceIn(9f, 18f)
                val dividerGlyph = escapeXml(cfg.dividerStyle.glyph)
                val dropCapCss = if (cfg.dropCapEnabled && !isRtl) {
                    "p.first-para::first-letter { float: left; font-size: 3.1em; line-height: 0.85; padding-right: 0.14em; font-weight: bold; }"
                } else {
                    ""
                }

                // 3. OEBPS/style.css — Print-Ready Book Typesetting CSS
                writeEntry(
                    zos,
                    "OEBPS/style.css",
                    """body { font-family: serif; font-size: ${bodySizePt}pt; line-height: 1.85; margin: 1.4em; direction: $dirAttr; color: #1c1917; }
h1.chapter-title { font-size: 1.65em; text-align: center; margin: 1.8em 0 0.4em 0; letter-spacing: 0.03em; }
.chapter-ornament { text-align: center; color: #6e48db; margin-bottom: 1.6em; font-size: 1.1em; }
.scene-break { text-align: center; margin: 1.4em 0; color: #78716c; letter-spacing: 0.18em; }
p { margin: 0.55em 0; text-align: justify; text-indent: 1.2em; }
p.first-para { text-indent: 0; }
.front-page { text-align: center; margin-top: 24%; }
.front-title { font-size: 2.2em; font-weight: bold; margin-bottom: 0.4em; }
.front-subtitle { font-size: 1.15em; color: #57534e; margin-bottom: 1.6em; }
.front-author { font-size: 1.25em; margin-top: 1.4em; font-weight: 600; }
.copyright-box { margin-top: 38%; font-size: 0.88em; color: #57534e; line-height: 1.7; }
.dedication-box { margin-top: 30%; text-align: center; font-style: italic; font-size: 1.1em; }
$dropCapCss""",
                )

                val chapters = chapterNotes.ifEmpty {
                    listOf(NoteItem(id = "empty", title = book.title, content = ""))
                }

                val manifestItems = StringBuilder()
                val spineItems = StringBuilder()
                val navItems = StringBuilder()

                fun addFrontOrBackPage(id: String, fileName: String, navTitle: String, bodyHtml: String) {
                    writeEntry(
                        zos,
                        "OEBPS/$fileName",
                        """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="${escapeXml(safeLang)}" dir="$dirAttr">
<head><title>${escapeXml(navTitle)}</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body>
$bodyHtml
</body>
</html>""",
                    )
                    manifestItems.append("""    <item id="$id" href="$fileName" media-type="application/xhtml+xml"/>""").append('\n')
                    spineItems.append("""    <itemref idref="$id"/>""").append('\n')
                    navItems.append("""      <li><a href="$fileName">${escapeXml(navTitle)}</a></li>""").append('\n')
                }

                // 4a. Front Matter: Title Page, Copyright Page, Dedication Page
                if (cfg.includeTitlePage) {
                    val subtitleHtml = book.subtitle.trim().takeIf { it.isNotEmpty() }
                        ?.let { """<div class="front-subtitle">${escapeXml(it)}</div>""" }.orEmpty()
                    val seriesHtml = book.seriesName.trim().takeIf { it.isNotEmpty() }
                        ?.let { """<div class="front-subtitle">${escapeXml(it)}</div>""" }.orEmpty()
                    addFrontOrBackPage(
                        id = "titlepage",
                        fileName = "titlepage.xhtml",
                        navTitle = if (isRtl) "صفحة العنوان" else "Title Page",
                        bodyHtml = """<div class="front-page">
  $seriesHtml
  <div class="front-title">$safeTitle</div>
  $subtitleHtml
  <div class="chapter-ornament">$dividerGlyph</div>
  <div class="front-author">$safeAuthor</div>
</div>""",
                    )
                }

                if (cfg.includeCopyrightPage) {
                    val year = escapeXml(cfg.copyrightYear.ifBlank { "2026" })
                    val rightsLine = if (isRtl) {
                        "جميع الحقوق محفوظة © $year $safeAuthor"
                    } else {
                        "Copyright © $year $safeAuthor. All rights reserved."
                    }
                    val craftedLine = if (isRtl) {
                        "أُعدّ ونُسّق بالكامل دون اتصال عبر VÆLITH."
                    } else {
                        "Typeset offline with VÆLITH."
                    }
                    addFrontOrBackPage(
                        id = "copyright",
                        fileName = "copyright.xhtml",
                        navTitle = if (isRtl) "حقوق النشر" else "Copyright",
                        bodyHtml = """<div class="copyright-box">
  <p class="first-para">$safeTitle</p>
  <p class="first-para">$rightsLine</p>
  <p class="first-para">$craftedLine</p>
</div>""",
                    )
                }

                if (cfg.dedicationText.isNotBlank()) {
                    addFrontOrBackPage(
                        id = "dedication",
                        fileName = "dedication.xhtml",
                        navTitle = if (isRtl) "الإهداء" else "Dedication",
                        bodyHtml = """<div class="dedication-box">
  <p class="first-para">${escapeXml(cfg.dedicationText.trim())}</p>
</div>""",
                    )
                }

                // 4b. Chapter XHTML files with ornamental headers & scene breaks
                chapters.forEachIndexed { idx, note ->
                    val chId = "ch${idx + 1}"
                    val fileName = "$chId.xhtml"
                    val chTitle = escapeXml(note.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" })
                    var isFirstBodyPara = true
                    val cleanContent = VaelithParagraphAlignCodec.stripMetadata(note.content)
                    val combinedContent = buildString {
                        if (cleanContent.isNotBlank()) append(cleanContent.trim())
                        if (note.checklistItems.isNotEmpty()) {
                            if (isNotEmpty()) append("\n\n")
                            note.checklistItems.forEach { item ->
                                append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append('\n')
                            }
                        }
                    }
                    val paragraphsHtml = combinedContent
                        .replace("\r\n", "\n")
                        .split("\n")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString("\n") { line ->
                            when {
                                line == "***" || line == "---" || line == "* * *" ->
                                    """<div class="scene-break">$dividerGlyph</div>"""
                                line.startsWith("### ") ->
                                    "<h3>${formatInlineMarkdownXhtml(line.drop(4).trim())}</h3>"
                                line.startsWith("## ") ->
                                    "<h2>${formatInlineMarkdownXhtml(line.drop(3).trim())}</h2>"
                                line.startsWith("# ") ->
                                    "<h2>${formatInlineMarkdownXhtml(line.drop(2).trim())}</h2>"
                                line.startsWith("> ") ->
                                    "<blockquote><p class=\"first-para\">${formatInlineMarkdownXhtml(line.drop(2).trim())}</p></blockquote>"
                                line.startsWith("- [x] ") || line.startsWith("- [X] ") ->
                                    "<p class=\"first-para\">☑ ${formatInlineMarkdownXhtml(line.drop(6).trim())}</p>"
                                line.startsWith("- [ ] ") ->
                                    "<p class=\"first-para\">☐ ${formatInlineMarkdownXhtml(line.drop(6).trim())}</p>"
                                line.startsWith("- ") || line.startsWith("* ") ->
                                    "<p class=\"first-para\">• ${formatInlineMarkdownXhtml(line.drop(2).trim())}</p>"
                                else -> {
                                    val cls = if (isFirstBodyPara) {
                                        isFirstBodyPara = false
                                        """ class="first-para""""
                                    } else {
                                        ""
                                    }
                                    "<p$cls>${formatInlineMarkdownXhtml(line)}</p>"
                                }
                            }
                        }

                    writeEntry(
                        zos,
                        "OEBPS/$fileName",
                        """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="${escapeXml(safeLang)}" dir="$dirAttr">
<head><title>$chTitle</title><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body>
<h1 class="chapter-title">$chTitle</h1>
<div class="chapter-ornament">$dividerGlyph</div>
$paragraphsHtml
</body>
</html>""",
                    )
                    manifestItems.append("""    <item id="$chId" href="$fileName" media-type="application/xhtml+xml"/>""").append('\n')
                    spineItems.append("""    <itemref idref="$chId"/>""").append('\n')
                    navItems.append("""      <li><a href="$fileName">$chTitle</a></li>""").append('\n')
                }

                // 4c. Back Matter: About Author
                if (cfg.aboutAuthorText.isNotBlank()) {
                    val aboutTitle = if (isRtl) "عن المؤلف" else "About the Author"
                    addFrontOrBackPage(
                        id = "about",
                        fileName = "about.xhtml",
                        navTitle = aboutTitle,
                        bodyHtml = """<h1 class="chapter-title">$aboutTitle</h1>
<div class="chapter-ornament">$dividerGlyph</div>
<p class="first-para">${escapeXml(cfg.aboutAuthorText.trim())}</p>""",
                    )
                }

                // 5. OEBPS/nav.xhtml
                writeEntry(
                    zos,
                    "OEBPS/nav.xhtml",
                    """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="${escapeXml(safeLang)}" dir="$dirAttr">
<head><title>$safeTitle</title></head>
<body>
  <nav epub:type="toc" id="toc">
    <h1>$safeTitle</h1>
    <ol>
$navItems    </ol>
  </nav>
</body>
</html>""",
                )

                // 6. OEBPS/content.opf
                writeEntry(
                    zos,
                    "OEBPS/content.opf",
                    """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="pub-id">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="pub-id">$bookUid</dc:identifier>
    <dc:title>$safeTitle</dc:title>
    <dc:creator>$safeAuthor</dc:creator>
    <dc:language>${escapeXml(safeLang)}</dc:language>
    <meta property="dcterms:modified">$modifiedIsoUtc</meta>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="css" href="style.css" media-type="text/css"/>
$manifestItems  </manifest>
  <spine page-progression-direction="$pageProgression">
$spineItems  </spine>
</package>""",
                )
            }
            baos.toByteArray()
        }
    }

    private fun writeEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
}

// ==================== FOUNTAIN SCREENPLAY & LIVE TRANSCLUSION (W3.6) ====================

enum class FountainElementKind { SCENE_HEADING, CHARACTER, PARENTHETICAL, DIALOGUE, TRANSITION, ACTION }

data class FountainElement(val kind: FountainElementKind, val text: String)

object FountainScreenplayParser {
    private val SCENE_REGEX = Regex("""^(?i)(INT\.|EXT\.|EST\.|INT\./EXT\.|I/E\.|داخلي\s*-|خارجي\s*-).*""")
    private val TRANSITION_REGEX = Regex("""^(?i)(FADE IN:|FADE OUT\.|CUT TO:|DISSOLVE TO:|قطع إلى:|تلاشي).*""")

    fun parse(script: String): List<FountainElement> {
        val out = mutableListOf<FountainElement>()
        val lines = script.replace("\r\n", "\n").split("\n")
        var inDialogue = false
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) {
                inDialogue = false
                continue
            }
            when {
                SCENE_REGEX.matches(line) -> {
                    inDialogue = false
                    out += FountainElement(FountainElementKind.SCENE_HEADING, line)
                }
                TRANSITION_REGEX.matches(line) -> {
                    inDialogue = false
                    out += FountainElement(FountainElementKind.TRANSITION, line)
                }
                line.startsWith("@") || (line == line.uppercase() && line.any { it in 'A'..'Z' } && line.length <= 36 && !line.endsWith(".")) -> {
                    inDialogue = true
                    out += FountainElement(FountainElementKind.CHARACTER, line.removePrefix("@").trim())
                }
                inDialogue && line.startsWith("(") && line.endsWith(")") -> {
                    out += FountainElement(FountainElementKind.PARENTHETICAL, line)
                }
                inDialogue -> {
                    out += FountainElement(FountainElementKind.DIALOGUE, line)
                }
                else -> {
                    out += FountainElement(FountainElementKind.ACTION, line)
                }
            }
        }
        return out
    }
}

object TransclusionResolver {
    private val EMBED_REGEX = Regex("""!\[\[([^\]\n]{1,120})\]\]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")

    fun normalizeKey(title: String): String =
        title.substringBefore('|').trim().replace(WHITESPACE_REGEX, " ").lowercase(java.util.Locale.ROOT)

    /**
     * Resolves `![[Note Title]]` and `![[Note Title|Alias]]` live transclusions safely with cycle protection,
     * root-note self-cycle seeding, total expansion cap, and output character budget (anti-Billion-Laughs).
     */
    fun resolve(
        sourceContent: String,
        lookupByTitle: (String) -> String?,
        maxDepth: Int = 3,
        rootTitle: String? = null,
        maxExpansions: Int = 32,
        maxOutputChars: Int = 150_000,
    ): String {
        val seededVisited = rootTitle?.let(::normalizeKey)?.takeIf { it.isNotEmpty() }?.let { setOf(it) } ?: emptySet()
        val budget = intArrayOf(0, sourceContent.length)
        return resolveInternal(
            text = sourceContent,
            lookupByTitle = lookupByTitle,
            depth = 0,
            maxDepth = maxDepth,
            visited = seededVisited,
            maxExpansions = maxExpansions,
            maxOutputChars = maxOutputChars,
            budget = budget,
        )
    }

    private fun resolveInternal(
        text: String,
        lookupByTitle: (String) -> String?,
        depth: Int,
        maxDepth: Int,
        visited: Set<String>,
        maxExpansions: Int,
        maxOutputChars: Int,
        budget: IntArray,
    ): String {
        if (depth >= maxDepth) return text
        return EMBED_REGEX.replace(text) { m ->
            val rawInner = m.groupValues[1].trim()
            val targetTitle = rawInner.substringBefore('|').trim()
            val key = normalizeKey(targetTitle)
            if (key.isEmpty()) {
                m.value
            } else if (key in visited) {
                "[↻ $targetTitle]"
            } else if (budget[0] >= maxExpansions || budget[1] >= maxOutputChars) {
                "[… $targetTitle]"
            } else {
                val targetBody = lookupByTitle(targetTitle)
                if (targetBody == null) {
                    m.value
                } else {
                    budget[0] += 1
                    val remaining = (maxOutputChars - budget[1]).coerceAtLeast(0)
                    val safeBody = if (targetBody.length > remaining) targetBody.take(remaining) else targetBody
                    budget[1] += safeBody.length
                    resolveInternal(
                        text = safeBody,
                        lookupByTitle = lookupByTitle,
                        depth = depth + 1,
                        maxDepth = maxDepth,
                        visited = visited + key,
                        maxExpansions = maxExpansions,
                        maxOutputChars = maxOutputChars,
                        budget = budget,
                    )
                }
            }
        }
    }
}
