package com.moryjin.vaelith.desktop.storage

import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.MoriyumiMarkdownVaultEngine
import com.moryjin.moriyumi.core.model.MoriyumiBackupBundle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.vaelith.desktop.platform.DesktopPaths
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.PlatformSecretProtectorFactory
import com.moryjin.vaelith.desktop.win32.SecretProtector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.sqlite.mc.SQLiteMCSqlCipherConfig
import java.io.BufferedOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.sql.DriverManager
import java.util.Locale
import java.util.UUID

/**
 * Summary returned after importing a `.mori` (`MYV3` / legacy `MYV2`) or plain JSON v2–v7 backup.
 */
data class BackupImportReport(
    val version: Int,
    val notesCount: Int,
    val foldersCount: Int,
    val tagsCount: Int,
    val diagramsCount: Int,
    val inkNotebooksCount: Int,
    val flashcardsCount: Int,
    val customPlanetsCount: Int,
    val externalUnresolvedMediaCount: Int,
)

/**
 * Confined, offline-safe attachment path resolver:
 * - Strictly rejects UNC paths (`\\server\share`, `//server/share`) and `file://` URIs with a host/authority
 *   to guarantee zero outbound Windows SMB / NTLMv2 connections during backup import.
 * - Strictly confines resolution to `<vaultDir>/attachments/` so crafted URIs can never point to
 *   internal vault files (`vaelith.db`, `vault.key.pin`, `vault.key.dpapi`) or arbitrary host files.
 */
fun resolveConfinedAttachmentPath(vaultDir: Path, uri: String): Path? {
    val trimmed = uri.trim()
    if (trimmed.isEmpty()) return null
    // Block Windows/POSIX UNC network paths BEFORE any Path/Files syscall
    if (trimmed.startsWith("\\\\") || trimmed.startsWith("//")) return null

    val lower = trimmed.lowercase(Locale.ROOT)
    if (lower.startsWith("content://") ||
        lower.startsWith("android.resource://") ||
        lower.startsWith("http://") ||
        lower.startsWith("https://") ||
        lower.startsWith("/data/user/") ||
        lower.startsWith("/data/data/") ||
        lower.startsWith("/storage/emulated/") ||
        lower.startsWith("/sdcard/")
    ) {
        return null
    }

    val attachmentsDir = vaultDir.toAbsolutePath().normalize().resolve("attachments").normalize()
    val realAttachmentsDir = runCatching {
        if (Files.isDirectory(attachmentsDir, LinkOption.NOFOLLOW_LINKS)) attachmentsDir.toRealPath() else null
    }.getOrNull() ?: return null

    fun isConfinedRegularFile(candidate: Path): Boolean {
        val norm = candidate.toAbsolutePath().normalize()
        if (!norm.startsWith(attachmentsDir) || norm == attachmentsDir) return false
        return runCatching {
            if (Files.isSymbolicLink(norm)) return@runCatching false
            if (!Files.isRegularFile(norm, LinkOption.NOFOLLOW_LINKS)) return@runCatching false
            val real = norm.toRealPath()
            real.startsWith(realAttachmentsDir) && real != realAttachmentsDir
        }.getOrDefault(false)
    }

    if (lower.startsWith("file://")) {
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!parsed.host.isNullOrBlank() || !parsed.authority.isNullOrBlank()) return null
        val filePath = runCatching { Path.of(parsed).toAbsolutePath().normalize() }.getOrNull() ?: return null
        if (isConfinedRegularFile(filePath)) {
            return filePath
        }
        // Portable fallback for legacy desktop file:// URIs moved to another PC or USB drive letter
        val fileName = filePath.fileName?.toString()?.takeIf { it.isNotBlank() && it != "." && it != ".." } ?: return null
        val fallback = attachmentsDir.resolve(fileName).normalize()
        return if (isConfinedRegularFile(fallback)) {
            fallback
        } else {
            null
        }
    }

    val candidate = runCatching { Path.of(trimmed) }.getOrNull() ?: return null
    if (candidate.isAbsolute) {
        val normalized = candidate.toAbsolutePath().normalize()
        return if (isConfinedRegularFile(normalized)) {
            normalized
        } else {
            null
        }
    }

    val relativeToAttachments = when {
        trimmed.startsWith("attachments/", ignoreCase = true) -> trimmed.substring("attachments/".length)
        trimmed.startsWith("attachments\\", ignoreCase = true) -> trimmed.substring("attachments\\".length)
        else -> trimmed
    }
    if (relativeToAttachments.isBlank()) return null
    val inAttachments = runCatching { attachmentsDir.resolve(relativeToAttachments).normalize() }.getOrNull() ?: return null
    return if (isConfinedRegularFile(inAttachments)) {
        inAttachments
    } else {
        null
    }
}

