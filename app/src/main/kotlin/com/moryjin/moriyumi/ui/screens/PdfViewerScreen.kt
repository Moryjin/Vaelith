package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF as AndroidRectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.moryjin.moriyumi.MoriyumiPdfEngine
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.InkNotebookEngine
import com.moryjin.moriyumi.core.model.DefaultPenCase
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.InkPage
import com.moryjin.moriyumi.core.model.InkToolType
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private enum class PdfReadingMode(val labelAr: String) {
    NORMAL("عادي"),
    NIGHT("ليلي"),
    SEPIA("سيبيا"),
}

/**
 * Moriyumi v7.0 «رين» (Ren) — Pro Offline PDF Viewer & Annotator:
 * - Remembers last-read page + Page Bookmarks
 * - Night / Sepia / Normal Eye-Care Filters
 * - Live Ink, Highlighter, Study Tape, Laser Pointer & Stylus-Only Palm Lock over every PDF page
 * - Flexcil-style Study Link note capture back to exact page #X
 * - Composite Annotated PDF Export via Android PdfDocument (100% offline!)
 */
@Composable
fun PdfViewerDialogScreen(
    uriString: String,
    title: String,
    vm: MoriyumiViewModel,
    onClose: () -> Unit,
    onOpenExtractedNote: (String) -> Unit,
    initialPage: Int? = null,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val settings by vm.settings.collectAsState()
    val isHorizontalBookMode = settings.pdfFlipHorizontal

    var pageCount by remember { mutableIntStateOf(0) }
    var currentPage by remember { mutableIntStateOf(initialPage?.coerceAtLeast(0) ?: 0) }
    var pageFlipDirection by remember { mutableIntStateOf(1) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val rendererLock = remember(uriString) { Any() }
    val pageBitmapCache = remember(uriString) { mutableStateMapOf<Int, Bitmap>() }
    val cacheOrder = remember(uriString) { ArrayDeque<Int>() }
    val verticalListState = rememberLazyListState(initialFirstVisibleItemIndex = currentPage.coerceAtLeast(0))

    var readingMode by remember { mutableStateOf(PdfReadingMode.NORMAL) }
    var annotateMode by remember { mutableStateOf(false) }
    var activePreset by remember {
        mutableStateOf(
            DefaultPenCase.PRESETS.firstOrNull { it.tool == InkToolType.HIGHLIGHTER }
                ?: DefaultPenCase.PRESETS.first(),
        )
    }
    var activeTool by remember { mutableStateOf(activePreset.tool) }
    var stylusOnlyLock by remember { mutableStateOf(false) }
    var annotationNotebook by remember(uriString) { mutableStateOf<InkNotebook?>(null) }
    var showPdfSearch by remember { mutableStateOf(false) }
    var pdfSearchQuery by remember { mutableStateOf("") }
    var pdfSearchBusy by remember { mutableStateOf(false) }
    var pdfSearchHits by remember(uriString) { mutableStateOf<List<MoriyumiPdfEngine.PdfSearchHit>>(emptyList()) }
    var showJumpPageDialog by remember { mutableStateOf(false) }
    var jumpPageInput by remember { mutableStateOf("") }

    // Load or create persisted annotation & bookmark record for this PDF
    LaunchedEffect(uriString) {
        val nb = vm.getOrCreatePdfAnnotationNotebook(uriString, title)
        annotationNotebook = nb
        if (initialPage == null && nb.lastPageIndex > 0) {
            currentPage = if (pageCount > 0) nb.lastPageIndex.coerceIn(0, pageCount - 1) else nb.lastPageIndex
        }
    }

    var rendererHolder by remember(uriString) {
        mutableStateOf<Pair<ParcelFileDescriptor, PdfRenderer>?>(null)
    }

    LaunchedEffect(uriString) {
        errorMsg = null
        val opened = withContext(Dispatchers.IO) {
            runCatching {
                require(
                    com.moryjin.moriyumi.IntentInputValidator.isSafeMediaSourceUri(
                        uriString = uriString,
                        appPackageName = context.packageName,
                    ),
                ) { tr("تعذر فتح ملف PDF") }
                val pfd = context.contentResolver.openFileDescriptor(Uri.parse(uriString), "r")
                    ?: error(tr("تعذر فتح ملف PDF"))
                try {
                    val renderer = PdfRenderer(pfd)
                    if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                        runCatching { renderer.close() }
                        runCatching { pfd.close() }
                        throw kotlinx.coroutines.CancellationException("PDF dialog disposed while opening")
                    }
                    pfd to renderer
                } catch (t: Throwable) {
                    runCatching { pfd.close() }
                    throw t
                }
            }
        }
        opened.onSuccess { pair ->
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    synchronized(rendererLock) {
                        runCatching { pair.second.close() }
                        runCatching { pair.first.close() }
                    }
                }
            } else {
                rendererHolder = pair
            }
        }.onFailure { err ->
            if (err !is kotlinx.coroutines.CancellationException) {
                errorMsg = err.message ?: tr("تعذر فتح ملف PDF")
            }
        }
    }

    fun safePageCount(renderer: PdfRenderer?): Int {
        if (renderer == null) return 0
        return synchronized(rendererLock) {
            runCatching { renderer.pageCount }.getOrDefault(0)
        }
    }

    suspend fun renderPageIfNeeded(pageIdx: Int): Bitmap? {
        pageBitmapCache[pageIdx]?.let { return it }
        val renderer = rendererHolder?.second ?: return null
        val bmp = withContext(Dispatchers.IO) {
            synchronized(rendererLock) {
                runCatching {
                    if (pageIdx !in 0 until renderer.pageCount) return@runCatching null
                    renderer.openPage(pageIdx).use { page ->
                        val pw = page.width.coerceAtLeast(1).toFloat()
                        val ph = page.height.coerceAtLeast(1).toFloat()
                        val scale = minOf(2f, 1650f / pw, 2250f / ph).coerceAtLeast(0.5f)
                        val targetW = (pw * scale).toInt().coerceIn(320, 1650)
                        val targetH = (ph * scale).toInt().coerceIn(320, 2250)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(AndroidColor.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }.getOrNull()
            }
        } ?: return null
        pageBitmapCache[pageIdx] = bmp
        cacheOrder.remove(pageIdx)
        cacheOrder.addLast(pageIdx)
        while (cacheOrder.size > 6) {
            val oldest = cacheOrder.removeFirst()
            if (oldest != currentPage && oldest != pageIdx) {
                pageBitmapCache.remove(oldest)
            } else {
                cacheOrder.addLast(oldest)
                break
            }
        }
        return bmp
    }

    LaunchedEffect(rendererHolder, annotationNotebook?.id) {
        val total = withContext(Dispatchers.IO) { safePageCount(rendererHolder?.second) }
        pageCount = total
        if (total > 0 && currentPage !in 0 until total) {
            currentPage = currentPage.coerceIn(0, total - 1)
        }
    }

    LaunchedEffect(rendererHolder, currentPage, isHorizontalBookMode) {
        val renderer = rendererHolder?.second ?: return@LaunchedEffect
        val total = withContext(Dispatchers.IO) { safePageCount(renderer) }
        if (total <= 0) return@LaunchedEffect
        if (currentPage !in 0 until total) {
            currentPage = currentPage.coerceIn(0, total - 1)
            return@LaunchedEffect
        }
        renderPageIfNeeded(currentPage)
        // Prefetch next page in Book Mode for instant crisp page turns
        if (isHorizontalBookMode && currentPage + 1 < total) {
            renderPageIfNeeded(currentPage + 1)
        }
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        annotationNotebook?.let { nb ->
            if (nb.lastPageIndex != currentPage) {
                val updated = nb.copy(lastPageIndex = currentPage, updatedAtMs = System.currentTimeMillis())
                annotationNotebook = updated
                vm.saveInkNotebook(updated)
            }
        }
    }

    // Sync Vertical Scroll position with currentPage only AFTER annotationNotebook loads saved lastPageIndex
    LaunchedEffect(isHorizontalBookMode, pageCount, annotationNotebook?.id) {
        if (!isHorizontalBookMode && pageCount > 0 && annotationNotebook != null) {
            verticalListState.scrollToItem(currentPage.coerceIn(0, pageCount - 1))
            snapshotFlow { verticalListState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { visibleIdx ->
                    if (visibleIdx in 0 until pageCount && visibleIdx != currentPage) {
                        currentPage = visibleIdx
                    }
                }
        }
    }

    DisposableEffect(rendererHolder) {
        val toClose = rendererHolder
        onDispose {
            // Clear references so GC/NativeAllocationRegistry reclaims Bitmaps safely after HWUI RenderThread finishes
            pageBitmapCache.clear()
            cacheOrder.clear()
            // Close PdfRenderer on a background IO thread so Main thread never blocks if export is running
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                synchronized(rendererLock) {
                    runCatching { toClose?.second?.close() }
                    runCatching { toClose?.first?.close() }
                }
            }
        }
    }

    val pdfUndoStacks = remember(uriString) { mutableStateMapOf<Int, List<InkPage>>() }
    val pdfRedoStacks = remember(uriString) { mutableStateMapOf<Int, List<InkPage>>() }
    var lastAnnotatedPageIndex by remember(uriString) { mutableIntStateOf(currentPage) }

    fun applyPdfInkMutation(pageIdx: Int, mutate: (InkNotebook) -> InkNotebook) {
        val cur = annotationNotebook ?: return
        val beforePage = cur.pages.firstOrNull { it.pageIndex == pageIdx } ?: InkPage(pageIdx)
        val updated = mutate(cur)
        if (updated !== cur) {
            val prevStack = pdfUndoStacks[pageIdx].orEmpty()
            pdfUndoStacks[pageIdx] = (prevStack + beforePage).takeLast(30)
            pdfRedoStacks[pageIdx] = emptyList()
            lastAnnotatedPageIndex = pageIdx
            annotationNotebook = updated
            vm.saveInkNotebook(updated)
        }
    }

    fun undoPdfInk() {
        val cur = annotationNotebook ?: return
        val targetPage = if (pdfUndoStacks[lastAnnotatedPageIndex].orEmpty().isNotEmpty()) lastAnnotatedPageIndex else currentPage
        val stack = pdfUndoStacks[targetPage].orEmpty()
        if (stack.isNotEmpty()) {
            val prevPage = stack.last()
            val curPage = cur.pages.firstOrNull { it.pageIndex == targetPage } ?: InkPage(targetPage)
            pdfUndoStacks[targetPage] = stack.dropLast(1)
            pdfRedoStacks[targetPage] = (pdfRedoStacks[targetPage].orEmpty() + curPage).takeLast(30)
            val replacedPages = if (cur.pages.any { it.pageIndex == targetPage }) {
                cur.pages.map { if (it.pageIndex == targetPage) prevPage else it }
            } else {
                cur.pages + prevPage
            }
            val updated = cur.copy(pages = replacedPages, updatedAtMs = System.currentTimeMillis())
            annotationNotebook = updated
            vm.saveInkNotebook(updated)
        } else {
            val updated = InkNotebookEngine.undoLastStroke(cur, targetPage)
            annotationNotebook = updated
            vm.saveInkNotebook(updated)
        }
    }

    fun redoPdfInk() {
        val cur = annotationNotebook ?: return
        val targetPage = if (pdfRedoStacks[lastAnnotatedPageIndex].orEmpty().isNotEmpty()) lastAnnotatedPageIndex else currentPage
        val stack = pdfRedoStacks[targetPage].orEmpty()
        if (stack.isEmpty()) return
        val nextPage = stack.last()
        val curPage = cur.pages.firstOrNull { it.pageIndex == targetPage } ?: InkPage(targetPage)
        pdfRedoStacks[targetPage] = stack.dropLast(1)
        pdfUndoStacks[targetPage] = (pdfUndoStacks[targetPage].orEmpty() + curPage).takeLast(30)
        val replacedPages = if (cur.pages.any { it.pageIndex == targetPage }) {
            cur.pages.map { if (it.pageIndex == targetPage) nextPage else it }
        } else {
            cur.pages + nextPage
        }
        val updated = cur.copy(pages = replacedPages, updatedAtMs = System.currentTimeMillis())
        annotationNotebook = updated
        vm.saveInkNotebook(updated)
    }

    fun goToPage(target: Int) {
        if (pageCount <= 0) return
        val clamped = target.coerceIn(0, pageCount - 1)
        if (clamped == currentPage) return
        pageFlipDirection = if (clamped > currentPage) 1 else -1
        currentPage = clamped
        if (!isHorizontalBookMode) {
            scope.launch { verticalListState.animateScrollToItem(clamped) }
        }
    }

    val pageColorFilter = remember(readingMode) {
        when (readingMode) {
            PdfReadingMode.NORMAL -> null
            PdfReadingMode.NIGHT -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        -0.92f, 0f, 0f, 0f, 238f,
                        0f, -0.92f, 0f, 0f, 242f,
                        0f, 0f, -0.88f, 0f, 248f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
            PdfReadingMode.SEPIA -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0.08f, 0f, 0f, 12f,
                        0.04f, 0.90f, 0f, 0f, 4f,
                        0f, 0.03f, 0.78f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
    }

    val nbLocal = annotationNotebook
    val activeInkPage = nbLocal?.pages?.firstOrNull { it.pageIndex == currentPage } ?: InkPage(currentPage)
    val isBookmarked = nbLocal?.bookmarkedPages?.contains(currentPage) == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .navigationBarsPadding(),
    ) {
        AtelierTopBar(
            title = title.ifBlank { tr("عارض PDF") },
            subtitle = if (pageCount > 0) trf("صفحة %1\$s من %2\$s", currentPage + 1, pageCount) else tr("عارض محلي"),
            onBack = onClose,
            actions = {
                IconButton(onClick = { showPdfSearch = !showPdfSearch }) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = tr("بحث داخل PDF"),
                        tint = if (showPdfSearch) c.primary else c.foreground,
                    )
                }
                IconButton(
                    onClick = {
                        val cur = annotationNotebook ?: return@IconButton
                        val updated = InkNotebookEngine.toggleBookmark(cur, currentPage)
                        annotationNotebook = updated
                        vm.saveInkNotebook(updated)
                    },
                ) {
                    Icon(
                        imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = tr("علامة مرجعية"),
                        tint = if (isBookmarked) c.secondary else c.foreground,
                    )
                }
                IconButton(onClick = { annotateMode = !annotateMode }) {
                    Icon(
                        imageVector = Icons.Rounded.Draw,
                        contentDescription = tr("وضع التعليق"),
                        tint = if (annotateMode) c.primary else c.foreground,
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            val noteId = vm.createPdfLinkedStudyNote(
                                pdfUri = uriString,
                                pdfTitle = title.ifBlank { tr("ملف PDF") },
                                pageIndex = currentPage,
                                excerpt = trf("ملاحظة دراسية مرتبطة بصفحة %1\$s من «%2\$s».", currentPage + 1, title),
                            )
                            Toast.makeText(context, trf("تم إنشاء ملاحظة مرتبطة بصفحة %1\$s", currentPage + 1), Toast.LENGTH_SHORT).show()
                            onOpenExtractedNote(noteId)
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = tr("ربط الصفحة بملاحظة"), tint = c.primary)
                }
                IconButton(
                    onClick = {
                        val renderer = rendererHolder?.second ?: return@IconButton
                        val nb = annotationNotebook
                        scope.launch {
                            val exported = withContext(Dispatchers.IO) {
                                synchronized(rendererLock) {
                                    exportAnnotatedPdfFile(context.cacheDir, renderer, nb, title)
                                }
                            }
                            if (exported != null) {
                                val (outFile, wasTruncated) = exported
                                if (wasTruncated) {
                                    Toast.makeText(
                                        context,
                                        trf("صفحة %1\$s / %2\$s", 250, pageCount),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                                vm.markExternalPickerOrShareInFlight()
                                com.moryjin.moriyumi.MoriyumiNoteTools.shareCacheFile(
                                    context = context,
                                    file = outFile,
                                    mimeType = "application/pdf",
                                    chooserTitle = tr("تصدير PDF المعلَّق"),
                                ).onFailure {
                                    Toast.makeText(context, tr("تعذر تصدير PDF المعلَّق"), Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, tr("تعذر تصدير PDF المعلَّق"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.IosShare, contentDescription = tr("تصدير PDF معلَّق"), tint = c.foreground)
                }
            },
        )

        // Offline PDF Text Search Bar (PDFBox per-page search)
        AnimatedVisibility(visible = showPdfSearch) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = pdfSearchQuery,
                            onValueChange = { pdfSearchQuery = it },
                            placeholder = { Text(tr("ابحث عن كلمة داخل ملف PDF..."), style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (pdfSearchQuery.isNotBlank() && !pdfSearchBusy) {
                                        pdfSearchBusy = true
                                        scope.launch(Dispatchers.IO) {
                                            val hits = runCatching {
                                                if (!com.moryjin.moriyumi.IntentInputValidator.isSafeMediaSourceUri(uriString, context.packageName)) {
                                                    return@runCatching emptyList()
                                                }
                                                context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                                                    MoriyumiPdfEngine.searchPdfPages(context, stream, pdfSearchQuery).getOrDefault(emptyList())
                                                } ?: emptyList()
                                            }.getOrDefault(emptyList())
                                            withContext(Dispatchers.Main) {
                                                pdfSearchHits = hits
                                                pdfSearchBusy = false
                                                if (hits.isNotEmpty()) goToPage(hits.first().pageIndex)
                                                else Toast.makeText(context, tr("لم يتم العثور على نتائج داخل هذا الملف"), Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            enabled = pdfSearchQuery.isNotBlank() && !pdfSearchBusy,
                            onClick = {
                                pdfSearchBusy = true
                                scope.launch(Dispatchers.IO) {
                                    val hits = runCatching {
                                        if (!com.moryjin.moriyumi.IntentInputValidator.isSafeMediaSourceUri(uriString, context.packageName)) {
                                            return@runCatching emptyList()
                                        }
                                        context.contentResolver.openInputStream(Uri.parse(uriString))?.use { stream ->
                                            MoriyumiPdfEngine.searchPdfPages(context, stream, pdfSearchQuery).getOrDefault(emptyList())
                                        } ?: emptyList()
                                    }.getOrDefault(emptyList())
                                    withContext(Dispatchers.Main) {
                                        pdfSearchHits = hits
                                        pdfSearchBusy = false
                                        if (hits.isNotEmpty()) goToPage(hits.first().pageIndex)
                                        else Toast.makeText(context, tr("لم يتم العثور على نتائج داخل هذا الملف"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(if (pdfSearchBusy) "..." else tr("بحث"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (pdfSearchHits.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(pdfSearchHits) { hit ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (hit.pageIndex == currentPage) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, if (hit.pageIndex == currentPage) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { goToPage(hit.pageIndex) },
                                ) {
                                    Text(
                                        text = "${trf("ص %1\$s", hit.pageIndex + 1)} · ${hit.snippet.take(24)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hit.pageIndex == currentPage) c.primary else c.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reading Mode + Book-Flip/Vertical Toggle + Extract + Bookmarks Quick Strip
        LazyRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.primary.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { vm.setPdfFlipHorizontal(!isHorizontalBookMode) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = if (isHorizontalBookMode) Icons.AutoMirrored.Rounded.MenuBook else Icons.Rounded.ViewDay,
                            contentDescription = null,
                            tint = c.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isHorizontalBookMode) tr("تقليب عرضي ككتاب") else tr("تمرير طولي مستمر"),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = c.primary,
                        )
                    }
                }
            }
            items(PdfReadingMode.entries) { m ->
                val active = readingMode == m
                val modeIcon = when (m) {
                    PdfReadingMode.NORMAL -> Icons.Rounded.WbSunny
                    PdfReadingMode.NIGHT -> Icons.Rounded.DarkMode
                    PdfReadingMode.SEPIA -> Icons.Rounded.AutoStories
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.4f),
                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { readingMode = m },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(modeIcon, contentDescription = null, tint = if (active) c.primary else c.muted, modifier = Modifier.size(13.dp))
                        Text(tr(m.labelAr), style = MaterialTheme.typography.labelSmall, color = if (active) c.primary else c.foreground)
                    }
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.surfaceTint.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                        scope.launch {
                            vm.importDocumentFromUri(Uri.parse(uriString))
                                .onSuccess { (noteId, _) ->
                                    Toast.makeText(context, tr("تم استخراج النص كملاحظة"), Toast.LENGTH_SHORT).show()
                                    onOpenExtractedNote(noteId)
                                }
                                .onFailure { err ->
                                    Toast.makeText(context, err.message ?: tr("تعذر استخراج النص من ملف PDF"), Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(tr("استخراج النص"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                    }
                }
            }
            if (nbLocal != null && nbLocal.bookmarkedPages.isNotEmpty()) {
                items(nbLocal.bookmarkedPages) { bmPage ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.secondary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { goToPage(bmPage) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = c.secondary, modifier = Modifier.size(12.dp))
                            Text(trf("ص %1\$s", bmPage + 1), style = MaterialTheme.typography.labelSmall, color = c.secondary)
                        }
                    }
                }
            }
        }

        // Annotation Toolbar (when Annotate Mode is ON)
        if (annotateMode) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(DefaultPenCase.PRESETS) { preset ->
                    val col = parseHexColor(preset.colorHex, c.primary)
                    val active = activePreset.id == preset.id && activeTool == preset.tool
                    Surface(
                        shape = CircleShape,
                        color = if (active) col.copy(alpha = 0.3f) else c.surfaceTint.copy(alpha = 0.4f),
                        border = BorderStroke(if (active) 2.dp else 1.dp, if (active) col else c.border),
                        modifier = Modifier.size(32.dp).clip(CircleShape).clickable {
                            activePreset = preset
                            activeTool = preset.tool
                        },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(col))
                        }
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeTool == InkToolType.STUDY_TAPE) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.4f),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { activeTool = InkToolType.STUDY_TAPE },
                    ) {
                        Text(tr("شريط إخفاء"), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeTool == InkToolType.LASER_POINTER) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.4f),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { activeTool = InkToolType.LASER_POINTER },
                    ) {
                        Text(tr("ليزر"), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeTool == InkToolType.ERASER) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.4f),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { activeTool = InkToolType.ERASER },
                    ) {
                        Text(tr("ممحاة"), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (stylusOnlyLock) c.secondary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.4f),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { stylusOnlyLock = !stylusOnlyLock },
                    ) {
                        Text(if (stylusOnlyLock) tr("قلم فقط") else tr("لمس + قلم"), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                    }
                }
                item {
                    IconButton(
                        onClick = { undoPdfInk() },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = tr("تراجع"), tint = c.foreground, modifier = Modifier.size(18.dp))
                    }
                }
                item {
                    val hasRedo = pdfRedoStacks[lastAnnotatedPageIndex].orEmpty().isNotEmpty() ||
                        pdfRedoStacks[currentPage].orEmpty().isNotEmpty()
                    IconButton(
                        onClick = { redoPdfInk() },
                        enabled = hasRedo,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = tr("إعادة"),
                            tint = if (hasRedo) c.foreground else c.muted.copy(alpha = 0.4f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Main PDF Page Canvas: Horizontal Book Page-Flip OR Continuous Vertical Scroll
        val err = errorMsg
        if (err != null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(err, style = MaterialTheme.typography.bodyMedium, color = c.error)
            }
        } else if (isHorizontalBookMode) {
            var swipeAccumX by remember(currentPage) { mutableFloatStateOf(0f) }
            var swipeConsumed by remember(currentPage) { mutableStateOf(false) }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .then(
                        if (!annotateMode) {
                            Modifier.pointerInput(currentPage, pageCount, isRtl) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 3.5f)
                                    scale = nextScale
                                    if (nextScale > 1.02f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                        swipeAccumX = 0f
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                        if (!swipeConsumed && zoom in 0.98f..1.02f && abs(pan.x) > abs(pan.y)) {
                                            swipeAccumX += pan.x
                                            if (abs(swipeAccumX) >= 92f) {
                                                val goNext = if (isRtl) swipeAccumX > 0f else swipeAccumX < 0f
                                                val targetPage = if (goNext) currentPage + 1 else currentPage - 1
                                                swipeAccumX = 0f
                                                if (targetPage in 0 until pageCount) {
                                                    swipeConsumed = true
                                                    goToPage(targetPage)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        } else Modifier,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = currentPage,
                    transitionSpec = {
                        val slideSign = if (isRtl) -pageFlipDirection else pageFlipDirection
                        (slideInHorizontally(tween(240)) { w -> (w * 0.36f * slideSign).toInt() } + fadeIn(tween(200)))
                            .togetherWith(slideOutHorizontally(tween(210)) { w -> (-w * 0.24f * slideSign).toInt() } + fadeOut(tween(170)))
                    },
                    label = "pdfBookPageTurn",
                ) { pageIdx ->
                    val bmp = pageBitmapCache[pageIdx]
                    val pageInk = nbLocal?.pages?.firstOrNull { it.pageIndex == pageIdx } ?: InkPage(pageIdx)
                    if (bmp != null) {
                        val pageRatio = if (bmp.height > 0) (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.25f, 4.0f) else 0.72f
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offsetX
                                    translationY = offsetY
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                                shadowElevation = 6.dp,
                                modifier = Modifier.aspectRatio(pageRatio),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = tr("صفحة PDF"),
                                        contentScale = ContentScale.Fit,
                                        colorFilter = pageColorFilter,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // Subtle book spine shadow on the binding edge
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .width(14.dp)
                                            .fillMaxHeight()
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(Color.Black.copy(alpha = 0.14f), Color.Transparent),
                                                ),
                                            ),
                                    )
                                    if (annotateMode || pageInk.strokes.isNotEmpty() || pageInk.studyTapes.isNotEmpty()) {
                                        InkAnnotationCanvasOverlay(
                                            page = pageInk,
                                            paperTemplate = null,
                                            activeTool = activeTool,
                                            activePreset = activePreset,
                                            stylusOnlyLock = stylusOnlyLock,
                                            readOnly = !annotateMode,
                                            onStrokeCommitted = { stroke ->
                                                if (!annotateMode) return@InkAnnotationCanvasOverlay
                                                applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.appendStroke(cur, pageIdx, stroke) }
                                            },
                                            onEraseAt = { nx, ny ->
                                                if (!annotateMode) return@InkAnnotationCanvasOverlay
                                                applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.eraseStrokesNear(cur, pageIdx, nx, ny) }
                                            },
                                            onAddStudyTape = { strip ->
                                                if (!annotateMode) return@InkAnnotationCanvasOverlay
                                                applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.addStudyTape(cur, pageIdx, strip) }
                                            },
                                            onToggleStudyTapeAt = { nx, ny ->
                                                val cur = annotationNotebook ?: return@InkAnnotationCanvasOverlay
                                                val updated = InkNotebookEngine.toggleStudyTapeAt(cur, pageIdx, nx, ny)
                                                annotationNotebook = updated
                                                vm.saveInkNotebook(updated)
                                            },
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = c.primary)
                        }
                    }
                }
            }
        } else {
            // Vertical Continuous Scroll Reading Mode
            LazyColumn(
                state = verticalListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(count = pageCount, key = { idx -> "pdf-vpage-$idx" }) { pageIdx ->
                    LaunchedEffect(pageIdx, rendererHolder) {
                        renderPageIfNeeded(pageIdx)
                    }
                    val bmp = pageBitmapCache[pageIdx]
                    val pageInk = nbLocal?.pages?.firstOrNull { it.pageIndex == pageIdx } ?: InkPage(pageIdx)
                    val ratio = if (bmp != null && bmp.height > 0) bmp.width.toFloat() / bmp.height.toFloat() else 0.72f
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(ratio.coerceIn(0.25f, 4.0f)),
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = tr("صفحة PDF"),
                                    contentScale = ContentScale.Fit,
                                    colorFilter = pageColorFilter,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (annotateMode || pageInk.strokes.isNotEmpty() || pageInk.studyTapes.isNotEmpty()) {
                                    InkAnnotationCanvasOverlay(
                                        page = pageInk,
                                        paperTemplate = null,
                                        activeTool = activeTool,
                                        activePreset = activePreset,
                                        stylusOnlyLock = stylusOnlyLock,
                                        readOnly = !annotateMode,
                                        onStrokeCommitted = { stroke ->
                                            if (!annotateMode) return@InkAnnotationCanvasOverlay
                                            applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.appendStroke(cur, pageIdx, stroke) }
                                        },
                                        onEraseAt = { nx, ny ->
                                            if (!annotateMode) return@InkAnnotationCanvasOverlay
                                            applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.eraseStrokesNear(cur, pageIdx, nx, ny) }
                                        },
                                        onAddStudyTape = { strip ->
                                            if (!annotateMode) return@InkAnnotationCanvasOverlay
                                            applyPdfInkMutation(pageIdx) { cur -> InkNotebookEngine.addStudyTape(cur, pageIdx, strip) }
                                        },
                                        onToggleStudyTapeAt = { nx, ny ->
                                            val cur = annotationNotebook ?: return@InkAnnotationCanvasOverlay
                                            val updated = InkNotebookEngine.toggleStudyTapeAt(cur, pageIdx, nx, ny)
                                            annotationNotebook = updated
                                            vm.saveInkNotebook(updated)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            } else {
                                CircularProgressIndicator(color = c.primary)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.52f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp),
                            ) {
                                Text(
                                    text = "${pageIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (pageCount > 1) {
            Surface(
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { goToPage(currentPage - 1) }, enabled = currentPage > 0) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = tr("السابقة"), tint = c.foreground)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                jumpPageInput = (currentPage + 1).toString()
                                showJumpPageDialog = true
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(trf("صفحة %1\$s / %2\$s", currentPage + 1, pageCount), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.primary)
                        Text(
                            text = if (isHorizontalBookMode && scale <= 1.02f) tr("اضغط للقفز لصفحة أو اسحب للتقليب") else tr("اضغط للانتقال السريع لأي صفحة"),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                    IconButton(onClick = { goToPage(currentPage + 1) }, enabled = currentPage < pageCount - 1) {
                        Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = tr("التالية"), tint = c.foreground)
                    }
                }
            }
        }
    }

    if (showJumpPageDialog && pageCount > 1) {
        AlertDialog(
            onDismissRequest = { showJumpPageDialog = false },
            containerColor = c.surface,
            title = { Text(tr("الانتقال السريع لصفحة"), color = c.foreground, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = jumpPageInput,
                    onValueChange = { raw -> jumpPageInput = raw.filter { it.isDigit() }.take(4) },
                    label = { Text(trf("رقم الصفحة (1 - %1\$s)", pageCount)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            val target = jumpPageInput.toIntOrNull()
                            if (target != null && target in 1..pageCount) {
                                goToPage(target - 1)
                                showJumpPageDialog = false
                            }
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = jumpPageInput.toIntOrNull()
                        if (target != null && target in 1..pageCount) {
                            goToPage(target - 1)
                            showJumpPageDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("انتقال")) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpPageDialog = false }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }
}

private fun exportAnnotatedPdfFile(
    cacheDir: File,
    renderer: PdfRenderer,
    notebook: InkNotebook?,
    title: String,
): Pair<File, Boolean>? = runCatching {
    val doc = PdfDocument()
    var activeOutPage: PdfDocument.Page? = null
    try {
        val rawTotal = renderer.pageCount
        val total = rawTotal.coerceAtMost(250)
        val wasTruncated = rawTotal > total
        // Adaptive resolution & RGB_565 (50% lower native RAM) to prevent OOM on long 100–250 page PDFs
        val maxW = when {
            total > 120 -> 720f
            total > 50 -> 960f
            else -> 1200f
        }
        val maxH = when {
            total > 120 -> 960f
            total > 50 -> 1280f
            else -> 1600f
        }
        for (i in 0 until total) {
            renderer.openPage(i).use { srcPage ->
                val pw = srcPage.width.coerceAtLeast(1).toFloat()
                val ph = srcPage.height.coerceAtLeast(1).toFloat()
                val scale = minOf(1.5f, maxW / pw, maxH / ph).coerceAtLeast(0.45f)
                val w = (pw * scale).toInt().coerceIn(280, maxW.toInt())
                val h = (ph * scale).toInt().coerceIn(280, maxH.toInt())
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
                try {
                    bmp.eraseColor(AndroidColor.WHITE)
                    srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)

                    val pageInfo = PdfDocument.PageInfo.Builder(w, h, i + 1).create()
                    val outPage = doc.startPage(pageInfo)
                    activeOutPage = outPage
                    val canvas: AndroidCanvas = outPage.canvas
                    canvas.drawBitmap(bmp, 0f, 0f, null)

                    val inkPage = notebook?.pages?.firstOrNull { it.pageIndex == i }
                    inkPage?.strokes?.forEach { stroke ->
                        val pts = stroke.points
                        if (pts.isNotEmpty()) {
                            val col = runCatching { AndroidColor.parseColor(stroke.colorHex) }.getOrDefault(AndroidColor.CYAN)
                            val avgPressure = pts.map { it.pressure }.average().toFloat().coerceIn(0.45f, 1.8f)
                            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                style = AndroidPaint.Style.STROKE
                                strokeCap = AndroidPaint.Cap.ROUND
                                strokeJoin = AndroidPaint.Join.ROUND
                                color = AndroidColor.argb(
                                    (stroke.alpha.coerceIn(0.15f, 1f) * 255).toInt(),
                                    AndroidColor.red(col),
                                    AndroidColor.green(col),
                                    AndroidColor.blue(col),
                                )
                                strokeWidth = (stroke.widthNorm * w * avgPressure).coerceIn(2f, 40f)
                            }
                            if (pts.size == 1) {
                                canvas.drawPoint(pts[0].x * w, pts[0].y * h, paint)
                            } else {
                                val path = AndroidPath().apply {
                                    moveTo(pts.first().x * w, pts.first().y * h)
                                    for (idx in 1 until pts.size) {
                                        val prev = pts[idx - 1]
                                        val curr = pts[idx]
                                        val midX = ((prev.x + curr.x) * 0.5f) * w
                                        val midY = ((prev.y + curr.y) * 0.5f) * h
                                        quadTo(prev.x * w, prev.y * h, midX, midY)
                                    }
                                    lineTo(pts.last().x * w, pts.last().y * h)
                                }
                                canvas.drawPath(path, paint)
                            }
                        }
                    }
                    inkPage?.studyTapes?.filterNot { it.isRevealed }?.forEach { strip ->
                        val col = runCatching { AndroidColor.parseColor(strip.colorHex) }.getOrDefault(AndroidColor.YELLOW)
                        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = col }
                        canvas.drawRoundRect(
                            AndroidRectF(strip.x * w, strip.y * h, (strip.x + strip.width) * w, (strip.y + strip.height) * h),
                            8f,
                            8f,
                            paint,
                        )
                    }
                    doc.finishPage(outPage)
                    activeOutPage = null
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
        }
        val safeName = title.replace(Regex("""[\\/:*?"<>|]"""), "_").take(32).ifBlank { "vaelith_annotated" }
        val exportDir = File(cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.pdf")
        outFile.outputStream().use { doc.writeTo(it) }
        outFile to wasTruncated
    } finally {
        activeOutPage?.let { p -> runCatching { doc.finishPage(p) } }
        runCatching { doc.close() }
    }
}.getOrNull()
