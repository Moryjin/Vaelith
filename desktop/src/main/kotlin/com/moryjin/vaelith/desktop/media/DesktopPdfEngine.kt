package com.moryjin.vaelith.desktop.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec
import org.apache.pdfbox.Loader
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.multipdf.Splitter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.awt.Color
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String,
)

/**
 * Keeps a single [PDDocument] open while the user reads/scrolls/zooms a PDF in [PdfViewerStudio],
 * avoiding re-parsing large multi-page PDFs on every page render or text search.
 */
class PdfDocumentSession private constructor(
    val path: Path,
    private val doc: PDDocument,
) : AutoCloseable {
    private val lock = Any()
    private val renderer = PDFRenderer(doc).apply { isSubsamplingAllowed = true }
    private var closed = false

    val pageCount: Int = doc.numberOfPages

    val pageAspectRatios: List<Float> = List(pageCount) { idx ->
        val page = doc.getPage(idx)
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
        val rot = ((page.rotation % 360) + 360) % 360
        val w = if (rot == 90 || rot == 270) box.height else box.width
        val h = if (rot == 90 || rot == 270) box.width else box.height
        (w.coerceAtLeast(1f) / h.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
    }

    fun renderPage(pageIndex: Int, dpi: Float, extraRotationDeg: Int = 0): ImageBitmap = synchronized(lock) {
        check(!closed) { "PdfDocumentSession is closed" }
        require(pageCount > 0) { "ملف PDF لا يحتوي على صفحات." }
        val clamped = pageIndex.coerceIn(0, pageCount - 1)
        val page = doc.getPage(clamped)
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
        val ptW = box.width.coerceAtLeast(1f)
        val ptH = box.height.coerceAtLeast(1f)
        val maxDpiByW = (3000f * 72f) / ptW
        val maxDpiByH = (4000f * 72f) / ptH
        val safeDpi = minOf(dpi.coerceIn(56f, 300f), maxDpiByW, maxDpiByH).coerceAtLeast(42f)
        val rendered = renderer.renderImageWithDPI(clamped, safeDpi, ImageType.ARGB)
        val rotNorm = ((extraRotationDeg % 360) + 360) % 360
        val outW = if (rotNorm == 90 || rotNorm == 270) rendered.height else rendered.width
        val outH = if (rotNorm == 90 || rotNorm == 270) rendered.width else rendered.height
        val opaque = BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB)
        val g = opaque.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, outW, outH)
            if (rotNorm != 0) {
                val tx = AffineTransform()
                when (rotNorm) {
                    90 -> {
                        tx.translate(outW.toDouble(), 0.0)
                        tx.rotate(Math.toRadians(90.0))
                    }
                    180 -> {
                        tx.translate(outW.toDouble(), outH.toDouble())
                        tx.rotate(Math.toRadians(180.0))
                    }
                    270 -> {
                        tx.translate(0.0, outH.toDouble())
                        tx.rotate(Math.toRadians(270.0))
                    }
                }
                g.drawImage(rendered, tx, null)
            } else {
                g.drawImage(rendered, 0, 0, null)
            }
        } finally {
            g.dispose()
            rendered.flush()
        }
        opaque.toComposeImageBitmap()
    }

    fun extractPageText(pageIndex: Int): String = synchronized(lock) {
        if (closed || pageCount <= 0) return@synchronized ""
        val oneBased = pageIndex.coerceIn(0, pageCount - 1) + 1
        val stripper = PDFTextStripper().apply {
            startPage = oneBased
            endPage = oneBased
            sortByPosition = true
        }
        runCatching { stripper.getText(doc).trim() }.getOrDefault("")
    }

    fun searchText(query: String, maxHits: Int = 80): List<PdfSearchHit> = synchronized(lock) {
        val needle = query.trim()
        if (closed || needle.isEmpty() || pageCount <= 0) return@synchronized emptyList()
        val hits = mutableListOf<PdfSearchHit>()
        val stripper = PDFTextStripper().apply { sortByPosition = true }
        for (idx in 0 until pageCount) {
            if (hits.size >= maxHits) break
            stripper.startPage = idx + 1
            stripper.endPage = idx + 1
            val text = runCatching { stripper.getText(doc) }.getOrDefault("")
            val pos = text.indexOf(needle, ignoreCase = true)
            if (pos >= 0) {
                val start = (pos - 40).coerceAtLeast(0)
                val end = (pos + needle.length + 70).coerceAtMost(text.length)
                val snippet = text.substring(start, end).replace(Regex("\\s+"), " ").trim()
                hits += PdfSearchHit(pageIndex = idx, snippet = snippet)
            }
        }
        hits
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching { doc.close() }
        }
    }

    companion object {
        fun open(pdfPath: Path): PdfDocumentSession {
            require(Files.isRegularFile(pdfPath)) { "ملف PDF غير موجود: $pdfPath" }
            val size = Files.size(pdfPath)
            require(size in 1L..(100L * 1024L * 1024L)) { "حجم ملف PDF يتجاوز الحد الآمن (100 MB)." }
            val doc = try {
                Loader.loadPDF(
                    pdfPath.toFile(),
                    "",
                    null,
                    null,
                    org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache(),
                )
            } catch (e: InvalidPasswordException) {
                throw IllegalStateException("ملف PDF محمي بكلمة مرور ولا يمكن فتحه بدون فك حمايته.", e)
            }
            return PdfDocumentSession(pdfPath, doc)
        }
    }
}

