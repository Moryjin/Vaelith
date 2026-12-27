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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.TagItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.state.DesktopStudio
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import kotlinx.coroutines.launch
import java.util.UUID

private val FOLDER_TAG_PALETTE = listOf("#A78BFA", "#38BDF8", "#5AD9A8", "#F5C469", "#FB7185", "#FB923C")

private fun parseColorOrDefault(hex: String, fallback: Color): Color = runCatching {
    val clean = hex.removePrefix("#")
    Color(("FF$clean").toLong(16))
}.getOrDefault(fallback)

@Composable
fun OrganizeFoldersAndTagsStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val folders by controller.repo.folders.collectAsState()
    val tags by controller.repo.tags.collectAsState()
    val summaries by controller.repo.activeSummaries.collectAsState()
    val uiScope = rememberCoroutineScope()

    var newFolderName by remember { mutableStateOf("") }
    var newFolderColor by remember { mutableStateOf(FOLDER_TAG_PALETTE.first()) }
    var newTagName by remember { mutableStateOf("") }
    var newTagColor by remember { mutableStateOf(FOLDER_TAG_PALETTE[2]) }

    Row(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Folders Column
        VaelithGlassCard(modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.primary)
                Text("المجلدات (${folders.size})", style = MaterialTheme.typography.titleLarge, color = c.foreground)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("اسم مجلد جديد...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                VaelithPrimaryButton(
                    text = "إضافة",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        val trimmed = newFolderName.trim()
                        if (trimmed.isNotEmpty()) {
                            newFolderName = ""
                            uiScope.launch {
                                controller.repo.upsertFolder(
                                    FolderItem(id = UUID.randomUUID().toString(), name = trimmed, colorHex = newFolderColor),
                                )
                            }
                        }
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FOLDER_TAG_PALETTE.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(parseColorOrDefault(hex, c.primary))
                            .clickable { newFolderColor = hex }
                            .padding(2.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(folders, key = { it.id }) { folder ->
                    val noteCount = summaries.count { it.folderId == folder.id }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            controller.setFolderFilter(folder.id)
                            controller.tabs.openStudio(DesktopStudio.NOTES)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(parseColorOrDefault(folder.colorHex, c.primary)))
                                Column {
                                    Text(folder.name, style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                    Text("$noteCount ملاحظة", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                            VaelithIconPill(
                                icon = Icons.Rounded.DeleteForever,
                                contentDescription = "حذف المجلد",
                                onClick = { uiScope.launch { controller.deleteFolder(folder.id) } },
                            )
                        }
                    }
                }
            }
        }

        // Tags Column
        VaelithGlassCard(modifier = Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.LocalOffer, contentDescription = null, tint = c.success)
                Text("الوسوم (${tags.size})", style = MaterialTheme.typography.titleLarge, color = c.foreground)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newTagName,
                    onValueChange = { newTagName = it },
                    placeholder = { Text("اسم وسم جديد...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                VaelithPrimaryButton(
                    text = "إضافة",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        val trimmed = newTagName.trim().removePrefix("#")
                        if (trimmed.isNotEmpty()) {
                            newTagName = ""
                            uiScope.launch {
                                controller.repo.upsertTag(
                                    TagItem(id = UUID.randomUUID().toString(), name = trimmed, colorHex = newTagColor),
                                )
                            }
                        }
                    },
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FOLDER_TAG_PALETTE.forEach { hex ->
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(parseColorOrDefault(hex, c.success))
                            .clickable { newTagColor = hex },
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                items(tags, key = { it.id }) { tag ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceElevated,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth().clickable {
                            controller.setTagFilter(tag.id)
                            controller.tabs.openStudio(DesktopStudio.NOTES)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(parseColorOrDefault(tag.colorHex, c.success)))
                                Text("#${tag.name}", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                            }
                            VaelithIconPill(
                                icon = Icons.Rounded.DeleteForever,
                                contentDescription = "حذف الوسم",
                                onClick = { uiScope.launch { controller.deleteTag(tag.id) } },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrashStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val trashed by controller.repo.trashedNotes.collectAsState()
    val uiScope = rememberCoroutineScope()
    var showConfirmEmptyTrash by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("سلة المحذوفات (${trashed.size})", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                    Text("يمكنك استعادة أي ملاحظة محذوفة أو مسحها نهائياً من قاعدة البيانات المشفّرة", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                if (trashed.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.error.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, c.error.copy(alpha = 0.45f)),
                        modifier = Modifier.clickable {
                            showConfirmEmptyTrash = true
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = c.error, modifier = Modifier.size(18.dp))
                            Text("إفراغ السلة نهائياً", style = MaterialTheme.typography.labelLarge, color = c.error)
                        }
                    }
                }
            }
        }

        VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            if (trashed.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("سلة المحذوفات فارغة تماماً", style = MaterialTheme.typography.bodyLarge, color = c.muted)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(trashed, key = { it.id }) { note ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val isCapsuleSealed = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()
                                    Text(
                                        text = when {
                                            note.isSecretLocked -> "ملاحظة سرّية"
                                            isCapsuleSealed -> "كبسولة زمنية مغلقة"
                                            else -> deriveDisplayTitle(note.title, note.content)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.foreground,
                                    )
                                    Text(
                                        text = when {
                                            note.isSecretLocked -> "مشفّر"
                                            isCapsuleSealed -> "كبسولة مختومة"
                                            else -> "${note.wordCount} كلمة"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.muted,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    VaelithIconPill(
                                        icon = Icons.Rounded.RestoreFromTrash,
                                        contentDescription = "استعادة",
                                        active = true,
                                        onClick = {
                                            uiScope.launch {
                                                controller.repo.restoreFromTrash(note.id)
                                                controller.postStatusMessage("تمت استعادة الملاحظة")
                                            }
                                        },
                                    )
                                    VaelithIconPill(
                                        icon = Icons.Rounded.DeleteForever,
                                        contentDescription = "حذف نهائي",
                                        onClick = {
                                            uiScope.launch {
                                                controller.repo.deleteNoteForever(note.id)
                                                controller.postStatusMessage("تم حذف الملاحظة نهائياً")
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
    }

    if (showConfirmEmptyTrash) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showConfirmEmptyTrash = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            VaelithGlassCard(
                modifier = Modifier.padding(20.dp).fillMaxWidth(0.45f),
                containerColor = c.surfaceElevated,
                contentPadding = PaddingValues(20.dp),
            ) {
                Text("تأكيد إفراغ سلة المحذوفات", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "سيتم حذف ${trashed.size} ملاحظة نهائياً من قاعدة البيانات المشفّرة ولا يمكن التراجع عن هذا الإجراء.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.muted,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { showConfirmEmptyTrash = false },
                    ) {
                        Text("إلغاء", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.error.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, c.error),
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                            showConfirmEmptyTrash = false
                            uiScope.launch {
                                controller.repo.emptyTrash()
                                controller.postStatusMessage("تم إفراغ سلة المحذوفات نهائياً")
                            }
                        },
                    ) {
                        Text("إفراغ نهائي", style = MaterialTheme.typography.labelLarge, color = c.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                }
            }
        }
    }
}
