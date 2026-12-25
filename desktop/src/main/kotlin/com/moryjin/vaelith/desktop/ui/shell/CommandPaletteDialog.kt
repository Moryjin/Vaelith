package com.moryjin.vaelith.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.state.DesktopStudio
import com.moryjin.vaelith.desktop.ui.theme.VaelithBodyFont
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard

private data class PaletteEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val shortcutHint: String,
    val icon: ImageVector,
    val onExecute: () -> Unit,
)

@Composable
fun CommandPaletteDialog(
    visible: Boolean,
    notes: List<NoteSummary>,
    onDismiss: () -> Unit,
    onOpenNote: (String) -> Unit,
    onSelectStudio: (DesktopStudio) -> Unit,
    onNewNote: () -> Unit,
    onNewChecklist: () -> Unit,
    onOpenNeonStudios: () -> Unit = {},
    onToggleTheme: () -> Unit,
    onLockNow: () -> Unit,
) {
    if (!visible) return

    val c = VaelithDesktopTheme.colors
    var query by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val allEntries = remember(notes, onOpenNote, onSelectStudio, onNewNote, onNewChecklist, onOpenNeonStudios, onToggleTheme, onLockNow) {
        buildList {
            // Quick actions
            add(
                PaletteEntry(
                    id = "action:new_note",
                    title = "إنشاء ملاحظة جديدة",
                    subtitle = "فتح مسودة جديدة فورًا في المحرر",
                    categoryLabel = "إجراء",
                    shortcutHint = "Ctrl+N",
                    icon = Icons.AutoMirrored.Rounded.NoteAdd,
                    onExecute = {
                        onDismiss()
                        onNewNote()
                    },
                ),
            )
            add(
                PaletteEntry(
                    id = "action:new_checklist",
                    title = "إنشاء قائمة مهام جديدة",
                    subtitle = "ملاحظة بقائمة تحقق تفاعلية",
                    categoryLabel = "إجراء",
                    shortcutHint = "Ctrl+Shift+N",
                    icon = Icons.Rounded.Checklist,
                    onExecute = {
                        onDismiss()
                        onNewChecklist()
                    },
                ),
            )
            add(
                PaletteEntry(
                    id = "action:neon_studios",
                    title = "أدوات فاليث (الكتب · الاستيراد · PDF · الحاسبة)",
                    subtitle = "تصدير كتاب إلكتروني، الاستيراد من التطبيقات الأخرى، دمج PDF، والحاسبة والمعادلات",
                    categoryLabel = "أدوات",
                    shortcutHint = "Ctrl+Shift+U",
                    icon = Icons.Rounded.AutoAwesome,
                    onExecute = {
                        onDismiss()
                        onOpenNeonStudios()
                    },
                ),
            )
            add(
                PaletteEntry(
                    id = "action:toggle_theme",
                    title = "تبديل مظهر فاليث",
                    subtitle = "التنقل بين سمات VÆLITH الخمس",
                    categoryLabel = "إجراء",
                    shortcutHint = "Ctrl+Shift+T",
                    icon = Icons.Rounded.Palette,
                    onExecute = {
                        onDismiss()
                        onToggleTheme()
                    },
                ),
            )
            add(
                PaletteEntry(
                    id = "action:lock_now",
                    title = "قفل الخزنة الآن",
                    subtitle = "تأمين الشاشة والعودة لقفل رمز PIN",
                    categoryLabel = "أمان",
                    shortcutHint = "Ctrl+Shift+L",
                    icon = Icons.Rounded.Lock,
                    onExecute = {
                        onDismiss()
                        onLockNow()
                    },
                ),
            )

            // Studios
            DesktopStudio.entries.forEach { studio ->
                add(
                    PaletteEntry(
                        id = "studio:${studio.id}",
                        title = studio.labelAr,
                        subtitle = "فتح مساحة عمل ${studio.labelAr}",
                        categoryLabel = "استوديو",
                        shortcutHint = studio.shortcutHint,
                        icon = desktopStudioIcon(studio),
                        onExecute = {
                            onDismiss()
                            onSelectStudio(studio)
                        },
                    ),
                )
            }

            // Notes
            val nowMs = System.currentTimeMillis()
            notes.forEach { note ->
                val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > nowMs
                val safeTitle = when {
                    note.isSecretLocked -> "ملاحظة سرّية"
                    isCapsuleSealed -> note.title.ifBlank { "كبسولة زمنية مختومة" }
                    else -> deriveDisplayTitle(note.title, note.excerpt)
                }
                val safeSubtitle = when {
                    note.isSecretLocked -> "محتوى مشفّر — يتطلب فتح القفل"
                    isCapsuleSealed -> "كبسولة زمنية مغلقة حتى الموعد المحدد"
                    else -> note.excerpt.replace('\n', ' ').trim().take(72).ifBlank { "${note.cachedWordCount} كلمة" }
                }
                add(
                    PaletteEntry(
                        id = "note:${note.id}",
                        title = safeTitle,
                        subtitle = safeSubtitle,
                        categoryLabel = when {
                            note.isSecretLocked -> "سرّي"
                            isCapsuleSealed -> "كبسولة"
                            else -> "ملاحظة"
                        },
                        shortcutHint = when {
                            note.isSecretLocked -> "مشفّر"
                            isCapsuleSealed -> "مختومة"
                            else -> "${note.cachedWordCount} كلمة"
                        },
                        icon = if (note.isSecretLocked || isCapsuleSealed) Icons.Rounded.Lock else Icons.Rounded.Description,
                        onExecute = {
                            onDismiss()
                            onOpenNote(note.id)
                        },
                    ),
                )
            }
        }
    }

    val filtered = remember(allEntries, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allEntries.take(24)
        } else {
            val needle = trimmed.lowercase()
            allEntries.filter { entry ->
                entry.title.lowercase().contains(needle) ||
                    entry.subtitle.lowercase().contains(needle) ||
                    entry.categoryLabel.lowercase().contains(needle) ||
                    entry.shortcutHint.lowercase().contains(needle)
            }.take(30)
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(filtered.size) {
        selectedIndex = selectedIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
    }

    LaunchedEffect(selectedIndex) {
        if (filtered.isNotEmpty() && selectedIndex in filtered.indices) {
            listState.animateScrollToItem(selectedIndex)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .width(620.dp)
                .padding(horizontal = 20.dp)
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionDown -> {
                            if (filtered.isNotEmpty()) {
                                selectedIndex = (selectedIndex + 1) % filtered.size
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (filtered.isNotEmpty()) {
                                selectedIndex = (selectedIndex - 1 + filtered.size) % filtered.size
                            }
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            filtered.getOrNull(selectedIndex)?.onExecute?.invoke()
                            true
                        }
                        else -> false
                    }
                },
            shape = RoundedCornerShape(18.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(0.dp),
        ) {
            // Search input header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = c.primary,
                    modifier = Modifier.size(20.dp),
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "ابحث عن ملاحظة، استوديو، أو أمر سريع...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.muted,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            selectedIndex = 0
                        },
                        singleLine = true,
                        cursorBrush = SolidColor(c.primary),
                        textStyle = TextStyle(
                            fontFamily = VaelithBodyFont,
                            fontSize = 15.sp,
                            color = c.foreground,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = c.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.border)

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "لا توجد نتائج مطابقة للبحث",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(filtered, key = { _, item -> item.id }) { index, entry ->
                        PaletteResultRow(
                            entry = entry,
                            selected = index == selectedIndex,
                            onHover = { selectedIndex = index },
                            onClick = entry.onExecute,
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.border)

            // Keyboard hints footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surface.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "الأسهم للتنقل • Enter للتنفيذ • Esc للإغلاق",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
                Text(
                    text = "${filtered.size} عنصر",
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
            }
        }
    }
}

@Composable
private fun PaletteResultRow(
    entry: PaletteEntry,
    selected: Boolean,
    onHover: () -> Unit,
    onClick: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    LaunchedEffect(isHovered) {
        if (isHovered) onHover()
    }

    val rowBg = if (selected) c.surfaceTint else Color.Transparent
    val rowBorder = if (selected) c.primary.copy(alpha = 0.50f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .border(1.dp, rowBorder, RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) c.primary.copy(alpha = 0.16f) else c.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = entry.icon,
                contentDescription = null,
                tint = if (selected) c.primary else c.muted,
                modifier = Modifier.size(17.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = c.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.subtitle.isNotBlank()) {
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = c.surface,
        ) {
            Text(
                text = entry.categoryLabel,
                style = MaterialTheme.typography.labelSmall,
                color = c.muted,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }

        if (entry.shortcutHint.isNotBlank()) {
            Spacer(modifier = Modifier.width(2.dp))
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (selected) c.primary.copy(alpha = 0.18f) else c.surface,
            ) {
                Text(
                    text = entry.shortcutHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) c.primary else c.muted,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
    }
}
