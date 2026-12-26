package com.moryjin.moriyumi.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.MoriyumiPdfEngine
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.DiffKind
import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.data.VaelithDiffEngine
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.media.VoiceNoteRecorderPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Combined Per-Paragraph Text Alignment + optional iA Writer-style Paragraph Focus VisualTransformation.
 *
 * Uses [OffsetMapping.Identity] on pure clean text (zero visible alignment tags or cursor offset bugs).
 * Each aligned paragraph gets its own non-overlapping [androidx.compose.ui.text.ParagraphStyle] so
 * tapping Right / Center / Left in the toolbar moves ONLY the active paragraph or selected lines,
 * never the entire note.
 */
internal data class ParagraphAlignAndFocusVisualTransformation(
    private val alignments: Map<Int, com.moryjin.moriyumi.core.model.WritingTextAlign>,
    private val defaultTextAlign: androidx.compose.ui.text.style.TextAlign,
    private val focusParagraphMode: Boolean,
    private val cursorOffset: Int,
    private val textColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)

        val styled = buildAnnotatedString {
            if (alignments.isNotEmpty()) {
                // Replace non-final '\n' with '\u200B' (1-to-1 length -> OffsetMapping.Identity stays exact!)
                // because Compose MultiParagraph already breaks paragraphs at ParagraphStyle boundaries;
                // leaving '\n' inside a ParagraphStyle causes an extra phantom blank line between paragraphs.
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
                        val composeAlign = when (alignments[lineIdx]) {
                            com.moryjin.moriyumi.core.model.WritingTextAlign.RIGHT -> androidx.compose.ui.text.style.TextAlign.Right
                            com.moryjin.moriyumi.core.model.WritingTextAlign.CENTER -> androidx.compose.ui.text.style.TextAlign.Center
                            com.moryjin.moriyumi.core.model.WritingTextAlign.LEFT -> androidx.compose.ui.text.style.TextAlign.Left
                            com.moryjin.moriyumi.core.model.WritingTextAlign.JUSTIFY -> androidx.compose.ui.text.style.TextAlign.Justify
                            com.moryjin.moriyumi.core.model.WritingTextAlign.START, null -> defaultTextAlign
                        }
                        addStyle(
                            androidx.compose.ui.text.ParagraphStyle(textAlign = composeAlign),
                            lineStart,
                            spanEnd,
                        )
                    }
                    lineIdx++
                    lineStart = nextStart
                }
            } else {
                append(raw)
            }

            if (focusParagraphMode) {
                val safeCursor = cursorOffset.coerceIn(0, raw.length)
                val paraStart = if (safeCursor == 0) 0 else (raw.lastIndexOf('\n', safeCursor - 1) + 1).coerceAtLeast(0)
                val nextNewline = raw.indexOf('\n', safeCursor)
                val paraEnd = if (nextNewline < 0) raw.length else nextNewline

                val dimmed = textColor.copy(alpha = 0.28f)
                if (paraStart > 0) {
                    addStyle(SpanStyle(color = dimmed), 0, paraStart)
                }
                if (paraEnd < raw.length) {
                    addStyle(SpanStyle(color = dimmed), paraEnd, raw.length)
                }
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

/**
 * iA Writer-style Paragraph Focus VisualTransformation:
 * Dims surrounding paragraphs smoothly while keeping the active paragraph under the cursor crisp.
 */
internal data class ParagraphFocusVisualTransformation(
    private val cursorOffset: Int,
    private val textColor: Color,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val safeCursor = cursorOffset.coerceIn(0, raw.length)
        val paraStart = if (safeCursor == 0) 0 else (raw.lastIndexOf('\n', safeCursor - 1) + 1).coerceAtLeast(0)
        val nextNewline = raw.indexOf('\n', safeCursor)
        val paraEnd = if (nextNewline < 0) raw.length else nextNewline

        val dimmed = textColor.copy(alpha = 0.28f)
        val styled = buildAnnotatedString {
            append(raw)
            if (paraStart > 0) {
                addStyle(SpanStyle(color = dimmed), 0, paraStart)
            }
            if (paraEnd < raw.length) {
                addStyle(SpanStyle(color = dimmed), paraEnd, raw.length)
            }
        }
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

/**
 * Pro Offline Voice Player Strip (Live Seekbar + mm:ss Timer + 0.75x / 1x / 1.5x / 2x Speed Toggle).
 */
@Composable
internal fun ProVoicePlayerBar(
    playingUri: String,
    playingName: String,
    recorder: VoiceNoteRecorderPlayer,
    onStop: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val speed by recorder.playbackSpeed.collectAsState()
    var posMs by remember(playingUri) { mutableIntStateOf(0) }
    var durMs by remember(playingUri) { mutableIntStateOf(1) }
    var isDragging by remember(playingUri) { mutableStateOf(false) }
    var dragRatio by remember(playingUri) { mutableFloatStateOf(0f) }

    LaunchedEffect(playingUri) {
        while (true) {
            if (!isDragging) {
                posMs = recorder.currentPositionMs()
                durMs = recorder.totalDurationMs().coerceAtLeast(1)
            }
            delay(250L)
        }
    }

    fun fmtMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val m = totalSec / 60
        val s = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.surfaceTint,
        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = playingName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = c.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { recorder.cyclePlaybackSpeed() },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = tr("سرعة التشغيل"), tint = c.primary, modifier = Modifier.size(13.dp))
                            Text(
                                text = String.format(Locale.US, "%.2gx", speed),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = c.primary,
                            )
                        }
                    }
                    IconButton(onClick = onStop, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Rounded.Stop, contentDescription = tr("إيقاف"), tint = c.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(fmtMs(if (isDragging) (dragRatio * durMs).toInt() else posMs), style = MaterialTheme.typography.labelSmall, color = c.muted)
                Slider(
                    value = if (isDragging) dragRatio else (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f),
                    onValueChange = {
                        isDragging = true
                        dragRatio = it
                    },
                    onValueChangeFinished = {
                        val target = (dragRatio * durMs).toInt()
                        recorder.seekToMs(target)
                        posMs = target
                        isDragging = false
                    },
                    colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary),
                    modifier = Modifier.weight(1f).height(26.dp),
                )
                Text(fmtMs(durMs), style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
        }
    }
}

