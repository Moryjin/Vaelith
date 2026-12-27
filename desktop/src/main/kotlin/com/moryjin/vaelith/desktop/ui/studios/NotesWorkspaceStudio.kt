package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.Toc
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.VerticalSplit
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.core.data.AudioMarkerParser
import com.moryjin.moriyumi.core.data.CalloutKind
import com.moryjin.moriyumi.core.data.ChecklistEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.NoteTemplate
import com.moryjin.moriyumi.core.data.NoteTextPowerEngine
import com.moryjin.moriyumi.core.data.ReadingBlock
import com.moryjin.moriyumi.core.data.VaelithProofreadingEngine
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteColorPalette
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.media.WindowsSpeechToTextEngine
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.state.NoteEditorSession
import com.moryjin.vaelith.desktop.state.NotesFilterState
import com.moryjin.vaelith.desktop.ui.theme.ResizableSplitPane
import com.moryjin.vaelith.desktop.ui.theme.VaelithBodyFont
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithDisplayFont
import com.moryjin.vaelith.desktop.ui.theme.VaelithEmblemCanvas
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun NotesWorkspaceStudio(
    controller: DesktopVaultController,
    onPlayAudio: (NoteAttachment) -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onReadAloud: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val filterState by controller.filterState.collectAsState()
    val filteredSummaries by controller.filteredSummaries.collectAsState()
    val allSummaries by controller.repo.activeSummaries.collectAsState()
    val folders by controller.repo.folders.collectAsState()
    val tags by controller.repo.tags.collectAsState()
    val activeEditor by controller.activeEditor.collectAsState()
    val isInspectorVisible by controller.isInspectorVisible.collectAsState()
    val settings by controller.repo.settings.collectAsState()
    val gamification by controller.repo.gamification.collectAsState()

    val uiScope = rememberCoroutineScope()
    var showBookCompiler by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var allActiveNotes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }

    val zenMode = activeEditor?.zenMode == true

    LaunchedEffect(allSummaries, activeEditor?.note?.id, isInspectorVisible, zenMode) {
        if (!isInspectorVisible || zenMode || activeEditor == null) return@LaunchedEffect
        kotlinx.coroutines.delay(350L)
        allActiveNotes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
    }

    // Auto-select the first available summary if none is active yet and notes exist
    LaunchedEffect(allSummaries.size) {
        if (controller.activeEditor.value == null && allSummaries.isNotEmpty()) {
            controller.openNote(allSummaries.first().id)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (zenMode && activeEditor != null) {
            CenterNoteEditorArea(
                session = activeEditor!!,
                allSummaries = allSummaries,
                fontSizeSp = settings.fontSizeSp,
                isInspectorVisible = false,
                controller = controller,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ResizableSplitPane(
                initialStartWidth = 315.dp,
                minStartWidth = 240.dp,
                maxStartWidth = 460.dp,
                startPane = {
                    NotesFeedPane(
                        summaries = filteredSummaries,
                        folders = folders,
                        filterState = filterState,
                        activeNoteId = activeEditor?.note?.id,
                        dailyWordsToday = gamification.dailyWordsToday,
                        dailyWordGoal = gamification.dailyWordGoal,
                        onSearchQueryChange = controller::setSearchQuery,
                        onSelectFolder = controller::setFolderFilter,
                        onSelectColor = controller::setColorFilter,
                        onToggleFavorites = { controller.setOnlyFavoritesFilter(!filterState.onlyFavorites) },
                        onToggleChecklistFilter = {
                            controller.setNoteKindFilter(
                                if (filterState.noteKind == NoteKind.CHECKLIST) null else NoteKind.CHECKLIST,
                            )
                        },
                        onClearFilters = controller::clearFilters,
                        onOpenNote = { noteId -> uiScope.launch { controller.openNote(noteId) } },
                        onNewTextNote = {
                            uiScope.launch {
                                controller.createNewNote(kind = NoteKind.TEXT, folderId = filterState.folderId)
                            }
                        },
                        onNewChecklist = {
                            uiScope.launch {
                                controller.createNewNote(kind = NoteKind.CHECKLIST, folderId = filterState.folderId)
                            }
                        },
                        onOpenDailyNote = { uiScope.launch { controller.openDailyNote() } },
                        onOpenTemplates = { showTemplatesDialog = true },
                        onOpenBookCompiler = { showBookCompiler = true },
                        onCreateFolderClick = { showNewFolderDialog = true },
                        onImportFileClick = {
                            uiScope.launch {
                                runCatching {
                                    val picked = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickOpenFile(
                                            title = "فتح أو استيراد ملف (PDF / Word / Markdown)",
                                            allowedExtensions = listOf("pdf", "docx", "doc", "md", "markdown", "txt", "png", "jpg", "jpeg", "webp", "mori", "vaelith"),
                                        )
                                    }
                                    if (picked != null) {
                                        controller.importDroppedFiles(listOf(picked))
                                    }
                                }.onFailure { err ->
                                    controller.postStatusMessage("تعذّر استيراد الملف: ${err.message ?: "خطأ غير متوقع"}")
                                }
                            }
                        },
                        onTogglePin = { id -> uiScope.launch { controller.togglePin(id) } },
                        onToggleFavorite = { id -> uiScope.launch { controller.toggleFavorite(id) } },
                        onDuplicateNote = { id -> uiScope.launch { controller.duplicateNote(id) } },
                        onTrashNote = { id -> uiScope.launch { controller.moveNoteToTrash(id) } },
                    )
                },
                endPane = {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            val session = activeEditor
                            if (session == null) {
                                EmptyNotesWorkspaceState(
                                    onNewNote = {
                                        uiScope.launch {
                                            controller.createNewNote(kind = NoteKind.TEXT, folderId = filterState.folderId)
                                        }
                                    },
                                    onNewChecklist = {
                                        uiScope.launch {
                                            controller.createNewNote(kind = NoteKind.CHECKLIST, folderId = filterState.folderId)
                                        }
                                    },
                                    onDailyNote = { uiScope.launch { controller.openDailyNote() } },
                                    onOpenTemplates = { showTemplatesDialog = true },
                                    onOpenBookCompiler = { showBookCompiler = true },
                                    onImportFile = {
                                        uiScope.launch {
                                            runCatching {
                                                val picked = withContext(Dispatchers.IO) {
                                                    WindowsFileDialogs.pickOpenFile(
                                                        title = "فتح أو استيراد ملف (PDF / Word / Markdown)",
                                                        allowedExtensions = listOf("pdf", "docx", "doc", "md", "markdown", "txt", "png", "jpg", "jpeg", "webp", "mori", "vaelith"),
                                                    )
                                                }
                                                if (picked != null) {
                                                    controller.importDroppedFiles(listOf(picked))
                                                }
                                            }.onFailure { err ->
                                                controller.postStatusMessage("تعذّر استيراد الملف: ${err.message ?: "خطأ غير متوقع"}")
                                            }
                                        }
                                    },
                                )
                            } else {
                                CenterNoteEditorArea(
                                    session = session,
                                    allSummaries = allSummaries,
                                    fontSizeSp = settings.fontSizeSp,
                                    isInspectorVisible = isInspectorVisible,
                                    controller = controller,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        if (isInspectorVisible && activeEditor != null) {
                            NoteInspectorPane(
                                session = activeEditor!!,
                                folders = folders,
                                isAttachmentAvailable = controller::isAttachmentAvailable,
                                onSelectFolder = { fid -> uiScope.launch { controller.setNoteFolder(fid) } },
                                onSelectColor = { hex -> uiScope.launch { controller.setNoteColor(hex) } },
                                onSelectMood = { mood -> uiScope.launch { controller.setNoteMood(mood) } },
                                onSelectKanban = { status -> uiScope.launch { controller.setNoteKanban(status) } },
                                onToggleSecretLock = { uiScope.launch { controller.toggleSecretLock() } },
                                onLockSecretView = { uiScope.launch { controller.lockActiveSecretNoteView() } },
                                onSetTimeCapsule = { ts -> uiScope.launch { controller.setTimeCapsule(ts) } },
                                onCreateSnapshot = { uiScope.launch { controller.saveActiveNoteNow(createSnapshot = true) } },
                                onRestoreSnapshot = { snap ->
                                    uiScope.launch {
                                        runCatching { controller.restoreSnapshot(snap) }
                                            .onFailure { err ->
                                                controller.postStatusMessage(err.message ?: "تعذّر استعادة النسخة السابقة")
                                            }
                                    }
                                },
                                onOpenBacklink = { id -> uiScope.launch { controller.openNote(id) } },
                                onAttachLocalFile = { path ->
                                    uiScope.launch {
                                        runCatching { controller.attachLocalFile(path) }
                                            .onFailure { err ->
                                                controller.postStatusMessage("تعذّر إرفاق الملف: ${err.message ?: "خطأ في القراءة"}")
                                            }
                                    }
                                },
                                onRelinkAttachment = { attId, path ->
                                    uiScope.launch {
                                        runCatching { controller.relinkAttachment(attId, path) }
                                            .onFailure { err ->
                                                controller.postStatusMessage("تعذّر إعادة ربط المرفق: ${err.message ?: "خطأ في القراءة"}")
                                            }
                                    }
                                },
                                onRemoveAttachment = { attId -> uiScope.launch { controller.removeAttachment(attId) } },
                                onExportMarkdown = { path ->
                                    uiScope.launch {
                                        runCatching { controller.exportActiveNoteMarkdown(path) }
                                            .onFailure { err ->
                                                controller.postStatusMessage("تعذّر تصدير Markdown: ${err.message ?: "خطأ في الكتابة"}")
                                            }
                                    }
                                },
                                onExportDocx = { path ->
                                    uiScope.launch {
                                        runCatching { controller.exportActiveNoteDocx(path) }
                                            .onFailure { err ->
                                                controller.postStatusMessage("تعذّر تصدير Word: ${err.message ?: "خطأ في الكتابة"}")
                                            }
                                    }
                                },
                                onCloseInspector = { controller.setInspectorVisible(false) },
                                onStatusMessage = controller::postStatusMessage,
                                resolveAttachmentPath = controller::resolveAttachmentPath,
                                onOpenPdfAttachment = { att ->
                                    uiScope.launch {
                                        controller.openAttachedPdfInViewer(att.uri, att.name)
                                    }
                                },
                                onPlayAudio = onPlayAudio,
                                onRecordAudio = onRecordAudio,
                                onReadAloud = onReadAloud,
                                allNotes = allActiveNotes,
                                onLinkUnlinkedMention = { sourceId, targetTitle ->
                                    uiScope.launch {
                                        val src = controller.repo.getNoteById(sourceId, unlockSecret = false) ?: return@launch
                                        if (src.isSecretLocked || (src.timeCapsuleUnlockAtMs != null && src.timeCapsuleUnlockAtMs!! > System.currentTimeMillis())) {
                                            return@launch
                                        }
                                        val updated = MoriyumiKnowledgeEngine.linkFirstUnlinkedMention(src.content, targetTitle)
                                        if (updated != src.content) {
                                            controller.repo.upsertNote(src.copy(content = updated, updatedAtMs = System.currentTimeMillis()))
                                            allActiveNotes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
                                            controller.postStatusMessage("تم تحويل الإشارة إلى رابط معرفي [[$targetTitle]]")
                                        }
                                    }
                                },
                                onSelectPlanetAndCountry = { planetId, countryCode ->
                                    uiScope.launch {
                                        controller.setNotePlanetAndCountry(planetId = planetId, countryCode = countryCode)
                                        controller.postStatusMessage("تم تحديث الموقع الكوني للملاحظة")
                                    }
                                },
                                tags = tags,
                                onToggleTag = { tagId ->
                                    uiScope.launch { controller.toggleNoteTag(tagId) }
                                },
                                onSetReminder = { atMs, repeat ->
                                    val noteId = activeEditor?.note?.id ?: return@NoteInspectorPane
                                    uiScope.launch {
                                        controller.setNoteReminderForId(noteId, atMs, repeat)
                                        controller.postStatusMessage(if (atMs != null) "تم جدولة التذكير" else "تم إلغاء التذكير")
                                    }
                                },
                                onClickNestedTag = { nestedTag ->
                                    controller.setSearchQuery("#$nestedTag")
                                },
                            )
                        }
                    }
                },
            )
        }
    }

    BookCompilerDialog(
        visible = showBookCompiler,
        folders = folders,
        summaries = allSummaries,
        initialFolderId = filterState.folderId,
        onDismiss = { showBookCompiler = false },
        onCompile = { folderId, bookTitle, authorName ->
            uiScope.launch {
                runCatching { controller.compileFolderIntoBookNote(folderId, bookTitle, authorName) }
                    .onFailure { err -> controller.postStatusMessage(err.message ?: "تعذّر تجميع الكتاب") }
            }
        },
    )

    TemplatesPickerDialog(
        visible = showTemplatesDialog,
        hasActiveNote = activeEditor != null &&
            activeEditor?.note?.isLockedContentUnavailable != true &&
            activeEditor?.isTimeCapsuleLocked != true,
        onDismiss = { showTemplatesDialog = false },
        onSelectTemplate = { template, insertIntoCurrent ->
            showTemplatesDialog = false
            uiScope.launch {
                val now = System.currentTimeMillis()
                val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))
                val timeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date(now))
                val dayNameAr = currentArabicDayName(now)
                val expandedTitle = MoriyumiKnowledgeEngine.expandTemplate(
                    template = template.defaultTitle,
                    title = template.nameAr,
                    dateKey = dateKey,
                    timeLabel = timeLabel,
                    dayNameAr = dayNameAr,
                )
                val curActive = activeEditor?.note
                if (insertIntoCurrent && curActive != null) {
                    val expandedBody = MoriyumiKnowledgeEngine.expandTemplate(
                        template = template.bodyTemplate,
                        title = deriveDisplayTitle(curActive.title, curActive.content),
                        dateKey = dateKey,
                        timeLabel = timeLabel,
                        dayNameAr = dayNameAr,
                    )
                    controller.updateActiveNote { note ->
                        val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(note.content)
                        val nextClean = if (decoded.text.isBlank()) expandedBody else "${decoded.text.trimEnd()}\n\n$expandedBody"
                        val remapped = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                            oldText = decoded.text,
                            newText = nextClean,
                            oldAlignments = decoded.alignments,
                        )
                        val encoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(nextClean, remapped)
                        note.copy(content = encoded)
                    }
                    controller.saveActiveNoteNow()
                    controller.postStatusMessage("تم إدراج قالب «${template.nameAr}» داخل الملاحظة الحالية")
                } else {
                    val expandedBody = MoriyumiKnowledgeEngine.expandTemplate(
                        template = template.bodyTemplate,
                        title = expandedTitle,
                        dateKey = dateKey,
                        timeLabel = timeLabel,
                        dayNameAr = dayNameAr,
                    )
                    controller.createNewNote(
                        kind = NoteKind.TEXT,
                        folderId = filterState.folderId,
                        templateContent = expandedBody,
                        initialTitle = expandedTitle,
                    )
                }
            }
        },
    )

    QuickFolderDialog(
        visible = showNewFolderDialog,
        onDismiss = { showNewFolderDialog = false },
        onCreate = { name, colorHex ->
            showNewFolderDialog = false
            uiScope.launch {
                val created = controller.createFolder(name, colorHex)
                controller.setFolderFilter(created.id)
            }
        },
    )
}

