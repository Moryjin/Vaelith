package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPoint
import com.moryjin.moriyumi.core.model.InkStroke
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.vaelith.desktop.media.DesktopPdfEngine
import com.moryjin.vaelith.desktop.media.PdfDocumentSession
import com.moryjin.vaelith.desktop.media.PdfSearchHit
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

private enum class PdfFitMode(val labelAr: String) {
    FIT_WIDTH("ملء العرض"),
    FIT_PAGE("ملء الصفحة"),
}

private data class PdfCacheKey(
    val pageIndex: Int,
    val dpiBucket: Int,
    val rotationDeg: Int,
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalComposeUiApi::class)
@Composable
fun PdfViewerStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val uiScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
    val activePdf by controller.activePdf.collectAsState()

    val currentPdfPath = activePdf?.path
    val currentPdfConfinedUri = activePdf?.confinedUri

    var session by remember(currentPdfPath) { mutableStateOf<PdfDocumentSession?>(null) }
    var sessionError by remember(currentPdfPath) { mutableStateOf<String?>(null) }
    var isOpeningSession by remember(currentPdfPath) { mutableStateOf(false) }

    var fitMode by remember { mutableStateOf(PdfFitMode.FIT_WIDTH) }
    var zoomFactor by remember { mutableStateOf(1.0f) }
    var rotationDeg by remember(currentPdfPath) { mutableStateOf(0) }
    var annotateMode by remember { mutableStateOf(false) }
    var activeTool by remember { mutableStateOf(InkToolType.HIGHLIGHTER) }
    var overlayNotebook by remember { mutableStateOf(InkNotebook(id = UUID.randomUUID().toString(), title = "تعليقات PDF")) }
    var livePageIndex by remember { mutableStateOf(-1) }
    var livePoints by remember { mutableStateOf<List<InkPoint>>(emptyList()) }

    // Interactive Text & Search Side Panel
    var showTextSearchPane by remember { mutableStateOf(false) }
    var searchQuery by remember(currentPdfPath) { mutableStateOf("") }
    var searchHits by remember(currentPdfPath) { mutableStateOf<List<PdfSearchHit>>(emptyList()) }
    var isSearching by remember(currentPdfPath) { mutableStateOf(false) }
    var extractedPageText by remember(currentPdfPath) { mutableStateOf("") }
    var isExtractingText by remember(currentPdfPath) { mutableStateOf(false) }

    // Bounded LRU cache of rendered page bitmaps so continuous scrolling is instant and RAM-safe
    val pageBitmapCache = remember(currentPdfPath) { mutableStateMapOf<PdfCacheKey, ImageBitmap>() }
    val lruOrder = remember(currentPdfPath) { ArrayDeque<PdfCacheKey>() }
    val renderingPages = remember(currentPdfPath) { mutableStateMapOf<PdfCacheKey, Boolean>() }

    val listState = rememberLazyListState()
    val hScrollState = rememberScrollState()
    val readerFocusRequester = remember { FocusRequester() }

    val pageCount = session?.pageCount ?: activePdf?.pageCount ?: 0

    // Track currently centered/visible page automatically while scrolling continuously
    val currentVisiblePage by remember(pageCount) {
        derivedStateOf {
            if (pageCount <= 0) 0
            else {
                val layoutInfo = listState.layoutInfo
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val centered = layoutInfo.visibleItemsInfo.minByOrNull { item ->
                    kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
                }
                (centered?.index ?: listState.firstVisibleItemIndex).coerceIn(0, pageCount - 1)
            }
        }
    }

    var pageJumpInput by remember(currentPdfPath) { mutableStateOf("1") }
    LaunchedEffect(currentVisiblePage) {
        pageJumpInput = (currentVisiblePage + 1).toString()
    }

    // Open single cached PDDocument session for active PDF & dispose cleanly on change/unmount
    DisposableEffect(currentPdfPath) {
        onDispose {
            session?.close()
            session = null
            pageBitmapCache.clear()
            lruOrder.clear()
            renderingPages.clear()
        }
    }

    LaunchedEffect(currentPdfPath, currentPdfConfinedUri) {
        livePoints = emptyList()
        livePageIndex = -1
        session?.close()
        session = null
        pageBitmapCache.clear()
        lruOrder.clear()
        renderingPages.clear()

        val doc = activePdf ?: return@LaunchedEffect
        val path = doc.path
        if (!Files.isRegularFile(path)) {
            sessionError = "لم يتم العثور على ملف PDF في المسار المحلي."
            isOpeningSession = false
            return@LaunchedEffect
        }
        isOpeningSession = true
        sessionError = null

        val openedResult = withContext(Dispatchers.IO) {
            runCatching { PdfDocumentSession.open(path) }
        }
        openedResult.onSuccess { opened ->
            session = opened
            sessionError = null
        }.onFailure { err ->
            session = null
            sessionError = "تعذّر فتح ملف PDF: ${err.message ?: err::class.simpleName}"
            controller.postStatusMessage(sessionError!!)
        }
        isOpeningSession = false

        val lookupResult = withContext(Dispatchers.IO) {
            runCatching { controller.repo.getInkNotebookBySourcePdfUri(doc.confinedUri) }
        }
        val existingNb = lookupResult.getOrNull()
        val nb = existingNb ?: InkNotebook(
            id = UUID.randomUUID().toString(),
            title = doc.displayName,
            sourcePdfUri = doc.confinedUri,
        )
        if (lookupResult.isSuccess && existingNb == null) {
            runCatching { controller.repo.upsertInkNotebook(nb) }
        }
        overlayNotebook = nb
        val initialIdx = nb.lastPageIndex.coerceIn(0, ((session?.pageCount ?: doc.pageCount) - 1).coerceAtLeast(0))
        if (initialIdx > 0) {
            runCatching { listState.scrollToItem(initialIdx) }
        }
        runCatching { readerFocusRequester.requestFocus() }
    }

    // Extract selectable text for the active visible page whenever text panel is open
    LaunchedEffect(showTextSearchPane, session, currentVisiblePage) {
        val activeSession = session
        if (!showTextSearchPane || activeSession == null) return@LaunchedEffect
        isExtractingText = true
        extractedPageText = withContext(Dispatchers.IO) {
            activeSession.extractPageText(currentVisiblePage)
        }
        isExtractingText = false
    }

    fun jumpToPage(targetZeroBased: Int) {
        if (pageCount <= 0) return
        val clamped = targetZeroBased.coerceIn(0, pageCount - 1)
        uiScope.launch {
            listState.animateScrollToItem(clamped)
        }
    }

    fun adjustZoom(delta: Float) {
        zoomFactor = (zoomFactor + delta).coerceIn(0.6f, 3.0f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .focusRequester(readerFocusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || pageCount <= 0) return@onPreviewKeyEvent false
                val ctrl = event.isCtrlPressed || event.isMetaPressed
                when {
                    ctrl && (event.key == Key.Equals || event.key == Key.Plus || event.key == Key.NumPadAdd) -> {
                        adjustZoom(0.2f); true
                    }
                    ctrl && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                        adjustZoom(-0.2f); true
                    }
                    ctrl && (event.key == Key.Zero || event.key == Key.NumPad0) -> {
                        zoomFactor = 1.0f; true
                    }
                    ctrl && event.key == Key.F -> {
                        showTextSearchPane = !showTextSearchPane; true
                    }
                    event.key == Key.PageDown -> {
                        jumpToPage(currentVisiblePage + 1); true
                    }
                    event.key == Key.PageUp -> {
                        jumpToPage(currentVisiblePage - 1); true
                    }
                    else -> false
                }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Compact single-strip interactive toolbar so >90% of the screen stays dedicated to the document
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = activePdf?.displayName ?: "قارئ ومعلّق PDF",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(210.dp),
                    )
                }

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
                                sessionError = "تعذّر فتح ملف PDF: ${err.message ?: err::class.simpleName}"
                                controller.postStatusMessage(sessionError!!)
                            }
                        }
                    },
                )

                if (currentPdfPath != null) {
                    // Fit Width / Fit Page toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            fitMode = if (fitMode == PdfFitMode.FIT_WIDTH) PdfFitMode.FIT_PAGE else PdfFitMode.FIT_WIDTH
                            zoomFactor = 1.0f
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (fitMode == PdfFitMode.FIT_WIDTH) Icons.Rounded.FitScreen else Icons.Rounded.ViewColumn,
                                contentDescription = null,
                                tint = c.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(fitMode.labelAr, style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        }
                    }

                    // Zoom Controls (supports 60% .. 300% + Ctrl+Scroll)
                    VaelithIconPill(
                        icon = Icons.Rounded.ZoomOut,
                        contentDescription = "تصغير",
                        onClick = { adjustZoom(-0.2f) },
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { zoomFactor = 1.0f },
                    ) {
                        Text(
                            text = "${(zoomFactor * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.foreground,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    VaelithIconPill(
                        icon = Icons.Rounded.ZoomIn,
                        contentDescription = "تكبير",
                        onClick = { adjustZoom(0.2f) },
                    )

                    // Direct Page Jump + Prev/Next
                    VaelithIconPill(
                        icon = Icons.Rounded.ChevronRight,
                        contentDescription = "الصفحة السابقة",
                        onClick = { jumpToPage(currentVisiblePage - 1) },
                    )
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            BasicTextField(
                                value = pageJumpInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(4)
                                    pageJumpInput = digits
                                },
                                singleLine = true,
                                cursorBrush = SolidColor(c.primary),
                                textStyle = TextStyle(
                                    color = c.foreground,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                ),
                                modifier = Modifier
                                    .width(38.dp)
                                    .onPreviewKeyEvent { ev ->
                                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                            val num = pageJumpInput.toIntOrNull()
                                            if (num != null && pageCount > 0) {
                                                jumpToPage(num - 1)
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    },
                            )
                            Text("/ $pageCount", style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                    }
                    VaelithIconPill(
                        icon = Icons.Rounded.ChevronLeft,
                        contentDescription = "الصفحة التالية",
                        onClick = { jumpToPage(currentVisiblePage + 1) },
                    )

                    // Rotate 90°
                    VaelithIconPill(
                        icon = Icons.AutoMirrored.Rounded.RotateRight,
                        contentDescription = "تدوير الصفحة 90°",
                        onClick = { rotationDeg = (rotationDeg + 90) % 360 },
                    )

                    // Text Extraction & Search Drawer Toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (showTextSearchPane) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (showTextSearchPane) c.primary else c.border),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showTextSearchPane = !showTextSearchPane },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary, modifier = Modifier.size(15.dp))
                            Text("نص وبحث", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        }
                    }

                    // Ink Annotation Toggle & Tools
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (annotateMode) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (annotateMode) c.primary else c.border),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                            annotateMode = !annotateMode
                            livePoints = emptyList()
                            livePageIndex = -1
                        },
                    ) {
                        Text(
                            if (annotateMode) "التعليق مفعّل" else "تعليق بالحبر",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.foreground,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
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
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { activeTool = tool },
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
                                val updated = InkNotebookEngine.undoLastStroke(overlayNotebook, currentVisiblePage)
                                if (updated != overlayNotebook) {
                                    overlayNotebook = updated
                                    uiScope.launch { controller.repo.upsertInkNotebook(updated) }
                                }
                            },
                        )
                    }

                    // Linked Note, Export Annotated PDF, and Open External
                    VaelithIconPill(
                        icon = Icons.AutoMirrored.Rounded.NoteAdd,
                        contentDescription = "إنشاء ملاحظة مرتبطة بهذه الصفحة",
                        onClick = {
                            val src = currentPdfPath
                            val confinedUri = currentPdfConfinedUri ?: src.toAbsolutePath().toString()
                            uiScope.launch {
                                controller.createNewNote(templateContent = "# ملاحظة حول ${activePdf?.displayName ?: src.fileName} — صفحة ${currentVisiblePage + 1}\n\n")
                                controller.updateActiveNote {
                                    it.copy(sourcePdfUri = confinedUri, sourcePdfPage = currentVisiblePage)
                                }
                                controller.saveActiveNoteNow()
                                controller.postStatusMessage("تم إنشاء ملاحظة مرتبطة بالصفحة ${currentVisiblePage + 1}")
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
                    if (Desktop.isDesktopSupported()) {
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "فتح بالتطبيق الافتراضي في ويندوز",
                            onClick = {
                                uiScope.launch(Dispatchers.IO) {
                                    runCatching { Desktop.getDesktop().open(currentPdfPath.toFile()) }
                                        .onFailure { openErr ->
                                            controller.postStatusMessage("تعذّر الفتح الخارجي: ${openErr.message ?: "خطأ غير متوقع"}")
                                        }
                                }
                            },
                        )
                    }
                }
            }
        }

        // Main Interactive Document Viewport (+ Optional Search & Text Extraction Side Panel)
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VaelithGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(6.dp),
            ) {
                val activeSession = session
                val err = sessionError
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
                    isOpeningSession -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(color = c.primary, modifier = Modifier.size(32.dp))
                                Text("جارٍ فتح مستند PDF...", style = MaterialTheme.typography.bodySmall, color = c.muted)
                            }
                        }
                    }
                    activeSession == null || activeSession.pageCount <= 0 -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary.copy(alpha = 0.65f), modifier = Modifier.size(44.dp))
                                Text(
                                    "اضغط «فتح PDF» أو اسحب أي ملف PDF وأفلته داخل النافذة للقراءة والتعليق عليه مباشرة بدون إنترنت",
                                    color = c.muted,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    else -> {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .onPointerEvent(PointerEventType.Scroll, pass = PointerEventPass.Initial) { event ->
                                    if (event.keyboardModifiers.isCtrlPressed) {
                                        val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                        if (deltaY != 0f) {
                                            adjustZoom(if (deltaY < 0f) 0.15f else -0.15f)
                                            event.changes.forEach { it.consume() }
                                        }
                                    }
                                },
                        ) {
                            val availW = (maxWidth - 28.dp).coerceAtLeast(320.dp)
                            val availH = (maxHeight - 16.dp).coerceAtLeast(260.dp)
                            val latestNotebook by rememberUpdatedState(overlayNotebook)
                            val latestTool by rememberUpdatedState(activeTool)
                            val latestAnnotate by rememberUpdatedState(annotateMode)

                            Box(modifier = Modifier.fillMaxSize()) {
                                LazyColumn(
                                    state = listState,
                                    userScrollEnabled = !annotateMode,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    contentPadding = PaddingValues(vertical = 10.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(end = 12.dp),
                                ) {
                                    items(activeSession.pageCount, key = { it }) { idx ->
                                        val rawAspect = activeSession.pageAspectRatios.getOrElse(idx) { 0.707f }
                                        val pageAspect = if (rotationDeg == 90 || rotationDeg == 270) {
                                            (1f / rawAspect).coerceIn(0.25f, 4f)
                                        } else {
                                            rawAspect
                                        }

                                        // Readable Fit-Width by default (~92% of viewport up to 1080dp) instead of tiny postage-stamp height!
                                        val baseW = when (fitMode) {
                                            PdfFitMode.FIT_WIDTH -> (availW * 0.92f).coerceIn(480.dp, 1080.dp)
                                            PdfFitMode.FIT_PAGE -> {
                                                val fitHByW = availW / pageAspect
                                                if (fitHByW <= availH) availW else availH * pageAspect
                                            }
                                        }
                                        val pageW = baseW * zoomFactor
                                        val pageH = pageW / pageAspect

                                        // Compute crisp DPI bucket matched to actual display pixels on screen
                                        val targetWidthPx = with(density) { pageW.toPx() }
                                        val dpiBucket = (((targetWidthPx / 8.27f).coerceIn(96f, 280f)) / 24f).toInt() * 24
                                        val cacheKey = PdfCacheKey(idx, dpiBucket.coerceAtLeast(96), rotationDeg)
                                        val bmp = pageBitmapCache[cacheKey]
                                            ?: pageBitmapCache.entries.firstOrNull {
                                                it.key.pageIndex == idx && it.key.rotationDeg == rotationDeg
                                            }?.value

                                        LaunchedEffect(cacheKey, activeSession) {
                                            if (pageBitmapCache.containsKey(cacheKey) || renderingPages[cacheKey] == true) return@LaunchedEffect
                                            renderingPages[cacheKey] = true
                                            val rendered = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    activeSession.renderPage(idx, cacheKey.dpiBucket.toFloat(), rotationDeg)
                                                }.getOrNull()
                                            }
                                            renderingPages.remove(cacheKey)
                                            if (rendered != null) {
                                                pageBitmapCache[cacheKey] = rendered
                                                lruOrder.remove(cacheKey)
                                                lruOrder.addLast(cacheKey)
                                                while (lruOrder.size > 10) {
                                                    val oldest = lruOrder.removeFirst()
                                                    pageBitmapCache.remove(oldest)
                                                }
                                            }
                                        }

                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(hScrollState, enabled = !annotateMode),
                                        ) {
                                            Box(
                                                modifier = Modifier.widthIn(min = availW),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(pageW)
                                                        .height(pageH)
                                                    .shadow(10.dp, RoundedCornerShape(6.dp))
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.White)
                                                    .then(
                                                        if (!annotateMode) {
                                                            Modifier
                                                                .pointerInput(idx) {
                                                                    detectTapGestures(
                                                                        onTap = { runCatching { readerFocusRequester.requestFocus() } },
                                                                        onDoubleTap = {
                                                                            zoomFactor = if (zoomFactor < 1.35f) 1.5f else 1.0f
                                                                        },
                                                                    )
                                                                }
                                                                .pointerInput(idx, zoomFactor) {
                                                                    detectDragGestures { change, dragAmount ->
                                                                        change.consume()
                                                                        uiScope.launch {
                                                                            listState.scrollBy(-dragAmount.y)
                                                                            hScrollState.scrollBy(-dragAmount.x)
                                                                        }
                                                                    }
                                                                }
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            ) {
                                                if (bmp != null) {
                                                    Image(
                                                        bitmap = bmp,
                                                        contentDescription = "صفحة PDF ${idx + 1}",
                                                        contentScale = ContentScale.FillBounds,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                } else {
                                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                        CircularProgressIndicator(color = c.primary, modifier = Modifier.size(28.dp))
                                                    }
                                                }

                                                Canvas(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .then(
                                                            if (annotateMode) {
                                                                Modifier.pointerInput(idx, activeTool, overlayNotebook.id) {
                                                                    detectDragGestures(
                                                                        onDragStart = { start ->
                                                                            if (!latestAnnotate) return@detectDragGestures
                                                                            val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                                            val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                                            if (latestTool == InkToolType.ERASER) {
                                                                                val erased = InkNotebookEngine.eraseStrokesNear(latestNotebook, idx, nx, ny)
                                                                                if (erased != latestNotebook) {
                                                                                    overlayNotebook = erased
                                                                                }
                                                                            } else {
                                                                                livePageIndex = idx
                                                                                livePoints = listOf(InkPoint(nx, ny))
                                                                            }
                                                                        },
                                                                        onDrag = { change, _ ->
                                                                            change.consume()
                                                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                                                            if (latestTool == InkToolType.ERASER) {
                                                                                val erased = InkNotebookEngine.eraseStrokesNear(latestNotebook, idx, nx, ny)
                                                                                if (erased != latestNotebook) {
                                                                                    overlayNotebook = erased
                                                                                }
                                                                            } else if (livePageIndex == idx) {
                                                                                livePoints = livePoints + InkPoint(nx, ny)
                                                                            }
                                                                        },
                                                                        onDragEnd = {
                                                                            if (latestTool == InkToolType.ERASER) {
                                                                                val snap = overlayNotebook
                                                                                uiScope.launch { controller.repo.upsertInkNotebook(snap) }
                                                                            } else if (livePageIndex == idx && livePoints.isNotEmpty()) {
                                                                                val isHighlighter = latestTool == InkToolType.HIGHLIGHTER
                                                                                val stroke = InkStroke(
                                                                                    id = UUID.randomUUID().toString(),
                                                                                    tool = latestTool,
                                                                                    colorHex = if (isHighlighter) "#FACC15" else "#EF4444",
                                                                                    widthNorm = if (isHighlighter) 0.018f else 0.0055f,
                                                                                    alpha = if (isHighlighter) 0.36f else 0.92f,
                                                                                    points = livePoints,
                                                                                )
                                                                                val updated = InkNotebookEngine.appendStroke(latestNotebook, idx, stroke)
                                                                                    .copy(lastPageIndex = idx)
                                                                                overlayNotebook = updated
                                                                                livePoints = emptyList()
                                                                                livePageIndex = -1
                                                                                uiScope.launch { controller.repo.upsertInkNotebook(updated) }
                                                                            }
                                                                        },
                                                                        onDragCancel = {
                                                                            livePoints = emptyList()
                                                                            livePageIndex = -1
                                                                        },
                                                                    )
                                                                }
                                                            } else {
                                                                Modifier
                                                            },
                                                        ),
                                                ) {
                                                    val pageStrokes = overlayNotebook.pages.firstOrNull { it.pageIndex == idx }?.strokes.orEmpty()
                                                    pageStrokes.forEach { st ->
                                                        val strokeColor = parseHexColor(st.colorHex, Color(0xFFFACC15)).copy(alpha = st.alpha)
                                                        drawPdfOverlayStroke(st.points, strokeColor, st.widthNorm * size.width)
                                                    }
                                                    if (livePageIndex == idx && livePoints.isNotEmpty()) {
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
                                            Text(
                                                text = "صفحة ${idx + 1} من ${activeSession.pageCount}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.muted,
                                            )
                                        }
                                    }
                                }

                                VerticalScrollbar(
                                    adapter = rememberScrollbarAdapter(scrollState = listState),
                                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Optional Interactive Text Selection & Search Side Drawer
            if (showTextSearchPane && session != null) {
                VaelithGlassCard(
                    modifier = Modifier.width(320.dp).fillMaxHeight(),
                    contentPadding = PaddingValues(12.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("نص الصفحة والبحث", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                            IconButton(onClick = { showTextSearchPane = false }, modifier = Modifier.size(26.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = c.muted, modifier = Modifier.size(16.dp))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("ابحث داخل الملف...", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            VaelithIconPill(
                                icon = Icons.Rounded.Search,
                                contentDescription = "بحث",
                                active = searchQuery.isNotBlank(),
                                onClick = {
                                    val activeSession = session ?: return@VaelithIconPill
                                    val q = searchQuery.trim()
                                    if (q.isEmpty()) {
                                        searchHits = emptyList()
                                        return@VaelithIconPill
                                    }
                                    uiScope.launch {
                                        isSearching = true
                                        searchHits = withContext(Dispatchers.IO) { activeSession.searchText(q) }
                                        isSearching = false
                                        if (searchHits.isEmpty()) {
                                            controller.postStatusMessage("لم يُعثر على «$q» (قد يكون المستند ممسوحاً ضوئياً كصور)")
                                        }
                                    }
                                },
                            )
                        }

                        if (isSearching) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(color = c.primary, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Text("جارٍ البحث في الصفحات...", style = MaterialTheme.typography.labelSmall, color = c.muted)
                            }
                        } else if (searchHits.isNotEmpty()) {
                            Text("نتائج البحث (${searchHits.size})", style = MaterialTheme.typography.labelMedium, color = c.primary)
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().height(150.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                items(searchHits) { hit ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.surface,
                                        border = BorderStroke(1.dp, c.border),
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable {
                                            jumpToPage(hit.pageIndex)
                                        },
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("صفحة ${hit.pageIndex + 1}", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                            Text(hit.snippet, style = MaterialTheme.typography.bodySmall, color = c.foreground, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = c.border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("نص صفحة ${currentVisiblePage + 1}", style = MaterialTheme.typography.labelMedium, color = c.primary)
                            if (extractedPageText.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    VaelithIconPill(
                                        icon = Icons.Rounded.ContentCopy,
                                        contentDescription = "نسخ النص",
                                        onClick = {
                                            clipboard.setText(AnnotatedString(extractedPageText))
                                            controller.postStatusMessage("تم نسخ نص الصفحة ${currentVisiblePage + 1}")
                                        },
                                    )
                                    VaelithIconPill(
                                        icon = Icons.AutoMirrored.Rounded.NoteAdd,
                                        contentDescription = "إنشاء ملاحظة من نص الصفحة",
                                        onClick = {
                                            val textCopy = extractedPageText
                                            val title = "${activePdf?.displayName?.substringBeforeLast('.') ?: "PDF"} — ص ${currentVisiblePage + 1}"
                                            uiScope.launch {
                                                controller.createNewNote(initialTitle = title, templateContent = textCopy)
                                                controller.postStatusMessage("تم إنشاء ملاحظة من نص الصفحة ${currentVisiblePage + 1}")
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface)
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            when {
                                isExtractingText -> {
                                    CircularProgressIndicator(color = c.primary, modifier = Modifier.size(22.dp).align(Alignment.Center))
                                }
                                extractedPageText.isBlank() -> {
                                    Text(
                                        text = "هذه الصفحة عبارة عن صورة ممسوحة ضوئياً (لا تحتوي نصاً مضمّناً للنسخ). يمكنك التكبير حتى 300% أو تفعيل «تعليق بالحبر» للكتابة والتظليل عليها.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                    )
                                }
                                else -> {
                                    SelectionContainer {
                                        Text(
                                            text = extractedPageText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.foreground,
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
