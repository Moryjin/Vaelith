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
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hexToBytes
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import com.moryjin.vaelith.desktop.win32.SecretProtector
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class VaelithBackupAndMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeSecretProtector(
        private val mask: Byte = 0x3C,
    ) : SecretProtector {
        override fun protect(plain: ByteArray): ByteArray =
            byteArrayOf(0x55, 0x22) + ByteArray(plain.size) { i -> (plain[i].toInt() xor mask.toInt()).toByte() }

        override fun unprotect(blob: ByteArray): ByteArray {
            require(blob.size >= 2 && blob[0] == 0x55.toByte() && blob[1] == 0x22.toByte()) {
                "Invalid fake DPAPI blob"
            }
            return ByteArray(blob.size - 2) { i -> (blob[i + 2].toInt() xor mask.toInt()).toByte() }
        }
    }

    private class FailingSecretProtector : SecretProtector {
        override fun protect(plain: ByteArray): ByteArray =
            throw IllegalStateException("DPAPI unavailable on foreign PC")

        override fun unprotect(blob: ByteArray): ByteArray =
            throw IllegalStateException("DPAPI unavailable on foreign PC")
    }

    private fun encryptLegacyMyv2(plaintext: String, passphrase: String): String {
        val saltHex = MoriyumiSecurityEngine.generateSaltHex(16)
        val saltBytes = saltHex.hexToBytes()
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, saltBytes, MoriyumiSecurityEngine.PBKDF2_ITERATIONS_LEGACY, 256)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
        return try {
            val iv = MoriyumiSecurityEngine.generateRandomKeyBytes(12)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
            val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            "MYV2:$saltHex:${iv.toHex()}:${ct.toHex()}"
        } finally {
            MoriyumiSecurityEngine.wipe(keyBytes)
        }
    }

    @Test
    fun exportAndImportMoriV3RoundTripsAllV7EntitiesAndAndroidContentUrisGracefully() = runTest {
        val srcVaultDir = tempFolder.newFolder("src-vault").toPath()
        val dstVaultDir = tempFolder.newFolder("dst-vault").toPath()
        val dpapi = FakeSecretProtector()

        val srcKeyManager = VaultKeyManager(srcVaultDir, VaultStorageMode.STANDARD, dpapi)
        val srcKeys = srcKeyManager.unlockOrInitialize() as UnlockResult.Success

        val dstKeyManager = VaultKeyManager(dstVaultDir, VaultStorageMode.STANDARD, dpapi)
        val dstKeys = dstKeyManager.unlockOrInitialize() as UnlockResult.Success

        val samplePdf = tempFolder.newFile("sample-attachment.pdf").toPath()
        Files.writeString(samplePdf, "%PDF-1.4 mock content", Charsets.UTF_8)

        val moriFile = tempFolder.root.toPath().resolve("vaelith-v7-backup.mori")
        val plainJsonFile = tempFolder.root.toPath().resolve("vaelith-v7-plain.json")
        val passphrase = "Vaelith-Strong-Passphrase-2026!"

        val folder = FolderItem(id = "f-1", name = "مخطوطات القمر", colorHex = "#A882FF", createdAtMs = 1_700_000_000_000L)
        val tag = TagItem(id = "t-1", name = "فلسفة", colorHex = "#5CD6C0")
        val diagram = DiagramDocument(
            id = "diag-1",
            title = "خريطة العقل الثاني",
            nodes = listOf(
                DiagramNode("dn-1", "البداية", DiagramNodeShape.START_END, 10f, 20f, "#7BE3FF", "note-normal"),
                DiagramNode("dn-2", "التحليل", DiagramNodeShape.PROCESS, 120f, 80f, "#A882FF", null),
            ),
            edges = listOf(DiagramEdge("de-1", "dn-1", "dn-2", "يمتد إلى")),
            createdAtMs = 1_700_000_010_000L,
            updatedAtMs = 1_700_000_020_000L,
        )
        val notebook = InkNotebook(
            id = "ink-1",
            title = "دفتر محاضرات رين",
            linkedNoteId = "note-normal",
            sourcePdfUri = "/storage/emulated/0/Download/android-lecture.pdf",
            paperTemplate = PaperTemplate.CORNELL,
            coverColorHex = "#38BDF8",
            pages = listOf(
                InkPage(
                    pageIndex = 0,
                    strokes = listOf(
                        InkStroke(
                            id = "st-1",
                            tool = InkToolType.FOUNTAIN_PEN,
                            colorHex = "#7BE3FF",
                            points = listOf(InkPoint(0.1f, 0.2f, 0.8f), InkPoint(0.4f, 0.5f, 0.9f)),
                        ),
                    ),
                    studyTapes = listOf(StudyTapeStrip("tape-1", 0.2f, 0.3f, 0.4f, 0.1f)),
                ),
            ),
            penPresets = DefaultPenCase.PRESETS,
            lastPageIndex = 0,
            bookmarkedPages = listOf(0),
            createdAtMs = 1_700_000_030_000L,
            updatedAtMs = 1_700_000_040_000L,
        )
        val flashcard = FlashcardItem(
            id = "fc-1",
            noteId = "note-normal",
            front = "ما هو تشفير MYV3؟",
            back = "PBKDF2-HMAC-SHA256 بـ 600,000 دورة مع AES-256-GCM و AAD",
            repetitions = 3,
            intervalDays = 14,
            easeFactor = 2.6,
            nextReviewAtMs = 1_700_500_000_000L,
            lastReviewedAtMs = 1_700_000_050_000L,
            createdAtMs = 1_700_000_000_000L,
        )
        val planet = CustomPlanetRecord(
            id = "planet-vaelith",
            nameAr = "كوكب فاليث",
            subtitleAr = "عالم المعرفة العميقة",
            primaryColorHex = "#7B61FF",
            accentColorHex = "#6CE5FF",
            atmosphereHex = "#38BDF8",
            radiusScale = 1.35f,
            orbitDistance = 0.85f,
            eccentricity = 0.08f,
            hasRings = true,
            moons = listOf(SolarMoonDef(id = "moon-1", nameAr = "قمر رين", subtitleAr = "قمر المعرفة", primaryColorHex = "#E2E8F0")),
            isOverrideForDefault = false,
            createdAtMs = 1_700_000_060_000L,
        )

        val androidContentUri = "content://com.android.providers.media.documents/document/image%3A42"
        val androidPdfUri = "content://com.android.externalstorage.documents/document/primary%3ADocuments%2Fbook.pdf"
        val androidInternalPath = "/data/user/0/com.moryjin.moriyumi/files/moriyumi_media/img_tree_node.png"

        lateinit var localAttachmentUri: String

        VaelithDesktopDatabase(srcVaultDir.resolve("vaelith.db"), srcKeys.dbKeyHex).use { srcDb ->
            DesktopVaultRepository(srcVaultDir, srcDb, srcKeys.secretNoteKey).use { srcRepo ->
                val copiedLocalAtt = srcRepo.saveAttachmentFromFile(samplePdf, AttachmentType.PDF)
                localAttachmentUri = copiedLocalAtt.uri

                // Verify local attachment helper on source vault
                assertTrue(isLocalAttachmentAvailable(srcVaultDir, localAttachmentUri))
                assertFalse(isLocalAttachmentAvailable(srcVaultDir, androidContentUri))
                assertFalse(isLocalAttachmentAvailable(srcVaultDir, androidPdfUri))
                assertFalse(isLocalAttachmentAvailable(srcVaultDir, androidInternalPath))
                assertFalse(isLocalAttachmentAvailable(srcVaultDir, "https://example.com/remote.png"))
                assertFalse(isLocalAttachmentAvailable(srcVaultDir, ""))

                val normalNote = NoteItem(
                    id = "note-normal",
                    title = "رسالة من أندرويد v7",
                    content = "محتوى غني يربط [[ملاحظة أخرى]] #فلسفة",
                    folderId = folder.id,
                    tagIds = listOf(tag.id),
                    isFavorite = true,
                    isPinned = true,
                    timeSpentSec = 420L,
                    attachments = listOf(
                        copiedLocalAtt,
                        NoteAttachment(
                            id = "att-android-content",
                            type = AttachmentType.IMAGE,
                            name = "android-photo.jpg",
                            uri = androidContentUri,
                            sizeBytes = 2048L,
                        ),
                    ),
                    treeId = "tree-1",
                    treeNodeImageUri = androidInternalPath,
                    colorHex = "#A78BFA",
                    noteKind = NoteKind.CHECKLIST,
                    checklistItems = listOf(ChecklistItem("chk-1", "التحقق من MYV3", true, 0)),
                    moodEmoji = "✨",
                    kanbanStatus = KanbanStatus.IN_PROGRESS,
                    reminderAtMs = 1_700_900_000_000L,
                    reminderRepeat = ReminderRepeat.WEEKLY,
                    calendarDateKey = "2026-12-14",
                    planetId = planet.id,
                    countryCode = "SA",
                    sourcePdfUri = androidPdfUri,
                    sourcePdfPage = 12,
                    createdAtMs = 1_700_000_000_000L,
                    updatedAtMs = 1_700_000_100_000L,
                )
                val secretNote = NoteItem(
                    id = "note-secret",
                    title = "مفكرة سرية للغاية",
                    content = "SECRET_CANARY_VAELITH_9911 — كلمات سرية مشفرة",
                    folderId = folder.id,
                    isSecretLocked = true,
                    createdAtMs = 1_700_000_001_000L,
                    updatedAtMs = 1_700_000_101_000L,
                )
                val trashedNote = NoteItem(
                    id = "note-trashed",
                    title = "ملاحظة محذوفة",
                    content = "في سلة المهملات",
                    isTrashed = true,
                    trashedAtMs = 1_700_000_200_000L,
                    createdAtMs = 1_700_000_002_000L,
                    updatedAtMs = 1_700_000_102_000L,
                )

                srcRepo.upsertFolder(folder)
                srcRepo.upsertTag(tag)
                srcRepo.upsertNote(normalNote)
                srcRepo.upsertNote(secretNote)
                srcRepo.upsertNote(trashedNote)
                srcRepo.upsertDiagram(diagram)
                srcRepo.upsertInkNotebook(notebook)
                srcRepo.upsertFlashcard(flashcard)
                srcRepo.upsertCustomPlanet(planet)
                srcRepo.updateGamification {
                    GamificationState(
                        totalXp = 1450,
                        totalWords = 8200,
                        currentStreak = 12,
                        longestStreak = 21,
                        lastActiveDate = "2026-12-14",
                        unlockedStickerIds = listOf("st_01", "st_96"),
                        completedTreeIds = listOf("tree-1"),
                        dailyWordGoal = 750,
                    )
                }

                val backupService = VaelithBackupService(srcRepo, srcKeyManager)
                backupService.exportMoriV3(moriFile, passphrase)
                backupService.exportPlainJson(plainJsonFile)
            }
        }

        // Verify MYV4 ciphertext header (GZIP + Base64 + AES-256-GCM) and zero plaintext leakage
        val moriRaw = Files.readString(moriFile, Charsets.UTF_8)
        assertTrue("Expected MYV4:600000: header, got: ${moriRaw.take(40)}", moriRaw.startsWith("MYV4:600000:"))
        assertFalse("Ciphertext must not leak Arabic title", moriRaw.contains("رسالة من أندرويد"))
        assertFalse("Ciphertext must not leak secret canary", moriRaw.contains("SECRET_CANARY_VAELITH_9911"))

        // Verify plain JSON export excludes secret-locked notes (SEC-06)
        val plainRaw = Files.readString(plainJsonFile, Charsets.UTF_8)
        assertTrue(plainRaw.contains("رسالة من أندرويد v7"))
        assertFalse("Plain JSON export MUST NOT leak secret-locked notes", plainRaw.contains("SECRET_CANARY_VAELITH_9911"))

        // Import MYV3 into a second fresh DB
        VaelithDesktopDatabase(dstVaultDir.resolve("vaelith.db"), dstKeys.dbKeyHex).use { dstDb ->
            DesktopVaultRepository(dstVaultDir, dstDb, dstKeys.secretNoteKey).use { dstRepo ->
                val dstBackup = VaelithBackupService(dstRepo, dstKeyManager)

                // Missing or wrong passphrase must fail cleanly
                assertTrue(runCatching { dstBackup.importMoriOrJson(moriFile, null) }.isFailure)
                assertTrue(runCatching { dstBackup.importMoriOrJson(moriFile, "wrong-passphrase") }.isFailure)
                assertEquals(0, dstRepo.activeSummaries.value.size)

                val report = dstBackup.importMoriOrJson(moriFile, passphrase)
                assertEquals(7, report.version)
                assertEquals(3, report.notesCount)
                assertEquals(1, report.foldersCount)
                assertEquals(1, report.tagsCount)
                assertEquals(1, report.diagramsCount)
                assertEquals(1, report.inkNotebooksCount)
                assertEquals(1, report.flashcardsCount)
                assertEquals(1, report.customPlanetsCount)
                assertTrue(
                    "Expected unresolved Android content:// & /data/user/0/... & /storage/emulated/0/... URIs > 0, got ${report.externalUnresolvedMediaCount}",
                    report.externalUnresolvedMediaCount >= 4,
                )

                // Verify all 8 entity collections & gamification round-tripped
                assertEquals(listOf(folder), dstRepo.folders.value)
                assertEquals(listOf(tag), dstRepo.tags.value)
                assertEquals(listOf(diagram), dstRepo.diagrams.value)
                assertEquals(listOf(notebook), dstRepo.inkNotebooks.value)
                assertEquals(listOf(flashcard), dstRepo.flashcards.value)
                assertEquals(listOf(planet), dstRepo.customPlanets.value)
                assertEquals(1450, dstRepo.gamification.value.totalXp)
                assertEquals(12, dstRepo.gamification.value.currentStreak)
                assertEquals(listOf("st_01", "st_96"), dstRepo.gamification.value.unlockedStickerIds)

                // Verify normal note + Android URIs preserved without crashing
                val restoredNormal = dstRepo.getNoteById("note-normal")
                assertNotNull(restoredNormal)
                assertEquals("رسالة من أندرويد v7", restoredNormal!!.title)
                assertEquals(androidPdfUri, restoredNormal.sourcePdfUri)
                assertEquals(androidInternalPath, restoredNormal.treeNodeImageUri)
                assertEquals(2, restoredNormal.attachments.size)
                assertFalse(isLocalAttachmentAvailable(dstVaultDir, androidContentUri))
                assertFalse("Vault-relative attachment should not resolve in a different vault until copied", isLocalAttachmentAvailable(dstVaultDir, localAttachmentUri))
                // Copy attachments directory as portable bundle / drive move and verify vault-relative resolution
                val srcAttFile = srcVaultDir.resolve(localAttachmentUri)
                val dstAttFile = dstVaultDir.resolve(localAttachmentUri)
                Files.createDirectories(dstAttFile.parent)
                Files.copy(srcAttFile, dstAttFile)
                assertTrue("Vault-relative attachment resolves after vault move", isLocalAttachmentAvailable(dstVaultDir, localAttachmentUri))

                // Verify secret-locked note flag & SEC-03 re-encryption in destination DB
                val lockedView = dstRepo.getNoteById("note-secret", unlockSecret = false)
                assertNotNull(lockedView)
                assertTrue(lockedView!!.isSecretLocked)
                assertTrue(lockedView.isLockedContentUnavailable)
                assertEquals("", lockedView.content)

                val unlockedView = dstRepo.getNoteById("note-secret", unlockSecret = true)
                assertNotNull(unlockedView)
                assertTrue(unlockedView!!.isSecretLocked)
                assertEquals("مفكرة سرية للغاية", unlockedView.title)
                assertEquals("SECRET_CANARY_VAELITH_9911 — كلمات سرية مشفرة", unlockedView.content)

                // Verify trashed note preserved
                assertEquals(1, dstRepo.trashedNotes.value.size)
                assertEquals("note-trashed", dstRepo.trashedNotes.value.first().id)
            }
        }
    }

    @Test
    fun importLegacyMyv2AndV6JsonRestoresNotesFoldersAndGamification() = runTest {
        val vaultDir = tempFolder.newFolder("legacy-import-vault").toPath()
        val keyManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, FakeSecretProtector())
        val keys = keyManager.unlockOrInitialize() as UnlockResult.Success

        val legacyV6Json = """
            {
              "version": 6,
              "legacyAiFlag": true,
              "exportedAtMs": 1700000000000,
              "notes": [
                {
                  "id": "v6-note-1",
                  "title": "ملاحظة موريومي v6",
                  "content": "نص تراثي محفوظ من الإصدار السادس",
                  "folderId": "v6-folder-1",
                  "tagIds": ["v6-tag-1"],
                  "createdAtMs": 1700000000000,
                  "updatedAtMs": 1700000005000
                }
              ],
              "folders": [
                { "id": "v6-folder-1", "name": "أرشيف v6", "colorHex": "#F2B84B", "createdAtMs": 1700000000000 }
              ],
              "tags": [
                { "id": "v6-tag-1", "name": "تراث", "colorHex": "#5CD6C0" }
              ],
              "gamification": {
                "totalXp": 920,
                "totalWords": 4300,
                "currentStreak": 9,
                "unlockedStickerIds": ["st_01", "st_10"]
              }
            }
        """.trimIndent()

        val myv2File = tempFolder.root.toPath().resolve("legacy-backup.mori")
        val legacyPass = "legacy-myv2-pass"
        Files.writeString(myv2File, encryptLegacyMyv2(legacyV6Json, legacyPass), Charsets.UTF_8)

        val plainV6File = tempFolder.root.toPath().resolve("legacy-v6.json")
        val plainV6Json = """
            {
              "version": 6,
              "notes": [
                { "id": "v6-plain-1", "title": "مذكرة v6 نصية", "content": "محتوى نصي صريح" },
                { "id": "v6-plain-2", "title": "مذكرة ثانية", "content": "محتوى ثانٍ" }
              ],
              "folders": [
                { "id": "f-plain", "name": "مجلد نصي" }
              ],
              "gamification": { "totalXp": 640, "longestStreak": 15 }
            }
        """.trimIndent()
        Files.writeString(plainV6File, plainV6Json, Charsets.UTF_8)

        VaelithDesktopDatabase(vaultDir.resolve("vaelith.db"), keys.dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, keys.secretNoteKey).use { repo ->
                val backupService = VaelithBackupService(repo, keyManager)

                // 1. Import MYV2 encrypted legacy backup
                val myv2Report = backupService.importMoriOrJson(myv2File, legacyPass)
                assertEquals(6, myv2Report.version)
                assertEquals(1, myv2Report.notesCount)
                assertEquals(1, myv2Report.foldersCount)
                assertEquals(1, myv2Report.tagsCount)
                assertEquals("ملاحظة موريومي v6", repo.getNoteById("v6-note-1")?.title)
                assertEquals("أرشيف v6", repo.folders.value.first().name)
                assertEquals(920, repo.gamification.value.totalXp)
                assertEquals(9, repo.gamification.value.currentStreak)

                // 2. Import plain v6 JSON backup
                val plainReport = backupService.importMoriOrJson(plainV6File, passphrase = null)
                assertEquals(6, plainReport.version)
                assertEquals(2, plainReport.notesCount)
                assertEquals(1, plainReport.foldersCount)
                assertEquals("مذكرة v6 نصية", repo.getNoteById("v6-plain-1")?.title)
                // Non-destructive Gamification merge preserves higher existing XP (920) while adopting higher streak (15)
                assertEquals(920, repo.gamification.value.totalXp)
                assertEquals(15, repo.gamification.value.longestStreak)
            }
        }
    }

    @Test
    fun legacyV6MigratorBacksUpSourceSkipsNonEmptyDbAndRejectsCorruptJsonSafely() = runTest {
        val dpapi = FakeSecretProtector()
        val migrator = LegacyV6VaultMigrator(dpapi = dpapi)

        // 1) Detection & successful migration into empty DB + .pre-migration.bak creation
        val legacyRoot = tempFolder.newFolder("legacy-root").toPath()
        val legacyDataDir = legacyRoot.resolve("MoriyumiData")
        Files.createDirectories(legacyDataDir)
        val legacyVaultFile = legacyDataDir.resolve("vault.json")
        val validLegacyJson = """
            {
              "version": 6,
              "notes": [
                { "id": "mig-1", "title": "رسالة قديمة ١", "content": "نص من خزنة موريومي v6" },
                { "id": "mig-2", "title": "رسالة قديمة ٢", "content": "ملاحظة إضافية" }
              ],
              "folders": [
                { "id": "mig-f1", "name": "مجلد الترحيل" }
              ],
              "gamification": { "totalXp": 500, "currentStreak": 4 }
            }
        """.trimIndent()
        Files.writeString(legacyVaultFile, validLegacyJson, Charsets.UTF_8)

        val detected = migrator.detectLegacyVaults(searchRoots = listOf(legacyRoot))
        assertEquals(listOf(legacyVaultFile.toAbsolutePath().normalize()), detected)

        val emptyVaultDir = tempFolder.newFolder("empty-migration-target").toPath()
        val emptyKeys = VaultKeyManager(emptyVaultDir, VaultStorageMode.STANDARD, dpapi)
            .unlockOrInitialize() as UnlockResult.Success

        VaelithDesktopDatabase(emptyVaultDir.resolve("vaelith.db"), emptyKeys.dbKeyHex).use { db ->
            DesktopVaultRepository(emptyVaultDir, db, emptyKeys.secretNoteKey).use { repo ->
                val report = migrator.migrateIfNeeded(legacyVaultFile, repo)
                assertEquals(MigrationStatus.MIGRATED, report.status)
                assertEquals(2, report.migratedNotes)
                assertEquals(legacyVaultFile, report.sourceFile)
                assertNotNull(report.backupFile)
                assertTrue(
                    "Backup file must end with .pre-migration.bak, got ${report.backupFile}",
                    report.backupFile!!.fileName.toString().endsWith(".pre-migration.bak"),
                )
                assertTrue(Files.exists(report.backupFile!!))
                assertArrayEquals(
                    Files.readAllBytes(legacyVaultFile),
                    Files.readAllBytes(report.backupFile!!),
                )
                assertEquals(2, repo.activeSummaries.value.size)
                assertEquals("رسالة قديمة ١", repo.getNoteById("mig-1")?.title)
                assertEquals(500, repo.gamification.value.totalXp)

                // 2) Non-empty DB must skip cleanly without creating backup or overwriting notes
                val anotherLegacy = legacyDataDir.resolve("second-vault.json")
                Files.writeString(anotherLegacy, validLegacyJson, Charsets.UTF_8)
                val skipReport = migrator.migrateIfNeeded(anotherLegacy, repo)
                assertEquals(MigrationStatus.SKIPPED_NON_EMPTY_VAULT, skipReport.status)
                assertNull(skipReport.backupFile)
                assertFalse(Files.exists(legacyDataDir.resolve("second-vault.json.pre-migration.bak")))
                assertEquals(2, repo.activeSummaries.value.size)
            }
        }

        // 3) Corrupt/truncated JSON returns CORRUPT_OR_UNREADABLE without modifying or deleting source
        val corruptVaultDir = tempFolder.newFolder("corrupt-migration-target").toPath()
        val corruptKeys = VaultKeyManager(corruptVaultDir, VaultStorageMode.STANDARD, dpapi)
            .unlockOrInitialize() as UnlockResult.Success

        val corruptFile = legacyDataDir.resolve("corrupt-vault.json")
        val truncatedBytes = """{"version":6,"notes":[{"id":"bad","title":"مبتور""".toByteArray(Charsets.UTF_8)
        Files.write(corruptFile, truncatedBytes)

        val unrelatedJsonFile = legacyDataDir.resolve("unrelated.json")
        val unrelatedBytes = """{"hello":"world"}""".toByteArray(Charsets.UTF_8)
        Files.write(unrelatedJsonFile, unrelatedBytes)

        val encryptedLegacyFile = legacyDataDir.resolve("vault.mori")
        Files.writeString(
            encryptedLegacyFile,
            MoriyumiSecurityEngine.encryptAesGcmHex(validLegacyJson, "legacy-pass-123"),
            Charsets.UTF_8,
        )

        VaelithDesktopDatabase(corruptVaultDir.resolve("vaelith.db"), corruptKeys.dbKeyHex).use { db ->
            DesktopVaultRepository(corruptVaultDir, db, corruptKeys.secretNoteKey).use { repo ->
                val corruptReport = migrator.migrateIfNeeded(corruptFile, repo)
                assertEquals(MigrationStatus.CORRUPT_OR_UNREADABLE, corruptReport.status)
                assertNull(corruptReport.backupFile)
                assertTrue("Corrupt source file must not be deleted", Files.exists(corruptFile))
                assertArrayEquals("Corrupt source file must not be altered", truncatedBytes, Files.readAllBytes(corruptFile))
                assertEquals(0, repo.activeSummaries.value.size)

                // Unrelated JSON object (not a Moriyumi/Vaelith bundle) must also be rejected safely
                val unrelatedReport = migrator.migrateIfNeeded(unrelatedJsonFile, repo)
                assertEquals(MigrationStatus.CORRUPT_OR_UNREADABLE, unrelatedReport.status)
                assertArrayEquals(unrelatedBytes, Files.readAllBytes(unrelatedJsonFile))

                // Missing file returns NOT_FOUND
                val missingReport = migrator.migrateIfNeeded(legacyDataDir.resolve("does-not-exist.json"), repo)
                assertEquals(MigrationStatus.NOT_FOUND, missingReport.status)

                // Encrypted legacy file without passphrase returns PASSPHRASE_REQUIRED
                val passReqReport = migrator.migrateIfNeeded(encryptedLegacyFile, repo, legacyPassphrase = null)
                assertEquals(MigrationStatus.PASSPHRASE_REQUIRED, passReqReport.status)
                assertEquals(0, repo.activeSummaries.value.size)

                // Encrypted legacy file with valid passphrase migrates cleanly
                val encMigReport = migrator.migrateIfNeeded(encryptedLegacyFile, repo, legacyPassphrase = "legacy-pass-123")
                assertEquals(MigrationStatus.MIGRATED, encMigReport.status)
                assertEquals(2, encMigReport.migratedNotes)
                assertNotNull(encMigReport.backupFile)
                assertTrue(Files.exists(encMigReport.backupFile!!))
            }
        }
    }

    @Test
    fun markdownMirrorWritesUtf8ArabicFilenamesAndFrontmatterInUnicodeDirectory() = runTest {
        val vaultDir = tempFolder.newFolder("mirror-vault").toPath()
        val keys = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, FakeSecretProtector())
            .unlockOrInitialize() as UnlockResult.Success

        val unicodeMirrorDir = tempFolder.root.toPath().resolve("مرايا فاليث — ملاحظات")

        VaelithDesktopDatabase(vaultDir.resolve("vaelith.db"), keys.dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, keys.secretNoteKey).use { repo ->
                val arabicFolder = FolderItem(id = "f-ar", name = "مخطوطات: الأدب / الفكر?")
                val arabicTag = TagItem(id = "t-ar", name = "تأملات")
                repo.upsertFolder(arabicFolder)
                repo.upsertTag(arabicTag)

                val note1 = NoteItem(
                    id = "n-ar-1",
                    title = "تأملات الفجر: البداية?",
                    content = "الكتابة الهادئة تصنع الوضوح #إلهام\n\nسطر عربي ثانٍ.",
                    folderId = arabicFolder.id,
                    tagIds = listOf(arabicTag.id),
                )
                val note2 = NoteItem(
                    id = "n-ar-2",
                    title = "فكرة سريعة بدون مجلد",
                    content = "نص عربي بسيط في الجذر.",
                )
                val note2Duplicate = NoteItem(
                    id = "n-ar-2b",
                    title = "فكرة سريعة بدون مجلد",
                    content = "نسخة ثانية بنفس العنوان بدون استبدال الأولى.",
                )
                val reservedWinNameNote = NoteItem(
                    id = "n-win-con",
                    title = "CON",
                    content = "ملاحظة بعنوان محجوز في ويندوز",
                )
                val secretNote = NoteItem(
                    id = "n-secret-mirror",
                    title = "سر لا يُنسخ",
                    content = "SECRET_MIRROR_SHOULD_NOT_EXIST",
                    isSecretLocked = true,
                )
                val trashedNote = NoteItem(
                    id = "n-trashed-mirror",
                    title = "ملاحظة محذوفة",
                    content = "TRASHED_SHOULD_NOT_EXIST",
                    isTrashed = true,
                )

                repo.upsertNote(note1)
                repo.upsertNote(note2)
                repo.upsertNote(note2Duplicate)
                repo.upsertNote(reservedWinNameNote)
                repo.upsertNote(secretNote)
                repo.upsertNote(trashedNote)

                val mirrorService = DesktopMarkdownMirrorService(repo)
                val syncedCount = mirrorService.syncAllToFolder(unicodeMirrorDir)
                assertEquals(4, syncedCount)

                // Collect all generated .md files
                val mdFiles = Files.walk(unicodeMirrorDir).use { stream ->
                    stream.filter { Files.isRegularFile(it) && it.toString().endsWith(".md") }.toList()
                }
                assertEquals(4, mdFiles.size)
                assertTrue(
                    "Windows reserved name CON must be safely prefixed",
                    mdFiles.any { it.fileName.toString() == "_CON.md" },
                )

                val folderNoteFile = mdFiles.firstOrNull { it.fileName.toString().contains("تأملات الفجر") }
                assertNotNull("Expected Arabic filename for note1, found: $mdFiles", folderNoteFile)
                assertTrue(
                    "Expected folder subdirectory preserving Arabic name, got: ${folderNoteFile!!.parent}",
                    folderNoteFile.parent.fileName.toString().contains("مخطوطات"),
                )
                val content1 = Files.readString(folderNoteFile, Charsets.UTF_8)
                assertTrue("Expected YAML frontmatter opener", content1.startsWith("---\n"))
                assertTrue("Expected title in frontmatter", content1.contains("title: \"تأملات الفجر: البداية?\""))
                assertTrue("Expected tags in frontmatter", content1.contains("تأملات") && content1.contains("إلهام"))
                assertTrue("Expected Arabic body", content1.contains("الكتابة الهادئة تصنع الوضوح"))

                // Ensure secret and trashed notes were never written
                val allText = mdFiles.joinToString("\n") { Files.readString(it, Charsets.UTF_8) }
                assertFalse(allText.contains("SECRET_MIRROR_SHOULD_NOT_EXIST"))
                assertFalse(allText.contains("TRASHED_SHOULD_NOT_EXIST"))

                // Direct single-note sync returns valid path inside Unicode directory
                val singlePath = mirrorService.syncNoteToFolder(note2, unicodeMirrorDir)
                assertTrue(Files.isRegularFile(singlePath))
                assertTrue(singlePath.fileName.toString().contains("فكرة سريعة بدون مجلد"))
                assertTrue(Files.readString(singlePath, Charsets.UTF_8).contains("نص عربي بسيط في الجذر."))
            }
        }
    }

    @Test
    fun exportObsidianZipAndPortableBundleCreateValidArtifacts() = runTest {
        val vaultDir = tempFolder.newFolder("export-source-vault").toPath()
        val keyManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, FakeSecretProtector())
        val keys = keyManager.unlockOrInitialize() as UnlockResult.Success

        val mockAttachment = tempFolder.newFile("diagram-sketch.png").toPath()
        Files.write(mockAttachment, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

        val mockAppImageDir = tempFolder.newFolder("mock-app-image").toPath()
        Files.writeString(mockAppImageDir.resolve("Vaelith.exe"), "MOCK-EXE-BINARY", Charsets.UTF_8)
        Files.createDirectories(mockAppImageDir.resolve("app"))
        Files.writeString(mockAppImageDir.resolve("app").resolve("vaelith.cfg"), "app.main=MainKt", Charsets.UTF_8)

        val unicodeExportRoot = tempFolder.root.toPath().resolve("تصدير فاليث — حزم محمولة")
        val obsidianZip = unicodeExportRoot.resolve("خزنة أوبسيديان.zip")
        val portableTargetDir = unicodeExportRoot.resolve("نسخة فاليث المحمولة — USB")
        val portablePin = "753951"

        VaelithDesktopDatabase(vaultDir.resolve("vaelith.db"), keys.dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, keys.secretNoteKey).use { repo ->
                val savedAtt = repo.saveAttachmentFromFile(mockAttachment, AttachmentType.IMAGE)
                repo.upsertFolder(FolderItem(id = "f-zip", name = "مشاريع فاليث"))
                repo.upsertNote(
                    NoteItem(
                        id = "n-zip-1",
                        title = "خطة النشر",
                        content = "محتوى جاهز لتصدير أوبسيديان #فاليث",
                        folderId = "f-zip",
                        attachments = listOf(savedAtt),
                    ),
                )
                repo.upsertNote(
                    NoteItem(
                        id = "n-zip-secret",
                        title = "خزنة سرية",
                        content = "SECRET_NOT_FOR_OBSIDIAN_ZIP",
                        isSecretLocked = true,
                    ),
                )

                val backupService = VaelithBackupService(repo, keyManager)

                // 1) Obsidian ZIP export
                val exportedZipCount = backupService.exportObsidianZip(obsidianZip)
                assertEquals(1, exportedZipCount)
                assertTrue(Files.isRegularFile(obsidianZip))

                val zipEntries = mutableMapOf<String, String>()
                ZipInputStream(Files.newInputStream(obsidianZip)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        zipEntries[entry.name] = String(zis.readBytes(), Charsets.UTF_8)
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
                assertEquals(1, zipEntries.size)
                val entryName = zipEntries.keys.first()
                assertTrue("Expected .md entry inside folder, got: $entryName", entryName.endsWith(".md"))
                assertTrue(entryName.contains("مشاريع فاليث"))
                val entryContent = zipEntries.values.first()
                assertTrue(entryContent.contains("محتوى جاهز لتصدير أوبسيديان"))
                assertFalse(entryContent.contains("SECRET_NOT_FOR_OBSIDIAN_ZIP"))

                // 2) Portable USB bundle export while live DB is still open (tests WAL checkpointing!)
                backupService.exportPortableBundle(
                    appImageDir = mockAppImageDir,
                    targetDir = portableTargetDir,
                    dbKeyHex = keys.dbKeyHex,
                    secretNoteKey = keys.secretNoteKey,
                    portablePin = portablePin,
                )
            }
        }

        // Verify portable bundle layout
        assertTrue(Files.isRegularFile(portableTargetDir.resolve("portable.flag")))
        assertTrue(Files.isRegularFile(portableTargetDir.resolve("Vaelith.exe")))
        assertTrue(Files.isRegularFile(portableTargetDir.resolve("app").resolve("vaelith.cfg")))

        val portableDataDir = portableTargetDir.resolve("VaelithData")
        assertTrue(Files.isRegularFile(portableDataDir.resolve("vaelith.db")))
        assertTrue(Files.isRegularFile(portableDataDir.resolve("vault.key.portable")))

        val portableAttachments = Files.list(portableDataDir.resolve("attachments")).use { it.toList() }
        assertEquals(1, portableAttachments.size)

        // Unlock portable bundle on a simulated foreign PC without DPAPI using portablePin
        val foreignKeyManager = VaultKeyManager(
            vaultDir = portableDataDir,
            mode = VaultStorageMode.PORTABLE,
            dpapi = FailingSecretProtector(),
        )
        assertEquals(UnlockResult.PinRequired, foreignKeyManager.unlockOrInitialize(pin = null))
        assertEquals(UnlockResult.InvalidPin, foreignKeyManager.unlockOrInitialize(pin = "000000"))

        val unlocked = foreignKeyManager.unlockOrInitialize(pin = portablePin) as UnlockResult.Success
        assertEquals(keys.dbKeyHex, unlocked.dbKeyHex)
        assertArrayEquals(keys.secretNoteKey, unlocked.secretNoteKey)

        // Open exported SQLCipher vaelith.db and confirm ALL live notes (including secret note) survived WAL checkpoint
        VaelithDesktopDatabase(portableDataDir.resolve("vaelith.db"), unlocked.dbKeyHex).use { portableDb ->
            DesktopVaultRepository(portableDataDir, portableDb, unlocked.secretNoteKey).use { portableRepo ->
                assertEquals("خطة النشر", portableRepo.getNoteById("n-zip-1")?.title)
                val unlockedSecret = portableRepo.getNoteById("n-zip-secret", unlockSecret = true)
                assertNotNull(unlockedSecret)
                assertEquals("SECRET_NOT_FOR_OBSIDIAN_ZIP", unlockedSecret!!.content)
            }
        }
    }

    @Test
    fun portableReExportCleansStaleWalShmAndKeyFilesAndRejectsParentVaultTarget() = runTest {
        val parentRoot = tempFolder.newFolder("portable-parent-guard").toPath()
        val activeVaultDir = parentRoot.resolve("VaelithData")
        Files.createDirectories(activeVaultDir)
        val dpapi = FakeSecretProtector()
        val keyManager = VaultKeyManager(activeVaultDir, VaultStorageMode.STANDARD, dpapi)
        val keys = keyManager.unlockOrInitialize() as UnlockResult.Success

        val reExportTarget = tempFolder.newFolder("existing-portable-usb").toPath()
        val reExportDataDir = reExportTarget.resolve("VaelithData")
        Files.createDirectories(reExportDataDir)

        // Plant stale SQLite sidecars and conflicting non-portable keyfiles in existing portable folder
        val staleFiles = listOf(
            "vaelith.db-wal",
            "vaelith.db-shm",
            "vaelith.db-journal",
            VaultKeyManager.PIN_KEY_FILE,
            VaultKeyManager.DPAPI_KEY_FILE,
        )
        staleFiles.forEach { name ->
            Files.writeString(reExportDataDir.resolve(name), "STALE-CORRUPT-$name", Charsets.UTF_8)
        }

        VaelithDesktopDatabase(activeVaultDir.resolve("vaelith.db"), keys.dbKeyHex).use { db ->
            DesktopVaultRepository(activeVaultDir, db, keys.secretNoteKey).use { repo ->
                repo.upsertNote(
                    NoteItem(
                        id = "n-live-1",
                        title = "ملاحظة حية محمية",
                        content = "محتوى يجب أن ينجو من إعادة التصدير",
                    ),
                )
                val backupService = VaelithBackupService(repo, keyManager)

                // 1) Reverse containment: targetDir == vaultDir.parent (so targetDataDir == activeVaultDir) MUST be rejected
                assertTrue(
                    "Exporting to parent of active vaultDir must be rejected",
                    runCatching {
                        backupService.exportPortableBundle(
                            appImageDir = null,
                            targetDir = parentRoot,
                            dbKeyHex = keys.dbKeyHex,
                            secretNoteKey = keys.secretNoteKey,
                            portablePin = "987654",
                        )
                    }.isFailure,
                )
                assertTrue(
                    "Exporting to active vaultDir itself must be rejected",
                    runCatching {
                        backupService.exportPortableBundle(
                            appImageDir = null,
                            targetDir = activeVaultDir,
                            dbKeyHex = keys.dbKeyHex,
                            secretNoteKey = keys.secretNoteKey,
                            portablePin = "987654",
                        )
                    }.isFailure,
                )
                assertEquals("ملاحظة حية محمية", repo.getNoteById("n-live-1")?.title)

                // 2) Re-exporting to existing portable folder MUST remove stale WAL/SHM/journal & conflicting keyfiles
                backupService.exportPortableBundle(
                    appImageDir = null,
                    targetDir = reExportTarget,
                    dbKeyHex = keys.dbKeyHex,
                    secretNoteKey = keys.secretNoteKey,
                    portablePin = "987654",
                )
            }
        }

        staleFiles.forEach { name ->
            assertFalse(
                "Stale file $name must be deleted on portable re-export",
                Files.exists(reExportDataDir.resolve(name)),
            )
        }
        assertTrue(Files.isRegularFile(reExportTarget.resolve("portable.flag")))
        assertTrue(Files.isRegularFile(reExportDataDir.resolve("vaelith.db")))
        assertTrue(Files.isRegularFile(reExportDataDir.resolve(VaultKeyManager.PORTABLE_KEY_FILE)))

        // Re-exported portable bundle opens cleanly without mode mismatch or WAL corruption
        val portableKm = VaultKeyManager(reExportDataDir, VaultStorageMode.PORTABLE, FailingSecretProtector())
        val unlocked = portableKm.unlockOrInitialize(pin = "987654") as UnlockResult.Success
        VaelithDesktopDatabase(reExportDataDir.resolve("vaelith.db"), unlocked.dbKeyHex).use { portableDb ->
            DesktopVaultRepository(reExportDataDir, portableDb, unlocked.secretNoteKey).use { portableRepo ->
                assertEquals("ملاحظة حية محمية", portableRepo.getNoteById("n-live-1")?.title)
            }
        }
    }

    @Test
    fun unrelatedVersionOnlyJsonIsRejectedWithoutWipingVaultAndEmptyVaultRoundTripsCleanly() = runTest {
        val dpapi = FakeSecretProtector()
        val vaultDir = tempFolder.newFolder("version-guard-vault").toPath()
        val keyManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, dpapi)
        val keys = keyManager.unlockOrInitialize() as UnlockResult.Success

        val unrelatedVersionFile = tempFolder.root.toPath().resolve("other-app-tasks.json")
        val unrelatedBytes = """{"version": 2, "tasks": []}""".toByteArray(Charsets.UTF_8)
        Files.write(unrelatedVersionFile, unrelatedBytes)

        // 1) Unrelated JSON with a lone "version" key must NOT wipe an existing vault
        VaelithDesktopDatabase(vaultDir.resolve("vaelith.db"), keys.dbKeyHex).use { db ->
            DesktopVaultRepository(vaultDir, db, keys.secretNoteKey).use { repo ->
                repo.upsertNote(
                    NoteItem(
                        id = "n-keep",
                        title = "ملاحظة يجب ألا تُمسح",
                        content = "محتوى محفوظ بأمان",
                    ),
                )
                val backupService = VaelithBackupService(repo, keyManager)
                val result = runCatching { backupService.importMoriOrJson(unrelatedVersionFile) }
                assertTrue("Unrelated JSON with only 'version' key must be rejected", result.isFailure)
                assertEquals(1, repo.activeSummaries.value.size)
                assertEquals("ملاحظة يجب ألا تُمسح", repo.getNoteById("n-keep")?.title)
            }
        }

        // 2) LegacyV6VaultMigrator must also reject {"version": 2, "tasks": []} cleanly without altering file
        val emptyVaultDir = tempFolder.newFolder("empty-roundtrip-vault").toPath()
        val emptyKm = VaultKeyManager(emptyVaultDir, VaultStorageMode.STANDARD, dpapi)
        val emptyKeys = emptyKm.unlockOrInitialize() as UnlockResult.Success

        val emptyPlainFile = tempFolder.root.toPath().resolve("empty-vault.json")
        val emptyMoriFile = tempFolder.root.toPath().resolve("empty-vault.mori")

        VaelithDesktopDatabase(emptyVaultDir.resolve("vaelith.db"), emptyKeys.dbKeyHex).use { db ->
            DesktopVaultRepository(emptyVaultDir, db, emptyKeys.secretNoteKey).use { repo ->
                val migrator = LegacyV6VaultMigrator(dpapi = dpapi)
                val migReport = migrator.migrateIfNeeded(unrelatedVersionFile, repo)
                assertEquals(MigrationStatus.CORRUPT_OR_UNREADABLE, migReport.status)
                assertArrayEquals(unrelatedBytes, Files.readAllBytes(unrelatedVersionFile))

                // 3) Empty vault exports explicitly encode defaults ("version": 7, "notes": [], ...) and round-trip cleanly
                val backupService = VaelithBackupService(repo, emptyKm)
                backupService.exportPlainJson(emptyPlainFile)
                backupService.exportMoriV3(emptyMoriFile, "empty-vault-pass-2026")

                val plainJsonText = Files.readString(emptyPlainFile, Charsets.UTF_8)
                assertTrue("Empty vault JSON must explicitly include version", plainJsonText.contains("\"version\""))
                assertTrue("Empty vault JSON must explicitly include notes array", plainJsonText.contains("\"notes\""))

                val plainReport = backupService.importMoriOrJson(emptyPlainFile)
                assertEquals(7, plainReport.version)
                assertEquals(0, plainReport.notesCount)

                val moriReport = backupService.importMoriOrJson(emptyMoriFile, "empty-vault-pass-2026")
                assertEquals(7, moriReport.version)
                assertEquals(0, moriReport.notesCount)
            }
        }
    }

    @Test
    fun attachmentResolverRejectsUncSmbPathsAndVaultRootInternalFiles() {
        val vaultDir = tempFolder.newFolder("confined-att-vault").toPath()
        val attachmentsDir = vaultDir.resolve("attachments")
        Files.createDirectories(attachmentsDir)
        Files.writeString(vaultDir.resolve("vaelith.db"), "db-secret", Charsets.UTF_8)
        Files.writeString(vaultDir.resolve("vault.key.pin"), "key-secret", Charsets.UTF_8)
        val safeFile = attachmentsDir.resolve("safe_pic.png").also {
            Files.writeString(it, "png", Charsets.UTF_8)
        }

        // Valid vault-relative attachment resolves
        assertTrue(isLocalAttachmentAvailable(vaultDir, "attachments/safe_pic.png"))
        assertEquals(safeFile.toAbsolutePath().normalize(), resolveConfinedAttachmentPath(vaultDir, "attachments/safe_pic.png"))

        // UNC / SMB / remote file:// host URIs MUST be rejected without network access
        assertFalse(isLocalAttachmentAvailable(vaultDir, "\\\\attacker.example\\share\\x.png"))
        assertFalse(isLocalAttachmentAvailable(vaultDir, "//attacker.example/share/x.png"))
        assertFalse(isLocalAttachmentAvailable(vaultDir, "file://attacker.example/share/x.png"))

        // Internal vault files outside attachments/ MUST be rejected
        assertFalse(isLocalAttachmentAvailable(vaultDir, "vaelith.db"))
        assertFalse(isLocalAttachmentAvailable(vaultDir, "vault.key.pin"))
        assertFalse(isLocalAttachmentAvailable(vaultDir, "attachments/../vault.key.pin"))
        assertFalse(isLocalAttachmentAvailable(vaultDir, vaultDir.resolve("vaelith.db").toAbsolutePath().toString()))
    }
}
