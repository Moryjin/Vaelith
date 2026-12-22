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

        val pages = mutableListOf<BufferedImage>()

        fun leftFor(pageNumber: Int): Float {
            if (!cfg.mirroredGutterMargins) return outerMargin
            val odd = (pageNumber % 2) == 1
            return if (isRtl) {
                if (odd) outerMargin else innerMargin
            } else {
                if (odd) innerMargin else outerMargin
            }
        }

        fun createPageCanvas(pageNumber: Int, runningHeader: String?, drawFolio: Boolean): Pair<BufferedImage, java.awt.Graphics2D> {
            val img = BufferedImage(pxW, pxH, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
            g.color = Color.WHITE
            g.fillRect(0, 0, pxW, pxH)
            val left = leftFor(pageNumber)
            if (cfg.runningHeaderEnabled && !runningHeader.isNullOrBlank()) {
                g.font = headerFont
                g.color = Color(0x78, 0x71, 0x6C)
                val fm = g.fontMetrics
                val hdr = runningHeader.take(56)
                val x = left + ((textW - fm.stringWidth(hdr)) / 2f).coerceAtLeast(0f)
                g.drawString(hdr, x, 28f * dpiScale)
                g.color = Color(0xD6, 0xD3, 0xD1)
                g.drawLine(left.toInt(), (36f * dpiScale).toInt(), (left + textW).toInt(), (36f * dpiScale).toInt())
            }
            if (drawFolio) {
                g.font = folioFont
                g.color = Color(0x6B, 0x72, 0x80)
                val s = pageNumber.toString()
                val fm = g.fontMetrics
                g.drawString(s, (pxW - fm.stringWidth(s)) / 2f, pxH - (22f * dpiScale))
            }
            return img to g
        }

        fun drawWrappedParagraph(
            g: java.awt.Graphics2D,
            text: String,
            font: java.awt.Font,
            color: Color,
            left: Float,
            startY: Float,
            centered: Boolean = false,
            rtl: Boolean = isRtl || text.any { it in '\u0600'..'\u06FF' },
        ): Float {
            if (text.isBlank()) return startY + bodySizePx * 0.6f
            val attr = java.text.AttributedString(text).apply {
                addAttribute(java.awt.font.TextAttribute.FONT, font)
                addAttribute(
                    java.awt.font.TextAttribute.RUN_DIRECTION,
                    if (rtl) java.awt.font.TextAttribute.RUN_DIRECTION_RTL else java.awt.font.TextAttribute.RUN_DIRECTION_LTR,
                )
            }
            g.color = color
            val measurer = java.awt.font.LineBreakMeasurer(attr.iterator, g.fontRenderContext)
            var y = startY
            while (measurer.position < text.length) {
                val layout = measurer.nextLayout(textW)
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

        fun measureHeight(
            g: java.awt.Graphics2D,
            text: String,
            font: java.awt.Font,
            rtl: Boolean = isRtl || text.any { it in '\u0600'..'\u06FF' },
        ): Float {
            if (text.isBlank()) return bodySizePx * 0.6f
            val attr = java.text.AttributedString(text).apply {
                addAttribute(java.awt.font.TextAttribute.FONT, font)
                addAttribute(
                    java.awt.font.TextAttribute.RUN_DIRECTION,
                    if (rtl) java.awt.font.TextAttribute.RUN_DIRECTION_RTL else java.awt.font.TextAttribute.RUN_DIRECTION_LTR,
                )
            }
            val measurer = java.awt.font.LineBreakMeasurer(attr.iterator, g.fontRenderContext)
            var h = 0f
            while (measurer.position < text.length) {
                val layout = measurer.nextLayout(textW)
                h += layout.ascent + layout.descent + layout.leading + (bodySizePx * 0.28f)
            }
            return h
        }

        val bookTitle = book.title.ifBlank { "VÆLITH" }
        val bookAuthor = book.author.ifBlank { "VÆLITH Author" }
        val darkInk = Color(0x1C, 0x19, 0x17)
        val mutedInk = Color(0x57, 0x53, 0x4E)
        val accentInk = Color(0x6E, 0x48, 0xDB)

        // 1. Title page
        if (cfg.includeTitlePage) {
            val pNum = pages.size + 1
            val (img, g) = createPageCanvas(pNum, null, drawFolio = false)
            val left = leftFor(pNum)
            var y = pxH * 0.28f
            if (book.seriesName.isNotBlank()) {
                y = drawWrappedParagraph(g, book.seriesName.trim(), subtitleFont, mutedInk, left, y, centered = true) + 12f * dpiScale
            }
            y = drawWrappedParagraph(g, bookTitle, titleFont, darkInk, left, y, centered = true) + 10f * dpiScale
            if (book.subtitle.isNotBlank()) {
                y = drawWrappedParagraph(g, book.subtitle.trim(), subtitleFont, mutedInk, left, y, centered = true) + 14f * dpiScale
            }
            y = drawWrappedParagraph(g, divider, subtitleFont, accentInk, left, y + 8f * dpiScale, centered = true) + 22f * dpiScale
            drawWrappedParagraph(g, bookAuthor, chapterFont, darkInk, left, y, centered = true)
            g.dispose()
            pages += img
        }

        // 2. Copyright page
        if (cfg.includeCopyrightPage) {
            val pNum = pages.size + 1
            val (img, g) = createPageCanvas(pNum, null, drawFolio = false)
            val left = leftFor(pNum)
            var y = pxH * 0.62f
            val year = cfg.copyrightYear.ifBlank { "2026" }
            val lines = if (isRtl) {
                listOf(bookTitle, "جميع الحقوق محفوظة © $year $bookAuthor", "تم التنسيق والإخراج للطباعة أوفلاين عبر VÆLITH.")
            } else {
                listOf(bookTitle, "Copyright © $year $bookAuthor. All rights reserved.", "Typeset offline with VÆLITH.")
            }
            lines.forEach { ln -> y = drawWrappedParagraph(g, ln, subtitleFont, mutedInk, left, y) + 6f * dpiScale }
            g.dispose()
            pages += img
        }

        // 3. Dedication
        if (cfg.dedicationText.isNotBlank()) {
            val pNum = pages.size + 1
            val (img, g) = createPageCanvas(pNum, null, drawFolio = false)
            drawWrappedParagraph(g, cfg.dedicationText.trim(), subtitleFont, mutedInk, leftFor(pNum), pxH * 0.36f, centered = true)
            g.dispose()
            pages += img
        }

        // 4. Table of contents
        val chapters = chapterNotes.ifEmpty {
            listOf(com.moryjin.moriyumi.core.model.NoteItem(id = "empty", title = bookTitle, content = ""))
        }
        if (cfg.includeTableOfContents && chapters.size > 1) {
            var pNum = pages.size + 1
            var (img, g) = createPageCanvas(pNum, null, drawFolio = false)
            var left = leftFor(pNum)
            var y = drawWrappedParagraph(g, if (isRtl) "فهرس الفصول" else "Table of Contents", chapterFont, darkInk, left, topMargin + 10f * dpiScale, centered = true)
            y = drawWrappedParagraph(g, divider, subtitleFont, accentInk, left, y + 6f * dpiScale, centered = true) + 14f * dpiScale
            chapters.forEachIndexed { idx, ch ->
                val label = "${idx + 1}.  ${ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }}"
                val h = measureHeight(g, label, bodyFont)
                if (y + h > pxH - bottomMargin) {
                    g.dispose()
                    pages += img
                    pNum = pages.size + 1
                    val next = createPageCanvas(pNum, null, drawFolio = false)
                    img = next.first
                    g = next.second
                    left = leftFor(pNum)
                    y = topMargin
                }
                y = drawWrappedParagraph(g, label, bodyFont, darkInk, left, y) + 4f * dpiScale
            }
            g.dispose()
            pages += img
        }

        // 5. Chapters
        chapters.forEachIndexed { idx, ch ->
            val chTitle = ch.title.ifBlank { if (isRtl) "الفصل ${idx + 1}" else "Chapter ${idx + 1}" }
            var pNum = pages.size + 1
            var (img, g) = createPageCanvas(pNum, null, drawFolio = true)
            var left = leftFor(pNum)
            var y = drawWrappedParagraph(g, chTitle, chapterFont, darkInk, left, topMargin + 18f * dpiScale, centered = true)
            y = drawWrappedParagraph(g, divider, subtitleFont, accentInk, left, y + 6f * dpiScale, centered = true) + 16f * dpiScale

            for (raw in ch.content.replace("\r\n", "\n").split("\n")) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) {
                    y += 5f * dpiScale
                    continue
                }
                val isBreak = trimmed == "***" || trimmed == "---" || trimmed == "* * *"
                val display = if (isBreak) divider else trimmed.removePrefix("# ").removePrefix("## ").removePrefix("### ").replace("**", "")
                val font = if (isBreak) subtitleFont else bodyFont
                val color = if (isBreak) accentInk else darkInk
                val h = measureHeight(g, display, font)
                if (y + h > pxH - bottomMargin) {
                    g.dispose()
                    pages += img
                    pNum = pages.size + 1
                    val hdr = if (pNum % 2 == 0) bookTitle else chTitle
                    val next = createPageCanvas(pNum, hdr, drawFolio = true)
                    img = next.first
                    g = next.second
                    left = leftFor(pNum)
                    y = topMargin
                }
                y = drawWrappedParagraph(g, display, font, color, left, y, centered = isBreak) + (if (isBreak) 8f else 4f) * dpiScale
            }
            g.dispose()
            pages += img
        }

        // 6. Back Matter
        if (cfg.aboutAuthorText.isNotBlank()) {
            val pNum = pages.size + 1
            val (img, g) = createPageCanvas(pNum, null, drawFolio = true)
            val left = leftFor(pNum)
            var y = drawWrappedParagraph(g, if (isRtl) "عن المؤلف" else "About the Author", chapterFont, darkInk, left, topMargin + 16f * dpiScale, centered = true)
            y = drawWrappedParagraph(g, divider, subtitleFont, accentInk, left, y + 6f * dpiScale, centered = true) + 16f * dpiScale
            drawWrappedParagraph(g, cfg.aboutAuthorText.trim(), bodyFont, darkInk, left, y)
            g.dispose()
            pages += img
        }

        outputPdf.parent?.let { Files.createDirectories(it) }
        val tmpOut = Files.createTempFile(outputPdf.parent ?: Path.of("."), "vaelith_book_", ".pdf.tmp")
        try {
            PDDocument().use { doc ->
                val rect = PDRectangle(ptW, ptH)
                for (pageImg in pages) {
                    val pdPage = PDPage(rect)
                    doc.addPage(pdPage)
                    val xObj = org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory.createFromImage(doc, pageImg)
                    PDPageContentStream(doc, pdPage).use { cs ->
                        cs.drawImage(xObj, 0f, 0f, ptW, ptH)
                    }
                }
                doc.save(tmpOut.toFile())
            }
            Files.move(tmpOut, outputPdf, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpOut) }
            throw t
        }
    }
}
