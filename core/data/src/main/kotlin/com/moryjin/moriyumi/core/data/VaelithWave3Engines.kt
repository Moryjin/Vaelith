package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.NoteItem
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
        for (note in notes) {
            if (note.isTrashed || note.isSecretLocked || note.isLockedContentUnavailable) continue
            if ((note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) continue
            val hits = regex.findAll(note.content).count()
            if (hits > 0) {
                totalHits += hits
                affectedIds += note.id
                updated += note.copy(
                    content = regex.replace(note.content, Regex.escapeReplacement(replacement)),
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

    private fun hasRtlScript(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' || it in '\u0590'..'\u05FF' }

    fun compileToBytes(
        book: BookProjectRecord,
        chapterNotes: List<NoteItem>,
    ): ByteArray {
        val hasArabicTitle = hasRtlScript(book.title) || chapterNotes.firstOrNull()?.let { hasRtlScript(it.title) || hasRtlScript(it.content.take(200)) } == true
        val safeLang = book.languageTag.trim().ifBlank { if (hasArabicTitle) "ar" else "en" }
        val isRtl = hasArabicTitle ||
            safeLang.startsWith("ar", ignoreCase = true) ||
            safeLang.startsWith("fa", ignoreCase = true) ||
            safeLang.startsWith("ur", ignoreCase = true) ||
            safeLang.startsWith("he", ignoreCase = true)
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
                    val paragraphsHtml = note.content
                        .replace("\r\n", "\n")
                        .split("\n")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString("\n") { line ->
                            if (line == "***" || line == "---" || line == "* * *") {
                                """<div class="scene-break">$dividerGlyph</div>"""
                            } else {
                                val cls = if (isFirstBodyPara) {
                                    isFirstBodyPara = false
                                    """ class="first-para""""
                                } else {
                                    ""
                                }
                                "<p$cls>${escapeXml(line)}</p>"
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

    /**
     * Resolves `![[Note Title]]` live transclusions safely with cycle protection (`maxDepth = 3`).
     */
    fun resolve(
        sourceContent: String,
        lookupByTitle: (String) -> String?,
        maxDepth: Int = 3,
    ): String = resolveInternal(sourceContent, lookupByTitle, depth = 0, maxDepth = maxDepth, visited = emptySet())

    private fun resolveInternal(
        text: String,
        lookupByTitle: (String) -> String?,
        depth: Int,
        maxDepth: Int,
        visited: Set<String>,
    ): String {
        if (depth >= maxDepth) return text
        return EMBED_REGEX.replace(text) { m ->
            val targetTitle = m.groupValues[1].trim()
            val key = targetTitle.lowercase()
            if (key in visited) {
                "[↻ $targetTitle]"
            } else {
                val targetBody = lookupByTitle(targetTitle)
                if (targetBody == null) {
                    m.value
                } else {
                    resolveInternal(targetBody, lookupByTitle, depth + 1, maxDepth, visited + key)
                }
            }
        }
    }
}
