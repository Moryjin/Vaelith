package com.moryjin.moriyumi.core.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "notes",
    indices = [
        Index(value = ["isTrashed", "isPinned", "updatedAtMs"], name = "idx_notes_active_sort"),
        Index(value = ["folderId"], name = "idx_notes_folder"),
        Index(value = ["treeId"], name = "idx_notes_tree"),
        Index(value = ["calendarDateKey"], name = "idx_notes_calendar"),
        Index(value = ["planetId"], name = "idx_notes_planet"),
    ],
)
data class NoteEntity(
    @PrimaryKey val id: String,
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
    // Unified RC1 v7 columns: SEC-03 encrypted secret payload + H1 precomputed summary metadata
    val encryptedPayload: String? = null,
    val encryptionVersion: Int = 0,
    val cachedExcerpt: String = "",
    val cachedWikiLinksCount: Int = 0,
    val cachedInlineTagsJson: String = "[]",
    val cachedChecklistDone: Int = 0,
    val cachedChecklistTotal: Int = 0,
)

data class NoteSummaryRow(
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

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
    val createdAtMs: Long,
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorHex: String,
)

@Entity(
    tableName = "note_snapshots",
    indices = [Index(value = ["noteId"], name = "idx_snapshots_note")],
)
data class NoteSnapshotEntity(
    @PrimaryKey val id: String,
    val noteId: String,
    val title: String,
    val content: String,
    val savedAtMs: Long,
)

