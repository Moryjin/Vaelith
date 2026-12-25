package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.trf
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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

    // Tab 0 state (Books, Wrapped, Spark & Cross-Vault Find/Replace)
    val vaultTags by vm.tags.collectAsStateWithLifecycle()
    val wrapped = remember(summaries, vaultTags) { VaelithWrappedEngine.buildReport(summaries, tags = vaultTags) }
    var bookTitle by remember { mutableStateOf(tr("مخطوطة فاليث")) }
    var bookAuthor by remember { mutableStateOf("") }
    var vaultFindQuery by remember { mutableStateOf("") }
    var vaultReplaceQuery by remember { mutableStateOf("") }
    var vaultIgnoreCase by remember { mutableStateOf(true) }
    var vaultFindPreview by remember { mutableStateOf(0 to 0) }
    var showVaultReplaceConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(vaultFindQuery, vaultIgnoreCase) {
        if (vaultFindQuery.isBlank()) {
            vaultFindPreview = 0 to 0
        } else {
            kotlinx.coroutines.delay(250L)
            vaultFindPreview = vm.previewVaultFindReplace(vaultFindQuery, vaultIgnoreCase)
        }
    }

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
    val isDecoySession by vm.isDecoySessionActive.collectAsStateWithLifecycle()
    var installedFonts by remember { mutableStateOf<List<com.moryjin.moriyumi.core.model.CustomFontRecord>>(emptyList()) }
    LaunchedEffect(isDecoySession) {
        installedFonts = if (isDecoySession) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) { VaelithCustomFontManager.listInstalledFonts(context) }
        }
    }
    val selectedCustomFontId = settings.activeCustomFontId.ifBlank { null }

    // Tab 2 state (Universal Import & Offline QR)
    var qrInputCode by remember { mutableStateOf("") }
    var qrGeneratedCode by remember { mutableStateOf<String?>(null) }

    // Tab 3 state (Smart Math & Offline LaTeX)
    var mathExpr by remember { mutableStateOf("(125 * 4) + sqrt(144)") }
    var latexExpr by remember { mutableStateOf("""\sum_{i=1}^{n} \frac{x_i^2}{\alpha} = \pi""") }

    // Activity launchers
    val fontPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            if (isDecoySession) {
                statusMessage = tr("فشل استيراد الخط.")
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    VaelithCustomFontManager.importFontUri(context, uri, uri.lastPathSegment ?: "font.ttf")
                }
                res.onSuccess { added ->
                    installedFonts = withContext(Dispatchers.IO) { VaelithCustomFontManager.listInstalledFonts(context) }
                    added.firstOrNull()?.id?.let { vm.setActiveCustomFontId(it) }
                    statusMessage = trf("تم استيراد %1\$s خط وتفعيله في المحرر وPDF بنجاح ✨", added.size)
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
                    vm.markExternalPickerOrShareInFlight()
                    MoriyumiNoteTools.shareCacheFile(context, mergedFile, "application/pdf", tr("مشاركة PDF مدمج"))
                        .onSuccess { statusMessage = trf("تم دمج %1\$s ملفات PDF أوفلاين بنجاح ✨", uris.size) }
                        .onFailure { err -> statusMessage = err.message ?: tr("تعذّر دمج ملفات PDF.") }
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
                    vm.markExternalPickerOrShareInFlight()
                    MoriyumiNoteTools.shareCacheFile(context, splitFile, "application/pdf", tr("مشاركة PDF مقصوص"))
                        .onSuccess { statusMessage = trf("تم استخراج الصفحات (%1\$s–%2\$s) أوفلاين بنجاح ✨", from, to) }
                        .onFailure { err -> statusMessage = err.message ?: tr("تعذّر تقسيم ملف PDF.") }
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
                        } ?: error(tr("تعذّر قراءة الملف."))
                        val name = VaelithCustomFontManager.resolveUriDisplayName(context, uri, "import.md")
                        UniversalImporterEngine.importFile(name, bytes)
                    }
                }
                result.onSuccess { imp ->
                    val warnNote = imp.warnings.firstOrNull()?.let { " · $it" }.orEmpty()
                    if (imp.notes.isEmpty()) {
                        statusMessage = tr("لم يُعثر على ملاحظات صالحة في الملف.") + warnNote
                    } else {
                        val count = vm.importUniversalNotes(imp.notes)
                        val skipNote = if (imp.skippedFiles > 0) " (${trf("تخطي %1\$s", imp.skippedFiles)})" else ""
                        statusMessage = trf("تم استيراد %1\$s ملاحظة (%2\$s) بنجاح ✨", count, imp.sourceFormat) + skipNote + warnNote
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
        containerColor = c.sheetSurface,
        scrimColor = c.sheetScrim,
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
                            tr("أدوات فاليث"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        Text(
                            tr("الكتب · الطباعة والخطوط · الاستيراد · الحاسبة"),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                }
            }

            // 4-Tab single-row selector
            val hubTabs = listOf(
                0 to tr("الكتب وملخصك"),
                1 to tr("الطباعة والخطوط"),
                2 to tr("الاستيراد والمشاركة"),
                3 to tr("الحاسبة والمعادلات"),
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(hubTabs, key = { it.first }) { (idx, title) ->
                    val selected = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) c.primary.copy(alpha = 0.22f) else c.background.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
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
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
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
                                tr("ملخص كتاباتك"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.primary,
                            )
                            Text(
                                trf("الملاحظات: %1\$s · الكلمات: %2\$s · المفضلة: %3\$s · المثبّتة: %4\$s", wrapped.totalNotes, wrapped.totalWords, wrapped.favoriteCount, wrapped.pinnedCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                            )
                            Text(
                                trf("الوسم الأكثر استخداماً: %1\$s · أطول ملاحظة: %2\$s", wrapped.topTag ?: "—", wrapped.longestNoteTitle ?: "—"),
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

                    // Complete Offline Author Studio (Deadline Pacer, Corkboard, Dual Timeline & Ages, Series Bible, Print Typesetting & DOCX Review)
                    VaelithAuthorStudioSection(
                        vm = vm,
                        summaries = summaries,
                        context = context,
                        view = view,
                        scope = scope,
                        hapticsPreset = hapticsPreset,
                        onOpenNote = onOpenNote,
                        onDismissSheet = onDismiss,
                        onStatusMessage = { statusMessage = it },
                    )

                    // Cross-Vault Find & Replace (ProjectFindReplaceEngine)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                tr("البحث والاستبدال في كامل الخزنة"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                            )
                            OutlinedTextField(
                                value = vaultFindQuery,
                                onValueChange = { vaultFindQuery = it },
                                label = { Text(tr("النص المراد البحث عنه")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = vaultReplaceQuery,
                                onValueChange = { vaultReplaceQuery = it },
                                label = { Text(tr("النص البديل")) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NeonCheckPill(
                                    label = tr("تجاهل حالة الأحرف"),
                                    checked = vaultIgnoreCase,
                                    onCheckedChange = { vaultIgnoreCase = it },
                                )
                                if (vaultFindQuery.isNotBlank()) {
                                    Text(
                                        text = trf("%1\$s تطابق في %2\$s ملاحظة", vaultFindPreview.second, vaultFindPreview.first),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (vaultFindPreview.second > 0) c.primary else c.muted,
                                    )
                                }
                            }
                            Button(
                                enabled = vaultFindQuery.isNotBlank() && vaultFindPreview.second > 0 && !isDecoySession,
                                onClick = {
                                    VaelithHaptics.tick(view, hapticsPreset)
                                    showVaultReplaceConfirm = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("استبدال في كامل الخزنة"))
                            }
                            if (showVaultReplaceConfirm) {
                                val deletingMatches = vaultReplaceQuery.isEmpty()
                                AlertDialog(
                                    onDismissRequest = { showVaultReplaceConfirm = false },
                                    containerColor = c.sheetSurface,
                                    title = { Text(tr("تأكيد الاستبدال الشامل"), color = c.foreground) },
                                    text = {
                                        Text(
                                            text = if (deletingMatches) {
                                                trf("النص البديل فارغ! سيتم حذف %1\$s موضع عبر %2\$s ملاحظة (مع حفظ نسخة احتياطية تلقائية في سجل الإصدارات لكل ملاحظة).", vaultFindPreview.second, vaultFindPreview.first)
                                            } else {
                                                trf("سيتم استبدال %1\$s موضع عبر %2\$s ملاحظة (مع حفظ نسخة احتياطية تلقائية في سجل الإصدارات لكل ملاحظة).", vaultFindPreview.second, vaultFindPreview.first)
                                            },
                                            color = if (deletingMatches) c.error else c.foreground,
                                        )
                                    },
                                    confirmButton = {
                                        Button(
                                            onClick = {
                                                showVaultReplaceConfirm = false
                                                VaelithHaptics.confirm(view, hapticsPreset)
                                                scope.launch {
                                                    val (affectedNotes, totalReplaced) = vm.applyVaultFindReplace(
                                                        query = vaultFindQuery,
                                                        replacement = vaultReplaceQuery,
                                                        ignoreCase = vaultIgnoreCase,
                                                    )
                                                    vaultFindPreview = vm.previewVaultFindReplace(vaultFindQuery, vaultIgnoreCase)
                                                    statusMessage = trf("تم استبدال %1\$s موضع في %2\$s ملاحظة بنجاح ✨", totalReplaced, affectedNotes)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (deletingMatches) c.error else c.primary,
                                            ),
                                        ) { Text(tr("تأكيد")) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showVaultReplaceConfirm = false }) {
                                            Text(tr("إلغاء"), color = c.muted)
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Quick EPUB 3 Book Compiler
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
                                    tr("تصدير كتاب إلكتروني (EPUB)"),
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
                                        runCatching {
                                            val fullNotes = vm.loadFirstActiveNotesForExport(limit = 30)
                                            if (fullNotes.isEmpty()) {
                                                statusMessage = tr("أنشئ ملاحظة واحدة على الأقل لتصدير الكتاب.")
                                                return@launch
                                            }
                                            val (file, radar) = withContext(Dispatchers.IO) {
                                                val project = BookProjectRecord(
                                                    id = UUID.randomUUID().toString(),
                                                    title = bookTitle.ifBlank { "VÆLITH Book" },
                                                    author = bookAuthor.ifBlank { "VÆLITH Author" },
                                                    languageTag = if (com.moryjin.moriyumi.core.model.VaelithI18n.activeLanguageTag.startsWith("ar", ignoreCase = true)) "ar" else "en",
                                                    chapters = fullNotes.mapIndexed { i, n ->
                                                        BookChapterRef(n.id, n.title, i, wordCount = n.wordCount)
                                                    },
                                                )
                                                val epubBytes = VaelithEpub3Compiler.compileToBytes(project, fullNotes)
                                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                val out = File(dir, "Vaelith_Book_${System.currentTimeMillis()}.epub").apply {
                                                    writeBytes(epubBytes)
                                                }
                                                out to ProseRadarAnalyzer.analyze(fullNotes.first().content)
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(context, file, "application/epub+zip", tr("مشاركة الكتاب الإلكتروني")).getOrThrow()
                                            statusMessage = trf("تم تجهيز الكتاب بنجاح (%1\$s فصول · %2\$s كلمة في الفصل الأول) ✨", fullNotes.size, radar.wordCount)
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: tr("تعذر حفظ ملف الكتاب")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("تصدير الكتاب الآن"))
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
                                    tr("تصدير PDF بتصميمك الخاص"),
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
                                Text(trf("الشفافية: %1\$s%%", (watermarkOpacity * 100).toInt()), style = MaterialTheme.typography.labelSmall, color = c.muted)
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
                                        runCatching {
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
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(context, pdf, "application/pdf", tr("مشاركة PDF انتقائي")).getOrThrow()
                                            statusMessage = tr("تم إنشاء PDF الانتقائي بنجاح ✨")
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: tr("تعذر حفظ ملف الكتاب")
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("تصدير آخر ملاحظة كملف PDF"))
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
                                tr("دمج وقص ملفات PDF"),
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
                                    onClick = {
                                        vm.markExternalPickerOrShareInFlight()
                                        pdfMergeLauncher.launch(arrayOf("application/pdf"))
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr("دمج ملفات PDF"))
                                }
                                OutlinedButton(
                                    onClick = {
                                        vm.markExternalPickerOrShareInFlight()
                                        pdfSplitLauncher.launch(arrayOf("application/pdf"))
                                    },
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
                                    tr("خطوطك المخصّصة"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    vm.markExternalPickerOrShareInFlight()
                                    fontPickerLauncher.launch(arrayOf("*/*"))
                                },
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
                                            vm.setActiveCustomFontId(if (isFontSelected) "" else font.id)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = (if (isFontSelected) "✓ " else "") + "${font.displayName} (${font.format})" + (if (isFontSelected) " · ${tr("مفعّل في المحرر")}" else ""),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isFontSelected) c.primary else c.foreground,
                                        )
                                        IconButton(
                                            onClick = {
                                                if (isDecoySession) return@IconButton
                                                scope.launch {
                                                    withContext(Dispatchers.IO) {
                                                        VaelithCustomFontManager.deleteFont(context, font.id)
                                                    }
                                                    installedFonts = withContext(Dispatchers.IO) {
                                                        VaelithCustomFontManager.listInstalledFonts(context)
                                                    }
                                                    if (selectedCustomFontId == font.id) {
                                                        vm.setActiveCustomFontId("")
                                                    }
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
                                    tr("استيراد من تطبيقات أخرى"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            Text(
                                tr("انقل ملاحظاتك بسهولة من Google Keep أو Notion أو Obsidian أو أي ملف نصي مباشرة على جهازك."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            Button(
                                onClick = {
                                    vm.markExternalPickerOrShareInFlight()
                                    universalImportLauncher.launch(arrayOf("*/*"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("اختيار ملف للاستيراد"))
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
                                    tr("مشاركة الملاحظة برمز سريع"),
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
                                            val clip = ClipData.newPlainText("VaelithNoteCode", code).apply {
                                                description.extras = android.os.PersistableBundle().apply {
                                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                                        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                                    } else {
                                                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                                                    }
                                                }
                                            }
                                            cm?.setPrimaryClip(clip)
                                            Toast.makeText(context, tr("تم نسخ رمز المشاركة ✨"), Toast.LENGTH_SHORT).show()
                                        }.onFailure { err -> statusMessage = err.message }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("نسخ رمز لآخر ملاحظة"))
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
                                label = { Text(tr("الصق رمز المشاركة هنا")) },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    val rawCode = qrInputCode
                                    scope.launch {
                                        val decoded = withContext(Dispatchers.Default) {
                                            OfflineQrNoteCodec.decode(rawCode)
                                        }
                                        decoded.onSuccess { payload ->
                                            val note = NoteItem(
                                                id = UUID.randomUUID().toString(),
                                                title = payload.title.ifBlank { tr("ملاحظة مستوردة") },
                                                content = payload.content,
                                            )
                                            vm.importUniversalNotes(listOf(note))
                                            qrInputCode = ""
                                            statusMessage = if (payload.truncated) {
                                                tr("تم استيراد الملاحظة بنجاح ✨ (تنبيه: تم اقتطاع جزء من النص الأصلي بسبب سعة رمز QR)")
                                            } else {
                                                tr("تم استيراد الملاحظة بنجاح ✨")
                                            }
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: tr("الرمز غير صالح.")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(tr("استيراد الملاحظة من الرمز"))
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
                                    tr("الحاسبة والمعادلات"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.foreground,
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                OutlinedTextField(
                                    value = mathExpr,
                                    onValueChange = { mathExpr = it },
                                    label = { Text(tr("اكتب عملية حسابية")) },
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
                                    label = { Text(tr("اكتب معادلة رياضية")) },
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