fun isLocalAttachmentAvailable(vaultDir: Path, uri: String): Boolean =
    resolveConfinedAttachmentPath(vaultDir, uri) != null

/**
 * Offline backup, Android v7 `MYV3` / legacy `MYV2` `.mori` compatibility,
 * Obsidian ZIP export, and Portable USB bundle builder.
 */
class VaelithBackupService(
    private val repo: DesktopVaultRepository,
    private val keyManager: VaultKeyManager,
) {
    suspend fun exportMoriV3(targetFile: Path, passphrase: String) = withContext(Dispatchers.IO) {
        require(passphrase.isNotBlank()) { "Passphrase must not be blank for encrypted backup" }
        val bundle = repo.exportBackupBundle(unlockSecrets = true)
        val rawJson = COMPACT_BACKUP_JSON.encodeToString(bundle)
        val encryptedEnvelope = MoriyumiSecurityEngine.encryptBackupV4(rawJson, passphrase)
        atomicWriteBytes(targetFile, encryptedEnvelope.toByteArray(Charsets.UTF_8))
    }

    suspend fun exportPlainJson(targetFile: Path) = withContext(Dispatchers.IO) {
        val bundle = repo.exportBackupBundle(unlockSecrets = false)
        val nowMs = System.currentTimeMillis()
        // SEC-06: never write secret-locked notes, sealed Time Capsules, their flashcards, snapshots, or author studio metadata into plaintext JSON backups
        val excludedNoteIds = bundle.notes.filter {
            it.isSecretLocked || (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
        }.map { it.id }.toSet()
        val safeAuthorStudio = if (excludedNoteIds.isEmpty()) {
            bundle.authorStudio
        } else {
            val affectedBookIds = bundle.authorStudio.books
                .filter { bk -> bk.chapters.any { it.noteId in excludedNoteIds } }
                .map { it.id }
                .toSet()
            bundle.authorStudio.copy(
                books = bundle.authorStudio.books.map { bk ->
                    val filtered = bk.chapters.filterNot { it.noteId in excludedNoteIds }
                    if (filtered.size == bk.chapters.size) bk
                    else bk.copy(chapters = filtered.mapIndexed { i, ch -> ch.copy(orderIndex = i) })
                },
                entities = bundle.authorStudio.entities.map { ent ->
                    if (ent.linkedNoteId in excludedNoteIds) ent.copy(linkedNoteId = null) else ent
                },
                timelineEvents = bundle.authorStudio.timelineEvents.map { ev ->
                    if (ev.linkedChapterNoteId in excludedNoteIds) ev.copy(linkedChapterNoteId = null) else ev
                },
                mapPins = bundle.authorStudio.mapPins.map { pin ->
                    if (pin.linkedNoteId in excludedNoteIds) pin.copy(linkedNoteId = null) else pin
                },
                reviewCommentsByBookId = bundle.authorStudio.reviewCommentsByBookId.filterKeys { it !in affectedBookIds },
            )
        }
        val safeBundle = bundle.copy(
            notes = bundle.notes.filterNot { it.id in excludedNoteIds },
            flashcards = bundle.flashcards.filterNot { it.noteId in excludedNoteIds },
            snapshots = bundle.snapshots.filterNot { it.noteId in excludedNoteIds },
            authorStudio = safeAuthorStudio,
        )
        val rawJson = EXPORT_BACKUP_JSON.encodeToString(safeBundle)
        atomicWriteBytes(targetFile, rawJson.toByteArray(Charsets.UTF_8))
    }

    suspend fun importMoriOrJson(
        sourceFile: Path,
        passphrase: String? = null,
    ): BackupImportReport = withContext(Dispatchers.IO) {
        require(Files.isRegularFile(sourceFile)) { "Backup file does not exist: $sourceFile" }
        val size = Files.size(sourceFile)
        require(size in 1L..MAX_BACKUP_FILE_BYTES) {
            "Backup file is empty or exceeds maximum supported size"
        }

        val rawText = Files.readString(sourceFile, Charsets.UTF_8)
            .trimStart('\uFEFF')
            .trim()
        require(rawText.isNotEmpty()) { "Backup file is empty" }

        val plainJson = if (rawText.startsWith("MYV4:") || rawText.startsWith("MYV3:") || rawText.startsWith("MYV2:")) {
            require(!passphrase.isNullOrBlank()) { "هذه النسخة مشفّرة وتتطلب كلمة المرور" }
            MoriyumiSecurityEngine.decryptAesGcmHex(rawText, passphrase).getOrThrow()
        } else {
            rawText
        }

        val bundle = decodeBundleStrictly(plainJson).getOrThrow()
        repo.replaceAllFromBackup(bundle)

        val unresolvedCount = countUnresolvedExternalMedia(repo.vaultDir, bundle)
        BackupImportReport(
            version = bundle.version,
            notesCount = bundle.notes.size,
            foldersCount = bundle.folders.size,
            tagsCount = bundle.tags.size,
            diagramsCount = bundle.diagrams.size,
            inkNotebooksCount = bundle.inkNotebooks.size,
            flashcardsCount = bundle.flashcards.size,
            customPlanetsCount = bundle.customPlanets.size,
            externalUnresolvedMediaCount = unresolvedCount,
        )
    }

    suspend fun exportObsidianZip(targetZip: Path): Int = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val activeNotes = repo.getAllActiveNotesOnce(unlockSecrets = false)
        // SEC-06: never export secret-locked, trashed, or sealed Time Capsule notes into plaintext Obsidian ZIP
        val exportable = activeNotes.filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val folders = repo.folders.value

        targetZip.parent?.let { Files.createDirectories(it) }
        val tmpZip = targetZip.resolveSibling("${targetZip.fileName}.${UUID.randomUUID()}.tmp")
        try {
            BufferedOutputStream(
                Files.newOutputStream(
                    tmpZip,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE,
                ),
            ).use { out ->
                MoriyumiMarkdownVaultEngine.exportVaultAsObsidianZip(exportable, folders, out)
            }
            moveAtomically(tmpZip, targetZip)
            exportable.size
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpZip) }
            throw t
        }
    }

    suspend fun exportPortableBundle(
        appImageDir: Path?,
        targetDir: Path,
        dbKeyHex: String,
        secretNoteKey: ByteArray,
        portablePin: String,
    ) = withContext(Dispatchers.IO) {
        val normalizedHex = dbKeyHex.trim().lowercase(Locale.ROOT)
        require(HEX_KEY_64_REGEX.matches(normalizedHex)) {
            "Database key must be a 64-character hex string"
        }
        require(secretNoteKey.size == KEY_BYTES) {
            "Secret note key must be $KEY_BYTES bytes"
        }
        require(MoriyumiSecurityEngine.validateNewPin(portablePin.trim())) {
            "Portable PIN must be between ${MoriyumiSecurityEngine.MIN_NEW_PIN_LENGTH} and 64 characters"
        }

        val normalizedTarget = targetDir.toAbsolutePath().normalize()
        val normalizedVault = repo.vaultDir.toAbsolutePath().normalize()
        val targetDataDir = normalizedTarget.resolve(PORTABLE_DATA_DIR_NAME).normalize()
        require(
            !normalizedTarget.startsWith(normalizedVault) &&
                !normalizedVault.startsWith(normalizedTarget) &&
                !targetDataDir.startsWith(normalizedVault) &&
                !normalizedVault.startsWith(targetDataDir),
        ) {
            "Portable target directory must not overlap with or contain the active vault directory"
        }
        if (appImageDir != null) {
            val normalizedAppImage = appImageDir.toAbsolutePath().normalize()
            require(
                !normalizedTarget.startsWith(normalizedAppImage) &&
                    !normalizedAppImage.startsWith(normalizedTarget),
            ) {
                "Portable target directory must not overlap with appImageDir"
            }
        }

        val sourceDb = normalizedVault.resolve(DB_FILE_NAME)
        require(Files.isRegularFile(sourceDb)) {
            "Source encrypted vault database not found: $sourceDb"
        }

        Files.createDirectories(normalizedTarget)
        Files.createDirectories(targetDataDir)

        // 1. Copy desktop app runtime binaries if provided (skip VaelithData and portable.flag)
        if (appImageDir != null && Files.isDirectory(appImageDir)) {
            copyDirectoryRecursively(
                sourceDir = appImageDir,
                targetDir = normalizedTarget,
                excludedTopLevelNames = setOf(PORTABLE_DATA_DIR_NAME, PORTABLE_FLAG_FILE_NAME),
            )
        }

        // 2. Remove stale SQLite WAL/SHM/journal sidecars and non-portable keyfiles before writing fresh artifacts
        listOf(
            "$DB_FILE_NAME-wal",
            "$DB_FILE_NAME-shm",
            "$DB_FILE_NAME-journal",
            VaultKeyManager.PIN_KEY_FILE,
            VaultKeyManager.DPAPI_KEY_FILE,
            DesktopPlatform.LINUX_OS_KEY_FILE,
        ).forEach { staleFileName ->
            Files.deleteIfExists(targetDataDir.resolve(staleFileName))
        }

        // 3. Checkpoint live SQLCipher WAL on the locked primary DB connection and copy atomically
        val targetDb = targetDataDir.resolve(DB_FILE_NAME)
        repo.exportConsistentDatabaseCopy(targetDb)

        // 4. Copy attachments/ if present
        val sourceAttachments = normalizedVault.resolve(ATTACHMENTS_DIR_NAME)
        if (Files.isDirectory(sourceAttachments)) {
            copyDirectoryRecursively(
                sourceDir = sourceAttachments,
                targetDir = targetDataDir.resolve(ATTACHMENTS_DIR_NAME),
            )
        }

        // 5. Write VaelithData/vault.key.portable re-wrapped with PBKDF2-PIN (cross-PC portable)
        keyManager.exportPortableKeyBundle(
            targetDir = targetDataDir,
            currentDbKeyHex = normalizedHex,
            currentSecretKey = secretNoteKey,
            portablePin = portablePin,
        )

        // 6. Write portable.flag LAST once all portable bundle artifacts are durably in place
        atomicWriteBytes(
            target = normalizedTarget.resolve(PORTABLE_FLAG_FILE_NAME),
            content = "VAELITH-PORTABLE-V1\n".toByteArray(Charsets.UTF_8),
        )
    }

    private fun checkpointSqliteWal(dbPath: Path, normalizedHex: String) {
        Class.forName("org.sqlite.JDBC")
        val props = SQLiteMCSqlCipherConfig.getV4Defaults()
            .withKey("x'$normalizedHex'")
            .build()
            .toProperties()
        val jdbcUrl = "jdbc:sqlite:${dbPath.toAbsolutePath().normalize()}"
        DriverManager.getConnection(jdbcUrl, props).use { conn ->
            conn.createStatement().use { stmt ->
                stmt.execute("PRAGMA busy_timeout = 5000")
                var completed = false
                for (attempt in 1..3) {
                    stmt.executeQuery("PRAGMA wal_checkpoint(TRUNCATE)").use { rs ->
                        if (rs.next()) {
                            val busy = rs.getInt(1)
                            val logFrames = rs.getInt(2)
                            val checkpointedFrames = rs.getInt(3)
                            if (busy == 0 && (logFrames < 0 || logFrames == checkpointedFrames)) {
                                completed = true
                            }
                        }
                    }
                    if (completed) break
                    if (attempt < 3) Thread.sleep(50L)
                }
                check(completed) {
                    "Could not flush SQLite WAL frames cleanly before exporting portable database"
                }
            }
        }
    }

    companion object {
        private const val DB_FILE_NAME = "vaelith.db"
        private const val ATTACHMENTS_DIR_NAME = "attachments"
        private const val PORTABLE_DATA_DIR_NAME = "VaelithData"
        private const val PORTABLE_FLAG_FILE_NAME = "portable.flag"
        private const val KEY_BYTES = 32
        private const val MAX_BACKUP_FILE_BYTES = 64L * 1024L * 1024L
        private val HEX_KEY_64_REGEX = Regex("^[0-9a-f]{64}$")
    }
}

