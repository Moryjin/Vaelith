package com.moryjin.vaelith.desktop.state

import com.moryjin.moriyumi.core.data.BookCompilerEngine
import com.moryjin.moriyumi.core.data.ChecklistEngine
import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.WritingTextAlign
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.data.ProjectFindReplaceEngine
import com.moryjin.moriyumi.core.data.TransclusionResolver
import com.moryjin.vaelith.desktop.media.DesktopAchievementSoundPlayer
import com.moryjin.vaelith.desktop.storage.DesktopMarkdownMirrorService
import com.moryjin.vaelith.desktop.storage.DesktopVaultRepository
import com.moryjin.vaelith.desktop.storage.VaelithBackupService
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.storage.isLocalAttachmentAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

data class NotesFilterState(
    val query: String = "",
    val folderId: String? = null,
    val tagId: String? = null,
    val colorHex: String? = null,
    val moodEmoji: String? = null,
    val onlyFavorites: Boolean = false,
    val noteKind: NoteKind? = null,
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() ||
            folderId != null ||
            tagId != null ||
            colorHex != null ||
            moodEmoji != null ||
            onlyFavorites ||
            noteKind != null
}

data class NoteEditorSession(
    val note: NoteItem,
    val isDirty: Boolean = false,
    val saveStatusText: String = "محفوظ تلقائياً",
    val splitPreview: Boolean = false,
    val zenMode: Boolean = false,
    val isTimeCapsuleLocked: Boolean = false,
    val snapshots: List<NoteSnapshot> = emptyList(),
    val backlinks: List<NoteSummary> = emptyList(),
)

data class ActivePdfDocument(
    val path: Path,
    val confinedUri: String,
    val displayName: String,
    val pageCount: Int,
)

