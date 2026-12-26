package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec
import com.moryjin.moriyumi.core.model.WritingTextAlign
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class VaelithParagraphAlignCodecTest {

    @Test
    fun aligningOneParagraphLeavesAllOtherParagraphsUntouched() {
        val text = "العنوان الرئيسي\nالفقرة الأولى هنا\nالفقرة الثانية هنا"
        // Cursor inside line 0 ("العنوان الرئيسي")
        val aligns1 = VaelithParagraphAlignCodec.applyAlignmentToSelection(
            text = text,
            alignments = emptyMap(),
            selStart = 4,
            selEnd = 4,
            align = WritingTextAlign.CENTER,
        )
        assertEquals(mapOf(0 to WritingTextAlign.CENTER), aligns1)
        assertNull(aligns1[1])
        assertNull(aligns1[2])

        // Cursor inside line 2 ("الفقرة الثانية هنا")
        val line2Start = text.lastIndexOf('\n') + 1
        val aligns2 = VaelithParagraphAlignCodec.applyAlignmentToSelection(
            text = text,
            alignments = aligns1,
            selStart = line2Start + 3,
            selEnd = line2Start + 3,
            align = WritingTextAlign.LEFT,
        )
        assertEquals(WritingTextAlign.CENTER, aligns2[0])
        assertNull(aligns2[1])
        assertEquals(WritingTextAlign.LEFT, aligns2[2])

        // Round-trip encode -> decode preserves clean text and exact per-line alignments
        val encoded = VaelithParagraphAlignCodec.encode(text, aligns2)
        val decoded = VaelithParagraphAlignCodec.decode(encoded)
        assertEquals(text, decoded.text)
        assertEquals(aligns2, decoded.alignments)

        // Word count and display title ignore metadata completely
        assertEquals(countWords(text), countWords(encoded))
        assertEquals("العنوان الرئيسي", deriveDisplayTitle("", encoded))
    }

    @Test
    fun insertingAndDeletingNewlinesRemapsSubsequentParagraphAlignments() {
        val oldText = "عنوان\nفقرة أولى\nخاتمة"
        val oldAligns = mapOf(
            0 to WritingTextAlign.CENTER,
            2 to WritingTextAlign.LEFT,
        )

        // Press Enter at end of line 0 -> new line 1 inherits CENTER, old line 2 shifts to line 3!
        val afterEnter = "عنوان\n\nفقرة أولى\nخاتمة"
        val remapped = VaelithParagraphAlignCodec.remapAfterTextEdit(oldText, afterEnter, oldAligns)
        assertEquals(WritingTextAlign.CENTER, remapped[0])
        assertEquals(WritingTextAlign.CENTER, remapped[1])
        assertNull(remapped[2])
        assertEquals(WritingTextAlign.LEFT, remapped[3])

        // Delete that blank newline -> shifts back cleanly!
        val afterBackspace = VaelithParagraphAlignCodec.remapAfterTextEdit(afterEnter, oldText, remapped)
        assertEquals(WritingTextAlign.CENTER, afterBackspace[0])
        assertNull(afterBackspace[1])
        assertEquals(WritingTextAlign.LEFT, afterBackspace[2])
    }

    @Test
    fun multiLineSelectionAlignsOnlySelectedParagraphs() {
        val text = "سطر 0\nسطر 1\nسطر 2\nسطر 3"
        val line1Start = text.indexOf("سطر 1")
        val line2End = text.indexOf("سطر 2") + "سطر 2".length
        val result = VaelithParagraphAlignCodec.applyAlignmentToSelection(
            text = text,
            alignments = emptyMap(),
            selStart = line1Start,
            selEnd = line2End,
            align = WritingTextAlign.CENTER,
        )
        assertNull(result[0])
        assertEquals(WritingTextAlign.CENTER, result[1])
        assertEquals(WritingTextAlign.CENTER, result[2])
        assertNull(result[3])
    }

    @Test
    fun readingBlocksAndDocxExportRespectPerParagraphAlignmentAndStripMetadata() {
        val rawText = "# عنوان مركزي\nفقرة يمين عادية\nخاتمة يسار"
        val encoded = VaelithParagraphAlignCodec.encode(
            rawText,
            mapOf(0 to WritingTextAlign.CENTER, 2 to WritingTextAlign.LEFT),
        )

        val blocks = MoriyumiKnowledgeEngine.parseReadingBlocks(encoded)
        assertEquals(3, blocks.size)
        assertEquals(WritingTextAlign.CENTER, blocks[0].align)
        assertNull(blocks[1].align)
        assertEquals(WritingTextAlign.LEFT, blocks[2].align)
        assertFalse(blocks.any { it.toString().contains("vaelith-align") })

        val out = ByteArrayOutputStream()
        MoriyumiDocxEngine.exportDocx("اختبار", encoded, out)
        var docXml = ""
        ZipInputStream(out.toByteArray().inputStream()).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name == "word/document.xml") {
                    docXml = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                e = zis.nextEntry
            }
        }
        assertTrue(docXml.contains("""<w:jc w:val="center"/>"""))
        assertTrue(docXml.contains("""<w:jc w:val="left"/>"""))
        assertFalse(docXml.contains("vaelith-align"))
    }
}