enum class MigrationStatus {
    MIGRATED,
    SKIPPED_NON_EMPTY_VAULT,
    NOT_FOUND,
    CORRUPT_OR_UNREADABLE,
    PASSPHRASE_REQUIRED,
}

data class MigrationReport(
    val status: MigrationStatus,
    val sourceFile: Path? = null,
    val backupFile: Path? = null,
    val migratedNotes: Int = 0,
    val message: String = "",
)

fun defaultLegacySearchRoots(): List<Path> {
    val candidates = mutableListOf<Path>()
    System.getProperty("user.dir")?.takeIf { it.isNotBlank() }?.let {
        runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull()?.let(candidates::add)
    }
    System.getenv("APPDATA")?.takeIf { it.isNotBlank() }?.let {
        runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull()?.let(candidates::add)
    }
    System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }?.let {
        runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull()?.let(candidates::add)
    }
    System.getProperty("user.home")?.takeIf { it.isNotBlank() }?.let {
        runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull()?.let(candidates::add)
    }
    return candidates.distinct()
}

/**
 * Safely detects and migrates legacy Moriyumi v6 `vault.json` / `vault.mori` vaults into
 * VÆLITH Desktop's encrypted SQLCipher repository.
 *
 * Safety guarantees:
 * - Never modifies or deletes the legacy source file under any outcome.
 * - Skips cleanly ([MigrationStatus.SKIPPED_NON_EMPTY_VAULT]) if the destination vault already has active notes.
 * - Creates `<source>.pre-migration.bak` before mutating the destination DB.
 * - Returns [MigrationStatus.CORRUPT_OR_UNREADABLE] on corrupt/partial JSON without altering source or DB.
 */
