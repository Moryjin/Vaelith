package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierDotBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierEmptyState
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.StaggeredReveal
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.launch

@Composable
fun FoldersAndTagsScreen(
    vm: MoriyumiViewModel,
    onBack: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val ctx = LocalContext.current
    val folderScope = rememberCoroutineScope()
    val folders by vm.folders.collectAsState()
    val tags by vm.tags.collectAsState()
    val summaries by vm.activeSummaries.collectAsState()
    val folderCounts = remember(summaries) { summaries.groupingBy { it.folderId }.eachCount() }
    var newFolderName by remember { mutableStateOf("") }
    var newTagName by remember { mutableStateOf("") }
    val paletteSwatches = listOf("#F2B84B", "#A882FF", "#5CD6C0", "#E87A90", "#63A4FF")
    var chosenColor by remember { mutableStateOf(paletteSwatches.first()) }

    var pendingDeleteFolder by remember { mutableStateOf<com.moryjin.moriyumi.core.model.FolderItem?>(null) }
    var pendingDeleteTag by remember { mutableStateOf<com.moryjin.moriyumi.core.model.TagItem?>(null) }
    Column(modifier = Modifier.fillMaxSize()) {
        AtelierTopBar(title = tr("المجلدات والوسوم"), subtitle = trf("%1\$s مجلد · %2\$s وسم", folders.size, tags.size), onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AtelierCard {
                    Text(tr("إضافة مجلد جديد"), style = MaterialTheme.typography.titleSmall, color = c.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        paletteSwatches.forEach { hex ->
                            Surface(
                                shape = CircleShape,
                                color = parseHexColor(hex, c.primary),
                                border = BorderStroke(2.dp, if (chosenColor == hex) c.foreground else Color.Transparent),
                                modifier = Modifier.size(28.dp).clip(CircleShape).clickable { chosenColor = hex },
                            ) {}
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newFolderName,
                            onValueChange = { newFolderName = it },
                            label = { Text(tr("اسم المجلد")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { vm.createFolder(newFolderName, chosenColor); newFolderName = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        ) { Text(tr("إضافة")) }
                    }
                }
            }
            items(folders, key = { it.id }) { f ->
                val countInFolder = folderCounts[f.id] ?: 0
                AtelierCard(contentPadding = PaddingValues(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = parseHexColor(f.colorHex, c.primary))
                            Column {
                                Text(f.name, style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                Text(trf("%1\$s فصل/ملاحظة", countInFolder), style = MaterialTheme.typography.labelSmall, color = c.muted)
                            }
                        }
                        if (countInFolder > 0) {
                            TextButton(
                                onClick = {
                                    folderScope.launch {
                                        val createdId = vm.compileFolderIntoBookNote(f.id, f.name)
                                        val msg = if (createdId.isNotBlank()) {
                                            trf("تم تجميع «%1\$s» ككتاب منسّق في ملاحظاتك!", f.name)
                                        } else {
                                            tr("لا توجد ملاحظات متاحة للتجميع في هذا المجلد")
                                        }
                                        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                            ) { Text(tr("تجميع ككتاب"), color = c.primary, style = MaterialTheme.typography.labelSmall) }
                        }
                        IconButton(onClick = { pendingDeleteFolder = f }) {
                            Icon(Icons.Rounded.Delete, contentDescription = tr("حذف"), tint = c.error)
                        }
                    }
                }
            }
            item {
                AtelierCard {
                    Text(tr("إضافة وسم جديد"), style = MaterialTheme.typography.titleSmall, color = c.secondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTagName,
                            onValueChange = { newTagName = it },
                            label = { Text(tr("اسم الوسم")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { vm.createTag(newTagName, chosenColor); newTagName = "" },
                            colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                        ) { Text(tr("إضافة")) }
                    }
                }
            }
            items(tags, key = { it.id }) { t ->
                val tagUseCount = remember(summaries, t.id, t.name) {
                    summaries.count { !it.isSecretLocked && (t.id in it.tagIds || it.cachedInlineTags.any { inline -> inline.equals(t.name, ignoreCase = true) }) }
                }
                AtelierCard(contentPadding = PaddingValues(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AtelierChip(label = "#${t.name}", containerColor = c.secondarySoft, contentColor = c.secondary)
                            Text(trf("%1\$s فصل/ملاحظة", tagUseCount), style = MaterialTheme.typography.labelSmall, color = c.muted)
                        }
                        IconButton(onClick = { pendingDeleteTag = t }) {
                            Icon(Icons.Rounded.Delete, contentDescription = tr("حذف الوسم"), tint = c.error)
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(64.dp)) }
        }
    }
    val folderToDelete = pendingDeleteFolder
    if (folderToDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteFolder = null },
            containerColor = c.surface,
            title = { Text(tr("حذف المجلد"), color = c.foreground) },
            text = { Text(folderToDelete.name, color = c.muted) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteFolder(folderToDelete.id)
                        pendingDeleteFolder = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                ) { Text(tr("حذف")) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDeleteFolder = null }) {
                    Text(tr("إلغاء"), color = c.muted)
                }
            },
        )
    }
    val tagToDelete = pendingDeleteTag
    if (tagToDelete != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteTag = null },
            containerColor = c.surface,
            title = { Text(tr("حذف الوسم"), color = c.foreground) },
            text = { Text("#${tagToDelete.name}", color = c.muted) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteTag(tagToDelete.id)
                        pendingDeleteTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                ) { Text(tr("حذف")) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDeleteTag = null }) {
                    Text(tr("إلغاء"), color = c.muted)
                }
            },
        )
    }
}

