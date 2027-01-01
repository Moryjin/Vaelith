package com.moryjin.vaelith.desktop.storage

import org.sqlite.mc.SQLiteMCSqlCipherConfig
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Types

/**
 * Low-level row representation matching all 47 columns of Android Room `notes` v7 schema.
 */
data class NoteRecord(
    val id: String,
    val title: String,
    val content: String,
    val folderId: String?,
    val tagIdsJson: String,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val isTrashed: Boolean,
    val trashedAtMs: Long?,
    val timeSpentSec: Long,
    val attachmentsJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val cachedWordCount: Int = 0,
    val treeId: String? = null,
    val parentNoteId: String? = null,
    val treeWordGoal: Int = 500,
    val treeVisualStyle: String = "SKILL_TREE_RPG",
    val treeNodeSlot: Int = -1,
    val treeNodePosX: Float? = null,
    val treeNodePosY: Float? = null,
    val treeNodeImageUri: String? = null,
    val colorHex: String? = null,
    val noteKind: String = "TEXT",
    val checklistJson: String = "[]",
    val moodEmoji: String? = null,
    val kanbanStatus: String = "IDEA",
    val reminderAtMs: Long? = null,
    val reminderRepeat: String = "NONE",
    val isStatusBarPinned: Boolean = false,
    val calendarDateKey: String? = null,
    val planetId: String = "earth",
    val moonId: String? = null,
    val countryCode: String? = null,
    val geoLat: Float? = null,
    val geoLon: Float? = null,
    val isSecretLocked: Boolean = false,
    val timeCapsuleUnlockAtMs: Long? = null,
    val sourcePdfUri: String? = null,
    val sourcePdfPage: Int? = null,
    val encryptedPayload: String? = null,
    val encryptionVersion: Int = 0,
    val cachedExcerpt: String = "",
    val cachedWikiLinksCount: Int = 0,
    val cachedInlineTagsJson: String = "[]",
    val cachedChecklistDone: Int = 0,
    val cachedChecklistTotal: Int = 0,
)

/**
 * Lightweight summary projection row matching Android `NoteSummaryRow`.
 * Populated strictly from inline summary columns without reading `content` blobs.
 */
data class NoteSummaryRecord(
    val id: String,
    val title: String,
    val excerpt: String,
    val cachedWordCount: Int,
    val charCount: Int,
    val folderId: String?,
    val isFavorite: Boolean,
    val isPinned: Boolean,
    val timeSpentSec: Long,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val treeId: String? = null,
    val parentNoteId: String? = null,
    val treeNodeImageUri: String? = null,
    val colorHex: String? = null,
    val noteKind: String = "TEXT",
    val moodEmoji: String? = null,
    val kanbanStatus: String = "IDEA",
    val reminderAtMs: Long? = null,
    val isStatusBarPinned: Boolean = false,
    val calendarDateKey: String? = null,
    val planetId: String = "earth",
    val moonId: String? = null,
    val countryCode: String? = null,
    val isSecretLocked: Boolean = false,
    val timeCapsuleUnlockAtMs: Long? = null,
    val cachedWikiLinksCount: Int = 0,
    val cachedInlineTagsJson: String = "[]",
    val cachedChecklistDone: Int = 0,
    val cachedChecklistTotal: Int = 0,
    val tagIdsJson: String = "[]",
)

data class FolderRecord(
    val id: String,
    val name: String,
    val colorHex: String,
    val createdAtMs: Long,
)

data class TagRecord(
    val id: String,
    val name: String,
    val colorHex: String,
)

data class NoteSnapshotRecord(
    val id: String,
    val noteId: String,
    val title: String,
    val content: String,
    val savedAtMs: Long,
)