class LegacyV6VaultMigrator(
    private val dpapi: SecretProtector = PlatformSecretProtectorFactory.createDefault(
        DesktopPaths.resolveVaultLocation().vaultDir,
    ),
) {
    fun detectLegacyVaults(searchRoots: List<Path> = defaultLegacySearchRoots()): List<Path> {
        val found = LinkedHashSet<Path>()
        for (root in searchRoots) {
            val normalizedRoot = runCatching { root.toAbsolutePath().normalize() }.getOrNull() ?: continue
            val candidates = listOf(
                normalizedRoot.resolve("MoriyumiData").resolve("vault.json"),
                normalizedRoot.resolve("MoriyumiData").resolve("vault.mori"),
                normalizedRoot.resolve("Moriyumi").resolve("vault.json"),
                normalizedRoot.resolve("Moriyumi").resolve("vault.mori"),
            )
            for (candidate in candidates) {
                if (runCatching { Files.isRegularFile(candidate) }.getOrDefault(false)) {
                    found.add(candidate.toAbsolutePath().normalize())
                }
            }
        }
        return found.toList()
    }

    suspend fun migrateIfNeeded(
        legacyFile: Path,
        repo: DesktopVaultRepository,
        legacyPassphrase: String? = null,
    ): MigrationReport = withContext(Dispatchers.IO) {
        if (!runCatching { Files.isRegularFile(legacyFile) }.getOrDefault(false)) {
            return@withContext MigrationReport(
                status = MigrationStatus.NOT_FOUND,
                sourceFile = legacyFile,
                message = "Legacy vault file not found",
            )
        }

        if (repo.activeSummaries.value.isNotEmpty() || repo.getAllActiveNotesOnce().isNotEmpty()) {
            return@withContext MigrationReport(
                status = MigrationStatus.SKIPPED_NON_EMPTY_VAULT,
                sourceFile = legacyFile,
                message = "Destination vault already contains active notes; skipping legacy migration",
            )
        }

        val rawBytes = runCatching {
            val size = Files.size(legacyFile)
            if (size <= 0L || size > MAX_LEGACY_VAULT_BYTES) return@runCatching null
            Files.readAllBytes(legacyFile)
        }.getOrNull() ?: return@withContext MigrationReport(
            status = MigrationStatus.CORRUPT_OR_UNREADABLE,
            sourceFile = legacyFile,
            message = "Legacy vault file is empty, unreadable, or exceeds safe size",
        )

        val decodedText = resolveLegacyPayloadText(rawBytes)
            ?: return@withContext MigrationReport(
                status = MigrationStatus.CORRUPT_OR_UNREADABLE,
                sourceFile = legacyFile,
                message = "Legacy vault file could not be decoded as JSON, MYV2/MYV3, or DPAPI payload",
            )

        val plainJson = if (decodedText.startsWith("MYV4:") || decodedText.startsWith("MYV3:") || decodedText.startsWith("MYV2:")) {
            if (legacyPassphrase.isNullOrBlank()) {
                return@withContext MigrationReport(
                    status = MigrationStatus.PASSPHRASE_REQUIRED,
                    sourceFile = legacyFile,
                    message = "Legacy vault file is encrypted and requires a passphrase",
                )
            }
            MoriyumiSecurityEngine.decryptAesGcmHex(decodedText, legacyPassphrase).getOrElse { err ->
                return@withContext MigrationReport(
                    status = MigrationStatus.CORRUPT_OR_UNREADABLE,
                    sourceFile = legacyFile,
                    message = "Failed to decrypt legacy vault: ${err.message ?: err::class.simpleName}",
                )
            }
        } else {
            decodedText
        }

        val bundle = decodeBundleStrictly(plainJson).getOrElse { err ->
            return@withContext MigrationReport(
                status = MigrationStatus.CORRUPT_OR_UNREADABLE,
                sourceFile = legacyFile,
                message = "Legacy vault JSON is corrupt or invalid: ${err.message ?: err::class.simpleName}",
            )
        }

        // Create pre-migration backup BEFORE modifying destination DB; never modify or delete legacyFile
        val backupFile = legacyFile.resolveSibling("${legacyFile.fileName}$PRE_MIGRATION_BACKUP_SUFFIX")
        try {
            copyFileAtomically(legacyFile, backupFile)
        } catch (e: Exception) {
            return@withContext MigrationReport(
                status = MigrationStatus.CORRUPT_OR_UNREADABLE,
                sourceFile = legacyFile,
                message = "Failed to create pre-migration backup: ${e.message ?: e::class.simpleName}",
            )
        }

        repo.replaceAllFromBackup(bundle)

        MigrationReport(
            status = MigrationStatus.MIGRATED,
            sourceFile = legacyFile,
            backupFile = backupFile,
            migratedNotes = bundle.notes.size,
            message = "Successfully migrated ${bundle.notes.size} notes from legacy v${bundle.version} vault",
        )
    }

    private fun resolveLegacyPayloadText(rawBytes: ByteArray): String? {
        val utf8 = rawBytes.toString(Charsets.UTF_8).trimStart('\uFEFF').trim()
        if (utf8.startsWith("{") || utf8.startsWith("MYV4:") || utf8.startsWith("MYV3:") || utf8.startsWith("MYV2:")) {
            return utf8
        }
        val unprotected = runCatching { dpapi.unprotect(rawBytes) }.getOrNull() ?: return null
        return try {
            val inner = unprotected.toString(Charsets.UTF_8).trimStart('\uFEFF').trim()
            if (inner.startsWith("{") || inner.startsWith("MYV4:") || inner.startsWith("MYV3:") || inner.startsWith("MYV2:")) {
                inner
            } else {
                null
            }
        } finally {
            MoriyumiSecurityEngine.wipe(unprotected)
        }
    }

    companion object {
        private const val MAX_LEGACY_VAULT_BYTES = 64L * 1024L * 1024L
        private const val PRE_MIGRATION_BACKUP_SUFFIX = ".pre-migration.bak"
    }
}

