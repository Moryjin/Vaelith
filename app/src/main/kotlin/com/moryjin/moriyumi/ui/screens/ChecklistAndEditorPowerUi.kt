package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.moryjin.moriyumi.core.data.ChecklistEngine
import com.moryjin.moriyumi.core.data.NoteTextPowerEngine
import com.moryjin.moriyumi.core.model.ChecklistItem
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.NoteColorPalette
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.SolarPlanetDef
import com.moryjin.moriyumi.core.model.TocHeading
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import com.moryjin.moriyumi.media.AmbientSoundPreset

/**
 * ColorNote-grade Interactive Checklist Editor with live progress bar,
 * auto-sort completed items to bottom, and up/down reordering.
 */
@Composable
fun ChecklistEditorPanel(
    items: List<ChecklistItem>,
    onItemsChanged: (List<ChecklistItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    var draftText by remember { mutableStateOf("") }
    val (doneCount, totalCount) = ChecklistEngine.progress(items)
    val ratio = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount.toFloat()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Progress Header
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = c.surfaceTint.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, c.border),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = if (ChecklistEngine.isFullyCompleted(items)) tr("✅ جميع المهام مكتملة!") else trf("☑️ قائمة المهام (%1\$s / %2\$s)", doneCount, totalCount),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (ChecklistEngine.isFullyCompleted(items)) c.secondary else c.foreground,
                    )
                    if (doneCount > 0) {
                        Text(
                            text = tr("مسح المنجز"),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.primary,
                            modifier = Modifier.clickable { onItemsChanged(ChecklistEngine.clearCompleted(items)) },
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (ratio >= 1f) c.secondary else c.primary,
                    trackColor = c.border.copy(alpha = 0.4f),
                )
            }
        }

        // Instant Add Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { draftText = it },
                placeholder = { Text(tr("أضف مهمة جديدة...")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (draftText.isNotBlank()) {
                            onItemsChanged(ChecklistEngine.addItem(items, draftText))
                            draftText = ""
                        }
                    },
                ),
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = c.primary,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable {
                        if (draftText.isNotBlank()) {
                            onItemsChanged(ChecklistEngine.addItem(items, draftText))
                            draftText = ""
                        }
                    },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("إضافة"), tint = c.onPrimary)
                }
            }
        }

        // Items List
        items.forEachIndexed { idx, item ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (item.isDone) c.surfaceTint.copy(alpha = 0.32f) else c.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, if (item.isDone) c.border.copy(alpha = 0.4f) else c.border),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onItemsChanged(ChecklistEngine.toggleItem(items, item.id)) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (item.isDone) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                        contentDescription = null,
                        tint = if (item.isDone) c.secondary else c.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (item.isDone) c.muted else c.foreground,
                        modifier = Modifier.weight(1f),
                    )
                    if (idx > 0) {
                        IconButton(
                            onClick = { onItemsChanged(ChecklistEngine.moveItem(items, item.id, -1)) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("أعلى"), tint = c.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (idx < items.lastIndex) {
                        IconButton(
                            onClick = { onItemsChanged(ChecklistEngine.moveItem(items, item.id, 1)) },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = tr("أسفل"), tint = c.muted, modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(
                        onClick = { onItemsChanged(ChecklistEngine.removeItem(items, item.id)) },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("حذف"), tint = c.muted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * UpNote-style Visual Markdown Table Builder Dialog.
 */
@Composable
fun VisualTableBuilderDialog(
    onInsertMarkdown: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var cols by remember { mutableIntStateOf(3) }
    var rows by remember { mutableIntStateOf(2) }
    val headers = remember { mutableStateListOf(tr("العنصر"), tr("التفاصيل"), tr("الحالة"), tr("ملاحظة")) }
    val cells = remember { mutableStateListOf("", "", "", "", "", "", "", "", "", "", "", "") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("📊 صانع الجداول المرئي"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(trf("الأعمدة: %1\$s", cols), color = c.muted, modifier = Modifier.align(Alignment.CenterVertically))
                    TextButton(onClick = { if (cols < 4) cols++ }) { Text(tr("+ عمود")) }
                    TextButton(onClick = { if (cols > 2) cols-- }) { Text(tr("- عمود")) }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(trf("الصفوف: %1\$s", rows), color = c.muted, modifier = Modifier.align(Alignment.CenterVertically))
                    TextButton(onClick = { if (rows < 3) rows++ }) { Text(tr("+ صف")) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (ci in 0 until cols) {
                        OutlinedTextField(
                            value = headers[ci],
                            onValueChange = { headers[ci] = it },
                            label = { Text(trf("رأس %1\$s", ci + 1), fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                for (ri in 0 until rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (ci in 0 until cols) {
                            val flatIdx = ri * 4 + ci
                            OutlinedTextField(
                                value = cells[flatIdx],
                                onValueChange = { cells[flatIdx] = it },
                                placeholder = { Text("...", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(tr("إلغاء"), color = c.muted) }
                    Button(
                        onClick = {
                            val hdr = (0 until cols).map { headers[it] }
                            val rList = (0 until rows).map { ri -> (0 until cols).map { ci -> cells[ri * 4 + ci] } }
                            onInsertMarkdown(NoteTextPowerEngine.buildMarkdownTable(hdr, rList))
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(tr("إدراج الجدول"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Automatic Table of Contents (TOC) Jump Dialog for long notes & books.
 */
@Composable
fun AutoTocDialog(
    headings: List<TocHeading>,
    onSelectHeading: (TocHeading) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("فهرس العناوين التلقائي"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                if (headings.isEmpty()) {
                    Text(tr("أضف عناوين بصيغة # أو ## داخل الملاحظة لتظهر هنا تلقائياً."), style = MaterialTheme.typography.bodySmall, color = c.muted)
                } else {
                    LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(headings) { h ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceTint.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = ((h.level - 1) * 14).dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        onSelectHeading(h)
                                        onDismiss()
                                    },
                            ) {
                                Text(
                                    text = "${"• ".repeat(h.level)}${h.title}",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (h.level == 1) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = c.foreground,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(tr("إغلاق"), color = c.primary) }
                }
            }
        }
    }
}

/**
 * Collapsible Sections + Bionic Fast-Reading Mode preview panel.
 */
@Composable
fun CollapsibleBionicReadingPanel(
    content: String,
    bionicEnabled: Boolean,
    modifier: Modifier = Modifier,
    fontSizeSp: Float = 16f,
    textAlign: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start,
    fontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    lineHeightMultiplier: Float = 1.65f,
) {
    val c = MoriyumiTheme.colors
    val sections by androidx.compose.runtime.produceState(
        initialValue = emptyList<com.moryjin.moriyumi.core.data.CollapsibleSectionBlock>(),
        key1 = content,
    ) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            NoteTextPowerEngine.splitCollapsibleSections(content)
        }
    }
    val lineHeightSp = (fontSizeSp * lineHeightMultiplier.coerceIn(1.25f, 2.2f)).sp

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sections.forEachIndexed { secIdx, block ->
            var expanded by remember(secIdx, block.title) { mutableStateOf(true) }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.surface.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = block.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                textAlign = textAlign,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                fontFamily = fontFamily ?: MaterialTheme.typography.titleSmall.fontFamily,
                            ),
                            color = c.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = c.muted,
                        )
                    }
                    AnimatedVisibility(visible = expanded && block.body.isNotBlank()) {
                        val rendered by androidx.compose.runtime.produceState(
                            initialValue = buildAnnotatedString { append(block.body) },
                            key1 = block.body,
                            key2 = bionicEnabled,
                            key3 = c.foreground,
                        ) {
                            if (!bionicEnabled) {
                                value = buildAnnotatedString { append(block.body) }
                                return@produceState
                            }
                            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                buildAnnotatedString {
                                    val tokens = Regex("""(\S+|\s+)""").findAll(block.body)
                                    var wordIdx = 0
                                    tokens.forEach { m ->
                                        val tok = m.value
                                        if (tok.isBlank()) {
                                            append(tok)
                                        } else if (NoteTextPowerEngine.isCursiveScript(tok)) {
                                            // Never split FontWeight mid-word on Arabic/cursive scripts (preserves HarfBuzz joining, `لا`, & Harakaat)
                                            val highlightWord = (wordIdx % 2 == 0) && tok.length >= 3
                                            withStyle(
                                                SpanStyle(
                                                    color = if (highlightWord) c.foreground else c.foreground.copy(alpha = 0.78f),
                                                    fontWeight = if (highlightWord) FontWeight.SemiBold else FontWeight.Normal,
                                                ),
                                            ) {
                                                append(tok)
                                            }
                                            wordIdx++
                                        } else {
                                            val range = NoteTextPowerEngine.bionicSplitRange(tok)
                                            if (range == null) {
                                                append(tok)
                                            } else {
                                                if (range.first > 0) append(tok.substring(0, range.first))
                                                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = c.foreground)) {
                                                    append(tok.substring(range.first, range.last + 1))
                                                }
                                                if (range.last + 1 < tok.length) {
                                                    append(tok.substring(range.last + 1))
                                                }
                                            }
                                            wordIdx++
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            text = rendered,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = fontSizeSp.sp,
                                lineHeight = lineHeightSp,
                                textAlign = textAlign,
                                textDirection = androidx.compose.ui.text.style.TextDirection.Content,
                                fontFamily = fontFamily ?: MaterialTheme.typography.bodyLarge.fontFamily,
                            ),
                            color = c.foreground,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * All-in-One Note Properties & Power Sheet (ColorNote Colors, Mood, Kanban,
 * Offline Reminders + Status Bar Pin, Secret Lock, Time Capsule, Ambient Sounds, Planet/Moon/Country Pin).
 */
@Composable
fun NotePowerPropertiesDialog(
    note: NoteItem,
    planets: List<SolarPlanetDef>,
    activeAmbientSound: AmbientSoundPreset,
    availableTags: List<com.moryjin.moriyumi.core.model.TagItem> = emptyList(),
    onToggleTag: (String) -> Unit = {},
    onColorChange: (String?) -> Unit,
    onMoodChange: (String?) -> Unit,
    onKanbanChange: (KanbanStatus) -> Unit,
    onSetReminder: (Long?, ReminderRepeat) -> Unit,
    onToggleStatusBarPin: () -> Unit,
    onToggleSecretLock: () -> Unit,
    onSetTimeCapsule: (Long?) -> Unit,
    onSelectAmbientSound: (AmbientSoundPreset) -> Unit,
    onMoveToCelestial: (planetId: String, moonId: String?, countryCode: String?, lat: Float?, lon: Float?) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var selectedPlanetId by remember(note.planetId) { mutableStateOf(note.planetId.ifBlank { DefaultSolarSystem.EARTH_ID }) }
    var selectedMoonId by remember(note.moonId) { mutableStateOf(note.moonId) }
    val selectedPlanet = planets.firstOrNull { it.id == selectedPlanetId } ?: planets.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = c.sheetSurface,
            border = BorderStroke(1.2.dp, c.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            LazyColumn(
                modifier = Modifier.padding(18.dp).height(520.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Text(tr("✨ خصائص الملاحظة والتنظيم"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                }

                // 1. ColorNote 9-Color Mori Glass Picker
                item {
                    Text(tr("🎨 لون الملاحظة"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(NoteColorPalette.ALL) { opt ->
                            val hexVal = opt.hex
                            val active = note.colorHex == hexVal
                            val swatch = if (hexVal == null) c.surfaceTint else parseHexColor(hexVal, c.primary)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .clickable { onColorChange(opt.hex) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (active) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }

                // 1b. Manual Vault Tags Picker (TagItem -> note.tagIds)
                if (availableTags.isNotEmpty()) {
                    item {
                        Text(tr("🏷️ وسوم الخزنة"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(availableTags, key = { it.id }) { tag ->
                                val active = tag.id in note.tagIds
                                val tagColor = parseHexColor(tag.colorHex, c.secondary)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) tagColor.copy(alpha = 0.24f) else c.surfaceTint.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, if (active) tagColor else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onToggleTag(tag.id) },
                                ) {
                                    Text(
                                        text = "${if (active) "✓ " else ""}#${tag.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) tagColor else c.foreground,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Daily Mood + Kanban Status
                item {
                    Text(tr("😌 مزاج اليوم"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(NoteColorPalette.MOODS) { (emoji, label) ->
                            val active = note.moodEmoji == emoji
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                    onMoodChange(if (active) null else emoji)
                                },
                            ) {
                                Text("$emoji ${tr(label)}", style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(tr("📋 عمود لوحة كانبان"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KanbanStatus.entries.forEach { st ->
                            val active = note.kanbanStatus == st
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onKanbanChange(st) },
                            ) {
                                Text("${st.badgeEmoji} ${tr(st.labelAr)}", style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp))
                            }
                        }
                    }
                }

                // 3. Offline Reminders + Status Bar Pin
                item {
                    Text(tr("التذكيرات والتثبيت في شريط الإشعارات"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val presets = listOf(
                            Triple(tr("بعد 30د"), 30L * 60_000L, ReminderRepeat.NONE),
                            Triple(tr("بعد 2س"), 120L * 60_000L, ReminderRepeat.NONE),
                            Triple(tr("يومي"), 86_400_000L, ReminderRepeat.DAILY),
                            Triple(tr("إلغاء"), null, ReminderRepeat.NONE),
                        )
                        presets.forEach { (label, offsetMs, repeat) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceTint.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable {
                                    onSetReminder(offsetMs?.let { System.currentTimeMillis() + it }, repeat)
                                },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (note.isStatusBarPinned) c.primary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (note.isStatusBarPinned) c.primary else c.border),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onToggleStatusBarPin),
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.PushPin, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (note.isStatusBarPinned) tr("مثبّتة في شريط الإشعارات (اضغط للإلغاء)") else tr("تثبيت الملاحظة في شريط الإشعارات"),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.foreground,
                            )
                        }
                    }
                }

                // 4. Secret Lock + Time Capsule
                item {
                    Text(tr("الخصوصية وكبسولة الزمن"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (note.isSecretLocked) Color(0xFFFB7185).copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, if (note.isSecretLocked) Color(0xFFFB7185) else c.border),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggleSecretLock),
                        ) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(if (note.isSecretLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Text(if (note.isSecretLocked) tr("إلغاء القفل السري") else tr("قفل سري للملاحظة"), style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if ((note.timeCapsuleUnlockAtMs ?: 0L) > System.currentTimeMillis()) c.secondary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                                val locked = (note.timeCapsuleUnlockAtMs ?: 0L) > System.currentTimeMillis()
                                onSetTimeCapsule(if (locked) null else System.currentTimeMillis() + 30L * 86_400_000L)
                            },
                        ) {
                            Text(
                                text = if ((note.timeCapsuleUnlockAtMs ?: 0L) > System.currentTimeMillis()) tr("فتح كبسولة الزمن") else tr("كبسولة زمن (+30 يوم)"),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.foreground,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }

                // 5. Offline Ambient Focus Sounds
                item {
                    Text(tr("أصوات التركيز المحيطية (محلية بلا إنترنت)"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AmbientSoundPreset.entries) { preset ->
                            val active = activeAmbientSound == preset
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) c.primary.copy(alpha = 0.24f) else c.surfaceTint.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onSelectAmbientSound(preset) },
                            ) {
                                Text("${preset.emoji} ${tr(preset.labelAr)}", style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                            }
                        }
                    }
                }

                // 6. Planet / Moon Pinning & Transfer
                item {
                    Text(tr("الكوكب والقمر (نقل فوري)"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(planets) { p ->
                            val active = selectedPlanetId == p.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) c.primary.copy(alpha = 0.24f) else c.surfaceTint.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                    selectedPlanetId = p.id
                                    selectedMoonId = null
                                    onMoveToCelestial(p.id, null, if (p.isEarth) note.countryCode else null, if (p.isEarth) note.geoLat else null, if (p.isEarth) note.geoLon else null)
                                },
                            ) {
                                Text(tr(p.nameAr), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp))
                            }
                        }
                    }

                    if (selectedPlanet != null && selectedPlanet.moons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(trf("أقمار %1\$s:", tr(selectedPlanet.nameAr)), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selectedPlanet.moons) { m ->
                                val active = selectedMoonId == m.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.secondary.copy(alpha = 0.24f) else c.surfaceTint.copy(alpha = 0.4f),
                                    border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        selectedMoonId = if (active) null else m.id
                                        onMoveToCelestial(selectedPlanet.id, selectedMoonId, null, null, null)
                                    },
                                ) {
                                    Text(tr(m.nameAr), style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(tr("تم"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
