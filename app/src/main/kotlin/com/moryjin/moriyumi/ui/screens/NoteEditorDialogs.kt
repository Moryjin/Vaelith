package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.KnowledgeGraphData
import com.moryjin.moriyumi.core.data.OutlineHeading
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.NoteSnapshot
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun EditorDeleteConfirmDialog(
    displayTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(tr("تأكيد حذف الملاحظة"), color = c.foreground) },
        text = {
            Text(
                text = trf("هل تريد نقل «%1\$s» إلى سلة المحذوفات؟ يمكنك استعادتها من السلة في أي وقت.", displayTitle),
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
            ) { Text(tr("حذف")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("إلغاء"), color = c.muted) }
        },
    )
}

@Composable
internal fun EditorRenameDialog(
    renameDraft: String,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(tr("تسمية الملاحظة في الخزنة"), color = c.foreground) },
        text = {
            OutlinedTextField(
                value = renameDraft,
                onValueChange = onDraftChange,
                label = { Text(tr("اسم الملاحظة (لا يظهر داخل النص)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) { Text(tr("حفظ")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("إلغاء"), color = c.muted) }
        },
    )
}

@Composable
internal fun EditorAudioPermissionRationaleDialog(
    onGrant: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text(tr("إذن الميكروفون للتسجيل المحلي"), color = c.foreground) },
        text = {
            Text(
                tr("يستخدم فاليث الميكروفون حصراً عند ضغطك على زر التسجيل لحفظ ملاحظة صوتية داخل التخزين الخاص على جهازك فقط. لا يملك التطبيق إذن إنترنت ولا يرسل أي صوت لأي خادم."),
                color = c.muted,
            )
        },
        confirmButton = {
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
            ) { Text(tr("متابعة ومنح الإذن")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("ليس الآن"), color = c.muted)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorOutlineSheet(
    outline: List<OutlineHeading>,
    onSelectHeading: (OutlineHeading) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.sheetSurface, scrimColor = c.sheetScrim) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(trf("فهرس العناوين (%1\$s)", outline.size), style = MaterialTheme.typography.titleLarge, color = c.foreground)
            if (outline.isEmpty()) {
                Text(tr("أضف عناوين باستخدام # أو ## أو ### لتظهر هنا كفهرس قفز فوري."), style = MaterialTheme.typography.bodySmall, color = c.muted)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(outline) { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.background.copy(alpha = 0.6f))
                                .clickable { onSelectHeading(h) }
                                .padding(start = ((h.level - 1) * 14 + 12).dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("H${h.level}", style = MaterialTheme.typography.labelSmall, color = c.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(h.text, style = MaterialTheme.typography.bodyMedium, color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorLocalGraphSheet(
    noteId: String,
    vm: MoriyumiViewModel,
    onDoubleTapTarget: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var localGraph by remember(noteId) { mutableStateOf<KnowledgeGraphData?>(null) }
    LaunchedEffect(noteId) {
        localGraph = vm.buildLocalGraphForNote(noteId)
    }
    val graph = localGraph
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.sheetSurface, scrimColor = c.sheetScrim) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(tr("الشبكة الموضعية لهذه الملاحظة"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
            Text(trf("%1\$s عقدة متصلة · انقر مرتين على أي عقدة لفتحها", graph?.nodes?.size ?: 0), style = MaterialTheme.typography.bodySmall, color = c.muted)
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier.fillMaxWidth().height(310.dp).clip(RoundedCornerShape(20.dp)).background(c.background),
            ) {
                if (graph != null) {
                    InteractivePhysicsGraphCanvas(
                        graphData = graph,
                        selectedNodeId = noteId,
                        onSelectNode = {},
                        onDoubleTapNode = { targetId ->
                            if (targetId != noteId) {
                                onDoubleTapTarget(targetId)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorSnapshotsSheet(
    snapshots: List<NoteSnapshot>,
    currentContent: String = "",
    onSaveSnapshotNow: () -> Unit,
    onRestoreSnapshot: (NoteSnapshot) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    var diffingSnapshot by remember { mutableStateOf<NoteSnapshot?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.sheetSurface, scrimColor = c.sheetScrim) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(trf("سجل النسخ المحلية (%1\$s)", snapshots.size), style = MaterialTheme.typography.titleLarge, color = c.foreground)
                Button(
                    onClick = onSaveSnapshotNow,
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("حفظ لقطة")) }
            }
            if (snapshots.isEmpty()) {
                Text(tr("تُحفظ النسخ تلقائياً عند مغادرة الملاحظة أو الضغط على «لقطة»."), style = MaterialTheme.typography.bodySmall, color = c.muted)
            } else {
                snapshots.forEach { snap ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.background.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fmt.format(Date(snap.savedAtMs)), style = MaterialTheme.typography.labelMedium, color = c.primary)
                                Text(snap.content.replace("\n", " ").take(70), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { diffingSnapshot = snap },
                                    border = BorderStroke(1.dp, c.secondary),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                ) { Text(tr("فارق"), style = MaterialTheme.typography.labelSmall, color = c.secondary) }
                                OutlinedButton(
                                    onClick = { onRestoreSnapshot(snap) },
                                    border = BorderStroke(1.dp, c.primary),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) { Text(tr("استعادة"), style = MaterialTheme.typography.labelSmall, color = c.primary) }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    val snapToDiff = diffingSnapshot
    if (snapToDiff != null) {
        SnapshotVisualDiffDialog(
            snapshot = snapToDiff,
            currentContent = currentContent,
            onRestore = {
                diffingSnapshot = null
                onRestoreSnapshot(snapToDiff)
            },
            onDismiss = { diffingSnapshot = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorFolderPickerSheet(
    folders: List<FolderItem>,
    selectedFolderId: String?,
    onSelectFolder: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.sheetSurface, scrimColor = c.sheetScrim) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(tr("اختر مجلد الملاحظة"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selectedFolderId == null) c.surfaceTint else c.background,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                    onSelectFolder(null)
                },
            ) {
                Text(tr("بدون مجلد"), style = MaterialTheme.typography.bodyMedium, color = c.foreground, modifier = Modifier.padding(12.dp))
            }
            folders.forEach { f ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selectedFolderId == f.id) c.surfaceTint else c.background,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable {
                        onSelectFolder(f.id)
                    },
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = parseHexColor(f.colorHex, c.primary))
                        Text(f.name, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditorExportSheet(
    safeBaseName: String,
    hasTreeId: Boolean,
    showTreeAction: Boolean,
    onExportPdf: (String) -> Unit,
    onExportDocx: (String) -> Unit,
    onExportTxt: (String) -> Unit,
    onExportMd: (String) -> Unit,
    onOpenBookCompiler: () -> Unit = {},
    onTreeAction: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.sheetSurface, scrimColor = c.sheetScrim) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(tr("استخراج وتصدير الملاحظة"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
            Text(tr("اختر الصيغة لحفظ الملف مباشرة على جهازك أو في Google Drive:"), style = MaterialTheme.typography.bodySmall, color = c.muted)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onExportPdf("$safeBaseName.pdf") },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("PDF عربي"))
                }
                Button(
                    onClick = { onExportDocx("$safeBaseName.docx") },
                    colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.background),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Word (.docx)")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onExportTxt("$safeBaseName.txt") },
                    border = BorderStroke(1.dp, c.primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(tr("ملف نصي (.txt)"), color = c.primary)
                }
                OutlinedButton(
                    onClick = { onExportMd("$safeBaseName.md") },
                    border = BorderStroke(1.dp, c.border),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Markdown (.md)", color = c.foreground)
                }
            }

            HorizontalDivider(color = c.border)

            OutlinedButton(
                onClick = onOpenBookCompiler,
                border = BorderStroke(1.dp, c.primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("تجميع فصول المجلد ككتاب كامل (PDF / Word)"), color = c.primary)
            }

            if (showTreeAction) {
                OutlinedButton(
                    onClick = onTreeAction,
                    border = BorderStroke(1.dp, c.secondary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Park, contentDescription = null, tint = c.secondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (!hasTreeId) tr("تحويل إلى بذرة في غابة الأفكار") else tr("تفريع غصن فكرة جديد من هذه الملاحظة"),
                        color = c.secondary,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
