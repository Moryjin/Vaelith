package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.ViewKanban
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.JournalAnalyticsEngine
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object CalendarKanbanLogic {
    private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun toDateKey(date: LocalDate): String = date.format(ISO_DATE)

    fun groupByKanban(summaries: List<NoteSummary>): Map<KanbanStatus, List<NoteSummary>> =
        KanbanStatus.entries.associateWith { status ->
            summaries.filter { it.kanbanStatus == status }
        }

    fun groupByDateKey(summaries: List<NoteSummary>): Map<String, List<NoteSummary>> =
        summaries.filter { !it.calendarDateKey.isNullOrBlank() }
            .groupBy { it.calendarDateKey!! }

    fun buildMonthCells(month: YearMonth): List<LocalDate?> {
        val firstDay = month.atDay(1)
        // Week starts Saturday (index 0) -> Friday (index 6)
        val leadingNulls = when (firstDay.dayOfWeek.value) {
            6 -> 0 // Saturday
            7 -> 1 // Sunday
            else -> firstDay.dayOfWeek.value + 1
        }
        val cells = MutableList<LocalDate?>(leadingNulls) { null }
        for (day in 1..month.lengthOfMonth()) {
            cells.add(month.atDay(day))
        }
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }
}

private enum class CalendarKanbanTab(val labelAr: String, val icon: ImageVector) {
    KANBAN("لوحة كانبان", Icons.Rounded.ViewKanban),
    CALENDAR("التقويم اليومي", Icons.Rounded.CalendarMonth),
    REMINDERS("التذكيرات", Icons.Rounded.NotificationsActive),
}

@Composable
fun CalendarKanbanStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val summaries by controller.repo.activeSummaries.collectAsState()
    val gamification by controller.repo.gamification.collectAsState()
    val uiScope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(CalendarKanbanTab.KANBAN) }
    var activeMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var allActiveNotes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }

    LaunchedEffect(summaries) {
        allActiveNotes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Studio Header
        VaelithGlassCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = "التقويم والكانبان والتذكيرات",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.foreground,
                    )
                    Text(
                        text = "نظّم أفكارك عبر المراحل واليوميات وجدولة التنبيهات المحلية",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CalendarKanbanTab.entries.forEach { tab ->
                        val selected = tab == activeTab
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) c.primary.copy(alpha = 0.2f) else c.surface,
                            border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                            modifier = Modifier.clickable { activeTab = tab },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(tab.icon, contentDescription = null, tint = if (selected) c.primary else c.muted, modifier = Modifier.size(16.dp))
                                Text(tab.labelAr, style = MaterialTheme.typography.labelLarge, color = if (selected) c.foreground else c.muted)
                            }
                        }
                    }
                    VaelithPrimaryButton(
                        text = "ملاحظة اليوم",
                        icon = Icons.Rounded.Today,
                        onClick = {
                            uiScope.launch {
                                controller.openOrCreateDailyNote(CalendarKanbanLogic.toDateKey(LocalDate.now()))
                            }
                        },
                    )
                }
            }
        }

        when (activeTab) {
            CalendarKanbanTab.KANBAN -> KanbanBoardPane(
                summaries = summaries,
                onOpenNote = { id -> uiScope.launch { controller.openNote(id) } },
                onMoveStatus = { id, target -> uiScope.launch { controller.setNoteKanbanForId(id, target) } },
                onCreateInColumn = { status ->
                    uiScope.launch {
                        val created = controller.createNewNote()
                        controller.setNoteKanbanForId(created.id, status)
                    }
                },
            )
            CalendarKanbanTab.CALENDAR -> CalendarMonthPane(
                month = activeMonth,
                selectedDate = selectedDate,
                summaries = summaries,
                allNotes = allActiveNotes,
                dailyWordsHistory = gamification.dailyWordsHistory,
                dailyWordGoal = gamification.dailyWordGoal,
                onPrevMonth = { activeMonth = activeMonth.minusMonths(1) },
                onNextMonth = { activeMonth = activeMonth.plusMonths(1) },
                onSelectDate = { selectedDate = it },
                onOpenOrCreateDaily = { date ->
                    uiScope.launch { controller.openOrCreateDailyNote(CalendarKanbanLogic.toDateKey(date)) }
                },
                onOpenNote = { id -> uiScope.launch { controller.openNote(id) } },
            )
            CalendarKanbanTab.REMINDERS -> RemindersPane(
                summaries = summaries,
                onOpenNote = { id -> uiScope.launch { controller.openNote(id) } },
                onSetReminder = { noteId, triggerAtMs, repeat ->
                    uiScope.launch { controller.setNoteReminderForId(noteId, triggerAtMs, repeat) }
                },
            )
        }
    }
}

