package com.moryjin.vaelith.desktop.storage

import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultPenCase
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramEdge
import com.moryjin.moriyumi.core.model.DiagramNode
import com.moryjin.moriyumi.core.model.DiagramNodeShape
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlin.system.measureNanoTime

class VaelithDesktopDatabaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun randomDbKeyHex(): String =
        MoriyumiSecurityEngine.generateRandomKeyBytes(32).toHex()

    private fun randomSecretKey(): ByteArray =
        MoriyumiSecurityEngine.generateRandomKeyBytes(32)

    private fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return true
        }
        return false
    }

    @Test
    fun databaseFileOnDiskIsCiphertextAndDoesNotContainPlaintextNoteText() = runTest {
        val vaultDir = tempFolder.newFolder("encrypted-disk-check").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        val arabicTitle = "مخطوطة فاليث السرية 2026"
        val englishCanary = "VAELITH_PLAINTEXT_CANARY_88421"
        val body = "هذه ملاحظة عربية مشفرة بالكامل على القرص — $englishCanary — لا يجب أن تظهر كنص صريح."

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                repo.upsertNote(
                    NoteItem(
                        id = "note-cipher-check",
                        title = arabicTitle,
                        content = body,
                        createdAtMs = 1_700_000_000_000L,
                        updatedAtMs = 1_700_000_001_000L,
                    ),
                )
            }
        }

        assertTrue("vaelith.db must exist on disk", Files.exists(dbPath))
        val rawDbBytes = Files.readAllBytes(dbPath)
        assertTrue("vaelith.db must be non-empty", rawDbBytes.size >= 4096)

        val sqliteHeader = "SQLite format 3".toByteArray(Charsets.US_ASCII)
        assertFalse(
            "SQLite plaintext header MUST NOT appear in encrypted vaelith.db",
            containsBytes(rawDbBytes, sqliteHeader),
        )
        assertFalse(
            "Arabic title MUST NOT appear in plaintext in vaelith.db",
            containsBytes(rawDbBytes, arabicTitle.toByteArray(Charsets.UTF_8)),
        )
        assertFalse(
            "English body canary MUST NOT appear in plaintext in vaelith.db",
            containsBytes(rawDbBytes, englishCanary.toByteArray(Charsets.UTF_8)),
        )

        // Also check any sibling WAL/journal files if still present
        listOf("vaelith.db-wal", "vaelith.db-journal").forEach { siblingName ->
            val sibling = vaultDir.resolve(siblingName)
            if (Files.exists(sibling)) {
                val siblingBytes = Files.readAllBytes(sibling)
                assertFalse(
                    "Plaintext canary MUST NOT appear in $siblingName",
                    containsBytes(siblingBytes, englishCanary.toByteArray(Charsets.UTF_8)),
                )
                assertFalse(
                    "Arabic title MUST NOT appear in $siblingName",
                    containsBytes(siblingBytes, arabicTitle.toByteArray(Charsets.UTF_8)),
                )
            }
        }

        // Reopen with same key and verify lossless read
        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                val loaded = repo.getNoteById("note-cipher-check")
                assertNotNull(loaded)
                assertEquals(arabicTitle, loaded!!.title)
                assertEquals(body, loaded.content)
            }
        }
    }

    @Test
    fun wrongCipherKeyCannotOpenDatabase() = runTest {
        val vaultDir = tempFolder.newFolder("wrong-cipher-key").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val correctKeyHex = randomDbKeyHex()
        val wrongKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        VaelithDesktopDatabase(dbPath, correctKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                repo.upsertNote(
                    NoteItem(
                        id = "note-protected",
                        title = "Protected Note",
                        content = "Only readable with correct SQLCipher DEK",
                    ),
                )
            }
        }

        try {
            VaelithDesktopDatabase(dbPath, wrongKeyHex).use {
                fail("Opening encrypted vaelith.db with wrong SQLCipher key must throw an exception")
            }
        } catch (expected: Exception) {
            // Expected failure
            assertNotNull(expected.message)
        }

        // Verify original DB remained intact and readable with the correct key
        VaelithDesktopDatabase(dbPath, correctKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                val loaded = repo.getNoteById("note-protected")
                assertNotNull(loaded)
                assertEquals("Protected Note", loaded!!.title)
            }
        }
    }

    @Test
    fun allEightV7TablesRoundTripLosslessly() = runTest {
        val vaultDir = tempFolder.newFolder("v7-roundtrip").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        val folder = FolderItem(
            id = "folder-1",
            name = "مشاريع رين",
            colorHex = "#7BE3FF",
            createdAtMs = 1_700_000_010_000L,
        )
        val tag = TagItem(
            id = "tag-1",
            name = "أولوية",
            colorHex = "#F5C469",
        )
        val attachment = NoteAttachment(
            id = "att-1",
            type = AttachmentType.PDF,
            name = "spec.pdf",
            uri = "file:///C:/vault/attachments/spec.pdf",
            sizeBytes = 12_345L,
            durationSec = 0,
            createdAtMs = 1_700_000_020_000L,
        )
        val checklist = listOf(
            ChecklistItem("chk-1", "تشفير القاعدة", isDone = true, sortOrder = 0),
            ChecklistItem("chk-2", "اختبار الفهارس", isDone = false, sortOrder = 1),
        )
        val richNote = NoteItem(
            id = "note-full-v7",
            title = "ملاحظة كاملة v7",
            content = "نص تجريبي مع رابط [[ملاحظة ثانية]] ورابط [[فكرة ثالثة]] ووسوم #فاليث #تطوير_سطح_المكتب",
            folderId = folder.id,
            tagIds = listOf(tag.id),
            isFavorite = true,
            isPinned = true,
            isTrashed = false,
            trashedAtMs = null,
            timeSpentSec = 420L,
            attachments = listOf(attachment),
            createdAtMs = 1_700_000_030_000L,
            updatedAtMs = 1_700_000_040_000L,
            treeId = "tree-alpha",
            parentNoteId = "note-root",
            treeWordGoal = 1200,
            treeVisualStyle = IdeaTreeVisualStyle.ORGANIC_TREE.name,
            treeNodeSlot = 3,
            treeNodePosX = 142.5f,
            treeNodePosY = -88.25f,
            treeNodeImageUri = "file:///C:/vault/tree_node.png",
            colorHex = "#38BDF8",
            noteKind = NoteKind.CHECKLIST,
            checklistItems = checklist,
            moodEmoji = "🎯",
            kanbanStatus = KanbanStatus.IN_PROGRESS,
            reminderAtMs = 1_700_090_000_000L,
            reminderRepeat = ReminderRepeat.WEEKLY,
            isStatusBarPinned = true,
            calendarDateKey = "2026-12-14",
            planetId = "mars",
            moonId = "phobos",
            countryCode = "TN",
            geoLat = 33.89f,
            geoLon = 9.54f,
            isSecretLocked = false,
            timeCapsuleUnlockAtMs = 1_700_100_000_000L,
            sourcePdfUri = "file:///C:/docs/book.pdf",
            sourcePdfPage = 14,
            isLockedContentUnavailable = false,
        )
        val diagram = DiagramDocument(
            id = "diag-1",
            title = "معمارية فاليث",
            nodes = listOf(
                DiagramNode("n1", "البداية", DiagramNodeShape.START_END, 10f, 20f, "#7BE3FF", richNote.id),
                DiagramNode("n2", "القرار", DiagramNodeShape.DECISION, 200f, 120f, "#F5C469", null),
            ),
            edges = listOf(
                DiagramEdge("e1", "n1", "n2", "نعم"),
            ),
            createdAtMs = 1_700_000_050_000L,
            updatedAtMs = 1_700_000_060_000L,
        )
        val inkNotebook = InkNotebook(
            id = "ink-1",
            title = "دفتر رسومات الحبر",
            linkedNoteId = richNote.id,
            sourcePdfUri = "file:///C:/docs/lecture.pdf",
            paperTemplate = PaperTemplate.CORNELL,
            coverColorHex = "#A78BFA",
            pages = listOf(
                InkPage(
                    pageIndex = 0,
                    strokes = listOf(
                        InkStroke(
                            id = "str-1",
                            tool = InkToolType.FOUNTAIN_PEN,
                            colorHex = "#7BE3FF",
                            widthNorm = 0.006f,
                            alpha = 0.95f,
                            points = listOf(
                                InkPoint(0.1f, 0.2f, 0.8f),
                                InkPoint(0.45f, 0.65f, 1.0f),
                            ),
                        ),
                    ),
                    studyTapes = listOf(
                        StudyTapeStrip(
                            id = "tape-1",
                            x = 0.2f,
                            y = 0.3f,
                            width = 0.4f,
                            height = 0.08f,
                            colorHex = "#F5C469",
                            isRevealed = true,
                        ),
                    ),
                ),
            ),
            penPresets = DefaultPenCase.PRESETS,
            lastPageIndex = 0,
            bookmarkedPages = listOf(0),
            createdAtMs = 1_700_000_070_000L,
            updatedAtMs = 1_700_000_080_000L,
        )
        val flashcard = FlashcardItem(
            id = "fc-1",
            noteId = richNote.id,
            front = "ما خوارزمية تشفير قاعدة بيانات فاليث؟",
            back = "SQLCipher v4 (AES-256-CBC + HMAC-SHA512)",
            repetitions = 4,
            intervalDays = 18,
            easeFactor = 2.62,
            nextReviewAtMs = 1_701_500_000_000L,
            lastReviewedAtMs = 1_700_000_090_000L,
            createdAtMs = 1_700_000_085_000L,
        )
        val customPlanet = CustomPlanetRecord(
            id = "planet-vaelith",
            nameAr = "كوكب فاليث",
            subtitleAr = "عالم المعرفة العميقة",
            primaryColorHex = "#8B5CF6",
            accentColorHex = "#38BDF8",
            atmosphereHex = "#C4B5FD",
            radiusScale = 1.45f,
            orbitDistance = 1.22f,
            eccentricity = 0.08f,
            hasRings = true,
            moons = listOf(
                SolarMoonDef("m1", "قمر النور", "خواطر سريعة", "#E2E8F0", 1.7f, 0.25f, 2.1f, 0.5f),
            ),
            isOverrideForDefault = false,
            createdAtMs = 1_700_000_095_000L,
        )
        val expectedGamification = GamificationState(
            totalXp = 1450,
            totalWords = 28_500,
            currentStreak = 12,
            longestStreak = 29,
            lastActiveDate = "2026-12-14",
            unlockedStickerIds = listOf("st_01", "st_18", "st_96"),
            completedTreeIds = listOf("tree-alpha"),
            dailyWordGoal = 750,
            autoIncreaseGoalEnabled = true,
            goalIncreaseStep = 50,
            goalIncreaseEveryDays = 7,
            dailyWordsToday = 640,
            dailyWordsDate = "2026-12-14",
            dailyGoalStreak = 5,
            longestDailyGoalStreak = 11,
            dailyGoalLastMetDate = "2026-12-13",
            totalGoalDaysCompleted = 42,
            dailyWordsHistory = mapOf("2026-12-13" to 810, "2026-12-14" to 640),
            unseenAchievementsCount = 2,
            unlockedMilestones = listOf("ms_first_10k", "ms_streak_7"),
        )
        val expectedSettings = DesktopAppSettings(
            themeMode = MoriyumiThemeMode.OBSIDIAN_VIOLET,
            fontSizeSp = 18.5f,
            vaultName = "خزنة موري الخاصة",
            reduceMotion = true,
            quietAchievements = false,
            securityEnabled = true,
            autoLockMinutes = 15,
            minimizeToTrayOnClose = true,
            startWithWindows = true,
            markdownMirrorDir = "C:\\Users\\mori\\VaelithMirror",
            markdownMirrorAutoSync = true,
            onboardingCompleted = true,
            focusCustomReturnMessage = "عد إلى إبداعك الآن!",
            defaultFocusMinutes = 45,
            ambientPreset = "RAIN_STUDY",
            ambientVolume = 0.72f,
            lastActiveStudio = "SOLAR",
            inspectorVisible = false,
        )

        var createdSnapshotId = ""

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            // Verify schema tables & exact 7 Android indices exist
            val tables = db.queryRaw("SELECT name FROM sqlite_master WHERE type = 'table'") { rs ->
                buildSet { while (rs.next()) add(rs.getString(1)) }
            }
            val expectedTables = setOf(
                "notes", "folders", "tags", "note_snapshots", "diagrams",
                "ink_notebooks", "flashcards", "custom_planets", "kv_meta",
            )
            assertTrue("Missing v7 tables: ${expectedTables - tables}", tables.containsAll(expectedTables))

            val indices = db.queryRaw("SELECT name FROM sqlite_master WHERE type = 'index'") { rs ->
                buildSet { while (rs.next()) add(rs.getString(1)) }
            }
            val expectedIndices = setOf(
                "idx_notes_active_sort",
                "idx_notes_folder",
                "idx_notes_tree",
                "idx_notes_calendar",
                "idx_notes_planet",
                "idx_snapshots_note",
                "idx_flashcards_note",
            )
            assertTrue("Missing Android v7 indices: ${expectedIndices - indices}", indices.containsAll(expectedIndices))

            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                repo.upsertFolder(folder)
                repo.upsertTag(tag)
                repo.upsertNote(richNote)
                val snap = repo.createSnapshot(richNote)
                createdSnapshotId = snap.id
                repo.upsertDiagram(diagram)
                repo.upsertInkNotebook(inkNotebook)
                repo.upsertFlashcard(flashcard)
                repo.upsertCustomPlanet(customPlanet)
                repo.updateGamification { expectedGamification }
                repo.updateSettings { expectedSettings }
            }
        }

        // Reopen fresh instance from disk and assert every single table & field round-tripped losslessly
        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                assertEquals(listOf(folder), repo.folders.value)
                assertEquals(listOf(tag), repo.tags.value)
                assertEquals(richNote, repo.getNoteById(richNote.id))

                val summary = repo.activeSummaries.value.single()
                assertEquals(richNote.id, summary.id)
                assertEquals(richNote.title, summary.title)
                assertEquals(richNote.wordCount, summary.cachedWordCount)
                assertEquals(2, summary.cachedLinkCount)
                assertEquals(listOf("فاليث", "تطوير_سطح_المكتب"), summary.cachedInlineTags)
                assertEquals(1, summary.cachedChecklistDone)
                assertEquals(2, summary.cachedChecklistTotal)
                assertEquals("mars", summary.planetId)
                assertEquals("phobos", summary.moonId)
                assertEquals("TN", summary.countryCode)
                assertEquals(KanbanStatus.IN_PROGRESS, summary.kanbanStatus)
                assertEquals(NoteKind.CHECKLIST, summary.noteKind)

                val snaps = repo.getSnapshotsForNote(richNote.id)
                assertEquals(1, snaps.size)
                assertEquals(createdSnapshotId, snaps.single().id)
                assertEquals(richNote.title, snaps.single().title)
                assertEquals(richNote.content, snaps.single().content)

                assertEquals(listOf(diagram), repo.diagrams.value)
                assertEquals(listOf(inkNotebook), repo.inkNotebooks.value)
                assertEquals(listOf(flashcard), repo.flashcards.value)
                assertEquals(listOf(customPlanet), repo.customPlanets.value)
                assertEquals(expectedGamification, repo.gamification.value)
                assertEquals(expectedSettings, repo.settings.value)
            }
        }
    }

    @Test
    fun secretLockedNoteSummaryRedactsTitleAndExcerptAndEncryptsPayload() = runTest {
        val vaultDir = tempFolder.newFolder("sec03-secret-note").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        val secretTitle = "أسرار الخزنة العليا — TOP_SECRET_TITLE"
        val secretContent = "كلمة المرور الاحتياطية والأفكار السرية [[رابط سري]] #سري_جدا"
        val secretChecklist = listOf(
            ChecklistItem("sc-1", "تأكيد النسخة المشفرة", isDone = true, sortOrder = 0),
            ChecklistItem("sc-2", "مراجعة مفتاح الاسترداد", isDone = false, sortOrder = 1),
        )
        val secretAttachment = NoteAttachment(
            id = "satt-1",
            type = AttachmentType.IMAGE,
            name = "vault_map.png",
            uri = "file:///C:/vault/attachments/vault_map.png",
            sizeBytes = 4096L,
        )
        val secretNote = NoteItem(
            id = "note-secret-1",
            title = secretTitle,
            content = secretContent,
            checklistItems = secretChecklist,
            attachments = listOf(secretAttachment),
            isSecretLocked = true,
            isFavorite = true,
            planetId = "neptune",
            createdAtMs = 1_700_000_100_000L,
            updatedAtMs = 1_700_000_101_000L,
        )

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                repo.upsertNote(secretNote)

                // 1. Summary must be fully redacted
                val summary = repo.activeSummaries.value.single()
                assertEquals(secretNote.id, summary.id)
                assertTrue(summary.isSecretLocked)
                assertEquals("", summary.title)
                assertEquals("", summary.excerpt)
                assertEquals(0, summary.cachedWordCount)
                assertEquals(0, summary.cachedLinkCount)
                assertTrue(summary.cachedInlineTags.isEmpty())
                assertEquals(0, summary.cachedChecklistDone)
                assertEquals(0, summary.cachedChecklistTotal)
                assertEquals("🔒 ملاحظة سرّية", summary.displayTitle)

                // 2. Raw SQL columns must store empty plaintext and valid SEC-03 encryptedPayload
                val rawRow = db.queryRaw(
                    "SELECT title, content, checklistJson, attachmentsJson, cachedExcerpt, encryptionVersion, encryptedPayload FROM notes WHERE id = '${secretNote.id}'",
                ) { rs ->
                    assertTrue(rs.next())
                    listOf(
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getString("checklistJson"),
                        rs.getString("attachmentsJson"),
                        rs.getString("cachedExcerpt"),
                        rs.getInt("encryptionVersion").toString(),
                        rs.getString("encryptedPayload"),
                    )
                }
                assertEquals("", rawRow[0])
                assertEquals("", rawRow[1])
                assertEquals("[]", rawRow[2])
                assertEquals("[]", rawRow[3])
                assertEquals("", rawRow[4])
                assertEquals("1", rawRow[5])
                val encryptedPayload = rawRow[6]
                assertNotNull(encryptedPayload)
                assertTrue(
                    "encryptedPayload must use VAELITH-SEC03-V1 format",
                    encryptedPayload.startsWith("VAELITH-SEC03-V1:"),
                )
                assertFalse(encryptedPayload.contains("TOP_SECRET_TITLE"))
                assertFalse(encryptedPayload.contains("أسرار"))

                // 3. Search must NOT leak secret note
                assertTrue(repo.searchActiveNoteIds("TOP_SECRET_TITLE").isEmpty())
                assertTrue(repo.searchActiveNoteIds("أسرار").isEmpty())

                // 4. Locked read returns isLockedContentUnavailable = true and empty fields
                val locked = repo.getNoteById(secretNote.id, unlockSecret = false)
                assertNotNull(locked)
                assertTrue(locked!!.isSecretLocked)
                assertTrue(locked.isLockedContentUnavailable)
                assertEquals("", locked.title)
                assertEquals("", locked.content)
                assertTrue(locked.checklistItems.isEmpty())
                assertTrue(locked.attachments.isEmpty())

                // 5. Updating metadata while locked MUST preserve encrypted payload
                repo.upsertNote(locked.copy(isPinned = true))
                val unlockedAfterPin = repo.getNoteById(secretNote.id, unlockSecret = true)
                assertNotNull(unlockedAfterPin)
                assertFalse(unlockedAfterPin!!.isLockedContentUnavailable)
                assertTrue(unlockedAfterPin.isPinned)
                assertEquals(secretTitle, unlockedAfterPin.title)
                assertEquals(secretContent, unlockedAfterPin.content)
                assertEquals(secretChecklist, unlockedAfterPin.checklistItems)
                assertEquals(listOf(secretAttachment), unlockedAfterPin.attachments)

                // 6. Creating a snapshot on a secret note must NOT persist plaintext in note_snapshots
                repo.createSnapshot(unlockedAfterPin)
                assertTrue(repo.getSnapshotsForNote(secretNote.id).isEmpty())
            }
        }

        // 7. Opening with a wrong secretNoteKey must fail GCM decryption on unlockSecret = true
        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, randomSecretKey()).use { wrongSecretRepo ->
                try {
                    wrongSecretRepo.getNoteById(secretNote.id, unlockSecret = true)
                    fail("Decrypting SEC-03 payload with wrong secretNoteKey must fail")
                } catch (expected: Exception) {
                    assertNotNull(expected.message)
                }
            }
        }
    }

    @Test
    fun summaryQueryAcross2000NotesCompletesUnder250MsWithoutReadingFullBodies() = runTest {
        val vaultDir = tempFolder.newFolder("perf-2000-notes").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val bodyBlock = "Vaelith performance benchmark body paragraph with Arabic نص عربي للاختبار. ".repeat(60)
        assertTrue("Each note body must be >= 4KB", bodyBlock.toByteArray(Charsets.UTF_8).size >= 4096)

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            val now = 1_700_000_000_000L
            val records = (1..2000).map { idx ->
                NoteRecord(
                    id = "perf-note-$idx",
                    title = "ملاحظة الأداء #$idx",
                    content = "Header $idx\n$bodyBlock",
                    folderId = if (idx % 5 == 0) "f-1" else null,
                    tagIdsJson = "[]",
                    isFavorite = idx % 10 == 0,
                    isPinned = idx <= 5,
                    isTrashed = false,
                    trashedAtMs = null,
                    timeSpentSec = idx.toLong(),
                    attachmentsJson = "[]",
                    createdAtMs = now + idx,
                    updatedAtMs = now + idx,
                    cachedWordCount = 650,
                    cachedExcerpt = "Header $idx — Vaelith performance benchmark body excerpt",
                    cachedWikiLinksCount = idx % 4,
                    cachedInlineTagsJson = """["أداء","فاليث"]""",
                    cachedChecklistDone = 1,
                    cachedChecklistTotal = 2,
                )
            }
            db.upsertNotes(records)

            // Warm JVM JIT once, then measure 3 runs and verify even the worst run is well under 250ms
            val warmup = db.queryActiveSummaries()
            assertEquals(2000, warmup.size)

            var bestMs = Long.MAX_VALUE
            var worstMs = 0L
            repeat(3) {
                var rows: List<NoteSummaryRecord> = emptyList()
                val elapsedNs = measureNanoTime {
                    rows = db.queryActiveSummaries()
                }
                assertEquals(2000, rows.size)
                assertEquals("perf-note-5", rows.first().id) // pinned & highest updatedAtMs
                val elapsedMs = elapsedNs / 1_000_000L
                if (elapsedMs < bestMs) bestMs = elapsedMs
                if (elapsedMs > worstMs) worstMs = elapsedMs
            }

            println("BENCHMARK queryActiveSummaries(2000 x 4KB SQLCipher warm): best=${bestMs}ms, worst=${worstMs}ms")
            assertTrue(
                "queryActiveSummaries() across 2,000 x 4KB notes (warm) took ${worstMs}ms (limit: <250ms)",
                worstMs < 250L,
            )
        }

        // Cold reopen from encrypted vaelith.db on disk to verify empty-page-cache scan speed too
        VaelithDesktopDatabase(dbPath, dbKeyHex).use { reopenedDb ->
            var coldRows: List<NoteSummaryRecord> = emptyList()
            val coldNs = measureNanoTime {
                coldRows = reopenedDb.queryActiveSummaries()
            }
            val coldMs = coldNs / 1_000_000L
            println("BENCHMARK queryActiveSummaries(2000 x 4KB SQLCipher cold reopen): ${coldMs}ms")
            assertEquals(2000, coldRows.size)
            assertEquals("perf-note-5", coldRows.first().id)
            assertTrue(
                "Cold-reopen queryActiveSummaries() across 2,000 x 4KB notes took ${coldMs}ms (limit: <250ms)",
                coldMs < 250L,
            )
        }
    }

    @Test
    fun backupExportReplaceAllAttachmentsAndTrashCascadeWorkAtomically() = runTest {
        val vaultDir = tempFolder.newFolder("backup-and-attachments").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        val sourceFile = tempFolder.root.toPath().resolve("تقرير مشروع فاليث.txt").also {
            Files.writeString(it, "محتوى المرفق الاختباري", Charsets.UTF_8)
        }

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                // 1. Attachment copy into <vaultDir>/attachments/<uuid>_<safeName> stored as portable vault-relative path
                val savedAtt = repo.saveAttachmentFromFile(sourceFile, AttachmentType.MARKDOWN, durationSec = 0)
                assertTrue("Attachment URI must be vault-relative for portable vaults", savedAtt.uri.startsWith("attachments/"))
                val copiedPath = vaultDir.resolve(savedAtt.uri)
                assertTrue("Attachment must exist in vault attachments dir", Files.exists(copiedPath))
                assertEquals(vaultDir.resolve("attachments").normalize(), copiedPath.parent.normalize())
                assertEquals("محتوى المرفق الاختباري", Files.readString(copiedPath, Charsets.UTF_8))

                // 2. Active + secret + trashed notes & cascade checks
                val n1 = NoteItem(id = "n1", title = "عادي", content = "محتوى عادي", updatedAtMs = 200L)
                val nSecret = NoteItem(id = "nSecret", title = "سري", content = "محتوى سري", isSecretLocked = true, updatedAtMs = 300L)
                val nChild = NoteItem(id = "nChild", title = "فرعي", content = "فرعي", parentNoteId = "n1", updatedAtMs = 100L)
                repo.upsertNote(n1)
                repo.upsertNote(nSecret)
                repo.upsertNote(nChild)
                repo.upsertFlashcard(FlashcardItem("fc-del", "n1", "سؤال", "جواب"))
                repo.upsertInkNotebook(InkNotebook("ink-del", "دفتر", linkedNoteId = "n1"))
                repo.createSnapshot(n1)

                // Export backup bundle -> must unlock secrets & version == 7
                val exported = repo.exportBackupBundle()
                assertEquals(7, exported.version)
                assertEquals(3, exported.notes.size)
                val exportedSecret = exported.notes.first { it.id == "nSecret" }
                assertEquals("سري", exportedSecret.title)
                assertEquals("محتوى سري", exportedSecret.content)
                assertFalse(exportedSecret.isLockedContentUnavailable)

                // Move n1 to trash & emptyTrash -> cascades snapshots, flashcards, parentNoteId, linkedNoteId
                repo.moveToTrash("n1")
                assertEquals(2, repo.activeSummaries.value.size)
                assertEquals(1, repo.trashedNotes.value.size)

                repo.restoreFromTrash("n1")
                assertEquals(3, repo.activeSummaries.value.size)
                assertEquals(0, repo.trashedNotes.value.size)

                repo.moveToTrash("n1")
                repo.emptyTrash()
                assertNull(repo.getNoteById("n1"))
                assertTrue(repo.getSnapshotsForNote("n1").isEmpty())
                assertTrue(repo.flashcards.value.isEmpty())
                assertNull(repo.getNoteById("nChild")!!.parentNoteId)
                assertNull(repo.inkNotebooks.value.single().linkedNoteId)

                // Atomic replaceAllFromBackup restores everything cleanly and re-encrypts secret note at rest
                repo.replaceAllFromBackup(exported)
                assertEquals(3, repo.activeSummaries.value.size)
                assertEquals(1, repo.flashcards.value.size)
                assertEquals("n1", repo.inkNotebooks.value.single().linkedNoteId)

                val restoredLocked = repo.getNoteById("nSecret", unlockSecret = false)!!
                assertTrue(restoredLocked.isLockedContentUnavailable)
                val restoredUnlocked = repo.getNoteById("nSecret", unlockSecret = true)!!
                assertEquals("سري", restoredUnlocked.title)
                assertEquals("محتوى سري", restoredUnlocked.content)
            }
        }
    }

    @Test
    fun operationsAfterCloseFailCleanlyAndConcurrentCloseNeverWritesZeroKeyCiphertext() = runTest {
        val vaultDir = tempFolder.newFolder("close-race-check").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val originalSecretKey = randomSecretKey()

        // 1. Operations after close() must fail cleanly with IllegalStateException
        val db1 = VaelithDesktopDatabase(dbPath, dbKeyHex)
        val repo1 = DesktopVaultRepository(vaultDir, db1, originalSecretKey)
        repo1.upsertNote(
            NoteItem(
                id = "sec-before-close",
                title = "عنوان سري",
                content = "محتوى قبل الإغلاق",
                isSecretLocked = true,
            ),
        )
        repo1.close()

        fun assertClosedThrows(label: String, block: suspend () -> Unit) = kotlinx.coroutines.runBlocking {
            try {
                block()
                fail("Expected $label after close() to throw IllegalStateException")
            } catch (_: IllegalStateException) {
                // expected
            }
        }

        assertClosedThrows("upsertNote") {
            repo1.upsertNote(NoteItem(id = "after-close", title = "T", content = "C", isSecretLocked = true))
        }
        assertClosedThrows("getNoteById") {
            repo1.getNoteById("sec-before-close", unlockSecret = true)
        }
        assertClosedThrows("moveToTrash") {
            repo1.moveToTrash("sec-before-close")
        }
        assertClosedThrows("exportBackupBundle") {
            repo1.exportBackupBundle()
        }
        assertClosedThrows("replaceAllFromBackup") {
            repo1.replaceAllFromBackup(MoriyumiBackupBundle(version = 7))
        }

        // 2. Concurrent secret writes racing with close() must NEVER produce all-zeroes-key ciphertext
        val raceDir = tempFolder.newFolder("close-race-concurrent").toPath()
        val raceDbPath = raceDir.resolve("vaelith.db")
        val raceDb = VaelithDesktopDatabase(raceDbPath, dbKeyHex)
        val raceRepo = DesktopVaultRepository(raceDir, raceDb, originalSecretKey)

        coroutineScope {
            val writers = (1..24).map { idx ->
                launch(Dispatchers.Default) {
                    runCatching {
                        raceRepo.upsertNote(
                            NoteItem(
                                id = "race-sec-$idx",
                                title = "سري $idx",
                                content = "محتوى متزامن $idx",
                                isSecretLocked = true,
                            ),
                        )
                    }
                }
            }
            launch(Dispatchers.Default) {
                raceRepo.close()
            }
            writers.forEach { it.join() }
        }

        // Every persisted secret note must decrypt cleanly under originalSecretKey and NEVER under all-zeroes key
        val zeroKey = ByteArray(32)
        VaelithDesktopDatabase(raceDbPath, dbKeyHex).use { verifyDb ->
            val persistedIds = verifyDb.queryAllNotes().map { it.id }
            DesktopVaultRepository(raceDir, verifyDb, originalSecretKey).use { okRepo ->
                for (id in persistedIds) {
                    val decrypted = okRepo.getNoteById(id, unlockSecret = true)
                    assertNotNull(decrypted)
                    assertTrue(decrypted!!.title.startsWith("سري "))
                    assertFalse(decrypted.isLockedContentUnavailable)
                }
            }
        }
        VaelithDesktopDatabase(raceDbPath, dbKeyHex).use { zeroDb ->
            val persistedIds = zeroDb.queryAllNotes().map { it.id }
            DesktopVaultRepository(raceDir, zeroDb, zeroKey).use { zeroRepo ->
                for (id in persistedIds) {
                    try {
                        zeroRepo.getNoteById(id, unlockSecret = true)
                        fail("Secret note $id MUST NEVER decrypt with an all-zeroes key!")
                    } catch (_: Exception) {
                        // expected AEADBadTagException
                    }
                }
            }
        }
    }

    @Test
    fun concurrentRepositoryMutationsKeepDatabaseAndStateFlowsConsistent() = runTest {
        val vaultDir = tempFolder.newFolder("concurrent-mutations").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                val noteCount = 30
                val xpIncrements = 25

                coroutineScope {
                    val jobs = buildList {
                        // Concurrent note upserts
                        for (i in 1..noteCount) {
                            add(
                                async(Dispatchers.Default) {
                                    repo.upsertNote(
                                        NoteItem(
                                            id = "conc-note-$i",
                                            title = "ملاحظة متزامنة $i",
                                            content = "محتوى $i",
                                            updatedAtMs = 1_700_000_000_000L + i,
                                        ),
                                    )
                                    if (i % 5 == 0) {
                                        repo.moveToTrash("conc-note-$i")
                                    }
                                    if (i % 10 == 0) {
                                        repo.restoreFromTrash("conc-note-$i")
                                    }
                                },
                            )
                        }
                        // Concurrent folders & tags
                        for (f in 1..10) {
                            add(
                                async(Dispatchers.Default) {
                                    repo.upsertFolder(FolderItem("conc-folder-$f", "مجلد $f"))
                                    repo.upsertTag(TagItem("conc-tag-$f", "وسم $f"))
                                },
                            )
                        }
                        // Concurrent gamification increments (read-modify-write under writeMutex)
                        for (x in 1..xpIncrements) {
                            add(
                                async(Dispatchers.Default) {
                                    repo.updateGamification { cur -> cur.copy(totalXp = cur.totalXp + 10) }
                                },
                            )
                        }
                    }
                    jobs.awaitAll()
                }

                // StateFlows MUST match DB state 100% with zero lost updates or stale overwrites
                val dbActiveIds = repo.getAllActiveNotesOnce().map { it.id }.toSet()
                val flowActiveIds = repo.activeSummaries.value.map { it.id }.toSet()
                assertEquals("activeSummaries StateFlow must match DB active notes", dbActiveIds, flowActiveIds)

                val dbTrashedIds = db.queryTrashedNotes().map { it.id }.toSet()
                val flowTrashedIds = repo.trashedNotes.value.map { it.id }.toSet()
                assertEquals("trashedNotes StateFlow must match DB trashed notes", dbTrashedIds, flowTrashedIds)

                // i % 5 == 0 trashed (5,10,15,20,25,30), i % 10 == 0 restored (10,20,30) => 3 trashed, 27 active
                assertEquals(27, flowActiveIds.size)
                assertEquals(3, flowTrashedIds.size)
                assertEquals(10, repo.folders.value.size)
                assertEquals(10, repo.tags.value.size)
                assertEquals(xpIncrements * 10, repo.gamification.value.totalXp)
            }
        }
    }

    @Test
    fun sec03EdgeCasesRejectSilentUnlockAndEncryptLockedPlaceholdersInBackup() = runTest {
        val vaultDir = tempFolder.newFolder("sec03-edge-cases").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                // 1. prepareNoteRecordForWrite must reject isLockedContentUnavailable && !isSecretLocked
                val originalSecret = NoteItem(
                    id = "sec-guard-1",
                    title = "سر محفوظ",
                    content = "لا يجوز مسح النص المشفر دون فك القفل أولاً",
                    isSecretLocked = true,
                )
                repo.upsertNote(originalSecret)

                val lockedCopy = repo.getNoteById(originalSecret.id, unlockSecret = false)!!
                assertTrue(lockedCopy.isSecretLocked)
                assertTrue(lockedCopy.isLockedContentUnavailable)

                try {
                    repo.upsertNote(lockedCopy.copy(isSecretLocked = false))
                    fail("Clearing isSecretLocked while isLockedContentUnavailable=true must throw IllegalStateException")
                } catch (_: IllegalStateException) {
                    // expected guard
                }

                // Verify original encrypted payload is completely preserved and still decrypts losslessly
                val stillIntact = repo.getNoteById(originalSecret.id, unlockSecret = true)!!
                assertTrue(stillIntact.isSecretLocked)
                assertFalse(stillIntact.isLockedContentUnavailable)
                assertEquals(originalSecret.title, stillIntact.title)
                assertEquals(originalSecret.content, stillIntact.content)

                // 2. replaceAllFromBackup with isSecretLocked=true && isLockedContentUnavailable=true
                //    must encrypt a cleared SEC-03 v1 record (never falling back to encryptionVersion=0 plaintext)
                val lockedPlaceholderInBackup = NoteItem(
                    id = "backup-locked-placeholder",
                    title = "ACCIDENTAL_PLAINTEXT_TITLE_LEAK",
                    content = "ACCIDENTAL_PLAINTEXT_BODY_LEAK",
                    checklistItems = listOf(ChecklistItem("c1", "ACCIDENTAL_TASK", isDone = true)),
                    isSecretLocked = true,
                    isLockedContentUnavailable = true,
                )
                repo.replaceAllFromBackup(
                    MoriyumiBackupBundle(
                        version = 7,
                        notes = listOf(lockedPlaceholderInBackup),
                    ),
                )

                val rawCols = db.queryRaw(
                    "SELECT title, content, checklistJson, attachmentsJson, cachedExcerpt, encryptionVersion, encryptedPayload FROM notes WHERE id = '${lockedPlaceholderInBackup.id}'",
                ) { rs ->
                    assertTrue(rs.next())
                    listOf(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getInt(6).toString(),
                        rs.getString(7),
                    )
                }
                assertEquals("", rawCols[0])
                assertEquals("", rawCols[1])
                assertEquals("[]", rawCols[2])
                assertEquals("[]", rawCols[3])
                assertEquals("", rawCols[4])
                assertEquals("1", rawCols[5])
                assertTrue(rawCols[6].startsWith("VAELITH-SEC03-V1:"))

                val loadedLocked = repo.getNoteById(lockedPlaceholderInBackup.id, unlockSecret = false)!!
                assertTrue(loadedLocked.isSecretLocked)
                assertTrue(loadedLocked.isLockedContentUnavailable)

                val loadedUnlocked = repo.getNoteById(lockedPlaceholderInBackup.id, unlockSecret = true)!!
                assertEquals("", loadedUnlocked.title)
                assertEquals("", loadedUnlocked.content)
                assertTrue(loadedUnlocked.checklistItems.isEmpty())
            }
        }
    }

    @Test
    fun win01_restoreFromBackupPreservesNewerLocalDiagramsAndInkNotebooks() = runTest {
        val vaultDir = tempFolder.newFolder("win01-restore-order").toPath()
        val dbPath = vaultDir.resolve("vaelith.db")
        val dbKeyHex = randomDbKeyHex()
        val secretKey = randomSecretKey()

        fun sampleBundle(
            t: Long,
            extraLocal: Boolean = false,
            includeNewItems: Boolean = false,
        ): MoriyumiBackupBundle {
            val diagrams = buildList {
                add(
                    DiagramDocument(
                        id = "drawing",
                        title = "drawing-$t",
                        nodes = listOf(DiagramNode("n-$t", "Node $t", DiagramNodeShape.START_END, 10f, 20f, "#7BE3FF", null)),
                        edges = listOf(DiagramEdge("e-$t", "n-$t", "n-$t", "Edge $t")),
                        updatedAtMs = t,
                    ),
                )
                if (extraLocal) {
                    add(DiagramDocument(id = "drawing-local-only", title = "local-diagram", updatedAtMs = 50L))
                }
                if (includeNewItems) {
                    add(DiagramDocument(id = "drawing-new", title = "new-diagram-$t", updatedAtMs = t))
                }
            }
            val notebooks = buildList {
                add(
                    InkNotebook(
                        id = "handwritten",
                        title = "ink-$t",
                        pages = listOf(
                            InkPage(
                                pageIndex = 0,
                                strokes = listOf(
                                    InkStroke(
                                        id = "s-$t",
                                        tool = InkToolType.FOUNTAIN_PEN,
                                        colorHex = "#A78BFA",
                                        widthNorm = 0.006f,
                                        alpha = 0.95f,
                                        points = listOf(InkPoint(0.1f, 0.2f, 0.8f), InkPoint(0.4f, 0.6f, 1.0f)),
                                    ),
                                ),
                            ),
                        ),
                        updatedAtMs = t,
                    ),
                )
                if (extraLocal) {
                    add(InkNotebook(id = "ink-local-only", title = "local-ink", updatedAtMs = 50L))
                }
                if (includeNewItems) {
                    add(InkNotebook(id = "ink-new", title = "new-ink-$t", updatedAtMs = t))
                }
            }
            return MoriyumiBackupBundle(
                version = 7,
                notes = listOf(NoteItem(id = "note", title = "note-$t", content = "body-$t", updatedAtMs = t)),
                diagrams = diagrams,
                inkNotebooks = notebooks,
            )
        }

        VaelithDesktopDatabase(dbPath, dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, secretKey).use { repo ->
                // 1. Seed t=200 plus local-only diagram & ink notebook
                repo.replaceAllFromBackup(sampleBundle(200L, extraLocal = true))
                val after200 = repo.exportBackupBundle()
                assertEquals("note-200", after200.notes.single { it.id == "note" }.title)
                assertEquals("drawing-200", after200.diagrams.single { it.id == "drawing" }.title)
                assertEquals("ink-200", after200.inkNotebooks.single { it.id == "handwritten" }.title)

                // 2. Restore older t=100 -> strictly newer local t=200 note, diagram (nodes/edges), and ink (pages/strokes) MUST survive!
                repo.replaceAllFromBackup(sampleBundle(100L))
                val after100 = repo.exportBackupBundle()
                assertEquals("note-200", after100.notes.single { it.id == "note" }.title)
                val keptDiagram = after100.diagrams.single { it.id == "drawing" }
                assertEquals("drawing-200", keptDiagram.title)
                assertEquals(200L, keptDiagram.updatedAtMs)
                assertEquals("Node 200", keptDiagram.nodes.single().label)
                assertEquals("Edge 200", keptDiagram.edges.single().label)

                val keptInk = after100.inkNotebooks.single { it.id == "handwritten" }
                assertEquals("ink-200", keptInk.title)
                assertEquals(200L, keptInk.updatedAtMs)
                assertEquals(0, keptInk.pages.single().pageIndex)
                assertEquals("s-200", keptInk.pages.single().strokes.single().id)

                // Local-only items absent from older bundle stay intact
                assertTrue(after100.diagrams.any { it.id == "drawing-local-only" })
                assertTrue(after100.inkNotebooks.any { it.id == "ink-local-only" })

                // 3. Restore newer t=300 with new IDs -> updates t=200 -> t=300, adds new IDs, preserves local-only
                val bundle300 = sampleBundle(300L, includeNewItems = true)
                repo.replaceAllFromBackup(bundle300)
                val after300 = repo.exportBackupBundle()
                assertEquals("drawing-300", after300.diagrams.single { it.id == "drawing" }.title)
                assertEquals("ink-300", after300.inkNotebooks.single { it.id == "handwritten" }.title)
                assertTrue(after300.diagrams.any { it.id == "drawing-new" && it.title == "new-diagram-300" })
                assertTrue(after300.inkNotebooks.any { it.id == "ink-new" && it.title == "new-ink-300" })
                assertTrue(after300.diagrams.any { it.id == "drawing-local-only" })
                assertTrue(after300.inkNotebooks.any { it.id == "ink-local-only" })

                // 4. Equal-timestamp idempotency: repeating t=300 produces identical state with zero duplicates
                repo.replaceAllFromBackup(bundle300)
                val afterRepeat300 = repo.exportBackupBundle()
                assertEquals(3, afterRepeat300.diagrams.size)
                assertEquals(3, afterRepeat300.inkNotebooks.size)
                assertEquals("drawing-300", afterRepeat300.diagrams.single { it.id == "drawing" }.title)
                assertEquals("ink-300", afterRepeat300.inkNotebooks.single { it.id == "handwritten" }.title)

                // 5. Malformed bundle containing duplicate IDs (newer t=500 then older t=100) keeps t=500
                repo.replaceAllFromBackup(
                    MoriyumiBackupBundle(
                        version = 7,
                        diagrams = listOf(
                            DiagramDocument(id = "drawing", title = "drawing-500", updatedAtMs = 500L),
                            DiagramDocument(id = "drawing", title = "drawing-stale-100", updatedAtMs = 100L),
                        ),
                        inkNotebooks = listOf(
                            InkNotebook(id = "handwritten", title = "ink-500", updatedAtMs = 500L),
                            InkNotebook(id = "handwritten", title = "ink-stale-100", updatedAtMs = 100L),
                        ),
                    ),
                )
                val afterDup = repo.exportBackupBundle()
                assertEquals("drawing-500", afterDup.diagrams.single { it.id == "drawing" }.title)
                assertEquals("ink-500", afterDup.inkNotebooks.single { it.id == "handwritten" }.title)
            }
        }
    }
}
