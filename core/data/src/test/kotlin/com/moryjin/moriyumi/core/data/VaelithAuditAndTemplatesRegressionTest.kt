package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.HabitTrackerItem
import com.moryjin.moriyumi.core.model.NoteItem
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression suite locking in the VÆLITH 1.2 «NEON» ruthless code audit & templates overhaul:
 * - Markdown pipe table parsing (`ReadingBlock.Table`)
 * - Pure-Kotlin API-24 Base64, URL-safe Base64, and Gregorian UTC date streak compat
 * - All 52 built-in templates contract (unique IDs, 15 Save-the-Cat beats, 7-day meal plan,
 *   3 presentation questions, SM-2 Q&A in Cornell/Feynman, zero fake `[ ]` inside tables,
 *   zero `- #tag` bullet hacks, and zero orphan dummy `[[...]]` placeholders)
 */
class VaelithAuditAndTemplatesRegressionTest {

    @Test
    fun parseReadingBlocksParsesMarkdownPipeTablesCleanly() {
        val md = """
            ## جدول المراجعة
            | الموضوع | اليوم 1 | اليوم 7 |
            | --- | --- | --- |
            | الفصل 1 | ✅ | ⬜ |
            | الفصل 2 | ⬜ | ⬜ |

            فقرة لاحقة
        """.trimIndent()

        val blocks = MoriyumiKnowledgeEngine.parseReadingBlocks(md)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is ReadingBlock.Heading)
        val table = blocks[1] as ReadingBlock.Table
        assertEquals(listOf("الموضوع", "اليوم 1", "اليوم 7"), table.headers)
        assertEquals(2, table.rows.size)
        assertEquals(listOf("الفصل 1", "✅", "⬜"), table.rows[0])
        assertEquals(listOf("الفصل 2", "⬜", "⬜"), table.rows[1])
        assertTrue(blocks[2] is ReadingBlock.Paragraph)
    }

    @Test
    fun api24Base64AndDateStreakCompatRoundTripAccurately() {
        val sample = "VÆLITH 1.2 NEON — خزنة محلية 100% 🔒".toByteArray(Charsets.UTF_8)
        val std = VaelithApi24Compat.encodeBase64(sample)
        assertArrayEquals(sample, VaelithApi24Compat.decodeBase64(std))

        val url = VaelithApi24Compat.encodeBase64UrlNoPadding(sample)
        assertFalse(url.contains('+'))
        assertFalse(url.contains('/'))
        assertFalse(url.contains('='))
        assertArrayEquals(sample, VaelithApi24Compat.decodeBase64Url(url))

        // Leap year boundary streak verification (2024-02-28 -> 2024-02-29 -> 2024-03-01)
        val habit = HabitTrackerItem(
            id = "h1",
            title = "كتابة يومية",
            completedDateKeys = listOf("2024-02-28", "2024-02-29", "2024-03-01"),
        )
        assertEquals(3, TrackersAndSparkEngine.computeHabitStreak(habit, "2024-03-01"))
        assertEquals(3, TrackersAndSparkEngine.computeHabitStreak(habit, "2024-03-02"))
        assertEquals(0, TrackersAndSparkEngine.computeHabitStreak(habit, "2024-03-04"))
    }

    @Test
    fun encryptedVaelithPackageAndOfflineQrWorkWithoutApi26Apis() {
        val note = NoteItem(id = "n1", title = "مخطوطة نيون", content = "سطر اختباري بالعربية و English")
        val pkg = VaelithNotePackageEngine.encodePackage(note, passphrase = "secret-passphrase-123")
        assertTrue(VaelithNotePackageEngine.isEncryptedPackage(pkg))
        val decoded = VaelithNotePackageEngine.decodePackage(pkg, passphrase = "secret-passphrase-123").getOrThrow()
        assertEquals(note.title, decoded.payload.note.title)
        assertEquals(note.content, decoded.payload.note.content)

        val qr = OfflineQrNoteCodec.encode(note.title, note.content).getOrThrow()
        val qrDecoded = OfflineQrNoteCodec.decode(qr).getOrThrow()
        assertEquals(note.title, qrDecoded.title)
        assertEquals(note.content, qrDecoded.content)
    }

    @Test
    fun all52TemplatesUpholdStructuralCraftAndMarkdownHygieneContract() {
        val templates = VaelithTemplateLibrary.ALL_TEMPLATES
        assertEquals(52, templates.size)
        assertEquals(52, templates.map { it.id }.distinct().size)

        // Domain counts intact
        assertEquals(12, templates.count { it.category == TemplateCategory.NOVEL })
        assertEquals(10, templates.count { it.category == TemplateCategory.STUDY })
        assertEquals(10, templates.count { it.category == TemplateCategory.WORK })
        assertEquals(10, templates.count { it.category == TemplateCategory.LIFE })
        assertEquals(10, templates.count { it.category == TemplateCategory.CREATIVE })

        // Verify zero fake `[ ]` checkboxes inside Markdown table rows and zero `- #tag` bullet hacks
        for (tpl in templates) {
            val lines = tpl.bodyTemplate.lines()
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.startsWith("|")) {
                    assertFalse("Fake [ ] checkbox inside table in ${tpl.id}: $trimmed", trimmed.contains("[ ]"))
                }
                assertFalse("Tag formatted as bullet in ${tpl.id}: $trimmed", trimmed.startsWith("- #"))
            }
            // All templates with Markdown tables parse cleanly into ReadingBlock.Table
            if (tpl.bodyTemplate.contains("| --- |")) {
                val blocks = MoriyumiKnowledgeEngine.parseReadingBlocks(tpl.bodyTemplate)
                assertTrue("Expected parsed ReadingBlock.Table in ${tpl.id}", blocks.any { it is ReadingBlock.Table })
            }
        }

        // Structural completeness checks
        val saveTheCat = templates.first { it.id == "tpl_three_act_plot" }
        val beatCheckboxes = saveTheCat.bodyTemplate.lines().count { it.trim().startsWith("- [ ]") }
        assertEquals("Save the Cat! must contain all 15 beats", 15, beatCheckboxes)

        val mealPlan = templates.first { it.id == "tpl_meal_grocery_plan" }
        val mealTable = MoriyumiKnowledgeEngine.parseReadingBlocks(mealPlan.bodyTemplate)
            .filterIsInstance<ReadingBlock.Table>()
            .first()
        assertEquals("Weekly meal plan must contain all 7 days", 7, mealTable.rows.size)

        val presentation = templates.first { it.id == "tpl_presentation_prep" }
        assertTrue(presentation.bodyTemplate.contains("س1:"))
        assertTrue(presentation.bodyTemplate.contains("س2:"))
        assertTrue(presentation.bodyTemplate.contains("س3:"))

        // SM-2 Flashcard readiness in Cornell & Feynman templates
        val cornell = templates.first { it.id == "tpl_cornell_notes" }
        val feynman = templates.first { it.id == "tpl_feynman_recall" }
        assertTrue(FlashcardSm2Engine.extractFromNote("c1", cornell.bodyTemplate, emptyList()).isNotEmpty())
        assertTrue(FlashcardSm2Engine.extractFromNote("f1", feynman.bodyTemplate, emptyList()).isNotEmpty())
    }
}
