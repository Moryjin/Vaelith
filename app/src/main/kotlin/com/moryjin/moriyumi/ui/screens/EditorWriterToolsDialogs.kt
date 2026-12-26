package com.moryjin.moriyumi.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.NoteTemplate
import com.moryjin.moriyumi.core.model.CounterUnitMode
import com.moryjin.moriyumi.core.model.WritingFontFamily
import com.moryjin.moriyumi.core.model.WritingLineSpacing
import com.moryjin.moriyumi.core.model.WritingPaperTint
import com.moryjin.moriyumi.core.model.WritingTextAlign
import com.moryjin.moriyumi.core.model.countWords
import com.moryjin.moriyumi.core.model.estimateReadingTimeMinutes
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlin.math.roundToInt

/**
 * Microsoft Word-inspired Page Appearance & Eye-Comfort Sheet inside the Note Editor:
 * - Novel Page Paper Color (Cream / Ivory / Eye-Care Sage / Classic White / Soft Obsidian / Midnight Ink)
 * - Comfortable Line Spacing (1.35x / 1.65x / 1.95x)
 * - Paragraph Alignment (Start / Center / Justify)
 * - Font Size Slider
 * - Counter Unit Preference (Words / Characters / Both)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditorPageStyleDialog(
    currentPaperTint: WritingPaperTint,
    currentLineSpacing: WritingLineSpacing,
    currentTextAlign: WritingTextAlign,
    currentFontFamily: WritingFontFamily,
    focusParagraphMode: Boolean,
    currentCounterMode: CounterUnitMode,
    currentFontSizeSp: Float,
    onSelectPaperTint: (WritingPaperTint) -> Unit,
    onSelectLineSpacing: (WritingLineSpacing) -> Unit,
    onSelectTextAlign: (WritingTextAlign) -> Unit,
    onSelectFontFamily: (WritingFontFamily) -> Unit,
    onToggleFocusParagraph: (Boolean) -> Unit,
    onSelectCounterMode: (CounterUnitMode) -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface.copy(alpha = 0.98f),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.FormatColorFill, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                Text(tr("مظهر صفحة الكتابة والرواية"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 1. Novel / Writing Page Color Swatches
                Text(tr("لون صفحة الرواية (مريح للعين)"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WritingPaperTint.entries.forEach { tint ->
                        val active = currentPaperTint == tint
                        val swatchBg = if (tint.bgHex.isBlank()) c.surface else parseHexColor(tint.bgHex, c.surface)
                        val swatchFg = if (tint.textHex.isBlank()) c.foreground else parseHexColor(tint.textHex, c.foreground)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = swatchBg,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectPaperTint(tint) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (active) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(swatchBg)
                                            .border(1.dp, swatchFg.copy(alpha = 0.45f), CircleShape),
                                    )
                                }
                                Text(
                                    text = tr(tint.labelAr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = swatchFg,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = c.border.copy(alpha = 0.5f))

                // 2. Line Spacing
                Text(tr("تباعد الأسطر"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WritingLineSpacing.entries.forEach { sp ->
                        val active = currentLineSpacing == sp
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectLineSpacing(sp) },
                        ) {
                            Text(
                                text = tr(sp.labelAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 3. Paragraph Alignment (Word-style: Right / Center / Left / Justify / Auto)
                Text(tr("محاذاة الفقرات"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    WritingTextAlign.entries.forEach { al ->
                        val active = currentTextAlign == al
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectTextAlign(al) },
                        ) {
                            Text(
                                text = tr(al.labelAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 4. Literary / Novel Font Family Selector
                Text(tr("نوع خط الكتابة"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WritingFontFamily.entries.forEach { ff ->
                        val active = currentFontFamily == ff
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectFontFamily(ff) },
                        ) {
                            Text(
                                text = tr(ff.labelAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 5. iA Writer Paragraph Focus Mode Switch
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("وضع تركيز الفقرة النشطة"), style = MaterialTheme.typography.labelLarge, color = c.foreground)
                        Text(tr("يُخفت الفقرات المحيطة لإبراز ما تكتبه حالياً فقط"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                    }
                    Switch(
                        checked = focusParagraphMode,
                        onCheckedChange = onToggleFocusParagraph,
                        colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                    )
                }

                // 6. Counter Unit Preference (Words vs Characters vs Both)
                Text(tr("وحدة عدّاد الكتابة والشجرة"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CounterUnitMode.entries.forEach { cm ->
                        val active = currentCounterMode == cm
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.surfaceTint.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectCounterMode(cm) },
                        ) {
                            Text(
                                text = tr(cm.labelAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 5. Font Size Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("حجم الخط"), style = MaterialTheme.typography.labelLarge, color = c.muted)
                    Text("${currentFontSizeSp.roundToInt()} sp", style = MaterialTheme.typography.labelLarge, color = c.primary, fontWeight = FontWeight.Bold)
                }
                Slider(
                    value = currentFontSizeSp,
                    onValueChange = onChangeFontSize,
                    valueRange = 13f..28f,
                    colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("تم"), color = c.primary, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * Microsoft Word-style Detailed Document Statistics Dialog (Words, Characters with/without spaces,
 * Paragraphs, Lines, and Estimated Reading Time).
 */
