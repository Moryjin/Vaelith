package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spellcheck
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.moryjin.moriyumi.ChecklistLineItem
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiPdfEngine
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.AudioMarkerParser
import com.moryjin.moriyumi.core.data.BacklinkMatch
import com.moryjin.moriyumi.core.data.CalloutKind
import com.moryjin.moriyumi.core.data.ChecklistEngine
import com.moryjin.moriyumi.core.data.DocumentSection
import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.MoriyumiMarkdownVaultEngine
import com.moryjin.moriyumi.core.data.NoteTextPowerEngine
import com.moryjin.moriyumi.core.data.OutlineHeading
import com.moryjin.moriyumi.core.data.ReadingBlock
import com.moryjin.moriyumi.core.data.SolarWorldKeplerEngine
import com.moryjin.moriyumi.core.data.UnlinkedMentionMatch
import com.moryjin.moriyumi.core.data.VaelithProofreadingEngine
import com.moryjin.moriyumi.core.data.WikiLinkRef
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.CounterUnitMode
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.VaelithLanguage
import com.moryjin.moriyumi.core.model.WritingFontFamily
import com.moryjin.moriyumi.core.model.WritingLineSpacing
import com.moryjin.moriyumi.core.model.WritingPaperTint
import com.moryjin.moriyumi.core.model.WritingTextAlign
import com.moryjin.moriyumi.core.model.AudioTimestampMarker
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteColorPalette
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.model.estimateReadingTimeMinutes
import com.moryjin.moriyumi.core.model.formatTimeSpent
import com.moryjin.moriyumi.core.ui.components.AnimatedFolderChevron
import com.moryjin.moriyumi.core.ui.components.AtelierAmbientOrbBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierDotBackdrop
import com.moryjin.moriyumi.core.ui.components.MoriGlassBackdrop
import com.moryjin.moriyumi.core.ui.components.MoriGlassSurface
import com.moryjin.moriyumi.core.ui.components.AtelierEmptyState
import com.moryjin.moriyumi.core.ui.components.AtelierSearchBar
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.components.RollingOdometerText
import com.moryjin.moriyumi.core.ui.components.StaggeredReveal
import com.moryjin.moriyumi.core.ui.components.SwipeableNoteActionRow
import com.moryjin.moriyumi.core.ui.components.VaelithFastScrubberMath
import com.moryjin.moriyumi.core.ui.components.VaelithFastScrubberOverlay
import com.moryjin.moriyumi.core.ui.components.VaelithLazyListFastScrubber
import com.moryjin.moriyumi.core.ui.components.VaelithScrollStateFastScrubber
import com.moryjin.moriyumi.core.ui.components.rememberVaelithSmoothFlingBehavior
import com.moryjin.moriyumi.core.ui.components.tactilePressScale
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private data class EditorAsyncIndex(
    val wordCount: Int = 0,
    val readingMins: Int = 1,
    val outgoingLinks: List<WikiLinkRef> = emptyList(),
    val inlineTags: List<String> = emptyList(),
    val outline: List<OutlineHeading> = emptyList(),
    val readingBlocks: List<ReadingBlock> = emptyList(),
    val checklistItems: List<ChecklistLineItem> = emptyList(),
    val audioMarkers: List<AudioTimestampMarker> = emptyList(),
    val resolvedReadingText: String = "",
)

private const val MASSIVE_TEXT_THRESHOLD_CHARS = 18_000

