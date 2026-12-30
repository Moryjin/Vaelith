package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.moryjin.moriyumi.core.data.BacklinkMatch
import com.moryjin.moriyumi.core.data.BookCompilerEngine
import com.moryjin.moriyumi.core.data.FlashcardSm2Engine
import com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine
import com.moryjin.moriyumi.core.data.KnowledgeGraphData
import com.moryjin.moriyumi.core.data.MoriyumiDiagramEngine
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.NoteTemplate
import com.moryjin.moriyumi.core.data.UnlinkedMentionMatch
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.CustomPlanetRecord
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.FlashcardGrade
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.StickerDef
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.media.AchievementSoundPlayer
import com.moryjin.moriyumi.media.AmbientFocusSoundEngine
import com.moryjin.moriyumi.media.AmbientSoundPreset
import com.moryjin.moriyumi.media.MoriyumiTtsEngine
import com.moryjin.moriyumi.media.VoiceNoteRecorderPlayer
import com.moryjin.moriyumi.viewmodel.BackupAndImportCoordinator
import com.moryjin.moriyumi.viewmodel.FocusAndTourCoordinator
import com.moryjin.moriyumi.viewmodel.ForestAndCosmosCoordinator
import com.moryjin.moriyumi.viewmodel.SecurityLockCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher

/**
 * Slim ViewModel facade exposing isolated per-domain StateFlows and delegating
 * specialized workflows to focused coordinators under `com.moryjin.moriyumi.viewmodel`.
 */
class MoriyumiViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    val storage = MoriyumiStorage(appContext)
    val voiceRecorder = VoiceNoteRecorderPlayer(appContext)
    @Volatile
    private var ttsEngineCreated = false
    val ttsEngine: MoriyumiTtsEngine by lazy {
        ttsEngineCreated = true
        MoriyumiTtsEngine(appContext)
    }
    val ambientSounds = AmbientFocusSoundEngine(appContext)
    val achievementSounds = AchievementSoundPlayer(appContext)
    private var pendingWidgetRefreshJob: kotlinx.coroutines.Job? = null
    private val inkNotebookSaveJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()

    private val _decoySessionActive = MutableStateFlow(false)

    private val rawSettings: StateFlow<MoriyumiSettings> = storage.settings.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), MoriyumiSettings(),
    )

    val settings: StateFlow<MoriyumiSettings> = kotlinx.coroutines.flow.combine(
        rawSettings,
        _decoySessionActive,
    ) { s, decoy ->
        if (!decoy) {
            s
        } else {
            s.copy(
                vaultName = "VÆLITH",
                openTabIds = emptyList(),
                safMirrorTreeUri = "",
                lastDriveBackupAtMs = 0L,
                securityEnabled = false,
                biometricEnabled = false,
                recoveryKeyEnabled = false,
                pinSaltHex = "",
                pinHashHex = "",
                decoyPinSaltHex = "",
                decoyPinHashHex = "",
                pinUpgradeRecommended = false,
                failedPinAttempts = 0,
                pinLockoutUntilMs = 0L,
                pinLockoutUntilElapsedMs = 0L,
                focusCustomReturnMessage = "",
                pinnedEmblemId = "",
                activeCustomFontId = "",
            )
        }
    }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), MoriyumiSettings(),
    )

    val gamification: StateFlow<GamificationState> = kotlinx.coroutines.flow.combine(
        storage.gamification,
        _decoySessionActive,
    ) { g, decoy -> if (decoy) GamificationState() else g }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), GamificationState(),
    )

    val authorStudio: StateFlow<com.moryjin.moriyumi.core.model.AuthorStudioWorkspace> = kotlinx.coroutines.flow.combine(
        storage.authorStudio,
        _decoySessionActive,
    ) { ws, decoy -> if (decoy) com.moryjin.moriyumi.core.model.AuthorStudioWorkspace() else ws }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), com.moryjin.moriyumi.core.model.AuthorStudioWorkspace(),
    )

    fun updateAuthorStudio(
        transform: (com.moryjin.moriyumi.core.model.AuthorStudioWorkspace) -> com.moryjin.moriyumi.core.model.AuthorStudioWorkspace,
    ) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateAuthorStudio(transform) }
    }

    val activeNotes: StateFlow<List<NoteItem>> = kotlinx.coroutines.flow.combine(
        storage.activeNotes,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val activeSummaries: StateFlow<List<NoteSummary>> = kotlinx.coroutines.flow.combine(
        storage.activeSummaries,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val trashedNotes: StateFlow<List<NoteItem>> = kotlinx.coroutines.flow.combine(
        storage.trashedNotes,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val folders: StateFlow<List<FolderItem>> = kotlinx.coroutines.flow.combine(
        storage.folders,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val tags: StateFlow<List<TagItem>> = kotlinx.coroutines.flow.combine(
        storage.tags,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val diagrams: StateFlow<List<DiagramDocument>> = kotlinx.coroutines.flow.combine(
        storage.diagrams,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val inkNotebooks: StateFlow<List<InkNotebook>> = kotlinx.coroutines.flow.combine(
        storage.inkNotebooks,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val flashcards: StateFlow<List<FlashcardItem>> = kotlinx.coroutines.flow.combine(
        storage.flashcards,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )
    val customPlanets: StateFlow<List<CustomPlanetRecord>> = kotlinx.coroutines.flow.combine(
        storage.customPlanets,
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList(),
    )

    private val _selectedColorFilter = MutableStateFlow<String?>(null)
    val selectedColorFilter: StateFlow<String?> = _selectedColorFilter.asStateFlow()

    private val _isSettingsLoaded = MutableStateFlow(false)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    private val _recentUnlockedSticker = MutableStateFlow<StickerDef?>(null)
    val recentUnlockedSticker: StateFlow<StickerDef?> = _recentUnlockedSticker.asStateFlow()

    private val _selectedFolderFilter = MutableStateFlow<String?>(null)
    val selectedFolderFilter: StateFlow<String?> = _selectedFolderFilter.asStateFlow()

    private val _selectedInlineTagFilter = MutableStateFlow<String?>(null)
    val selectedInlineTagFilter: StateFlow<String?> = _selectedInlineTagFilter.asStateFlow()

    private val _externallyMutatedNoteIds = MutableStateFlow<Pair<Long, Set<String>>>(0L to emptySet())
    val externallyMutatedNoteIds: StateFlow<Pair<Long, Set<String>>> = _externallyMutatedNoteIds.asStateFlow()

    sealed interface ExternalDocumentImportEvent {
        data object Started : ExternalDocumentImportEvent
        data class Succeeded(val noteId: String, val title: String) : ExternalDocumentImportEvent
        data class Failed(val message: String) : ExternalDocumentImportEvent
    }

    private lateinit var externalImportCoordinator: ExternalImportSessionCoordinator<Uri>
    val externalDocImportEvents: Flow<ExternalDocumentImportEvent>
        get() = externalImportCoordinator.events

    fun enqueueExternalDocumentImport(uri: Uri) {
        externalImportCoordinator.enqueue(uri)
    }

    fun cancelPendingExternalDocumentImports() {
        if (::externalImportCoordinator.isInitialized) {
            externalImportCoordinator.invalidateSession()
        }
    }

    data class FocusSessionUiState(
        val isActive: Boolean = false,
        val startedAtMs: Long = 0L,
        val elapsedSeconds: Long = 0L,
        val sessionWordsWritten: Int = 0,
        val lastReturnWarningsCount: Int = 0,
    )

    data class PinVerifyResult(
        val success: Boolean,
        val errorMessage: String? = null,
        val lockoutRemainingSec: Long = 0L,
    )

    private val securityCoordinator = SecurityLockCoordinator(
        appContext = appContext,
        storage = storage,
        scope = viewModelScope,
        settingsFlow = rawSettings,
        onRefreshStickyWidget = ::refreshStickyWidgetAsync,
        onDecoySessionChanged = { decoyActive ->
            _decoySessionActive.value = decoyActive
            if (decoyActive) {
                _selectedFolderFilter.value = null
                _selectedInlineTagFilter.value = null
                _selectedColorFilter.value = null
                _recentUnlockedSticker.value = null
                focusCoordinator.dismissDailyGoalBanner()
                ambientSounds.stop()
            }
        },
        onVaultSessionInvalidated = { cancelPendingExternalDocumentImports() },
    )

    private val focusCoordinator = FocusAndTourCoordinator(
        appContext = appContext,
        storage = storage,
        scope = viewModelScope,
        settingsFlow = settings,
        gamificationFlow = gamification,
        todayDateKeyProvider = ::todayDateKey,
    )

    private val forestCosmosCoordinator = ForestAndCosmosCoordinator(
        appContext = appContext,
        storage = storage,
        scope = viewModelScope,
        activeNotesFlow = activeNotes,
        settingsFlow = settings,
        gamificationFlow = gamification,
        selectedFolderFilterFlow = selectedFolderFilter,
        onOpenTab = ::openTab,
        onStickerUnlocked = { st ->
            if (!settings.value.quietAchievements) {
                _recentUnlockedSticker.value = st
                achievementSounds.playForRarity(st.rarity)
            }
        },
        onRefreshStickyWidget = ::refreshStickyWidgetAsync,
    )

    private val backupImportCoordinator = BackupAndImportCoordinator(
        appContext = appContext,
        storage = storage,
        todayDateKeyProvider = ::todayDateKey,
        onOpenTab = ::openTab,
        onStickerUnlocked = { st ->
            if (!settings.value.quietAchievements) {
                _recentUnlockedSticker.value = st
                achievementSounds.playForRarity(st.rarity)
            }
        },
        onRefreshStickyWidget = ::refreshStickyWidgetAsync,
    )

    val isLocked: StateFlow<Boolean> get() = securityCoordinator.isLocked
    val isDecoySessionActive: StateFlow<Boolean> get() = securityCoordinator.isDecoySessionActive
    val secretSessionEpoch: StateFlow<Long> get() = securityCoordinator.secretSessionEpoch
    val isSecurityEnabledRaw: StateFlow<Boolean> = rawSettings
        .map { it.securityEnabled }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _sensitiveScreenHoldCount = MutableStateFlow(0)
    val isSensitiveScreenActive: StateFlow<Boolean> = _sensitiveScreenHoldCount
        .map { it > 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun acquireSensitiveScreenFlag() {
        _sensitiveScreenHoldCount.value = (_sensitiveScreenHoldCount.value + 1).coerceAtLeast(1)
    }

    fun releaseSensitiveScreenFlag() {
        _sensitiveScreenHoldCount.value = (_sensitiveScreenHoldCount.value - 1).coerceAtLeast(0)
    }

    val focusSession: StateFlow<FocusSessionUiState> = kotlinx.coroutines.flow.combine(
        focusCoordinator.focusSession,
        _decoySessionActive,
    ) { sess, decoy -> if (decoy) FocusSessionUiState(isActive = false) else sess }.stateIn(
        viewModelScope, SharingStarted.Eagerly, FocusSessionUiState(),
    )
    val dailyGoalBannerMessage: StateFlow<String?> = kotlinx.coroutines.flow.combine(
        focusCoordinator.dailyGoalBannerMessage,
        _decoySessionActive,
    ) { msg, decoy -> if (decoy) null else msg }.stateIn(
        viewModelScope, SharingStarted.Eagerly, null,
    )

    init {
        externalImportCoordinator = ExternalImportSessionCoordinator(
            scope = viewModelScope,
            isSessionAllowed = { _isSettingsLoaded.value && !isLocked.value && !_decoySessionActive.value },
            performImport = { uri, canCommit ->
                importDocumentFromUri(uri, _selectedFolderFilter.value, canCommit = canCommit)
            },
            defaultErrorMessage = { tr("تعذر استيراد الملف") },
        )
        viewModelScope.launch {
            val initialSettings = storage.settings.first()
            // Fail-closed ordering: set lock state BEFORE marking settings loaded
            securityCoordinator.setInitialLocked(initialSettings.securityEnabled)
            _isSettingsLoaded.value = true
            // EXTRA-02: Never scan all notes on cold start; run one-shot indexed PK cleanup once.
            withContext(Dispatchers.IO) {
                val bootstrapPrefs = appContext.getSharedPreferences("vaelith_bootstrap", android.content.Context.MODE_PRIVATE)
                if (!bootstrapPrefs.getBoolean("legacy_demo_cleaned_v1", false)) {
                    val legacyDemoNoteIds = listOf("welcome-note-v4", "guide-wikilinks-v4", "starter-projects-v4")
                    val deletedDemoIds = mutableSetOf<String>()
                    legacyDemoNoteIds.forEach { demoId ->
                        if (storage.getNoteById(demoId) != null) {
                            storage.deleteNoteForever(demoId)
                            deletedDemoIds.add(demoId)
                        }
                    }
                    if (deletedDemoIds.isNotEmpty()) {
                        storage.updateSettings { s ->
                            s.copy(openTabIds = s.openTabIds.filterNot { it in deletedDemoIds })
                        }
                    }
                    bootstrapPrefs.edit().putBoolean("legacy_demo_cleaned_v1", true).apply()
                }
                // One-shot v6 -> v7 summary metadata backfill (restores #tags, [[links]], checklists for upgraded vaults)
                runCatching { storage.backfillV7CachedSummariesIfNeeded() }
            }
        }
    }

    // ==================== Workspace Filters & Preferences ====================

    fun selectFolderFilter(folderId: String?) {
        _selectedFolderFilter.value = folderId
        if (folderId != null) _selectedInlineTagFilter.value = null
    }

    fun selectInlineTagFilter(tag: String?) {
        _selectedInlineTagFilter.value = tag
        if (tag != null) _selectedFolderFilter.value = null
    }

    fun clearWorkspaceFilters() {
        _selectedFolderFilter.value = null
        _selectedInlineTagFilter.value = null
        _selectedColorFilter.value = null
    }

    // ==================== VÆLITH 1.2 «NEON» Wave W1 Preferences & .vaelith Import ====================

    fun setWorkspaceProfile(profile: com.moryjin.moriyumi.core.model.WorkspaceProfile) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s ->
                when (profile) {
                    com.moryjin.moriyumi.core.model.WorkspaceProfile.MINIMAL -> s.copy(
                        workspaceProfile = profile.name,
                        simpleModeEnabled = true,
                        homeViewMode = "LIST",
                    )
                    com.moryjin.moriyumi.core.model.WorkspaceProfile.NOVELIST -> s.copy(
                        workspaceProfile = profile.name,
                        simpleModeEnabled = false,
                        homeViewMode = "LIST",
                        writingLineSpacing = com.moryjin.moriyumi.core.model.WritingLineSpacing.NOVEL.name,
                        writingFontFamily = com.moryjin.moriyumi.core.model.WritingFontFamily.SERIF.name,
                    )
                    com.moryjin.moriyumi.core.model.WorkspaceProfile.STUDENT -> s.copy(
                        workspaceProfile = profile.name,
                        simpleModeEnabled = false,
                        homeViewMode = "GRID",
                    )
                    com.moryjin.moriyumi.core.model.WorkspaceProfile.FULL_STUDIO -> s.copy(
                        workspaceProfile = profile.name,
                        simpleModeEnabled = false,
                    )
                }
            }
        }
    }

    fun setActiveCustomFontId(fontId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s -> s.copy(activeCustomFontId = fontId.trim()) }
        }
    }

    suspend fun configureDecoyPin(decoyPin: String): Result<Unit> = withContext(Dispatchers.Default) {
        if (_decoySessionActive.value) {
            return@withContext Result.failure(IllegalStateException(tr("تعذر حفظ الرمز البديل")))
        }
        val clean = decoyPin.trim()
        if (clean.length < 4 || !clean.all { it.isDigit() }) {
            return@withContext Result.failure(IllegalArgumentException(tr("يجب أن يكون رمز المساحة البديلة 4 أرقام على الأقل.")))
        }
        val cur = settings.value
        if (cur.securityEnabled && cur.pinSaltHex.isNotBlank() && cur.pinHashHex.isNotBlank()) {
            val matchesPrimary = com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
                .verifyPin(clean, cur.pinSaltHex, cur.pinHashHex)
            if (matchesPrimary) {
                return@withContext Result.failure(IllegalArgumentException(tr("لا يمكن أن يطابق رمز المساحة البديلة رمز القفل الأساسي.")))
            }
        }
        val saltHex = com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.generateSaltHex(16)
        val hashHex = com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hashPin(clean, saltHex)
        storage.updateSettings { s -> s.copy(decoyPinSaltHex = saltHex, decoyPinHashHex = hashHex) }
        Result.success(Unit)
    }

    fun clearDecoyPin() {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s -> s.copy(decoyPinSaltHex = "", decoyPinHashHex = "") }
        }
    }

    fun setMotionPreset(preset: com.moryjin.moriyumi.core.model.VaelithMotionPreset) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s ->
                s.copy(
                    motionPreset = preset.name,
                    reduceMotion = preset == com.moryjin.moriyumi.core.model.VaelithMotionPreset.OFF,
                )
            }
        }
    }

    fun setSolarSpeedMultiplier(multiplier: Float) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s -> s.copy(solarSpeedMultiplier = multiplier.coerceIn(0.10f, 10f)) }
        }
    }

    fun setHapticsPreset(preset: com.moryjin.moriyumi.core.model.VaelithHapticsPreset) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s -> s.copy(hapticsPreset = preset.name) }
        }
    }

    fun setInteractiveNotchEnabled(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s -> s.copy(interactiveNotchEnabled = enabled) }
        }
    }

    /**
     * Launches the 3-track offline Soundscape Mixer on `viewModelScope` so audio survives
     * bottom-sheet dismissal and screen navigation until stopped or sleep timer finishes.
     */
    fun setAmbientMixLayers(
        layers: List<com.moryjin.moriyumi.core.data.SoundscapeLayer>,
        masterVolume: Float = 0.86f,
        sleepTimerMinutes: Int? = null,
        updateSleepTimer: Boolean = false,
    ) {
        ambientSounds.setMixLayers(
            scope = viewModelScope,
            layers = layers,
            masterVolume = masterVolume,
            sleepTimerMinutes = sleepTimerMinutes,
            updateSleepTimer = updateSleepTimer,
        )
    }

    fun setAmbientSleepTimer(sleepTimerMinutes: Int?) {
        ambientSounds.setSleepTimer(viewModelScope, sleepTimerMinutes)
    }

    suspend fun importVaelithPackageBytes(bytes: ByteArray, passphrase: String? = null): Result<String> = runCatching {
        require(!_decoySessionActive.value) { tr("تعذر فتح الملف — تأكد من كلمة المرور إن كان محمياً") }
        val decoded = withContext(Dispatchers.Default) {
            com.moryjin.moriyumi.core.data.VaelithNotePackageEngine
                .decodePackage(bytes, passphrase)
                .getOrThrow()
        }
        val now = System.currentTimeMillis()
        // Match or create portable folder by name instead of leaving dangling IDs
        val resolvedFolderId = decoded.payload.folderName?.trim()?.takeIf { it.isNotEmpty() }?.let { fname ->
            val existingFolder = folders.value.firstOrNull { it.name.equals(fname, ignoreCase = true) }
            if (existingFolder != null) {
                existingFolder.id
            } else {
                val newFid = UUID.randomUUID().toString()
                storage.saveFolder(FolderItem(id = newFid, name = fname, createdAtMs = now))
                newFid
            }
        }
        // Strictly sanitize untrusted external note fields (strip URIs, locks, reminders, foreign refs & orphan tagIds)
        val imported = decoded.payload.note.copy(
            id = UUID.randomUUID().toString(),
            folderId = resolvedFolderId,
            tagIds = emptyList(),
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
        storage.saveNote(imported)
        openTab(imported.id)
        refreshStickyWidgetAsync()
        imported.id
    }

    suspend fun importUniversalNotes(notes: List<NoteItem>): Int {
        if (_decoySessionActive.value || notes.isEmpty()) return 0
        val sanitizedList = notes.map { n ->
            n.copy(
                id = UUID.randomUUID().toString(),
                attachments = emptyList(),
                sourcePdfUri = null,
                isSecretLocked = false,
                isLockedContentUnavailable = false,
                isTrashed = false,
                trashedAtMs = null,
            )
        }
        storage.saveNotesBatch(sanitizedList)
        refreshStickyWidgetAsync()
        return sanitizedList.size
    }

    suspend fun loadNoteById(noteId: String): NoteItem? = withContext(Dispatchers.IO) {
        if (_decoySessionActive.value) null else storage.getNoteById(noteId)
    }

    suspend fun loadFirstActiveNotesForExport(limit: Int = 20): List<NoteItem> = withContext(Dispatchers.IO) {
        if (_decoySessionActive.value) return@withContext emptyList()
        val nowMs = System.currentTimeMillis()
        val ids = activeSummaries.value
            .filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
            .take(limit)
            .map { it.id }
        ids.mapNotNull { id ->
            storage.getNoteById(id)?.takeIf {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
        }
    }

    suspend fun loadNotesByIdsForExport(noteIds: List<String>): List<NoteItem> = withContext(Dispatchers.IO) {
        if (_decoySessionActive.value) return@withContext emptyList()
        val nowMs = System.currentTimeMillis()
        noteIds.mapNotNull { id ->
            storage.getNoteById(id)?.takeIf {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
        }
    }

    fun setThemeMode(mode: MoriyumiThemeMode) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(themeMode = mode) } }
    }

    fun cycleThemeMode() {
        if (_decoySessionActive.value) return
        val entries = MoriyumiThemeMode.entries
        val next = entries[(entries.indexOf(settings.value.themeMode) + 1) % entries.size]
        setThemeMode(next)
    }

    fun setFontSize(sp: Float) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(fontSizeSp = sp.coerceIn(13f, 28f)) } }
    }

    fun setVaultName(name: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(vaultName = name) } }
    }

    fun setPinnedEmblem(stickerId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(pinnedEmblemId = stickerId) } }
    }

    fun setReduceMotion(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings {
                it.copy(
                    reduceMotion = enabled,
                    motionPreset = if (enabled) {
                        com.moryjin.moriyumi.core.model.VaelithMotionPreset.OFF.name
                    } else {
                        com.moryjin.moriyumi.core.model.VaelithMotionPreset.FULL.name
                    },
                )
            }
        }
    }

    suspend fun setBiometricEnabledDirect(enabled: Boolean): Boolean = withContext(Dispatchers.Default) {
        if (_decoySessionActive.value) return@withContext false
        if (!settings.value.securityEnabled) return@withContext false
        if (enabled) {
            val synced = storage.secretKeyManager.syncBiometricWrappedDek()
            if (!synced) return@withContext false
            storage.updateSettings { it.copy(biometricEnabled = true) }
            true
        } else {
            storage.secretKeyManager.clearBiometricWrappedDek()
            storage.updateSettings { it.copy(biometricEnabled = false) }
            true
        }
    }

    fun setAutoLockMinutesDirect(minutes: Int) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            if (!settings.value.securityEnabled) return@launch
            storage.updateSettings { it.copy(autoLockMinutes = minutes.coerceIn(0, 60)) }
        }
    }

    fun setQuietAchievements(quiet: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(quietAchievements = quiet) } }
    }

    fun markAchievementsSeen() {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateGamification { cur ->
                if (cur.unseenAchievementsCount == 0) cur else cur.copy(unseenAchievementsCount = 0)
            }
        }
    }

    fun openTab(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s ->
                val next = (listOf(noteId) + s.openTabIds.filterNot { it == noteId }).take(6)
                s.copy(openTabIds = next)
            }
        }
    }

    fun closeTab(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { s ->
                s.copy(openTabIds = s.openTabIds.filterNot { it == noteId })
            }
        }
    }

    fun dismissStickerBanner() {
        _recentUnlockedSticker.value = null
    }

    fun setColorFilter(colorHex: String?) {
        _selectedColorFilter.value = if (_selectedColorFilter.value == colorHex) null else colorHex
    }

    fun setHomeViewMode(mode: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(homeViewMode = mode) } }
    }

    fun setBionicReading(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(bionicReadingEnabled = enabled) } }
    }

    fun selectAmbientSound(preset: AmbientSoundPreset) {
        ambientSounds.selectPreset(viewModelScope, preset)
    }

    fun setSimpleMode(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings {
                it.copy(
                    simpleModeEnabled = enabled,
                    workspaceProfile = if (enabled) {
                        com.moryjin.moriyumi.core.model.WorkspaceProfile.MINIMAL.name
                    } else if (it.resolvedWorkspaceProfile == com.moryjin.moriyumi.core.model.WorkspaceProfile.MINIMAL) {
                        com.moryjin.moriyumi.core.model.WorkspaceProfile.FULL_STUDIO.name
                    } else {
                        it.workspaceProfile
                    },
                )
            }
        }
    }

    fun setAskTitleBeforeNewNote(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(askTitleBeforeNewNote = enabled) } }
    }

    fun setCounterUnitMode(mode: com.moryjin.moriyumi.core.model.CounterUnitMode) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(counterUnitMode = mode.name) } }
    }

    fun setWritingPaperTint(tint: com.moryjin.moriyumi.core.model.WritingPaperTint) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(writingPaperTint = tint.name) } }
    }

    fun setWritingLineSpacing(spacing: com.moryjin.moriyumi.core.model.WritingLineSpacing) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(writingLineSpacing = spacing.name) } }
    }

    fun setWritingTextAlign(align: com.moryjin.moriyumi.core.model.WritingTextAlign) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(writingTextAlign = align.name) } }
    }

    fun setPdfFlipHorizontal(horizontal: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(pdfFlipHorizontal = horizontal) } }
    }

    fun setWritingFontFamily(font: com.moryjin.moriyumi.core.model.WritingFontFamily) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { it.copy(writingFontFamily = font.name, activeCustomFontId = "") }
        }
    }

    fun setFocusParagraphMode(enabled: Boolean) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.updateSettings { it.copy(focusParagraphMode = enabled) } }
    }

    suspend fun createNoteWithTitleAndTemplate(
        explicitTitle: String,
        template: com.moryjin.moriyumi.core.data.NoteTemplate?,
        folderId: String? = null,
    ): String {
        val cleanTitle = explicitTitle.trim()
        if (template != null) {
            return createNoteFromTemplate(
                template = template,
                folderId = folderId,
                overrideTitle = cleanTitle.takeIf { it.isNotEmpty() },
            )
        }
        return createNewNote(folderId = folderId, initialTitle = cleanTitle, initialContent = "")
    }

    // ==================== Security & App Lock (delegated) ====================

    fun recordUserActivity() = securityCoordinator.recordUserActivity()
    fun registerPreLockFlushHandler(handler: (() -> Unit)?) = securityCoordinator.registerPreLockFlushHandler(handler)
    fun markExternalPickerOrShareInFlight(ttlMs: Long = 60_000L) = securityCoordinator.markExternalPickerOrShareInFlight(ttlMs)
    fun remainingLockoutMsNow(): Long = securityCoordinator.remainingLockoutMsNow()
    fun checkAutoLockOnResume() = securityCoordinator.checkAutoLockOnResume()
    fun lockNow() = securityCoordinator.lockNow()
    fun unlockWithBiometricSuccess(
        authenticatedCipher: Cipher? = null,
        onResult: ((Boolean) -> Unit)? = null,
    ) = securityCoordinator.unlockWithBiometricSuccess(authenticatedCipher, onResult)

    suspend fun verifyPinAndUnlock(pin: String): PinVerifyResult =
        securityCoordinator.verifyPinAndUnlock(pin)

    suspend fun verifySecretNoteAccess(pin: String): PinVerifyResult =
        securityCoordinator.verifySecretNoteAccess(pin)

    suspend fun unlockSecretVaultWithDeviceKeystore(): Boolean =
        securityCoordinator.unlockSecretVaultWithDeviceKeystore()

    suspend fun loadUnlockedNote(noteId: String): Result<NoteItem?> {
        if (_decoySessionActive.value) return Result.success(null)
        return securityCoordinator.loadUnlockedNote(noteId)
    }

    suspend fun configurePinLock(
        newPin: String,
        biometricEnabled: Boolean,
        autoLockMinutes: Int,
        currentPin: String? = null,
    ): Result<Unit> {
        if (_decoySessionActive.value) return Result.success(Unit)
        return securityCoordinator.configurePinLock(newPin, biometricEnabled, autoLockMinutes, currentPin)
    }

    suspend fun disableSecurityLock(currentPin: String): Result<Unit> {
        if (_decoySessionActive.value) return Result.success(Unit)
        return securityCoordinator.disableSecurityLock(currentPin)
    }

    suspend fun enableRecoveryKey(): Result<String> {
        if (_decoySessionActive.value) return Result.failure(IllegalStateException(tr("تعذر إنشاء مفتاح الاسترداد")))
        return securityCoordinator.enableRecoveryKey()
    }

    suspend fun recoverVaultWithRecoveryKey(recoveryKey: String, newPin: String): Result<Unit> =
        securityCoordinator.recoverVaultWithRecoveryKey(recoveryKey, newPin)

    suspend fun toggleNoteSecretLockVerified(noteId: String): Result<Boolean> {
        if (_decoySessionActive.value) return Result.failure(IllegalStateException("Decoy mode active"))
        return securityCoordinator.toggleNoteSecretLockVerified(noteId)
    }

    fun toggleNoteSecretLock(noteId: String) {
        if (_decoySessionActive.value) return
        securityCoordinator.toggleNoteSecretLock(noteId)
    }

    // ==================== Focus Timer & Onboarding (delegated) ====================

    fun dismissDailyGoalBanner() = focusCoordinator.dismissDailyGoalBanner()
    fun startFocusWritingSession() {
        if (_decoySessionActive.value) return
        focusCoordinator.startFocusWritingSession()
    }
    fun stopFocusWritingSession() {
        if (_decoySessionActive.value) return
        focusCoordinator.stopFocusWritingSession()
    }
    fun onAppMovedToBackground() {
        securityCoordinator.onAppMovedToBackground()
        focusCoordinator.onAppMovedToBackground()
    }
    fun onAppReturnedToForeground() = focusCoordinator.onAppReturnedToForeground()
    fun updateFocusTimerSettings(graceMinutes: Int, repeatMinutes: Int, customReturnMessage: String) {
        if (_decoySessionActive.value) return
        focusCoordinator.updateFocusTimerSettings(graceMinutes, repeatMinutes, customReturnMessage)
    }

    fun updateDailyGoalSettings(
        dailyWordGoal: Int,
        autoIncreaseEnabled: Boolean,
        increaseStep: Int,
        increaseEveryDays: Int,
    ) {
        if (_decoySessionActive.value) return
        focusCoordinator.updateDailyGoalSettings(dailyWordGoal, autoIncreaseEnabled, increaseStep, increaseEveryDays)
    }

    fun completeOnboardingTour() {
        if (_decoySessionActive.value) return
        focusCoordinator.completeOnboardingTour()
    }
    fun replayOnboardingTour() {
        if (_decoySessionActive.value) return
        focusCoordinator.replayOnboardingTour()
    }

    // ==================== Backup, Import & Media (delegated) ====================

    suspend fun importDocumentFromUri(
        uri: Uri,
        folderId: String? = null,
        canCommit: () -> Boolean = { true },
    ): Result<Pair<String, String>> {
        if (_decoySessionActive.value || isLocked.value || !canCommit()) {
            return Result.failure(IllegalStateException(tr("تعذر استيراد الملف")))
        }
        return backupImportCoordinator.importDocumentFromUri(uri, folderId, canCommit = canCommit)
    }

    suspend fun exportVaultAsObsidianZip(output: OutputStream) {
        if (_decoySessionActive.value) {
            withContext(Dispatchers.IO) {
                java.util.zip.ZipOutputStream(output).use { /* empty decoy export */ }
            }
            return
        }
        backupImportCoordinator.exportVaultAsObsidianZip(output)
    }

    suspend fun exportBackupJson(passphrase: String? = null): String {
        if (_decoySessionActive.value) return "{}"
        return backupImportCoordinator.exportBackupJson(passphrase)
    }

    suspend fun importBackupJson(payload: String, passphrase: String? = null): Result<Int> {
        if (_decoySessionActive.value) return Result.success(0)
        return backupImportCoordinator.importBackupJson(payload, passphrase)
    }

    suspend fun copyImageUriToLocalFile(sourceUri: Uri): Pair<String, Long>? {
        if (_decoySessionActive.value) return null
        return backupImportCoordinator.copyImageUriToLocalFile(sourceUri)
    }

    suspend fun createOrAttachSharedImage(sourceUri: Uri, targetNoteId: String? = null): String? {
        if (_decoySessionActive.value) return null
        return backupImportCoordinator.createOrAttachSharedImage(sourceUri, targetNoteId)
    }

    suspend fun mirrorVaultMarkdownToSafFolder(treeUri: Uri): Result<Int> {
        if (_decoySessionActive.value) return Result.success(0)
        return backupImportCoordinator.mirrorVaultMarkdownToSafFolder(treeUri)
    }

    fun recordDriveBackupSuccess() {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.updateSettings { it.copy(lastDriveBackupAtMs = System.currentTimeMillis()) }
        }
    }

    // ==================== Notes, Folders, Tags & Knowledge Graph ====================

    suspend fun searchActiveNoteIds(query: String): List<String> = withContext(Dispatchers.IO) {
        if (_decoySessionActive.value) return@withContext emptyList()
        storage.searchActiveNoteIds(query.trim())
    }

    suspend fun computeEditorBacklinks(
        noteId: String,
        displayTitle: String,
    ): Pair<List<BacklinkMatch>, List<UnlinkedMentionMatch>> =
        withContext(Dispatchers.IO) {
            if (_decoySessionActive.value) return@withContext emptyList<BacklinkMatch>() to emptyList()
            val cleanTitle = displayTitle.trim()
            if (cleanTitle.length < 2) return@withContext emptyList<BacklinkMatch>() to emptyList()
            val candidateIds = storage.searchActiveNoteIds(cleanTitle).take(80)
            if (candidateIds.isEmpty()) return@withContext emptyList<BacklinkMatch>() to emptyList()
            val nowMs = System.currentTimeMillis()
            val candidates = candidateIds.mapNotNull { id ->
                if (id == noteId) null
                else storage.getNoteById(id)?.takeUnless {
                    it.isTrashed || it.isSecretLocked || (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
                }
            }
            val probe = NoteItem(id = noteId, title = cleanTitle, content = "")
            val back = MoriyumiKnowledgeEngine.findBacklinks(probe, candidates)
            val unlinked = MoriyumiKnowledgeEngine.findUnlinkedMentions(probe, candidates)
            back to unlinked
        }

    suspend fun buildLocalGraphForNote(noteId: String): KnowledgeGraphData =
        withContext(Dispatchers.Default) {
            if (_decoySessionActive.value) return@withContext KnowledgeGraphData(emptyList(), emptyList())
            val nowMs = System.currentTimeMillis()
            val (notes, _, _) = storage.snapshotAllForBackup()
            val active = notes.filterNot {
                it.isTrashed || it.isSecretLocked || (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
            }.take(400)
            MoriyumiKnowledgeEngine.buildLocalGraph(noteId, active, depth = 2)
        }

    suspend fun createNewNote(
        folderId: String? = null,
        initialTitle: String = "",
        initialContent: String = "",
        calendarDateKey: String? = null,
    ): String {
        if (_decoySessionActive.value) return "decoy-note"
        val id = "note-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        storage.saveNote(
            NoteItem(
                id = id,
                title = initialTitle,
                content = initialContent,
                folderId = folderId,
                calendarDateKey = calendarDateKey,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        openTab(id)
        return id
    }

    suspend fun createNoteFromTemplate(
        template: NoteTemplate,
        folderId: String? = null,
        overrideTitle: String? = null,
    ): String {
        if (_decoySessionActive.value) return "decoy-note"
        val today = dateKeyOffset(0)
        val time = currentTimeLabel()
        val dayAr = currentArabicDayName()
        val title = overrideTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: MoriyumiKnowledgeEngine.expandTemplate(tr(template.defaultTitle), tr(template.nameAr), today, time, dayAr)
        val body = MoriyumiKnowledgeEngine.expandTemplate(template.bodyTemplate, title, today, time, dayAr)
        return createNewNote(folderId = folderId, initialTitle = title, initialContent = body)
    }

    suspend fun openOrCreateDailyNote(dateKey: String = dateKeyOffset(0)): String {
        if (_decoySessionActive.value) return "decoy-note"
        val title = MoriyumiKnowledgeEngine.dailyNoteTitle(dateKey)
        val nowMs = System.currentTimeMillis()
        val (allNotes, allFolders, _) = withContext(Dispatchers.IO) {
            storage.snapshotAllForBackup()
        }
        val visibleActiveNotes = allNotes.filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val existing = MoriyumiKnowledgeEngine.resolveTargetNote(title, visibleActiveNotes, nowMs)
            ?: visibleActiveNotes.firstOrNull { it.calendarDateKey == dateKey && MoriyumiKnowledgeEngine.isDailyNote(it) }
        if (existing != null) {
            openTab(existing.id)
            return existing.id
        }
        val journalFolder = allFolders.firstOrNull { it.name.contains(tr("يوميات")) }?.id
        val dailyTemplate = MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.firstOrNull { it.id == "tpl_daily" }
        val body = if (dailyTemplate != null) {
            MoriyumiKnowledgeEngine.expandTemplate(
                template = dailyTemplate.bodyTemplate,
                title = title,
                dateKey = dateKey,
                timeLabel = currentTimeLabel(),
                dayNameAr = arabicDayNameForDateKey(dateKey),
            )
        } else {
            ""
        }
        return createNewNote(
            folderId = journalFolder,
            initialTitle = title,
            initialContent = body,
            calendarDateKey = dateKey,
        )
    }

    suspend fun openOrCreateNoteByTitle(targetTitle: String, fallbackFolderId: String? = null): String {
        if (_decoySessionActive.value) return "decoy-note"
        val clean = targetTitle.trim()
        val nowMs = System.currentTimeMillis()
        val visibleActiveNotes = withContext(Dispatchers.IO) {
            storage.snapshotAllForBackup().first.filter {
                !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }
        }
        val existing = MoriyumiKnowledgeEngine.resolveTargetNote(clean, visibleActiveNotes, nowMs)
        if (existing != null) {
            openTab(existing.id)
            return existing.id
        }
        return createNewNote(folderId = fallbackFolderId, initialTitle = clean, initialContent = "")
    }

    fun linkUnlinkedMention(sourceNote: NoteItem, targetTitle: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val linked = MoriyumiKnowledgeEngine.linkFirstUnlinkedMention(sourceNote.content, targetTitle)
            if (linked != sourceNote.content) {
                storage.saveNote(sourceNote.copy(content = linked, updatedAtMs = System.currentTimeMillis()))
            }
        }
    }

    fun observeSnapshots(noteId: String): Flow<List<NoteSnapshot>> = kotlinx.coroutines.flow.combine(
        storage.observeSnapshots(noteId),
        _decoySessionActive,
    ) { list, decoy -> if (decoy) emptyList() else list }

    fun recordSnapshot(noteId: String, title: String, content: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.recordSnapshot(noteId, title, content) }
    }

    suspend fun saveNoteAndFlush(
        note: NoteItem,
        previousWordCount: Int,
    ): Boolean {
        if (_decoySessionActive.value) return false
        val autoTitle = if (note.title.isBlank() && note.content.isNotBlank()) {
            deriveDisplayTitle("", note.content)
        } else {
            note.title
        }
        val updated = note.copy(title = autoTitle, updatedAtMs = System.currentTimeMillis())
        val saved = runCatching { storage.saveNote(updated) }.isSuccess
        if (!saved) return false
        refreshStickyWidgetAsync(debounced = true)
        val deltaWords = (updated.wordCount - previousWordCount).coerceAtLeast(0)
        if (deltaWords > 0) {
            val today = dateKeyOffset(0)
            val yesterday = dateKeyOffset(-1)
            var newlyUnlocked: StickerDef? = null
            var newlyCrossedMilestoneRarity: StickerRarity? = null
            var newlyMetGoal: Pair<Int, Int>? = null
            var escalatedGoalTo: Int? = null
            storage.updateGamification { cur ->
                val wasMetBefore = cur.dailyGoalLastMetDate == today
                val oldGoal = cur.dailyWordGoal
                val oldMilestoneIds = cur.unlockedMilestones.toSet()
                val (nextState, unlocked) = MoriyumiGamificationEngine.recordWritingSession(cur, deltaWords, today, yesterday)
                newlyUnlocked = unlocked
                val newMilestoneId = nextState.unlockedMilestones.firstOrNull { it !in oldMilestoneIds }
                if (newMilestoneId != null) {
                    newlyCrossedMilestoneRarity = MoriyumiGamificationEngine.MILESTONES
                        .firstOrNull { it.id == newMilestoneId }?.rarity ?: StickerRarity.RARE
                }
                if (!wasMetBefore && nextState.dailyGoalLastMetDate == today) {
                    newlyMetGoal = nextState.dailyGoalStreak to oldGoal
                    if (nextState.dailyWordGoal > oldGoal) {
                        escalatedGoalTo = nextState.dailyWordGoal
                    }
                }
                if (previousWordCount < 1000 && updated.wordCount >= 1000 && newlyUnlocked == null) {
                    val (epicState, epicSticker) = MoriyumiGamificationEngine.unlockMilestoneSticker(nextState, StickerRarity.EPIC)
                    newlyUnlocked = epicSticker
                    epicState
                } else {
                    nextState
                }
            }
            focusCoordinator.addSessionWords(deltaWords)
            val isQuiet = settings.value.quietAchievements
            var playedAchievementAudio = false
            if (newlyUnlocked != null && !isQuiet) {
                achievementSounds.playForRarity(newlyUnlocked!!.rarity)
                _recentUnlockedSticker.value = newlyUnlocked
                playedAchievementAudio = true
            } else if (newlyCrossedMilestoneRarity != null && !isQuiet) {
                achievementSounds.playForRarity(newlyCrossedMilestoneRarity!!)
                playedAchievementAudio = true
            }
            newlyMetGoal?.let { (streakDays, metGoal) ->
                if (!isQuiet) {
                    if (!playedAchievementAudio) {
                        achievementSounds.playDailyGoalFanfare()
                    }
                    val escNote = escalatedGoalTo?.let { trf(" · تم ترقية هدفك القادم تلقائياً إلى %1\$s كلمة!", it) }.orEmpty()
                    focusCoordinator.setDailyGoalBanner(trf("أنجزت هدف اليوم (%1\$s كلمة)! السلسلة: %2\$s يوم (+120 XP)%3\$s", metGoal, streakDays, escNote))
                }
            }
        }
        return true
    }

    fun saveNoteWithGamification(
        note: NoteItem,
        previousWordCount: Int,
        onResult: ((Boolean) -> Unit)? = null,
    ) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val ok = saveNoteAndFlush(note, previousWordCount)
            onResult?.invoke(ok)
        }
    }

    fun toggleFavorite(note: NoteItem) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.saveNote(note.copy(isFavorite = !note.isFavorite, updatedAtMs = System.currentTimeMillis())) }
    }

    fun toggleFavoriteById(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(isFavorite = !cur.isFavorite, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun togglePin(note: NoteItem) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.saveNote(note.copy(isPinned = !note.isPinned, updatedAtMs = System.currentTimeMillis())) }
    }

    fun togglePinById(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(isPinned = !cur.isPinned, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun moveToTrash(note: NoteItem) {
        moveToTrashById(note.id)
    }

    fun moveToTrashById(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            runCatching {
                storage.updateNoteTrashedState(noteId, isTrashed = true, trashedAtMs = System.currentTimeMillis())
                NoteReminderScheduler.cancelReminder(appContext, noteId)
                NoteReminderScheduler.unpinFromStatusBar(appContext, noteId)
                closeTab(noteId)
                refreshStickyWidgetAsync()
            }
        }
    }

    fun moveNoteToFolderById(noteId: String, targetFolderId: String?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            runCatching {
                storage.withNoteLock(noteId) {
                    val cur = storage.getNoteById(noteId) ?: return@withNoteLock
                    if (cur.isSecretLocked) return@withNoteLock
                    storage.saveNoteUnlocked(cur.copy(folderId = targetFolderId, updatedAtMs = System.currentTimeMillis()))
                }
            }
        }
    }

    suspend fun compileFolderIntoBookNote(folderId: String, bookTitle: String): String = withContext(Dispatchers.IO) {
        if (_decoySessionActive.value) return@withContext ""
        val nowMs = System.currentTimeMillis()
        val (allNotes, _, _) = storage.snapshotAllForBackup()
        val chapters = allNotes.filter {
            it.folderId == folderId &&
                !it.isTrashed &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        compileFolderOrTreeIntoBookNote(bookTitle, chapters)
    }

    fun restoreFromTrash(note: NoteItem) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            runCatching {
                storage.updateNoteTrashedState(note.id, isTrashed = false, trashedAtMs = null)
                val restored = storage.getNoteById(note.id) ?: return@runCatching
                NoteReminderScheduler.planReminderSyncForNotes(
                    notes = listOf(restored),
                    nowMs = System.currentTimeMillis(),
                ).forEach { action ->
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
                refreshStickyWidgetAsync()
            }
        }
    }

    fun deleteForever(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.deleteNoteForever(noteId)
            NoteReminderScheduler.cancelReminder(appContext, noteId)
            NoteReminderScheduler.unpinFromStatusBar(appContext, noteId)
            closeTab(noteId)
            refreshStickyWidgetAsync()
        }
    }

    fun emptyTrash() {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val deletedIds = storage.emptyTrash()
            deletedIds.forEach { id ->
                NoteReminderScheduler.cancelReminder(appContext, id)
                NoteReminderScheduler.unpinFromStatusBar(appContext, id)
            }
            if (deletedIds.isNotEmpty()) {
                val idSet = deletedIds.toSet()
                storage.updateSettings { s ->
                    s.copy(openTabIds = s.openTabIds.filterNot { it in idSet })
                }
                refreshStickyWidgetAsync()
            }
        }
    }

    fun toggleNoteTag(noteId: String, tagId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            val nextTags = if (tagId in cur.tagIds) cur.tagIds - tagId else cur.tagIds + tagId
            storage.saveNote(cur.copy(tagIds = nextTags, updatedAtMs = System.currentTimeMillis()))
        }
    }

    suspend fun previewVaultFindReplace(query: String, ignoreCase: Boolean = true): Pair<Int, Int> =
        withContext(Dispatchers.Default) {
            if (_decoySessionActive.value || query.isEmpty()) return@withContext 0 to 0
            val (notes, _, _) = storage.snapshotAllForBackup()
            val (totalHits, affectedNotes) = com.moryjin.moriyumi.core.data.ProjectFindReplaceEngine.previewAcrossNotes(
                notes = notes,
                query = query,
                ignoreCase = ignoreCase,
            )
            affectedNotes to totalHits
        }

    suspend fun applyVaultFindReplace(
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
    ): Pair<Int, Int> = withContext(Dispatchers.Default) {
        if (_decoySessionActive.value || query.isEmpty()) return@withContext 0 to 0
        val (notes, _, _) = storage.snapshotAllForBackup()
        val origById = notes.associateBy { it.id }
        val res = com.moryjin.moriyumi.core.data.ProjectFindReplaceEngine.replaceAcrossNotes(
            notes = notes,
            query = query,
            replacement = replacement,
            ignoreCase = ignoreCase,
        )
        res.updatedNotes.forEach { updated ->
            origById[updated.id]?.let { orig ->
                runCatching { storage.recordSnapshot(orig.id, orig.title, orig.content) }
            }
            storage.saveNote(updated)
            val existingCards = storage.getFlashcardsForNoteOnce(updated.id)
            val extracted = FlashcardSm2Engine.extractFromNote(updated.id, updated.content, existingCards)
            storage.replaceFlashcardsForNote(updated.id, extracted)
        }
        if (res.updatedNotes.isNotEmpty()) {
            _externallyMutatedNoteIds.value = System.currentTimeMillis() to res.affectedNoteIds.toSet()
            refreshStickyWidgetAsync()
        }
        res.affectedNoteIds.size to res.totalReplacements
    }

    suspend fun resolveTransclusionsForReading(sourceContent: String, rootTitle: String? = null): String =
        withContext(Dispatchers.Default) {
            if (_decoySessionActive.value || !sourceContent.contains("![[")) return@withContext sourceContent
            val nowMs = System.currentTimeMillis()
            val (notes, _, _) = storage.snapshotAllForBackup()
            val byKey = LinkedHashMap<String, String>()
            notes.forEach { n ->
                if (!n.isTrashed && !n.isSecretLocked && !n.isLockedContentUnavailable &&
                    (n.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
                ) {
                    val key = com.moryjin.moriyumi.core.data.TransclusionResolver.normalizeKey(n.title)
                    if (key.isNotEmpty() && key !in byKey) byKey[key] = n.content
                }
            }
            com.moryjin.moriyumi.core.data.TransclusionResolver.resolve(
                sourceContent = sourceContent,
                lookupByTitle = { titleQuery ->
                    byKey[com.moryjin.moriyumi.core.data.TransclusionResolver.normalizeKey(titleQuery)]
                },
                rootTitle = rootTitle,
            )
        }

    fun playAchievementPreviewSound() {
        achievementSounds.playForRarity(StickerRarity.EPIC, isUserPreview = true)
    }

    fun createFolder(name: String, colorHex: String = "#7BE3FF") {
        if (_decoySessionActive.value) return
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { storage.saveFolder(FolderItem("folder-${UUID.randomUUID()}", clean, colorHex)) }
    }

    suspend fun createFolderAndReturnId(name: String, colorHex: String = "#7BE3FF"): String? {
        if (_decoySessionActive.value) return null
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val id = "folder-${UUID.randomUUID()}"
        storage.saveFolder(FolderItem(id, clean, colorHex))
        return id
    }

    fun renameFolder(folder: FolderItem, newName: String, newColorHex: String = folder.colorHex) {
        if (_decoySessionActive.value) return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch { storage.saveFolder(folder.copy(name = clean, colorHex = newColorHex)) }
    }

    fun moveNoteToFolder(note: NoteItem, targetFolderId: String?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            storage.saveNote(note.copy(folderId = targetFolderId, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun deleteFolder(id: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            if (_selectedFolderFilter.value == id) _selectedFolderFilter.value = null
            storage.deleteFolder(id)
        }
    }

    fun createTag(name: String, colorHex: String) {
        if (_decoySessionActive.value) return
        val clean = name.trim().removePrefix("#").trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val existing = storage.tags.first()
            if (existing.any { it.name.equals(clean, ignoreCase = true) }) return@launch
            storage.saveTag(TagItem("tag-${UUID.randomUUID()}", clean, colorHex))
        }
    }

    fun deleteTag(id: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val deletedName = storage.tags.first().firstOrNull { it.id == id }?.name
            if (deletedName != null && _selectedInlineTagFilter.value.equals(deletedName, ignoreCase = true)) {
                _selectedInlineTagFilter.value = null
            }
            storage.deleteTag(id)
        }
    }

    // ==================== Idea Forest & 3D Solar System (delegated) ====================

    suspend fun plantSeedIdea(
        title: String,
        wordGoal: Int = IdeaTreeGrowthEngine.DEFAULT_GOAL_SILVER,
        visualStyle: IdeaTreeVisualStyle = IdeaTreeVisualStyle.ORGANIC_TREE,
    ): String {
        if (_decoySessionActive.value) return "decoy-note"
        return forestCosmosCoordinator.plantSeedIdea(title, wordGoal, visualStyle)
    }

    fun convertNoteToSeedTree(
        note: NoteItem,
        wordGoal: Int = IdeaTreeGrowthEngine.DEFAULT_GOAL_SILVER,
        visualStyle: IdeaTreeVisualStyle = IdeaTreeVisualStyle.ORGANIC_TREE,
    ) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.convertNoteToSeedTree(note, wordGoal, visualStyle)
    }

    suspend fun growBranchNote(parentNote: NoteItem, branchTitle: String, slotIndex: Int = -1): String {
        if (_decoySessionActive.value) return "decoy-note"
        return forestCosmosCoordinator.growBranchNote(parentNote, branchTitle, slotIndex)
    }

    fun attachExistingNoteToTree(note: NoteItem, treeId: String, parentNoteId: String, slotIndex: Int = -1) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.attachExistingNoteToTree(note, treeId, parentNoteId, slotIndex)
    }

    fun updateTreeVisualStyle(treeId: String, style: IdeaTreeVisualStyle) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.updateTreeVisualStyle(treeId, style)
    }

    fun updateTreeNodePlacement(
        noteId: String,
        newParentNoteId: String?,
        slotIndex: Int = -1,
        posX: Float? = null,
        posY: Float? = null,
    ) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.updateTreeNodePlacement(noteId, newParentNoteId, slotIndex, posX, posY)
    }

    fun updateTreeNodeImage(noteId: String, imageUri: String?) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.updateTreeNodeImage(noteId, imageUri)
    }

    fun removeNoteFromTree(noteId: String) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.removeNoteFromTree(noteId)
    }

    suspend fun claimIdeaTreeReward(status: IdeaTreeStatus): StickerDef? {
        if (_decoySessionActive.value) return null
        return forestCosmosCoordinator.claimIdeaTreeReward(status)
    }

    suspend fun createNoteForCelestialLocation(
        title: String = "",
        planetId: String = DefaultSolarSystem.EARTH_ID,
        moonId: String? = null,
        countryCode: String? = null,
        geoLat: Float? = null,
        geoLon: Float? = null,
    ): String {
        if (_decoySessionActive.value) return "decoy-note"
        return forestCosmosCoordinator.createNoteForCelestialLocation(title, planetId, moonId, countryCode, geoLat, geoLon)
    }

    fun moveNoteToCelestialBody(
        noteId: String,
        planetId: String,
        moonId: String? = null,
        countryCode: String? = null,
        geoLat: Float? = null,
        geoLon: Float? = null,
    ) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.moveNoteToCelestialBody(noteId, planetId, moonId, countryCode, geoLat, geoLon)
    }

    fun saveCustomPlanet(record: CustomPlanetRecord) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.saveCustomPlanet(record)
    }
    fun resizePlanet(planetId: String, radiusScale: Float) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.resizePlanet(planetId, radiusScale)
    }
    fun deleteCustomPlanet(planetId: String) {
        if (_decoySessionActive.value) return
        forestCosmosCoordinator.deleteCustomPlanet(planetId)
    }

    // ==================== Diagrams, Study, Reminders & Ink Notebooks ====================

    suspend fun createNewDiagram(title: String): String {
        if (_decoySessionActive.value) return "decoy-diagram"
        val doc = MoriyumiDiagramEngine.createStarterDiagram(title)
        storage.saveDiagram(doc)
        return doc.id
    }

    fun saveDiagram(diagram: DiagramDocument) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.saveDiagram(diagram.copy(updatedAtMs = System.currentTimeMillis())) }
    }

    fun deleteDiagram(id: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.deleteDiagram(id) }
    }

    suspend fun createChecklistNote(
        title: String = "",
        folderId: String? = _selectedFolderFilter.value,
        colorHex: String? = _selectedColorFilter.value,
        calendarDateKey: String? = null,
    ): String {
        if (_decoySessionActive.value) return "decoy-note"
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = id,
            title = title,
            content = "",
            folderId = folderId,
            colorHex = colorHex,
            noteKind = NoteKind.CHECKLIST,
            calendarDateKey = calendarDateKey,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        refreshStickyWidgetAsync()
        return id
    }

    suspend fun createDatedNote(dateKey: String, kind: NoteKind = NoteKind.TEXT): String {
        if (_decoySessionActive.value) return "decoy-note"
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = id,
            title = "",
            content = "",
            noteKind = kind,
            calendarDateKey = dateKey,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        refreshStickyWidgetAsync()
        return id
    }

    suspend fun createNoteFromSharedText(sharedText: String, sharedSubject: String? = null): String {
        if (_decoySessionActive.value) return "decoy-note"
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = id,
            title = sharedSubject?.trim().orEmpty(),
            content = sharedText.trim(),
            calendarDateKey = todayDateKey(),
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        syncFlashcardsForNote(id, note.content)
        refreshStickyWidgetAsync()
        return id
    }

    fun updateNoteColor(noteId: String, colorHex: String?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(colorHex = colorHex, updatedAtMs = System.currentTimeMillis()))
            refreshStickyWidgetAsync()
        }
    }

    fun updateNoteMood(noteId: String, moodEmoji: String?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(moodEmoji = moodEmoji, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun updateNoteKanbanStatus(noteId: String, status: KanbanStatus) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(kanbanStatus = status, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun updateNoteChecklist(noteId: String, items: List<ChecklistItem>) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(noteKind = NoteKind.CHECKLIST, checklistItems = items, updatedAtMs = System.currentTimeMillis()))
            refreshStickyWidgetAsync()
        }
    }

    fun setNoteTimeCapsule(noteId: String, unlockAtMs: Long?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            runCatching {
                storage.withNoteLock(noteId) {
                    val cur = storage.getNoteById(noteId) ?: return@withNoteLock
                    val updated = cur.copy(timeCapsuleUnlockAtMs = unlockAtMs, updatedAtMs = System.currentTimeMillis())
                    storage.saveNoteUnlocked(updated)
                    // Do NOT destructively wipe Author Studio books/review comments for temporary Time Capsules —
                    // sealed chapters are filtered dynamically at read/export time.
                    if (cur.isStatusBarPinned) {
                        NoteReminderScheduler.pinNoteToStatusBar(appContext, updated, appLockEnabled = rawSettings.value.securityEnabled)
                    }
                }
                refreshStickyWidgetAsync()
            }
        }
    }

    fun setNoteCalendarDate(noteId: String, dateKey: String?) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            storage.saveNote(cur.copy(calendarDateKey = dateKey, updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun setNoteReminder(noteId: String, triggerAtMs: Long?, repeat: ReminderRepeat = ReminderRepeat.NONE) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            val updated = cur.copy(reminderAtMs = triggerAtMs, reminderRepeat = repeat, updatedAtMs = System.currentTimeMillis())
            storage.saveNote(updated)
            if (triggerAtMs != null && triggerAtMs > System.currentTimeMillis()) {
                NoteReminderScheduler.scheduleReminder(appContext, noteId, triggerAtMs, repeat)
            } else {
                NoteReminderScheduler.cancelReminder(appContext, noteId)
            }
        }
    }

    fun toggleNoteStatusBarPin(noteId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val cur = storage.getNoteById(noteId) ?: return@launch
            val nextPinned = !cur.isStatusBarPinned
            val updated = cur.copy(isStatusBarPinned = nextPinned, updatedAtMs = System.currentTimeMillis())
            storage.saveNote(updated)
            if (nextPinned) {
                NoteReminderScheduler.pinNoteToStatusBar(appContext, updated, appLockEnabled = rawSettings.value.securityEnabled)
            } else {
                NoteReminderScheduler.unpinFromStatusBar(appContext, noteId)
            }
        }
    }

    fun syncFlashcardsForNote(noteId: String, content: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val existing = storage.getFlashcardsForNoteOnce(noteId)
            val extracted = FlashcardSm2Engine.extractFromNote(noteId, content, existing)
            storage.replaceFlashcardsForNote(noteId, extracted)
        }
    }

    fun reviewFlashcard(card: FlashcardItem, grade: FlashcardGrade) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val next = FlashcardSm2Engine.review(card, grade)
            storage.saveFlashcard(next)
        }
    }

    fun updateFlashcard(card: FlashcardItem, newFront: String, newBack: String) {
        if (_decoySessionActive.value) return
        val f = newFront.trim()
        val b = newBack.trim()
        if (f.isEmpty() || b.isEmpty()) return
        viewModelScope.launch {
            storage.saveFlashcard(card.copy(front = f, back = b))
            // Keep originating note's `front :: back` line synchronized so next note save preserves edits & SM-2 history
            runCatching {
                storage.withNoteLock(card.noteId) {
                    val note = storage.getNoteById(card.noteId) ?: return@withNoteLock
                    val nowMs = System.currentTimeMillis()
                    if (note.isSecretLocked || (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) return@withNoteLock
                    val oldFront = card.front.trim()
                    val oldBack = card.back.trim()
                    var replaced = false
                    val nextLines = note.content.lines().map { line ->
                        if (!replaced && matchesFlashcardLine(line, oldFront, oldBack)) {
                            replaced = true
                            "$f :: $b"
                        } else {
                            line
                        }
                    }
                    if (replaced) {
                        storage.saveNoteUnlocked(note.copy(content = nextLines.joinToString("\n"), updatedAtMs = nowMs))
                    }
                }
            }
        }
    }

    fun deleteFlashcard(cardId: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch {
            val target = flashcards.value.firstOrNull { it.id == cardId }
            storage.deleteFlashcard(cardId)
            if (target != null) {
                runCatching {
                    storage.withNoteLock(target.noteId) {
                        val note = storage.getNoteById(target.noteId) ?: return@withNoteLock
                        val nowMs = System.currentTimeMillis()
                        if (note.isSecretLocked || (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs) return@withNoteLock
                        var removed = false
                        val nextLines = note.content.lines().filterNot { line ->
                            if (!removed && matchesFlashcardLine(line, target.front.trim(), target.back.trim())) {
                                removed = true
                                true
                            } else {
                                false
                            }
                        }
                        if (removed) {
                            storage.saveNoteUnlocked(note.copy(content = nextLines.joinToString("\n"), updatedAtMs = nowMs))
                        }
                    }
                }
            }
        }
    }

    private fun matchesFlashcardLine(rawLine: String, expectedFront: String, expectedBack: String): Boolean {
        val trimmed = rawLine.trim().removePrefix("- ").removePrefix("* ").trim()
        val sep = trimmed.indexOf(" :: ").takeIf { it > 0 } ?: trimmed.indexOf("::").takeIf { it > 0 } ?: return false
        val sepLen = if (trimmed.startsWith(" :: ", sep)) 4 else 2
        val f = trimmed.substring(0, sep).trim()
        val b = trimmed.substring(sep + sepLen).trim()
        return f == expectedFront && b == expectedBack
    }

    suspend fun createInkNotebook(
        title: String = tr("دفتر حبر جديد"),
        template: PaperTemplate = PaperTemplate.RULED,
        coverColorHex: String = "#38BDF8",
        linkedNoteId: String? = null,
        sourcePdfUri: String? = null,
    ): String {
        if (_decoySessionActive.value) return "decoy-ink"
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val nb = InkNotebook(
            id = id,
            title = title.trim().ifBlank { tr("دفتر حبر جديد") },
            linkedNoteId = linkedNoteId,
            sourcePdfUri = sourcePdfUri,
            paperTemplate = template,
            coverColorHex = coverColorHex,
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveInkNotebook(nb)
        return id
    }

    suspend fun getOrCreatePdfAnnotationNotebook(pdfUri: String, title: String): InkNotebook {
        if (_decoySessionActive.value) {
            return InkNotebook(id = "decoy-pdf", title = title.ifBlank { tr("تعليقات PDF") }, sourcePdfUri = pdfUri)
        }
        val existing = storage.getInkNotebookByPdfUri(pdfUri)
        if (existing != null) return existing
        val id = createInkNotebook(
            title = title.ifBlank { tr("تعليقات PDF") },
            template = PaperTemplate.BLANK,
            sourcePdfUri = pdfUri,
        )
        return storage.getInkNotebookById(id) ?: InkNotebook(id = id, title = title, sourcePdfUri = pdfUri)
    }

    fun saveInkNotebook(notebook: InkNotebook) {
        if (_decoySessionActive.value) return
        // Conflate rapid eraser/stroke saves per notebook ID so older upserts never overwrite newer strokes
        inkNotebookSaveJobs[notebook.id]?.cancel()
        inkNotebookSaveJobs[notebook.id] = viewModelScope.launch {
            storage.saveInkNotebook(notebook)
        }
    }

    fun deleteInkNotebook(id: String) {
        if (_decoySessionActive.value) return
        viewModelScope.launch { storage.deleteInkNotebook(id) }
    }

    suspend fun createPdfLinkedStudyNote(pdfUri: String, pdfTitle: String, pageIndex: Int, excerpt: String): String {
        if (_decoySessionActive.value) return "decoy-note"
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val note = NoteItem(
            id = id,
            title = trf("ملخص %1\$s — ص %2\$s", pdfTitle, pageIndex + 1),
            content = excerpt.trim(),
            sourcePdfUri = pdfUri,
            sourcePdfPage = pageIndex,
            calendarDateKey = todayDateKey(),
            createdAtMs = now,
            updatedAtMs = now,
        )
        storage.saveNote(note)
        return id
    }

    suspend fun compileFolderOrTreeIntoBookNote(bookTitle: String, chapters: List<NoteItem>): String {
        if (_decoySessionActive.value) return ""
        val nowMs = System.currentTimeMillis()
        val safeChapters = chapters.filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        if (safeChapters.isEmpty()) return ""
        val md = BookCompilerEngine.compileToMarkdown(
            bookTitle = bookTitle,
            authorName = settings.value.vaultName,
            chapters = safeChapters.sortedBy { it.createdAtMs },
        )
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        storage.saveNote(
            NoteItem(
                id = id,
                title = bookTitle,
                content = md,
                createdAtMs = now,
                updatedAtMs = now,
            ),
        )
        return id
    }

    private fun hasAnyInstalledAppWidgets(): Boolean = runCatching {
        val mgr = android.appwidget.AppWidgetManager.getInstance(appContext)
        listOf(
            MoriyumiQuickNoteWidget::class.java,
            MoriyumiStickyNoteWidget::class.java,
            MoriyumiTreeWidget::class.java,
            MoriyumiPlanetWidget::class.java,
        ).any { cls -> mgr.getAppWidgetIds(android.content.ComponentName(appContext, cls)).isNotEmpty() }
    }.getOrDefault(false)

    private fun refreshStickyWidgetAsync(debounced: Boolean = false) {
        pendingWidgetRefreshJob?.cancel()
        pendingWidgetRefreshJob = viewModelScope.launch {
            if (debounced) kotlinx.coroutines.delay(2_500L)
            if (!hasAnyInstalledAppWidgets()) return@launch
            val locked = rawSettings.value.securityEnabled
            if (locked) {
                MoriyumiVisualWidgets.refreshAll(
                    context = appContext,
                    activeNotes = emptyList(),
                    claimedTreeIds = emptySet(),
                    streakDays = 0,
                    appLockEnabled = true,
                )
            } else {
                val (allNotes, liveGam) = withContext(Dispatchers.IO) {
                    storage.snapshotAllForBackup().first.filterNot { it.isTrashed } to storage.gamification.first()
                }
                MoriyumiVisualWidgets.refreshAll(
                    context = appContext,
                    activeNotes = allNotes,
                    claimedTreeIds = liveGam.completedTreeIds.toSet(),
                    streakDays = liveGam.currentStreak,
                    appLockEnabled = false,
                )
            }
        }
    }

    fun setAppLanguage(tag: String) {
        if (_decoySessionActive.value) return
        val normalized = com.moryjin.moriyumi.core.model.VaelithLanguage.fromTag(tag).tag
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.persistLanguageTagSync(appContext, normalized)
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(appContext, normalized)
        viewModelScope.launch {
            storage.updateSettings { it.copy(appLanguage = normalized) }
            refreshStickyWidgetAsync()
        }
    }

    fun todayDateKey(): String = dateKeyOffset(0)

    fun lastDaysKeys(days: Int = 84): List<String> =
        ((days - 1) downTo 0).map { offset -> dateKeyOffset(-offset) }

    private fun dateKeyOffset(daysOffset: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysOffset) }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    fun currentArabicDayName(): String = arabicDayNameForCalendar(Calendar.getInstance())

    private fun arabicDayNameForDateKey(dateKey: String): String {
        val parsed = runCatching { SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey) }.getOrNull()
        val cal = Calendar.getInstance().apply { if (parsed != null) time = parsed }
        return arabicDayNameForCalendar(cal)
    }

    private fun arabicDayNameForCalendar(cal: Calendar): String {
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> tr("السبت")
            Calendar.SUNDAY -> tr("الأحد")
            Calendar.MONDAY -> tr("الاثنين")
            Calendar.TUESDAY -> tr("الثلاثاء")
            Calendar.WEDNESDAY -> tr("الأربعاء")
            Calendar.THURSDAY -> tr("الخميس")
            else -> tr("الجمعة")
        }
    }

    override fun onCleared() {
        super.onCleared()
        storage.secretKeyManager.wipeActiveDek()
        ambientSounds.stop()
        achievementSounds.release()
        voiceRecorder.release()
        if (ttsEngineCreated) {
            ttsEngine.release()
        }
    }
}
