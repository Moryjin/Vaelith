package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.NoteSummary
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookCompilerDialog(
    visible: Boolean,
    folders: List<FolderItem>,
    summaries: List<NoteSummary>,
    initialFolderId: String? = null,
    onDismiss: () -> Unit,
    onCompile: (folderId: String, bookTitle: String, authorName: String) -> Unit,
) {
    if (!visible) return

    val c = VaelithDesktopTheme.colors
    var selectedFolderId by remember(folders, initialFolderId) {
        mutableStateOf(
            initialFolderId?.takeIf { id -> folders.any { it.id == id } }
                ?: folders.firstOrNull()?.id,
        )
    }
    val selectedFolder = folders.firstOrNull { it.id == selectedFolderId }
    var bookTitle by remember(selectedFolderId) {
        mutableStateOf(selectedFolder?.name ?: "مخطوطة فاليث")
    }
    var authorName by remember { mutableStateOf("") }

    val chapters = remember(summaries, selectedFolderId) {
        if (selectedFolderId == null) {
            emptyList()
        } else {
            val nowMs = System.currentTimeMillis()
            summaries
                .filter {
                    !it.isSecretLocked &&
                        (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                        it.folderId == selectedFolderId
                }
                .sortedBy { it.createdAtMs }
        }
    }
    val totalWords = remember(chapters) { chapters.sumOf { it.cachedWordCount } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .width(560.dp)
                .heightIn(max = 640.dp)
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(0.dp),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = "مُجمّع الكتب والمخطوطات",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.foreground,
                        )
                        Text(
                            text = "ادمج فصول مجلد كامل في كتاب واحد منسّق مع فهرس تلقائي",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = c.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = c.border)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (folders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "أنشئ مجلداً وأضف إليه فصولك أولاً لتتمكن من تجميع كتاب.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.muted,
                        )
                    }
                } else {
                    Text(
                        text = "اختر مجلد الفصول",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.muted,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        folders.forEach { folder ->
                            val isSelected = folder.id == selectedFolderId
                            val folderColor = parseHexColor(folder.colorHex, c.primary)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) c.surfaceTint else c.surface,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) c.primary else c.border,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedFolderId = folder.id },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = folderColor,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) c.foreground else c.muted,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = bookTitle,
                            onValueChange = { bookTitle = it },
                            singleLine = true,
                            label = { Text("عنوان الكتاب") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.primary,
                                unfocusedBorderColor = c.border,
                                focusedTextColor = c.foreground,
                                unfocusedTextColor = c.foreground,
                                focusedLabelColor = c.primary,
                                unfocusedLabelColor = c.muted,
                                cursorColor = c.primary,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = authorName,
                            onValueChange = { authorName = it },
                            singleLine = true,
                            label = { Text("اسم المؤلف (اختياري)") },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.primary,
                                unfocusedBorderColor = c.border,
                                focusedTextColor = c.foreground,
                                unfocusedTextColor = c.foreground,
                                focusedLabelColor = c.primary,
                                unfocusedLabelColor = c.muted,
                                cursorColor = c.primary,
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Chapter preview
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "الفصول المشمولة (${chapters.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.foreground,
                                )
                                Text(
                                    text = "$totalWords كلمة إجمالية",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primary,
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            if (chapters.isEmpty()) {
                                Text(
                                    text = "لا توجد ملاحظات غير سرّية داخل هذا المجلد.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 170.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    itemsIndexed(chapters, key = { _, s -> s.id }) { idx, chapter ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "${idx + 1}. ${deriveDisplayTitle(chapter.title, chapter.excerpt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = c.foreground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "${chapter.cachedWordCount} كلمة",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.muted,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        VaelithPrimaryButton(
                            text = "تجميع الكتاب الآن",
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            enabled = selectedFolderId != null && chapters.isNotEmpty() && bookTitle.isNotBlank(),
                            onClick = {
                                val fid = selectedFolderId ?: return@VaelithPrimaryButton
                                onCompile(fid, bookTitle.trim(), authorName.trim())
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}
