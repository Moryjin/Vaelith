package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class MoriyumiDataUnitTest {

    @Test
    fun stickersPoolHasExactly200UniqueStickersAcrossFiveTiers() {
        assertEquals(200, MORIYUMI_STICKERS_POOL.size)
        assertEquals(200, MORIYUMI_STICKERS_POOL.map { it.id }.toSet().size)
        assertEquals(65, MORIYUMI_STICKERS_POOL.count { it.rarity == StickerRarity.COMMON })
        assertEquals(55, MORIYUMI_STICKERS_POOL.count { it.rarity == StickerRarity.RARE })
        assertEquals(40, MORIYUMI_STICKERS_POOL.count { it.rarity == StickerRarity.EPIC })
        assertEquals(26, MORIYUMI_STICKERS_POOL.count { it.rarity == StickerRarity.LEGENDARY })
        assertEquals(14, MORIYUMI_STICKERS_POOL.count { it.rarity == StickerRarity.MYTHIC })
        // Preserve legacy st_01..st_25 compatibility
        for (i in 1..25) {
            val id = "st_" + i.toString().padStart(2, '0')
            assertTrue("Missing legacy sticker $id", MORIYUMI_STICKERS_POOL.any { it.id == id })
        }
        // Verify massively expanded 57 milestones across all 6 metrics
        assertEquals(57, MoriyumiGamificationEngine.MILESTONES.size)
        assertEquals(57, MoriyumiGamificationEngine.MILESTONES.map { it.id }.toSet().size)
        MilestoneMetric.entries.forEach { metric ->
            assertTrue("Missing metric $metric", MoriyumiGamificationEngine.MILESTONES.any { it.metric == metric })
        }
    }

    @Test
    fun gamificationUsesCalmSpacedMilestonesWithoutPer40WordSpam() {
        val initial = GamificationState(
            totalXp = 50,
            totalWords = 80,
            currentStreak = 3,
            longestStreak = 3,
            lastActiveDate = "2026-12-06",
            unlockedMilestones = listOf("ms_streak_3"),
        )
        // Crossing 100-word milestone unlocks once cleanly
        val (next, sticker) = MoriyumiGamificationEngine.recordWritingSession(
            current = initial,
            addedWords = 25,
            todayKey = "2026-12-07",
            yesterdayKey = "2026-12-06",
            roll = 0.005, // Mythic roll
        )
        assertEquals(4, next.currentStreak)
        assertEquals(4, next.longestStreak)
        assertEquals(105, next.totalWords)
        assertNotNull(sticker)
        assertEquals(StickerRarity.MYTHIC, sticker?.rarity)
        assertEquals(1, next.unseenAchievementsCount)
        assertTrue(next.unlockedStickerIds.contains(sticker?.id))

        // Bonus XP from the Mythic sticker crossed ms_xp_300 (previously skipped permanently!);
        // next write cleanly catches up that single queued milestone, and subsequent burst must NOT spam!
        val (afterCatchup, catchupSticker) = MoriyumiGamificationEngine.recordWritingSession(
            current = next,
            addedWords = 20,
            todayKey = "2026-12-07",
            yesterdayKey = "2026-12-06",
            roll = 0.2,
        )
        assertNotNull(catchupSticker)
        val (afterBurst, burstSticker) = MoriyumiGamificationEngine.recordWritingSession(
            current = afterCatchup,
            addedWords = 30,
            todayKey = "2026-12-07",
            yesterdayKey = "2026-12-06",
            roll = 0.2,
        )
        assertNull(burstSticker)
        assertEquals(afterCatchup.unseenAchievementsCount, afterBurst.unseenAchievementsCount)

        val (afterMilestone, epicSt) = MoriyumiGamificationEngine.unlockMilestoneSticker(afterBurst, StickerRarity.EPIC, roll = 0.3)
        assertNotNull(epicSt)
        assertEquals(StickerRarity.EPIC, epicSt?.rarity)
        assertEquals(afterBurst.unlockedStickerIds.size + 1, afterMilestone.unlockedStickerIds.size)
        assertEquals(afterBurst.unseenAchievementsCount + 1, afterMilestone.unseenAchievementsCount)
    }

    @Test
    fun ideaForestSupportsMultipleIndependentTreesWithCustomVisualStylesPositionsAndImages() {
        val t1Root = NoteItem(
            id = "t1",
            title = "رواية الفجر",
            content = "كلمات كافية للبذرة الأولى",
            treeId = "t1",
            parentNoteId = null,
            treeVisualStyle = com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.PIE_SUNBURST.name,
            treeNodeImageUri = "content://img/root1",
        )
        val t1Branch = NoteItem(
            id = "t1b",
            title = "شخصية رئيسية",
            content = "تفاصيل الشخصية",
            treeId = "t1",
            parentNoteId = "t1",
            treeNodeSlot = 2,
            treeNodePosX = 0.72f,
            treeNodePosY = 0.34f,
            treeNodeImageUri = "content://img/b1",
        )
        val t2Root = NoteItem(
            id = "t2",
            title = "خطة عمل",
            content = "ملخص الخطة",
            treeId = "t2",
            parentNoteId = null,
            treeVisualStyle = com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.INVERTED_PYRAMID.name,
        )
        val allTrees = IdeaTreeGrowthEngine.evaluateAllTrees(listOf(t1Root, t1Branch, t2Root), emptySet())
        assertEquals(2, allTrees.size)
        val first = allTrees.first { it.treeId == "t1" }
        val second = allTrees.first { it.treeId == "t2" }
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.PIE_SUNBURST, first.visualStyle)
        assertEquals("content://img/root1", first.rootImageUri)
        val branch = first.nodes.first { it.noteId == "t1b" }
        assertEquals(2, branch.slotIndex)
        assertEquals(0.72f, branch.posX)
        assertEquals(0.34f, branch.posY)
        assertEquals("content://img/b1", branch.imageUri)
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.INVERTED_PYRAMID, second.visualStyle)
    }

    @Test
    fun docxEngineRoundTripsArabicRtlWithXmlEscapingAndRejectsCorruptFiles() {
        val out = ByteArrayOutputStream()
        val body = """
            ## فصل التجربة الأول
            هذا نص عربي مع رموز خاصة <tag> & "اقتباس" للتأكد من سلامة XML.
            - [ ] مهمة مفتوحة
            - [x] مهمة منجزة
        """.trimIndent()
        MoriyumiDocxEngine.exportDocx("مستند موريومي", body, out)
        val docxBytes = out.toByteArray()
        assertTrue(docxBytes.size > 400)

        // Verify <w:bidi/> & <w:rtl/> exist inside word/document.xml
        var xmlText = ""
        ZipInputStream(ByteArrayInputStream(docxBytes)).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name == "word/document.xml") {
                    xmlText = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                e = zis.nextEntry
            }
        }
        assertTrue(xmlText.contains("<w:bidi/>"))
        assertTrue(xmlText.contains("<w:rtl/>"))
        assertTrue(xmlText.contains("&lt;tag&gt; &amp;"))

        // Round-trip import
        val imported = MoriyumiDocxEngine.importDocx(ByteArrayInputStream(docxBytes), "test.docx").getOrThrow()
        assertEquals("DOCX", imported.sourceFormat)
        assertTrue(imported.content.contains("فصل التجربة الأول"))
        assertTrue(imported.content.contains("<tag> & \"اقتباس\""))

        // Review Focus #1: Corrupt bytes must fail gracefully without crashing
        val bad = MoriyumiDocxEngine.importDocx(ByteArrayInputStream("not a zip".toByteArray()), "corrupt.docx")
        assertTrue(bad.isFailure)
    }

    @Test
    fun markdownYamlImportObsidianZipExportAndMassiveTextSectionSplitWorkCleanly() {
        val rawMd = """
            ---
            title: "خطة كتاب ضخم"
            tags: [رواية, مسودة]
            ---
            فقرة افتتاحية ثرية بالأفكار.
        """.trimIndent()
        val imported = MoriyumiMarkdownVaultEngine.importMarkdown(rawMd, "book.md")
        assertEquals("خطة كتاب ضخم", imported.title)
        assertTrue(imported.content.contains("#رواية"))
        assertTrue(imported.content.contains("#مسودة"))

        // Vault ZIP export
        val zipOut = ByteArrayOutputStream()
        MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(
            notes = listOf(NoteItem(id = "n1", title = "فصل أول", content = "محتوى الفصل", folderId = "f1")),
            folders = listOf(FolderItem(id = "f1", name = "الرواية")),
            output = zipOut,
        )
        val entries = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(zipOut.toByteArray())).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries.add(e.name)
                e = zis.nextEntry
            }
        }
        assertTrue(entries.any { it.endsWith(".md") && it.contains("الرواية/") })

        // Review Focus #2: Massive 120,000-word book word-count & lossless section splitting
        val bigBook = buildString(900_000) {
            repeat(60) { ch ->
                append("## الفصل ${ch + 1}\n")
                repeat(200) { append("كلمة نص عربي طويل لاختبار الأداء العالي في موريومي ") }
                append("\n\n")
            }
        }
        assertTrue(countWords(bigBook) >= 100_000)
        val sections = MoriyumiMarkdownVaultEngine.splitIntoSections(bigBook, maxCharsPerSection = 12_000)
        assertTrue(sections.size > 10)
        assertEquals(bigBook, MoriyumiMarkdownVaultEngine.joinSections(sections))
    }

    @Test
    fun deriveDisplayTitleWorksWithoutInjectingTitleIntoNoteBody() {
        assertEquals("أول فكرة في الصباح", deriveDisplayTitle("", "أول فكرة في الصباح\nتفاصيل لاحقة"))
        assertEquals("عنوان مخصص", deriveDisplayTitle("عنوان مخصص", "نص مختلف"))
        assertEquals("ملاحظة جديدة", deriveDisplayTitle("", "   "))
    }

    @Test
    fun wikiLinksBacklinksUnlinkedMentionsAndGraphPhysicsWorkDeterministically() {
        val text = "راجع [[خطة المشروع]] وكذلك [[أفكار التصميم|واجهة الخزنة]] مع #عقل_ثاني و #تنظيم"
        val links = MoriyumiKnowledgeEngine.extractWikiLinks(text)
        assertEquals(2, links.size)
        assertEquals("واجهة الخزنة", links[1].displayLabel)

        val draft = "أريد ربط هذا بـ [[أفك"
        assertEquals("أفك", MoriyumiKnowledgeEngine.detectActiveWikiQuery(draft, draft.length)?.query)
        assertNull(MoriyumiKnowledgeEngine.detectActiveWikiQuery("[[تم]]", 6))

        val target = NoteItem(id = "n1", title = "نظام العقل الثاني", content = "ملاحظة مرجعية #معرفة")
        val linkedNote = NoteItem(id = "n2", title = "يومية", content = "اليوم طبقت [[نظام العقل الثاني]] بنجاح")
        val unlinkedNote = NoteItem(id = "n3", title = "تأملات", content = "أعجبني نظام العقل الثاني في تنظيم الأفكار")

        val all = listOf(target, linkedNote, unlinkedNote)
        assertEquals(1, MoriyumiKnowledgeEngine.findBacklinks(target, all).size)
        assertEquals(1, MoriyumiKnowledgeEngine.findUnlinkedMentions(target, all).size)
        assertTrue(MoriyumiKnowledgeEngine.linkFirstUnlinkedMention(unlinkedNote.content, target.title).contains("[[نظام العقل الثاني]]"))

        val graph = MoriyumiKnowledgeEngine.buildGraph(all)
        val physicsNodes = GraphPhysicsSolver.createInitialLayout(graph.nodes)
        assertTrue(GraphPhysicsSolver.step(physicsNodes, graph.edges).isFinite())
    }

    @Test
    fun backupEngineRoundTripsAndIgnoresLegacyUnknownFields() {
        val bundle = MoriyumiBackupBundle(
            notes = listOf(NoteItem(id = "n1", title = "ملاحظة اختبار", content = "محتوى كامل")),
            folders = listOf(FolderItem(id = "f1", name = "العمل")),
            gamification = GamificationState(totalXp = 320, currentStreak = 7),
        )
        val restored = MoriyumiBackupEngine.decode(MoriyumiBackupEngine.encode(bundle)).getOrThrow()
        assertEquals(1, restored.notes.size)
        val legacyJson = """{"version":2,"legacyAiFlag":true,"notes":[{"id":"old1","title":"قديمة","content":"نص"}],"folders":[],"tags":[]}"""
        assertEquals("قديمة", MoriyumiBackupEngine.decode(legacyJson).getOrThrow().notes.first().title)
    }

    @Test
    fun ideaTreeGrowthEnforcesSeedSaplingBranchingAnd500To1000WordRewards() {
        fun prose(seed: String, wordCount: Int): String =
            (1..wordCount).joinToString(" ") { idx -> "${seed}فكرة$idx" }

        val treeId = "tree-root-1"
        // 1. Seed with < 120 words stays SEED
        val seedSmall = NoteItem(id = treeId, title = "بذرة المشروع", content = prose("أ", 80), treeId = treeId, parentNoteId = null, treeWordGoal = 500)
        val st1 = IdeaTreeGrowthEngine.evaluateTree(treeId, listOf(seedSmall), emptySet())!!
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeStage.SEED, st1.stage)
        assertEquals(false, st1.canClaimReward)

        // 2. Seed >= 120 words stalls at SAPLING_NEEDS_BRANCHES until >=2 branches exist
        val seedReady = seedSmall.copy(content = prose("جذر", 160))
        val st2 = IdeaTreeGrowthEngine.evaluateTree(treeId, listOf(seedReady), emptySet())!!
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeStage.SAPLING_NEEDS_BRANCHES, st2.stage)
        assertEquals(false, st2.canClaimReward)

        // 3. Adding 2 qualified branches moves to YOUNG_TREE (needs 500 words + sub-branch/3rd branch)
        val b1 = NoteItem(id = "b1", title = "فرع أول", content = prose("فرع1", 120), treeId = treeId, parentNoteId = treeId)
        val b2 = NoteItem(id = "b2", title = "فرع ثاني", content = prose("فرع2", 120), treeId = treeId, parentNoteId = treeId)
        val st3 = IdeaTreeGrowthEngine.evaluateTree(treeId, listOf(seedReady, b1, b2), emptySet())!!
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeStage.YOUNG_TREE, st3.stage)
        assertEquals(false, st3.canClaimReward)

        // 4. Adding a sub-branch reaching >= 500 substantive words unlocks BLOOMING_SILVER reward!
        val sub1 = NoteItem(id = "s1", title = "غصن ثانوي", content = prose("ثانوي", 140), treeId = treeId, parentNoteId = "b1")
        val st4 = IdeaTreeGrowthEngine.evaluateTree(treeId, listOf(seedReady, b1, b2, sub1), emptySet())!!
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeStage.BLOOMING_SILVER, st4.stage)
        assertTrue(st4.canClaimReward)
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeRewardTier.SILVER_500, st4.rewardTier)

        // 5. Reaching >= 1,000 substantive words unlocks BLOOMING_GOLD reward!
        val sub2 = NoteItem(id = "s2", title = "توسع ذهبي", content = prose("ذهبي", 500), treeId = treeId, parentNoteId = "b2")
        val st5 = IdeaTreeGrowthEngine.evaluateTree(treeId, listOf(seedReady, b1, b2, sub1, sub2), emptySet())!!
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeStage.BLOOMING_GOLD, st5.stage)
        assertEquals(com.moryjin.moriyumi.core.model.IdeaTreeRewardTier.GOLD_1000, st5.rewardTier)

        // 6. Spam repetition dampening prevents gaming word counts with copy-pasted words
        val spamText = List(600) { "كلمة" }.joinToString(" ")
        assertTrue(IdeaTreeGrowthEngine.countSubstantiveWords(spamText) < 20)
    }

    @Test
    fun diagramEngineHandlesNodesEdgesCascadeDeleteAndJson() {
        var doc = MoriyumiDiagramEngine.createStarterDiagram("خطة التطبيق")
        assertEquals(4, doc.nodes.size)
        assertEquals(4, doc.edges.size)

        doc = MoriyumiDiagramEngine.addNode(doc, "خطوة إضافية", com.moryjin.moriyumi.core.model.DiagramNodeShape.NOTE_CARD, 45f, 95f, "#F2B84B")
        val newNode = doc.nodes.last()
        doc = MoriyumiDiagramEngine.connectNodes(doc, "n1", newNode.id, "تفريع")
        assertEquals(5, doc.edges.size)

        // Self-loop ignored
        doc = MoriyumiDiagramEngine.connectNodes(doc, newNode.id, newNode.id)
        assertEquals(5, doc.edges.size)

        // Deleting node cascades edge deletion
        doc = MoriyumiDiagramEngine.deleteNode(doc, newNode.id)
        assertEquals(4, doc.nodes.size)
        assertEquals(4, doc.edges.size)

        val roundTripNodes = MoriyumiDiagramEngine.parseNodes(MoriyumiDiagramEngine.serializeNodes(doc.nodes))
        assertEquals(doc.nodes.size, roundTripNodes.size)
    }

    @Test
    fun dailyWordGoalStreakBonusAndAdaptiveEscalationWorkCorrectly() {
        var state = MoriyumiGamificationEngine.updateDailyGoalConfig(
            current = GamificationState(),
            dailyWordGoal = 500,
            autoIncreaseEnabled = true,
            increaseStep = 100,
            increaseEveryDays = 2,
        )
        assertEquals(500, state.dailyWordGoal)
        assertTrue(state.autoIncreaseGoalEnabled)

        // Day 1 partial write (300 words): goal not met yet
        state = MoriyumiGamificationEngine.recordWritingSession(state, 300, "2026-12-08", "2026-12-07", roll = 0.99).first
        assertEquals(300, state.wordsWrittenOn("2026-12-08"))
        assertEquals(0, state.dailyGoalStreak)
        assertEquals(500, state.dailyWordGoal)

        // Day 1 completion (+220 words -> 520 total): streak = 1, +120 XP bonus awarded once, no escalation yet (day 1 of 2)
        val xpBeforeGoal = state.totalXp
        state = MoriyumiGamificationEngine.recordWritingSession(state, 220, "2026-12-08", "2026-12-07", roll = 0.99).first
        assertTrue(state.isDailyGoalMet("2026-12-08"))
        assertEquals(1, state.dailyGoalStreak)
        assertEquals(1, state.totalGoalDaysCompleted)
        assertEquals(500, state.dailyWordGoal)
        assertTrue(state.totalXp >= xpBeforeGoal + MoriyumiGamificationEngine.DAILY_GOAL_COMPLETION_XP)

        // Additional words on same day must NOT double-increment streak or re-award completion bonus
        val streakAfterFirstHit = state.dailyGoalStreak
        val goalDaysAfterFirstHit = state.totalGoalDaysCompleted
        state = MoriyumiGamificationEngine.recordWritingSession(state, 100, "2026-12-08", "2026-12-07", roll = 0.99).first
        assertEquals(streakAfterFirstHit, state.dailyGoalStreak)
        assertEquals(goalDaysAfterFirstHit, state.totalGoalDaysCompleted)

        // Day 2 consecutive completion (500 words): streak = 2, totalGoalDaysCompleted = 2 -> auto-escalates 500 -> 600!
        state = MoriyumiGamificationEngine.recordWritingSession(state, 500, "2026-12-09", "2026-12-08", roll = 0.99).first
        assertEquals(2, state.dailyGoalStreak)
        assertEquals(2, state.longestDailyGoalStreak)
        assertEquals(2, state.totalGoalDaysCompleted)
        assertEquals(600, state.dailyWordGoal)

        // Disabling auto-escalation locks goal at user's chosen value
        state = MoriyumiGamificationEngine.updateDailyGoalConfig(state, 750, autoIncreaseEnabled = false, increaseStep = 100, increaseEveryDays = 1)
        state = MoriyumiGamificationEngine.recordWritingSession(state, 750, "2026-12-10", "2026-12-09", roll = 0.99).first
        assertEquals(3, state.dailyGoalStreak)
        assertEquals(750, state.dailyWordGoal)
    }

    @Test
    fun checklistEngineSortsDoneToBottomAndHandlesCorruptJson() {
        var items = ChecklistEngine.addItem(emptyList(), "شراء دفتر")
        items = ChecklistEngine.addItem(items, "مراجعة الفيزياء")
        assertEquals(2, items.size)
        assertEquals(false, ChecklistEngine.isFullyCompleted(items))

        items = ChecklistEngine.toggleItem(items, items.first().id)
        assertEquals("مراجعة الفيزياء", items.first().text)
        assertEquals(true, items.last().isDone)
        assertEquals(1 to 2, ChecklistEngine.progress(items))

        items = ChecklistEngine.toggleItem(items, items.first().id)
        assertTrue(ChecklistEngine.isFullyCompleted(items))
        assertTrue(ChecklistEngine.clearCompleted(items).isEmpty())

        // Corrupt JSON safety
        assertTrue(ChecklistEngine.decodeSafe("{not-valid-json").isEmpty())
    }

    @Test
    fun inkNotebookEngineClampsCoordinatesAndTogglesStudyTapeAndBookmarks() {
        var nb = com.moryjin.moriyumi.core.model.InkNotebook(id = "nb1", title = "دفتر محاضرات")
        nb = InkNotebookEngine.appendStroke(
            nb,
            0,
            com.moryjin.moriyumi.core.model.InkStroke(
                id = "s1",
                points = listOf(
                    com.moryjin.moriyumi.core.model.InkPoint(-0.2f, 1.5f, 1.0f),
                    com.moryjin.moriyumi.core.model.InkPoint(0.5f, 0.5f, 1.2f),
                ),
            ),
        )
        val pts = nb.pages.first().strokes.first().points
        assertEquals(0f, pts.first().x)
        assertEquals(1f, pts.first().y)

        nb = InkNotebookEngine.addStudyTape(
            nb,
            0,
            com.moryjin.moriyumi.core.model.StudyTapeStrip("t1", 0.2f, 0.3f, 0.4f, 0.1f),
        )
        assertEquals(false, nb.pages.first().studyTapes.first().isRevealed)
        nb = InkNotebookEngine.toggleStudyTapeAt(nb, 0, 0.35f, 0.35f)
        assertEquals(true, nb.pages.first().studyTapes.first().isRevealed)

        nb = InkNotebookEngine.toggleBookmark(nb, 0)
        assertEquals(listOf(0), nb.bookmarkedPages)
        nb = InkNotebookEngine.undoLastStroke(nb, 0)
        assertTrue(nb.pages.first().strokes.isEmpty())
    }

    @Test
    fun flashcardSm2ExtractsDoubleColonLinesAndSchedulesReviews() {
        val text = "عاصمة فلسطين :: القدس\n- رمز الكربون :: C\n```kotlin\nval ref = Foo::bar\n```\nCSS ::before و IPv6 2001:db8::1\nسطر عادي بلا بطاقة"
        val cards = FlashcardSm2Engine.extractFromNote("n1", text, emptyList(), nowMs = 1_000_000L)
        assertEquals(2, cards.size)
        assertEquals("عاصمة فلسطين", cards[0].front)
        assertEquals("القدس", cards[0].back)

        val again = FlashcardSm2Engine.review(cards[0], com.moryjin.moriyumi.core.model.FlashcardGrade.AGAIN, nowMs = 1_000_000L)
        assertEquals(0, again.repetitions)
        assertEquals(0, again.intervalDays)
        assertEquals(1_060_000L, again.nextReviewAtMs)

        val hard1 = FlashcardSm2Engine.review(cards[0], com.moryjin.moriyumi.core.model.FlashcardGrade.HARD, nowMs = 1_000_000L)
        val good1 = FlashcardSm2Engine.review(cards[0], com.moryjin.moriyumi.core.model.FlashcardGrade.GOOD, nowMs = 1_000_000L)
        val easy1 = FlashcardSm2Engine.review(cards[0], com.moryjin.moriyumi.core.model.FlashcardGrade.EASY, nowMs = 1_000_000L)
        assertTrue(hard1.intervalDays < good1.intervalDays && good1.intervalDays < easy1.intervalDays)

        val reviewed2 = FlashcardSm2Engine.review(good1, com.moryjin.moriyumi.core.model.FlashcardGrade.EASY, nowMs = 2_000_000L)
        assertEquals(2, reviewed2.repetitions)
        assertEquals(9, reviewed2.intervalDays)
        assertTrue(reviewed2.easeFactor > good1.easeFactor)
    }

    @Test
    fun textPowerAudioMarkersAndBookCompilerWorkAccurately() {
        val tagged = AudioMarkerParser.appendMarker("ملاحظة المحاضرة", 134)
        assertTrue(tagged.contains("[⏱ 02:14]"))
        val markers = AudioMarkerParser.extractMarkers(tagged)
        assertEquals(1, markers.size)
        assertEquals(134, markers.first().seconds)

        val md = "# الفصل الأول\nنص #جامعة/فيزياء/ميكانيكا\n## القوانين\nتفاصيل"
        assertEquals(2, NoteTextPowerEngine.extractTocHeadings(md).size)
        assertEquals(listOf("جامعة/فيزياء/ميكانيكا"), NoteTextPowerEngine.extractNestedTags(md))
        assertEquals(2, NoteTextPowerEngine.splitCollapsibleSections(md).size)
        val table = NoteTextPowerEngine.buildMarkdownTable(listOf("المصطلح", "المعنى"), listOf(listOf("كبلر", "قانون المدارات")))
        assertTrue(table.contains("| المصطلح | المعنى |"))
        // Arabic cursive scripts must NOT be split mid-word; Latin words split cleanly without bisecting emojis
        assertTrue(NoteTextPowerEngine.isCursiveScript("موريومي"))
        assertNull(NoteTextPowerEngine.bionicSplitRange("موريومي"))
        assertNull(NoteTextPowerEngine.bionicSplitRange("📝"))
        assertTrue(NoteTextPowerEngine.bionicAnchorLength("Vaelith") in 2..4)

        val compiled = BookCompilerEngine.compileToMarkdown(
            "رواية النور",
            "عبدالعظيم الشريقي / موري",
            listOf(NoteItem(id = "c1", title = "البداية", content = "كان يا ما كان")),
        )
        assertTrue(compiled.contains("# رواية النور"))
        assertTrue(compiled.contains("## فهرس الفصول"))
        assertTrue(compiled.contains("## الفصل 1: البداية"))
    }

    @Test
    fun solarSystemKeplerOrbitsMoonsWorldMapAndFlightMathWorkDeterministically() {
        val planets = com.moryjin.moriyumi.core.model.DefaultSolarSystem.PLANETS
        val mercury = planets.first { it.id == "mercury" }
        val neptune = planets.first { it.id == "neptune" }
        // Kepler's 3rd Law: inner planet orbits much faster than outer planet
        assertTrue(mercury.keplerAngularSpeed > neptune.keplerAngularSpeed * 4f)

        val earth = planets.first { it.id == "earth" }
        assertTrue(earth.moons.any { it.id == "moon" })
        val moonPos = SolarWorldKeplerEngine.moonPosition3D(earth.moons.first(), 1.2f, 80f)
        assertTrue(moonPos.dx.isFinite() && moonPos.dz.isFinite())

        // World country directory includes Palestine (PS) & accurate coordinates
        val palestine = com.moryjin.moriyumi.core.model.WorldCountryDirectory.byCode("PS")
        assertTrue(palestine != null && palestine.nameAr == "فلسطين")
        assertTrue(SolarWorldKeplerEngine.searchCountries("فلسطين").any { it.code == "PS" })
        assertTrue(com.moryjin.moriyumi.core.model.WorldCountryDirectory.COUNTRIES.size >= 80)

        // Cross-country WikiLink arcs
        val nPs = NoteItem(id = "nPs", title = "القدس", content = "ربط مع [[تونس الخضراء]]", countryCode = "PS")
        val nTn = NoteItem(id = "nTn", title = "تونس الخضراء", content = "ملاحظة تاريخية", countryCode = "TN")
        val arcs = SolarWorldKeplerEngine.computeCrossCountryArcs(listOf(nPs, nTn))
        assertEquals(1, arcs.size)

        // Great-Circle SLERP + Van Wijk zoom curve
        val mid = SolarWorldKeplerEngine.greatCircleInterpolate(31.95f, 35.23f, 36.20f, 138.25f, 0.5f)
        assertTrue(mid.latDeg.isFinite() && mid.lonDeg.isFinite())
        val dist = SolarWorldKeplerEngine.angularDistanceRad(31.95f, 35.23f, 36.20f, 138.25f)
        val zoomAtMid = SolarWorldKeplerEngine.vanWijkAltitudeZoomFactor(dist, 0.5f, 1.08f)
        assertTrue(zoomAtMid < 1.08f)

        // Heatmap builds exact 84 cells
        val heat = JournalAnalyticsEngine.buildHeatmapCells(mapOf("2026-12-08" to 600), 500)
        assertEquals(84, heat.size)
    }

    @Test
    fun ambientSynthesizerGeneratesSmoothStaticFreeStereoForAllNineSoundscapes() {
        val synth = VaelithAmbientSynthesizer(sampleRate = 44_100, seed = 12345L)
        val offBuf = ShortArray(4096)
        synth.fillStereoPcm16(AmbientSoundKind.OFF, offBuf, frameCount = 2048, volume = 0.9f)
        assertTrue("OFF must be silent", offBuf.all { it == 0.toShort() })

        val activeKinds = AmbientSoundKind.entries.filter { it != AmbientSoundKind.OFF }
        assertEquals(13, activeKinds.size)
        for (kind in activeKinds) {
            synth.reset(kind, seed = 99L)
            // Warm up past 220ms fade-in
            val warmup = ShortArray(12_000 * 2)
            synth.fillStereoPcm16(kind, warmup, frameCount = 12_000, volume = 0.85f)

            val stereo = ShortArray(4096 * 2)
            synth.fillStereoPcm16(kind, stereo, frameCount = 4096, volume = 0.85f)

            var peak = 0
            var maxStep = 0
            var prevL = stereo[0].toInt()
            for (i in 0 until 4096) {
                val l = stereo[i * 2].toInt()
                val r = stereo[i * 2 + 1].toInt()
                val absL = kotlin.math.abs(l)
                val absR = kotlin.math.abs(r)
                if (absL > peak) peak = absL
                if (absR > peak) peak = absR
                val step = kotlin.math.abs(l - prevL)
                if (step > maxStep) maxStep = step
                prevL = l
            }
            assertTrue("$kind must produce audible output (peak=$peak)", peak > 400)
            assertTrue("$kind must stay cleanly unclipped (peak=$peak)", peak < 31_500)
            assertTrue("$kind must not emit harsh full-scale static clicks (maxStep=$maxStep)", maxStep < 14_000)
        }
    }

    @Test
    fun ideaTreeCountsActualCharactersShortWordsChecklistsAndCjkAccurately() {
        val arabicContent = "أكتب و أفكر في فكرة جديدة"
        assertEquals(6, IdeaTreeGrowthEngine.countSubstantiveWords(arabicContent))
        assertEquals(arabicContent.length, IdeaTreeGrowthEngine.countActualCharacters(arabicContent))

        val root = NoteItem(
            id = "tree-exact",
            title = "جذر",
            content = arabicContent,
            checklistItems = listOf(
                com.moryjin.moriyumi.core.model.ChecklistItem(id = "c1", text = "مهمة أولى"),
            ),
            treeId = "tree-exact",
            parentNoteId = null,
        )
        val status = IdeaTreeGrowthEngine.evaluateTree("tree-exact", listOf(root), emptySet())!!
        // 6 content words + 2 checklist words = 8 exact words
        assertEquals(8, status.totalSubstantiveWords)
        assertEquals((arabicContent + "\n" + "مهمة أولى").length, status.totalCharacters)
        assertEquals(status.totalCharacters, status.nodes.first().charCount)

        // Title-only note (empty content) still counts its title accurately instead of showing 0
        val titleOnly = NoteItem(id = "tree-title", title = "فكرة سريعة", content = "", treeId = "tree-title", parentNoteId = null)
        val titleStatus = IdeaTreeGrowthEngine.evaluateTree("tree-title", listOf(titleOnly), emptySet())!!
        assertEquals(2, titleStatus.totalSubstantiveWords)
        assertEquals("فكرة سريعة".length, titleStatus.totalCharacters)

        // CJK characters count cleanly without spaces
        assertEquals(6, IdeaTreeGrowthEngine.countSubstantiveWords("静かな夜の森"))
    }

    @Test
    fun proofreadingEngineFixesArabicEnglishDuplicatesPunctuationAndSkipsCode() {
        val sample = "انشاء الله هاذا نص  رائع في في المدرسه . Also teh recieve dont work and `teh recieve` stays untouched [[رابط"
        val issues = VaelithProofreadingEngine.analyze(sample)
        assertTrue("Expected multiple issues, got ${issues.size}", issues.size >= 8)
        // Must detect unclosed [[WikiLink]]
        assertTrue(issues.any { it.category == ProofreadCategory.BRACKETS && !it.canAutoFix })
        // Must NOT touch inline code block `teh recieve`
        val fixed = VaelithProofreadingEngine.applyAllFixes(sample, issues)
        assertTrue("Should fix انشاء الله -> إن شاء الله: $fixed", fixed.contains("إن شاء الله"))
        assertTrue("Should fix هاذا -> هذا: $fixed", fixed.contains("هذا"))
        assertTrue("Should collapse duplicate word 'في في' -> 'في': $fixed", !fixed.contains("في في"))
        assertTrue("Should fix English teh/recieve/dont: $fixed", fixed.contains("Also the receive don't work"))
        assertTrue("Inline code span must remain intact: $fixed", fixed.contains("`teh recieve`"))
        assertTrue("Extra space before period removed: $fixed", !fixed.contains(" ."))
    }

    @Test
    fun writersAtelierNovelTemplatesOfficeWordAndSettingsResolversWorkCleanly() {
        val templates = MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES
        assertTrue("Expected at least 52 built-in templates across 5 domains, got ${templates.size}", templates.size >= 52)
        assertEquals("Template IDs must all be unique", templates.size, templates.map { it.id }.toSet().size)

        // Every domain category must have at least 10 rich, non-trivial templates
        TemplateCategory.entries.forEach { cat ->
            val inCat = templates.filter { it.category == cat }
            assertTrue("Category $cat must have >= 10 templates, got ${inCat.size}", inCat.size >= 10)
            inCat.forEach { tpl ->
                assertTrue("Template ${tpl.id} must have substantial structured content", tpl.bodyTemplate.length >= 200 && tpl.bodyTemplate.contains("## "))
                val expanded = MoriyumiKnowledgeEngine.expandTemplate(tpl.bodyTemplate, "اختبار", "2026-12-15", "22:00", "الثلاثاء")
                assertTrue("Template ${tpl.id} must expand cleanly", expanded.isNotBlank() && !expanded.contains("{{date}}"))
            }
        }

        val requiredNovelIds = listOf(
            "tpl_novel_chapter",
            "tpl_character_sheet",
            "tpl_worldbuilding",
            "tpl_three_act_plot",
            "tpl_heros_journey",
            "tpl_snowflake_novel",
            "tpl_dialogue_scene",
            "tpl_mystery_clues",
            "tpl_location_dossier",
            "tpl_series_bible",
            "tpl_factions_politics",
            "tpl_draft_revision_audit",
        )
        requiredNovelIds.forEach { id ->
            assertTrue("Missing novel template: $id", templates.any { it.id == id })
        }

        // Verify Office Word theme and eye-comfort paper tint enums
        assertTrue(com.moryjin.moriyumi.core.model.MoriyumiThemeMode.entries.contains(com.moryjin.moriyumi.core.model.MoriyumiThemeMode.OFFICE_WORD))
        assertEquals(7, com.moryjin.moriyumi.core.model.WritingPaperTint.entries.size)
        assertEquals(3, com.moryjin.moriyumi.core.model.CounterUnitMode.entries.size)
        assertEquals(3, com.moryjin.moriyumi.core.model.WritingLineSpacing.entries.size)
        assertEquals(5, com.moryjin.moriyumi.core.model.WritingTextAlign.entries.size)

        // Safe fallback on unknown persisted enum strings
        val corrupted = com.moryjin.moriyumi.core.model.MoriyumiSettings(
            counterUnitMode = "UNKNOWN_UNIT",
            writingPaperTint = "UNKNOWN_TINT",
            writingLineSpacing = "UNKNOWN_SPACING",
            writingTextAlign = "UNKNOWN_ALIGN",
        )
        assertEquals(com.moryjin.moriyumi.core.model.CounterUnitMode.BOTH, corrupted.resolvedCounterUnitMode)
        assertEquals(com.moryjin.moriyumi.core.model.WritingPaperTint.THEME_DEFAULT, corrupted.resolvedWritingPaperTint)
        assertEquals(com.moryjin.moriyumi.core.model.WritingLineSpacing.COMFORTABLE, corrupted.resolvedWritingLineSpacing)
        assertEquals(com.moryjin.moriyumi.core.model.WritingTextAlign.START, corrupted.resolvedWritingTextAlign)
        assertEquals(com.moryjin.moriyumi.core.model.WritingFontFamily.SANS, corrupted.resolvedWritingFontFamily)
    }

    @Test
    fun visualDiffAndBookCompilerWorkDeterministically() {
        val report = VaelithDiffEngine.diffWords(
            oldText = "كان البطل يسير وحيداً في الغابة المظلمة",
            newText = "كان البطل يسير مسرعاً في الغابة المضيئة ليلاً",
        )
        assertTrue("Expected added words >= 2, got ${report.addedWords}", report.addedWords >= 2)
        assertTrue("Expected removed words >= 2, got ${report.removedWords}", report.removedWords >= 2)
        assertTrue(report.segments.any { it.kind == DiffKind.ADDED && it.text.contains("مسرعاً") })
        assertTrue(report.segments.any { it.kind == DiffKind.REMOVED && it.text.contains("وحيداً") })

        val identical = VaelithDiffEngine.diffWords("نفس النص", "نفس النص")
        assertEquals(0, identical.addedWords)
        assertEquals(0, identical.removedWords)

        val compiled = VaelithDiffEngine.compileBookManuscript(
            bookTitle = "حكاية النور",
            authorName = "موري",
            chapters = listOf(
                NoteItem(id = "ch1", title = "البداية", content = "في ليلة هادئة بدأت الرحلة"),
                NoteItem(id = "ch2", title = "الذروة", content = "واكتشف البطل سر القلعة"),
            ),
        )
        assertTrue(compiled.contains("# حكاية النور"))
        assertTrue(compiled.contains("موري"))
        assertTrue(compiled.contains("البداية"))
        assertTrue(compiled.contains("الذروة"))
    }

    @Test
    fun featureAuditRegressionsStayFixed() {
        // 1. Eraser hits mid-segment of snapped 2-point line (not vertex-only)
        val lineStroke = com.moryjin.moriyumi.core.model.InkStroke(
            id = "s1",
            points = listOf(
                com.moryjin.moriyumi.core.model.InkPoint(0.1f, 0.5f),
                com.moryjin.moriyumi.core.model.InkPoint(0.9f, 0.5f),
            ),
        )
        val nb = com.moryjin.moriyumi.core.model.InkNotebook(
            id = "nb1",
            title = "Ink",
            pages = listOf(com.moryjin.moriyumi.core.model.InkPage(0, strokes = listOf(lineStroke))),
        )
        val erased = InkNotebookEngine.eraseStrokesNear(nb, 0, 0.5f, 0.5f, radius = 0.03f)
        assertTrue("Mid-segment erase must remove snapped line", erased.pages.first().strokes.isEmpty())

        // 2. Transclusion seeds rootTitle, normalizes aliases/spaces, and caps expansion bomb
        val selfRes = TransclusionResolver.resolve(
            sourceContent = "Hi ![[Alpha|Alias]]",
            lookupByTitle = { "Loop body" },
            rootTitle = "alpha",
        )
        assertEquals("Hi [↻ Alpha]", selfRes)
        val bomb = TransclusionResolver.resolve(
            sourceContent = "![[B]] ".repeat(40),
            lookupByTitle = { "X".repeat(5_000) },
            maxExpansions = 10,
            maxOutputChars = 20_000,
        )
        assertTrue(bomb.length <= 22_000)

        // 3. Backup decoder rejects arbitrary `{}` JSON
        assertTrue(MoriyumiBackupEngine.decode("{}").isFailure)
        assertTrue(MoriyumiBackupEngine.decode("""{"title":"keep"}""").isFailure)

        // 4. Universal Importer rejects binary NUL & decodes HTML entities cleanly (&amp; last)
        val binRes = UniversalImporterEngine.importFile("pic.png", byteArrayOf(0x89.toByte(), 0x50, 0x00, 0x47))
        assertTrue(binRes.notes.isEmpty())
        val htmlRes = UniversalImporterEngine.importHtmlNote("a.html", "<title>Tom &amp; Jerry</title><p>&amp;lt;tag&amp;gt; &#39;ok&#39;</p>")
        assertEquals("Tom & Jerry", htmlRes.notes.first().title)
        assertEquals("&lt;tag&gt; 'ok'", htmlRes.notes.first().content)

        // 5. Markdown horizontal rule `---` is not mistaken for YAML frontmatter
        val mdDoc = MoriyumiMarkdownVaultEngine.importMarkdown("---\nفقرة أولى مهمة\n---\nفقرة ثانية", "story.md")
        assertTrue(mdDoc.content.contains("فقرة أولى مهمة"))

        // 6. Deadline Pacer with 0 writing days remaining marks BEHIND, and deathYear works without birthYear
        val today = VaelithAuthorSuiteEngine.parseIsoDateToEpochDay("2026-12-25")!!
        val allRest = listOf(1, 2, 3, 4, 5, 6, 7)
        val pace = VaelithAuthorSuiteEngine.computeDeadlinePace(10_000, 1_000, today + 5, allRest, today)
        assertEquals(0, pace.writingDaysRemaining)
        assertEquals(VaelithAuthorSuiteEngine.DeadlinePaceStatus.BEHIND, pace.status)

        val charNoBirth = com.moryjin.moriyumi.core.model.StoryBibleEntity(
            id = "e1", bookId = "b1", name = "طارق", birthYear = null, deathYear = 1990,
        )
        val ageAfterDeath = VaelithAuthorSuiteEngine.computeCharacterAgeAtYear(charNoBirth, 2005)
        assertEquals(VaelithAuthorSuiteEngine.CharacterAgeStatus.DECEASED, ageAfterDeath.status)
    }
}