@Entity(tableName = "diagrams")
data class DiagramEntity(
    @PrimaryKey val id: String,
    val title: String,
    val nodesJson: String,
    val edgesJson: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

@Entity(tableName = "ink_notebooks")
data class InkNotebookEntity(
    @PrimaryKey val id: String,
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

@Entity(
    tableName = "flashcards",
    indices = [Index(value = ["noteId"], name = "idx_flashcards_note")],
)
data class FlashcardEntity(
    @PrimaryKey val id: String,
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

@Entity(tableName = "custom_planets")
data class CustomPlanetEntity(
    @PrimaryKey val id: String,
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

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE isTrashed = 0 ORDER BY isPinned DESC, updatedAtMs DESC")
    fun observeActiveNotes(): Flow<List<NoteEntity>>

    @Query(
        """
        SELECT id,
               CASE WHEN isSecretLocked = 1 THEN '' ELSE title END AS title,
               CASE
                   WHEN isSecretLocked = 1 THEN ''
                   WHEN timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000) THEN ''
                   WHEN cachedExcerpt != '' THEN cachedExcerpt
                   ELSE SUBSTR(content, 1, 240)
               END AS excerpt,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN 0
                   ELSE cachedWordCount
               END AS cachedWordCount,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN 0
                   ELSE LENGTH(content)
               END AS charCount,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE folderId END AS folderId,
               isFavorite, isPinned,
               timeSpentSec, createdAtMs, updatedAtMs, treeId, parentNoteId,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE treeNodeImageUri END AS treeNodeImageUri,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE colorHex END AS colorHex,
               noteKind,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE moodEmoji END AS moodEmoji,
               CASE WHEN isSecretLocked = 1 THEN 'IDEA' ELSE kanbanStatus END AS kanbanStatus,
               reminderAtMs, isStatusBarPinned,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE calendarDateKey END AS calendarDateKey,
               CASE WHEN isSecretLocked = 1 THEN 'earth' ELSE planetId END AS planetId,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE moonId END AS moonId,
               CASE WHEN isSecretLocked = 1 THEN NULL ELSE countryCode END AS countryCode,
               isSecretLocked, timeCapsuleUnlockAtMs,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN 0
                   ELSE cachedWikiLinksCount
               END AS cachedWikiLinksCount,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN '[]'
                   ELSE cachedInlineTagsJson
               END AS cachedInlineTagsJson,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN 0
                   ELSE cachedChecklistDone
               END AS cachedChecklistDone,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN 0
                   ELSE cachedChecklistTotal
               END AS cachedChecklistTotal,
               CASE
                   WHEN isSecretLocked = 1 OR (timeCapsuleUnlockAtMs IS NOT NULL AND timeCapsuleUnlockAtMs > (CAST(strftime('%s','now') AS INTEGER) * 1000)) THEN '[]'
                   ELSE tagIdsJson
               END AS tagIdsJson
        FROM notes
        WHERE isTrashed = 0
        ORDER BY isPinned DESC, updatedAtMs DESC
        """,
    )
    fun observeActiveSummaries(): Flow<List<NoteSummaryRow>>

    @Query(
        """
        SELECT id FROM notes
        WHERE isTrashed = 0
          AND isSecretLocked = 0
          AND (timeCapsuleUnlockAtMs IS NULL OR timeCapsuleUnlockAtMs <= :nowMs)
          AND (title LIKE '%' || :query || '%' ESCAPE '\' OR content LIKE '%' || :query || '%' ESCAPE '\')
        ORDER BY isPinned DESC, updatedAtMs DESC
        LIMIT 200
        """,
    )
    suspend fun searchActiveNoteIds(query: String, nowMs: Long = System.currentTimeMillis()): List<String>

    @Query("SELECT * FROM notes WHERE isTrashed = 1 ORDER BY trashedAtMs DESC")
    fun observeTrashedNotes(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes ORDER BY updatedAtMs DESC")
    suspend fun getAllNotesOnce(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): NoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notes: List<NoteEntity>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteForever(id: String)

    @Query("DELETE FROM notes WHERE isTrashed = 1")
    suspend fun emptyTrash()

    @Query("UPDATE notes SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderFromNotes(folderId: String)

    @Query("UPDATE notes SET parentNoteId = NULL WHERE parentNoteId = :parentId")
    suspend fun detachChildrenOfNote(parentId: String)

    @Query("UPDATE notes SET parentNoteId = NULL WHERE parentNoteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
    suspend fun detachChildrenOfTrashedNotes()

    @Query("SELECT id FROM notes WHERE isTrashed = 1")
    suspend fun getTrashedNoteIds(): List<String>

    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND reminderAtMs IS NOT NULL")
    suspend fun getNotesWithActiveReminders(): List<NoteEntity>

    @Query("UPDATE notes SET reminderAtMs = :reminderAtMs WHERE id = :noteId")
    suspend fun updateReminderAt(noteId: String, reminderAtMs: Long?)

    @Query("UPDATE notes SET isStatusBarPinned = 0 WHERE id = :noteId")
    suspend fun clearStatusBarPin(noteId: String)

    @Query("SELECT * FROM notes WHERE isTrashed = 0 AND isStatusBarPinned = 1")
    suspend fun getStatusBarPinnedNotes(): List<NoteEntity>

    @Query("UPDATE notes SET isStatusBarPinned = 0 WHERE isStatusBarPinned = 1")
    suspend fun clearAllStatusBarPins()

    @Query("SELECT COUNT(*) FROM notes WHERE isSecretLocked = 1 AND encryptionVersion >= 1")
    suspend fun countEncryptedSecretNotes(): Int

    @Query("UPDATE notes SET isTrashed = :isTrashed, trashedAtMs = :trashedAtMs, updatedAtMs = :updatedAtMs WHERE id = :noteId")
    suspend fun updateTrashedState(noteId: String, isTrashed: Boolean, trashedAtMs: Long?, updatedAtMs: Long)

    @Query(
        """
        UPDATE notes SET
            cachedExcerpt = :excerpt,
            cachedWordCount = :wordCount,
            cachedWikiLinksCount = :wikiLinksCount,
            cachedInlineTagsJson = :inlineTagsJson,
            cachedChecklistDone = :checklistDone,
            cachedChecklistTotal = :checklistTotal
        WHERE id = :noteId
        """,
    )
    suspend fun updateCachedSummaryMeta(
        noteId: String,
        excerpt: String,
        wordCount: Int,
        wikiLinksCount: Int,
        inlineTagsJson: String,
        checklistDone: Int,
        checklistTotal: Int,
    )

    @Query("UPDATE notes SET planetId = 'earth', moonId = NULL WHERE planetId = :planetId")
    suspend fun resetPlanetForDeletedCustomPlanet(planetId: String)

    @Query("SELECT * FROM notes WHERE isSecretLocked = 1 AND encryptionVersion = 0")
    suspend fun getLegacyPlaintextSecretNotes(): List<NoteEntity>
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun getAllOnce(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(folders: List<FolderEntity>)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun getAllOnce(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(tag: TagEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tags: List<TagEntity>)

    @Query("DELETE FROM tags WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface NoteSnapshotDao {
    @Query("SELECT * FROM note_snapshots WHERE noteId = :noteId ORDER BY savedAtMs DESC")
    fun observeForNote(noteId: String): Flow<List<NoteSnapshotEntity>>

    @Query("SELECT * FROM note_snapshots WHERE noteId = :noteId ORDER BY savedAtMs DESC")
    suspend fun getForNoteOnce(noteId: String): List<NoteSnapshotEntity>

    @Query("SELECT * FROM note_snapshots ORDER BY savedAtMs DESC")
    suspend fun getAllOnce(): List<NoteSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: NoteSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<NoteSnapshotEntity>)

    @Query("DELETE FROM note_snapshots WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM note_snapshots WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: String)

    @Query("DELETE FROM note_snapshots WHERE noteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
    suspend fun deleteForTrashedNotes()
}

@Dao
interface DiagramDao {
    @Query("SELECT * FROM diagrams ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<DiagramEntity>>

    @Query("SELECT * FROM diagrams ORDER BY updatedAtMs DESC")
    suspend fun getAllOnce(): List<DiagramEntity>

    @Query("SELECT * FROM diagrams WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DiagramEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(diagram: DiagramEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(diagrams: List<DiagramEntity>)

    @Query("DELETE FROM diagrams WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface InkNotebookDao {
    @Query("SELECT * FROM ink_notebooks ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<InkNotebookEntity>>

    @Query("SELECT * FROM ink_notebooks ORDER BY updatedAtMs DESC")
    suspend fun getAllOnce(): List<InkNotebookEntity>

    @Query("SELECT * FROM ink_notebooks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): InkNotebookEntity?

    @Query("SELECT * FROM ink_notebooks WHERE sourcePdfUri = :uri LIMIT 1")
    suspend fun getBySourcePdfUri(uri: String): InkNotebookEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notebook: InkNotebookEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notebooks: List<InkNotebookEntity>)

    @Query("DELETE FROM ink_notebooks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE ink_notebooks SET linkedNoteId = NULL WHERE linkedNoteId = :noteId")
    suspend fun clearLinkedNote(noteId: String)

    @Query("UPDATE ink_notebooks SET linkedNoteId = NULL WHERE linkedNoteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
    suspend fun clearLinkedNotesForTrashedNotes()
}

@Dao
interface FlashcardDao {
    @Query(
        """
        SELECT f.* FROM flashcards f
        LEFT JOIN notes n ON f.noteId = n.id
        WHERE n.id IS NULL
           OR (
               n.isTrashed = 0
               AND n.isSecretLocked = 0
               AND (n.timeCapsuleUnlockAtMs IS NULL OR n.timeCapsuleUnlockAtMs <= (CAST(strftime('%s','now') AS INTEGER) * 1000))
           )
        ORDER BY f.nextReviewAtMs ASC
        """,
    )
    fun observeAll(): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards ORDER BY nextReviewAtMs ASC")
    suspend fun getAllOnce(): List<FlashcardEntity>

    @Query("SELECT * FROM flashcards WHERE noteId = :noteId")
    suspend fun getForNoteOnce(noteId: String): List<FlashcardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(card: FlashcardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(cards: List<FlashcardEntity>)

    @Query("DELETE FROM flashcards WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM flashcards WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: String)

    @Query("DELETE FROM flashcards WHERE noteId IN (SELECT id FROM notes WHERE isTrashed = 1)")
    suspend fun deleteForTrashedNotes()
}

@Dao
interface CustomPlanetDao {
    @Query("SELECT * FROM custom_planets ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<CustomPlanetEntity>>

    @Query("SELECT * FROM custom_planets ORDER BY createdAtMs ASC")
    suspend fun getAllOnce(): List<CustomPlanetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(planet: CustomPlanetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(planets: List<CustomPlanetEntity>)

    @Query("DELETE FROM custom_planets WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [
        NoteEntity::class,
        FolderEntity::class,
        TagEntity::class,
        NoteSnapshotEntity::class,
        DiagramEntity::class,
        InkNotebookEntity::class,
        FlashcardEntity::class,
        CustomPlanetEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class MoriyumiDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun folderDao(): FolderDao
    abstract fun tagDao(): TagDao
    abstract fun noteSnapshotDao(): NoteSnapshotDao
    abstract fun diagramDao(): DiagramDao
    abstract fun inkNotebookDao(): InkNotebookDao
    abstract fun flashcardDao(): FlashcardDao
    abstract fun customPlanetDao(): CustomPlanetDao

    companion object {
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS chat_messages")
                db.execSQL(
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
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedWordCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN treeId TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN parentNoteId TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN treeWordGoal INTEGER NOT NULL DEFAULT 500")
                db.execSQL(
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
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN treeVisualStyle TEXT NOT NULL DEFAULT 'ORGANIC_TREE'")
                db.execSQL("ALTER TABLE notes ADD COLUMN treeNodeSlot INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE notes ADD COLUMN treeNodePosX REAL")
                db.execSQL("ALTER TABLE notes ADD COLUMN treeNodePosY REAL")
                db.execSQL("ALTER TABLE notes ADD COLUMN treeNodeImageUri TEXT")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN colorHex TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN noteKind TEXT NOT NULL DEFAULT 'TEXT'")
                db.execSQL("ALTER TABLE notes ADD COLUMN checklistJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE notes ADD COLUMN moodEmoji TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN kanbanStatus TEXT NOT NULL DEFAULT 'IDEA'")
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderAtMs INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN reminderRepeat TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE notes ADD COLUMN isStatusBarPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN calendarDateKey TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN planetId TEXT NOT NULL DEFAULT 'earth'")
                db.execSQL("ALTER TABLE notes ADD COLUMN moonId TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN countryCode TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN geoLat REAL")
                db.execSQL("ALTER TABLE notes ADD COLUMN geoLon REAL")
                db.execSQL("ALTER TABLE notes ADD COLUMN isSecretLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN timeCapsuleUnlockAtMs INTEGER")
                db.execSQL("ALTER TABLE notes ADD COLUMN sourcePdfUri TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN sourcePdfPage INTEGER")
                // Room's onValidateSchema() checks TableInfo.indices strictly against @Entity(indices).
                // Drop any undeclared legacy indices from earlier migrations so upgrades from v2..v5 never crash.
                db.execSQL("DROP INDEX IF EXISTS idx_notes_active_sort")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_folder")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_tree")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_calendar")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_planet")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_country")
                db.execSQL(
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
                db.execSQL(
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
                db.execSQL(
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
            }
        }

        /**
         * Unified RC1 Schema Migration (v6 -> v7):
         * Single non-destructive schema step combining:
         * 1. SEC-03 encrypted secret-note columns (`encryptedPayload`, `encryptionVersion`).
         * 2. H1 precomputed summary metadata columns (`cachedExcerpt`, `cachedWikiLinksCount`,
         *    `cachedInlineTagsJson`, `cachedChecklistDone`, `cachedChecklistTotal`).
         * 3. Declared `@Entity(indices = [...])` for notes, note_snapshots, and flashcards.
         */
        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN encryptedPayload TEXT")
                db.execSQL("ALTER TABLE notes ADD COLUMN encryptionVersion INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedExcerpt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedWikiLinksCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedInlineTagsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedChecklistDone INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notes ADD COLUMN cachedChecklistTotal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("DROP INDEX IF EXISTS idx_notes_country")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_active_sort ON notes (isTrashed, isPinned, updatedAtMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_folder ON notes (folderId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_tree ON notes (treeId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_calendar ON notes (calendarDateKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_notes_planet ON notes (planetId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_snapshots_note ON note_snapshots (noteId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_flashcards_note ON flashcards (noteId)")
            }
        }

        @Volatile
        private var INSTANCE: MoriyumiDatabase? = null

        fun getInstance(context: Context): MoriyumiDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MoriyumiDatabase::class.java,
                    "moriyumi_studio_v2.db",
                )
                    .addCallback(
                        object : RoomDatabase.Callback() {
                            override fun onOpen(db: SupportSQLiteDatabase) {
                                super.onOpen(db)
                                // SEC-03: Zero freed/overwritten SQLite pages so locked/deleted plaintext cannot linger on disk
                                runCatching { db.execSQL("PRAGMA secure_delete = ON") }
                            }
                        },
                    )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
