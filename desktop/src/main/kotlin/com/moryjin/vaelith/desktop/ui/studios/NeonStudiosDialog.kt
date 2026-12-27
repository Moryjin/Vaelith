package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.core.data.OfflineQrNoteCodec
import com.moryjin.moriyumi.core.data.ProseRadarAnalyzer
import com.moryjin.moriyumi.core.data.SmartMathAndLatexEngine
import com.moryjin.moriyumi.core.data.TrackersAndSparkEngine
import com.moryjin.moriyumi.core.data.VaelithWrappedEngine
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.vaelith.desktop.media.DesktopPdfEngine
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * VÆLITH 1.2 «NEON» — Windows 11 Desktop Unified Studios Dialog (Waves W2–W6B).
 * Shortcut: Ctrl+Shift+U or via Command Palette (Ctrl+K).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeonStudiosDialog(
    visible: Boolean,
    controller: DesktopVaultController,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val c = VaelithDesktopTheme.colors
    val scope = rememberCoroutineScope()
    val summaries by controller.repo.activeSummaries.collectAsState()
    val activeEditor by controller.activeEditor.collectAsState()

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var feedback by remember { mutableStateOf<String?>(null) }

    // Tab 4: Vault-Wide Find & Replace
    var findQuery by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var findCaseSensitive by remember { mutableStateOf(false) }
    var findPreviewSummary by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var showConfirmVaultReplace by remember { mutableStateOf(false) }

    // Tab 0: Books, Wrapped & Prose Radar
    val wrapped = remember(summaries) { VaelithWrappedEngine.buildReport(summaries) }
    val proseRadar = remember(activeEditor?.note?.content, activeEditor?.isTimeCapsuleLocked, activeEditor?.note?.isLockedContentUnavailable) {
        val ed = activeEditor
        val sealed = ed == null || ed.isTimeCapsuleLocked || ed.note.isLockedContentUnavailable ||
            (ed.note.timeCapsuleUnlockAtMs != null && ed.note.timeCapsuleUnlockAtMs!! > System.currentTimeMillis())
        ProseRadarAnalyzer.analyze(if (sealed) "" else ed.note.content)
    }
    var bookTitle by remember { mutableStateOf("مخطوطة VÆLITH") }
    var bookAuthor by remember { mutableStateOf("") }

    // Tab 1: Universal Import, .vaelith & QR
    var vaelithPass by remember { mutableStateOf("") }
    var qrInput by remember { mutableStateOf("") }
    var qrGenerated by remember { mutableStateOf<String?>(null) }

    // Tab 2: Offline PDF Merge/Split
    var splitFrom by remember { mutableStateOf("1") }
    var splitTo by remember { mutableStateOf("3") }

    // Tab 3: Smart Math & Offline LaTeX
    var mathExpr by remember { mutableStateOf("(125 * 4) + sqrt(144)") }
    var latexExpr by remember { mutableStateOf("""\sum_{i=1}^{n} \frac{x_i^2}{\alpha} = \pi""") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .width(640.dp)
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(0.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary, modifier = Modifier.size(22.dp))
                        Column {
                            Text(
                                "أدوات فاليث",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                            )
                            Text(
                                "الكتب وملخصك · الاستيراد والمشاركة · دمج وقص PDF · الحاسبة والمعادلات",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = c.muted)
                    }
                }

                HorizontalDivider(color = c.border)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            0 to "الكتب وملخصك",
                            1 to "الاستيراد والمشاركة",
                            2 to "دمج وقص PDF",
                            3 to "الحاسبة والمعادلات",
                            4 to "استبدال بالخزنة",
                        ).forEach { (idx, title) ->
                            val sel = activeTab == idx
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) c.primary.copy(alpha = 0.22f) else c.surface,
                                border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                    activeTab = idx
                                    feedback = null
                                },
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                                    color = if (sel) c.primary else c.foreground,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }

                    feedback?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = c.foreground, modifier = Modifier.padding(10.dp))
                        }
                    }

                    when (activeTab) {
                        0 -> {
                            Text(
                                "ملخص كتاباتك: ${wrapped.totalNotes} ملاحظة · ${wrapped.totalWords} كلمة · أطول ملاحظة: ${wrapped.longestNoteTitle ?: "—"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                            )
                            Text(
                                "الملاحظة المفتوحة: ${proseRadar.wordCount} كلمة · ${proseRadar.sentenceCount} جملة · جمل طويلة: ${proseRadar.longSentenceCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                            DesktopAuthorStudioSection(
                                controller = controller,
                                summaries = summaries,
                                scope = scope,
                                onDismissDialog = onDismiss,
                                onFeedback = { feedback = it },
                            )
                            HorizontalDivider(color = c.border)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = bookTitle,
                                    onValueChange = { bookTitle = it },
                                    label = { Text("عنوان الكتاب") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = bookAuthor,
                                    onValueChange = { bookAuthor = it },
                                    label = { Text("اسم المؤلف") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VaelithPrimaryButton(
                                    text = "تصدير كتاب إلكتروني (EPUB)",
                                    onClick = {
                                        scope.launch {
                                            val savePath = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickSaveFile(
                                                    title = "حفظ الكتاب الإلكتروني",
                                                    defaultFileName = "Vaelith_Book.epub",
                                                    allowedExtensions = listOf("epub"),
                                                )
                                            } ?: return@launch
                                            val res = controller.exportEpub3Book(bookTitle, bookAuthor, savePath)
                                            feedback = res.fold(
                                                onSuccess = { "تم تصدير الكتاب ($it فصول) بنجاح ✨" },
                                                onFailure = { it.message ?: "تعذّر تصدير الكتاب." },
                                            )
                                        }
                                    },
                                )
                                OutlinedButton(
                                    onClick = {
                                        val spark = TrackersAndSparkEngine.pickRandomSpark(summaries)
                                        if (spark != null) {
                                            scope.launch { controller.openNote(spark.id) }
                                            onDismiss()
                                        } else {
                                            feedback = "لا توجد ملاحظات متاحة لشرارة الإلهام."
                                        }
                                    },
                                ) {
                                    Text("شرارة إلهام عشوائية")
                                }
                            }
                        }

                        1 -> {
                            Text(
                                "انقل ملاحظاتك بسهولة من Google Keep أو Notion أو Obsidian أو أي ملف نصي مباشرة على جهازك.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VaelithPrimaryButton(
                                    text = "استيراد Keep / Notion / Obsidian",
                                    onClick = {
                                        scope.launch {
                                            val path = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(
                                                    title = "اختيار ملف للاستيراد الشامل",
                                                    allowedExtensions = listOf("zip", "md", "markdown", "json", "csv", "html", "txt"),
                                                )
                                            } ?: return@launch
                                            val res = controller.importUniversalFile(path)
                                            feedback = res.fold(
                                                onSuccess = { "تم استيراد $it ملاحظة بنجاح ✨" },
                                                onFailure = { it.message ?: "فشل الاستيراد." },
                                            )
                                        }
                                    },
                                )
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickSaveFile(
                                                    title = "تصدير حزمة .vaelith",
                                                    defaultFileName = "note.vaelith",
                                                    allowedExtensions = listOf("vaelith"),
                                                )
                                            } ?: return@launch
                                            val res = controller.exportActiveNoteAsVaelith(out, vaelithPass.ifBlank { null })
                                            feedback = res.fold(
                                                onSuccess = { "تم تصدير .vaelith إلى: $out ✨" },
                                                onFailure = { it.message ?: "فشل تصدير .vaelith." },
                                            )
                                        }
                                    },
                                ) {
                                    Text("مشاركة كملف فاليث")
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val picked = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(
                                                    title = "استيراد ملف فاليث (.vaelith)",
                                                    allowedExtensions = listOf("vaelith"),
                                                )
                                            } ?: return@launch
                                            val res = controller.importVaelithPackage(picked, vaelithPass.ifBlank { null })
                                            feedback = res.fold(
                                                onSuccess = { "تم استيراد ملاحظة فاليث بنجاح ✨" },
                                                onFailure = { it.message ?: "تعذّر فتح ملف فاليث — تأكد من كلمة المرور." },
                                            )
                                        }
                                    },
                                ) {
                                    Text("استيراد ملف فاليث")
                                }
                            }
                            OutlinedTextField(
                                value = vaelithPass,
                                onValueChange = { vaelithPass = it },
                                label = { Text("كلمة مرور اختيارية لحماية الملف") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            HorizontalDivider(color = c.border)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val ed = activeEditor
                                        val note = ed?.note
                                        val isCapsuleSealed = ed != null && (
                                            ed.isTimeCapsuleLocked ||
                                                (note?.timeCapsuleUnlockAtMs != null && note.timeCapsuleUnlockAtMs!! > System.currentTimeMillis())
                                            )
                                        if (note == null) {
                                            feedback = "افتح ملاحظة لتوليد رمز مشاركة لها."
                                        } else if (note.isLockedContentUnavailable) {
                                            feedback = "افتح الملاحظة السرّية أولاً قبل توليد رمز المشاركة."
                                        } else if (isCapsuleSealed) {
                                            feedback = "لا يمكن مشاركة ملاحظة داخل كبسولة زمنية قبل موعد فتحها."
                                        } else {
                                            OfflineQrNoteCodec.encode(note.title, note.content).onSuccess { code ->
                                                qrGenerated = code
                                                feedback = "تم توليد رمز المشاركة بنجاح ✨"
                                            }.onFailure { feedback = it.message }
                                        }
                                    },
                                ) { Text("توليد رمز مشاركة") }
                                OutlinedButton(
                                    onClick = {
                                        OfflineQrNoteCodec.decode(qrInput).onSuccess { payload ->
                                            scope.launch {
                                                val imported = NoteItem(
                                                    id = UUID.randomUUID().toString(),
                                                    title = payload.title.ifBlank { "ملاحظة مستوردة" },
                                                    content = payload.content,
                                                )
                                                controller.repo.upsertNote(imported)
                                                controller.openNote(imported.id)
                                                qrInput = ""
                                                feedback = "تم استيراد الملاحظة بنجاح ✨"
                                            }
                                        }.onFailure { feedback = it.message }
                                    },
                                ) { Text("استيراد من الرمز") }
                            }
                            qrGenerated?.let { code ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = code.take(120) + if (code.length > 120) "…" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val clip = java.awt.Toolkit.getDefaultToolkit().systemClipboard
                                                clip.setContents(java.awt.datatransfer.StringSelection(code), null)
                                                feedback = "تم نسخ رمز المشاركة إلى الحافظة ✨"
                                            }.onFailure {
                                                feedback = "تعذّر النسخ إلى الحافظة."
                                            }
                                        },
                                    ) {
                                        Text("نسخ الرمز")
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = qrInput,
                                onValueChange = { qrInput = it },
                                label = { Text("الصق رمز المشاركة هنا") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        2 -> {
                            Text(
                                "ادمج ملفي PDF معاً أو استخرج الصفحات التي تريدها مباشرة على جهازك:",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = splitFrom,
                                    onValueChange = { splitFrom = it.filter(Char::isDigit) },
                                    label = { Text("من صفحة") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = splitTo,
                                    onValueChange = { splitTo = it.filter(Char::isDigit) },
                                    label = { Text("إلى صفحة") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                VaelithPrimaryButton(
                                    text = "دمج ملفّين PDF أوفلاين",
                                    onClick = {
                                        scope.launch {
                                            val p1 = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(title = "اختر ملف PDF الأول", allowedExtensions = listOf("pdf"))
                                            } ?: return@launch
                                            val p2 = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(title = "اختر ملف PDF الثاني", allowedExtensions = listOf("pdf"))
                                            } ?: return@launch
                                            val out = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickSaveFile(title = "حفظ ملف PDF المدمج", defaultFileName = "Vaelith_Merged.pdf", allowedExtensions = listOf("pdf"))
                                            } ?: return@launch
                                            val res = withContext(Dispatchers.IO) { runCatching { DesktopPdfEngine.mergePdfFiles(listOf(p1, p2), out) } }
                                            feedback = res.fold(
                                                onSuccess = { "تم دمج ملفي PDF وحفظهما في: $out ✨" },
                                                onFailure = { it.message ?: "فشل دمج PDF." },
                                            )
                                        }
                                    },
                                )
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val src = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickOpenFile(title = "اختر ملف PDF للتقسيم", allowedExtensions = listOf("pdf"))
                                            } ?: return@launch
                                            val out = withContext(Dispatchers.IO) {
                                                WindowsFileDialogs.pickSaveFile(title = "حفظ النطاق المقصوص", defaultFileName = "Vaelith_Split.pdf", allowedExtensions = listOf("pdf"))
                                            } ?: return@launch
                                            val from = splitFrom.toIntOrNull() ?: 1
                                            val to = splitTo.toIntOrNull() ?: from
                                            val res = withContext(Dispatchers.IO) { runCatching { DesktopPdfEngine.splitPdfRange(src, from, to, out) } }
                                            feedback = res.fold(
                                                onSuccess = { "تم استخراج الصفحات ($from–$to) إلى: $out ✨" },
                                                onFailure = { it.message ?: "فشل تقسيم PDF." },
                                            )
                                        }
                                    },
                                ) { Text("قص نطاق صفحات PDF") }
                            }
                        }

                        3 -> {
                            val eval = remember(mathExpr) { SmartMathAndLatexEngine.evaluateExpression(mathExpr) }
                            val renderedLatex = remember(latexExpr) { SmartMathAndLatexEngine.renderOfflineLatex(latexExpr) }

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = mathExpr,
                                    onValueChange = { mathExpr = it },
                                    label = { Text("اكتب عملية حسابية") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = eval.fold(
                                        onSuccess = { "= ${SmartMathAndLatexEngine.formatNumber(it)}" },
                                        onFailure = { it.message ?: "—" },
                                    ),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.primary,
                                )
                                OutlinedTextField(
                                    value = latexExpr,
                                    onValueChange = { latexExpr = it },
                                    label = { Text("اكتب معادلة رياضية") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(renderedLatex.ifBlank { "—" }, style = MaterialTheme.typography.titleMedium, color = c.foreground, modifier = Modifier.padding(12.dp))
                                }
                            }
                        }

                        else -> {
                            Text(
                                "ابحث واستبدل نصاً عبر جميع ملاحظاتك المفتوحة بأمان (يتم حفظ لقطة احتياطية لكل ملاحظة قبل التعديل تلقائياً).",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            OutlinedTextField(
                                value = findQuery,
                                onValueChange = {
                                    findQuery = it
                                    findPreviewSummary = null
                                },
                                label = { Text("النص المراد البحث عنه") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = replaceText,
                                onValueChange = {
                                    replaceText = it
                                    findPreviewSummary = null
                                },
                                label = { Text("النص البديل") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = findCaseSensitive,
                                        onCheckedChange = {
                                            findCaseSensitive = it
                                            findPreviewSummary = null
                                        },
                                    )
                                    Text("مطابقة حالة الأحرف", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    enabled = findQuery.isNotBlank(),
                                    onClick = {
                                        scope.launch {
                                            val preview = controller.previewVaultFindReplace(
                                                query = findQuery,
                                                caseSensitive = findCaseSensitive,
                                            )
                                            findPreviewSummary = preview
                                            feedback = if (preview.first > 0) {
                                                "تم العثور على ${preview.first} تطابق في ${preview.second} ملاحظة."
                                            } else {
                                                "لا توجد تطابقات لهذا النص."
                                            }
                                        }
                                    },
                                ) {
                                    Text("معاينة التطابقات")
                                }
                                VaelithPrimaryButton(
                                    text = "استبدال في كامل الخزنة",
                                    enabled = findQuery.isNotBlank(),
                                    onClick = {
                                        scope.launch {
                                            val preview = controller.previewVaultFindReplace(
                                                query = findQuery,
                                                caseSensitive = findCaseSensitive,
                                            )
                                            findPreviewSummary = preview
                                            if (preview.first > 0) {
                                                showConfirmVaultReplace = true
                                            } else {
                                                feedback = "لا توجد تطابقات للاستبدال."
                                            }
                                        }
                                    },
                                )
                            }
                            val p = findPreviewSummary
                            if (p != null && p.first > 0) {
                                Text(
                                    "المعاينة: ${p.first} موضع عبر ${p.second} ملاحظة (تُستثنى الملاحظات السرّية وكبسولات الزمن).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primary,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }

    if (showConfirmVaultReplace) {
        val preview = findPreviewSummary
        AlertDialog(
            onDismissRequest = { showConfirmVaultReplace = false },
            containerColor = c.surfaceElevated,
            title = {
                Text("تأكيد الاستبدال في كامل الخزنة", color = c.foreground)
            },
            text = {
                Text(
                    "سيتم استبدال ${preview?.first ?: 0} موضع في ${preview?.second ?: 0} ملاحظة. سيتم حفظ لقطة تلقائية لكل ملاحظة قبل التعديل.",
                    color = c.muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmVaultReplace = false
                        scope.launch {
                            val res = controller.applyVaultFindReplace(
                                query = findQuery,
                                replaceWith = replaceText,
                                caseSensitive = findCaseSensitive,
                            )
                            findPreviewSummary = null
                            feedback = if (res.totalReplacements > 0) {
                                "تم استبدال ${res.totalReplacements} موضع عبر ${res.affectedNoteIds.size} ملاحظة ✨"
                            } else {
                                "لم يُعثر على تطابقات للاستبدال."
                            }
                        }
                    },
                ) {
                    Text("تأكيد الاستبدال", color = c.primary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmVaultReplace = false }) {
                    Text("إلغاء", color = c.muted)
                }
            },
        )
    }
}