private suspend fun decodeDownsampledBitmap(context: Context, uriString: String, maxDimPx: Int): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
            val mediaDir = File(context.filesDir, "moriyumi_media")
            if (!com.moryjin.moriyumi.IntentInputValidator.isSafeMediaSourceUri(uriString, context.packageName, listOf(mediaDir))) {
                return@runCatching null
            }
            fun openStream() = if (uriString.startsWith("content://", ignoreCase = true)) {
                context.contentResolver.openInputStream(Uri.parse(uriString))
            } else {
                File(uriString).takeIf { it.exists() }?.inputStream()
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream()?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return@runCatching null
            if (com.moryjin.moriyumi.core.data.ImageSafetyValidator.validateImageDimensions(bounds.outWidth, bounds.outHeight).isFailure) {
                return@runCatching null
            }
            var sample = 1
            while ((bounds.outWidth / sample) > maxDimPx || (bounds.outHeight / sample) > maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            openStream()?.use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull()
    }

/**
 * Inline Visual Image Thumbnails Strip inside Note Editor (with 1-tap Lightbox Zoom & Delete).
 */
@Composable
internal fun InlineImageAttachmentsStrip(
    images: List<NoteAttachment>,
    onOpenLightbox: (NoteAttachment) -> Unit,
    onDeleteImage: (NoteAttachment) -> Unit,
) {
    if (images.isEmpty()) return
    val c = MoriyumiTheme.colors
    val context = LocalContext.current

    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(images, key = { "img-thumb-${it.id}" }) { img ->
            var thumb by remember(img.uri) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(img.uri) {
                thumb = decodeDownsampledBitmap(context, img.uri, maxDimPx = 220)
            }
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .clickable { onOpenLightbox(img) },
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = img.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = c.muted, modifier = Modifier.size(26.dp))
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { onDeleteImage(img) },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("حذف المرفق"), tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
            }
        }
    }
}

/**
 * Full-Screen Pinch-to-Zoom Image Lightbox Dialog.
 */
@Composable
internal fun ImageLightboxDialog(
    image: NoteAttachment,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var bitmap by remember(image.uri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(image.uri) { mutableStateOf(true) }
    var scale by remember(image.uri) { mutableFloatStateOf(1f) }
    var offsetX by remember(image.uri) { mutableFloatStateOf(0f) }
    var offsetY by remember(image.uri) { mutableFloatStateOf(0f) }

    LaunchedEffect(image.uri) {
        isLoading = true
        bitmap = decodeDownsampledBitmap(context, image.uri, maxDimPx = 1600)
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = image.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(image.uri) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val next = (scale * zoom).coerceIn(1f, 4.5f)
                                scale = next
                                if (next > 1.02f) {
                                    offsetX += pan.x
                                    offsetY += pan.y
                                } else {
                                    offsetX = 0f
                                    offsetY = 0f
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        },
                )
            } else if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Image, contentDescription = null, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(42.dp))
                        Text(tr("تعذر تحميل الصورة أو تم نقلها"), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = image.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = tr("حذف المرفق"), tint = Color(0xFFFF6B81))
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = Color.White)
                    }
                }
            }
        }
    }
}

/**
 * Visual Color-Highlighted Diff Dialog comparing a saved snapshot against the current draft.
 */
