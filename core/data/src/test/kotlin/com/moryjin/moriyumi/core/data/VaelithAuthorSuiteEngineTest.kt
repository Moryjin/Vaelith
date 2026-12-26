package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.AuthorStudioWorkspace
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookChapterStatus
import com.moryjin.moriyumi.core.model.BookDividerStyle
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.BookTypesettingConfig
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.StoryBibleEntity
import com.moryjin.moriyumi.core.model.StoryEntityKind
import com.moryjin.moriyumi.core.model.StoryTimelineEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Calendar
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class VaelithAuthorSuiteEngineTest {

    @Test
    fun `dual timeline separates chronological year from narrative chapter order and detects flashbacks`() {
        val ch1Flashback = StoryTimelineEvent(
            id = "ev_flashback",
            bookId = "b1",
            eraLabel = "العصر الأول",
            title = "ليلة الحريق القديم",
            chronologicalYear = 1998,
            narrativeChapterIndex = 2,
            orderIndex = 1,
        )
        val ch0Present = StoryTimelineEvent(
            id = "ev_present",
            bookId = "b1",
            eraLabel = "العصر الحالي",
            title = "وصول المحقق",
            chronologicalYear = 2026,
            narrativeChapterIndex = 1,
            orderIndex = 0,
        )
        val ch3Future = StoryTimelineEvent(
            id = "ev_ending",
            bookId = "b1",
            eraLabel = "العصر الحالي",
            title = "المواجهة الأخيرة",
            chronologicalYear = 2027,
            narrativeChapterIndex = 3,
            orderIndex = 2,
        )

        val chrono = VaelithAuthorSuiteEngine.buildTimelineViews(
            events = listOf(ch0Present, ch1Flashback, ch3Future),
            entities = emptyList(),
            mode = VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL,
        )
        assertEquals(listOf("ev_flashback", "ev_present", "ev_ending"), chrono.map { it.event.id })
        assertTrue(chrono.first().isFlashbackJump)
        assertFalse(chrono[1].isFlashbackJump)

        val narrative = VaelithAuthorSuiteEngine.buildTimelineViews(
            events = listOf(ch0Present, ch1Flashback, ch3Future),
            entities = emptyList(),
            mode = VaelithAuthorSuiteEngine.TimelineSortMode.NARRATIVE,
        )
        assertEquals(listOf("ev_present", "ev_flashback", "ev_ending"), narrative.map { it.event.id })
    }

    @Test
    fun `auto character age calculator computes exact age and flags before-birth and after-death conflicts`() {
        val hero = StoryBibleEntity(
            id = "c_hero",
            bookId = "b1",
            name = "طارق",
            kind = StoryEntityKind.CHARACTER,
            birthYear = 1995,
            deathYear = 2040,
        )
        val brokenChar = StoryBibleEntity(
            id = "c_broken",
            bookId = "b1",
            name = "شخصية متناقضة",
            kind = StoryEntityKind.CHARACTER,
            birthYear = 2010,
            deathYear = 2005,
        )
        val evValid = StoryTimelineEvent(
            id = "e1",
            bookId = "b1",
            eraLabel = "2025",
            title = "المواجهة",
            chronologicalYear = 2025,
            linkedCharacterIds = listOf("c_hero"),
        )
        val evTooEarly = StoryTimelineEvent(
            id = "e2",
            bookId = "b1",
            eraLabel = "1990",
            title = "قبل الميلاد",
            chronologicalYear = 1990,
            linkedCharacterIds = listOf("c_hero"),
        )
        val evTooLate = StoryTimelineEvent(
            id = "e3",
            bookId = "b1",
            eraLabel = "2045",
            title = "بعد الوفاة",
            chronologicalYear = 2045,
            linkedCharacterIds = listOf("c_hero"),
        )

        val validAge = VaelithAuthorSuiteEngine.computeCharacterAgeAtYear(hero, 2025)
        assertEquals(30, validAge.ageYears)
        assertEquals(VaelithAuthorSuiteEngine.CharacterAgeStatus.ALIVE, validAge.status)

        val conflicts = VaelithAuthorSuiteEngine.detectChronologyConflicts(
            events = listOf(evValid, evTooEarly, evTooLate),
            entities = listOf(hero, brokenChar),
        )
        assertEquals(3, conflicts.size)
        assertTrue(conflicts.any { it.kind == VaelithAuthorSuiteEngine.ChronologyConflictKind.INVALID_CHARACTER_LIFESPAN })
        assertTrue(conflicts.any { it.kind == VaelithAuthorSuiteEngine.ChronologyConflictKind.APPEARS_BEFORE_BIRTH && it.eventId == "e2" })
        assertTrue(conflicts.any { it.kind == VaelithAuthorSuiteEngine.ChronologyConflictKind.APPEARS_AFTER_DEATH && it.eventId == "e3" })
    }

    @Test
    fun `deadline pacer calculates writing days excluding rest weekdays and iso date round-trips`() {
        val start = VaelithAuthorSuiteEngine.parseIsoDateToEpochDay("2026-12-22") // Tuesday
        val deadline = VaelithAuthorSuiteEngine.parseIsoDateToEpochDay("2026-12-28") // Monday (7 days inclusive)
        assertNotNull(start)
        assertNotNull(deadline)
        assertEquals("2026-12-22", VaelithAuthorSuiteEngine.formatEpochDayIso(start!!))
        assertEquals(Calendar.TUESDAY, VaelithAuthorSuiteEngine.dayOfWeekForEpochDay(start))
        assertNull(VaelithAuthorSuiteEngine.parseIsoDateToEpochDay("2026-02-31"))

        // Exclude Friday & Saturday (2 rest days out of 7 inclusive days => 5 writing days)
        val pace = VaelithAuthorSuiteEngine.computeDeadlinePace(
            targetWordCount = 10_000,
            currentWordCount = 2_500,
            deadlineEpochDay = deadline!!,
            restWeekdays = listOf(Calendar.FRIDAY, Calendar.SATURDAY),
            todayEpochDay = start,
        )
        assertEquals(7_500, pace.remainingWords)
        assertEquals(5, pace.writingDaysRemaining)
        assertEquals(1_500, pace.requiredWordsPerWritingDay)
        assertEquals(VaelithAuthorSuiteEngine.DeadlinePaceStatus.ON_TRACK, pace.status)
    }

    @Test
    fun `series bible resolver shares series-scoped entities and timeline events across books in same series`() {
        val book1 = BookProjectRecord(id = "b1", title = "الكتاب الأول", seriesName = "ملحمة السديم")
        val book2 = BookProjectRecord(id = "b2", title = "الكتاب الثاني", seriesName = "ملحمة السديم")
        val standalone = BookProjectRecord(id = "b3", title = "رواية مستقلة", seriesName = "")

        val sharedHero = StoryBibleEntity(id = "e1", bookId = "b1", name = "زين", seriesScope = true)
        val localChar = StoryBibleEntity(id = "e2", bookId = "b1", name = "عابر", seriesScope = false)
        val otherBookChar = StoryBibleEntity(id = "e3", bookId = "b3", name = "غريب", seriesScope = true)
        val sharedEvent = StoryTimelineEvent(id = "t1", bookId = "b1", eraLabel = "سنة 100", title = "تأسيس المملكة", seriesScope = true)

        val ws = AuthorStudioWorkspace(
            books = listOf(book1, book2, standalone),
            entities = listOf(sharedHero, localChar, otherBookChar),
            timelineEvents = listOf(sharedEvent),
        )

        val resolvedForBook2 = VaelithAuthorSuiteEngine.resolveEntitiesForBook(ws, book2)
        assertEquals(listOf("e1"), resolvedForBook2.map { it.id })
        assertEquals(listOf("t1"), VaelithAuthorSuiteEngine.resolveTimelineForBook(ws, book2).map { it.id })
        assertEquals(listOf("ملحمة السديم"), VaelithAuthorSuiteEngine.listSeriesNames(ws))
    }

    @Test
    fun `corkboard moveChapter updates orderIndex cleanly and status cycles`() {
        val chs = listOf(
            BookChapterRef("n1", "الفصل الأول", 0, status = BookChapterStatus.DRAFT),
            BookChapterRef("n2", "الفصل الثاني", 1, status = BookChapterStatus.REVISION),
            BookChapterRef("n3", "الفصل الثالث", 2, status = BookChapterStatus.FINAL),
        )
        val moved = VaelithAuthorSuiteEngine.moveChapter(chs, fromIndex = 2, toIndex = 0)
        assertEquals(listOf("n3", "n1", "n2"), moved.map { it.noteId })
        assertEquals(listOf(0, 1, 2), moved.map { it.orderIndex })
        assertEquals(BookChapterStatus.REVISION, BookChapterStatus.DRAFT.next())
    }

    @Test
    fun `epub 3 compiler generates front matter copyright dedication ornamental dividers and back matter`() {
        val book = BookProjectRecord(
            id = "book_typeset",
            title = "ظلال النيون",
            subtitle = "رواية عربية",
            author = "موري",
            seriesName = "سلسلة النيون",
            languageTag = "ar",
            typesetting = BookTypesettingConfig(
                includeTitlePage = true,
                includeCopyrightPage = true,
                copyrightYear = "2026",
                dedicationText = "إلى كل قارئ يبحث عن الحقيقة.",
                aboutAuthorText = "موري كاتب ومبرمج مستقل.",
                dividerStyle = BookDividerStyle.ORNAMENT_DIAMOND,
            ),
        )
        val chapter = NoteItem(
            id = "n1",
            title = "الفصل الأول",
            content = "الفقرة الأولى.\n\n***\n\nالفقرة الثانية بعد الفاصل.",
        )
        val epubBytes = VaelithEpub3Compiler.compileToBytes(book, listOf(chapter))
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(epubBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                e = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("OEBPS/titlepage.xhtml"))
        assertTrue(entries.containsKey("OEBPS/copyright.xhtml"))
        assertTrue(entries.containsKey("OEBPS/dedication.xhtml"))
        assertTrue(entries.containsKey("OEBPS/about.xhtml"))
        assertTrue(entries["OEBPS/ch1.xhtml"]!!.contains("◆   ❖   ◆"))
        assertTrue(entries["OEBPS/copyright.xhtml"]!!.contains("2026"))
        assertTrue(entries["OEBPS/dedication.xhtml"]!!.contains("إلى كل قارئ"))
        assertTrue(entries["OEBPS/about.xhtml"]!!.contains("موري كاتب"))
        // Arabic RTL should NOT apply ::first-letter CSS which breaks cursive joining
        assertFalse(entries["OEBPS/style.css"]!!.contains("::first-letter"))
    }

    @Test
    fun `docx editorial review import extracts comments xml and quoted range snippets safely`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun put(name: String, xml: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            put(
                "word/document.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p>
                      <w:commentRangeStart w:id="7"/>
                      <w:r><w:t>دخل البطل القصر المهجور</w:t></w:r>
                      <w:commentRangeEnd w:id="7"/>
                    </w:p>
                  </w:body>
                </w:document>""".trimIndent(),
            )
            put(
                "word/comments.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
                <w:comments xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:comment w:id="7" w:author="المحرر الأدبي" w:date="2026-12-22T10:00:00Z">
                    <w:p><w:r><w:t>صف صوت خطواته هنا لزيادة التوتر</w:t></w:r></w:p>
                  </w:comment>
                </w:comments>""".trimIndent(),
            )
        }

        val review = MoriyumiDocxEngine.importDocxWithComments(
            ByteArrayInputStream(baos.toByteArray()),
            "chapter_review.docx",
        ).getOrThrow()

        assertEquals(1, review.comments.size)
        val c = review.comments.first()
        assertEquals("المحرر الأدبي", c.author)
        assertEquals("2026-12-22", c.dateIso)
        assertEquals("دخل البطل القصر المهجور", c.quotedSnippet)
        assertEquals("صف صوت خطواته هنا لزيادة التوتر", c.commentText)
    }

    @Test
    fun `docx editorial review export produces valid re-importable docx`() {
        val out = ByteArrayOutputStream()
        MoriyumiDocxEngine.exportReviewPacketDocx(
            bookTitle = "رواية الاختبار",
            authorName = "موري",
            chapters = listOf(NoteItem(id = "c1", title = "البداية", content = "كان يا ما كان.")),
            output = out,
        )
        val reimported = MoriyumiDocxEngine.importDocx(ByteArrayInputStream(out.toByteArray()), "review.docx").getOrThrow()
        assertTrue(reimported.content.contains("البداية"))
        assertTrue(reimported.content.contains("كان يا ما كان"))
    }
}
