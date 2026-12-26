package com.moryjin.moriyumi.media

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.moryjin.moriyumi.core.data.CustomFontValidator
import com.moryjin.moriyumi.core.model.CustomFontRecord
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.PageFrameStyle
import com.moryjin.moriyumi.core.model.PdfExportOptions
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * VÆLITH 1.2 «NEON» — Android Platform Engines for Waves W2, W4 & W6A:
 * 1. VaelithCustomFontManager: Safe offline .ttf/.otf/.zip font import & cached Typeface loading.
 * 2. SelectivePdfExportEngine: Selective PDF export with 6 PageFrameStyle borders + custom Watermark.
 * 3. OfflinePdfToolkitAndroid: 100% offline PDF Merge & Page-Range Split using bundled pdfbox-android.
 */
object VaelithCustomFontManager {
    private val typefaceCache = LinkedHashMap<String, Typeface>(12, 0.75f, true)
    private const val MAX_CACHED = 12
    const val MAX_IMPORT_BYTES = 32 * 1024 * 1024 // 32 MB OOM guard

    fun readStreamBounded(stream: InputStream, maxBytes: Int = MAX_IMPORT_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { trf("حجم الملف يتجاوز الحد الآمن (%1\$d MB).", maxBytes / (1024 * 1024)) }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    fun resolveUriDisplayName(context: Context, uri: Uri, fallback: String): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')?.takeIf { it.isNotBlank() } ?: fallback
    }

    private fun fontsDir(context: Context): File =
        File(context.filesDir, "custom_fonts").apply { mkdirs() }

    fun listInstalledFonts(context: Context): List<CustomFontRecord> {
        val dir = fontsDir(context)
        val files = dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".ttf", true) || it.name.endsWith(".otf", true)) }
            ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }.map { f ->
            val ext = f.extension.uppercase(Locale.US)
            CustomFontRecord(
                id = f.name,
                displayName = f.nameWithoutExtension.replace('_', ' ').replace('-', ' '),
                fileName = f.name,
                format = ext,
                sizeBytes = f.length(),
                importedAtMs = f.lastModified(),
            )
        }
    }

    fun importFontUri(context: Context, uri: Uri, fallbackName: String = "custom_font.ttf"): Result<List<CustomFontRecord>> =
        runCatching {
            val resolvedName = resolveUriDisplayName(context, uri, fallbackName)
            val bytes = context.contentResolver.openInputStream(uri)?.use { readStreamBounded(it, MAX_IMPORT_BYTES) }
                ?: error(tr("تعذّر قراءة ملف الخط المحدد."))
            val extracted = CustomFontValidator.extractFontsFromInput(resolvedName, bytes).getOrThrow()
            require(extracted.isNotEmpty()) {
                tr("الملف لا يحتوي على خط TTF أو OTF صالح (أو تجاوز الحد الآمن 15 MB).")
            }
            val dir = fontsDir(context)
            val canonicalDir = dir.canonicalFile
            val saved = mutableListOf<CustomFontRecord>()
            extracted.forEach { font ->
                val target = File(dir, File(font.fileName).name)
                require(target.canonicalFile.parentFile == canonicalDir) { tr("مسار ملف خط غير آمن") }
                // Validate into a temporary file first so corrupt imports never overwrite an existing valid font
                val tmp = File(dir, ".tmp_${System.nanoTime()}_${target.name}")
                try {
                    tmp.writeBytes(font.bytes)
                    val tf = runCatching { Typeface.createFromFile(tmp) }.getOrNull()
                    if (tf != null) {
                        if (target.exists()) target.delete()
                        if (!tmp.renameTo(target)) {
                            tmp.copyTo(target, overwrite = true)
                            tmp.delete()
                        }
                        synchronized(typefaceCache) {
                            typefaceCache[target.name] = tf
                            trimCacheLocked()
                        }
                        saved += CustomFontRecord(
                            id = target.name,
                            displayName = font.displayName,
                            fileName = target.name,
                            format = font.format,
                            sizeBytes = target.length(),
                        )
                    }
                } finally {
                    if (tmp.exists()) runCatching { tmp.delete() }
                }
            }
            require(saved.isNotEmpty()) { tr("تعذّر تحميل الخط داخل النظام، قد يكون الملف تالفاً.") }
            saved
        }

    fun deleteFont(context: Context, fontId: String): Boolean {
        val dir = fontsDir(context)
        val safeName = File(fontId).name
        if (safeName == "." || safeName == ".." || safeName.isBlank()) return false
        val target = File(dir, safeName)
        if (target.canonicalFile.parentFile != dir.canonicalFile) return false
        synchronized(typefaceCache) { typefaceCache.remove(target.name) }
        return runCatching { target.delete() }.getOrDefault(false)
    }

    fun loadTypefaceOrNull(context: Context, fontId: String?): Typeface? {
        if (fontId.isNullOrBlank()) return null
        val safeName = File(fontId).name
        if (safeName == "." || safeName == ".." || safeName.isBlank()) return null
        synchronized(typefaceCache) {
            typefaceCache[safeName]?.let { return it }
        }
        val dir = fontsDir(context)
        val file = File(dir, safeName)
        if (file.canonicalFile.parentFile != dir.canonicalFile) return null
        if (!file.exists() || !file.isFile) return null
        val loaded = runCatching { Typeface.createFromFile(file) }.getOrNull() ?: return null
        synchronized(typefaceCache) {
            typefaceCache[safeName] = loaded
            trimCacheLocked()
        }
        return loaded
    }

    private fun trimCacheLocked() {
        while (typefaceCache.size > MAX_CACHED) {
            val oldest = typefaceCache.keys.firstOrNull() ?: break
            typefaceCache.remove(oldest)
        }
    }
}

