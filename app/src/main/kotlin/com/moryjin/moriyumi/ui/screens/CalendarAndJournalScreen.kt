package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.JournalAnalyticsEngine
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.ui.components.AtelierAmbientOrbBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val ARABIC_MONTHS = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
)
private val ARABIC_WEEKDAYS = listOf("س", "ح", "ن", "ث", "ر", "خ", "ج")

private fun formatFriendlyCalendarDate(dateKey: String): String {
    val parts = dateKey.split('-')
    if (parts.size != 3) return dateKey
    val year = parts[0].toIntOrNull() ?: return dateKey
    val month = parts[1].toIntOrNull() ?: return dateKey
    val day = parts[2].toIntOrNull() ?: return dateKey
    if (month !in 1..12) return dateKey
    return "$day ${tr(ARABIC_MONTHS[month - 1])} $year"
}

/**
 * Moriyumi v7.0 «رين» (Ren) — ColorNote Calendar + GitHub-Style Activity Heatmap + On This Day Memories.
 */
@Composable
fun CalendarAndJournalScreen(
    vm: MoriyumiViewModel,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val scope = rememberCoroutineScope()
    val notes by vm.activeNotes.collectAsState()
    val gam by vm.gamification.collectAsState()

    val nowCal = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
    var selectedDateKey by remember { mutableStateOf(vm.todayDateKey()) }

    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    val notesByDate = remember(notes) {
        notes.filter { !it.isTrashed && !it.isSecretLocked }.groupBy { note ->
            note.calendarDateKey?.takeIf { it.isNotBlank() }
                ?: dateFormatter.format(Date(note.createdAtMs))
        }
    }

    val selectedDayNotes = notesByDate[selectedDateKey].orEmpty()
    val onThisDayMemories = remember(notes) {
        val nowMs = System.currentTimeMillis()
        JournalAnalyticsEngine.findOnThisDayMemories(
            notes.filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs },
        )
    }
    val heatmapCells = remember(gam.dailyWordsHistory, gam.dailyWordGoal) {
        JournalAnalyticsEngine.buildHeatmapCells(gam.dailyWordsHistory, gam.dailyWordGoal, daysCount = 84)
    }

    // Build month calendar grid (Saturday = 0 .. Friday = 6 for Arabic RTL week)
    val monthCells = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val firstOffset = when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> 0
            Calendar.SUNDAY -> 1
            Calendar.MONDAY -> 2
            Calendar.TUESDAY -> 3
            Calendar.WEDNESDAY -> 4
            Calendar.THURSDAY -> 5
            else -> 6
        }
        val list = mutableListOf<Int?>()
        repeat(firstOffset) { list.add(null) }
        for (d in 1..daysInMonth) list.add(d)
        while (list.size % 7 != 0) list.add(null)
        list
    }

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        AtelierAmbientOrbBackdrop()
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            AtelierTopBar(
                title = tr("تقويم الملاحظات والذكريات"),
                subtitle = tr("المفكرة اليومية وذكرياتك"),
                onBack = onBack,
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 1. Month Switcher + Calendar Grid
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (c.isGlass) c.surface.copy(alpha = 0.72f) else c.surface,
                        border = BorderStroke(1.dp, c.border),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        if (displayMonth == 0) {
                                            displayMonth = 11; displayYear -= 1
                                        } else displayMonth -= 1
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = tr("الشهر السابق"), tint = c.primary)
                                }
                                Text(
                                    text = "${tr(ARABIC_MONTHS[displayMonth])} $displayYear",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                                IconButton(
                                    onClick = {
                                        if (displayMonth == 11) {
                                            displayMonth = 0; displayYear += 1
                                        } else displayMonth += 1
                                    },
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = tr("الشهر التالي"), tint = c.primary)
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                ARABIC_WEEKDAYS.forEach { day ->
                                    Text(
                                        text = tr(day),
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                    )
                                }
                            }

                            monthCells.chunked(7).forEach { week ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    week.forEach { dayNum ->
                                        if (dayNum == null) {
                                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                        } else {
                                            val key = String.format(Locale.US, "%04d-%02d-%02d", displayYear, displayMonth + 1, dayNum)
                                            val isSelected = key == selectedDateKey
                                            val dayNotes = notesByDate[key].orEmpty()
                                            val dotColors = dayNotes.take(3).map { parseHexColor(it.colorHex ?: "#38BDF8", c.primary) }
                                            Surface(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { selectedDateKey = key },
                                                shape = RoundedCornerShape(12.dp),
                                                color = when {
                                                    isSelected -> c.primary.copy(alpha = 0.25f)
                                                    dayNotes.isNotEmpty() -> c.surfaceTint.copy(alpha = 0.55f)
                                                    else -> c.background.copy(alpha = 0.12f)
                                                },
                                                border = if (isSelected) BorderStroke(1.5.dp, c.primary) else null,
                                            ) {
                                                Column(
                                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center,
                                                ) {
                                                    Text(
                                                        text = dayNum.toString(),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        ),
                                                        color = if (isSelected) c.primary else c.foreground,
                                                    )
                                                    if (dotColors.isNotEmpty()) {
                                                        Spacer(modifier = Modifier.height(2.dp))
                                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            dotColors.forEach { dc ->
                                                                Box(modifier = Modifier.size(5.dp).clip(CircleShape).background(dc))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                            }
                        }
                    }
                }

                // 2. Selected Day Agenda + Quick Create
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = formatFriendlyCalendarDate(selectedDateKey),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = trf("%1\$s ملاحظة مسجلة", selectedDayNotes.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                                maxLines = 1,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val id = vm.createDatedNote(selectedDateKey, NoteKind.TEXT)
                                        onOpenNote(id)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("ملاحظة"), fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val id = vm.createDatedNote(selectedDateKey, NoteKind.CHECKLIST)
                                        onOpenNote(id)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.surfaceTint, contentColor = c.primary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("مهام"), fontSize = 12.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                if (selectedDayNotes.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = tr("لا توجد ملاحظات في هذا التاريخ بعد — أضف ملاحظة أو قائمة مهام بلمسة واحدة!"),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                } else {
                    items(selectedDayNotes, key = { it.id }) { note ->
                        CalendarDayNoteCard(note = note, onClick = { onOpenNote(note.id) })
                    }
                }

                // 3. GitHub-Style 12-Week Writing Activity Heatmap
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (c.isGlass) c.surface.copy(alpha = 0.72f) else c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = tr("نشاط الكتابة (12 أسبوعاً)"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.foreground,
                                    )
                                }
                                Text(
                                    text = if (gam.currentStreak == 1) tr("السلسلة: يوم واحد") else trf("السلسلة: %1\$s يوم", gam.currentStreak),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primary,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val weeks = heatmapCells.chunked(7)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                weeks.forEach { weekCol ->
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        weekCol.forEach { cell ->
                                            val cellColor = when (cell.level) {
                                                0 -> c.border.copy(alpha = 0.35f)
                                                1 -> c.primary.copy(alpha = 0.28f)
                                                2 -> c.primary.copy(alpha = 0.52f)
                                                3 -> c.primary.copy(alpha = 0.78f)
                                                else -> c.secondary
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(cellColor)
                                                    .clickable { selectedDateKey = cell.dateKey },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. On This Day Memories
                if (onThisDayMemories.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = c.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.History, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = trf("🌅 في مثل هذا اليوم (%1\$s)", onThisDayMemories.size),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.foreground,
                                    )
                                }
                                onThisDayMemories.take(4).forEach { mem ->
                                    CalendarDayNoteCard(note = mem, onClick = { onOpenNote(mem.id) })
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
private fun CalendarDayNoteCard(note: NoteItem, onClick: () -> Unit) {
    val c = MoriyumiTheme.colors
    val tint = parseHexColor(note.colorHex ?: "", c.primary)
    val effectiveColor = if (note.isSecretLocked) null else note.colorHex
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (!effectiveColor.isNullOrBlank()) tint.copy(alpha = 0.16f) else c.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (!effectiveColor.isNullOrBlank()) tint.copy(alpha = 0.5f) else c.border),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (note.isSecretLocked) c.muted else tint))
            val isSealedCapsule = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = (if (note.isSecretLocked) "" else (note.moodEmoji?.let { "$it " } ?: "")) +
                        when {
                            note.isSecretLocked -> tr("🔒 ملاحظة سرّية")
                            isSealedCapsule -> note.title.ifBlank { tr("كبسولة زمنية مختومة") }
                            else -> deriveDisplayTitle(note.title, note.content)
                        },
                    style = MaterialTheme.typography.titleSmall,
                    color = c.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!note.isSecretLocked && !isSealedCapsule) {
                    val sub = if (note.checklistItems.isNotEmpty()) {
                        val done = note.checklistItems.count { it.isDone }
                        trf("☑️ قائمة مهام: %1\$s / %2\$s مكتمل", done, note.checklistItems.size)
                    } else {
                        note.content.trim().take(80).ifBlank { tr("ملاحظة فارغة") }
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
