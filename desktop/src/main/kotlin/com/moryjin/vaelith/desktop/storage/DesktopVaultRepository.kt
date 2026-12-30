package com.moryjin.vaelith.desktop.storage

import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.AuthorStudioWorkspace
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultPenCase
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramEdge
import com.moryjin.moriyumi.core.model.DiagramNode
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.PenPreset
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.SolarMoonDef
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.model.WritingTextAlign
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hexToBytes
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class DesktopAppSettings(
    val themeMode: MoriyumiThemeMode = MoriyumiThemeMode.MORI_GLASS,
    val fontSizeSp: Float = 17f,
    val uiScale: Float = 1.0f,
    val vaultName: String = "خزنة فاليث",
    val reduceMotion: Boolean = false,
    val quietAchievements: Boolean = false,
    val securityEnabled: Boolean = false,
    val autoLockMinutes: Int = 5,
    val minimizeToTrayOnClose: Boolean = true,
    val startWithWindows: Boolean = false,
    val markdownMirrorDir: String = "",
    val markdownMirrorAutoSync: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val focusCustomReturnMessage: String = "",
    val defaultFocusMinutes: Int = 25,
    val ambientPreset: String = "OFF",
    val ambientVolume: Float = 0.5f,
    val lastActiveStudio: String = "WRITING",
    val inspectorVisible: Boolean = true,
    val writingTextAlign: String = WritingTextAlign.START.name,
    val windowsBackdropMode: String = "MICA",
) {
    val resolvedWritingTextAlign: WritingTextAlign
        get() = WritingTextAlign.fromStored(writingTextAlign)
}

/**
 * Reactive desktop vault repository backed by encrypted [VaelithDesktopDatabase].
 *
 * - Maintains reactive [StateFlow] projections for all 8 Android v7 entity collections,
 *   [GamificationState], and [DesktopAppSettings].
 * - Enforces SEC-03 AES-256-GCM encryption with AAD `"VAELITH-SEC03-V1:<noteId>"` for secret notes.
 * - Exposes atomic [replaceAllFromBackup] and [exportBackupBundle] for backup/mirror services.
 */