object SelectivePdfExportEngine {
    private const val PAGE_W = 595 // A4 @ 72dpi
    private const val PAGE_H = 842
    private const val MARGIN = 48f

    fun exportNoteToSelectivePdf(
        context: Context,
        note: NoteItem,
        options: PdfExportOptions,
        customFontId: String? = null,
    ): File {
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeSlug = note.title.ifBlank { "vaelith_note" }
            .replace(Regex("""[^\p{L}\p{N}_-]+"""), "_")
            .take(40)
            .ifBlank { "vaelith_note" }
        val outFile = File(exportsDir, "Vaelith_${safeSlug}_${System.currentTimeMillis()}.pdf")

        val bodyTypeface = VaelithCustomFontManager.loadTypefaceOrNull(context, customFontId) ?: Typeface.DEFAULT
        val doc = PdfDocument()
        try {
            val assembledText = buildSelectiveExportText(note, options)
            val contentWidth = (PAGE_W - MARGIN * 2f).toInt()
            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 24, 30)
                textSize = 12.5f
                typeface = bodyTypeface
            }
            val hasRtl = assembledText.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\u08A0'..'\u08FF' || it in '\u0590'..'\u05FF' }
            val layout = StaticLayout.Builder
                .obtain(assembledText, 0, assembledText.length, textPaint, contentWidth)
                .setTextDirection(
                    if (hasRtl) android.text.TextDirectionHeuristics.RTL
                    else android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR,
                )
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.32f)
                .setIncludePad(true)
                .build()

            val usableHeight = PAGE_H - (MARGIN * 2f) - 24f
            var currentLine = 0
            var pageNum = 1
            while (currentLine < layout.lineCount || pageNum == 1) {
                val pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas

                // Clean ivory/white page surface
                canvas.drawColor(if (options.frameStyle == PageFrameStyle.PARCHMENT_BORDER) Color.rgb(251, 247, 238) else Color.WHITE)

                drawPageFrame(canvas, options.frameStyle)
                if (options.watermark.enabled && options.watermark.text.isNotBlank()) {
                    drawDiagonalWatermark(
                        canvas = canvas,
                        text = options.watermark.text,
                        opacity = options.watermark.opacity,
                        angleDeg = options.watermark.angleDeg,
                    )
                }

                if (currentLine < layout.lineCount) {
                    val startTop = layout.getLineTop(currentLine)
                    var endLine = currentLine
                    while (endLine < layout.lineCount) {
                        val lineBottom = layout.getLineBottom(endLine) - startTop
                        if (lineBottom > usableHeight && endLine > currentLine) break
                        endLine++
                    }
                    val sliceHeight = (layout.getLineBottom(endLine - 1) - startTop).toFloat().coerceIn(1f, usableHeight)
                    canvas.save()
                    canvas.translate(MARGIN, MARGIN)
                    canvas.clipRect(0f, 0f, contentWidth.toFloat(), sliceHeight)
                    canvas.translate(0f, -startTop.toFloat())
                    layout.draw(canvas)
                    canvas.restore()
                    currentLine = endLine
                }

                // Subtle footer page number
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(135, 90, 90, 108)
                    textSize = 9.5f
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText("VÆLITH · $pageNum", PAGE_W / 2f, PAGE_H - 22f, footerPaint)

                doc.finishPage(page)
                if (currentLine >= layout.lineCount) break
                pageNum++
            }

            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            throw t
        } finally {
            doc.close()
        }
        return outFile
    }

    private fun buildSelectiveExportText(note: NoteItem, opt: PdfExportOptions): String = buildString {
        if (opt.includeTitle) {
            appendLine(note.title.ifBlank { tr("ملاحظة بدون عنوان") })
            appendLine("━━━━━━━━━━━━━━━━━━━━━━")
            appendLine()
        }
        if (opt.includeMetadata) {
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
            appendLine(trf("التاريخ: %1\$s  |  الكلمات: %2\$d", df.format(Date(note.updatedAtMs)), note.wordCount))
            appendLine()
        }
        if (opt.includeBody && note.content.isNotBlank()) {
            val bodyLines = note.content.lines().filter { line ->
                if (opt.includeChecklists) true
                else !line.trimStart().matches(Regex("""^[-*]\s+\[[ xX]\].*$"""))
            }
            appendLine(bodyLines.joinToString("\n").trim())
            appendLine()
        }
        if (opt.includeChecklists && note.checklistItems.isNotEmpty()) {
            appendLine(tr("قائمة المهام:"))
            note.checklistItems.forEach { item ->
                val mark = if (item.isDone) "☑" else "☐"
                appendLine("$mark ${item.text}")
            }
            appendLine()
        }
        if (opt.includeTags) {
            val inlineTags = Regex("""#[\p{L}\p{N}_-]+""").findAll(note.content).map { it.value }.distinct().toList()
            if (inlineTags.isNotEmpty()) {
                appendLine(trf("الوسوم: %1\$s", inlineTags.joinToString("  ")))
                appendLine()
            }
        }
        if (opt.includeAttachmentsList && note.attachments.isNotEmpty()) {
            appendLine(trf("المرفقات (%1\$d):", note.attachments.size))
            note.attachments.forEach { att -> appendLine("• ${att.name}") }
        }
    }.trim().ifBlank { " " }

    private fun drawPageFrame(canvas: Canvas, style: PageFrameStyle) {
        if (style == PageFrameStyle.NONE) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            color = Color.rgb(110, 72, 219)
            strokeWidth = 1.2f
        }
        val outer = RectF(22f, 22f, PAGE_W - 22f, PAGE_H - 22f)
        when (style) {
            PageFrameStyle.CLASSIC_LINE -> {
                canvas.drawRect(outer, paint)
            }
            PageFrameStyle.DOUBLE_ROYAL -> {
                canvas.drawRect(outer, paint)
                paint.strokeWidth = 0.7f
                paint.color = Color.rgb(185, 155, 95)
                canvas.drawRect(RectF(28f, 28f, PAGE_W - 28f, PAGE_H - 28f), paint)
            }
            PageFrameStyle.CORNER_ORNAMENT -> {
                val len = 34f
                val corners = listOf(
                    Triple(22f, 22f, 1f to 1f),
                    Triple(PAGE_W - 22f, 22f, -1f to 1f),
                    Triple(22f, PAGE_H - 22f, 1f to -1f),
                    Triple(PAGE_W - 22f, PAGE_H - 22f, -1f to -1f),
                )
                paint.strokeWidth = 2.0f
                corners.forEach { (x, y, dir) ->
                    canvas.drawLine(x, y, x + len * dir.first, y, paint)
                    canvas.drawLine(x, y, x, y + len * dir.second, paint)
                }
            }
            PageFrameStyle.NOTEBOOK_MARGIN -> {
                paint.color = Color.argb(120, 215, 78, 96)
                paint.strokeWidth = 1.1f
                canvas.drawLine(PAGE_W - 36f, 24f, PAGE_W - 36f, PAGE_H - 24f, paint)
                paint.color = Color.argb(38, 120, 130, 165)
                paint.strokeWidth = 0.6f
                var y = 64f
                while (y < PAGE_H - 36f) {
                    canvas.drawLine(28f, y, PAGE_W - 28f, y, paint)
                    y += 22f
                }
            }
            PageFrameStyle.PARCHMENT_BORDER -> {
                paint.color = Color.rgb(164, 132, 82)
                paint.strokeWidth = 1.8f
                canvas.drawRoundRect(outer, 12f, 12f, paint)
            }
            PageFrameStyle.NONE -> Unit
        }
    }

    private fun drawDiagonalWatermark(canvas: Canvas, text: String, opacity: Float, angleDeg: Float) {
        val alpha = (opacity.coerceIn(0.04f, 0.45f) * 255f).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alpha, 110, 72, 219)
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.rotate(angleDeg, PAGE_W / 2f, PAGE_H / 2f)
        canvas.drawText(text.take(40), PAGE_W / 2f, PAGE_H / 2f, paint)
        canvas.restore()
    }
}