/**
 * Pure-JVM PDF rendering and vector Ink annotation export engine backed by Apache PDFBox 3.0.4.
 */
object DesktopPdfEngine {
    private const val MAX_PDF_FILE_BYTES = 100L * 1024L * 1024L
    private const val MAX_RENDER_WIDTH_PX = 3000f
    private const val MAX_RENDER_HEIGHT_PX = 4000f

    init {
        // Prevent slow or failing native ICC/CMYK color conversion inside jpackage Windows runtimes
        runCatching {
            if (System.getProperty("org.apache.pdfbox.rendering.UsePureJavaCMYKConversion").isNullOrBlank()) {
                System.setProperty("org.apache.pdfbox.rendering.UsePureJavaCMYKConversion", "true")
            }
        }
    }

    private fun validatePdfFileSize(pdfPath: Path) {
        require(Files.isRegularFile(pdfPath)) { "ملف PDF غير موجود: $pdfPath" }
        val size = Files.size(pdfPath)
        require(size in 1L..MAX_PDF_FILE_BYTES) { "حجم ملف PDF يتجاوز الحد الآمن (100 MB)." }
    }

    private fun <T> withLoadedPdf(pdfPath: Path, password: String = "", block: (PDDocument) -> T): T {
        validatePdfFileSize(pdfPath)
        return try {
            Loader.loadPDF(
                pdfPath.toFile(),
                password,
                null,
                null,
                org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache(),
            ).use(block)
        } catch (e: InvalidPasswordException) {
            throw IllegalStateException("ملف PDF محمي بكلمة مرور ولا يمكن فتحه بدون فك حمايته.", e)
        }
    }

    fun getPageCount(pdfPath: Path): Int =
        withLoadedPdf(pdfPath) { it.numberOfPages }

