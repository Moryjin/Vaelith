package com.moryjin.moriyumi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.model.CounterUnitMode
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset
import com.moryjin.moriyumi.core.model.VaelithI18n
import com.moryjin.moriyumi.core.model.VaelithLanguage
import com.moryjin.moriyumi.core.model.VaelithMotionPreset
import com.moryjin.moriyumi.core.model.WritingPaperTint
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierEmptyState
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.components.tactilePressScale
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import com.moryjin.moriyumi.ui.screens.settings.SettingsCalmSearchAndCategoriesBar
import com.moryjin.moriyumi.ui.screens.settings.SettingsExpandableGroupCard
import com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory
import com.moryjin.moriyumi.ui.screens.settings.SettingsQuickEssentialsCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class SettingsGroupId {
    IDENTITY_LANG,
    WRITING_PDF,
    MOTION_FOCUS,
    SECURITY,
    BACKUP,
    ABOUT,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: MoriyumiViewModel,
    onOpenDrawer: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenFocusTimer: () -> Unit = {},
    onOpenSoundscapes: () -> Unit = {},
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val isDecoySession by vm.isDecoySessionActive.collectAsState()

    var vaultNameInput by remember(settings.vaultName, settings.appLanguage) { mutableStateOf(tr(settings.vaultName)) }
    var currentPinInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var pinBusy by remember { mutableStateOf(false) }
    var generatedRecoveryKey by remember { mutableStateOf<String?>(null) }
    var showRecoveryConfirmDialog by remember { mutableStateOf(false) }
    var bioToggle by remember(settings.biometricEnabled) { mutableStateOf(settings.biometricEnabled) }
    var autoLockMin by remember(settings.autoLockMinutes) { mutableIntStateOf(settings.autoLockMinutes) }

    var backupPass by remember { mutableStateOf("") }
    var backupFeedback by remember { mutableStateOf("") }
    var pendingExportPayload by remember { mutableStateOf<String?>(null) }
    var pendingRestoreRaw by remember { mutableStateOf<String?>(null) }
    var pendingVaultUnlockAction by remember { mutableStateOf<String?>(null) }
    var showNoticesDialog by remember { mutableStateOf(false) }
    var restoreUnlockPinInput by remember { mutableStateOf("") }
    var restoreUnlockBusy by remember { mutableStateOf(false) }
    var settingsSearchQuery by remember { mutableStateOf("") }
    var settingsCategory by remember { mutableStateOf(SettingsHubCategory.ALL) }
    var decoyPinInput by remember { mutableStateOf("") }

    // Collapsible group state (collapsed by default in ALL for a calm, uncluttered Apple-Settings experience)
    val expandedGroups = remember { mutableStateMapOf<SettingsGroupId, Boolean>() }
    fun toggleGroup(id: SettingsGroupId) {
        expandedGroups[id] = !(expandedGroups[id] ?: false)
    }

    // Hoisted ActivityResultLaunchers (never inside LazyColumn items)
    val safMirrorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        scope.launch {
            vm.mirrorVaultMarkdownToSafFolder(treeUri)
                .onSuccess { cnt ->
                    backupFeedback = trf("تمت مزامنة %1\$s ملاحظة داخل المجلد المحلي بنجاح", cnt)
                }
                .onFailure { err ->
                    backupFeedback = trf("تعذرت المزامنة المحلية: %1\$s", err.message)
                }
        }
    }

    val importVaelithPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val rawBytes = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        com.moryjin.moriyumi.media.VaelithCustomFontManager.readStreamBounded(stream, 60 * 1024 * 1024)
                    } ?: error(tr("الملف فارغ"))
                }
                vm.importVaelithPackageBytes(rawBytes, backupPass.ifBlank { null }).getOrThrow()
            }.onSuccess {
                backupFeedback = tr("تم استيراد الملاحظة وإضافتها إلى خزنتك بنجاح.")
                Toast.makeText(context, tr("تم استيراد الملاحظة بنجاح"), Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                backupFeedback = err.message ?: tr("تعذر فتح الملف — تأكد من كلمة المرور إن كان محمياً")
            }
        }
    }

    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val prebuilt = pendingExportPayload
        pendingExportPayload = null
        if (uri == null) return@rememberLauncherForActivityResult
        if (prebuilt == null) {
            backupFeedback = trf("تعذر حفظ النسخة: %1\$s", tr("يرجى المحاولة مرة أخرى"))
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(prebuilt.toByteArray(Charsets.UTF_8)) }
                        ?: error(tr("تعذر فتح الملف للحفظ"))
                }
                backupFeedback = if (backupPass.isNotBlank()) tr("تم حفظ النسخة الاحتياطية المشفّرة بنجاح.") else tr("تم حفظ ملف النسخة الاحتياطية بنجاح.")
            }.onFailure {
                backupFeedback = trf("تعذر حفظ النسخة: %1\$s", it.message ?: tr("خطأ غير متوقع"))
            }
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            var loadedRaw: String? = null
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        com.moryjin.moriyumi.IntentInputValidator
                            .readBoundedUtf8Text(stream, com.moryjin.moriyumi.IntentInputValidator.MAX_BACKUP_IMPORT_BYTES)
                            .getOrThrow()
                    } ?: error(tr("الملف فارغ"))
                }
                loadedRaw = raw
                vm.importBackupJson(raw, backupPass.ifBlank { null }).getOrThrow()
            }.onSuccess { restoredCount ->
                backupFeedback = trf("تمت استعادة النسخة الاحتياطية بنجاح (%1\$s ملاحظة).", restoredCount)
                Toast.makeText(context, trf("تمت الاستعادة بنجاح (%1\$s ملاحظة)", restoredCount), Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                val rawSnapshot = loadedRaw
                val needsVaultUnlock = err is com.moryjin.moriyumi.viewmodel.VaultLockedForRestoreException
                if (rawSnapshot != null && needsVaultUnlock && settings.securityEnabled && !vm.storage.secretKeyManager.isUnlocked()) {
                    pendingRestoreRaw = rawSnapshot
                    restoreUnlockPinInput = ""
                } else {
                    backupFeedback = err.message ?: tr("تعذرت استعادة الملف — تأكد من كلمة المرور.")
                }
            }
        }
    }

    val obsidianZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        vm.exportVaultAsObsidianZip(out)
                    } ?: error(tr("تعذر إنشاء ملف ZIP"))
                }
                backupFeedback = tr("تم تصدير كامل الخزنة كملفات Markdown (.zip) متوافقة مع Obsidian!")
            }.onFailure {
                backupFeedback = trf("تعذر تصدير ZIP: %1\$s", it.message ?: tr("خطأ غير متوقع"))
            }
        }
    }

    val activeQuery = settingsSearchQuery.trim().lowercase()
    val queryTokens = remember(activeQuery) {
        if (activeQuery.isBlank()) emptyList() else activeQuery.split(Regex("\\s+")).filter { it.isNotBlank() }
    }

    fun matchesGroup(categories: Set<SettingsHubCategory>, localizedTerms: String): Boolean {
        if (queryTokens.isNotEmpty()) {
            val haystack = buildString {
                categories.forEach {
                    append(tr(it.labelAr)).append(' ')
                    append(it.labelAr).append(' ')
                    append(it.keywords).append(' ')
                }
                append(localizedTerms)
            }.lowercase()
            return queryTokens.all { haystack.contains(it) }
        }
        return settingsCategory == SettingsHubCategory.ALL || settingsCategory in categories
    }

    fun isGroupExpanded(id: SettingsGroupId, categories: Set<SettingsHubCategory>): Boolean {
        if (queryTokens.isNotEmpty()) return true
        if (settingsCategory != SettingsHubCategory.ALL && settingsCategory in categories) return true
        return expandedGroups[id] ?: false
    }

    val showIdentityLang = matchesGroup(
        setOf(SettingsHubCategory.WORKSPACE, SettingsHubCategory.APPEARANCE),
        "${tr("هوية الخزنة واللغة")} ${tr("اسم الخزنة")} ${tr("لغة التطبيق")} ${tr("إنجازات هادئة بلا مقاطعة")} vault name language locale rtl achievements quiet",
    )
    val showWritingPdf = matchesGroup(
        setOf(SettingsHubCategory.WRITING_SOUND, SettingsHubCategory.APPEARANCE),
        "${tr("الكتابة والورق وPDF")} ${tr("الوضع البسيط")} ${tr("طلب العنوان قبل فتح الملاحظة")} ${tr("وحدة عدّاد الكتابة والشجرة")} ${tr("لون صفحة الرواية (مريح للعين)")} ${tr("طريقة تقليب صفحات PDF")} font size simple title counter words characters paper tint flip scroll book",
    )
    val showMotionFocus = matchesGroup(
        setOf(SettingsHubCategory.WORKSPACE, SettingsHubCategory.WRITING_SOUND),
        "${tr("الحركة والصوت والتركيز")} ${tr("شريط الصوت العائم")} ${tr("سلاسة الحركة واهتزاز اللمس")} ${tr("أصوات التركيز")} ${tr("المؤقت والهدف اليومي")} ${tr("إعادة جولة المساعد")} motion haptics reduce battery notch floating sound timer streak goal tour",
    )
    val showSecurity = matchesGroup(
        setOf(SettingsHubCategory.PRIVACY),
        "${tr("خزنة الأمان والقفل")} ${tr("السماح بفتح القفل بالبصمة")} ${tr("مفتاح الاسترداد")} ${tr("رمز المساحة البديلة (اختياري)")} lock pin biometric decoy recovery autolock offline recents privacy security",
    )
    val showBackup = matchesGroup(
        setOf(SettingsHubCategory.BACKUP),
        "${tr("النسخ الاحتياطي والاستيراد")} ${tr("استيراد ملاحظة من ملف فاليث")} ${tr("مزامنة مع مجلد محلي على الجهاز")} ${tr("المجلدات والوسوم")} ${tr("سلة المحذوفات")} backup restore drive obsidian zip saf mirror sync share folders trash vaelith",
    )
    val showAbout = matchesGroup(
        setOf(SettingsHubCategory.ABOUT),
        "${tr("التحديثات وحول فاليث")} ${tr("التحقق من التحديثات")} ${tr("عن فاليث (VÆLITH) والمطوّر والمساهمين")} بارنيس علي السعداوي حسن الوحيشي سفيان اكنير مروان محمد أمين موسى علي about update version credits",
    )
    val showEssentials = queryTokens.isEmpty() && (
        settingsCategory == SettingsHubCategory.ALL ||
            settingsCategory == SettingsHubCategory.WORKSPACE ||
            settingsCategory == SettingsHubCategory.APPEARANCE
        )
    val anyVisible = showEssentials || showIdentityLang || showWritingPdf || showMotionFocus || showSecurity || showBackup || showAbout

    // Live Badges for Collapsed Headers
    val activeLang = VaelithLanguage.selectableLanguages.firstOrNull {
        settings.appLanguage.equals(it.tag, ignoreCase = true)
    } ?: VaelithLanguage.SYSTEM
    val identityBadge = "${tr(settings.vaultName)} · ${if (activeLang == VaelithLanguage.SYSTEM) tr("تلقائي") else activeLang.nativeLabel}"
    val writingBadge = "\u2066${settings.fontSizeSp.toInt()} pt\u2069 · ${tr(settings.resolvedWritingPaperTint.labelAr)}"
    val motionBadge = "${tr("حركة")}: ${tr(settings.resolvedMotionPreset.labelAr)} · ${tr("لمس")}: ${tr(settings.resolvedHapticsPreset.labelAr)}"
    val securityBadge = if (settings.securityEnabled) {
        if (settings.autoLockMinutes <= 0) tr("مفعّل · فوري") else trf("مفعّل · %1\$s د", settings.autoLockMinutes)
    } else {
        tr("خزنة محلية نقية بدون إنترنت")
    }
    val backupBadge = if (settings.lastDriveBackupAtMs > 0L) {
        val lastStr = remember(settings.lastDriveBackupAtMs) {
            SimpleDateFormat("yyyy/MM/dd", Locale.US).format(Date(settings.lastDriveBackupAtMs))
        }
        "Drive · \u2066$lastStr\u2069"
    } else {
        "${tr("حفظ نسخة")} · Drive · Obsidian"
    }
    val aboutBadge = if (VaelithI18n.isRtl) {
        MoriyumiReleaseInfo.DISPLAY_TAG_AR
    } else {
        "${MoriyumiReleaseInfo.BRAND_NAME} v${MoriyumiReleaseInfo.VERSION_NAME} «${MoriyumiReleaseInfo.CODENAME_EN}»"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        AtelierTopBar(
            title = tr("الإعدادات والخزنة"),
            subtitle = tr("خزنة محلية 100% بلا إنترنت · خصوصية كاملة"),
            leading = {
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.size(42.dp),
                ) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = tr("مستكشف الخزنة"), tint = c.foreground)
                    }
                }
            },
        )

        // Recovery Key Confirmation & One-Time Display Dialogs
        if (showRecoveryConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showRecoveryConfirmDialog = false },
                containerColor = c.surface,
                title = { Text(tr("تحذير هام — مفتاح الاسترداد"), color = c.foreground) },
                text = {
                    Text(
                        text = tr("يسمح لك مفتاح الاسترداد باسترجاع ملاحظاتك السرية المحمية إذا نسيت الرمز السري.\n\nتنبيه مهم: احفظه في مكان آمن خارج الجهاز؛ نسيان الرمز السري وفقدان مفتاح الاسترداد معاً يعني تعذر استرجاع الملاحظات السرية نهائياً."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showRecoveryConfirmDialog = false
                            if (settings.securityEnabled && !vm.storage.secretKeyManager.isUnlocked()) {
                                pendingVaultUnlockAction = "RECOVERY"
                                restoreUnlockPinInput = ""
                                return@Button
                            }
                            scope.launch {
                                vm.enableRecoveryKey()
                                    .onSuccess { key -> generatedRecoveryKey = key }
                                    .onFailure { err ->
                                        Toast.makeText(context, err.message ?: tr("افتح الخزنة بالرمز السري أولاً"), Toast.LENGTH_LONG).show()
                                    }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text(tr("أفهم — ولّد المفتاح")) }
                },
                dismissButton = {
                    TextButton(onClick = { showRecoveryConfirmDialog = false }) { Text(tr("إلغاء"), color = c.muted) }
                },
            )
        }
        val recKey = generatedRecoveryKey
        if (recKey != null) {
            androidx.compose.runtime.DisposableEffect(recKey) {
                vm.acquireSensitiveScreenFlag()
                onDispose { vm.releaseSensitiveScreenFlag() }
            }
            AlertDialog(
                onDismissRequest = { generatedRecoveryKey = null },
                containerColor = c.surface,
                title = { Text(tr("مفتاح الاسترداد الخاص بك (يُعرض مرة واحدة)"), color = c.primary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = tr("احتفظ بهذا المفتاح في مكان آمن الآن ولن يُعرض مجدداً:"),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.background,
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = recKey,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = ClipData.newPlainText("Vaelith Recovery Key", recKey).apply {
                                description.extras = android.os.PersistableBundle().apply {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true)
                                    } else {
                                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                                    }
                                }
                            }
                            cm?.setPrimaryClip(clip)
                            Toast.makeText(context, tr("تم نسخ مفتاح الاسترداد كعنصر حساس"), Toast.LENGTH_SHORT).show()
                            generatedRecoveryKey = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                    ) { Text(tr("نسخ وإغلاق")) }
                },
                dismissButton = {
                    TextButton(onClick = { generatedRecoveryKey = null }) { Text(tr("إغلاق"), color = c.muted) }
                },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Tier 1: Search & Single-Row Category Pills
            item(key = "search_bar") {
                SettingsCalmSearchAndCategoriesBar(
                    query = settingsSearchQuery,
                    onQueryChange = { settingsSearchQuery = it },
                    selectedCategory = settingsCategory,
                    onSelectCategory = { settingsCategory = it },
                    onOpenSoundscapes = onOpenSoundscapes,
                )
            }

            // Tier 2: Calm Everyday Essentials (Workspace Style + 6 Compact Theme Swatches + Language & Lock Status)
            if (showEssentials) {
                item(key = "quick_essentials") {
                    SettingsQuickEssentialsCard(
                        settings = settings,
                        onSelectProfile = { vm.setWorkspaceProfile(it) },
                        onSelectTheme = { vm.setThemeMode(it) },
                        onTapLanguage = {
                            settingsCategory = SettingsHubCategory.WORKSPACE
                            expandedGroups[SettingsGroupId.IDENTITY_LANG] = true
                        },
                        onTapSecurity = {
                            settingsCategory = SettingsHubCategory.PRIVACY
                            expandedGroups[SettingsGroupId.SECURITY] = true
                        },
                    )
                }
            }

            // Empty Search State
            if (!anyVisible) {
                item(key = "empty_search") {
                    AtelierEmptyState(
                        title = tr("لا توجد إعدادات مطابقة"),
                        subtitle = tr("جرّب كلمة أخرى مثل: قفل، خط، مظهر، صوت، أو نسخ احتياطي."),
                        actionLabel = tr("مسح البحث"),
                        onAction = {
                            settingsSearchQuery = ""
                            settingsCategory = SettingsHubCategory.ALL
                        },
                    )
                }
            }

            // Tier 3 — Group 1: Vault Identity, Language & Quiet Achievements
            if (showIdentityLang) {
                val cats = setOf(SettingsHubCategory.WORKSPACE, SettingsHubCategory.APPEARANCE)
                item(key = "grp_identity_lang") {
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.Translate,
                        title = tr("هوية الخزنة واللغة"),
                        badge = identityBadge,
                        expanded = isGroupExpanded(SettingsGroupId.IDENTITY_LANG, cats),
                        onToggle = { toggleGroup(SettingsGroupId.IDENTITY_LANG) },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = vaultNameInput,
                                onValueChange = { vaultNameInput = it },
                                label = { Text(tr("اسم الخزنة")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    vm.setVaultName(vaultNameInput)
                                    Toast.makeText(context, tr("تم تحديث اسم الخزنة"), Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            ) { Text(tr("حفظ")) }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(tr("اختر لغة الواجهة المفضلة لديك (يتغيّر الاتجاه والنصوص فوراً)"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            VaelithLanguage.selectableLanguages.forEach { lang ->
                                val selected = settings.appLanguage.equals(lang.tag, ignoreCase = true)
                                val interaction = remember { MutableInteractionSource() }
                                val chipBg by animateColorAsState(
                                    targetValue = if (selected) c.primary.copy(alpha = 0.18f) else c.background.copy(alpha = 0.55f),
                                    animationSpec = tween(180),
                                    label = "langBg",
                                )
                                val chipBorder by animateColorAsState(
                                    targetValue = if (selected) c.primary else c.border,
                                    animationSpec = tween(180),
                                    label = "langBorder",
                                )
                                val chipText by animateColorAsState(
                                    targetValue = if (selected) c.primary else c.foreground,
                                    animationSpec = tween(180),
                                    label = "langText",
                                )
                                Surface(
                                    onClick = { vm.setAppLanguage(lang.tag) },
                                    interactionSource = interaction,
                                    modifier = Modifier.tactilePressScale(interaction, pressedScale = 0.94f),
                                    shape = RoundedCornerShape(12.dp),
                                    color = chipBg,
                                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, chipBorder),
                                ) {
                                    Text(
                                        text = if (lang == VaelithLanguage.SYSTEM) tr("تلقائي (لغة النظام)") else lang.nativeLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = chipText,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        SettingsSwitchRow(
                            title = tr("إنجازات هادئة بلا مقاطعة"),
                            subtitle = tr("تفتح الإنجازات بصمت في صالة الإنجازات دون تنبيهات أثناء الكتابة"),
                            checked = settings.quietAchievements,
                            onCheckedChange = { vm.setQuietAchievements(it) },
                        )
                    }
                }
            }

            // Tier 3 — Group 2: Writing, Font Size, Paper Tint & PDF Flip
            if (showWritingPdf) {
                val cats = setOf(SettingsHubCategory.WRITING_SOUND, SettingsHubCategory.APPEARANCE)
                item(key = "grp_writing_pdf") {
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.EditNote,
                        title = tr("الكتابة والورق وPDF"),
                        badge = writingBadge,
                        expanded = isGroupExpanded(SettingsGroupId.WRITING_PDF, cats),
                        onToggle = { toggleGroup(SettingsGroupId.WRITING_PDF) },
                    ) {
                        var draftFontSizeSp by remember(settings.fontSizeSp) { mutableStateOf(settings.fontSizeSp) }
                        Text(trf("حجم خط المحرّر: %1\$s", draftFontSizeSp.toInt()), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Slider(
                            value = draftFontSizeSp,
                            onValueChange = { draftFontSizeSp = it },
                            onValueChangeFinished = { vm.setFontSize(draftFontSizeSp) },
                            valueRange = 13f..28f,
                            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary),
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        SettingsSwitchRow(
                            title = tr("الوضع البسيط"),
                            subtitle = tr("واجهة هادئة تركز على الكتابة والمجلدات وتخفي الأدوات المتقدمة"),
                            checked = settings.simpleModeEnabled,
                            onCheckedChange = { vm.setSimpleMode(it) },
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        SettingsSwitchRow(
                            title = tr("طلب العنوان قبل فتح الملاحظة"),
                            subtitle = tr("اكتب عنوان الملاحظة أو الفصل أولاً ثم ادخل للكتابة مباشرة"),
                            checked = settings.askTitleBeforeNewNote,
                            onCheckedChange = { vm.setAskTitleBeforeNewNote(it) },
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(tr("وحدة عدّاد الكتابة والشجرة"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(modifier = Modifier.height(6.dp))
                        val activeCounter = settings.resolvedCounterUnitMode
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CounterUnitMode.entries.forEach { mode ->
                                val active = activeCounter == mode
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) c.primary.copy(alpha = 0.18f) else c.background.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { vm.setCounterUnitMode(mode) },
                                ) {
                                    Text(
                                        text = if (mode == CounterUnitMode.BOTH) tr("كلمات وحروف") else tr(mode.labelAr),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primary else c.foreground,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.FormatColorFill, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Text(tr("لون صفحة الرواية (مريح للعين)"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val activeTint = settings.resolvedWritingPaperTint
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            WritingPaperTint.entries.forEach { tint ->
                                val active = activeTint == tint
                                val swatchBg = if (tint.bgHex.isBlank()) c.surface else parseHexColor(tint.bgHex, c.surface)
                                val swatchFg = if (tint.textHex.isBlank()) c.foreground else parseHexColor(tint.textHex, c.foreground)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = swatchBg,
                                    border = BorderStroke(if (active) 2.dp else 1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { vm.setWritingPaperTint(tint) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (active) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.primary, modifier = Modifier.size(13.dp))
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

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                            Text(tr("طريقة تقليب صفحات PDF"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                true to tr("تقليب عرضي ككتاب"),
                                false to tr("تمرير طولي مستمر"),
                            ).forEach { (isHoriz, label) ->
                                val active = settings.pdfFlipHorizontal == isHoriz
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) c.primary.copy(alpha = 0.18f) else c.background.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { vm.setPdfFlipHorizontal(isHoriz) },
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primary else c.foreground,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Tier 3 — Group 3: Motion, Haptics, Floating Audio Bar & Focus Timer
            if (showMotionFocus) {
                val cats = setOf(SettingsHubCategory.WORKSPACE, SettingsHubCategory.WRITING_SOUND)
                item(key = "grp_motion_focus") {
                    val curMotion = settings.resolvedMotionPreset
                    val curHaptics = settings.resolvedHapticsPreset
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.Vibration,
                        title = tr("الحركة والصوت والتركيز"),
                        badge = motionBadge,
                        expanded = isGroupExpanded(SettingsGroupId.MOTION_FOCUS, cats),
                        onToggle = { toggleGroup(SettingsGroupId.MOTION_FOCUS) },
                        accentColor = c.secondary,
                    ) {
                        SettingsSwitchRow(
                            title = tr("شريط الصوت العائم"),
                            subtitle = tr("يُظهر الصوت الشغّال أعلى الشاشة لإيقافه بلمسة واحدة"),
                            checked = settings.interactiveNotchEnabled,
                            onCheckedChange = {
                                VaelithHaptics.tick(view, curHaptics)
                                vm.setInteractiveNotchEnabled(it)
                            },
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(tr("سلاسة الحركة واهتزاز اللمس"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            VaelithMotionPreset.entries.forEach { mp ->
                                val active = curMotion == mp
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.primary.copy(alpha = 0.20f) else c.background.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            VaelithHaptics.tick(view, curHaptics)
                                            vm.setMotionPreset(mp)
                                        },
                                ) {
                                    Text(
                                        text = "${tr("حركة")}: ${tr(mp.labelAr)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) c.primary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            VaelithHapticsPreset.entries.forEach { hp ->
                                val active = curHaptics == hp
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.secondary.copy(alpha = 0.20f) else c.background.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            VaelithHaptics.confirm(view, hp)
                                            vm.setHapticsPreset(hp)
                                        },
                                ) {
                                    Text(
                                        text = "${tr("لمس")}: ${tr(hp.labelAr)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) c.secondary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(
                            onClick = onOpenSoundscapes,
                            border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = c.secondary, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("فتح أصوات التركيز والمزاج"), color = c.secondary, fontWeight = FontWeight.SemiBold)
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = c.border.copy(alpha = 0.45f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("مؤقت الكتابة الصارم، الهدف اليومي، ومساعد الجولة"), style = MaterialTheme.typography.labelLarge, color = c.foreground)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = tr("اضبط هدفك اليومي للكلمات والتصعيد التلقائي والسلسلة، وخصّص رسالة العودة للكتابة في المؤقت، أو أعد تشغيل جولة المساعد التعريفية."),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenFocusTimer,
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(tr("المؤقت والهدف اليومي"), style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = { vm.replayOnboardingTour() },
                                border = BorderStroke(1.dp, c.secondary),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(tr("إعادة جولة المساعد"), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                            }
                        }
                    }
                }
            }

            // Tier 3 — Group 4: Security Vault, Offline Shield, Instant Lock Prefs, Recovery & Decoy PIN
            if (showSecurity) {
                val cats = setOf(SettingsHubCategory.PRIVACY)
                item(key = "grp_security") {
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.Security,
                        title = tr("خزنة الأمان والقفل"),
                        badge = securityBadge,
                        expanded = isGroupExpanded(SettingsGroupId.SECURITY, cats),
                        onToggle = { toggleGroup(SettingsGroupId.SECURITY) },
                        accentColor = if (settings.securityEnabled) c.primary else c.secondary,
                    ) {
                        // Offline 100% Privacy Shield Pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = c.secondarySoft,
                            border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.secondary, modifier = Modifier.size(20.dp))
                                Text(
                                    text = tr("لا يطلب فاليث (VÆLITH) أي إذن للاتصال بالإنترنت. جميع ملاحظاتك وروابطك ورسومك المعرفية تبقى على جهازك وحدك."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.foreground,
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (settings.securityEnabled) {
                                trf("القفل مفعّل — ملاحظاتك محمية بتشفير كامل على جهازك، والقفل التلقائي بعد %1\$s دقيقة.", settings.autoLockMinutes)
                            } else {
                                tr("أنشئ رمزاً سرياً (6 إلى 12 رقم) لحماية ملاحظاتك السرية، مع دعم البصمة والقفل التلقائي.")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        if (settings.securityEnabled && settings.pinUpgradeRecommended) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = tr("توصية أمنية: رمزك الحالي أقصر من 6 أرقام — يُنصح بتحديثه إلى 6 أرقام على الأقل لحماية أقوى."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.primary,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        // Instant Biometric & Auto-Lock Controls (save immediately when lock is active!)
                        SettingsSwitchRow(
                            title = tr("السماح بفتح القفل بالبصمة"),
                            subtitle = tr("عند تفعيل القفل تُخفى معاينة التطبيق في قائمة التطبيقات الأخيرة على أندرويد 13+ مع إبقاء لقطات الشاشة مسموحة."),
                            checked = bioToggle,
                            onCheckedChange = { checked ->
                                if (settings.securityEnabled && checked && !vm.storage.secretKeyManager.isUnlocked()) {
                                    pendingVaultUnlockAction = "BIOMETRIC_ON"
                                    restoreUnlockPinInput = ""
                                    return@SettingsSwitchRow
                                }
                                bioToggle = checked
                                if (settings.securityEnabled) {
                                    scope.launch {
                                        val ok = vm.setBiometricEnabledDirect(checked)
                                        if (!ok) {
                                            bioToggle = settings.biometricEnabled
                                            Toast.makeText(context, tr("يرجى استخدام الرمز السري لإعادة مزامنة البصمة"), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            },
                        )
                        if (settings.securityEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { vm.lockNow() },
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("قفل الخزنة الآن"), color = c.primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to tr("فوري"), 1 to tr("١ د"), 5 to tr("٥ د"), 15 to tr("١٥ د")).forEach { (m, lbl) ->
                                val sel = autoLockMin == m
                                OutlinedButton(
                                    onClick = {
                                        autoLockMin = m
                                        if (settings.securityEnabled) {
                                            vm.setAutoLockMinutesDirect(m)
                                        }
                                    },
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) { Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.muted) }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        if (settings.securityEnabled) {
                            OutlinedTextField(
                                value = currentPinInput,
                                onValueChange = { currentPinInput = it.filter { ch -> ch.isDigit() }.take(12) },
                                label = { Text(tr("الرمز السري الحالي (مطلوب للتعديل أو الإيقاف)")) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { pinInput = it.filter { ch -> ch.isDigit() }.take(12) },
                            label = { Text(tr("رمز سري جديد (6 إلى 12 رقم)")) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !pinBusy,
                                onClick = {
                                    if (pinInput.length < 6) {
                                        Toast.makeText(context, tr("الرمز السري الجديد يجب أن يتكون من 6 أرقام على الأقل"), Toast.LENGTH_SHORT).show()
                                    } else {
                                        pinBusy = true
                                        scope.launch {
                                            val res = vm.configurePinLock(
                                                newPin = pinInput,
                                                biometricEnabled = bioToggle,
                                                autoLockMinutes = autoLockMin,
                                                currentPin = currentPinInput.ifBlank { null },
                                            )
                                            pinBusy = false
                                            res.onSuccess {
                                                currentPinInput = ""
                                                pinInput = ""
                                                Toast.makeText(context, tr("تم تفعيل/تحديث خزنة الأمان بنجاح"), Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: tr("تعذر تحديث الرمز"), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                modifier = Modifier.weight(1f),
                            ) { Text(if (pinBusy) tr("جارٍ التشفير...") else if (settings.securityEnabled) tr("تحديث الرمز") else tr("تفعيل القفل")) }
                            if (settings.securityEnabled) {
                                OutlinedButton(
                                    enabled = !pinBusy,
                                    onClick = {
                                        pinBusy = true
                                        scope.launch {
                                            val res = vm.disableSecurityLock(currentPinInput)
                                            pinBusy = false
                                            res.onSuccess {
                                                currentPinInput = ""
                                                pinInput = ""
                                                Toast.makeText(context, tr("تم إيقاف القفل بنجاح"), Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: tr("الرمز الحالي مطلوب للإيقاف"), Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    border = BorderStroke(1.dp, c.error),
                                ) { Text(tr("إيقاف"), color = c.error) }
                            }
                        }

                        if (settings.securityEnabled) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                enabled = !pinBusy,
                                onClick = { showRecoveryConfirmDialog = true },
                                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (settings.recoveryKeyEnabled) tr("إعادة توليد مفتاح الاسترداد الاختياري") else tr("تفعيل مفتاح استرداد اختياري للطوارئ"),
                                    color = c.secondary,
                                )
                            }

                            if (!isDecoySession) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = c.border.copy(alpha = 0.45f))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = tr("رمز المساحة البديلة (اختياري)"),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.foreground,
                                )
                                Text(
                                    text = if (settings.decoyPinHashHex.isNotBlank()) {
                                        tr("مفعّل — عند إدخاله في شاشة القفل يفتح التطبيق مساحة فارغة وهادئة دون مساس بملاحظاتك الأصلية.")
                                    } else {
                                        tr("عند إدخال هذا الرمز في شاشة القفل، يُفتح التطبيق على مساحة فارغة لإخفاء ملاحظاتك الخاصة دون حذفها.")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.muted,
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = decoyPinInput,
                                    onValueChange = { decoyPinInput = it.filter { ch -> ch.isDigit() }.take(12) },
                                    label = { Text(tr("رمز بديل (4 إلى 12 رقم)")) },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        enabled = decoyPinInput.length >= 4 && !pinBusy,
                                        onClick = {
                                            pinBusy = true
                                            scope.launch {
                                                val res = vm.configureDecoyPin(decoyPinInput)
                                                pinBusy = false
                                                res.onSuccess {
                                                    decoyPinInput = ""
                                                    Toast.makeText(context, tr("تم حفظ رمز المساحة البديلة"), Toast.LENGTH_SHORT).show()
                                                }.onFailure { err ->
                                                    Toast.makeText(context, err.message ?: tr("تعذر حفظ الرمز البديل"), Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.65f)),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = if (settings.decoyPinHashHex.isNotBlank()) tr("تحديث الرمز البديل") else tr("حفظ الرمز البديل"),
                                            color = c.primary,
                                        )
                                    }
                                    if (settings.decoyPinHashHex.isNotBlank()) {
                                        OutlinedButton(
                                            enabled = !pinBusy,
                                            onClick = {
                                                vm.clearDecoyPin()
                                                decoyPinInput = ""
                                                Toast.makeText(context, tr("تمت إزالة رمز المساحة البديلة"), Toast.LENGTH_SHORT).show()
                                            },
                                            border = BorderStroke(1.dp, c.error.copy(alpha = 0.65f)),
                                        ) {
                                            Text(tr("إزالة"), color = c.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tier 3 — Group 5: Backup, Drive, Obsidian ZIP, SAF Mirror, .vaelith Import & Folders/Trash
            if (showBackup) {
                val cats = setOf(SettingsHubCategory.BACKUP)
                item(key = "grp_backup") {
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.Backup,
                        title = tr("النسخ الاحتياطي والاستيراد"),
                        badge = backupBadge,
                        expanded = isGroupExpanded(SettingsGroupId.BACKUP, cats),
                        onToggle = { toggleGroup(SettingsGroupId.BACKUP) },
                    ) {
                        Text(
                            text = tr("صدّر خزنتك بملف محلي مشفّر، أو استورد ملف فاليث (.vaelith)، أو زامن مع Google Drive أو Obsidian."),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = backupPass,
                            onValueChange = { backupPass = it },
                            label = { Text(tr("كلمة مرور تشفير النسخة أو الملف (اختياري)")) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (backupFeedback.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(backupFeedback, style = MaterialTheme.typography.bodySmall, color = c.secondary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            // Pre-build payload BEFORE SAF CreateDocument opens (DocumentsUI pauses MainActivity and wipes activeDek)
                                            vm.exportBackupJson(backupPass.ifBlank { null })
                                        }.onSuccess { payload ->
                                            pendingExportPayload = payload
                                            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                            vm.markExternalPickerOrShareInFlight()
                                            exportFileLauncher.launch("vaelith-backup-$stamp.json")
                                        }.onFailure { err ->
                                            if (err is com.moryjin.moriyumi.viewmodel.VaultLockedForRestoreException && settings.securityEnabled) {
                                                pendingVaultUnlockAction = "EXPORT_FILE"
                                                restoreUnlockPinInput = ""
                                            } else {
                                                backupFeedback = trf("تعذر حفظ النسخة: %1\$s", err.message ?: tr("خطأ غير متوقع"))
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("حفظ نسخة")) }
                            OutlinedButton(
                                onClick = {
                                    vm.markExternalPickerOrShareInFlight()
                                    importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("استعادة نسخة"), color = c.foreground) }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                vm.markExternalPickerOrShareInFlight()
                                importVaelithPackageLauncher.launch(arrayOf("*/*"))
                            },
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = c.primary, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tr("استيراد ملاحظة من ملف فاليث"), color = c.primary, fontWeight = FontWeight.SemiBold)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        // Google Drive Direct Backup Card (Zero Internet Permission!)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tr("النسخ الاحتياطي عبر Google Drive"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                        Text(
                                            text = if (settings.lastDriveBackupAtMs > 0L) {
                                                val lastStr = remember(settings.lastDriveBackupAtMs) {
                                                    SimpleDateFormat("yyyy/MM/dd · HH:mm", Locale.US).format(Date(settings.lastDriveBackupAtMs))
                                                }
                                                trf("آخر نسخة إلى Drive: %1\$s", lastStr)
                                            } else {
                                                tr("ارفع نسختك المشفّرة مباشرة إلى Google Drive أو استعدها منه دون أي إذن إنترنت داخل التطبيق")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.muted,
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                                    val file = withContext(Dispatchers.IO) {
                                                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                        File(dir, "vaelith-drive-backup-$stamp.json").apply {
                                                            writeText(exported, Charsets.UTF_8)
                                                        }
                                                    }
                                                    vm.markExternalPickerOrShareInFlight()
                                                    val usedDrive = MoriyumiNoteTools.shareBackupFileToGoogleDrive(context, file).getOrThrow()
                                                    vm.recordDriveBackupSuccess()
                                                    backupFeedback = if (usedDrive) {
                                                        tr("تم فتح Google Drive — اضغط «حفظ» لإكمال رفع نسختك المشفّرة.")
                                                    } else {
                                                        tr("تم فتح نافذة المشاركة — اختر Google Drive أو أي خدمة سحابية لحفظ نسختك.")
                                                    }
                                                }.onFailure { err ->
                                                    if (err is com.moryjin.moriyumi.viewmodel.VaultLockedForRestoreException && settings.securityEnabled) {
                                                        pendingVaultUnlockAction = "EXPORT_DRIVE"
                                                        restoreUnlockPinInput = ""
                                                    } else {
                                                        backupFeedback = trf("تعذر تجهيز النسخة لـ Drive: %1\$s", err.message ?: tr("خطأ غير متوقع"))
                                                    }
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(tr("نسخ إلى Drive"), style = MaterialTheme.typography.labelMedium) }
                                    OutlinedButton(
                                        onClick = {
                                            vm.markExternalPickerOrShareInFlight()
                                            importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                        },
                                        border = BorderStroke(1.dp, c.secondary),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(tr("استعادة من Drive"), style = MaterialTheme.typography.labelMedium, color = c.secondary) }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                    vm.markExternalPickerOrShareInFlight()
                                    obsidianZipLauncher.launch("vaelith-vault-$stamp.zip")
                                },
                                border = BorderStroke(1.dp, c.secondary),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("تصدير ZIP"), style = MaterialTheme.typography.labelMedium, color = c.secondary) }
                            OutlinedButton(
                                onClick = {
                                    vm.markExternalPickerOrShareInFlight()
                                    safMirrorLauncher.launch(null)
                                },
                                border = BorderStroke(1.dp, c.primary),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("مزامنة مجلد"), style = MaterialTheme.typography.labelMedium, color = c.primary) }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                        val outFile = withContext(Dispatchers.IO) {
                                            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                            File(exportDir, "vaelith_backup_${System.currentTimeMillis()}.json").apply {
                                                writeText(exported, Charsets.UTF_8)
                                            }
                                        }
                                        vm.markExternalPickerOrShareInFlight()
                                        MoriyumiNoteTools.shareCacheFile(
                                            context = context,
                                            file = outFile,
                                            mimeType = "application/json",
                                            chooserTitle = tr("مشاركة ملف النسخة الاحتياطية"),
                                        ).getOrThrow()
                                    }.onFailure { err ->
                                        if (err is com.moryjin.moriyumi.viewmodel.VaultLockedForRestoreException && settings.securityEnabled) {
                                            pendingVaultUnlockAction = "EXPORT_SHARE"
                                            restoreUnlockPinInput = ""
                                        } else {
                                            backupFeedback = trf("تعذرت مشاركة النسخة: %1\$s", err.message)
                                        }
                                    }
                                }
                            },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("مشاركة ملف النسخة الاحتياطية"), color = c.foreground) }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = c.border.copy(alpha = 0.45f))
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenFolders, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.primary, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("المجلدات والوسوم"), style = MaterialTheme.typography.labelMedium, color = c.foreground)
                            }
                            OutlinedButton(onClick = onOpenTrash, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("سلة المحذوفات"), style = MaterialTheme.typography.labelMedium, color = c.foreground)
                            }
                        }
                    }
                }
            }

            // Tier 3 — Group 6: Updates, Brand, Developer & Contributors
            if (showAbout) {
                val cats = setOf(SettingsHubCategory.ABOUT)
                item(key = "grp_about") {
                    SettingsExpandableGroupCard(
                        icon = Icons.Rounded.Favorite,
                        title = tr("التحديثات وحول فاليث"),
                        badge = aboutBadge,
                        expanded = isGroupExpanded(SettingsGroupId.ABOUT, cats),
                        onToggle = { toggleGroup(SettingsGroupId.ABOUT) },
                    ) {
                        // Zero-Permission Browser Update Check
                        Text(tr("التحقق من التحديثات"), style = MaterialTheme.typography.labelLarge, color = c.secondary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = trf("الإصدار المثبّت: %1\$s — يفتح صفحة التحميل الرسمية في متصفحك دون أي اتصال داخل التطبيق.", aboutBadge),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val checkUrl = "https://moryjin.github.io/Vaelith/?check_update=${MoriyumiReleaseInfo.VERSION_NAME}&code=${MoriyumiReleaseInfo.VERSION_CODE}"
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(checkUrl)))
                                }.onFailure {
                                    Toast.makeText(context, tr("تعذر فتح المتصفح للتحقق من التحديثات"), Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.background),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("التحقق من وجود تحديث جديد الآن"), fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = c.border.copy(alpha = 0.45f))
                        Spacer(modifier = Modifier.height(12.dp))

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.primary.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(tr("المطوّر ومؤسس المشروع"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                Text(
                                    text = if (com.moryjin.moriyumi.core.model.VaelithI18n.isRtl) {
                                        "${MoriyumiReleaseInfo.DEVELOPER_AR} (${MoriyumiReleaseInfo.DEVELOPER_EN})"
                                    } else {
                                        MoriyumiReleaseInfo.DEVELOPER_EN
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = c.primary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = tr("فاليث (VÆLITH) — مساحتك الخاصة والهادئة للكتابة والتفكير ودفاتر الحبر وبناء المعرفة. يعمل محلياً بالكامل على جهازك بخصوصية تامة."),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.foreground,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("المساهمون في الميزات والأفكار:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val contributors = if (com.moryjin.moriyumi.core.model.VaelithI18n.isRtl) {
                                MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR
                            } else {
                                MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_EN
                            }
                            contributors.forEachIndexed { idx, contributor ->
                                val isHighlight = idx < 4
                                AtelierChip(
                                    label = contributor,
                                    containerColor = if (isHighlight) c.primary.copy(alpha = 0.24f) else c.secondary.copy(alpha = 0.18f),
                                    contentColor = if (isHighlight) c.primary else c.secondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(tr("مكتشفو الأخطاء وتحسين الجودة:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AtelierChip(label = tr("محمد أمين"), containerColor = c.secondary.copy(alpha = 0.18f), contentColor = c.secondary)
                            AtelierChip(label = tr("موسى علي"), containerColor = c.primary.copy(alpha = 0.18f), contentColor = c.primary)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = { showNoticesDialog = true },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(tr("التراخيص وحقوق المصادر المفتوحة"), color = c.foreground, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(104.dp)) }
        }
    }

    val unlockAction = pendingVaultUnlockAction
    if (unlockAction != null) {
        AlertDialog(
            onDismissRequest = {
                if (!restoreUnlockBusy) {
                    pendingVaultUnlockAction = null
                    restoreUnlockPinInput = ""
                }
            },
            containerColor = c.surface,
            title = { Text(tr("الرمز السري الحالي (مطلوب للتعديل أو الإيقاف)"), color = c.foreground) },
            text = {
                OutlinedTextField(
                    value = restoreUnlockPinInput,
                    onValueChange = { restoreUnlockPinInput = it.filter { ch -> ch.isDigit() }.take(12) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = restoreUnlockPinInput.length >= 4 && !restoreUnlockBusy,
                    onClick = {
                        restoreUnlockBusy = true
                        scope.launch {
                            val verifyRes = vm.verifySecretNoteAccess(restoreUnlockPinInput)
                            if (verifyRes.success) {
                                val actionToRun = unlockAction
                                pendingVaultUnlockAction = null
                                restoreUnlockPinInput = ""
                                when (actionToRun) {
                                    "RECOVERY" -> {
                                        vm.enableRecoveryKey()
                                            .onSuccess { key -> generatedRecoveryKey = key }
                                            .onFailure { err ->
                                                Toast.makeText(context, err.message ?: tr("افتح الخزنة بالرمز السري أولاً"), Toast.LENGTH_LONG).show()
                                            }
                                    }
                                    "BIOMETRIC_ON" -> {
                                        val ok = vm.setBiometricEnabledDirect(true)
                                        bioToggle = if (ok) true else settings.biometricEnabled
                                        if (!ok) {
                                            Toast.makeText(context, tr("يرجى استخدام الرمز السري لإعادة مزامنة البصمة"), Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    "EXPORT_FILE" -> {
                                        runCatching { vm.exportBackupJson(backupPass.ifBlank { null }) }
                                            .onSuccess { payload ->
                                                pendingExportPayload = payload
                                                val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                                vm.markExternalPickerOrShareInFlight()
                                                exportFileLauncher.launch("vaelith-backup-$stamp.json")
                                            }
                                            .onFailure { err ->
                                                backupFeedback = trf("تعذر حفظ النسخة: %1\$s", err.message ?: tr("خطأ غير متوقع"))
                                            }
                                    }
                                    "EXPORT_DRIVE" -> {
                                        runCatching {
                                            val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                            val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                            val file = withContext(Dispatchers.IO) {
                                                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                File(dir, "vaelith-drive-backup-$stamp.json").apply { writeText(exported, Charsets.UTF_8) }
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareBackupFileToGoogleDrive(context, file).getOrThrow()
                                            vm.recordDriveBackupSuccess()
                                            backupFeedback = tr("تم فتح Google Drive — اضغط «حفظ» لإكمال رفع نسختك المشفّرة.")
                                        }.onFailure { err ->
                                            backupFeedback = trf("تعذر تجهيز النسخة لـ Drive: %1\$s", err.message ?: tr("خطأ غير متوقع"))
                                        }
                                    }
                                    "EXPORT_SHARE" -> {
                                        runCatching {
                                            val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                            val outFile = withContext(Dispatchers.IO) {
                                                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                                File(exportDir, "vaelith_backup_${System.currentTimeMillis()}.json").apply { writeText(exported, Charsets.UTF_8) }
                                            }
                                            vm.markExternalPickerOrShareInFlight()
                                            MoriyumiNoteTools.shareCacheFile(
                                                context = context,
                                                file = outFile,
                                                mimeType = "application/json",
                                                chooserTitle = tr("مشاركة ملف النسخة الاحتياطية"),
                                            ).getOrThrow()
                                        }.onFailure { err ->
                                            backupFeedback = trf("تعذرت مشاركة النسخة: %1\$s", err.message)
                                        }
                                    }
                                }
                            } else {
                                Toast.makeText(context, verifyRes.errorMessage ?: tr("الرمز السري غير صحيح"), Toast.LENGTH_SHORT).show()
                            }
                            restoreUnlockBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("تأكيد")) }
            },
            dismissButton = {
                TextButton(
                    enabled = !restoreUnlockBusy,
                    onClick = {
                        pendingVaultUnlockAction = null
                        restoreUnlockPinInput = ""
                    },
                ) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }

    if (showNoticesDialog) {
        val noticesText by androidx.compose.runtime.produceState(initialValue = "", key1 = showNoticesDialog) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    context.assets.open("notices.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
                }.getOrDefault("VÆLITH Third-Party Notices — Apache 2.0, SIL OFL 1.1, MIT, CC-BY.")
            }
        }
        AlertDialog(
            onDismissRequest = { showNoticesDialog = false },
            containerColor = c.surface,
            title = { Text(tr("التراخيص وحقوق المصادر المفتوحة"), color = c.foreground) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = noticesText,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showNoticesDialog = false }) {
                    Text(tr("إغلاق"), color = c.primary)
                }
            },
        )
    }

    val rawToRestore = pendingRestoreRaw
    if (rawToRestore != null) {
        AlertDialog(
            onDismissRequest = {
                if (!restoreUnlockBusy) {
                    pendingRestoreRaw = null
                    restoreUnlockPinInput = ""
                }
            },
            containerColor = c.surface,
            title = { Text(tr("تأكيد الرمز السري لاستعادة الملاحظات السرية"), color = c.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("الرمز السري الحالي (مطلوب للتعديل أو الإيقاف)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    OutlinedTextField(
                        value = restoreUnlockPinInput,
                        onValueChange = { restoreUnlockPinInput = it.filter { ch -> ch.isDigit() }.take(12) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = restoreUnlockPinInput.length >= 4 && !restoreUnlockBusy,
                    onClick = {
                        restoreUnlockBusy = true
                        scope.launch {
                            val verifyRes = vm.verifySecretNoteAccess(restoreUnlockPinInput)
                            if (verifyRes.success) {
                                vm.importBackupJson(rawToRestore, backupPass.ifBlank { null })
                                    .onSuccess { restoredCount ->
                                        backupFeedback = trf("تمت استعادة النسخة الاحتياطية بنجاح (%1\$s ملاحظة).", restoredCount)
                                        Toast.makeText(context, trf("تمت الاستعادة بنجاح (%1\$s ملاحظة)", restoredCount), Toast.LENGTH_SHORT).show()
                                        pendingRestoreRaw = null
                                        restoreUnlockPinInput = ""
                                    }
                                    .onFailure { err ->
                                        backupFeedback = err.message ?: tr("تعذرت استعادة الملف — تأكد من كلمة المرور.")
                                        pendingRestoreRaw = null
                                        restoreUnlockPinInput = ""
                                    }
                            } else {
                                Toast.makeText(context, verifyRes.errorMessage ?: tr("الرمز السري غير صحيح"), Toast.LENGTH_SHORT).show()
                            }
                            restoreUnlockBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("تأكيد")) }
            },
            dismissButton = {
                TextButton(
                    enabled = !restoreUnlockBusy,
                    onClick = {
                        pendingRestoreRaw = null
                        restoreUnlockPinInput = ""
                    },
                ) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = MoriyumiTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
        )
    }
}