/**
 * Local UTF-8 Markdown folder mirror with YAML frontmatter, organized by folder name.
 * Preserves Arabic Unicode filenames and directory paths while sanitizing Windows reserved chars/names.
 */
class DesktopMarkdownMirrorService(
    private val repo: DesktopVaultRepository,
) {
    suspend fun syncAllToFolder(targetDir: Path): Int = withContext(Dispatchers.IO) {
        Files.createDirectories(targetDir)
        val nowMs = System.currentTimeMillis()
        val notes = repo.getAllActiveNotesOnce(unlockSecrets = false)
            .filter {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
        val folderNameById = repo.folders.value.associate { it.id to it.name }
        val tagNameById = repo.tags.value.associate { it.id to it.name }

        val usedPaths = HashSet<String>()
        var count = 0
        for (note in notes) {
            val folderDir = resolveNoteDirectory(note, targetDir, folderNameById)
            Files.createDirectories(folderDir)

            val baseName = sanitizeWindowsPathSegment(
                raw = deriveDisplayTitle(note.title, note.content),
                fallback = "note_${note.id.take(8)}",
            )
            var candidate = folderDir.resolve("$baseName.md")
            var suffix = 2
            while (!usedPaths.add(candidate.toAbsolutePath().normalize().toString().lowercase(Locale.ROOT))) {
                val disambiguator = if (suffix == 2) note.id.take(6) else "$suffix"
                candidate = folderDir.resolve("${baseName}_${sanitizeWindowsPathSegment(disambiguator, "$suffix")}.md")
                suffix++
            }

            val markdown = renderMarkdownWithFrontmatter(note, folderNameById, tagNameById)
            atomicWriteBytes(candidate, markdown.toByteArray(Charsets.UTF_8))
            count++
        }
        count
    }

    suspend fun syncNoteToFolder(note: NoteItem, targetDir: Path): Path = withContext(Dispatchers.IO) {
        require(!note.isSecretLocked) { "Cannot mirror a secret-locked note to plaintext Markdown" }
        val unlockAt = note.timeCapsuleUnlockAtMs
        require(unlockAt == null || unlockAt <= System.currentTimeMillis()) {
            "Cannot mirror a sealed Time Capsule note to plaintext Markdown"
        }
        Files.createDirectories(targetDir)

        val folderNameById = repo.folders.value.associate { it.id to it.name }
        val tagNameById = repo.tags.value.associate { it.id to it.name }

        val folderDir = resolveNoteDirectory(note, targetDir, folderNameById)
        Files.createDirectories(folderDir)

        val baseName = sanitizeWindowsPathSegment(
            raw = deriveDisplayTitle(note.title, note.content),
            fallback = "note_${note.id.take(8)}",
        )
        var targetFile = folderDir.resolve("$baseName.md")
        // Avoid overwriting a different note that happens to share the same display title in this folder
        if (Files.isRegularFile(targetFile)) {
            val existingHead = runCatching { Files.readString(targetFile, Charsets.UTF_8).take(512) }.getOrNull()
            val expectedIdLine = "id: \"${escapeYamlString(note.id)}\""
            if (existingHead != null && existingHead.startsWith("---") && !existingHead.contains(expectedIdLine)) {
                val disambiguator = sanitizeWindowsPathSegment(note.id.take(6), "copy")
                targetFile = folderDir.resolve("${baseName}_$disambiguator.md")
            }
        }
        val markdown = renderMarkdownWithFrontmatter(note, folderNameById, tagNameById)
        atomicWriteBytes(targetFile, markdown.toByteArray(Charsets.UTF_8))
        targetFile
    }

    /** Removes any mirrored `.md` file belonging to [noteId] (e.g., when a note is secret-locked or trashed). */
    suspend fun removeMirroredNote(noteId: String, targetDir: Path) = withContext(Dispatchers.IO) {
        if (!Files.isDirectory(targetDir)) return@withContext
        val expectedIdLine = "id: \"${escapeYamlString(noteId)}\""
        runCatching {
            Files.walk(targetDir, 3).use { stream ->
                stream.filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) && it.fileName.toString().endsWith(".md", ignoreCase = true) }
                    .forEach { file ->
                        val head = runCatching { Files.readString(file, Charsets.UTF_8).take(512) }.getOrNull() ?: return@forEach
                        if (head.startsWith("---") && head.contains(expectedIdLine)) {
                            runCatching { Files.deleteIfExists(file) }
                        }
                    }
            }
        }
    }

    private fun resolveNoteDirectory(
        note: NoteItem,
        targetDir: Path,
        folderNameById: Map<String, String>,
    ): Path {
        val folderId = note.folderId ?: return targetDir
        val folderName = folderNameById[folderId]?.takeIf { it.isNotBlank() } ?: return targetDir
        val safeFolder = sanitizeWindowsPathSegment(folderName, "folder_${folderId.take(6)}")
        return targetDir.resolve(safeFolder)
    }

    private fun renderMarkdownWithFrontmatter(
        note: NoteItem,
        folderNameById: Map<String, String>,
        tagNameById: Map<String, String>,
    ): String {
        val cleanTitle = deriveDisplayTitle(note.title, note.content)
        val explicitTags = note.tagIds.mapNotNull { tagNameById[it]?.trim()?.takeIf(String::isNotEmpty) }
        val inlineTags = MoriyumiKnowledgeEngine.extractInlineTags(note.content)
        val mergedTags = (explicitTags + inlineTags).distinct()
        val folderName = note.folderId?.let { folderNameById[it] }?.takeIf { it.isNotBlank() }

        val sb = StringBuilder(note.content.length + 192)
        sb.append("---\n")
        sb.append("id: \"").append(escapeYamlString(note.id)).append("\"\n")
        sb.append("title: \"").append(escapeYamlString(cleanTitle)).append("\"\n")
        if (folderName != null) {
            sb.append("folder: \"").append(escapeYamlString(folderName)).append("\"\n")
        }
        if (mergedTags.isNotEmpty()) {
            sb.append("tags: [").append(mergedTags.joinToString(", ") { escapeYamlTag(it) }).append("]\n")
        }
        sb.append("updatedAtMs: ").append(note.updatedAtMs).append("\n")
        sb.append("---\n\n")
        val trimmedContent = note.content.trim()
        if (trimmedContent.isNotEmpty()) {
            sb.append(trimmedContent).append("\n")
        }
        if (note.checklistItems.isNotEmpty()) {
            if (trimmedContent.isNotEmpty()) sb.append("\n")
            note.checklistItems.forEach { item ->
                sb.append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append("\n")
            }
        }
        return sb.toString()
    }

    private fun escapeYamlString(raw: String): String =
        raw.replace("\\", "\\\\")
            .replace("\"", "'")
            .replace("\r", " ")
            .replace("\n", " ")

    private fun escapeYamlTag(raw: String): String =
        raw.replace(",", " ")
            .replace("[", "")
            .replace("]", "")
            .replace("\r", " ")
            .replace("\n", " ")
            .trim()
}