/**
 * Central reactive controller coordinating Notes Studio filtering, debounced auto-save,
 * checklists, snapshots, SEC-03 secret locking, time capsules, attachment relinking,
 * Book Compiler, and workspace tab synchronization.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DesktopVaultController(
    val repo: DesktopVaultRepository,
    val backupService: VaelithBackupService,
    val mirrorService: DesktopMarkdownMirrorService,
    val tabs: TabsCoordinator,
    val storageMode: VaultStorageMode,
    val scope: CoroutineScope,
    private val nowProvider: () -> Long = System::currentTimeMillis,
    private val searchDebounceMs: Long = 160L,
    private val autoSaveDebounceMs: Long = AUTO_SAVE_DEBOUNCE_MS,
) {
    private val _filterState = MutableStateFlow(NotesFilterState())
    val filterState: StateFlow<NotesFilterState> = _filterState.asStateFlow()

    private val _filteredSummaries = MutableStateFlow<List<NoteSummary>>(repo.activeSummaries.value)
    val filteredSummaries: StateFlow<List<NoteSummary>> = _filteredSummaries.asStateFlow()

    private val _activeEditor = MutableStateFlow<NoteEditorSession?>(null)
    val activeEditor: StateFlow<NoteEditorSession?> = _activeEditor.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isInspectorVisible = MutableStateFlow(repo.settings.value.inspectorVisible)
    val isInspectorVisible: StateFlow<Boolean> = _isInspectorVisible.asStateFlow()

    private val _pendingMoriImportPath = MutableStateFlow<Path?>(null)
    val pendingMoriImportPath: StateFlow<Path?> = _pendingMoriImportPath.asStateFlow()

    private val _activePdf = MutableStateFlow<ActivePdfDocument?>(null)
    val activePdf: StateFlow<ActivePdfDocument?> = _activePdf.asStateFlow()

    private val saveMutex = Mutex()
    private val autoSaveJobRef = AtomicReference<Job?>(null)
    private val statusClearJobRef = AtomicReference<Job?>(null)
    private val lastSavedWordCountByNoteId = ConcurrentHashMap<String, Int>()
    private val achievementSoundPlayer = DesktopAchievementSoundPlayer()

    fun close() {
        cancelAutoSave()
        statusClearJobRef.getAndSet(null)?.cancel()
        runCatching { achievementSoundPlayer.close() }
    }

    init {
        scope.launch {
            combine(repo.activeSummaries, _filterState) { summaries, filter ->
                summaries to filter
            }.collectLatest { (summaries, filter) ->
                val trimmedQuery = filter.query.trim()
                val matchedIds: Set<String>? = if (trimmedQuery.isNotEmpty()) {
                    if (searchDebounceMs > 0L) {
                        delay(searchDebounceMs)
                    }
                    runCatching { repo.searchActiveNoteIds(trimmedQuery).toSet() }
                        .getOrDefault(emptySet())
                } else {
                    null
                }
                _filteredSummaries.value = applyFilters(summaries, filter, matchedIds)
            }
        }
    }

    // -------------------------------------------------------------------------
    // Filters & Layout Controls
    // -------------------------------------------------------------------------

    fun updateFilter(transform: (NotesFilterState) -> NotesFilterState) {
        _filterState.update(transform)
    }

    fun setSearchQuery(query: String) {
        _filterState.update { it.copy(query = query) }
    }

    fun setFolderFilter(folderId: String?) {
        _filterState.update { it.copy(folderId = folderId) }
    }

    fun setTagFilter(tagId: String?) {
        _filterState.update { it.copy(tagId = tagId) }
    }

    fun setColorFilter(colorHex: String?) {
        _filterState.update { it.copy(colorHex = colorHex) }
    }

    fun setMoodFilter(moodEmoji: String?) {
        _filterState.update { it.copy(moodEmoji = moodEmoji) }
    }

    fun setOnlyFavoritesFilter(onlyFavorites: Boolean) {
        _filterState.update { it.copy(onlyFavorites = onlyFavorites) }
    }

    fun setNoteKindFilter(noteKind: NoteKind?) {
        _filterState.update { it.copy(noteKind = noteKind) }
    }

    fun clearFilters() {
        _filterState.value = NotesFilterState()
    }

    fun toggleInspector() {
        setInspectorVisible(!_isInspectorVisible.value)
    }

    fun setInspectorVisible(visible: Boolean) {
        _isInspectorVisible.value = visible
        scope.launch {
            runCatching { repo.updateSettings { it.copy(inspectorVisible = visible) } }
        }
    }

    fun toggleSplitPreview() {
        _activeEditor.update { session ->
            session?.copy(splitPreview = !session.splitPreview)
        }
    }

    fun toggleZenMode() {
        _activeEditor.update { session ->
            session?.copy(zenMode = !session.zenMode)
        }
    }

    fun postStatusMessage(message: String) {
        _statusMessage.value = message
        val nextJob = scope.launch {
            delay(4_000L)
            if (_statusMessage.value == message) {
                _statusMessage.value = null
            }
        }
        statusClearJobRef.getAndSet(nextJob)?.cancel()
    }

    fun clearStatusMessage() {
        statusClearJobRef.getAndSet(null)?.cancel()
        _statusMessage.value = null
    }

    fun enqueueMoriRestore(path: Path) {
        val normalized = path.toAbsolutePath().normalize()
        _pendingMoriImportPath.value = normalized
        postStatusMessage("تم رصد نسخة .mori — أدخل كلمة المرور للاستعادة")
    }

    fun clearPendingMoriImport() {
        _pendingMoriImportPath.value = null
    }

    /**
     * Synchronizes an updated/cleared `reminderAtMs` from [FocusAndReminderScheduler] into the
     * currently open editor session without disturbing unsaved edits or dirty state.
     */
    fun syncNoteReminderFromScheduler(noteId: String, nextReminderAtMs: Long?) {
        _activeEditor.update { current ->
            if (current == null || current.note.id != noteId) {
                current
            } else if (current.note.reminderAtMs == nextReminderAtMs) {
                current
            } else {
                current.copy(
                    note = current.note.copy(reminderAtMs = nextReminderAtMs),
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Note Lifecycle (Serialized under saveMutex)
    // -------------------------------------------------------------------------

    suspend fun createNewNote(
        kind: NoteKind = NoteKind.TEXT,
        folderId: String? = null,
        templateContent: String? = null,
        initialTitle: String = "",
    ): NoteItem = saveMutex.withLock {
        createNewNoteLocked(
            kind = kind,
            folderId = folderId,
            templateContent = templateContent,
            initialTitle = initialTitle,
        )
    }

    suspend fun openNote(noteId: String, unlockSecret: Boolean = false) = saveMutex.withLock {
        openNoteLocked(noteId = noteId, unlockSecret = unlockSecret)
    }

    fun updateActiveNote(transform: (NoteItem) -> NoteItem) {
        var updatedNote: NoteItem? = null
        _activeEditor.update { session ->
            if (session == null ||
                session.isTimeCapsuleLocked ||
                isTimeCapsuleCurrentlyLocked(session.note) ||
                session.note.isLockedContentUnavailable
            ) {
                return@update session
            }
            val transformed = transform(session.note).copy(updatedAtMs = nowProvider())
            updatedNote = transformed
            session.copy(
                note = transformed,
                isDirty = true,
                saveStatusText = "جارٍ الحفظ...",
                isTimeCapsuleLocked = isTimeCapsuleCurrentlyLocked(transformed),
            )
        }
        val changed = updatedNote ?: return
        val tabTitle = if (changed.isSecretLocked) {
            "ملاحظة سرّية"
        } else {
            deriveDisplayTitle(changed.title, changed.content)
        }
        tabs.updateNoteTitle(changed.id, tabTitle)
        scheduleAutoSave(changed.id)
    }

    suspend fun saveActiveNoteNow(createSnapshot: Boolean = false) = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = createSnapshot, onlyIfDirty = false)
    }

    suspend fun flushPendingSave() = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
    }

    // -------------------------------------------------------------------------
    // Checklists (Serialized under saveMutex)
    // -------------------------------------------------------------------------

    suspend fun toggleChecklistItem(itemId: String) = mutateActiveContentLocked { note ->
        note.copy(checklistItems = ChecklistEngine.toggleItem(note.checklistItems, itemId))
    }

    suspend fun addChecklistItem(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        mutateActiveContentLocked { note ->
            note.copy(
                noteKind = NoteKind.CHECKLIST,
                checklistItems = ChecklistEngine.addItem(note.checklistItems, clean),
            )
        }
    }

    suspend fun removeChecklistItem(itemId: String) = mutateActiveContentLocked { note ->
        note.copy(checklistItems = ChecklistEngine.removeItem(note.checklistItems, itemId))
    }

    suspend fun clearCompletedChecklistItems() = mutateActiveContentLocked { note ->
        note.copy(checklistItems = ChecklistEngine.clearCompleted(note.checklistItems))
    }

    fun toggleMarkdownChecklistLine(lineIndex: Int) {
        updateActiveNote { note ->
            val lines = note.content.lines().toMutableList()
            if (lineIndex !in lines.indices) return@updateActiveNote note
            val line = lines[lineIndex]
            val unchecked = Regex("""^(\s*[-*]\s*)\[ ](\s*.*)$""")
            val checked = Regex("""^(\s*[-*]\s*)\[[xX]](\s*.*)$""")
            lines[lineIndex] = when {
                unchecked.matches(line) -> unchecked.replace(line, "$1[x]$2")
                checked.matches(line) -> checked.replace(line, "$1[ ]$2")
                else -> line
            }
            note.copy(content = lines.joinToString("\n"))
        }
    }

    // -------------------------------------------------------------------------
    // Note Properties: Pin, Favorite, Secret Lock, Color, Mood, Kanban, Folder, Time Capsule
    // -------------------------------------------------------------------------

    suspend fun togglePin(noteId: String? = null) {
        mutateNoteMetadata(noteId) { it.copy(isPinned = !it.isPinned) }
    }

    suspend fun toggleFavorite(noteId: String? = null) {
        mutateNoteMetadata(noteId) { it.copy(isFavorite = !it.isFavorite) }
    }

    suspend fun toggleSecretLock() = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        val note = session.note
        if (note.isSecretLocked) {
            if (note.isLockedContentUnavailable) {
                postStatusMessage("افتح الملاحظة السرّية أولاً لإلغاء التشفير")
                return@withLock
            }
            val now = nowProvider()
            val unlockedPlain = note.copy(
                isSecretLocked = false,
                isLockedContentUnavailable = false,
                updatedAtMs = now,
            )
            repo.upsertNote(unlockedPlain)
            val refreshedSnapshots = repo.getSnapshotsForNote(unlockedPlain.id)
            val refreshedBacklinks = computeBacklinks(unlockedPlain)
            var needsResave = false
            _activeEditor.update { current ->
                if (current == null || current.note.id != unlockedPlain.id) {
                    current
                } else {
                    val diverged = current.note != note
                    needsResave = diverged
                    val mergedNote = if (diverged) {
                        current.note.copy(
                            isSecretLocked = false,
                            isLockedContentUnavailable = false,
                        )
                    } else {
                        unlockedPlain
                    }
                    current.copy(
                        note = mergedNote,
                        isDirty = diverged,
                        saveStatusText = if (diverged) "جارٍ الحفظ..." else "محفوظ تلقائياً",
                        snapshots = refreshedSnapshots,
                        backlinks = refreshedBacklinks,
                    )
                }
            }
            tabs.updateNoteTitle(unlockedPlain.id, deriveDisplayTitle(unlockedPlain.title, unlockedPlain.content))
            if (needsResave) {
                scheduleAutoSave(unlockedPlain.id)
            }
            postStatusMessage("تم إلغاء القفل السرّي للملاحظة")
        } else {
            val latestNote = _activeEditor.value?.takeIf { it.note.id == note.id }?.note ?: note
            val encrypted = latestNote.copy(
                isSecretLocked = true,
                isLockedContentUnavailable = false,
                updatedAtMs = nowProvider(),
            )
            repo.upsertNote(encrypted)
            repo.scrubHiddenNoteFromAuthorStudio(encrypted.id)
            maybeRemoveMirroredNote(encrypted.id)
            val lockedStub = repo.getNoteById(encrypted.id, unlockSecret = false)
                ?: encrypted.copy(
                    title = "",
                    content = "",
                    checklistItems = emptyList(),
                    attachments = emptyList(),
                    isLockedContentUnavailable = true,
                )
            // Cancel any auto-save scheduled right before lock transition
            cancelAutoSave()
            _activeEditor.update { current ->
                if (current == null || current.note.id != lockedStub.id) {
                    current
                } else {
                    current.copy(
                        note = lockedStub,
                        isDirty = false,
                        saveStatusText = "مشفّرة ومقفلة",
                        snapshots = emptyList(),
                        backlinks = emptyList(),
                    )
                }
            }
            tabs.updateNoteTitle(lockedStub.id, "ملاحظة سرّية")
            postStatusMessage("تم تشفير الملاحظة وحمايتها بقفل سرّي")
        }
    }

    suspend fun lockActiveSecretNoteView() = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        if (!session.note.isSecretLocked) return@withLock
        if (session.isDirty && !session.note.isLockedContentUnavailable) {
            saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        }
        openNoteLocked(session.note.id, unlockSecret = false)
    }

    suspend fun setNoteColor(hex: String?, noteId: String? = null) {
        mutateNoteMetadata(noteId) { it.copy(colorHex = hex) }
    }

    suspend fun setNoteMood(mood: String?) {
        mutateNoteMetadata(null) { it.copy(moodEmoji = mood) }
    }

    suspend fun setNoteKanban(status: KanbanStatus) {
        mutateNoteMetadata(null) { it.copy(kanbanStatus = status) }
    }

    suspend fun setNoteFolder(folderId: String?, noteId: String? = null) {
        mutateNoteMetadata(noteId) { it.copy(folderId = folderId) }
    }

    suspend fun toggleNoteTag(tagId: String, noteId: String? = null) {
        val cleanTagId = tagId.trim()
        if (cleanTagId.isEmpty()) return
        mutateNoteMetadata(noteId) { note ->
            val next = if (cleanTagId in note.tagIds) note.tagIds - cleanTagId else note.tagIds + cleanTagId
            note.copy(tagIds = next)
        }
    }

    suspend fun setNoteKind(kind: NoteKind) {
        mutateNoteMetadata(null) { it.copy(noteKind = kind) }
    }

    suspend fun setNotePlanetAndCountry(
        planetId: String?,
        moonId: String? = null,
        countryCode: String? = null,
        noteId: String? = null,
    ) {
        mutateNoteMetadata(noteId) {
            it.copy(
                planetId = planetId ?: com.moryjin.moriyumi.core.model.DefaultSolarSystem.EARTH_ID,
                moonId = moonId,
                countryCode = countryCode,
            )
        }
    }

    suspend fun setTimeCapsule(unlockAtMs: Long?) = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        if (session.note.isLockedContentUnavailable) return@withLock
        val latestNote = _activeEditor.value?.takeIf { it.note.id == session.note.id }?.note ?: session.note
        val now = nowProvider()
        val updated = latestNote.copy(
            timeCapsuleUnlockAtMs = unlockAtMs,
            updatedAtMs = now,
        )
        repo.upsertNote(updated)
        val isLocked = unlockAtMs != null && unlockAtMs > nowProvider()
        if (isLocked) {
            repo.scrubHiddenNoteFromAuthorStudio(updated.id)
            maybeRemoveMirroredNote(updated.id)
        }
        var needsResave = false
        _activeEditor.update { current ->
            if (current == null || current.note.id != updated.id) {
                current
            } else {
                val diverged = !isLocked && current.note != session.note
                needsResave = diverged
                val mergedNote = if (diverged) {
                    current.note.copy(timeCapsuleUnlockAtMs = unlockAtMs)
                } else {
                    updated
                }
                current.copy(
                    note = mergedNote,
                    isDirty = diverged,
                    saveStatusText = if (diverged) "جارٍ الحفظ..." else "محفوظ تلقائياً",
                    isTimeCapsuleLocked = isLocked,
                )
            }
        }
        if (isLocked) {
            cancelAutoSave()
        } else if (needsResave) {
            scheduleAutoSave(updated.id)
        }
        postStatusMessage(
            if (isLocked) "تم إغلاق كبسولة الزمن حتى الموعد المحدد" else "تم إلغاء كبسولة الزمن",
        )
    }

    suspend fun restoreSnapshot(snapshot: NoteSnapshot) = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value
        val target = if (session != null && session.note.id == snapshot.noteId) {
            session.note
        } else {
            repo.getNoteById(snapshot.noteId, unlockSecret = false) ?: return@withLock
        }
        require(!target.isSecretLocked) { "لا يمكن استعادة لقطة لملاحظة سرّية" }
        val capsuleLocked = (session != null && session.note.id == snapshot.noteId && session.isTimeCapsuleLocked) ||
            isTimeCapsuleCurrentlyLocked(target)
        require(!capsuleLocked) { "لا يمكن استعادة لقطة لملاحظة داخل كبسولة زمنية قبل موعد فتحها" }

        val restored = target.copy(
            title = snapshot.title,
            content = snapshot.content,
            updatedAtMs = nowProvider(),
        )
        repo.upsertNote(restored)
        lastSavedWordCountByNoteId[restored.id] = restored.wordCount
        val refreshedSnapshots = repo.getSnapshotsForNote(restored.id)
        val refreshedBacklinks = computeBacklinks(restored)
        _activeEditor.update { current ->
            if (current == null || current.note.id == restored.id) {
                (current ?: NoteEditorSession(restored)).copy(
                    note = restored,
                    isDirty = false,
                    saveStatusText = "محفوظ تلقائياً",
                    isTimeCapsuleLocked = false,
                    snapshots = refreshedSnapshots,
                    backlinks = refreshedBacklinks,
                )
            } else {
                current
            }
        }
        tabs.updateNoteTitle(restored.id, deriveDisplayTitle(restored.title, restored.content))
        postStatusMessage("تمت استعادة النسخة السابقة بنجاح")
    }

    // -------------------------------------------------------------------------
    // Attachments & Drag-and-Drop Imports (Review Focus #3)
    // -------------------------------------------------------------------------

    fun isAttachmentAvailable(uri: String): Boolean =
        isLocalAttachmentAvailable(repo.vaultDir, uri)

    /**
     * Vault-aware attachment path resolver matching [isLocalAttachmentAvailable] semantics:
     * supports `file://` URIs, absolute paths, and relative paths inside `vaultDir` or `vaultDir/attachments/`.
     */
    fun resolveAttachmentPath(uri: String): Path? =
        com.moryjin.vaelith.desktop.storage.resolveConfinedAttachmentPath(repo.vaultDir, uri)

    suspend fun attachLocalFile(source: Path): NoteAttachment = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: run {
            createNewNoteLocked(kind = NoteKind.TEXT, folderId = _filterState.value.folderId)
            _activeEditor.value!!
        }
        require(!session.note.isLockedContentUnavailable && !session.isTimeCapsuleLocked && !isTimeCapsuleCurrentlyLocked(session.note)) {
            "لا يمكن إرفاق ملف بملاحظة مقفلة"
        }
        val type = detectAttachmentType(source)
        val saved = repo.saveAttachmentFromFile(source, type)
        applyActiveNoteTransformLocked(session.note.id) { note ->
            note.copy(
                attachments = note.attachments + saved,
                sourcePdfUri = if (type == AttachmentType.PDF && note.sourcePdfUri.isNullOrBlank()) {
                    saved.uri
                } else {
                    note.sourcePdfUri
                },
            )
        }
        postStatusMessage("تم إرفاق ${saved.name}")
        saved
    }

    suspend fun relinkAttachment(attachmentId: String, newLocalFile: Path) = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        require(!session.note.isLockedContentUnavailable && !session.isTimeCapsuleLocked && !isTimeCapsuleCurrentlyLocked(session.note)) {
            "لا يمكن إعادة ربط مرفق لملاحظة مقفلة"
        }
        val existing = session.note.attachments.firstOrNull { it.id == attachmentId } ?: return@withLock
        val copied = repo.saveAttachmentFromFile(newLocalFile, existing.type, existing.durationSec)
        val replaced = existing.copy(
            name = copied.name,
            uri = copied.uri,
            sizeBytes = copied.sizeBytes,
        )
        applyActiveNoteTransformLocked(session.note.id) { note ->
            val updatedSourcePdfUri = if (existing.type == AttachmentType.PDF && note.sourcePdfUri == existing.uri) {
                replaced.uri
            } else {
                note.sourcePdfUri
            }
            note.copy(
                attachments = note.attachments.map { if (it.id == attachmentId) replaced else it },
                sourcePdfUri = updatedSourcePdfUri,
            )
        }
        postStatusMessage("تمت إعادة ربط المرفق بنجاح")
    }

    suspend fun removeAttachment(attachmentId: String) = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        if (session.note.isLockedContentUnavailable || session.isTimeCapsuleLocked || isTimeCapsuleCurrentlyLocked(session.note)) {
            return@withLock
        }
        val removed = session.note.attachments.firstOrNull { it.id == attachmentId }
        applyActiveNoteTransformLocked(session.note.id) { note ->
            val nextSourcePdf = if (removed != null && note.sourcePdfUri == removed.uri) null else note.sourcePdfUri
            note.copy(
                attachments = note.attachments.filterNot { it.id == attachmentId },
                sourcePdfUri = nextSourcePdf,
            )
        }
        postStatusMessage("تمت إزالة المرفق")
    }

    /**
     * Copies [sourcePath] into the vault attachments directory, validates page count via PDFBox,
     * optionally attaches it to the active unlocked note, and opens [DesktopStudio.PDF_VIEWER].
     */
    suspend fun openPdfInViewer(
        sourcePath: Path,
        attachToActiveNote: Boolean = false,
    ): ActivePdfDocument {
        val saved = repo.saveAttachmentFromFile(sourcePath, AttachmentType.PDF)
        val confined = resolveAttachmentPath(saved.uri) ?: sourcePath
        val pageCount = try {
            withContext(Dispatchers.IO) {
                com.moryjin.vaelith.desktop.media.DesktopPdfEngine.getPageCount(confined)
            }
        } catch (t: Throwable) {
            // Avoid leaving unreferenced corrupt/password-protected PDF copies in attachments/
            if (confined != sourcePath) {
                runCatching { Files.deleteIfExists(confined) }
            }
            throw t
        }
        if (attachToActiveNote) {
            val active = _activeEditor.value
            if (active != null &&
                !active.note.isLockedContentUnavailable &&
                !active.isTimeCapsuleLocked &&
                !isTimeCapsuleCurrentlyLocked(active.note)
            ) {
                runCatching {
                    saveMutex.withLock {
                        cancelAutoSave()
                        applyActiveNoteTransformLocked(active.note.id) { note ->
                            val alreadyAttached = note.attachments.any { it.uri == saved.uri }
                            note.copy(
                                attachments = if (alreadyAttached) note.attachments else note.attachments + saved,
                                sourcePdfUri = note.sourcePdfUri?.takeIf { it.isNotBlank() } ?: saved.uri,
                            )
                        }
                    }
                }
            }
        }
        val doc = ActivePdfDocument(
            path = confined,
            confinedUri = saved.uri,
            displayName = saved.name,
            pageCount = pageCount,
        )
        _activePdf.value = doc
        tabs.openStudio(DesktopStudio.PDF_VIEWER)
        postStatusMessage("تم فتح ملف PDF: ${saved.name} ($pageCount صفحة)")
        return doc
    }

    suspend fun openAttachedPdfInViewer(attachmentUri: String, displayName: String? = null): Boolean {
        val confined = resolveAttachmentPath(attachmentUri)
        if (confined == null) {
            postStatusMessage("ملف PDF غير متوفر محلياً — يرجى إعادة ربطه")
            return false
        }
        return runCatching {
            val pageCount = withContext(Dispatchers.IO) {
                com.moryjin.vaelith.desktop.media.DesktopPdfEngine.getPageCount(confined)
            }
            _activePdf.value = ActivePdfDocument(
                path = confined,
                confinedUri = attachmentUri,
                displayName = displayName?.takeIf { it.isNotBlank() } ?: confined.fileName.toString(),
                pageCount = pageCount,
            )
            tabs.openStudio(DesktopStudio.PDF_VIEWER)
            postStatusMessage("تم فتح ملف PDF ($pageCount صفحة)")
            true
        }.getOrElse { err ->
            postStatusMessage("تعذّر فتح ملف PDF: ${err.message ?: "ملف غير صالح"}")
            false
        }
    }

    suspend fun importDroppedFiles(paths: List<Path>) {
        if (paths.isEmpty()) return
        val expandedPaths = buildList {
            for (p in paths) {
                if (runCatching { Files.isDirectory(p) }.getOrDefault(false)) {
                    val children = runCatching {
                        Files.list(p).use { stream ->
                            stream.filter { Files.isRegularFile(it) }.limit(25L).toList()
                        }
                    }.getOrDefault(emptyList())
                    addAll(children)
                } else {
                    add(p)
                }
            }
        }
        if (expandedPaths.isEmpty()) {
            postStatusMessage("المجلد فارغ ولا يحتوي على ملفات مدعومة")
            return
        }
        var importedCount = 0
        var lastError: String? = null
        var openedPdfName: String? = null
        for (path in expandedPaths) {
            if (!runCatching { Files.isRegularFile(path) }.getOrDefault(false)) {
                lastError = "الملف غير موجود أو غير قابل للقراءة: ${path.fileName}"
                continue
            }
            val ext = path.fileName?.toString()?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
            when (ext) {
                "pdf" -> {
                    runCatching {
                        openPdfInViewer(sourcePath = path, attachToActiveNote = false)
                    }.onSuccess { doc ->
                        importedCount++
                        openedPdfName = doc.displayName
                    }.onFailure { err ->
                        lastError = "تعذّر فتح ملف PDF (${path.fileName}): ${err.message ?: "ملف غير صالح"}"
                    }
                }
                "png", "jpg", "jpeg", "webp", "gif", "bmp", "wav", "mp3", "m4a", "ogg", "flac", "aac" -> {
                    runCatching { attachLocalFile(path) }
                        .onSuccess { importedCount++ }
                        .onFailure { err ->
                            lastError = "تعذّر إرفاق ${path.fileName}: ${err.message ?: "تعذّر الوصول للملف"}"
                        }
                }
                "docx" -> {
                    val imported = runCatching {
                        withContext(Dispatchers.IO) {
                            Files.newInputStream(path).use { input ->
                                MoriyumiDocxEngine.importDocx(input, path.fileName.toString()).getOrThrow()
                            }
                        }
                    }
                    imported.onSuccess { doc ->
                        createNewNote(
                            kind = NoteKind.TEXT,
                            folderId = _filterState.value.folderId,
                            templateContent = doc.content,
                            initialTitle = doc.title,
                        )
                        importedCount++
                    }.onFailure { err ->
                        lastError = "تعذّر استيراد Word: ${err.message ?: "ملف غير صالح"}"
                    }
                }
                "doc" -> {
                    // Some .doc files are OOXML renamed; try DOCX parser first, otherwise attach & inform clearly
                    val docxAttempt = runCatching {
                        withContext(Dispatchers.IO) {
                            Files.newInputStream(path).use { input ->
                                MoriyumiDocxEngine.importDocx(input, path.fileName.toString()).getOrThrow()
                            }
                        }
                    }
                    if (docxAttempt.isSuccess) {
                        val doc = docxAttempt.getOrThrow()
                        createNewNote(
                            kind = NoteKind.TEXT,
                            folderId = _filterState.value.folderId,
                            templateContent = doc.content,
                            initialTitle = doc.title,
                        )
                        importedCount++
                    } else {
                        runCatching { attachLocalFile(path) }
                            .onSuccess {
                                importedCount++
                                lastError = "ملف .doc قديم — أُرفق بالملاحظة؛ لاستيراد النص مباشرة احفظه بصيغة .docx"
                            }
                            .onFailure { err ->
                                lastError = "ملف .doc قديم غير مدعوم مباشرة؛ احفظه بصيغة .docx (${err.message ?: ""})"
                            }
                    }
                }
                "md", "markdown", "txt" -> {
                    runCatching {
                        val size = Files.size(path)
                        require(size <= MAX_TEXT_IMPORT_BYTES) { "حجم الملف النصي يتجاوز الحد الآمن" }
                        val text = withContext(Dispatchers.IO) { readTextFileSmartEncoding(path) }
                        val rawName = path.fileName.toString()
                        val title = rawName.substringBeforeLast('.').ifBlank { "ملاحظة مستوردة" }
                        createNewNote(
                            kind = NoteKind.TEXT,
                            folderId = _filterState.value.folderId,
                            templateContent = text,
                            initialTitle = title,
                        )
                    }.onSuccess { importedCount++ }
                        .onFailure { err ->
                            lastError = "تعذّر استيراد الملف: ${err.message ?: "خطأ في القراءة"}"
                        }
                }
                "vaelith" -> {
                    val res = importVaelithPackage(path)
                    res.onSuccess { importedCount++ }
                        .onFailure { err ->
                            lastError = "تعذّر فتح حزمة .vaelith: ${err.message ?: "ملف محمي بكلمة مرور أو غير صالح"}"
                        }
                }
                "mori" -> {
                    _pendingMoriImportPath.value = path
                    postStatusMessage("تم رصد نسخة .mori — أدخل كلمة المرور للاستعادة")
                }
                else -> {
                    lastError = "صيغة الملف .$ext غير مدعومة للاستيراد المباشر"
                }
            }
        }
        when {
            importedCount > 0 && lastError != null -> postStatusMessage("تم استيراد $importedCount ملف مع تنبيه: $lastError")
            importedCount == 1 && openedPdfName != null -> postStatusMessage("تم فتح ملف PDF: $openedPdfName")
            importedCount > 0 -> postStatusMessage("تم استيراد $importedCount ملف بنجاح")
            lastError != null -> postStatusMessage(lastError)
        }
    }

    // -------------------------------------------------------------------------
    // Export & Book Compiler
    // -------------------------------------------------------------------------

    suspend fun exportActiveNoteMarkdown(target: Path) {
        val session = _activeEditor.value ?: return
        val note = session.note
        require(!note.isLockedContentUnavailable) { "افتح الملاحظة السرّية أولاً قبل التصدير" }
        require(!session.isTimeCapsuleLocked && !isTimeCapsuleCurrentlyLocked(note)) {
            "لا يمكن تصدير ملاحظة داخل كبسولة زمنية قبل موعد فتحها"
        }
        val cleanContent = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(note.content).trim()
        val title = deriveDisplayTitle(note.title, cleanContent)
        val contentHasChecklistLines = cleanContent.lineSequence().any { ln ->
            val t = ln.trimStart()
            t.startsWith("- [ ] ") || t.startsWith("- [x] ", ignoreCase = true)
        }
        val body = buildString {
            append("# ").append(title).append("\n\n")
            if (note.checklistItems.isNotEmpty() && !contentHasChecklistLines) {
                note.checklistItems.forEach { item ->
                    append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text).append('\n')
                }
                if (cleanContent.isNotBlank()) {
                    append('\n').append(cleanContent).append('\n')
                }
            } else {
                append(cleanContent).append('\n')
            }
        }
        withContext(Dispatchers.IO) {
            target.parent?.let { Files.createDirectories(it) }
            Files.writeString(target, body, Charsets.UTF_8)
        }
        postStatusMessage("تم تصدير Markdown إلى ${target.fileName}")
    }

    suspend fun exportActiveNoteDocx(target: Path) {
        val session = _activeEditor.value ?: return
        val note = session.note
        require(!note.isLockedContentUnavailable) { "افتح الملاحظة السرّية أولاً قبل التصدير" }
        require(!session.isTimeCapsuleLocked && !isTimeCapsuleCurrentlyLocked(note)) {
            "لا يمكن تصدير ملاحظة داخل كبسولة زمنية قبل موعد فتحها"
        }
        val cleanContent = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(note.content)
        val title = deriveDisplayTitle(note.title, cleanContent)
        val contentHasChecklistLines = cleanContent.lineSequence().any { ln ->
            val t = ln.trimStart()
            t.startsWith("- [ ] ") || t.startsWith("- [x] ", ignoreCase = true)
        }
        val contentForExport = if (note.checklistItems.isNotEmpty() && !contentHasChecklistLines) {
            buildString {
                note.checklistItems.forEach { item ->
                    append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text).append('\n')
                }
                if (cleanContent.isNotBlank()) {
                    append('\n').append(cleanContent)
                }
            }
        } else {
            cleanContent
        }
        withContext(Dispatchers.IO) {
            target.parent?.let { Files.createDirectories(it) }
            BufferedOutputStream(
                Files.newOutputStream(
                    target,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE,
                ),
            ).use { out ->
                MoriyumiDocxEngine.exportDocx(title, contentForExport, out)
            }
        }
        postStatusMessage("تم تصدير مستند Word إلى ${target.fileName}")
    }

    suspend fun importBackup(
        sourceFile: Path,
        passphrase: String? = null,
    ): com.moryjin.vaelith.desktop.storage.BackupImportReport = saveMutex.withLock {
        // Validate & apply backup BEFORE cancelling active auto-save so a wrong passphrase never strands dirty edits
        val report = backupService.importMoriOrJson(sourceFile = sourceFile, passphrase = passphrase)
        cancelAutoSave()
        _activeEditor.value = null
        lastSavedWordCountByNoteId.clear()
        tabs.closeAllNoteTabs()
        report
    }

    suspend fun compileFolderIntoBookNote(
        folderId: String,
        bookTitle: String,
        authorName: String = "",
    ): NoteItem = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        val nowMs = nowProvider()
        val chapters = repo.getAllActiveNotesOnce(unlockSecrets = false)
            .filter {
                !it.isTrashed && !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                    it.folderId == folderId
            }
            .sortedBy { it.createdAtMs }
        require(chapters.isNotEmpty()) { "المجلد لا يحتوي على فصول صالحة للتجميع" }

        val cleanTitle = bookTitle.trim().ifBlank { "مخطوطة فاليث" }
        val compiledMarkdown = BookCompilerEngine.compileToMarkdown(
            bookTitle = cleanTitle,
            authorName = authorName.trim(),
            chapters = chapters,
        )
        val bookNote = createNewNoteLocked(
            kind = NoteKind.TEXT,
            folderId = folderId,
            templateContent = compiledMarkdown,
            initialTitle = cleanTitle,
        )
        postStatusMessage("تم تجميع ${chapters.size} فصول في كتاب «$cleanTitle»")
        bookNote
    }

    // -------------------------------------------------------------------------
    // Folders, Trash, Duplicate, WikiLinks, Daily Note & Theme
    // -------------------------------------------------------------------------

    suspend fun createFolder(name: String, colorHex: String = "#A78BFA"): FolderItem {
        val folder = FolderItem(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "مجلد جديد" },
            colorHex = colorHex,
            createdAtMs = nowProvider(),
        )
        repo.upsertFolder(folder)
        postStatusMessage("تم إنشاء مجلد «${folder.name}»")
        return folder
    }

    suspend fun deleteFolder(folderId: String) = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        repo.deleteFolder(folderId)
        _filterState.update { if (it.folderId == folderId) it.copy(folderId = null) else it }
        _activeEditor.update { current ->
            if (current?.note?.folderId == folderId) {
                current.copy(note = current.note.copy(folderId = null))
            } else {
                current
            }
        }
        postStatusMessage("تم حذف المجلد")
    }

    suspend fun deleteTag(tagId: String) = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        repo.deleteTag(tagId)
        _filterState.update { if (it.tagId == tagId) it.copy(tagId = null) else it }
        _activeEditor.update { current ->
            if (current != null && tagId in current.note.tagIds) {
                current.copy(note = current.note.copy(tagIds = current.note.tagIds - tagId))
            } else {
                current
            }
        }
        postStatusMessage("تم حذف الوسم")
    }

    suspend fun previewVaultFindReplace(
        query: String,
        caseSensitive: Boolean = false,
    ): Pair<Int, Int> {
        val nowMs = nowProvider()
        val eligible = repo.getAllActiveNotesOnce(unlockSecrets = false).filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        return ProjectFindReplaceEngine.previewAcrossNotes(
            notes = eligible,
            query = query,
            ignoreCase = !caseSensitive,
            nowMs = nowMs,
        )
    }

    suspend fun applyVaultFindReplace(
        query: String,
        replaceWith: String,
        caseSensitive: Boolean = false,
    ): com.moryjin.moriyumi.core.data.ProjectReplaceResult = saveMutex.withLock {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        val nowMs = nowProvider()
        val eligible = repo.getAllActiveNotesOnce(unlockSecrets = false).filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val result = ProjectFindReplaceEngine.replaceAcrossNotes(
            notes = eligible,
            query = query,
            replacement = replaceWith,
            ignoreCase = !caseSensitive,
        )
        val originalById = eligible.associateBy { it.id }
        val activeId = _activeEditor.value?.note?.id
        var refreshedActive: NoteItem? = null
        result.updatedNotes.forEach { mutated ->
            val before = originalById[mutated.id] ?: return@forEach
            if (before.content != mutated.content || before.title != mutated.title) {
                runCatching { repo.createSnapshot(before) }
                val stamped = mutated.copy(updatedAtMs = nowMs)
                repo.upsertNote(stamped)
                maybeMirrorNote(stamped)
                if (stamped.id == activeId) {
                    refreshedActive = stamped
                }
            }
        }
        refreshedActive?.let { fresh ->
            lastSavedWordCountByNoteId[fresh.id] = fresh.wordCount
            val snaps = repo.getSnapshotsForNote(fresh.id)
            val bl = computeBacklinks(fresh)
            _activeEditor.update { cur ->
                if (cur?.note?.id == fresh.id) {
                    cur.copy(
                        note = fresh,
                        isDirty = false,
                        saveStatusText = "محفوظ تلقائياً",
                        snapshots = snaps,
                        backlinks = bl,
                    )
                } else {
                    cur
                }
            }
            tabs.updateNoteTitle(fresh.id, deriveDisplayTitle(fresh.title, fresh.content))
        }
        if (result.totalReplacements > 0) {
            postStatusMessage("تم استبدال ${result.totalReplacements} موضع عبر ${result.affectedNoteIds.size} ملاحظة ✨")
        } else {
            postStatusMessage("لم يُعثر على تطابقات للاستبدال")
        }
        result
    }

    suspend fun resolveTransclusionsForReading(sourceContent: String, rootTitle: String): String {
        if (!sourceContent.contains("![[")) return sourceContent
        val nowMs = nowProvider()
        val visibleNotes = repo.getAllActiveNotesOnce(unlockSecrets = false).filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val byNormalizedTitle = LinkedHashMap<String, String>(visibleNotes.size)
        visibleNotes.forEach { note ->
            val key = TransclusionResolver.normalizeKey(note.title)
            if (key.isNotEmpty() && key !in byNormalizedTitle) {
                byNormalizedTitle[key] = note.content
            }
        }
        return TransclusionResolver.resolve(
            sourceContent = sourceContent,
            lookupByTitle = { title -> byNormalizedTitle[TransclusionResolver.normalizeKey(title)] },
            rootTitle = rootTitle,
        )
    }

    suspend fun moveNoteToTrash(noteId: String) = saveMutex.withLock {
        val active = _activeEditor.value
        if (active != null && active.note.id == noteId) {
            cancelAutoSave()
            _activeEditor.update { current ->
                if (current?.note?.id == noteId) null else current
            }
        }
        repo.moveToTrash(noteId)
        maybeRemoveMirroredNote(noteId)
        tabs.closeTab("note:$noteId")
        postStatusMessage("تم نقل الملاحظة إلى سلة المهملات")
    }

    suspend fun duplicateNote(noteId: String): NoteItem? = saveMutex.withLock {
        val existing = repo.getNoteById(noteId, unlockSecret = false) ?: return@withLock null
        if (existing.isSecretLocked) {
            postStatusMessage("لا يمكن نسخ ملاحظة سرّية وهي مقفلة")
            return@withLock null
        }
        if (isTimeCapsuleCurrentlyLocked(existing)) {
            postStatusMessage("لا يمكن نسخ كبسولة زمنية مغلقة قبل موعد فتحها")
            return@withLock null
        }
        val now = nowProvider()
        val copy = existing.copy(
            id = UUID.randomUUID().toString(),
            title = "${deriveDisplayTitle(existing.title, existing.content)} (نسخة)",
            isPinned = false,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.upsertNote(copy)
        openNoteLocked(copy.id, unlockSecret = false)
        postStatusMessage("تم إنشاء نسخة من الملاحظة")
        copy
    }

    suspend fun openDailyNote(): NoteItem {
        val now = nowProvider()
        val dateKey = formatDateKey(now)
        val targetTitle = MoriyumiKnowledgeEngine.dailyNoteTitle(dateKey)
        val existingSummary = repo.activeSummaries.value.firstOrNull {
            !it.isSecretLocked && MoriyumiKnowledgeEngine.normalizeTitle(it.title) ==
                MoriyumiKnowledgeEngine.normalizeTitle(targetTitle)
        }
        if (existingSummary != null) {
            openNote(existingSummary.id)
            _activeEditor.value?.note?.let { return it }
            repo.getNoteById(existingSummary.id, unlockSecret = false)?.let { return it }
        }
        val tpl = MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.firstOrNull { it.id == "tpl_daily" }
            ?: MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.first()
        val timeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(now))
        val dayNameAr = arabicDayName(now)
        val expanded = MoriyumiKnowledgeEngine.expandTemplate(
            template = tpl.bodyTemplate,
            title = targetTitle,
            dateKey = dateKey,
            timeLabel = timeLabel,
            dayNameAr = dayNameAr,
        )
        return createNewNote(
            kind = NoteKind.TEXT,
            folderId = _filterState.value.folderId,
            templateContent = expanded,
            initialTitle = targetTitle,
        )
    }

    suspend fun openNoteByTitleOrCreate(title: String) {
        val clean = title.trim()
        if (clean.isEmpty()) return
        val allActive = repo.getAllActiveNotesOnce(unlockSecrets = false)
        val resolved = MoriyumiKnowledgeEngine.resolveTargetNote(clean, allActive)
        if (resolved != null) {
            openNote(resolved.id)
        } else {
            createNewNote(
                kind = NoteKind.TEXT,
                folderId = _filterState.value.folderId,
                initialTitle = clean,
            )
            postStatusMessage("تم إنشاء ملاحظة مرتبطة «$clean»")
        }
    }

    suspend fun cycleTheme() {
        val modes = MoriyumiThemeMode.entries
        val current = repo.settings.value.themeMode
        val next = modes[(modes.indexOf(current) + 1) % modes.size]
        setTheme(next)
    }

    suspend fun setTheme(mode: MoriyumiThemeMode) {
        repo.updateSettings { it.copy(themeMode = mode) }
        postStatusMessage("تم تفعيل مظهر ${mode.labelAr}")
    }

    suspend fun setUiScale(scale: Float) {
        val clamped = (kotlin.math.round(scale.coerceIn(0.75f, 1.40f) * 20f) / 20f)
        repo.updateSettings { it.copy(uiScale = clamped) }
        postStatusMessage("مقياس الواجهة: ${(clamped * 100).toInt()}%")
    }

    suspend fun stepUiScale(delta: Float) {
        setUiScale(repo.settings.value.uiScale + delta)
    }

    suspend fun resetUiScale() {
        setUiScale(1.0f)
    }

    suspend fun setWritingTextAlign(align: WritingTextAlign) {
        repo.updateSettings { it.copy(writingTextAlign = align.name) }
    }

    suspend fun setWindowsBackdropMode(mode: com.moryjin.vaelith.desktop.win32.WindowsBackdropMode) {
        repo.updateSettings { it.copy(windowsBackdropMode = mode.name) }
        postStatusMessage("تم تحديث خلفية النافذة: ${mode.labelAr}")
    }

    // -------------------------------------------------------------------------
    // Internal Mutex-Guarded Helpers
    // -------------------------------------------------------------------------

    private fun cancelAutoSave() {
        autoSaveJobRef.getAndSet(null)?.cancel()
    }

    private fun scheduleAutoSave(expectedNoteId: String) {
        val nextJob = scope.launch {
            if (autoSaveDebounceMs > 0L) {
                delay(autoSaveDebounceMs)
            }
            runCatching {
                saveMutex.withLock {
                    val current = _activeEditor.value ?: return@withLock
                    if (current.note.id != expectedNoteId) return@withLock
                    if (!current.isDirty || current.note.isLockedContentUnavailable) return@withLock
                    saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
                }
            }
        }
        autoSaveJobRef.getAndSet(nextJob)?.cancel()
    }

    private suspend fun createNewNoteLocked(
        kind: NoteKind,
        folderId: String?,
        templateContent: String? = null,
        initialTitle: String = "",
    ): NoteItem {
        cancelAutoSave()
        saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        val now = nowProvider()
        val note = NoteItem(
            id = UUID.randomUUID().toString(),
            title = initialTitle,
            content = templateContent.orEmpty(),
            folderId = folderId,
            noteKind = kind,
            createdAtMs = now,
            updatedAtMs = now,
        )
        repo.upsertNote(note)
        lastSavedWordCountByNoteId[note.id] = note.wordCount
        _activeEditor.update { prev ->
            NoteEditorSession(
                note = note,
                isDirty = false,
                saveStatusText = "محفوظ تلقائياً",
                splitPreview = prev?.splitPreview ?: false,
                zenMode = prev?.zenMode ?: false,
                isTimeCapsuleLocked = false,
                snapshots = emptyList(),
                backlinks = emptyList(),
            )
        }
        tabs.openNote(note.id, deriveDisplayTitle(note.title, note.content))
        return note
    }

    private suspend fun openNoteLocked(noteId: String, unlockSecret: Boolean) {
        cancelAutoSave()
        val current = _activeEditor.value
        if (current != null && current.note.id != noteId && current.isDirty) {
            saveActiveNoteLocked(createSnapshot = false, onlyIfDirty = true)
        }
        val loaded = repo.getNoteById(noteId, unlockSecret = unlockSecret)
        if (loaded == null || loaded.isTrashed) {
            tabs.closeTab("note:$noteId")
            return
        }
        val isTimeCapsuleLocked = isTimeCapsuleCurrentlyLocked(loaded)
        val snapshots = if (loaded.isSecretLocked) emptyList() else repo.getSnapshotsForNote(noteId)
        val backlinks = computeBacklinks(loaded)
        if (!loaded.isLockedContentUnavailable) {
            lastSavedWordCountByNoteId[loaded.id] = loaded.wordCount
        }
        _activeEditor.update { prev ->
            NoteEditorSession(
                note = loaded,
                isDirty = false,
                saveStatusText = "محفوظ تلقائياً",
                splitPreview = prev?.splitPreview ?: false,
                zenMode = prev?.zenMode ?: false,
                isTimeCapsuleLocked = isTimeCapsuleLocked,
                snapshots = snapshots,
                backlinks = backlinks,
            )
        }
        val tabTitle = when {
            loaded.isSecretLocked -> "ملاحظة سرّية"
            isTimeCapsuleLocked -> loaded.title.ifBlank { "كبسولة زمنية مختومة" }
            else -> deriveDisplayTitle(loaded.title, loaded.content)
        }
        tabs.openNote(loaded.id, tabTitle)
    }

    private suspend fun saveActiveNoteLocked(
        createSnapshot: Boolean,
        onlyIfDirty: Boolean,
    ) {
        val session = _activeEditor.value ?: return
        val noteToSave = session.note
        if (onlyIfDirty && !session.isDirty) return
        if (noteToSave.isLockedContentUnavailable && noteToSave.isSecretLocked && !session.isDirty) return

        repo.upsertNote(noteToSave)

        if (!noteToSave.isSecretLocked && !noteToSave.isLockedContentUnavailable) {
            recordWritingDelta(noteToSave)
        }

        if (createSnapshot && !noteToSave.isSecretLocked && !noteToSave.isLockedContentUnavailable) {
            repo.createSnapshot(noteToSave)
        }

        maybeMirrorNote(noteToSave)

        val refreshedSnapshots = if (noteToSave.isSecretLocked) {
            emptyList()
        } else {
            repo.getSnapshotsForNote(noteToSave.id)
        }
        val refreshedBacklinks = computeBacklinks(noteToSave)
        val isCapsuleLocked = isTimeCapsuleCurrentlyLocked(noteToSave)

        var needsFollowUpAutoSave = false
        _activeEditor.update { current ->
            if (current == null || current.note.id != noteToSave.id) {
                current
            } else {
                val stillDirty = current.note != noteToSave
                needsFollowUpAutoSave = stillDirty
                current.copy(
                    isDirty = stillDirty,
                    saveStatusText = if (stillDirty) "جارٍ الحفظ..." else "محفوظ تلقائياً",
                    isTimeCapsuleLocked = isCapsuleLocked,
                    snapshots = refreshedSnapshots,
                    backlinks = refreshedBacklinks,
                )
            }
        }
        if (needsFollowUpAutoSave) {
            scheduleAutoSave(noteToSave.id)
        }
        if (createSnapshot) {
            postStatusMessage("تم حفظ لقطة جديدة من الملاحظة")
        }
    }

    private suspend fun mutateActiveContentLocked(transform: (NoteItem) -> NoteItem) = saveMutex.withLock {
        cancelAutoSave()
        val session = _activeEditor.value ?: return@withLock
        if (session.isTimeCapsuleLocked || isTimeCapsuleCurrentlyLocked(session.note) || session.note.isLockedContentUnavailable) {
            return@withLock
        }
        applyActiveNoteTransformLocked(session.note.id, transform)
    }

    private suspend fun applyActiveNoteTransformLocked(
        targetNoteId: String,
        transform: (NoteItem) -> NoteItem,
    ) {
        val session = _activeEditor.value ?: return
        if (session.note.id != targetNoteId) return
        val before = session.note
        val updated = transform(before).copy(updatedAtMs = nowProvider())
        repo.upsertNote(updated)
        maybeMirrorNote(updated)
        val refreshedSnapshots = if (updated.isSecretLocked) emptyList() else repo.getSnapshotsForNote(updated.id)
        val refreshedBacklinks = computeBacklinks(updated)
        var needsResave = false
        _activeEditor.update { current ->
            if (current == null || current.note.id != targetNoteId) {
                current
            } else {
                val diverged = current.note != before
                needsResave = diverged
                val merged = if (diverged) {
                    transform(current.note).copy(updatedAtMs = updated.updatedAtMs)
                } else {
                    updated
                }
                current.copy(
                    note = merged,
                    isDirty = diverged,
                    saveStatusText = if (diverged) "جارٍ الحفظ..." else "محفوظ تلقائياً",
                    isTimeCapsuleLocked = isTimeCapsuleCurrentlyLocked(merged),
                    snapshots = refreshedSnapshots,
                    backlinks = refreshedBacklinks,
                )
            }
        }
        if (needsResave) {
            scheduleAutoSave(targetNoteId)
        }
    }

    private suspend fun mutateNoteMetadata(
        noteId: String?,
        transform: (NoteItem) -> NoteItem,
    ) = saveMutex.withLock {
        val session = _activeEditor.value
        val targetId = noteId ?: session?.note?.id ?: return@withLock
        if (session != null && session.note.id == targetId) {
            cancelAutoSave()
            val before = session.note
            val updated = transform(before).copy(updatedAtMs = nowProvider())
            repo.upsertNote(updated)
            var needsResave = false
            _activeEditor.update { current ->
                if (current == null || current.note.id != targetId) {
                    current
                } else {
                    val diverged = current.note != before
                    needsResave = diverged
                    val merged = if (diverged) {
                        transform(current.note).copy(updatedAtMs = updated.updatedAtMs)
                    } else {
                        updated
                    }
                    current.copy(
                        note = merged,
                        isDirty = diverged,
                        saveStatusText = if (diverged) "جارٍ الحفظ..." else "محفوظ تلقائياً",
                    )
                }
            }
            if (needsResave) {
                scheduleAutoSave(targetId)
            }
        } else {
            val loaded = repo.getNoteById(targetId, unlockSecret = false) ?: return@withLock
            val updated = transform(loaded).copy(updatedAtMs = nowProvider())
            repo.upsertNote(updated)
        }
    }

    suspend fun setNoteKanbanForId(noteId: String, status: KanbanStatus) {
        mutateNoteMetadata(noteId) { it.copy(kanbanStatus = status) }
    }

    suspend fun setNoteReminderForId(noteId: String, reminderAtMs: Long?, repeat: com.moryjin.moriyumi.core.model.ReminderRepeat) {
        mutateNoteMetadata(noteId) { it.copy(reminderAtMs = reminderAtMs, reminderRepeat = repeat) }
    }

    suspend fun openOrCreateDailyNote(dateKey: String): NoteItem {
        val targetTitle = MoriyumiKnowledgeEngine.dailyNoteTitle(dateKey)
        val existing = repo.activeSummaries.value.firstOrNull {
            !it.isSecretLocked && (
                it.calendarDateKey == dateKey ||
                    MoriyumiKnowledgeEngine.normalizeTitle(it.title) == MoriyumiKnowledgeEngine.normalizeTitle(targetTitle)
                )
        }
        if (existing != null) {
            openNote(existing.id)
            return repo.getNoteById(existing.id) ?: createNewNote()
        }
        val tpl = MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.firstOrNull { it.id == "tpl_daily" }
        val now = nowProvider()
        val parsedMs = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)?.time }.getOrNull() ?: now
        val timeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(now))
        val expanded = if (tpl != null) {
            MoriyumiKnowledgeEngine.expandTemplate(
                template = tpl.bodyTemplate,
                title = targetTitle,
                dateKey = dateKey,
                timeLabel = timeLabel,
                dayNameAr = arabicDayName(parsedMs),
            )
        } else {
            "# $targetTitle\n\n"
        }
        val created = createNewNote(
            kind = NoteKind.TEXT,
            folderId = null,
            templateContent = expanded,
            initialTitle = targetTitle,
        )
        mutateNoteMetadata(created.id) {
            it.copy(title = targetTitle, calendarDateKey = dateKey)
        }
        return repo.getNoteById(created.id) ?: created.copy(title = targetTitle, calendarDateKey = dateKey)
    }

    suspend fun markAchievementsSeen() {
        repo.updateGamification { it.copy(unseenAchievementsCount = 0) }
    }

    /**
     * VÆLITH 1.2 «NEON»: Universal offline importer (Google Keep JSON/HTML, Obsidian MD, Notion MD/CSV, ZIP, TXT).
     */
    suspend fun importUniversalFile(sourcePath: Path): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(Files.isRegularFile(sourcePath)) { "الملف المحدد غير موجود." }
            val fileSize = Files.size(sourcePath)
            require(fileSize <= 32L * 1024L * 1024L) { "حجم الملف يتجاوز الحد الآمن للاستيراد (32 MB)." }
            val bytes = Files.readAllBytes(sourcePath)
            val res = com.moryjin.moriyumi.core.data.UniversalImporterEngine.importFile(
                fileName = sourcePath.fileName.toString(),
                bytes = bytes,
            )
            require(res.notes.isNotEmpty()) { "لم يُعثر على ملاحظات صالحة في الملف." }
            res.notes.forEach { note -> repo.upsertNote(note) }
            postStatusMessage("تم استيراد ${res.notes.size} ملاحظة (${res.sourceFormat}) ✨")
            res.notes.size
        }
    }

    /**
     * VÆLITH 1.2 «NEON»: Compiles active non-secret notes into an EPUB 3 file offline.
     */
    suspend fun exportEpub3Book(bookTitle: String, authorName: String, outputPath: Path): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            flushPendingSave()
            val nowMs = nowProvider()
            val notes = repo.getAllActiveNotesOnce(unlockSecrets = false)
                .filter { !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
                .take(50)
            require(notes.isNotEmpty()) { "لا توجد ملاحظات متاحة لتصدير كتاب EPUB 3." }
            val project = com.moryjin.moriyumi.core.model.BookProjectRecord(
                id = UUID.randomUUID().toString(),
                title = bookTitle.ifBlank { "مخطوطة VÆLITH" },
                author = authorName.ifBlank { "VÆLITH Author" },
                languageTag = "ar",
                chapters = notes.mapIndexed { i, n ->
                    com.moryjin.moriyumi.core.model.BookChapterRef(n.id, n.title, i, wordCount = n.wordCount)
                },
            )
            val epubBytes = com.moryjin.moriyumi.core.data.VaelithEpub3Compiler.compileToBytes(project, notes)
            outputPath.parent?.let { Files.createDirectories(it) }
            Files.write(outputPath, epubBytes)
            postStatusMessage("تم تصدير كتاب EPUB 3 (${notes.size} فصول) بنجاح ✨")
            notes.size
        }
    }

    /**
     * VÆLITH 1.2 «NEON» Author Suite: Exports a configured [BookProjectRecord] as print-ready PDF, EPUB 3, or DOCX Review Packet.
     */
    suspend fun exportAuthorBookEpub3(
        book: com.moryjin.moriyumi.core.model.BookProjectRecord,
        outputPath: Path,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            flushPendingSave()
            val notes = resolveBookChapterNotes(book)
            require(notes.isNotEmpty()) { "أضف فصلاً واحداً على الأقل لتصدير الكتاب." }
            val bytes = com.moryjin.moriyumi.core.data.VaelithEpub3Compiler.compileToBytes(book, notes)
            outputPath.parent?.let { Files.createDirectories(it) }
            Files.write(outputPath, bytes)
            postStatusMessage("تم تصدير كتاب EPUB 3 المنسّق (${notes.size} فصول) ✨")
            notes.size
        }
    }

    suspend fun exportAuthorBookTypesetPdf(
        book: com.moryjin.moriyumi.core.model.BookProjectRecord,
        outputPath: Path,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            flushPendingSave()
            val notes = resolveBookChapterNotes(book)
            require(notes.isNotEmpty()) { "أضف فصلاً واحداً على الأقل لتصدير الكتاب." }
            com.moryjin.vaelith.desktop.media.DesktopPdfEngine.exportTypesetBookPdf(book, notes, outputPath)
            postStatusMessage("تم إخراج كتاب PDF للطباعة (${book.typesetting.trimSize.labelAr}) ✨")
            notes.size
        }
    }

    suspend fun exportAuthorReviewDocx(
        book: com.moryjin.moriyumi.core.model.BookProjectRecord,
        outputPath: Path,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            flushPendingSave()
            val notes = resolveBookChapterNotes(book)
            require(notes.isNotEmpty()) { "أضف فصلاً واحداً على الأقل لتصدير نسخة المراجعة." }
            outputPath.parent?.let { Files.createDirectories(it) }
            Files.newOutputStream(outputPath).use { out ->
                com.moryjin.moriyumi.core.data.MoriyumiDocxEngine.exportReviewPacketDocx(
                    bookTitle = book.title,
                    authorName = book.author,
                    chapters = notes,
                    output = out,
                )
            }
            postStatusMessage("تم تصدير نسخة المراجعة التحريرية (.docx) ✨")
            notes.size
        }
    }

    suspend fun importAuthorEditorialDocxComments(
        bookId: String,
        sourcePath: Path,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(Files.isRegularFile(sourcePath)) { "الملف المحدد غير موجود." }
            val review = Files.newInputStream(sourcePath).use { stream ->
                com.moryjin.moriyumi.core.data.MoriyumiDocxEngine.importDocxWithComments(
                    input = stream,
                    fallbackTitle = sourcePath.fileName?.toString() ?: "review.docx",
                ).getOrThrow()
            }
            var addedCount = 0
            if (review.comments.isNotEmpty()) {
                repo.updateAuthorStudio { ws ->
                    val existing = ws.reviewCommentsByBookId[bookId].orEmpty()
                    val uniqueIncoming = review.comments.filterNot { nc ->
                        existing.any {
                            it.author == nc.author && it.quotedSnippet == nc.quotedSnippet && it.commentText == nc.commentText
                        }
                    }
                    addedCount = uniqueIncoming.size
                    if (uniqueIncoming.isEmpty()) ws
                    else ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (bookId to (existing + uniqueIncoming)))
                }
            }
            if (review.comments.isEmpty()) {
                postStatusMessage("لم يُعثر على تعليقات هامشية داخل مستند Word.")
            } else {
                postStatusMessage("تم استيراد $addedCount تعليق مراجعة من Word ✨")
            }
            addedCount
        }
    }

    private suspend fun resolveBookChapterNotes(book: com.moryjin.moriyumi.core.model.BookProjectRecord): List<NoteItem> {
        val nowMs = nowProvider()
        val orderedIds = book.chapters.sortedBy { it.orderIndex }.map { it.noteId }
        if (orderedIds.isEmpty()) return emptyList()
        return orderedIds.mapNotNull { id ->
            repo.getNoteById(id, unlockSecret = false)?.takeIf {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
        }
    }

    /**
     * VÆLITH 1.2 «NEON»: Exports the currently active note as a portable `.vaelith` package.
     */
    suspend fun exportActiveNoteAsVaelith(outputPath: Path, passphrase: String? = null): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            flushPendingSave()
            val note = activeEditor.value?.note ?: error("افتح ملاحظة أولاً لتصديرها بصيغة .vaelith.")
            require(!note.isLockedContentUnavailable) { "افتح الملاحظة السرية أولاً قبل تصديرها بصيغة .vaelith." }
            val unlockAt = note.timeCapsuleUnlockAtMs
            require(unlockAt == null || unlockAt <= nowProvider()) {
                "لا يمكن تصدير كبسولة زمنية مغلقة قبل موعد فتحها."
            }
            // Strip all local host paths so Windows user paths never leak in shared .vaelith packages
            val sanitizedNote = note.copy(
                attachments = emptyList(),
                sourcePdfUri = null,
                sourcePdfPage = null,
                treeNodeImageUri = null,
            )
            val bytes = com.moryjin.moriyumi.core.data.VaelithNotePackageEngine.encodePackage(
                note = sanitizedNote,
                passphrase = passphrase?.takeIf { it.isNotBlank() },
            )
            outputPath.parent?.let { Files.createDirectories(it) }
            Files.write(outputPath, bytes)
            postStatusMessage("تم تصدير حزمة .vaelith بنجاح ✨")
        }
    }

    /**
     * VÆLITH 1.2 «NEON»: Imports a plain or password-protected `.vaelith` portable note package safely off-EDT.
     */
    suspend fun importVaelithPackage(sourcePath: Path, passphrase: String? = null): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(Files.isRegularFile(sourcePath)) { "الملف المحدد غير موجود." }
            val fileSize = Files.size(sourcePath)
            require(fileSize in 1L..60L * 1024L * 1024L) { "حجم حزمة .vaelith يتجاوز الحد الآمن (60 MB)." }
            val raw = Files.readAllBytes(sourcePath)
            val isEncrypted = com.moryjin.moriyumi.core.data.VaelithNotePackageEngine.isEncryptedPackage(raw)
            if (!isEncrypted) {
                require(fileSize <= 20L * 1024L * 1024L) { "حجم حزمة .vaelith غير المشفّرة يتجاوز الحد الآمن (20 MB)." }
            }
            val decoded = com.moryjin.moriyumi.core.data.VaelithNotePackageEngine
                .decodePackage(raw, passphrase?.takeIf { it.isNotBlank() })
                .getOrThrow()
            val now = System.currentTimeMillis()
            val imported = decoded.payload.note.copy(
                id = UUID.randomUUID().toString(),
                folderId = null,
                treeId = null,
                parentNoteId = null,
                attachments = emptyList(),
                sourcePdfUri = null,
                sourcePdfPage = null,
                treeNodeImageUri = null,
                isSecretLocked = false,
                isLockedContentUnavailable = false,
                reminderAtMs = null,
                isStatusBarPinned = false,
                createdAtMs = now,
                updatedAtMs = now,
                isTrashed = false,
                trashedAtMs = null,
            )
            repo.upsertNote(imported)
            openNote(imported.id)
            postStatusMessage("تم استيراد ملاحظة فاليث بنجاح: ${imported.title.ifBlank { "ملاحظة فاليث" }} ✨")
            imported.id
        }
    }

    private fun isTimeCapsuleCurrentlyLocked(note: NoteItem): Boolean =
        note.timeCapsuleUnlockAtMs?.let { it > nowProvider() } == true

    private fun applyFilters(
        summaries: List<NoteSummary>,
        filter: NotesFilterState,
        matchedIds: Set<String>?,
    ): List<NoteSummary> = summaries.filter { s ->
        if (matchedIds != null && s.id !in matchedIds) return@filter false
        if (filter.folderId != null && s.folderId != filter.folderId) return@filter false
        if (filter.tagId != null && filter.tagId !in s.tagIds) return@filter false
        if (filter.colorHex != null && !s.colorHex.equals(filter.colorHex, ignoreCase = true)) return@filter false
        if (filter.moodEmoji != null && s.moodEmoji != filter.moodEmoji) return@filter false
        if (filter.onlyFavorites && !s.isFavorite) return@filter false
        if (filter.noteKind != null && s.noteKind != filter.noteKind) return@filter false
        true
    }

    private suspend fun computeBacklinks(note: NoteItem): List<NoteSummary> {
        if (note.isSecretLocked || isTimeCapsuleCurrentlyLocked(note) || note.title.isBlank()) return emptyList()
        val nowMs = nowProvider()
        val allActive = repo.getAllActiveNotesOnce(unlockSecrets = false)
            .filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
        val matches = MoriyumiKnowledgeEngine.findBacklinks(note, allActive)
        val summaryById = repo.activeSummaries.value.associateBy { it.id }
        return matches.mapNotNull { m -> summaryById[m.sourceNote.id] }
    }

    private suspend fun recordWritingDelta(note: NoteItem) {
        val currentWords = countWords("${note.title} ${note.content}")
        val previousWords = lastSavedWordCountByNoteId.put(note.id, currentWords) ?: currentWords
        val addedWords = (currentWords - previousWords).coerceAtLeast(0)
        if (addedWords <= 0) return

        val now = nowProvider()
        val todayKey = formatDateKey(now)
        val yesterdayKey = formatDateKey(now - 86_400_000L)
        var unlockedSticker: com.moryjin.moriyumi.core.model.StickerDef? = null
        var dailyGoalJustReached = false
        repo.updateGamification { state ->
            val wasGoalMet = state.dailyWordsDate == todayKey && state.dailyWordsToday >= state.dailyWordGoal
            val (nextState, newlyUnlocked) = MoriyumiGamificationEngine.recordWritingSession(
                current = state,
                addedWords = addedWords,
                todayKey = todayKey,
                yesterdayKey = yesterdayKey,
            )
            if (newlyUnlocked != null) {
                unlockedSticker = newlyUnlocked
            }
            if (!wasGoalMet && nextState.dailyWordsDate == todayKey && nextState.dailyWordsToday >= nextState.dailyWordGoal) {
                dailyGoalJustReached = true
            }
            nextState
        }
        if (!repo.settings.value.quietAchievements) {
            val sticker = unlockedSticker
            if (sticker != null) {
                achievementSoundPlayer.playForRarity(sticker.rarity)
                postStatusMessage("إنجاز جديد: ${sticker.nameAr} ✨")
            } else if (dailyGoalJustReached) {
                achievementSoundPlayer.playDailyGoalFanfare()
                postStatusMessage("حققت هدفك اليومي في الكتابة! ✨")
            }
        }
    }

    private suspend fun maybeMirrorNote(note: NoteItem) {
        if (note.isSecretLocked || note.isLockedContentUnavailable || isTimeCapsuleCurrentlyLocked(note)) return
        val settings = repo.settings.value
        if (!settings.markdownMirrorAutoSync || settings.markdownMirrorDir.isBlank()) return
        runCatching {
            mirrorService.syncNoteToFolder(note, Path.of(settings.markdownMirrorDir))
        }
    }

    private suspend fun maybeRemoveMirroredNote(noteId: String) {
        val settings = repo.settings.value
        if (!settings.markdownMirrorAutoSync || settings.markdownMirrorDir.isBlank()) return
        runCatching {
            mirrorService.removeMirroredNote(noteId, Path.of(settings.markdownMirrorDir))
        }
    }

    private fun detectAttachmentType(path: Path): AttachmentType {
        val ext = path.fileName?.toString()?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        return when (ext) {
            "png", "jpg", "jpeg", "webp", "gif", "bmp" -> AttachmentType.IMAGE
            "wav", "mp3", "m4a", "ogg", "flac", "aac" -> AttachmentType.AUDIO
            "pdf" -> AttachmentType.PDF
            "docx", "doc" -> AttachmentType.DOCX
            else -> AttachmentType.MARKDOWN
        }
    }

    private fun formatDateKey(timeMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMs))

    private fun arabicDayName(timeMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timeMs }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> "السبت"
            Calendar.SUNDAY -> "الأحد"
            Calendar.MONDAY -> "الإثنين"
            Calendar.TUESDAY -> "الثلاثاء"
            Calendar.WEDNESDAY -> "الأربعاء"
            Calendar.THURSDAY -> "الخميس"
            Calendar.FRIDAY -> "الجمعة"
            else -> ""
        }
    }

    companion object {
        private const val AUTO_SAVE_DEBOUNCE_MS = 700L
        private const val MAX_TEXT_IMPORT_BYTES = 16L * 1024L * 1024L

        /**
         * Reads Markdown / text files across all common Windows encodings without throwing
         * [java.nio.charset.MalformedInputException]:
         * UTF-8 (with or without BOM), UTF-16LE/BE (Windows Notepad), Windows-1256 (Arabic ANSI),
         * and ISO-8859-1 fallback.
         */
        internal fun readTextFileSmartEncoding(path: Path): String {
            val bytes = Files.readAllBytes(path)
            if (bytes.isEmpty()) return ""
            // UTF-8 BOM
            if (bytes.size >= 3 &&
                bytes[0] == 0xEF.toByte() &&
                bytes[1] == 0xBB.toByte() &&
                bytes[2] == 0xBF.toByte()
            ) {
                return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            }
            // UTF-16LE BOM
            if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            }
            // UTF-16BE BOM
            if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            }
            // Strict UTF-8 decoding first
            val utf8Result = runCatching {
                val decoder = Charsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
            }.getOrNull()
            if (utf8Result != null) return utf8Result.removePrefix("\uFEFF")

            // Arabic Windows-1256 ANSI fallback (common on Windows Notepad / legacy Arabic docs)
            val cp1256 = runCatching {
                String(bytes, java.nio.charset.Charset.forName("windows-1256"))
            }.getOrNull()
            if (cp1256 != null) return cp1256

            return String(bytes, Charsets.ISO_8859_1)
        }
    }
}