class DesktopVaultRepository(
    val vaultDir: Path,
    private val db: VaelithDesktopDatabase,
    secretNoteKey: ByteArray,
) : AutoCloseable {

    private val secretNoteKey: ByteArray = secretNoteKey.copyOf()
    private val keyLock = Any()
    private var closed: Boolean = false
    private val writeMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Serializable
    private data class SecretNotePayload(
        val title: String,
        val content: String,
        val checklistJson: String = "[]",
        val attachmentsJson: String = "[]",
    )

    private val _activeSummaries = MutableStateFlow<List<NoteSummary>>(emptyList())
    val activeSummaries: StateFlow<List<NoteSummary>> = _activeSummaries.asStateFlow()

    private val _trashedNotes = MutableStateFlow<List<NoteItem>>(emptyList())
    val trashedNotes: StateFlow<List<NoteItem>> = _trashedNotes.asStateFlow()

    private val _folders = MutableStateFlow<List<FolderItem>>(emptyList())
    val folders: StateFlow<List<FolderItem>> = _folders.asStateFlow()

    private val _tags = MutableStateFlow<List<TagItem>>(emptyList())
    val tags: StateFlow<List<TagItem>> = _tags.asStateFlow()

    private val _diagrams = MutableStateFlow<List<DiagramDocument>>(emptyList())
    val diagrams: StateFlow<List<DiagramDocument>> = _diagrams.asStateFlow()

    private val _inkNotebooks = MutableStateFlow<List<InkNotebook>>(emptyList())
    val inkNotebooks: StateFlow<List<InkNotebook>> = _inkNotebooks.asStateFlow()

    private val _flashcards = MutableStateFlow<List<FlashcardItem>>(emptyList())
    val flashcards: StateFlow<List<FlashcardItem>> = _flashcards.asStateFlow()

    private val _customPlanets = MutableStateFlow<List<CustomPlanetRecord>>(emptyList())
    val customPlanets: StateFlow<List<CustomPlanetRecord>> = _customPlanets.asStateFlow()

    private val _gamification = MutableStateFlow(GamificationState())
    val gamification: StateFlow<GamificationState> = _gamification.asStateFlow()

    private val _settings = MutableStateFlow(DesktopAppSettings())
    val settings: StateFlow<DesktopAppSettings> = _settings.asStateFlow()

    private val _authorStudio = MutableStateFlow(AuthorStudioWorkspace())
    val authorStudio: StateFlow<AuthorStudioWorkspace> = _authorStudio.asStateFlow()

    suspend fun updateAuthorStudio(transform: (AuthorStudioWorkspace) -> AuthorStudioWorkspace): AuthorStudioWorkspace = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val current = loadAuthorStudioSync()
            val updated = transform(current)
            db.putMeta(META_AUTHOR_STUDIO, json.encodeToString(updated))
            _authorStudio.value = updated
            updated
        }
    }

    init {
        require(this.secretNoteKey.size == SECRET_KEY_BYTES) {
            "secretNoteKey must be $SECRET_KEY_BYTES bytes"
        }
        refreshAllFlowsSync()
    }

    // -------------------------------------------------------------------------
    // Notes
    // -------------------------------------------------------------------------

    suspend fun getNoteById(id: String, unlockSecret: Boolean = false): NoteItem? = withContext(Dispatchers.IO) {
        ensureOpen()
        val record = db.getNoteById(id) ?: return@withContext null
        recordToNote(record, unlockSecret)
    }

    suspend fun getAllActiveNotesOnce(unlockSecrets: Boolean = false): List<NoteItem> = withContext(Dispatchers.IO) {
        ensureOpen()
        db.queryActiveNotes().map { recordToNote(it, unlockSecrets) }
    }

    suspend fun getAllNotesOnce(unlockSecrets: Boolean = false): List<NoteItem> = withContext(Dispatchers.IO) {
        ensureOpen()
        db.queryAllNotes().map { recordToNote(it, unlockSecrets) }
    }

    suspend fun getDueReminderNotesOnce(nowMs: Long = System.currentTimeMillis()): List<NoteItem> = withContext(Dispatchers.IO) {
        ensureOpen()
        db.queryDueReminderNotes(nowMs).map { recordToNote(it, unlockSecret = false) }
    }

    suspend fun searchActiveNoteIds(query: String): List<String> = withContext(Dispatchers.IO) {
        ensureOpen()
        db.searchActiveNoteIds(query)
    }

    suspend fun upsertNote(note: NoteItem) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.withTransaction {
                val record = prepareNoteRecordForWrite(note) ?: return@withTransaction
                db.upsertNote(record)
                if (note.isSecretLocked) {
                    // SEC-03: Never retain plaintext version history or flashcards for secret-locked notes
                    db.deleteSnapshotsForNote(note.id)
                    db.deleteFlashcardsForNote(note.id)
                }
            }
            refreshNotesSync()
        }
    }

    suspend fun moveToTrash(noteId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val changed = db.withTransaction {
                val existing = db.getNoteById(noteId) ?: return@withTransaction false
                val updated = existing.copy(
                    isTrashed = true,
                    trashedAtMs = System.currentTimeMillis(),
                    isPinned = false,
                )
                db.upsertNote(updated)
                true
            }
            if (changed) {
                refreshNotesSync()
            }
        }
    }

    suspend fun restoreFromTrash(noteId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val changed = db.withTransaction {
                val existing = db.getNoteById(noteId) ?: return@withTransaction false
                val updated = existing.copy(
                    isTrashed = false,
                    trashedAtMs = null,
                )
                db.upsertNote(updated)
                true
            }
            if (changed) {
                refreshNotesSync()
            }
        }
    }

    suspend fun updateNoteReminderAt(noteId: String, reminderAtMs: Long?) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.updateNoteReminderAt(noteId, reminderAtMs)
            refreshNotesSync()
        }
    }

    suspend fun deleteNoteForever(noteId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val candidateMediaUris = HashSet<String>()
            db.withTransaction {
                db.getNoteById(noteId)?.let { rec ->
                    collectNoteMediaUris(rec, candidateMediaUris)
                }
                db.deleteSnapshotsForNote(noteId)
                db.deleteFlashcardsForNote(noteId)
                db.detachChildrenOfNote(noteId)
                db.clearLinkedNote(noteId)
                db.deleteNoteForever(noteId)
                pruneAuthorStudioNoteIdsSync(setOf(noteId))
                pruneDiagramLinksSync(setOf(noteId))
            }
            purgeUnreferencedAttachmentFilesSync(candidateMediaUris)
            db.checkpointTruncate()
            refreshNotesSync()
            _flashcards.value = db.queryAllFlashcards().map { it.toModel() }
            _inkNotebooks.value = db.queryAllInkNotebooks().map { it.toModel() }
            _diagrams.value = db.queryAllDiagrams().map { it.toModel() }
            _authorStudio.value = loadAuthorStudioSync()
        }
    }

    suspend fun emptyTrash() = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val candidateMediaUris = HashSet<String>()
            db.withTransaction {
                val trashed = db.queryTrashedNotes()
                val trashedIds = trashed.map { it.id }.toSet()
                trashed.forEach { rec -> collectNoteMediaUris(rec, candidateMediaUris) }
                db.deleteSnapshotsForTrashedNotes()
                db.deleteFlashcardsForTrashedNotes()
                db.detachChildrenOfTrashedNotes()
                db.clearLinkedNotesForTrashedNotes()
                db.emptyTrash()
                if (trashedIds.isNotEmpty()) {
                    pruneAuthorStudioNoteIdsSync(trashedIds)
                    pruneDiagramLinksSync(trashedIds)
                }
            }
            purgeUnreferencedAttachmentFilesSync(candidateMediaUris)
            db.checkpointTruncate()
            refreshNotesSync()
            _flashcards.value = db.queryAllFlashcards().map { it.toModel() }
            _inkNotebooks.value = db.queryAllInkNotebooks().map { it.toModel() }
            _diagrams.value = db.queryAllDiagrams().map { it.toModel() }
            _authorStudio.value = loadAuthorStudioSync()
        }
    }

    private fun collectNoteMediaUris(rec: NoteRecord, out: MutableSet<String>) {
        rec.treeNodeImageUri?.takeIf { it.isNotBlank() }?.let(out::add)
        rec.sourcePdfUri?.takeIf { it.isNotBlank() }?.let(out::add)
        runCatching { json.decodeFromString<List<NoteAttachment>>(rec.attachmentsJson) }
            .getOrDefault(emptyList())
            .forEach { att -> if (att.uri.isNotBlank()) out.add(att.uri) }
        if (rec.isSecretLocked && rec.encryptionVersion >= 1 && !rec.encryptedPayload.isNullOrBlank()) {
            runCatching { decryptSec03Payload(rec.id, rec.encryptedPayload) }.getOrNull()?.let { payload ->
                runCatching { json.decodeFromString<List<NoteAttachment>>(payload.attachmentsJson) }
                    .getOrDefault(emptyList())
                    .forEach { att -> if (att.uri.isNotBlank()) out.add(att.uri) }
            }
        }
    }

    private fun pruneDiagramLinksSync(deletedIds: Set<String>) {
        if (deletedIds.isEmpty()) return
        val allDiagrams = db.queryAllDiagrams().map { it.toModel() }
        val updated = allDiagrams.mapNotNull { diag ->
            var changed = false
            val nextNodes = diag.nodes.map { node ->
                if (node.linkedNoteId in deletedIds) {
                    changed = true
                    node.copy(linkedNoteId = null)
                } else {
                    node
                }
            }
            if (changed) diag.copy(nodes = nextNodes, updatedAtMs = System.currentTimeMillis()).toRecord() else null
        }
        if (updated.isNotEmpty()) db.upsertDiagrams(updated)
    }

    private fun purgeUnreferencedAttachmentFilesSync(candidateUris: Set<String>) {
        if (candidateUris.isEmpty()) return
        val stillReferenced = HashSet<String>()
        db.queryAllNotes().forEach { rec -> collectNoteMediaUris(rec, stillReferenced) }
        db.queryAllInkNotebooks().forEach { nb ->
            nb.sourcePdfUri?.takeIf { it.isNotBlank() }?.let(stillReferenced::add)
        }
        for (uri in candidateUris) {
            if (uri in stillReferenced) continue
            val confined = resolveConfinedAttachmentPath(vaultDir, uri) ?: continue
            runCatching { Files.deleteIfExists(confined) }
        }
    }

    suspend fun scrubHiddenNoteFromAuthorStudio(noteId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.withTransaction {
                val ws = loadAuthorStudioSync()
                val affectedBookIds = ws.books.filter { bk -> bk.chapters.any { it.noteId == noteId } }.map { it.id }.toSet()
                pruneAuthorStudioNoteIdsSync(setOf(noteId))
                if (affectedBookIds.isNotEmpty()) {
                    val after = loadAuthorStudioSync()
                    val cleaned = after.copy(
                        reviewCommentsByBookId = after.reviewCommentsByBookId.filterKeys { it !in affectedBookIds },
                    )
                    db.putMeta(META_AUTHOR_STUDIO, json.encodeToString(cleaned))
                }
            }
            _authorStudio.value = loadAuthorStudioSync()
        }
    }

    private fun pruneAuthorStudioNoteIdsSync(deletedIds: Set<String>) {
        if (deletedIds.isEmpty()) return
        val ws = loadAuthorStudioSync()
        val nextBooks = ws.books.map { bk ->
            val filtered = bk.chapters.filterNot { it.noteId in deletedIds }
            if (filtered.size == bk.chapters.size) bk
            else bk.copy(chapters = filtered.mapIndexed { i, ch -> ch.copy(orderIndex = i) })
        }
        val nextEntities = ws.entities.map { ent ->
            if (ent.linkedNoteId in deletedIds) ent.copy(linkedNoteId = null) else ent
        }
        val nextEvents = ws.timelineEvents.map { ev ->
            if (ev.linkedChapterNoteId in deletedIds) ev.copy(linkedChapterNoteId = null) else ev
        }
        val nextPins = ws.mapPins.map { pin ->
            if (pin.linkedNoteId in deletedIds) pin.copy(linkedNoteId = null) else pin
        }
        val updated = ws.copy(books = nextBooks, entities = nextEntities, timelineEvents = nextEvents, mapPins = nextPins)
        if (updated != ws) {
            db.putMeta(META_AUTHOR_STUDIO, json.encodeToString(updated))
        }
    }

    suspend fun exportConsistentDatabaseCopy(targetDb: Path) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val sourceDb = vaultDir.toAbsolutePath().normalize().resolve("vaelith.db")
            require(Files.isRegularFile(sourceDb)) { "Source encrypted vault database not found: $sourceDb" }
            db.checkpointWalAndCopyAtomically(sourceDb, targetDb)
        }
    }

    // -------------------------------------------------------------------------
    // Folders & Tags
    // -------------------------------------------------------------------------

    suspend fun upsertFolder(folder: FolderItem) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertFolder(FolderRecord(folder.id, folder.name, folder.colorHex, folder.createdAtMs))
            _folders.value = db.queryAllFolders().map { it.toModel() }
        }
    }

    suspend fun deleteFolder(folderId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.withTransaction {
                db.clearFolderFromNotes(folderId)
                db.deleteFolder(folderId)
            }
            _folders.value = db.queryAllFolders().map { it.toModel() }
            refreshNotesSync()
        }
    }

    suspend fun upsertTag(tag: TagItem) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertTag(TagRecord(tag.id, tag.name, tag.colorHex))
            _tags.value = db.queryAllTags().map { it.toModel() }
        }
    }

    suspend fun deleteTag(tagId: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.withTransaction {
                val allNotes = db.queryAllNotes()
                val updated = allNotes.mapNotNull { row ->
                    val tags = runCatching { json.decodeFromString<List<String>>(row.tagIdsJson) }
                        .getOrDefault(emptyList())
                    if (tagId in tags) {
                        row.copy(tagIdsJson = json.encodeToString(tags.filterNot { it == tagId }))
                    } else {
                        null
                    }
                }
                if (updated.isNotEmpty()) db.upsertNotes(updated)
                db.deleteTag(tagId)
            }
            _tags.value = db.queryAllTags().map { it.toModel() }
            refreshNotesSync()
        }
    }

    // -------------------------------------------------------------------------
    // Snapshots
    // -------------------------------------------------------------------------

    suspend fun createSnapshot(note: NoteItem): NoteSnapshot = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val now = System.currentTimeMillis()
            val safeContent = if (note.content.length > MAX_SNAPSHOT_CHARS) {
                note.content.take(MAX_SNAPSHOT_CHARS)
            } else {
                note.content
            }
            db.withTransaction {
                // SEC-03: Never persist plaintext snapshots for secret-locked notes
                if (note.isSecretLocked || db.getNoteById(note.id)?.isSecretLocked == true) {
                    return@withTransaction NoteSnapshot(
                        id = UUID.randomUUID().toString(),
                        noteId = note.id,
                        title = "",
                        content = "",
                        savedAtMs = now,
                    )
                }
                val record = NoteSnapshotRecord(
                    id = UUID.randomUUID().toString(),
                    noteId = note.id,
                    title = note.title,
                    content = safeContent,
                    savedAtMs = now,
                )
                db.insertSnapshot(record)
                val allForNote = db.querySnapshotsForNote(note.id)
                if (allForNote.size > MAX_SNAPSHOTS_PER_NOTE) {
                    db.deleteSnapshotsByIds(allForNote.drop(MAX_SNAPSHOTS_PER_NOTE).map { it.id })
                }
                record.toModel()
            }
        }
    }

    suspend fun getSnapshotsForNote(noteId: String): List<NoteSnapshot> = withContext(Dispatchers.IO) {
        ensureOpen()
        db.querySnapshotsForNote(noteId).map { it.toModel() }
    }

    // -------------------------------------------------------------------------
    // Diagrams, Ink Notebooks, Flashcards, Custom Planets
    // -------------------------------------------------------------------------

    suspend fun upsertDiagram(doc: DiagramDocument) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertDiagram(doc.toRecord())
            _diagrams.value = db.queryAllDiagrams().map { it.toModel() }
        }
    }

    suspend fun deleteDiagram(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.deleteDiagram(id)
            _diagrams.value = db.queryAllDiagrams().map { it.toModel() }
        }
    }

    suspend fun upsertInkNotebook(nb: InkNotebook) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertInkNotebook(nb.toRecord())
            _inkNotebooks.value = db.queryAllInkNotebooks().map { it.toModel() }
        }
    }

    suspend fun getInkNotebookBySourcePdfUri(uri: String): InkNotebook? = withContext(Dispatchers.IO) {
        ensureOpen()
        db.getInkNotebookBySourcePdfUri(uri)?.toModel()
    }

    suspend fun deleteInkNotebook(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.deleteInkNotebook(id)
            _inkNotebooks.value = db.queryAllInkNotebooks().map { it.toModel() }
        }
    }

    suspend fun upsertFlashcard(card: FlashcardItem) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertFlashcard(card.toRecord())
            _flashcards.value = db.queryAllFlashcards().map { it.toModel() }
        }
    }

    suspend fun deleteFlashcard(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.deleteFlashcard(id)
            _flashcards.value = db.queryAllFlashcards().map { it.toModel() }
        }
    }

    suspend fun upsertCustomPlanet(planet: CustomPlanetRecord) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.upsertCustomPlanet(planet.toRecord())
            _customPlanets.value = db.queryAllCustomPlanets().map { it.toModel() }
        }
    }

    suspend fun deleteCustomPlanet(id: String) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            db.withTransaction {
                db.resetPlanetForDeletedCustomPlanet(id)
                db.deleteCustomPlanet(id)
            }
            refreshNotesSync()
            _customPlanets.value = db.queryAllCustomPlanets().map { it.toModel() }
        }
    }

    // -------------------------------------------------------------------------
    // Gamification & Desktop Settings (kv_meta)
    // -------------------------------------------------------------------------

    suspend fun updateGamification(transform: (GamificationState) -> GamificationState) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val next = db.withTransaction {
                val current = loadGamificationSync()
                val updated = sanitizeGamification(transform(current))
                db.putMeta(META_GAMIFICATION, json.encodeToString(updated))
                updated
            }
            _gamification.value = next
        }
    }

    suspend fun updateSettings(transform: (DesktopAppSettings) -> DesktopAppSettings) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val next = db.withTransaction {
                val current = loadSettingsSync()
                val updated = sanitizeSettings(transform(current))
                db.putMeta(META_SETTINGS, json.encodeToString(updated))
                updated
            }
            _settings.value = next
        }
    }

    // -------------------------------------------------------------------------
    // Attachments
    // -------------------------------------------------------------------------

    suspend fun saveAttachmentFromFile(
        source: Path,
        type: AttachmentType,
        durationSec: Int = 0,
    ): NoteAttachment = withContext(Dispatchers.IO) {
        require(Files.isRegularFile(source)) { "Attachment source file does not exist: $source" }
        val attachmentsDir = vaultDir.resolve(ATTACHMENTS_DIR_NAME)
        Files.createDirectories(attachmentsDir)

        val id = UUID.randomUUID().toString()
        val originalName = source.fileName?.toString()?.takeIf { it.isNotBlank() } ?: "attachment"
        val safeName = sanitizeFilename(originalName)
        val fileName = "${id}_${safeName}"
        val target = attachmentsDir.resolve(fileName)
        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING)

        NoteAttachment(
            id = id,
            type = type,
            name = originalName,
            // Store vault-relative path so attachments remain 100% portable across USB drive letters & PCs
            uri = "$ATTACHMENTS_DIR_NAME/$fileName",
            sizeBytes = Files.size(target),
            durationSec = durationSec.coerceAtLeast(0),
            createdAtMs = System.currentTimeMillis(),
        )
    }

    // -------------------------------------------------------------------------
    // Backup Bundle Export & Atomic Replace (for Task 4)
    // -------------------------------------------------------------------------

    suspend fun replaceAllFromBackup(bundle: MoriyumiBackupBundle) = writeMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureOpen()
            val folderRecords = bundle.folders.map { FolderRecord(it.id, it.name, it.colorHex, it.createdAtMs) }
            val tagRecords = bundle.tags.map { TagRecord(it.id, it.name, it.colorHex) }
            val planetRecords = bundle.customPlanets.map { it.toRecord() }

            db.withTransaction {
                val existingNotesById = db.queryAllNotes().associateBy { it.id }
                val existingDiagramsById = db.queryAllDiagrams().associateBy { it.id }.toMutableMap()
                val existingInkById = db.queryAllInkNotebooks().associateBy { it.id }.toMutableMap()
                val diagramRecordsById = LinkedHashMap<String, DiagramRecord>()
                for (incoming in bundle.diagrams) {
                    val existing = existingDiagramsById[incoming.id]
                    // Preserve strictly newer local diagrams; equal or newer incoming timestamps win idempotently.
                    if (existing != null && existing.updatedAtMs > incoming.updatedAtMs) {
                        continue
                    }
                    val rec = incoming.toRecord()
                    existingDiagramsById[incoming.id] = rec
                    diagramRecordsById[incoming.id] = rec
                }
                val diagramRecords = diagramRecordsById.values.toList()

                val inkRecordsById = LinkedHashMap<String, InkNotebookRecord>()
                for (incoming in bundle.inkNotebooks) {
                    val existing = existingInkById[incoming.id]
                    // Preserve strictly newer local ink notebooks; equal or newer incoming timestamps win idempotently.
                    if (existing != null && existing.updatedAtMs > incoming.updatedAtMs) {
                        continue
                    }
                    val rec = incoming.toRecord()
                    existingInkById[incoming.id] = rec
                    inkRecordsById[incoming.id] = rec
                }
                val inkRecords = inkRecordsById.values.toList()
                val protectedSecretIds = existingNotesById.values
                    .filter { it.isSecretLocked }
                    .map { it.id }
                    .toMutableSet()
                val nowMs = System.currentTimeMillis()
                val noteRecordsToUpsert = mutableListOf<NoteRecord>()
                val preOverwriteSnapshots = mutableListOf<NoteSnapshotRecord>()

                for (incoming in bundle.notes) {
                    if (incoming.isSecretLocked) protectedSecretIds += incoming.id
                    val existing = existingNotesById[incoming.id]

                    // 1. Never downgrade an existing secret-locked local note to plaintext
                    if (existing != null && existing.isSecretLocked && !incoming.isSecretLocked) {
                        continue
                    }
                    // 2. Never overwrite an existing local note with an unavailable locked stub
                    if (existing != null && incoming.isLockedContentUnavailable) {
                        continue
                    }
                    // 3. Never overwrite strictly newer local edits with an older backup copy
                    if (existing != null && existing.updatedAtMs > incoming.updatedAtMs) {
                        continue
                    }
                    // 4. Preserve a pre-overwrite snapshot when replacing a non-secret note whose content changed
                    if (existing != null && !existing.isSecretLocked && !incoming.isSecretLocked &&
                        (existing.title != incoming.title || existing.content != incoming.content)
                    ) {
                        preOverwriteSnapshots += NoteSnapshotRecord(
                            id = UUID.randomUUID().toString(),
                            noteId = existing.id,
                            title = existing.title,
                            content = existing.content.take(MAX_SNAPSHOT_CHARS),
                            savedAtMs = nowMs,
                        )
                    }

                    val record = if (incoming.isSecretLocked) {
                        val normalized = if (incoming.isLockedContentUnavailable) {
                            incoming.copy(
                                title = "",
                                content = "",
                                checklistItems = emptyList(),
                                attachments = emptyList(),
                            )
                        } else {
                            incoming
                        }
                        encryptNoteToRecord(normalized)
                    } else {
                        incoming.toPlainRecord()
                    }
                    noteRecordsToUpsert += record
                }

                // SEC-03: never import flashcards or plaintext snapshots belonging to secret-locked notes
                val flashcardRecords = bundle.flashcards
                    .filterNot { it.noteId in protectedSecretIds }
                    .map { it.toRecord() }
                val snapshotRecords = bundle.snapshots
                    .filterNot { it.noteId in protectedSecretIds }
                    .map { NoteSnapshotRecord(it.id, it.noteId, it.title, it.content, it.savedAtMs) }

                val curGam = loadGamificationSync()
                val gam = sanitizeGamification(bundle.gamification)
                val mergedHistory = LinkedHashMap<String, Int>(curGam.dailyWordsHistory)
                gam.dailyWordsHistory.forEach { (k, v) -> mergedHistory[k] = maxOf(mergedHistory[k] ?: 0, v) }
                val prunedHistory = if (mergedHistory.size > 120) {
                    mergedHistory.entries.sortedBy { it.key }.takeLast(120).associate { it.key to it.value }
                } else {
                    mergedHistory
                }
                val incomingHasActivity = gam.totalXp > 0 || gam.totalWords > 0 || gam.unlockedStickerIds.isNotEmpty() || gam.dailyWordsHistory.isNotEmpty()
                val mergedDailyDate = maxOf(curGam.dailyWordsDate, gam.dailyWordsDate)
                val mergedDailyToday = when {
                    mergedDailyDate.isEmpty() -> maxOf(curGam.dailyWordsToday, gam.dailyWordsToday)
                    curGam.dailyWordsDate == mergedDailyDate && gam.dailyWordsDate == mergedDailyDate ->
                        maxOf(curGam.dailyWordsToday, gam.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
                    gam.dailyWordsDate == mergedDailyDate ->
                        maxOf(gam.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
                    else ->
                        maxOf(curGam.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
                }
                val mergedGamification = sanitizeGamification(
                    curGam.copy(
                        totalXp = maxOf(curGam.totalXp, gam.totalXp),
                        totalWords = maxOf(curGam.totalWords, gam.totalWords),
                        currentStreak = maxOf(curGam.currentStreak, gam.currentStreak),
                        longestStreak = maxOf(curGam.longestStreak, gam.longestStreak),
                        lastActiveDate = maxOf(curGam.lastActiveDate, gam.lastActiveDate),
                        unlockedStickerIds = (curGam.unlockedStickerIds + gam.unlockedStickerIds).distinct(),
                        completedTreeIds = (curGam.completedTreeIds + gam.completedTreeIds).distinct(),
                        unlockedMilestones = (curGam.unlockedMilestones + gam.unlockedMilestones).distinct(),
                        dailyWordsHistory = prunedHistory,
                        dailyWordsDate = mergedDailyDate,
                        dailyWordsToday = mergedDailyToday,
                        dailyWordGoal = if (incomingHasActivity && gam.dailyWordGoal > 0) gam.dailyWordGoal else curGam.dailyWordGoal,
                        autoIncreaseGoalEnabled = if (incomingHasActivity) gam.autoIncreaseGoalEnabled else curGam.autoIncreaseGoalEnabled,
                        goalIncreaseStep = if (incomingHasActivity && gam.goalIncreaseStep > 0) gam.goalIncreaseStep else curGam.goalIncreaseStep,
                        goalIncreaseEveryDays = if (incomingHasActivity && gam.goalIncreaseEveryDays > 0) gam.goalIncreaseEveryDays else curGam.goalIncreaseEveryDays,
                        dailyGoalStreak = maxOf(curGam.dailyGoalStreak, gam.dailyGoalStreak),
                        longestDailyGoalStreak = maxOf(curGam.longestDailyGoalStreak, gam.longestDailyGoalStreak),
                        dailyGoalLastMetDate = maxOf(curGam.dailyGoalLastMetDate, gam.dailyGoalLastMetDate),
                        totalGoalDaysCompleted = maxOf(curGam.totalGoalDaysCompleted, gam.totalGoalDaysCompleted),
                    ),
                )

                val curAuthor = loadAuthorStudioSync()
                val incAuthor = bundle.authorStudio
                val mergedBooks = LinkedHashMap<String, com.moryjin.moriyumi.core.model.BookProjectRecord>().apply {
                    curAuthor.books.forEach { put(it.id, it) }
                    incAuthor.books.forEach { put(it.id, it) }
                }.values.toList()
                val mergedEntities = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryBibleEntity>().apply {
                    curAuthor.entities.forEach { put(it.id, it) }
                    incAuthor.entities.forEach { put(it.id, it) }
                }.values.toList()
                val mergedRelations = LinkedHashMap<String, com.moryjin.moriyumi.core.model.CharacterRelationEdge>().apply {
                    curAuthor.relations.forEach { put(it.id, it) }
                    incAuthor.relations.forEach { put(it.id, it) }
                }.values.toList()
                val mergedTimeline = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryTimelineEvent>().apply {
                    curAuthor.timelineEvents.forEach { put(it.id, it) }
                    incAuthor.timelineEvents.forEach { put(it.id, it) }
                }.values.toList()
                val mergedPins = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryMapPin>().apply {
                    curAuthor.mapPins.forEach { put(it.id, it) }
                    incAuthor.mapPins.forEach { put(it.id, it) }
                }.values.toList()
                val mergedComments = LinkedHashMap(curAuthor.reviewCommentsByBookId).apply {
                    incAuthor.reviewCommentsByBookId.forEach { (bookId, comments) ->
                        val existingComments = get(bookId).orEmpty()
                        val byId = LinkedHashMap<String, com.moryjin.moriyumi.core.model.EditorialReviewComment>()
                        existingComments.forEach { byId[it.id] = it }
                        comments.forEach { byId[it.id] = it }
                        put(bookId, byId.values.toList())
                    }
                }
                val mergedAuthorStudio = curAuthor.copy(
                    books = mergedBooks,
                    entities = mergedEntities,
                    relations = mergedRelations,
                    timelineEvents = mergedTimeline,
                    mapPins = mergedPins,
                    reviewCommentsByBookId = mergedComments,
                )

                // Safe non-destructive merge-by-ID: preserves local-only data and newer local edits
                db.upsertFolders(folderRecords)
                db.upsertTags(tagRecords)
                db.upsertNotes(noteRecordsToUpsert)
                db.upsertDiagrams(diagramRecords)
                db.upsertInkNotebooks(inkRecords)
                db.upsertFlashcards(flashcardRecords)
                db.upsertSnapshots(snapshotRecords + preOverwriteSnapshots)
                db.upsertCustomPlanets(planetRecords)
                db.putMeta(META_GAMIFICATION, json.encodeToString(mergedGamification))
                db.putMeta(META_AUTHOR_STUDIO, json.encodeToString(mergedAuthorStudio))
            }
            refreshAllFlowsSync()
        }
    }

    suspend fun exportBackupBundle(unlockSecrets: Boolean = true): MoriyumiBackupBundle = withContext(Dispatchers.IO) {
        ensureOpen()
        db.withTransaction {
            val allNotes = db.queryAllNotes().map { recordToNote(it, unlockSecret = unlockSecrets) }
            val secretIds = allNotes.filter { it.isSecretLocked }.map { it.id }.toSet()
            val allFolders = db.queryAllFolders().map { it.toModel() }
            val allTags = db.queryAllTags().map { it.toModel() }
            val allDiagrams = db.queryAllDiagrams().map { it.toModel() }
            val allInk = db.queryAllInkNotebooks().map { it.toModel() }
            val allFlashcards = db.queryAllFlashcards().map { it.toModel() }.filterNot { it.noteId in secretIds }
            val allSnapshots = db.queryAllSnapshots()
                .filterNot { it.noteId in secretIds }
                .map { NoteSnapshot(it.id, it.noteId, it.title, it.content, it.savedAtMs) }
            val allPlanets = db.queryAllCustomPlanets().map { it.toModel() }
            val currentGamification = loadGamificationSync()
            val currentAuthorStudio = loadAuthorStudioSync()

            MoriyumiBackupBundle(
                version = 7,
                exportedAtMs = System.currentTimeMillis(),
                notes = allNotes,
                folders = allFolders,
                tags = allTags,
                diagrams = allDiagrams,
                inkNotebooks = allInk,
                flashcards = allFlashcards,
                customPlanets = allPlanets,
                gamification = currentGamification,
                authorStudio = currentAuthorStudio,
                snapshots = allSnapshots,
            )
        }
    }

    override fun close() {
        val shouldCloseDb = synchronized(keyLock) {
            if (closed) return
            closed = true
            MoriyumiSecurityEngine.wipe(secretNoteKey)
            true
        }
        if (shouldCloseDb) {
            db.close()
        }
    }

    private fun ensureOpen() {
        synchronized(keyLock) {
            check(!closed) { "Repository is closed" }
        }
    }

    // -------------------------------------------------------------------------
    // SEC-03 Encryption / Decryption (AES-256-GCM, AAD = "VAELITH-SEC03-V1:<noteId>")
    // -------------------------------------------------------------------------

    private fun prepareNoteRecordForWrite(note: NoteItem): NoteRecord? {
        if (note.isLockedContentUnavailable && !note.isSecretLocked) {
            throw IllegalStateException(
                "Cannot clear secret lock on note '${note.id}' while content is locked/unavailable; unlock secret note first",
            )
        }
        if (!note.isSecretLocked) {
            return note.toPlainRecord()
        }
        if (note.isLockedContentUnavailable) {
            val existing = db.getNoteById(note.id)
            if (existing != null && existing.encryptionVersion >= 1 && !existing.encryptedPayload.isNullOrBlank()) {
                return note.toPlainRecord().copy(
                    title = "",
                    content = "",
                    checklistJson = "[]",
                    attachmentsJson = "[]",
                    cachedWordCount = 0,
                    cachedExcerpt = "",
                    cachedWikiLinksCount = 0,
                    cachedInlineTagsJson = "[]",
                    cachedChecklistDone = 0,
                    cachedChecklistTotal = 0,
                    encryptedPayload = existing.encryptedPayload,
                    encryptionVersion = existing.encryptionVersion,
                )
            }
            // Concurrently deleted while locked — do NOT resurrect as an empty secret note
            return null
        }
        return encryptNoteToRecord(note)
    }

    private fun encryptNoteToRecord(note: NoteItem): NoteRecord {
        val payload = SecretNotePayload(
            title = note.title,
            content = note.content,
            checklistJson = json.encodeToString(note.checklistItems),
            attachmentsJson = json.encodeToString(note.attachments),
        )
        val payloadJson = json.encodeToString(payload)
        val envelope = encryptSec03Payload(note.id, payloadJson)
        return note.toPlainRecord().copy(
            title = "",
            content = "",
            checklistJson = "[]",
            attachmentsJson = "[]",
            cachedWordCount = 0,
            cachedExcerpt = "",
            cachedWikiLinksCount = 0,
            cachedInlineTagsJson = "[]",
            cachedChecklistDone = 0,
            cachedChecklistTotal = 0,
            encryptedPayload = envelope,
            encryptionVersion = 1,
        )
    }

    private fun encryptSec03Payload(noteId: String, payloadJson: String): String {
        require(noteId.isNotBlank()) { "noteId must not be blank" }
        val iv = MoriyumiSecurityEngine.generateRandomKeyBytes(GCM_IV_BYTES)
        val aadBytes = "$SEC03_PREFIX:$noteId".toByteArray(Charsets.UTF_8)
        val plaintextBytes = payloadJson.toByteArray(Charsets.UTF_8)
        val ciphertext = synchronized(keyLock) {
            check(!closed) { "Repository is closed" }
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(secretNoteKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aadBytes)
            cipher.doFinal(plaintextBytes)
        }
        return "$SEC03_PREFIX:${iv.toHex()}:${ciphertext.toHex()}"
    }

    private fun decryptSec03Payload(noteId: String, envelope: String): SecretNotePayload {
        val parts = envelope.trim().split(":")
        require(parts.size == 3 && parts[0] == SEC03_PREFIX) { "Invalid SEC-03 payload envelope" }
        val iv = parts[1].hexToBytes()
        require(iv.size == GCM_IV_BYTES) { "Invalid SEC-03 IV length" }
        val ciphertext = parts[2].hexToBytes()
        require(ciphertext.size >= GCM_MIN_CIPHERTEXT_BYTES) { "Corrupted SEC-03 ciphertext" }

        val aadBytes = "$SEC03_PREFIX:$noteId".toByteArray(Charsets.UTF_8)
        val plaintextBytes = synchronized(keyLock) {
            check(!closed) { "Repository is closed" }
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(secretNoteKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aadBytes)
            cipher.doFinal(ciphertext)
        }
        return json.decodeFromString<SecretNotePayload>(String(plaintextBytes, Charsets.UTF_8))
    }

    private fun recordToNote(record: NoteRecord, unlockSecret: Boolean): NoteItem {
        val base = record.toModel()
        if (!record.isSecretLocked || !unlockSecret) {
            return base
        }
        return if (record.encryptionVersion >= 1 && !record.encryptedPayload.isNullOrBlank()) {
            val payload = decryptSec03Payload(record.id, record.encryptedPayload)
            val checklist = runCatching {
                json.decodeFromString<List<ChecklistItem>>(payload.checklistJson)
            }.getOrDefault(emptyList())
            val attachments = runCatching {
                json.decodeFromString<List<NoteAttachment>>(payload.attachmentsJson)
            }.getOrDefault(emptyList())
            base.copy(
                title = payload.title,
                content = payload.content,
                checklistItems = checklist,
                attachments = attachments,
                isLockedContentUnavailable = false,
            )
        } else {
            base.copy(isLockedContentUnavailable = false)
        }
    }

    // -------------------------------------------------------------------------
    // StateFlow Refresh & Model Mappers
    // -------------------------------------------------------------------------

    private fun refreshAllFlowsSync() {
        refreshNotesSync()
        _folders.value = db.queryAllFolders().map { it.toModel() }
        _tags.value = db.queryAllTags().map { it.toModel() }
        _diagrams.value = db.queryAllDiagrams().map { it.toModel() }
        _inkNotebooks.value = db.queryAllInkNotebooks().map { it.toModel() }
        _flashcards.value = db.queryAllFlashcards().map { it.toModel() }
        _customPlanets.value = db.queryAllCustomPlanets().map { it.toModel() }
        _gamification.value = loadGamificationSync()
        _settings.value = loadSettingsSync()
        _authorStudio.value = loadAuthorStudioSync()
    }

    private fun refreshNotesSync() {
        _activeSummaries.value = db.queryActiveSummaries().map { it.toModel() }
        _trashedNotes.value = db.queryTrashedNotes().map { it.toModel() }
    }

    private fun loadGamificationSync(): GamificationState {
        val raw = db.getMeta(META_GAMIFICATION) ?: return GamificationState()
        return runCatching { sanitizeGamification(json.decodeFromString<GamificationState>(raw)) }
            .getOrDefault(GamificationState())
    }

    private fun loadSettingsSync(): DesktopAppSettings {
        val raw = db.getMeta(META_SETTINGS) ?: return DesktopAppSettings()
        return runCatching { sanitizeSettings(json.decodeFromString<DesktopAppSettings>(raw)) }
            .getOrDefault(DesktopAppSettings())
    }

    private fun loadAuthorStudioSync(): AuthorStudioWorkspace {
        val raw = db.getMeta(META_AUTHOR_STUDIO) ?: return AuthorStudioWorkspace()
        return runCatching { json.decodeFromString<AuthorStudioWorkspace>(raw) }
            .getOrDefault(AuthorStudioWorkspace())
    }

    private fun sanitizeGamification(g: GamificationState): GamificationState = g.copy(
        dailyWordGoal = g.dailyWordGoal.coerceIn(50, 20_000),
        goalIncreaseStep = g.goalIncreaseStep.coerceIn(10, 2_000),
        goalIncreaseEveryDays = g.goalIncreaseEveryDays.coerceIn(1, 90),
        dailyWordsToday = g.dailyWordsToday.coerceAtLeast(0),
        dailyGoalStreak = g.dailyGoalStreak.coerceAtLeast(0),
        longestDailyGoalStreak = g.longestDailyGoalStreak.coerceAtLeast(0),
        totalGoalDaysCompleted = g.totalGoalDaysCompleted.coerceAtLeast(0),
        unseenAchievementsCount = g.unseenAchievementsCount.coerceAtLeast(0),
        completedTreeIds = g.completedTreeIds.distinct(),
        unlockedMilestones = g.unlockedMilestones.distinct(),
    )

    private fun sanitizeSettings(s: DesktopAppSettings): DesktopAppSettings = s.copy(
        fontSizeSp = s.fontSizeSp.coerceIn(12f, 32f),
        uiScale = s.uiScale.coerceIn(0.75f, 1.40f),
        vaultName = s.vaultName.trim().ifBlank { "خزنة فاليث" },
        autoLockMinutes = s.autoLockMinutes.coerceIn(0, 120),
        focusCustomReturnMessage = s.focusCustomReturnMessage.take(240),
        defaultFocusMinutes = s.defaultFocusMinutes.coerceIn(1, 180),
        ambientVolume = s.ambientVolume.coerceIn(0f, 1f),
        writingTextAlign = WritingTextAlign.fromStored(s.writingTextAlign).name,
        windowsBackdropMode = s.windowsBackdropMode.takeIf {
            it in setOf("MICA", "MICA_ALT", "ACRYLIC", "SOLID")
        } ?: "MICA",
    )

    private fun NoteSummaryRecord.toModel(): NoteSummary = NoteSummary(
        id = id,
        title = title,
        excerpt = excerpt,
        cachedWordCount = cachedWordCount,
        charCount = charCount,
        folderId = folderId,
        isFavorite = isFavorite,
        isPinned = isPinned,
        timeSpentSec = timeSpentSec,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        treeId = treeId,
        parentNoteId = parentNoteId,
        treeNodeImageUri = treeNodeImageUri,
        colorHex = colorHex,
        noteKind = runCatching { NoteKind.valueOf(noteKind) }.getOrDefault(NoteKind.TEXT),
        moodEmoji = moodEmoji,
        kanbanStatus = runCatching { KanbanStatus.valueOf(kanbanStatus) }.getOrDefault(KanbanStatus.IDEA),
        reminderAtMs = reminderAtMs,
        isStatusBarPinned = isStatusBarPinned,
        calendarDateKey = calendarDateKey,
        planetId = planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
        moonId = moonId,
        countryCode = countryCode,
        isSecretLocked = isSecretLocked,
        timeCapsuleUnlockAtMs = timeCapsuleUnlockAtMs,
        cachedLinkCount = cachedWikiLinksCount,
        cachedInlineTags = runCatching { json.decodeFromString<List<String>>(cachedInlineTagsJson) }
            .getOrDefault(emptyList()),
        cachedChecklistDone = cachedChecklistDone,
        cachedChecklistTotal = cachedChecklistTotal,
        tagIds = runCatching { json.decodeFromString<List<String>>(tagIdsJson) }.getOrDefault(emptyList()),
    )

    private fun NoteRecord.toModel(): NoteItem = NoteItem(
        id = id,
        title = title,
        content = content,
        folderId = folderId,
        tagIds = runCatching { json.decodeFromString<List<String>>(tagIdsJson) }.getOrDefault(emptyList()),
        isFavorite = isFavorite,
        isPinned = isPinned,
        isTrashed = isTrashed,
        trashedAtMs = trashedAtMs,
        timeSpentSec = timeSpentSec,
        attachments = runCatching { json.decodeFromString<List<NoteAttachment>>(attachmentsJson) }
            .getOrDefault(emptyList()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
        treeId = treeId,
        parentNoteId = parentNoteId,
        treeWordGoal = treeWordGoal,
        treeVisualStyle = treeVisualStyle,
        treeNodeSlot = treeNodeSlot,
        treeNodePosX = treeNodePosX,
        treeNodePosY = treeNodePosY,
        treeNodeImageUri = treeNodeImageUri,
        colorHex = colorHex,
        noteKind = runCatching { NoteKind.valueOf(noteKind) }.getOrDefault(NoteKind.TEXT),
        checklistItems = runCatching { json.decodeFromString<List<ChecklistItem>>(checklistJson) }
            .getOrDefault(emptyList()),
        moodEmoji = moodEmoji,
        kanbanStatus = runCatching { KanbanStatus.valueOf(kanbanStatus) }.getOrDefault(KanbanStatus.IDEA),
        reminderAtMs = reminderAtMs,
        reminderRepeat = runCatching { ReminderRepeat.valueOf(reminderRepeat) }.getOrDefault(ReminderRepeat.NONE),
        isStatusBarPinned = isStatusBarPinned,
        calendarDateKey = calendarDateKey,
        planetId = planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
        moonId = moonId,
        countryCode = countryCode,
        geoLat = geoLat,
        geoLon = geoLon,
        isSecretLocked = isSecretLocked,
        timeCapsuleUnlockAtMs = timeCapsuleUnlockAtMs,
        sourcePdfUri = sourcePdfUri,
        sourcePdfPage = sourcePdfPage,
        isLockedContentUnavailable = isSecretLocked && encryptionVersion >= 1 && !encryptedPayload.isNullOrBlank(),
    )

    private fun NoteItem.toPlainRecord(): NoteRecord {
        val sampleForMeta = if (content.length > 60_000) content.substring(0, 60_000) else content
        val linkCount = if (isSecretLocked) 0 else WIKI_LINK_REGEX.findAll(sampleForMeta).count()
        val inlineTags = if (isSecretLocked) {
            emptyList()
        } else {
            INLINE_TAG_REGEX.findAll(sampleForMeta)
                .map { it.groupValues[1] }
                .distinct()
                .take(24)
                .toList()
        }
        val excerptText = if (isSecretLocked) {
            ""
        } else {
            com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(content)
                .take(240)
                .replace('\n', ' ')
                .trim()
        }
        val chkTotal = if (isSecretLocked) 0 else checklistItems.size
        val chkDone = if (isSecretLocked) 0 else checklistItems.count { it.isDone }
        val words = if (isSecretLocked || isLockedContentUnavailable) 0 else countWords("$title $content")

        return NoteRecord(
            id = id,
            title = title,
            content = content,
            folderId = folderId,
            tagIdsJson = json.encodeToString(tagIds),
            isFavorite = isFavorite,
            isPinned = isPinned,
            isTrashed = isTrashed,
            trashedAtMs = trashedAtMs,
            timeSpentSec = timeSpentSec,
            attachmentsJson = json.encodeToString(attachments),
            createdAtMs = createdAtMs,
            updatedAtMs = updatedAtMs,
            cachedWordCount = words,
            treeId = treeId,
            parentNoteId = parentNoteId,
            treeWordGoal = treeWordGoal,
            treeVisualStyle = treeVisualStyle,
            treeNodeSlot = treeNodeSlot,
            treeNodePosX = treeNodePosX,
            treeNodePosY = treeNodePosY,
            treeNodeImageUri = treeNodeImageUri,
            colorHex = colorHex,
            noteKind = noteKind.name,
            checklistJson = json.encodeToString(checklistItems),
            moodEmoji = moodEmoji,
            kanbanStatus = kanbanStatus.name,
            reminderAtMs = reminderAtMs,
            reminderRepeat = reminderRepeat.name,
            isStatusBarPinned = isStatusBarPinned,
            calendarDateKey = calendarDateKey,
            planetId = planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
            moonId = moonId,
            countryCode = countryCode,
            geoLat = geoLat,
            geoLon = geoLon,
            isSecretLocked = isSecretLocked,
            timeCapsuleUnlockAtMs = timeCapsuleUnlockAtMs,
            sourcePdfUri = sourcePdfUri,
            sourcePdfPage = sourcePdfPage,
            encryptedPayload = null,
            encryptionVersion = 0,
            cachedExcerpt = excerptText,
            cachedWikiLinksCount = linkCount,
            cachedInlineTagsJson = json.encodeToString(inlineTags),
            cachedChecklistDone = chkDone,
            cachedChecklistTotal = chkTotal,
        )
    }

    private fun FolderRecord.toModel() = FolderItem(id, name, colorHex, createdAtMs)
    private fun TagRecord.toModel() = TagItem(id, name, colorHex)
    private fun NoteSnapshotRecord.toModel() = NoteSnapshot(id, noteId, title, content, savedAtMs)

    private fun DiagramRecord.toModel() = DiagramDocument(
        id = id,
        title = title,
        nodes = runCatching { json.decodeFromString<List<DiagramNode>>(nodesJson) }.getOrDefault(emptyList()),
        edges = runCatching { json.decodeFromString<List<DiagramEdge>>(edgesJson) }.getOrDefault(emptyList()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun DiagramDocument.toRecord() = DiagramRecord(
        id = id,
        title = title,
        nodesJson = json.encodeToString(nodes),
        edgesJson = json.encodeToString(edges),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun InkNotebookRecord.toModel() = InkNotebook(
        id = id,
        title = title,
        linkedNoteId = linkedNoteId,
        sourcePdfUri = sourcePdfUri,
        paperTemplate = runCatching { PaperTemplate.valueOf(paperTemplate) }.getOrDefault(PaperTemplate.RULED),
        coverColorHex = coverColorHex,
        pages = runCatching { json.decodeFromString<List<InkPage>>(pagesJson) }
            .getOrDefault(listOf(InkPage(0)))
            .ifEmpty { listOf(InkPage(0)) },
        penPresets = runCatching { json.decodeFromString<List<PenPreset>>(penPresetsJson) }
            .getOrDefault(DefaultPenCase.PRESETS)
            .ifEmpty { DefaultPenCase.PRESETS },
        lastPageIndex = lastPageIndex.coerceAtLeast(0),
        bookmarkedPages = runCatching { json.decodeFromString<List<Int>>(bookmarkedPagesJson) }
            .getOrDefault(emptyList()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun InkNotebook.toRecord() = InkNotebookRecord(
        id = id,
        title = title,
        linkedNoteId = linkedNoteId,
        sourcePdfUri = sourcePdfUri,
        paperTemplate = paperTemplate.name,
        coverColorHex = coverColorHex,
        pagesJson = json.encodeToString(pages),
        penPresetsJson = json.encodeToString(penPresets),
        lastPageIndex = lastPageIndex.coerceAtLeast(0),
        bookmarkedPagesJson = json.encodeToString(bookmarkedPages.distinct().sorted()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun FlashcardRecord.toModel() = FlashcardItem(
        id = id,
        noteId = noteId,
        front = front,
        back = back,
        repetitions = repetitions,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        nextReviewAtMs = nextReviewAtMs,
        lastReviewedAtMs = lastReviewedAtMs,
        createdAtMs = createdAtMs,
    )

    private fun FlashcardItem.toRecord() = FlashcardRecord(
        id = id,
        noteId = noteId,
        front = front,
        back = back,
        repetitions = repetitions,
        intervalDays = intervalDays,
        easeFactor = easeFactor,
        nextReviewAtMs = nextReviewAtMs,
        lastReviewedAtMs = lastReviewedAtMs,
        createdAtMs = createdAtMs,
    )

    private fun CustomPlanetDbRecord.toModel() = CustomPlanetRecord(
        id = id,
        nameAr = nameAr,
        subtitleAr = subtitleAr,
        primaryColorHex = primaryColorHex,
        accentColorHex = accentColorHex,
        atmosphereHex = atmosphereHex,
        radiusScale = radiusScale.coerceIn(0.5f, 2.2f),
        orbitDistance = orbitDistance.coerceIn(0.28f, 1.55f),
        eccentricity = eccentricity.coerceIn(0f, 0.22f),
        hasRings = hasRings,
        moons = runCatching { json.decodeFromString<List<SolarMoonDef>>(moonsJson) }.getOrDefault(emptyList()),
        isOverrideForDefault = isOverrideForDefault,
        createdAtMs = createdAtMs,
    )

    private fun CustomPlanetRecord.toRecord() = CustomPlanetDbRecord(
        id = id,
        nameAr = nameAr,
        subtitleAr = subtitleAr,
        primaryColorHex = primaryColorHex,
        accentColorHex = accentColorHex,
        atmosphereHex = atmosphereHex,
        radiusScale = radiusScale.coerceIn(0.5f, 2.2f),
        orbitDistance = orbitDistance.coerceIn(0.28f, 1.55f),
        eccentricity = eccentricity.coerceIn(0f, 0.22f),
        hasRings = hasRings,
        moonsJson = json.encodeToString(moons),
        isOverrideForDefault = isOverrideForDefault,
        createdAtMs = createdAtMs,
    )

    private fun sanitizeFilename(raw: String): String {
        val cleaned = raw
            .replace(UNSAFE_FILENAME_CHARS, "_")
            .trim()
            .trim('.')
            .take(80)
        return cleaned.ifBlank { "attachment" }
    }

    companion object {
        private const val SECRET_KEY_BYTES = 32
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_MIN_CIPHERTEXT_BYTES = 16
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val SEC03_PREFIX = "VAELITH-SEC03-V1"

        private const val MAX_SNAPSHOTS_PER_NOTE = 10
        private const val MAX_SNAPSHOT_CHARS = 250_000
        private const val ATTACHMENTS_DIR_NAME = "attachments"

        private const val META_GAMIFICATION = "gamification_state"
        private const val META_SETTINGS = "desktop_app_settings"
        private const val META_AUTHOR_STUDIO = "author_studio_workspace"

        private val WIKI_LINK_REGEX = Regex("\\[\\[([^\\[\\]]+)]]")
        private val INLINE_TAG_REGEX = Regex("(?:^|\\s)#([\\p{L}\\p{N}_\\-]{1,40})")
        private val UNSAFE_FILENAME_CHARS = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]+")
    }
}