// -----------------------------------------------------------------------------
// Shared Internal Helpers (Bundle Validation, Media Audit, Atomic I/O, Paths)
// -----------------------------------------------------------------------------

private val EXPORT_BACKUP_JSON = Json {
    prettyPrint = true
    encodeDefaults = true
}

private val COMPACT_BACKUP_JSON = Json {
    prettyPrint = false
    encodeDefaults = true
}

private val LENIENT_BACKUP_JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

private val VAULT_DOMAIN_BUNDLE_KEYS = setOf(
    "notes",
    "folders",
    "tags",
    "diagrams",
    "inkNotebooks",
    "flashcards",
    "customPlanets",
    "gamification",
    "authorStudio",
)

private val WINDOWS_RESERVED_CHARS = Regex("[<>:\"/\\\\|?*\\u0000-\\u001F]+")
private val WHITESPACE_RUN = Regex("\\s+")
private val WINDOWS_RESERVED_DEVICE_NAMES = setOf(
    "CON", "PRN", "AUX", "NUL",
    "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
    "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
)

private fun decodeBundleStrictly(plainJson: String): Result<MoriyumiBackupBundle> = runCatching {
    val trimmed = plainJson.trimStart('\uFEFF').trim()
    require(trimmed.startsWith("{") && trimmed.endsWith("}")) {
        "Backup JSON must be a valid JSON object"
    }
    val element = Json.parseToJsonElement(trimmed)
    val obj = element as? JsonObject ?: error("Backup root element must be a JSON object")
    require(obj.keys.any { it in VAULT_DOMAIN_BUNDLE_KEYS }) {
        "JSON object is not a recognized Moriyumi/Vaelith backup bundle"
    }
    LENIENT_BACKUP_JSON.decodeFromString<MoriyumiBackupBundle>(trimmed)
}

