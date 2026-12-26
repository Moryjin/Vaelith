package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.moryjin.moriyumi.core.data.ImportedDocument
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream

/**
 * 100% Offline PDF Import & Pro Arabic RTL PDF Export Engine for Moriyumi v4.0.
 * Uses PDFBox-Android (Apache 2.0, zero internet permission) for streaming page-by-page text
 * extraction and Android native PdfDocument for RTL-aligned multi-page exports.
 */
object MoriyumiPdfEngine {
    const val MAX_PDF_BYTES = 50L * 1024L * 1024L
    const val MAX_PDF_PAGES = 400
    const val MAX_OUTPUT_CHARS = 4_000_000

    class BoundedPdfInputStream(
        source: InputStream,
        private val maxBytes: Long = MAX_PDF_BYTES,
    ) : FilterInputStream(source) {
        private var bytesRead = 0L

        override fun read(): Int {
            val b = super.read()
            if (b != -1) {
                bytesRead++
                if (bytesRead > maxBytes) {
                    throw IllegalArgumentException(tr("حجم ملف PDF يتجاوز الحد الآمن (50 ميجابايت)"))
                }
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = super.read(b, off, len)
            if (n > 0) {
                bytesRead += n
                if (bytesRead > maxBytes) {
                    throw IllegalArgumentException(tr("حجم ملف PDF يتجاوز الحد الآمن (50 ميجابايت)"))
                }
            }
            return n
        }
    }

    fun validatePdfHeader(headerBytes: ByteArray, length: Int = headerBytes.size): Result<Unit> = runCatching {
        val len = length.coerceAtMost(headerBytes.size)
        require(len >= 5) { tr("ملف PDF تالف أو فارغ") }
        val head = String(headerBytes, 0, len.coerceAtMost(1024), Charsets.ISO_8859_1)
        require(head.contains("%PDF-")) { tr("الملف ليس مستند PDF صالحاً (ترويسة %PDF- مفقودة)") }
    }

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensureInit(context: Context) {
        if (!pdfBoxInitialized) {
            synchronized(this) {
                if (!pdfBoxInitialized) {
                    runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
                    pdfBoxInitialized = true
                }
            }
        }
    }

    private fun readHeaderFully(stream: PushbackInputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = stream.read(buf, total, buf.size - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    fun importPdfText(
        context: Context,
        input: InputStream,
        fallbackTitle: String,
    ): Result<ImportedDocument> = runCatching {
        ensureInit(context)
        val bounded = BoundedPdfInputStream(input, MAX_PDF_BYTES)
        val pushback = PushbackInputStream(bounded, 1024)
        val header = ByteArray(1024)
        val headerRead = readHeaderFully(pushback, header)
        validatePdfHeader(header, headerRead.coerceAtLeast(0)).getOrThrow()
        if (headerRead > 0) pushback.unread(header, 0, headerRead)

        PDDocument.load(pushback).use { doc ->
            if (doc.isEncrypted) {
                error(tr("ملف PDF محمي بكلمة مرور ولا يمكن استخراج نصه مباشرة"))
            }
            val pageCount = doc.numberOfPages.coerceAtLeast(0)
            if (pageCount == 0) error(tr("ملف PDF لا يحتوي على صفحات"))

            val stripper = PDFTextStripper().apply {
                sortByPosition = true
            }
            val maxPages = pageCount.coerceAtMost(MAX_PDF_PAGES)
            val sb = StringBuilder((maxPages * 800).coerceAtMost(1_000_000))
            for (p in 1..maxPages) {
                stripper.startPage = p
                stripper.endPage = p
                val pageText = stripper.getText(doc).trim()
                if (pageText.isNotEmpty()) {
                    if (sb.length + pageText.length > MAX_OUTPUT_CHARS) {
                        error(trf("النص المستخرج من ملف PDF يتجاوز الحد الآمن (%1\$s حرف)", MAX_OUTPUT_CHARS))
                    }
                    if (sb.isNotEmpty()) sb.append("\n\n")
                    if (pageCount > 1) {
                        sb.append(tr("## صفحة ")).append(p).append("\n\n")
                    }
                    sb.append(pageText)
                }
            }
            if (pageCount > MAX_PDF_PAGES) {
                sb.append("\n\n> ").append(trf("ملاحظة: تم استيراد أول %1\$s صفحة فقط من أصل %2\$s صفحة للحفاظ على الأداء.", MAX_PDF_PAGES, pageCount))
            }
            val extracted = sb.toString().trim()
            require(extracted.isNotEmpty()) {
                tr("ملف PDF يحتوي على صور ممسوحة ضوئياً فقط ولا يوجد به نص قابل للاستخراج (يمكنك فتحه داخل عارض PDF المدمج)")
            }
            val cleanTitle = fallbackTitle
                .removeSuffix(".pdf")
                .removeSuffix(".PDF")
                .trim()
                .ifBlank { deriveDisplayTitle("", extracted) }

            ImportedDocument(
                title = cleanTitle,
                content = extracted,
                sourceFormat = "PDF",
            )
        }
    }

    data class PdfSearchHit(
        val pageIndex: Int,
        val snippet: String,
    )

    /**
     * 100% Offline per-page text search across a PDF document using PDFBox-Android.
     */
    fun searchPdfPages(
        context: Context,
        input: InputStream,
        query: String,
        maxHits: Int = 50,
    ): Result<List<PdfSearchHit>> = runCatching {
        val q = query.trim().take(256)
        if (q.isEmpty()) return@runCatching emptyList()
        ensureInit(context)
        val bounded = BoundedPdfInputStream(input, MAX_PDF_BYTES)
        val pushback = PushbackInputStream(bounded, 1024)
        val header = ByteArray(1024)
        val headerRead = readHeaderFully(pushback, header)
        validatePdfHeader(header, headerRead.coerceAtLeast(0)).getOrThrow()
        if (headerRead > 0) pushback.unread(header, 0, headerRead)
        PDDocument.load(pushback).use { doc ->
            if (doc.isEncrypted) return@runCatching emptyList()
            val total = doc.numberOfPages.coerceAtMost(MAX_PDF_PAGES)
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            val hits = mutableListOf<PdfSearchHit>()
            for (p in 1..total) {
                if (hits.size >= maxHits) break
                stripper.startPage = p
                stripper.endPage = p
                val text = runCatching { stripper.getText(doc) }.getOrNull().orEmpty()
                val idx = text.indexOf(q, ignoreCase = true)
                if (idx >= 0) {
                    val start = (idx - 32).coerceAtLeast(0)
                    val end = (idx + q.length + 48).coerceAtMost(text.length)
                    val snippet = text.substring(start, end).replace(Regex("""\s+"""), " ").trim()
                    hits.add(PdfSearchHit(pageIndex = p - 1, snippet = snippet))
                }
            }
            hits
        }
    }

    fun exportArabicRtlPdf(
        title: String,
        content: String,
        output: OutputStream,
    ) {
        val doc = PdfDocument()
        var activePage: PdfDocument.Page? = null
        try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 44
            val textWidth = pageWidth - (margin * 2)

            val h1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#181A20")
                textSize = 19f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2E234E")
                textSize = 15.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2B2E38")
                textSize = 12.5f
            }
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#4D5263")
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A882FF")
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7A8091")
                textSize = 9.5f
            }

            val decodedContent = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(content)
            val cleanTitle = deriveDisplayTitle(title, decodedContent.text)
            val lines = decodedContent.text.replace("\r\n", "\n").split("\n")
            val lineAligns = decodedContent.alignments

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            activePage = page
            var canvas = page.canvas

            fun drawFooter() {
                canvas.drawText("VÆLITH  ·  $pageNum", margin.toFloat(), (pageHeight - 24).toFloat(), footerPaint)
            }

            fun nextPage(): Float {
                drawFooter()
                doc.finishPage(page)
                activePage = null
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                activePage = page
                canvas = page.canvas
                return 46f
            }

            canvas.drawRect(margin.toFloat(), 32f, (pageWidth - margin).toFloat(), 36f, accentPaint)
            val titleIsRtl = hasArabic(cleanTitle)
            val titleLayout = StaticLayout.Builder.obtain(cleanTitle, 0, cleanTitle.length, h1Paint, textWidth)
                .setTextDirection(
                    if (titleIsRtl) android.text.TextDirectionHeuristics.RTL
                    else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.15f)
                .build()
            canvas.save()
            canvas.translate(margin.toFloat(), 48f)
            titleLayout.draw(canvas)
            canvas.restore()

            var cursorY = 58f + titleLayout.height

            lines.forEachIndexed { lineIdx, raw ->
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    cursorY += 10f
                    if (cursorY > pageHeight - 64) cursorY = nextPage()
                    return@forEachIndexed
                }
                val (paint, displayText, extraTop) = when {
                    trimmed.startsWith("# ") -> Triple(h1Paint, trimmed.drop(2), 8f)
                    trimmed.startsWith("## ") -> Triple(h2Paint, trimmed.drop(3), 6f)
                    trimmed.startsWith("### ") -> Triple(h2Paint, trimmed.drop(4), 4f)
                    trimmed.startsWith("- [x] ") || trimmed.startsWith("- [X] ") -> Triple(bodyPaint, "☑ ${trimmed.drop(6)}", 2f)
                    trimmed.startsWith("- [ ] ") -> Triple(bodyPaint, "☐ ${trimmed.drop(6)}", 2f)
                    trimmed.startsWith("> ") -> Triple(quotePaint, trimmed.drop(2), 3f)
                    else -> Triple(bodyPaint, trimmed.replace("**", ""), 0f)
                }
                val isRtl = hasArabic(displayText)
                val lineLayoutAlign = when (lineAligns[lineIdx]) {
                    com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                    com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT ->
                        if (isRtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE
                    com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT ->
                        if (isRtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
                val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, paint, textWidth)
                    .setTextDirection(
                        if (isRtl) android.text.TextDirectionHeuristics.RTL
                        else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                    )
                    .setAlignment(lineLayoutAlign)
                    .setLineSpacing(3f, 1.25f)
                    .build()

                if (cursorY + extraTop + layout.height > pageHeight - 60 && cursorY > 48f && layout.height <= pageHeight - 106) {
                    cursorY = nextPage()
                }
                cursorY += extraTop
                cursorY = drawStaticLayoutPaginated(
                    layout = layout,
                    startY = cursorY,
                    topResetY = 46f,
                    maxBottomY = (pageHeight - 60).toFloat(),
                    leftXProvider = { margin.toFloat() },
                    canvasProvider = { canvas },
                    onNextPage = { nextPage() },
                    onChunkDecor = if (trimmed.startsWith("> ")) {
                        { cv, chunkY, chunkH ->
                            val barX = if (isRtl) (pageWidth - margin + 4).toFloat() else (margin - 7).toFloat()
                            cv.drawRect(barX, chunkY, barX + 3f, chunkY + chunkH, accentPaint)
                        }
                    } else {
                        null
                    },
                ) + 5f
            }

            drawFooter()
            doc.finishPage(page)
            activePage = null
            doc.writeTo(output)
        } finally {
            activePage?.let { p -> runCatching { doc.finishPage(p) } }
            runCatching { doc.close() }
        }
    }

    private fun drawStaticLayoutPaginated(
        layout: StaticLayout,
        startY: Float,
        topResetY: Float,
        maxBottomY: Float,
        leftXProvider: () -> Float,
        canvasProvider: () -> android.graphics.Canvas?,
        onNextPage: () -> Float,
        onChunkDecor: ((android.graphics.Canvas, Float, Float) -> Unit)? = null,
    ): Float {
        if (layout.lineCount <= 0) return startY
        var y = startY
        var chunkStartLine = 0
        var chunkStartTop = layout.getLineTop(0)

        fun flushChunk(endLineExclusive: Int) {
            if (endLineExclusive <= chunkStartLine) return
            val cv = canvasProvider() ?: return
            val chunkBottom = layout.getLineBottom(endLineExclusive - 1)
            val chunkH = (chunkBottom - chunkStartTop).toFloat().coerceAtLeast(1f)
            onChunkDecor?.invoke(cv, y, chunkH)
            val left = leftXProvider()
            cv.save()
            cv.translate(left, y - chunkStartTop.toFloat())
            cv.clipRect(0f, chunkStartTop.toFloat(), layout.width.toFloat() + 4f, chunkBottom.toFloat())
            layout.draw(cv)
            cv.restore()
            y += chunkH
        }

        for (lineIdx in 0 until layout.lineCount) {
            val lineBottom = layout.getLineBottom(lineIdx)
            val neededH = (lineBottom - chunkStartTop).toFloat()
            if (y + neededH > maxBottomY) {
                if (lineIdx > chunkStartLine) {
                    flushChunk(lineIdx)
                    y = onNextPage()
                    chunkStartLine = lineIdx
                    chunkStartTop = layout.getLineTop(lineIdx)
                } else if (y > topResetY + 1f) {
                    y = onNextPage()
                }
            }
        }
        flushChunk(layout.lineCount)
        return y
    }

    /**
     * Atticus-style Print-Ready Book Typesetting PDF Engine (100% offline):
     * - Standard book trim sizes (5×8", 5.5×8.5", 6×9", A5, A4)
     * - Mirrored inner/outer binding gutter margins (RTL binds on right, LTR binds on left)
     * - Front Matter (Title Page, Copyright Page, Dedication Page, Auto Table of Contents)
     * - Ornamental chapter openers, scene-break dividers, alternating running headers & centered folios
     * - Back Matter (About the Author)
     */
    fun exportTypesetBookPdf(
        book: com.moryjin.moriyumi.core.model.BookProjectRecord,
        chapterNotes: List<com.moryjin.moriyumi.core.model.NoteItem>,
        output: OutputStream,
        customTypeface: Typeface? = null,
    ) {
        val cfg = book.typesetting
        val pageWidth = cfg.trimSize.widthPt
        val pageHeight = cfg.trimSize.heightPt
        val hasRtlContent = hasArabic(book.title) || chapterNotes.any {
            hasArabic(it.title) || hasArabic(it.content.take(400)) || it.checklistItems.any { c -> hasArabic(c.text) }
        }
        val hasLatinContent = book.title.any { it in 'A'..'Z' || it in 'a'..'z' } || chapterNotes.any {
            it.title.any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' } ||
                it.content.take(400).any { ch -> ch in 'A'..'Z' || ch in 'a'..'z' }
        }
        val langRtl = book.languageTag.startsWith("ar", ignoreCase = true) ||
            book.languageTag.startsWith("fa", ignoreCase = true) ||
            book.languageTag.startsWith("ur", ignoreCase = true) ||
            book.languageTag.startsWith("he", ignoreCase = true)
        val isRtl = hasRtlContent || (langRtl && !hasLatinContent)
        val innerMargin = if (cfg.mirroredGutterMargins) 56f else 44f
        val outerMargin = if (cfg.mirroredGutterMargins) 38f else 44f
        val topMargin = 54f
        val bottomMargin = 50f
        val textWidth = (pageWidth - innerMargin - outerMargin).toInt().coerceAtLeast(160)
        val bodyPt = cfg.bodyFontSizePt.coerceIn(9f, 16f)
        val divider = cfg.dividerStyle.glyph
        val baseFamily = customTypeface ?: Typeface.SERIF

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181A20")
            textSize = (bodyPt * 1.9f).coerceAtMost(24f)
            typeface = Typeface.create(baseFamily, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#57534E")
            textSize = bodyPt * 1.05f
            typeface = Typeface.create(baseFamily, Typeface.ITALIC)
        }
        val chapterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C1917")
            textSize = (bodyPt * 1.45f).coerceAtMost(19f)
            typeface = Typeface.create(baseFamily, Typeface.BOLD)
        }
        val ornamentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E48DB")
            textSize = bodyPt * 1.05f
            typeface = Typeface.create(baseFamily, Typeface.NORMAL)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F232B")
            textSize = bodyPt
            typeface = Typeface.create(baseFamily, Typeface.NORMAL)
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#78716C")
            textSize = 8.5f
            typeface = Typeface.create(baseFamily, Typeface.ITALIC)
        }
        val folioPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D6D3D1")
            strokeWidth = 0.6f
        }

        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        try {
            var pageNum = 0
            var canvas: android.graphics.Canvas? = null

            fun leftMarginFor(pNum: Int): Float {
                if (!cfg.mirroredGutterMargins) return outerMargin
                // Odd pages in LTR have binding gutter on the left; in RTL books, odd pages bind on the right.
                val oddPage = (pNum % 2) == 1
                return if (isRtl) {
                    if (oddPage) outerMargin else innerMargin
                } else {
                    if (oddPage) innerMargin else outerMargin
                }
            }

            fun makeLayout(
                text: String,
                paint: TextPaint,
                width: Int = textWidth,
                align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
                rtl: Boolean = isRtl || hasArabic(text),
            ): StaticLayout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setTextDirection(
                    if (rtl) android.text.TextDirectionHeuristics.RTL
                    else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                )
                .setAlignment(align)
                .setLineSpacing(2.5f, 1.32f)
                .build()

            fun finishCurrentPage(drawFolio: Boolean) {
                val curCanvas = canvas ?: return
                val curPage = page ?: return
                if (drawFolio) {
                    curCanvas.drawText(pageNum.toString(), pageWidth / 2f, pageHeight - 24f, folioPaint)
                }
                doc.finishPage(curPage)
                page = null
                canvas = null
            }

            fun startNewPage(runningHeader: String? = null, drawFolio: Boolean = true): Float {
                finishCurrentPage(drawFolio)
                pageNum++
                val p = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                page = p
                val cv = p.canvas
                canvas = cv
                val left = leftMarginFor(pageNum)
                if (cfg.runningHeaderEnabled && !runningHeader.isNullOrBlank()) {
                    val hdrLayout = StaticLayout.Builder.obtain(runningHeader.take(56), 0, runningHeader.take(56).length, headerPaint, textWidth)
                        .setTextDirection(
                            if (isRtl || hasArabic(runningHeader)) android.text.TextDirectionHeuristics.RTL
                            else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                        )
                        .setAlignment(Layout.Alignment.ALIGN_CENTER)
                        .setMaxLines(1)
                        .setEllipsize(android.text.TextUtils.TruncateAt.END)
                        .build()
                    cv.save()
                    cv.translate(left, 22f)
                    hdrLayout.draw(cv)
                    cv.restore()
                    cv.drawLine(left, 38f, left + textWidth, 38f, rulePaint)
                }
                return topMargin
            }

            fun drawCenteredBlock(text: String, paint: TextPaint, y: Float): Float {
                val cv = canvas ?: return y
                val left = leftMarginFor(pageNum)
                val layout = makeLayout(text, paint, textWidth, Layout.Alignment.ALIGN_CENTER)
                cv.save()
                cv.translate(left, y)
                layout.draw(cv)
                cv.restore()
                return y + layout.height
            }

            val bookTitle = book.title.ifBlank { "VÆLITH" }
            val bookAuthor = book.author.ifBlank { "VÆLITH Author" }

            // 1. Title Page
            if (cfg.includeTitlePage) {
                startNewPage(runningHeader = null, drawFolio = false)
                var y = pageHeight * 0.28f
                if (book.seriesName.isNotBlank()) {
                    y = drawCenteredBlock(book.seriesName.trim(), subtitlePaint, y) + 12f
                }
                y = drawCenteredBlock(bookTitle, titlePaint, y) + 10f
                if (book.subtitle.isNotBlank()) {
                    y = drawCenteredBlock(book.subtitle.trim(), subtitlePaint, y) + 14f
                }
                y = drawCenteredBlock(divider, ornamentPaint, y + 6f) + 28f
                drawCenteredBlock(bookAuthor, chapterPaint, y)
                finishCurrentPage(drawFolio = false)
            }

            // 2. Copyright Page
            if (cfg.includeCopyrightPage) {
                startNewPage(runningHeader = null, drawFolio = false)
                var y = pageHeight * 0.62f
                val year = cfg.copyrightYear.ifBlank { "2026" }
                val lines = if (isRtl) {
                    listOf(
                        bookTitle,
                        "جميع الحقوق محفوظة © $year $bookAuthor",
                        "تم التنسيق والإخراج للطباعة أوفلاين عبر VÆLITH.",
                    )
                } else {
                    listOf(
                        bookTitle,
                        "Copyright © $year $bookAuthor. All rights reserved.",
                        "Typeset offline with VÆLITH.",
                    )
                }
                for (ln in lines) {
                    val layout = makeLayout(ln, subtitlePaint, textWidth)
                    y = drawStaticLayoutPaginated(
                        layout = layout,
                        startY = y,
                        topResetY = topMargin,
                        maxBottomY = pageHeight - bottomMargin,
                        leftXProvider = { leftMarginFor(pageNum) },
                        canvasProvider = { canvas },
                        onNextPage = { startNewPage(runningHeader = null, drawFolio = false) },
                    ) + 6f
                }
                finishCurrentPage(drawFolio = false)
            }

            // 3. Dedication Page
            if (cfg.dedicationText.isNotBlank()) {
                startNewPage(runningHeader = null, drawFolio = false)
                val dedLayout = makeLayout(cfg.dedicationText.trim(), subtitlePaint, textWidth, Layout.Alignment.ALIGN_CENTER)
                val dedStartY = if (dedLayout.height > pageHeight * 0.45f) topMargin + 20f else pageHeight * 0.36f
                drawStaticLayoutPaginated(
                    layout = dedLayout,
                    startY = dedStartY,
                    topResetY = topMargin,
                    maxBottomY = pageHeight - bottomMargin,
                    leftXProvider = { leftMarginFor(pageNum) },
                    canvasProvider = { canvas },
                    onNextPage = { startNewPage(runningHeader = null, drawFolio = false) },
                )
                finishCurrentPage(drawFolio = false)
            }

            // 4. Table of Contents
            val chapters = chapterNotes.ifEmpty {
                listOf(com.moryjin.moriyumi.core.model.NoteItem(id = "empty", title = bookTitle, content = ""))
            }
            if (cfg.includeTableOfContents && chapters.size > 1) {
                var y = startNewPage(runningHeader = null, drawFolio = false)
                y = drawCenteredBlock(if (isRtl) "فهرس الفصول" else "Table of Contents", chapterPaint, y + 8f) + 6f
                y = drawCenteredBlock(divider, ornamentPaint, y) + 18f
                chapters.forEachIndexed { idx, ch ->
                    val label = "${idx + 1}.  ${ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }}"
                    val layout = makeLayout(label, bodyPaint, textWidth)
                    y = drawStaticLayoutPaginated(
                        layout = layout,
                        startY = y,
                        topResetY = topMargin,
                        maxBottomY = pageHeight - bottomMargin,
                        leftXProvider = { leftMarginFor(pageNum) },
                        canvasProvider = { canvas },
                        onNextPage = { startNewPage(runningHeader = null, drawFolio = false) },
                    ) + 7f
                }
                finishCurrentPage(drawFolio = false)
            }

            // 5. Chapters
            chapters.forEachIndexed { idx, ch ->
                val chTitle = ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }
                var y = startNewPage(runningHeader = null, drawFolio = true)
                y = drawCenteredBlock(chTitle, chapterPaint, y + 18f) + 8f
                y = drawCenteredBlock(divider, ornamentPaint, y) + 20f

                val combinedChapter = buildString {
                    if (ch.content.isNotBlank()) append(ch.content)
                    val existingTasks = if (ch.content.isBlank()) {
                        emptySet()
                    } else {
                        val taskRegex = Regex("""^\s*[-*]\s+\[[ xX]\]\s+(.+)$""")
                        ch.content.lines().mapNotNull { line ->
                            taskRegex.matchEntire(line)?.groupValues?.get(1)?.trim()
                        }.toHashSet()
                    }
                    val extraTasks = ch.checklistItems.filterNot { it.text.trim() in existingTasks }
                    if (extraTasks.isNotEmpty()) {
                        if (isNotEmpty()) append("\n\n")
                        extraTasks.forEach { item ->
                            append(if (item.isDone) "☑ " else "☐ ").append(item.text.trim()).append('\n')
                        }
                    }
                }
                val paragraphs = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(combinedChapter)
                    .replace("\r\n", "\n")
                    .split("\n")
                for (raw in paragraphs) {
                    val trimmed = raw.trim()
                    if (trimmed.isEmpty()) {
                        y += 6f
                        continue
                    }
                    val isSceneBreak = trimmed == "***" || trimmed == "---" || trimmed == "* * *"
                    if (isSceneBreak) {
                        if (y + 24f > pageHeight - bottomMargin && y > topMargin + 1f) {
                            val hdr = if ((pageNum + 1) % 2 == 0) bookTitle else chTitle
                            y = startNewPage(runningHeader = hdr, drawFolio = true)
                        }
                        y = drawCenteredBlock(divider, ornamentPaint, y + 6f) + 10f
                        continue
                    }
                    val display = trimmed.removePrefix("# ").removePrefix("## ").removePrefix("### ").replace("**", "")
                    val layout = makeLayout(display, bodyPaint, textWidth)
                    y = drawStaticLayoutPaginated(
                        layout = layout,
                        startY = y,
                        topResetY = topMargin,
                        maxBottomY = pageHeight - bottomMargin,
                        leftXProvider = { leftMarginFor(pageNum) },
                        canvasProvider = { canvas },
                        onNextPage = {
                            val hdr = if ((pageNum + 1) % 2 == 0) bookTitle else chTitle
                            startNewPage(runningHeader = hdr, drawFolio = true)
                        },
                    ) + 5f
                }
                finishCurrentPage(drawFolio = true)
            }

            // 6. Back Matter: About Author
            if (cfg.aboutAuthorText.isNotBlank()) {
                var y = startNewPage(runningHeader = null, drawFolio = true)
                y = drawCenteredBlock(if (isRtl) "عن المؤلف" else "About the Author", chapterPaint, y + 16f) + 8f
                y = drawCenteredBlock(divider, ornamentPaint, y) + 18f
                val layout = makeLayout(cfg.aboutAuthorText.trim(), bodyPaint, textWidth)
                drawStaticLayoutPaginated(
                    layout = layout,
                    startY = y,
                    topResetY = topMargin,
                    maxBottomY = pageHeight - bottomMargin,
                    leftXProvider = { leftMarginFor(pageNum) },
                    canvasProvider = { canvas },
                    onNextPage = { startNewPage(runningHeader = null, drawFolio = true) },
                )
                finishCurrentPage(drawFolio = true)
            }

            doc.writeTo(output)
        } finally {
            page?.let { p -> runCatching { doc.finishPage(p) } }
            runCatching { doc.close() }
        }
    }

    private fun hasArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' || it in '\u0590'..'\u05FF' }
}