data class DiagramRecord(
    val id: String,
    val title: String,
    val nodesJson: String,
    val edgesJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

data class InkNotebookRecord(
    val id: String,
    val title: String,
    val linkedNoteId: String?,
    val sourcePdfUri: String?,
    val paperTemplate: String,
    val coverColorHex: String,
    val pagesJson: String,
    val penPresetsJson: String,
    val lastPageIndex: Int,
    val bookmarkedPagesJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

data class FlashcardRecord(
    val id: String,
    val noteId: String,
    val front: String,
    val back: String,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val nextReviewAtMs: Long,
    val lastReviewedAtMs: Long?,
    val createdAtMs: Long,
)

data class CustomPlanetDbRecord(
    val id: String,
    val nameAr: String,
    val subtitleAr: String,
    val primaryColorHex: String,
    val accentColorHex: String,
    val atmosphereHex: String,
    val radiusScale: Float,
    val orbitDistance: Float,
    val eccentricity: Float,
    val hasRings: Boolean,
    val moonsJson: String,
    val isOverrideForDefault: Boolean,
    val createdAtMs: Long,
)

/**
 * Full-DB encrypted SQLCipher v4 SQLite database (`sqlite3mc` via `io.github.willena:sqlite-jdbc`)
 * implementing exact Android v7 8-table schema parity + `kv_meta` + all 7 Android indices.
 */
class VaelithDesktopDatabase(
    val dbPath: Path,
    dbKeyHex: String,
) : AutoCloseable {

    private val lock = Any()
    private val connection: Connection
    private var transactionDepth: Int = 0
    private var closed: Boolean = false

    init {
        val normalizedHex = dbKeyHex.trim().lowercase()
        require(HEX_KEY_64_REGEX.matches(normalizedHex)) {
            "SQLCipher database key must be a 64-character hex string (256-bit DEK)"
        }
        dbPath.parent?.let {
            Files.createDirectories(it)
            com.moryjin.vaelith.desktop.platform.DesktopPaths.enforcePrivateDirectoryPermissions(it)
        }

        Class.forName("org.sqlite.JDBC")
        val props = SQLiteMCSqlCipherConfig.getV4Defaults()
            .withKey("x'$normalizedHex'")
            .build()
            .toProperties()
        val jdbcUrl = "jdbc:sqlite:${dbPath.toAbsolutePath().normalize()}"
        val conn = DriverManager.getConnection(jdbcUrl, props)

        try {
            com.moryjin.vaelith.desktop.platform.DesktopPaths.enforcePrivateFilePermissions(dbPath)
            // Configure busy_timeout BEFORE any page/schema read so concurrent lock contention waits cleanly.
            conn.createStatement().use { stmt ->
                stmt.execute("PRAGMA busy_timeout = 5000")
                stmt.executeQuery("SELECT count(*) FROM sqlite_master").use { rs ->
                    rs.next()
                }
                stmt.execute("PRAGMA journal_mode = WAL")
                stmt.execute("PRAGMA synchronous = NORMAL")
                stmt.execute("PRAGMA temp_store = MEMORY")
                stmt.execute("PRAGMA cache_size = -16000")
            }
            this.connection = conn
            initializeSchema()
        } catch (t: Throwable) {
            runCatching { conn.close() }
            throw t
        }
    }

    private fun initializeSchema() {
        withTransaction {
            connection.createStatement().use { stmt ->
                // Exact Android v7 `notes` columns (47 columns).
                // Large payload columns (`content`, `attachmentsJson`, `checklistJson`, `encryptedPayload`)
                // are placed at the end of the row definition so SQLite stores all summary metadata
                // inline on B-tree leaf pages and never traverses overflow pages during summary scans.
                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS notes (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        folderId TEXT,
                        tagIdsJson TEXT NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        isPinned INTEGER NOT NULL,
                        isTrashed INTEGER NOT NULL,
                        trashedAtMs INTEGER,
                        timeSpentSec INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL,
                        cachedWordCount INTEGER NOT NULL DEFAULT 0,
                        treeId TEXT,
                        parentNoteId TEXT,
                        treeWordGoal INTEGER NOT NULL DEFAULT 500,
                        treeVisualStyle TEXT NOT NULL DEFAULT 'SKILL_TREE_RPG',
                        treeNodeSlot INTEGER NOT NULL DEFAULT -1,
                        treeNodePosX REAL,
                        treeNodePosY REAL,
                        treeNodeImageUri TEXT,
                        colorHex TEXT,
                        noteKind TEXT NOT NULL DEFAULT 'TEXT',
                        moodEmoji TEXT,
                        kanbanStatus TEXT NOT NULL DEFAULT 'IDEA',
                        reminderAtMs INTEGER,
                        reminderRepeat TEXT NOT NULL DEFAULT 'NONE',
                        isStatusBarPinned INTEGER NOT NULL DEFAULT 0,
                        calendarDateKey TEXT,
                        planetId TEXT NOT NULL DEFAULT 'earth',
                        moonId TEXT,
                        countryCode TEXT,
                        geoLat REAL,
                        geoLon REAL,
                        isSecretLocked INTEGER NOT NULL DEFAULT 0,
                        timeCapsuleUnlockAtMs INTEGER,
                        sourcePdfUri TEXT,
                        sourcePdfPage INTEGER,
                        encryptionVersion INTEGER NOT NULL DEFAULT 0,
                        cachedExcerpt TEXT NOT NULL DEFAULT '',
                        cachedWikiLinksCount INTEGER NOT NULL DEFAULT 0,
                        cachedInlineTagsJson TEXT NOT NULL DEFAULT '[]',
                        cachedChecklistDone INTEGER NOT NULL DEFAULT 0,
                        cachedChecklistTotal INTEGER NOT NULL DEFAULT 0,
                        content TEXT NOT NULL,
                        attachmentsJson TEXT NOT NULL,
                        checklistJson TEXT NOT NULL DEFAULT '[]',
                        encryptedPayload TEXT
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS folders (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        colorHex TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS tags (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        colorHex TEXT NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS note_snapshots (
                        id TEXT NOT NULL PRIMARY KEY,
                        noteId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        content TEXT NOT NULL,
                        savedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS diagrams (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        nodesJson TEXT NOT NULL,
                        edgesJson TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS ink_notebooks (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        linkedNoteId TEXT,
                        sourcePdfUri TEXT,
                        paperTemplate TEXT NOT NULL,
                        coverColorHex TEXT NOT NULL,
                        pagesJson TEXT NOT NULL,
                        penPresetsJson TEXT NOT NULL,
                        lastPageIndex INTEGER NOT NULL,
                        bookmarkedPagesJson TEXT NOT NULL,
                        createdAtMs INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS flashcards (
                        id TEXT NOT NULL PRIMARY KEY,
                        noteId TEXT NOT NULL,
                        front TEXT NOT NULL,
                        back TEXT NOT NULL,
                        repetitions INTEGER NOT NULL,
                        intervalDays INTEGER NOT NULL,
                        easeFactor REAL NOT NULL,
                        nextReviewAtMs INTEGER NOT NULL,
                        lastReviewedAtMs INTEGER,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS custom_planets (
                        id TEXT NOT NULL PRIMARY KEY,
                        nameAr TEXT NOT NULL,
                        subtitleAr TEXT NOT NULL,
                        primaryColorHex TEXT NOT NULL,
                        accentColorHex TEXT NOT NULL,
                        atmosphereHex TEXT NOT NULL,
                        radiusScale REAL NOT NULL,
                        orbitDistance REAL NOT NULL,
                        eccentricity REAL NOT NULL,
                        hasRings INTEGER NOT NULL,
                        moonsJson TEXT NOT NULL,
                        isOverrideForDefault INTEGER NOT NULL,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )

                stmt.execute(
                    """
                    CREATE TABLE IF NOT EXISTS kv_meta (
                        k TEXT NOT NULL PRIMARY KEY,
                        v TEXT NOT NULL
                    )
                    """.trimIndent(),
                )

                // Exact 7 Android v7 indices
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_notes_active_sort ON notes (isTrashed, isPinned, updatedAtMs)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_notes_folder ON notes (folderId)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_notes_tree ON notes (treeId)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_notes_calendar ON notes (calendarDateKey)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_notes_planet ON notes (planetId)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_snapshots_note ON note_snapshots (noteId)")
                stmt.execute("CREATE INDEX IF NOT EXISTS idx_flashcards_note ON flashcards (noteId)")
            }
        }
    }

    fun <T> withTransaction(block: () -> T): T = synchronized(lock) {
        ensureOpen()
        val isOutermost = transactionDepth == 0
        if (isOutermost) {
            connection.autoCommit = false
        }
        transactionDepth++
        try {
            val result = block()
            if (isOutermost) {
                connection.commit()
            }
            result
        } catch (t: Throwable) {
            if (isOutermost) {
                runCatching { connection.rollback() }
            }
            throw t
        } finally {
            transactionDepth--
            if (isOutermost) {
                runCatching { connection.autoCommit = true }
            }
        }
    }

    internal fun <T> queryRaw(sql: String, mapper: (ResultSet) -> T): T = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { stmt ->
            stmt.executeQuery(sql).use(mapper)
        }
    }

    // -------------------------------------------------------------------------
    // Notes
    // -------------------------------------------------------------------------

    fun queryActiveSummaries(): List<NoteSummaryRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_ACTIVE_SUMMARIES).use { ps ->
            ps.executeQuery().use { rs ->
                val result = ArrayList<NoteSummaryRecord>()
                while (rs.next()) {
                    result.add(
                        NoteSummaryRecord(
                            id = rs.getString(1),
                            title = rs.getString(2),
                            excerpt = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(rs.getString(3)),
                            cachedWordCount = rs.getInt(4),
                            charCount = rs.getInt(5),
                            folderId = rs.getString(6),
                            isFavorite = rs.getInt(7) != 0,
                            isPinned = rs.getInt(8) != 0,
                            timeSpentSec = rs.getLong(9),
                            createdAtMs = rs.getLong(10),
                            updatedAtMs = rs.getLong(11),
                            treeId = rs.getString(12),
                            parentNoteId = rs.getString(13),
                            treeNodeImageUri = rs.getString(14),
                            colorHex = rs.getString(15),
                            noteKind = rs.getString(16),
                            moodEmoji = rs.getString(17),
                            kanbanStatus = rs.getString(18),
                            reminderAtMs = rs.getNullableLong(19),
                            isStatusBarPinned = rs.getInt(20) != 0,
                            calendarDateKey = rs.getString(21),
                            planetId = rs.getString(22),
                            moonId = rs.getString(23),
                            countryCode = rs.getString(24),
                            isSecretLocked = rs.getInt(25) != 0,
                            timeCapsuleUnlockAtMs = rs.getNullableLong(26),
                            cachedWikiLinksCount = rs.getInt(27),
                            cachedInlineTagsJson = rs.getString(28),
                            cachedChecklistDone = rs.getInt(29),
                            cachedChecklistTotal = rs.getInt(30),
                            tagIdsJson = rs.getString(31),
                        ),
                    )
                }
                result
            }
        }
    }

    fun queryActiveNotes(): List<NoteRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $NOTE_COLUMNS FROM notes WHERE isTrashed = 0 ORDER BY isPinned DESC, updatedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs -> readNoteList(rs) }
        }
    }

    fun queryDueReminderNotes(nowMs: Long): List<NoteRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $NOTE_COLUMNS FROM notes WHERE isTrashed = 0 AND reminderAtMs IS NOT NULL AND reminderAtMs <= ? ORDER BY reminderAtMs ASC",
        ).use { ps ->
            ps.setLong(1, nowMs)
            ps.executeQuery().use { rs -> readNoteList(rs) }
        }
    }

    fun queryTrashedNotes(): List<NoteRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $NOTE_COLUMNS FROM notes WHERE isTrashed = 1 ORDER BY trashedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs -> readNoteList(rs) }
        }
    }

    fun queryAllNotes(): List<NoteRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $NOTE_COLUMNS FROM notes ORDER BY updatedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs -> readNoteList(rs) }
        }
    }

    fun getNoteById(id: String): NoteRecord? = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT $NOTE_COLUMNS FROM notes WHERE id = ? LIMIT 1").use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs ->
                if (rs.next()) readNoteRow(rs) else null
            }
        }
    }

    fun upsertNote(note: NoteRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_NOTE).use { ps ->
            bindNote(ps, note)
            ps.executeUpdate()
        }
    }

    fun upsertNotes(notes: List<NoteRecord>) {
        if (notes.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_NOTE).use { ps ->
                for (note in notes) {
                    bindNote(ps, note)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteNoteForever(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM notes WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun emptyTrash(): List<String> = synchronized(lock) {
        ensureOpen()
        val ids = connection.prepareStatement("SELECT id FROM notes WHERE isTrashed = 1").use { ps ->
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
        connection.createStatement().use { it.executeUpdate("DELETE FROM notes WHERE isTrashed = 1") }
        ids
    }

    fun clearFolderFromNotes(folderId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("UPDATE notes SET folderId = NULL WHERE folderId = ?").use { ps ->
            ps.setString(1, folderId)
            ps.executeUpdate()
        }
    }

    fun detachChildrenOfNote(parentId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("UPDATE notes SET parentNoteId = NULL WHERE parentNoteId = ?").use { ps ->
            ps.setString(1, parentId)
            ps.executeUpdate()
        }
    }

    fun detachChildrenOfTrashedNotes() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use {
            it.executeUpdate(
                "UPDATE notes SET parentNoteId = NULL WHERE parentNoteId IN (SELECT id FROM notes WHERE isTrashed = 1)",
            )
        }
    }

    fun searchActiveNoteIds(query: String): List<String> = synchronized(lock) {
        ensureOpen()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@synchronized emptyList()
        val escaped = trimmed
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        val pattern = "%$escaped%"
        val nowMs = System.currentTimeMillis()
        connection.prepareStatement(
            """
            SELECT id FROM notes
            WHERE isTrashed = 0 AND isSecretLocked = 0
              AND (timeCapsuleUnlockAtMs IS NULL OR timeCapsuleUnlockAtMs <= ?)
              AND (title LIKE ? ESCAPE '\' OR content LIKE ? ESCAPE '\')
            ORDER BY isPinned DESC, updatedAtMs DESC
            LIMIT 200
            """.trimIndent(),
        ).use { ps ->
            ps.setLong(1, nowMs)
            ps.setString(2, pattern)
            ps.setString(3, pattern)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(rs.getString(1)) }
            }
        }
    }

    /**
     * Flushes the SQLite WAL on the active locked connection before copying [sourceDb] to [targetDb]
     * so portable bundles never see a torn or busy WAL file.
     */
    fun checkpointWalAndCopyAtomically(sourceDb: java.nio.file.Path, targetDb: java.nio.file.Path) = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { stmt ->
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
                if (attempt < 3) Thread.sleep(40L)
            }
            check(completed) { "Could not flush SQLite WAL frames cleanly before exporting portable database" }
        }
        targetDb.parent?.let { java.nio.file.Files.createDirectories(it) }
        val tmp = targetDb.resolveSibling("${targetDb.fileName}.${java.util.UUID.randomUUID()}.tmp")
        try {
            java.nio.file.Files.copy(sourceDb, tmp, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            try {
                java.nio.file.Files.move(tmp, targetDb, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(tmp, targetDb, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            runCatching { java.nio.file.Files.deleteIfExists(tmp) }
            throw t
        }
    }

    fun updateNoteReminderAt(noteId: String, reminderAtMs: Long?) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("UPDATE notes SET reminderAtMs = ? WHERE id = ?").use { ps ->
            if (reminderAtMs == null) {
                ps.setNull(1, java.sql.Types.BIGINT)
            } else {
                ps.setLong(1, reminderAtMs)
            }
            ps.setString(2, noteId)
            ps.executeUpdate()
        }
    }

    fun deleteAllNotes() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM notes") }
    }

    // -------------------------------------------------------------------------
    // Folders
    // -------------------------------------------------------------------------

    fun queryAllFolders(): List<FolderRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT id, name, colorHex, createdAtMs FROM folders ORDER BY createdAtMs ASC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            FolderRecord(
                                id = rs.getString(1),
                                name = rs.getString(2),
                                colorHex = rs.getString(3),
                                createdAtMs = rs.getLong(4),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun upsertFolder(folder: FolderRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_FOLDER).use { ps ->
            ps.setString(1, folder.id)
            ps.setString(2, folder.name)
            ps.setString(3, folder.colorHex)
            ps.setLong(4, folder.createdAtMs)
            ps.executeUpdate()
        }
    }

    fun upsertFolders(folders: List<FolderRecord>) {
        if (folders.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_FOLDER).use { ps ->
                for (folder in folders) {
                    ps.setString(1, folder.id)
                    ps.setString(2, folder.name)
                    ps.setString(3, folder.colorHex)
                    ps.setLong(4, folder.createdAtMs)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteFolder(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM folders WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun deleteAllFolders() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM folders") }
    }

    // -------------------------------------------------------------------------
    // Tags
    // -------------------------------------------------------------------------

    fun queryAllTags(): List<TagRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT id, name, colorHex FROM tags ORDER BY name ASC").use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(TagRecord(rs.getString(1), rs.getString(2), rs.getString(3)))
                    }
                }
            }
        }
    }

    fun upsertTag(tag: TagRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_TAG).use { ps ->
            ps.setString(1, tag.id)
            ps.setString(2, tag.name)
            ps.setString(3, tag.colorHex)
            ps.executeUpdate()
        }
    }

    fun upsertTags(tags: List<TagRecord>) {
        if (tags.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_TAG).use { ps ->
                for (tag in tags) {
                    ps.setString(1, tag.id)
                    ps.setString(2, tag.name)
                    ps.setString(3, tag.colorHex)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteTag(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM tags WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun deleteAllTags() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM tags") }
    }

    // -------------------------------------------------------------------------
    // Note Snapshots
    // -------------------------------------------------------------------------

    fun querySnapshotsForNote(noteId: String): List<NoteSnapshotRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT id, noteId, title, content, savedAtMs FROM note_snapshots WHERE noteId = ? ORDER BY savedAtMs DESC",
        ).use { ps ->
            ps.setString(1, noteId)
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            NoteSnapshotRecord(
                                id = rs.getString(1),
                                noteId = rs.getString(2),
                                title = rs.getString(3),
                                content = rs.getString(4),
                                savedAtMs = rs.getLong(5),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun queryAllSnapshots(): List<NoteSnapshotRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT id, noteId, title, content, savedAtMs FROM note_snapshots ORDER BY savedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            NoteSnapshotRecord(
                                id = rs.getString(1),
                                noteId = rs.getString(2),
                                title = rs.getString(3),
                                content = rs.getString(4),
                                savedAtMs = rs.getLong(5),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun upsertSnapshots(snapshots: List<NoteSnapshotRecord>) {
        if (snapshots.isEmpty()) return
        withTransaction {
            connection.prepareStatement(
                "INSERT OR REPLACE INTO note_snapshots (id, noteId, title, content, savedAtMs) VALUES (?, ?, ?, ?, ?)",
            ).use { ps ->
                for (snapshot in snapshots) {
                    ps.setString(1, snapshot.id)
                    ps.setString(2, snapshot.noteId)
                    ps.setString(3, snapshot.title)
                    ps.setString(4, snapshot.content)
                    ps.setLong(5, snapshot.savedAtMs)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun insertSnapshot(snapshot: NoteSnapshotRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "INSERT OR REPLACE INTO note_snapshots (id, noteId, title, content, savedAtMs) VALUES (?, ?, ?, ?, ?)",
        ).use { ps ->
            ps.setString(1, snapshot.id)
            ps.setString(2, snapshot.noteId)
            ps.setString(3, snapshot.title)
            ps.setString(4, snapshot.content)
            ps.setLong(5, snapshot.savedAtMs)
            ps.executeUpdate()
        }
    }

    fun deleteSnapshotsByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        withTransaction {
            connection.prepareStatement("DELETE FROM note_snapshots WHERE id = ?").use { ps ->
                for (id in ids) {
                    ps.setString(1, id)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteSnapshotsForNote(noteId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM note_snapshots WHERE noteId = ?").use { ps ->
            ps.setString(1, noteId)
            ps.executeUpdate()
        }
    }

    fun deleteSnapshotsForTrashedNotes() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use {
            it.executeUpdate("DELETE FROM note_snapshots WHERE noteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
        }
    }

    fun deleteAllSnapshots() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM note_snapshots") }
    }

    // -------------------------------------------------------------------------
    // Diagrams
    // -------------------------------------------------------------------------

    fun queryAllDiagrams(): List<DiagramRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT id, title, nodesJson, edgesJson, createdAtMs, updatedAtMs FROM diagrams ORDER BY updatedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            DiagramRecord(
                                id = rs.getString(1),
                                title = rs.getString(2),
                                nodesJson = rs.getString(3),
                                edgesJson = rs.getString(4),
                                createdAtMs = rs.getLong(5),
                                updatedAtMs = rs.getLong(6),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun getDiagramById(id: String): DiagramRecord? = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT id, title, nodesJson, edgesJson, createdAtMs, updatedAtMs FROM diagrams WHERE id = ? LIMIT 1",
        ).use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs ->
                if (rs.next()) {
                    DiagramRecord(
                        id = rs.getString(1),
                        title = rs.getString(2),
                        nodesJson = rs.getString(3),
                        edgesJson = rs.getString(4),
                        createdAtMs = rs.getLong(5),
                        updatedAtMs = rs.getLong(6),
                    )
                } else {
                    null
                }
            }
        }
    }

    fun upsertDiagram(diagram: DiagramRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_DIAGRAM).use { ps ->
            bindDiagram(ps, diagram)
            ps.executeUpdate()
        }
    }

    fun upsertDiagrams(diagrams: List<DiagramRecord>) {
        if (diagrams.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_DIAGRAM).use { ps ->
                for (diagram in diagrams) {
                    bindDiagram(ps, diagram)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteDiagram(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM diagrams WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun deleteAllDiagrams() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM diagrams") }
    }

    // -------------------------------------------------------------------------
    // Ink Notebooks
    // -------------------------------------------------------------------------

    fun queryAllInkNotebooks(): List<InkNotebookRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $INK_COLUMNS FROM ink_notebooks ORDER BY updatedAtMs DESC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(readInkNotebookRow(rs)) }
            }
        }
    }

    fun getInkNotebookById(id: String): InkNotebookRecord? = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT $INK_COLUMNS FROM ink_notebooks WHERE id = ? LIMIT 1").use { ps ->
            ps.setString(1, id)
            ps.executeQuery().use { rs -> if (rs.next()) readInkNotebookRow(rs) else null }
        }
    }

    fun getInkNotebookBySourcePdfUri(uri: String): InkNotebookRecord? = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT $INK_COLUMNS FROM ink_notebooks WHERE sourcePdfUri = ? LIMIT 1").use { ps ->
            ps.setString(1, uri)
            ps.executeQuery().use { rs -> if (rs.next()) readInkNotebookRow(rs) else null }
        }
    }

    fun upsertInkNotebook(notebook: InkNotebookRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_INK).use { ps ->
            bindInkNotebook(ps, notebook)
            ps.executeUpdate()
        }
    }

    fun upsertInkNotebooks(notebooks: List<InkNotebookRecord>) {
        if (notebooks.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_INK).use { ps ->
                for (notebook in notebooks) {
                    bindInkNotebook(ps, notebook)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteInkNotebook(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM ink_notebooks WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun clearLinkedNote(noteId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("UPDATE ink_notebooks SET linkedNoteId = NULL WHERE linkedNoteId = ?").use { ps ->
            ps.setString(1, noteId)
            ps.executeUpdate()
        }
    }

    fun clearLinkedNotesForTrashedNotes() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use {
            it.executeUpdate(
                "UPDATE ink_notebooks SET linkedNoteId = NULL WHERE linkedNoteId IN (SELECT id FROM notes WHERE isTrashed = 1)",
            )
        }
    }

    fun deleteAllInkNotebooks() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM ink_notebooks") }
    }

    // -------------------------------------------------------------------------
    // Flashcards
    // -------------------------------------------------------------------------

    fun queryAllFlashcards(): List<FlashcardRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $FLASHCARD_COLUMNS FROM flashcards ORDER BY nextReviewAtMs ASC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(readFlashcardRow(rs)) }
            }
        }
    }

    fun queryFlashcardsForNote(noteId: String): List<FlashcardRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT $FLASHCARD_COLUMNS FROM flashcards WHERE noteId = ?").use { ps ->
            ps.setString(1, noteId)
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(readFlashcardRow(rs)) }
            }
        }
    }

    fun upsertFlashcard(card: FlashcardRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_FLASHCARD).use { ps ->
            bindFlashcard(ps, card)
            ps.executeUpdate()
        }
    }

    fun upsertFlashcards(cards: List<FlashcardRecord>) {
        if (cards.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_FLASHCARD).use { ps ->
                for (card in cards) {
                    bindFlashcard(ps, card)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteFlashcard(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM flashcards WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun deleteFlashcardsForNote(noteId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM flashcards WHERE noteId = ?").use { ps ->
            ps.setString(1, noteId)
            ps.executeUpdate()
        }
    }

    fun deleteFlashcardsForTrashedNotes() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use {
            it.executeUpdate("DELETE FROM flashcards WHERE noteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
        }
    }

    fun deleteAllFlashcards() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM flashcards") }
    }

    // -------------------------------------------------------------------------
    // Custom Planets
    // -------------------------------------------------------------------------

    fun queryAllCustomPlanets(): List<CustomPlanetDbRecord> = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(
            "SELECT $PLANET_COLUMNS FROM custom_planets ORDER BY createdAtMs ASC",
        ).use { ps ->
            ps.executeQuery().use { rs ->
                buildList { while (rs.next()) add(readPlanetRow(rs)) }
            }
        }
    }

    fun upsertCustomPlanet(planet: CustomPlanetDbRecord) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement(SQL_UPSERT_PLANET).use { ps ->
            bindPlanet(ps, planet)
            ps.executeUpdate()
        }
    }

    fun upsertCustomPlanets(planets: List<CustomPlanetDbRecord>) {
        if (planets.isEmpty()) return
        withTransaction {
            connection.prepareStatement(SQL_UPSERT_PLANET).use { ps ->
                for (planet in planets) {
                    bindPlanet(ps, planet)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }

    fun deleteCustomPlanet(id: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM custom_planets WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
    }

    fun resetPlanetForDeletedCustomPlanet(planetId: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("UPDATE notes SET planetId = 'earth', moonId = NULL WHERE planetId = ?").use { ps ->
            ps.setString(1, planetId)
            ps.executeUpdate()
        }
    }

    fun checkpointTruncate() = synchronized(lock) {
        ensureOpen()
        runCatching {
            connection.createStatement().use { stmt ->
                stmt.execute("PRAGMA wal_checkpoint(TRUNCATE)")
            }
        }
    }

    fun deleteAllCustomPlanets() = synchronized(lock) {
        ensureOpen()
        connection.createStatement().use { it.executeUpdate("DELETE FROM custom_planets") }
    }

    // -------------------------------------------------------------------------
    // kv_meta (DesktopAppSettings & GamificationState)
    // -------------------------------------------------------------------------

    fun getMeta(key: String): String? = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("SELECT v FROM kv_meta WHERE k = ? LIMIT 1").use { ps ->
            ps.setString(1, key)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }

    fun putMeta(key: String, value: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("INSERT OR REPLACE INTO kv_meta (k, v) VALUES (?, ?)").use { ps ->
            ps.setString(1, key)
            ps.setString(2, value)
            ps.executeUpdate()
        }
    }

    fun deleteMeta(key: String) = synchronized(lock) {
        ensureOpen()
        connection.prepareStatement("DELETE FROM kv_meta WHERE k = ?").use { ps ->
            ps.setString(1, key)
            ps.executeUpdate()
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            runCatching {
                connection.createStatement().use { stmt ->
                    stmt.execute("PRAGMA wal_checkpoint(TRUNCATE)")
                }
            }
            runCatching { connection.close() }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers & Row Mappers
    // -------------------------------------------------------------------------

    private fun ensureOpen() {
        check(!closed) { "VaelithDesktopDatabase is already closed" }
    }

    private fun readNoteList(rs: ResultSet): List<NoteRecord> = buildList {
        while (rs.next()) add(readNoteRow(rs))
    }

    private fun readNoteRow(rs: ResultSet): NoteRecord = NoteRecord(
        id = rs.getString(1),
        title = rs.getString(2),
        folderId = rs.getString(3),
        tagIdsJson = rs.getString(4),
        isFavorite = rs.getInt(5) != 0,
        isPinned = rs.getInt(6) != 0,
        isTrashed = rs.getInt(7) != 0,
        trashedAtMs = rs.getNullableLong(8),
        timeSpentSec = rs.getLong(9),
        createdAtMs = rs.getLong(10),
        updatedAtMs = rs.getLong(11),
        cachedWordCount = rs.getInt(12),
        treeId = rs.getString(13),
        parentNoteId = rs.getString(14),
        treeWordGoal = rs.getInt(15),
        treeVisualStyle = rs.getString(16),
        treeNodeSlot = rs.getInt(17),
        treeNodePosX = rs.getNullableFloat(18),
        treeNodePosY = rs.getNullableFloat(19),
        treeNodeImageUri = rs.getString(20),
        colorHex = rs.getString(21),
        noteKind = rs.getString(22),
        moodEmoji = rs.getString(23),
        kanbanStatus = rs.getString(24),
        reminderAtMs = rs.getNullableLong(25),
        reminderRepeat = rs.getString(26),
        isStatusBarPinned = rs.getInt(27) != 0,
        calendarDateKey = rs.getString(28),
        planetId = rs.getString(29),
        moonId = rs.getString(30),
        countryCode = rs.getString(31),
        geoLat = rs.getNullableFloat(32),
        geoLon = rs.getNullableFloat(33),
        isSecretLocked = rs.getInt(34) != 0,
        timeCapsuleUnlockAtMs = rs.getNullableLong(35),
        sourcePdfUri = rs.getString(36),
        sourcePdfPage = rs.getNullableInt(37),
        encryptionVersion = rs.getInt(38),
        cachedExcerpt = rs.getString(39),
        cachedWikiLinksCount = rs.getInt(40),
        cachedInlineTagsJson = rs.getString(41),
        cachedChecklistDone = rs.getInt(42),
        cachedChecklistTotal = rs.getInt(43),
        content = rs.getString(44),
        attachmentsJson = rs.getString(45),
        checklistJson = rs.getString(46),
        encryptedPayload = rs.getString(47),
    )

    private fun bindNote(ps: PreparedStatement, n: NoteRecord) {
        ps.setString(1, n.id)
        ps.setString(2, n.title)
        ps.setNullableString(3, n.folderId)
        ps.setString(4, n.tagIdsJson)
        ps.setInt(5, if (n.isFavorite) 1 else 0)
        ps.setInt(6, if (n.isPinned) 1 else 0)
        ps.setInt(7, if (n.isTrashed) 1 else 0)
        ps.setNullableLong(8, n.trashedAtMs)
        ps.setLong(9, n.timeSpentSec)
        ps.setLong(10, n.createdAtMs)
        ps.setLong(11, n.updatedAtMs)
        ps.setInt(12, n.cachedWordCount)
        ps.setNullableString(13, n.treeId)
        ps.setNullableString(14, n.parentNoteId)
        ps.setInt(15, n.treeWordGoal)
        ps.setString(16, n.treeVisualStyle)
        ps.setInt(17, n.treeNodeSlot)
        ps.setNullableFloat(18, n.treeNodePosX)
        ps.setNullableFloat(19, n.treeNodePosY)
        ps.setNullableString(20, n.treeNodeImageUri)
        ps.setNullableString(21, n.colorHex)
        ps.setString(22, n.noteKind)
        ps.setNullableString(23, n.moodEmoji)
        ps.setString(24, n.kanbanStatus)
        ps.setNullableLong(25, n.reminderAtMs)
        ps.setString(26, n.reminderRepeat)
        ps.setInt(27, if (n.isStatusBarPinned) 1 else 0)
        ps.setNullableString(28, n.calendarDateKey)
        ps.setString(29, n.planetId)
        ps.setNullableString(30, n.moonId)
        ps.setNullableString(31, n.countryCode)
        ps.setNullableFloat(32, n.geoLat)
        ps.setNullableFloat(33, n.geoLon)
        ps.setInt(34, if (n.isSecretLocked) 1 else 0)
        ps.setNullableLong(35, n.timeCapsuleUnlockAtMs)
        ps.setNullableString(36, n.sourcePdfUri)
        ps.setNullableInt(37, n.sourcePdfPage)
        ps.setInt(38, n.encryptionVersion)
        ps.setString(39, n.cachedExcerpt)
        ps.setInt(40, n.cachedWikiLinksCount)
        ps.setString(41, n.cachedInlineTagsJson)
        ps.setInt(42, n.cachedChecklistDone)
        ps.setInt(43, n.cachedChecklistTotal)
        ps.setString(44, n.content)
        ps.setString(45, n.attachmentsJson)
        ps.setString(46, n.checklistJson)
        ps.setNullableString(47, n.encryptedPayload)
    }

    private fun bindDiagram(ps: PreparedStatement, d: DiagramRecord) {
        ps.setString(1, d.id)
        ps.setString(2, d.title)
        ps.setString(3, d.nodesJson)
        ps.setString(4, d.edgesJson)
        ps.setLong(5, d.createdAtMs)
        ps.setLong(6, d.updatedAtMs)
    }

    private fun readInkNotebookRow(rs: ResultSet): InkNotebookRecord = InkNotebookRecord(
        id = rs.getString(1),
        title = rs.getString(2),
        linkedNoteId = rs.getString(3),
        sourcePdfUri = rs.getString(4),
        paperTemplate = rs.getString(5),
        coverColorHex = rs.getString(6),
        pagesJson = rs.getString(7),
        penPresetsJson = rs.getString(8),
        lastPageIndex = rs.getInt(9),
        bookmarkedPagesJson = rs.getString(10),
        createdAtMs = rs.getLong(11),
        updatedAtMs = rs.getLong(12),
    )

    private fun bindInkNotebook(ps: PreparedStatement, nb: InkNotebookRecord) {
        ps.setString(1, nb.id)
        ps.setString(2, nb.title)
        ps.setNullableString(3, nb.linkedNoteId)
        ps.setNullableString(4, nb.sourcePdfUri)
        ps.setString(5, nb.paperTemplate)
        ps.setString(6, nb.coverColorHex)
        ps.setString(7, nb.pagesJson)
        ps.setString(8, nb.penPresetsJson)
        ps.setInt(9, nb.lastPageIndex)
        ps.setString(10, nb.bookmarkedPagesJson)
        ps.setLong(11, nb.createdAtMs)
        ps.setLong(12, nb.updatedAtMs)
    }

    private fun readFlashcardRow(rs: ResultSet): FlashcardRecord = FlashcardRecord(
        id = rs.getString(1),
        noteId = rs.getString(2),
        front = rs.getString(3),
        back = rs.getString(4),
        repetitions = rs.getInt(5),
        intervalDays = rs.getInt(6),
        easeFactor = rs.getDouble(7),
        nextReviewAtMs = rs.getLong(8),
        lastReviewedAtMs = rs.getNullableLong(9),
        createdAtMs = rs.getLong(10),
    )

    private fun bindFlashcard(ps: PreparedStatement, c: FlashcardRecord) {
        ps.setString(1, c.id)
        ps.setString(2, c.noteId)
        ps.setString(3, c.front)
        ps.setString(4, c.back)
        ps.setInt(5, c.repetitions)
        ps.setInt(6, c.intervalDays)
        ps.setDouble(7, c.easeFactor)
        ps.setLong(8, c.nextReviewAtMs)
        ps.setNullableLong(9, c.lastReviewedAtMs)
        ps.setLong(10, c.createdAtMs)
    }

    private fun readPlanetRow(rs: ResultSet): CustomPlanetDbRecord = CustomPlanetDbRecord(
        id = rs.getString(1),
        nameAr = rs.getString(2),
        subtitleAr = rs.getString(3),
        primaryColorHex = rs.getString(4),
        accentColorHex = rs.getString(5),
        atmosphereHex = rs.getString(6),
        radiusScale = rs.getFloat(7),
        orbitDistance = rs.getFloat(8),
        eccentricity = rs.getFloat(9),
        hasRings = rs.getInt(10) != 0,
        moonsJson = rs.getString(11),
        isOverrideForDefault = rs.getInt(12) != 0,
        createdAtMs = rs.getLong(13),
    )

    private fun bindPlanet(ps: PreparedStatement, p: CustomPlanetDbRecord) {
        ps.setString(1, p.id)
        ps.setString(2, p.nameAr)
        ps.setString(3, p.subtitleAr)
        ps.setString(4, p.primaryColorHex)
        ps.setString(5, p.accentColorHex)
        ps.setString(6, p.atmosphereHex)
        ps.setFloat(7, p.radiusScale)
        ps.setFloat(8, p.orbitDistance)
        ps.setFloat(9, p.eccentricity)
        ps.setInt(10, if (p.hasRings) 1 else 0)
        ps.setString(11, p.moonsJson)
        ps.setInt(12, if (p.isOverrideForDefault) 1 else 0)
        ps.setLong(13, p.createdAtMs)
    }

    private fun ResultSet.getNullableLong(index: Int): Long? {
        val v = getLong(index)
        return if (wasNull()) null else v
    }

    private fun ResultSet.getNullableInt(index: Int): Int? {
        val v = getInt(index)
        return if (wasNull()) null else v
    }

    private fun ResultSet.getNullableFloat(index: Int): Float? {
        val v = getFloat(index)
        return if (wasNull()) null else v
    }

    private fun PreparedStatement.setNullableString(index: Int, value: String?) {
        if (value == null) setNull(index, Types.VARCHAR) else setString(index, value)
    }

    private fun PreparedStatement.setNullableLong(index: Int, value: Long?) {
        if (value == null) setNull(index, Types.BIGINT) else setLong(index, value)
    }

    private fun PreparedStatement.setNullableInt(index: Int, value: Int?) {
        if (value == null) setNull(index, Types.INTEGER) else setInt(index, value)
    }

    private fun PreparedStatement.setNullableFloat(index: Int, value: Float?) {
        if (value == null) setNull(index, Types.REAL) else setFloat(index, value)
    }

    companion object {
        private val HEX_KEY_64_REGEX = Regex("^[0-9a-f]{64}$")

        private const val NOTE_COLUMNS =
            "id, title, folderId, tagIdsJson, isFavorite, isPinned, isTrashed, trashedAtMs, " +
                "timeSpentSec, createdAtMs, updatedAtMs, cachedWordCount, treeId, parentNoteId, " +
                "treeWordGoal, treeVisualStyle, treeNodeSlot, treeNodePosX, treeNodePosY, " +
                "treeNodeImageUri, colorHex, noteKind, moodEmoji, kanbanStatus, reminderAtMs, " +
                "reminderRepeat, isStatusBarPinned, calendarDateKey, planetId, moonId, " +
                "countryCode, geoLat, geoLon, isSecretLocked, timeCapsuleUnlockAtMs, " +
                "sourcePdfUri, sourcePdfPage, encryptionVersion, cachedExcerpt, " +
                "cachedWikiLinksCount, cachedInlineTagsJson, cachedChecklistDone, " +
                "cachedChecklistTotal, content, attachmentsJson, checklistJson, encryptedPayload"

        private val SQL_UPSERT_NOTE =
            "INSERT OR REPLACE INTO notes ($NOTE_COLUMNS) VALUES (${List(47) { "?" }.joinToString(", ")})"

        private val SQL_ACTIVE_SUMMARIES =
            """
            SELECT id,
                   CASE WHEN isSecretLocked = 1 THEN '' ELSE title END AS title,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN '' ELSE cachedExcerpt END AS excerpt,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN 0 ELSE cachedWordCount END AS cachedWordCount,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN 0 ELSE LENGTH(cachedExcerpt) END AS charCount,
                   folderId, isFavorite, isPinned,
                   timeSpentSec, createdAtMs, updatedAtMs, treeId, parentNoteId, treeNodeImageUri,
                   colorHex, noteKind, moodEmoji, kanbanStatus, reminderAtMs, isStatusBarPinned,
                   calendarDateKey, planetId, moonId, countryCode, isSecretLocked, timeCapsuleUnlockAtMs,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN 0 ELSE cachedWikiLinksCount END AS cachedWikiLinksCount,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN '[]' ELSE cachedInlineTagsJson END AS cachedInlineTagsJson,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN 0 ELSE cachedChecklistDone END AS cachedChecklistDone,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN 0 ELSE cachedChecklistTotal END AS cachedChecklistTotal,
                   CASE WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (strftime('%s','now') * 1000)) THEN '[]' ELSE tagIdsJson END AS tagIdsJson
            FROM notes
            WHERE isTrashed = 0
            ORDER BY isPinned DESC, updatedAtMs DESC
            """.trimIndent()

        private const val SQL_UPSERT_FOLDER =
            "INSERT OR REPLACE INTO folders (id, name, colorHex, createdAtMs) VALUES (?, ?, ?, ?)"

        private const val SQL_UPSERT_TAG =
            "INSERT OR REPLACE INTO tags (id, name, colorHex) VALUES (?, ?, ?)"

        private const val SQL_UPSERT_DIAGRAM =
            "INSERT OR REPLACE INTO diagrams (id, title, nodesJson, edgesJson, createdAtMs, updatedAtMs) VALUES (?, ?, ?, ?, ?, ?)"

        private const val INK_COLUMNS =
            "id, title, linkedNoteId, sourcePdfUri, paperTemplate, coverColorHex, pagesJson, " +
                "penPresetsJson, lastPageIndex, bookmarkedPagesJson, createdAtMs, updatedAtMs"

        private const val SQL_UPSERT_INK =
            "INSERT OR REPLACE INTO ink_notebooks ($INK_COLUMNS) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"

        private const val FLASHCARD_COLUMNS =
            "id, noteId, front, back, repetitions, intervalDays, easeFactor, nextReviewAtMs, lastReviewedAtMs, createdAtMs"

        private const val SQL_UPSERT_FLASHCARD =
            "INSERT OR REPLACE INTO flashcards ($FLASHCARD_COLUMNS) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"

        private const val PLANET_COLUMNS =
            "id, nameAr, subtitleAr, primaryColorHex, accentColorHex, atmosphereHex, " +
                "radiusScale, orbitDistance, eccentricity, hasRings, moonsJson, isOverrideForDefault, createdAtMs"

        private const val SQL_UPSERT_PLANET =
            "INSERT OR REPLACE INTO custom_planets ($PLANET_COLUMNS) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
    }
}
