package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.DefaultPenCase
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.moriyumi.core.model.StudyTapeStrip
import com.moryjin.vaelith.desktop.media.DesktopPdfEngine
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.launch
import java.util.UUID

private fun parseInkColor(hex: String, fallback: Color): Color = runCatching {
    Color(("FF" + hex.removePrefix("#")).toLong(16))
}.getOrDefault(fallback)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InkNotebookStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val notebooks by controller.repo.inkNotebooks.collectAsState()
    val uiScope = rememberCoroutineScope()

    var selectedNotebookId by remember { mutableStateOf<String?>(null) }
    val activeNb = notebooks.firstOrNull { it.id == selectedNotebookId } ?: notebooks.firstOrNull()
    val maxPageIdx = ((activeNb?.pages?.size ?: 1) - 1).coerceAtLeast(0)
    var activePageIndex by remember(activeNb?.id) {
        mutableStateOf((activeNb?.lastPageIndex ?: 0).coerceIn(0, maxPageIdx))
    }
    androidx.compose.runtime.LaunchedEffect(maxPageIdx) {
        if (activePageIndex > maxPageIdx) activePageIndex = maxPageIdx
    }
    var activeTool by remember { mutableStateOf(InkToolType.FOUNTAIN_PEN) }
    var activeColorHex by remember { mutableStateOf(DefaultPenCase.PRESETS.first().colorHex) }
    var strokeScale by remember { mutableStateOf(1.0f) }
    var redoStack by remember(activeNb?.id, activePageIndex) { mutableStateOf<List<InkStroke>>(emptyList()) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var activeStrokePoints by remember { mutableStateOf<List<InkPoint>>(emptyList()) }
    var tapeStart by remember { mutableStateOf<Offset?>(null) }
    var tapeCurrent by remember { mutableStateOf<Offset?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Draw, contentDescription = null, tint = c.primary)
                    Column {
                        Text("دفاتر الحبر والورق وشريط المذاكرة", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("إحداثيات معيارية 0..1 متوافقة 100% مع أندرويد · 6 أدوات · 5 قوالب ورق · تصدير PDF", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeNb != null) {
                        VaelithIconPill(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "إعادة تسمية الدفتر",
                            onClick = {
                                renameText = activeNb.title
                                showRenameDialog = true
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف الدفتر",
                            onClick = {
                                uiScope.launch {
                                    controller.repo.deleteInkNotebook(activeNb.id)
                                    selectedNotebookId = null
                                    controller.postStatusMessage("تم حذف دفتر الحبر")
                                }
                            },
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.clickable {
                                val snapshot = activeNb
                                uiScope.launch {
                                    val safeTitle = snapshot.title.replace(Regex("[^\\p{L}\\p{N}_\\- ]"), "_").trim().ifBlank { "ink-notebook" }
                                    val target = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(
                                            title = "تصدير دفتر الحبر إلى PDF",
                                            defaultFileName = "$safeTitle.pdf",
                                            allowedExtensions = listOf("pdf"),
                                        )
                                    } ?: return@launch
                                    runCatching {
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            DesktopPdfEngine.exportInkNotebookToPdf(snapshot, sourcePdf = null, outputPdf = target)
                                        }
                                        controller.postStatusMessage("تم تصدير دفتر الحبر إلى PDF بنجاح")
                                    }.onFailure { controller.postStatusMessage("فشل تصدير PDF: ${it.message}") }
                                }
                            },
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Text("تصدير PDF", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                            }
                        }
                    }
                    VaelithPrimaryButton(
                        text = "دفتر حبر جديد",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            uiScope.launch {
                                val nb = InkNotebook(
                                    id = UUID.randomUUID().toString(),
                                    title = "دفتر حبر ${notebooks.size + 1}",
                                    paperTemplate = PaperTemplate.RULED,
                                )
                                controller.repo.upsertInkNotebook(nb)
                                selectedNotebookId = nb.id
                                activePageIndex = 0
                            }
                        },
                    )
                }
            }
        }

        if (notebooks.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(notebooks, key = { it.id }) { nb ->
                    val sel = nb.id == activeNb?.id
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (sel) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                        modifier = Modifier.clickable { selectedNotebookId = nb.id; activePageIndex = nb.lastPageIndex },
                    ) {
                        Text(nb.title, style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
            }
        }

        if (activeNb == null) {
            VaelithGlassCard(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("أنشئ أول دفتر حبر للكتابة والرسم وتغطية الإجابات بشريط المذاكرة", color = c.muted)
                }
            }
        } else {
            // Toolbar: Tools + Colors + Paper Templates + Page Controls (wrapping cleanly on laptop viewports)
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InkToolType.entries.forEach { tool ->
                            val sel = tool == activeTool
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) c.primary.copy(alpha = 0.22f) else c.surface,
                                border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                modifier = Modifier.clickable { activeTool = tool },
                            ) {
                                Text(tool.labelAr, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                            }
                        }
                        Spacer(modifier = Modifier.size(6.dp))
                        DefaultPenCase.PRESETS.forEach { preset ->
                            Surface(
                                shape = CircleShape,
                                color = parseInkColor(preset.colorHex, c.primary),
                                border = BorderStroke(if (activeColorHex == preset.colorHex) 2.5.dp else 1.dp, Color.White),
                                modifier = Modifier.size(20.dp).clip(CircleShape).clickable { activeColorHex = preset.colorHex },
                            ) {}
                        }
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("السمك", style = MaterialTheme.typography.labelSmall, color = c.muted)
                        Slider(
                            value = strokeScale,
                            onValueChange = { strokeScale = it },
                            valueRange = 0.5f..2.6f,
                            modifier = Modifier.width(86.dp),
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PaperTemplate.entries.forEach { tpl ->
                            val sel = activeNb.paperTemplate == tpl
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (sel) c.primary.copy(alpha = 0.18f) else c.surface,
                                border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                modifier = Modifier.clickable {
                                    uiScope.launch { controller.repo.upsertInkNotebook(activeNb.copy(paperTemplate = tpl)) }
                                },
                            ) {
                                Text(tpl.labelAr, style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp))
                            }
                        }
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "تراجع",
                            onClick = {
                                val lastStroke = activeNb.pages.firstOrNull { it.pageIndex == activePageIndex }?.strokes?.lastOrNull()
                                if (lastStroke != null) {
                                    redoStack = redoStack + lastStroke
                                    uiScope.launch {
                                        controller.repo.upsertInkNotebook(InkNotebookEngine.undoLastStroke(activeNb, activePageIndex))
                                    }
                                }
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = "إعادة",
                            active = redoStack.isNotEmpty(),
                            onClick = {
                                val stroke = redoStack.lastOrNull() ?: return@VaelithIconPill
                                redoStack = redoStack.dropLast(1)
                                uiScope.launch {
                                    controller.repo.upsertInkNotebook(InkNotebookEngine.appendStroke(activeNb, activePageIndex, stroke))
                                }
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.DeleteSweep,
                            contentDescription = "مسح الصفحة الحالية",
                            onClick = {
                                redoStack = emptyList()
                                uiScope.launch {
                                    val clearedPages = activeNb.pages.map { p ->
                                        if (p.pageIndex == activePageIndex) p.copy(strokes = emptyList(), studyTapes = emptyList()) else p
                                    }
                                    controller.repo.upsertInkNotebook(activeNb.copy(pages = clearedPages, updatedAtMs = System.currentTimeMillis()))
                                    controller.postStatusMessage("تم مسح محتوى الصفحة ${activePageIndex + 1}")
                                }
                            },
                        )
                        val isBookmarked = activePageIndex in activeNb.bookmarkedPages
                        VaelithIconPill(
                            icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "إشارة مرجعية",
                            active = isBookmarked,
                            onClick = {
                                uiScope.launch {
                                    controller.repo.upsertInkNotebook(InkNotebookEngine.toggleBookmark(activeNb, activePageIndex))
                                }
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "الصفحة السابقة",
                            onClick = {
                                val nextIdx = (activePageIndex - 1).coerceAtLeast(0)
                                if (nextIdx != activePageIndex) {
                                    activePageIndex = nextIdx
                                    uiScope.launch {
                                        controller.repo.upsertInkNotebook(activeNb.copy(lastPageIndex = nextIdx))
                                    }
                                }
                            },
                        )
                        Text("${activePageIndex + 1} / ${activeNb.pages.size.coerceAtLeast(1)}", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        VaelithIconPill(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "الصفحة التالية",
                            onClick = {
                                if (activePageIndex + 1 < activeNb.pages.size) {
                                    val nextIdx = activePageIndex + 1
                                    activePageIndex = nextIdx
                                    uiScope.launch {
                                        controller.repo.upsertInkNotebook(activeNb.copy(lastPageIndex = nextIdx))
                                    }
                                } else {
                                    uiScope.launch {
                                        val (updated, idx) = InkNotebookEngine.addNewPage(activeNb)
                                        controller.repo.upsertInkNotebook(updated.copy(lastPageIndex = idx))
                                        activePageIndex = idx
                                    }
                                }
                            },
                        )
                    }
                }
            }

            // Interactive Vector Ink Canvas
            var erasingDraftNotebook by remember(activeNb.id, activePageIndex) { mutableStateOf<InkNotebook?>(null) }
            val renderedNb = erasingDraftNotebook ?: activeNb
            val currentPage = renderedNb.pages.firstOrNull { it.pageIndex == activePageIndex }
            val latestNb by androidx.compose.runtime.rememberUpdatedState(activeNb)
            VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeNb.id, activePageIndex, activeTool) {
                            detectTapGestures { tap ->
                                val nbNow = latestNb
                                val nx = (tap.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (tap.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val toggled = InkNotebookEngine.toggleStudyTapeAt(nbNow, activePageIndex, nx, ny)
                                if (toggled != nbNow) {
                                    uiScope.launch { controller.repo.upsertInkNotebook(toggled) }
                                }
                            }
                        }
                        .pointerInput(activeNb.id, activePageIndex, activeTool, activeColorHex, strokeScale) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val nbNow = latestNb
                                    val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    when (activeTool) {
                                        InkToolType.STUDY_TAPE -> {
                                            tapeStart = Offset(nx, ny)
                                            tapeCurrent = Offset(nx, ny)
                                        }
                                        InkToolType.ERASER -> {
                                            val erased = InkNotebookEngine.eraseStrokesNear(nbNow, activePageIndex, nx, ny)
                                            if (erased != nbNow) {
                                                erasingDraftNotebook = erased
                                            }
                                        }
                                        else -> activeStrokePoints = listOf(InkPoint(nx, ny))
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val nbNow = erasingDraftNotebook ?: latestNb
                                    val pos = change.position
                                    val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    when (activeTool) {
                                        InkToolType.STUDY_TAPE -> tapeCurrent = Offset(nx, ny)
                                        InkToolType.ERASER -> {
                                            val erased = InkNotebookEngine.eraseStrokesNear(nbNow, activePageIndex, nx, ny)
                                            if (erased != nbNow) {
                                                erasingDraftNotebook = erased
                                            }
                                        }
                                        else -> activeStrokePoints = activeStrokePoints + InkPoint(nx, ny)
                                    }
                                },
                                onDragEnd = {
                                    val nbNow = latestNb
                                    val draftErased = erasingDraftNotebook
                                    erasingDraftNotebook = null
                                    if (activeTool == InkToolType.ERASER) {
                                        if (draftErased != null && draftErased != nbNow) {
                                            redoStack = emptyList()
                                            uiScope.launch { controller.repo.upsertInkNotebook(draftErased) }
                                        }
                                    } else if (activeTool == InkToolType.STUDY_TAPE) {
                                        val s = tapeStart
                                        val e = tapeCurrent
                                        tapeStart = null
                                        tapeCurrent = null
                                        if (s != null && e != null) {
                                            val strip = StudyTapeStrip(
                                                id = UUID.randomUUID().toString(),
                                                x = minOf(s.x, e.x),
                                                y = minOf(s.y, e.y),
                                                width = kotlin.math.abs(e.x - s.x).coerceAtLeast(0.08f),
                                                height = kotlin.math.abs(e.y - s.y).coerceAtLeast(0.035f),
                                            )
                                            uiScope.launch {
                                                controller.repo.upsertInkNotebook(InkNotebookEngine.addStudyTape(nbNow, activePageIndex, strip))
                                            }
                                        }
                                    } else if (activeTool != InkToolType.ERASER && activeTool != InkToolType.LASER_POINTER && activeStrokePoints.isNotEmpty()) {
                                        val pts = activeStrokePoints
                                        activeStrokePoints = emptyList()
                                        val isHl = activeTool == InkToolType.HIGHLIGHTER
                                        val baseW = if (isHl) 0.022f else 0.0045f
                                        val stroke = InkStroke(
                                            id = UUID.randomUUID().toString(),
                                            tool = activeTool,
                                            colorHex = activeColorHex,
                                            widthNorm = (baseW * strokeScale).coerceIn(0.0018f, 0.06f),
                                            alpha = if (isHl) 0.34f else 1f,
                                            points = pts,
                                        )
                                        redoStack = emptyList()
                                        uiScope.launch {
                                            controller.repo.upsertInkNotebook(InkNotebookEngine.appendStroke(nbNow, activePageIndex, stroke))
                                        }
                                    } else {
                                        activeStrokePoints = emptyList()
                                    }
                                },
                                onDragCancel = {
                                    erasingDraftNotebook = null
                                    activeStrokePoints = emptyList()
                                    tapeStart = null
                                    tapeCurrent = null
                                },
                            )
                        },
                ) {
                    // Draw paper template background lines
                    drawDesktopPaperTemplate(activeNb.paperTemplate, c.border.copy(alpha = 0.25f), c.primary.copy(alpha = 0.35f))

                    // Persisted strokes
                    currentPage?.strokes.orEmpty().forEach { stroke ->
                        drawNormalizedStroke(stroke.points, parseInkColor(stroke.colorHex, c.primary).copy(alpha = stroke.alpha), stroke.widthNorm * size.width)
                    }
                    // Live stroke in progress
                    if (activeStrokePoints.isNotEmpty()) {
                        val color = if (activeTool == InkToolType.LASER_POINTER) Color(0xFFFF3B6B) else parseInkColor(activeColorHex, c.primary)
                        val liveBase = if (activeTool == InkToolType.HIGHLIGHTER) 0.022f else 0.0045f
                        drawNormalizedStroke(activeStrokePoints, color, (liveBase * strokeScale).coerceIn(0.0018f, 0.06f) * size.width)
                    }
                    // Study Tape strips (tap to peel/reveal!)
                    currentPage?.studyTapes.orEmpty().forEach { tape ->
                        val tl = Offset(tape.x * size.width, tape.y * size.height)
                        val sz = Size(tape.width * size.width, tape.height * size.height)
                        val fill = parseInkColor(tape.colorHex, Color(0xFFF5C469))
                        drawRoundRect(
                            color = if (tape.isRevealed) fill.copy(alpha = 0.14f) else fill.copy(alpha = 0.92f),
                            topLeft = tl,
                            size = sz,
                            cornerRadius = CornerRadius(6f),
                        )
                        drawRoundRect(color = fill, topLeft = tl, size = sz, cornerRadius = CornerRadius(6f), style = Stroke(width = 1.6f))
                    }
                    // Live tape drag preview
                    val ts = tapeStart
                    val te = tapeCurrent
                    if (ts != null && te != null) {
                        drawRoundRect(
                            color = Color(0xFFF5C469).copy(alpha = 0.55f),
                            topLeft = Offset(minOf(ts.x, te.x) * size.width, minOf(ts.y, te.y) * size.height),
                            size = Size(kotlin.math.abs(te.x - ts.x) * size.width, kotlin.math.abs(te.y - ts.y) * size.height),
                            cornerRadius = CornerRadius(6f),
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog && activeNb != null) {
        Dialog(onDismissRequest = { showRenameDialog = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            VaelithGlassCard(
                modifier = Modifier.widthIn(min = 360.dp, max = 460.dp).padding(20.dp),
                containerColor = c.surfaceElevated,
                contentPadding = PaddingValues(20.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("إعادة تسمية دفتر الحبر", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    IconButton(onClick = { showRenameDialog = false }) { Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = c.muted) }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("الاسم الجديد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(14.dp))
                VaelithPrimaryButton(
                    text = "حفظ الاسم",
                    enabled = renameText.trim().isNotEmpty(),
                    onClick = {
                        val updatedName = renameText.trim()
                        uiScope.launch {
                            controller.repo.upsertInkNotebook(activeNb.copy(title = updatedName, updatedAtMs = System.currentTimeMillis()))
                            controller.postStatusMessage("تمت إعادة تسمية الدفتر إلى «$updatedName»")
                        }
                        showRenameDialog = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDesktopPaperTemplate(
    template: PaperTemplate,
    lineColor: Color,
    accentColor: Color,
) {
    when (template) {
        PaperTemplate.BLANK -> Unit
        PaperTemplate.RULED -> {
            var y = 44f
            while (y < size.height - 20f) {
                drawLine(lineColor, Offset(18f, y), Offset(size.width - 18f, y), 1f)
                y += 32f
            }
        }
        PaperTemplate.GRID -> {
            var x = 28f
            while (x < size.width) { drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 1f); x += 28f }
            var y = 28f
            while (y < size.height) { drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 1f); y += 28f }
        }
        PaperTemplate.DOT_GRID -> {
            var y = 28f
            while (y < size.height) {
                var x = 28f
                while (x < size.width) { drawCircle(lineColor, 1.5f, Offset(x, y)); x += 28f }
                y += 28f
            }
        }
        PaperTemplate.CORNELL -> {
            drawLine(accentColor, Offset(18f, 72f), Offset(size.width - 18f, 72f), 2f)
            drawLine(accentColor, Offset(size.width * 0.72f, 72f), Offset(size.width * 0.72f, size.height - 96f), 2f)
            drawLine(accentColor, Offset(18f, size.height - 96f), Offset(size.width - 18f, size.height - 96f), 2f)
            var y = 104f
            while (y < size.height - 100f) {
                drawLine(lineColor, Offset(18f, y), Offset(size.width - 18f, y), 1f)
                y += 32f
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
    points: List<InkPoint>,
    color: Color,
    strokeWidthPx: Float,
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        drawCircle(color, radius = (strokeWidthPx / 2f).coerceAtLeast(1.5f), center = Offset(points.first().x * size.width, points.first().y * size.height))
        return
    }
    val path = Path().apply {
        moveTo(points.first().x * size.width, points.first().y * size.height)
        for (i in 1 until points.size) {
            lineTo(points[i].x * size.width, points[i].y * size.height)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidthPx.coerceIn(1.5f, 36f), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