@Composable
fun TrashScreen(
    vm: MoriyumiViewModel,
    onBack: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val trashed by vm.trashedNotes.collectAsState()
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }
    var pendingDeleteNote by remember { mutableStateOf<com.moryjin.moriyumi.core.model.NoteItem?>(null) }

    var pendingDeleteFolder by remember { mutableStateOf<com.moryjin.moriyumi.core.model.FolderItem?>(null) }
    var pendingDeleteTag by remember { mutableStateOf<com.moryjin.moriyumi.core.model.TagItem?>(null) }
    Column(modifier = Modifier.fillMaxSize()) {
        AtelierTopBar(
            title = tr("سلة المحذوفات"),
            subtitle = trf("%1\$s ملاحظة محذوفة", trashed.size),
            onBack = onBack,
            actions = {
                if (trashed.isNotEmpty()) {
                    OutlinedButton(onClick = { showEmptyTrashConfirm = true }, border = BorderStroke(1.dp, c.error)) {
                        Text(tr("إفراغ السلة"), color = c.error, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        )
        if (showEmptyTrashConfirm) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showEmptyTrashConfirm = false },
                containerColor = c.surface,
                title = { Text(tr("إفراغ سلة المحذوفات؟"), color = c.foreground) },
                text = { Text(tr("سيتم حذف جميع الملاحظات الموجودة في السلة نهائياً ولا يمكن التراجع."), color = c.muted) },
                confirmButton = {
                    Button(
                        onClick = {
                            vm.emptyTrash()
                            showEmptyTrashConfirm = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                    ) { Text(tr("إفراغ السلة")) }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showEmptyTrashConfirm = false }) {
                        Text(tr("إلغاء"), color = c.muted)
                    }
                },
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (trashed.isEmpty()) {
                item { AtelierEmptyState(tr("سلة المحذوفات فارغة"), tr("الملاحظات التي تحذفها تظهر هنا لإمكانية استعادتها لاحقاً.")) }
            } else {
                items(trashed, key = { it.id }) { note ->
                    AtelierCard {
                        Text(
                            text = if (note.isSecretLocked) tr("ملاحظة سرّية") else note.title.ifBlank { tr("ملاحظة بدون عنوان") },
                            style = MaterialTheme.typography.titleMedium,
                            color = c.foreground,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.restoreFromTrash(note) }, border = BorderStroke(1.dp, c.primary), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("استعادة"), color = c.primary)
                            }
                            OutlinedButton(onClick = { pendingDeleteNote = note }, border = BorderStroke(1.dp, c.error), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = c.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(tr("حذف نهائي"), color = c.error)
                            }
                        }
                    }
                }
            }
        }
    }
    val noteToPurge = pendingDeleteNote
    if (noteToPurge != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDeleteNote = null },
            containerColor = c.surface,
            title = { Text(tr("حذف نهائي"), color = c.foreground) },
            text = {
                Text(
                    text = if (noteToPurge.isSecretLocked) tr("ملاحظة سرّية") else noteToPurge.title.ifBlank { tr("ملاحظة بدون عنوان") },
                    color = c.muted,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteForever(noteToPurge.id)
                        pendingDeleteNote = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                ) { Text(tr("حذف نهائي")) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDeleteNote = null }) {
                    Text(tr("إلغاء"), color = c.muted)
                }
            },
        )
    }
}