@Composable
private fun KanbanBoardPane(
    summaries: List<NoteSummary>,
    onOpenNote: (String) -> Unit,
    onMoveStatus: (String, KanbanStatus) -> Unit,
    onCreateInColumn: (KanbanStatus) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val grouped = remember(summaries) { CalendarKanbanLogic.groupByKanban(summaries) }
    val columnIcons = mapOf(
        KanbanStatus.IDEA to Icons.Rounded.Lightbulb,
        KanbanStatus.IN_PROGRESS to Icons.Rounded.PlayArrow,
        KanbanStatus.DONE to Icons.Rounded.CheckCircleOutline,
    )
    val columnColors = mapOf(
        KanbanStatus.IDEA to c.primary,
        KanbanStatus.IN_PROGRESS to Color(0xFFF5C469),
        KanbanStatus.DONE to c.success,
    )

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        KanbanStatus.entries.forEach { status ->
            val items = grouped[status].orEmpty()
            val accent = columnColors[status] ?: c.primary
            VaelithGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(columnIcons[status] ?: Icons.Rounded.Lightbulb, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                        Text(status.labelAr, style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        Surface(shape = CircleShape, color = accent.copy(alpha = 0.18f)) {
                            Text(
                                text = items.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    VaelithIconPill(
                        icon = Icons.Rounded.Add,
                        contentDescription = "إضافة",
                        onClick = { onCreateInColumn(status) },
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val nowMs = System.currentTimeMillis()
                    items(items, key = { it.id }) { note ->
                        val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenNote(note.id) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = when {
                                        note.isSecretLocked -> "ملاحظة سرّية"
                                        isCapsuleSealed -> note.title.ifBlank { "كبسولة زمنية مختومة" }
                                        else -> deriveDisplayTitle(note.title, note.excerpt)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.foreground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!note.isSecretLocked && !isCapsuleSealed && note.excerpt.isNotBlank()) {
                                    Text(
                                        text = note.excerpt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else if (isCapsuleSealed && !note.isSecretLocked) {
                                    Text(
                                        text = "كبسولة زمنية مغلقة حتى الموعد المحدد",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.muted,
                                        maxLines = 1,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    KanbanStatus.entries.filter { it != status }.forEach { target ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = c.surface,
                                            border = BorderStroke(1.dp, c.border),
                                            modifier = Modifier.clickable { onMoveStatus(note.id, target) },
                                        ) {
                                            Text(
                                                text = "← ${target.labelAr}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.secondary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
}

@Composable
private fun CalendarMonthPane(
    month: YearMonth,
    selectedDate: LocalDate,
    summaries: List<NoteSummary>,
    allNotes: List<NoteItem>,
    dailyWordsHistory: Map<String, Int>,
    dailyWordGoal: Int,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenOrCreateDaily: (LocalDate) -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val cells = remember(month) { CalendarKanbanLogic.buildMonthCells(month) }
    val byDate = remember(summaries) { CalendarKanbanLogic.groupByDateKey(summaries) }
    val heatmapCells = remember(dailyWordsHistory, dailyWordGoal) {
        JournalAnalyticsEngine.buildHeatmapCells(dailyWordsHistory, dailyWordGoal, daysCount = 84)
    }
    val onThisDayMemories = remember(allNotes) {
        JournalAnalyticsEngine.findOnThisDayMemories(allNotes)
    }
    val selectedKey = CalendarKanbanLogic.toDateKey(selectedDate)
    val selectedNotes = byDate[selectedKey].orEmpty()
    val weekdays = listOf("السبت", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة")

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 12-Week Writing Activity Heatmap (GitHub-style)
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("خريطة النشاط الكتابي (آخر 12 أسبوعاً)", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("أقل", style = MaterialTheme.typography.labelSmall, color = c.muted)
                    listOf(0, 1, 2, 3, 4).forEach { lvl ->
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when (lvl) {
                                        0 -> c.surfaceElevated
                                        1 -> c.primary.copy(alpha = 0.25f)
                                        2 -> c.primary.copy(alpha = 0.48f)
                                        3 -> c.primary.copy(alpha = 0.74f)
                                        else -> c.primary
                                    },
                                ),
                        )
                    }
                    Text("أكثر", style = MaterialTheme.typography.labelSmall, color = c.muted)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                heatmapCells.chunked(7).forEach { weekCol ->
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        weekCol.forEach { cell ->
                            val bg = when (cell.level) {
                                0 -> c.surfaceElevated.copy(alpha = 0.7f)
                                1 -> c.primary.copy(alpha = 0.28f)
                                2 -> c.primary.copy(alpha = 0.52f)
                                3 -> c.primary.copy(alpha = 0.76f)
                                else -> c.primary
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(bg),
                            )
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        VaelithGlassCard(modifier = Modifier.weight(1.6f).fillMaxHeight(), contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("${month.year} / ${month.monthValue.toString().padStart(2, '0')}", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VaelithIconPill(icon = Icons.Rounded.ChevronRight, contentDescription = "الشهر السابق", onClick = onPrevMonth)
                    VaelithIconPill(icon = Icons.Rounded.ChevronLeft, contentDescription = "الشهر التالي", onClick = onNextMonth)
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelMedium,
                        color = c.muted,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                cells.chunked(7).forEach { week ->
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        week.forEach { date ->
                            if (date == null) {
                                Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val key = CalendarKanbanLogic.toDateKey(date)
                                val count = byDate[key]?.size ?: 0
                                val isSelected = date == selectedDate
                                val isToday = date == LocalDate.now()
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isSelected -> c.primary.copy(alpha = 0.24f)
                                        isToday -> c.surfaceTint
                                        else -> c.surface
                                    },
                                    border = BorderStroke(1.dp, if (isSelected || isToday) c.primary else c.border),
                                    modifier = Modifier.weight(1f).fillMaxHeight().clickable { onSelectDate(date) },
                                ) {
                                    Column(
                                        modifier = Modifier.padding(8.dp),
                                        verticalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = date.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isSelected) c.foreground else c.secondary,
                                        )
                                        if (count > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(c.primary.copy(alpha = 0.25f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            ) {
                                                Text("$count", style = MaterialTheme.typography.labelSmall, color = c.primary)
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

        VaelithGlassCard(modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("يوميات $selectedKey", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Text("${selectedNotes.size} ملاحظة مرتبطة بهذا التاريخ", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                VaelithPrimaryButton(
                    text = "فتح / إنشاء يومية",
                    icon = Icons.Rounded.Add,
                    onClick = { onOpenOrCreateDaily(selectedDate) },
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                val nowMs = System.currentTimeMillis()
                items(selectedNotes, key = { it.id }) { note ->
                    val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenNote(note.id) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = when {
                                    note.isSecretLocked -> "ملاحظة سرّية"
                                    isCapsuleSealed -> note.title.ifBlank { "كبسولة زمنية مختومة" }
                                    else -> deriveDisplayTitle(note.title, note.excerpt)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = c.foreground,
                            )
                            Text(
                                text = when {
                                    note.isSecretLocked -> "مشفّر"
                                    isCapsuleSealed -> "كبسولة مختومة"
                                    else -> "${note.cachedWordCount} كلمة"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                        }
                    }
                }
            }
            if (onThisDayMemories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text("في مثل هذا اليوم (${onThisDayMemories.size})", style = MaterialTheme.typography.titleSmall, color = c.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    onThisDayMemories.take(3).forEach { mem ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = c.surfaceTint,
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth().clickable { onOpenNote(mem.id) },
                        ) {
                            Text(
                                text = deriveDisplayTitle(mem.title, mem.content),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun RemindersPane(
    summaries: List<NoteSummary>,
    onOpenNote: (String) -> Unit,
    onSetReminder: (String, Long?, ReminderRepeat) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val scheduled = remember(summaries) {
        summaries.filter { it.reminderAtMs != null }.sortedBy { it.reminderAtMs }
    }
    val unscheduled = remember(summaries) {
        summaries.filter { it.reminderAtMs == null && !it.isSecretLocked }.take(20)
    }
    val formatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd · HH:mm").withZone(ZoneId.systemDefault())
    }

    VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
        Text("التذكيرات المجدولة (${scheduled.size})", style = MaterialTheme.typography.titleMedium, color = c.foreground)
        Text("تعمل التذكيرات في الخلفية عبر شريط النظام وتدعم التكرار اليومي والأسبوعي", style = MaterialTheme.typography.bodySmall, color = c.muted)
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            if (scheduled.isEmpty()) {
                item(key = "empty_scheduled") {
                    Text(
                        "لا توجد تذكيرات نشطة حالياً — اختر أي ملاحظة أدناه لجدولة تذكير سريع بعد ساعة أو غداً",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                val nowMs = System.currentTimeMillis()
                items(scheduled, key = { "sched_${it.id}" }) { note ->
                    val atMs = note.reminderAtMs ?: 0L
                    val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable { onOpenNote(note.id) },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        note.isSecretLocked -> "ملاحظة سرّية"
                                        isCapsuleSealed -> note.title.ifBlank { "كبسولة زمنية مختومة" }
                                        else -> deriveDisplayTitle(note.title, note.excerpt)
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.foreground,
                                )
                                Text(formatter.format(Instant.ofEpochMilli(atMs)), style = MaterialTheme.typography.labelSmall, color = c.primary)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier.clickable {
                                        onSetReminder(note.id, System.currentTimeMillis() + 86_400_000L, ReminderRepeat.DAILY)
                                    },
                                ) {
                                    Text("تكرار يومي", style = MaterialTheme.typography.labelSmall, color = c.secondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = c.error.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, c.error.copy(alpha = 0.4f)),
                                    modifier = Modifier.clickable { onSetReminder(note.id, null, ReminderRepeat.NONE) },
                                ) {
                                    Text("إلغاء", style = MaterialTheme.typography.labelSmall, color = c.error, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (unscheduled.isNotEmpty()) {
                item(key = "quick_schedule_header") {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("جدولة تذكير سريع لملاحظة", style = MaterialTheme.typography.titleSmall, color = c.primary)
                }
                val nowQuickMs = System.currentTimeMillis()
                items(unscheduled, key = { "quick_${it.id}" }) { note ->
                    val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowQuickMs
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (isCapsuleSealed) note.title.ifBlank { "كبسولة زمنية مختومة" } else deriveDisplayTitle(note.title, note.excerpt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).clickable { onOpenNote(note.id) },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = c.primary.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier.clickable {
                                        onSetReminder(note.id, System.currentTimeMillis() + 3_600_000L, ReminderRepeat.NONE)
                                    },
                                ) {
                                    Text("+1 ساعة", style = MaterialTheme.typography.labelSmall, color = c.primary, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = c.surfaceElevated,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier.clickable {
                                        onSetReminder(note.id, System.currentTimeMillis() + 86_400_000L, ReminderRepeat.NONE)
                                    },
                                ) {
                                    Text("غداً", style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
