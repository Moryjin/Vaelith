package com.moryjin.moriyumi.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.core.data.ArabicDialogueHelper
import com.moryjin.moriyumi.core.data.ArabicHarakatHelper
import com.moryjin.moriyumi.core.data.ArabicPoetryFormatter
import com.moryjin.moriyumi.core.data.SmartListEngine
import com.moryjin.moriyumi.core.data.VaelithNotePackageEngine
import com.moryjin.moriyumi.core.data.WordListStyle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * VÆLITH 1.2 «NEON» — Modular Editor 2.0 Power Sheet (`W1.8` + `W2.4` + `W4.1`).
 *
 * Isolated in its own file to keep `NoteEditorScreen` lean and prevent DEX register overflow:
 * - Word-style numbering & bullets (Western, Arabic, Roman I/i, Abjad, Geometric, Custom Emoji)
 * - Arabic Harakat quick insertion + 1-tap Harakat stripper
 * - Arabic dialogue (`—`, `« »`) & Classical Two-Column Poetry template + live preview
 * - `.vaelith` portable note package sharing (optional local encryption) via confined FileProvider
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorNeonPowerSheet(
    currentNote: NoteItem?,
    currentText: String,
    hapticsPreset: VaelithHapticsPreset,
    onInsertSnippet: (String) -> Unit,
    onReplaceWholeText: (String) -> Unit,
    onOpenSoundscapes: () -> Unit,
    onDismiss: () -> Unit,
    onPrepareShare: () -> Unit = {},
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val view = LocalView.current

    var customEmoji by remember { mutableStateOf("✨") }
    var packagePassphrase by remember { mutableStateOf("") }
    val poetryVerses = remember(currentText) { ArabicPoetryFormatter.parseVerses(currentText) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheetSurface,
        scrimColor = c.sheetScrim,
        contentColor = c.foreground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary)
                    Text(
                        text = tr("أدوات التنسيق والكتابة"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.foreground,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                }
            }

            // Quick jump to Dedicated Soundscape Hub
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        VaelithHaptics.tick(view, hapticsPreset)
                        onDismiss()
                        onOpenSoundscapes()
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = c.primary)
                    Text(
                        text = tr("فتح أصوات التركيز والمزاج"),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = c.primary,
                    )
                }
            }

            // 1. Word-Style Lists (Roman, Arabic, Western, Emoji)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, tint = c.secondary, modifier = Modifier.size(18.dp))
                Text(tr("القوائم والترقيم"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                WordListStyle.entries.forEach { style ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                VaelithHaptics.tick(view, hapticsPreset)
                                val prefix = SmartListEngine.formatPrefix(style, 1, customEmoji)
                                onInsertSnippet("\n$prefix")
                                onDismiss()
                            },
                    ) {
                        Text(
                            text = tr(style.labelAr),
                            style = MaterialTheme.typography.labelMedium,
                            color = c.foreground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // 2. Arabic Harakat, Dialogue & Classical Two-Column Poetry
            Text(tr("التشكيل والحوار والشعر العربي بشطرين"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                ArabicHarakatHelper.QUICK_HARAKAT.forEach { (name, mark) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surfaceTint.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                VaelithHaptics.tick(view, hapticsPreset)
                                onInsertSnippet(mark)
                            },
                    ) {
                        Text(
                            text = "${tr(name)} (ـ$mark)",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.foreground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.error.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.error.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.confirm(view, hapticsPreset)
                            onReplaceWholeText(ArabicHarakatHelper.stripHarakat(currentText))
                            Toast.makeText(context, tr("تمت إزالة التشكيل من النص"), Toast.LENGTH_SHORT).show()
                        },
                ) {
                    Text(
                        text = tr("إزالة التشكيل"),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.error,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.secondary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.tick(view, hapticsPreset)
                            onInsertSnippet("\n${ArabicDialogueHelper.formatDialogueLine("")}")
                            onDismiss()
                        },
                ) {
                    Text(
                        text = tr("حوار (—)"),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.secondary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.tick(view, hapticsPreset)
                            onInsertSnippet(ArabicDialogueHelper.wrapGuillemets("..."))
                            onDismiss()
                        },
                ) {
                    Text(
                        text = tr("اقتباس « »"),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.secondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.primary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.tick(view, hapticsPreset)
                            onInsertSnippet("\nعلى قَدرِ أهلِ العَزمِ تأتي العَزائِمُ  ***  وتَأتي على قَدرِ الكِرامِ المَكارِمُ\n")
                            onDismiss()
                        },
                ) {
                    Text(
                        text = tr("بيت شعر بشطرين"),
                        style = MaterialTheme.typography.labelMedium,
                        color = c.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // Live Classical Two-Column Poetry Preview when verses are detected
            if (poetryVerses.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.background.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(tr("معاينة الشعر العمودي بشطرين"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                        poetryVerses.take(6).forEach { verse ->
                            androidx.compose.runtime.CompositionLocalProvider(
                                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(verse.sadr, style = MaterialTheme.typography.bodyMedium, color = c.foreground, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                    Text(verse.ajuz, style = MaterialTheme.typography.bodyMedium, color = c.foreground, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 3. Export & Share Official .vaelith Note Package
            if (currentNote != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.background.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(tr("مشاركة الملاحظة كملف فاليث"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
                        val isSecretExport = currentNote.isSecretLocked
                        OutlinedTextField(
                            value = packagePassphrase,
                            onValueChange = { packagePassphrase = it },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            label = {
                                Text(
                                    if (isSecretExport) tr("كلمة مرور لحماية النسخة (إلزامي)")
                                    else tr("كلمة مرور اختيارية لحماية الملف"),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val exportScope = rememberCoroutineScope()
                        var isExportingPackage by remember { mutableStateOf(false) }
                        Button(
                            enabled = !isExportingPackage && (!isSecretExport || packagePassphrase.trim().length >= 4),
                            onClick = {
                                VaelithHaptics.confirm(view, hapticsPreset)
                                val passSnapshot = packagePassphrase.trim().ifBlank { null }
                                if (isSecretExport && (passSnapshot == null || passSnapshot.length < 4)) {
                                    Toast.makeText(context, tr("كلمة المرور مطلوبة وتجب أن لا تقل عن 4 أحرف"), Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isExportingPackage = true
                                val exportNote = currentNote.copy(content = currentText)
                                exportScope.launch {
                                    val result = runCatching {
                                        val outFile = withContext(Dispatchers.IO) {
                                            val pkgBytes = VaelithNotePackageEngine.encodePackage(
                                                note = exportNote,
                                                passphrase = passSnapshot,
                                            )
                                            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                            val safeName = exportNote.title
                                                .replace(Regex("""[^\p{L}\p{N}_\-]+"""), "_")
                                                .trim('_')
                                                .take(36)
                                                .ifBlank { "vaelith_note" }
                                            File(exportDir, "${safeName}_${System.currentTimeMillis()}.vaelith").apply {
                                                writeBytes(pkgBytes)
                                            }
                                        }
                                        onPrepareShare()
                                        MoriyumiNoteTools.shareCacheFile(
                                            context = context,
                                            file = outFile,
                                            mimeType = "application/octet-stream",
                                            chooserTitle = tr("مشاركة ملف .vaelith"),
                                        ).getOrThrow()
                                    }
                                    isExportingPackage = false
                                    result.onFailure { err ->
                                        Toast.makeText(context, err.message ?: tr("تعذر تصدير ملف .vaelith"), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(tr("مشاركة كملف فاليث"), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
