package com.moryjin.moriyumi.core.database

import com.moryjin.moriyumi.core.model.tr

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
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
import com.moryjin.moriyumi.core.model.MoriyumiSettings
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
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

private val Context.moriyumiDataStore: DataStore<Preferences> by preferencesDataStore(name = "moriyumi_prefs_v2")

class MoriyumiStorage(context: Context) {
    private val appContext = context.applicationContext
    val db: MoriyumiDatabase = MoriyumiDatabase.getInstance(appContext)
    private val dataStore = appContext.moriyumiDataStore
    val secretKeyManager = AndroidSecretKeyManager(dataStore)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val noteMutexes = ConcurrentHashMap<String, Mutex>()

    private fun noteMutex(noteId: String): Mutex =
        noteMutexes.computeIfAbsent(noteId) { Mutex() }

    /** Serializes all read-modify-write operations targeting [noteId] to prevent concurrent save/lock races. */
    suspend fun <T> withNoteLock(noteId: String, block: suspend () -> T): T =
        noteMutex(noteId).withLock { block() }

    /** Applies a [MoriyumiSettings] transform inside an already-open atomic `dataStore.edit` block. */
    fun applySettingsTransformInPlace(p: MutablePreferences, transform: (MoriyumiSettings) -> MoriyumiSettings) {
        val cur = decodeSettings(p)
        val next = transform(cur)
        writeSettingsToPrefs(p, next)
    }

    @Serializable
    private data class SecretNotePayload(
        val title: String,
        val content: String,
        val checklistItems: List<ChecklistItem> = emptyList(),
        val attachments: List<NoteAttachment> = emptyList(),
    )

    private fun decodeSettings(p: Preferences): MoriyumiSettings {
        val openTabs = runCatching {
            json.decodeFromString<List<String>>(p[KEY_OPEN_TABS] ?: "[]")
        }.getOrDefault(emptyList())
        return MoriyumiSettings(
            themeMode = runCatching {
                MoriyumiThemeMode.valueOf(p[KEY_THEME] ?: MoriyumiThemeMode.MORI_GLASS.name)
            }.getOrDefault(MoriyumiThemeMode.MORI_GLASS),
            fontSizeSp = (p[KEY_FONT_SIZE] ?: 17f).coerceIn(13f, 28f),
            vaultName = (p[KEY_VAULT_NAME] ?: tr("خزنة فاليث")).let {
                if (it.isBlank() || it == "خزنة موريومي") tr("خزنة فاليث") else it
            },
            pinnedEmblemId = p[KEY_PINNED_EMBLEM].orEmpty(),
            reduceMotion = p[KEY_REDUCE_MOTION] ?: false,
            securityEnabled = p[KEY_SEC_ENABLED] ?: false,
            biometricEnabled = p[KEY_BIO_ENABLED] ?: false,
            autoLockMinutes = (p[KEY_AUTOLOCK_MIN] ?: 5).coerceIn(0, 60),
            pinSaltHex = p[KEY_PIN_SALT].orEmpty(),
            pinHashHex = p[KEY_PIN_HASH].orEmpty(),
            openTabIds = openTabs,
            lastDriveBackupAtMs = p[KEY_LAST_DRIVE_BACKUP] ?: 0L,
            focusLeaveGraceMinutes = (p[KEY_FOCUS_GRACE_MIN] ?: 2).coerceIn(1, 30),
            focusRepeatWarningMinutes = (p[KEY_FOCUS_REPEAT_MIN] ?: 2).coerceIn(1, 30),
            focusCustomReturnMessage = p[KEY_FOCUS_CUSTOM_MSG].orEmpty(),
            hasCompletedOnboardingTour = p[KEY_TOUR_COMPLETED] ?: false,
            quietAchievements = p[KEY_QUIET_ACHIEVEMENTS] ?: false,
            homeViewMode = p[KEY_HOME_VIEW_MODE] ?: "LIST",
            bionicReadingEnabled = p[KEY_BIONIC_READING] ?: false,
            safMirrorTreeUri = p[KEY_SAF_MIRROR_URI].orEmpty(),
            failedPinAttempts = (p[KEY_FAILED_PIN_ATTEMPTS] ?: 0).coerceAtLeast(0),
            pinLockoutUntilMs = (p[KEY_PIN_LOCKOUT_UNTIL] ?: 0L).coerceAtLeast(0L),
            pinLockoutUntilElapsedMs = (p[KEY_PIN_LOCKOUT_UNTIL_ELAPSED] ?: 0L).coerceAtLeast(0L),
            pinLockoutBootCount = p[KEY_PIN_LOCKOUT_BOOT_COUNT] ?: -1,
            pinUpgradeRecommended = p[KEY_PIN_UPGRADE_REC] ?: false,
            recoveryKeyEnabled = p[KEY_RECOVERY_ENABLED] ?: false,
            appLanguage = p[KEY_APP_LANGUAGE] ?: com.moryjin.moriyumi.core.model.VaelithLanguage.SYSTEM.tag,
            simpleModeEnabled = p[KEY_SIMPLE_MODE] ?: false,
            askTitleBeforeNewNote = p[KEY_ASK_TITLE_FIRST] ?: true,
            counterUnitMode = p[KEY_COUNTER_UNIT_MODE] ?: com.moryjin.moriyumi.core.model.CounterUnitMode.BOTH.name,
            writingPaperTint = p[KEY_WRITING_PAPER_TINT] ?: com.moryjin.moriyumi.core.model.WritingPaperTint.THEME_DEFAULT.name,
            writingLineSpacing = p[KEY_WRITING_LINE_SPACING] ?: com.moryjin.moriyumi.core.model.WritingLineSpacing.COMFORTABLE.name,
            writingTextAlign = p[KEY_WRITING_TEXT_ALIGN] ?: com.moryjin.moriyumi.core.model.WritingTextAlign.START.name,
            pdfFlipHorizontal = p[KEY_PDF_FLIP_HORIZONTAL] ?: true,
            writingFontFamily = p[KEY_WRITING_FONT_FAMILY] ?: com.moryjin.moriyumi.core.model.WritingFontFamily.SANS.name,
            focusParagraphMode = p[KEY_FOCUS_PARAGRAPH_MODE] ?: false,
            workspaceProfile = p[KEY_WORKSPACE_PROFILE] ?: com.moryjin.moriyumi.core.model.WorkspaceProfile.FULL_STUDIO.name,
            motionPreset = p[KEY_MOTION_PRESET] ?: com.moryjin.moriyumi.core.model.VaelithMotionPreset.FULL.name,
            hapticsPreset = p[KEY_HAPTICS_PRESET] ?: com.moryjin.moriyumi.core.model.VaelithHapticsPreset.SOFT.name,
            interactiveNotchEnabled = p[KEY_INTERACTIVE_NOTCH] ?: true,
            solarSpeedMultiplier = (p[KEY_SOLAR_SPEED] ?: 0.30f).coerceIn(0.10f, 10f),
            activeCustomFontId = p[KEY_ACTIVE_CUSTOM_FONT] ?: "",
            decoyPinSaltHex = p[KEY_DECOY_PIN_SALT] ?: "",
            decoyPinHashHex = p[KEY_DECOY_PIN_HASH] ?: "",
        )
    }

    private fun decodeGamification(p: Preferences): GamificationState {
        val stickers = runCatching { json.decodeFromString<List<String>>(p[KEY_STICKERS_JSON] ?: "[]") }.getOrDefault(emptyList())
        val completedTrees = runCatching { json.decodeFromString<List<String>>(p[KEY_COMPLETED_TREES_JSON] ?: "[]") }.getOrDefault(emptyList())
        val history = runCatching { json.decodeFromString<Map<String, Int>>(p[KEY_DAILY_WORDS_HISTORY_JSON] ?: "{}") }.getOrDefault(emptyMap())
        val milestones = runCatching { json.decodeFromString<List<String>>(p[KEY_UNLOCKED_MILESTONES_JSON] ?: "[]") }.getOrDefault(emptyList())
        return GamificationState(
            totalXp = p[KEY_XP] ?: 0,
            totalWords = p[KEY_TOTAL_WORDS] ?: 0,
            currentStreak = p[KEY_CUR_STREAK] ?: 0,
            longestStreak = p[KEY_MAX_STREAK] ?: 0,
            lastActiveDate = p[KEY_LAST_ACTIVE].orEmpty(),
            unlockedStickerIds = stickers,
            completedTreeIds = completedTrees,
            dailyWordGoal = (p[KEY_DAILY_WORD_GOAL] ?: 500).coerceIn(50, 20_000),
            autoIncreaseGoalEnabled = p[KEY_AUTO_INC_GOAL] ?: true,
            goalIncreaseStep = (p[KEY_GOAL_INC_STEP] ?: 50).coerceIn(10, 2_000),
            goalIncreaseEveryDays = (p[KEY_GOAL_INC_DAYS] ?: 7).coerceIn(1, 90),
            dailyWordsToday = (p[KEY_DAILY_WORDS_TODAY] ?: 0).coerceAtLeast(0),
            dailyWordsDate = p[KEY_DAILY_WORDS_DATE].orEmpty(),
            dailyGoalStreak = (p[KEY_DAILY_GOAL_STREAK] ?: 0).coerceAtLeast(0),
            longestDailyGoalStreak = (p[KEY_LONGEST_DAILY_GOAL_STREAK] ?: 0).coerceAtLeast(0),
            dailyGoalLastMetDate = p[KEY_DAILY_GOAL_LAST_MET].orEmpty(),
            totalGoalDaysCompleted = (p[KEY_TOTAL_GOAL_DAYS] ?: 0).coerceAtLeast(0),
            dailyWordsHistory = history,
            unseenAchievementsCount = (p[KEY_UNSEEN_ACHIEVEMENTS] ?: 0).coerceAtLeast(0),
            unlockedMilestones = milestones,
        )
    }

