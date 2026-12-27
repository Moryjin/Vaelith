package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.NoteTextPowerEngine
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.DefaultSolarSystem
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.KanbanStatus
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteColorPalette
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.model.WorldCountryDirectory
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.state.NoteEditorSession
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.nio.file.Path
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun kanbanStatusIcon(status: KanbanStatus): ImageVector = when (status) {
    KanbanStatus.IDEA -> Icons.Rounded.Lightbulb
    KanbanStatus.IN_PROGRESS -> Icons.Rounded.Bolt
    KanbanStatus.DONE -> Icons.Rounded.CheckCircle
}

internal fun moodIconForKey(moodKey: String): ImageVector = when (moodKey) {
    "😌" -> Icons.Rounded.Spa
    "🔥" -> Icons.Rounded.LocalFireDepartment
    "💡" -> Icons.Rounded.Lightbulb
    "✨" -> Icons.Rounded.AutoAwesome
    "🎯" -> Icons.Rounded.TrackChanges
    "🌧️" -> Icons.Rounded.Cloud
    else -> Icons.Rounded.AutoAwesome
}

internal fun moodLabelForKey(moodKey: String): String =
    NoteColorPalette.MOODS.firstOrNull { it.first == moodKey }?.second ?: "مزاج"

private fun attachmentIcon(type: AttachmentType): ImageVector = when (type) {
    AttachmentType.IMAGE -> Icons.Rounded.Image
    AttachmentType.AUDIO -> Icons.Rounded.AudioFile
    AttachmentType.PDF -> Icons.Rounded.PictureAsPdf
    AttachmentType.DOCX -> Icons.Rounded.Description
    AttachmentType.MARKDOWN -> Icons.Rounded.Description
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "—"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    return String.format(Locale.US, "%.2f MB", kb / 1024.0)
}

