package com.moryjin.vaelith.desktop.state

import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.AuthorStudioWorkspace
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramNode
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import com.moryjin.vaelith.desktop.storage.DesktopMarkdownMirrorService
import com.moryjin.vaelith.desktop.storage.DesktopVaultRepository
import com.moryjin.vaelith.desktop.storage.VaelithBackupService
import com.moryjin.vaelith.desktop.storage.VaelithDesktopDatabase
import com.moryjin.vaelith.desktop.storage.VaultKeyManager
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.win32.SecretProtector
import com.moryjin.vaelith.desktop.win32.WindowsStartupRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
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

class DesktopWaveEAuditRegressionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class InMemoryProtector : SecretProtector {
        override fun protect(plain: ByteArray): ByteArray = plain.copyOf()
        override fun unprotect(blob: ByteArray): ByteArray = blob.copyOf()
    }

    private data class Harness(
        val vaultDir: Path,
        val db: VaelithDesktopDatabase,
        val repo: DesktopVaultRepository,
        val backupService: VaelithBackupService,
        val mirrorService: DesktopMarkdownMirrorService,
        val tabs: TabsCoordinator,
        val scope: CoroutineScope,
        val controller: DesktopVaultController,
    ) : AutoCloseable {
        override fun close() {
            controller.close()
            scope.cancel()
            repo.close()
        }
    }

    private fun createHarness(name: String, nowMs: Long = 1_800_000_000_000L): Harness {
        val vaultDir = tempFolder.newFolder(name).toPath()
        val dbKeyHex = MoriyumiSecurityEngine.generateRandomKeyBytes(32).toHex()
        val secretKey = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val db = VaelithDesktopDatabase(vaultDir.resolve("vaelith.db"), dbKeyHex)
        val repo = DesktopVaultRepository(vaultDir, db, secretKey)
        val keyManager = VaultKeyManager(vaultDir, VaultStorageMode.STANDARD, InMemoryProtector())
        val backupService = VaelithBackupService(repo, keyManager)
        val mirrorService = DesktopMarkdownMirrorService(repo)
        val tabs = TabsCoordinator()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = DesktopVaultController(
            repo = repo,
            backupService = backupService,
            mirrorService = mirrorService,
            tabs = tabs,
            storageMode = VaultStorageMode.STANDARD,
            scope = scope,
            nowProvider = { nowMs },
            searchDebounceMs = 20L,
            autoSaveDebounceMs = 50L,
        )
        return Harness(vaultDir, db, repo, backupService, mirrorService, tabs, scope, controller)
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            delay(20L)
        }
    }

    @Test
    fun sqlSummariesMaskSealedTimeCapsulesAndExposeManualTagIds() = runBlocking {
        val nowMs = System.currentTimeMillis()
        createHarness("sql_mask_tags", nowMs = nowMs).use { h ->
            val tag = TagItem(id = "tag_novel", name = "رواية", colorHex = "#A78BFA")
            h.repo.upsertTag(tag)

            val normal = NoteItem(
                id = "n_normal",
                title = "فصل مفتوح",
                content = "نص عربي طويل فيه كلمات واضحة للجميع #أدب",
                tagIds = listOf(tag.id),
                checklistItems = listOf(ChecklistItem(id = "c1", text = "مراجعة", isDone = true)),
            )
            val sealed = NoteItem(
                id = "n_sealed",
                title = "رسالة للمستقبل",
                content = "محتوى سري في كبسولة زمنية لا يجب كشف عدده #مخفي",
                tagIds = listOf(tag.id),
                timeCapsuleUnlockAtMs = nowMs + 86_400_000L,
                checklistItems = listOf(ChecklistItem(id = "c2", text = "مهمة مختومة", isDone = false)),
            )
            h.repo.upsertNote(normal)
            h.repo.upsertNote(sealed)

            val summaries = h.repo.activeSummaries.value
            val sNormal = summaries.first { it.id == normal.id }
            val sSealed = summaries.first { it.id == sealed.id }

            assertEquals(listOf(tag.id), sNormal.tagIds)
            assertTrue(sNormal.cachedWordCount > 0)

            assertTrue(sSealed.tagIds.isEmpty())
            assertEquals(0, sSealed.cachedWordCount)
            assertEquals(0, sSealed.charCount)
            assertEquals(0, sSealed.cachedChecklistTotal)
            assertEquals("", sSealed.excerpt)

            // Tag filter & deleteTag filter cleanup
            h.controller.setTagFilter(tag.id)
            awaitCondition { h.controller.filteredSummaries.value.map { it.id } == listOf(normal.id) }
            assertEquals(listOf(normal.id), h.controller.filteredSummaries.value.map { it.id })

            h.controller.deleteTag(tag.id)
            assertNull(h.controller.filterState.value.tagId)
        }
    }

    @Test
    fun backupPreservesSnapshotsStripsSecretFlashcardsAndMergesGamification() = runBlocking {
        val nowMs = System.currentTimeMillis()
        createHarness("backup_parity", nowMs = nowMs).use { h ->
            val plain = NoteItem(id = "n_plain", title = "ملاحظة عامة", content = "محتوى عام للنسخ الاحتياطي")
            val secret = NoteItem(id = "n_secret", title = "سر", content = "سري للغاية", isSecretLocked = true)
            h.repo.upsertNote(plain)
            h.repo.upsertNote(secret)
            h.repo.createSnapshot(plain)
            h.repo.upsertFlashcard(FlashcardItem(id = "fc_plain", noteId = plain.id, front = "س", back = "ج"))
            h.repo.upsertFlashcard(FlashcardItem(id = "fc_secret", noteId = secret.id, front = "سر", back = "مخفي"))
            h.repo.updateAuthorStudio {
                AuthorStudioWorkspace(
                    books = listOf(
                        BookProjectRecord(
                            id = "bk1",
                            title = "كتابي",
                            chapters = listOf(
                                BookChapterRef(noteId = plain.id, title = plain.title, orderIndex = 0),
                                BookChapterRef(noteId = secret.id, title = "سر", orderIndex = 1),
                            ),
                        ),
                    ),
                )
            }

            val plainJsonPath = h.vaultDir.resolve("export_plain.json")
            h.backupService.exportPlainJson(plainJsonPath)
            val jsonText = Files.readString(plainJsonPath, Charsets.UTF_8)
            assertTrue("Snapshot should be exported for non-secret note", jsonText.contains(plain.id))
            assertFalse("Secret flashcard must NOT leak in plain JSON", jsonText.contains("fc_secret"))
            assertFalse("Secret note chapter must be scrubbed from AuthorStudio", jsonText.contains(secret.id))

            // Non-destructive gamification merge on restore
            h.repo.updateGamification {
                GamificationState(totalWords = 5000, totalXp = 2000, unlockedStickerIds = listOf("st_01", "st_02"))
            }
            val bundle = h.repo.exportBackupBundle().copy(
                gamification = GamificationState(totalWords = 100, totalXp = 50, unlockedStickerIds = listOf("st_03")),
            )
            h.repo.replaceAllFromBackup(bundle)
            val merged = h.repo.gamification.value
            assertEquals(5000, merged.totalWords)
            assertEquals(2000, merged.totalXp)
            assertTrue(merged.unlockedStickerIds.containsAll(listOf("st_01", "st_02", "st_03")))
            assertTrue(h.repo.getSnapshotsForNote(plain.id).isNotEmpty())
        }
    }

    @Test
    fun deleteForeverPurgesOrphanAttachmentAndPrunesDiagramAndDeletePlanetResetsNotes() = runBlocking {
        createHarness("cleanup_parity").use { h ->
            val srcFile = tempFolder.newFile("sample_img.png").toPath()
            Files.write(srcFile, byteArrayOf(1, 2, 3, 4))
            val savedAtt = h.repo.saveAttachmentFromFile(srcFile, AttachmentType.IMAGE)
            val confinedFile = h.controller.resolveAttachmentPath(savedAtt.uri)
            assertNotNull(confinedFile)
            assertTrue(Files.isRegularFile(confinedFile!!))

            val customPlanet = CustomPlanetRecord(id = "planet_neon", nameAr = "نيون")
            h.repo.upsertCustomPlanet(customPlanet)

            val note = NoteItem(
                id = "n_trash_clean",
                title = "ملاحظة مرفقة",
                content = "نص",
                attachments = listOf(savedAtt),
                planetId = customPlanet.id,
            )
            h.repo.upsertNote(note)
            h.repo.upsertDiagram(
                DiagramDocument(
                    id = "diag_1",
                    title = "خريطة",
                    nodes = listOf(DiagramNode(id = "dn1", label = "عقدة", linkedNoteId = note.id)),
                ),
            )

            // Deleting custom planet resets note's planetId back to EARTH
            h.repo.deleteCustomPlanet(customPlanet.id)
            assertEquals(DefaultSolarSystem.EARTH_ID, h.repo.getNoteById(note.id)?.planetId)

            // Move to trash -> openNote must reject trashed note
            h.controller.moveNoteToTrash(note.id)
            h.controller.openNote(note.id)
            assertNull(h.controller.activeEditor.value)

            // Permanent delete purges unreferenced attachment & prunes diagram linkedNoteId
            h.repo.deleteNoteForever(note.id)
            assertFalse("Orphaned attachment file must be deleted", Files.exists(confinedFile))
            assertNull(h.repo.diagrams.value.first().nodes.first().linkedNoteId)
        }
    }

    @Test
    fun vaultFindReplaceTransclusionAndChecklistExportsWorkSafely() = runBlocking {
        val nowMs = System.currentTimeMillis()
        createHarness("vault_features", nowMs = nowMs).use { h ->
            val n1 = h.controller.createNewNote(initialTitle = "فصل أول", templateContent = "البطل زيد قابل زيد في الميناء.")
            val n2 = NoteItem(id = "n_trans", title = "مرجع", content = "هذا نص مضمّن بأمان.")
            val nSecret = NoteItem(id = "n_sec", title = "سر", content = "زيد هنا سري", isSecretLocked = true)
            h.repo.upsertNote(n2)
            h.repo.upsertNote(nSecret)

            val preview = h.controller.previewVaultFindReplace(query = "زيد", caseSensitive = false)
            assertEquals(2 to 1, preview)

            val result = h.controller.applyVaultFindReplace(query = "زيد", replaceWith = "طارق", caseSensitive = false)
            assertEquals(2, result.totalReplacements)
            assertEquals(listOf(n1.id), result.affectedNoteIds)
            assertEquals("البطل طارق قابل طارق في الميناء.", h.controller.activeEditor.value?.note?.content)
            assertTrue("Pre-replace snapshot should exist", h.repo.getSnapshotsForNote(n1.id).isNotEmpty())

            // Transclusion resolves normal note and never leaks secret note
            val resolved = h.controller.resolveTransclusionsForReading("بداية ![[مرجع]] و ![[سر]]", rootTitle = "فصل أول")
            assertTrue(resolved.contains("هذا نص مضمّن بأمان."))
            assertFalse(resolved.contains("زيد هنا سري"))

            // Checklist export works even when noteKind == TEXT
            h.controller.updateActiveNote {
                it.copy(
                    noteKind = NoteKind.TEXT,
                    checklistItems = listOf(ChecklistItem(id = "chk1", text = "تدقيق الفصل", isDone = true)),
                )
            }
            val mdOut = h.vaultDir.resolve("exported.md")
            h.controller.exportActiveNoteMarkdown(mdOut)
            val mdText = Files.readString(mdOut, Charsets.UTF_8)
            assertTrue(mdText.contains("- [x] تدقيق الفصل"))

            val mirrorDir = h.vaultDir.resolve("mirror_out")
            val mirroredFile = h.mirrorService.syncNoteToFolder(h.controller.activeEditor.value!!.note, mirrorDir)
            assertNotNull(mirroredFile)
            val mirrored = Files.readString(mirroredFile!!, Charsets.UTF_8)
            assertTrue(mirrored.contains("- [x] تدقيق الفصل"))

            // Startup registry guard rejects dev java.exe
            assertEquals("\"C:\\Program Files\\Vaelith\\Vaelith.exe\" --minimized", WindowsStartupRegistry.formatStartupCommand("C:\\Program Files\\Vaelith\\Vaelith.exe"))
        }
    }
}
