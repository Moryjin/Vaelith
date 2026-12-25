package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.TextButton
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.DefaultPenCase
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.PenPreset
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.moriyumi.core.ui.components.AtelierAmbientOrbBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

/**
 * Moriyumi v7.0 «رين» (Ren) — Jnotes-grade Ink Notebook Studio:
 * - Multi-page notebooks with 5 vector paper templates (Blank, Ruled, Grid, Dot Grid, Cornell)
 * - Custom Pen Case (Fountain Pen, Ballpoint, Highlighter, Eraser + Stylus-Only Palm Lock)
 * - Study Tape (tap-to-peel active recall strips) & Laser Pointer (fading glowing beam)
 * - Per-stroke atomic autosave in normalized (0..1) coordinates!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InkNotebooksHubScreen(
    vm: MoriyumiViewModel,
    onBack: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val scope = rememberCoroutineScope()
    val notebooks by vm.inkNotebooks.collectAsState()
    val standaloneNotebooks = remember(notebooks) { notebooks.filter { it.sourcePdfUri.isNullOrBlank() } }
    var activeNotebookId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteNotebookId by remember { mutableStateOf<String?>(null) }

    val activeNb = standaloneNotebooks.firstOrNull { it.id == activeNotebookId }
    if (activeNb != null) {
        InkNotebookEditorView(
            notebook = activeNb,
            onSave = { vm.saveInkNotebook(it) },
            onBack = { activeNotebookId = null },
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        AtelierAmbientOrbBackdrop()
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            AtelierTopBar(
                title = tr("دفاتر الحبر والورق"),
                subtitle = trf("%1\$s دفتر رقمي · 5 قوالب ورق", standaloneNotebooks.size),
                onBack = onBack,
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (c.isGlass) c.surface.copy(alpha = 0.76f) else c.surface,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Draw, contentDescription = null, tint = c.primary, modifier = Modifier.size(19.dp))
                                Text(tr("أنشئ دفتراً جديداً بقالب ورقك المفضّل"), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PaperTemplate.entries.forEach { tpl ->
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val id = vm.createInkNotebook(
                                                    title = trf("دفتر %1\$s", tr(tpl.labelAr)),
                                                    template = tpl,
                                                )
                                                activeNotebookId = id
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = c.primary.copy(alpha = 0.16f), contentColor = c.primary),
                                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.48f)),
                                        shape = RoundedCornerShape(14.dp),
                                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                                    ) {
                                        Text("+ ${tr(tpl.labelAr)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                if (standaloneNotebooks.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = if (c.isGlass) c.surface.copy(alpha = 0.72f) else c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Draw, contentDescription = null, tint = c.primary, modifier = Modifier.size(40.dp))
                                Text(
                                    text = tr("لا توجد دفاتر حبر بعد"),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = tr("اختر قالب ورق أعلاه للبدء بالكتابة اليدوية واستخدام شريط المذاكرة ومؤشر الليزر."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    items(standaloneNotebooks, key = { it.id }) { nb ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = c.surface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable { activeNotebookId = nb.id },
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(shape = RoundedCornerShape(12.dp), color = c.primary.copy(alpha = 0.2f), modifier = Modifier.size(44.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Draw, contentDescription = null, tint = c.primary)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(nb.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    Text(
                                        text = trf("%1\$s · %2\$s صفحة · آخر صفحة %3\$s", tr(nb.paperTemplate.labelAr), nb.pages.size, nb.lastPageIndex + 1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                    )
                                }
                                IconButton(onClick = { pendingDeleteNotebookId = nb.id }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = tr("حذف"), tint = c.muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        val deleteTargetId = pendingDeleteNotebookId
        if (deleteTargetId != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingDeleteNotebookId = null },
                containerColor = c.surface,
                title = { Text(tr("حذف دفتر الحبر؟"), color = c.foreground) },
                text = { Text(tr("سيتم حذف هذا الدفتر وجميع صفحاته المرسومة نهائياً."), color = c.muted) },
                confirmButton = {
                    Button(
                        onClick = {
                            vm.deleteInkNotebook(deleteTargetId)
                            pendingDeleteNotebookId = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                    ) { Text(tr("حذف")) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteNotebookId = null }) {
                        Text(tr("إلغاء"), color = c.muted)
                    }
                },
            )
        }
    }
}

@Composable
fun InkNotebookEditorView(
    notebook: InkNotebook,
    onSave: (InkNotebook) -> Unit,
    onBack: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var currentNb by remember(notebook.id) { mutableStateOf(notebook) }
    val maxExistingPageIdx = (notebook.pages.maxOfOrNull { it.pageIndex } ?: 0).coerceAtLeast(0)
    var currentPageIndex by remember(notebook.id) {
        mutableIntStateOf(notebook.lastPageIndex.coerceIn(0, maxExistingPageIdx))
    }
    var activePreset by remember { mutableStateOf(notebook.penPresets.firstOrNull() ?: DefaultPenCase.PRESETS.first()) }
    var activeTool by remember { mutableStateOf(InkToolType.FOUNTAIN_PEN) }
    var stylusOnlyLock by remember { mutableStateOf(false) }
    // Opt-in Smart Shapes so Arabic handwriting & diacritics are never snapped unexpectedly
    var smartShapesEnabled by remember { mutableStateOf(false) }

    val latestNb by androidx.compose.runtime.rememberUpdatedState(currentNb)
    val latestPageIdx by androidx.compose.runtime.rememberUpdatedState(currentPageIndex)
    androidx.compose.runtime.DisposableEffect(notebook.id) {
        onDispose {
            onSave(latestNb.copy(lastPageIndex = latestPageIdx))
        }
    }

    val pageData = currentNb.pages.firstOrNull { it.pageIndex == currentPageIndex } ?: InkPage(currentPageIndex)
    val isBookmarked = currentPageIndex in currentNb.bookmarkedPages

    androidx.activity.compose.BackHandler {
        onSave(currentNb.copy(lastPageIndex = currentPageIndex))
        onBack()
    }

    Column(modifier = Modifier.fillMaxSize().background(c.background).navigationBarsPadding()) {
        // Top Compact Studio Bar
        AtelierTopBar(
            title = currentNb.title,
            subtitle = trf("صفحة %1\$s / %2\$s · %3\$s", currentPageIndex + 1, currentNb.pages.size, tr(currentNb.paperTemplate.labelAr)),
            onBack = {
                onSave(currentNb.copy(lastPageIndex = currentPageIndex))
                onBack()
            },
            actions = {
                IconButton(
                    onClick = {
                        val updated = InkNotebookEngine.undoLastStroke(currentNb, currentPageIndex)
                        currentNb = updated
                        onSave(updated)
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = tr("تراجع"), tint = c.foreground)
                }
                IconButton(
                    onClick = {
                        val updated = InkNotebookEngine.toggleBookmark(currentNb, currentPageIndex)
                        currentNb = updated
                        onSave(updated)
                    },
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = tr("علامة مرجعية"),
                        tint = if (isBookmarked) c.secondary else c.foreground,
                    )
                }
                IconButton(
                    onClick = {
                        val (updated, nextIdx) = InkNotebookEngine.addNewPage(currentNb)
                        currentNb = updated
                        currentPageIndex = nextIdx
                        onSave(updated)
                    },
                ) {
                    Icon(Icons.Rounded.NoteAdd, contentDescription = tr("صفحة جديدة"), tint = c.primary)
                }
            },
        )

        // Custom Pen Case + Tool Mode Strip
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(currentNb.penPresets) { preset ->
                val selected = activeTool == preset.tool && activePreset.id == preset.id
                val col = parseHexColor(preset.colorHex, c.primary)
                Surface(
                    shape = CircleShape,
                    color = if (selected) col.copy(alpha = 0.28f) else c.surfaceTint.copy(alpha = 0.45f),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) col else c.border),
                    modifier = Modifier.size(36.dp).clip(CircleShape).clickable {
                        activePreset = preset
                        activeTool = preset.tool
                    },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(modifier = Modifier.size(if (preset.tool == InkToolType.HIGHLIGHTER) 16.dp else 11.dp).clip(CircleShape).background(col))
                    }
                }
            }
            item {
                ToolModeChip(
                    label = tr("🩹 شريط مذاكرة"),
                    active = activeTool == InkToolType.STUDY_TAPE,
                    onClick = { activeTool = InkToolType.STUDY_TAPE },
                )
            }
            item {
                ToolModeChip(
                    label = tr("🔴 ليزر"),
                    active = activeTool == InkToolType.LASER_POINTER,
                    onClick = { activeTool = InkToolType.LASER_POINTER },
                )
            }
            item {
                ToolModeChip(
                    label = tr("🧹 ممحاة"),
                    active = activeTool == InkToolType.ERASER,
                    onClick = { activeTool = InkToolType.ERASER },
                )
            }
            item {
                ToolModeChip(
                    label = if (stylusOnlyLock) tr("🖐️ القلم فقط: ON") else tr("🖐️ القلم فقط"),
                    active = stylusOnlyLock,
                    onClick = { stylusOnlyLock = !stylusOnlyLock },
                )
            }
            item {
                ToolModeChip(
                    label = if (smartShapesEnabled) tr("✨ تقويم الأشكال") else tr("تقويم الأشكال"),
                    active = smartShapesEnabled,
                    onClick = { smartShapesEnabled = !smartShapesEnabled },
                )
            }
        }

        // Paper Template Quick Switcher
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(PaperTemplate.entries) { tpl ->
                val active = currentNb.paperTemplate == tpl
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.3f),
                    border = BorderStroke(1.dp, if (active) c.primary else c.border.copy(alpha = 0.5f)),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        val updated = currentNb.copy(paperTemplate = tpl)
                        currentNb = updated
                        onSave(updated)
                    },
                ) {
                    Text(tr(tpl.labelAr), style = MaterialTheme.typography.labelSmall, color = if (active) c.primary else c.muted, modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
        }

        // Main Interactive Ink Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(10.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (c.isGlass) Color(0xFF0A1426) else c.surface),
        ) {
            InkAnnotationCanvasOverlay(
                page = pageData,
                paperTemplate = currentNb.paperTemplate,
                activeTool = activeTool,
                activePreset = activePreset,
                stylusOnlyLock = stylusOnlyLock,
                smartShapesEnabled = smartShapesEnabled,
                onStrokeCommitted = { stroke ->
                    val updated = InkNotebookEngine.appendStroke(currentNb, currentPageIndex, stroke)
                    currentNb = updated
                    onSave(updated) // Atomic per-stroke autosave!
                },
                onEraseAt = { nx, ny ->
                    val updated = InkNotebookEngine.eraseStrokesNear(currentNb, currentPageIndex, nx, ny)
                    if (updated !== currentNb) {
                        currentNb = updated
                    }
                },
                onEraseFinished = {
                    onSave(currentNb.copy(lastPageIndex = currentPageIndex))
                },
                onAddStudyTape = { strip ->
                    val updated = InkNotebookEngine.addStudyTape(currentNb, currentPageIndex, strip)
                    currentNb = updated
                    onSave(updated)
                },
                onToggleStudyTapeAt = { nx, ny ->
                    val updated = InkNotebookEngine.toggleStudyTapeAt(currentNb, currentPageIndex, nx, ny)
                    currentNb = updated
                    onSave(updated)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom Page Navigation Rail
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (currentPageIndex > 0) {
                        currentPageIndex -= 1
                        val updated = currentNb.copy(lastPageIndex = currentPageIndex)
                        currentNb = updated
                        onSave(updated)
                    }
                },
                enabled = currentPageIndex > 0,
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = tr("السابقة"), tint = c.primary)
            }
            Text(
                text = trf("صفحة %1\$s من %2\$s", currentPageIndex + 1, currentNb.pages.size) +
                    if (currentNb.bookmarkedPages.isNotEmpty()) " · 🔖 ${currentNb.bookmarkedPages.size}" else "",
                style = MaterialTheme.typography.labelMedium,
                color = c.foreground,
            )
            IconButton(
                onClick = {
                    if (currentPageIndex < currentNb.pages.lastIndex) {
                        currentPageIndex += 1
                        val updated = currentNb.copy(lastPageIndex = currentPageIndex)
                        currentNb = updated
                        onSave(updated)
                    } else {
                        val (updated, nextIdx) = InkNotebookEngine.addNewPage(currentNb)
                        currentNb = updated
                        currentPageIndex = nextIdx
                        onSave(updated)
                    }
                },
            ) {
                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = tr("التالية"), tint = c.primary)
            }
        }
    }
}

@Composable
private fun ToolModeChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = MoriyumiTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) c.primary.copy(alpha = 0.25f) else c.surfaceTint.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, if (active) c.primary else c.border),
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
            color = if (active) c.primary else c.foreground,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

/**
 * Reusable Normalized (0..1) Ink, Study Tape, and Laser Pointer Overlay Canvas.
 * Shared by BOTH InkNotebookEditorView AND PdfViewerDialogScreen!
 */
