package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.AuthorStudioWorkspace
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.BookTypesettingConfig
import com.moryjin.moriyumi.core.model.NormalizedPoint
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.StoryTimelineEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Round 2 Ruthless Audit Regression Tests:
 * Covers DOCX duplicate-entry Zip-Bomb defense, comment flood caps, EPUB 3 RFC 4122 UUID /
 * RTL / XML 1.0 surrogate sanitization, Fountain Arabic action-line parsing,
 * PowerSearch secret-note exclusion, Spark sealed-capsule exclusion, and chapter-less timeline events.
 */
class VaelithRound2AuditRegressionTest {

    private fun testSummary(
        id: String,
        title: String,
        excerpt: String,
        isSecretLocked: Boolean = false,
        timeCapsuleUnlockAtMs: Long? = null,
    ) = NoteSummary(
        id = id,
        title = title,
        excerpt = excerpt,
        cachedWordCount = 5,
        charCount = excerpt.length,
        folderId = null,
        isFavorite = false,
        isPinned = false,
        timeSpentSec = 0L,
        createdAtMs = 1_700_000_000_000L,
        updatedAtMs = 1_700_000_000_000L,
        isSecretLocked = isSecretLocked,
        timeCapsuleUnlockAtMs = timeCapsuleUnlockAtMs,
    )