private fun countUnresolvedExternalMedia(vaultDir: Path, bundle: MoriyumiBackupBundle): Int {
    var unresolved = 0
    for (note in bundle.notes) {
        for (att in note.attachments) {
            if (att.uri.isNotBlank() && !isLocalAttachmentAvailable(vaultDir, att.uri)) {
                unresolved++
            }
        }
        note.sourcePdfUri?.takeIf { it.isNotBlank() }?.let { uri ->
            if (!isLocalAttachmentAvailable(vaultDir, uri)) unresolved++
        }
        note.treeNodeImageUri?.takeIf { it.isNotBlank() }?.let { uri ->
            if (!isLocalAttachmentAvailable(vaultDir, uri)) unresolved++
        }
    }
    for (notebook in bundle.inkNotebooks) {
        notebook.sourcePdfUri?.takeIf { it.isNotBlank() }?.let { uri ->
            if (!isLocalAttachmentAvailable(vaultDir, uri)) unresolved++
        }
    }
    return unresolved
}

internal fun sanitizeWindowsPathSegment(raw: String, fallback: String): String {
    var cleaned = raw
        .replace(WINDOWS_RESERVED_CHARS, "_")
        .replace(WHITESPACE_RUN, " ")
        .trim()
        .trimEnd('.', ' ')
        .take(80)
        .trimEnd('.', ' ')
    if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
        cleaned = fallback
    }
    val upperBase = cleaned.substringBefore('.').uppercase(Locale.ROOT)
    if (upperBase in WINDOWS_RESERVED_DEVICE_NAMES) {
        cleaned = "_$cleaned"
    }
    return cleaned
}