internal fun formatDateTimeAr(timeMs: Long): String =
    SimpleDateFormat("yyyy/MM/dd • HH:mm", Locale.US).format(Date(timeMs))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteInspectorPane(
    session: NoteEditorSession,
    folders: List<FolderItem>,
    isAttachmentAvailable: (String) -> Boolean,
    onSelectFolder: (String?) -> Unit,
    onSelectColor: (String?) -> Unit,
    onSelectMood: (String?) -> Unit,
    onSelectKanban: (KanbanStatus) -> Unit,
    onToggleSecretLock: () -> Unit,
    onLockSecretView: () -> Unit,
    onSetTimeCapsule: (Long?) -> Unit,
    onCreateSnapshot: () -> Unit,
    onRestoreSnapshot: (NoteSnapshot) -> Unit,
    onOpenBacklink: (String) -> Unit,
    onAttachLocalFile: (Path) -> Unit,
    onRelinkAttachment: (attachmentId: String, newLocalFile: Path) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onExportMarkdown: (Path) -> Unit,
    onExportDocx: (Path) -> Unit,
    onCloseInspector: () -> Unit,
    resolveAttachmentPath: (String) -> Path? = { null },
    onOpenPdfAttachment: (NoteAttachment) -> Unit = {},
    onPlayAudio: (NoteAttachment) -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onReadAloud: (String) -> Unit = {},
    allNotes: List<NoteItem> = emptyList(),
    onLinkUnlinkedMention: (sourceNoteId: String, targetTitle: String) -> Unit = { _, _ -> },
    onSelectPlanetAndCountry: (planetId: String?, countryCode: String?) -> Unit = { _, _ -> },
    tags: List<TagItem> = emptyList(),
    onToggleTag: (String) -> Unit = {},
    onSetReminder: (Long?, ReminderRepeat) -> Unit = { _, _ -> },
    onClickNestedTag: (String) -> Unit = {},
    onStatusMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    val note = session.note
    val uiScope = rememberCoroutineScope()
    val isLockedHidden = note.isLockedContentUnavailable
    val isContentBlocked = isLockedHidden || session.isTimeCapsuleLocked

    Row(
        modifier = modifier
            .width(300.dp)
            .fillMaxHeight()
            .background(c.surface.copy(alpha = if (c.isGlass) 0.78f else 1f)),
    ) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(c.border),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            // Inspector header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "خصائص الملاحظة",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.foreground,
                )
                IconButton(
                    onClick = onCloseInspector,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق اللوحة الجانبية",
                        tint = c.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.border)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Audio & TTS Quick Actions (Task 8 Plug-in Hooks)
                InspectorSection(title = "الصوت والقراءة") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaelithIconPill(
                            icon = Icons.Rounded.Mic,
                            label = "تسجيل صوتي",
                            modifier = Modifier.weight(1f),
                            onClick = if (isLockedHidden || session.isTimeCapsuleLocked) null else onRecordAudio,
                        )
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                            label = "قراءة صوتية",
                            modifier = Modifier.weight(1f),
                            onClick = if (isLockedHidden || session.isTimeCapsuleLocked) {
                                null
                            } else {
                                {
                                    val cleanBody = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(note.content)
                                    val spoken = "${note.title}\n$cleanBody".trim()
                                    if (spoken.isNotEmpty()) onReadAloud(spoken)
                                }
                            },
                        )
                    }
                }

                // 2. Folder Assignment
                InspectorSection(title = "المجلد") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InspectorChip(
                            label = "بدون مجلد",
                            icon = Icons.Rounded.Folder,
                            selected = note.folderId == null,
                            onClick = { onSelectFolder(null) },
                        )
                        folders.forEach { folder ->
                            InspectorChip(
                                label = folder.name,
                                icon = Icons.Rounded.Folder,
                                accentColor = parseHexColor(folder.colorHex, c.primary),
                                selected = note.folderId == folder.id,
                                onClick = { onSelectFolder(folder.id) },
                            )
                        }
                    }
                }

                // 3. Kanban Status (Vector Icons Only)
                InspectorSection(title = "حالة كانبان") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        KanbanStatus.entries.forEach { status ->
                            val selected = note.kanbanStatus == status
                            InspectorChip(
                                label = status.labelAr,
                                icon = kanbanStatusIcon(status),
                                selected = selected,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectKanban(status) },
                            )
                        }
                    }
                }

                // 4. ColorNote Tint Palette
                InspectorSection(title = "لون البطاقة") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NoteColorPalette.ALL.forEach { option ->
                            val selected = (note.colorHex == null && option.hex == null) ||
                                (note.colorHex != null && option.hex != null && note.colorHex.equals(option.hex, ignoreCase = true))
                            val swatchColor = option.hex?.let { parseHexColor(it, c.surfaceElevated) } ?: c.surfaceElevated
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) c.foreground else c.border,
                                        shape = CircleShape,
                                    )
                                    .clickable { onSelectColor(option.hex) },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = option.labelAr,
                                        tint = if (option.hex == null) c.foreground else Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Mood Selector (Vector Icons + Arabic Label — zero raw emojis in UI)
                InspectorSection(title = "المزاج") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NoteColorPalette.MOODS.forEach { (key, labelAr) ->
                            val selected = note.moodEmoji == key
                            InspectorChip(
                                label = labelAr,
                                icon = moodIconForKey(key),
                                selected = selected,
                                onClick = { onSelectMood(if (selected) null else key) },
                            )
                        }
                    }
                }

                // 6. Secret Lock & Time Capsule
                InspectorSection(title = "الخصوصية وكبسولة الزمن") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            VaelithIconPill(
                                icon = if (note.isSecretLocked) Icons.Rounded.LockOpen else Icons.Rounded.EnhancedEncryption,
                                label = if (note.isSecretLocked) "إلغاء القفل السرّي" else "قفل سرّي مشفّر",
                                active = note.isSecretLocked,
                                modifier = Modifier.weight(1f),
                                onClick = onToggleSecretLock,
                            )
                            if (note.isSecretLocked && !isLockedHidden) {
                                VaelithIconPill(
                                    icon = Icons.Rounded.VisibilityOff,
                                    contentDescription = "إخفاء الملاحظة السرّية",
                                    onClick = onLockSecretView,
                                )
                            }
                        }

                        // Time capsule controls
                        val unlockAt = note.timeCapsuleUnlockAtMs
                        if (unlockAt != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceTint,
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.HourglassTop,
                                            contentDescription = null,
                                            tint = c.primary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Column {
                                            Text(
                                                text = if (session.isTimeCapsuleLocked) "كبسولة زمنية نشطة" else "انتهى وقت الكبسولة",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.primary,
                                            )
                                            Text(
                                                text = formatDateTimeAr(unlockAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.muted,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onSetTimeCapsule(null) },
                                        modifier = Modifier.size(24.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "إلغاء الكبسولة",
                                            tint = c.muted,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        } else if (!isLockedHidden) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                InspectorChip(
                                    label = "ساعة",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetTimeCapsule(System.currentTimeMillis() + 3_600_000L) },
                                )
                                InspectorChip(
                                    label = "غداً",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetTimeCapsule(System.currentTimeMillis() + 86_400_000L) },
                                )
                                InspectorChip(
                                    label = "أسبوع",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetTimeCapsule(System.currentTimeMillis() + 7L * 86_400_000L) },
                                )
                                InspectorChip(
                                    label = "شهر",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetTimeCapsule(System.currentTimeMillis() + 30L * 86_400_000L) },
                                )
                            }
                        }
                    }
                }

                // 7. Attachments with Missing-URI Detection & Relink (Review Focus #3)
                InspectorSection(
                    title = if (isContentBlocked) "المرفقات" else "المرفقات (${note.attachments.size})",
                    trailingAction = {
                        if (!isContentBlocked) {
                            VaelithIconPill(
                                icon = Icons.Rounded.AttachFile,
                                label = "إرفاق",
                                onClick = {
                                    uiScope.launch {
                                        val picked = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickOpenFile(title = "اختيار ملف للإرفاق")
                                        }
                                        if (picked != null) {
                                            onAttachLocalFile(picked)
                                        }
                                    }
                                },
                            )
                        }
                    },
                ) {
                    if (isLockedHidden) {
                        Text(
                            text = "افتح الملاحظة السرّية لعرض المرفقات.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else if (session.isTimeCapsuleLocked) {
                        Text(
                            text = "المرفقات مخفية حتى انتهاء موعد كبسولة الزمن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else if (note.attachments.isEmpty()) {
                        Text(
                            text = "لا توجد مرفقات. اسحب ملفاً إلى النافذة أو اضغط إرفاق.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            note.attachments.forEach { att ->
                                val available = isAttachmentAvailable(att.uri)
                                AttachmentRowCard(
                                    attachment = att,
                                    available = available,
                                    onPlayAudio = { onPlayAudio(att) },
                                    onOpenExternal = {
                                        if (att.type == AttachmentType.PDF) {
                                            onOpenPdfAttachment(att)
                                        } else {
                                            uiScope.launch(Dispatchers.IO) {
                                                val result = runCatching {
                                                    val file = resolveAttachmentPath(att.uri)?.toFile()
                                                    require(file != null && file.isFile) { "المرفق غير متوفر محلياً — يرجى إعادة ربطه" }
                                                    require(Desktop.isDesktopSupported()) { "تعذّر فتح المرفق خارجياً على هذا النظام" }
                                                    Desktop.getDesktop().open(file)
                                                }
                                                result.onFailure { err ->
                                                    onStatusMessage("تعذّر فتح المرفق: ${err.message ?: "خطأ غير متوقع"}")
                                                }
                                            }
                                        }
                                    },
                                    onRelink = {
                                        uiScope.launch {
                                            val picked = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(
                                                    title = "إعادة ربط المرفق: ${att.name}",
                                                )
                                            }
                                            if (picked != null) {
                                                onRelinkAttachment(att.id, picked)
                                            }
                                        }
                                    },
                                    onRemove = { onRemoveAttachment(att.id) },
                                )
                            }
                        }
                    }
                }

                // 8. Backlinks
                InspectorSection(title = "الروابط الخلفية (${session.backlinks.size})") {
                    if (session.backlinks.isEmpty()) {
                        Text(
                            text = "لا توجد ملاحظات تشير إلى هذه الملاحظة بعد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            session.backlinks.forEach { linkSummary ->
                                val title = if (linkSummary.isSecretLocked) {
                                    "ملاحظة سرّية"
                                } else {
                                    deriveDisplayTitle(linkSummary.title, linkSummary.excerpt)
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = c.surfaceElevated.copy(alpha = 0.72f),
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { onOpenBacklink(linkSummary.id) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = null,
                                            tint = c.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = c.foreground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. Version Snapshots
                InspectorSection(
                    title = if (isContentBlocked) "سجل اللقطات" else "سجل اللقطات (${session.snapshots.size})",
                    trailingAction = {
                        if (!note.isSecretLocked && !session.isTimeCapsuleLocked) {
                            VaelithIconPill(
                                icon = Icons.Rounded.BookmarkAdd,
                                label = "حفظ لقطة",
                                onClick = onCreateSnapshot,
                            )
                        }
                    },
                ) {
                    if (note.isSecretLocked) {
                        Text(
                            text = "اللقطات معطّلة تلقائياً للملاحظات السرّية حمايةً للخصوصية.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else if (session.isTimeCapsuleLocked) {
                        Text(
                            text = "سجل اللقطات مخفي حتى انتهاء موعد كبسولة الزمن.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else if (session.snapshots.isEmpty()) {
                        Text(
                            text = "احفظ لقطة يدوية لتتمكن من الرجوع إليها لاحقاً.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            session.snapshots.take(10).forEach { snap ->
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = c.surfaceElevated.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, c.border),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = c.muted,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Column {
                                                Text(
                                                    text = snap.title.ifBlank { "بدون عنوان" },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.foreground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = formatDateTimeAr(snap.savedAtMs),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.muted,
                                                )
                                            }
                                        }
                                        VaelithIconPill(
                                            icon = Icons.Rounded.Restore,
                                            label = "استعادة",
                                            onClick = { onRestoreSnapshot(snap) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 9.5. Nested Tags, Local Note Graph, Unlinked Mentions & Cosmic Location
                if (!isContentBlocked) {
                    val nestedTags = remember(note.title, note.content) {
                        NoteTextPowerEngine.extractNestedTags("${note.title}\n${note.content}")
                    }
                    if (nestedTags.isNotEmpty()) {
                        val grouped = remember(nestedTags) { NoteTextPowerEngine.groupNestedTagsByRoot(nestedTags) }
                        InspectorSection(title = "الوسوم المتداخلة (${nestedTags.size})") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                grouped.forEach { (_, items) ->
                                    items.forEach { tag ->
                                        InspectorChip(
                                            label = "#$tag",
                                            icon = Icons.Rounded.Tag,
                                            selected = true,
                                            onClick = { onClickNestedTag(tag) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val localGraph = remember(note.id, allNotes) {
                        if (allNotes.isEmpty()) null else MoriyumiKnowledgeEngine.buildLocalGraph(note.id, allNotes, depth = 1)
                    }
                    if (localGraph != null && localGraph.nodes.size > 1) {
                        val neighbors = localGraph.nodes.filter { it.noteId != note.id }
                        InspectorSection(title = "الشبكة المحلية للملاحظة (${neighbors.size})") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceElevated.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val radius = minOf(size.width, size.height) * 0.36f
                                        neighbors.forEachIndexed { idx, _ ->
                                            val angle = (idx.toFloat() / neighbors.size.coerceAtLeast(1)) * (2.0 * Math.PI)
                                            val nx = cx + (kotlin.math.cos(angle) * radius).toFloat()
                                            val ny = cy + (kotlin.math.sin(angle) * radius).toFloat()
                                            drawLine(c.primary.copy(alpha = 0.45f), Offset(cx, cy), Offset(nx, ny), strokeWidth = 1.6f)
                                            drawCircle(c.secondary, radius = 5f, center = Offset(nx, ny))
                                        }
                                        drawCircle(c.primary, radius = 8f, center = Offset(cx, cy))
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        neighbors.take(8).forEach { neighbor ->
                                            InspectorChip(
                                                label = neighbor.title,
                                                icon = Icons.Rounded.Link,
                                                selected = false,
                                                onClick = { onOpenBacklink(neighbor.noteId) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val unlinkedMentions = remember(note.id, note.title, allNotes) {
                        if (allNotes.isEmpty() || note.title.trim().length < 3) emptyList()
                        else MoriyumiKnowledgeEngine.findUnlinkedMentions(note, allNotes)
                    }
                    if (unlinkedMentions.isNotEmpty()) {
                        InspectorSection(title = "إشارات غير مرتبطة (${unlinkedMentions.size})") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                unlinkedMentions.take(5).forEach { match ->
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = c.surfaceElevated.copy(alpha = 0.65f),
                                        border = BorderStroke(1.dp, c.border),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f).clickable { onOpenBacklink(match.sourceNote.id) }) {
                                                Text(
                                                    text = deriveDisplayTitle(match.sourceNote.title, match.sourceNote.content),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.foreground,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = match.snippet,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = c.muted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            VaelithIconPill(
                                                icon = Icons.Rounded.Link,
                                                label = "ربط",
                                                active = true,
                                                onClick = { onLinkUnlinkedMention(match.sourceNote.id, note.title.trim()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (tags.isNotEmpty()) {
                        InspectorSection(title = "الوسوم المخصصة (${note.tagIds.size})") {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                tags.forEach { tag ->
                                    val selected = tag.id in note.tagIds
                                    InspectorChip(
                                        label = "#${tag.name}",
                                        icon = Icons.Rounded.Tag,
                                        selected = selected,
                                        onClick = { onToggleTag(tag.id) },
                                    )
                                }
                            }
                        }
                    }

                    InspectorSection(title = "التذكير") {
                        val rem = note.reminderAtMs
                        if (rem != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surfaceTint,
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    val repeatSuffix = if (note.reminderRepeat != ReminderRepeat.NONE) {
                                        " · ${note.reminderRepeat.labelAr}"
                                    } else {
                                        ""
                                    }
                                    Text("${formatDateTimeAr(rem)}$repeatSuffix", style = MaterialTheme.typography.labelSmall, color = c.primary)
                                    IconButton(
                                        onClick = { onSetReminder(null, ReminderRepeat.NONE) },
                                        modifier = Modifier.size(22.dp),
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = "إلغاء التذكير", tint = c.muted, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                InspectorChip(
                                    label = "+1 ساعة",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetReminder(System.currentTimeMillis() + 3_600_000L, ReminderRepeat.NONE) },
                                )
                                InspectorChip(
                                    label = "غداً",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetReminder(System.currentTimeMillis() + 86_400_000L, ReminderRepeat.NONE) },
                                )
                                InspectorChip(
                                    label = "يومي",
                                    icon = Icons.Rounded.HourglassTop,
                                    selected = false,
                                    onClick = { onSetReminder(System.currentTimeMillis() + 86_400_000L, ReminderRepeat.DAILY) },
                                )
                            }
                        }
                    }

                    InspectorSection(title = "الموقع الكوني (الكوكب / الدولة)") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DefaultSolarSystem.PLANETS.forEach { planet ->
                                val selected = note.planetId == planet.id || (note.planetId.isBlank() && planet.id == DefaultSolarSystem.EARTH_ID)
                                InspectorChip(
                                    label = planet.nameAr,
                                    icon = Icons.Rounded.Public,
                                    accentColor = parseHexColor(planet.accentColorHex, c.primary),
                                    selected = selected,
                                    onClick = { onSelectPlanetAndCountry(planet.id, if (planet.id == DefaultSolarSystem.EARTH_ID) note.countryCode else null) },
                                )
                            }
                        }
                        if (note.planetId.isBlank() || note.planetId == DefaultSolarSystem.EARTH_ID) {
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                WorldCountryDirectory.COUNTRIES.take(10).forEach { country ->
                                    val selected = note.countryCode.equals(country.code, ignoreCase = true)
                                    InspectorChip(
                                        label = country.nameAr,
                                        icon = Icons.Rounded.Public,
                                        selected = selected,
                                        onClick = {
                                            onSelectPlanetAndCountry(
                                                DefaultSolarSystem.EARTH_ID,
                                                if (selected) null else country.code,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // 10. Export Actions
                if (!isContentBlocked) {
                    InspectorSection(title = "تصدير الملاحظة") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val defaultBase = com.moryjin.vaelith.desktop.storage.sanitizeWindowsPathSegment(
                                raw = deriveDisplayTitle(note.title, note.content),
                                fallback = "note_${note.id.take(8)}",
                            ).take(40)
                            VaelithIconPill(
                                icon = Icons.Rounded.Download,
                                label = "Markdown",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    uiScope.launch {
                                        val picked = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickSaveFile(
                                                title = "تصدير بصيغة Markdown",
                                                defaultFileName = "$defaultBase.md",
                                                allowedExtensions = listOf("md"),
                                            )
                                        }
                                        if (picked != null) onExportMarkdown(picked)
                                    }
                                },
                            )
                            VaelithIconPill(
                                icon = Icons.Rounded.Description,
                                label = "Word",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    uiScope.launch {
                                        val picked = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickSaveFile(
                                                title = "تصدير بصيغة Word (.docx)",
                                                defaultFileName = "$defaultBase.docx",
                                                allowedExtensions = listOf("docx"),
                                            )
                                        }
                                        if (picked != null) onExportDocx(picked)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentRowCard(
    attachment: NoteAttachment,
    available: Boolean,
    onPlayAudio: () -> Unit,
    onOpenExternal: () -> Unit,
    onRelink: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val borderColor = if (available) c.border else c.error.copy(alpha = 0.55f)
    val bgColor = if (available) c.surfaceElevated.copy(alpha = 0.72f) else c.error.copy(alpha = 0.08f)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (available) attachmentIcon(attachment.type) else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (available) c.primary else c.error,
                    modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = attachment.name.ifBlank { "مرفق" },
                        style = MaterialTheme.typography.labelMedium,
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatFileSize(attachment.sizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(24.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "حذف المرفق",
                        tint = c.muted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }

            if (!available) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = c.error.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "ملف غير متوفر محلياً",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.error,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    VaelithIconPill(
                        icon = Icons.Rounded.Link,
                        label = "إعادة ربط",
                        active = true,
                        onClick = onRelink,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (attachment.type == AttachmentType.AUDIO) {
                        VaelithIconPill(
                            icon = Icons.Rounded.PlayArrow,
                            label = "تشغيل",
                            active = true,
                            onClick = onPlayAudio,
                        )
                    } else {
                        VaelithIconPill(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            label = "فتح",
                            onClick = onOpenExternal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorSection(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = c.muted,
            )
            trailingAction?.invoke()
        }
        content()
    }
}

@Composable
private fun InspectorChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
) {
    val c = VaelithDesktopTheme.colors
    val tint = accentColor ?: if (selected) c.primary else c.muted
    val bg = if (selected) c.surfaceTint else c.surfaceElevated.copy(alpha = 0.65f)
    val border = if (selected) c.primary.copy(alpha = 0.6f) else c.border

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) c.foreground else c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
