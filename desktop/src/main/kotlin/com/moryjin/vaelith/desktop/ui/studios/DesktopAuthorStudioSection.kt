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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PictureAsPdf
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
                            scope.launch {
                                controller.repo.updateAuthorStudio { ws -> ws.copy(books = ws.books + created) }
                                selectedBookId = id
                                newBookTitle = ""
                                newBookAuthor = ""
                                newBookSeries = ""
                                showNewBookForm = false
                                onFeedback("تم إنشاء مشروع الكتاب «$title» ✨")
                            }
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

                fun updateActiveBook(transform: (BookProjectRecord) -> BookProjectRecord) {
                    scope.launch {
                        controller.repo.updateAuthorStudio { ws ->
                            ws.copy(books = ws.books.map { if (it.id == activeBook.id) transform(it) else it })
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
                                        val nextRest = if (isRest) activeBook.restWeekdays - dow else activeBook.restWeekdays + dow
                                        updateActiveBook { it.copy(restWeekdays = nextRest.distinct()) }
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
                                        deadlineEpochDay = parsed,
                                        targetWordCount = (targetInput.toIntOrNull() ?: it.targetWordCount).coerceIn(500, 1_000_000),
                                        seriesName = seriesInput.trim(),
                                    )
                                }
                                onFeedback("تم تحديث خطة الكتاب وموعد التسليم ✨")
                            },
                        )
                    }

                    1 -> {
                        var showPicker by remember { mutableStateOf(false) }
                        var editingId by remember { mutableStateOf<String?>(null) }
                        var editPov by remember { mutableStateOf("") }
                        var editSynopsis by remember { mutableStateOf("") }

                        val existingIds = remember(activeBook.chapters) { activeBook.chapters.map { it.noteId }.toSet() }
                        val availableNotes = remember(summaries, existingIds) {
                            summaries.filter { !it.isSecretLocked && it.id !in existingIds }.take(25)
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
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                availableNotes.forEach { ns ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.surfaceElevated,
                                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                            val ref = BookChapterRef(
                                                noteId = ns.id,
                                                title = ns.displayTitle,
                                                orderIndex = activeBook.chapters.size,
                                                wordCount = ns.cachedWordCount,
                                                synopsis = ns.excerpt.take(120),
                                            )
                                            updateActiveBook { it.copy(chapters = it.chapters + ref) }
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
                                                val nextSt = ch.status.next()
                                                updateActiveBook { bk -> bk.copy(chapters = bk.chapters.map { if (it.noteId == ch.noteId) it.copy(status = nextSt) else it }) }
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
                                                updateActiveBook { bk ->
                                                    bk.copy(chapters = bk.chapters.map { if (it.noteId == ch.noteId) it.copy(povCharacter = editPov.trim(), synopsis = editSynopsis.trim()) else it })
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
                                            IconButton(enabled = idx > 0, onClick = { updateActiveBook { bk -> bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(sortedChapters, idx, idx - 1)) } }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(enabled = idx < sortedChapters.lastIndex, onClick = { updateActiveBook { bk -> bk.copy(chapters = VaelithAuthorSuiteEngine.moveChapter(sortedChapters, idx, idx + 1)) } }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(onClick = { scope.launch { controller.openNote(ch.noteId) }; onDismissDialog() }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = c.primary, modifier = Modifier.size(15.dp))
                                            }
                                            IconButton(onClick = { updateActiveBook { bk -> bk.copy(chapters = bk.chapters.filterNot { it.noteId == ch.noteId }.mapIndexed { i, it2 -> it2.copy(orderIndex = i) }) } }, modifier = Modifier.size(28.dp)) {
                                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        var sortMode by remember { mutableStateOf(VaelithAuthorSuiteEngine.TimelineSortMode.CHRONOLOGICAL) }
                        var evTitle by remember { mutableStateOf("") }
                        var evYear by remember { mutableStateOf("") }
                        var evChapter by remember { mutableStateOf("") }
                        var evDesc by remember { mutableStateOf("") }
                        var evSeries by remember { mutableStateOf(activeBook.seriesName.isNotBlank()) }
                        var selectedCharIds by remember { mutableStateOf<Set<String>>(emptySet()) }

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
                                val event = StoryTimelineEvent(
                                    id = "ev_${UUID.randomUUID()}",
                                    bookId = activeBook.id,
                                    eraLabel = yr?.toString() ?: "بلا تاريخ",
                                    title = t,
                                    description = evDesc.trim(),
                                    orderIndex = workspace.timelineEvents.size,
                                    chronologicalYear = yr,
                                    narrativeChapterIndex = evChapter.trim().toIntOrNull(),
                                    linkedCharacterIds = selectedCharIds.toList(),
                                    seriesScope = evSeries && activeBook.seriesName.isNotBlank(),
                                )
                                scope.launch {
                                    controller.repo.updateAuthorStudio { ws -> ws.copy(timelineEvents = ws.timelineEvents + event) }
                                    evTitle = ""; evYear = ""; evChapter = ""; evDesc = ""; selectedCharIds = emptySet()
                                }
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
                                        IconButton(onClick = { scope.launch { controller.repo.updateAuthorStudio { ws -> ws.copy(timelineEvents = ws.timelineEvents.filterNot { it.id == tv.event.id }) } } }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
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
                        var entName by remember { mutableStateOf("") }
                        var entKind by remember { mutableStateOf(StoryEntityKind.CHARACTER) }
                        var entSummary by remember { mutableStateOf("") }
                        var entBirth by remember { mutableStateOf("") }
                        var entDeath by remember { mutableStateOf("") }
                        var entSeries by remember { mutableStateOf(activeBook.seriesName.isNotBlank()) }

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
                                scope.launch {
                                    controller.repo.updateAuthorStudio { ws -> ws.copy(entities = ws.entities + ent) }
                                    entName = ""; entSummary = ""; entBirth = ""; entDeath = ""
                                }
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
                                        IconButton(onClick = { scope.launch { controller.repo.updateAuthorStudio { ws -> ws.copy(entities = ws.entities.filterNot { it.id == ent.id }) } } }, modifier = Modifier.size(26.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val cfg = activeBook.typesetting
                        var dedicationDraft by remember(activeBook.id, cfg.dedicationText) { mutableStateOf(cfg.dedicationText) }
                        var aboutDraft by remember(activeBook.id, cfg.aboutAuthorText) { mutableStateOf(cfg.aboutAuthorText) }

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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = dedicationDraft,
                                onValueChange = { dedicationDraft = it; updateActiveBook { bk -> bk.copy(typesetting = bk.typesetting.copy(dedicationText = it)) } },
                                label = { Text("نص الإهداء") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = aboutDraft,
                                onValueChange = { aboutDraft = it; updateActiveBook { bk -> bk.copy(typesetting = bk.typesetting.copy(aboutAuthorText = it)) } },
                                label = { Text("عن المؤلف") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            VaelithPrimaryButton(
                                text = "تصدير PDF للطباعة",
                                onClick = {
                                    scope.launch {
                                        val out = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickSaveFile(title = "حفظ كتاب PDF للطباعة", defaultFileName = "Vaelith_Print_Book.pdf", allowedExtensions = listOf("pdf"))
                                        } ?: return@launch
                                        controller.exportAuthorBookTypesetPdf(activeBook, out).fold(
                                            onSuccess = { onFeedback("تم إخراج كتاب PDF للطباعة ($it فصول · ${cfg.trimSize.labelAr}) ✨") },
                                            onFailure = { onFeedback(it.message ?: "فشل إخراج PDF.") },
                                        )
                                    }
                                },
                            )
                            OutlinedButton(onClick = {
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(title = "حفظ كتاب EPUB 3 المنسّق", defaultFileName = "Vaelith_Book.epub", allowedExtensions = listOf("epub"))
                                    } ?: return@launch
                                    controller.exportAuthorBookEpub3(activeBook, out).fold(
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
                                scope.launch {
                                    val out = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(title = "تصدير نسخة مراجعة Word", defaultFileName = "Vaelith_Review.docx", allowedExtensions = listOf("docx"))
                                    } ?: return@launch
                                    controller.exportAuthorReviewDocx(activeBook, out).fold(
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
                                scope.launch {
                                    val picked = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickOpenFile(title = "استيراد تعليقات المحرّر من Word", allowedExtensions = listOf("docx"))
                                    } ?: return@launch
                                    controller.importAuthorEditorialDocxComments(activeBook.id, picked).fold(
                                        onSuccess = { onFeedback("تم استيراد $it تعليق مراجعة من Word ✨") },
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
                                                scope.launch {
                                                    controller.repo.updateAuthorStudio { ws ->
                                                        val next = ws.reviewCommentsByBookId[activeBook.id].orEmpty().map {
                                                            if (it.id == cm.id && it.commentText == cm.commentText) it.copy(resolved = done) else it
                                                        }
                                                        ws.copy(reviewCommentsByBookId = ws.reviewCommentsByBookId + (activeBook.id to next))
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