private fun atomicWriteBytes(target: Path, content: ByteArray) {
    target.parent?.let { Files.createDirectories(it) }
    val tmp = target.resolveSibling("${target.fileName}.${UUID.randomUUID()}.tmp")
    try {
        FileChannel.open(
            tmp,
            StandardOpenOption.CREATE_NEW,
            StandardOpenOption.WRITE,
        ).use { channel ->
            val buffer = ByteBuffer.wrap(content)
            while (buffer.hasRemaining()) {
                channel.write(buffer)
            }
            channel.force(true)
        }
        moveAtomically(tmp, target)
    } catch (t: Throwable) {
        runCatching { Files.deleteIfExists(tmp) }
        throw t
    }
}

private fun copyFileAtomically(source: Path, target: Path) {
    target.parent?.let { Files.createDirectories(it) }
    val tmp = target.resolveSibling("${target.fileName}.${UUID.randomUUID()}.tmp")
    try {
        Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING)
        moveAtomically(tmp, target)
    } catch (t: Throwable) {
        runCatching { Files.deleteIfExists(tmp) }
        throw t
    }
}

private fun moveAtomically(tmp: Path, target: Path) {
    try {
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
    }
}

private fun copyDirectoryRecursively(
    sourceDir: Path,
    targetDir: Path,
    excludedTopLevelNames: Set<String> = emptySet(),
) {
    val srcRoot = sourceDir.toAbsolutePath().normalize()
    val dstRoot = targetDir.toAbsolutePath().normalize()
    Files.createDirectories(dstRoot)

    Files.walk(srcRoot).use { stream ->
        stream.forEach { current ->
            if (current == srcRoot) return@forEach
            if (Files.isSymbolicLink(current)) return@forEach
            val relative = srcRoot.relativize(current)
            val topLevel = relative.getName(0).toString()
            if (excludedTopLevelNames.any { it.equals(topLevel, ignoreCase = true) }) {
                return@forEach
            }
            val dest = dstRoot.resolve(relative)
            if (Files.isDirectory(current)) {
                Files.createDirectories(dest)
            } else if (Files.isRegularFile(current)) {
                dest.parent?.let { Files.createDirectories(it) }
                Files.copy(current, dest, StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
}