    @Test
    fun `docx parser ignores duplicate word document xml entries to prevent zip-bomb bypass`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            val first = """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>FirstSafeParagraph</w:t></w:r></w:p></w:body></w:document>"""
            val second = """<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>DuplicateInjectedPayload</w:t></w:r></w:p></w:body></w:document>"""
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(first.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // Craft a second entry with same-length placeholder name, then patch raw bytes to duplicate "word/document.xml"
            zos.putNextEntry(ZipEntry("word/documenX.xml"))
            zos.write(second.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        val rawZip = baos.toByteArray()
        val marker = "word/documenX.xml".toByteArray(Charsets.US_ASCII)
        val replacement = "word/document.xml".toByteArray(Charsets.US_ASCII)
        var patchedCount = 0
        for (i in 0..(rawZip.size - marker.size)) {
            var match = true
            for (j in marker.indices) {
                if (rawZip[i + j] != marker[j]) { match = false; break }
            }
            if (match) {
                System.arraycopy(replacement, 0, rawZip, i, replacement.size)
                patchedCount++
            }
        }
        assertTrue("Expected both local and central header entries to be patched", patchedCount >= 2)
        val parsed = MoriyumiDocxEngine.importDocx(ByteArrayInputStream(rawZip), "dup.docx")
        assertTrue(parsed.isSuccess)
        val body = parsed.getOrThrow().content
        assertTrue(body.contains("FirstSafeParagraph"))
        assertFalse("Duplicate word/document.xml must not be parsed twice", body.contains("DuplicateInjectedPayload"))
    }

    @Test
    fun `docx comment parser caps unbounded commentRangeStart flood without OOM`() {
        val docXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p>""")
            repeat(800) { i ->
                append("""<w:commentRangeStart w:id="$i"/>""")
            }
            append("""<w:r><w:t>Highlighted text for bounded comment tracking</w:t></w:r>""")
            repeat(800) { i ->
                append("""<w:commentRangeEnd w:id="$i"/>""")
            }
            append("""</w:p></w:body></w:document>""")
        }
        val commentsXml = """<?xml version="1.0" encoding="UTF-8"?><w:comments xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:comment w:id="0" w:author="Editor" w:date="2026-12-22T10:00:00Z"><w:p><w:r><w:t>Keep it tight</w:t></w:r></w:p></w:comment></w:comments>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("word/comments.xml"))
            zos.write(commentsXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val imported = MoriyumiDocxEngine.importDocxWithComments(ByteArrayInputStream(baos.toByteArray()), "flood.docx")
        assertTrue(imported.isSuccess)
        val comments = imported.getOrThrow().comments
        assertEquals(1, comments.size)
        assertEquals("Keep it tight", comments.first().commentText)
        assertTrue(comments.first().quotedSnippet.contains("Highlighted text"))
    }

    @Test
    fun `epub 3 generates valid RFC4122 uuid, detects Arabic RTL, and strips XML 1_0 invalid surrogates`() {
        val badSurrogate = "\uD800" // lone high surrogate illegal in XML 1.0
        val book = BookProjectRecord(
            id = "b_epub_r2",
            title = "رواية النيون $badSurrogate",
            author = "موري",
            languageTag = "en", // even if language tag is en, Arabic content triggers RTL
            typesetting = BookTypesettingConfig(includeTitlePage = true, includeCopyrightPage = true),
        )
        val ch = NoteItem(
            id = "c1",
            title = "الفصل الأول",
            content = "سطر عربي جميل$badSurrogate مع نهاية آمنة.",
        )
        val epubBytes = VaelithEpub3Compiler.compileToBytes(book, listOf(ch))

        var opf = ""
        var ch1 = ""
        ZipInputStream(ByteArrayInputStream(epubBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                when (e.name) {
                    "OEBPS/content.opf" -> opf = zis.readBytes().toString(Charsets.UTF_8)
                    "OEBPS/ch1.xhtml" -> ch1 = zis.readBytes().toString(Charsets.UTF_8)
                }
                zis.closeEntry()
                e = zis.nextEntry
            }
        }

        assertTrue(
            "EPUB dc:identifier must be valid RFC 4122 urn:uuid",
            Regex("""urn:uuid:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""").containsMatchIn(opf),
        )
        assertTrue("EPUB spine must set page-progression-direction=rtl for Arabic books", opf.contains("""page-progression-direction="rtl""""))
        assertTrue("Chapter XHTML must declare dir=rtl for Arabic books", ch1.contains("""dir="rtl""""))
        assertFalse("Unpaired surrogate must be stripped from XML output", opf.contains('\uD800') || ch1.contains('\uD800'))
    }

    @Test
    fun `fountain parser does not misclassify normal Arabic action lines as CHARACTER cues`() {
        val script = """
            داخلي - المقهى القديم - ليل
            
            يجلس الكاتب وحيداً أمام نافذة المطر.
            
            @الكاتب
            هذا الفصل سيغير كل شيء.
        """.trimIndent()
        val elements = FountainScreenplayParser.parse(script)
        val actionLine = elements.firstOrNull { it.text.contains("يجلس الكاتب") }
        assertNotNull(actionLine)
        assertEquals(FountainElementKind.ACTION, actionLine!!.kind)

        val charCue = elements.firstOrNull { it.text.contains("الكاتب") && it.kind == FountainElementKind.CHARACTER }
        assertNotNull("Explicit @-prefixed Arabic character cue must still parse as CHARACTER", charCue)
    }

    @Test
    fun `power search excludes secret-locked notes and spark excludes sealed time capsules`() {
        val secretNote = testSummary(
            id = "sec_1",
            title = "سر خطير",
            excerpt = "محتوى خاص",
            isSecretLocked = true,
        )
        val normalNote = testSummary(
            id = "pub_1",
            title = "ملاحظة عادية",
            excerpt = "محتوى عادي",
            isSecretLocked = false,
        )
        val filtered = PowerSearchQueryParser.filterSummaries(
            summaries = listOf(secretNote, normalNote),
            rawQuery = "",
        )
        assertEquals(listOf("pub_1"), filtered.map { it.id })

        val now = 1_800_000_000_000L
        val sealedCapsule = testSummary(
            id = "cap_1",
            title = "رسالة للمستقبل",
            excerpt = "لا تفتحني قبل 2030",
            timeCapsuleUnlockAtMs = now + 86_400_000L,
        )
        val spark = TrackersAndSparkEngine.pickRandomSpark(listOf(sealedCapsule), nowMs = now)
        assertEquals(null, spark)
    }

    @Test
    fun `timeline view does not mark chapter-less background events as flashback jumps`() {
        val loreEvent = StoryTimelineEvent(
            id = "lore_1",
            bookId = "b1",
            eraLabel = "1800",
            title = "تأسيس المدينة",
            chronologicalYear = 1800,
            narrativeChapterIndex = null,
            orderIndex = 0,
        )
        val ch1Event = StoryTimelineEvent(
            id = "ch1_1",
            bookId = "b1",
            eraLabel = "2026",
            title = "بداية الرواية",
            chronologicalYear = 2026,
            narrativeChapterIndex = 1,
            orderIndex = 1,
        )
        val views = VaelithAuthorSuiteEngine.buildTimelineViews(
            events = listOf(loreEvent, ch1Event),
            entities = emptyList(),
            mode = VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL,
        )
        assertFalse("Chapter-less background event must not be flagged as flashback jump", views.first { it.event.id == "lore_1" }.isFlashbackJump)
        assertFalse(views.first { it.event.id == "ch1_1" }.isFlashbackJump)
    }

    @Test
    fun `series list deduplicates case-insensitively and obsidian zip skips sealed time capsules`() {
        val books = listOf(
            BookProjectRecord(id = "b1", title = "ج1", seriesName = "Neon Chronicles"),
            BookProjectRecord(id = "b2", title = "ج2", seriesName = "neon chronicles"),
        )
        assertEquals(1, VaelithAuthorSuiteEngine.listSeriesNames(AuthorStudioWorkspace(books = books)).size)

        val futureUnlock = System.currentTimeMillis() + 3_600_000L
        val sealed = NoteItem(id = "c1", title = "كبسولة مغلقة", content = "محتوى سري للمستقبل", timeCapsuleUnlockAtMs = futureUnlock)
        val openNote = NoteItem(id = "o1", title = "ملاحظة مفتوحة", content = "محتوى جاهز")
        val baos = ByteArrayOutputStream()
        MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(
            notes = listOf(sealed, openNote),
            folders = emptyList(),
            output = baos,
        )
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                names += entry.name
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(names.any { it.contains("ملاحظة") })
        assertFalse("Sealed time capsule must not be exported to Obsidian ZIP", names.any { it.contains("كبسولة") })
    }

    @Test
    fun `arabic locale heatmap and audio marker formatting remain ASCII and parseable`() {
        val prevLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ar", "EG"))
            val tag = AudioMarkerParser.formatTag(105 * 60 + 9)
            assertEquals("[⏱ 105:09]", tag)
            val parsed = AudioMarkerParser.extractMarkers("ملاحظة $tag مهمة")
            assertEquals(1, parsed.size)
            assertEquals(105 * 60 + 9, parsed.first().seconds)

            val fixedCal = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.DECEMBER, 24, 12, 0, 0) }
            val cells = JournalAnalyticsEngine.buildHeatmapCells(
                dailyWordsHistory = mapOf("2026-12-24" to 600),
                dailyWordGoal = 500,
                todayMs = fixedCal.timeInMillis,
                daysCount = 14,
            )
            assertEquals("2026-12-24", cells.last().dateKey)
            assertEquals(600, cells.last().words)
            assertEquals(4, cells.last().level)
        } finally {
            java.util.Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun `arabic letter smart list continues past item 5 and markdown imports multiline yaml tags safely`() {
        assertEquals("و. ", SmartListEngine.nextLinePrefixOnEnter("هـ. البند الخامس"))
        assertEquals("ك. ", SmartListEngine.nextLinePrefixOnEnter("ي. البند العاشر"))
        assertEquals("عنصر نهائي", SmartListEngine.stripListPrefix("ي. عنصر نهائي"))

        val md = """
            ---
            title: ملاحظة YAML
            tags:
              - رواية
              - فاليث
            ---
            النص هنا.
        """.trimIndent()
        val imported = MoriyumiMarkdownVaultEngine.importMarkdown(md, "yaml.md")
        assertTrue(imported.extractedTags.contains("رواية"))
        assertTrue(imported.extractedTags.contains("فاليث"))

        // Zip-Slip defense: folder named ".." must NEVER emit "../" inside Obsidian ZIP
        val evilFolder = com.moryjin.moriyumi.core.model.FolderItem(id = "f_evil", name = "..")
        val note = NoteItem(id = "n_safe", title = "ملاحظة", content = "نص", folderId = "f_evil")
        val baos = ByteArrayOutputStream()
        MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(listOf(note), listOf(evilFolder), baos)
        ZipInputStream(ByteArrayInputStream(baos.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                assertFalse("Zip-Slip path emitted: ${entry.name}", entry.name.contains(".."))
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    @Test
    fun `iterative RDP simplifies 15000-point stroke without StackOverflow and find-replace skips locked notes`() {
        val pts = (0 until 15_000).map { i ->
            val t = i / 15_000f
            NormalizedPoint(x = t, y = t * t * 0.5f, pressure = 0.5f)
        }
        val simplified = InkStudio2Engine.simplifyStrokeRdp(pts, epsilon = 0.002f)
        assertTrue(simplified.size in 2..pts.size)

        val futureMs = System.currentTimeMillis() + 3_600_000L
        val secret = NoteItem(id = "s1", title = "سري", content = "foo", isSecretLocked = true)
        val sealed = NoteItem(id = "c1", title = "كبسولة", content = "foo", timeCapsuleUnlockAtMs = futureMs)
        val trashed = NoteItem(id = "t1", title = "محذوف", content = "foo", isTrashed = true)
        val normal = NoteItem(id = "n1", title = "عادي", content = "foo")
        val res = ProjectFindReplaceEngine.replaceAcrossNotes(listOf(secret, sealed, trashed, normal), "foo", "bar")
        assertEquals(listOf("n1"), res.affectedNoteIds)
    }
}