@Composable
internal fun WordStyleDocumentStatsDialog(
    text: String,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val stats = remember(text) {
        val trimmed = text.trim()
        val words = countWords(trimmed)
        val charsWithSpaces = trimmed.length
        val charsNoSpaces = trimmed.count { !it.isWhitespace() }
        val paragraphs = if (trimmed.isEmpty()) 0 else trimmed.split(Regex("""\n\s*\n""")).count { it.isNotBlank() }
        val lines = if (trimmed.isEmpty()) 0 else trimmed.lineSequence().count { it.isNotBlank() }
        val readingMins = estimateReadingTimeMinutes(trimmed)
        listOf(
            tr("عدد الكلمات") to words.toString(),
            tr("عدد الحروف (مع المسافات)") to charsWithSpaces.toString(),
            tr("عدد الحروف (بدون مسافات)") to charsNoSpaces.toString(),
            tr("عدد الفقرات") to paragraphs.toString(),
            tr("عدد الأسطر غير الفارغة") to lines.toString(),
            tr("وقت القراءة التقريبي") to trf("%1\$s د", readingMins),
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface.copy(alpha = 0.98f),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Analytics, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                Text(tr("إحصائيات المستند"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.forEach { (label, value) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyMedium, color = c.muted)
                            Text(value, style = MaterialTheme.typography.titleSmall, color = c.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("إغلاق"), color = c.primary, fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * Title-First New Note Dialog: prompts for the note/chapter title immediately before opening the editor,
 * with optional 1-tap novel template presets or quick untitled start.
 */
@Composable
internal fun NewNoteTitleFirstDialog(
    onConfirmCreate: (title: String, template: NoteTemplate?) -> Unit,
    onOpenAllTemplates: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    var titleInput by remember { mutableStateOf("") }
    var selectedTemplate by remember { mutableStateOf<NoteTemplate?>(null) }
    val focusRequester = remember { FocusRequester() }
    val quickNovelTemplates = remember {
        MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.filter {
            it.id in setOf("tpl_novel_chapter", "tpl_character_sheet", "tpl_worldbuilding", "tpl_three_act_plot", "tpl_daily")
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface.copy(alpha = 0.98f),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Create, contentDescription = null, tint = c.primary, modifier = Modifier.size(21.dp))
                Text(tr("عنوان الملاحظة الجديدة"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it },
                    placeholder = { Text(tr("اكتب العنوان أولاً (مثال: الفصل الأول — البداية)"), color = c.muted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { onConfirmCreate(titleInput.trim(), selectedTemplate) },
                    ),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
                Text(tr("قالب اختياري سريع:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        val active = selectedTemplate == null
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.20f) else c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { selectedTemplate = null },
                        ) {
                            Text(
                                text = tr("صفحة فارغة"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    items(quickNovelTemplates, key = { it.id }) { tpl ->
                        val active = selectedTemplate?.id == tpl.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.20f) else c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { selectedTemplate = tpl },
                        ) {
                            Text(
                                text = tr(tpl.nameAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (onOpenAllTemplates != null) {
                        item(key = "all-templates-entry") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.secondary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.5f)),
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onOpenAllTemplates() },
                            ) {
                                Text(
                                    text = trf("كل القوالب (%1\$s)...", MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES.size),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = c.secondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCreate(titleInput.trim(), selectedTemplate) },
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(tr("بدء الكتابة"))
            }
        },
        dismissButton = {
            TextButton(onClick = { onConfirmCreate("", null) }) {
                Text(tr("تخطي"), color = c.muted)
            }
        },
    )
}
