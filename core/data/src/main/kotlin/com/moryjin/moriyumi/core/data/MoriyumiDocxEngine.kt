package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.EditorialReviewComment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.tr

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.SAXParserFactory

data class ImportedDocument(
    val title: String,
    val content: String,
    val sourceFormat: String,
    val extractedTags: List<String> = emptyList(),
)

data class ImportedDocxReview(
    val document: ImportedDocument,
    val comments: List<EditorialReviewComment> = emptyList(),
)

/**
 * Offline Microsoft Word (.docx) Bounded Streaming Engine.
 * - Streams `word/document.xml` directly from ZipInputStream into SAXParser with strict
 *   uncompressed byte cap (20 MB), ZIP entry cap (2,000), path-traversal checks, and XXE/DOCTYPE refusal.
 * - Exports valid Office Open XML (.docx) with native Arabic RTL (<w:bidi/> & <w:rtl/>).
 */
object MoriyumiDocxEngine {
    const val MAX_COMPRESSED_DOCX_BYTES = 25L * 1024L * 1024L
    const val MAX_UNCOMPRESSED_XML_BYTES = 20L * 1024L * 1024L
    const val MAX_ZIP_ENTRIES = 2_000
    const val MAX_OUTPUT_CHARS = 4_000_000

    /**
     * Configures XXE/DOCTYPE protections on [factory] and fails closed if the underlying
     * XML parser rejects both DOCTYPE disallowance and external-entity disabling.
     */
    fun configureSecureSaxFactory(factory: SAXParserFactory) {
        factory.isNamespaceAware = false
        factory.isValidating = false
        val disallowDoctype = runCatching {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            true
        }.getOrDefault(false)
        val noExtGeneral = runCatching {
            @Suppress("kotlin:S5332")
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false) // NOSONAR: SAX spec feature URI, not network HTTP
            true
        }.getOrDefault(false)
        val noExtParam = runCatching {
            @Suppress("kotlin:S5332")
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) // NOSONAR: SAX spec feature URI, not network HTTP
            true
        }.getOrDefault(false)
        runCatching {
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        }
        if (!disallowDoctype && !(noExtGeneral && noExtParam)) {
            throw SecurityException("XML parser does not support required XXE security features")
        }
    }

    private class BoundedZipEntryStream(
        source: InputStream,
        private val maxBytes: Long,
        private val closeUnderlying: Boolean = false,
        private val limitMessage: String = tr("حجم مستند Word المفكوك يتجاوز الحد الآمن (20 MB)"),
    ) : FilterInputStream(source) {
        private var bytesRead = 0L

        override fun read(): Int {
            val b = super.read()
            if (b != -1) {
                bytesRead++
                if (bytesRead > maxBytes) throw IllegalArgumentException(limitMessage)
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                bytesRead += n
                if (bytesRead > maxBytes) throw IllegalArgumentException(limitMessage)
            }
            return n
        }

        override fun close() {
            if (closeUnderlying) super.close()
        }
    }

    /**
     * Streaming fail-closed guard against XXE/DOCTYPE/ENTITY declarations at ANY byte offset
     * and across UTF-8 or UTF-16LE/BE encodings (strips NUL padding bytes into an uppercase rolling window).
     */
    private class DoctypeRejectingInputStream(source: InputStream) : FilterInputStream(source) {
        private val rolling = StringBuilder(64)

        private fun inspectByte(byteVal: Int) {
            if (byteVal == 0) return // Catch UTF-16LE / UTF-16BE interleaved NUL bytes
            val ch = (byteVal and 0xFF).toChar().uppercaseChar()
            rolling.append(ch)
            if (rolling.length > 48) {
                rolling.delete(0, rolling.length - 24)
            }
            if ((ch == 'E' || ch == 'Y') && (rolling.contains("<!DOCTYPE") || rolling.contains("<!ENTITY"))) {
                throw SecurityException(tr("تم رفض مستند Word لاحتوائه على تعريف DOCTYPE/ENTITY غير آمن"))
            }
        }

        override fun read(): Int {
            val b = super.read()
            if (b != -1) inspectByte(b)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                for (i in 0 until n) {
                    inspectByte(b[off + i].toInt())
                }
            }
            return n
        }

        override fun close() {
            // Keep underlying ZipInputStream open for ZipInputStream.use cleanup
        }
    }

    fun importDocx(
        input: InputStream,
        fallbackTitle: String,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_XML_BYTES,
    ): Result<ImportedDocument> = importDocxWithComments(
        input = input,
        fallbackTitle = fallbackTitle,
        maxUncompressedBytes = maxUncompressedBytes,
        parseComments = false,
    ).map { it.document }

    /**
     * Offline Editorial / Beta-Reader Review Round-Trip:
     * Streams both `word/document.xml` (including `<w:commentRangeStart>/<w:commentRangeEnd>` quoted snippets)
     * and `word/comments.xml` (`<w:comment>` margin notes) through the exact same XXE/Zip-Bomb-hardened parser.
     */
    fun importDocxWithComments(
        input: InputStream,
        fallbackTitle: String,
        maxUncompressedBytes: Long = MAX_UNCOMPRESSED_XML_BYTES,
        parseComments: Boolean = true,
    ): Result<ImportedDocxReview> = runCatching {
        val output = StringBuilder(4096)
        var foundDocumentXml = false
        var entryCount = 0

        val factory = SAXParserFactory.newInstance().also { configureSecureSaxFactory(it) }

        val quotedByCommentId = LinkedHashMap<String, StringBuilder>()
        val activeCommentIds = LinkedHashSet<String>()
        val rawComments = mutableListOf<EditorialReviewComment>()
        val maxTrackedComments = 500
        val maxConcurrentCommentRanges = 64

        val docHandler = object : DefaultHandler() {
            private var paragraphDepth = 0
            private var inText = false
            private var tableRowDepth = 0
            private var tableCellDepth = 0
            private var headingLevel = 0
            private var isListItem = false
            private val paragraphBuf = StringBuilder()
            private val cellBuf = StringBuilder()
            private val currentRowCells = mutableListOf<String>()

            override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
                throw SAXException("External XML entities (XXE) are forbidden")
            }

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "commentRangeStart" -> {
                        val cid = (attributes.getValue("w:id") ?: attributes.getValue("id"))?.trim()
                        if (!cid.isNullOrBlank() &&
                            activeCommentIds.size < maxConcurrentCommentRanges &&
                            (quotedByCommentId.containsKey(cid) || quotedByCommentId.size < maxTrackedComments)
                        ) {
                            activeCommentIds.add(cid)
                            quotedByCommentId.getOrPut(cid) { StringBuilder() }
                        }
                    }
                    "commentRangeEnd" -> {
                        val cid = (attributes.getValue("w:id") ?: attributes.getValue("id"))?.trim()
                        if (!cid.isNullOrBlank()) activeCommentIds.remove(cid)
                    }
                    "tr" -> {
                        tableRowDepth++
                        if (tableRowDepth == 1) currentRowCells.clear()
                    }
                    "tc" -> {
                        tableCellDepth++
                        if (tableCellDepth == 1) cellBuf.setLength(0)
                    }
                    "p" -> {
                        paragraphDepth++
                        if (paragraphDepth == 1) {
                            headingLevel = 0
                            isListItem = false
                            paragraphBuf.setLength(0)
                        } else if (paragraphBuf.isNotEmpty() && !paragraphBuf.endsWith("\n")) {
                            paragraphBuf.append("\n")
                        }
                    }
                    "pStyle" -> {
                        if (paragraphDepth == 1) {
                            val v = attributes.getValue("w:val") ?: attributes.getValue("val") ?: ""
                            when {
                                v.equals("Heading1", true) || v.equals("Title", true) || v == "1" -> headingLevel = 1
                                v.equals("Heading2", true) || v.equals("Subtitle", true) || v == "2" -> headingLevel = 2
                                v.equals("Heading3", true) || v == "3" -> headingLevel = 3
                            }
                        }
                    }
                    "numPr" -> if (paragraphDepth == 1) isListItem = true
                    "t" -> inText = true
                    "tab" -> if (paragraphDepth > 0) paragraphBuf.append("    ")
                    "br", "cr" -> if (paragraphDepth > 0) paragraphBuf.append("\n")
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText && paragraphDepth > 0) {
                    if (output.length + paragraphBuf.length + cellBuf.length + length > MAX_OUTPUT_CHARS) {
                        throw IllegalArgumentException(tr("النص المستخرج من مستند Word يتجاوز الحد الأقصى المسموح"))
                    }
                    paragraphBuf.append(ch, start, length)
                    if (activeCommentIds.isNotEmpty()) {
                        val iter = activeCommentIds.iterator()
                        while (iter.hasNext()) {
                            val cid = iter.next()
                            val sb = quotedByCommentId[cid] ?: continue
                            val remaining = 240 - sb.length
                            if (remaining <= 0) {
                                iter.remove()
                            } else {
                                sb.append(ch, start, length.coerceAtMost(remaining))
                                if (sb.length >= 240) iter.remove()
                            }
                        }
                    }
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "t" -> inText = false
                    "p" -> {
                        if (paragraphDepth > 0) paragraphDepth--
                        if (paragraphDepth == 0) {
                            val line = paragraphBuf.toString().trim()
                            if (tableCellDepth > 0) {
                                if (line.isNotEmpty()) {
                                    if (cellBuf.isNotEmpty()) cellBuf.append(" ")
                                    cellBuf.append(line)
                                }
                            } else if (line.isNotEmpty()) {
                                val formatted = when {
                                    headingLevel == 1 -> "# $line"
                                    headingLevel == 2 -> "## $line"
                                    headingLevel == 3 -> "### $line"
                                    isListItem -> "- $line"
                                    else -> line
                                }
                                if (output.isNotEmpty()) output.append("\n\n")
                                output.append(formatted)
                            }
                        }
                    }
                    "tc" -> {
                        if (tableCellDepth > 0) tableCellDepth--
                        if (tableCellDepth == 0 && tableRowDepth > 0) {
                            currentRowCells.add(cellBuf.toString().trim())
                        }
                    }
                    "tr" -> {
                        if (tableRowDepth > 0) tableRowDepth--
                        if (tableRowDepth == 0 && currentRowCells.any { it.isNotEmpty() }) {
                            if (output.isNotEmpty()) output.append("\n")
                            output.append("| ")
                            output.append(currentRowCells.joinToString(" | "))
                            output.append(" |")
                        }
                    }
                }
            }
        }

        val commentsHandler = object : DefaultHandler() {
            private var inComment = false
            private var inText = false
            private var curId = ""
            private var curAuthor = ""
            private var curDate = ""
            private val curBuf = StringBuilder()

            override fun resolveEntity(publicId: String?, systemId: String?): InputSource {
                throw SAXException("External XML entities (XXE) are forbidden")
            }

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "comment" -> {
                        inComment = true
                        curId = (attributes.getValue("w:id") ?: attributes.getValue("id") ?: "${rawComments.size + 1}").trim()
                        curAuthor = (attributes.getValue("w:author") ?: attributes.getValue("author") ?: "").trim()
                        curDate = (attributes.getValue("w:date") ?: attributes.getValue("date") ?: "").trim().take(10)
                        curBuf.setLength(0)
                    }
                    "t" -> if (inComment) inText = true
                    "br", "cr" -> if (inComment) curBuf.append("\n")
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inComment && inText && curBuf.length < 4000) {
                    curBuf.append(ch, start, length.coerceAtMost(4000 - curBuf.length))
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val tag = qName.substringAfter(':')
                when (tag) {
                    "t" -> inText = false
                    "p" -> if (inComment && curBuf.isNotEmpty()) curBuf.append("\n")
                    "comment" -> {
                        val txt = curBuf.toString().trim()
                        if (txt.isNotEmpty() && rawComments.size < 500) {
                            rawComments += EditorialReviewComment(
                                id = curId,
                                author = curAuthor.ifBlank { tr("مراجع") },
                                dateIso = curDate,
                                quotedSnippet = "",
                                commentText = txt,
                            )
                        }
                        inComment = false
                    }
                }
            }
        }

        val boundedCompressed = BoundedZipEntryStream(
            source = input,
            maxBytes = MAX_COMPRESSED_DOCX_BYTES,
            closeUnderlying = true,
            limitMessage = tr("حجم ملف Word المضغوط يتجاوز الحد الآمن (25 MB)"),
        )
        var totalSkippedUncompressed = 0L
        var foundCommentsXml = false
        ZipInputStream(boundedCompressed).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { tr("أرشيف Word يحتوي عدداً غير آمن من العناصر") }
                val name = entry.name.orEmpty()
                require(
                    name.isNotBlank() &&
                        name.split('/', '\\').none { it == ".." } &&
                        !name.contains('\u0000') &&
                        !name.contains(':') &&
                        !name.startsWith("/") &&
                        !name.startsWith("\\"),
                ) {
                    tr("اسم عنصر غير آمن داخل ملف Word")
                }
                when {
                    !foundDocumentXml && name.equals("word/document.xml", ignoreCase = true) -> {
                        foundDocumentXml = true
                        val bounded = BoundedZipEntryStream(zis, maxUncompressedBytes)
                        val guarded = DoctypeRejectingInputStream(bounded)
                        factory.newSAXParser().parse(guarded, docHandler)
                    }
                    parseComments && !foundCommentsXml && name.equals("word/comments.xml", ignoreCase = true) -> {
                        foundCommentsXml = true
                        val bounded = BoundedZipEntryStream(zis, (maxUncompressedBytes / 4L).coerceAtLeast(1024L * 1024L))
                        val guarded = DoctypeRejectingInputStream(bounded)
                        factory.newSAXParser().parse(guarded, commentsHandler)
                    }
                    entry.isDirectory -> Unit
                    else -> {
                        val skipBudget = (maxUncompressedBytes - totalSkippedUncompressed).coerceAtLeast(0L)
                        val drained = VaelithApi24Compat.drainZipEntryBounded(zis, skipBudget)
                        require(drained >= 0L) { tr("حجم ملف Word المفكوك يتجاوز الحد الآمن") }
                        totalSkippedUncompressed += drained
                    }
                }
                zis.closeEntry()
                if (foundDocumentXml && (!parseComments || foundCommentsXml)) break
                entry = zis.nextEntry
            }
        }
        require(foundDocumentXml) { tr("الملف ليس مستند Word (.docx) صالحاً أو أنه محمي بكلمة مرور") }

        val cleanBody = output.toString().trim()
        require(cleanBody.isNotEmpty()) { tr("مستند Word فارغ ولا يحتوي على نص مقروء") }
        val cleanTitle = fallbackTitle
            .removeSuffix(".docx")
            .removeSuffix(".DOCX")
            .trim()
            .ifBlank { tr("مستند Word مستورد") }

        val enrichedComments = rawComments.map { comment ->
            val snippet = quotedByCommentId[comment.id]?.toString()?.trim().orEmpty()
            if (snippet.isNotEmpty()) comment.copy(quotedSnippet = snippet) else comment
        }

        ImportedDocxReview(
            document = ImportedDocument(
                title = cleanTitle,
                content = cleanBody,
                sourceFormat = "DOCX",
            ),
            comments = enrichedComments,
        )
    }

    /**
     * Exports a structured offline Beta-Reader / Editor Review Packet (`.docx`)
     * so editors can add native Word/Docs margin comments and return the `.docx` to VÆLITH.
     */
    fun exportReviewPacketDocx(
        bookTitle: String,
        authorName: String,
        chapters: List<NoteItem>,
        output: OutputStream,
    ) {
        val body = buildString {
            appendLine("> نسخة مراجعة تحريرية — مُصدّرة من VÆLITH بدون إنترنت")
            if (authorName.isNotBlank()) appendLine("> المؤلف: ${authorName.trim()}")
            appendLine("> أضف تعليقاتك في هامش المستند (Comments) وأعد الملف لاستيرادها تلقائياً داخل VÆLITH.")
            appendLine()
            chapters.forEachIndexed { idx, ch ->
                appendLine("## ${idx + 1}. ${ch.title.ifBlank { "الفصل ${idx + 1}" }}")
                appendLine()
                if (ch.content.isNotBlank()) appendLine(ch.content.trim())
                val extraChecklist = filterNonDuplicateChecklistItems(ch.content, ch.checklistItems)
                if (extraChecklist.isNotEmpty()) {
                    if (ch.content.isNotBlank()) appendLine()
                    extraChecklist.forEach { item ->
                        appendLine(if (item.isDone) "- [x] ${item.text.trim()}" else "- [ ] ${item.text.trim()}")
                    }
                }
                appendLine()
            }
        }.trim()
        exportDocx(
            title = bookTitle.ifBlank { tr("نسخة مراجعة فاليث") },
            content = body,
            output = output,
        )
    }

    fun exportDocx(
        title: String,
        content: String,
        output: OutputStream,
        checklistItems: List<com.moryjin.moriyumi.core.model.ChecklistItem> = emptyList(),
    ) {
        val extraChecklist = filterNonDuplicateChecklistItems(content, checklistItems)
        val fullContent = buildString {
            if (content.isNotBlank()) append(content.trim())
            if (extraChecklist.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                extraChecklist.forEach { item ->
                    append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append('\n')
                }
            }
        }
        val docXml = buildDocumentXml(title, fullContent)
        ZipOutputStream(output).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", CONTENT_TYPES_XML)
            writeZipEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            writeZipEntry(zos, "word/_rels/document.xml.rels", DOC_RELS_XML)
            writeZipEntry(zos, "word/styles.xml", STYLES_XML)
            writeZipEntry(zos, "word/document.xml", docXml)
        }
    }

    private val existingTaskLineRegex = Regex("""^\s*[-*]\s+\[[ xX]\]\s+(.+)$""")

    private fun filterNonDuplicateChecklistItems(
        content: String,
        items: List<com.moryjin.moriyumi.core.model.ChecklistItem>,
    ): List<com.moryjin.moriyumi.core.model.ChecklistItem> {
        if (items.isEmpty() || content.isBlank()) return items
        val existing = content.lines().mapNotNull { line ->
            existingTaskLineRegex.matchEntire(line)?.groupValues?.get(1)?.trim()
        }.toHashSet()
        return items.filterNot { it.text.trim() in existing }
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun buildDocumentXml(title: String, content: String): String {
        val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(content)
        val cleanContent = decoded.text
        val lineAligns = decoded.alignments
        val sb = StringBuilder(cleanContent.length * 2 + 1024)
        sb.append(
            """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
            <w:body>
            """.trimIndent(),
        )
        val cleanTitle = title.trim()
        if (cleanTitle.isNotEmpty()) {
            appendParagraphXml(sb, cleanTitle, style = "Heading1", bold = true)
        }
        val lines = cleanContent.replace("\r\n", "\n").split("\n")
        lines.forEachIndexed { lineIdx, rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                sb.append("<w:p/>")
                return@forEachIndexed
            }
            val align = lineAligns[lineIdx]
            when {
                trimmed.startsWith("### ") -> appendParagraphXml(sb, trimmed.drop(4), style = "Heading3", bold = true, align = align)
                trimmed.startsWith("## ") -> appendParagraphXml(sb, trimmed.drop(3), style = "Heading2", bold = true, align = align)
                trimmed.startsWith("# ") -> appendParagraphXml(sb, trimmed.drop(2), style = "Heading1", bold = true, align = align)
                trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") ->
                    appendParagraphXml(sb, "☑ ${trimmed.drop(6)}", style = null, bold = false, align = align)
                trimmed.startsWith("- [ ] ") ->
                    appendParagraphXml(sb, "☐ ${trimmed.drop(6)}", style = null, bold = false, align = align)
                trimmed.startsWith("- ") || trimmed.startsWith("* ") ->
                    appendParagraphXml(sb, "• ${trimmed.drop(2)}", style = null, bold = false, align = align)
                trimmed.startsWith("> ") ->
                    appendParagraphXml(sb, trimmed.drop(2), style = "Quote", bold = false, align = align)
                else ->
                    appendParagraphXml(sb, trimmed.replace("**", ""), style = null, bold = false, align = align)
            }
        }
        val docHasRtl = containsArabic(cleanTitle) || containsArabic(cleanContent)
        sb.append(if (docHasRtl) "<w:sectPr><w:bidi/></w:sectPr>" else "<w:sectPr/>")
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun appendParagraphXml(
        sb: StringBuilder,
        text: String,
        style: String?,
        bold: Boolean,
        align: com.moryjin.moriyumi.core.model.WritingTextAlign? = null,
    ) {
        val isRtl = containsArabic(text)
        sb.append("<w:p><w:pPr>")
        if (style != null) {
            sb.append("<w:pStyle w:val=\"").append(style).append("\"/>")
        }
        if (isRtl) {
            sb.append("<w:bidi/>")
        }
        val jcVal = when (align) {
            com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> "center"
            com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> "right"
            com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> "left"
            com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> "both"
            com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> if (isRtl) "right" else null
        }
        if (jcVal != null) {
            sb.append("<w:jc w:val=\"").append(jcVal).append("\"/>")
        }
        sb.append("</w:pPr><w:r><w:rPr>")
        if (bold) sb.append("<w:b/><w:bCs/>")
        if (isRtl) sb.append("<w:rtl/>")
        sb.append("</w:rPr><w:t xml:space=\"preserve\">")
        sb.append(escapeXml(text))
        sb.append("</w:t></w:r></w:p>")
    }

    private fun containsArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' }

    private fun escapeXml(s: String): String {
        val out = StringBuilder(s.length + 16)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch.isHighSurrogate()) {
                if (i + 1 < s.length && s[i + 1].isLowSurrogate()) {
                    out.append(ch).append(s[i + 1])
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
            when (ch) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n') out.append(ch)
            }
            i++
        }
        return out.toString()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private const val DOC_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:bCs/><w:sz w:val="36"/><w:szCs w:val="36"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:bCs/><w:sz w:val="30"/><w:szCs w:val="30"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:rPr><w:b/><w:bCs/><w:sz w:val="26"/><w:szCs w:val="26"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Quote"><w:name w:val="Quote"/><w:rPr><w:i/><w:iCs/><w:color w:val="555555"/></w:rPr></w:style>
</w:styles>"""
}
