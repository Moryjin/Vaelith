package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items as gridItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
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
import com.moryjin.moriyumi.core.data.WikiLinkRef
import com.moryjin.moriyumi.core.model.AttachmentType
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
import com.moryjin.moriyumi.core.ui.components.VaelithLazyListFastScrubber
import com.moryjin.moriyumi.core.ui.components.VaelithLazyStaggeredGridFastScrubber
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

private enum class VaultNotesFilter(val label: String) {
    ALL("الكل"),
    PINNED("مثبّتة"),
    FAVORITES("المفضلة"),
    LINKED("مترابطة"),
}


private val LIST_EXCERPT_MD_REGEX = Regex("[#>`*]")
private val LIST_CALLOUT_PREFIX_REGEX = Regex("""\[![a-zA-Z]+\]\s*""")

private fun cleanSummaryExcerpt(raw: String, maxChars: Int): String =
    com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(raw)
        .take(maxChars)
        .replace(LIST_CALLOUT_PREFIX_REGEX, "")
        .replace(LIST_EXCERPT_MD_REGEX, "")
        .trim()

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NotesStudioScreen(
    vm: MoriyumiViewModel,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    onOpenDrawer: () -> Unit,
    onOpenQuickSwitcher: () -> Unit,
    onOpenTemplates: () -> Unit,
    onImportDocument: () -> Unit,
    onOpenNote: (String) -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenFocusTimer: () -> Unit = {},
    onOpenSoundscapes: () -> Unit = {},
    onOpenNeonStudios: () -> Unit = {},
    onOpenInkNotebooks: () -> Unit = {},
    enableSharedTransitions: Boolean = true,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val notes by vm.activeSummaries.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val vaultTags by vm.tags.collectAsStateWithLifecycle()
    val drawerFolderFilter by vm.selectedFolderFilter.collectAsStateWithLifecycle()
    val drawerTagFilter by vm.selectedInlineTagFilter.collectAsStateWithLifecycle()
    val selectedColorFilter by vm.selectedColorFilter.collectAsStateWithLifecycle()
    val customPlanets by vm.customPlanets.collectAsStateWithLifecycle()
    val solarPlanets = remember(customPlanets) { DefaultSolarSystem.mergeWithCustom(customPlanets) }

    var searchQuery by remember { mutableStateOf("") }
    var sqlSearchMatchedIds by remember { mutableStateOf<Set<String>?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showFilterPanel by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(VaultNotesFilter.ALL) }
    var notePendingDelete by remember { mutableStateOf<NoteSummary?>(null) }
    var notePendingMoveFolder by remember { mutableStateOf<NoteSummary?>(null) }
    var showQuickCreateFolder by remember { mutableStateOf(false) }
    var showQuickCreateNoteSheet by remember { mutableStateOf(false) }
    var showTitleFirstDialog by remember { mutableStateOf(false) }
    var newFolderNameDraft by remember { mutableStateOf("") }
    var newFolderColorDraft by remember { mutableStateOf("#A78BFA") }
    val vaultContext = LocalContext.current

    // H1: Run full-content SQL search off the Main thread with debounce; never read full content in list rows
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) {
            sqlSearchMatchedIds = null
        } else {
            delay(180L)
            sqlSearchMatchedIds = vm.searchActiveNoteIds(q).toHashSet()
        }
    }

    val folderById = remember(folders) { folders.associateBy { it.id } }
    val folderCounts = remember(notes) { notes.groupingBy { it.folderId }.eachCount() }

    val filtered = remember(notes, folders, vaultTags, searchQuery, sqlSearchMatchedIds, filter, drawerFolderFilter, drawerTagFilter, selectedColorFilter) {
        val matchingManualTagIds = if (drawerTagFilter != null) {
            vaultTags.filter { it.name.equals(drawerTagFilter, ignoreCase = true) }.map { it.id }.toSet()
        } else {
            emptySet()
        }
        val q = searchQuery.trim()
        val sqlHits = sqlSearchMatchedIds
        val usesPowerOps = q.contains(':') || q.contains('#') || q.contains('"') || q.startsWith('-') || q.contains(" -")
        val baseList = if (usesPowerOps) {
            com.moryjin.moriyumi.core.data.PowerSearchQueryParser.filterSummaries(
                summaries = notes.filterNot { it.isSecretLocked },
                rawQuery = q,
                folders = folders,
                tags = vaultTags,
            )
        } else {
            notes
        }
        baseList.filter { note ->
            val matchFolder = drawerFolderFilter == null || note.folderId == drawerFolderFilter
            val matchColor = selectedColorFilter == null || note.colorHex.equals(selectedColorFilter, ignoreCase = true)
            val matchTag = drawerTagFilter == null ||
                note.cachedInlineTags.any { it.equals(drawerTagFilter, ignoreCase = true) } ||
                (matchingManualTagIds.isNotEmpty() && note.tagIds.any { it in matchingManualTagIds })
            val matchTab = when (filter) {
                VaultNotesFilter.ALL -> true
                VaultNotesFilter.PINNED -> note.isPinned
                VaultNotesFilter.FAVORITES -> note.isFavorite
                VaultNotesFilter.LINKED -> note.cachedLinkCount > 0
            }
            val matchQuery = q.isBlank() || usesPowerOps ||
                (!note.isSecretLocked && (
                    note.title.contains(q, ignoreCase = true) ||
                        note.excerpt.contains(q, ignoreCase = true) ||
                        (sqlHits != null && note.id in sqlHits)
                    ))
            matchFolder && matchColor && matchTag && matchTab && matchQuery
        }
    }
    val kanbanGrouped = remember(filtered) { filtered.groupBy { it.kanbanStatus } }

    val activeAmbientPreset by vm.ambientSounds.activePreset.collectAsStateWithLifecycle()
    val hasActiveSoundscape = activeAmbientPreset != com.moryjin.moriyumi.media.AmbientSoundPreset.OFF
    val hasActiveFilter = filter != VaultNotesFilter.ALL || selectedColorFilter != null

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        MoriGlassBackdrop()

        Column(modifier = Modifier.fillMaxSize()) {
            // VÆLITH Architectural Top Bar: 2-tier calm header (zero stacked chrome clutter)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.size(36.dp),
                    onClick = onOpenDrawer,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Menu, contentDescription = tr("القائمة الجانبية"), tint = c.foreground, modifier = Modifier.size(19.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = drawerFolderFilter?.let { folderById[it]?.name } ?: tr(settings.vaultName),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RollingOdometerText(value = filtered.size, suffix = tr("ملاحظة"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        if (drawerTagFilter != null) {
                            Text("· #$drawerTagFilter", style = MaterialTheme.typography.labelSmall, color = c.primary)
                        }
                    }
                }
                // Dedicated Standalone Soundscape Hub button (W1.6 — independent from note properties)
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (hasActiveSoundscape) c.primary.copy(alpha = 0.22f) else c.surface,
                    border = BorderStroke(1.dp, if (hasActiveSoundscape) c.primary else c.border),
                    modifier = Modifier.size(36.dp),
                    onClick = onOpenSoundscapes,
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = tr("أصوات التركيز"),
                            tint = if (hasActiveSoundscape) c.primary else c.foreground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (!settings.simpleModeEnabled) {
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.size(36.dp),
                        onClick = onOpenNeonStudios,
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = tr("أدوات فاليث"),
                                tint = c.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                // Filter & Color Tray Toggle (keeps filter/swatch controls out of sight until needed)
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (showFilterPanel || hasActiveFilter) c.primary.copy(alpha = 0.16f) else c.surface,
                    border = BorderStroke(1.dp, if (showFilterPanel || hasActiveFilter) c.primary.copy(alpha = 0.55f) else c.border),
                    modifier = Modifier.size(36.dp),
                    onClick = { showFilterPanel = !showFilterPanel },
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = tr("تصفية وألوان"),
                            tint = if (showFilterPanel || hasActiveFilter) c.primary else c.foreground,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                // Expandable Search Toggle
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (showSearchBar) c.primary.copy(alpha = 0.16f) else c.surface,
                    border = BorderStroke(1.dp, if (showSearchBar) c.primary.copy(alpha = 0.55f) else c.border),
                    modifier = Modifier.size(36.dp),
                    onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) searchQuery = ""
                    },
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = tr("بحث"),
                            tint = if (showSearchBar) c.primary else c.foreground,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }

            // Expandable Search Bar (appears cleanly only when needed)
            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(tween(180)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
            ) {
                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    AtelierSearchBar(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = tr("ابحث في ملاحظاتك والوسوم #..."),
                    )
                }
            }

            // Tier 2: Crisp Architectural Folders Rail
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "fld-all") {
                    val active = drawerFolderFilter == null && drawerTagFilter == null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) c.primary.copy(alpha = 0.16f) else c.surface,
                        border = BorderStroke(1.dp, if (active) c.primary.copy(alpha = 0.55f) else c.border),
                        onClick = { vm.clearWorkspaceFilters() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = tr("الكل"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) c.primary else c.foreground,
                            )
                            Text("${notes.size}", style = MaterialTheme.typography.labelSmall, color = c.muted)
                        }
                    }
                }
                items(folders, key = { "home-fld-${it.id}" }) { fld ->
                    val active = drawerFolderFilter == fld.id
                    val fColor = parseHexColor(fld.colorHex, c.primary)
                    val count = folderCounts[fld.id] ?: 0
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) fColor.copy(alpha = 0.18f) else c.surface,
                        border = BorderStroke(1.dp, if (active) fColor.copy(alpha = 0.65f) else c.border),
                        onClick = { vm.selectFolderFilter(if (active) null else fld.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = fColor, modifier = Modifier.size(14.dp))
                            Text(
                                text = fld.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) fColor else c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text("$count", style = MaterialTheme.typography.labelSmall, color = c.muted)
                        }
                    }
                }
                item(key = "fld-add") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, c.border),
                        onClick = {
                            newFolderNameDraft = ""
                            showQuickCreateFolder = true
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = tr("مجلد جديد"), tint = c.muted, modifier = Modifier.size(14.dp))
                            Text(tr("مجلد"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                    }
                }
            }

            // Collapsible Filter + Color Swatch Tray (zero permanent vertical clutter!)
            AnimatedVisibility(
                visible = showFilterPanel,
                enter = expandVertically(tween(180)) + fadeIn(tween(140)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Filter Pills
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(VaultNotesFilter.entries) { f ->
                                val active = filter == f
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.primary.copy(alpha = 0.18f) else c.background.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, if (active) c.primary.copy(alpha = 0.55f) else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { filter = f },
                                ) {
                                    Text(
                                        text = tr(f.label),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primary else c.muted,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        // Color Filter Row + Explicit View Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(end = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                item(key = "col-all") {
                                    val active = selectedColorFilter == null
                                    Surface(
                                        shape = CircleShape,
                                        color = if (active) c.primary.copy(alpha = 0.18f) else c.background,
                                        border = BorderStroke(1.2.dp, if (active) c.primary else c.border),
                                        modifier = Modifier.size(24.dp).clip(CircleShape).clickable { vm.setColorFilter(null) },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(tr("كل"), style = MaterialTheme.typography.labelSmall, color = if (active) c.primary else c.muted)
                                        }
                                    }
                                }
                                items(NoteColorPalette.ALL.filter { it.hex != null }, key = { it.id }) { swatch ->
                                    val hex = swatch.hex ?: return@items
                                    val col = parseHexColor(hex, c.primary)
                                    val active = selectedColorFilter.equals(hex, ignoreCase = true)
                                    Surface(
                                        shape = CircleShape,
                                        color = col,
                                        border = if (active) BorderStroke(2.2.dp, c.foreground) else BorderStroke(1.dp, c.border.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .size(if (active) 24.dp else 20.dp)
                                            .clip(CircleShape)
                                            .clickable { vm.setColorFilter(hex) },
                                    ) {}
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    Triple("LIST", Icons.AutoMirrored.Rounded.ViewList, tr("قائمة")),
                                    Triple("GRID", Icons.Rounded.GridView, tr("شبكة")),
                                    Triple("KANBAN", Icons.Rounded.ViewWeek, tr("كانبان")),
                                ).forEach { (mode, icon, desc) ->
                                    val active = settings.homeViewMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (active) c.primary.copy(alpha = 0.20f) else Color.Transparent,
                                        border = BorderStroke(1.dp, if (active) c.primary.copy(alpha = 0.5f) else c.border.copy(alpha = 0.6f)),
                                        modifier = Modifier.clip(RoundedCornerShape(9.dp)).clickable { vm.setHomeViewMode(mode) },
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = desc,
                                            tint = if (active) c.primary else c.muted,
                                            modifier = Modifier.padding(6.dp).size(15.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quiet 1-line active-filter summary pill when panel is collapsed
            if (!showFilterPanel && hasActiveFilter) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (filter != VaultNotesFilter.ALL) {
                        AtelierChip(label = tr(filter.label), containerColor = c.surfaceTint, contentColor = c.primary)
                    }
                    if (selectedColorFilter != null) {
                        AtelierChip(label = tr("تصفية لونية"), containerColor = c.surfaceTint, contentColor = c.primary)
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            filter = VaultNotesFilter.ALL
                            vm.setColorFilter(null)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(tr("مسح التصفية"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val nowMs = remember(filtered.size) { System.currentTimeMillis() }
            val bodyModeKey = when {
                filtered.isEmpty() -> "EMPTY"
                settings.simpleModeEnabled -> "LIST"
                else -> settings.homeViewMode
            }

            AnimatedContent(
                targetState = bodyModeKey,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                    } else {
                        (fadeIn(tween(200, easing = MoriyumiMotion.EaseOut)) + scaleIn(initialScale = 0.975f, animationSpec = tween(220, easing = MoriyumiMotion.EaseOut)))
                            .togetherWith(fadeOut(tween(130, easing = MoriyumiMotion.EaseOut)) + scaleOut(targetScale = 0.985f, animationSpec = tween(130)))
                    }
                },
                label = "notesViewModeTransition",
            ) { activeMode ->
            if (activeMode == "EMPTY") {
                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    AtelierEmptyState(
                        title = if (searchQuery.isNotBlank() || selectedColorFilter != null) tr("لا توجد نتائج مطابقة") else tr("خزنتك جاهزة لأول فكرة"),
                        subtitle = tr("أنشئ ملاحظة نصية أو قائمة مهام أو دفتر حبر، أو استورد ملف Word / PDF / Markdown دون إنترنت."),
                        actionLabel = tr("إنشاء ملاحظة جديدة"),
                        onAction = { showQuickCreateNoteSheet = true },
                    )
                }
            } else if (activeMode == "KANBAN") {
                // 3-Column Offline Kanban Board (💡 أفكار · ⚡ قيد العمل · ✅ مكتمل)
                LazyRow(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(KanbanStatus.entries, key = { it.name }) { columnStatus ->
                        val colNotes = kanbanGrouped[columnStatus].orEmpty()
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = c.surface.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.width(276.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${columnStatus.badgeEmoji} ${tr(columnStatus.labelAr)}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.foreground,
                                    )
                                    AtelierChip(label = "${colNotes.size}", containerColor = c.surfaceTint, contentColor = c.primary)
                                }
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(colNotes, key = { "kb-${it.id}" }) { note ->
                                        val tintColor = note.colorHex?.let { parseHexColor(it, c.primary) }
                                        val sealed = (note.timeCapsuleUnlockAtMs ?: 0L) > nowMs
                                        AtelierCard(
                                            containerColor = tintColor?.copy(alpha = 0.16f) ?: c.surface,
                                            borderColor = tintColor?.copy(alpha = 0.55f) ?: c.border,
                                            contentPadding = PaddingValues(12.dp),
                                            onClick = {
                                                vm.openTab(note.id)
                                                onOpenNote(note.id)
                                            },
                                        ) {
                                            Text(
                                                text = if (note.isSecretLocked) tr("ملاحظة سرّية") else "${note.moodEmoji?.plus(" ") ?: ""}${deriveDisplayTitle(note.title, note.excerpt)}",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = c.foreground,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = when {
                                                    sealed -> tr("كبسولة زمنية مختومة")
                                                    note.isSecretLocked -> tr("ملاحظة سرّية محمية")
                                                    note.noteKind == NoteKind.CHECKLIST -> trf("%1\$s / %2\$s مهام منجزة", note.cachedChecklistDone, note.cachedChecklistTotal)
                                                    else -> cleanSummaryExcerpt(note.excerpt, 90).ifBlank { tr("ملاحظة فارغة") }
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.muted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!note.isSecretLocked) {
                                                Spacer(modifier = Modifier.height(8.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    KanbanStatus.entries.filter { it != columnStatus }.forEach { nextStatus ->
                                                        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                                                        val movingForward = nextStatus.ordinal > columnStatus.ordinal
                                                        val moveArrow = if (isRtl) {
                                                            if (movingForward) "←" else "→"
                                                        } else {
                                                            if (movingForward) "→" else "←"
                                                        }
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = c.surfaceTint,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .clickable { vm.updateNoteKanbanStatus(note.id, nextStatus) },
                                                        ) {
                                                            Text(
                                                                text = "$moveArrow ${nextStatus.badgeEmoji}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = c.primary,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            )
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
                }
            } else if (activeMode == "GRID") {
                // 2-Column Masonry Sticky Mori Glass Grid (zero empty vertical row voids!)
                val notesGridState = rememberLazyStaggeredGridState()
                val smoothFling = rememberVaelithSmoothFlingBehavior()
                Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    state = notesGridState,
                    flingBehavior = smoothFling,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    gridItems(filtered, key = { "grid-${it.id}" }) { note ->
                        val tintColor = note.colorHex?.let { parseHexColor(it, c.primary) }
                        val sealed = (note.timeCapsuleUnlockAtMs ?: 0L) > nowMs
                        AtelierCard(
                            modifier = if (reduceMotion) Modifier else Modifier.animateItem(
                                fadeInSpec = tween(180, easing = MoriyumiMotion.EaseOut),
                                placementSpec = MoriyumiMotion.snappySpring(),
                            ),
                            containerColor = tintColor?.copy(alpha = 0.18f) ?: if (note.isPinned) c.surfaceTint.copy(alpha = 0.72f) else c.surface,
                            borderColor = tintColor?.copy(alpha = 0.6f) ?: if (note.isPinned) c.primary.copy(alpha = 0.45f) else c.border,
                            contentPadding = PaddingValues(13.dp),
                            onClick = {
                                vm.openTab(note.id)
                                onOpenNote(note.id)
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (note.isSecretLocked) tr("ملاحظة سرّية") else "${note.moodEmoji?.plus(" ") ?: ""}${deriveDisplayTitle(note.title, note.excerpt)}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                    ),
                                    color = c.foreground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (note.isPinned) {
                                    Icon(Icons.Rounded.PushPin, contentDescription = null, tint = tintColor ?: c.primary, modifier = Modifier.size(14.dp))
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when {
                                    sealed -> tr("كبسولة زمنية مختومة")
                                    note.isSecretLocked -> tr("ملاحظة سرّية محمية")
                                    note.noteKind == NoteKind.CHECKLIST -> trf("قائمة مهام (%1\$s/%2\$s)", note.cachedChecklistDone, note.cachedChecklistTotal)
                                    else -> cleanSummaryExcerpt(note.excerpt, 120).ifBlank { tr("اضغط للكتابة...") }
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                ),
                                color = if (tintColor != null) c.foreground.copy(alpha = 0.84f) else c.muted,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            val planetLabel = solarPlanets.firstOrNull { it.id == note.planetId }?.nameAr
                            if (planetLabel != null) {
                                Text(
                                    text = tr(planetLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tintColor ?: c.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                VaelithLazyStaggeredGridFastScrubber(
                    staggeredState = notesGridState,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(bottom = 112.dp),
                    bubbleLabelProvider = { f -> VaelithFastScrubberMath.formatItemCounter(f, filtered.size) },
                )
                }
            } else {
                // Notes Feed with Swipe Gestures, ColorNote Tints & Tapped-Item Shared-Element Morph (H2)
                var transitioningNoteId by remember { mutableStateOf<String?>(null) }
                val notesListState = rememberLazyListState()
                val smoothFling = rememberVaelithSmoothFlingBehavior()
                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = notesListState,
                    flingBehavior = smoothFling,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        items = filtered,
                        key = { _, n -> n.id },
                        contentType = { _, _ -> "note_card" },
                    ) { index, note ->
                        val folder = note.folderId?.let { folderById[it] }
                        val tintColor = note.colorHex?.let { parseHexColor(it, c.primary) }
                        val sealed = (note.timeCapsuleUnlockAtMs ?: 0L) > nowMs
                        val excerptSample = remember(note.id, note.updatedAtMs, note.isSecretLocked, sealed) {
                            when {
                                sealed -> tr("كبسولة زمنية مختومة — ستُفتح في موعدها المحدد")
                                note.isSecretLocked -> tr("ملاحظة سرّية محمية — اضغط لفتح الخزنة")
                                note.noteKind == NoteKind.CHECKLIST -> trf("قائمة مهام تفاعلية (%1\$s / %2\$s منجز)", note.cachedChecklistDone, note.cachedChecklistTotal)
                                else -> cleanSummaryExcerpt(note.excerpt, 240)
                            }
                        }
                        val noteWordCount = note.cachedWordCount
                        val wikiLinksCount = if (note.isSecretLocked || sealed) 0 else note.cachedLinkCount
                        val inlineTags = remember(note.id, note.updatedAtMs, note.isSecretLocked, sealed, vaultTags) {
                            if (note.isSecretLocked || sealed) {
                                emptyList()
                            } else {
                                val tagNameById = vaultTags.associate { it.id to it.name.trim().removePrefix("#") }
                                val seen = LinkedHashSet<String>()
                                val merged = ArrayList<String>()
                                note.cachedInlineTags.forEach { raw ->
                                    val clean = raw.trim().removePrefix("#")
                                    if (clean.isNotEmpty() && seen.add(clean.lowercase(java.util.Locale.ROOT))) merged.add(clean)
                                }
                                note.tagIds.mapNotNull { tagNameById[it] }.forEach { clean ->
                                    if (clean.isNotEmpty() && seen.add(clean.lowercase(java.util.Locale.ROOT))) merged.add(clean)
                                }
                                merged.take(3)
                            }
                        }

                        // H2: Apply sharedBounds ONLY to the tapped note so fast flings pay zero shared-element tracking cost
                        val cardModifier = with(sharedTransitionScope) {
                            if (reduceMotion || !enableSharedTransitions || transitioningNoteId != note.id) {
                                Modifier
                            } else {
                                Modifier.sharedBounds(
                                    sharedContentState = rememberSharedContentState(key = "note-card-${note.id}"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                    boundsTransform = { _, _ -> MoriyumiMotion.heroSpring() },
                                )
                            }
                        }

                        val animItemMod = if (reduceMotion) Modifier else Modifier.animateItem(
                            fadeInSpec = tween(180, easing = MoriyumiMotion.EaseOut),
                            placementSpec = MoriyumiMotion.snappySpring(),
                        )
                        StaggeredReveal(index = index, modifier = cardModifier.then(animItemMod)) {
                            SwipeableNoteActionRow(
                                isPinned = note.isPinned,
                                onSwipePin = { vm.togglePinById(note.id) },
                                onSwipeTrash = { notePendingDelete = note },
                            ) {
                                AtelierCard(
                                    containerColor = tintColor?.copy(alpha = 0.16f)
                                        ?: if (note.isPinned) c.surfaceTint.copy(alpha = 0.72f) else c.surface,
                                    borderColor = tintColor?.copy(alpha = 0.55f)
                                        ?: if (note.isPinned) c.primary.copy(alpha = 0.45f) else c.border,
                                    contentPadding = PaddingValues(15.dp),
                                    onClick = {
                                        transitioningNoteId = note.id
                                        vm.openTab(note.id)
                                        onOpenNote(note.id)
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            if (note.isPinned) {
                                                Icon(Icons.Rounded.PushPin, contentDescription = null, tint = tintColor ?: c.primary, modifier = Modifier.size(16.dp))
                                            }
                                            if (note.isSecretLocked) {
                                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.secondary, modifier = Modifier.size(15.dp))
                                            }
                                            Text(
                                                text = if (note.isSecretLocked) tr("ملاحظة سرّية") else "${note.moodEmoji?.plus(" ") ?: ""}${deriveDisplayTitle(note.title, note.excerpt)}",
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                                ),
                                                color = c.foreground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            if (!note.isSecretLocked) {
                                                IconButton(onClick = { notePendingMoveFolder = note }, modifier = Modifier.size(30.dp)) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Folder,
                                                        contentDescription = tr("نقل إلى مجلد"),
                                                        tint = if (folder != null) parseHexColor(folder.colorHex, c.secondary) else c.muted,
                                                        modifier = Modifier.size(17.dp),
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { vm.toggleFavoriteById(note.id) }, modifier = Modifier.size(30.dp)) {
                                                Icon(
                                                    imageVector = if (note.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                    contentDescription = tr("مفضلة"),
                                                    tint = if (note.isFavorite) c.primary else c.muted,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                            IconButton(onClick = { notePendingDelete = note }, modifier = Modifier.size(30.dp)) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = tr("حذف الملاحظة"),
                                                    tint = c.error.copy(alpha = 0.78f),
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                    }

                                    if (excerptSample.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = excerptSample,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                            ),
                                            color = if (tintColor != null) c.foreground.copy(alpha = 0.84f) else c.muted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    // H9: Plain Row instead of nested LazyRow (eliminates SubcomposeLayout + LazyListState per card!)
                                    val hasBadges = folder != null || note.kanbanStatus != KanbanStatus.IDEA || noteWordCount >= 500 || wikiLinksCount > 0 || inlineTags.isNotEmpty()
                                    if (hasBadges) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            if (folder != null) {
                                                val fColor = parseHexColor(folder.colorHex, c.primary)
                                                AtelierChip(
                                                    label = folder.name,
                                                    containerColor = fColor.copy(alpha = 0.14f),
                                                    contentColor = fColor,
                                                )
                                            }
                                            if (note.kanbanStatus != KanbanStatus.IDEA) {
                                                AtelierChip(
                                                    label = tr(note.kanbanStatus.labelAr),
                                                    containerColor = c.secondarySoft,
                                                    contentColor = c.secondary,
                                                )
                                            }
                                            if (noteWordCount >= 500) {
                                                AtelierChip(
                                                    label = trf("%1\$s كلمة", noteWordCount),
                                                    containerColor = c.secondarySoft,
                                                    contentColor = c.secondary,
                                                )
                                            }
                                            if (wikiLinksCount > 0) {
                                                AtelierChip(
                                                    label = trf("%1\$s رابط", wikiLinksCount),
                                                    containerColor = c.surfaceTint,
                                                    contentColor = c.primary,
                                                )
                                            }
                                            inlineTags.take(2).forEach { tag ->
                                                AtelierChip(
                                                    label = "\u2066#$tag\u2069",
                                                    containerColor = c.background.copy(alpha = 0.7f),
                                                    contentColor = c.muted,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                VaelithLazyListFastScrubber(
                    listState = notesListState,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(bottom = 112.dp),
                    bubbleLabelProvider = { f -> VaelithFastScrubberMath.formatItemCounter(f, filtered.size) },
                )
                }
            }
            }
        }

        val fabInteraction = remember { MutableInteractionSource() }
        FloatingActionButton(
            onClick = {
                if (settings.simpleModeEnabled) {
                    if (settings.askTitleBeforeNewNote) {
                        showTitleFirstDialog = true
                    } else {
                        scope.launch {
                            val id = vm.createNewNote(folderId = drawerFolderFilter)
                            onOpenNote(id)
                        }
                    }
                } else {
                    showQuickCreateNoteSheet = true
                }
            },
            interactionSource = fabInteraction,
            containerColor = c.primary,
            contentColor = c.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .then(
                    if (enableSharedTransitions && !settings.simpleModeEnabled) {
                        Modifier.padding(end = 20.dp, bottom = 92.dp)
                    } else {
                        Modifier.padding(end = 20.dp, bottom = 20.dp)
                    },
                )
                .tactilePressScale(fabInteraction, pressedScale = 0.94f),
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = tr("إنشاء جديد"), modifier = Modifier.size(22.dp))
        }

        // VÆLITH 3-Way Quick Create Dialog (Clean Vector Icons, Zero Emoji Clutter)
        if (showQuickCreateNoteSheet) {
            AlertDialog(
                onDismissRequest = { showQuickCreateNoteSheet = false },
                containerColor = c.surface,
                title = { Text(tr("إنشاء في خزنتك"), color = c.foreground, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AtelierCard(
                            containerColor = c.surfaceTint.copy(alpha = 0.65f),
                            borderColor = c.primary.copy(alpha = 0.45f),
                            contentPadding = PaddingValues(14.dp),
                            onClick = {
                                showQuickCreateNoteSheet = false
                                if (settings.askTitleBeforeNewNote) {
                                    showTitleFirstDialog = true
                                } else {
                                    scope.launch {
                                        val id = vm.createNewNote(folderId = drawerFolderFilter)
                                        onOpenNote(id)
                                    }
                                }
                            },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("ملاحظة نصية"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    Text(tr("كتابة حرة تدعم الروابط [[...]] والبطاقات والجداول"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                        }
                        AtelierCard(
                            containerColor = c.secondarySoft.copy(alpha = 0.45f),
                            borderColor = c.border,
                            contentPadding = PaddingValues(14.dp),
                            onClick = {
                                showQuickCreateNoteSheet = false
                                scope.launch {
                                    val id = vm.createChecklistNote(folderId = drawerFolderFilter)
                                    onOpenNote(id)
                                }
                            },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.CheckBox, contentDescription = null, tint = c.secondary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("قائمة مهام تفاعلية"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    Text(tr("مربعات إنجاز وفرز تلقائي للمهام المنجزة"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                        }
                        AtelierCard(
                            containerColor = c.background.copy(alpha = 0.5f),
                            borderColor = c.border,
                            contentPadding = PaddingValues(14.dp),
                            onClick = {
                                showQuickCreateNoteSheet = false
                                onOpenInkNotebooks()
                            },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null, tint = c.foreground, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("دفتر حبر وقلم متعدد الصفحات"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    Text(tr("ورق مسطّر أو شبكي أو كورنيل مع شريط المذاكرة"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showQuickCreateNoteSheet = false }) { Text(tr("إغلاق"), color = c.muted) }
                },
            )
        }

        if (showTitleFirstDialog) {
            NewNoteTitleFirstDialog(
                onConfirmCreate = { explicitTitle, tpl ->
                    showTitleFirstDialog = false
                    scope.launch {
                        val id = vm.createNoteWithTitleAndTemplate(
                            explicitTitle = explicitTitle,
                            template = tpl,
                            folderId = drawerFolderFilter,
                        )
                        onOpenNote(id)
                    }
                },
                onOpenAllTemplates = {
                    showTitleFirstDialog = false
                    onOpenTemplates()
                },
                onDismiss = { showTitleFirstDialog = false },
            )
        }

        val toDelete = notePendingDelete
        if (toDelete != null) {
            AlertDialog(
                onDismissRequest = { notePendingDelete = null },
                containerColor = c.surface,
                title = { Text(tr("تأكيد حذف الملاحظة"), color = c.foreground) },
                text = {
                    val targetTitle = if (toDelete.isSecretLocked) tr("ملاحظة سرّية") else deriveDisplayTitle(toDelete.title, toDelete.excerpt)
                    Text(
                        text = trf("هل تريد نقل «%1\$s» إلى سلة المحذوفات؟ يمكنك استعادتها لاحقاً من السلة.", targetTitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            vm.moveToTrashById(toDelete.id)
                            notePendingDelete = null
                            Toast.makeText(vaultContext, tr("تم نقل الملاحظة إلى سلة المحذوفات"), Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                    ) { Text(tr("حذف")) }
                },
                dismissButton = {
                    TextButton(onClick = { notePendingDelete = null }) { Text(tr("إلغاء"), color = c.muted) }
                },
            )
        }

        // Quick Create Folder Dialog (right from Home Folder Rail!)
        if (showQuickCreateFolder) {
            val folderSwatches = listOf("#7BE3FF", "#F5C469", "#A882FF", "#66E6B0", "#FF8EA1", "#60A5FA")
            AlertDialog(
                onDismissRequest = { showQuickCreateFolder = false },
                containerColor = c.surface,
                title = { Text(tr("إنشاء مجلد جديد"), color = c.foreground) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = newFolderNameDraft,
                            onValueChange = { newFolderNameDraft = it },
                            singleLine = true,
                            placeholder = { Text(tr("مثلاً: الدراسة، الرواية، العمل..."), color = c.muted) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            folderSwatches.forEach { hex ->
                                val col = parseHexColor(hex, c.primary)
                                val selected = newFolderColorDraft == hex
                                Surface(
                                    shape = CircleShape,
                                    color = col,
                                    border = if (selected) BorderStroke(2.5.dp, c.foreground) else null,
                                    modifier = Modifier.size(28.dp).clip(CircleShape).clickable { newFolderColorDraft = hex },
                                ) {}
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newFolderNameDraft.isNotBlank()) {
                                vm.createFolder(newFolderNameDraft, newFolderColorDraft)
                                showQuickCreateFolder = false
                                Toast.makeText(vaultContext, tr("تم إنشاء المجلد"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text(tr("إنشاء")) }
                },
                dismissButton = {
                    TextButton(onClick = { showQuickCreateFolder = false }) { Text(tr("إلغاء"), color = c.muted) }
                },
            )
        }

        // 1-Tap Move Note To Folder Dialog
        val toMove = notePendingMoveFolder
        if (toMove != null) {
            AlertDialog(
                onDismissRequest = { notePendingMoveFolder = null },
                containerColor = c.surface,
                title = { Text(tr("نقل الملاحظة إلى مجلد"), color = c.foreground) },
                text = {
                    Column(
                        modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (toMove.folderId == null) c.surfaceTint else c.background.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, if (toMove.folderId == null) c.primary else c.border),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                vm.moveNoteToFolderById(toMove.id, null)
                                notePendingMoveFolder = null
                                Toast.makeText(vaultContext, tr("تم إخراج الملاحظة إلى «الكل»"), Toast.LENGTH_SHORT).show()
                            },
                        ) {
                            Text(tr("بدون مجلد (الكل)"), style = MaterialTheme.typography.bodyMedium, color = c.foreground, modifier = Modifier.padding(12.dp))
                        }
                        folders.forEach { fld ->
                            val selected = toMove.folderId == fld.id
                            val fColor = parseHexColor(fld.colorHex, c.primary)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) fColor.copy(alpha = 0.22f) else c.background.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, if (selected) fColor else c.border),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                                    vm.moveNoteToFolderById(toMove.id, fld.id)
                                    notePendingMoveFolder = null
                                    Toast.makeText(vaultContext, trf("تم النقل إلى «%1\$s»", fld.name), Toast.LENGTH_SHORT).show()
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = fColor, modifier = Modifier.size(18.dp))
                                    Text(fld.name, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                notePendingMoveFolder = null
                                newFolderNameDraft = ""
                                showQuickCreateFolder = true
                            },
                            border = BorderStroke(1.dp, c.secondary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("إنشاء مجلد جديد"), color = c.secondary)
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { notePendingMoveFolder = null }) { Text(tr("إغلاق"), color = c.muted) }
                },
            )
        }
    }
}
