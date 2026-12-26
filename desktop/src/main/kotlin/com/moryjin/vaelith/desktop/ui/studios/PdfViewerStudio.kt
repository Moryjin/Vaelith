package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.AttachmentType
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
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

@Composable
fun PdfViewerStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val uiScope = rememberCoroutineScope()

    var currentPdfPath by remember { mutableStateOf<Path?>(null) }
    var currentPdfConfinedUri by remember { mutableStateOf<String?>(null) }
    var pageCount by remember { mutableStateOf(0) }
    var pageIndex by remember { mutableStateOf(0) }
    var dpi by remember { mutableStateOf(144f) }
    var pageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var annotateMode by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(InkToolType.HIGHLIGHTER) }
    var overlayNotebook by remember { mutableStateOf(InkNotebook(id = UUID.randomUUID().toString(), title = "تعليقات PDF")) }
    var livePoints by remember { mutableStateOf<List<InkPoint>>(emptyList()) }

    LaunchedEffect(currentPdfPath, pageIndex, dpi) {
        val path = currentPdfPath
        if (path == null || !Files.isRegularFile(path)) {
            pageBitmap = null
            return@LaunchedEffect
        }
        val rendered = withContext(Dispatchers.IO) {
            runCatching { DesktopPdfEngine.renderPageToImageBitmap(path, pageIndex, dpi) }.getOrNull()
        }
        pageBitmap = rendered
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary)
                    Column {
                        Text("قارئ ومعلّق PDF", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text(currentPdfPath?.fileName?.toString() ?: "افتح أي ملف PDF للقراءة والتعليق بالحبر وربط الصفحات بالملاحظات", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    VaelithPrimaryButton(
                        text = "فتح PDF",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = {
                            uiScope.launch {
                                val picked = withContext(Dispatchers.IO) {
                                    WindowsFileDialogs.pickOpenFile(title = "اختر ملف PDF", allowedExtensions = listOf("pdf"))
                                } ?: return@launch
                                runCatching {
                                    val savedAttachment = withContext(Dispatchers.IO) {
                                        controller.repo.saveAttachmentFromFile(picked, AttachmentType.PDF)
                                    }
                                    val confinedPath = controller.resolveAttachmentPath(savedAttachment.uri) ?: picked
                                    val count = withContext(Dispatchers.IO) { DesktopPdfEngine.getPageCount(confinedPath) }
                                    val existingNb = withContext(Dispatchers.IO) {
                                        controller.repo.getInkNotebookBySourcePdfUri(savedAttachment.uri)
                                    }
                                    val nb = existingNb ?: InkNotebook(
                                        id = UUID.randomUUID().toString(),
                                        title = savedAttachment.name,
                                        sourcePdfUri = savedAttachment.uri,
                                    )
                                    if (existingNb == null) {
                                        controller.repo.upsertInkNotebook(nb)
                                    }
                                    currentPdfPath = confinedPath
                                    currentPdfConfinedUri = savedAttachment.uri
                                    pageCount = count
                                    pageIndex = nb.lastPageIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
                                    overlayNotebook = nb
                                }.onFailure { controller.postStatusMessage("تعذّر فتح ملف PDF: ${it.message}") }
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
                            Text(if (annotateMode) "التعليق مفعّل" else "تعليق بالحبر", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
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
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp))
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
                                val src = currentPdfPath ?: return@VaelithIconPill
                                val confinedUri = currentPdfConfinedUri ?: src.toAbsolutePath().toString()
                                uiScope.launch {
                                    controller.createNewNote(templateContent = "# ملاحظة حول ${src.fileName} — صفحة ${pageIndex + 1}\n\n")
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
                                val src = currentPdfPath ?: return@VaelithIconPill
                                uiScope.launch {
                                    val safeBase = src.fileName.toString().replace(Regex("[^\\p{L}\\p{N}._\\- ]"), "_")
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
                        VaelithIconPill(icon = Icons.Rounded.ZoomIn, contentDescription = "تكبير", onClick = { dpi = (dpi + 36f).coerceAtMost(288f) })
                        VaelithIconPill(icon = Icons.Rounded.ZoomOut, contentDescription = "تصغير", onClick = { dpi = (dpi - 36f).coerceAtLeast(72f) })
                        VaelithIconPill(icon = Icons.Rounded.ChevronRight, contentDescription = "السابق", onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) })
                        Text("${pageIndex + 1} / $pageCount", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        VaelithIconPill(icon = Icons.Rounded.ChevronLeft, contentDescription = "التالي", onClick = { pageIndex = (pageIndex + 1).coerceAtMost((pageCount - 1).coerceAtLeast(0)) })
                    }
                }
            }
        }

        VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
            val bmp = pageBitmap
            if (bmp == null) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("اضغط «فتح PDF» لاستعراض ملفاتك والتعليق عليها مباشرة بدون إنترنت", color = c.muted)
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val pageAspect = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
                    Box(
                        modifier = Modifier
                            .aspectRatio(pageAspect)
                            .fillMaxSize(),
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
                                            )
                                        }
                                    } else Modifier,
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