object OfflinePdfToolkitAndroid {
    private const val MAX_MERGE_FILES = 25
    private const val MAX_SINGLE_PDF_BYTES = 40L * 1024L * 1024L
    private const val MAX_TOTAL_MERGE_BYTES = 120L * 1024L * 1024L
    private const val MAX_SPLIT_PDF_PAGES = 1_000

    /**
     * Streams a content URI directly to [destFile] in bounded 8 KB chunks without buffering
     * the entire PDF in JVM heap, validating the `%PDF-` magic header on the first bytes read.
     */
    private fun streamUriToTempPdf(
        context: Context,
        uri: Uri,
        destFile: File,
        maxSingleBytes: Long,
        remainingTotalBytes: Long,
        openErrMsg: String,
        magicErrMsg: String,
    ): Long {
        val input = context.contentResolver.openInputStream(uri) ?: error(openErrMsg)
        val buf = ByteArray(8192)
        val header = ByteArray(5)
        var headerFilled = 0
        var written = 0L
        try {
            input.use { src ->
                FileOutputStream(destFile).use { out ->
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        if (headerFilled < 5) {
                            val toCopy = minOf(read, 5 - headerFilled)
                            System.arraycopy(buf, 0, header, headerFilled, toCopy)
                            headerFilled += toCopy
                            if (headerFilled == 5 && String(header, 0, 5, Charsets.US_ASCII) != "%PDF-") {
                                error(magicErrMsg)
                            }
                        }
                        written += read
                        require(written <= maxSingleBytes) {
                            trf("حجم الملف يتجاوز الحد الآمن (%1\$d MB).", (maxSingleBytes / (1024L * 1024L)).toInt())
                        }
                        require(written <= remainingTotalBytes) {
                            trf("حجم الملف يتجاوز الحد الآمن (%1\$d MB).", (MAX_TOTAL_MERGE_BYTES / (1024L * 1024L)).toInt())
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            require(headerFilled == 5 && String(header, 0, 5, Charsets.US_ASCII) == "%PDF-") { magicErrMsg }
            return written
        } catch (t: Throwable) {
            runCatching { destFile.delete() }
            throw t
        }
    }

    fun mergePdfUris(context: Context, uris: List<Uri>): Result<File> = runCatching {
        require(uris.size in 2..MAX_MERGE_FILES) { trf("اختر ملفَّي PDF أو أكثر للدمج (الحد الأقصى %1\$d).", MAX_MERGE_FILES) }
        PDFBoxResourceLoader.init(context.applicationContext)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val scratchDir = File(context.cacheDir, "pdf_tmp").apply { mkdirs() }
        val outFile = File(exportsDir, "Vaelith_Merged_${System.currentTimeMillis()}.pdf")
        val merger = PDFMergerUtility()
        merger.destinationFileName = outFile.absolutePath
        val tempFiles = mutableListOf<File>()
        var cumulativeBytes = 0L
        try {
            uris.forEachIndexed { idx, uri ->
                val tmp = File(scratchDir, "tmp_merge_${idx}_${System.nanoTime()}.pdf")
                tempFiles += tmp
                val copied = streamUriToTempPdf(
                    context = context,
                    uri = uri,
                    destFile = tmp,
                    maxSingleBytes = MAX_SINGLE_PDF_BYTES,
                    remainingTotalBytes = (MAX_TOTAL_MERGE_BYTES - cumulativeBytes).coerceAtLeast(0L),
                    openErrMsg = tr("تعذّر فتح أحد ملفات PDF المحددة."),
                    magicErrMsg = tr("أحد الملفات المختارة ليس ملف PDF صالحاً."),
                )
                cumulativeBytes += copied
                merger.addSource(tmp)
            }
            merger.mergeDocuments(com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly())
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            throw t
        } finally {
            tempFiles.forEach { runCatching { it.delete() } }
        }
        outFile
    }

    fun splitPdfRange(context: Context, uri: Uri, fromPage: Int, toPage: Int): Result<File> = runCatching {
        PDFBoxResourceLoader.init(context.applicationContext)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val scratchDir = File(context.cacheDir, "pdf_tmp").apply { mkdirs() }
        val outFile = File(exportsDir, "Vaelith_Split_${fromPage}_to_${toPage}_${System.currentTimeMillis()}.pdf")
        val tmpSource = File(scratchDir, "tmp_split_${System.nanoTime()}.pdf")
        try {
            streamUriToTempPdf(
                context = context,
                uri = uri,
                destFile = tmpSource,
                maxSingleBytes = MAX_SINGLE_PDF_BYTES,
                remainingTotalBytes = MAX_SINGLE_PDF_BYTES,
                openErrMsg = tr("تعذّر قراءة ملف PDF المحدد."),
                magicErrMsg = tr("الملف المختار ليس ملف PDF صالحاً."),
            )
            PDDocument.load(tmpSource, com.tom_roush.pdfbox.io.MemoryUsageSetting.setupTempFileOnly()).use { sourceDoc ->
                require(!sourceDoc.isEncrypted) { tr("ملف PDF محمي بكلمة مرور ولا يمكن تقسيمه.") }
                val total = sourceDoc.numberOfPages
                require(total > 0) { tr("ملف PDF فارغ.") }
                require(total <= MAX_SPLIT_PDF_PAGES) { trf("حجم الملف يتجاوز الحد الآمن (%1\$d MB).", (MAX_SINGLE_PDF_BYTES / (1024L * 1024L)).toInt()) }
                val start = fromPage.coerceIn(1, total)
                val end = toPage.coerceIn(start, total)
                val splitter = Splitter().apply {
                    setStartPage(start)
                    setEndPage(end)
                    setSplitAtPage(end - start + 1)
                }
                val parts = splitter.split(sourceDoc)
                require(parts.isNotEmpty()) { tr("لم يتم العثور على صفحات في النطاق المحدد.") }
                try {
                    parts.first().save(outFile)
                } finally {
                    parts.forEach { runCatching { it.close() } }
                }
            }
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            throw t
        } finally {
            runCatching { tmpSource.delete() }
        }
        outFile
    }
}