/**
 * Moriyumi v4.0 Pure-Canvas Massive-Text Editor:
 * - ZERO Title box inside the open note (opens straight onto pure content!)
 * - Quiet optional Rename Dialog inside collapsible Properties Bar
 * - Adaptive Massive-Text Engine (supports 100,000+ words via Native Android EditText + Smart Sectioned Mode)
 * - Virtualized LazyColumn Reading View with real Scroll-to-Heading Outline Jump & Reading Progress Bar
 * - Off-Main-Thread Debounced Indexing (Dispatchers.Default)
 * - In-Note Find & Replace + 50-Step Undo / Redo
 * - Full Offline Export (.docx Word RTL, .pdf Arabic RTL, .md) & Native PDF Attachment Viewer
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun NoteEditorScreen(
    noteId: String,
    vm: MoriyumiViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenFocusTimer: () -> Unit = {},
    onOpenSoundscapes: () -> Unit = {},
    enableSharedTransitions: Boolean = true,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val settings by vm.settings.collectAsStateWithLifecycle()
    val focusSession by vm.focusSession.collectAsStateWithLifecycle()
    val allSummaries by vm.activeSummaries.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val vaultTags by vm.tags.collectAsStateWithLifecycle()
    val snapshots by vm.observeSnapshots(noteId).collectAsStateWithLifecycle(initialValue = emptyList())

    var loadedNote by remember(noteId) { mutableStateOf<NoteItem?>(null) }
    var title by remember(noteId) { mutableStateOf("") }
    var bodyField by remember(noteId) { mutableStateOf(TextFieldValue("")) }
    var externalEditVersion by remember(noteId) { mutableIntStateOf(0) }
    var folderId by remember(noteId) { mutableStateOf<String?>(null) }
    var isPinned by remember(noteId) { mutableStateOf(false) }
    var isFavorite by remember(noteId) { mutableStateOf(false) }
    var attachments by remember(noteId) { mutableStateOf<List<NoteAttachment>>(emptyList()) }
    var noteKind by remember(noteId) { mutableStateOf(NoteKind.TEXT) }
    var checklistItems by remember(noteId) { mutableStateOf<List<ChecklistItem>>(emptyList()) }
    var initialWordCount by remember(noteId) { mutableIntStateOf(0) }
    // H4: Track elapsed seconds in a non-state holder so the 1s timer never recomposes the entire editor!
    val elapsedSecHolder = remember(noteId) { LongArray(1) }
    var hasUnsavedChanges by remember(noteId) { mutableStateOf(false) }
    var autoSavedOnce by remember(noteId) { mutableStateOf(false) }

    // Moriyumi v7.0 «رين» (Ren) Editor Power States
    val customPlanets by vm.customPlanets.collectAsStateWithLifecycle()
    val solarPlanets = remember(customPlanets) { DefaultSolarSystem.mergeWithCustom(customPlanets) }
    val activeAmbientSound by vm.ambientSounds.activePreset.collectAsStateWithLifecycle()
    val playingAudioUri by vm.voiceRecorder.playingUri.collectAsStateWithLifecycle()
    var pendingDeleteAttachment by remember(noteId) { mutableStateOf<NoteAttachment?>(null) }
    var viewingImageLightbox by remember(noteId) { mutableStateOf<NoteAttachment?>(null) }
    var showBookCompiler by remember(noteId) { mutableStateOf(false) }
    var showPowerProperties by remember(noteId) { mutableStateOf(false) }
    var showQuoteCardStudio by remember(noteId) { mutableStateOf(false) }
    var showNeonPowerSheet by remember(noteId) { mutableStateOf(false) }
    var showTableBuilder by remember(noteId) { mutableStateOf(false) }
    var showProofreadDialog by remember(noteId) { mutableStateOf(false) }
    var showPageStyleDialog by remember(noteId) { mutableStateOf(false) }
    var showDocStatsDialog by remember(noteId) { mutableStateOf(false) }
    var showAutoToc by remember(noteId) { mutableStateOf(false) }
    val bionicReadingEnabled = settings.bionicReadingEnabled
    var isSecretUnlockedInSession by remember(noteId) { mutableStateOf(false) }
    val secretSessionEpoch by vm.secretSessionEpoch.collectAsState()
    val viewingUnlockedSecret = loadedNote?.isSecretLocked == true && isSecretUnlockedInSession
    DisposableEffect(viewingUnlockedSecret) {
        if (viewingUnlockedSecret) vm.acquireSensitiveScreenFlag()
        onDispose {
            if (viewingUnlockedSecret) vm.releaseSensitiveScreenFlag()
        }
    }
    var secretUnlockPin by remember(noteId) { mutableStateOf("") }
    var secretUnlockError by remember(noteId) { mutableStateOf<String?>(null) }
    var secretUnlockBusy by remember(noteId) { mutableStateOf(false) }
    var timeCapsuleEarlyOpened by remember(noteId) { mutableStateOf(false) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, tr("يرجى تفعيل إذن الإشعارات ليتمكن فاليث من عرض التذكيرات"), Toast.LENGTH_LONG).show()
        }
    }
    var viewingPdfInitialPage by remember(noteId) { mutableStateOf<Int?>(null) }

    // 50-step Undo / Redo History
    val undoStack = remember(noteId) { mutableStateListOf<String>() }
    val redoStack = remember(noteId) { mutableStateListOf<String>() }
    var lastRecordedUndoText by remember(noteId) { mutableStateOf("") }

    // Massive-text Smart Sectioned Editor state (decoupled from per-keystroke 200k join/split!)
    var useSectionedMode by remember(noteId) { mutableStateOf(false) }
    var activeSectionIndex by remember(noteId) { mutableIntStateOf(0) }
    var sections by remember(noteId) { mutableStateOf<List<DocumentSection>>(emptyList()) }
    var activeSectionDraft by remember(noteId) { mutableStateOf("") }
    var activeSectionDirty by remember(noteId) { mutableStateOf(false) }
    var massiveEditTextRef by remember { mutableStateOf<EditText?>(null) }

    val speechToTextLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val rawSpoken = matches?.firstOrNull()?.trim().orEmpty()
            val spoken = runCatching {
                com.moryjin.moriyumi.core.data.VoicePunctuationProcessor.process(rawSpoken)
            }.getOrDefault(rawSpoken)
            if (spoken.isNotEmpty()) {
                if (useSectionedMode && sections.isNotEmpty()) {
                    val prefix = if (activeSectionDraft.isNotEmpty() && !activeSectionDraft.last().isWhitespace()) " " else ""
                    activeSectionDraft += prefix + spoken
                    activeSectionDirty = true
                    hasUnsavedChanges = true
                } else {
                    val cur = bodyField.text
                    val nativeEt = if (cur.length >= MASSIVE_TEXT_THRESHOLD_CHARS) massiveEditTextRef else null
                    val rawStart = nativeEt?.selectionStart?.takeIf { it >= 0 } ?: bodyField.selection.start
                    val rawEnd = nativeEt?.selectionEnd?.takeIf { it >= 0 } ?: bodyField.selection.end
                    val pos = minOf(rawStart, rawEnd).coerceIn(0, cur.length)
                    val endPos = maxOf(rawStart, rawEnd).coerceIn(pos, cur.length)
                    val needsLeadSpace = pos > 0 && !cur[pos - 1].isWhitespace()
                    val needsTrailSpace = endPos < cur.length && !cur[endPos].isWhitespace()
                    val snippet = (if (needsLeadSpace) " " else "") + spoken + (if (needsTrailSpace) " " else "")
                    if (undoStack.size >= 50) undoStack.removeAt(0)
                    undoStack.add(cur)
                    redoStack.clear()
                    val nextText = cur.substring(0, pos) + snippet + cur.substring(endPos)
                    lastRecordedUndoText = nextText
                    bodyField = TextFieldValue(nextText, TextRange(pos + snippet.length))
                    externalEditVersion += 1
                    hasUnsavedChanges = true
                }
                Toast.makeText(context, tr("تم تحويل الصوت إلى نص وإدراجه في الملاحظة"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    var backlinksState by remember(noteId) { mutableStateOf<List<BacklinkMatch>>(emptyList()) }
    var unlinkedMentionsState by remember(noteId) { mutableStateOf<List<UnlinkedMentionMatch>>(emptyList()) }

    // In-Note Find & Replace state
    var showFindReplace by remember(noteId) { mutableStateOf(false) }
    var findQuery by remember(noteId) { mutableStateOf("") }
    var replaceQuery by remember(noteId) { mutableStateOf("") }
    var currentMatchIdx by remember(noteId) { mutableIntStateOf(0) }

    var isReadingMode by remember(noteId) { mutableStateOf(false) }
    var isZenMode by remember(noteId) { mutableStateOf(false) }
    var showTopToolbar by remember(noteId) { mutableStateOf(true) }
    var showProperties by remember(noteId) { mutableStateOf(false) }
    var showBacklinksExpanded by remember(noteId) { mutableStateOf(false) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showLocalGraphSheet by remember { mutableStateOf(false) }
    var showSnapshotsSheet by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showFolderSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var viewingPdfAttachment by remember { mutableStateOf<NoteAttachment?>(null) }

    var isRecording by remember { mutableStateOf(false) }
    val isSpeaking by vm.ttsEngine.isSpeaking.collectAsStateWithLifecycle()
    var pendingScrollToHeading by remember(noteId) { mutableStateOf<String?>(null) }

    val readingListState = rememberLazyListState()
    val editScrollState = rememberScrollState()
    val smoothFling = rememberVaelithSmoothFlingBehavior()
    var massiveScrollFraction by remember { mutableStateOf(0f) }
    var massiveIsScrollable by remember { mutableStateOf(false) }
    var massiveScrollPing by remember { mutableStateOf(0) }

    var isTrashedOut by remember(noteId) { mutableStateOf(false) }
    var noteLoadFinished by remember(noteId) { mutableStateOf(false) }
    val bodyFocusRequester = remember(noteId) { FocusRequester() }
    var paragraphAlignments by remember(noteId) {
        mutableStateOf<Map<Int, WritingTextAlign>>(emptyMap())
    }

    val externalMutations by vm.externallyMutatedNoteIds.collectAsState()

    LaunchedEffect(noteId) {
        noteLoadFinished = false
        val n = vm.loadNoteById(noteId)
        if (n != null && !n.isTrashed) {
            vm.openTab(noteId)
            loadedNote = n
            title = n.title
            val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(n.content)
            bodyField = TextFieldValue(decoded.text, selection = TextRange(0))
            paragraphAlignments = decoded.alignments
            externalEditVersion += 1
            lastRecordedUndoText = decoded.text
            folderId = n.folderId
            isPinned = n.isPinned
            isFavorite = n.isFavorite
            attachments = n.attachments
            noteKind = n.noteKind
            checklistItems = n.checklistItems
            initialWordCount = n.wordCount
            elapsedSecHolder[0] = n.timeSpentSec
            useSectionedMode = decoded.text.length >= MASSIVE_TEXT_THRESHOLD_CHARS
        } else {
            loadedNote = null
        }
        noteLoadFinished = true
    }

    // Reload fresh note content if Vault-Wide Find & Replace mutated this open note (e.g. tablet split-view)
    LaunchedEffect(externalMutations) {
        val (ts, ids) = externalMutations
        if (ts > 0L && noteId in ids) {
            val fresh = vm.loadNoteById(noteId)
            if (fresh != null && !fresh.isTrashed) {
                val decoded = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.decode(fresh.content)
                if (decoded.text != bodyField.text || decoded.alignments != paragraphAlignments) {
                    loadedNote = fresh
                    bodyField = TextFieldValue(decoded.text, selection = TextRange(0))
                    paragraphAlignments = decoded.alignments
                    externalEditVersion += 1
                    lastRecordedUndoText = decoded.text
                }
            }
        }
    }

    // Track focused writing seconds without triggering Compose recomposition every 1s
    LaunchedEffect(noteId) {
        while (true) {
            delay(1_000L)
            elapsedSecHolder[0] += 1L
        }
    }

    // H4: Split massive documents off the Main thread only when loaded, mode toggled, or externally mutated
    LaunchedEffect(noteId, useSectionedMode, externalEditVersion) {
        if (useSectionedMode && bodyField.text.length >= 4_000) {
            val snapshot = bodyField.text
            val split = withContext(Dispatchers.Default) {
                MoriyumiMarkdownVaultEngine.splitIntoSections(snapshot, maxCharsPerSection = 8_000)
            }
            sections = split
            val clampedIdx = activeSectionIndex.coerceIn(0, (split.lastIndex).coerceAtLeast(0))
            activeSectionIndex = clampedIdx
            activeSectionDraft = split.getOrNull(clampedIdx)?.content.orEmpty()
            activeSectionDirty = false
        } else {
            sections = emptyList()
            activeSectionDirty = false
        }
    }

    fun flushActiveSectionToBody(): String {
        if (!useSectionedMode || !activeSectionDirty || sections.isEmpty()) return bodyField.text
        val idx = activeSectionIndex.coerceIn(0, sections.lastIndex)
        val updated = sections.toMutableList()
        updated[idx] = updated[idx].copy(content = activeSectionDraft)
        sections = updated
        activeSectionDirty = false
        val joined = MoriyumiMarkdownVaultEngine.joinSections(updated)
        bodyField = TextFieldValue(joined)
        return joined
    }

    // Debounced flush of active section draft (never joins 200k text on individual keystrokes)
    LaunchedEffect(activeSectionDraft, activeSectionDirty) {
        if (useSectionedMode && activeSectionDirty && sections.isNotEmpty()) {
            hasUnsavedChanges = true
            delay(500L)
            flushActiveSectionToBody()
        }
    }

    // Record Undo checkpoints gracefully after brief typing pauses
    LaunchedEffect(bodyField.text) {
        val cur = bodyField.text
        if (cur != lastRecordedUndoText && loadedNote != null) {
            delay(700L)
            if (cur != lastRecordedUndoText) {
                if (undoStack.size >= 50) undoStack.removeAt(0)
                undoStack.add(lastRecordedUndoText)
                redoStack.clear()
                lastRecordedUndoText = cur
            }
        }
    }

    fun applyTextMutation(newText: String, cursorPos: Int = newText.length) {
        val currentBody = flushActiveSectionToBody()
        if (newText != currentBody) {
            if (undoStack.size >= 50) undoStack.removeAt(0)
            undoStack.add(currentBody)
            redoStack.clear()
            lastRecordedUndoText = newText
            if (paragraphAlignments.isNotEmpty()) {
                paragraphAlignments = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                    oldText = currentBody,
                    newText = newText,
                    oldAlignments = paragraphAlignments,
                )
            }
            bodyField = TextFieldValue(newText, TextRange(cursorPos.coerceIn(0, newText.length)))
            externalEditVersion += 1
        }
    }

    fun isDirtyNow(): Boolean = hasUnsavedChanges || activeSectionDirty

    fun buildNoteForPersist(): NoteItem? {
        if (isTrashedOut) return null
        val base = loadedNote ?: return null
        // SEC-03: Never overwrite encrypted secret note payload while locked or unverified!
        if (base.isSecretLocked && (!isSecretUnlockedInSession || base.isLockedContentUnavailable)) return null
        // Never overwrite or snapshot a sealed Time Capsule before its unlock time
        val unlockAt = base.timeCapsuleUnlockAtMs
        if (unlockAt != null && unlockAt > System.currentTimeMillis() && !timeCapsuleEarlyOpened) return null
        val cleanContentText = flushActiveSectionToBody()
        val encodedContent = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(
            cleanText = cleanContentText,
            alignments = paragraphAlignments,
        )
        return base.copy(
            title = title,
            content = encodedContent,
            folderId = folderId,
            isPinned = isPinned,
            isFavorite = isFavorite,
            attachments = attachments,
            noteKind = noteKind,
            checklistItems = checklistItems,
            timeSpentSec = elapsedSecHolder[0],
        )
    }

    fun persistCurrent(recordVersionSnapshot: Boolean = false) {
        val base = loadedNote ?: return
        val next = buildNoteForPersist() ?: return
        loadedNote = next
        vm.saveNoteWithGamification(next, initialWordCount)
        if (!base.isSecretLocked && (next.content.contains("::") || base.content.contains("::"))) {
            vm.syncFlashcardsForNote(noteId, next.content)
        }
        initialWordCount = next.wordCount
        hasUnsavedChanges = false
        autoSavedOnce = true
        if (recordVersionSnapshot && !base.isSecretLocked) {
            vm.recordSnapshot(noteId, title, next.content)
        }
    }

    suspend fun persistCurrentAndAwait(recordVersionSnapshot: Boolean = false) {
        val base = loadedNote ?: return
        val next = buildNoteForPersist() ?: return
        loadedNote = next
        vm.saveNoteAndFlush(next, initialWordCount)
        if (!base.isSecretLocked && (next.content.contains("::") || base.content.contains("::"))) {
            vm.syncFlashcardsForNote(noteId, next.content)
        }
        initialWordCount = next.wordCount
        hasUnsavedChanges = false
        autoSavedOnce = true
        if (recordVersionSnapshot && !base.isSecretLocked) {
            vm.recordSnapshot(noteId, title, next.content)
        }
    }

    // Layer 1: Fast 500ms debounced auto-save after any typing, paragraph alignment, or metadata edit
    LaunchedEffect(title, bodyField.text, paragraphAlignments, folderId, isPinned, isFavorite, attachments, noteKind, checklistItems) {
        val base = loadedNote ?: return@LaunchedEffect
        val encodedNow = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(
            cleanText = bodyField.text,
            alignments = paragraphAlignments,
        )
        val dirty = title != base.title ||
            encodedNow != base.content ||
            folderId != base.folderId ||
            isPinned != base.isPinned ||
            isFavorite != base.isFavorite ||
            attachments != base.attachments ||
            noteKind != base.noteKind ||
            checklistItems != base.checklistItems
        if (dirty) {
            hasUnsavedChanges = true
            delay(500L)
            persistCurrent()
        }
    }

    // Layer 2: Continuous-typing 15s safety flush (even if writer never pauses)
    LaunchedEffect(noteId) {
        while (true) {
            delay(15_000L)
            if (loadedNote != null && isDirtyNow()) {
                persistCurrent()
            }
        }
    }

    // Layer 3: Immediate auto-save flush when app moves to background / screen turns off
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, noteId) {
        vm.registerPreLockFlushHandler {
            if (!isTrashedOut && loadedNote != null && isDirtyNow()) {
                persistCurrent()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (loadedNote != null && isDirtyNow()) {
                    persistCurrent()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            vm.registerPreLockFlushHandler(null)
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isTrashedOut && (isDirtyNow() || autoSavedOnce)) {
                persistCurrent(recordVersionSnapshot = true)
            }
            if (isSpeaking) vm.ttsEngine.stop()
            if (isRecording) {
                // Clean up in-progress voice recording so no orphaned .m4a file leaks on disk
                val stopped = vm.voiceRecorder.stopRecording().getOrNull()
                if (stopped != null) {
                    runCatching { java.io.File(stopped.filePath).delete() }
                }
            }
        }
    }

    fun buildExportBodyWithChecklists(baseText: String): String {
        val combinedClean = buildString {
            if (baseText.isNotBlank()) append(baseText.trim())
            if (checklistItems.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                checklistItems.forEach { item ->
                    append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append('\n')
                }
            }
        }.trim()
        return com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(combinedClean, paragraphAlignments)
    }

    // Export Launchers: Arabic RTL PDF, Microsoft Word (.docx), and Markdown (.md)
    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportText = buildExportBodyWithChecklists(flushActiveSectionToBody())
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    MoriyumiPdfEngine.exportArabicRtlPdf(title, exportText, out)
                } ?: error(tr("تعذر إنشاء ملف PDF"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (result.isSuccess) tr("تم تصدير الملاحظة بصيغة PDF بنجاح") else trf("تعذر التصدير: %1\$s", result.exceptionOrNull()?.message),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val docxExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportText = flushActiveSectionToBody()
        val exportChecks = checklistItems
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    MoriyumiDocxEngine.exportDocx(deriveDisplayTitle(title, exportText), exportText, out, exportChecks)
                } ?: error(tr("تعذر إنشاء ملف Word"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (result.isSuccess) tr("تم تصدير مستند Word (.docx) بنجاح!") else trf("تعذر التصدير: %1\$s", result.exceptionOrNull()?.message),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    var showExportSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAudioPermissionRationale by remember { mutableStateOf(false) }

    // SEC-03 / B5-01: When activeDek is wiped (app backgrounded/locked), immediately close ALL open
    // editor modals/sheets, scrub plaintext memory buffers, and stop TTS/audio so nothing leaks over the lock gate.
    LaunchedEffect(secretSessionEpoch) {
        if (secretSessionEpoch > 0L) {
            isSecretUnlockedInSession = false
            if (loadedNote?.isSecretLocked == true) {
                showNeonPowerSheet = false
                showExportSheet = false
                showQuoteCardStudio = false
                showProofreadDialog = false
                showOutlineSheet = false
                showAutoToc = false
                showDocStatsDialog = false
                showSnapshotsSheet = false
                showPowerProperties = false
                showRenameDialog = false
                showDeleteConfirm = false
                showTableBuilder = false
                showLocalGraphSheet = false
                showBookCompiler = false
                showTemplatesDialog = false
                showFolderSheet = false
                showPageStyleDialog = false
                viewingImageLightbox = null
                viewingPdfAttachment = null
                viewingPdfInitialPage = null
                pendingDeleteAttachment = null
                showFindReplace = false
                findQuery = ""
                replaceQuery = ""

                title = ""
                bodyField = TextFieldValue("")
                paragraphAlignments = emptyMap()
                externalEditVersion += 1
                activeSectionDraft = ""
                sections = emptyList()
                activeSectionDirty = false
                undoStack.clear()
                redoStack.clear()
                lastRecordedUndoText = ""
                attachments = emptyList()
                checklistItems = emptyList()
                hasUnsavedChanges = false

                vm.ttsEngine.stop()
                vm.voiceRecorder.stopPlayback()
                if (isRecording) {
                    isRecording = false
                    val stopped = vm.voiceRecorder.stopRecording().getOrNull()
                    if (stopped != null) {
                        runCatching { java.io.File(stopped.filePath).delete() }
                    }
                }
            }
        }
    }

    val txtExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportText = buildExportBodyWithChecklists(flushActiveSectionToBody())
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val txt = MoriyumiNoteTools.exportPlainText(deriveDisplayTitle(title, exportText), exportText)
                context.contentResolver.openOutputStream(uri)?.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
                    ?: error(tr("تعذر إنشاء ملف TXT"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (result.isSuccess) tr("تم استخراج الملاحظة بصيغة TXT بنجاح!") else trf("تعذر التصدير: %1\$s", result.exceptionOrNull()?.message),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val mdExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val exportText = flushActiveSectionToBody()
        val exportChecks = checklistItems
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val md = MoriyumiMarkdownVaultEngine.exportMarkdownWithFrontmatter(title, exportText, exportChecks)
                context.contentResolver.openOutputStream(uri)?.use { it.write(md.toByteArray(Charsets.UTF_8)) }
                    ?: error(tr("تعذر إنشاء ملف Markdown"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (result.isSuccess) tr("تم حفظ ملف Markdown (.md) بنجاح!") else trf("تعذر التصدير: %1\$s", result.exceptionOrNull()?.message),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun resolveUriDisplayName(uri: android.net.Uri, fallback: String): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    val attachFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = resolveUriDisplayName(uri, tr("مرفق"))
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        val lowerName = name.lowercase(Locale.ROOT)
        val isImageExt = lowerName.endsWith(".png") || lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") ||
            lowerName.endsWith(".webp") || lowerName.endsWith(".gif") || lowerName.endsWith(".bmp") || lowerName.endsWith(".heic")
        val type = when {
            mime.contains("pdf", true) || lowerName.endsWith(".pdf") -> AttachmentType.PDF
            mime.contains("wordprocessingml", true) || lowerName.endsWith(".docx") -> AttachmentType.DOCX
            lowerName.endsWith(".md") -> AttachmentType.MARKDOWN
            mime.startsWith("audio/", true) || lowerName.endsWith(".mp3") || lowerName.endsWith(".m4a") || lowerName.endsWith(".ogg") || lowerName.endsWith(".wav") -> AttachmentType.AUDIO
            mime.startsWith("image/", true) || isImageExt -> AttachmentType.IMAGE
            else -> AttachmentType.MARKDOWN
        }
        val added = NoteAttachment(
            id = "att-${UUID.randomUUID()}",
            type = type,
            name = name,
            uri = uri.toString(),
        )
        attachments = attachments + added
        Toast.makeText(context, trf("تم إرفاق %1\$s", name), Toast.LENGTH_SHORT).show()
        if (type == AttachmentType.PDF) {
            viewingPdfInitialPage = null
            viewingPdfAttachment = added
        }
    }

    val attachPdfBookLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val name = resolveUriDisplayName(uri, tr("كتاب PDF"))
        val added = NoteAttachment(
            id = "pdf-${UUID.randomUUID()}",
            type = AttachmentType.PDF,
            name = name,
            uri = uri.toString(),
        )
        attachments = attachments + added
        Toast.makeText(context, trf("تم إرفاق %1\$s", name), Toast.LENGTH_SHORT).show()
        viewingPdfInitialPage = null
        viewingPdfAttachment = added
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val started = vm.voiceRecorder.startRecording()
            if (started.isSuccess) {
                isRecording = true
            } else {
                Toast.makeText(context, started.exceptionOrNull()?.message ?: tr("تعذر بدء التسجيل الصوتي"), Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, tr("يرجى منح إذن الميكروفون لتسجيل الملاحظات الصوتية"), Toast.LENGTH_SHORT).show()
        }
    }

    // Off-Main-Thread Debounced Indexing to keep main-thread work off the typing path
    var asyncIndex by remember(noteId) { mutableStateOf(EditorAsyncIndex()) }
    LaunchedEffect(bodyField.text, paragraphAlignments, title, isReadingMode) {
        val textSnapshot = bodyField.text
        val alignSnapshot = paragraphAlignments
        val readingModeNow = isReadingMode
        if (textSnapshot.length > 4_000) delay(280L)
        val resolvedReading = if (readingModeNow && textSnapshot.contains("![[")) {
            vm.resolveTransclusionsForReading(textSnapshot, rootTitle = title)
        } else {
            textSnapshot
        }
        val readingSource = if (readingModeNow && alignSnapshot.isNotEmpty() && resolvedReading == textSnapshot) {
            com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.encode(resolvedReading, alignSnapshot)
        } else {
            resolvedReading
        }
        val computed = withContext(Dispatchers.Default) {
            val wc = countWords(textSnapshot)
            val mins = estimateReadingTimeMinutes(textSnapshot)
            val links = if (textSnapshot.contains("[[")) MoriyumiKnowledgeEngine.extractWikiLinks(textSnapshot) else emptyList()
            val tags = if (textSnapshot.contains("#")) MoriyumiKnowledgeEngine.extractInlineTags(textSnapshot) else emptyList()
            val outlineList = if (textSnapshot.contains("#")) MoriyumiKnowledgeEngine.extractOutline(textSnapshot) else emptyList()
            val blocks = if (readingModeNow) MoriyumiKnowledgeEngine.parseReadingBlocks(readingSource) else emptyList()
            val checks = if (textSnapshot.contains("[ ]") || textSnapshot.contains("[x]", true)) {
                MoriyumiNoteTools.parseChecklistItems(textSnapshot)
            } else emptyList()
            val markers = if (textSnapshot.contains("[⏱")) AudioMarkerParser.extractMarkers(textSnapshot) else emptyList()
            EditorAsyncIndex(wc, mins, links, tags, outlineList, blocks, checks, markers, resolvedReading)
        }
        asyncIndex = computed
    }

    // H4: Compute backlinks & unlinked mentions lazily on Dispatchers.IO only when expanded
    LaunchedEffect(noteId, title, showBacklinksExpanded) {
        if (!showBacklinksExpanded) return@LaunchedEffect
        val displayTitle = deriveDisplayTitle(title, bodyField.text.take(240))
        val (back, unlinked) = vm.computeEditorBacklinks(noteId, displayTitle)
        backlinksState = back
        unlinkedMentionsState = unlinked
    }

    // Find matches off main thread
    var findMatchIndices by remember(noteId) { mutableStateOf<List<Int>>(emptyList()) }
    LaunchedEffect(findQuery, bodyField.text, showFindReplace) {
        if (!showFindReplace || findQuery.isBlank()) {
            findMatchIndices = emptyList()
            currentMatchIdx = 0
            return@LaunchedEffect
        }
        val textSnap = bodyField.text
        val qSnap = findQuery
        val matches = withContext(Dispatchers.Default) {
            val found = mutableListOf<Int>()
            var pos = 0
            while (pos < textSnap.length && found.size < 2000) {
                val idx = textSnap.indexOf(qSnap, pos, ignoreCase = true)
                if (idx < 0) break
                found.add(idx)
                pos = idx + qSnap.length.coerceAtLeast(1)
            }
            found
        }
        findMatchIndices = matches
        if (currentMatchIdx >= matches.size) currentMatchIdx = 0
    }

    // Massive-text flag
    val isMassiveText = bodyField.text.length >= MASSIVE_TEXT_THRESHOLD_CHARS

    // Live [[ Autocomplete state
    val activeWikiQuery = remember(bodyField, isReadingMode, useSectionedMode) {
        if (!isReadingMode && !useSectionedMode) {
            MoriyumiKnowledgeEngine.detectActiveWikiQuery(bodyField.text, bodyField.selection.start)
        } else {
            null
        }
    }
    val wikiSuggestions = remember(activeWikiQuery, allSummaries, noteId) {
        val q = activeWikiQuery ?: return@remember emptyList()
        val nowMs = System.currentTimeMillis()
        allSummaries.filter {
            it.id != noteId &&
                !it.isSecretLocked &&
                (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                deriveDisplayTitle(it.title, it.excerpt).isNotBlank() &&
                (q.query.isBlank() || deriveDisplayTitle(it.title, it.excerpt).contains(q.query, ignoreCase = true))
        }.take(6)
    }

    val openTabNotes = remember(settings.openTabIds, allSummaries) {
        val byId = allSummaries.associateBy { it.id }
        settings.openTabIds.mapNotNull { byId[it] }
    }

    val existingTitlesLower = remember(allSummaries) {
        val nowMs = System.currentTimeMillis()
        allSummaries.asSequence()
            .filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
            .map { deriveDisplayTitle(it.title, it.excerpt).trim().lowercase() }
            .filter { it.isNotBlank() }
            .toHashSet()
    }

    val readingScrollProgress by remember {
        derivedStateOf {
            val total = asyncIndex.readingBlocks.size.coerceAtLeast(1)
            val first = readingListState.firstVisibleItemIndex
            ((first + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
    }

    // Scroll Reading Mode to any heading selected from Outline or Auto TOC once readingBlocks finish parsing
    LaunchedEffect(isReadingMode, asyncIndex.readingBlocks, pendingScrollToHeading) {
        val target = pendingScrollToHeading ?: return@LaunchedEffect
        if (!isReadingMode || asyncIndex.readingBlocks.isEmpty()) return@LaunchedEffect
        val blockIdx = asyncIndex.readingBlocks.indexOfFirst { block ->
            block is ReadingBlock.Heading && block.text.trim().equals(target.trim(), ignoreCase = true)
        }
        if (blockIdx >= 0) {
            val headerOffset = 1 + (if (noteKind == NoteKind.CHECKLIST && checklistItems.isNotEmpty()) 1 else 0)
            readingListState.animateScrollToItem(blockIdx + headerOffset)
            pendingScrollToHeading = null
        }
    }

    fun insertAtCursor(snippet: String) {
        if (useSectionedMode && sections.isNotEmpty()) {
            activeSectionDraft = if (activeSectionDraft.isEmpty()) snippet else activeSectionDraft + snippet
            activeSectionDirty = true
            hasUnsavedChanges = true
            return
        }
        val txt = bodyField.text
        val nativeEt = if (isMassiveText) massiveEditTextRef else null
        val rawStart = nativeEt?.selectionStart?.takeIf { it >= 0 } ?: bodyField.selection.start
        val rawEnd = nativeEt?.selectionEnd?.takeIf { it >= 0 } ?: bodyField.selection.end
        val start = minOf(rawStart, rawEnd).coerceIn(0, txt.length)
        val end = maxOf(rawStart, rawEnd).coerceIn(start, txt.length)
        val updated = txt.substring(0, start) + snippet + txt.substring(end)
        applyTextMutation(updated, start + snippet.length)
    }

    val rootContainerModifier = with(sharedTransitionScope) {
        if (reduceMotion || !enableSharedTransitions) {
            Modifier.fillMaxSize().background(c.background).navigationBarsPadding().imePadding()
        } else {
            Modifier
                .fillMaxSize()
                .sharedBounds(
                    sharedContentState = rememberSharedContentState(key = "note-card-$noteId"),
                    animatedVisibilityScope = animatedVisibilityScope,
                    boundsTransform = { _, _ -> MoriyumiMotion.heroSpring() },
                )
                .background(c.background)
                .navigationBarsPadding()
                .imePadding()
        }
    }

    val isWordTheme = settings.themeMode == MoriyumiThemeMode.OFFICE_WORD
    val activePaperTint = settings.resolvedWritingPaperTint
    val hasCustomPaperTint = activePaperTint != WritingPaperTint.THEME_DEFAULT
    val paperBgColor = when {
        hasCustomPaperTint -> parseHexColor(activePaperTint.bgHex, c.surface)
        isWordTheme -> c.surface
        else -> c.background
    }
    val paperTextColor = when {
        hasCustomPaperTint -> parseHexColor(activePaperTint.textHex, c.foreground)
        else -> c.foreground
    }
    val paperMutedColor = when {
        hasCustomPaperTint -> paperTextColor.copy(alpha = 0.56f)
        else -> c.muted
    }
    val isPaperSheetFrame = hasCustomPaperTint || isWordTheme
    val editorLineHeightSp = settings.fontSizeSp * settings.resolvedWritingLineSpacing.multiplier
    val editorTextAlign = when (settings.resolvedWritingTextAlign) {
        WritingTextAlign.RIGHT -> TextAlign.Right
        WritingTextAlign.CENTER -> TextAlign.Center
        WritingTextAlign.LEFT -> TextAlign.Left
        WritingTextAlign.JUSTIFY -> TextAlign.Justify
        WritingTextAlign.START -> TextAlign.Start
    }
    @android.annotation.SuppressLint("RtlHardcoded")
    val editorNativeGravity = when (settings.resolvedWritingTextAlign) {
        WritingTextAlign.RIGHT -> Gravity.TOP or Gravity.RIGHT
        WritingTextAlign.CENTER -> Gravity.TOP or Gravity.CENTER_HORIZONTAL
        WritingTextAlign.LEFT -> Gravity.TOP or Gravity.LEFT
        WritingTextAlign.JUSTIFY, WritingTextAlign.START -> Gravity.TOP or Gravity.START
    }
    val actualCharCount = remember(bodyField.text) { bodyField.text.length }
    val attachedPdfBooks = remember(attachments) { attachments.filter { it.type == AttachmentType.PDF } }
    val attachedVoiceNotes = remember(attachments) { attachments.filter { it.type == AttachmentType.AUDIO } }
    val attachedImages = remember(attachments) { attachments.filter { it.type == AttachmentType.IMAGE } }
    val customEditorTypeface by androidx.compose.runtime.produceState<Typeface?>(
        initialValue = null,
        key1 = settings.activeCustomFontId,
    ) {
        value = withContext(Dispatchers.IO) {
            com.moryjin.moriyumi.media.VaelithCustomFontManager.loadTypefaceOrNull(context, settings.activeCustomFontId)
        }
    }
    val editorFontFamily = remember(customEditorTypeface, settings.resolvedWritingFontFamily) {
        val customTf = customEditorTypeface
        if (customTf != null) {
            FontFamily(customTf)
        } else {
            when (settings.resolvedWritingFontFamily) {
                WritingFontFamily.SERIF -> FontFamily.Serif
                WritingFontFamily.MONO -> FontFamily.Monospace
                WritingFontFamily.SANS -> FontFamily.SansSerif
            }
        }
    }
    val editorNativeTypeface = customEditorTypeface ?: when (settings.resolvedWritingFontFamily) {
        WritingFontFamily.SERIF -> Typeface.SERIF
        WritingFontFamily.MONO -> Typeface.MONOSPACE
        WritingFontFamily.SANS -> Typeface.SANS_SERIF
    }
    val isEditorRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    val activeCursorLine = remember(bodyField.text, bodyField.selection.start) {
        com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.lineIndexAtOffset(bodyField.text, bodyField.selection.start)
    }
    val activeCursorTextAlign = remember(paragraphAlignments, activeCursorLine, settings.resolvedWritingTextAlign, isEditorRtl) {
        val explicit = paragraphAlignments[activeCursorLine]
        if (explicit != null) {
            explicit
        } else if (settings.resolvedWritingTextAlign == WritingTextAlign.START) {
            if (isEditorRtl) WritingTextAlign.RIGHT else WritingTextAlign.LEFT
        } else {
            settings.resolvedWritingTextAlign
        }
    }
    val activeVisualTransformation = remember(
        paragraphAlignments,
        editorTextAlign,
        settings.focusParagraphMode,
        bodyField.selection.start,
        paperTextColor,
    ) {
        if (paragraphAlignments.isNotEmpty() || settings.focusParagraphMode) {
            ParagraphAlignAndFocusVisualTransformation(
                alignments = paragraphAlignments,
                defaultTextAlign = editorTextAlign,
                focusParagraphMode = settings.focusParagraphMode,
                cursorOffset = bodyField.selection.start,
                textColor = paperTextColor,
            )
        } else {
            VisualTransformation.None
        }
    }

    val sealedUntilMs = loadedNote?.timeCapsuleUnlockAtMs
    val isTimeCapsuleSealed = sealedUntilMs != null && sealedUntilMs > System.currentTimeMillis() && !timeCapsuleEarlyOpened
    val isSecretGated = loadedNote?.isSecretLocked == true && !isSecretUnlockedInSession
    val isContentBlocked = isTimeCapsuleSealed || isSecretGated

    Column(modifier = rootContainerModifier) {
        // 1. Open Document Tabs Strip (hides cleanly in Focus/Zen Mode)
        AnimatedVisibility(
            visible = !isZenMode && openTabNotes.size > 1,
            enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
            exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
        ) {
            val tabNowMs = System.currentTimeMillis()
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surface.copy(alpha = 0.9f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(openTabNotes, key = { it.id }) { tabNote ->
                    val active = tabNote.id == noteId
                    val tabCapsuleSealed = (tabNote.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > tabNowMs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) c.surfaceTint else c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (active) c.primary.copy(alpha = 0.5f) else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (!active) {
                                    persistCurrent()
                                    onOpenNote(tabNote.id)
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = when {
                                    tabNote.isSecretLocked -> tr("ملاحظة سرّية")
                                    tabCapsuleSealed -> tabNote.title.ifBlank { tr("⏳ كبسولة زمنية مختومة") }
                                    else -> deriveDisplayTitle(tabNote.title, tabNote.excerpt)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) c.primary else c.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(96.dp),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = tr("إغلاق التبويب"),
                                tint = c.muted,
                                modifier = Modifier.size(14.dp).clickable { vm.closeTab(tabNote.id) },
                            )
                        }
                    }
                }
            }
        }

        if (noteLoadFinished && loadedNote == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = tr("الملاحظة غير موجودة أو تم حذفها"),
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                    )
                    Button(
                        onClick = onBack,
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) {
                        Text(tr("رجوع"))
                    }
                }
            }
            return@Column
        }

        // 2. Slim Minimalist Top Header (zero clipped icons — all tools live in ONE collapsible top bar below)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = {
                    if (!isContentBlocked) persistCurrent(recordVersionSnapshot = true)
                    onBack()
                }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("رجوع"), tint = c.foreground)
                }
                if (!isContentBlocked) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isReadingMode) c.primary else c.surface,
                        border = BorderStroke(1.dp, if (isReadingMode) c.primary else c.border),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { isReadingMode = !isReadingMode },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (isReadingMode) Icons.Rounded.Edit else Icons.Rounded.Visibility,
                                contentDescription = null,
                                tint = if (isReadingMode) c.onPrimary else c.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (isReadingMode) tr("تحرير") else tr("قراءة"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isReadingMode) c.onPrimary else c.foreground,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!isZenMode && !isContentBlocked) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (showTopToolbar) c.surfaceTint else c.surface,
                        border = BorderStroke(1.dp, if (showTopToolbar) c.primary.copy(alpha = 0.6f) else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showTopToolbar = !showTopToolbar },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (showTopToolbar) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (showTopToolbar) tr("إخفاء الأدوات") else tr("إظهار الأدوات"),
                                tint = if (showTopToolbar) c.primary else c.muted,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = tr("الأدوات"),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (showTopToolbar) c.primary else c.foreground,
                            )
                        }
                    }
                }
                if (!isContentBlocked) {
                    IconButton(onClick = { isZenMode = !isZenMode }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = if (isZenMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = tr("وضع التركيز"),
                            tint = if (isZenMode) c.primary else c.muted,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // 2b. ONE Unified Collapsible Top Toolbar (replaces both crowded top icons AND bottom bar!)
        NoteEditorUnifiedTopToolbar(
            visible = showTopToolbar && !isZenMode && !isContentBlocked,
            isReadingMode = isReadingMode,
            simpleMode = settings.simpleModeEnabled,
            canUndo = undoStack.isNotEmpty(),
            canRedo = redoStack.isNotEmpty(),
            isRecording = isRecording,
            isSpeaking = isSpeaking,
            isChecklist = noteKind == NoteKind.CHECKLIST,
            hasCustomPaperTint = hasCustomPaperTint,
            hasFolder = folderId != null,
            isFindOpen = showFindReplace,
            isFocusActive = focusSession.isActive,
            currentTextAlign = activeCursorTextAlign,
            onSelectTextAlign = { chosenAlign ->
                val baseText = flushActiveSectionToBody()
                paragraphAlignments = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.applyAlignmentToSelection(
                    text = baseText,
                    alignments = paragraphAlignments,
                    selStart = bodyField.selection.start,
                    selEnd = bodyField.selection.end,
                    align = chosenAlign,
                )
                hasUnsavedChanges = true
                runCatching { bodyFocusRequester.requestFocus() }
            },
            onUndo = {
                if (undoStack.isNotEmpty()) {
                    val current = flushActiveSectionToBody()
                    val prev = undoStack.removeAt(undoStack.lastIndex)
                    redoStack.add(current)
                    lastRecordedUndoText = prev
                    if (paragraphAlignments.isNotEmpty()) {
                        paragraphAlignments = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                            oldText = current,
                            newText = prev,
                            oldAlignments = paragraphAlignments,
                        )
                    }
                    bodyField = TextFieldValue(prev, TextRange(prev.length))
                    externalEditVersion += 1
                }
            },
            onRedo = {
                if (redoStack.isNotEmpty()) {
                    val current = flushActiveSectionToBody()
                    val next = redoStack.removeAt(redoStack.lastIndex)
                    undoStack.add(current)
                    lastRecordedUndoText = next
                    if (paragraphAlignments.isNotEmpty()) {
                        paragraphAlignments = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                            oldText = current,
                            newText = next,
                            oldAlignments = paragraphAlignments,
                        )
                    }
                    bodyField = TextFieldValue(next, TextRange(next.length))
                    externalEditVersion += 1
                }
            },
            onInsert = { insertAtCursor(it) },
            onVoiceDictation = {
                val langTag = if (settings.appLanguage == VaelithLanguage.SYSTEM.tag || settings.appLanguage.isBlank()) {
                    java.util.Locale.getDefault().toLanguageTag()
                } else {
                    settings.appLanguage
                }
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                    putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, tr("تحدّث الآن لإملاء النص في ملاحظتك…"))
                }
                try {
                    vm.markExternalPickerOrShareInFlight()
                    speechToTextLauncher.launch(intent)
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, tr("لا يوجد محرّك إملاء صوتي مثبّت على الجهاز"), Toast.LENGTH_LONG).show()
                }
            },
            onOpenProofread = { showProofreadDialog = true },
            onOpenPageStyle = { showPageStyleDialog = true },
            onOpenDocStats = { showDocStatsDialog = true },
            onAttachPdfBook = {
                vm.markExternalPickerOrShareInFlight()
                attachPdfBookLauncher.launch(arrayOf("application/pdf"))
            },
            onOpenTemplates = { showTemplatesDialog = true },
            onToggleFindReplace = { showFindReplace = !showFindReplace },
            onOpenOutline = { showOutlineSheet = true },
            onOpenFolder = { showFolderSheet = true },
            onOpenExport = { showExportSheet = true },
            onToggleSpeak = {
                if (isSpeaking) {
                    vm.ttsEngine.stop()
                } else {
                    vm.ttsEngine.speak(flushActiveSectionToBody().take(3500))
                }
            },
            onOpenPowerProperties = { showPowerProperties = true },
            onToggleChecklist = { noteKind = if (noteKind == NoteKind.CHECKLIST) NoteKind.TEXT else NoteKind.CHECKLIST },
            onOpenQuoteCard = {
                if (useSectionedMode && activeSectionDirty) flushActiveSectionToBody()
                showQuoteCardStudio = true
            },
            onOpenNeonTools = {
                if (useSectionedMode && activeSectionDirty) flushActiveSectionToBody()
                showNeonPowerSheet = true
            },
            onOpenFocusTimer = onOpenFocusTimer,
            onOpenLocalGraph = { showLocalGraphSheet = true },
            onOpenSnapshots = {
                if (useSectionedMode && activeSectionDirty) flushActiveSectionToBody()
                showSnapshotsSheet = true
            },
            onToggleVoice = {
                if (isRecording) {
                    val res = vm.voiceRecorder.stopRecording().getOrNull()
                    isRecording = false
                    if (res != null) {
                        attachments = attachments + NoteAttachment(
                            id = "aud-${UUID.randomUUID()}",
                            type = AttachmentType.AUDIO,
                            name = res.fileName,
                            uri = res.filePath,
                            sizeBytes = res.sizeBytes,
                            durationSec = res.durationSec,
                        )
                        Toast.makeText(context, tr("تم حفظ التسجيل الصوتي"), Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (hasPerm) {
                        val started = vm.voiceRecorder.startRecording()
                        if (started.isSuccess) {
                            isRecording = true
                        } else {
                            Toast.makeText(context, started.exceptionOrNull()?.message ?: tr("تعذر بدء التسجيل الصوتي"), Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        showAudioPermissionRationale = true
                    }
                }
            },
            onOpenTableBuilder = { showTableBuilder = true },
            onPasteImage = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                val clip = cm?.primaryClip
                val uri = if (clip != null && clip.itemCount > 0) clip.getItemAt(0).uri else null
                if (uri != null) {
                    scope.launch {
                        val copied = vm.copyImageUriToLocalFile(uri)
                        if (copied != null) {
                            val (localPath, sizeBytes) = copied
                            val newAttachment = NoteAttachment(
                                id = "img-${UUID.randomUUID()}",
                                type = AttachmentType.IMAGE,
                                name = localPath.substringAfterLast('/').substringAfterLast('\\').ifBlank { "image.jpg" },
                                uri = localPath,
                                sizeBytes = sizeBytes,
                            )
                            attachments = attachments + newAttachment
                            persistCurrent()
                            Toast.makeText(context, tr("تم حفظ الصورة داخل الملاحظة"), Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, tr("تعذر حفظ الصورة داخل الملاحظة"), Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, tr("انسخ صورة من المتصفح أو شاركها إلى فاليث لإضافتها فوراً دون إنترنت"), Toast.LENGTH_LONG).show()
                }
            },
            onInsertTimeMarker = {
                val marker = AudioMarkerParser.formatTag(vm.voiceRecorder.currentRecordingElapsedSec())
                insertAtCursor(" $marker ")
            },
            onAttachFile = {
                vm.markExternalPickerOrShareInFlight()
                attachFileLauncher.launch(arrayOf("*/*"))
            },
            onSaveSnapshot = {
                persistCurrent(recordVersionSnapshot = true)
                Toast.makeText(
                    context,
                    if (loadedNote?.isSecretLocked == true) tr("تم الحفظ تلقائياً") else tr("تم حفظ نسخة محلية في السجل"),
                    Toast.LENGTH_SHORT,
                ).show()
            },
            onDeleteNote = { showDeleteConfirm = true },
        )

        // Moriyumi v7.0 «رين»: Time Capsule Sealed Guard & Per-Note Secret Vault Lock Guard (SEC-03)
        if (isTimeCapsuleSealed) {
            val unlockAt = sealedUntilMs ?: 0L
            val unlockDateStr = remember(unlockAt) {
                SimpleDateFormat("yyyy-MM-dd · HH:mm", Locale.US).format(Date(unlockAt))
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                AtelierCard(
                    containerColor = c.surface,
                    borderColor = c.primary.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(tr("⏳ كبسولة زمنية مختومة"), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = c.primary)
                        Text(
                            text = trf("هذه الملاحظة رسالة إلى مستقبلك، وموعد فتحها هو:\n%1\$s", unlockDateStr),
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.foreground,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onBack, border = BorderStroke(1.dp, c.border)) {
                                Text(tr("العودة"), color = c.foreground)
                            }
                            Button(
                                onClick = { timeCapsuleEarlyOpened = true },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            ) {
                                Text(tr("فتح مبكر الآن"))
                            }
                        }
                    }
                }
            }
        } else if (isSecretGated) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                AtelierCard(
                    containerColor = c.surface,
                    borderColor = c.secondary.copy(alpha = 0.6f),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.secondary, modifier = Modifier.size(44.dp))
                        Text(tr("ملاحظة خاصة مقفلة"), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                        Text(
                            text = if (settings.securityEnabled) {
                                tr("محتوى هذه الملاحظة محمي ومشفّر على جهازك. أدخل رمزك السري لفتحها.")
                            } else {
                                tr("محتوى هذه الملاحظة محمي بمفتاح أمان جهازك. يمكنك إضافة رمز سري من الإعدادات لحماية إضافية.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        if (settings.securityEnabled) {
                            OutlinedTextField(
                                value = secretUnlockPin,
                                onValueChange = { secretUnlockPin = it.filter { ch -> ch.isDigit() }.take(12); secretUnlockError = null },
                                label = { Text(tr("الرمز السري لفتح الملاحظة")) },
                                singleLine = true,
                                enabled = !secretUnlockBusy,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (secretUnlockError != null) {
                            Text(secretUnlockError!!, style = MaterialTheme.typography.bodySmall, color = c.error)
                        }
                        Button(
                            enabled = !secretUnlockBusy && (!settings.securityEnabled || secretUnlockPin.isNotBlank()),
                            onClick = {
                                secretUnlockBusy = true
                                secretUnlockError = null
                                scope.launch {
                                    val authOk = if (settings.securityEnabled) {
                                        val res = vm.verifySecretNoteAccess(secretUnlockPin)
                                        if (!res.success) {
                                            secretUnlockError = res.errorMessage ?: tr("الرمز السري غير صحيح")
                                            secretUnlockPin = ""
                                            false
                                        } else {
                                            true
                                        }
                                    } else {
                                        val ok = vm.unlockSecretVaultWithDeviceKeystore()
                                        if (!ok) secretUnlockError = tr("تعذر فتح مفتاح التشفير")
                                        ok
                                    }
                                    if (authOk) {
                                        vm.loadUnlockedNote(noteId).onSuccess { decrypted ->
                                            if (decrypted != null) {
                                                loadedNote = decrypted
                                                title = decrypted.title
                                                bodyField = TextFieldValue(decrypted.content, selection = TextRange(0))
                                                externalEditVersion += 1
                                                lastRecordedUndoText = decrypted.content
                                                attachments = decrypted.attachments
                                                checklistItems = decrypted.checklistItems
                                                initialWordCount = decrypted.wordCount
                                                useSectionedMode = decrypted.content.length >= MASSIVE_TEXT_THRESHOLD_CHARS
                                                secretUnlockPin = ""
                                                isSecretUnlockedInSession = true
                                            } else {
                                                secretUnlockError = tr("الملاحظة غير موجودة")
                                            }
                                        }.onFailure { err ->
                                            secretUnlockError = err.message ?: tr("فشل فك تشفير الملاحظة السرية")
                                        }
                                    }
                                    secretUnlockBusy = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (secretUnlockBusy) tr("جارٍ فك التشفير...") else tr("🔓 فك التشفير والفتح"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {

        // Flexcil-style PDF Source Study Link Banner (1-tap jump back to exact PDF page!)
        val linkedPdfUri = loadedNote?.sourcePdfUri
        if (!isZenMode && !linkedPdfUri.isNullOrBlank()) {
            val pdfPage = loadedNote?.sourcePdfPage ?: 0
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceTint,
                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        viewingPdfInitialPage = pdfPage
                        viewingPdfAttachment = NoteAttachment(
                            id = "src-pdf-$noteId",
                            type = AttachmentType.PDF,
                            name = title.ifBlank { tr("مصدر PDF") },
                            uri = linkedPdfUri,
                        )
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.secondary, modifier = Modifier.size(17.dp))
                    Text(
                        text = trf("العودة إلى مصدر PDF · صفحة %1\$s", pdfPage + 1),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = c.secondary,
                    )
                }
            }
        }

        // Synced Audio Timestamp Marker Jump Chips (computed off-main in asyncIndex)
        val audioMarkers = asyncIndex.audioMarkers
        val primaryAudioAttachment = remember(attachments) { attachments.firstOrNull { it.type == AttachmentType.AUDIO } }
        if (!isZenMode && audioMarkers.isNotEmpty() && primaryAudioAttachment != null) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(audioMarkers, key = { "${it.startIndex}-${it.seconds}" }) { marker ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.primary.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                // BUG-01: playOrSeekTo takes seconds directly (it multiplies by 1000 internally)
                                vm.voiceRecorder.playOrSeekTo(primaryAudioAttachment.uri, marker.seconds)
                                Toast.makeText(context, trf("الانتقال إلى %1\$s", marker.rawTag), Toast.LENGTH_SHORT).show()
                            },
                    ) {
                        Text(
                            text = marker.rawTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // True Ghost Placeholder helper text (disappears the instant user types first character!)
        val editorGhostPlaceholder = remember(loadedNote?.treeId, loadedNote?.parentNoteId, title) {
            when {
                loadedNote?.parentNoteId != null -> tr("اكتب تفاصيل هذا الغصن المتفرّع هنا...")
                loadedNote?.treeId != null -> tr("ابدأ بكتابة جذور هذه الفكرة هنا حبة بحبة...")
                title.startsWith(tr("يوميات ")) -> tr("دوّن يومك وأفكارك بحرية هنا...")
                else -> tr("اكتب بحرية هنا... (يدعم [[الروابط]] و #الوسوم)")
            }
        }
        val parentBranchNote = remember(loadedNote?.parentNoteId, allSummaries) {
            val pid = loadedNote?.parentNoteId ?: return@remember null
            allSummaries.firstOrNull { it.id == pid }
        }
        if (!isZenMode && parentBranchNote != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = c.surfaceTint,
                    border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                        persistCurrent()
                        onOpenNote(parentBranchNote.id)
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Rounded.Park, contentDescription = null, tint = c.secondary, modifier = Modifier.size(14.dp))
                        Text(
                            text = trf("متفرّع من: %1\$s", deriveDisplayTitle(parentBranchNote.title, parentBranchNote.excerpt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Live Reading Progress Indicator for Long Books / Massive Texts
        if (isReadingMode && asyncIndex.readingBlocks.size > 4) {
            LinearProgressIndicator(
                progress = { readingScrollProgress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = c.primary,
                trackColor = c.surfaceElevated,
            )
        }

        // 3. In-Note Find & Replace Bar (Essential for Massive Texts!)
        AnimatedVisibility(
            visible = showFindReplace,
            enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
            exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
        ) {
            Surface(
                color = c.surface,
                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text(tr("ابحث داخل الملاحظة..."), style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (findMatchIndices.isEmpty()) "0" else "${currentMatchIdx + 1}/${findMatchIndices.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.primary,
                        )
                        IconButton(
                            onClick = {
                                if (findMatchIndices.isNotEmpty()) {
                                    val txt = flushActiveSectionToBody()
                                    val safeIdx = (currentMatchIdx + 1) % findMatchIndices.size
                                    currentMatchIdx = safeIdx
                                    val pos = findMatchIndices[safeIdx].coerceIn(0, txt.length)
                                    val end = (pos + findQuery.length).coerceIn(pos, txt.length)
                                    bodyField = bodyField.copy(selection = TextRange(pos, end))
                                    if (isMassiveText && !useSectionedMode) {
                                        massiveEditTextRef?.let { et ->
                                            val etLen = et.text?.length ?: 0
                                            et.requestFocus()
                                            et.setSelection(pos.coerceIn(0, etLen), end.coerceIn(0, etLen))
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = tr("التالي"), tint = c.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text(tr("استبدال بـ..."), style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = {
                                if (findQuery.isNotBlank() && findMatchIndices.isNotEmpty()) {
                                    val txt = flushActiveSectionToBody()
                                    val safeIdx = currentMatchIdx.coerceIn(0, findMatchIndices.lastIndex)
                                    val pos = findMatchIndices[safeIdx].coerceIn(0, txt.length)
                                    val end = (pos + findQuery.length).coerceIn(pos, txt.length)
                                    if (end > pos && txt.substring(pos, end).equals(findQuery, ignoreCase = true)) {
                                        val replaced = txt.substring(0, pos) + replaceQuery + txt.substring(end)
                                        applyTextMutation(replaced, pos + replaceQuery.length)
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, c.border),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) { Text(tr("استبدال"), style = MaterialTheme.typography.labelSmall, color = c.foreground) }
                        Button(
                            onClick = {
                                if (findQuery.isNotBlank() && findMatchIndices.isNotEmpty()) {
                                    val txt = flushActiveSectionToBody()
                                    val count = findMatchIndices.size
                                    val replaced = txt.replace(findQuery, replaceQuery, ignoreCase = true)
                                    applyTextMutation(replaced)
                                    Toast.makeText(context, trf("تم استبدال %1\$s موضع", count), Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) { Text(tr("الكل"), style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }

        // Quick Voice Notes Bar right at the top (1-tap Play/Stop + Delete!)
        if (!isZenMode && attachedVoiceNotes.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(attachedVoiceNotes, key = { "voice-top-${it.id}" }) { voiceItem ->
                    val isPlayingThis = playingAudioUri == voiceItem.uri
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPlayingThis) c.surfaceTint else c.surface,
                        border = BorderStroke(1.dp, if (isPlayingThis) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.voiceRecorder.togglePlayback(voiceItem.uri) },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = if (isPlayingThis) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlayingThis) tr("إيقاف") else tr("تشغيل"),
                                tint = if (isPlayingThis) c.error else c.primary,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                text = voiceItem.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { pendingDeleteAttachment = voiceItem },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = tr("حذف التسجيل الصوتي"),
                                    tint = c.error.copy(alpha = 0.85f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pro Voice Player Bar (Seekbar + mm:ss + Speed 0.75x/1x/1.5x/2x) when playing a voice note
        val activePlayingUri = playingAudioUri
        val activeVoiceAtt = remember(activePlayingUri, attachedVoiceNotes) {
            attachedVoiceNotes.firstOrNull { it.uri == activePlayingUri }
        }
        if (!isZenMode && activePlayingUri != null && activeVoiceAtt != null) {
            ProVoicePlayerBar(
                playingUri = activePlayingUri,
                playingName = activeVoiceAtt.name,
                recorder = vm.voiceRecorder,
                onStop = { vm.voiceRecorder.stopPlayback() },
            )
        }

        // Quick PDF Book Reader Shelf right inside the Writing Corner
        if (!isZenMode && attachedPdfBooks.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(attachedPdfBooks, key = { it.id }) { pdfItem ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewingPdfInitialPage = null
                                viewingPdfAttachment = pdfItem
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Text(
                                text = pdfItem.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = tr("تصفّح ككتاب"),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Inline Visual Image Gallery Strip (Tap to Pinch-Zoom Lightbox, X to Remove)
        if (!isZenMode && attachedImages.isNotEmpty()) {
            InlineImageAttachmentsStrip(
                images = attachedImages,
                onOpenLightbox = { viewingImageLightbox = it },
                onDeleteImage = { pendingDeleteAttachment = it },
            )
        }

        // 4. Collapsible Properties Bar (Quiet Rename + Export Word/PDF/MD + Stats)
        NoteEditorPropertiesSection(
            visible = !isZenMode,
            showProperties = showProperties,
            onToggleProperties = { showProperties = !showProperties },
            wordCount = asyncIndex.wordCount,
            charCount = actualCharCount,
            counterUnitMode = settings.resolvedCounterUnitMode,
            onOpenDocStats = { showDocStatsDialog = true },
            readingMins = asyncIndex.readingMins,
            hasUnsavedChanges = hasUnsavedChanges,
            autoSavedOnce = autoSavedOnce,
            isMassiveText = isMassiveText,
            useSectionedMode = useSectionedMode,
            isPinned = isPinned,
            onTogglePinned = { isPinned = !isPinned },
            isFavorite = isFavorite,
            onToggleFavorite = { isFavorite = !isFavorite },
            currentFolderName = folders.firstOrNull { it.id == folderId }?.name,
            onOpenFolderSheet = { showFolderSheet = true },
            onOpenRename = {
                renameDraft = title
                showRenameDialog = true
            },
            onToggleSectionedMode = {
                flushActiveSectionToBody()
                useSectionedMode = !useSectionedMode
            },
            safeExportName = deriveDisplayTitle(title, bodyField.text).replace(Regex("""[^\p{L}\p{N}_-]"""), "_"),
            onExportDocx = {
                vm.markExternalPickerOrShareInFlight()
                docxExportLauncher.launch("$it.docx")
            },
            onExportPdf = {
                vm.markExternalPickerOrShareInFlight()
                pdfExportLauncher.launch("$it.pdf")
            },
            onExportMd = {
                vm.markExternalPickerOrShareInFlight()
                mdExportLauncher.launch("$it.md")
            },
            onShare = {
                val liveBody = flushActiveSectionToBody()
                val md = MoriyumiMarkdownVaultEngine.exportMarkdownWithFrontmatter(title, liveBody, checklistItems)
                val safeShareText = if (md.length > 180_000) md.take(180_000) + "\n\n…" else md
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, deriveDisplayTitle(title, liveBody))
                    putExtra(Intent.EXTRA_TEXT, safeShareText)
                }
                vm.markExternalPickerOrShareInFlight()
                runCatching {
                    context.startActivity(Intent.createChooser(send, tr("مشاركة الملاحظة")))
                }.onFailure {
                    Toast.makeText(context, tr("تعذر فتح نافذة المشاركة"), Toast.LENGTH_SHORT).show()
                }
            },
            onTrash = {
                showDeleteConfirm = true
            },
        )

        // Smart Chapter/Section Selector Strip for Ultra-Massive Documents
        if (!isReadingMode && useSectionedMode && sections.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(sections, key = { it.index }) { sec ->
                    val active = sec.index == activeSectionIndex
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (active) c.secondary else c.surface,
                        border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                            if (!active) {
                                flushActiveSectionToBody()
                                activeSectionIndex = sec.index
                                activeSectionDraft = sections.getOrNull(sec.index)?.content.orEmpty()
                                activeSectionDirty = false
                            }
                        },
                    ) {
                        Text(
                            text = sec.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (active) MaterialTheme.colorScheme.onSecondary else c.foreground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        // Live [[ WikiLink Autocomplete Popup
        AnimatedVisibility(
            visible = activeWikiQuery != null,
            enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
            exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
        ) {
            val q = activeWikiQuery
            if (q != null) {
                AtelierCard(
                    containerColor = c.surfaceTint,
                    borderColor = c.primary.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Text(tr("ربط معرفي سريع [[...]]"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    if (wikiSuggestions.isEmpty() && q.query.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                val txt = bodyField.text
                                val inserted = "[[${q.query}]]"
                                applyTextMutation(txt.substring(0, q.replaceStart) + inserted + txt.substring(q.replaceEnd), q.replaceStart + inserted.length)
                            },
                        ) {
                            Text(trf("إدراج رابط جديد [[%1\$s]]", q.query), style = MaterialTheme.typography.bodySmall, color = c.primary, modifier = Modifier.padding(10.dp))
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            wikiSuggestions.forEach { target ->
                                val targetLabel = deriveDisplayTitle(target.title, target.excerpt)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(c.surface.copy(alpha = 0.85f))
                                        .clickable {
                                            val txt = bodyField.text
                                            val inserted = "[[$targetLabel]]"
                                            applyTextMutation(txt.substring(0, q.replaceStart) + inserted + txt.substring(q.replaceEnd), q.replaceStart + inserted.length)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                    Text(targetLabel, style = MaterialTheme.typography.bodySmall, color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. MAIN PURE CONTENT CANVAS (Eye-Comfort Paper Sheet / Office Word Document Surface!)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val sheetModifier = if (isPaperSheetFrame) {
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isZenMode) 6.dp else 10.dp, vertical = 4.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Surface(
                modifier = sheetModifier,
                shape = if (isPaperSheetFrame) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp),
                color = paperBgColor,
                border = if (isPaperSheetFrame) BorderStroke(1.dp, c.border.copy(alpha = if (isWordTheme) 0.9f else 0.55f)) else null,
                shadowElevation = if (isWordTheme) 4.dp else if (hasCustomPaperTint) 2.dp else 0.dp,
            ) {
            AnimatedContent(
                targetState = isReadingMode,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                    } else {
                        (fadeIn(tween(200)) + scaleIn(tween(220, easing = MoriyumiMotion.EaseOut), initialScale = 0.985f))
                            .togetherWith(fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.985f))
                    }
                },
                label = "pureCanvasMode",
            ) { reading ->
            if (reading) {
                com.moryjin.moriyumi.core.ui.theme.ProvidePaperAwarePalette(
                    paperBg = paperBgColor,
                    paperText = paperTextColor,
                    paperIsDark = if (hasCustomPaperTint) activePaperTint.isDark else c.isDark,
                ) {
                val rc = MoriyumiTheme.colors
                // Virtualized LazyColumn Reading Engine with Bionic Reading & Collapsible Sections
                LazyColumn(
                    state = readingListState,
                    flingBehavior = smoothFling,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (bionicReadingEnabled) rc.primary.copy(alpha = 0.22f) else rc.surface,
                                border = BorderStroke(1.dp, if (bionicReadingEnabled) rc.primary else rc.border),
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { vm.setBionicReading(!bionicReadingEnabled) },
                            ) {
                                Text(
                                    text = if (bionicReadingEnabled) tr("قراءة بيونيك + طيّ: مفعّل") else tr("قراءة بيونيك + طيّ الأقسام"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (bionicReadingEnabled) rc.primary else rc.muted,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = rc.surface,
                                border = BorderStroke(1.dp, rc.border),
                                modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { showAutoToc = true },
                            ) {
                                Text(
                                    text = tr("فهرس تلقائي"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = rc.foreground,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    if (noteKind == NoteKind.CHECKLIST && checklistItems.isNotEmpty()) {
                        item {
                            ChecklistEditorPanel(
                                items = checklistItems,
                                onItemsChanged = { checklistItems = it },
                            )
                        }
                    }
                    if (bionicReadingEnabled && bodyField.text.isNotBlank()) {
                        item {
                            CollapsibleBionicReadingPanel(
                                content = asyncIndex.resolvedReadingText.ifBlank { bodyField.text },
                                bionicEnabled = true,
                                fontSizeSp = settings.fontSizeSp,
                                textAlign = editorTextAlign,
                                fontFamily = editorFontFamily,
                                lineHeightMultiplier = settings.resolvedWritingLineSpacing.multiplier,
                            )
                        }
                    } else if (asyncIndex.readingBlocks.isEmpty()) {
                        item {
                            Text(
                                text = tr("صفحة فارغة — اضغط «تحرير» في الأعلى للبدء."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = rc.muted,
                                modifier = Modifier.padding(vertical = 32.dp),
                            )
                        }
                    } else {
                        val hasExpandedTransclusions = asyncIndex.resolvedReadingText.isNotEmpty() &&
                            asyncIndex.resolvedReadingText != bodyField.text
                        itemsIndexed(asyncIndex.readingBlocks) { _, block ->
                            ReadingBlockCard(
                                block = block,
                                fontSizeSp = settings.fontSizeSp,
                                textAlign = editorTextAlign,
                                fontFamily = editorFontFamily,
                                lineHeightMultiplier = settings.resolvedWritingLineSpacing.multiplier,
                                onToggleChecklist = { lineIdx ->
                                    if (hasExpandedTransclusions) {
                                        Toast.makeText(context, tr("افتح وضع التحرير لتبديل المهام مع التضمين الحي"), Toast.LENGTH_SHORT).show()
                                    } else {
                                        val nextText = MoriyumiNoteTools.toggleChecklistItem(bodyField.text, lineIdx)
                                        applyTextMutation(nextText)
                                    }
                                },
                                onClickWikiLink = { targetTitle ->
                                    scope.launch {
                                        persistCurrent()
                                        val targetId = vm.openOrCreateNoteByTitle(targetTitle, folderId)
                                        onOpenNote(targetId)
                                    }
                                },
                            )
                        }
                    }

                    if (!isZenMode) {
                        item {
                            EditorLinksAndAttachmentsFooter(
                                attachments = attachments,
                                outgoingLinks = asyncIndex.outgoingLinks,
                                backlinks = backlinksState,
                                unlinkedMentions = unlinkedMentionsState,
                                existingTitlesLower = existingTitlesLower,
                                showBacklinksExpanded = showBacklinksExpanded,
                                playingAudioUri = playingAudioUri,
                                onToggleBacklinks = { showBacklinksExpanded = !showBacklinksExpanded },
                                onPlayAudio = { vm.voiceRecorder.togglePlayback(it) },
                                onDeleteAttachment = { pendingDeleteAttachment = it },
                                onOpenPdf = { viewingPdfAttachment = it },
                                onOpenWikiLink = { targetTitle ->
                                    scope.launch {
                                        persistCurrent()
                                        val nextId = vm.openOrCreateNoteByTitle(targetTitle, folderId)
                                        onOpenNote(nextId)
                                    }
                                },
                                onOpenNoteId = { id -> persistCurrent(); onOpenNote(id) },
                                onLinkUnlinked = { src ->
                                    vm.linkUnlinkedMention(src, deriveDisplayTitle(title, bodyField.text))
                                    Toast.makeText(context, tr("تم تحويل الإشارة إلى رابط معرفي!"), Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }
                }
            } else {
                com.moryjin.moriyumi.core.ui.theme.ProvidePaperAwarePalette(
                    paperBg = paperBgColor,
                    paperText = paperTextColor,
                    paperIsDark = if (hasCustomPaperTint) activePaperTint.isDark else c.isDark,
                ) {
                val ec = MoriyumiTheme.colors
                Column(modifier = Modifier.fillMaxSize()) {
                    if (noteKind == NoteKind.CHECKLIST && (useSectionedMode || isMassiveText)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
                            ChecklistEditorPanel(
                                items = checklistItems,
                                onItemsChanged = { checklistItems = it },
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (useSectionedMode && sections.isNotEmpty()) {
                // H4: Sectioned Long-Document Editor — edits ONLY activeSectionDraft on keystrokes (0 full-doc join/split!)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(editScrollState, flingBehavior = smoothFling)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    BasicTextField(
                        value = activeSectionDraft,
                        onValueChange = { updatedSec ->
                            activeSectionDraft = updatedSec
                            activeSectionDirty = true
                        },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            autoCorrectEnabled = true,
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = paperTextColor,
                            fontSize = settings.fontSizeSp.sp,
                            lineHeight = editorLineHeightSp.sp,
                            textAlign = editorTextAlign,
                            textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                            fontFamily = editorFontFamily,
                        ),
                        cursorBrush = SolidColor(ec.primary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 420.dp),
                        decorationBox = { inner ->
                            if (activeSectionDraft.isEmpty()) {
                                Text(
                                    text = editorGhostPlaceholder,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = settings.fontSizeSp.sp,
                                        lineHeight = editorLineHeightSp.sp,
                                        textAlign = editorTextAlign,
                                        textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                        fontFamily = editorFontFamily,
                                    ),
                                    color = paperMutedColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            inner()
                        },
                    )
                    Spacer(modifier = Modifier.height(96.dp))
                }
            } else if (isMassiveText) {
                // Contiguous Native Android EditText — uses externalEditVersion so update never copies 200k chars during typing!
                val textColorArgb = paperTextColor.toArgb()
                val hintColorArgb = paperMutedColor.toArgb()
                val lineSpacingMult = settings.resolvedWritingLineSpacing.multiplier
                val wantJustify = settings.resolvedWritingTextAlign == com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY
                AndroidView(
                    factory = { ctx ->
                        EditText(ctx).apply {
                            background = null
                            textAlignment = android.view.View.TEXT_ALIGNMENT_GRAVITY
                            gravity = editorNativeGravity
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                justificationMode = if (wantJustify) {
                                    android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
                                } else {
                                    android.text.Layout.JUSTIFICATION_MODE_NONE
                                }
                            }
                            setTextColor(textColorArgb)
                            setHintTextColor(hintColorArgb)
                            hint = editorGhostPlaceholder
                            textSize = settings.fontSizeSp
                            typeface = editorNativeTypeface
                            setLineSpacing(6f, lineSpacingMult)
                            setPadding(52, 24, 52, 96)
                            isVerticalScrollBarEnabled = false
                            tag = externalEditVersion
                            setText(bodyField.text)
                            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                                val etView = v as? EditText ?: return@addOnLayoutChangeListener
                                val contentH = (etView.layout?.height ?: 0) + etView.totalPaddingTop + etView.totalPaddingBottom
                                val maxY = (contentH - etView.height).coerceAtLeast(0)
                                massiveIsScrollable = maxY > 64
                            }
                            setOnScrollChangeListener { v, _, scrollY, _, _ ->
                                val etView = v as? EditText ?: return@setOnScrollChangeListener
                                val contentH = (etView.layout?.height ?: 0) + etView.totalPaddingTop + etView.totalPaddingBottom
                                val maxY = (contentH - etView.height).coerceAtLeast(0)
                                massiveIsScrollable = maxY > 64
                                massiveScrollFraction = VaelithFastScrubberMath.fractionFromScroll(scrollY, maxY)
                                massiveScrollPing += 1
                            }
                            massiveEditTextRef = this
                            addTextChangedListener(object : TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                                override fun afterTextChanged(s: Editable?) {
                                    val v = s?.toString().orEmpty()
                                    if (v != bodyField.text) {
                                        bodyField = TextFieldValue(v, TextRange(selectionStart.coerceIn(0, v.length)))
                                    }
                                }
                            })
                        }
                    },
                    update = { et ->
                        massiveEditTextRef = et
                        et.textAlignment = android.view.View.TEXT_ALIGNMENT_GRAVITY
                        et.gravity = editorNativeGravity
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            et.justificationMode = if (wantJustify) {
                                android.text.Layout.JUSTIFICATION_MODE_INTER_WORD
                            } else {
                                android.text.Layout.JUSTIFICATION_MODE_NONE
                            }
                        }
                        et.setTextColor(textColorArgb)
                        et.setHintTextColor(hintColorArgb)
                        et.textSize = settings.fontSizeSp
                        et.typeface = editorNativeTypeface
                        et.setLineSpacing(6f, lineSpacingMult)
                        val contentH = (et.layout?.height ?: 0) + et.totalPaddingTop + et.totalPaddingBottom
                        val maxY = (contentH - et.height).coerceAtLeast(0)
                        massiveIsScrollable = maxY > 64
                        if (et.tag != externalEditVersion) {
                            et.tag = externalEditVersion
                            val sel = bodyField.selection.start.coerceIn(0, bodyField.text.length)
                            et.setText(bodyField.text)
                            et.setSelection(sel)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Crisp Unbounded Pure-Content Compose Canvas (starts right at the top — NO title!)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(editScrollState, flingBehavior = smoothFling)
                        .padding(horizontal = 20.dp),
                ) {
                    if (noteKind == NoteKind.CHECKLIST) {
                        Spacer(modifier = Modifier.height(6.dp))
                        ChecklistEditorPanel(
                            items = checklistItems,
                            onItemsChanged = { checklistItems = it },
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (asyncIndex.checklistItems.isNotEmpty()) {
                        val done = asyncIndex.checklistItems.count { it.checked }
                        val progress by animateFloatAsState(
                            targetValue = done.toFloat() / asyncIndex.checklistItems.size.toFloat(),
                            animationSpec = if (reduceMotion) tween(0) else MoriyumiMotion.snappySpring(),
                            label = "checklistProgress",
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50)),
                                color = ec.success,
                                trackColor = ec.surfaceElevated,
                                strokeCap = StrokeCap.Round,
                            )
                            Text("$done/${asyncIndex.checklistItems.size}", style = MaterialTheme.typography.labelSmall, color = ec.success)
                        }
                    }

                    val emptyLineAlign = if (bodyField.text.isEmpty()) {
                        when (paragraphAlignments[0]) {
                            WritingTextAlign.RIGHT -> TextAlign.Right
                            WritingTextAlign.CENTER -> TextAlign.Center
                            WritingTextAlign.LEFT -> TextAlign.Left
                            WritingTextAlign.JUSTIFY -> TextAlign.Justify
                            WritingTextAlign.START, null -> editorTextAlign
                        }
                    } else {
                        editorTextAlign
                    }
                    BasicTextField(
                        value = bodyField,
                        onValueChange = { nextField ->
                            if (nextField.text != bodyField.text && paragraphAlignments.isNotEmpty()) {
                                paragraphAlignments = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.remapAfterTextEdit(
                                    oldText = bodyField.text,
                                    newText = nextField.text,
                                    oldAlignments = paragraphAlignments,
                                )
                            }
                            bodyField = nextField
                        },
                        visualTransformation = activeVisualTransformation,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            autoCorrectEnabled = true,
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = paperTextColor,
                            fontSize = settings.fontSizeSp.sp,
                            lineHeight = editorLineHeightSp.sp,
                            textAlign = emptyLineAlign,
                            textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                            fontFamily = editorFontFamily,
                        ),
                        cursorBrush = SolidColor(ec.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 380.dp)
                            .padding(vertical = 10.dp)
                            .focusRequester(bodyFocusRequester),
                        decorationBox = { inner ->
                            if (bodyField.text.isEmpty()) {
                                Text(
                                    text = editorGhostPlaceholder,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = settings.fontSizeSp.sp,
                                        lineHeight = editorLineHeightSp.sp,
                                        textAlign = emptyLineAlign,
                                        textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                        fontFamily = editorFontFamily,
                                    ),
                                    color = paperMutedColor,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            inner()
                        },
                    )

                    if (!isZenMode) {
                        EditorLinksAndAttachmentsFooter(
                            attachments = attachments,
                            outgoingLinks = asyncIndex.outgoingLinks,
                            backlinks = backlinksState,
                            unlinkedMentions = unlinkedMentionsState,
                            existingTitlesLower = existingTitlesLower,
                            showBacklinksExpanded = showBacklinksExpanded,
                            playingAudioUri = playingAudioUri,
                            onToggleBacklinks = { showBacklinksExpanded = !showBacklinksExpanded },
                            onPlayAudio = { vm.voiceRecorder.togglePlayback(it) },
                            onDeleteAttachment = { pendingDeleteAttachment = it },
                            onOpenPdf = { viewingPdfAttachment = it },
                            onOpenWikiLink = { targetTitle ->
                                scope.launch {
                                    persistCurrent()
                                    val nextId = vm.openOrCreateNoteByTitle(targetTitle, folderId)
                                    onOpenNote(nextId)
                                }
                            },
                            onOpenNoteId = { id -> persistCurrent(); onOpenNote(id) },
                            onLinkUnlinked = { src ->
                                vm.linkUnlinkedMention(src, deriveDisplayTitle(title, bodyField.text))
                                Toast.makeText(context, tr("تم تحويل الإشارة إلى رابط معرفي!"), Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                    Spacer(modifier = Modifier.height(112.dp))
                }
            }
            }
            }
            }
            }
            }
            }

            // Smart Auto-Hide Translucent Fast-Scrubber (appears only while scrolling, drag to jump 0%..100%)
            val outlineLinePairs = remember(asyncIndex.outline) {
                asyncIndex.outline.map { it.lineIndex to it.text }
            }
            val estimatedEditLines = remember(bodyField.text) {
                bodyField.text.count { it == '\n' } + 1
            }
            val readingHeadingPairs = remember(asyncIndex.readingBlocks) {
                asyncIndex.readingBlocks.mapIndexedNotNull { idx, block ->
                    if (block is ReadingBlock.Heading) idx to block.text else null
                }
            }
            if (isReadingMode) {
                VaelithLazyListFastScrubber(
                    listState = readingListState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    bubbleLabelProvider = { f ->
                        val nearest = VaelithFastScrubberMath.findNearestLineHeading(
                            fraction = f,
                            totalLines = asyncIndex.readingBlocks.size.coerceAtLeast(1),
                            headingsByLine = readingHeadingPairs,
                        )
                        VaelithFastScrubberMath.formatPercentWithContext(f, nearest)
                    },
                )
            } else if (isMassiveText && !useSectionedMode) {
                VaelithFastScrubberOverlay(
                    fraction = massiveScrollFraction,
                    isScrollable = massiveIsScrollable,
                    isScrolling = false,
                    scrollActivityKey = massiveScrollPing,
                    onScrubToFraction = { f ->
                        val et = massiveEditTextRef ?: return@VaelithFastScrubberOverlay
                        val contentH = (et.layout?.height ?: 0) + et.totalPaddingTop + et.totalPaddingBottom
                        val maxY = (contentH - et.height).coerceAtLeast(0)
                        val targetY = VaelithFastScrubberMath.targetOffsetForFraction(f, maxY)
                        et.scrollTo(0, targetY)
                        massiveScrollFraction = f
                    },
                    modifier = Modifier.align(Alignment.CenterEnd),
                    bubbleLabelProvider = { f ->
                        val nearest = VaelithFastScrubberMath.findNearestLineHeading(
                            fraction = f,
                            totalLines = estimatedEditLines,
                            headingsByLine = outlineLinePairs,
                        )
                        VaelithFastScrubberMath.formatPercentWithContext(f, nearest)
                    },
                )
            } else {
                VaelithScrollStateFastScrubber(
                    scrollState = editScrollState,
                    modifier = Modifier.align(Alignment.CenterEnd),
                    bubbleLabelProvider = { f ->
                        val nearest = VaelithFastScrubberMath.findNearestLineHeading(
                            fraction = f,
                            totalLines = estimatedEditLines,
                            headingsByLine = outlineLinePairs,
                        )
                        VaelithFastScrubberMath.formatPercentWithContext(f, nearest)
                    },
                )
            }

            // Ultra-Smooth Floating Quick-Jump Navigator Pill (Top / Outline / Bottom)
            // Lives in outer BoxScope (NOT inside AnimatedContent!) so it wraps tightly around its 3 icons!
            if (!isZenMode && bodyField.text.length >= 1600) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    when {
                                        isReadingMode -> readingListState.animateScrollToItem(0)
                                        isMassiveText && !useSectionedMode -> massiveEditTextRef?.scrollTo(0, 0)
                                        else -> editScrollState.animateScrollTo(0)
                                    }
                                }
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = tr("أعلى الملاحظة"), tint = c.primary, modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = { showOutlineSheet = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = tr("فهرس التنقل"), tint = c.foreground, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    when {
                                        isReadingMode && asyncIndex.readingBlocks.isNotEmpty() -> {
                                            readingListState.animateScrollToItem(asyncIndex.readingBlocks.lastIndex)
                                        }
                                        isMassiveText && !useSectionedMode -> {
                                            val et = massiveEditTextRef
                                            if (et != null) {
                                                val contentH = (et.layout?.height ?: 0) + et.totalPaddingTop + et.totalPaddingBottom
                                                val maxY = (contentH - et.height).coerceAtLeast(0)
                                                et.scrollTo(0, maxY)
                                            }
                                        }
                                        else -> editScrollState.animateScrollTo(editScrollState.maxValue)
                                    }
                                }
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = tr("أسفل الملاحظة"), tint = c.primary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
        }
    }

    // SEC-03 / B5-01: Never render or keep open any plaintext/export/properties dialog over a locked secret or sealed capsule gate!
    if (!isContentBlocked) {
    val attToDelete = pendingDeleteAttachment
    if (attToDelete != null) {
        val isVoice = attToDelete.type == AttachmentType.AUDIO
        AlertDialog(
            onDismissRequest = { pendingDeleteAttachment = null },
            containerColor = c.surface,
            title = {
                Text(
                    text = if (isVoice) tr("حذف التسجيل الصوتي") else tr("حذف المرفق"),
                    color = c.foreground,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = if (isVoice) {
                        trf("هل تريد حذف التسجيل الصوتي «%1\$s» نهائياً من هذه الملاحظة؟", attToDelete.name)
                    } else {
                        trf("هل تريد إزالة المرفق «%1\$s» من هذه الملاحظة؟", attToDelete.name)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isVoice) {
                            vm.voiceRecorder.deleteVoiceFile(attToDelete.uri)
                        }
                        attachments = attachments.filterNot { it.id == attToDelete.id }
                        pendingDeleteAttachment = null
                        persistCurrent()
                        Toast.makeText(
                            context,
                            if (isVoice) tr("تم حذف التسجيل الصوتي") else tr("تم حذف المرفق"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(tr("حذف"), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteAttachment = null }) {
                    Text(tr("إلغاء"), color = c.muted)
                }
            },
        )
    }

    // Quiet Rename & Delete Dialogs
    if (showDeleteConfirm) {
        EditorDeleteConfirmDialog(
            displayTitle = deriveDisplayTitle(title, bodyField.text),
            onConfirm = {
                val current = loadedNote
                showDeleteConfirm = false
                isTrashedOut = true
                if (current != null) {
                    vm.moveToTrash(current)
                    Toast.makeText(context, tr("تم نقل الملاحظة إلى سلة المحذوفات"), Toast.LENGTH_SHORT).show()
                }
                onBack()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    if (showRenameDialog) {
        EditorRenameDialog(
            renameDraft = renameDraft,
            onDraftChange = { renameDraft = it },
            onConfirm = {
                title = renameDraft.trim()
                showRenameDialog = false
                persistCurrent()
            },
            onDismiss = { showRenameDialog = false },
        )
    }

    // Native PDF Attachment Viewer Full-Screen Dialog
    val pdfAtt = viewingPdfAttachment
    if (pdfAtt != null) {
        Dialog(
            onDismissRequest = {
                viewingPdfAttachment = null
                viewingPdfInitialPage = null
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            PdfViewerDialogScreen(
                uriString = pdfAtt.uri,
                title = pdfAtt.name,
                vm = vm,
                initialPage = viewingPdfInitialPage,
                onClose = {
                    viewingPdfAttachment = null
                    viewingPdfInitialPage = null
                },
                onOpenExtractedNote = { newId ->
                    viewingPdfAttachment = null
                    viewingPdfInitialPage = null
                    onOpenNote(newId)
                },
            )
        }
    }

    // Moriyumi v7.0 «رين»: All-in-One Power Properties Sheet (ColorNote, Mood, Kanban, Reminders, Secret Lock, Time Capsule, Ambient Sounds, Celestial Move)
    val currentLoadedForProps = loadedNote
    if (showPowerProperties && currentLoadedForProps != null) {
        NotePowerPropertiesDialog(
            note = currentLoadedForProps,
            planets = solarPlanets,
            activeAmbientSound = activeAmbientSound,
            availableTags = vaultTags,
            onToggleTag = { tagId ->
                persistCurrent()
                val baseProps = loadedNote ?: currentLoadedForProps
                val nextTags = if (tagId in baseProps.tagIds) baseProps.tagIds - tagId else baseProps.tagIds + tagId
                vm.toggleNoteTag(baseProps.id, tagId)
                loadedNote = baseProps.copy(tagIds = nextTags)
            },
            onColorChange = { hex ->
                persistCurrent()
                vm.updateNoteColor(currentLoadedForProps.id, hex)
                loadedNote = (loadedNote ?: currentLoadedForProps).copy(colorHex = hex)
            },
            onMoodChange = { mood ->
                persistCurrent()
                vm.updateNoteMood(currentLoadedForProps.id, mood)
                loadedNote = (loadedNote ?: currentLoadedForProps).copy(moodEmoji = mood)
            },
            onKanbanChange = { status ->
                persistCurrent()
                vm.updateNoteKanbanStatus(currentLoadedForProps.id, status)
                loadedNote = (loadedNote ?: currentLoadedForProps).copy(kanbanStatus = status)
            },
            onSetReminder = { atMs, rep ->
                persistCurrent()
                if (atMs != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                vm.setNoteReminder(currentLoadedForProps.id, atMs, rep)
                loadedNote = (loadedNote ?: currentLoadedForProps).copy(reminderAtMs = atMs, reminderRepeat = rep)
                Toast.makeText(context, if (atMs != null) tr("تم جدولة التذكير المحلي بنجاح 🔔") else tr("تم إلغاء التذكير"), Toast.LENGTH_SHORT).show()
            },
            onToggleStatusBarPin = {
                persistCurrent()
                val baseProps = loadedNote ?: currentLoadedForProps
                val nextPinned = !baseProps.isStatusBarPinned
                if (nextPinned && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                vm.toggleNoteStatusBarPin(baseProps.id)
                loadedNote = baseProps.copy(isStatusBarPinned = nextPinned)
                Toast.makeText(context, if (nextPinned) tr("تم تثبيت الملاحظة في شريط الإشعارات 📌") else tr("تم فك التثبيت من الشريط"), Toast.LENGTH_SHORT).show()
            },
            onToggleSecretLock = {
                scope.launch {
                    // Flush & await latest unsaved typing/edits before toggling encryption so Room encrypts fresh content
                    persistCurrentAndAwait()
                    val baseProps = loadedNote ?: currentLoadedForProps
                    vm.toggleNoteSecretLockVerified(baseProps.id).onSuccess { nextLocked ->
                        loadedNote = (loadedNote ?: baseProps).copy(isSecretLocked = nextLocked)
                        if (nextLocked) isSecretUnlockedInSession = true
                        Toast.makeText(
                            context,
                            if (nextLocked) tr("تم تفعيل القفل السري لهذه الملاحظة 🔒") else tr("تم إلغاء القفل السري"),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }.onFailure {
                        Toast.makeText(context, tr("تعذّر حفظ حالة القفل السري — حاول مجدداً"), Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onSetTimeCapsule = { unlockMs ->
                scope.launch {
                    // Flush & await latest unsaved typing BEFORE sealing Time Capsule (since sealing blocks further persistCurrent)
                    persistCurrentAndAwait()
                    vm.setNoteTimeCapsule(currentLoadedForProps.id, unlockMs)
                    loadedNote = (loadedNote ?: currentLoadedForProps).copy(timeCapsuleUnlockAtMs = unlockMs)
                    if (unlockMs != null && unlockMs > System.currentTimeMillis()) {
                        timeCapsuleEarlyOpened = false
                    }
                    Toast.makeText(context, if (unlockMs != null) tr("تم ختم الكبسولة الزمنية ⏳") else tr("تم فتح الكبسولة الزمنية"), Toast.LENGTH_SHORT).show()
                }
            },
            onSelectAmbientSound = { preset -> vm.selectAmbientSound(preset) },
            onMoveToCelestial = { planetId, moonId, countryCode, lat, lon ->
                persistCurrent()
                vm.moveNoteToCelestialBody(currentLoadedForProps.id, planetId, moonId, countryCode, lat, lon)
                loadedNote = (loadedNote ?: currentLoadedForProps).copy(
                    planetId = planetId,
                    moonId = moonId,
                    countryCode = countryCode,
                    geoLat = lat,
                    geoLon = lon,
                )
                Toast.makeText(context, tr("تم نقل الملاحظة إلى وجهتها الكونية بنجاح 🪐"), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPowerProperties = false },
        )
    }

    if (showNeonPowerSheet) {
        val liveBody = if (useSectionedMode && activeSectionDirty && sections.isNotEmpty()) {
            val idx = activeSectionIndex.coerceIn(0, sections.lastIndex)
            MoriyumiMarkdownVaultEngine.joinSections(
                sections.mapIndexed { i, sec -> if (i == idx) sec.copy(content = activeSectionDraft) else sec },
            )
        } else {
            bodyField.text
        }
        EditorNeonPowerSheet(
            currentNote = loadedNote?.copy(title = title, content = liveBody, noteKind = noteKind, checklistItems = checklistItems),
            currentText = liveBody,
            hapticsPreset = settings.resolvedHapticsPreset,
            onInsertSnippet = { snippet -> insertAtCursor(snippet) },
            onReplaceWholeText = { replaced ->
                applyTextMutation(replaced, replaced.length)
            },
            onOpenSoundscapes = onOpenSoundscapes,
            onDismiss = { showNeonPowerSheet = false },
            onPrepareShare = { vm.markExternalPickerOrShareInFlight() },
        )
    }

    if (showQuoteCardStudio) {
        val liveBody = bodyField.text
        val selStart = bodyField.selection.min.coerceIn(0, liveBody.length)
        val selEnd = bodyField.selection.max.coerceIn(0, liveBody.length)
        val pickedQuote = if (selEnd > selStart) {
            liveBody.substring(selStart, selEnd)
        } else {
            liveBody.take(260)
        }
        QuoteCardStudioDialog(
            initialQuote = pickedQuote,
            sourceTitle = deriveDisplayTitle(title, liveBody),
            onDismiss = { showQuoteCardStudio = false },
        )
    }

    if (showTableBuilder) {
        VisualTableBuilderDialog(
            onInsertMarkdown = { mdTable -> insertAtCursor("\n$mdTable\n") },
            onDismiss = { showTableBuilder = false },
        )
    }

    if (showProofreadDialog) {
        val currentText = if (useSectionedMode) activeSectionDraft else bodyField.text
        val proofState by androidx.compose.runtime.produceState<Pair<Boolean, List<com.moryjin.moriyumi.core.data.ProofreadIssue>>>(
            initialValue = true to emptyList(),
            key1 = currentText,
        ) {
            value = true to emptyList()
            val analyzed = withContext(Dispatchers.Default) {
                VaelithProofreadingEngine.analyze(currentText)
            }
            value = false to analyzed
        }
        val (isProofAnalyzing, proofIssues) = proofState
        EditorProofreadDialog(
            issues = proofIssues,
            isAnalyzing = isProofAnalyzing,
            onApplyOne = { issue ->
                val fixed = VaelithProofreadingEngine.applyFix(currentText, issue)
                if (fixed != currentText) {
                    if (useSectionedMode) {
                        activeSectionDraft = fixed
                        activeSectionDirty = true
                    } else {
                        applyTextMutation(fixed, fixed.length.coerceAtMost(issue.start + issue.suggestion.length))
                    }
                }
            },
            onApplyAll = {
                val fixed = VaelithProofreadingEngine.applyAllFixes(currentText, proofIssues)
                if (fixed != currentText) {
                    if (useSectionedMode) {
                        activeSectionDraft = fixed
                        activeSectionDirty = true
                    } else {
                        applyTextMutation(fixed, fixed.length)
                    }
                    Toast.makeText(context, tr("تم تصحيح جميع الأخطاء اللغوية بنجاح"), Toast.LENGTH_SHORT).show()
                }
                showProofreadDialog = false
            },
            onDismiss = { showProofreadDialog = false },
        )
    }

    if (showPageStyleDialog) {
        EditorPageStyleDialog(
            currentPaperTint = settings.resolvedWritingPaperTint,
            currentLineSpacing = settings.resolvedWritingLineSpacing,
            currentTextAlign = settings.resolvedWritingTextAlign,
            currentFontFamily = settings.resolvedWritingFontFamily,
            focusParagraphMode = settings.focusParagraphMode,
            currentCounterMode = settings.resolvedCounterUnitMode,
            currentFontSizeSp = settings.fontSizeSp,
            onSelectPaperTint = { vm.setWritingPaperTint(it) },
            onSelectLineSpacing = { vm.setWritingLineSpacing(it) },
            onSelectTextAlign = { vm.setWritingTextAlign(it) },
            onSelectFontFamily = { vm.setWritingFontFamily(it) },
            onToggleFocusParagraph = { vm.setFocusParagraphMode(it) },
            onSelectCounterMode = { vm.setCounterUnitMode(it) },
            onChangeFontSize = { vm.setFontSize(it) },
            onDismiss = { showPageStyleDialog = false },
        )
    }

    if (showDocStatsDialog) {
        val currentText = bodyField.text
        WordStyleDocumentStatsDialog(
            text = currentText,
            onDismiss = { showDocStatsDialog = false },
        )
    }

    if (showAutoToc) {
        val headings = remember(bodyField.text) { NoteTextPowerEngine.extractTocHeadings(bodyField.text) }
        AutoTocDialog(
            headings = headings,
            onSelectHeading = { h ->
                val idx = bodyField.text.indexOf(h.title)
                if (idx >= 0) {
                    bodyField = bodyField.copy(selection = TextRange(idx))
                }
                if (isReadingMode) {
                    pendingScrollToHeading = h.title
                }
                showAutoToc = false
            },
            onDismiss = { showAutoToc = false },
        )
    }

    // Document Outline Bottom Sheet with REAL Scroll-to-Heading jump!
    if (showOutlineSheet) {
        EditorOutlineSheet(
            outline = asyncIndex.outline,
            onSelectHeading = { h ->
                isReadingMode = true
                showOutlineSheet = false
                pendingScrollToHeading = h.text
            },
            onDismiss = { showOutlineSheet = false },
        )
    }

    // Local Mini-Graph Bottom Sheet (computed lazily off-main only when opened)
    if (showLocalGraphSheet) {
        EditorLocalGraphSheet(
            noteId = noteId,
            vm = vm,
            onDoubleTapTarget = { targetId ->
                showLocalGraphSheet = false
                persistCurrent()
                onOpenNote(targetId)
            },
            onDismiss = { showLocalGraphSheet = false },
        )
    }

    // Local Version Snapshots History Sheet (with Visual Color Diff!)
    if (showSnapshotsSheet) {
        val liveBody = bodyField.text
        EditorSnapshotsSheet(
            snapshots = snapshots,
            currentContent = liveBody,
            onSaveSnapshotNow = {
                persistCurrent(recordVersionSnapshot = true)
                Toast.makeText(context, tr("تم حفظ لقطة الآن"), Toast.LENGTH_SHORT).show()
            },
            onRestoreSnapshot = { snap ->
                title = snap.title
                applyTextMutation(snap.content)
                showSnapshotsSheet = false
                Toast.makeText(context, tr("تمت استعادة هذه النسخة"), Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showSnapshotsSheet = false },
        )
    }

    // Folder Picker Sheet
    if (showFolderSheet) {
        EditorFolderPickerSheet(
            folders = folders,
            selectedFolderId = folderId,
            onSelectFolder = { chosen ->
                folderId = chosen
                showFolderSheet = false
            },
            onDismiss = { showFolderSheet = false },
        )
    }

    if (showAudioPermissionRationale) {
        EditorAudioPermissionRationaleDialog(
            onGrant = {
                showAudioPermissionRationale = false
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            },
            onDismiss = { showAudioPermissionRationale = false },
        )
    }

    // Export Note Sheet (PDF / Word .docx / Plain Text .txt / Markdown .md + Plant as Seed Tree)
    if (showExportSheet) {
        val safeBaseName = deriveDisplayTitle(title, bodyField.text)
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .take(40)
            .ifBlank { "vaelith_note" }
        val curLoaded = loadedNote
        EditorExportSheet(
            safeBaseName = safeBaseName,
            hasTreeId = !curLoaded?.treeId.isNullOrBlank(),
            showTreeAction = curLoaded != null && !curLoaded.isSecretLocked,
            onExportPdf = { filename ->
                showExportSheet = false
                vm.markExternalPickerOrShareInFlight()
                pdfExportLauncher.launch(filename)
            },
            onExportDocx = { filename ->
                showExportSheet = false
                vm.markExternalPickerOrShareInFlight()
                docxExportLauncher.launch(filename)
            },
            onExportTxt = { filename ->
                showExportSheet = false
                vm.markExternalPickerOrShareInFlight()
                txtExportLauncher.launch(filename)
            },
            onExportMd = { filename ->
                showExportSheet = false
                vm.markExternalPickerOrShareInFlight()
                mdExportLauncher.launch(filename)
            },
            onOpenBookCompiler = {
                showExportSheet = false
                persistCurrent()
                showBookCompiler = true
            },
            onTreeAction = {
                val cur = loadedNote
                showExportSheet = false
                if (cur != null && !cur.isSecretLocked) {
                    val fullBody = flushActiveSectionToBody()
                    scope.launch {
                        persistCurrentAndAwait()
                        val latest = loadedNote ?: cur
                        if (latest.treeId.isNullOrBlank()) {
                            val preSeedNote = latest.copy(title = title, content = fullBody, treeId = null)
                            vm.convertNoteToSeedTree(preSeedNote)
                            loadedNote = preSeedNote.copy(
                                treeId = preSeedNote.id,
                                parentNoteId = null,
                                treeWordGoal = com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine.DEFAULT_GOAL_SILVER,
                                treeVisualStyle = com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle.ORGANIC_TREE.name,
                            )
                            Toast.makeText(context, tr("أصبحت هذه الملاحظة بذرة في غابة الأفكار!"), Toast.LENGTH_SHORT).show()
                        } else {
                            val branchId = vm.growBranchNote(latest.copy(title = title, content = fullBody), tr("غصن جديد"))
                            Toast.makeText(context, tr("تم تفريع غصن فكرة جديد!"), Toast.LENGTH_SHORT).show()
                            onOpenNote(branchId)
                        }
                    }
                }
            },
            onDismiss = { showExportSheet = false },
        )
    }

    val lightboxImg = viewingImageLightbox
    if (lightboxImg != null) {
        ImageLightboxDialog(
            image = lightboxImg,
            onDelete = {
                viewingImageLightbox = null
                pendingDeleteAttachment = lightboxImg
            },
            onDismiss = { viewingImageLightbox = null },
        )
    }

    if (showBookCompiler) {
        BookCompilerDialog(
            vm = vm,
            initialFolderId = folderId,
            onDismiss = { showBookCompiler = false },
        )
    }

    // Insert Template Dialog
    if (showTemplatesDialog) {
        TemplatesPickerDialog(
            onDismiss = { showTemplatesDialog = false },
            onSelectTemplate = { tpl ->
                val expanded = MoriyumiKnowledgeEngine.expandTemplate(
                    template = tpl.bodyTemplate,
                    title = deriveDisplayTitle(title, bodyField.text),
                    dateKey = vm.todayDateKey(),
                    timeLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date()),
                    dayNameAr = vm.currentArabicDayName(),
                )
                insertAtCursor(if (bodyField.text.isBlank()) expanded else "\n\n$expanded")
            },
        )
    }
    } // end if (!isContentBlocked)
}

@Composable
private fun NoteEditorPropertiesSection(
    visible: Boolean,
    showProperties: Boolean,
    onToggleProperties: () -> Unit,
    wordCount: Int,
    charCount: Int,
    counterUnitMode: CounterUnitMode,
    onOpenDocStats: () -> Unit,
    readingMins: Int,
    hasUnsavedChanges: Boolean,
    autoSavedOnce: Boolean,
    isMassiveText: Boolean,
    useSectionedMode: Boolean,
    isPinned: Boolean,
    onTogglePinned: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    currentFolderName: String?,
    onOpenFolderSheet: () -> Unit,
    onOpenRename: () -> Unit,
    onToggleSectionedMode: () -> Unit,
    safeExportName: String,
    onExportDocx: (String) -> Unit,
    onExportPdf: (String) -> Unit,
    onExportMd: (String) -> Unit,
    onShare: () -> Unit,
    onTrash: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AnimatedVisibility(visible = visible) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleProperties)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AnimatedFolderChevron(expanded = showProperties, tint = c.muted)
                    Text(tr("خصائص وتصدير"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenDocStats)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        when (counterUnitMode) {
                            CounterUnitMode.WORDS -> {
                                RollingOdometerText(value = wordCount, suffix = tr("كلمة"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                            }
                            CounterUnitMode.CHARACTERS -> {
                                RollingOdometerText(value = charCount, suffix = tr("حرف"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                            }
                            CounterUnitMode.BOTH -> {
                                RollingOdometerText(value = wordCount, suffix = tr("كلمة"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                                Text("·", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                RollingOdometerText(value = charCount, suffix = tr("حرف"), style = MaterialTheme.typography.labelSmall, color = c.secondary)
                            }
                        }
                    }
                    Text(trf("· ~%1\$s د", readingMins), style = MaterialTheme.typography.labelSmall, color = c.muted)
                    Text(
                        text = if (hasUnsavedChanges) tr("· جارٍ الحفظ…") else if (autoSavedOnce) tr("· ✓ محفوظ تلقائياً") else tr("· حفظ تلقائي"),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasUnsavedChanges) c.primary else c.success,
                        maxLines = 1,
                    )
                    if (isMassiveText) {
                        AtelierChip(
                            label = if (useSectionedMode) tr("أقسام ذكية") else tr("نص ضخم"),
                            containerColor = c.secondarySoft,
                            contentColor = c.secondary,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onTogglePinned, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.PushPin, contentDescription = tr("تثبيت"), tint = if (isPinned) c.primary else c.muted, modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
                        Icon(if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, contentDescription = tr("مفضلة"), tint = if (isFavorite) c.primary else c.muted, modifier = Modifier.size(15.dp))
                    }
                }
            }

            AnimatedVisibility(
                visible = showProperties,
                enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
                exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
            ) {
                AtelierCard(
                    containerColor = c.surface.copy(alpha = 0.85f),
                    contentPadding = PaddingValues(12.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpenFolderSheet).padding(4.dp),
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Text(currentFolderName ?: tr("اختر مجلداً"), style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        }
                        OutlinedButton(
                            onClick = onOpenRename,
                            border = BorderStroke(1.dp, c.border),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(tr("تسمية الملاحظة"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                        }
                    }

                    if (isMassiveText) {
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onToggleSectionedMode,
                            border = BorderStroke(1.dp, c.secondary),
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            Text(
                                text = if (useSectionedMode) tr("التبديل إلى التحرير المتصل للنص الكامل") else tr("تفعيل التحرير بالأقسام الذكي (أسرع للنصوص الضخمة)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.secondary,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            OutlinedButton(
                                onClick = { onExportDocx(safeExportName) },
                                border = BorderStroke(1.dp, c.primary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Word (.docx)", style = MaterialTheme.typography.labelSmall, color = c.primary)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { onExportPdf(safeExportName) },
                                border = BorderStroke(1.dp, c.secondary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.secondary, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PDF", style = MaterialTheme.typography.labelSmall, color = c.secondary)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = { onExportMd(safeExportName) },
                                border = BorderStroke(1.dp, c.border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Text("Markdown (.md)", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onShare,
                                border = BorderStroke(1.dp, c.border),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("مشاركة"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            }
                        }
                        item {
                            OutlinedButton(
                                onClick = onTrash,
                                border = BorderStroke(1.dp, c.error.copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("حذف"), style = MaterialTheme.typography.labelSmall, color = c.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NoteEditorUnifiedTopToolbar(
    visible: Boolean,
    isReadingMode: Boolean,
    simpleMode: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    isRecording: Boolean,
    isSpeaking: Boolean,
    isChecklist: Boolean,
    hasCustomPaperTint: Boolean,
    hasFolder: Boolean,
    isFindOpen: Boolean,
    isFocusActive: Boolean,
    currentTextAlign: WritingTextAlign,
    onSelectTextAlign: (WritingTextAlign) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onInsert: (String) -> Unit,
    onVoiceDictation: () -> Unit,
    onOpenProofread: () -> Unit,
    onOpenPageStyle: () -> Unit,
    onOpenDocStats: () -> Unit,
    onAttachPdfBook: () -> Unit,
    onOpenTemplates: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onOpenOutline: () -> Unit,
    onOpenFolder: () -> Unit,
    onOpenExport: () -> Unit,
    onToggleSpeak: () -> Unit,
    onOpenPowerProperties: () -> Unit,
    onToggleChecklist: () -> Unit,
    onOpenQuoteCard: () -> Unit,
    onOpenNeonTools: () -> Unit,
    onOpenFocusTimer: () -> Unit,
    onOpenLocalGraph: () -> Unit,
    onOpenSnapshots: () -> Unit,
    onToggleVoice: () -> Unit,
    onOpenTableBuilder: () -> Unit,
    onPasteImage: () -> Unit,
    onInsertTimeMarker: () -> Unit,
    onAttachFile: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDeleteNote: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
        exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
    ) {
        Surface(
            color = c.surface,
            border = BorderStroke(1.dp, c.border.copy(alpha = 0.75f)),
            shadowElevation = 2.dp,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
        ) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isReadingMode) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (canUndo) c.primary.copy(alpha = 0.16f) else c.background.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, if (canUndo) c.primary.copy(alpha = 0.45f) else c.border),
                            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = canUndo, onClick = onUndo),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = tr("تراجع"), tint = if (canUndo) c.primary else c.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (canRedo) c.primary.copy(alpha = 0.16f) else c.background.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, if (canRedo) c.primary.copy(alpha = 0.45f) else c.border),
                            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = canRedo, onClick = onRedo),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = tr("إعادة"), tint = if (canRedo) c.primary else c.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                item { RibbonActionChip(icon = Icons.Rounded.AutoAwesome, label = tr("التنسيق"), highlight = true, onClick = onOpenNeonTools) }
                item { RibbonActionChip(icon = Icons.Rounded.FormatColorFill, label = tr("الورقة"), highlight = hasCustomPaperTint, onClick = onOpenPageStyle) }
                item {
                    val alignChoices = listOf(
                        WritingTextAlign.RIGHT to "يمين",
                        WritingTextAlign.CENTER to "وسط",
                        WritingTextAlign.LEFT to "يسار",
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.background.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, c.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            alignChoices.forEach { (al, lbl) ->
                                val active = currentTextAlign == al
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (active) c.primary.copy(alpha = 0.22f) else Color.Transparent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .focusProperties { canFocus = false }
                                        .clickable { onSelectTextAlign(al) },
                                ) {
                                    Text(
                                        text = tr(lbl),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (active) c.primary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (!isReadingMode) {
                    item { RibbonActionChip(icon = Icons.Rounded.RecordVoiceOver, label = tr("إملاء"), highlight = true, onClick = onVoiceDictation) }
                    item { RibbonActionChip(icon = Icons.Rounded.Spellcheck, label = tr("تدقيق"), highlight = true, onClick = onOpenProofread) }
                    item { RibbonActionChip(icon = Icons.Rounded.AutoStories, label = tr("قالب"), onClick = onOpenTemplates) }
                }
                item { RibbonActionChip(icon = Icons.Rounded.PictureAsPdf, label = tr("كتاب PDF"), onClick = onAttachPdfBook) }
                item { RibbonActionChip(icon = Icons.Rounded.Analytics, label = tr("إحصائيات"), onClick = onOpenDocStats) }
                item { RibbonActionChip(icon = Icons.Rounded.FindReplace, label = tr("بحث"), highlight = isFindOpen, onClick = onToggleFindReplace) }
                item { RibbonActionChip(icon = Icons.AutoMirrored.Rounded.FormatListBulleted, label = tr("فهرس"), onClick = onOpenOutline) }
                item { RibbonActionChip(icon = Icons.Rounded.Folder, label = tr("مجلد"), highlight = hasFolder, onClick = onOpenFolder) }
                item { RibbonActionChip(icon = Icons.Rounded.Share, label = tr("تصدير"), onClick = onOpenExport) }
                if (!isReadingMode) {
                    item { RibbonActionChip(icon = Icons.Rounded.Title, label = tr("عنوان")) { onInsert("\n## ") } }
                    item { RibbonActionChip(icon = Icons.Rounded.FormatBold, label = tr("عريض")) { onInsert(tr("**نص**")) } }
                    item { RibbonActionChip(icon = Icons.Rounded.FormatQuote, label = tr("اقتباس")) { onInsert("\n> ") } }
                    item { RibbonActionChip(icon = Icons.Rounded.CheckBox, label = tr("مهمة")) { onInsert("\n- [ ] ") } }
                    if (!simpleMode) {
                        item { RibbonActionChip(icon = Icons.Rounded.Link, label = tr("[[رابط]]"), highlight = true) { onInsert("[[") } }
                        item { RibbonActionChip(icon = Icons.Rounded.Info, label = tr("تنبيه")) { onInsert(tr("\n> [!tip] ملاحظة\n> ")) } }
                        item { RibbonActionChip(icon = Icons.Rounded.Code, label = tr("كود")) { onInsert("\n```\n\n```\n") } }
                        item { RibbonActionChip(icon = Icons.Rounded.HorizontalRule, label = tr("فاصل")) { onInsert("\n---\n") } }
                        item { RibbonActionChip(icon = Icons.Rounded.TableChart, label = tr("جدول"), onClick = onOpenTableBuilder) }
                    }
                    item {
                        RibbonActionChip(
                            icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            label = if (isRecording) tr("إيقاف") else tr("صوت"),
                            highlight = isRecording,
                            onClick = onToggleVoice,
                        )
                    }
                    if (isRecording) {
                        item { RibbonActionChip(icon = Icons.Rounded.Timer, label = tr("علامة وقت"), highlight = true, onClick = onInsertTimeMarker) }
                    }
                    if (!simpleMode) {
                        item { RibbonActionChip(icon = Icons.Rounded.ContentPaste, label = tr("لصق صورة"), onClick = onPasteImage) }
                    }
                    item { RibbonActionChip(icon = Icons.Rounded.AttachFile, label = tr("مرفق"), onClick = onAttachFile) }
                }
                item {
                    RibbonActionChip(
                        icon = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                        label = if (isSpeaking) tr("إيقاف") else tr("تلاوة صوتية"),
                        highlight = isSpeaking,
                        onClick = onToggleSpeak,
                    )
                }
                if (!simpleMode) {
                    item { RibbonActionChip(icon = Icons.Rounded.Tune, label = tr("خصائص"), onClick = onOpenPowerProperties) }
                    item {
                        RibbonActionChip(
                            icon = if (isChecklist) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            label = tr("قائمة مهام"),
                            highlight = isChecklist,
                            onClick = onToggleChecklist,
                        )
                    }
                    item { RibbonActionChip(icon = Icons.Rounded.AutoAwesome, label = tr("بطاقة اقتباس PNG"), onClick = onOpenQuoteCard) }
                    item { RibbonActionChip(icon = Icons.Rounded.Timer, label = tr("مؤقت"), highlight = isFocusActive, onClick = onOpenFocusTimer) }
                    item { RibbonActionChip(icon = Icons.Rounded.Hub, label = tr("الشبكة الموضعية"), onClick = onOpenLocalGraph) }
                    item { RibbonActionChip(icon = Icons.Rounded.History, label = tr("سجل النسخ"), onClick = onOpenSnapshots) }
                    if (!isReadingMode) {
                        item { RibbonActionChip(icon = Icons.Rounded.History, label = tr("لقطة"), onClick = onSaveSnapshot) }
                    }
                }
                item { RibbonActionChip(icon = Icons.Rounded.Delete, label = tr("حذف"), onClick = onDeleteNote) }
            }
        }
    }
}
