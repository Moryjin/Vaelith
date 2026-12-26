package com.moryjin.moriyumi.ui.screens

import android.content.Context
import android.view.View
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiPdfEngine
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.data.VaelithAuthorSuiteEngine
import com.moryjin.moriyumi.core.data.VaelithEpub3Compiler
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookDividerStyle
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.BookTrimSize
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.StoryBibleEntity
import com.moryjin.moriyumi.core.model.StoryEntityKind
import com.moryjin.moriyumi.core.model.StoryTimelineEvent
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset
import com.moryjin.moriyumi.core.model.VaelithI18n
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.UUID

/**
 * VÆLITH 1.2 «NEON» — Complete Offline Author Studio (Android).
 * Unifies:
 * 0. الهدف والموعد (Ulysses deadline-aware daily word quota + rest days + Series binding)
 * 1. بطاقات الفصول (Scrivener visual Corkboard index cards with status/POV/synopsis/reorder)
 * 2. الخط الزمني (Aeon dual chronological vs narrative order + auto character age + conflict warnings)
 * 3. موسوعة العالم (World Anvil & Campfire series-shared characters, birth/death years, lore)
 * 4. الطباعة والمراجعة (Atticus print-ready PDF/EPUB 3 typesetting + offline DOCX review comments)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VaelithAuthorStudioSection(
    vm: MoriyumiViewModel,
    summaries: List<NoteSummary>,
    context: Context,
    view: View,
    scope: CoroutineScope,
    hapticsPreset: VaelithHapticsPreset,
    onOpenNote: (String) -> Unit,
    onDismissSheet: () -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val workspace by vm.authorStudio.collectAsStateWithLifecycle()
    val isDecoySession by vm.isDecoySessionActive.collectAsStateWithLifecycle()

    var selectedBookId by remember { mutableStateOf<String?>(null) }
    val activeBook = workspace.books.firstOrNull { it.id == selectedBookId } ?: workspace.books.firstOrNull()

    var showNewBookForm by remember { mutableStateOf(false) }
    var newBookTitle by remember { mutableStateOf("") }
    var newBookAuthor by remember { mutableStateOf("") }
    var newBookSeries by remember { mutableStateOf("") }
    var newBookTargetWords by remember { mutableStateOf("50000") }
    var subTab by remember { mutableIntStateOf(0) }

    // DOCX editorial review comment importer
    val docxReviewImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val book = activeBook ?: return@rememberLauncherForActivityResult
        if (uri == null || isDecoySession) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        MoriyumiDocxEngine.importDocxWithComments(stream, "review.docx").getOrThrow()
                    } ?: error(tr("تعذر قراءة ملف Word"))
                }
            }
            res.onSuccess { review ->
                if (review.comments.isEmpty()) {
                    onStatusMessage(tr("لم يُعثر على تعليقات هامشية داخل مستند Word."))
                } else {
                    val currentExisting = workspace.reviewCommentsByBookId[book.id].orEmpty()
                    val newlyAdded = review.comments.filterNot { nc ->
                        currentExisting.any {
                            it.author == nc.author && it.quotedSnippet == nc.quotedSnippet && it.commentText == nc.commentText
                        }
                    }
                    if (newlyAdded.isNotEmpty()) {
                        vm.updateAuthorStudio { ws ->
                            val existing = ws.reviewCommentsByBookId[book.id].orEmpty()
                            val uniqueIncoming = review.comments.filterNot { nc ->
                                existing.any {
                                    it.author == nc.author && it.quotedSnippet == nc.quotedSnippet && it.commentText == nc.commentText
                                }
                            }
                            ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (book.id to (existing + uniqueIncoming)))
                        }
                    }
                    onStatusMessage(trf("تم استيراد %1\$s تعليق مراجعة من Word بنجاح ✨", newlyAdded.size))
                }
            }.onFailure { err ->
                onStatusMessage(err.message ?: tr("فشل استيراد تعليقات المراجعة."))
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Top bar: Studio title + New book button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                    Text(
                        tr("استوديو المؤلف"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                    )
                }
                OutlinedButton(
                    onClick = {
                        VaelithHaptics.tick(view, hapticsPreset)
                        showNewBookForm = !showNewBookForm
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(tr("كتاب جديد"), style = MaterialTheme.typography.labelSmall)
                }
            }

            // Book selector chips
            if (workspace.books.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(workspace.books, key = { it.id }) { book ->
                        val sel = book.id == activeBook?.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    VaelithHaptics.tick(view, hapticsPreset)
                                    selectedBookId = book.id
                                    showNewBookForm = false
                                },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(
                                    text = book.title.ifBlank { tr("كتاب بلا عنوان") },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                                    color = if (sel) c.primary else c.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (book.seriesName.isNotBlank()) {
                                    Text(
                                        text = book.seriesName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Create new book form
            if (showNewBookForm || activeBook == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            tr("إنشاء مشروع كتاب أو رواية"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = c.primary,
                        )
                        OutlinedTextField(
                            value = newBookTitle,
                            onValueChange = { newBookTitle = it },
                            label = { Text(tr("عنوان الكتاب / الرواية")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = newBookAuthor,
                                onValueChange = { newBookAuthor = it },
                                label = { Text(tr("اسم المؤلف")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = newBookTargetWords,
                                onValueChange = { newBookTargetWords = it.filter(Char::isDigit).take(7) },
                                label = { Text(tr("هدف الكلمات")) },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                        OutlinedTextField(
                            value = newBookSeries,
                            onValueChange = { newBookSeries = it },
                            label = { Text(tr("اسم السلسلة (اختياري — يشارك الشخصيات والعالم)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                if (isDecoySession) return@Button
                                val title = newBookTitle.trim().ifBlank { tr("مخطوطة جديدة") }
                                val id = "book_${UUID.randomUUID()}"
                                val created = BookProjectRecord(
                                    id = id,
                                    title = title,
                                    author = newBookAuthor.trim(),
                                    seriesName = newBookSeries.trim(),
                                    targetWordCount = (newBookTargetWords.toIntOrNull() ?: 50_000).coerceIn(500, 1_000_000),
                                    languageTag = if (VaelithI18n.activeLanguageTag.startsWith("ar", ignoreCase = true)) "ar" else "en",
                                )
                                vm.updateAuthorStudio { ws -> ws.copy(books = ws.books + created) }
                                selectedBookId = id
                                newBookTitle = ""
                                newBookAuthor = ""
                                newBookSeries = ""
                                showNewBookForm = false
                                VaelithHaptics.confirm(view, hapticsPreset)
                                onStatusMessage(trf("تم إنشاء مشروع الكتاب «%1\$s» ✨", title))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("بدء مشروع الكتاب"))
                        }
                    }
                }
            }

            // Active book studio workspace
            if (activeBook != null && !showNewBookForm) {
                val summaryById = remember(summaries) { summaries.associateBy { it.id } }
                val liveBookWords = remember(activeBook.chapters, summaryById) {
                    activeBook.chapters.sumOf { ch -> summaryById[ch.noteId]?.cachedWordCount ?: 0 }
                }
                val resolvedEntities = remember(workspace, activeBook) {
                    VaelithAuthorSuiteEngine.resolveEntitiesForBook(workspace, activeBook)
                }
                val resolvedTimeline = remember(workspace, activeBook) {
                    VaelithAuthorSuiteEngine.resolveTimelineForBook(workspace, activeBook)
                }

                // 5 Inner Sub-Tabs
                val subTabs = listOf(
                    0 to tr("الهدف والموعد"),
                    1 to tr("بطاقات الفصول"),
                    2 to tr("الخط الزمني"),
                    3 to tr("موسوعة العالم"),
                    4 to tr("الطباعة والمراجعة"),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(subTabs, key = { it.first }) { (idx, label) ->
                        val sel = subTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) c.primary.copy(alpha = 0.2f) else c.surface,
                            border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    VaelithHaptics.tick(view, hapticsPreset)
                                    subTab = idx
                                },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                                color = if (sel) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                fun updateActiveBook(transform: (BookProjectRecord) -> BookProjectRecord) {
                    vm.updateAuthorStudio { ws ->
                        ws.copy(books = ws.books.map { if (it.id == activeBook.id) transform(it) else it })
                    }
                }

                when (subTab) {
                    // ==================== SUB-TAB 0: DEADLINE PACER & SERIES ====================
                    0 -> {
                        val pace = remember(activeBook, liveBookWords) {
                            VaelithAuthorSuiteEngine.computeDeadlinePace(
                                targetWordCount = activeBook.targetWordCount,
                                currentWordCount = liveBookWords,
                                deadlineEpochDay = activeBook.deadlineEpochDay,
                                restWeekdays = activeBook.restWeekdays,
                            )
                        }
                        var bookTitleInput by remember(activeBook.id, activeBook.title) { mutableStateOf(activeBook.title) }
                        var bookAuthorInput by remember(activeBook.id, activeBook.author) { mutableStateOf(activeBook.author) }
                        var confirmDeleteBook by remember(activeBook.id) { mutableStateOf(false) }
                        var deadlineInput by remember(activeBook.id, activeBook.deadlineEpochDay) {
                            mutableStateOf(activeBook.deadlineEpochDay?.let { VaelithAuthorSuiteEngine.formatEpochDayIso(it) }.orEmpty())
                        }
                        var targetInput by remember(activeBook.id, activeBook.targetWordCount) {
                            mutableStateOf(activeBook.targetWordCount.toString())
                        }
                        var seriesInput by remember(activeBook.id, activeBook.seriesName) {
                            mutableStateOf(activeBook.seriesName)
                        }

                        LinearProgressIndicator(
                            progress = { pace.progressRatio },
                            color = c.primary,
                            trackColor = c.border,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Text(
                            text = trf("%1\$s / %2\$s كلمة (%3\$s%%)", liveBookWords, pace.targetWordCount, (pace.progressRatio * 100f).toInt()),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )

                        val paceSummary = when (pace.status) {
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.COMPLETED ->
                                tr("أحسنت! وصلت لهدف الكلمات الكامل للكتاب ✨")
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.NO_DEADLINE ->
                                trf("متبقي %1\$s كلمة — حدّد موعد تسليم لحساب حصتك اليومية تلقائياً.", pace.remainingWords)
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.OVERDUE ->
                                trf("تجاوزت موعد التسليم — المتبقي %1\$s كلمة.", pace.remainingWords)
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.ON_TRACK -> trf(
                                "الحصة اليومية المطلوبة: %1\$s كلمة/يوم (%2\$s يوم كتابة متبقٍ)",
                                pace.requiredWordsPerWritingDay,
                                pace.writingDaysRemaining,
                            )
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.BEHIND ->
                                if (pace.writingDaysRemaining <= 0) {
                                    trf("لا توجد أيام كتابة متبقية قبل الموعد — المتبقي %1\$s كلمة (عدّل أيام الراحة أو الموعد).", pace.remainingWords)
                                } else {
                                    trf(
                                        "وتيرة مكثفة: %1\$s كلمة/يوم (%2\$s يوم كتابة متبقٍ)",
                                        pace.requiredWordsPerWritingDay,
                                        pace.writingDaysRemaining,
                                    )
                                }
                        }
                        val paceAccent = when (pace.status) {
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.OVERDUE,
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.BEHIND,
                            -> c.error
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.COMPLETED -> c.success
                            else -> c.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = paceAccent.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, paceAccent.copy(alpha = 0.38f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = paceSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                                modifier = Modifier.padding(10.dp),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = bookTitleInput,
                                onValueChange = { bookTitleInput = it },
                                label = { Text(tr("عنوان الكتاب / الرواية")) },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                            )
                            OutlinedTextField(
                                value = bookAuthorInput,
                                onValueChange = { bookAuthorInput = it },
                                label = { Text(tr("اسم المؤلف")) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f),
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = deadlineInput,
                                onValueChange = { deadlineInput = it },
                                label = { Text(tr("موعد التسليم (YYYY-MM-DD)")) },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                            )
                            OutlinedTextField(
                                value = targetInput,
                                onValueChange = { targetInput = it.filter(Char::isDigit).take(7) },
                                label = { Text(tr("الهدف")) },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }

                        Text(tr("أيام الراحة الأسبوعية (تُستثنى من الحصة اليومية):"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        val weekdays = listOf(
                            Calendar.SATURDAY to tr("السبت"),
                            Calendar.SUNDAY to tr("الأحد"),
                            Calendar.MONDAY to tr("الإثنين"),
                            Calendar.TUESDAY to tr("الثلاثاء"),
                            Calendar.WEDNESDAY to tr("الأربعاء"),
                            Calendar.THURSDAY to tr("الخميس"),
                            Calendar.FRIDAY to tr("الجمعة"),
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            weekdays.forEach { (dow, dayLabel) ->
                                val isRest = dow in activeBook.restWeekdays
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isRest) c.primary.copy(alpha = 0.2f) else c.surface,
                                    border = BorderStroke(1.dp, if (isRest) c.primary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            updateActiveBook { bk ->
                                                val already = dow in bk.restWeekdays
                                                val nextRest = if (already) {
                                                    bk.restWeekdays - dow
                                                } else if (bk.restWeekdays.distinct().size >= 6) {
                                                    // Keep at least 1 writing day per week
                                                    bk.restWeekdays
                                                } else {
                                                    bk.restWeekdays + dow
                                                }
                                                bk.copy(restWeekdays = nextRest.distinct())
                                            }
                                        },
                                ) {
                                    Text(dayLabel, style = MaterialTheme.typography.labelSmall, color = if (isRest) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                }
                            }
                        }

                        OutlinedTextField(
                            value = seriesInput,
                            onValueChange = { seriesInput = it },
                            label = { Text(tr("اسم السلسلة (لمشاركة الموسوعة والخط الزمني)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    if (isDecoySession) return@Button
                                    val parsedDeadline = deadlineInput.trim().takeIf { it.isNotEmpty() }?.let {
                                        VaelithAuthorSuiteEngine.parseIsoDateToEpochDay(it)
                                    }
                                    if (deadlineInput.isNotBlank() && parsedDeadline == null) {
                                        onStatusMessage(tr("صيغة التاريخ يجب أن تكون YYYY-MM-DD مثل 2026-12-30."))
                                        return@Button
                                    }
                                    updateActiveBook {
                                        it.copy(
                                            title = bookTitleInput.trim().ifBlank { it.title },
                                            author = bookAuthorInput.trim(),
                                            deadlineEpochDay = parsedDeadline,
                                            targetWordCount = (targetInput.toIntOrNull() ?: it.targetWordCount).coerceIn(500, 1_000_000),
                                            seriesName = seriesInput.trim(),
                                        )
                                    }
                                    VaelithHaptics.confirm(view, hapticsPreset)
                                    onStatusMessage(tr("تم تحديث خطة الكتاب وموعد التسليم ✨"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(tr("حفظ الهدف والموعد"))
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isDecoySession) return@OutlinedButton
                                    if (!confirmDeleteBook) {
                                        confirmDeleteBook = true
                                        VaelithHaptics.tick(view, hapticsPreset)
                                        onStatusMessage(tr("اضغط مرة أخرى لتأكيد حذف الكتاب."))
                                        return@OutlinedButton
                                    }
                                    val deleteId = activeBook.id
                                    vm.updateAuthorStudio { ws ->
                                        val removedEntityIds = ws.entities.filter { it.bookId == deleteId }.map { it.id }.toSet()
                                        ws.copy(
                                            books = ws.books.filterNot { it.id == deleteId },
                                            entities = ws.entities.filterNot { it.bookId == deleteId },
                                            relations = ws.relations.filterNot {
                                                it.bookId == deleteId || it.fromEntityId in removedEntityIds || it.toEntityId in removedEntityIds
                                            },
                                            timelineEvents = ws.timelineEvents
                                                .filterNot { it.bookId == deleteId }
                                                .map { ev -> ev.copy(linkedCharacterIds = ev.linkedCharacterIds.filterNot { it in removedEntityIds }) },
                                            mapPins = ws.mapPins.filterNot { it.bookId == deleteId },
                                            reviewCommentsByBookId = ws.reviewCommentsByBookId - deleteId,
                                        )
                                    }
                                    confirmDeleteBook = false
                                    selectedBookId = null
                                },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = tr("حذف"), tint = c.error, modifier = Modifier.size(16.dp))
                                if (confirmDeleteBook) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(tr("تأكيد"), style = MaterialTheme.typography.labelSmall, color = c.error)
                                }
                            }
                        }
                    }

                    // ==================== SUB-TAB 1: SCRIVENER CORKBOARD CARDS ====================
                    1 -> {
                        var showNotePicker by remember(activeBook.id) { mutableStateOf(false) }
                        var chapterSearch by remember(activeBook.id) { mutableStateOf("") }
                        var editingChapterNoteId by remember(activeBook.id) { mutableStateOf<String?>(null) }
                        var editSynopsis by remember(activeBook.id) { mutableStateOf("") }
                        var editPov by remember(activeBook.id) { mutableStateOf("") }

                        val existingIds = remember(activeBook.chapters) { activeBook.chapters.map { it.noteId }.toSet() }
                        val availableNotes = remember(summaries, existingIds, chapterSearch) {
                            val nowMs = System.currentTimeMillis()
                            val q = chapterSearch.trim()
                            summaries
                                .filter {
                                    !it.isSecretLocked &&
                                        (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                                        it.id !in existingIds &&
                                        (q.isEmpty() || it.displayTitle.contains(q, ignoreCase = true))
                                }
                                .take(40)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                trf("بطاقات الفصول (%1\$s)", activeBook.chapters.size),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                            )
                            OutlinedButton(onClick = { showNotePicker = !showNotePicker }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("إضافة فصل"), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        if (showNotePicker) {
                            OutlinedTextField(
                                value = chapterSearch,
                                onValueChange = { chapterSearch = it },
                                label = { Text(tr("بحث")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (availableNotes.isEmpty()) {
                                Text(tr("كل ملاحظاتك النشطة مضافة بالفعل أو لا توجد ملاحظات متاحة."), style = MaterialTheme.typography.bodySmall, color = c.muted)
                            } else {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    availableNotes.forEach { ns ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    updateActiveBook { bk ->
                                                        if (bk.chapters.any { it.noteId == ns.id }) {
                                                            bk
                                                        } else {
                                                            val ref = BookChapterRef(
                                                                noteId = ns.id,
                                                                title = ns.displayTitle,
                                                                orderIndex = bk.chapters.size,
                                                                wordCount = ns.cachedWordCount,
                                                                synopsis = ns.excerpt.take(120),
                                                            )
                                                            bk.copy(chapters = bk.chapters + ref)
                                                        }
                                                    }
                                                    VaelithHaptics.tick(view, hapticsPreset)
                                                },
                                        ) {
                                            Text(
                                                "+ ${ns.displayTitle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.foreground,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (activeBook.chapters.isEmpty()) {
                            Text(
                                tr("أضف فصولك من ملاحظاتك لتنظيمها كبطاقات بصرية قابلة للترتيب وتتبّع حالة كل مشهد."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        } else {
                            val sortedChapters = activeBook.chapters.sortedBy { it.orderIndex }
                            sortedChapters.forEachIndexed { idx, ch ->
                                val liveSummary = summaryById[ch.noteId]
                                val isChapterAvailable = liveSummary != null
                                val liveCount = liveSummary?.cachedWordCount ?: 0
                                val liveTitle = liveSummary?.displayTitle?.takeIf { it.isNotBlank() } ?: ch.title
                                val statusColor = runCatching { Color(android.graphics.Color.parseColor(ch.status.colorHex)) }.getOrDefault(c.primary)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                                                Text(
                                                    text = if (isChapterAvailable) "${idx + 1}. $liveTitle" else "${idx + 1}. $liveTitle (${tr("في السلة")})",
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = if (isChapterAvailable) c.foreground else c.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = statusColor.copy(alpha = 0.16f),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        val nextSt = ch.status.next()
                                                        updateActiveBook { bk ->
                                                            bk.copy(chapters = bk.chapters.map { if (it.noteId == ch.noteId) it.copy(status = nextSt) else it })
                                                        }
                                                    },
                                            ) {
                                                Text(
                                                    text = tr(ch.status.labelAr),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = statusColor,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }

                                        if (ch.povCharacter.isNotBlank() || ch.synopsis.isNotBlank()) {
                                            Text(
                                                text = buildString {
                                                    if (ch.povCharacter.isNotBlank()) append("POV: ${ch.povCharacter} · ")
                                                    append(ch.synopsis)
                                                }.trim(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.muted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        if (editingChapterNoteId == ch.noteId) {
                                            OutlinedTextField(
                                                value = editPov,
                                                onValueChange = { editPov = it },
                                                label = { Text(tr("وجهة النظر (POV)")) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            OutlinedTextField(
                                                value = editSynopsis,
                                                onValueChange = { editSynopsis = it },
                                                label = { Text(tr("ملخص المشهد")) },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            Button(
                                                onClick = {
                                                    updateActiveBook { bk ->
                                                        bk.copy(
                                                            chapters = bk.chapters.map {
                                                                if (it.noteId == ch.noteId) it.copy(synopsis = editSynopsis.trim(), povCharacter = editPov.trim()) else it
                                                            },
                                                        )
                                                    }
                                                    editingChapterNoteId = null
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            ) { Text(tr("حفظ البطاقة")) }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(trf("%1\$s كلمة", liveCount), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedButton(
                                                    onClick = {
                                                        if (editingChapterNoteId == ch.noteId) {
                                                            editingChapterNoteId = null
                                                        } else {
                                                            editingChapterNoteId = ch.noteId
                                                            editSynopsis = ch.synopsis
                                                            editPov = ch.povCharacter
                                                        }
                                                    },
                                                ) { Text(tr("ملخص"), style = MaterialTheme.typography.labelSmall) }
                                                IconButton(
                                                    enabled = idx > 0,
                                                    onClick = {
                                                        updateActiveBook { bk ->
                                                            val cur = bk.chapters.sortedBy { it.orderIndex }
                                                            val curIdx = cur.indexOfFirst { it.noteId == ch.noteId }
                                                            if (curIdx > 0) bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(cur, curIdx, curIdx - 1)) else bk
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp),
                                                ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                IconButton(
                                                    enabled = idx < sortedChapters.lastIndex,
                                                    onClick = {
                                                        updateActiveBook { bk ->
                                                            val cur = bk.chapters.sortedBy { it.orderIndex }
                                                            val curIdx = cur.indexOfFirst { it.noteId == ch.noteId }
                                                            if (curIdx in 0 until cur.lastIndex) bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(cur, curIdx, curIdx + 1)) else bk
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp),
                                                ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                                IconButton(
                                                    enabled = isChapterAvailable,
                                                    onClick = {
                                                        if (!isChapterAvailable) return@IconButton
                                                        onDismissSheet()
                                                        onOpenNote(ch.noteId)
                                                    },
                                                    modifier = Modifier.size(30.dp),
                                                ) { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = if (isChapterAvailable) c.primary else c.muted.copy(alpha = 0.4f), modifier = Modifier.size(16.dp)) }
                                                IconButton(
                                                    onClick = {
                                                        updateActiveBook { bk ->
                                                            bk.copy(
                                                                chapters = bk.chapters
                                                                    .filterNot { it.noteId == ch.noteId }
                                                                    .sortedBy { it.orderIndex }
                                                                    .mapIndexed { i, item -> item.copy(orderIndex = i) },
                                                            )
                                                        }
                                                    },
                                                    modifier = Modifier.size(30.dp),
                                                ) { Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(16.dp)) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ==================== SUB-TAB 2: AEON DUAL TIMELINE + AUTO CHARACTER AGE ====================
                    2 -> {
                        var sortMode by remember(activeBook.id) { mutableStateOf(VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL) }
                        var evTitle by remember(activeBook.id) { mutableStateOf("") }
                        var evYearText by remember(activeBook.id) { mutableStateOf("") }
                        var evChapterText by remember(activeBook.id) { mutableStateOf("") }
                        var evDesc by remember(activeBook.id) { mutableStateOf("") }
                        var evSeriesScope by remember(activeBook.id, activeBook.seriesName) { mutableStateOf(activeBook.seriesName.isNotBlank()) }
                        var selectedCharIds by remember(activeBook.id) { mutableStateOf<Set<String>>(emptySet()) }

                        val characters = remember(resolvedEntities) {
                            resolvedEntities.filter { it.kind == StoryEntityKind.CHARACTER }
                        }
                        val views = remember(resolvedTimeline, resolvedEntities, sortMode) {
                            VaelithAuthorSuiteEngine.buildTimelineViews(resolvedTimeline, resolvedEntities, sortMode)
                        }
                        val allConflicts = remember(resolvedTimeline, resolvedEntities) {
                            VaelithAuthorSuiteEngine.detectChronologyConflicts(resolvedTimeline, resolvedEntities)
                        }

                        // Dual Order Toggle
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL to tr("الترتيب الزمني الحقيقي"),
                                VaelithAuthorSuiteEngine.TimelineSortMode.NARRATIVE to tr("ترتيب الفصول"),
                            ).forEach { (mode, label) ->
                                val sel = sortMode == mode
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.22f) else c.surface,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { sortMode = mode },
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                                        color = if (sel) c.primary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }

                        // Continuity Audit Banner
                        if (allConflicts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.error.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.error.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = c.error, modifier = Modifier.size(16.dp))
                                        Text(trf("تنبيه استمرارية: %1\$s تعارض زمني", allConflicts.size), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.error)
                                    }
                                    allConflicts.take(4).forEach { cf ->
                                        Text("• ${cf.detail}", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                    }
                                }
                            }
                        } else if (views.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                                Text(tr("الخط الزمني وأعمار الشخصيات متناسقة تماماً"), style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                            }
                        }

                        // Add Timeline Event Card
                        OutlinedTextField(
                            value = evTitle,
                            onValueChange = { evTitle = it },
                            label = { Text(tr("عنوان الحدث")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = evYearText,
                                onValueChange = { evYearText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) },
                                label = { Text(tr("سنة الحدث (مثلاً 1998)")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = evChapterText,
                                onValueChange = { evChapterText = it.filter(Char::isDigit).take(4) },
                                label = { Text(tr("رقم الفصل في الكتاب")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        OutlinedTextField(
                            value = evDesc,
                            onValueChange = { evDesc = it },
                            label = { Text(tr("تفاصيل الحدث (اختياري)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (characters.isNotEmpty()) {
                            Text(tr("الشخصيات الحاضرة في الحدث (لحساب أعمارهم تلقائياً):"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                characters.forEach { ch ->
                                    val picked = ch.id in selectedCharIds
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (picked) c.primary.copy(alpha = 0.2f) else c.surface,
                                        border = BorderStroke(1.dp, if (picked) c.primary else c.border),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            selectedCharIds = if (picked) selectedCharIds - ch.id else selectedCharIds + ch.id
                                        },
                                    ) {
                                        Text(ch.name, style = MaterialTheme.typography.labelSmall, color = if (picked) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                    }
                                }
                            }
                        }
                        if (activeBook.seriesName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(tr("مشاركة الحدث في موسوعة السلسلة"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = evSeriesScope, onCheckedChange = { evSeriesScope = it })
                            }
                        }
                        Button(
                            onClick = {
                                val title = evTitle.trim()
                                if (title.isEmpty()) return@Button
                                val yr = evYearText.trim().toIntOrNull()
                                val chIdx = evChapterText.trim().toIntOrNull()
                                val linkedIds = selectedCharIds.toList()
                                val shareInSeries = evSeriesScope && activeBook.seriesName.isNotBlank()
                                vm.updateAuthorStudio { ws ->
                                    val event = StoryTimelineEvent(
                                        id = "ev_${UUID.randomUUID()}",
                                        bookId = activeBook.id,
                                        eraLabel = yr?.toString() ?: tr("بلا تاريخ"),
                                        title = title,
                                        description = evDesc.trim(),
                                        orderIndex = ws.timelineEvents.size,
                                        chronologicalYear = yr,
                                        narrativeChapterIndex = chIdx,
                                        linkedCharacterIds = linkedIds,
                                        seriesScope = shareInSeries,
                                    )
                                    ws.copy(timelineEvents = ws.timelineEvents + event)
                                }
                                evTitle = ""
                                evYearText = ""
                                evChapterText = ""
                                evDesc = ""
                                selectedCharIds = emptySet()
                                VaelithHaptics.confirm(view, hapticsPreset)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("إضافة للخط الزمني")) }

                        // Render Timeline Cards
                        views.forEach { tv ->
                            val hasErr = tv.conflicts.isNotEmpty()
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, if (hasErr) c.error.copy(alpha = 0.65f) else c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tv.event.chronologicalYear?.let { trf("سنة %1\$s", it) } ?: tv.event.eraLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = c.primary,
                                            )
                                            tv.event.narrativeChapterIndex?.let { chNum ->
                                                Text("· ${trf("الفصل %1\$s", chNum)}", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                            }
                                            if (tv.isFlashbackJump) {
                                                Text("↺ ${tr("فلاشباك")}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                                            }
                                        }
                                        if (tv.event.bookId == activeBook.id) {
                                            IconButton(
                                                onClick = {
                                                    vm.updateAuthorStudio { ws -> ws.copy(timelineEvents = ws.timelineEvents.filterNot { it.id == tv.event.id }) }
                                                },
                                                modifier = Modifier.size(26.dp),
                                            ) { Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp)) }
                                        }
                                    }
                                    Text(tv.event.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    if (tv.event.description.isNotBlank()) {
                                        Text(tv.event.description, style = MaterialTheme.typography.bodySmall, color = c.muted)
                                    }
                                    if (tv.characterAges.isNotEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            tv.characterAges.forEach { age ->
                                                val chipColor = when (age.status) {
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.ALIVE -> Color(0xFF34D399)
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.NOT_BORN_YET,
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.DECEASED,
                                                    -> c.error
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.UNKNOWN_BIRTH -> c.muted
                                                }
                                                val chipText = when (age.status) {
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.ALIVE -> "${age.characterName} · ${age.ageYears} ${tr("سنة")}"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.NOT_BORN_YET -> "${age.characterName} · ${tr("قبل الميلاد!")}"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.DECEASED -> "${age.characterName} · ${tr("بعد الوفاة!")}"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.UNKNOWN_BIRTH -> age.characterName
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = chipColor.copy(alpha = 0.14f),
                                                ) {
                                                    Text(chipText, style = MaterialTheme.typography.labelSmall, color = chipColor, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ==================== SUB-TAB 3: WORLD ANVIL SERIES STORY BIBLE ====================
                    3 -> {
                        var entityName by remember(activeBook.id) { mutableStateOf("") }
                        var entityKind by remember(activeBook.id) { mutableStateOf(StoryEntityKind.CHARACTER) }
                        var entitySummary by remember(activeBook.id) { mutableStateOf("") }
                        var entityBirthYear by remember(activeBook.id) { mutableStateOf("") }
                        var entityDeathYear by remember(activeBook.id) { mutableStateOf("") }
                        var entitySeriesScope by remember(activeBook.id, activeBook.seriesName) { mutableStateOf(activeBook.seriesName.isNotBlank()) }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StoryEntityKind.entries.forEach { k ->
                                val sel = entityKind == k
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surface,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { entityKind = k },
                                ) {
                                    Text(tr(k.labelAr), style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = entityName,
                            onValueChange = { entityName = it },
                            label = { Text(tr("الاسم (شخصية / مكان / فصيل / أسطورة)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (entityKind == StoryEntityKind.CHARACTER) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = entityBirthYear,
                                    onValueChange = { entityBirthYear = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) },
                                    label = { Text(tr("سنة الميلاد (مثلاً 1995)")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = entityDeathYear,
                                    onValueChange = { entityDeathYear = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) },
                                    label = { Text(tr("سنة الوفاة (اختياري)")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = entitySummary,
                            onValueChange = { entitySummary = it },
                            label = { Text(tr("وصف مختصر / سمات")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (activeBook.seriesName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(trf("مشاركة في كل كتب سلسلة «%1\$s»", activeBook.seriesName), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = entitySeriesScope, onCheckedChange = { entitySeriesScope = it })
                            }
                        }
                        Button(
                            onClick = {
                                val nm = entityName.trim()
                                if (nm.isEmpty()) return@Button
                                val ent = StoryBibleEntity(
                                    id = "ent_${UUID.randomUUID()}",
                                    bookId = activeBook.id,
                                    name = nm,
                                    kind = entityKind,
                                    summary = entitySummary.trim(),
                                    birthYear = if (entityKind == StoryEntityKind.CHARACTER) entityBirthYear.trim().toIntOrNull() else null,
                                    deathYear = if (entityKind == StoryEntityKind.CHARACTER) entityDeathYear.trim().toIntOrNull() else null,
                                    seriesScope = entitySeriesScope && activeBook.seriesName.isNotBlank(),
                                )
                                vm.updateAuthorStudio { ws -> ws.copy(entities = ws.entities + ent) }
                                entityName = ""
                                entitySummary = ""
                                entityBirthYear = ""
                                entityDeathYear = ""
                                VaelithHaptics.confirm(view, hapticsPreset)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("إضافة إلى موسوعة العالم")) }

                        resolvedEntities.forEach { ent ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(ent.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                            Text("· ${tr(ent.kind.labelAr)}", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                            if (ent.seriesScope) {
                                                Text("· ${tr("سلسلة")}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                                            }
                                        }
                                        if (ent.birthYear != null || ent.deathYear != null) {
                                            val span = when {
                                                ent.birthYear != null && ent.deathYear != null -> "${ent.birthYear} – ${ent.deathYear}"
                                                ent.birthYear != null -> trf("مواليد %1\$s", ent.birthYear)
                                                else -> trf("وفاة %1\$s", ent.deathYear!!)
                                            }
                                            Text(span, style = MaterialTheme.typography.labelSmall, color = c.muted)
                                        }
                                        if (ent.summary.isNotBlank()) {
                                            Text(ent.summary, style = MaterialTheme.typography.bodySmall, color = c.muted)
                                        }
                                    }
                                    if (ent.bookId == activeBook.id) {
                                        IconButton(
                                            onClick = {
                                                vm.updateAuthorStudio { ws ->
                                                    ws.copy(
                                                        entities = ws.entities.filterNot { it.id == ent.id },
                                                        relations = ws.relations.filterNot { it.fromEntityId == ent.id || it.toEntityId == ent.id },
                                                        timelineEvents = ws.timelineEvents.map { ev ->
                                                            ev.copy(linkedCharacterIds = ev.linkedCharacterIds.filterNot { it == ent.id })
                                                        },
                                                    )
                                                }
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) { Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp)) }
                                    }
                                }
                            }
                        }
                    }

                    // ==================== SUB-TAB 4: ATTICUS PRINT TYPESETTING + OFFLINE DOCX REVIEW ====================
                    else -> {
                        val cfg = activeBook.typesetting
                        val flushBookId = activeBook.id
                        // Per-book mutable ref holder prevents book-switch recomposition from overwriting
                        // the previous book's pending edits before DisposableEffect.onDispose runs!
                        val draftHolder = remember(flushBookId) { arrayOf(cfg.dedicationText, cfg.aboutAuthorText) }
                        val savedSnapshot = remember(flushBookId) { arrayOf(cfg.dedicationText, cfg.aboutAuthorText) }
                        var dedicationDraft by remember(flushBookId) { mutableStateOf(cfg.dedicationText) }
                        var aboutDraft by remember(flushBookId) { mutableStateOf(cfg.aboutAuthorText) }
                        LaunchedEffect(flushBookId, dedicationDraft, aboutDraft) {
                            if (dedicationDraft == savedSnapshot[0] && aboutDraft == savedSnapshot[1]) return@LaunchedEffect
                            kotlinx.coroutines.delay(400L)
                            val ded = draftHolder[0]
                            val abt = draftHolder[1]
                            savedSnapshot[0] = ded
                            savedSnapshot[1] = abt
                            updateActiveBook { bk ->
                                bk.copy(
                                    typesetting = bk.typesetting.copy(
                                        dedicationText = ded,
                                        aboutAuthorText = abt,
                                    ),
                                )
                            }
                        }
                        DisposableEffect(flushBookId) {
                            onDispose {
                                val ded = draftHolder[0]
                                val abt = draftHolder[1]
                                if (!isDecoySession && (ded != savedSnapshot[0] || abt != savedSnapshot[1])) {
                                    savedSnapshot[0] = ded
                                    savedSnapshot[1] = abt
                                    vm.updateAuthorStudio { ws ->
                                        ws.copy(
                                            books = ws.books.map { bk ->
                                                if (bk.id == flushBookId) {
                                                    bk.copy(
                                                        typesetting = bk.typesetting.copy(
                                                            dedicationText = ded,
                                                            aboutAuthorText = abt,
                                                        ),
                                                    )
                                                } else {
                                                    bk
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Text(tr("مقاس الطباعة الاحترافي:"), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BookTrimSize.entries.forEach { sz ->
                                val sel = cfg.trimSize == sz
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surface,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        updateActiveBook { it.copy(typesetting = it.typesetting.copy(trimSize = sz)) }
                                    },
                                ) {
                                    Text(tr(sz.labelAr), style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                }
                            }
                        }

                        Text(tr("الفاصل الزخرفي بين المشاهد:"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BookDividerStyle.entries.forEach { st ->
                                val sel = cfg.dividerStyle == st
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surface,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        updateActiveBook { it.copy(typesetting = it.typesetting.copy(dividerStyle = st)) }
                                    },
                                ) {
                                    Text(st.glyph, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("هوامش تجليد متعاكسة للطباعة"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            Switch(checked = cfg.mirroredGutterMargins, onCheckedChange = { v -> updateActiveBook { it.copy(typesetting = it.typesetting.copy(mirroredGutterMargins = v)) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("رؤوس صفحات متناوبة (الكتاب / الفصل)"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            Switch(checked = cfg.runningHeaderEnabled, onCheckedChange = { v -> updateActiveBook { it.copy(typesetting = it.typesetting.copy(runningHeaderEnabled = v)) } })
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(tr("صفحة عنوان + حقوق نشر + فهرس آلي"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            Switch(
                                checked = cfg.includeTitlePage && cfg.includeTableOfContents,
                                onCheckedChange = { v ->
                                    updateActiveBook { it.copy(typesetting = it.typesetting.copy(includeTitlePage = v, includeCopyrightPage = v, includeTableOfContents = v)) }
                                },
                            )
                        }

                        OutlinedTextField(
                            value = dedicationDraft,
                            onValueChange = {
                                dedicationDraft = it
                                draftHolder[0] = it
                            },
                            label = { Text(tr("نص الإهداء (اختياري)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = aboutDraft,
                            onValueChange = {
                                aboutDraft = it
                                draftHolder[1] = it
                            },
                            label = { Text(tr("نبذة عن المؤلف في آخر الكتاب (اختياري)")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // Export Print-Ready PDF + Typeset EPUB 3
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    VaelithHaptics.confirm(view, hapticsPreset)
                                    scope.launch {
                                        runCatching {
                                            val chNotes = loadBookNotes(vm, activeBook)
                                            if (chNotes.isEmpty()) {
                                                onStatusMessage(tr("أضف فصلاً واحداً على الأقل أو أنشئ ملاحظة أولاً."))
                                                return@launch
                                            }
                                            val file = withContext(Dispatchers.IO) {
                                                val exportBook = activeBook.copy(
                                                    typesetting = activeBook.typesetting.copy(
                                                        dedicationText = dedicationDraft,
                                                        aboutAuthorText = aboutDraft,
                                                    ),
                                                )
                                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                val out = File(dir, "Vaelith_Print_${System.currentTimeMillis()}.pdf")
                                                out.outputStream().use { MoriyumiPdfEngine.exportTypesetBookPdf(exportBook, chNotes, it) }
                                                out
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(context, file, "application/pdf", tr("مشاركة كتاب PDF للطباعة")).getOrThrow()
                                            onStatusMessage(trf("تم إخراج كتاب PDF للطباعة (%1\$s · %2\$s فصول) ✨", tr(cfg.trimSize.labelAr), chNotes.size))
                                        }.onFailure { err -> onStatusMessage(err.message ?: tr("تعذر إخراج كتاب PDF.")) }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("PDF للطباعة"), style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    VaelithHaptics.confirm(view, hapticsPreset)
                                    scope.launch {
                                        runCatching {
                                            val chNotes = loadBookNotes(vm, activeBook)
                                            if (chNotes.isEmpty()) {
                                                onStatusMessage(tr("أضف فصلاً واحداً على الأقل أو أنشئ ملاحظة أولاً."))
                                                return@launch
                                            }
                                            val file = withContext(Dispatchers.IO) {
                                                val exportBook = activeBook.copy(
                                                    typesetting = activeBook.typesetting.copy(
                                                        dedicationText = dedicationDraft,
                                                        aboutAuthorText = aboutDraft,
                                                    ),
                                                )
                                                val epubBytes = VaelithEpub3Compiler.compileToBytes(exportBook, chNotes)
                                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                File(dir, "Vaelith_Book_${System.currentTimeMillis()}.epub").apply { writeBytes(epubBytes) }
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(context, file, "application/epub+zip", tr("مشاركة الكتاب الإلكتروني")).getOrThrow()
                                            onStatusMessage(trf("تم تصدير EPUB 3 المنسّق (%1\$s فصول) ✨", chNotes.size))
                                        }.onFailure { err -> onStatusMessage(err.message ?: tr("تعذر حفظ ملف الكتاب")) }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("EPUB 3 منسّق"), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        HorizontalDivider(color = c.border)

                        // Offline Editorial Review Round-Trip (DOCX)
                        Text(tr("مراجعة المحرّر أو القارئ التجريبي (أوفلاين):"), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            val chNotes = loadBookNotes(vm, activeBook)
                                            if (chNotes.isEmpty()) {
                                                onStatusMessage(tr("أضف فصولاً أولاً لتصدير نسخة المراجعة."))
                                                return@launch
                                            }
                                            val file = withContext(Dispatchers.IO) {
                                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                val out = File(dir, "Vaelith_Review_${System.currentTimeMillis()}.docx")
                                                out.outputStream().use {
                                                    MoriyumiDocxEngine.exportReviewPacketDocx(activeBook.title, activeBook.author, chNotes, it)
                                                }
                                                out
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(
                                                context,
                                                file,
                                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                                tr("مشاركة نسخة المراجعة"),
                                            ).getOrThrow()
                                            onStatusMessage(tr("تم تجهيز نسخة المراجعة (.docx) لمشاركتها مع المحرّر ✨"))
                                        }.onFailure { err -> onStatusMessage(err.message ?: tr("تعذر التصدير")) }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("تصدير للمراجعة"), style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    vm.markExternalPickerOrShareInFlight()
                                    docxReviewImportLauncher.launch(
                                        arrayOf(
                                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                            "*/*",
                                        ),
                                    )
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("استيراد التعليقات"), style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        val comments = workspace.reviewCommentsByBookId[activeBook.id].orEmpty()
                        if (comments.isNotEmpty()) {
                            Text(trf("تعليقات المراجعة المستوردة (%1\$s):", comments.size), style = MaterialTheme.typography.labelSmall, color = c.primary)
                            comments.forEach { cm ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Checkbox(
                                            checked = cm.resolved,
                                            onCheckedChange = { done ->
                                                vm.updateAuthorStudio { ws ->
                                                    val next = ws.reviewCommentsByBookId[activeBook.id].orEmpty().map {
                                                        if (it.id == cm.id && it.author == cm.author && it.quotedSnippet == cm.quotedSnippet && it.commentText == cm.commentText) it.copy(resolved = done) else it
                                                    }
                                                    ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (activeBook.id to next))
                                                }
                                            },
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (cm.dateIso.isNotBlank()) "${cm.author} · ${cm.dateIso}" else cm.author,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = c.primary,
                                            )
                                            if (cm.quotedSnippet.isNotBlank()) {
                                                Text(
                                                    text = "«${cm.quotedSnippet}»",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.muted,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Text(
                                                text = cm.commentText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (cm.resolved) c.muted else c.foreground,
                                                textDecoration = if (cm.resolved) TextDecoration.LineThrough else TextDecoration.None,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                vm.updateAuthorStudio { ws ->
                                                    val next = ws.reviewCommentsByBookId[activeBook.id].orEmpty().filterNot {
                                                        it.id == cm.id && it.author == cm.author && it.quotedSnippet == cm.quotedSnippet && it.commentText == cm.commentText
                                                    }
                                                    ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (activeBook.id to next))
                                                }
                                            },
                                            modifier = Modifier.size(26.dp),
                                        ) { Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp)) }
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

private suspend fun loadBookNotes(
    vm: MoriyumiViewModel,
    book: BookProjectRecord,
): List<com.moryjin.moriyumi.core.model.NoteItem> {
    val orderedIds = book.chapters.sortedBy { it.orderIndex }.map { it.noteId }
    if (orderedIds.isEmpty()) return emptyList()
    return vm.loadNotesByIdsForExport(orderedIds)
}
