package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.AudioTimestampAnchor
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.HabitTrackerItem
import com.moryjin.moriyumi.core.model.ImageOcclusionCard
import com.moryjin.moriyumi.core.model.NormalizedPoint
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.PdfInkStroke
import com.moryjin.moriyumi.core.model.ReadingBookTrackerItem
import com.moryjin.moriyumi.core.model.SmartFolderRule
import com.moryjin.moriyumi.core.model.StudyMaskingTapeRect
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
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class VaelithWaves2To6EnginesTest {

    // ==================== WAVE W2: CUSTOM FONT VALIDATOR & WRAPPED ====================

    @Test
    fun customFontValidatorAcceptsTtfOtfAndRejectsSpoofedOrZipSlip() {
        val fakeTtf = byteArrayOf(0x00, 0x01, 0x00, 0x00) + ByteArray(64)
        val fakeOtf = byteArrayOf('O'.code.toByte(), 'T'.code.toByte(), 'T'.code.toByte(), 'O'.code.toByte()) + ByteArray(64)
        val fakeSpoof = "not a font file at all".toByteArray()

        assertEquals(1, CustomFontValidator.extractFontsFromInput("Amiri.ttf", fakeTtf).getOrThrow().size)
        assertEquals(1, CustomFontValidator.extractFontsFromInput("Cairo.otf", fakeOtf).getOrThrow().size)
        assertTrue(CustomFontValidator.extractFontsFromInput("spoof.ttf", fakeSpoof).isFailure)

        // Build a ZIP with a Zip-Slip entry -> must fail cleanly
        val badZipOut = ByteArrayOutputStream()
        ZipOutputStream(badZipOut).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.ttf"))
            zos.write(fakeTtf)
            zos.closeEntry()
        }
        assertTrue(CustomFontValidator.extractFontsFromInput("bad.zip", badZipOut.toByteArray()).isFailure)

        // Clean ZIP bundle -> extracts valid font
        val goodZipOut = ByteArrayOutputStream()
        ZipOutputStream(goodZipOut).use { zos ->
            zos.putNextEntry(ZipEntry("fonts/Tajawal.ttf"))
            zos.write(fakeTtf)
            zos.closeEntry()
        }
        val extracted = CustomFontValidator.extractFontsFromInput("pack.zip", goodZipOut.toByteArray()).getOrThrow()
        assertEquals(1, extracted.size)
        assertTrue(extracted.first().fileName.endsWith(".ttf"))
        assertFalse(extracted.first().fileName.contains(".."))
    }

    @Test
    fun wrappedEngineComputesH1SafeSummaryInsights() {
        val now = System.currentTimeMillis()
        val summaries = listOf(
            sampleSummary("1", "الفصل الأول", words = 1200, pinned = true, fav = true, tags = listOf("رواية", "أدب"), created = now),
            sampleSummary("2", "سري", words = 5000, secret = true, tags = listOf("خاص"), created = now),
            sampleSummary("3", "الفصل الثاني", words = 800, tags = listOf("رواية"), created = now),
        )
        val wrapped = VaelithWrappedEngine.buildReport(summaries)
        // B5-05: Secret notes must be excluded from totalNotes so wrapped stats never leak hidden vault counts
        assertEquals(2, wrapped.totalNotes)
        assertEquals(1, wrapped.pinnedCount)
        assertEquals(1, wrapped.favoriteCount)
        assertEquals("رواية", wrapped.topTag)
        // Secret note must never leak as longestNoteTitle
        assertEquals("الفصل الأول", wrapped.longestNoteTitle)
    }

    // ==================== WAVE W3: PROSE RADAR, FIND/REPLACE, EPUB 3, FOUNTAIN, TRANSCLUSION ====================

    @Test
    fun epub3CompilerProducesValidRtlEpubWithMimetypeFirst() {
        val ch1 = NoteItem(id = "c1", title = "الفصل الأول", content = "كان يا ما كان في مدينة النيون.\n\nبدأ السفر.")
        val ch2 = NoteItem(id = "c2", title = "الفصل الثاني", content = "استمرت الرحلة نحو النجوم.")
        val project = BookProjectRecord(
            id = "b1",
            title = "مدن النيون",
            author = "موري",
            languageTag = "ar",
            chapters = listOf(
                BookChapterRef("c1", "الفصل الأول", 0),
                BookChapterRef("c2", "الفصل الثاني", 1),
            ),
        )
        val epubBytes = VaelithEpub3Compiler.compileToBytes(project, listOf(ch1, ch2))
        val entryNames = mutableListOf<String>()
        var opfContent = ""
        var ch1Content = ""
        ZipInputStream(ByteArrayInputStream(epubBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entryNames += e.name
                val text = zis.readBytes().toString(Charsets.UTF_8)
                if (e.name.endsWith("content.opf")) opfContent = text
                if (e.name.endsWith("ch1.xhtml")) ch1Content = text
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        assertEquals("mimetype", entryNames.first())
        assertTrue(entryNames.contains("META-INF/container.xml"))
        assertTrue(entryNames.contains("OEBPS/content.opf"))
        assertTrue(opfContent.contains("مدن النيون"))
        assertTrue(ch1Content.contains("dir=\"rtl\""))
    }

    @Test
    fun proseRadarFindReplaceFountainAndTransclusionWithCycleGuard() {
        val longSentence = (1..40).joinToString(" ") { "كلمة$it" } + "."
        val radar = ProseRadarAnalyzer.analyze("كلمة كلمة كلمة. $longSentence")
        assertTrue(radar.wordCount >= 40)
        assertEquals(1, radar.longSentenceCount)

        val n1 = NoteItem(id = "n1", title = "A", content = "أحمد ذهب. أحمد عاد.")
        val res = ProjectFindReplaceEngine.replaceAcrossNotes(listOf(n1), "أحمد", "طارق")
        assertEquals(2, res.totalReplacements)
        assertEquals("طارق ذهب. طارق عاد.", res.updatedNotes.first().content)

        val blocks = FountainScreenplayParser.parse("INT. LIBRARY - NIGHT\n\nMORI\n(quietly)\nLet us write.")
        assertEquals(FountainElementKind.SCENE_HEADING, blocks[0].kind)
        assertEquals(FountainElementKind.CHARACTER, blocks[1].kind)
        assertEquals(FountainElementKind.PARENTHETICAL, blocks[2].kind)
        assertEquals(FountainElementKind.DIALOGUE, blocks[3].kind)

        // Transclusion cycle guard
        val map = mapOf(
            "Alpha" to "Intro ![[Beta]]",
            "Beta" to "Middle ![[Alpha]]",
        )
        val resolved = TransclusionResolver.resolve("Start ![[Alpha]]", lookupByTitle = { title -> map[title] })
        assertTrue(resolved.contains("Intro"))
        assertTrue(resolved.contains("Middle"))
    }

    // ==================== WAVE W4: UNIVERSAL IMPORTER, UNDO JOURNAL & DECOY POLICY ====================

    @Test
    fun universalImporterHandlesKeepObsidianCsvAndBlocksZipSlip() {
        val keepJson = """
            {"title":"مهام اليوم","textContent":"","isPinned":true,"listContent":[{"text":"مراجعة","isChecked":true}],"labels":[{"name":"عمل"}]}
        """.trimIndent()
        val keepRes = UniversalImporterEngine.importFile("keep.json", keepJson.toByteArray())
        assertEquals(1, keepRes.notes.size)
        assertTrue(keepRes.notes.first().isPinned)
        assertEquals(1, keepRes.notes.first().checklistItems.size)
        assertTrue(keepRes.notes.first().content.contains("#عمل"))

        val obsMd = "---\ntitle: ملاحظة أوبسيديان\ntags: [معرفة, كتب]\n---\nمحتوى جميل مع [[رابط]]"
        val obsRes = UniversalImporterEngine.importFile("note.md", obsMd.toByteArray())
        assertEquals("ملاحظة أوبسيديان", obsRes.notes.first().title)
        assertTrue(obsRes.notes.first().content.contains("#معرفة"))

        val csvRes = UniversalImporterEngine.importFile("prices.csv", "Item,Cost\nBook,20\nPen,5".toByteArray())
        assertTrue(csvRes.notes.first().content.contains("| Item | Cost |"))

        // ZIP with Zip-Slip entry rejected
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("../../pwn.md"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("safe.md"))
            zos.write("# مرحباً\nنص سليم".toByteArray())
            zos.closeEntry()
        }
        val zipRes = UniversalImporterEngine.importFile("vault.zip", zipOut.toByteArray())
        assertEquals(1, zipRes.notes.size)
        assertTrue(zipRes.warnings.isNotEmpty())

        // Regression test: extensionless SAF MediaStore filename still sniffs ZIP & Keep JSON
        val sniffZipRes = UniversalImporterEngine.importFile("document_10042", zipOut.toByteArray())
        assertEquals(1, sniffZipRes.notes.size)
        val sniffKeepRes = UniversalImporterEngine.importFile("document_10043", keepJson.toByteArray())
        assertEquals(1, sniffKeepRes.notes.size)
        assertEquals("Google Keep JSON", sniffKeepRes.sourceFormat)
    }

    @Test
    fun persistentUndoJournalAndDecoyVaultPolicyWorkCorrectly() {
        val journal = PersistentUndoJournalEngine(maxEntries = 30)
        journal.pushState("v1")
        journal.pushState("v2")
        journal.pushState("v3")
        assertEquals("v2", journal.undo()?.content)
        assertEquals("v3", journal.redo()?.content)
        val json = journal.serialize()
        val restored = PersistentUndoJournalEngine()
        restored.restoreFromJson(json)
        assertEquals(3, restored.snapshotEntries().size)

        assertNotNull(DecoyAndFolderLockPolicy.validateDecoyPinSetup("1234", "1234"))
        assertNull(DecoyAndFolderLockPolicy.validateDecoyPinSetup("1234", "5678"))
        assertEquals(
            DecoyAndFolderLockPolicy.VaultUnlockRoute.DecoyVault,
            DecoyAndFolderLockPolicy.resolveUnlockRoute("5678", primaryPinMatches = false, decoyPinEnabled = true, decoyPinMatches = true),
        )
        val preview = DecoyAndFolderLockPolicy.safeWidgetPreview("سري", "تفاصيل", isVaultLocked = true, isSecretNote = false, isFolderLocked = false)
        assertTrue(preview.first.contains("🔒"))
    }

    // ==================== WAVE W5: POWER SEARCH, OFFLINE QR & TRACKERS ====================

    @Test
    fun powerSearchQrCodecAndTrackersWorkAccurately() {
        val folders = listOf(FolderItem(id = "f1", name = "روايتي"))
        val list = listOf(
            sampleSummary("1", "الفصل الأول", excerpt = "رحلة إلى المريخ", folderId = "f1", pinned = true, fav = true, tags = listOf("خيال"), checklistTotal = 2),
            sampleSummary("2", "قائمة التسوق", excerpt = "خبز وحليب", folderId = null, tags = listOf("منزل")),
        )
        val hits = PowerSearchQueryParser.filterSummaries(list, "tag:#خيال folder:روايتي is:pinned has:checklist -حليب", folders)
        assertEquals(1, hits.size)
        assertEquals("1", hits.first().id)

        val rule = SmartFolderRule(id = "sf1", name = "المثبتة", onlyPinned = true, requiredTag = "خيال")
        assertEquals(1, PowerSearchQueryParser.evaluateSmartFolder(rule, list).size)

        // Offline QR Codec roundtrip & tamper detection
        val encoded = OfflineQrNoteCodec.encode("عنوان", "محتوى عربي مضغوط بدقة عالية 🚀").getOrThrow()
        assertTrue(encoded.startsWith("VQ1:"))
        assertTrue(encoded.length <= OfflineQrNoteCodec.MAX_QR_CHARS)
        val decoded = OfflineQrNoteCodec.decode(encoded).getOrThrow()
        assertEquals("عنوان", decoded.title)
        assertEquals("محتوى عربي مضغوط بدقة عالية 🚀", decoded.content)
        // Tamper checksum -> must fail
        val tampered = "VQ1:00000000:" + encoded.substringAfter(":", "").substringAfter(":")
        assertTrue(OfflineQrNoteCodec.decode(tampered).isFailure)

        // Trackers & Habit Streak
        val stats = TrackersAndSparkEngine.summarizeReading(
            listOf(ReadingBookTrackerItem("b1", "كتاب", totalPages = 100, currentPage = 50, status = "READING")),
        )
        assertEquals(50, stats.averageCompletionPercent)
        val habit = HabitTrackerItem("h1", "كتابة يومية", completedDateKeys = listOf("2026-12-17", "2026-12-18", "2026-12-19"))
        assertEquals(3, TrackersAndSparkEngine.computeHabitStreak(habit, "2026-12-19"))
    }

    // ==================== WAVE W6A–W6B: INK 2.0, PDF STUDY & SMART MATH / LATEX ====================

    @Test
    fun inkStudio2DetectsShapesAndLassoSelectsStrokes() {
        // Straight line
        val linePts = (0..10).map { i -> NormalizedPoint(0.1f + i * 0.07f, 0.2f + i * 0.001f) }
        assertEquals(SnappedShapeKind.LINE, InkStudio2Engine.detectAndSnapShape(linePts).kind)

        // Circle
        val circlePts = (0..36).map { deg ->
            val rad = deg * 10.0 * PI / 180.0
            NormalizedPoint((0.5 + 0.2 * cos(rad)).toFloat(), (0.5 + 0.2 * sin(rad)).toFloat())
        }
        assertEquals(SnappedShapeKind.CIRCLE, InkStudio2Engine.detectAndSnapShape(circlePts).kind)

        // Rectangle
        val rectPts = listOf(
            NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.3f, 0.1f), NormalizedPoint(0.5f, 0.1f),
            NormalizedPoint(0.5f, 0.3f), NormalizedPoint(0.5f, 0.5f),
            NormalizedPoint(0.3f, 0.5f), NormalizedPoint(0.1f, 0.5f),
            NormalizedPoint(0.1f, 0.3f), NormalizedPoint(0.1f, 0.1f),
        )
        assertEquals(SnappedShapeKind.RECTANGLE, InkStudio2Engine.detectAndSnapShape(rectPts).kind)

        // Chaikin smoothing expands point count cleanly
        assertTrue(InkStudio2Engine.smoothStrokeChaikin(rectPts, 1).size > rectPts.size)

        // Lasso selection & translation
        val s1 = PdfInkStroke(id = "s1", pageIndex = 0, points = listOf(NormalizedPoint(0.25f, 0.25f), NormalizedPoint(0.30f, 0.30f)))
        val s2 = PdfInkStroke(id = "s2", pageIndex = 0, points = listOf(NormalizedPoint(0.85f, 0.85f)))
        val lasso = listOf(
            NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.5f, 0.1f),
            NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.1f, 0.5f),
        )
        val selected = InkStudio2Engine.selectStrokesByLasso(listOf(s1, s2), lasso)
        assertEquals(setOf("s1"), selected)
        val moved = InkStudio2Engine.translateStrokes(listOf(s1, s2), selected, dx = 0.1f, dy = 0.05f)
        assertEquals(0.35f, moved.first().points.first().x, 0.001f)
    }

    @Test
    fun pdfStudyAndSmartMathLatexEnginesWorkOffline() {
        val tapes = listOf(StudyMaskingTapeRect("t1", 0, 0.1f, 0.1f, 0.4f, 0.2f, isRevealed = false))
        assertTrue(PdfInkAndStudyEngine.toggleTape(tapes, "t1").first().isRevealed)
        val anchor = PdfInkAndStudyEngine.findNearestAudioAnchor(
            listOf(AudioTimestampAnchor("a1", "n1", "uri", 42_000L, "p1")),
            "p1",
        )
        assertEquals(42_000L, anchor?.positionMs)

        val card = PdfInkAndStudyEngine.reviewOcclusionCard(ImageOcclusionCard("c1", "img", "Anatomy"), quality = 5)
        assertEquals(1, card.repetitions)
        assertEquals(1, card.intervalDays)

        // Smart Math & Table Auto-Sum & Offline LaTeX
        assertEquals(512.0, SmartMathAndLatexEngine.evaluateExpression("(125 * 4) + sqrt(144)").getOrThrow(), 1e-6)
        assertTrue(SmartMathAndLatexEngine.evaluateExpression("10 / 0").isFailure)
        val inlineOut = SmartMathAndLatexEngine.evaluateInlineLines("=20 + 5 * 2")
        assertTrue(inlineOut.contains("=> 30"))

        val sums = SmartMathAndLatexEngine.computeMarkdownTableColumnSums(
            "| Item | Price |\n| --- | --- |\n| Coffee | 15 |\n| Book | 45 |",
        )
        assertNull(sums[0])
        assertEquals(60.0, sums[1]!!, 1e-6)

        val pretty = SmartMathAndLatexEngine.renderOfflineLatex("""\sum_{i=1}^{n} \frac{x_i^2}{\alpha} = \pi""")
        assertTrue(pretty.contains("∑"))
        assertTrue(pretty.contains("α"))
        assertTrue(pretty.contains("π"))
        assertTrue(pretty.contains("²"))

        // Audit regression: unary minus vs power precedence, deep nesting guard, and LaTeX command boundaries
        assertEquals(-4.0, SmartMathAndLatexEngine.evaluateExpression("-2^2").getOrThrow(), 1e-6)
        assertTrue(SmartMathAndLatexEngine.evaluateExpression("(".repeat(200) + "1" + ")".repeat(200)).isFailure)
        val noCorruptInf = SmartMathAndLatexEngine.renderOfflineLatex("""\inf x \in S""")
        assertTrue(noCorruptInf.contains("\\inf"))
        assertTrue(noCorruptInf.contains("∈"))
    }

    @Test
    fun auditRegression_obsidianMultilineTagsAndNestedZipRejected() {
        val md = "---\ntitle: Novel Draft\ntags:\n  - fantasy\n  - chapter1\n---\nHello world"
        val parsed = UniversalImporterEngine.importMarkdownNote("draft.md", md)
        assertEquals(1, parsed.notes.size)
        assertTrue(parsed.notes.first().content.contains("#fantasy"))
        assertTrue(parsed.notes.first().content.contains("#chapter1"))

        // Nested ZIP disguised as .txt inside outer ZIP must be rejected (no recursive Zip-Bomb bypass)
        val innerZip = ByteArrayOutputStream().use { b ->
            ZipOutputStream(b).use { z ->
                z.putNextEntry(ZipEntry("hidden.md"))
                z.write("Should not unpack recursively".toByteArray())
                z.closeEntry()
            }
            b.toByteArray()
        }
        val outerZip = ByteArrayOutputStream().use { b ->
            ZipOutputStream(b).use { z ->
                z.putNextEntry(ZipEntry("disguised.txt"))
                z.write(innerZip)
                z.closeEntry()
            }
            b.toByteArray()
        }
        val res = UniversalImporterEngine.importFile("outer.zip", outerZip)
        assertEquals(0, res.notes.size)
    }

    private fun sampleSummary(
        id: String,
        title: String,
        excerpt: String = "",
        words: Int = 50,
        folderId: String? = null,
        pinned: Boolean = false,
        fav: Boolean = false,
        secret: Boolean = false,
        tags: List<String> = emptyList(),
        checklistTotal: Int = 0,
        created: Long = System.currentTimeMillis(),
    ): NoteSummary = NoteSummary(
        id = id,
        title = title,
        excerpt = excerpt,
        cachedWordCount = words,
        charCount = words * 5,
        folderId = folderId,
        isFavorite = fav,
        isPinned = pinned,
        timeSpentSec = 60L,
        createdAtMs = created,
        updatedAtMs = created,
        isSecretLocked = secret,
        cachedInlineTags = tags,
        cachedChecklistTotal = checklistTotal,
    )
}
