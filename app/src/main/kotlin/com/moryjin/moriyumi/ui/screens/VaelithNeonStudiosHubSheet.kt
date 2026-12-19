package com.moryjin.moriyumi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.OfflineQrNoteCodec
import com.moryjin.moriyumi.core.data.ProseRadarAnalyzer
import com.moryjin.moriyumi.core.data.SmartMathAndLatexEngine
import com.moryjin.moriyumi.core.data.TrackersAndSparkEngine
import com.moryjin.moriyumi.core.data.UniversalImporterEngine
import com.moryjin.moriyumi.core.data.VaelithEpub3Compiler
import com.moryjin.moriyumi.core.data.VaelithWrappedEngine
import com.moryjin.moriyumi.core.model.BookChapterRef
import com.moryjin.moriyumi.core.model.BookProjectRecord
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.PageFrameStyle
import com.moryjin.moriyumi.core.model.PageWatermarkConfig
import com.moryjin.moriyumi.core.model.PdfExportOptions
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.media.OfflinePdfToolkitAndroid
import com.moryjin.moriyumi.media.SelectivePdfExportEngine
import com.moryjin.moriyumi.media.VaelithCustomFontManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * VÆLITH 1.2 «NEON» — Unified Studios Hub Sheet (Waves W2–W6B).
 * Clean 4-tab workspace keeping NoteEditorScreen & NotesListScreen lean:
 * 0. الكتب و Wrapped (VÆLITH Wrapped insights, Random Spark, Prose Radar, EPUB 3 book compiler)
 * 1. PDF والخطوط (Selective PDF + 6 Page Frames + Watermark, PDF Merge/Split, Custom Fonts)
 * 2. الاستيراد و QR (Universal Importer: Keep/Notion/Obsidian/ZIP + Offline QR Note Codec)
 * 3. الرياضيات و LaTeX (Smart Math Evaluator + Offline LaTeX-to-Unicode Formula Studio)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VaelithNeonStudiosHubSheet(
    vm: MoriyumiViewModel,
    onOpenNote: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val summaries by vm.activeSummaries.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val hapticsPreset = remember(settings.hapticsPreset) { VaelithHapticsPreset.fromStored(settings.hapticsPreset) }

    var activeTab by remember { mutableIntStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    // Tab 0 state (Books, Wrapped & Spark)
    val wrapped = remember(summaries) { VaelithWrappedEngine.buildReport(summaries) }
    var bookTitle by remember { mutableStateOf("مخطوطة VÆLITH") }
    var bookAuthor by remember { mutableStateOf("") }

    // Tab 1 state (Selective PDF, Watermark, PDF Toolkit & Custom Fonts)
    var includeTitle by remember { mutableStateOf(true) }
    var includeBody by remember { mutableStateOf(true) }
    var includeChecklists by remember { mutableStateOf(true) }
    var includeTags by remember { mutableStateOf(true) }
    var includeMetadata by remember { mutableStateOf(true) }
    var selectedFrame by remember { mutableStateOf(PageFrameStyle.DOUBLE_ROYAL) }
    var watermarkEnabled by remember { mutableStateOf(false) }
    var watermarkText by remember { mutableStateOf("VÆLITH") }
    var watermarkOpacity by remember { mutableFloatStateOf(0.14f) }
    var splitFromPage by remember { mutableStateOf("1") }
    var splitToPage by remember { mutableStateOf("3") }
    var installedFonts by remember { mutableStateOf(VaelithCustomFontManager.listInstalledFonts(context)) }
    var selectedCustomFontId by remember { mutableStateOf(installedFonts.firstOrNull()?.id) }

    // Tab 2 state (Universal Import & Offline QR)
    var qrInputCode by remember { mutableStateOf("") }
    var qrGeneratedCode by remember { mutableStateOf<String?>(null) }

    // Tab 3 state (Smart Math & Offline LaTeX)
    var mathExpr by remember { mutableStateOf("(125 * 4) + sqrt(144)") }
    var latexExpr by remember { mutableStateOf("""\sum_{i=1}^{n} \frac{x_i^2}{\alpha} = \pi""") }

    // Activity launchers
    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    VaelithCustomFontManager.importFontUri(context, uri, uri.lastPathSegment ?: "font.ttf")
                }
                res.onSuccess { added ->
                    installedFonts = VaelithCustomFontManager.listInstalledFonts(context)
                    selectedCustomFontId = added.firstOrNull()?.id ?: selectedCustomFontId
                    statusMessage = tr("تم استيراد ${added.size} خط بنجاح ✨")
                }.onFailure { err ->
                    statusMessage = err.message ?: tr("فشل استيراد الخط.")
                }
            }
        }
    }

    val pdfMergeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.size >= 2) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { OfflinePdfToolkitAndroid.mergePdfUris(context, uris) }
                res.onSuccess { mergedFile ->
                    MoriyumiNoteTools.shareCacheFile(context, mergedFile, "application/pdf", tr("مشاركة PDF مدمج"))
                    statusMessage = tr("تم دمج ${uris.size} ملفات PDF أوفلاين بنجاح ✨")
                }.onFailure { err ->
                    statusMessage = err.message ?: tr("تعذّر دمج ملفات PDF.")
                }
            }
        } else if (uris.isNotEmpty()) {
            statusMessage = tr("اختر ملفّين أو أكثر لدمجهما.")
        }
    }

    val pdfSplitLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val from = splitFromPage.toIntOrNull() ?: 1
            val to = splitToPage.toIntOrNull() ?: from
            scope.launch {
                val res = withContext(Dispatchers.IO) { OfflinePdfToolkitAndroid.splitPdfRange(context, uri, from, to) }
                res.onSuccess { splitFile ->
                    MoriyumiNoteTools.shareCacheFile(context, splitFile, "application/pdf", tr("مشاركة PDF مقصوص"))
                    statusMessage = tr("تم استخراج الصفحات ($from–$to) أوفلاين بنجاح ✨")
                }.onFailure { err ->
                    statusMessage = err.message ?: tr("تعذّر تقسيم ملف PDF.")
                }
            }
        }
    }

    val universalImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bytes = context.contentResolver.openInputStream(uri)?.use {
                            VaelithCustomFontManager.readStreamBounded(it, VaelithCustomFontManager.MAX_IMPORT_BYTES)
                        } ?: error("تعذّر قراءة الملف.")
                        val name = VaelithCustomFontManager.resolveUriDisplayName(context, uri, "import.md")
                        UniversalImporterEngine.importFile(name, bytes)
                    }
                }
                result.onSuccess { imp ->
                    if (imp.notes.isEmpty()) {
                        statusMessage = tr("لم يُعثر على ملاحظات صالحة في الملف.")
                    } else {
                        val count = vm.importUniversalNotes(imp.notes)
                        statusMessage = tr("تم استيراد $count ملاحظة (${imp.sourceFormat}) بنجاح ✨")
                    }
                }.onFailure { err ->
                    statusMessage = err.message ?: tr("فشل الاستيراد.")
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary)
                    Column {
                        Text(
                            tr("استوديو VÆLITH 1.2 نيون"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        Text(
                            tr("الكتب وEPUB 3 · PDF والخطوط · الاستيراد الشامل · الرياضيات وLaTeX"),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                }
            }

            // 4-Tab selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(
                    0 to tr("الكتب وWrapped"),
                    1 to tr("PDF والخطوط"),
                    2 to tr("الاستيراد وQR"),
                    3 to tr("الرياضيات وLaTeX"),
                ).forEach { (idx, title) ->
                    val selected = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) c.primary.copy(alpha = 0.22f) else c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                VaelithHaptics.tick(view, hapticsPreset)
                                activeTab = idx
                            },
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) c.primary else c.foreground,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            statusMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.foreground,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            when (activeTab) {
                // ==================== TAB 0: BOOKS, WRAPPED & RANDOM SPARK ====================
                0 -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                tr("حصاد VÆLITH Wrapped"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.primary,
                            )
                            Text(
                                tr("الملاحظات: ${wrapped.totalNotes} · الكلمات: ${wrapped.totalWords} · المفضلة: ${wrapped.favoriteCount} · المثبّتة: ${wrapped.pinnedCount}"),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                            )
                            Text(
                                tr("الوسم الأكثر استخداماً: ${wrapped.topTag ?: "—"} · أطول ملاحظة: ${wrapped.longestNoteTitle ?: "—"}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = c.muted,
                            )
                            OutlinedButton(
                                onClick = {
                                    VaelithHaptics.tick(view, hapticsPreset)
                                    val spark = TrackersAndSparkEngine.pickRandomSpark(summaries)
                                    if (spark != null) {
                                        onDismiss()
                                        onOpenNote(spark.id)
                                    } else {
                                        statusMessage = tr("لا توجد ملاحظات متاحة لشرارة الإلهام بعد.")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(tr("شرارة إلهام عشوائية (افتح فكرة قديمة)"))
                            }
                        }
                    }

                    // EPUB 3 Book Compiler
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("تجميع كتاب EPUB 3 أوفلاين"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            OutlinedTextField(
                                value = bookTitle,
                                onValueChange = { bookTitle = it },
                                label = { Text(tr("عنوان الكتاب / الرواية")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = bookAuthor,
                                onValueChange = { bookAuthor = it },
                                label = { Text(tr("اسم المؤلف")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    VaelithHaptics.confirm(view, hapticsPreset)
                                    scope.launch {
                                        val fullNotes = vm.loadFirstActiveNotesForExport(limit = 30)
                                        if (fullNotes.isEmpty()) {
                                            statusMessage = tr("أنشئ ملاحظة واحدة على الأقل لتجميع كتاب EPUB 3.")
                                            return@launch
                                        }
                                        val file = withContext(Dispatchers.IO) {
                                            val project = BookProjectRecord(
                                                id = UUID.randomUUID().toString(),
                                                title = bookTitle.ifBlank { "VÆLITH Book" },
                                                author = bookAuthor.ifBlank { "VÆLITH Author" },
                                                languageTag = if (settings.appLanguage.startsWith("ar")) "ar" else "en",
                                                chapters = fullNotes.mapIndexed { i, n ->
                                                    BookChapterRef(n.id, n.title, i, wordCount = n.wordCount)
                                                },
                                            )
                                            val epubBytes = VaelithEpub3Compiler.compileToBytes(project, fullNotes)
                                            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                            File(dir, "Vaelith_Book_${System.currentTimeMillis()}.epub").apply {
                                                writeBytes(epubBytes)
                                            }
                                        }
                                        val radar = ProseRadarAnalyzer.analyze(fullNotes.first().content)
                                        statusMessage = tr("تم تجميع EPUB 3 (${fullNotes.size} فصول · رادار النثر: ${radar.wordCount} كلمة في الفصل الأول) ✨")
                                        MoriyumiNoteTools.shareCacheFile(context, file, "application/epub+zip", tr("مشاركة كتاب EPUB 3"))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("تصدير كتاب EPUB 3 الآن"))
                            }
                        }
                    }
                }

                // ==================== TAB 1: SELECTIVE PDF, FRAMES, WATERMARK, MERGE/SPLIT & FONTS ====================
                1 -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("تصدير PDF انتقائي بإطار وعلامة مائية"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NeonCheckPill(tr("العنوان"), includeTitle) { includeTitle = it }
                                NeonCheckPill(tr("النص"), includeBody) { includeBody = it }
                                NeonCheckPill(tr("المهام"), includeChecklists) { includeChecklists = it }
                                NeonCheckPill(tr("الوسوم"), includeTags) { includeTags = it }
                                NeonCheckPill(tr("البيانات"), includeMetadata) { includeMetadata = it }
                            }
                            Text(tr("إطار الصفحة:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PageFrameStyle.entries.forEach { frame ->
                                    val sel = selectedFrame == frame
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (sel) c.primary.copy(alpha = 0.2f) else c.surface,
                                        border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { selectedFrame = frame },
                                    ) {
                                        Text(
                                            tr(frame.labelAr),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (sel) c.primary else c.foreground,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tr("علامة مائية مخصّصة"), style = MaterialTheme.typography.bodySmall, color = c.foreground)
                                Switch(checked = watermarkEnabled, onCheckedChange = { watermarkEnabled = it })
                            }
                            if (watermarkEnabled) {
                                OutlinedTextField(
                                    value = watermarkText,
                                    onValueChange = { watermarkText = it },
                                    label = { Text(tr("نص العلامة المائية")) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(tr("الشفافية: ${(watermarkOpacity * 100).toInt()}%"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                Slider(
                                    value = watermarkOpacity,
                                    onValueChange = { watermarkOpacity = it },
                                    valueRange = 0.05f..0.40f,
                                )
                            }
                            Button(
                                onClick = {
                                    VaelithHaptics.confirm(view, hapticsPreset)
                                    scope.launch {
                                        val firstNote = vm.loadFirstActiveNotesForExport(limit = 1).firstOrNull()
                                        if (firstNote == null) {
                                            statusMessage = tr("لا توجد ملاحظة لتصديرها.")
                                            return@launch
                                        }
                                        val opts = PdfExportOptions(
                                            includeTitle = includeTitle,
                                            includeBody = includeBody,
                                            includeChecklists = includeChecklists,
                                            includeTags = includeTags,
                                            includeMetadata = includeMetadata,
                                            frameStyle = selectedFrame,
                                            watermark = PageWatermarkConfig(
                                                enabled = watermarkEnabled,
                                                text = watermarkText,
                                                opacity = watermarkOpacity,
                                            ),
                                        )
                                        val pdf = withContext(Dispatchers.IO) {
                                            SelectivePdfExportEngine.exportNoteToSelectivePdf(
                                                context = context,
                                                note = firstNote,
                                                options = opts,
                                                customFontId = selectedCustomFontId,
                                            )
                                        }
                                        MoriyumiNoteTools.shareCacheFile(context, pdf, "application/pdf", tr("مشاركة PDF انتقائي"))
                                        statusMessage = tr("تم إنشاء PDF الانتقائي بنجاح ✨")
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("تصدير آخر ملاحظة كـ PDF انتقائي"))
                            }
                        }
                    }

                    // Offline PDF Merge & Split
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                tr("أدوات PDF أوفلاين (دمج وتقسيم)"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = splitFromPage,
                                    onValueChange = { splitFromPage = it.filter(Char::isDigit) },
                                    label = { Text(tr("من صفحة")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = splitToPage,
                                    onValueChange = { splitToPage = it.filter(Char::isDigit) },
                                    label = { Text(tr("إلى صفحة")) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { pdfMergeLauncher.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr("دمج ملفات PDF"))
                                }
                                OutlinedButton(
                                    onClick = { pdfSplitLauncher.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr("قص نطاق PDF"))
                                }
                            }
                        }
                    }

                    // Custom Font Importer (.ttf / .otf / .zip)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.FontDownload, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("استيراد الخطوط المخصّصة (.ttf / .otf / .zip)"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            OutlinedButton(
                                onClick = { fontPickerLauncher.launch(arrayOf("*/*")) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("اختر ملف خط من الجهاز"))
                            }
                            installedFonts.forEach { font ->
                                val isFontSelected = selectedCustomFontId == font.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isFontSelected) c.primary.copy(alpha = 0.16f) else c.surface,
                                    border = BorderStroke(1.dp, if (isFontSelected) c.primary else c.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedCustomFontId = if (isFontSelected) null else font.id
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = (if (isFontSelected) "✓ " else "") + "${font.displayName} (${font.format})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isFontSelected) c.primary else c.foreground,
                                        )
                                        IconButton(
                                            onClick = {
                                                VaelithCustomFontManager.deleteFont(context, font.id)
                                                installedFonts = VaelithCustomFontManager.listInstalledFonts(context)
                                                if (selectedCustomFontId == font.id) {
                                                    selectedCustomFontId = installedFonts.firstOrNull()?.id
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = tr("حذف"), tint = c.muted, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ==================== TAB 2: UNIVERSAL IMPORTER & OFFLINE QR ====================
                2 -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("الاستيراد الشامل أوفلاين"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            Text(
                                tr("استورد ملفات Google Keep (JSON/HTML) وObsidian وNotion (Markdown/CSV) وملفات TXT أو أرشيفات ZIP كاملة بلا إنترنت."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            Button(
                                onClick = { universalImportLauncher.launch(arrayOf("*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("اختر ملفاً أو أرشيف ZIP للاستيراد"))
                            }
                        }
                    }

                    // Offline QR Note Code (VQ1)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("مشاركة واستيراد رمز QR أوفلاين (VQ1)"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val note = vm.loadFirstActiveNotesForExport(limit = 1).firstOrNull()
                                        if (note == null) {
                                            statusMessage = tr("لا توجد ملاحظة لتوليد رمز لها.")
                                            return@launch
                                        }
                                        OfflineQrNoteCodec.encode(note.title, note.content).onSuccess { code ->
                                            qrGeneratedCode = code
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("VaelithQR", code))
                                            Toast.makeText(context, tr("تم نسخ رمز VÆLITH QR ✨"), Toast.LENGTH_SHORT).show()
                                        }.onFailure { err -> statusMessage = err.message }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("توليد ونسخ رمز QR لآخر ملاحظة"))
                            }
                            qrGeneratedCode?.let { code ->
                                Text(
                                    code.take(120) + if (code.length > 120) "…" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primary,
                                )
                            }
                            OutlinedTextField(
                                value = qrInputCode,
                                onValueChange = { qrInputCode = it },
                                label = { Text(tr("الصق رمز VQ1:... هنا للاستيراد")) },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    OfflineQrNoteCodec.decode(qrInputCode).onSuccess { payload ->
                                        scope.launch {
                                            val note = NoteItem(
                                                id = UUID.randomUUID().toString(),
                                                title = payload.title.ifBlank { "ملاحظة QR" },
                                                content = payload.content,
                                            )
                                            vm.importUniversalNotes(listOf(note))
                                            qrInputCode = ""
                                            statusMessage = tr("تم استيراد الملاحظة من رمز QR بنجاح ✨")
                                        }
                                    }.onFailure { err ->
                                        statusMessage = err.message ?: tr("رمز QR غير صالح.")
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("استيراد ملاحظة من رمز VQ1"))
                            }
                        }
                    }
                }

                // ==================== TAB 3: SMART MATH & OFFLINE LATEX ====================
                else -> {
                    val mathEval = remember(mathExpr) { SmartMathAndLatexEngine.evaluateExpression(mathExpr) }
                    val latexRendered = remember(latexExpr) { SmartMathAndLatexEngine.renderOfflineLatex(latexExpr) }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Calculate, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    tr("الرياضيات الذكية وLaTeX أوفلاين"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = mathExpr,
                                    onValueChange = { mathExpr = it },
                                    label = { Text(tr("تعبير حسابي (مثال: (125*4)+sqrt(144))")) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = mathEval.fold(
                                        onSuccess = { "= ${SmartMathAndLatexEngine.formatNumber(it)}" },
                                        onFailure = { it.message ?: "—" },
                                    ),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.primary,
                                )

                                OutlinedTextField(
                                    value = latexExpr,
                                    onValueChange = { latexExpr = it },
                                    label = { Text(tr("معادلة LaTeX أوفلاين")) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.surface,
                                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = latexRendered.ifBlank { "—" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.foreground,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun NeonCheckPill(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = MoriyumiTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable { onCheckedChange(!checked) },
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.foreground)
    }
}
