package com.moryjin.vaelith.desktop.ui.studios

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
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.runtime.collectAsState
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
import com.moryjin.moriyumi.core.data.VaelithAuthorSuiteEngine
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookDividerStyle
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.BookTrimSize
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.StoryBibleEntity
import com.moryjin.moriyumi.core.model.StoryEntityKind
import com.moryjin.moriyumi.core.model.StoryTimelineEvent
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID

/**
 * VÆLITH 1.2 «NEON» — Complete Offline Author Studio (Windows 11 Desktop Parity).
 * Matches Android 1:1 across all 5 modules:
 * 0. الهدف والموعد (Ulysses deadline pacer + rest days + Series binding)
 * 1. بطاقات الفصول (Scrivener Corkboard index cards with status/POV/synopsis/reorder)
 * 2. الخط الزمني (Aeon dual chronological vs narrative order + auto character age + continuity audit)
 * 3. موسوعة العالم (World Anvil & Campfire series-shared Story Bible with birth/death years)
 * 4. الطباعة والمراجعة (Atticus print-ready PDF/EPUB 3 typesetting + offline DOCX review comments)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopAuthorStudioSection(
    controller: DesktopVaultController,
    summaries: List<NoteSummary>,
    scope: CoroutineScope,
    onDismissDialog: () -> Unit,
    onFeedback: (String) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val workspace by controller.repo.authorStudio.collectAsState()

    var selectedBookId by remember { mutableStateOf<String?>(null) }
    val activeBook = workspace.books.firstOrNull { it.id == selectedBookId } ?: workspace.books.firstOrNull()

    var showNewBookForm by remember { mutableStateOf(false) }
    var newBookTitle by remember { mutableStateOf("") }
    var newBookAuthor by remember { mutableStateOf("") }
    var newBookSeries by remember { mutableStateOf("") }
    var newBookTargetWords by remember { mutableStateOf("50000") }
    var subTab by remember { mutableIntStateOf(0) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                    Text("استوديو المؤلف", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                }
                OutlinedButton(onClick = { showNewBookForm = !showNewBookForm }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("كتاب جديد", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (workspace.books.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    workspace.books.forEach { book ->
                        val sel = book.id == activeBook?.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                            border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                selectedBookId = book.id
                                showNewBookForm = false
                            },
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                Text(book.title.ifBlank { "كتاب بلا عنوان" }, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium), color = if (sel) c.primary else c.foreground)
                                if (book.seriesName.isNotBlank()) {
                                    Text(book.seriesName, style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                        }
                    }
                }
            }

            if (showNewBookForm || activeBook == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newBookTitle,
                        onValueChange = { newBookTitle = it },
                        label = { Text("عنوان الكتاب / الرواية") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newBookAuthor,
                            onValueChange = { newBookAuthor = it },
                            label = { Text("اسم المؤلف") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = newBookTargetWords,
                            onValueChange = { newBookTargetWords = it.filter(Char::isDigit).take(7) },
                            label = { Text("هدف الكلمات") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    OutlinedTextField(
                        value = newBookSeries,
                        onValueChange = { newBookSeries = it },
                        label = { Text("اسم السلسلة (اختياري — يشارك الشخصيات والعالم)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    VaelithPrimaryButton(
                        text = "بدء مشروع الكتاب",
                        onClick = {
                            val title = newBookTitle.trim().ifBlank { "مخطوطة جديدة" }
                            val id = "book_${UUID.randomUUID()}"
                            val created = BookProjectRecord(
                                id = id,
                                title = title,
                                author = newBookAuthor.trim(),
                                seriesName = newBookSeries.trim(),
                                targetWordCount = (newBookTargetWords.toIntOrNull() ?: 50_000).coerceIn(500, 1_000_000),
                            )
                            controller.scope.launch {
                                controller.repo.updateAuthorStudio { ws -> ws.copy(books = ws.books + created) }
                            }
                            selectedBookId = id
                            newBookTitle = ""
                            newBookAuthor = ""
                            newBookSeries = ""
                            showNewBookForm = false
                            onFeedback("تم إنشاء مشروع الكتاب «$title» ✨")
                        },
                    )
                }
            }

            if (activeBook != null && !showNewBookForm) {
                val summaryById = remember(summaries) { summaries.associateBy { it.id } }
                val liveBookWords = remember(activeBook.chapters, summaryById) {
                    activeBook.chapters.sumOf { ch -> summaryById[ch.noteId]?.cachedWordCount ?: ch.wordCount }
                }
                val resolvedEntities = remember(workspace, activeBook) {
                    VaelithAuthorSuiteEngine.resolveEntitiesForBook(workspace, activeBook)
                }
                val resolvedTimeline = remember(workspace, activeBook) {
                    VaelithAuthorSuiteEngine.resolveTimelineForBook(workspace, activeBook)
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        0 to "الهدف والموعد",
                        1 to "بطاقات الفصول",
                        2 to "الخط الزمني",
                        3 to "موسوعة العالم",
                        4 to "الطباعة والمراجعة",
                    ).forEach { (idx, label) ->
                        val sel = subTab == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                            border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { subTab = idx },
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium), color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                        }
                    }
                }

                val activeBookId = activeBook.id
                fun updateActiveBook(transform: (BookProjectRecord) -> BookProjectRecord) {
                    controller.scope.launch {
                        controller.repo.updateAuthorStudio { ws ->
                            ws.copy(books = ws.books.map { if (it.id == activeBookId) transform(it) else it })
                        }
                    }
                }

                when (subTab) {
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
                        var deadlineInput by remember(activeBook.id, activeBook.deadlineEpochDay) {
                            mutableStateOf(activeBook.deadlineEpochDay?.let { VaelithAuthorSuiteEngine.formatEpochDayIso(it) }.orEmpty())
                        }
                        var targetInput by remember(activeBook.id, activeBook.targetWordCount) {
                            mutableStateOf(activeBook.targetWordCount.toString())
                        }
                        var seriesInput by remember(activeBook.id, activeBook.seriesName) {
                            mutableStateOf(activeBook.seriesName)
                        }
                        var confirmDeleteBook by remember(activeBook.id) { mutableStateOf(false) }

                        LinearProgressIndicator(
                            progress = { pace.progressRatio },
                            color = c.primary,
                            trackColor = c.border,
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(6.dp)),
                        )
                        Text(
                            "$liveBookWords / ${pace.targetWordCount} كلمة (${(pace.progressRatio * 100f).toInt()}%)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        val paceText = when (pace.status) {
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.COMPLETED -> "أحسنت! وصلت لهدف الكلمات الكامل للكتاب ✨"
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.NO_DEADLINE -> "متبقي ${pace.remainingWords} كلمة — حدّد موعد تسليم لحساب حصتك اليومية تلقائياً."
                            VaelithAuthorSuiteEngine.DeadlinePaceStatus.OVERDUE -> "تجاوزت موعد التسليم — المتبقي ${pace.remainingWords} كلمة."
                            else -> "الحصة اليومية المطلوبة: ${pace.requiredWordsPerWritingDay} كلمة/يوم (${pace.writingDaysRemaining} يوم كتابة متبقٍ)"
                        }
                        Text(paceText, style = MaterialTheme.typography.bodySmall, color = c.primary)

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = bookTitleInput,
                                onValueChange = { bookTitleInput = it },
                                label = { Text("عنوان الكتاب") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                            )
                            OutlinedTextField(
                                value = bookAuthorInput,
                                onValueChange = { bookAuthorInput = it },
                                label = { Text("اسم المؤلف") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = deadlineInput,
                                onValueChange = { deadlineInput = it },
                                label = { Text("موعد التسليم (YYYY-MM-DD)") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f),
                            )
                            OutlinedTextField(
                                value = targetInput,
                                onValueChange = { targetInput = it.filter(Char::isDigit).take(7) },
                                label = { Text("الهدف") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f),
                            )
                        }
                        val weekdays = listOf(
                            Calendar.SATURDAY to "السبت",
                            Calendar.SUNDAY to "الأحد",
                            Calendar.MONDAY to "الإثنين",
                            Calendar.TUESDAY to "الثلاثاء",
                            Calendar.WEDNESDAY to "الأربعاء",
                            Calendar.THURSDAY to "الخميس",
                            Calendar.FRIDAY to "الجمعة",
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            weekdays.forEach { (dow, dayLabel) ->
                                val isRest = dow in activeBook.restWeekdays
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isRest) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                    border = BorderStroke(1.dp, if (isRest) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        if (!isRest && activeBook.restWeekdays.distinct().size >= 6) {
                                            onFeedback("يجب إبقاء يوم كتابة واحد على الأقل في الأسبوع.")
                                            return@clickable
                                        }
                                        updateActiveBook { bk ->
                                            val cur = bk.restWeekdays.distinct()
                                            val nextRest = if (dow in cur) cur - dow else if (cur.size < 6) cur + dow else cur
                                            bk.copy(restWeekdays = nextRest)
                                        }
                                    },
                                ) {
                                    Text(dayLabel, style = MaterialTheme.typography.labelSmall, color = if (isRest) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = seriesInput,
                            onValueChange = { seriesInput = it },
                            label = { Text("اسم السلسلة (لمشاركة الموسوعة والخط الزمني)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VaelithPrimaryButton(
                                text = "حفظ الهدف والموعد",
                                onClick = {
                                    val parsed = deadlineInput.trim().takeIf { it.isNotEmpty() }?.let {
                                        VaelithAuthorSuiteEngine.parseIsoDateToEpochDay(it)
                                    }
                                    if (deadlineInput.isNotBlank() && parsed == null) {
                                        onFeedback("صيغة التاريخ يجب أن تكون YYYY-MM-DD مثل 2026-12-30.")
                                        return@VaelithPrimaryButton
                                    }
                                    updateActiveBook {
                                        it.copy(
                                            title = bookTitleInput.trim().ifBlank { it.title },
                                            author = bookAuthorInput.trim(),
                                            deadlineEpochDay = parsed,
                                            targetWordCount = (targetInput.toIntOrNull() ?: it.targetWordCount).coerceIn(500, 1_000_000),
                                            seriesName = seriesInput.trim(),
                                        )
                                    }
                                    onFeedback("تم تحديث خطة الكتاب وموعد التسليم ✨")
                                },
                            )
                            OutlinedButton(
                                onClick = {
                                    if (!confirmDeleteBook) {
                                        confirmDeleteBook = true
                                    } else {
                                        val deletingTitle = activeBook.title
                                        controller.scope.launch {
                                            controller.repo.updateAuthorStudio { ws ->
                                                val removedEntityIds = ws.entities.filter { it.bookId == activeBookId }.map { it.id }.toSet()
                                                ws.copy(
                                                    books = ws.books.filterNot { it.id == activeBookId },
                                                    entities = ws.entities.filterNot { it.bookId == activeBookId },
                                                    relations = ws.relations.filterNot { it.bookId == activeBookId || it.fromEntityId in removedEntityIds || it.toEntityId in removedEntityIds },
                                                    timelineEvents = ws.timelineEvents.filterNot { it.bookId == activeBookId }.map { ev ->
                                                        if (removedEntityIds.isEmpty()) ev
                                                        else ev.copy(linkedCharacterIds = ev.linkedCharacterIds.filterNot { it in removedEntityIds })
                                                    },
                                                    mapPins = ws.mapPins.filterNot { it.bookId == activeBookId },
                                                    reviewCommentsByBookId = ws.reviewCommentsByBookId - activeBookId,
                                                )
                                            }
                                        }
                                        selectedBookId = null
                                        confirmDeleteBook = false
                                        onFeedback("تم حذف مشروع الكتاب «$deletingTitle» (تبقى الملاحظات الأصلية محفوظة).")
                                    }
                                },
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (confirmDeleteBook) "تأكيد حذف الكتاب" else "حذف الكتاب", style = MaterialTheme.typography.labelSmall, color = c.error)
                            }
                        }
                    }

                    1 -> {
                        var showPicker by remember(activeBook.id) { mutableStateOf(false) }
                        var chapterQuery by remember(activeBook.id) { mutableStateOf("") }
                        var editingId by remember(activeBook.id) { mutableStateOf<String?>(null) }
                        var editPov by remember(activeBook.id) { mutableStateOf("") }
                        var editSynopsis by remember(activeBook.id) { mutableStateOf("") }

                        val existingIds = remember(activeBook.chapters) { activeBook.chapters.map { it.noteId }.toSet() }
                        val availableNotes = remember(summaries, existingIds, chapterQuery) {
                            val nowMs = System.currentTimeMillis()
                            val q = chapterQuery.trim()
                            summaries.asSequence()
                                .filter {
                                    !it.isSecretLocked &&
                                        (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                                        it.id !in existingIds
                                }
                                .filter { q.isEmpty() || it.displayTitle.contains(q, ignoreCase = true) || it.excerpt.contains(q, ignoreCase = true) }
                                .take(30)
                                .toList()
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("بطاقات الفصول (${activeBook.chapters.size})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                            OutlinedButton(onClick = { showPicker = !showPicker }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("إضافة فصل", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (showPicker) {
                            OutlinedTextField(
                                value = chapterQuery,
                                onValueChange = { chapterQuery = it },
                                label = { Text("ابحث في ملاحظاتك لإضافتها كفصل...") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                availableNotes.forEach { ns ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.surfaceElevated,
                                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            updateActiveBook { bk ->
                                                if (bk.chapters.any { it.noteId == ns.id }) bk
                                                else {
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
                                        },
                                    ) {
                                        Text("+ ${ns.displayTitle}", style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                                    }
                                }
                            }
                        }

                        val sortedChapters = activeBook.chapters.sortedBy { it.orderIndex }
                        sortedChapters.forEachIndexed { idx, ch ->
                            val liveCount = summaryById[ch.noteId]?.cachedWordCount ?: ch.wordCount
                            val stColor = parseHexColor(ch.status.colorHex, c.primary)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceElevated,
                                border = BorderStroke(1.dp, stColor.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(stColor))
                                            Text("${idx + 1}. ${ch.title}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = stColor.copy(alpha = 0.16f),
                                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable {
                                                updateActiveBook { bk -> bk.copy(chapters = bk.chapters.map { if (it.noteId == ch.noteId) it.copy(status = it.status.next()) else it }) }
                                            },
                                        ) {
                                            Text(ch.status.labelAr, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = stColor, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (ch.povCharacter.isNotBlank() || ch.synopsis.isNotBlank()) {
                                        Text(
                                            buildString {
                                                if (ch.povCharacter.isNotBlank()) append("POV: ${ch.povCharacter} · ")
                                                append(ch.synopsis)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.muted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (editingId == ch.noteId) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(value = editPov, onValueChange = { editPov = it }, label = { Text("POV") }, singleLine = true, modifier = Modifier.weight(0.7f))
                                            OutlinedTextField(value = editSynopsis, onValueChange = { editSynopsis = it }, label = { Text("ملخص المشهد") }, singleLine = true, modifier = Modifier.weight(1.3f))
                                        }
                                        VaelithPrimaryButton(
                                            text = "حفظ البطاقة",
                                            onClick = {
                                                val povToSave = editPov.trim()
                                                val synToSave = editSynopsis.trim()
                                                updateActiveBook { bk ->
                                                    bk.copy(chapters = bk.chapters.map { if (it.noteId == ch.noteId) it.copy(povCharacter = povToSave, synopsis = synToSave) else it })
                                                }
                                                editingId = null
                                            },
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text("$liveCount كلمة", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedButton(onClick = {
                                                if (editingId == ch.noteId) editingId = null else {
                                                    editingId = ch.noteId; editPov = ch.povCharacter; editSynopsis = ch.synopsis
                                                }
                                            }) { Text("ملخص", style = MaterialTheme.typography.labelSmall) }
                                            IconButton(enabled = idx > 0, onClick = {
                                                updateActiveBook { bk ->
                                                    val curSorted = bk.chapters.sortedBy { it.orderIndex }
                                                    val pos = curSorted.indexOfFirst { it.noteId == ch.noteId }
                                                    if (pos > 0) bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(curSorted, pos, pos - 1)) else bk
                                                }
                                            }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(enabled = idx < sortedChapters.lastIndex, onClick = {
                                                updateActiveBook { bk ->
                                                    val curSorted = bk.chapters.sortedBy { it.orderIndex }
                                                    val pos = curSorted.indexOfFirst { it.noteId == ch.noteId }
                                                    if (pos in 0 until curSorted.lastIndex) bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(curSorted, pos, pos + 1)) else bk
                                                }
                                            }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(onClick = { controller.scope.launch { controller.openNote(ch.noteId) }; onDismissDialog() }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = c.primary, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(onClick = { updateActiveBook { bk -> bk.copy(chapters = bk.chapters.filterNot { it.noteId == ch.noteId }.sortedBy { it.orderIndex }.mapIndexed { i, it2 -> it2.copy(orderIndex = i) }) } }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        var sortMode by remember(activeBook.id) { mutableStateOf(VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL) }
                        var evTitle by remember(activeBook.id) { mutableStateOf("") }
                        var evYear by remember(activeBook.id) { mutableStateOf("") }
                        var evChapter by remember(activeBook.id) { mutableStateOf("") }
                        var evDesc by remember(activeBook.id) { mutableStateOf("") }
                        var evSeries by remember(activeBook.id, activeBook.seriesName) { mutableStateOf(activeBook.seriesName.isNotBlank()) }
                        var selectedCharIds by remember(activeBook.id) { mutableStateOf<Set<String>>(emptySet()) }

                        val characters = remember(resolvedEntities) { resolvedEntities.filter { it.kind == StoryEntityKind.CHARACTER } }
                        val views = remember(resolvedTimeline, resolvedEntities, sortMode) {
                            VaelithAuthorSuiteEngine.buildTimelineViews(resolvedTimeline, resolvedEntities, sortMode)
                        }
                        val conflicts = remember(resolvedTimeline, resolvedEntities) {
                            VaelithAuthorSuiteEngine.detectChronologyConflicts(resolvedTimeline, resolvedEntities)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL to "الترتيب الزمني الحقيقي",
                                VaelithAuthorSuiteEngine.TimelineSortMode.NARRATIVE to "ترتيب الفصول",
                            ).forEach { (m, lbl) ->
                                val sel = sortMode == m
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sortMode = m },
                                ) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium), color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }

                        if (conflicts.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = c.error.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.error.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = c.error, modifier = Modifier.size(15.dp))
                                        Text("تنبيه استمرارية (${conflicts.size} تعارض زمني)", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.error)
                                    }
                                    conflicts.take(4).forEach { cf -> Text("• ${cf.detail}", style = MaterialTheme.typography.labelSmall, color = c.foreground) }
                                }
                            }
                        } else if (views.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                Text("الخط الزمني وأعمار الشخصيات متناسقة تماماً", style = MaterialTheme.typography.labelSmall, color = Color(0xFF34D399))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = evTitle, onValueChange = { evTitle = it }, label = { Text("عنوان الحدث") }, singleLine = true, modifier = Modifier.weight(1.4f))
                            OutlinedTextField(value = evYear, onValueChange = { evYear = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) }, label = { Text("سنة الحدث") }, singleLine = true, modifier = Modifier.weight(0.8f))
                            OutlinedTextField(value = evChapter, onValueChange = { evChapter = it.filter(Char::isDigit).take(4) }, label = { Text("الفصل") }, singleLine = true, modifier = Modifier.weight(0.6f))
                        }
                        OutlinedTextField(value = evDesc, onValueChange = { evDesc = it }, label = { Text("تفاصيل الحدث (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        if (characters.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                characters.forEach { ch ->
                                    val picked = ch.id in selectedCharIds
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (picked) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                        border = BorderStroke(1.dp, if (picked) c.primary else c.border),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            selectedCharIds = if (picked) selectedCharIds - ch.id else selectedCharIds + ch.id
                                        },
                                    ) {
                                        Text(ch.name, style = MaterialTheme.typography.labelSmall, color = if (picked) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }
                        }
                        if (activeBook.seriesName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("مشاركة الحدث في موسوعة السلسلة", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = evSeries, onCheckedChange = { evSeries = it })
                            }
                        }
                        VaelithPrimaryButton(
                            text = "إضافة للخط الزمني",
                            onClick = {
                                val t = evTitle.trim()
                                if (t.isEmpty()) return@VaelithPrimaryButton
                                val yr = evYear.trim().toIntOrNull()
                                val descTrim = evDesc.trim()
                                val chIdx = evChapter.trim().toIntOrNull()
                                val linkedChars = selectedCharIds.toList()
                                val isSeries = evSeries && activeBook.seriesName.isNotBlank()
                                controller.scope.launch {
                                    controller.repo.updateAuthorStudio { ws ->
                                        val event = StoryTimelineEvent(
                                            id = "ev_${UUID.randomUUID()}",
                                            bookId = activeBookId,
                                            eraLabel = yr?.toString() ?: "بلا تاريخ",
                                            title = t,
                                            description = descTrim,
                                            orderIndex = ws.timelineEvents.size,
                                            chronologicalYear = yr,
                                            narrativeChapterIndex = chIdx,
                                            linkedCharacterIds = linkedChars,
                                            seriesScope = isSeries,
                                        )
                                        ws.copy(timelineEvents = ws.timelineEvents + event)
                                    }
                                }
                                evTitle = ""; evYear = ""; evChapter = ""; evDesc = ""; selectedCharIds = emptySet()
                            },
                        )

                        views.forEach { tv ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceElevated,
                                border = BorderStroke(1.dp, if (tv.conflicts.isNotEmpty()) c.error.copy(alpha = 0.65f) else c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(tv.event.chronologicalYear?.let { "سنة $it" } ?: tv.event.eraLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.primary)
                                            tv.event.narrativeChapterIndex?.let { Text("· الفصل $it", style = MaterialTheme.typography.labelSmall, color = c.muted) }
                                            if (tv.isFlashbackJump) Text("↺ فلاشباك", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                                        }
                                        if (tv.event.bookId == activeBook.id) {
                                            IconButton(onClick = { controller.scope.launch { controller.repo.updateAuthorStudio { ws -> ws.copy(timelineEvents = ws.timelineEvents.filterNot { it.id == tv.event.id }) } } }, modifier = Modifier.size(24.dp)) {
                                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                    Text(tv.event.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                    if (tv.characterAges.isNotEmpty()) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            tv.characterAges.forEach { age ->
                                                val clr = when (age.status) {
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.ALIVE -> Color(0xFF34D399)
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.UNKNOWN_BIRTH -> c.muted
                                                    else -> c.error
                                                }
                                                val txt = when (age.status) {
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.ALIVE -> "${age.characterName} · ${age.ageYears} سنة"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.NOT_BORN_YET -> "${age.characterName} · قبل الميلاد!"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.DECEASED -> "${age.characterName} · بعد الوفاة!"
                                                    VaelithAuthorSuiteEngine.CharacterAgeStatus.UNKNOWN_BIRTH -> age.characterName
                                                }
                                                Surface(shape = RoundedCornerShape(6.dp), color = clr.copy(alpha = 0.14f)) {
                                                    Text(txt, style = MaterialTheme.typography.labelSmall, color = clr, modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        var entName by remember(activeBook.id) { mutableStateOf("") }
                        var entKind by remember(activeBook.id) { mutableStateOf(StoryEntityKind.CHARACTER) }
                        var entSummary by remember(activeBook.id) { mutableStateOf("") }
                        var entBirth by remember(activeBook.id) { mutableStateOf("") }
                        var entDeath by remember(activeBook.id) { mutableStateOf("") }
                        var entSeries by remember(activeBook.id, activeBook.seriesName) { mutableStateOf(activeBook.seriesName.isNotBlank()) }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StoryEntityKind.entries.forEach { k ->
                                val sel = entKind == k
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { entKind = k },
                                ) {
                                    Text(k.labelAr, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = entName, onValueChange = { entName = it }, label = { Text("الاسم") }, singleLine = true, modifier = Modifier.weight(1.2f))
                            if (entKind == StoryEntityKind.CHARACTER) {
                                OutlinedTextField(value = entBirth, onValueChange = { entBirth = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) }, label = { Text("سنة الميلاد") }, singleLine = true, modifier = Modifier.weight(0.7f))
                                OutlinedTextField(value = entDeath, onValueChange = { entDeath = it.filter { ch -> ch.isDigit() || ch == '-' }.take(6) }, label = { Text("الوفاة") }, singleLine = true, modifier = Modifier.weight(0.7f))
                            }
                        }
                        OutlinedTextField(value = entSummary, onValueChange = { entSummary = it }, label = { Text("وصف مختصر / سمات") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        if (activeBook.seriesName.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("مشاركة في كل كتب سلسلة «${activeBook.seriesName}»", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = entSeries, onCheckedChange = { entSeries = it })
                            }
                        }
                        VaelithPrimaryButton(
                            text = "إضافة إلى موسوعة العالم",
                            onClick = {
                                val nm = entName.trim()
                                if (nm.isEmpty()) return@VaelithPrimaryButton
                                val ent = StoryBibleEntity(
                                    id = "ent_${UUID.randomUUID()}",
                                    bookId = activeBook.id,
                                    name = nm,
                                    kind = entKind,
                                    summary = entSummary.trim(),
                                    birthYear = if (entKind == StoryEntityKind.CHARACTER) entBirth.trim().toIntOrNull() else null,
                                    deathYear = if (entKind == StoryEntityKind.CHARACTER) entDeath.trim().toIntOrNull() else null,
                                    seriesScope = entSeries && activeBook.seriesName.isNotBlank(),
                                )
                                controller.scope.launch {
                                    controller.repo.updateAuthorStudio { ws -> ws.copy(entities = ws.entities + ent) }
                                }
                                entName = ""; entSummary = ""; entBirth = ""; entDeath = ""
                            },
                        )
                        resolvedEntities.forEach { ent ->
                            Surface(shape = RoundedCornerShape(8.dp), color = c.surfaceElevated, border = BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(ent.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                                            Text("· ${ent.kind.labelAr}", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                            if (ent.seriesScope) Text("· سلسلة", style = MaterialTheme.typography.labelSmall, color = Color(0xFF38BDF8))
                                        }
                                        if (ent.birthYear != null) {
                                            Text(if (ent.deathYear != null) "${ent.birthYear} – ${ent.deathYear}" else "مواليد ${ent.birthYear}", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                        }
                                        if (ent.summary.isNotBlank()) Text(ent.summary, style = MaterialTheme.typography.bodySmall, color = c.muted)
                                    }
                                    if (ent.bookId == activeBook.id) {
                                        IconButton(onClick = {
                                            controller.scope.launch {
                                                controller.repo.updateAuthorStudio { ws ->
                                                    ws.copy(
                                                        entities = ws.entities.filterNot { it.id == ent.id },
                                                        relations = ws.relations.filterNot { it.fromEntityId == ent.id || it.toEntityId == ent.id },
                                                        timelineEvents = ws.timelineEvents.map { ev ->
                                                            if (ent.id in ev.linkedCharacterIds) ev.copy(linkedCharacterIds = ev.linkedCharacterIds - ent.id) else ev
                                                        },
                                                    )
                                                }
                                            }
                                        }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val cfg = activeBook.typesetting
                        val latestCfg by rememberUpdatedState(cfg)
                        var dedicationDraft by remember(activeBook.id) { mutableStateOf(cfg.dedicationText) }
                        var aboutDraft by remember(activeBook.id) { mutableStateOf(cfg.aboutAuthorText) }
                        val latestDed by rememberUpdatedState(dedicationDraft)
                        val latestAbout by rememberUpdatedState(aboutDraft)

                        LaunchedEffect(activeBook.id, dedicationDraft, aboutDraft) {
                            if (dedicationDraft == activeBook.typesetting.dedicationText && aboutDraft == activeBook.typesetting.aboutAuthorText) return@LaunchedEffect
                            delay(400L)
                            updateActiveBook { bk ->
                                bk.copy(typesetting = bk.typesetting.copy(dedicationText = dedicationDraft, aboutAuthorText = aboutDraft))
                            }
                        }
                        DisposableEffect(activeBookId) {
                            onDispose {
                                if (latestDed != latestCfg.dedicationText || latestAbout != latestCfg.aboutAuthorText) {
                                    controller.scope.launch {
                                        controller.repo.updateAuthorStudio { ws ->
                                            ws.copy(
                                                books = ws.books.map { bk ->
                                                    if (bk.id == activeBookId) {
                                                        bk.copy(typesetting = bk.typesetting.copy(dedicationText = latestDed, aboutAuthorText = latestAbout))
                                                    } else bk
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Text("مقاس الطباعة:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BookTrimSize.entries.forEach { sz ->
                                val sel = cfg.trimSize == sz
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        updateActiveBook { it.copy(typesetting = it.typesetting.copy(trimSize = sz)) }
                                    },
                                ) { Text(sz.labelAr, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BookDividerStyle.entries.forEach { st ->
                                val sel = cfg.dividerStyle == st
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) c.primary.copy(alpha = 0.2f) else c.surfaceElevated,
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        updateActiveBook { it.copy(typesetting = it.typesetting.copy(dividerStyle = st)) }
                                    },
                                ) { Text(st.glyph, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("هوامش تجليد متقابلة", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = cfg.mirroredGutterMargins, onCheckedChange = { v -> updateActiveBook { bk -> bk.copy(typesetting = bk.typesetting.copy(mirroredGutterMargins = v)) } })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("رأس صفحة متكرر", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(checked = cfg.runningHeaderEnabled, onCheckedChange = { v -> updateActiveBook { bk -> bk.copy(typesetting = bk.typesetting.copy(runningHeaderEnabled = v)) } })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("صفحة الغلاف والفهرس والحقوق", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                                Switch(
                                    checked = cfg.includeTitlePage && cfg.includeTableOfContents,
                                    onCheckedChange = { v ->
                                        updateActiveBook { bk ->
                                            bk.copy(typesetting = bk.typesetting.copy(includeTitlePage = v, includeCopyrightPage = v, includeTableOfContents = v))
                                        }
                                    },
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = dedicationDraft,
                                onValueChange = { dedicationDraft = it },
                                label = { Text("نص الإهداء") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = aboutDraft,
                                onValueChange = { aboutDraft = it },
                                label = { Text("عن المؤلف") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VaelithPrimaryButton(
                                text = "تصدير PDF للطباعة",
                                onClick = {
                                    val liveBook = activeBook.copy(typesetting = activeBook.typesetting.copy(dedicationText = dedicationDraft, aboutAuthorText = aboutDraft))
                                    controller.scope.launch {
                                        val out = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickSaveFile(title = "حفظ كتاب PDF للطباعة", defaultFileName = "Vaelith_Print_Book.pdf", allowedExtensions = listOf("pdf"))
                                        } ?: return@launch
                                        controller.exportAuthorBookTypesetPdf(liveBook, out).fold(
                                            onSuccess = { onFeedback("تم إخراج كتاب PDF للطباعة ($it فصول · ${cfg.trimSize.labelAr}) ✨") },
                                            onFailure = { onFeedback(it.message ?: "فشل إخراج PDF.") },
                                        )
                                    }
                                },
                            )
                            OutlinedButton(onClick = {
                                val liveBook = activeBook.copy(typesetting = activeBook.typesetting.copy(dedicationText = dedicationDraft, aboutAuthorText = aboutDraft))
                                controller.scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(title = "حفظ كتاب EPUB 3 المنسّق", defaultFileName = "Vaelith_Book.epub", allowedExtensions = listOf("epub"))
                                    } ?: return@launch
                                    controller.exportAuthorBookEpub3(liveBook, out).fold(
                                        onSuccess = { onFeedback("تم تصدير EPUB 3 المنسّق ($it فصول) ✨") },
                                        onFailure = { onFeedback(it.message ?: "فشل تصدير EPUB 3.") },
                                    )
                                }
                            }) {
                                Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("EPUB 3 منسّق")
                            }
                            OutlinedButton(onClick = {
                                val liveBook = activeBook.copy(typesetting = activeBook.typesetting.copy(dedicationText = dedicationDraft, aboutAuthorText = aboutDraft))
                                controller.scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(title = "تصدير نسخة مراجعة Word", defaultFileName = "Vaelith_Review.docx", allowedExtensions = listOf("docx"))
                                    } ?: return@launch
                                    controller.exportAuthorReviewDocx(liveBook, out).fold(
                                        onSuccess = { onFeedback("تم تصدير نسخة المراجعة (.docx) ✨") },
                                        onFailure = { onFeedback(it.message ?: "فشل تصدير المراجعة.") },
                                    )
                                }
                            }) {
                                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("تصدير للمراجعة (.docx)")
                            }
                            OutlinedButton(onClick = {
                                controller.scope.launch {
                                    val picked = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickOpenFile(title = "استيراد تعليقات المحرّر من Word", allowedExtensions = listOf("docx"))
                                    } ?: return@launch
                                    controller.importAuthorEditorialDocxComments(activeBook.id, picked).fold(
                                        onSuccess = { added ->
                                            if (added > 0) onFeedback("تم استيراد $added تعليق مراجعة جديد من Word ✨")
                                            else onFeedback("لا توجد تعليقات جديدة في ملف Word (قد تكون مستوردة مسبقاً).")
                                        },
                                        onFailure = { onFeedback(it.message ?: "فشل استيراد التعليقات.") },
                                    )
                                }
                            }) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("استيراد تعليقات Word")
                            }
                        }

                        val comments = workspace.reviewCommentsByBookId[activeBook.id].orEmpty()
                        if (comments.isNotEmpty()) {
                            HorizontalDivider(color = c.border)
                            Text("تعليقات المراجعة المستوردة (${comments.size}):", style = MaterialTheme.typography.labelSmall, color = c.primary)
                            comments.forEach { cm ->
                                Surface(shape = RoundedCornerShape(8.dp), color = c.surfaceElevated, border = BorderStroke(1.dp, c.border), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Checkbox(
                                            checked = cm.resolved,
                                            onCheckedChange = { done ->
                                                controller.scope.launch {
                                                    controller.repo.updateAuthorStudio { ws ->
                                                        val next = ws.reviewCommentsByBookId[activeBookId].orEmpty().map {
                                                            if (it.id == cm.id && it.author == cm.author && it.quotedSnippet == cm.quotedSnippet && it.commentText == cm.commentText) it.copy(resolved = done) else it
                                                        }
                                                        ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (activeBookId to next))
                                                    }
                                                }
                                            },
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(if (cm.dateIso.isNotBlank()) "${cm.author} · ${cm.dateIso}" else cm.author, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.primary)
                                            if (cm.quotedSnippet.isNotBlank()) {
                                                Text("«${cm.quotedSnippet}»", style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                            Text(cm.commentText, style = MaterialTheme.typography.bodySmall, color = if (cm.resolved) c.muted else c.foreground, textDecoration = if (cm.resolved) TextDecoration.LineThrough else TextDecoration.None)
                                        }
                                        IconButton(
                                            onClick = {
                                                controller.scope.launch {
                                                    controller.repo.updateAuthorStudio { ws ->
                                                        val next = ws.reviewCommentsByBookId[activeBookId].orEmpty().filterNot {
                                                            it.id == cm.id && it.author == cm.author && it.quotedSnippet == cm.quotedSnippet && it.commentText == cm.commentText
                                                        }
                                                        ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (activeBookId to next))
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(26.dp),
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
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