    val settings: Flow<MoriyumiSettings> = dataStore.data.map { p -> decodeSettings(p) }

    val gamification: Flow<GamificationState> = dataStore.data.map { p -> decodeGamification(p) }

    val authorStudio: Flow<AuthorStudioWorkspace> = dataStore.data.map { p ->
        val raw = p[KEY_AUTHOR_STUDIO_JSON]
        if (raw.isNullOrBlank()) AuthorStudioWorkspace()
        else runCatching { json.decodeFromString<AuthorStudioWorkspace>(raw) }.getOrDefault(AuthorStudioWorkspace())
    }

    suspend fun currentAuthorStudioOnce(): AuthorStudioWorkspace = authorStudio.first()

    suspend fun updateAuthorStudio(transform: (AuthorStudioWorkspace) -> AuthorStudioWorkspace): AuthorStudioWorkspace {
        var updated = AuthorStudioWorkspace()
        dataStore.edit { p ->
            val current = p[KEY_AUTHOR_STUDIO_JSON]?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { json.decodeFromString<AuthorStudioWorkspace>(raw) }.getOrNull()
            } ?: AuthorStudioWorkspace()
            updated = transform(current)
            p[KEY_AUTHOR_STUDIO_JSON] = json.encodeToString(updated)
        }
        return updated
    }

    val activeNotes: Flow<List<NoteItem>> = db.noteDao().observeActiveNotes().map { list -> list.map { it.toModel() } }
    val activeSummaries: Flow<List<NoteSummary>> = db.noteDao().observeActiveSummaries().map { list ->
        list.map {
            NoteSummary(
                id = it.id,
                title = it.title,
                excerpt = it.excerpt,
                cachedWordCount = it.cachedWordCount,
                charCount = it.charCount,
                folderId = it.folderId,
                isFavorite = it.isFavorite,
                isPinned = it.isPinned,
                timeSpentSec = it.timeSpentSec,
                createdAtMs = it.createdAtMs,
                updatedAtMs = it.updatedAtMs,
                treeId = it.treeId,
                parentNoteId = it.parentNoteId,
                treeNodeImageUri = it.treeNodeImageUri,
                colorHex = it.colorHex,
                noteKind = runCatching { NoteKind.valueOf(it.noteKind) }.getOrDefault(NoteKind.TEXT),
                moodEmoji = it.moodEmoji,
                kanbanStatus = runCatching { KanbanStatus.valueOf(it.kanbanStatus) }.getOrDefault(KanbanStatus.IDEA),
                reminderAtMs = it.reminderAtMs,
                isStatusBarPinned = it.isStatusBarPinned,
                calendarDateKey = it.calendarDateKey,
                planetId = it.planetId.ifBlank { DefaultSolarSystem.EARTH_ID },
                moonId = it.moonId,
                countryCode = it.countryCode,
                isSecretLocked = it.isSecretLocked,
                timeCapsuleUnlockAtMs = it.timeCapsuleUnlockAtMs,
                cachedLinkCount = it.cachedWikiLinksCount,
                cachedInlineTags = runCatching { json.decodeFromString<List<String>>(it.cachedInlineTagsJson) }.getOrDefault(emptyList()),
                cachedChecklistDone = it.cachedChecklistDone,
                cachedChecklistTotal = it.cachedChecklistTotal,
                tagIds = runCatching { json.decodeFromString<List<String>>(it.tagIdsJson) }.getOrDefault(emptyList()),
            )
        }
    }.flowOn(Dispatchers.Default)
    val trashedNotes: Flow<List<NoteItem>> = db.noteDao().observeTrashedNotes().map { list -> list.map { it.toModel() } }
    val folders: Flow<List<FolderItem>> = db.folderDao().observeAll().map { list ->
        list.map { FolderItem(it.id, it.name, it.colorHex, it.createdAtMs) }
    }
    val tags: Flow<List<TagItem>> = db.tagDao().observeAll().map { list ->
        list.map { TagItem(it.id, it.name, it.colorHex) }
    }
    val diagrams: Flow<List<DiagramDocument>> = db.diagramDao().observeAll().map { list ->
        list.map { it.toModel() }
    }
    val inkNotebooks: Flow<List<InkNotebook>> = db.inkNotebookDao().observeAll().map { list ->
        list.map { it.toModel() }
    }
    val flashcards: Flow<List<FlashcardItem>> = db.flashcardDao().observeAll().map { list ->
        list.map { it.toModel() }
    }
    val customPlanets: Flow<List<CustomPlanetRecord>> = db.customPlanetDao().observeAll().map { list ->
        list.map { it.toModel() }
    }

    suspend fun searchActiveNoteIds(query: String): List<String> {
        val escaped = query
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return db.noteDao().searchActiveNoteIds(escaped)
    }

    fun observeSnapshots(noteId: String): Flow<List<NoteSnapshot>> =
        db.noteSnapshotDao().observeForNote(noteId).map { list ->
            list.map { NoteSnapshot(it.id, it.noteId, it.title, it.content, it.savedAtMs) }
        }

    suspend fun recordSnapshot(noteId: String, title: String, content: String) {
        val trimmedContent = content.trim()
        if (title.isBlank() && trimmedContent.isBlank()) return
        // SEC-03: Never persist plaintext version snapshots for secret-locked notes
        if (db.noteDao().getById(noteId)?.isSecretLocked == true) return
        val existing = db.noteSnapshotDao().getForNoteOnce(noteId)
        val latest = existing.firstOrNull()
        if (latest != null && latest.title == title && latest.content == content) return
        // Cap snapshot size for ultra-massive notes so Room stays lean
        val safeSnapshotContent = if (content.length > 250_000) content.take(250_000) else content
        db.noteSnapshotDao().insert(
            NoteSnapshotEntity(
                id = UUID.randomUUID().toString(),
                noteId = noteId,
                title = title,
                content = safeSnapshotContent,
                savedAtMs = System.currentTimeMillis(),
            ),
        )
        val updated = db.noteSnapshotDao().getForNoteOnce(noteId)
        if (updated.size > MAX_SNAPSHOTS_PER_NOTE) {
            val staleIds = updated.drop(MAX_SNAPSHOTS_PER_NOTE).map { it.id }
            db.noteSnapshotDao().deleteByIds(staleIds)
        }
    }

    suspend fun updateSettings(transform: (MoriyumiSettings) -> MoriyumiSettings) {
        dataStore.edit { p ->
            val cur = decodeSettings(p)
            val next = transform(cur)
            writeSettingsToPrefs(p, next)
        }
    }

    private fun writeSettingsToPrefs(p: MutablePreferences, next: MoriyumiSettings) {
        p[KEY_THEME] = next.themeMode.name
        p[KEY_FONT_SIZE] = next.fontSizeSp.coerceIn(13f, 28f)
        p[KEY_VAULT_NAME] = next.vaultName.trim().ifBlank { tr("خزنة فاليث") }
        p[KEY_PINNED_EMBLEM] = next.pinnedEmblemId
        p[KEY_REDUCE_MOTION] = next.reduceMotion
        p[KEY_SEC_ENABLED] = next.securityEnabled
        p[KEY_BIO_ENABLED] = next.biometricEnabled
        p[KEY_AUTOLOCK_MIN] = next.autoLockMinutes.coerceIn(0, 60)
        p[KEY_PIN_SALT] = next.pinSaltHex
        p[KEY_PIN_HASH] = next.pinHashHex
        p[KEY_OPEN_TABS] = json.encodeToString(next.openTabIds.distinct().take(6))
        p[KEY_LAST_DRIVE_BACKUP] = next.lastDriveBackupAtMs
        p[KEY_FOCUS_GRACE_MIN] = next.focusLeaveGraceMinutes.coerceIn(1, 30)
        p[KEY_FOCUS_REPEAT_MIN] = next.focusRepeatWarningMinutes.coerceIn(1, 30)
        p[KEY_FOCUS_CUSTOM_MSG] = next.focusCustomReturnMessage.take(240)
        p[KEY_TOUR_COMPLETED] = next.hasCompletedOnboardingTour
        p[KEY_QUIET_ACHIEVEMENTS] = next.quietAchievements
        p[KEY_HOME_VIEW_MODE] = next.homeViewMode
        p[KEY_BIONIC_READING] = next.bionicReadingEnabled
        p[KEY_SAF_MIRROR_URI] = next.safMirrorTreeUri
        p[KEY_FAILED_PIN_ATTEMPTS] = next.failedPinAttempts.coerceAtLeast(0)
        p[KEY_PIN_LOCKOUT_UNTIL] = next.pinLockoutUntilMs.coerceAtLeast(0L)
        p[KEY_PIN_LOCKOUT_UNTIL_ELAPSED] = next.pinLockoutUntilElapsedMs.coerceAtLeast(0L)
        p[KEY_PIN_LOCKOUT_BOOT_COUNT] = next.pinLockoutBootCount
        p[KEY_PIN_UPGRADE_REC] = next.pinUpgradeRecommended
        p[KEY_RECOVERY_ENABLED] = next.recoveryKeyEnabled
        p[KEY_APP_LANGUAGE] = next.appLanguage
        p[KEY_SIMPLE_MODE] = next.simpleModeEnabled
        p[KEY_ASK_TITLE_FIRST] = next.askTitleBeforeNewNote
        p[KEY_COUNTER_UNIT_MODE] = next.counterUnitMode
        p[KEY_WRITING_PAPER_TINT] = next.writingPaperTint
        p[KEY_WRITING_LINE_SPACING] = next.writingLineSpacing
        p[KEY_WRITING_TEXT_ALIGN] = next.writingTextAlign
        p[KEY_PDF_FLIP_HORIZONTAL] = next.pdfFlipHorizontal
        p[KEY_WRITING_FONT_FAMILY] = next.writingFontFamily
        p[KEY_FOCUS_PARAGRAPH_MODE] = next.focusParagraphMode
        p[KEY_WORKSPACE_PROFILE] = next.workspaceProfile
        p[KEY_MOTION_PRESET] = next.motionPreset
        p[KEY_HAPTICS_PRESET] = next.hapticsPreset
        p[KEY_INTERACTIVE_NOTCH] = next.interactiveNotchEnabled
        p[KEY_SOLAR_SPEED] = next.solarSpeedMultiplier.coerceIn(0.10f, 10f)
        p[KEY_ACTIVE_CUSTOM_FONT] = next.activeCustomFontId
        p[KEY_DECOY_PIN_SALT] = next.decoyPinSaltHex
        p[KEY_DECOY_PIN_HASH] = next.decoyPinHashHex
    }

    suspend fun updateGamification(transform: (GamificationState) -> GamificationState): GamificationState {
        var result = GamificationState()
        dataStore.edit { p ->
            val cur = decodeGamification(p)
            val next = transform(cur)
            result = next
            p[KEY_XP] = next.totalXp
            p[KEY_TOTAL_WORDS] = next.totalWords
            p[KEY_CUR_STREAK] = next.currentStreak
            p[KEY_MAX_STREAK] = next.longestStreak
            p[KEY_LAST_ACTIVE] = next.lastActiveDate
            p[KEY_STICKERS_JSON] = json.encodeToString(next.unlockedStickerIds)
            p[KEY_COMPLETED_TREES_JSON] = json.encodeToString(next.completedTreeIds.distinct())
            p[KEY_DAILY_WORD_GOAL] = next.dailyWordGoal.coerceIn(50, 20_000)
            p[KEY_AUTO_INC_GOAL] = next.autoIncreaseGoalEnabled
            p[KEY_GOAL_INC_STEP] = next.goalIncreaseStep.coerceIn(10, 2_000)
            p[KEY_GOAL_INC_DAYS] = next.goalIncreaseEveryDays.coerceIn(1, 90)
            p[KEY_DAILY_WORDS_TODAY] = next.dailyWordsToday.coerceAtLeast(0)
            p[KEY_DAILY_WORDS_DATE] = next.dailyWordsDate
            p[KEY_DAILY_GOAL_STREAK] = next.dailyGoalStreak.coerceAtLeast(0)
            p[KEY_LONGEST_DAILY_GOAL_STREAK] = next.longestDailyGoalStreak.coerceAtLeast(0)
            p[KEY_DAILY_GOAL_LAST_MET] = next.dailyGoalLastMetDate
            p[KEY_TOTAL_GOAL_DAYS] = next.totalGoalDaysCompleted.coerceAtLeast(0)
            p[KEY_DAILY_WORDS_HISTORY_JSON] = json.encodeToString(next.dailyWordsHistory)
            p[KEY_UNSEEN_ACHIEVEMENTS] = next.unseenAchievementsCount.coerceAtLeast(0)
            p[KEY_UNLOCKED_MILESTONES_JSON] = json.encodeToString(next.unlockedMilestones.distinct())
        }
        return result
    }

    suspend fun saveNote(note: NoteItem) = withNoteLock(note.id) {
        saveNoteUnlocked(note)
    }

    suspend fun saveNoteUnlocked(note: NoteItem) {
        if (note.isLockedContentUnavailable && !note.isSecretLocked) {
            throw IllegalStateException(
                "Cannot clear secret lock on note '${note.id}' while content is locked/unavailable; unlock secret note first",
            )
        }
        val entity = if (note.isSecretLocked) {
            if (note.isLockedContentUnavailable) {
                // Preserve existing encrypted payload when metadata (e.g. folder/pin/trash) changes while locked
                val existing = db.noteDao().getById(note.id)
                if (existing != null && existing.encryptionVersion >= 1 && !existing.encryptedPayload.isNullOrBlank()) {
                    note.toEntity().copy(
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
                } else {
                    // Deleted concurrently while locked — do NOT resurrect an empty secret note!
                    return
                }
            } else {
                encryptNoteToEntity(note)
            }
        } else {
            note.toEntity()
        }
        db.withTransaction {
            db.noteDao().upsert(entity)
            if (note.isSecretLocked) {
                // SEC-03: Never retain plaintext version history or flashcards for secret-locked notes
                db.noteSnapshotDao().deleteForNote(note.id)
                db.flashcardDao().deleteForNote(note.id)
            }
        }
        if (note.isSecretLocked) {
            checkpointWalTruncate()
        }
    }

    /** Atomically updates trash state via SQL so secret notes never need DEK re-encryption just to trash/restore. */
    suspend fun updateNoteTrashedState(noteId: String, isTrashed: Boolean, trashedAtMs: Long?) = withNoteLock(noteId) {
        db.noteDao().updateTrashedState(
            noteId = noteId,
            isTrashed = isTrashed,
            trashedAtMs = trashedAtMs,
            updatedAtMs = System.currentTimeMillis(),
        )
    }

    suspend fun countEncryptedSecretNotes(): Int = db.noteDao().countEncryptedSecretNotes()

    suspend fun getStatusBarPinnedNotes(): List<NoteItem> =
        db.noteDao().getStatusBarPinnedNotes().map { it.toModel() }

    suspend fun clearAllStatusBarPins() = db.noteDao().clearAllStatusBarPins()

    /**
     * One-shot idempotent backfill for v6 -> v7 upgraded vaults:
     * Populates precomputed `cachedExcerpt`, `cachedWikiLinksCount`, `cachedInlineTagsJson`,
     * `cachedChecklistDone`, and `cachedChecklistTotal` without modifying `updatedAtMs`.
     */
    suspend fun backfillV7CachedSummariesIfNeeded(): Int {
        val prefs = dataStore.data.first()
        if (prefs[KEY_V7_SUMMARY_BACKFILLED] == true) return 0
        val all = db.noteDao().getAllNotesOnce()
        var updatedCount = 0
        val nonSecret = all.filter { !it.isSecretLocked && it.encryptionVersion == 0 }
        nonSecret.chunked(200).forEach { chunk ->
            db.withTransaction {
                chunk.forEach { row ->
                    val model = row.toModel()
                    val rebuilt = model.toEntity()
                    val needsUpdate = row.cachedExcerpt != rebuilt.cachedExcerpt ||
                        row.cachedWikiLinksCount != rebuilt.cachedWikiLinksCount ||
                        row.cachedInlineTagsJson != rebuilt.cachedInlineTagsJson ||
                        row.cachedChecklistDone != rebuilt.cachedChecklistDone ||
                        row.cachedChecklistTotal != rebuilt.cachedChecklistTotal ||
                        (row.cachedWordCount == 0 && rebuilt.cachedWordCount > 0)
                    if (needsUpdate) {
                        db.noteDao().updateCachedSummaryMeta(
                            noteId = row.id,
                            excerpt = rebuilt.cachedExcerpt,
                            wordCount = rebuilt.cachedWordCount,
                            wikiLinksCount = rebuilt.cachedWikiLinksCount,
                            inlineTagsJson = rebuilt.cachedInlineTagsJson,
                            checklistDone = rebuilt.cachedChecklistDone,
                            checklistTotal = rebuilt.cachedChecklistTotal,
                        )
                        updatedCount++
                    }
                }
            }
        }
        dataStore.edit { p -> p[KEY_V7_SUMMARY_BACKFILLED] = true }
        return updatedCount
    }

    private fun checkpointWalTruncate() {
        runCatching {
            db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        }
    }

    private fun purgeOrphanedLocalFiles(candidatePaths: Collection<String>, stillReferencedPaths: Set<String>) {
        if (candidatePaths.isEmpty()) return
        val allowedRoots = listOf(
            File(appContext.filesDir, "moriyumi_media"),
            File(appContext.filesDir, "moriyumi_voice"),
        ).mapNotNull { runCatching { it.canonicalFile }.getOrNull() }
        candidatePaths.forEach { raw ->
            if (raw.isBlank() || raw in stillReferencedPaths) return@forEach
            val file = runCatching { File(raw).canonicalFile }.getOrNull() ?: return@forEach
            val insideAllowed = allowedRoots.any { root -> file.path.startsWith(root.path + File.separator) }
            if (insideAllowed && file.isFile) {
                runCatching { file.delete() }
            }
        }
    }

    private suspend fun encryptNoteToEntity(note: NoteItem): NoteEntity {
        val dek = secretKeyManager.getOrProvisionActiveDekForWrite()
            ?: error(tr("الخزنة السرية مقفلة — يجب التحقق من الرمز قبل حفظ الملاحظة السرية"))
        return try {
            val payloadJson = json.encodeToString(
                SecretNotePayload(
                    title = note.title,
                    content = note.content,
                    checklistItems = note.checklistItems,
                    attachments = note.attachments,
                ),
            )
            val encrypted = MoriyumiSecurityEngine.encryptSecretPayload(dek, note.id, payloadJson)
            note.toEntity().copy(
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
                encryptedPayload = encrypted,
                encryptionVersion = 1,
            )
        } finally {
            MoriyumiSecurityEngine.wipe(dek)
        }
    }

    suspend fun getNoteById(id: String): NoteItem? = db.noteDao().getById(id)?.toModel()

    /**
     * Decrypts a secret-locked note using the currently unlocked in-memory DEK.
     * Returns failure if the secret vault has not been authenticated in this session.
     */
    suspend fun getUnlockedNoteById(id: String): Result<NoteItem?> = runCatching {
        val entity = db.noteDao().getById(id) ?: return@runCatching null
        if (!entity.isSecretLocked) return@runCatching entity.toModel()
        if (entity.encryptionVersion >= 1 && !entity.encryptedPayload.isNullOrBlank()) {
            val dek = secretKeyManager.getActiveDekCopy()
                ?: error(tr("يجب التحقق من الرمز السري أو البصمة أولاً"))
            try {
                val payloadJson = MoriyumiSecurityEngine.decryptSecretPayload(dek, entity.id, entity.encryptedPayload).getOrThrow()
                val payload = json.decodeFromString<SecretNotePayload>(payloadJson)
                entity.toModel().copy(
                    title = payload.title,
                    content = payload.content,
                    checklistItems = payload.checklistItems,
                    attachments = payload.attachments,
                    isLockedContentUnavailable = false,
                )
            } finally {
                MoriyumiSecurityEngine.wipe(dek)
            }
        } else {
            // Legacy plaintext secret note — return content once unlocked so it can be migrated cleanly
            entity.toModel().copy(isLockedContentUnavailable = false)
        }
    }

    /**
     * Non-destructive migration of legacy plaintext secret notes (`encryptionVersion == 0`):
     * 1. Writes an automatic safety backup before touching any row.
     * 2. Encrypts every legacy secret note and verifies decrypt round-trip before committing.
     */
    suspend fun migrateLegacyPlaintextSecretNotes(): Result<Int> = runCatching {
        val legacy = db.noteDao().getLegacyPlaintextSecretNotes()
        if (legacy.isEmpty()) return@runCatching 0
        val dek = secretKeyManager.getOrProvisionActiveDekForWrite()
            ?: error(tr("لا يمكن ترحيل الملاحظات السرية قبل فتح القفل"))
        try {
            val backupDir = File(appContext.filesDir, "secret_migration_backup").apply { mkdirs() }
            val safetyFile = File(backupDir, "pre_sec_migration_${System.currentTimeMillis()}.enc")
            val rawLegacyJson = json.encodeToString(legacy.map { it.toModel() })
            val encryptedSafety = MoriyumiSecurityEngine.encryptSecretPayload(dek, "secret_migration_backup", rawLegacyJson)
            safetyFile.writeText(encryptedSafety, Charsets.UTF_8)

            try {
                val encryptedEntities = legacy.map { row ->
                    val model = row.toModel()
                    val payloadJson = json.encodeToString(
                        SecretNotePayload(
                            title = model.title,
                            content = model.content,
                            checklistItems = model.checklistItems,
                            attachments = model.attachments,
                        ),
                    )
                    val envelope = MoriyumiSecurityEngine.encryptSecretPayload(dek, row.id, payloadJson)
                    // Round-trip verify BEFORE wiping plaintext
                    val check = MoriyumiSecurityEngine.decryptSecretPayload(dek, row.id, envelope).getOrThrow()
                    check(check == payloadJson) { "Round-trip checksum mismatch for note ${row.id}" }
                    row.copy(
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
                check(encryptedEntities.size == legacy.size) { "Migration count mismatch" }
                db.withTransaction {
                    db.noteDao().upsertAll(encryptedEntities)
                    // Also delete any plaintext historical snapshots & flashcards of secret notes
                    legacy.forEach {
                        db.noteSnapshotDao().deleteForNote(it.id)
                        db.flashcardDao().deleteForNote(it.id)
                    }
                }
                checkpointWalTruncate()
                encryptedEntities.size
            } finally {
                // Always clean up encrypted migration safety file once finished or aborted
                runCatching { safetyFile.delete() }
            }
        } finally {
            MoriyumiSecurityEngine.wipe(dek)
        }
    }

    suspend fun deleteNoteForever(id: String) = withNoteLock(id) {
        val candidateFiles = mutableSetOf<String>()
        val target = db.noteDao().getById(id)
        if (target != null) {
            val model = if (target.isSecretLocked && target.encryptionVersion >= 1 && secretKeyManager.isUnlocked()) {
                getUnlockedNoteById(id).getOrNull() ?: target.toModel()
            } else {
                target.toModel()
            }
            model.attachments.forEach { candidateFiles += it.uri }
            model.treeNodeImageUri?.let { candidateFiles += it }
        }
        db.withTransaction {
            db.noteSnapshotDao().deleteForNote(id)
            db.flashcardDao().deleteForNote(id)
            db.noteDao().detachChildrenOfNote(id)
            db.inkNotebookDao().clearLinkedNote(id)
            db.noteDao().deleteForever(id)
        }
        if (candidateFiles.isNotEmpty()) {
            val remainingAll = db.noteDao().getAllNotesOnce()
            val hasUninspectableLockedSecret = remainingAll.any {
                it.isSecretLocked && it.encryptionVersion >= 1 && !secretKeyManager.isUnlocked()
            }
            if (!hasUninspectableLockedSecret) {
                val remainingRefs = remainingAll.flatMap { e ->
                    val m = if (e.isSecretLocked && e.encryptionVersion >= 1 && secretKeyManager.isUnlocked()) {
                        getUnlockedNoteById(e.id).getOrNull() ?: e.toModel()
                    } else {
                        e.toModel()
                    }
                    m.attachments.map { it.uri } + listOfNotNull(m.treeNodeImageUri)
                }.toSet()
                purgeOrphanedLocalFiles(candidateFiles, remainingRefs)
            }
        }
        checkpointWalTruncate()
        pruneDeletedNoteIdsFromDiagrams(setOf(id))
        pruneDeletedNoteIdsFromAuthorStudio(setOf(id))
    }

    suspend fun emptyTrash(): List<String> {
        var deletedIds: List<String> = emptyList()
        val candidateFiles = mutableSetOf<String>()
        val preTrashed = db.noteDao().getTrashedNoteIds()
        preTrashed.forEach { id ->
            val entity = db.noteDao().getById(id) ?: return@forEach
            val m = if (entity.isSecretLocked && entity.encryptionVersion >= 1 && secretKeyManager.isUnlocked()) {
                getUnlockedNoteById(id).getOrNull() ?: entity.toModel()
            } else {
                entity.toModel()
            }
            m.attachments.forEach { candidateFiles += it.uri }
            m.treeNodeImageUri?.let { candidateFiles += it }
        }
        db.withTransaction {
            deletedIds = db.noteDao().getTrashedNoteIds()
            db.noteSnapshotDao().deleteForTrashedNotes()
            db.flashcardDao().deleteForTrashedNotes()
            db.noteDao().detachChildrenOfTrashedNotes()
            db.inkNotebookDao().clearLinkedNotesForTrashedNotes()
            db.noteDao().emptyTrash()
        }
        if (candidateFiles.isNotEmpty()) {
            val remainingAll = db.noteDao().getAllNotesOnce()
            val hasUninspectableLockedSecret = remainingAll.any {
                it.isSecretLocked && it.encryptionVersion >= 1 && !secretKeyManager.isUnlocked()
            }
            if (!hasUninspectableLockedSecret) {
                val remainingRefs = remainingAll.flatMap { e ->
                    val m = if (e.isSecretLocked && e.encryptionVersion >= 1 && secretKeyManager.isUnlocked()) {
                        getUnlockedNoteById(e.id).getOrNull() ?: e.toModel()
                    } else {
                        e.toModel()
                    }
                    m.attachments.map { it.uri } + listOfNotNull(m.treeNodeImageUri)
                }.toSet()
                purgeOrphanedLocalFiles(candidateFiles, remainingRefs)
            }
        }
        if (deletedIds.isNotEmpty()) {
            checkpointWalTruncate()
            pruneDeletedNoteIdsFromDiagrams(deletedIds.toSet())
            pruneDeletedNoteIdsFromAuthorStudio(deletedIds.toSet())
        }
        return deletedIds
    }

    private suspend fun pruneDeletedNoteIdsFromDiagrams(deletedIds: Set<String>) {
        if (deletedIds.isEmpty()) return
        val all = db.diagramDao().getAllOnce().map { it.toModel() }
        all.forEach { doc ->
            if (doc.nodes.any { it.linkedNoteId in deletedIds }) {
                val cleaned = doc.copy(
                    nodes = doc.nodes.map { n ->
                        if (n.linkedNoteId in deletedIds) n.copy(linkedNoteId = null) else n
                    },
                )
                db.diagramDao().upsert(cleaned.toEntity())
            }
        }
    }

    private suspend fun pruneDeletedNoteIdsFromAuthorStudio(deletedIds: Set<String>) {
        if (deletedIds.isEmpty()) return
        updateAuthorStudio { ws ->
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
            ws.copy(books = nextBooks, entities = nextEntities, timelineEvents = nextEvents, mapPins = nextPins)
        }
    }

    /** Scrubs plaintext chapter titles/synopses & linked references when a note is secret-locked without destroying unrelated book review comments. */
    suspend fun scrubHiddenNoteFromAuthorStudio(noteId: String) {
        updateAuthorStudio { ws ->
            val nextBooks = ws.books.map { bk ->
                val filtered = bk.chapters.filterNot { it.noteId == noteId }
                if (filtered.size == bk.chapters.size) bk
                else bk.copy(chapters = filtered.mapIndexed { i, ch -> ch.copy(orderIndex = i) })
            }
            val nextEntities = ws.entities.map { ent ->
                if (ent.linkedNoteId == noteId) ent.copy(linkedNoteId = null) else ent
            }
            val nextEvents = ws.timelineEvents.map { ev ->
                if (ev.linkedChapterNoteId == noteId) ev.copy(linkedChapterNoteId = null) else ev
            }
            val nextPins = ws.mapPins.map { pin ->
                if (pin.linkedNoteId == noteId) pin.copy(linkedNoteId = null) else pin
            }
            val nextComments = ws.reviewCommentsByBookId.mapValues { (_, list) ->
                list.filterNot { it.chapterNoteId == noteId }
            }
            ws.copy(
                books = nextBooks,
                entities = nextEntities,
                timelineEvents = nextEvents,
                mapPins = nextPins,
                reviewCommentsByBookId = nextComments,
            )
        }
    }

    /** Atomically saves a batch of non-secret imported notes inside a single SQLite transaction. */
    suspend fun saveNotesBatch(notes: List<NoteItem>) {
        if (notes.isEmpty()) return
        db.withTransaction {
            notes.forEach { saveNote(it) }
        }
    }

    suspend fun saveFolder(folder: FolderItem) = db.folderDao().upsert(FolderEntity(folder.id, folder.name, folder.colorHex, folder.createdAtMs))
    suspend fun deleteFolder(id: String) {
        db.withTransaction {
            db.noteDao().clearFolderFromNotes(id)
            db.folderDao().deleteById(id)
        }
    }

    suspend fun saveTag(tag: TagItem) = db.tagDao().upsert(TagEntity(tag.id, tag.name, tag.colorHex))
    suspend fun deleteTag(id: String) {
        db.withTransaction {
            val allNotes = db.noteDao().getAllNotesOnce()
            val updated = allNotes.mapNotNull { row ->
                val tags = runCatching { json.decodeFromString<List<String>>(row.tagIdsJson) }.getOrDefault(emptyList())
                if (id in tags) {
                    row.copy(tagIdsJson = json.encodeToString(tags.filterNot { it == id }))
                } else {
                    null
                }
            }
            if (updated.isNotEmpty()) db.noteDao().upsertAll(updated)
            db.tagDao().deleteById(id)
        }
    }

    suspend fun getNotesWithActiveReminders(): List<NoteItem> =
        db.noteDao().getNotesWithActiveReminders().map { it.toModel() }

    suspend fun updateNoteReminderAt(noteId: String, reminderAtMs: Long?) =
        db.noteDao().updateReminderAt(noteId, reminderAtMs)

    suspend fun clearNoteStatusBarPin(noteId: String) =
        db.noteDao().clearStatusBarPin(noteId)

    suspend fun getAllSnapshotsOnce(): List<NoteSnapshot> =
        db.noteSnapshotDao().getAllOnce().map { NoteSnapshot(it.id, it.noteId, it.title, it.content, it.savedAtMs) }

    suspend fun saveDiagram(diagram: DiagramDocument) = db.diagramDao().upsert(diagram.toEntity())
    suspend fun getDiagramById(id: String): DiagramDocument? = db.diagramDao().getById(id)?.toModel()
    suspend fun deleteDiagram(id: String) = db.diagramDao().deleteById(id)
    suspend fun getAllDiagramsOnce(): List<DiagramDocument> = db.diagramDao().getAllOnce().map { it.toModel() }

    suspend fun saveInkNotebook(notebook: InkNotebook) = db.inkNotebookDao().upsert(notebook.toEntity())
    suspend fun getInkNotebookById(id: String): InkNotebook? = db.inkNotebookDao().getById(id)?.toModel()
    suspend fun getInkNotebookByPdfUri(uri: String): InkNotebook? = db.inkNotebookDao().getBySourcePdfUri(uri)?.toModel()
    suspend fun deleteInkNotebook(id: String) = db.inkNotebookDao().deleteById(id)
    suspend fun getAllInkNotebooksOnce(): List<InkNotebook> = db.inkNotebookDao().getAllOnce().map { it.toModel() }

    suspend fun saveFlashcard(card: FlashcardItem) = db.flashcardDao().upsert(card.toEntity())
    suspend fun saveFlashcards(cards: List<FlashcardItem>) = db.flashcardDao().upsertAll(cards.map { it.toEntity() })
    suspend fun getFlashcardsForNoteOnce(noteId: String): List<FlashcardItem> = db.flashcardDao().getForNoteOnce(noteId).map { it.toModel() }
    suspend fun deleteFlashcard(id: String) = db.flashcardDao().deleteById(id)
    suspend fun deleteFlashcardsForNote(noteId: String) = db.flashcardDao().deleteForNote(noteId)
    suspend fun deleteSnapshotsForNote(noteId: String) = db.noteSnapshotDao().deleteForNote(noteId)
    suspend fun replaceFlashcardsForNote(noteId: String, cards: List<FlashcardItem>) = withNoteLock(noteId) {
        db.withTransaction {
            db.flashcardDao().deleteForNote(noteId)
            val noteRow = db.noteDao().getById(noteId)
            if (noteRow?.isSecretLocked == true) {
                return@withTransaction
            }
            if (cards.isNotEmpty()) {
                db.flashcardDao().upsertAll(cards.map { it.toEntity() })
            }
        }
    }
    suspend fun getAllFlashcardsOnce(): List<FlashcardItem> = db.flashcardDao().getAllOnce().map { it.toModel() }

    suspend fun saveCustomPlanet(planet: CustomPlanetRecord) = db.customPlanetDao().upsert(planet.toEntity())
    suspend fun deleteCustomPlanet(id: String) {
        db.withTransaction {
            db.noteDao().resetPlanetForDeletedCustomPlanet(id)
            db.customPlanetDao().deleteById(id)
        }
    }
    suspend fun getAllCustomPlanetsOnce(): List<CustomPlanetRecord> = db.customPlanetDao().getAllOnce().map { it.toModel() }

    suspend fun snapshotAllForBackup(
        includeDecryptedSecrets: Boolean = false,
    ): Triple<List<NoteItem>, List<FolderItem>, List<TagItem>> {
        val allNotes = db.noteDao().getAllNotesOnce().map { entity ->
            if (includeDecryptedSecrets && entity.isSecretLocked && entity.encryptionVersion >= 1) {
                getUnlockedNoteById(entity.id).getOrNull() ?: entity.toModel()
            } else {
                entity.toModel()
            }
        }
        val allFolders = db.folderDao().getAllOnce().map { FolderItem(it.id, it.name, it.colorHex, it.createdAtMs) }
        val allTags = db.tagDao().getAllOnce().map { TagItem(it.id, it.name, it.colorHex) }
        return Triple(allNotes, allFolders, allTags)
    }

    suspend fun currentGamificationOnce(): GamificationState = gamification.first()

    suspend fun restoreFromBackup(
        notes: List<NoteItem>,
        folders: List<FolderItem>,
        tags: List<TagItem>,
        gam: GamificationState,
        diagrams: List<DiagramDocument> = emptyList(),
        inkNotebooks: List<InkNotebook> = emptyList(),
        flashcards: List<FlashcardItem> = emptyList(),
        customPlanets: List<CustomPlanetRecord> = emptyList(),
        authorStudio: AuthorStudioWorkspace? = null,
        snapshots: List<NoteSnapshot> = emptyList(),
    ): BackupRestoreResult {
        val restoredSecretIds = mutableListOf<String>()
        val appliedNoteIds = LinkedHashSet<String>()
        val skippedNoteIds = LinkedHashSet<String>()
        db.withTransaction {
            db.folderDao().upsertAll(folders.map { FolderEntity(it.id, it.name, it.colorHex, it.createdAtMs) })
            db.tagDao().upsertAll(tags.map { TagEntity(it.id, it.name, it.colorHex) })
            val existingById = db.noteDao().getAllNotesOnce().associateBy { it.id }.toMutableMap()
            val preOverwriteSnapshots = mutableListOf<NoteSnapshotEntity>()
            val entitiesById = LinkedHashMap<String, NoteEntity>()
            notes.forEach { note ->
                val existing = existingById[note.id]
                val existingMeta = existing?.let {
                    ExistingNoteRestoreMeta(
                        id = it.id,
                        isSecretLocked = it.isSecretLocked,
                        updatedAtMs = it.updatedAtMs,
                    )
                }
                when (BackupRestoreMergePolicy.decideNoteMerge(existingMeta, note)) {
                    NoteRestoreDecision.SKIP_SECRET_UNAVAILABLE,
                    NoteRestoreDecision.SKIP_SECRET_OLDER,
                    NoteRestoreDecision.SKIP_SECRET_DOWNGRADE,
                    -> {
                        if (note.id !in appliedNoteIds) skippedNoteIds += note.id
                    }
                    NoteRestoreDecision.APPLY_SECRET -> {
                        val encrypted = encryptNoteToEntity(note)
                        restoredSecretIds += note.id
                        appliedNoteIds += note.id
                        skippedNoteIds.remove(note.id)
                        existingById[note.id] = encrypted
                        entitiesById[note.id] = encrypted
                    }
                    NoteRestoreDecision.SKIP_PLAIN_OLDER -> {
                        // Keep newer local edits intact; preserve incoming older backup as a restorable NoteSnapshot if content differs
                        if (existing != null && !existing.isSecretLocked && (note.content != existing.content || note.title != existing.title)) {
                            preOverwriteSnapshots += NoteSnapshotEntity(
                                id = UUID.randomUUID().toString(),
                                noteId = existing.id,
                                title = note.title,
                                content = note.content.take(250_000),
                                savedAtMs = note.updatedAtMs.coerceAtLeast(1L),
                            )
                        }
                        if (note.id !in appliedNoteIds) skippedNoteIds += note.id
                    }
                    NoteRestoreDecision.APPLY_PLAIN -> {
                        if (existing != null && (existing.content != note.content || existing.title != note.title) && !existing.isSecretLocked) {
                            preOverwriteSnapshots += NoteSnapshotEntity(
                                id = UUID.randomUUID().toString(),
                                noteId = existing.id,
                                title = existing.title,
                                content = existing.content.take(250_000),
                                savedAtMs = System.currentTimeMillis(),
                            )
                        }
                        val entity = note.toEntity()
                        appliedNoteIds += note.id
                        skippedNoteIds.remove(note.id)
                        existingById[note.id] = entity
                        entitiesById[note.id] = entity
                    }
                }
            }
            val entities = entitiesById.values.toList()
            if (entities.isNotEmpty()) {
                db.noteDao().upsertAll(entities)
                // SEC-03: Purge any pre-existing plaintext snapshots/flashcards for restored secret-locked notes
                entities.filter { it.isSecretLocked }.forEach { sec ->
                    db.noteSnapshotDao().deleteForNote(sec.id)
                    db.flashcardDao().deleteForNote(sec.id)
                }
            }
            if (preOverwriteSnapshots.isNotEmpty()) {
                val allSecretIds = db.noteDao().getAllNotesOnce().filter { it.isSecretLocked }.map { it.id }.toSet()
                val safeBackupSnaps = preOverwriteSnapshots.filterNot { it.noteId in allSecretIds }
                if (safeBackupSnaps.isNotEmpty()) {
                    db.noteSnapshotDao().upsertAll(safeBackupSnaps)
                }
            }
            if (diagrams.isNotEmpty()) {
                val existingDiagrams = db.diagramDao().getAllOnce().associateBy { it.id }
                val newerDiagrams = diagrams.filter { inc ->
                    val ex = existingDiagrams[inc.id]
                    ex == null || inc.updatedAtMs >= ex.updatedAtMs
                }
                if (newerDiagrams.isNotEmpty()) {
                    db.diagramDao().upsertAll(newerDiagrams.map { it.toEntity() })
                }
            }
            if (inkNotebooks.isNotEmpty()) {
                val existingNotebooks = db.inkNotebookDao().getAllOnce().associateBy { it.id }
                val newerNotebooks = inkNotebooks.filter { inc ->
                    val ex = existingNotebooks[inc.id]
                    ex == null || inc.updatedAtMs >= ex.updatedAtMs
                }
                if (newerNotebooks.isNotEmpty()) {
                    db.inkNotebookDao().upsertAll(newerNotebooks.map { it.toEntity() })
                }
            }
            if (flashcards.isNotEmpty()) {
                val allSecretNoteIds = (
                    entities.filter { it.isSecretLocked }.map { it.id } +
                        db.noteDao().getAllNotesOnce().filter { it.isSecretLocked }.map { it.id }
                    ).toSet()
                val safeCards = flashcards.filterNot { it.noteId in allSecretNoteIds }
                if (safeCards.isNotEmpty()) {
                    db.flashcardDao().upsertAll(safeCards.map { it.toEntity() })
                }
            }
            if (customPlanets.isNotEmpty()) {
                db.customPlanetDao().upsertAll(customPlanets.map { it.toEntity() })
            }
            if (snapshots.isNotEmpty()) {
                val allSecretNoteIds = db.noteDao().getAllNotesOnce().filter { it.isSecretLocked }.map { it.id }.toSet()
                val safeSnaps = snapshots.filterNot { it.noteId in allSecretNoteIds }
                if (safeSnaps.isNotEmpty()) {
                    db.noteSnapshotDao().upsertAll(
                        safeSnaps.map { NoteSnapshotEntity(it.id, it.noteId, it.title, it.content, it.savedAtMs) },
                    )
                }
            }
        }
        if (restoredSecretIds.isNotEmpty()) {
            checkpointWalTruncate()
            restoredSecretIds.forEach { secId -> scrubHiddenNoteFromAuthorStudio(secId) }
        }
        // Merge gamification non-destructively so legacy/partial backups never wipe local XP, streaks, stickers, or history
        updateGamification { cur ->
            val mergedHistory = LinkedHashMap<String, Int>(cur.dailyWordsHistory)
            gam.dailyWordsHistory.forEach { (k, v) ->
                mergedHistory[k] = maxOf(mergedHistory[k] ?: 0, v)
            }
            val prunedHistory = if (mergedHistory.size > 120) {
                mergedHistory.entries.sortedBy { it.key }.takeLast(120).associate { it.key to it.value }
            } else {
                mergedHistory
            }
            val incomingHasActivity = gam.totalXp > 0 || gam.totalWords > 0 || gam.unlockedStickerIds.isNotEmpty() || gam.dailyWordsHistory.isNotEmpty()
            val mergedDailyDate = maxOf(cur.dailyWordsDate, gam.dailyWordsDate)
            val mergedDailyWordsToday = when {
                mergedDailyDate.isEmpty() -> maxOf(cur.dailyWordsToday, gam.dailyWordsToday)
                cur.dailyWordsDate == mergedDailyDate && gam.dailyWordsDate == mergedDailyDate ->
                    maxOf(cur.dailyWordsToday, gam.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
                gam.dailyWordsDate == mergedDailyDate ->
                    maxOf(gam.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
                else ->
                    maxOf(cur.dailyWordsToday, prunedHistory[mergedDailyDate] ?: 0)
            }
            cur.copy(
                totalXp = maxOf(cur.totalXp, gam.totalXp),
                totalWords = maxOf(cur.totalWords, gam.totalWords),
                currentStreak = maxOf(cur.currentStreak, gam.currentStreak),
                longestStreak = maxOf(cur.longestStreak, gam.longestStreak),
                lastActiveDate = maxOf(cur.lastActiveDate, gam.lastActiveDate),
                unlockedStickerIds = (cur.unlockedStickerIds + gam.unlockedStickerIds).distinct(),
                completedTreeIds = (cur.completedTreeIds + gam.completedTreeIds).distinct(),
                unlockedMilestones = (cur.unlockedMilestones + gam.unlockedMilestones).distinct(),
                dailyWordsHistory = prunedHistory,
                dailyWordsDate = mergedDailyDate,
                dailyWordsToday = mergedDailyWordsToday,
                dailyWordGoal = if (incomingHasActivity && gam.dailyWordGoal > 0) gam.dailyWordGoal else cur.dailyWordGoal,
                autoIncreaseGoalEnabled = if (incomingHasActivity) gam.autoIncreaseGoalEnabled else cur.autoIncreaseGoalEnabled,
                goalIncreaseStep = if (incomingHasActivity && gam.goalIncreaseStep > 0) gam.goalIncreaseStep else cur.goalIncreaseStep,
                goalIncreaseEveryDays = if (incomingHasActivity && gam.goalIncreaseEveryDays > 0) gam.goalIncreaseEveryDays else cur.goalIncreaseEveryDays,
                dailyGoalStreak = maxOf(cur.dailyGoalStreak, gam.dailyGoalStreak),
                longestDailyGoalStreak = maxOf(cur.longestDailyGoalStreak, gam.longestDailyGoalStreak),
                dailyGoalLastMetDate = maxOf(cur.dailyGoalLastMetDate, gam.dailyGoalLastMetDate),
                totalGoalDaysCompleted = maxOf(cur.totalGoalDaysCompleted, gam.totalGoalDaysCompleted),
            )
        }
        if (authorStudio != null && authorStudio != AuthorStudioWorkspace()) {
            updateAuthorStudio { current ->
                val booksById = LinkedHashMap<String, com.moryjin.moriyumi.core.model.BookProjectRecord>()
                current.books.forEach { booksById[it.id] = it }
                authorStudio.books.forEach { booksById[it.id] = it }

                val entitiesById = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryBibleEntity>()
                current.entities.forEach { entitiesById[it.id] = it }
                authorStudio.entities.forEach { entitiesById[it.id] = it }

                val relationsById = LinkedHashMap<String, com.moryjin.moriyumi.core.model.CharacterRelationEdge>()
                current.relations.forEach { relationsById[it.id] = it }
                authorStudio.relations.forEach { relationsById[it.id] = it }

                val eventsById = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryTimelineEvent>()
                current.timelineEvents.forEach { eventsById[it.id] = it }
                authorStudio.timelineEvents.forEach { eventsById[it.id] = it }

                val pinsById = LinkedHashMap<String, com.moryjin.moriyumi.core.model.StoryMapPin>()
                current.mapPins.forEach { pinsById[it.id] = it }
                authorStudio.mapPins.forEach { pinsById[it.id] = it }

                val mergedComments = LinkedHashMap(current.reviewCommentsByBookId)
                authorStudio.reviewCommentsByBookId.forEach { (bookId, incoming) ->
                    val existing = mergedComments[bookId].orEmpty().toMutableList()
                    incoming.forEach { nc ->
                        val matchIdx = existing.indexOfFirst {
                            it.author == nc.author && it.quotedSnippet == nc.quotedSnippet && it.commentText == nc.commentText
                        }
                        if (matchIdx >= 0) {
                            if (nc.resolved && !existing[matchIdx].resolved) {
                                existing[matchIdx] = existing[matchIdx].copy(resolved = true)
                            }
                        } else {
                            existing += nc
                        }
                    }
                    mergedComments[bookId] = existing
                }

                AuthorStudioWorkspace(
                    books = booksById.values.toList(),
                    entities = entitiesById.values.toList(),
                    relations = relationsById.values.toList(),
                    timelineEvents = eventsById.values.toList(),
                    mapPins = pinsById.values.toList(),
                    reviewCommentsByBookId = mergedComments,
                )
            }
        }
        return BackupRestoreResult(
            appliedNoteIds = appliedNoteIds,
            skippedNoteIds = skippedNoteIds,
        )
    }

    private fun InkNotebookEntity.toModel(): InkNotebook = InkNotebook(
        id = id,
        title = title,
        linkedNoteId = linkedNoteId,
        sourcePdfUri = sourcePdfUri,
        paperTemplate = runCatching { PaperTemplate.valueOf(paperTemplate) }.getOrDefault(PaperTemplate.RULED),
        coverColorHex = coverColorHex,
        pages = runCatching { json.decodeFromString<List<InkPage>>(pagesJson) }.getOrDefault(listOf(InkPage(0))).ifEmpty { listOf(InkPage(0)) },
        penPresets = runCatching { json.decodeFromString<List<PenPreset>>(penPresetsJson) }.getOrDefault(DefaultPenCase.PRESETS).ifEmpty { DefaultPenCase.PRESETS },
        lastPageIndex = lastPageIndex.coerceAtLeast(0),
        bookmarkedPages = runCatching { json.decodeFromString<List<Int>>(bookmarkedPagesJson) }.getOrDefault(emptyList()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun InkNotebook.toEntity(): InkNotebookEntity = InkNotebookEntity(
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

    private fun FlashcardEntity.toModel(): FlashcardItem = FlashcardItem(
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

    private fun FlashcardItem.toEntity(): FlashcardEntity = FlashcardEntity(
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

    private fun CustomPlanetEntity.toModel(): CustomPlanetRecord = CustomPlanetRecord(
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

    private fun CustomPlanetRecord.toEntity(): CustomPlanetEntity = CustomPlanetEntity(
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

    private fun DiagramEntity.toModel(): DiagramDocument = DiagramDocument(
        id = id,
        title = title,
        nodes = runCatching { json.decodeFromString<List<DiagramNode>>(nodesJson) }.getOrDefault(emptyList()),
        edges = runCatching { json.decodeFromString<List<DiagramEdge>>(edgesJson) }.getOrDefault(emptyList()),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun DiagramDocument.toEntity(): DiagramEntity = DiagramEntity(
        id = id,
        title = title,
        nodesJson = json.encodeToString(nodes),
        edgesJson = json.encodeToString(edges),
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs,
    )

    private fun NoteEntity.toModel(): NoteItem = NoteItem(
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
        attachments = runCatching { json.decodeFromString<List<NoteAttachment>>(attachmentsJson) }.getOrDefault(emptyList()),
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
        checklistItems = runCatching { json.decodeFromString<List<ChecklistItem>>(checklistJson) }.getOrDefault(emptyList()),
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

    private fun NoteItem.toEntity(): NoteEntity {
        val isHidden = isSecretLocked || (timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()
        val sampleForMeta = if (content.length > 60_000) content.substring(0, 60_000) else content
        val linkCount = if (isHidden) 0 else WIKI_LINK_REGEX.findAll(sampleForMeta).count()
        val inlineTags = if (isHidden) emptyList() else INLINE_TAG_REGEX.findAll(sampleForMeta)
            .map { it.groupValues[1] }
            .distinct()
            .take(24)
            .toList()
        val excerptText = if (isHidden) "" else content.take(240).replace('\n', ' ').trim()
        val chkTotal = if (isHidden) 0 else checklistItems.size
        val chkDone = if (isHidden) 0 else checklistItems.count { it.isDone }
        return NoteEntity(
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
            cachedWordCount = wordCount,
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
            cachedExcerpt = excerptText,
            cachedWikiLinksCount = linkCount,
            cachedInlineTagsJson = json.encodeToString(inlineTags),
            cachedChecklistDone = chkDone,
            cachedChecklistTotal = chkTotal,
        )
    }

    companion object {
        private const val MAX_SNAPSHOTS_PER_NOTE = 10
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_FONT_SIZE = floatPreferencesKey("font_size_sp")
        private val KEY_VAULT_NAME = stringPreferencesKey("vault_name")
        private val KEY_PINNED_EMBLEM = stringPreferencesKey("pinned_emblem_id")
        private val KEY_REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        private val KEY_OPEN_TABS = stringPreferencesKey("open_tab_ids_json")
        private val KEY_LAST_DRIVE_BACKUP = longPreferencesKey("last_drive_backup_ms")
        private val KEY_FOCUS_GRACE_MIN = intPreferencesKey("focus_grace_min")
        private val KEY_FOCUS_REPEAT_MIN = intPreferencesKey("focus_repeat_min")
        private val KEY_FOCUS_CUSTOM_MSG = stringPreferencesKey("focus_custom_msg")
        private val KEY_TOUR_COMPLETED = booleanPreferencesKey("onboarding_tour_completed")
        private val KEY_COMPLETED_TREES_JSON = stringPreferencesKey("completed_tree_ids_json")
        private val KEY_SEC_ENABLED = booleanPreferencesKey("sec_enabled")
        private val KEY_BIO_ENABLED = booleanPreferencesKey("bio_enabled")
        private val KEY_AUTOLOCK_MIN = intPreferencesKey("autolock_min")
        private val KEY_PIN_SALT = stringPreferencesKey("pin_salt_hex")
        private val KEY_PIN_HASH = stringPreferencesKey("pin_hash_hex")
        private val KEY_XP = intPreferencesKey("gam_xp")
        private val KEY_TOTAL_WORDS = intPreferencesKey("gam_words")
        private val KEY_CUR_STREAK = intPreferencesKey("gam_streak")
        private val KEY_MAX_STREAK = intPreferencesKey("gam_max_streak")
        private val KEY_LAST_ACTIVE = stringPreferencesKey("gam_last_date")
        private val KEY_STICKERS_JSON = stringPreferencesKey("gam_stickers_json")
        private val KEY_DAILY_WORD_GOAL = intPreferencesKey("gam_daily_word_goal")
        private val KEY_AUTO_INC_GOAL = booleanPreferencesKey("gam_auto_inc_goal")
        private val KEY_GOAL_INC_STEP = intPreferencesKey("gam_goal_inc_step")
        private val KEY_GOAL_INC_DAYS = intPreferencesKey("gam_goal_inc_days")
        private val KEY_DAILY_WORDS_TODAY = intPreferencesKey("gam_daily_words_today")
        private val KEY_DAILY_WORDS_DATE = stringPreferencesKey("gam_daily_words_date")
        private val KEY_DAILY_GOAL_STREAK = intPreferencesKey("gam_daily_goal_streak")
        private val KEY_LONGEST_DAILY_GOAL_STREAK = intPreferencesKey("gam_longest_daily_goal_streak")
        private val KEY_DAILY_GOAL_LAST_MET = stringPreferencesKey("gam_daily_goal_last_met")
        private val KEY_TOTAL_GOAL_DAYS = intPreferencesKey("gam_total_goal_days")
        private val KEY_DAILY_WORDS_HISTORY_JSON = stringPreferencesKey("gam_daily_words_history_json")
        private val KEY_QUIET_ACHIEVEMENTS = booleanPreferencesKey("quiet_achievements")
        private val KEY_UNSEEN_ACHIEVEMENTS = intPreferencesKey("gam_unseen_achievements")
        private val KEY_UNLOCKED_MILESTONES_JSON = stringPreferencesKey("gam_unlocked_milestones_json")
        private val KEY_HOME_VIEW_MODE = stringPreferencesKey("home_view_mode")
        private val KEY_BIONIC_READING = booleanPreferencesKey("bionic_reading_enabled")
        private val KEY_SAF_MIRROR_URI = stringPreferencesKey("saf_mirror_tree_uri")
        private val KEY_FAILED_PIN_ATTEMPTS = intPreferencesKey("sec_failed_pin_attempts")
        private val KEY_PIN_LOCKOUT_UNTIL = longPreferencesKey("sec_pin_lockout_until_ms")
        private val KEY_PIN_LOCKOUT_UNTIL_ELAPSED = longPreferencesKey("sec_pin_lockout_until_elapsed_ms")
        private val KEY_PIN_LOCKOUT_BOOT_COUNT = intPreferencesKey("sec_pin_lockout_boot_count")
        private val KEY_V7_SUMMARY_BACKFILLED = booleanPreferencesKey("v7_summary_meta_backfilled_v1")
        private val KEY_PIN_UPGRADE_REC = booleanPreferencesKey("sec_pin_upgrade_recommended")
        private val KEY_RECOVERY_ENABLED = booleanPreferencesKey("sec_recovery_key_enabled")
        private val KEY_APP_LANGUAGE = stringPreferencesKey("app_language_tag")
        private val KEY_SIMPLE_MODE = booleanPreferencesKey("ui_simple_mode_enabled")
        private val KEY_ASK_TITLE_FIRST = booleanPreferencesKey("ui_ask_title_before_new_note")
        private val KEY_COUNTER_UNIT_MODE = stringPreferencesKey("ui_counter_unit_mode")
        private val KEY_WRITING_PAPER_TINT = stringPreferencesKey("ui_writing_paper_tint")
        private val KEY_WRITING_LINE_SPACING = stringPreferencesKey("ui_writing_line_spacing")
        private val KEY_WRITING_TEXT_ALIGN = stringPreferencesKey("ui_writing_text_align")
        private val KEY_PDF_FLIP_HORIZONTAL = booleanPreferencesKey("pdf_flip_horizontal")
        private val KEY_WRITING_FONT_FAMILY = stringPreferencesKey("ui_writing_font_family")
        private val KEY_FOCUS_PARAGRAPH_MODE = booleanPreferencesKey("ui_focus_paragraph_mode")
        private val KEY_WORKSPACE_PROFILE = stringPreferencesKey("neon_workspace_profile")
        private val KEY_MOTION_PRESET = stringPreferencesKey("neon_motion_preset")
        private val KEY_HAPTICS_PRESET = stringPreferencesKey("neon_haptics_preset")
        private val KEY_INTERACTIVE_NOTCH = booleanPreferencesKey("neon_interactive_notch")
        private val KEY_SOLAR_SPEED = floatPreferencesKey("neon_solar_speed_multiplier")
        private val KEY_ACTIVE_CUSTOM_FONT = stringPreferencesKey("neon_active_custom_font_id")
        private val KEY_DECOY_PIN_SALT = stringPreferencesKey("neon_decoy_pin_salt")
        private val KEY_DECOY_PIN_HASH = stringPreferencesKey("neon_decoy_pin_hash")
        private val KEY_AUTHOR_STUDIO_JSON = stringPreferencesKey("neon_author_studio_json")

        private val WIKI_LINK_REGEX = Regex("\\[\\[([^\\[\\]]+)\\]\\]")
        private val INLINE_TAG_REGEX = Regex("(?:^|\\s)#([\\p{L}\\p{N}_\\-]{1,40})")
    }
}