@Composable
internal fun SnapshotVisualDiffDialog(
    snapshot: NoteSnapshot,
    currentContent: String,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val reportState by androidx.compose.runtime.produceState<com.moryjin.moriyumi.core.data.DiffReport?>(
        initialValue = null,
        key1 = snapshot.id,
        key2 = currentContent,
    ) {
        value = withContext(Dispatchers.Default) {
            VaelithDiffEngine.diffWords(oldText = snapshot.content, newText = currentContent)
        }
    }
    val addedBg = Color(0xFF22C55E).copy(alpha = 0.22f)
    val addedFg = Color(0xFF16A34A)
    val removedBg = Color(0xFFEF4444).copy(alpha = 0.20f)
    val removedFg = Color(0xFFDC2626)

    val diffAnnotated by androidx.compose.runtime.produceState<AnnotatedString?>(
        initialValue = null,
        key1 = reportState,
        key2 = c.foreground,
    ) {
        val report = reportState ?: return@produceState
        value = withContext(Dispatchers.Default) {
            buildAnnotatedString {
                report.segments.forEach { seg ->
                    when (seg.kind) {
                        DiffKind.EQUAL -> append(seg.text)
                        DiffKind.ADDED -> withStyle(SpanStyle(background = addedBg, color = addedFg, fontWeight = FontWeight.SemiBold)) {
                            append(seg.text)
                        }
                        DiffKind.REMOVED -> withStyle(SpanStyle(background = removedBg, color = removedFg, textDecoration = TextDecoration.LineThrough)) {
                            append(seg.text)
                        }
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Rounded.CompareArrows, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                Text(tr("مقارنة النسخ بالفارق"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
        },
        text = {
            val report = reportState
            val rendered = diffAnnotated
            if (report == null || rendered == null) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.CircularProgressIndicator(color = c.primary, modifier = Modifier.size(28.dp))
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(shape = RoundedCornerShape(10.dp), color = addedBg) {
                            Text(
                                text = trf("+%1\$s كلمة مضافة", report.addedWords),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = addedFg,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                        Surface(shape = RoundedCornerShape(10.dp), color = removedBg) {
                            Text(
                                text = trf("-%1\$s كلمة محذوفة", report.removedWords),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = removedFg,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (report.truncated) {
                        Text(
                            text = "…",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.background.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    ) {
                        Text(
                            text = if (rendered.isEmpty()) AnnotatedString(tr("لا توجد فروقات بين هذه اللقطة والنص الحالي.")) else rendered,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.foreground,
                            modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onRestore,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(tr("استعادة هذه النسخة"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق"), color = c.muted)
            }
        },
    )
}

/**
 * Scrivener-Style Offline Book Compiler Dialog:
 * Select a folder (or all notes), reorder chapters, set Book Title & Author, and export a complete
 * compiled PDF or Word (.docx) manuscript with Cover + Table of Contents + Chapters.
 */
@Composable
fun BookCompilerDialog(
    vm: MoriyumiViewModel,
    initialFolderId: String? = null,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val folders by vm.folders.collectAsState()
    val allNotes by vm.activeNotes.collectAsState()

    var selectedFolderId by remember { mutableStateOf(initialFolderId) }
    var bookTitle by remember { mutableStateOf("") }
    var authorName by remember { mutableStateOf("") }

    val orderedChapters = remember { mutableStateListOf<NoteItem>() }
    val excludedIds = remember { mutableStateListOf<String>() }

    var lastSyncedFolderKey by remember { mutableStateOf<String?>("__init__") }
    LaunchedEffect(selectedFolderId, allNotes) {
        val nowMs = System.currentTimeMillis()
        val eligible = allNotes
            .filter {
                !it.isTrashed &&
                    !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                    (selectedFolderId == null || it.folderId == selectedFolderId)
            }
            .sortedBy { it.createdAtMs }
        val folderKey = selectedFolderId ?: "__all__"
        if (lastSyncedFolderKey != folderKey) {
            lastSyncedFolderKey = folderKey
            orderedChapters.clear()
            orderedChapters.addAll(eligible)
            excludedIds.clear()
        } else {
            val eligibleById = eligible.associateBy { it.id }
            val preserved = orderedChapters.mapNotNull { eligibleById[it.id] }
            val preservedIds = preserved.map { it.id }.toSet()
            val added = eligible.filterNot { it.id in preservedIds }
            orderedChapters.clear()
            orderedChapters.addAll(preserved + added)
            excludedIds.removeAll { it !in eligibleById }
        }
        if (bookTitle.isBlank()) {
            bookTitle = folders.firstOrNull { it.id == selectedFolderId }?.name ?: tr("مخطوطة فاليث")
        }
    }

    val includedChapters = orderedChapters.filterNot { it.id in excludedIds }
    val totalWords = remember(includedChapters) {
        includedChapters.sumOf { countWords(it.content) }
    }

    val pdfBookLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri ->
        if (uri == null || includedChapters.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val compiled = VaelithDiffEngine.compileBookManuscript(bookTitle, authorName, includedChapters)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    MoriyumiPdfEngine.exportArabicRtlPdf(bookTitle.ifBlank { tr("مخطوطة فاليث") }, compiled, out)
                } ?: error(tr("تعذر حفظ ملف الكتاب"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (res.isSuccess) tr("تم تجميع الكتاب وتصديره بصيغة PDF بنجاح!") else trf("تعذر التصدير: %1\$s", res.exceptionOrNull()?.message),
                    Toast.LENGTH_LONG,
                ).show()
                if (res.isSuccess) onDismiss()
            }
        }
    }

    val docxBookLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ) { uri ->
        if (uri == null || includedChapters.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val res = runCatching {
                val compiled = VaelithDiffEngine.compileBookManuscript(bookTitle, authorName, includedChapters)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    MoriyumiDocxEngine.exportDocx(bookTitle.ifBlank { tr("مخطوطة فاليث") }, compiled, out)
                } ?: error(tr("تعذر حفظ ملف الكتاب"))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    if (res.isSuccess) tr("تم تجميع الكتاب وتصديره بصيغة Word (.docx) بنجاح!") else trf("تعذر التصدير: %1\$s", res.exceptionOrNull()?.message),
                    Toast.LENGTH_LONG,
                ).show()
                if (res.isSuccess) onDismiss()
            }
        }
    }

    val safeBookFileName = bookTitle.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().take(36).ifBlank { "vaelith_book" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = c.surface.copy(alpha = 0.98f),
            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                        Column {
                            Text(tr("مُجمّع الرواية والكتاب"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
                            Text(
                                trf("%1\$s فصل محدد · %2\$s كلمة إجمالاً", includedChapters.size, totalWords),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                    }
                }

                // Folder Filter Chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val active = selectedFolderId == null
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { selectedFolderId = null },
                        ) {
                            Text(tr("كل الملاحظات"), style = MaterialTheme.typography.labelSmall, color = if (active) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    items(folders, key = { it.id }) { fld ->
                        val active = selectedFolderId == fld.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                selectedFolderId = fld.id
                                bookTitle = fld.name
                            },
                        ) {
                            Text(fld.name, style = MaterialTheme.typography.labelSmall, color = if (active) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bookTitle,
                        onValueChange = { bookTitle = it },
                        label = { Text(tr("عنوان الكتاب")) },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f),
                    )
                    OutlinedTextField(
                        value = authorName,
                        onValueChange = { authorName = it },
                        label = { Text(tr("اسم المؤلف")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }

                HorizontalDivider(color = c.border.copy(alpha = 0.55f))

                if (orderedChapters.isEmpty()) {
                    Text(
                        tr("لا توجد ملاحظات غير مقفلة في هذا المجلد لتجميعها."),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        modifier = Modifier.padding(vertical = 18.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(orderedChapters, key = { _, n -> n.id }) { idx, chapter ->
                            val isIncluded = chapter.id !in excludedIds
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isIncluded) c.background.copy(alpha = 0.7f) else c.background.copy(alpha = 0.35f),
                                border = BorderStroke(1.dp, if (isIncluded) c.border else c.border.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = isIncluded,
                                        onCheckedChange = { checked ->
                                            if (checked) excludedIds.remove(chapter.id) else excludedIds.add(chapter.id)
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = deriveDisplayTitle(chapter.title, chapter.content),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (isIncluded) c.foreground else c.muted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = trf("%1\$s كلمة", countWords(chapter.content)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                        )
                                    }
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            if (idx > 0) {
                                                val item = orderedChapters.removeAt(idx)
                                                orderedChapters.add(idx - 1, item)
                                            }
                                        },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = if (idx > 0) c.primary else c.muted.copy(alpha = 0.3f), modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        enabled = idx < orderedChapters.lastIndex,
                                        onClick = {
                                            if (idx < orderedChapters.lastIndex) {
                                                val item = orderedChapters.removeAt(idx)
                                                orderedChapters.add(idx + 1, item)
                                            }
                                        },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = if (idx < orderedChapters.lastIndex) c.primary else c.muted.copy(alpha = 0.3f), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = includedChapters.isNotEmpty(),
                        onClick = { pdfBookLauncher.launch("$safeBookFileName.pdf") },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tr("تصدير كتاب PDF"), maxLines = 1)
                    }
                    OutlinedButton(
                        enabled = includedChapters.isNotEmpty(),
                        onClick = { docxBookLauncher.launch("$safeBookFileName.docx") },
                        border = BorderStroke(1.dp, c.secondary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(tr("تصدير Word"), color = c.secondary, maxLines = 1)
                    }
                }
            }
        }
    }
}
