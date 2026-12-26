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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorLinksAndAttachmentsFooter(
    attachments: List<NoteAttachment>,
    outgoingLinks: List<WikiLinkRef>,
    backlinks: List<BacklinkMatch>,
    unlinkedMentions: List<UnlinkedMentionMatch>,
    existingTitlesLower: Set<String>,
    showBacklinksExpanded: Boolean,
    playingAudioUri: String? = null,
    onToggleBacklinks: () -> Unit,
    onPlayAudio: (String) -> Unit,
    onDeleteAttachment: (NoteAttachment) -> Unit = {},
    onOpenPdf: (NoteAttachment) -> Unit,
    onOpenWikiLink: (String) -> Unit,
    onOpenNoteId: (String) -> Unit,
    onLinkUnlinked: (NoteItem) -> Unit,
) {
    val c = MoriyumiTheme.colors
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (attachments.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(attachments, key = { it.id }) { att ->
                    val isThisPlaying = att.type == AttachmentType.AUDIO && playingAudioUri == att.uri
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isThisPlaying) c.surfaceTint else c.surface,
                        border = BorderStroke(
                            1.dp,
                            when {
                                isThisPlaying -> c.primary
                                att.type == AttachmentType.PDF -> c.primary.copy(alpha = 0.45f)
                                else -> c.border
                            },
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                when (att.type) {
                                    AttachmentType.AUDIO -> onPlayAudio(att.uri)
                                    AttachmentType.PDF -> onOpenPdf(att)
                                    else -> Unit
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            when (att.type) {
                                AttachmentType.AUDIO -> Icon(
                                    imageVector = if (isThisPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isThisPlaying) tr("إيقاف") else tr("تشغيل"),
                                    tint = if (isThisPlaying) c.error else c.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                AttachmentType.PDF -> Icon(Icons.Rounded.PictureAsPdf, contentDescription = tr("فتح PDF"), tint = c.primary, modifier = Modifier.size(16.dp))
                                else -> Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                            }
                            Text(att.name, style = MaterialTheme.typography.labelSmall, color = c.foreground, maxLines = 1)
                            IconButton(
                                onClick = { onDeleteAttachment(att) },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = if (att.type == AttachmentType.AUDIO) tr("حذف التسجيل الصوتي") else tr("حذف المرفق"),
                                    tint = c.error.copy(alpha = 0.82f),
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (outgoingLinks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(trf("الروابط الصادرة (%1\$s)", outgoingLinks.size), style = MaterialTheme.typography.labelMedium, color = c.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    outgoingLinks.forEach { ref ->
                        val exists = ref.targetTitle.trim().lowercase() in existingTitlesLower
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (exists) c.surfaceTint else c.surfaceElevated,
                            border = BorderStroke(1.dp, if (exists) c.primary.copy(alpha = 0.5f) else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onOpenWikiLink(ref.targetTitle) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = if (exists) c.primary else c.muted, modifier = Modifier.size(14.dp))
                                Text(
                                    text = if (exists) ref.displayLabel else trf("%1\$s (+ إنشاء)", ref.displayLabel),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (exists) c.primary else c.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (backlinks.isNotEmpty() || unlinkedMentions.isNotEmpty()) {
            AtelierCard(containerColor = c.surface.copy(alpha = 0.85f), contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggleBacklinks),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AnimatedFolderChevron(expanded = showBacklinksExpanded, tint = c.primary)
                    Text(
                        text = trf("الروابط الخلفية (%1\$s) · غير مربوطة (%2\$s)", backlinks.size, unlinkedMentions.size),
                        style = MaterialTheme.typography.titleSmall,
                        color = c.foreground,
                    )
                }
                AnimatedVisibility(
                    visible = showBacklinksExpanded,
                    enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
                    exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        backlinks.forEach { bl ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.background.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onOpenNoteId(bl.sourceNote.id) },
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(deriveDisplayTitle(bl.sourceNote.title, bl.sourceNote.content), style = MaterialTheme.typography.labelLarge, color = c.primary)
                                    Text(bl.snippet, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        unlinkedMentions.forEach { um ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.background.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(deriveDisplayTitle(um.sourceNote.title, um.sourceNote.content), style = MaterialTheme.typography.labelLarge, color = c.foreground)
                                        Text(um.snippet, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { onLinkUnlinked(um.sourceNote) },
                                        border = BorderStroke(1.dp, c.secondary),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    ) { Text(tr("ربط تلقائي"), style = MaterialTheme.typography.labelSmall, color = c.secondary) }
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
internal fun RibbonActionChip(
    icon: ImageVector,
    label: String,
    highlight: Boolean = false,
    onClick: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlight) c.surfaceTint else c.background.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, if (highlight) c.primary.copy(alpha = 0.5f) else c.border),
        modifier = Modifier
            .tactilePressScale(interaction)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = if (highlight) c.primary else c.foreground, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (highlight) c.primary else c.foreground)
        }
    }
}

@Composable
internal fun ReadingBlockCard(
    block: ReadingBlock,
    fontSizeSp: Float,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    fontFamily: FontFamily? = null,
    lineHeightMultiplier: Float = 1.62f,
    onToggleChecklist: (Int) -> Unit,
    onClickWikiLink: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val effectiveAlign = when (block.align) {
        com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> androidx.compose.ui.text.style.TextAlign.Right
        com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
        com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> androidx.compose.ui.text.style.TextAlign.Left
        com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> androidx.compose.ui.text.style.TextAlign.Justify
        com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> textAlign
    }
    val textAlign = effectiveAlign
    when (block) {
        is ReadingBlock.Heading -> {
            val style = when (block.level) {
                1 -> MaterialTheme.typography.headlineSmall
                2 -> MaterialTheme.typography.titleLarge
                else -> MaterialTheme.typography.titleMedium
            }
            Text(
                text = block.text,
                style = style.copy(
                    textAlign = textAlign,
                    textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                    fontFamily = fontFamily ?: style.fontFamily,
                ),
                color = if (block.level == 1) c.primary else c.foreground,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            )
        }

        is ReadingBlock.Callout -> {
            val (accent, icon) = when (block.kind) {
                CalloutKind.TIP -> c.secondary to Icons.Rounded.AutoStories
                CalloutKind.IMPORTANT -> c.primary to Icons.Rounded.Info
                CalloutKind.WARNING -> Color(0xFFF5A623) to Icons.Rounded.Warning
                CalloutKind.QUOTE -> c.muted to Icons.Rounded.FormatQuote
                CalloutKind.NOTE -> Color(0xFF63A4FF) to Icons.Rounded.Info
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(block.title, style = MaterialTheme.typography.titleSmall, color = accent)
                    }
                    block.bodyLines.forEach { line ->
                        ReadingTextWithWikiChips(
                            text = line,
                            fontSizeSp = fontSizeSp - 1f,
                            textAlign = textAlign,
                            fontFamily = fontFamily,
                            lineHeightMultiplier = lineHeightMultiplier,
                            onClickWikiLink = onClickWikiLink,
                        )
                    }
                }
            }
        }

        is ReadingBlock.CodeBlock -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceElevated,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (block.language.isNotBlank()) {
                        Text(block.language, style = MaterialTheme.typography.labelSmall, color = c.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = block.code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = c.foreground,
                    )
                }
            }
        }

        is ReadingBlock.Table -> {
            val hScroll = androidx.compose.foundation.rememberScrollState()
            val colCount = block.headers.size.coerceAtLeast(1)
            val minColWidth = if (colCount <= 3) 108.dp else 94.dp
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll),
                ) {
                    // Header row
                    Row(
                        modifier = Modifier
                            .background(c.surfaceTint.copy(alpha = 0.85f))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        block.headers.forEach { header ->
                            Text(
                                text = header,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = fontFamily ?: MaterialTheme.typography.labelMedium.fontFamily,
                                ),
                                color = c.primary,
                                modifier = Modifier.width(minColWidth),
                            )
                        }
                    }
                    HorizontalDivider(color = c.border, thickness = 1.dp)
                    // Data rows
                    block.rows.forEachIndexed { rowIdx, row ->
                        Row(
                            modifier = Modifier
                                .background(
                                    if (rowIdx % 2 == 1) c.background.copy(alpha = 0.32f)
                                    else Color.Transparent,
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            row.forEach { cell ->
                                Text(
                                    text = cell.ifBlank { "—" },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = (fontSizeSp - 1.5f).coerceAtLeast(12f).sp,
                                        fontFamily = fontFamily ?: MaterialTheme.typography.bodySmall.fontFamily,
                                        lineHeight = ((fontSizeSp - 1.5f).coerceAtLeast(12f) * 1.45f).sp,
                                    ),
                                    color = if (cell.isBlank()) c.muted.copy(alpha = 0.6f) else c.foreground,
                                    modifier = Modifier.width(minColWidth),
                                )
                            }
                        }
                        if (rowIdx < block.rows.lastIndex) {
                            HorizontalDivider(color = c.border.copy(alpha = 0.55f), thickness = 0.7.dp)
                        }
                    }
                }
            }
        }

        is ReadingBlock.Quote -> {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(modifier = Modifier.width(3.dp).height(34.dp).background(c.primary, RoundedCornerShape(50)))
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontStyle = FontStyle.Italic,
                        textAlign = textAlign,
                        textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                        fontFamily = fontFamily ?: MaterialTheme.typography.bodyMedium.fontFamily,
                    ),
                    color = c.muted,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is ReadingBlock.ChecklistItem -> {
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactilePressScale(interaction, pressedScale = 0.98f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (block.checked) c.surface.copy(alpha = 0.5f) else c.surface)
                    .clickable(interactionSource = interaction, indication = null) { onToggleChecklist(block.lineIndex) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (block.checked) c.success else c.primary,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = fontSizeSp.sp,
                        textAlign = textAlign,
                        textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                        fontFamily = fontFamily ?: MaterialTheme.typography.bodyMedium.fontFamily,
                        textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (block.checked) c.muted else c.foreground,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        is ReadingBlock.BulletItem -> {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Text("•", style = MaterialTheme.typography.titleMedium, color = c.primary)
                Box(modifier = Modifier.weight(1f)) {
                    ReadingTextWithWikiChips(
                        text = block.text,
                        fontSizeSp = fontSizeSp,
                        textAlign = textAlign,
                        fontFamily = fontFamily,
                        lineHeightMultiplier = lineHeightMultiplier,
                        onClickWikiLink = onClickWikiLink,
                    )
                }
            }
        }

        ReadingBlock.Divider -> HorizontalDivider(color = c.border, modifier = Modifier.padding(vertical = 6.dp))

        is ReadingBlock.Paragraph -> ReadingTextWithWikiChips(
            text = block.text,
            fontSizeSp = fontSizeSp,
            textAlign = textAlign,
            fontFamily = fontFamily,
            lineHeightMultiplier = lineHeightMultiplier,
            onClickWikiLink = onClickWikiLink,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReadingTextWithWikiChips(
    text: String,
    fontSizeSp: Float,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    fontFamily: FontFamily? = null,
    lineHeightMultiplier: Float = 1.62f,
    onClickWikiLink: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val links = remember(text) { MoriyumiKnowledgeEngine.extractWikiLinks(text) }
    val cleanDisplay = remember(text) {
        text.replace(Regex("""\[\[([^\]|]+)\|([^\]]+)\]\]"""), "$2")
            .replace(Regex("""\[\[([^\]]+)\]\]"""), "$1")
            .replace("**", "")
    }
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = cleanDisplay,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                textAlign = textAlign,
                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                fontFamily = fontFamily ?: MaterialTheme.typography.bodyLarge.fontFamily,
            ),
            color = c.foreground,
            modifier = Modifier.fillMaxWidth(),
        )
        if (links.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                links.forEach { ref ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = c.surfaceTint,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onClickWikiLink(ref.targetTitle) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = c.primary, modifier = Modifier.size(13.dp))
                            Text(ref.displayLabel, style = MaterialTheme.typography.labelSmall, color = c.primary)
                        }
                    }
                }
            }
        }
    }
}
