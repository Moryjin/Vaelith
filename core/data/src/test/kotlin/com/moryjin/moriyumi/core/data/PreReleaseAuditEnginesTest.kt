package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory

class PreReleaseAuditEnginesTest {

    private fun buildZip(entries: Map<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, body) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(body.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    @Test
    fun zipImporterSkipsObsidianTrashDeduplicatesKeepAllowsEllipsisAndAvoidsChecklistDoubling() {
        val zipBytes = buildZip(
            mapOf(
                ".obsidian/app.json" to """{"vimMode":true}""",
                ".obsidian/workspace.json" to """{"main":{"id":"abc"}}""",
                ".trash/deleted.md" to "should never return from the dead",
                "Notes/انتظر....md" to "---\ntitle: قصة\n---\n- [ ] مهمة أولى\n- [x] مهمة ثانية\nنص عادي",
                "Takeout/Keep/Idea1.json" to """{"title":"Keep Note","textContent":"Hello from Keep","isArchived":true}""",
                "Takeout/Keep/Idea1.html" to """<html><head><title>Keep Note</title></head><body><div class="content">Hello from Keep</div></body></html>""",
            ),
        )
        val res = UniversalImporterEngine.importFile("vault.zip", zipBytes)
        // Only 2 real notes: "انتظر....md" and deduplicated Keep "Idea1.json"
        assertEquals(2, res.notes.size)

        val mdNote = res.notes.first { it.title == "قصة" }
        assertEquals(NoteKind.CHECKLIST, mdNote.noteKind)
        assertEquals(2, mdNote.checklistItems.size)
        // Checklist items must NOT also remain duplicated inside body content
        assertFalse(mdNote.content.contains("- [ ] مهمة أولى"))
        assertTrue(mdNote.content.contains("نص عادي"))

        val keepNote = res.notes.first { it.title == "Keep Note" }
        assertTrue("Archived Keep note must carry #مؤرشف tag", keepNote.content.contains("#مؤرشف"))
    }

    @Test
    fun zipImporterStillBlocksParentTraversalSegments() {
        val evilZip = buildZip(mapOf("../escape.md" to "evil"))
        val res = UniversalImporterEngine.importFile("evil.zip", evilZip)
        assertTrue(res.notes.isEmpty())
        assertTrue(res.skippedFiles >= 1)
    }

    @Test
    fun proofreadingEnginePreservesArabicTanweenFlashcardsAndHomographs() {
        val validArabic = "شكراً جداً لك، مثلاً سار في طريقه ثم كلمه عن حياه هادئة وقرأ قراءه وعلم انه صادق."
        val issues = VaelithProofreadingEngine.analyze(validArabic)
        assertTrue("Valid Arabic prose with tanween & homographs must have 0 issues, got: $issues", issues.isEmpty())

        // Idempotency test: applying all fixes on misspelled text yields 0 remaining auto-fixable issues
        val misspelled = "شكرا جدا الى مدرسه انشاء الله"
        val once = VaelithProofreadingEngine.applyAllFixes(misspelled)
        assertEquals("شكراً جداً إلى مدرسة إن شاء الله", once)
        val afterOnceIssues = VaelithProofreadingEngine.analyze(once).filter { it.canAutoFix }
        assertTrue("Re-analyzing after applyAllFixes must find 0 fixable issues, got: $afterOnceIssues", afterOnceIssues.isEmpty())
        assertFalse("Must never double-stack tanween", once.contains("ًً"))

        // Flashcard :: delimiter and German "im Haus" must stay untouched
        val cardAndGerman = "عاصمة فلسطين :: القدس\nWir sind im Haus."
        val cardIssues = VaelithProofreadingEngine.analyze(cardAndGerman)
        assertTrue("Flashcard :: and German 'im' must not be altered: $cardIssues", cardIssues.isEmpty())
    }

    @Test
    fun voicePunctuationAndSmartListFixesWorkCleanly() {
        val processed = VoicePunctuationProcessor.process("مرحبا فاصلة كيف حالك علامة استفهام سطر جديد افتح اقتباس جميل أغلق اقتباس نقطة")
        assertEquals("مرحبا، كيف حالك؟\n«جميل».", processed)

        // Single lowercase Latin letter 'c.' must advance to 'd. ', NOT Roman 'ci. '
        assertEquals("d. ", SmartListEngine.nextLinePrefixOnEnter("c. third item"))
        assertEquals("e. ", SmartListEngine.nextLinePrefixOnEnter("d. fourth item"))
        assertEquals("V. ", SmartListEngine.nextLinePrefixOnEnter("IV. fourth chapter"))
        assertEquals("ii. ", SmartListEngine.nextLinePrefixOnEnter("i. first roman"))
    }

    @Test
    fun knowledgeSolarAndWrappedEnginesExcludeSecretAndSealedCapsuleNotes() {
        val futureMs = System.currentTimeMillis() + 86_400_000L
        val publicNote = NoteItem(id = "pub", title = "Visible", content = "Links [[SecretTitle]] and [[CapsuleTitle]]", planetId = "earth")
        val secretNote = NoteItem(id = "sec", title = "SecretTitle", content = "top secret", isSecretLocked = true, planetId = "mars")
        val capsuleNote = NoteItem(id = "cap", title = "CapsuleTitle", content = "future", timeCapsuleUnlockAtMs = futureMs, planetId = "mars")
        val all = listOf(publicNote, secretNote, capsuleNote)

        assertNull(MoriyumiKnowledgeEngine.resolveTargetNote("SecretTitle", all))
        assertNull(MoriyumiKnowledgeEngine.resolveTargetNote("CapsuleTitle", all))
        assertEquals(1, MoriyumiKnowledgeEngine.buildGraph(all).nodes.size)

        val planetCounts = SolarWorldKeplerEngine.groupNoteCountsByPlanet(all)
        assertEquals(1, planetCounts["earth"])
        assertNull(planetCounts["mars"])

        val summaries = listOf(
            NoteSummary(
                id = "pub",
                title = "Visible",
                excerpt = "ok",
                cachedWordCount = 10,
                charCount = 20,
                folderId = null,
                isFavorite = false,
                isPinned = false,
                timeSpentSec = 0L,
                createdAtMs = 1L,
                updatedAtMs = 1L,
            ),
            NoteSummary(
                id = "sec",
                title = "",
                excerpt = "",
                cachedWordCount = 0,
                charCount = 0,
                folderId = null,
                isFavorite = false,
                isPinned = false,
                timeSpentSec = 0L,
                createdAtMs = 1L,
                updatedAtMs = 1L,
                isSecretLocked = true,
            ),
            NoteSummary(
                id = "cap",
                title = "Cap",
                excerpt = "",
                cachedWordCount = 0,
                charCount = 0,
                folderId = null,
                isFavorite = false,
                isPinned = false,
                timeSpentSec = 0L,
                createdAtMs = 1L,
                updatedAtMs = 1L,
                timeCapsuleUnlockAtMs = futureMs,
            ),
        )
        val wrapped = VaelithWrappedEngine.buildReport(summaries)
        assertEquals(1, wrapped.totalNotes)
    }

    @Test
    fun epub3ProducesWellFormedXhtmlAndRespectsEnglishDirectionWithStrayArabic() {
        val book = BookProjectRecord(id = "b1", title = "Midnight Letters", author = "Author", languageTag = "en")
        val ch = NoteItem(
            id = "c1",
            title = "Chapter 1",
            content = "This is ***bold italic*** and **crossed *edge** case* with one Arabic word سلام inside an English novel.",
        )
        val epubBytes = VaelithEpub3Compiler.compileToBytes(book, listOf(ch))
        val dbf = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        var checkedXhtml = 0
        var sawLtrHtml = false
        ZipInputStream(ByteArrayInputStream(epubBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                if (entry.name.endsWith(".xhtml") || entry.name.endsWith(".opf")) {
                    val xmlBytes = zis.readBytes()
                    // Must parse strictly as valid XML with zero malformed tag nesting!
                    val doc = dbf.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
                    if (entry.name.endsWith("ch1.xhtml")) {
                        checkedXhtml++
                        val xmlStr = String(xmlBytes, Charsets.UTF_8)
                        assertTrue("Expected ltr for English book with stray Arabic word", xmlStr.contains("""dir="ltr""""))
                        assertTrue("Expected proper bold+italic nesting", xmlStr.contains("<strong><em>bold italic</em></strong>"))
                        sawLtrHtml = true
                    }
                    assertNotNull(doc)
                }
                zis.closeEntry()
            }
        }
        assertEquals(1, checkedXhtml)
        assertTrue(sawLtrHtml)
    }

    @Test
    fun diffTruncationTreeOrphanReparentingPackageSanitizationAndAntipodalSlerpWork() {
        // 1. Diff truncation marker
        val oldBig = (1..700).joinToString(" ") { "old$it" }
        val newBig = (1..700).joinToString(" ") { "new$it" }
        val diff = VaelithDiffEngine.diffWords(oldBig, newBig)
        assertTrue(diff.truncated)
        assertTrue(diff.segments.any { it.text.contains("[+50]") })

        // 2. Orphan child re-parenting when middle node is secret/missing
        val root = NoteItem(id = "r", title = "Root", content = "root text", treeId = "t1", parentNoteId = null)
        val hiddenMid = NoteItem(id = "m", title = "Mid", content = "secret", treeId = "t1", parentNoteId = "r", isSecretLocked = true)
        val child = NoteItem(id = "c", title = "Child", content = "child text", treeId = "t1", parentNoteId = "m")
        val status = IdeaTreeGrowthEngine.evaluateTree("t1", listOf(root, hiddenMid, child), emptySet())
        assertNotNull(status)
        val childBranch = status!!.nodes.first { it.noteId == "c" }
        assertEquals("Orphaned child must re-parent to root", "r", childBranch.parentNoteId)

        // 3. .vaelith package strips private local paths & secret lock flag
        val sensitive = NoteItem(
            id = "n1",
            title = "Shared",
            content = "Body",
            isSecretLocked = true,
            sourcePdfUri = "content://private/doc.pdf",
            treeNodeImageUri = "/data/user/0/secret.jpg",
            attachments = listOf(NoteAttachment("a1", com.moryjin.moriyumi.core.model.AttachmentType.IMAGE, "x.jpg", "/private/x.jpg")),
            folderId = "f1",
            tagIds = listOf("t1"),
            reminderAtMs = 999999L,
        )
        val pkgBytes = VaelithNotePackageEngine.encodePackage(sensitive, passphrase = null)
        val decoded = VaelithNotePackageEngine.decodePackage(pkgBytes, passphrase = null).getOrThrow()
        assertFalse(decoded.payload.note.isSecretLocked)
        assertNull(decoded.payload.note.sourcePdfUri)
        assertNull(decoded.payload.note.treeNodeImageUri)
        assertTrue(decoded.payload.note.attachments.isEmpty())
        assertNull(decoded.payload.note.folderId)
        assertTrue(decoded.payload.note.tagIds.isEmpty())
        assertNull(decoded.payload.note.reminderAtMs)

        // 4. Antipodal SLERP never produces NaN
        val mid = SolarWorldKeplerEngine.greatCircleInterpolate(0f, 0f, 0f, 180f, 0.5f)
        assertTrue(mid.latDeg.isFinite())
        assertTrue(mid.lonDeg.isFinite())

        // 5. NoteTextPowerEngine skips code fences, hex colors, and escapes table pipes
        val md = "```\n# not a heading\n```\r\n# Real Heading\r\nColor #FF00AA and #tag/sub"
        val toc = NoteTextPowerEngine.extractTocHeadings(md)
        assertEquals(1, toc.size)
        assertEquals("Real Heading", toc[0].title)
        assertEquals("# Real Heading", md.substring(toc[0].charOffset, toc[0].charOffset + 14))
        val tags = NoteTextPowerEngine.extractNestedTags(md)
        assertEquals(listOf("tag/sub"), tags)

        val table = NoteTextPowerEngine.buildMarkdownTable(listOf("A|B"), listOf(listOf("x|y\nz")))
        assertTrue(table.contains("A\\|B"))
        assertTrue(table.contains("x\\|y z"))
        val parsedBlocks = MoriyumiKnowledgeEngine.parseReadingBlocks(table)
        val parsedTable = parsedBlocks.first() as ReadingBlock.Table
        assertEquals(listOf("A|B"), parsedTable.headers)
        assertEquals(listOf("x|y z"), parsedTable.rows.first())
    }
}
