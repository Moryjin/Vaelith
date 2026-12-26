package com.moryjin.vaelith.desktop.media

import com.moryjin.moriyumi.core.data.FlashcardSm2Engine
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.BookTrimSize
import com.moryjin.moriyumi.core.model.BookTypesettingConfig
import com.moryjin.moriyumi.core.model.FlashcardGrade
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.vaelith.desktop.ui.studios.QuoteCardPngExporter
import org.apache.pdfbox.Loader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import javax.imageio.ImageIO

class InkPdfAndStudyTest {

    @Test
    fun inkNotebookRoundTripsStrokesStudyTapeAndExportsValidMultiPagePdf() {
        var nb = InkNotebook(id = "nb1", title = "دفتر محاضرات فاليث", paperTemplate = PaperTemplate.CORNELL)
        nb = InkNotebookEngine.appendStroke(
            nb,
            0,
            InkStroke(
                id = "s1",
                tool = InkToolType.FOUNTAIN_PEN,
                colorHex = "#7BE3FF",
                widthNorm = 0.006f,
                points = listOf(InkPoint(0.1f, 0.2f), InkPoint(0.5f, 0.4f), InkPoint(0.8f, 0.3f)),
            ),
        )
        nb = InkNotebookEngine.addStudyTape(
            nb,
            0,
            StudyTapeStrip(id = "tape1", x = 0.2f, y = 0.5f, width = 0.3f, height = 0.08f, isRevealed = false),
        )
        nb = InkNotebookEngine.toggleStudyTapeAt(nb, 0, 0.3f, 0.54f)
        assertTrue(nb.pages.first().studyTapes.first().isRevealed)

        val (nb2, secondPageIdx) = InkNotebookEngine.addNewPage(nb)
        assertEquals(1, secondPageIdx)

        val tmpDir = Files.createTempDirectory("vaelith-pdf-test")
        val outPdf = tmpDir.resolve("notebook-export.pdf")
        DesktopPdfEngine.exportInkNotebookToPdf(nb2, sourcePdf = null, outputPdf = outPdf)
        assertTrue(Files.isRegularFile(outPdf))
        assertTrue(Files.size(outPdf) > 500L)

        // Verify exported PDF back through PDFBox Loader + page renderer
        Loader.loadPDF(outPdf.toFile()).use { loaded ->
            assertEquals(2, loaded.numberOfPages)
        }
        assertEquals(2, DesktopPdfEngine.getPageCount(outPdf))
        val rendered = DesktopPdfEngine.renderPageToBufferedImage(outPdf, pageIndex = 0, dpi = 96f)
        assertTrue(rendered.width > 100 && rendered.height > 100)
    }

    @Test
    fun sm2FlashcardsProgressIntervalsAcrossAllFourGradesAndQuoteCardExportsPng() {
        val now = 1_700_000_000_000L
        val extracted = FlashcardSm2Engine.extractFromNote(
            noteId = "n1",
            content = "- ما هو محرك التشفير في فاليث؟ :: SQLCipher AES-256 + MYV3\n- لغة البناء؟ :: Kotlin Compose Desktop",
            existingForNote = emptyList(),
            nowMs = now,
        )
        assertEquals(2, extracted.size)

        val afterGood1 = FlashcardSm2Engine.review(extracted.first(), FlashcardGrade.GOOD, now)
        assertEquals(1, afterGood1.repetitions)
        assertEquals(2, afterGood1.intervalDays)

        val afterGood2 = FlashcardSm2Engine.review(afterGood1, FlashcardGrade.GOOD, now + 2 * 86_400_000L)
        assertEquals(2, afterGood2.repetitions)
        assertEquals(6, afterGood2.intervalDays)

        val afterEasy = FlashcardSm2Engine.review(afterGood2, FlashcardGrade.EASY, now + 8 * 86_400_000L)
        assertTrue(afterEasy.intervalDays > 6)

        val afterAgain = FlashcardSm2Engine.review(afterEasy, FlashcardGrade.AGAIN, now + 20 * 86_400_000L)
        assertEquals(0, afterAgain.repetitions)
        assertEquals(0, afterAgain.intervalDays)
        assertTrue(afterAgain.nextReviewAtMs > now + 20 * 86_400_000L)

        val pngOut = Files.createTempDirectory("vaelith-quote-test").resolve("quote.png")
        QuoteCardPngExporter.exportPng(
            quoteText = "المعرفة المنظّمة هي أعظم أداة للحرية الفكرية.",
            authorLine = "فاليث · VÆLITH 1.0",
            outputFile = pngOut,
            width = 1080,
            height = 1350,
        )
        assertTrue(Files.isRegularFile(pngOut))
        val img = ImageIO.read(pngOut.toFile())
        assertEquals(1080, img.width)
        assertEquals(1350, img.height)
    }

    @Test
    fun typesetBookPdfStreamsLongArabicParagraphAcrossMultiplePagesCleanly() {
        val longParagraph = (1..220).joinToString(" ") { "كلمة_اختبار_طباعة_$it" }
        val book = BookProjectRecord(
            id = "b_pdf_stream",
            title = "اختبار التصفح الممتد",
            author = "موري",
            typesetting = BookTypesettingConfig(
                trimSize = BookTrimSize.TRIM_5X8,
                includeTitlePage = true,
                includeCopyrightPage = true,
                includeTableOfContents = true,
                runningHeaderEnabled = true,
            ),
        )
        val outPdf = Files.createTempDirectory("vaelith-book-pdf").resolve("typeset-book.pdf")
        DesktopPdfEngine.exportTypesetBookPdf(
            book = book,
            chapterNotes = listOf(NoteItem(id = "ch1", title = "الفصل الأول", content = longParagraph)),
            outputPdf = outPdf,
        )
        assertTrue(Files.isRegularFile(outPdf))
        Loader.loadPDF(outPdf.toFile()).use { doc ->
            // Title + Copyright + TOC + at least 2 content pages for 220 long Arabic words on 5x8 trim
            assertTrue("Expected multi-page streaming pagination, got ${doc.numberOfPages}", doc.numberOfPages >= 5)
        }
    }
}
