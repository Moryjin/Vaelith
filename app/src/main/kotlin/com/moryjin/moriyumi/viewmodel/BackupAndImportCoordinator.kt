package com.moryjin.moriyumi.viewmodel

import com.moryjin.moriyumi.core.model.tr

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.moryjin.moriyumi.IntentInputValidator
import com.moryjin.moriyumi.MoriyumiPdfEngine
import com.moryjin.moriyumi.MoriyumiStickyNoteWidget
import com.moryjin.moriyumi.NoteReminderScheduler
import com.moryjin.moriyumi.core.data.ImageSafetyValidator
import com.moryjin.moriyumi.core.data.MoriyumiBackupEngine
import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.data.MoriyumiMarkdownVaultEngine
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.StickerDef
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID

class VaultLockedForRestoreException(message: String) : IllegalStateException(message)

/**
 * Isolated coordinator for offline document/media import (DOCX, PDF, Markdown, Images),
 * encrypted MYV3/MYV2 backup export/restore, Obsidian ZIP export, and SAF Markdown mirror.
 */
internal class BackupAndImportCoordinator(
    private val appContext: Context,
    private val storage: MoriyumiStorage,
    private val todayDateKeyProvider: () -> String,
    private val onOpenTab: (String) -> Unit,
    private val onStickerUnlocked: (StickerDef) -> Unit,
    private val onRefreshStickyWidget: () -> Unit,
) {
    suspend fun importDocumentFromUri(
        uri: Uri,
        folderId: String? = null,
        canCommit: () -> Boolean = { true },
    ): Result<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(canCommit()) { tr("تم إلغاء الاستيراد بسبب قفل الخزنة") }
                val fileName = resolveFileName(uri)
                val lower = fileName.lowercase(Locale.ROOT)
                val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase(Locale.ROOT)

                val imported = when {
                    lower.endsWith(".docx") || mime.contains("wordprocessingml") -> {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            MoriyumiDocxEngine.importDocx(stream, fileName).getOrThrow()
                        } ?: error(tr("تعذر قراءة ملف Word"))
                    }
                    lower.endsWith(".pdf") || mime.contains("pdf") -> {
                        val size = queryUriSizeBytes(uri)
                        require(size <= MAX_IMPORT_PDF_BYTES) { tr("حجم ملف PDF يتجاوز الحد الآمن (50 ميجابايت)") }
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            MoriyumiPdfEngine.importPdfText(appContext, stream, fileName).getOrThrow()
                        } ?: error(tr("تعذر قراءة ملف PDF"))
                    }
                    else -> {
                        val size = queryUriSizeBytes(uri)
                        require(size <= MAX_IMPORT_TEXT_BYTES) { tr("حجم الملف النصي يتجاوز الحد الآمن (15 ميجابايت)") }
                        val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            readBoundedBytes(stream, MAX_IMPORT_TEXT_BYTES)
                        } ?: error(tr("تعذر قراءة الملف النصي"))
                        MoriyumiMarkdownVaultEngine.importMarkdownSafe(fileName, rawBytes).getOrThrow()
                    }
                }

                val attList = if (imported.sourceFormat == "PDF") {
                    listOf(
                        NoteAttachment(
                            id = "att-${UUID.randomUUID()}",
                            type = AttachmentType.PDF,
                            name = fileName,
                            uri = uri.toString(),
                        ),
                    )
                } else {
                    emptyList()
                }

                val id = "note-${UUID.randomUUID()}"
                val now = System.currentTimeMillis()
                require(canCommit()) { tr("تم إلغاء الاستيراد بسبب قفل الخزنة") }
                storage.saveNote(
                    NoteItem(
                        id = id,
                        title = imported.title,
                        content = imported.content,
                        folderId = folderId,
                        attachments = attList,
                        createdAtMs = now,
                        updatedAtMs = now,
                    ),
                )
                onOpenTab(id)

                var unlocked: StickerDef? = null
                storage.updateGamification { cur ->
                    val (next, st) = MoriyumiGamificationEngine.unlockMilestoneSticker(cur, StickerRarity.RARE)
                    unlocked = st
                    next
                }
                unlocked?.let(onStickerUnlocked)
                id to imported.title
            }
        }

    suspend fun exportVaultAsObsidianZip(output: OutputStream) = withContext(Dispatchers.IO) {
        val (notes, flds, _) = storage.snapshotAllForBackup()
        MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(notes, flds, output)
    }

    suspend fun exportBackupJson(passphrase: String? = null): String = withContext(Dispatchers.Default) {
        val includeSecrets = !passphrase.isNullOrBlank()
        // Auto-unlock device-keystore DEK when App Lock is OFF (fails closed and returns null if PIN-protected)
        if (includeSecrets && !storage.secretKeyManager.isUnlocked()) {
            val provisioned = storage.secretKeyManager.getOrProvisionActiveDekForWrite()
            MoriyumiSecurityEngine.wipe(provisioned)
        }
        val (notes, flds, tgs) = storage.snapshotAllForBackup(includeDecryptedSecrets = includeSecrets)
        val nowMs = System.currentTimeMillis()
        val safeNotes = if (includeSecrets) {
            val lockedUnavailable = notes.count { it.isSecretLocked && it.isLockedContentUnavailable }
            if (lockedUnavailable > 0) {
                throw VaultLockedForRestoreException(
                    tr("يجب فتح القفل أولاً لتضمين الملاحظات السرية داخل النسخة المشفّرة"),
                )
            }
            notes
        } else {
            notes.filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
        }
        val excludedNoteIds = if (!passphrase.isNullOrBlank()) {
            emptySet()
        } else {
            notes.filter { it.isSecretLocked || (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs }
                .map { it.id }
                .toSet()
        }
        val gam = storage.currentGamificationOnce()
        val rawAuthorStudio = storage.currentAuthorStudioOnce()
        val authorStudio = if (excludedNoteIds.isEmpty()) {
            rawAuthorStudio
        } else {
            val booksReferencingExcluded = rawAuthorStudio.books
                .filter { bk -> bk.chapters.any { it.noteId in excludedNoteIds } }
                .map { it.id }
                .toSet()
            rawAuthorStudio.copy(
                books = rawAuthorStudio.books.map { bk ->
                    val filtered = bk.chapters.filterNot { it.noteId in excludedNoteIds }
                    if (filtered.size == bk.chapters.size) bk
                    else bk.copy(chapters = filtered.mapIndexed { i, ch -> ch.copy(orderIndex = i) })
                },
                entities = rawAuthorStudio.entities.map { ent ->
                    if (ent.linkedNoteId in excludedNoteIds) ent.copy(linkedNoteId = null) else ent
                },
                timelineEvents = rawAuthorStudio.timelineEvents.map { ev ->
                    if (ev.linkedChapterNoteId in excludedNoteIds) ev.copy(linkedChapterNoteId = null) else ev
                },
                mapPins = rawAuthorStudio.mapPins.map { pin ->
                    if (pin.linkedNoteId in excludedNoteIds) pin.copy(linkedNoteId = null) else pin
                },
                reviewCommentsByBookId = rawAuthorStudio.reviewCommentsByBookId.filterKeys { it !in booksReferencingExcluded },
            )
        }
        val allDiagrams = storage.getAllDiagramsOnce()
        val allNotebooks = storage.getAllInkNotebooksOnce()
        val allCards = storage.getAllFlashcardsOnce().filterNot { it.noteId in excludedNoteIds }
        val allPlanets = storage.getAllCustomPlanetsOnce()
        val allSnapshots = storage.getAllSnapshotsOnce().filterNot { it.noteId in excludedNoteIds }
        val raw = MoriyumiBackupEngine.encode(
            MoriyumiBackupBundle(
                version = 7,
                notes = safeNotes,
                folders = flds,
                tags = tgs,
                diagrams = allDiagrams,
                inkNotebooks = allNotebooks,
                flashcards = allCards,
                customPlanets = allPlanets,
                gamification = gam,
                authorStudio = authorStudio,
                snapshots = allSnapshots,
            ),
        )
        if (!passphrase.isNullOrBlank()) MoriyumiSecurityEngine.encryptBackupV4(raw, passphrase) else raw
    }

    suspend fun importBackupJson(payload: String, passphrase: String? = null): Result<Int> = withContext(Dispatchers.Default) {
        runCatching {
            val trimmed = payload.trim()
            val plain = if (trimmed.startsWith("MYV4:") || trimmed.startsWith("MYV3:") || trimmed.startsWith("MYV2:")) {
                require(!passphrase.isNullOrBlank()) { tr("هذه النسخة مشفّرة وتتطلب كلمة المرور") }
                MoriyumiSecurityEngine.decryptAesGcmHex(trimmed, passphrase).getOrThrow()
            } else {
                payload
            }
            val bundle = MoriyumiBackupEngine.decode(plain).getOrThrow()
            if (bundle.notes.any { it.isSecretLocked } && !storage.secretKeyManager.isUnlocked()) {
                // On fresh installs / vaults with App Lock OFF, safely provision/unwrap device DEK automatically;
                // when PIN protection IS configured, getOrProvisionActiveDekForWrite() fails closed and returns null.
                val provisioned = storage.secretKeyManager.getOrProvisionActiveDekForWrite()
                MoriyumiSecurityEngine.wipe(provisioned)
                if (!storage.secretKeyManager.isUnlocked()) {
                    throw VaultLockedForRestoreException(tr("يجب فتح القفل أولاً لاستعادة الملاحظات السرية"))
                }
            }
            val restoreResult = storage.restoreFromBackup(
                notes = bundle.notes,
                folders = bundle.folders,
                tags = bundle.tags,
                gam = bundle.gamification,
                diagrams = bundle.diagrams,
                inkNotebooks = bundle.inkNotebooks,
                flashcards = bundle.flashcards,
                customPlanets = bundle.customPlanets,
                authorStudio = bundle.authorStudio,
                snapshots = bundle.snapshots,
            )
            // Reconcile AlarmManager strictly against the final persisted Room state of applied notes:
            // skipped older backup notes never overwrite or resurrect local schedules, and applied notes
            // whose reminders were removed or trashed have their stale alarms cancelled immediately.
            val nowMs = System.currentTimeMillis()
            val finalAppliedNotes = restoreResult.appliedNoteIds.mapNotNull { id -> storage.getNoteById(id) }
            NoteReminderScheduler.planReminderSyncForNotes(finalAppliedNotes, nowMs).forEach { action ->
                when (action) {
                    is NoteReminderScheduler.ReminderSyncAction.Schedule -> {
                        if (action.updatePersistedAtMs) {
                            storage.updateNoteReminderAt(action.noteId, action.triggerAtMs)
                        }
                        NoteReminderScheduler.scheduleReminder(
                            appContext,
                            action.noteId,
                            action.triggerAtMs,
                            action.repeat,
                        )
                    }
                    is NoteReminderScheduler.ReminderSyncAction.Cancel -> {
                        NoteReminderScheduler.cancelReminder(appContext, action.noteId)
                    }
                }
            }
            onRefreshStickyWidget()
            restoreResult.appliedNoteIds.size
        }
    }

    suspend fun copyImageUriToLocalFile(sourceUri: Uri): Pair<String, Long>? = withContext(Dispatchers.IO) {
        var outFile: File? = null
        runCatching {
            val resolvedMime = runCatching { appContext.contentResolver.getType(sourceUri) }.getOrNull()
            IntentInputValidator.validateSharedImageUri(
                declaredMime = resolvedMime ?: "image/*",
                scheme = sourceUri.scheme,
                authority = sourceUri.authority,
                appPackageName = appContext.packageName,
                resolvedMime = resolvedMime,
            ).getOrThrow()
            val reportedSize = queryUriSizeBytes(sourceUri)
            require(reportedSize <= MAX_IMPORT_IMAGE_BYTES) { tr("حجم الصورة يتجاوز الحد المسموح (25 ميجابايت)") }
            val mediaDir = File(appContext.filesDir, "moriyumi_media").apply { mkdirs() }
            val buf = ByteArray(16 * 1024)
            var totalBytes = 0L
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                val firstRead = input.read(buf)
                require(firstRead > 0) { tr("ملف الصورة فارغ") }
                val detected = ImageSafetyValidator.detectImageFormat(buf, firstRead)
                    ?: error(tr("صيغة الملف ليست صورة مدعومة"))
                val target = File(
                    mediaDir,
                    "img_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.${detected.extension}",
                )
                outFile = target
                target.outputStream().use { output ->
                    output.write(buf, 0, firstRead)
                    totalBytes += firstRead
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_IMPORT_IMAGE_BYTES) {
                            error(tr("حجم الصورة يتجاوز الحد المسموح (25 ميجابايت)"))
                        }
                        output.write(buf, 0, read)
                    }
                }
            } ?: return@withContext null

            val finalFile = outFile ?: return@withContext null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(finalFile.absolutePath, opts)
            ImageSafetyValidator
                .validateImageDimensions(opts.outWidth, opts.outHeight)
                .getOrThrow()
            finalFile.absolutePath to finalFile.length()
        }.onFailure {
            runCatching { outFile?.delete() }
        }.getOrNull()
    }

    suspend fun createOrAttachSharedImage(sourceUri: Uri, targetNoteId: String? = null): String? {
        val copied = copyImageUriToLocalFile(sourceUri) ?: return null
        val (localPath, sizeBytes) = copied
        val attachment = NoteAttachment(
            id = UUID.randomUUID().toString(),
            type = AttachmentType.IMAGE,
            name = tr("صورة مرفقة"),
            uri = localPath,
            sizeBytes = sizeBytes,
        )
        val now = System.currentTimeMillis()
        val existing = if (!targetNoteId.isNullOrBlank()) storage.getNoteById(targetNoteId) else null
        return if (existing != null) {
            storage.saveNote(existing.copy(attachments = existing.attachments + attachment, updatedAtMs = now))
            onRefreshStickyWidget()
            existing.id
        } else {
            val id = UUID.randomUUID().toString()
            val note = NoteItem(
                id = id,
                title = "",
                content = "",
                attachments = listOf(attachment),
                calendarDateKey = todayDateKeyProvider(),
                createdAtMs = now,
                updatedAtMs = now,
            )
            storage.saveNote(note)
            onRefreshStickyWidget()
            id
        }
    }

    suspend fun mirrorVaultMarkdownToSafFolder(treeUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val nowMs = System.currentTimeMillis()
            val (notes, _, _) = storage.snapshotAllForBackup()
            val active = notes.filter {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val existingChildren = HashMap<String, Uri>()
            runCatching {
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                appContext.contentResolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    ),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        if (idIdx >= 0 && nameIdx >= 0) {
                            val childId = cursor.getString(idIdx)
                            val childName = cursor.getString(nameIdx)
                            if (!childId.isNullOrBlank() && !childName.isNullOrBlank()) {
                                existingChildren[childName] = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            }
                        }
                    }
                }
            }
            var count = 0
            val usedNames = HashSet<String>()
            val existingTaskRegex = Regex("""^\s*[-*]\s+\[[ xX]\]\s+(.+)$""")
            active.forEach { note ->
                val safeName = deriveDisplayTitle(note.title, note.content)
                    .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                    .trim().trimEnd('.')
                    .take(48)
                    .ifBlank { "note" }
                val idSuffix = note.id.removePrefix("note-").replace(Regex("""[^A-Za-z0-9]"""), "").take(8)
                    .ifBlank { note.id.takeLast(8) }
                var candidateName = "${safeName}_${idSuffix}.md"
                var collisionIdx = 1
                while (candidateName.lowercase() in usedNames) {
                    candidateName = "${safeName}_${idSuffix}_${collisionIdx++}.md"
                }
                usedNames.add(candidateName.lowercase())
                val fileName = candidateName
                val targetUri = existingChildren[fileName] ?: DocumentsContract.createDocument(
                    appContext.contentResolver,
                    parentDocUri,
                    "text/markdown",
                    fileName,
                )
                if (targetUri != null) {
                    appContext.contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                        val bodyBuilder = StringBuilder()
                        bodyBuilder.append("# ").append(deriveDisplayTitle(note.title, note.content)).append("\n\n")
                        val trimmed = note.content.trim()
                        if (trimmed.isNotEmpty()) {
                            bodyBuilder.append(trimmed).append("\n")
                        }
                        val existingTasks = if (trimmed.isEmpty()) {
                            emptySet()
                        } else {
                            trimmed.lines().mapNotNull { line ->
                                existingTaskRegex.matchEntire(line)?.groupValues?.get(1)?.trim()
                            }.toHashSet()
                        }
                        val extraChecklist = note.checklistItems.filterNot { it.text.trim() in existingTasks }
                        if (extraChecklist.isNotEmpty()) {
                            if (trimmed.isNotEmpty()) bodyBuilder.append("\n")
                            extraChecklist.forEach { item ->
                                bodyBuilder.append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append("\n")
                            }
                        }
                        out.write(bodyBuilder.toString().toByteArray(Charsets.UTF_8))
                    }
                    existingChildren[fileName] = targetUri
                    count++
                }
            }
            // Remove stale mirrored `.md` files belonging to renamed, trashed, or newly secret-locked notes
            val mirroredPattern = Regex("""^.+_[A-Za-z0-9]{6,8}(?:_\d+)?\.md$""")
            existingChildren.forEach { (existingName, existingUri) ->
                if (existingName.lowercase() !in usedNames && mirroredPattern.matches(existingName)) {
                    runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, existingUri) }
                }
            }
            storage.updateSettings { it.copy(safMirrorTreeUri = treeUri.toString()) }
            count
        }
    }

    private fun resolveFileName(uri: Uri): String {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !c.isNull(idx)) {
                        val name = c.getString(idx)?.trim()
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: tr("مستند_مستورد.md")
    }

    private fun queryUriSizeBytes(uri: Uri): Long {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx)
                }
            }
        }
        return -1L
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            require(total <= maxBytes) { tr("حجم الملف النصي يتجاوز الحد الآمن") }
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    companion object {
        private const val MAX_IMPORT_TEXT_BYTES = 15L * 1024L * 1024L
        private const val MAX_IMPORT_PDF_BYTES = 50L * 1024L * 1024L
        private const val MAX_IMPORT_IMAGE_BYTES = 25L * 1024L * 1024L
    }
}
