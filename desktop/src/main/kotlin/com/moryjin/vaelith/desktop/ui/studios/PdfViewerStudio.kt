package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.vaelith.desktop.media.DesktopPdfEngine
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.nio.file.Files
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfViewerStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val uiScope = rememberCoroutineScope()
    val activePdf by controller.activePdf.collectAsState()

    var pageIndex by remember(activePdf?.confinedUri) { mutableStateOf(0) }
    var zoomFactor by remember { mutableStateOf(1.0f) }
    var pageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var isRendering by remember { mutableStateOf(false) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var annotateMode by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(InkToolType.HIGHLIGHTER) }
    var overlayNotebook by remember { mutableStateOf(InkNotebook(id = UUID.randomUUID().toString(), title = "تعليقات PDF")) }
    var livePoints by remember { mutableStateOf<List<InkPoint>>(emptyList()) }

    val currentPdfPath = activePdf?.path
    val currentPdfConfinedUri = activePdf?.confinedUri
    val pageCount = activePdf?.pageCount ?: 0

    // Load or initialize matching InkNotebook overlay whenever the active PDF changes
    LaunchedEffect(activePdf?.confinedUri) {
        livePoints = emptyList()
        val doc = activePdf ?: return@LaunchedEffect
        val lookupResult = withContext(Dispatchers.IO) {
            runCatching { controller.repo.getInkNotebookBySourcePdfUri(doc.confinedUri) }
        }
        val existingNb = lookupResult.getOrNull()
        val nb = existingNb ?: InkNotebook(
            id = UUID.randomUUID().toString(),
            title = doc.displayName,
            sourcePdfUri = doc.confinedUri,
        )
        // Only persist a new notebook when DB lookup succeeded with null (never duplicate on transient DB error)
        if (lookupResult.isSuccess && existingNb == null) {
            runCatching { controller.repo.upsertInkNotebook(nb) }
        }
        overlayNotebook = nb
        pageIndex = nb.lastPageIndex.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
    }

    // Clear in-progress stroke whenever page changes
    LaunchedEffect(pageIndex) {
        livePoints = emptyList()
    }

    // Render current PDF page cleanly with visible loading/error states (never silently swallowed)
    LaunchedEffect(currentPdfPath, pageIndex, zoomFactor) {
        val path = currentPdfPath
        if (path == null) {
            pageBitmap = null
            renderError = null
            isRendering = false
            return@LaunchedEffect
        }
        if (!Files.isRegularFile(path)) {
            pageBitmap = null
            renderError = "لم يتم العثور على ملف PDF في المسار المحلي."
            isRendering = false
            return@LaunchedEffect
        }
        isRendering = true
        renderError = null
        val targetDpi = (144f * zoomFactor).coerceIn(96f, 260f)
        val result = withContext(Dispatchers.IO) {
            runCatching { DesktopPdfEngine.renderPageToImageBitmap(path, pageIndex, targetDpi) }
        }
        result.onSuccess { bmp ->
            pageBitmap = bmp
            renderError = null
        }.onFailure { err ->
            pageBitmap = null
            renderError = "تعذّر عرض صفحة PDF: ${err.message ?: err::class.simpleName}"
            controller.postStatusMessage(renderError!!)
        }
        isRendering = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || pageCount <= 1) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.PageDown, Key.DirectionLeft -> {
                        pageIndex = (pageIndex + 1).coerceAtMost(pageCount - 1)
                        true
                    }
                    Key.PageUp, Key.DirectionRight -> {
                        pageIndex = (pageIndex - 1).coerceAtLeast(0)
                        true
                    }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("قارئ ومعلّق PDF", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text(
                            activePdf?.displayName ?: "افتح أو اسحب أي ملف PDF إلى النافذة للقراءة والتعليق بالحبر",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VaelithPrimaryButton(
                        text = "فتح PDF",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = {
                            uiScope.launch {
                                val picked = withContext(Dispatchers.IO) {
                                    WindowsFileDialogs.pickOpenFile(title = "اختر ملف PDF", allowedExtensions = listOf("pdf"))
                                } ?: return@launch
                                runCatching {
                                    controller.openPdfInViewer(sourcePath = picked, attachToActiveNote = false)
                                }.onFailure { err ->
                                    renderError = "تعذّر فتح ملف PDF: ${err.message ?: err::class.simpleName}"
                                    controller.postStatusMessage(renderError!!)
                                }
                            }
                        },
                    )
                    if (currentPdfPath != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (annotateMode) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (annotateMode) c.primary else c.border),
                            modifier = Modifier.clickable { annotateMode = !annotateMode },
                        ) {
                            Text(
                                if (annotateMode) "التعليق مفعّل" else "تعليق بالحبر",
                                style = MaterialTheme.typography.labelLarge,
                                color = c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                        if (annotateMode) {
                            listOf(
                                InkToolType.HIGHLIGHTER to "تظليل",
                                InkToolType.FOUNTAIN_PEN to "قلم",
                                InkToolType.ERASER to "ممحاة",
                            ).forEach { (tool, label) ->
                                val selected = activeTool == tool
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) c.primary.copy(alpha = 0.2f) else c.surface,
                                    border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                                    modifier = Modifier.clickable { activeTool = tool },
                                ) {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.foreground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    )
                                }
                            }
                            VaelithIconPill(
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "تراجع عن آخر تعليق",
                                onClick = {
                                    val updated = InkNotebookEngine.undoLastStroke(overlayNotebook, pageIndex)
                                    if (updated != overlayNotebook) {
                                        overlayNotebook = updated
                                        uiScope.launch { controller.repo.upsertInkNotebook(updated) }
                                    }
                                },
                            )
                        }
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.NoteAdd,
                            contentDescription = "إنشاء ملاحظة مرتبطة بهذه الصفحة",
                            onClick = {
                                val src = currentPdfPath
                                val confinedUri = currentPdfConfinedUri ?: src.toAbsolutePath().toString()
                                uiScope.launch {
                                    controller.createNewNote(templateContent = "# ملاحظة حول ${activePdf?.displayName ?: src.fileName} — صفحة ${pageIndex + 1}\n\n")
                                    controller.updateActiveNote {
                                        it.copy(sourcePdfUri = confinedUri, sourcePdfPage = pageIndex)
                                    }
                                    controller.saveActiveNoteNow()
                                    controller.postStatusMessage("تم إنشاء ملاحظة مرتبطة بالصفحة ${pageIndex + 1}")
                                }
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.SaveAlt,
                            contentDescription = "تصدير PDF معلّق",
                            onClick = {
                                val src = currentPdfPath
                                uiScope.launch {
                                    val safeBase = (activePdf?.displayName ?: src.fileName.toString())
                                        .replace(Regex("[^\\p{L}\\p{N}._\\- ]"), "_")
                                    val out = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(
                                            title = "حفظ PDF مع التعليقات",
                                            defaultFileName = "annotated-$safeBase",
                                            allowedExtensions = listOf("pdf"),
                                        )
                                    } ?: return@launch
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            DesktopPdfEngine.exportInkNotebookToPdf(overlayNotebook, sourcePdf = src, outputPdf = out)
                                        }
                                        controller.repo.upsertInkNotebook(overlayNotebook)
                                        controller.postStatusMessage("تم تصدير PDF المعلّق بنجاح")
                                    }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                                }
                            },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.ZoomIn,
                            contentDescription = "تكبير",
                            onClick = { zoomFactor = (zoomFactor + 0.25f).coerceAtMost(2.5f) },
                        )
                        Text("${(zoomFactor * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = c.muted)
                        VaelithIconPill(
                            icon = Icons.Rounded.ZoomOut,
                            contentDescription = "تصغير",
                            onClick = { zoomFactor = (zoomFactor - 0.25f).coerceAtLeast(0.6f) },
                        )
                        VaelithIconPill(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "السابق",
                            onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) },
                        )
                        Text("${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        VaelithIconPill(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "التالي",
                            onClick = { pageIndex = (pageIndex + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0)) },
                        )
                    }
                }
            }
        }

        VaelithGlassCard(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
        ) {
            val bmp = pageBitmap
            val err = renderError
            when {
                err != null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = c.error, modifier = Modifier.size(36.dp))
                            Text(err, style = MaterialTheme.typography.bodyMedium, color = c.error, textAlign = TextAlign.Center)
                            if (currentPdfPath != null && Desktop.isDesktopSupported()) {
                                VaelithIconPill(
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    label = "فتح بالتطبيق الافتراضي في ويندوز",
                                    onClick = {
                                        uiScope.launch(Dispatchers.IO) {
                                            runCatching { Desktop.getDesktop().open(currentPdfPath.toFile()) }
                                                .onFailure { openErr ->
                                                    controller.postStatusMessage("تعذّر فتح الملف بالتطبيق الافتراضي: ${openErr.message ?: "خطأ غير متوقع"}")
                                                }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                isRendering && bmp == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = c.primary, modifier = Modifier.size(32.dp))
                            Text("جارٍ تجهيز صفحة PDF...", style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                    }
                }
                bmp == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary.copy(alpha = 0.65f), modifier = Modifier.size(44.dp))
                            Text(
                                "اضغط «فتح PDF» أو اسحب أي ملف PDF وأفلته داخل النافذة لعرضه والتعليق عليه مباشرة بدون إنترنت",
                                color = c.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                else -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val pageAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                        val availW = (maxWidth - 24.dp).coerceAtLeast(200.dp)
                        val availH = (maxHeight - 24.dp).coerceAtLeast(200.dp)
                        // Fit-to-viewport at 100%, then scale cleanly with zoomFactor and enable scrolling
                        val fitHeightByWidth = availW / pageAspect
                        val baseW = if (fitHeightByWidth <= availH) availW else availH * pageAspect
                        val baseH = if (fitHeightByWidth <= availH) fitHeightByWidth else availH
                        val pageW = baseW * zoomFactor
                        val pageH = baseH * zoomFactor
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll, enabled = !annotateMode)
                                .horizontalScroll(hScroll, enabled = !annotateMode),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(8.dp)
                                    .width(pageW)
                                    .height(pageH)
                                    .shadow(8.dp, RoundedCornerShape(6.dp))
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White),
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "صفحة PDF",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (annotateMode) {
                                                Modifier.pointerInput(pageIndex, activeTool, overlayNotebook.id) {
                                                    detectDragGestures(
                                                        onDragStart = { start ->
                                                            val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            if (activeTool == InkToolType.ERASER) {
                                                                val erased = InkNotebookEngine.eraseStrokesNear(overlayNotebook, pageIndex, nx, ny)
                                                                if (erased != overlayNotebook) {
                                                                    overlayNotebook = erased
                                                                }
                                                            } else {
                                                                livePoints = listOf(InkPoint(nx, ny))
                                                            }
                                                        },
                                                        onDrag = { change, _ ->
                                                            change.consume()
                                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                            if (activeTool == InkToolType.ERASER) {
                                                                val erased = InkNotebookEngine.eraseStrokesNear(overlayNotebook, pageIndex, nx, ny)
                                                                if (erased != overlayNotebook) {
                                                                    overlayNotebook = erased
                                                                }
                                                            } else {
                                                                livePoints = livePoints + InkPoint(nx, ny)
                                                            }
                                                        },
                                                        onDragEnd = {
                                                            if (activeTool == InkToolType.ERASER) {
                                                                val snap = overlayNotebook
                                                                uiScope.launch { controller.repo.upsertInkNotebook(snap) }
                                                            } else if (livePoints.isNotEmpty()) {
                                                                val isHighlighter = activeTool == InkToolType.HIGHLIGHTER
                                                                val stroke = InkStroke(
                                                                    id = UUID.randomUUID().toString(),
                                                                    tool = activeTool,
                                                                    colorHex = if (isHighlighter) "#FACC15" else "#EF4444",
                                                                    widthNorm = if (isHighlighter) 0.018f else 0.0055f,
                                                                    alpha = if (isHighlighter) 0.36f else 0.92f,
                                                                    points = livePoints,
                                                                )
                                                                val updated = InkNotebookEngine.appendStroke(overlayNotebook, pageIndex, stroke)
                                                                    .copy(lastPageIndex = pageIndex)
                                                                overlayNotebook = updated
                                                                livePoints = emptyList()
                                                                uiScope.launch { controller.repo.upsertInkNotebook(updated) }
                                                            }
                                                        },
                                                        onDragCancel = {
                                                            livePoints = emptyList()
                                                        },
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ),
                                ) {
                                    val pageStrokes = overlayNotebook.pages.firstOrNull { it.pageIndex == pageIndex }?.strokes.orEmpty()
                                    pageStrokes.forEach { st ->
                                        val strokeColor = parseHexColor(st.colorHex, Color(0xFFFACC15)).copy(alpha = st.alpha)
                                        drawPdfOverlayStroke(st.points, strokeColor, st.widthNorm * size.width)
                                    }
                                    if (livePoints.isNotEmpty()) {
                                        val liveColor = if (activeTool == InkToolType.HIGHLIGHTER) {
                                            Color(0xFFFACC15).copy(alpha = 0.42f)
                                        } else {
                                            Color(0xFFEF4444).copy(alpha = 0.92f)
                                        }
                                        val liveWidth = (if (activeTool == InkToolType.HIGHLIGHTER) 0.018f else 0.0055f) * size.width
                                        drawPdfOverlayStroke(livePoints, liveColor, liveWidth)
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

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPdfOverlayStroke(
    points: List<InkPoint>,
    color: Color,
    widthPx: Float,
) {
    if (points.isEmpty()) return
    val clampedWidth = widthPx.coerceIn(2f, 28f)
    if (points.size == 1) {
        drawCircle(
            color = color,
            radius = clampedWidth / 2f,
            center = Offset(points.first().x * size.width, points.first().y * size.height),
        )
        return
    }
    val path = ComposePath().apply {
        moveTo(points.first().x * size.width, points.first().y * size.height)
        for (i in 1 until points.size) {
            lineTo(points[i].x * size.width, points[i].y * size.height)
        }
    }
    drawPath(path, color = color, style = Stroke(width = clampedWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