@Composable
fun InkAnnotationCanvasOverlay(
    page: InkPage,
    paperTemplate: PaperTemplate?,
    activeTool: InkToolType,
    activePreset: PenPreset,
    stylusOnlyLock: Boolean,
    onStrokeCommitted: (InkStroke) -> Unit,
    onEraseAt: (Float, Float) -> Unit,
    onAddStudyTape: (StudyTapeStrip) -> Unit,
    onToggleStudyTapeAt: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    smartShapesEnabled: Boolean = false,
    readOnly: Boolean = false,
    onEraseFinished: () -> Unit = {},
) {
    val livePoints = remember { mutableStateListOf<InkPoint>() }
    val laserTrail = remember { mutableStateListOf<Offset>() }
    var tapeDragStart by remember { mutableStateOf<Offset?>(null) }
    var tapeDragCurrent by remember { mutableStateOf<Offset?>(null) }

    val currentPage by androidx.compose.runtime.rememberUpdatedState(page)
    val currentOnStrokeCommitted by androidx.compose.runtime.rememberUpdatedState(onStrokeCommitted)
    val currentOnEraseAt by androidx.compose.runtime.rememberUpdatedState(onEraseAt)
    val currentOnEraseFinished by androidx.compose.runtime.rememberUpdatedState(onEraseFinished)
    val currentOnAddStudyTape by androidx.compose.runtime.rememberUpdatedState(onAddStudyTape)
    val currentOnToggleStudyTapeAt by androidx.compose.runtime.rememberUpdatedState(onToggleStudyTapeAt)

    // Smooth fading decay for Laser Pointer trail
    LaunchedEffect(laserTrail.size) {
        if (laserTrail.isNotEmpty()) {
            delay(48)
            if (laserTrail.isNotEmpty()) laserTrail.removeAt(0)
        }
    }

    val inputModifier = when {
        readOnly && page.studyTapes.isEmpty() -> Modifier
        readOnly -> Modifier.pointerInput(page.pageIndex, page.studyTapes.size) {
            // Read-only PDF mode: NEVER hijack drag/scroll/pinch — only tap-to-reveal Study Tapes!
            detectTapGestures { tapOffset ->
                val w = size.width.coerceAtLeast(1).toFloat()
                val h = size.height.coerceAtLeast(1).toFloat()
                val nx = (tapOffset.x / w).coerceIn(0f, 1f)
                val ny = (tapOffset.y / h).coerceIn(0f, 1f)
                val hitTape = currentPage.studyTapes.any { strip ->
                    nx in strip.x..(strip.x + strip.width) && ny in strip.y..(strip.y + strip.height)
                }
                if (hitTape) {
                    currentOnToggleStudyTapeAt(nx, ny)
                }
            }
        }
        else -> Modifier.pointerInput(page.pageIndex, activeTool, activePreset, stylusOnlyLock, smartShapesEnabled) {
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent()
                    // Require a fresh pointer-down transition (!previousPressed && pressed) so multi-touch
                    // or already-resting palms never trigger phantom strokes.
                    val firstChange = if (stylusOnlyLock) {
                        downEvent.changes.firstOrNull { ch ->
                            !ch.previousPressed && ch.pressed && !ch.isConsumed &&
                                (ch.type == PointerType.Stylus || ch.type == PointerType.Eraser)
                        }
                    } else {
                        downEvent.changes.firstOrNull { ch -> !ch.previousPressed && ch.pressed && !ch.isConsumed }
                    } ?: continue

                    val trackedPointerId = firstChange.id
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    val startPos = firstChange.position
                    val startNx = (startPos.x / w).coerceIn(0f, 1f)
                    val startNy = (startPos.y / h).coerceIn(0f, 1f)

                    when (activeTool) {
                        InkToolType.ERASER -> {
                            currentOnEraseAt(startNx, startNy)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == trackedPointerId } ?: break
                                if (!ch.pressed) break
                                ch.consume()
                                currentOnEraseAt((ch.position.x / w).coerceIn(0f, 1f), (ch.position.y / h).coerceIn(0f, 1f))
                            }
                            currentOnEraseFinished()
                        }
                        InkToolType.LASER_POINTER -> {
                            laserTrail.add(startPos)
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == trackedPointerId } ?: break
                                if (!ch.pressed) break
                                ch.consume()
                                laserTrail.add(ch.position)
                                if (laserTrail.size > 26) laserTrail.removeAt(0)
                            }
                        }
                        InkToolType.STUDY_TAPE -> {
                            tapeDragStart = startPos
                            tapeDragCurrent = startPos
                            var movedDist = 0f
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == trackedPointerId } ?: break
                                if (!ch.pressed) break
                                ch.consume()
                                tapeDragCurrent = ch.position
                                movedDist = kotlin.math.hypot(ch.position.x - startPos.x, ch.position.y - startPos.y)
                            }
                            val endPos = tapeDragCurrent ?: startPos
                            tapeDragStart = null
                            tapeDragCurrent = null
                            if (movedDist < 18f) {
                                // Tap toggles reveal/hide on existing Study Tape strip!
                                currentOnToggleStudyTapeAt(startNx, startNy)
                            } else {
                                val left = min(startPos.x, endPos.x) / w
                                val top = min(startPos.y, endPos.y) / h
                                val widthNorm = (abs(endPos.x - startPos.x) / w).coerceAtLeast(0.08f)
                                val heightNorm = (abs(endPos.y - startPos.y) / h).coerceAtLeast(0.04f)
                                currentOnAddStudyTape(
                                    StudyTapeStrip(
                                        id = UUID.randomUUID().toString(),
                                        x = left.coerceIn(0f, 0.92f),
                                        y = top.coerceIn(0f, 0.94f),
                                        width = widthNorm,
                                        height = heightNorm,
                                    ),
                                )
                            }
                        }
                        InkToolType.FOUNTAIN_PEN, InkToolType.BALLPOINT, InkToolType.HIGHLIGHTER -> {
                            livePoints.clear()
                            livePoints.add(InkPoint(startNx, startNy, firstChange.pressure.coerceIn(0.4f, 1.8f)))
                            var moved = false
                            var gestureCancelled = false
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == trackedPointerId }
                                if (ch == null) {
                                    gestureCancelled = true
                                    break
                                }
                                if (ch.isConsumed) {
                                    gestureCancelled = true
                                    break
                                }
                                if (!ch.pressed) break
                                ch.consume()
                                moved = true
                                livePoints.add(
                                    InkPoint(
                                        x = (ch.position.x / w).coerceIn(0f, 1f),
                                        y = (ch.position.y / h).coerceIn(0f, 1f),
                                        pressure = ch.pressure.coerceIn(0.4f, 1.8f),
                                    ),
                                )
                            }
                            if (gestureCancelled) {
                                livePoints.clear()
                            } else if (!moved) {
                                // Only intercept tap for Study Tape if a tape actually sits under the tap;
                                // otherwise commit a crisp ink dot so Arabic dotted letters (ب ت ث ن ي ق) write naturally!
                                val hitTape = currentPage.studyTapes.any { strip ->
                                    startNx in strip.x..(strip.x + strip.width) &&
                                        startNy in strip.y..(strip.y + strip.height)
                                }
                                if (hitTape) {
                                    currentOnToggleStudyTapeAt(startNx, startNy)
                                } else {
                                    currentOnStrokeCommitted(
                                        InkStroke(
                                            id = UUID.randomUUID().toString(),
                                            tool = activePreset.tool,
                                            colorHex = activePreset.colorHex,
                                            widthNorm = activePreset.widthNorm,
                                            alpha = activePreset.alpha,
                                            points = listOf(
                                                InkPoint(startNx, startNy, firstChange.pressure.coerceIn(0.6f, 1.5f)),
                                                InkPoint((startNx + 0.0015f).coerceAtMost(1f), (startNy + 0.0015f).coerceAtMost(1f), firstChange.pressure.coerceIn(0.6f, 1.5f)),
                                            ),
                                        ),
                                    )
                                }
                            } else if (livePoints.size >= 2) {
                                val rawPoints = livePoints.toList()
                                val finalPoints = if (smartShapesEnabled && activePreset.tool != InkToolType.HIGHLIGHTER && rawPoints.size >= 4) {
                                    val normPts = rawPoints.map { pt ->
                                        com.moryjin.moriyumi.core.model.NormalizedPoint(pt.x, pt.y, pt.pressure)
                                    }
                                    val snapped = com.moryjin.moriyumi.core.data.InkStudio2Engine.detectAndSnapShape(normPts)
                                    val processed = if (snapped.kind != com.moryjin.moriyumi.core.data.SnappedShapeKind.FREEHAND) {
                                        snapped.points
                                    } else {
                                        val simplified = com.moryjin.moriyumi.core.data.InkStudio2Engine.simplifyStrokeRdp(normPts, 0.0018f)
                                        com.moryjin.moriyumi.core.data.InkStudio2Engine.smoothStrokeChaikin(simplified, iterations = 1)
                                    }
                                    processed.map { pt -> InkPoint(pt.x, pt.y, pt.pressure.coerceIn(0.4f, 1.8f)) }
                                } else {
                                    rawPoints
                                }
                                currentOnStrokeCommitted(
                                    InkStroke(
                                        id = UUID.randomUUID().toString(),
                                        tool = activePreset.tool,
                                        colorHex = activePreset.colorHex,
                                        widthNorm = activePreset.widthNorm,
                                        alpha = activePreset.alpha,
                                        points = finalPoints,
                                    ),
                                )
                            }
                            livePoints.clear()
                        }
                    }
                }
            }
        }
    }

    Canvas(
        modifier = modifier.then(inputModifier),
    ) {
        // 1. Paper Template Background (if standalone notebook)
        if (paperTemplate != null) {
            drawPaperTemplate(paperTemplate)
        }

        // 2. Committed Vector Ink Strokes
        page.strokes.forEach { stroke ->
            drawNormalizedStroke(stroke)
        }

        // 3. Live In-Progress Stroke
        if (livePoints.size >= 2) {
            drawNormalizedStroke(
                InkStroke(
                    id = "live",
                    tool = activePreset.tool,
                    colorHex = activePreset.colorHex,
                    widthNorm = activePreset.widthNorm,
                    alpha = activePreset.alpha,
                    points = livePoints.toList(),
                ),
            )
        }

        // 4. Jnotes Study Tape Strips (opaque when hidden, subtle dashed frame when revealed)
        page.studyTapes.forEach { strip ->
            val col = parseHexColor(strip.colorHex, Color(0xFFF5C469))
            val topLeft = Offset(strip.x * size.width, strip.y * size.height)
            val rectSize = Size(strip.width * size.width, strip.height * size.height)
            if (!strip.isRevealed) {
                drawRoundRect(
                    color = col.copy(alpha = 0.92f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(12f, 12f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.45f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2f),
                )
            } else {
                drawRoundRect(
                    color = col.copy(alpha = 0.12f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(12f, 12f),
                )
                drawRoundRect(
                    color = col.copy(alpha = 0.55f),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = CornerRadius(12f, 12f),
                    style = Stroke(width = 2f),
                )
            }
        }

        // Live Study Tape Drag Preview
        val ts = tapeDragStart
        val te = tapeDragCurrent
        if (ts != null && te != null) {
            drawRoundRect(
                color = Color(0xFFF5C469).copy(alpha = 0.55f),
                topLeft = Offset(min(ts.x, te.x), min(ts.y, te.y)),
                size = Size(abs(te.x - ts.x), abs(te.y - ts.y)),
                cornerRadius = CornerRadius(12f, 12f),
            )
        }

        // 5. Glowing Fading Laser Pointer Trail
        if (laserTrail.size >= 2) {
            for (i in 1 until laserTrail.size) {
                val frac = i.toFloat() / laserTrail.size.toFloat()
                drawLine(
                    color = Color(0xFFFF3B5C).copy(alpha = frac * 0.4f),
                    start = laserTrail[i - 1],
                    end = laserTrail[i],
                    strokeWidth = 18f * frac,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFFFFFFFF).copy(alpha = frac * 0.92f),
                    start = laserTrail[i - 1],
                    end = laserTrail[i],
                    strokeWidth = 5.5f * frac,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawPaperTemplate(template: PaperTemplate) {
    val lineCol = Color(0xFF7BE3FF).copy(alpha = 0.14f)
    val accentCol = Color(0xFFF5C469).copy(alpha = 0.28f)
    when (template) {
        PaperTemplate.BLANK -> Unit
        PaperTemplate.RULED -> {
            val step = 52f
            var y = step * 1.4f
            while (y < size.height) {
                drawLine(lineCol, Offset(24f, y), Offset(size.width - 24f, y), strokeWidth = 1.4f)
                y += step
            }
        }
        PaperTemplate.GRID -> {
            val step = 44f
            var x = step
            while (x < size.width) {
                drawLine(lineCol, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(lineCol, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.1f)
                y += step
            }
        }
        PaperTemplate.DOT_GRID -> {
            val step = 42f
            var y = step
            while (y < size.height) {
                var x = step
                while (x < size.width) {
                    drawCircle(lineCol.copy(alpha = 0.34f), radius = 2.4f, center = Offset(x, y))
                    x += step
                }
                y += step
            }
        }
        PaperTemplate.CORNELL -> {
            val topHeaderY = size.height * 0.11f
            val bottomSummaryY = size.height * 0.84f
            val cueColX = size.width * 0.72f // RTL cue column on right
            drawLine(accentCol, Offset(18f, topHeaderY), Offset(size.width - 18f, topHeaderY), strokeWidth = 2.4f)
            drawLine(accentCol, Offset(18f, bottomSummaryY), Offset(size.width - 18f, bottomSummaryY), strokeWidth = 2.4f)
            drawLine(accentCol, Offset(cueColX, topHeaderY), Offset(cueColX, bottomSummaryY), strokeWidth = 2.2f)
            val step = 48f
            var y = topHeaderY + step
            while (y < bottomSummaryY) {
                drawLine(lineCol, Offset(18f, y), Offset(size.width - 18f, y), strokeWidth = 1.2f)
                y += step
            }
        }
    }
}

private fun DrawScope.drawNormalizedStroke(stroke: InkStroke) {
    if (stroke.points.size < 2) return
    val baseCol = parseHexColor(stroke.colorHex, Color(0xFF7BE3FF)).copy(alpha = stroke.alpha.coerceIn(0.15f, 1f))
    val avgPressure = stroke.points.map { it.pressure }.average().toFloat().coerceIn(0.5f, 1.8f)
    val widthPx = (stroke.widthNorm * size.width * avgPressure).coerceIn(2.5f, 44f)
    val path = Path().apply {
        val p0 = stroke.points.first()
        moveTo(p0.x * size.width, p0.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val cur = stroke.points[i]
            val mx = (prev.x + cur.x) * 0.5f * size.width
            val my = (prev.y + cur.y) * 0.5f * size.height
            quadraticTo(prev.x * size.width, prev.y * size.height, mx, my)
        }
        val last = stroke.points.last()
        lineTo(last.x * size.width, last.y * size.height)
    }
    drawPath(
        path = path,
        color = baseCol,
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