    fun renderPageToBufferedImage(
        pdfPath: Path,
        pageIndex: Int,
        dpi: Float = 144f,
    ): BufferedImage = withLoadedPdf(pdfPath) { doc ->
        require(doc.numberOfPages > 0) { "ملف PDF لا يحتوي على صفحات." }
        val clamped = pageIndex.coerceIn(0, doc.numberOfPages - 1)
        val page = doc.getPage(clamped)
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
        val ptW = box.width.coerceAtLeast(1f)
        val ptH = box.height.coerceAtLeast(1f)
        val maxDpiByW = (MAX_RENDER_WIDTH_PX * 72f) / ptW
        val maxDpiByH = (MAX_RENDER_HEIGHT_PX * 72f) / ptH
        val safeDpi = minOf(dpi.coerceIn(48f, 300f), maxDpiByW, maxDpiByH).coerceAtLeast(36f)
        val renderer = PDFRenderer(doc).apply {
            isSubsamplingAllowed = true
        }
        val rendered = renderer.renderImageWithDPI(clamped, safeDpi, ImageType.ARGB)
        // Composite onto opaque white page so transparent PDFs are always crisp & readable on dark Obsidian UI
        val opaque = BufferedImage(rendered.width, rendered.height, BufferedImage.TYPE_INT_ARGB)
        val g = opaque.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, opaque.width, opaque.height)
            g.drawImage(rendered, 0, 0, null)
        } finally {
            g.dispose()
            rendered.flush()
        }
        opaque
    }

    fun renderPageToImageBitmap(
        pdfPath: Path,
        pageIndex: Int,
        dpi: Float = 144f,
    ): ImageBitmap = renderPageToBufferedImage(pdfPath, pageIndex, dpi).toComposeImageBitmap()

    /**
     * Exports a multi-page [InkNotebook] (optionally overlaid onto [sourcePdf]) into [outputPdf].
     * Coordinates are normalized `0f..1f` (origin top-left) and mapped cleanly to PDF bottom-left space.
     */
    fun exportInkNotebookToPdf(
        notebook: InkNotebook,
        sourcePdf: Path?,
        outputPdf: Path,
    ) {
        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_ink_", ".pdf.tmp")
        val pagesByIndex = notebook.pages.associateBy { it.pageIndex }

        try {
            if (sourcePdf != null && Files.isRegularFile(sourcePdf)) {
                withLoadedPdf(sourcePdf) { doc ->
                    for (idx in 0 until doc.numberOfPages) {
                        val inkPage = pagesByIndex[idx] ?: continue
                        val pdPage = doc.getPage(idx)
                        PDPageContentStream(doc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                            drawInkPageContent(cs, pdPage.mediaBox, inkPage, drawPaper = false, template = notebook.paperTemplate)
                        }
                    }
                    doc.save(tmpOut.toFile())
                }
            } else {
                PDDocument().use { doc ->
                    val sortedPages = notebook.pages.sortedBy { it.pageIndex }.ifEmpty { listOf(InkPage(0)) }
                    for (inkPage in sortedPages) {
                        val pdPage = PDPage(PDRectangle.A4)
                        doc.addPage(pdPage)
                        PDPageContentStream(doc, pdPage).use { cs ->
                            drawInkPageContent(cs, pdPage.mediaBox, inkPage, drawPaper = true, template = notebook.paperTemplate)
                        }
                    }
                    doc.save(tmpOut.toFile())
                }
            }
            Files.move(tmpOut, outputPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpOut) }
            throw t
        }
    }

    private fun drawInkPageContent(
        cs: PDPageContentStream,
        box: PDRectangle,
        page: InkPage,
        drawPaper: Boolean,
        template: PaperTemplate,
    ) {
        val w = box.width
        val h = box.height

        if (drawPaper) {
            cs.setNonStrokingColor(Color(0xF7, 0xF4, 0xEE))
            cs.addRect(0f, 0f, w, h)
            cs.fill()
            drawPaperTemplate(cs, w, h, template)
        }

        // Draw normalized vector strokes
        for (stroke in page.strokes) {
            if (stroke.points.isEmpty() || stroke.tool == InkToolType.LASER_POINTER) continue
            val color = parseAwtColor(stroke.colorHex, Color(0x1E, 0x29, 0x3B))
            val alpha = stroke.alpha.coerceIn(0.1f, 1f)
            if (alpha < 0.99f) {
                val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = alpha }
                cs.setGraphicsStateParameters(gs)
            } else {
                val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = 1f }
                cs.setGraphicsStateParameters(gs)
            }
            cs.setStrokingColor(color)
            cs.setLineWidth((stroke.widthNorm * w).coerceIn(0.6f, 28f))
            cs.setLineCapStyle(1)
            cs.setLineJoinStyle(1)

            val first = stroke.points.first()
            val sx = first.x.coerceIn(0f, 1f) * w
            val sy = (1f - first.y.coerceIn(0f, 1f)) * h
            if (stroke.points.size == 1) {
                cs.moveTo(sx, sy)
                cs.lineTo(sx + 0.5f, sy)
                cs.stroke()
            } else {
                cs.moveTo(sx, sy)
                for (i in 1 until stroke.points.size) {
                    val pt = stroke.points[i]
                    cs.lineTo(pt.x.coerceIn(0f, 1f) * w, (1f - pt.y.coerceIn(0f, 1f)) * h)
                }
                cs.stroke()
            }
        }

        // Draw active (unrevealed) Study Tape strips
        val opaqueGs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.92f }
        cs.setGraphicsStateParameters(opaqueGs)
        for (tape in page.studyTapes) {
            if (tape.isRevealed) continue
            cs.setNonStrokingColor(parseAwtColor(tape.colorHex, Color(0xF5, 0xC4, 0x69)))
            val tx = tape.x.coerceIn(0f, 1f) * w
            val tw = tape.width.coerceIn(0.02f, 1f) * w
            val th = tape.height.coerceIn(0.01f, 1f) * h
            val ty = (1f - tape.y.coerceIn(0f, 1f)) * h - th
            cs.addRect(tx, ty, tw, th)
            cs.fill()
        }
    }

    private fun drawPaperTemplate(cs: PDPageContentStream, w: Float, h: Float, template: PaperTemplate) {
        if (template == PaperTemplate.BLANK) return
        cs.setStrokingColor(Color(0xD8, 0xD0, 0xC2))
        cs.setLineWidth(0.5f)
        when (template) {
            PaperTemplate.BLANK -> Unit
            PaperTemplate.RULED -> {
                var y = h - 64f
                while (y > 40f) {
                    cs.moveTo(36f, y)
                    cs.lineTo(w - 36f, y)
                    cs.stroke()
                    y -= 24f
                }
            }
            PaperTemplate.GRID -> {
                var x = 24f
                while (x < w - 16f) {
                    cs.moveTo(x, 24f); cs.lineTo(x, h - 24f); cs.stroke(); x += 22f
                }
                var y = 24f
                while (y < h - 16f) {
                    cs.moveTo(24f, y); cs.lineTo(w - 24f, y); cs.stroke(); y += 22f
                }
            }
            PaperTemplate.DOT_GRID -> {
                cs.setNonStrokingColor(Color(0xB8, 0xB0, 0xA2))
                var y = 32f
                while (y < h - 24f) {
                    var x = 32f
                    while (x < w - 24f) {
                        cs.addRect(x, y, 1.2f, 1.2f)
                        cs.fill()
                        x += 22f
                    }
                    y += 22f
                }
            }
            PaperTemplate.CORNELL -> {
                // Header rule, cue vertical margin, summary footer rule
                cs.setStrokingColor(Color(0x8A, 0x6A, 0xE8))
                cs.setLineWidth(1.0f)
                cs.moveTo(32f, h - 84f); cs.lineTo(w - 32f, h - 84f); cs.stroke()
                cs.moveTo(w - 160f, 110f); cs.lineTo(w - 160f, h - 84f); cs.stroke()
                cs.moveTo(32f, 110f); cs.lineTo(w - 32f, 110f); cs.stroke()
                cs.setStrokingColor(Color(0xD8, 0xD0, 0xC2))
                cs.setLineWidth(0.5f)
                var y = h - 108f
                while (y > 116f) {
                    cs.moveTo(32f, y); cs.lineTo(w - 32f, y); cs.stroke()
                    y -= 24f
                }
            }
        }
    }

    private fun parseAwtColor(hex: String, fallback: Color): Color = runCatching {
        val clean = hex.removePrefix("#").trim()
        val parsed = clean.toLong(16)
        when (clean.length) {
            8 -> Color(
                ((parsed shr 16) and 0xFF).toInt(),
                ((parsed shr 8) and 0xFF).toInt(),
                (parsed and 0xFF).toInt(),
                ((parsed shr 24) and 0xFF).toInt(),
            )
            6 -> Color(
                ((parsed shr 16) and 0xFF).toInt(),
                ((parsed shr 8) and 0xFF).toInt(),
                (parsed and 0xFF).toInt(),
            )
            else -> fallback
        }
    }.getOrDefault(fallback)

    /**
     * VÆLITH 1.2 «NEON» (W6A.3): 100% offline PDF merge using Apache PDFBox 3.0.4 (atomic temp-file output).
     */
    fun mergePdfFiles(inputs: List<Path>, outputPdf: Path) {
        require(inputs.size in 2..30) { "اختر ملفّين PDF أو أكثر للدمج (الحد الأقصى 30)." }
        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_merge_", ".pdf.tmp")
        try {
            val merger = PDFMergerUtility()
            merger.destinationFileName = tmpOut.toAbsolutePath().toString()
            inputs.forEach { p ->
                validatePdfFileSize(p)
                merger.addSource(p.toFile())
            }
            merger.mergeDocuments(org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache())
            Files.move(tmpOut, outputPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpOut) }
            throw t
        }
    }

    /**
     * VÆLITH 1.2 «NEON» (W6A.3): 100% offline PDF page-range split using Apache PDFBox 3.0.4 (atomic temp-file output).
     */
    fun splitPdfRange(sourcePdf: Path, fromPage: Int, toPage: Int, outputPdf: Path) {
        validatePdfFileSize(sourcePdf)
        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_split_", ".pdf.tmp")
        try {
            Loader.loadPDF(
                sourcePdf.toFile(),
                "",
                null,
                null,
                org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache(),
            ).use { sourceDoc ->
                val total = sourceDoc.numberOfPages
                require(total > 0) { "ملف PDF فارغ." }
                val start = fromPage.coerceIn(1, total)
                val end = toPage.coerceIn(start, total)
                val splitter = Splitter().apply {
                    setStartPage(start)
                    setEndPage(end)
                    setSplitAtPage(end - start + 1)
                }
                val docs = splitter.split(sourceDoc)
                require(docs.isNotEmpty()) { "تعذّر استخراج الصفحات المحددة." }
                try {
                    docs.first().save(tmpOut.toFile())
                } finally {
                    docs.forEach { runCatching { it.close() } }
                }
            }
            Files.move(tmpOut, outputPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpOut) }
            throw t
        }
    }

    /**
     * Atticus-style Print-Ready Book Typesetting PDF Engine for Windows Desktop (100% offline):
     * Uses Java2D `LineBreakMeasurer` + native Windows font shaping (perfect Arabic RTL ligatures)
     * rendered at crisp 180 DPI onto exact trim-size PDFBox pages with mirrored binding gutters,
     * front/back matter, ornamental chapter openers, and alternating running headers.
     */
    fun exportTypesetBookPdf(
        book: com.moryjin.moriyumi.core.model.BookProjectRecord,
        chapterNotes: List<com.moryjin.moriyumi.core.model.NoteItem>,
        outputPdf: Path,
    ) {
        val cfg = book.typesetting
        val ptW = cfg.trimSize.widthPt.toFloat()
        val ptH = cfg.trimSize.heightPt.toFloat()
        val dpiScale = 2.5f // 180 DPI
        val pxW = (ptW * dpiScale).toInt().coerceAtLeast(300)
        val pxH = (ptH * dpiScale).toInt().coerceAtLeast(400)
        val isRtl = book.languageTag.startsWith("ar", ignoreCase = true) ||
            book.title.any { it in '\u0600'..'\u06FF' }
        val innerMargin = (if (cfg.mirroredGutterMargins) 56f else 44f) * dpiScale
        val outerMargin = (if (cfg.mirroredGutterMargins) 38f else 44f) * dpiScale
        val topMargin = 54f * dpiScale
        val bottomMargin = 50f * dpiScale
        val textW = (pxW - innerMargin - outerMargin).coerceAtLeast(160f)
        val bodySizePx = (cfg.bodyFontSizePt.coerceIn(9f, 16f) * dpiScale)
        val divider = cfg.dividerStyle.glyph

        val fontFamily = if (isRtl) "Segoe UI" else "Georgia"
        val titleFont = java.awt.Font(fontFamily, java.awt.Font.BOLD, (bodySizePx * 1.85f).toInt())
        val chapterFont = java.awt.Font(fontFamily, java.awt.Font.BOLD, (bodySizePx * 1.4f).toInt())
        val subtitleFont = java.awt.Font(fontFamily, java.awt.Font.ITALIC, (bodySizePx * 1.05f).toInt())
        val bodyFont = java.awt.Font(fontFamily, java.awt.Font.PLAIN, bodySizePx.toInt())
        val headerFont = java.awt.Font(fontFamily, java.awt.Font.ITALIC, (8.5f * dpiScale).toInt())
        val folioFont = java.awt.Font(fontFamily, java.awt.Font.PLAIN, (9f * dpiScale).toInt())
        val ornamentFont = java.awt.Font("Segoe UI Symbol", java.awt.Font.PLAIN, (bodySizePx * 1.1f).toInt())
        val arabicFallbackFont = java.awt.Font("Segoe UI", java.awt.Font.PLAIN, bodySizePx.toInt())

        val bookTitle = book.title.ifBlank { "VÆLITH" }
        val bookAuthor = book.author.ifBlank { "VÆLITH Author" }
        val darkInk = Color(0x1C, 0x19, 0x17)
        val mutedInk = Color(0x57, 0x53, 0x4E)
        val accentInk = Color(0x6E, 0x48, 0xDB)

        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_book_", ".pdf.tmp")
        try {
            // Stream each rendered page straight into PDDocument (temp-file cache) so only 1 page bitmap stays in RAM!
            PDDocument(org.apache.pdfbox.io.IOUtils.createTempFileOnlyStreamCache()).use { doc ->
                val pageRect = PDRectangle(ptW, ptH)
                var pageCount = 0
                var currentImg: BufferedImage? = null
                var currentG: java.awt.Graphics2D? = null

                fun leftFor(pageNumber: Int): Float {
                    if (!cfg.mirroredGutterMargins) return outerMargin
                    val odd = (pageNumber % 2) == 1
                    return if (isRtl) {
                        if (odd) outerMargin else innerMargin
                    } else {
                        if (odd) innerMargin else outerMargin
                    }
                }

                fun flushCurrentPage() {
                    val img = currentImg ?: return
                    val g = currentG
                    currentImg = null
                    currentG = null
                    runCatching { g?.dispose() }
                    try {
                        val pdPage = PDPage(pageRect)
                        doc.addPage(pdPage)
                        val xObj = org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc, img)
                        PDPageContentStream(doc, pdPage).use { cs ->
                            cs.drawImage(xObj, 0f, 0f, ptW, ptH)
                        }
                    } finally {
                        img.flush()
                    }
                }

                fun drawSingleLineShaped(
                    g: java.awt.Graphics2D,
                    text: String,
                    font: java.awt.Font,
                    color: Color,
                    left: Float,
                    baselineY: Float,
                    centered: Boolean,
                    rtl: Boolean,
                ) {
                    if (text.isBlank()) return
                    val effectiveFont = if (!isRtl && text.any { it in '\u0600'..'\u06FF' }) {
                        arabicFallbackFont.deriveFont(font.style, font.size2D)
                    } else {
                        font
                    }
                    val attr = java.text.AttributedString(text).apply {
                        addAttribute(java.awt.font.TextAttribute.FONT, effectiveFont)
                        addAttribute(
                            java.awt.font.TextAttribute.RUN_DIRECTION,
                            if (rtl) java.awt.font.TextAttribute.RUN_DIRECTION_RTL else java.awt.font.TextAttribute.RUN_DIRECTION_LTR,
                        )
                    }
                    val layout = java.awt.font.TextLayout(attr.iterator, g.fontRenderContext)
                    val prevClip = g.clip
                    g.clipRect(left.toInt(), 0, textW.toInt().coerceAtLeast(1), pxH)
                    g.color = color
                    val drawX = when {
                        centered -> left + ((textW - layout.advance) / 2f).coerceAtLeast(0f)
                        rtl -> left + (textW - layout.advance).coerceAtLeast(0f)
                        else -> left
                    }
                    layout.draw(g, drawX, baselineY)
                    g.clip = prevClip
                }

                fun startPage(runningHeader: String?, drawFolio: Boolean): Float {
                    flushCurrentPage()
                    pageCount++
                    val img = BufferedImage(pxW, pxH, BufferedImage.TYPE_INT_RGB)
                    val g = img.createGraphics()
                    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
                    // Use grayscale text AA (never LCD subpixel RGB fringing in print PDFs)
                    g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                    g.color = Color.WHITE
                    g.fillRect(0, 0, pxW, pxH)
                    val left = leftFor(pageCount)
                    if (cfg.runningHeaderEnabled && !runningHeader.isNullOrBlank()) {
                        val hdr = runningHeader.take(52)
                        drawSingleLineShaped(
                            g = g,
                            text = hdr,
                            font = headerFont,
                            color = Color(0x78, 0x71, 0x6C),
                            left = left,
                            baselineY = 28f * dpiScale,
                            centered = true,
                            rtl = isRtl || hdr.any { it in '\u0600'..'\u06FF' },
                        )
                        g.color = Color(0xD6, 0xD3, 0xD1)
                        g.drawLine(left.toInt(), (36f * dpiScale).toInt(), (left + textW).toInt(), (36f * dpiScale).toInt())
                    }
                    if (drawFolio) {
                        g.font = folioFont
                        g.color = Color(0x6B, 0x72, 0x80)
                        val s = pageCount.toString()
                        val fm = g.fontMetrics
                        g.drawString(s, (pxW - fm.stringWidth(s)) / 2f, pxH - (22f * dpiScale))
                    }
                    currentImg = img
                    currentG = g
                    return topMargin
                }

                // Line-by-line paginating paragraph drawer: zero clipping on huge paragraphs, zero blank pages!
                fun drawParagraphPaginated(
                    text: String,
                    font: java.awt.Font,
                    color: Color,
                    startY: Float,
                    centered: Boolean = false,
                    rtl: Boolean = isRtl || text.any { it in '\u0600'..'\u06FF' },
                    nextPageProvider: () -> Float,
                ): Float {
                    if (text.isBlank()) return startY + bodySizePx * 0.6f
                    val effectiveFont = if (!isRtl && text.any { it in '\u0600'..'\u06FF' } && font != ornamentFont) {
                        arabicFallbackFont.deriveFont(font.style, font.size2D)
                    } else {
                        font
                    }
                    val attr = java.text.AttributedString(text).apply {
                        addAttribute(java.awt.font.TextAttribute.FONT, effectiveFont)
                        addAttribute(
                            java.awt.font.TextAttribute.RUN_DIRECTION,
                            if (rtl) java.awt.font.TextAttribute.RUN_DIRECTION_RTL else java.awt.font.TextAttribute.RUN_DIRECTION_LTR,
                        )
                    }
                    val initG = currentG ?: return startY
                    val measurer = java.awt.font.LineBreakMeasurer(attr.iterator, initG.fontRenderContext)
                    var y = startY
                    while (measurer.position < text.length) {
                        val layout = measurer.nextLayout(textW)
                        val lineH = layout.ascent + layout.descent + layout.leading + (bodySizePx * 0.28f)
                        if (y + lineH > pxH - bottomMargin && y > topMargin + 1f) {
                            y = nextPageProvider()
                        }
                        val g = currentG ?: break
                        val left = leftFor(pageCount)
                        g.color = color
                        y += layout.ascent
                        val drawX = when {
                            centered -> left + ((textW - layout.advance) / 2f).coerceAtLeast(0f)
                            rtl -> left + (textW - layout.advance).coerceAtLeast(0f)
                            else -> left
                        }
                        layout.draw(g, drawX, y)
                        y += layout.descent + layout.leading + (bodySizePx * 0.28f)
                    }
                    return y
                }

                try {
                    // 1. Title page
                    if (cfg.includeTitlePage) {
                        startPage(null, drawFolio = false)
                        var y = pxH * 0.28f
                        if (book.seriesName.isNotBlank()) {
                            y = drawParagraphPaginated(book.seriesName.trim(), subtitleFont, mutedInk, y, centered = true) { startPage(null, false) } + 12f * dpiScale
                        }
                        y = drawParagraphPaginated(bookTitle, titleFont, darkInk, y, centered = true) { startPage(null, false) } + 10f * dpiScale
                        if (book.subtitle.isNotBlank()) {
                            y = drawParagraphPaginated(book.subtitle.trim(), subtitleFont, mutedInk, y, centered = true) { startPage(null, false) } + 14f * dpiScale
                        }
                        y = drawParagraphPaginated(divider, ornamentFont, accentInk, y + 8f * dpiScale, centered = true) { startPage(null, false) } + 22f * dpiScale
                        drawParagraphPaginated(bookAuthor, chapterFont, darkInk, y, centered = true) { startPage(null, false) }
                        flushCurrentPage()
                    }

                    // 2. Copyright page
                    if (cfg.includeCopyrightPage) {
                        startPage(null, drawFolio = false)
                        var y = pxH * 0.62f
                        val year = cfg.copyrightYear.ifBlank { "2026" }
                        val lines = if (isRtl) {
                            listOf(bookTitle, "جميع الحقوق محفوظة © $year $bookAuthor", "تم التنسيق والإخراج للطباعة أوفلاين عبر VÆLITH.")
                        } else {
                            listOf(bookTitle, "Copyright © $year $bookAuthor. All rights reserved.", "Typeset offline with VÆLITH.")
                        }
                        lines.forEach { ln ->
                            y = drawParagraphPaginated(ln, subtitleFont, mutedInk, y) { startPage(null, false) } + 6f * dpiScale
                        }
                        flushCurrentPage()
                    }

                    // 3. Dedication (split multi-line paragraphs cleanly so LineBreakMeasurer never renders \n tofu boxes)
                    if (cfg.dedicationText.isNotBlank()) {
                        startPage(null, drawFolio = false)
                        val dedText = cfg.dedicationText.trim()
                        var dedY = if (dedText.length > 260) topMargin + 20f * dpiScale else pxH * 0.36f
                        for (ln in dedText.replace("\r\n", "\n").split("\n")) {
                            dedY = if (ln.isBlank()) {
                                dedY + bodySizePx * 0.6f
                            } else {
                                drawParagraphPaginated(ln.trim(), subtitleFont, mutedInk, dedY, centered = true) { startPage(null, false) } + 4f * dpiScale
                            }
                        }
                        flushCurrentPage()
                    }

                    // 4. Table of contents
                    val chapters = chapterNotes.ifEmpty {
                        listOf(com.moryjin.moriyumi.core.model.NoteItem(id = "empty", title = bookTitle, content = ""))
                    }
                    if (cfg.includeTableOfContents && chapters.size > 1) {
                        var y = startPage(null, drawFolio = false)
                        y = drawParagraphPaginated(if (isRtl) "فهرس الفصول" else "Table of Contents", chapterFont, darkInk, y + 10f * dpiScale, centered = true) { startPage(null, false) }
                        y = drawParagraphPaginated(divider, ornamentFont, accentInk, y + 6f * dpiScale, centered = true) { startPage(null, false) } + 14f * dpiScale
                        chapters.forEachIndexed { idx, ch ->
                            val label = "${idx + 1}.  ${ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }}"
                            y = drawParagraphPaginated(label, bodyFont, darkInk, y) { startPage(null, false) } + 4f * dpiScale
                        }
                        flushCurrentPage()
                    }

                    // 5. Chapters
                    chapters.forEachIndexed { idx, ch ->
                        val chTitle = ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }
                        var y = startPage(null, drawFolio = true)
                        val nextChapterPage = {
                            val hdr = if ((pageCount + 1) % 2 == 0) bookTitle else chTitle
                            startPage(hdr, drawFolio = true)
                        }
                        y = drawParagraphPaginated(chTitle, chapterFont, darkInk, y + 18f * dpiScale, centered = true, nextPageProvider = nextChapterPage)
                        y = drawParagraphPaginated(divider, ornamentFont, accentInk, y + 6f * dpiScale, centered = true, nextPageProvider = nextChapterPage) + 16f * dpiScale

                        val cleanChapterBody = VaelithParagraphAlignCodec.stripMetadata(ch.content)
                        for (raw in cleanChapterBody.replace("\r\n", "\n").split("\n")) {
                            val trimmed = raw.trim()
                            if (trimmed.isEmpty()) {
                                y += 5f * dpiScale
                                continue
                            }
                            val isBreak = trimmed == "***" || trimmed == "---" || trimmed == "* * *"
                            val display = if (isBreak) divider else trimmed.removePrefix("# ").removePrefix("## ").removePrefix("### ").replace("**", "")
                            val font = if (isBreak) ornamentFont else bodyFont
                            val color = if (isBreak) accentInk else darkInk
                            y = drawParagraphPaginated(display, font, color, y, centered = isBreak, nextPageProvider = nextChapterPage) + (if (isBreak) 8f else 4f) * dpiScale
                        }
                        flushCurrentPage()
                    }

                    // 6. Back Matter (split multi-line paragraphs cleanly)
                    if (cfg.aboutAuthorText.isNotBlank()) {
                        var y = startPage(null, drawFolio = true)
                        val nextBackPage = { startPage(null, drawFolio = true) }
                        y = drawParagraphPaginated(if (isRtl) "عن المؤلف" else "About the Author", chapterFont, darkInk, y + 16f * dpiScale, centered = true, nextPageProvider = nextBackPage)
                        y = drawParagraphPaginated(divider, ornamentFont, accentInk, y + 6f * dpiScale, centered = true, nextPageProvider = nextBackPage) + 16f * dpiScale
                        for (ln in cfg.aboutAuthorText.trim().replace("\r\n", "\n").split("\n")) {
                            y = if (ln.isBlank()) {
                                y + 5f * dpiScale
                            } else {
                                drawParagraphPaginated(ln.trim(), bodyFont, darkInk, y, nextPageProvider = nextBackPage) + 4f * dpiScale
                            }
                        }
                        flushCurrentPage()
                    }

                    flushCurrentPage()
                    doc.save(tmpOut.toFile())
                } finally {
                    runCatching { currentG?.dispose() }
                    runCatching { currentImg?.flush() }
                    currentG = null
                    currentImg = null
                }
            }
            Files.move(tmpOut, outputPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpOut) }
            throw t
        }
    }
}
