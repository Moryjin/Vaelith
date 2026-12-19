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

    fun importPdfText(
        context: Context,
        input: InputStream,
        fallbackTitle: String,
    ): Result<ImportedDocument> = runCatching {
        ensureInit(context)
        val bounded = BoundedPdfInputStream(input, MAX_PDF_BYTES)
        val pushback = PushbackInputStream(bounded, 1024)
        val header = ByteArray(1024)
        val headerRead = pushback.read(header)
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
        val headerRead = pushback.read(header)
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

            val cleanTitle = deriveDisplayTitle(title, content)
            val lines = content.replace("\r\n", "\n").split("\n")

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas

            fun drawFooter() {
                canvas.drawText("VÆLITH  ·  $pageNum", margin.toFloat(), (pageHeight - 24).toFloat(), footerPaint)
            }

            fun nextPage(): Float {
                drawFooter()
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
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

            for (raw in lines) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    cursorY += 10f
                    if (cursorY > pageHeight - 64) cursorY = nextPage()
                    continue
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
                val layout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, paint, textWidth)
                    .setTextDirection(
                        if (isRtl) android.text.TextDirectionHeuristics.RTL
                        else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                    )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(3f, 1.25f)
                    .build()

                if (cursorY + extraTop + layout.height > pageHeight - 60) {
                    cursorY = nextPage()
                }
                cursorY += extraTop
                if (trimmed.startsWith("> ")) {
                    val barX = if (isRtl) (pageWidth - margin + 4).toFloat() else (margin - 7).toFloat()
                    canvas.drawRect(barX, cursorY, barX + 3f, cursorY + layout.height, accentPaint)
                }
                canvas.save()
                canvas.translate(margin.toFloat(), cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += layout.height + 5f
            }

            drawFooter()
            doc.finishPage(page)
            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    private fun hasArabic(text: String): Boolean =
        text.any { it in '\u0600'..'\u06FF' }
}