// =============================================================================
// 1. Notes Feed Pane (Start / Right in RTL)
// =============================================================================

private enum class NotesSortMode(val labelAr: String) {
    NEWEST("الأحدث"),
    OLDEST("الأقدم"),
    TITLE("العنوان"),
    WORDS("الكلمات"),
}

@Composable
private fun NotesFeedPane(
    summaries: List<NoteSummary>,
    folders: List<FolderItem>,
    filterState: NotesFilterState,
    activeNoteId: String?,
    dailyWordsToday: Int = 0,
    dailyWordGoal: Int = 500,
    onSearchQueryChange: (String) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onSelectColor: (String?) -> Unit,
    onToggleFavorites: () -> Unit,
    onToggleChecklistFilter: () -> Unit,
    onClearFilters: () -> Unit,
    onOpenNote: (String) -> Unit,
    onNewTextNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onOpenDailyNote: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenBookCompiler: () -> Unit,
    onCreateFolderClick: () -> Unit,
    onImportFileClick: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onDuplicateNote: (String) -> Unit,
    onTrashNote: (String) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val folderById = remember(folders) { folders.associateBy { it.id } }
    var isGridView by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(NotesSortMode.NEWEST) }
    val sortedSummaries = remember(summaries, sortMode) {
        val comparator: Comparator<NoteSummary> = when (sortMode) {
            NotesSortMode.NEWEST -> compareByDescending<NoteSummary> { it.isPinned }.thenByDescending { it.updatedAtMs }
            NotesSortMode.OLDEST -> compareByDescending<NoteSummary> { it.isPinned }.thenBy { it.updatedAtMs }
            NotesSortMode.TITLE -> compareByDescending<NoteSummary> { it.isPinned }.thenBy { deriveDisplayTitle(it.title, it.excerpt) }
            NotesSortMode.WORDS -> compareByDescending<NoteSummary> { it.isPinned }.thenByDescending { it.cachedWordCount }
        }
        summaries.sortedWith(comparator)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.surface.copy(alpha = if (c.isGlass) 0.68f else 0.96f)),
    ) {
        // Header + quick creation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "الملاحظات",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.foreground,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = c.surfaceTint,
                ) {
                    Text(
                        text = "${summaries.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                VaelithIconPill(
                    icon = Icons.AutoMirrored.Rounded.NoteAdd,
                    contentDescription = "ملاحظة جديدة",
                    active = true,
                    onClick = onNewTextNote,
                )
                VaelithIconPill(
                    icon = Icons.Rounded.Checklist,
                    contentDescription = "قائمة مهام جديدة",
                    onClick = onNewChecklist,
                )
                VaelithIconPill(
                    icon = Icons.Rounded.Today,
                    contentDescription = "ملاحظة اليوم",
                    onClick = onOpenDailyNote,
                )
                VaelithIconPill(
                    icon = Icons.Rounded.AutoAwesome,
                    contentDescription = "قوالب جاهزة",
                    onClick = onOpenTemplates,
                )
                VaelithIconPill(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    contentDescription = "مُجمّع الكتب",
                    onClick = onOpenBookCompiler,
                )
            }
        }

        // Search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.background.copy(alpha = 0.65f))
                .border(1.dp, c.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(16.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (filterState.query.isEmpty()) {
                    Text(
                        text = "ابحث في العناوين والنصوص...",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                BasicTextField(
                    value = filterState.query,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(c.primary),
                    textStyle = TextStyle(
                        fontFamily = VaelithBodyFont,
                        fontSize = 13.sp,
                        color = c.foreground,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (filterState.query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "مسح البحث",
                    tint = c.muted,
                    modifier = Modifier
                        .size(15.dp)
                        .clickable { onSearchQueryChange("") },
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Daily Word Goal Mini Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val goalRatio = (dailyWordsToday.toFloat() / dailyWordGoal.coerceAtLeast(50).toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { goalRatio },
                modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(4.dp)),
                color = if (goalRatio >= 1f) c.success else c.primary,
                trackColor = c.surfaceElevated,
            )
            Text(
                text = "$dailyWordsToday / $dailyWordGoal كلمة",
                style = MaterialTheme.typography.labelSmall,
                color = if (goalRatio >= 1f) c.success else c.muted,
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Filter pills strip (All, Favorites, Checklists, Folders, Create folder)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeedFilterPill(
                label = "الكل",
                icon = Icons.Rounded.Description,
                selected = !filterState.hasActiveFilters,
                onClick = onClearFilters,
            )
            FeedFilterPill(
                label = "المفضلة",
                icon = Icons.Rounded.Star,
                selected = filterState.onlyFavorites,
                onClick = onToggleFavorites,
            )
            FeedFilterPill(
                label = "المهام",
                icon = Icons.Rounded.Checklist,
                selected = filterState.noteKind == NoteKind.CHECKLIST,
                onClick = onToggleChecklistFilter,
            )
            folders.forEach { folder ->
                FeedFilterPill(
                    label = folder.name,
                    icon = Icons.Rounded.Folder,
                    accent = parseHexColor(folder.colorHex, c.primary),
                    selected = filterState.folderId == folder.id,
                    onClick = {
                        onSelectFolder(if (filterState.folderId == folder.id) null else folder.id)
                    },
                )
            }
            FeedFilterPill(
                label = "مجلد",
                icon = Icons.Rounded.CreateNewFolder,
                selected = false,
                onClick = onCreateFolderClick,
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // ColorNote tint filter strip + quick import button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NoteColorPalette.ALL.filter { it.hex != null }.forEach { opt ->
                    val swatch = parseHexColor(opt.hex!!, c.primary)
                    val selected = filterState.colorHex.equals(opt.hex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) c.foreground else Color.Transparent,
                                shape = CircleShape,
                            )
                            .clickable {
                                onSelectColor(if (selected) null else opt.hex)
                            },
                    )
                }
                if (filterState.hasActiveFilters) {
                    Text(
                        text = "مسح",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .clickable(onClick = onClearFilters)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = c.surfaceElevated.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.clickable {
                        val modes = NotesSortMode.entries
                        sortMode = modes[(modes.indexOf(sortMode) + 1) % modes.size]
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "الترتيب", tint = c.muted, modifier = Modifier.size(13.dp))
                        Text(sortMode.labelAr, style = MaterialTheme.typography.labelSmall, color = c.muted)
                    }
                }
                IconButton(
                    onClick = { isGridView = !isGridView },
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                        contentDescription = if (isGridView) "عرض القائمة" else "عرض الشبكة الملونة (ColorNote)",
                        tint = if (isGridView) c.primary else c.muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
                IconButton(
                    onClick = onImportFileClick,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = "استيراد ملفات (Markdown / Word / PDF / صور)",
                        tint = c.muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(thickness = 1.dp, color = c.border)

        // Notes list
        if (summaries.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Description,
                        contentDescription = null,
                        tint = c.muted.copy(alpha = 0.6f),
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = if (filterState.hasActiveFilters) "لا توجد ملاحظات مطابقة للتصفية" else "خزنتك جاهزة لأول ملاحظة",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                gridItems(sortedSummaries, key = { it.id }) { summary ->
                    val folder = summary.folderId?.let { folderById[it] }
                    NoteFeedCard(
                        summary = summary,
                        folder = folder,
                        selected = summary.id == activeNoteId,
                        onClick = { onOpenNote(summary.id) },
                        onTogglePin = { onTogglePin(summary.id) },
                        onToggleFavorite = { onToggleFavorite(summary.id) },
                        onDuplicate = { onDuplicateNote(summary.id) },
                        onTrash = { onTrashNote(summary.id) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortedSummaries, key = { it.id }) { summary ->
                    val folder = summary.folderId?.let { folderById[it] }
                    NoteFeedCard(
                        summary = summary,
                        folder = folder,
                        selected = summary.id == activeNoteId,
                        onClick = { onOpenNote(summary.id) },
                        onTogglePin = { onTogglePin(summary.id) },
                        onToggleFavorite = { onToggleFavorite(summary.id) },
                        onDuplicate = { onDuplicateNote(summary.id) },
                        onTrash = { onTrashNote(summary.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedFilterPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color? = null,
) {
    val c = VaelithDesktopTheme.colors
    val tint = accent ?: if (selected) c.primary else c.muted
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) c.surfaceTint else c.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (selected) c.primary.copy(alpha = 0.55f) else c.border),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) c.foreground else c.muted,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteFeedCard(
    summary: NoteSummary,
    folder: FolderItem?,
    selected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDuplicate: () -> Unit,
    onTrash: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val tintAccent = summary.colorHex?.let { parseHexColor(it, c.primary) }
    val baseBg = when {
        selected -> c.surfaceTint
        tintAccent != null -> tintAccent.copy(alpha = if (c.isDark) 0.12f else 0.14f)
        isHovered -> c.surfaceElevated
        else -> c.surfaceElevated.copy(alpha = 0.55f)
    }
    val borderColor = when {
        selected -> c.primary.copy(alpha = 0.72f)
        tintAccent != null -> tintAccent.copy(alpha = 0.45f)
        else -> c.border
    }

    val isCapsuleLocked = summary.timeCapsuleUnlockAtMs?.let { it > System.currentTimeMillis() } == true
    val safeTitle = when {
        summary.isSecretLocked -> "ملاحظة سرّية"
        isCapsuleLocked -> "كبسولة زمنية مغلقة"
        else -> deriveDisplayTitle(summary.title, summary.excerpt)
    }

    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem(if (summary.isPinned) "إلغاء التثبيت" else "تثبيت في الأعلى", onTogglePin),
                ContextMenuItem(if (summary.isFavorite) "إزالة من المفضلة" else "إضافة للمفضلة", onToggleFavorite),
                ContextMenuItem("نسخ الملاحظة", onDuplicate),
                ContextMenuItem("نقل إلى سلة المهملات", onTrash),
            )
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .hoverable(interactionSource)
                .clip(RoundedCornerShape(12.dp))
                .background(baseBg)
                .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                ),
        ) {
            if (tintAccent != null) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(76.dp)
                        .background(tintAccent),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (summary.isSecretLocked) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "ملاحظة سرّية",
                            tint = c.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    } else if (summary.noteKind == NoteKind.CHECKLIST) {
                        Icon(
                            imageVector = Icons.Rounded.Checklist,
                            contentDescription = "قائمة مهام",
                            tint = c.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = safeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isCapsuleLocked) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = "كبسولة زمنية",
                            tint = c.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (summary.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "مثبّتة",
                            tint = c.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    if (summary.isFavorite) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "مفضلة",
                            tint = Color(0xFFF5C469),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                val previewText = when {
                    summary.isSecretLocked -> "محتوى مشفّر — انقر لفتح القفل"
                    isCapsuleLocked -> "كبسولة زمنية مغلقة حتى الموعد المحدد"
                    summary.noteKind == NoteKind.CHECKLIST && summary.cachedChecklistTotal > 0 ->
                        "منجز ${summary.cachedChecklistDone} من ${summary.cachedChecklistTotal} مهمة"
                    else -> summary.excerpt.replace('\n', ' ').trim().ifBlank { "مسودة فارغة" }
                }

                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (folder != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = parseHexColor(folder.colorHex, c.primary),
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (summary.moodEmoji != null) {
                            Icon(
                                imageVector = moodIconForKey(summary.moodEmoji!!),
                                contentDescription = moodLabelForKey(summary.moodEmoji!!),
                                tint = c.primary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }

                    Text(
                        text = when {
                            summary.isSecretLocked -> "مشفّر"
                            isCapsuleLocked -> "كبسولة مختومة"
                            else -> "${summary.cachedWordCount} كلمة"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                }
            }
        }
    }
}

// =============================================================================
// 2. Center Note Editor, Checklist & Live Split Markdown Preview
// =============================================================================

@Composable
private fun CenterNoteEditorArea(
    session: NoteEditorSession,
    allSummaries: List<NoteSummary>,
    fontSizeSp: Float,
    isInspectorVisible: Boolean,
    controller: DesktopVaultController,
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    val note = session.note
    val uiScope = rememberCoroutineScope()

    // Gate 1: Secret note locked
    if (note.isSecretLocked && note.isLockedContentUnavailable) {
        LockedNoteGateCard(
            icon = Icons.Rounded.EnhancedEncryption,
            title = "ملاحظة سرّية مشفّرة",
            subtitle = "تمت حماية عنوان ومحتوى ومرفقات هذه الملاحظة بتشفير كامل. اضغط لفتحها مؤقتاً داخل الجلسة الحالية.",
            actionLabel = "فتح الملاحظة السرّية",
            actionIcon = Icons.Rounded.LockOpen,
            onAction = { uiScope.launch { controller.openNote(note.id, unlockSecret = true) } },
            modifier = modifier,
        )
        return
    }

    // Gate 2: Time capsule locked
    if (session.isTimeCapsuleLocked) {
        val unlockLabel = note.timeCapsuleUnlockAtMs?.let { formatDateTimeAr(it) } ?: "موعد لاحق"
        LockedNoteGateCard(
            icon = Icons.Rounded.HourglassTop,
            title = "كبسولة الزمن مغلقة",
            subtitle = "هذه الملاحظة محفوظة حتى $unlockLabel. ستُفتح تلقائياً عند حلول الموعد.",
            actionLabel = "إلغاء القفل الزمني",
            actionIcon = Icons.Rounded.LockOpen,
            onAction = { uiScope.launch { controller.setTimeCapsule(null) } },
            modifier = modifier,
        )
        return
    }

    val initialDecoded = remember(note.id) {
        com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(note.content)
    }
    var contentFieldValue by remember(note.id) {
        mutableStateOf(TextFieldValue(initialDecoded.text, TextRange(initialDecoded.text.length)))
    }
    var desktopParagraphAligns by remember(note.id) {
        mutableStateOf(initialDecoded.alignments)
    }
    val bodyFocusRequester = remember(note.id) { FocusRequester() }
    val desktopSettings by controller.repo.settings.collectAsState()
    val desktopAlign = desktopSettings.resolvedWritingTextAlign
    val isRtlDir = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val defaultDesktopAlign = if (desktopAlign == com.moryjin.moriyumi.core.model.WritingTextAlign.START) {
        if (isRtlDir) com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT else com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT
    } else {
        desktopAlign
    }
    val desktopCursorLine = remember(contentFieldValue.text, contentFieldValue.selection.start) {
        com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.lineIndexAtOffset(
            contentFieldValue.text,
            contentFieldValue.selection.start,
        )
    }
    val effectiveDesktopAlign = desktopParagraphAligns[desktopCursorLine] ?: defaultDesktopAlign
    var showTableBuilder by remember { mutableStateOf(false) }
    var showProofread by remember { mutableStateOf(false) }
    var isDictating by remember { mutableStateOf(false) }
    var showAutoToc by remember { mutableStateOf(false) }
    var showCollapsible by remember { mutableStateOf(false) }
    var bionicReading by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    val findBarFocusRequester = remember { FocusRequester() }
    var findQuery by remember(note.id) { mutableStateOf("") }
    var findMatchCursor by remember(note.id, findQuery) { mutableStateOf(0) }

    LaunchedEffect(showFindBar) {
        if (showFindBar) {
            runCatching { findBarFocusRequester.requestFocus() }
        }
    }

    val findMatches = remember(contentFieldValue.text, findQuery) {
        val q = findQuery.trim()
        if (q.isEmpty()) emptyList()
        else Regex(Regex.escape(q), RegexOption.IGNORE_CASE).findAll(contentFieldValue.text).map { it.range }.toList()
    }
    LaunchedEffect(note.id, note.content) {
        val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(note.content)
        if (contentFieldValue.text != decoded.text || desktopParagraphAligns != decoded.alignments) {
            desktopParagraphAligns = decoded.alignments
            contentFieldValue = TextFieldValue(
                text = decoded.text,
                selection = TextRange(
                    contentFieldValue.selection.start.coerceIn(0, decoded.text.length),
                    contentFieldValue.selection.end.coerceIn(0, decoded.text.length),
                ),
            )
        }
    }

    fun applyAlignedCleanTextEdit(nextText: String, nextCursor: Int) {
        val oldText = contentFieldValue.text
        val remapped = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
            oldText = oldText,
            newText = nextText,
            oldAlignments = desktopParagraphAligns,
        )
        desktopParagraphAligns = remapped
        val encoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(nextText, remapped)
        contentFieldValue = TextFieldValue(nextText, TextRange(nextCursor.coerceIn(0, nextText.length)))
        controller.updateActiveNote { it.copy(content = encoded) }
    }

    fun insertMarkdownSnippet(prefix: String, suffix: String = "", placeholder: String = "") {
        val current = contentFieldValue
        val text = current.text
        val start = current.selection.min.coerceIn(0, text.length)
        val end = current.selection.max.coerceIn(0, text.length)
        val selected = text.substring(start, end).ifEmpty { placeholder }
        val nextText = text.substring(0, start) + prefix + selected + suffix + text.substring(end)
        val nextCursor = start + prefix.length + selected.length
        applyAlignedCleanTextEdit(nextText, nextCursor)
    }

    val activeWikiQuery = remember(contentFieldValue) {
        if (note.noteKind == NoteKind.TEXT) {
            MoriyumiKnowledgeEngine.detectActiveWikiQuery(
                contentFieldValue.text,
                contentFieldValue.selection.start,
            )
        } else {
            null
        }
    }
    val wikiSuggestions = remember(activeWikiQuery, allSummaries, note.id) {
        val q = activeWikiQuery ?: return@remember emptyList()
        val needle = q.query.lowercase(Locale.ROOT)
        val nowMs = System.currentTimeMillis()
        allSummaries.asSequence()
            .filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs && it.id != note.id }
            .map { deriveDisplayTitle(it.title, it.excerpt) }
            .distinct()
            .filter { needle.isEmpty() || it.lowercase(Locale.ROOT).contains(needle) }
            .take(6)
            .toList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.background.copy(alpha = if (c.isGlass) 0.55f else 1f))
            .onPreviewKeyEvent { event ->
                val ctrl = event.isCtrlPressed || event.isMetaPressed
                if (event.type == KeyEventType.KeyDown && ctrl && event.key == Key.F) {
                    showFindBar = !showFindBar
                    true
                } else if (event.type == KeyEventType.KeyDown && event.key == Key.Escape && showFindBar) {
                    showFindBar = false
                    true
                } else {
                    false
                }
            },
    ) {
        // Editor top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.surface.copy(alpha = if (c.isGlass) 0.72f else 0.96f))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left/start controls: kind switcher + markdown formatting helpers
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                VaelithIconPill(
                    icon = Icons.Rounded.Description,
                    label = "نص",
                    active = note.noteKind != NoteKind.CHECKLIST,
                    onClick = { uiScope.launch { controller.setNoteKind(NoteKind.TEXT) } },
                )
                VaelithIconPill(
                    icon = Icons.Rounded.Checklist,
                    label = "قائمة مهام",
                    active = note.noteKind == NoteKind.CHECKLIST,
                    onClick = { uiScope.launch { controller.setNoteKind(NoteKind.CHECKLIST) } },
                )

                if (note.noteKind != NoteKind.CHECKLIST) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(c.border),
                    )
                    ToolbarFormatButton(Icons.Rounded.Title, "عنوان") {
                        insertMarkdownSnippet("\n## ", "", "عنوان فرعي")
                    }
                    ToolbarFormatButton(Icons.Rounded.FormatBold, "عريض") {
                        insertMarkdownSnippet("**", "**", "نص عريض")
                    }
                    ToolbarFormatButton(Icons.Rounded.FormatItalic, "مائل") {
                        insertMarkdownSnippet("*", "*", "نص مائل")
                    }
                    ToolbarFormatButton(Icons.Rounded.FormatQuote, "اقتباس") {
                        insertMarkdownSnippet("\n> ", "", "اقتباس")
                    }
                    ToolbarFormatButton(Icons.Rounded.Info, "صندوق تنبيه") {
                        insertMarkdownSnippet("\n> [!tip] ملاحظة\n> ", "", "تفاصيل التنبيه")
                    }
                    ToolbarFormatButton(Icons.Rounded.Link, "رابط معرفي") {
                        insertMarkdownSnippet("[[", "]]", "عنوان الملاحظة")
                    }
                    ToolbarFormatButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "قائمة نقطية") {
                        insertMarkdownSnippet("\n- ", "", "عنصر")
                    }
                    ToolbarFormatButton(Icons.Rounded.Code, "كتلة كود برمجي") {
                        insertMarkdownSnippet("\n```kotlin\n", "\n```\n", "// الكود هنا")
                    }
                    ToolbarFormatButton(Icons.Rounded.TableChart, "منشئ الجداول البصري") {
                        showTableBuilder = true
                    }
                    ToolbarFormatButton(Icons.Rounded.AccessTime, "إدراج علامة زمنية للصوت [⏱ MM:SS]") {
                        val elapsedSec = ((System.currentTimeMillis() - note.createdAtMs) / 1000L).toInt().coerceAtLeast(0) % 3600
                        insertMarkdownSnippet(AudioMarkerParser.formatTag(elapsedSec) + " ")
                    }
                    ToolbarFormatButton(Icons.AutoMirrored.Rounded.Toc, "فهرس العناوين التلقائي") {
                        showAutoToc = true
                    }
                    ToolbarFormatButton(Icons.Rounded.UnfoldLess, "الأقسام القابلة للطي") {
                        showCollapsible = true
                    }
                    ToolbarFormatButton(Icons.Rounded.AutoStories, if (bionicReading) "إيقاف القراءة الحيوية (Bionic)" else "القراءة الحيوية (Bionic Reading)") {
                        bionicReading = !bionicReading
                        if (bionicReading && !session.splitPreview) {
                            controller.toggleSplitPreview()
                        }
                    }
                    ToolbarFormatButton(Icons.Rounded.FindInPage, "بحث داخل الملاحظة (Ctrl+F)") {
                        showFindBar = !showFindBar
                    }
                    ToolbarFormatButton(Icons.Rounded.Spellcheck, "تدقيق لغوي وإملائي محلي") {
                        showProofread = true
                    }
                    ToolbarFormatButton(
                        Icons.Rounded.RecordVoiceOver,
                        if (isDictating) "جارٍ الاستماع للإملاء الصوتي…" else "تحويل الصوت إلى نص (إملاء محلي)",
                    ) {
                        if (isDictating) return@ToolbarFormatButton
                        val targetNoteId = note.id
                        isDictating = true
                        controller.postStatusMessage("تحدّث الآن… جارٍ تحويل الصوت إلى نص محلياً")
                        uiScope.launch {
                            val res = WindowsSpeechToTextEngine.recognizeOnce()
                            isDictating = false
                            val spoken = res.text?.trim().orEmpty()
                            if (spoken.isNotEmpty()) {
                                if (controller.activeEditor.value?.note?.id != targetNoteId) {
                                    controller.postStatusMessage("تم تبديل الملاحظة أثناء الإملاء — أُلغي الإدراج لحماية ملاحظتك الحالية")
                                    return@launch
                                }
                                val lead = if (contentFieldValue.text.isNotEmpty() && !contentFieldValue.text.last().isWhitespace()) " " else ""
                                insertMarkdownSnippet(lead + spoken + " ")
                                controller.postStatusMessage("تم تحويل الصوت إلى نص وإدراجه في الملاحظة")
                            } else {
                                controller.postStatusMessage(res.errorMessage ?: "لم يتم التقاط كلام واضح")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right/end controls: Word-style alignment (Right / Center / Left), split preview, zen, pin, favorite, inspector
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (note.noteKind != NoteKind.CHECKLIST) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surfaceElevated.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, c.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            listOf(
                                com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT to "يمين",
                                com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER to "وسط",
                                com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT to "يسار",
                            ).forEach { (al, lbl) ->
                                val active = effectiveDesktopAlign == al
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (active) c.primary.copy(alpha = 0.22f) else Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .focusProperties { canFocus = false }
                                        .clickable {
                                            val updatedAligns = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.applyAlignmentToSelection(
                                                text = contentFieldValue.text,
                                                alignments = desktopParagraphAligns,
                                                selStart = contentFieldValue.selection.start,
                                                selEnd = contentFieldValue.selection.end,
                                                align = al,
                                            )
                                            desktopParagraphAligns = updatedAligns
                                            val encoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(
                                                contentFieldValue.text,
                                                updatedAligns,
                                            )
                                            controller.updateActiveNote { it.copy(content = encoded) }
                                            runCatching { bodyFocusRequester.requestFocus() }
                                        },
                                ) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (active) c.primary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                    VaelithIconPill(
                        icon = Icons.Rounded.VerticalSplit,
                        label = "معاينة",
                        active = session.splitPreview,
                        onClick = controller::toggleSplitPreview,
                    )
                }
                VaelithIconPill(
                    icon = if (session.zenMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (session.zenMode) "إنهاء وضع التركيز" else "وضع التركيز (F11)",
                    active = session.zenMode,
                    onClick = controller::toggleZenMode,
                )
                VaelithIconPill(
                    icon = Icons.Rounded.PushPin,
                    contentDescription = "تثبيت الملاحظة",
                    active = note.isPinned,
                    onClick = { uiScope.launch { controller.togglePin() } },
                )
                VaelithIconPill(
                    icon = if (note.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = "المفضلة",
                    active = note.isFavorite,
                    onClick = { uiScope.launch { controller.toggleFavorite() } },
                )
                if (!session.zenMode) {
                    VaelithIconPill(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "خصائص الملاحظة",
                        active = isInspectorVisible,
                        onClick = controller::toggleInspector,
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = c.border)

        if (showFindBar && note.noteKind != NoteKind.CHECKLIST) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceElevated.copy(alpha = 0.85f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.FindInPage, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (findQuery.isEmpty()) {
                        Text("ابحث داخل هذه الملاحظة...", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    BasicTextField(
                        value = findQuery,
                        onValueChange = { findQuery = it },
                        singleLine = true,
                        cursorBrush = SolidColor(c.primary),
                        textStyle = TextStyle(fontFamily = VaelithBodyFont, fontSize = 13.sp, color = c.foreground),
                        modifier = Modifier.fillMaxWidth().focusRequester(findBarFocusRequester),
                    )
                }
                Text(
                    text = if (findQuery.isBlank()) "0 نتيجة" else "${findMatches.size} نتيجة",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (findMatches.isNotEmpty()) c.primary else c.muted,
                )
                if (findMatches.isNotEmpty()) {
                    VaelithIconPill(
                        icon = Icons.Rounded.Search,
                        label = "التالي",
                        active = true,
                        onClick = {
                            val range = findMatches[findMatchCursor % findMatches.size]
                            findMatchCursor = (findMatchCursor + 1) % findMatches.size
                            contentFieldValue = contentFieldValue.copy(
                                selection = TextRange(range.first, (range.last + 1).coerceAtMost(contentFieldValue.text.length)),
                            )
                        },
                    )
                }
                IconButton(onClick = { showFindBar = false; findQuery = "" }, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "إغلاق البحث", tint = c.muted, modifier = Modifier.size(14.dp))
                }
            }
            HorizontalDivider(thickness = 1.dp, color = c.border)
        }

        // Note Title Field
        val resolvedDesktopTextAlign = when (desktopAlign) {
            com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> androidx.compose.ui.text.style.TextAlign.Right
            com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
            com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> androidx.compose.ui.text.style.TextAlign.Left
            com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> androidx.compose.ui.text.style.TextAlign.Justify
            com.moryjin.moriyumi.core.model.WritingTextAlign.START -> androidx.compose.ui.text.style.TextAlign.Start
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (session.zenMode) 64.dp else 24.dp, vertical = 14.dp),
        ) {
            if (note.title.isEmpty()) {
                Text(
                    text = "عنوان الملاحظة...",
                    fontFamily = VaelithDisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    textAlign = resolvedDesktopTextAlign,
                    color = c.muted.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            BasicTextField(
                value = note.title,
                onValueChange = { newTitle ->
                    controller.updateActiveNote { it.copy(title = newTitle) }
                },
                singleLine = true,
                cursorBrush = SolidColor(c.primary),
                textStyle = TextStyle(
                    fontFamily = VaelithDisplayFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    textAlign = resolvedDesktopTextAlign,
                    color = c.foreground,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Body: Checklist mode OR Markdown Editor (+ optional Live Split Preview)
        if (note.noteKind == NoteKind.CHECKLIST) {
            InteractiveChecklistEditor(
                session = session,
                onAddItem = { text -> uiScope.launch { controller.addChecklistItem(text) } },
                onToggleItem = { id -> uiScope.launch { controller.toggleChecklistItem(id) } },
                onRemoveItem = { id -> uiScope.launch { controller.removeChecklistItem(id) } },
                onClearCompleted = { uiScope.launch { controller.clearCompletedChecklistItems() } },
                onNotesChange = { body -> controller.updateActiveNote { it.copy(content = body) } },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = if (session.zenMode) 64.dp else 24.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (session.zenMode) 64.dp else 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Markdown Source Editor
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 32.dp),
                    ) {
                        if (contentFieldValue.text.isEmpty()) {
                            Text(
                                text = "ابدأ الكتابة هنا... استخدم [[عنوان]] للربط المعرفي أو > [!tip] لصناديق التنبيه.",
                                fontFamily = VaelithBodyFont,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.65f).sp,
                                textAlign = resolvedDesktopTextAlign,
                                color = c.muted.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val desktopAlignTransformation = remember(desktopParagraphAligns, resolvedDesktopTextAlign) {
                            if (desktopParagraphAligns.isEmpty()) {
                                androidx.compose.ui.text.input.VisualTransformation.None
                            } else {
                                androidx.compose.ui.text.input.VisualTransformation { text ->
                                    val raw = text.text
                                    if (raw.isEmpty()) {
                                        androidx.compose.ui.text.input.TransformedText(text, androidx.compose.ui.text.input.OffsetMapping.Identity)
                                    } else {
                                        val styled = androidx.compose.ui.text.buildAnnotatedString {
                                            // Replace non-final '\n' with '\u200B' (1-to-1 length -> exact OffsetMapping.Identity)
                                            // so Skia MultiParagraph breaks cleanly on ParagraphStyle boundaries without double-line gaps.
                                            val displayChars = CharArray(raw.length) { idx ->
                                                val ch = raw[idx]
                                                if (ch == '\n' && idx < raw.lastIndex) '\u200B' else ch
                                            }
                                            append(String(displayChars))
                                            var lineIdx = 0
                                            var lineStart = 0
                                            while (lineStart <= raw.length) {
                                                val nl = raw.indexOf('\n', lineStart)
                                                val spanEnd = if (nl < 0) raw.length else nl + 1
                                                val nextStart = if (nl < 0) raw.length + 1 else nl + 1
                                                if (lineStart < spanEnd) {
                                                    val ca = when (desktopParagraphAligns[lineIdx]) {
                                                        com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> androidx.compose.ui.text.style.TextAlign.Right
                                                        com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
                                                        com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> androidx.compose.ui.text.style.TextAlign.Left
                                                        com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> androidx.compose.ui.text.style.TextAlign.Justify
                                                        com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> resolvedDesktopTextAlign
                                                    }
                                                    addStyle(androidx.compose.ui.text.ParagraphStyle(textAlign = ca), lineStart, spanEnd)
                                                }
                                                lineIdx++
                                                lineStart = nextStart
                                            }
                                        }
                                        androidx.compose.ui.text.input.TransformedText(styled, androidx.compose.ui.text.input.OffsetMapping.Identity)
                                    }
                                }
                            }
                        }
                        val emptyDesktopAlign = if (contentFieldValue.text.isEmpty()) {
                            when (desktopParagraphAligns[0]) {
                                com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> TextAlign.Right
                                com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> TextAlign.Center
                                com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> TextAlign.Left
                                com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> TextAlign.Justify
                                com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> resolvedDesktopTextAlign
                            }
                        } else {
                            resolvedDesktopTextAlign
                        }
                        BasicTextField(
                            value = contentFieldValue,
                            onValueChange = { next ->
                                if (next.text != contentFieldValue.text && desktopParagraphAligns.isNotEmpty()) {
                                    desktopParagraphAligns = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                                        oldText = contentFieldValue.text,
                                        newText = next.text,
                                        oldAlignments = desktopParagraphAligns,
                                    )
                                }
                                contentFieldValue = next
                                val encoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(
                                    next.text,
                                    desktopParagraphAligns,
                                )
                                if (encoded != note.content) {
                                    controller.updateActiveNote { it.copy(content = encoded) }
                                }
                            },
                            visualTransformation = desktopAlignTransformation,
                            cursorBrush = SolidColor(c.primary),
                            textStyle = TextStyle(
                                fontFamily = VaelithBodyFont,
                                fontSize = fontSizeSp.sp,
                                lineHeight = (fontSizeSp * 1.65f).sp,
                                textAlign = emptyDesktopAlign,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                color = c.foreground,
                            ),
                            modifier = Modifier
                                .fillMaxSize()
                                .focusRequester(bodyFocusRequester),
                        )
                    }

                    // Live Split Reading Preview
                    if (session.splitPreview) {
                        var resolvedPreviewContent by remember(note.id, note.content) { mutableStateOf(note.content) }
                        LaunchedEffect(note.id, note.content, allSummaries) {
                            resolvedPreviewContent = controller.resolveTransclusionsForReading(note.content, note.title)
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(c.border),
                        )
                        LiveMarkdownReadingPreview(
                            content = resolvedPreviewContent,
                            fontSizeSp = fontSizeSp,
                            bionicReading = bionicReading,
                            textAlign = resolvedDesktopTextAlign,
                            onToggleChecklistLine = controller::toggleMarkdownChecklistLine,
                            onOpenWikiLink = { targetTitle ->
                                uiScope.launch { controller.openNoteByTitleOrCreate(targetTitle) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }

                // Live [[WikiLink]] autocomplete dropdown
                if (activeWikiQuery != null && wikiSuggestions.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surfaceElevated,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 24.dp, vertical = 4.dp)
                            .widthIn(min = 240.dp, max = 360.dp),
                    ) {
                        Column(modifier = Modifier.padding(6.dp)) {
                            Text(
                                text = "ربط ملاحظة [[...]]",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                            wikiSuggestions.forEach { title ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val text = contentFieldValue.text
                                            val start = activeWikiQuery.replaceStart.coerceIn(0, text.length)
                                            val end = activeWikiQuery.replaceEnd.coerceIn(start, text.length)
                                            val inserted = "[[$title]]"
                                            val nextText = text.substring(0, start) + inserted + text.substring(end)
                                            val nextCursor = start + inserted.length
                                            applyAlignedCleanTextEdit(nextText, nextCursor)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = c.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = c.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTableBuilder) {
        VisualTableBuilderDialog(
            onDismiss = { showTableBuilder = false },
            onInsertMarkdown = { md -> insertMarkdownSnippet(md) },
        )
    }
    if (showProofread) {
        val currentText = contentFieldValue.text
        val issues = remember(currentText) { VaelithProofreadingEngine.analyze(currentText) }
        DesktopProofreadDialog(
            issues = issues,
            onApplyOne = { issue ->
                val fixed = VaelithProofreadingEngine.applyFix(currentText, issue)
                if (fixed != currentText) {
                    applyAlignedCleanTextEdit(fixed, (issue.start + issue.suggestion.length).coerceIn(0, fixed.length))
                }
            },
            onApplyAll = {
                val fixed = VaelithProofreadingEngine.applyAllFixes(currentText, issues)
                if (fixed != currentText) {
                    applyAlignedCleanTextEdit(fixed, fixed.length)
                    controller.postStatusMessage("تم تصحيح جميع الأخطاء اللغوية بنجاح")
                }
                showProofread = false
            },
            onDismiss = { showProofread = false },
        )
    }
    if (showAutoToc) {
        AutoTocDialog(
            content = contentFieldValue.text,
            onDismiss = { showAutoToc = false },
            onJumpToHeading = { heading ->
                val targetPos = heading.charOffset.coerceIn(0, contentFieldValue.text.length)
                contentFieldValue = contentFieldValue.copy(selection = TextRange(targetPos))
                controller.postStatusMessage("تم الانتقال إلى: ${heading.title}")
            },
        )
    }
    if (showCollapsible) {
        CollapsibleSectionsDialog(
            content = contentFieldValue.text,
            bionicEnabled = bionicReading,
            onDismiss = { showCollapsible = false },
        )
    }
}

@Composable
private fun ToolbarFormatButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Box(
        modifier = Modifier
            .size(28.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isHovered) c.surfaceElevated else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isHovered) c.foreground else c.muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun InteractiveChecklistEditor(
    session: NoteEditorSession,
    onAddItem: (String) -> Unit,
    onToggleItem: (String) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onNotesChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    val items = session.note.checklistItems
    val (done, total) = ChecklistEngine.progress(items)
    val progress = if (total == 0) 0f else done.toFloat() / total.toFloat()
    var newItemText by remember(session.note.id) { mutableStateOf("") }

    fun submitNewItem() {
        val clean = newItemText.trim()
        if (clean.isNotEmpty()) {
            onAddItem(clean)
            newItemText = ""
        }
    }

    Column(
        modifier = modifier.padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Progress header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "التقدم: $done / $total منجز",
                style = MaterialTheme.typography.labelLarge,
                color = if (done == total && total > 0) c.success else c.muted,
            )
            if (done > 0) {
                VaelithIconPill(
                    icon = Icons.Rounded.ClearAll,
                    label = "مسح المكتمل",
                    onClick = onClearCompleted,
                )
            }
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
            color = if (done == total && total > 0) c.success else c.primary,
            trackColor = c.surfaceElevated,
        )

        // Add new item input row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.surfaceElevated.copy(alpha = 0.72f))
                .border(1.dp, c.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                tint = c.primary,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (newItemText.isEmpty()) {
                    Text(
                        text = "أضف مهمة جديدة واضغط Enter...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                }
                BasicTextField(
                    value = newItemText,
                    onValueChange = { newItemText = it },
                    singleLine = true,
                    cursorBrush = SolidColor(c.primary),
                    textStyle = TextStyle(
                        fontFamily = VaelithBodyFont,
                        fontSize = 14.sp,
                        color = c.foreground,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                submitNewItem()
                                true
                            } else {
                                false
                            }
                        },
                )
            }
            VaelithIconPill(
                icon = Icons.Rounded.Add,
                label = "إضافة",
                active = newItemText.isNotBlank(),
                onClick = ::submitNewItem,
            )
        }

        // Checklist items list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(items, key = { it.id }) { item ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (item.isDone) c.surface.copy(alpha = 0.55f) else c.surfaceElevated.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, c.border),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleItem(item.id) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = item.isDone,
                            onCheckedChange = { onToggleItem(item.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = c.success,
                                uncheckedColor = c.muted,
                                checkmarkColor = c.onPrimary,
                            ),
                        )
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = if (item.isDone) c.muted else c.foreground,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onRemoveItem(item.id) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "حذف المهمة",
                                tint = c.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        // Optional notes appendix under checklist
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = c.surface.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, c.border),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp, max = 120.dp)
                    .padding(10.dp),
            ) {
                if (session.note.content.isEmpty()) {
                    Text(
                        text = "ملاحظات إضافية حول القائمة (اختياري)...",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                BasicTextField(
                    value = session.note.content,
                    onValueChange = onNotesChange,
                    cursorBrush = SolidColor(c.primary),
                    textStyle = TextStyle(
                        fontFamily = VaelithBodyFont,
                        fontSize = 13.sp,
                        color = c.foreground,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun LiveMarkdownReadingPreview(
    content: String,
    fontSizeSp: Float,
    bionicReading: Boolean = false,
    textAlign: TextAlign = TextAlign.Start,
    onToggleChecklistLine: (Int) -> Unit,
    onOpenWikiLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    val blocks = remember(content) { MoriyumiKnowledgeEngine.parseReadingBlocks(content) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (bionicReading) "معاينة القراءة المباشرة · وضع القراءة الحيوية (Bionic)" else "معاينة القراءة المباشرة",
            style = MaterialTheme.typography.labelSmall,
            color = c.primary,
        )

        if (blocks.isEmpty()) {
            Text(
                text = "ستظهر معاينة النص المنسّق والروابط هنا أثناء الكتابة.",
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
            )
        } else {
            blocks.forEach { block ->
                val blockTextAlign = when (block.align) {
                    com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> TextAlign.Right
                    com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> TextAlign.Center
                    com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> TextAlign.Left
                    com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> TextAlign.Justify
                    com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> textAlign
                }
                val textAlign = blockTextAlign
                when (block) {
                    is ReadingBlock.Heading -> {
                        val size = when (block.level) {
                            1 -> (fontSizeSp + 7f).sp
                            2 -> (fontSizeSp + 4f).sp
                            else -> (fontSizeSp + 2f).sp
                        }
                        Text(
                            text = block.text,
                            fontFamily = VaelithDisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = size,
                            textAlign = textAlign,
                            color = c.foreground,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        )
                    }
                    is ReadingBlock.Callout -> {
                        val calloutAccent = when (block.kind) {
                            CalloutKind.NOTE -> c.primary
                            CalloutKind.TIP -> c.success
                            CalloutKind.IMPORTANT -> Color(0xFFF5C469)
                            CalloutKind.WARNING -> c.error
                            CalloutKind.QUOTE -> c.secondary
                        }
                        val calloutIcon = when (block.kind) {
                            CalloutKind.NOTE -> Icons.Rounded.Info
                            CalloutKind.TIP -> Icons.Rounded.Lightbulb
                            CalloutKind.IMPORTANT -> Icons.Rounded.AutoAwesome
                            CalloutKind.WARNING -> Icons.Rounded.WarningAmber
                            CalloutKind.QUOTE -> Icons.Rounded.FormatQuote
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = calloutAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, calloutAccent.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = calloutIcon,
                                        contentDescription = null,
                                        tint = calloutAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = block.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = calloutAccent,
                                    )
                                }
                                block.bodyLines.forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.foreground,
                                    )
                                }
                            }
                        }
                    }
                    is ReadingBlock.CodeBlock -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                if (block.language.isNotBlank()) {
                                    Text(
                                        text = block.language,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.primary,
                                        modifier = Modifier.padding(bottom = 4.dp),
                                    )
                                }
                                Text(
                                    text = block.code,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    color = c.foreground,
                                )
                            }
                        }
                    }
                    is ReadingBlock.Table -> {
                        val hScroll = androidx.compose.foundation.rememberScrollState()
                        val colWidth = if (block.headers.size <= 3) 140.dp else 112.dp
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(hScroll),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .background(c.surfaceTint.copy(alpha = 0.85f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    block.headers.forEach { header ->
                                        Text(
                                            text = header,
                                            fontFamily = VaelithBodyFont,
                                            fontSize = (fontSizeSp - 1.5f).coerceAtLeast(12f).sp,
                                            fontWeight = FontWeight.Bold,
                                            color = c.primary,
                                            modifier = Modifier.width(colWidth),
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = c.border)
                                block.rows.forEachIndexed { rowIdx, row ->
                                    Row(
                                        modifier = Modifier
                                            .background(if (rowIdx % 2 == 1) c.background.copy(alpha = 0.28f) else Color.Transparent)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        row.forEach { cell ->
                                            Text(
                                                text = cell.ifBlank { "—" },
                                                fontFamily = VaelithBodyFont,
                                                fontSize = (fontSizeSp - 2f).coerceAtLeast(12f).sp,
                                                color = if (cell.isBlank()) c.muted.copy(alpha = 0.6f) else c.foreground,
                                                modifier = Modifier.width(colWidth),
                                            )
                                        }
                                    }
                                    if (rowIdx < block.rows.lastIndex) {
                                        HorizontalDivider(thickness = 0.7.dp, color = c.border.copy(alpha = 0.55f))
                                    }
                                }
                            }
                        }
                    }
                    is ReadingBlock.Quote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surfaceElevated.copy(alpha = 0.45f))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(22.dp)
                                    .background(c.primary),
                            )
                            Text(
                                text = block.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic,
                                    textAlign = textAlign,
                                ),
                                color = c.muted,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    is ReadingBlock.ChecklistItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleChecklistLine(block.lineIndex) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Checkbox(
                                checked = block.checked,
                                onCheckedChange = { onToggleChecklistLine(block.lineIndex) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = c.success,
                                    uncheckedColor = c.muted,
                                ),
                            )
                            Text(
                                text = block.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                                ),
                                color = if (block.checked) c.muted else c.foreground,
                            )
                        }
                    }
                    is ReadingBlock.BulletItem -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("•", color = c.primary, fontWeight = FontWeight.Bold)
                                if (bionicReading) {
                                    Text(
                                        text = buildBionicAnnotatedString(block.text),
                                        fontFamily = VaelithBodyFont,
                                        fontSize = fontSizeSp.sp,
                                        color = c.foreground,
                                    )
                                } else {
                                    Text(
                                        text = block.text,
                                        fontFamily = VaelithBodyFont,
                                        fontSize = fontSizeSp.sp,
                                        color = c.foreground,
                                    )
                                }
                            }
                            WikiLinkPillsRow(text = block.text, onOpenWikiLink = onOpenWikiLink)
                        }
                    }
                    ReadingBlock.Divider -> {
                        HorizontalDivider(thickness = 1.dp, color = c.border)
                    }
                    is ReadingBlock.Paragraph -> {
                        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (bionicReading) {
                                Text(
                                    text = buildBionicAnnotatedString(block.text),
                                    fontFamily = VaelithBodyFont,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.65f).sp,
                                    textAlign = textAlign,
                                    color = c.foreground,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            } else {
                                Text(
                                    text = block.text,
                                    fontFamily = VaelithBodyFont,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp * 1.65f).sp,
                                    textAlign = textAlign,
                                    color = c.foreground,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            WikiLinkPillsRow(text = block.text, onOpenWikiLink = onOpenWikiLink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WikiLinkPillsRow(
    text: String,
    onOpenWikiLink: (String) -> Unit,
) {
    val links = remember(text) { MoriyumiKnowledgeEngine.extractWikiLinks(text) }
    if (links.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        links.forEach { ref ->
            VaelithIconPill(
                icon = Icons.Rounded.Link,
                label = ref.displayLabel,
                active = true,
                onClick = { onOpenWikiLink(ref.targetTitle) },
            )
        }
    }
}

@Composable
private fun LockedNoteGateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    actionIcon: ImageVector,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(28.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(c.surfaceTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = c.foreground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(20.dp))
            VaelithPrimaryButton(
                text = actionLabel,
                icon = actionIcon,
                onClick = onAction,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun EmptyNotesWorkspaceState(
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onDailyNote: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenBookCompiler: () -> Unit,
    onImportFile: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .padding(24.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(28.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                VaelithEmblemCanvas(size = 48.dp)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "استوديو الكتابة والمعرفة",
                style = MaterialTheme.typography.headlineSmall,
                color = c.foreground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "ابدأ ملاحظة نصية مشفّرة، قائمة مهام تفاعلية، أو اختر قالباً جاهزاً لتنظيم أفكارك.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VaelithPrimaryButton(
                    text = "ملاحظة جديدة",
                    icon = Icons.AutoMirrored.Rounded.NoteAdd,
                    onClick = onNewNote,
                    modifier = Modifier.weight(1f),
                )
                VaelithIconPill(
                    icon = Icons.Rounded.Checklist,
                    label = "قائمة مهام",
                    onClick = onNewChecklist,
                    modifier = Modifier.height(40.dp),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VaelithIconPill(
                    icon = Icons.Rounded.Today,
                    label = "ملاحظة اليوم",
                    onClick = onDailyNote,
                    modifier = Modifier.weight(1f),
                )
                VaelithIconPill(
                    icon = Icons.Rounded.AutoAwesome,
                    label = "قوالب جاهزة",
                    onClick = onOpenTemplates,
                    modifier = Modifier.weight(1f),
                )
                VaelithIconPill(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    label = "تجميع كتاب",
                    onClick = onOpenBookCompiler,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            VaelithIconPill(
                icon = Icons.Rounded.FileUpload,
                label = "فتح / استيراد ملف (PDF • Word • Markdown)",
                onClick = onImportFile,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// =============================================================================
// 3. Templates Picker Dialog & Quick Create Folder Dialog
// =============================================================================

@Composable
private fun TemplatesPickerDialog(
    visible: Boolean,
    hasActiveNote: Boolean,
    onDismiss: () -> Unit,
    onSelectTemplate: (template: NoteTemplate, insertIntoCurrent: Boolean) -> Unit,
) {
    if (!visible) return
    val c = VaelithDesktopTheme.colors
    val allTemplates = remember { MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<com.moryjin.moriyumi.core.data.TemplateCategory?>(null) }
    var selectedTemplateId by remember { mutableStateOf(allTemplates.firstOrNull()?.id) }

    val previewNow = remember { System.currentTimeMillis() }
    val previewDateKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(previewNow)) }
    val previewTimeLabel = remember { SimpleDateFormat("HH:mm", Locale.US).format(Date(previewNow)) }
    val previewDayAr = remember { currentArabicDayName(previewNow) }

    val visibleTemplates = remember(allTemplates, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        allTemplates.filter { tpl ->
            val matchCat = selectedCategory == null || tpl.category == selectedCategory
            val matchQ = q.isBlank() ||
                tpl.nameAr.contains(q, ignoreCase = true) ||
                tpl.subtitleAr.contains(q, ignoreCase = true) ||
                tpl.badge.contains(q, ignoreCase = true) ||
                tpl.category.labelAr.contains(q, ignoreCase = true) ||
                tpl.bodyTemplate.contains(q, ignoreCase = true)
            matchCat && matchQ
        }
    }

    val selectedTemplate = remember(visibleTemplates, selectedTemplateId) {
        visibleTemplates.firstOrNull { it.id == selectedTemplateId } ?: visibleTemplates.firstOrNull()
    }

    val previewBlocks = remember(selectedTemplate?.id, previewDateKey, previewDayAr) {
        val tpl = selectedTemplate ?: return@remember emptyList()
        val resolvedTitle = MoriyumiKnowledgeEngine.expandTemplate(
            template = tpl.defaultTitle,
            title = tpl.nameAr,
            dateKey = previewDateKey,
            timeLabel = previewTimeLabel,
            dayNameAr = previewDayAr,
        )
        val expanded = MoriyumiKnowledgeEngine.expandTemplate(
            template = tpl.bodyTemplate,
            title = resolvedTitle,
            dateKey = previewDateKey,
            timeLabel = previewTimeLabel,
            dayNameAr = previewDayAr,
        )
        MoriyumiKnowledgeEngine.parseReadingBlocks(expanded)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .widthIn(min = 520.dp, max = 880.dp)
                .fillMaxWidth(0.92f)
                .heightIn(min = 380.dp, max = 600.dp)
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = c.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "مكتبة قوالب فاليث (${allTemplates.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = c.foreground,
                            )
                            Text(
                                text = "5 مجالات متخصصة · معاينة فورية حيّة وإدراج مباشر أو ملاحظة جديدة",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إغلاق",
                            tint = c.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Search & 5-Domain Category Filter Rail
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "ابحث في 52 قالباً (رواية، كورنيل، PRD، يوتيوب، ميزانية...)",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(26.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = "مسح", tint = c.muted, modifier = Modifier.size(15.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val allActive = selectedCategory == null
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (allActive) c.primary.copy(alpha = 0.2f) else c.surface,
                            border = BorderStroke(1.dp, if (allActive) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedCategory = null },
                        ) {
                            Text(
                                text = "الكل (${allTemplates.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (allActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (allActive) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        com.moryjin.moriyumi.core.data.TemplateCategory.entries.forEach { cat ->
                            val active = selectedCategory == cat
                            val count = allTemplates.count { it.category == cat }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) c.primary.copy(alpha = 0.2f) else c.surface,
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedCategory = if (active) null else cat },
                            ) {
                                Text(
                                    text = "${cat.labelAr} ($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) c.primary else c.foreground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(thickness = 1.dp, color = c.border)

                // 2-Pane Split Body: Template List (Start) + Live Rendered Preview (End)
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    // Left/Start Pane: Filtered Template List
                    Box(modifier = Modifier.weight(0.44f).fillMaxHeight()) {
                        if (visibleTemplates.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text("لا توجد قوالب مطابقة", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("جرّب كلمة أخرى أو امسح عامل التصفية.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = { searchQuery = ""; selectedCategory = null },
                                    border = BorderStroke(1.dp, c.primary),
                                ) {
                                    Text("مسح البحث", color = c.primary)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(visibleTemplates, key = { it.id }) { tpl ->
                                    val isSelected = selectedTemplate?.id == tpl.id
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSelected) c.surfaceTint.copy(alpha = 0.72f) else c.surface,
                                        border = BorderStroke(1.dp, if (isSelected) c.primary else c.border),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedTemplateId = tpl.id },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = tpl.nameAr,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (isSelected) c.primary else c.foreground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = tpl.subtitleAr,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = c.muted,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = c.primary.copy(alpha = if (isSelected) 0.22f else 0.12f),
                                            ) {
                                                Text(
                                                    text = tpl.badge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.primary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    VerticalDivider(thickness = 1.dp, color = c.border)

                    // Right/End Pane: Live Expanded Rendered Preview + Action Bar
                    Column(modifier = Modifier.weight(0.56f).fillMaxHeight()) {
                        val activeTpl = selectedTemplate
                        if (activeTpl != null) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = activeTpl.nameAr,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = c.primary,
                                    )
                                    Surface(shape = RoundedCornerShape(6.dp), color = c.surfaceTint) {
                                        Text(
                                            text = activeTpl.category.labelAr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 0.8.dp, color = c.border.copy(alpha = 0.6f))
                                previewBlocks.forEach { block ->
                                    when (block) {
                                        is ReadingBlock.Heading -> Text(
                                            text = block.text,
                                            style = if (block.level == 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (block.level == 1) c.primary else c.foreground,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                        is ReadingBlock.Callout -> Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = c.primary.copy(alpha = 0.10f),
                                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(block.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = c.primary)
                                                block.bodyLines.forEach { ln ->
                                                    Text(ln, style = MaterialTheme.typography.bodySmall, color = c.foreground.copy(alpha = 0.9f))
                                                }
                                            }
                                        }
                                        is ReadingBlock.Table -> Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.border),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(modifier = Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState())) {
                                                Row(
                                                    modifier = Modifier
                                                        .background(c.surfaceTint.copy(alpha = 0.8f))
                                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                ) {
                                                    block.headers.forEach { h ->
                                                        Text(h, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = c.primary, modifier = Modifier.width(96.dp))
                                                    }
                                                }
                                                block.rows.take(5).forEach { r ->
                                                    HorizontalDivider(thickness = 0.6.dp, color = c.border.copy(alpha = 0.5f))
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    ) {
                                                        r.forEach { cell ->
                                                            Text(cell.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.width(96.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        is ReadingBlock.ChecklistItem -> Text(
                                            text = "☐ ${block.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.foreground,
                                        )
                                        is ReadingBlock.BulletItem -> Text(
                                            text = "• ${block.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.foreground.copy(alpha = 0.9f),
                                        )
                                        is ReadingBlock.Quote -> Text(
                                            text = "❝ ${block.text}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.muted,
                                        )
                                        is ReadingBlock.CodeBlock -> Text(
                                            text = block.code,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.primary,
                                        )
                                        ReadingBlock.Divider -> HorizontalDivider(thickness = 0.7.dp, color = c.border)
                                        is ReadingBlock.Paragraph -> Text(
                                            text = block.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.foreground.copy(alpha = 0.9f),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 1.dp, color = c.border)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = { onSelectTemplate(activeTpl, false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("إنشاء ملاحظة جديدة", fontWeight = FontWeight.Bold)
                                }
                                if (hasActiveNote) {
                                    OutlinedButton(
                                        onClick = { onSelectTemplate(activeTpl, true) },
                                        border = BorderStroke(1.dp, c.primary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("إدراج في الملاحظة الحالية", color = c.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickFolderDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onCreate: (name: String, colorHex: String) -> Unit,
) {
    if (!visible) return
    val c = VaelithDesktopTheme.colors
    var name by remember { mutableStateOf("") }
    var selectedHex by remember { mutableStateOf("#A78BFA") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .width(400.dp)
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(20.dp),
        ) {
            Text(
                text = "إنشاء مجلد جديد",
                style = MaterialTheme.typography.titleMedium,
                color = c.foreground,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("اسم المجلد") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.primary,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.foreground,
                    unfocusedTextColor = c.foreground,
                    cursorColor = c.primary,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteColorPalette.ALL.mapNotNull { it.hex }.forEach { hex ->
                    val color = parseHexColor(hex, c.primary)
                    val active = hex.equals(selectedHex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(if (active) 2.dp else 1.dp, if (active) c.foreground else Color.Transparent, CircleShape)
                            .clickable { selectedHex = hex },
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                VaelithPrimaryButton(
                    text = "إنشاء المجلد",
                    icon = Icons.Rounded.CreateNewFolder,
                    enabled = name.isNotBlank(),
                    onClick = { onCreate(name.trim(), selectedHex) },
                )
            }
        }
    }
}

private fun currentArabicDayName(timeMs: Long): String {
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
