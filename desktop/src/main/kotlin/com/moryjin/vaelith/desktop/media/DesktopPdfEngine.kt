package com.moryjin.vaelith.desktop.media

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.PaperTemplate
import org.apache.pdfbox.Loader
import org.apache.pdfbox.multipdf.PDFMergerUtility
import org.apache.pdfbox.multipdf.Splitter
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.Color
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path

/**
 * Pure-JVM PDF rendering and vector Ink annotation export engine backed by Apache PDFBox 3.0.4.
 */
object DesktopPdfEngine {

    fun getPageCount(pdfPath: Path): Int {
        require(Files.isRegularFile(pdfPath)) { "ملف PDF غير موجود: $pdfPath" }
        return Loader.loadPDF(pdfPath.toFile()).use { it.numberOfPages }
    }

    fun renderPageToBufferedImage(
        pdfPath: Path,
        pageIndex: Int,
        dpi: Float = 144f,
    ): BufferedImage {
        require(Files.isRegularFile(pdfPath)) { "ملف PDF غير موجود: $pdfPath" }
        return Loader.loadPDF(pdfPath.toFile()).use { doc ->
            val clamped = pageIndex.coerceIn(0, (doc.numberOfPages - 1).coerceAtLeast(0))
            val renderer = PDFRenderer(doc)
            renderer.renderImageWithDPI(clamped, dpi.coerceIn(48f, 300f))
        }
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
        val pagesByIndex = notebook.pages.associateBy { it.pageIndex }

        if (sourcePdf != null && Files.isRegularFile(sourcePdf)) {
            Loader.loadPDF(sourcePdf.toFile()).use { doc ->
                for (idx in 0 until doc.numberOfPages) {
                    val inkPage = pagesByIndex[idx] ?: continue
                    val pdPage = doc.getPage(idx)
                    PDPageContentStream(doc, pdPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        drawInkPageContent(cs, pdPage.mediaBox, inkPage, drawPaper = false, template = notebook.paperTemplate)
                    }
                }
                doc.save(outputPdf.toFile())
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
                doc.save(outputPdf.toFile())
            }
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
        val clean = hex.removePrefix("#")
        val rgb = clean.toInt(16)
        Color((rgb shr 16) and 0xFF, (rgb shr 8) and 0xFF, rgb and 0xFF)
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
                require(Files.isRegularFile(p)) { "الملف غير موجود: $p" }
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
        require(Files.isRegularFile(sourcePdf)) { "ملف PDF غير موجود: $sourcePdf" }
        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_split_", ".pdf.tmp")
        try {
            Loader.loadPDF(sourcePdf.toFile()).use { sourceDoc ->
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
}
