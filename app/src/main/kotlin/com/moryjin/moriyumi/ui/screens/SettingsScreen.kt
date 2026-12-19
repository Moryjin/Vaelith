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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MotionPhotosAuto
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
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
import com.moryjin.moriyumi.core.model.CounterUnitMode
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.WritingPaperTint
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierDotBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierEmptyState
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.StaggeredReveal
import com.moryjin.moriyumi.core.ui.components.tactilePressScale
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()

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
    var settingsSearchQuery by remember { mutableStateOf("") }
    var settingsCategory by remember { mutableStateOf(com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.ALL) }
    var decoyPinInput by remember { mutableStateOf("") }
    val isDecoySession by vm.isDecoySessionActive.collectAsState()

    val safMirrorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri == null) return@rememberLauncherForActivityResult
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
                val rawBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        com.moryjin.moriyumi.media.VaelithCustomFontManager.readStreamBounded(stream, 20 * 1024 * 1024)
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
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val payload = vm.exportBackupJson(backupPass.ifBlank { null })
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    ?: error(tr("تعذر فتح الملف للحفظ"))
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
            runCatching {
                val raw = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        com.moryjin.moriyumi.IntentInputValidator
                            .readBoundedUtf8Text(stream, com.moryjin.moriyumi.IntentInputValidator.MAX_BACKUP_IMPORT_BYTES)
                            .getOrThrow()
                    } ?: error(tr("الملف فارغ"))
                }
                vm.importBackupJson(raw, backupPass.ifBlank { null }).getOrThrow()
            }.onSuccess { restoredCount ->
                backupFeedback = trf("تمت استعادة النسخة الاحتياطية بنجاح (%1\$s ملاحظة).", restoredCount)
                Toast.makeText(context, trf("تمت الاستعادة بنجاح (%1\$s ملاحظة)", restoredCount), Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                backupFeedback = err.message ?: tr("تعذرت استعادة الملف — تأكد من كلمة المرور.")
            }
        }
    }

    val obsidianZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    vm.exportVaultAsObsidianZip(out)
                } ?: error(tr("تعذر إنشاء ملف ZIP"))
                backupFeedback = tr("تم تصدير كامل الخزنة كملفات Markdown (.zip) متوافقة مع Obsidian!")
            }.onFailure {
                backupFeedback = trf("تعذر تصدير ZIP: %1\$s", it.message ?: tr("خطأ غير متوقع"))
            }
        }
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
        val activeQuery = settingsSearchQuery.trim().lowercase()
        fun showSection(cat: com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory, extraKeywords: String = ""): Boolean {
            if (activeQuery.isNotBlank()) {
                val haystack = "${cat.labelAr} ${cat.keywords} $extraKeywords".lowercase()
                return activeQuery.split(Regex("\\s+")).all { token -> haystack.contains(token) }
            }
            return settingsCategory == com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.ALL ||
                settingsCategory == cat
        }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // W1.2 Calm Settings Instant Search & 6 Category Quick Pills
            item {
                com.moryjin.moriyumi.ui.screens.settings.SettingsCalmSearchAndCategoriesBar(
                    query = settingsSearchQuery,
                    onQueryChange = { settingsSearchQuery = it },
                    selectedCategory = settingsCategory,
                    onSelectCategory = { settingsCategory = it },
                    onOpenSoundscapes = onOpenSoundscapes,
                )
            }

            // W1.1 & W1.3 Workspace Profiles (4), Interactive Notch & Motion/Haptics Presets
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.WORKSPACE,
                    "نوتش كبسولة حركة اهتزاز haptics motion notch profile",
                ) ||
                (activeQuery.isBlank() && settingsCategory == com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.WRITING_SOUND)
            ) {
                item {
                    com.moryjin.moriyumi.ui.screens.settings.SettingsNeonWorkspaceAndMotionCard(
                        settings = settings,
                        onSelectProfile = { vm.setWorkspaceProfile(it) },
                        onSelectMotion = { vm.setMotionPreset(it) },
                        onSelectHaptics = { vm.setHapticsPreset(it) },
                        onToggleInteractiveNotch = { vm.setInteractiveNotchEnabled(it) },
                    )
                }
            }

            // W4.1 Quick .vaelith Package Import shortcut when viewing Backup / All
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.BACKUP,
                    "vaelith فاليث حزمة استيراد ملاحظة",
                )
            ) {
                item {
                    OutlinedButton(
                        onClick = { importVaelithPackageLauncher.launch(arrayOf("*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.48f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("استيراد ملاحظة من ملف فاليث"), color = c.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 100% Pure Offline Privacy Badge
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.PRIVACY,
                    "أوفلاين انترنت خصوصية محلية offline",
                )
            ) {
            item {
                StaggeredReveal(index = 0) {
                    AtelierCard(containerColor = c.secondarySoft, borderColor = c.secondary.copy(alpha = 0.45f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = c.secondary, modifier = Modifier.size(24.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr("خزنة محلية نقية بدون إنترنت"), style = MaterialTheme.typography.titleSmall, color = c.secondary)
                                Text(
                                    text = tr("لا يطلب فاليث (VÆLITH) أي إذن للاتصال بالإنترنت. جميع ملاحظاتك وروابطك ورسومك المعرفية تبقى على جهازك وحدك."),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.foreground,
                                )
                            }
                        }
                    }
                }
            }
            }

            // App Language Selector (12 Languages + System Default)
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.WORKSPACE,
                    "لغة اللغات عربي انجليزي ترجمة language locale rtl",
                )
            ) {
            item {
                StaggeredReveal(index = 1) {
                    AtelierCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Translate, contentDescription = null, tint = c.primary)
                            Text(tr("لغة التطبيق"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = tr("اختر لغة الواجهة المفضلة لديك (يتغيّر الاتجاه والنصوص فوراً)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            com.moryjin.moriyumi.core.model.VaelithLanguage.selectableLanguages.forEach { lang ->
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
                                    shape = RoundedCornerShape(14.dp),
                                    color = chipBg,
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = chipBorder,
                                    ),
                                ) {
                                    Text(
                                        text = if (lang == com.moryjin.moriyumi.core.model.VaelithLanguage.SYSTEM) tr("تلقائي (لغة النظام)") else lang.nativeLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = chipText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Vault Identity, 4 Calibrated Themes & Motion Choreography Settings
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.APPEARANCE,
                    "خزنة مظهر ثيم ألوان داكن فاتح خط خطوط حجم الخط",
                )
            ) {
            item {
                StaggeredReveal(index = 1) {
                    AtelierCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = c.primary)
                            Text(tr("هوية الخزنة والمظاهر"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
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
                        Text(tr("اختر المظهر (مع انتقال لوني سلس)"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Spacer(modifier = Modifier.height(8.dp))

                        val classicSwatches = listOf(
                            Triple(MoriyumiThemeMode.DARK, Color(0xFF161820), Color(0xFFF2B84B)),
                            Triple(MoriyumiThemeMode.OBSIDIAN_VIOLET, Color(0xFF1B1B25), Color(0xFFA882FF)),
                            Triple(MoriyumiThemeMode.LIGHT, Color(0xFFF8F5EE), Color(0xFFB57414)),
                            Triple(MoriyumiThemeMode.AMOLED, Color(0xFF040507), Color(0xFFF2B84B)),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Featured Mori Glass (Liquid Glass) Theme Hero Swatch
                            val glassActive = settings.themeMode == MoriyumiThemeMode.MORI_GLASS
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (glassActive) c.surfaceTint else c.background.copy(alpha = 0.6f),
                                border = BorderStroke(if (glassActive) 2.dp else 1.dp, if (glassActive) c.primary else c.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { vm.setThemeMode(MoriyumiThemeMode.MORI_GLASS) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF0E1B33)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(modifier = Modifier.size(13.dp).clip(CircleShape).background(Color(0xFF7BE3FF)))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(MoriyumiThemeMode.MORI_GLASS.labelAr),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (glassActive) c.primary else c.foreground,
                                        )
                                        Text(
                                            text = tr(MoriyumiThemeMode.MORI_GLASS.subtitleAr),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                        )
                                    }
                                    if (glassActive) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            // Featured Office Word Classic Theme Swatch
                            val wordActive = settings.themeMode == MoriyumiThemeMode.OFFICE_WORD
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (wordActive) c.surfaceTint else c.background.copy(alpha = 0.6f),
                                border = BorderStroke(if (wordActive) 2.dp else 1.dp, if (wordActive) c.primary else c.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { vm.setThemeMode(MoriyumiThemeMode.OFFICE_WORD) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFF3F2F1))
                                            .border(1.dp, Color(0xFFD2D0CE), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(modifier = Modifier.size(13.dp).clip(CircleShape).background(Color(0xFF185ABD)))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(MoriyumiThemeMode.OFFICE_WORD.labelAr),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (wordActive) c.primary else c.foreground,
                                        )
                                        Text(
                                            text = tr(MoriyumiThemeMode.OFFICE_WORD.subtitleAr),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.muted,
                                        )
                                    }
                                    if (wordActive) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            classicSwatches.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { (mode, bgPreview, accentPreview) ->
                                        val active = settings.themeMode == mode
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (active) c.surfaceTint else c.background.copy(alpha = 0.6f),
                                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) c.primary else c.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { vm.setThemeMode(mode) },
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(11.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .background(bgPreview),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(11.dp)
                                                            .clip(CircleShape)
                                                            .background(accentPreview),
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = tr(mode.labelAr),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (active) c.primary else c.foreground,
                                                        maxLines = 1,
                                                    )
                                                }
                                                if (active) {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(trf("حجم خط المحرّر: %1\$s", settings.fontSizeSp.toInt()), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Slider(
                            value = settings.fontSizeSp,
                            onValueChange = { vm.setFontSize(it) },
                            valueRange = 13f..28f,
                            colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary),
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.MotionPhotosAuto, contentDescription = null, tint = c.secondary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("وضع الحركة الهادئة"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                    Text(tr("يقلل الرسوم المتحركة والفيزياء لتوفير البطارية"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                            }
                            Switch(
                                checked = settings.reduceMotion,
                                onCheckedChange = { vm.setReduceMotion(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("إنجازات هادئة بلا مقاطعة"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                    Text(tr("تفتح الإنجازات بصمت في صالة الإنجازات دون تنبيهات أثناء الكتابة"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                            }
                            Switch(
                                checked = settings.quietAchievements,
                                onCheckedChange = { vm.setQuietAchievements(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                            )
                        }
                    }
                }
            }
            }

            // Writer's Atelier & Simple Mode Settings Card
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.WRITING_SOUND,
                    "كتابة ورق بسيط عنوان عداد كلمات سطور محاذاة pdf",
                )
            ) {
            item {
                StaggeredReveal(index = 2) {
                    AtelierCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.EditNote, contentDescription = null, tint = c.primary)
                            Text(tr("تجربة الكتابة والوضع البسيط"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        // 1. Simple Mode Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("الوضع البسيط"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                    Text(tr("واجهة هادئة تركز على الكتابة والمجلدات وتخفي الأدوات المتقدمة"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                            }
                            Switch(
                                checked = settings.simpleModeEnabled,
                                onCheckedChange = { vm.setSimpleMode(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 2. Title-First New Note Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = c.secondary, modifier = Modifier.size(20.dp))
                                Column {
                                    Text(tr("طلب العنوان قبل فتح الملاحظة"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                    Text(tr("اكتب عنوان الملاحظة أو الفصل أولاً ثم ادخل للكتابة مباشرة"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                            }
                            Switch(
                                checked = settings.askTitleBeforeNewNote,
                                onCheckedChange = { vm.setAskTitleBeforeNewNote(it) },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 3. Counter Unit Selector (Words / Characters / Both)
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
                                        text = tr(mode.labelAr),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) c.primary else c.foreground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 4. Novel Page Paper Color Swatches
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.FormatColorFill, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                            Text(tr("لون صفحة الرواية (مريح للعين)"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val activeTint = settings.resolvedWritingPaperTint
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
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

                        // 5. PDF Reading Navigation Mode (Horizontal Book Flip vs Vertical Scroll)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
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
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }

            // Security Vault (Salted PIN + Biometric + Real Auto-Lock)
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.PRIVACY,
                    "قفل رمز سري بصمة استرداد تلقائي أمان pin lock biometric",
                )
            ) {
            item {
                StaggeredReveal(index = 2) {
                    AtelierCard(borderColor = if (settings.securityEnabled) c.primary.copy(alpha = 0.5f) else c.border) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = c.primary)
                            Text(tr("خزنة الأمان والقفل"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (settings.securityEnabled) trf("القفل مفعّل — ملاحظاتك محمية بتشفير كامل على جهازك، والقفل التلقائي بعد %1\$s دقيقة.", autoLockMin) else tr("احمِ ملاحظاتك الخاصة برمز سري (6 أرقام على الأقل) وبصمة جهازك."),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                        if (settings.pinUpgradeRecommended) {
                            Spacer(modifier = Modifier.height(6.dp))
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
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("السماح بفتح القفل بالبصمة"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                            Switch(
                                checked = bioToggle,
                                onCheckedChange = { bioToggle = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(tr("حماية معاينة التطبيقات الأخيرة"), style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                            Text(
                                tr("عند تفعيل القفل تُخفى معاينة التطبيق في قائمة التطبيقات الأخيرة على أندرويد 13+ مع إبقاء لقطات الشاشة مسموحة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0 to tr("فوري"), 1 to tr("١ د"), 5 to tr("٥ د"), 15 to tr("١٥ د")).forEach { (m, lbl) ->
                                val sel = autoLockMin == m
                                OutlinedButton(
                                    onClick = { autoLockMin = m },
                                    border = BorderStroke(1.dp, if (sel) c.primary else c.border),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = if (sel) c.primary else c.foreground)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !pinBusy,
                                onClick = {
                                    if (pinInput.length < 6) {
                                        Toast.makeText(context, tr("أدخل 6 أرقام على الأقل للرمز الجديد"), Toast.LENGTH_SHORT).show()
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
                                                pinInput = ""
                                                currentPinInput = ""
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
                            Spacer(modifier = Modifier.height(8.dp))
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
            }

            // Encrypted Backup Export & Restore
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.BACKUP,
                    "نسخ احتياطي استعادة تصدير drive obsidian zip mori",
                )
            ) {
            item {
                StaggeredReveal(index = 3) {
                    AtelierCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, tint = c.primary)
                            Text(tr("النسخ الاحتياطي المشفّر"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = backupPass,
                            onValueChange = { backupPass = it },
                            label = { Text(tr("كلمة مرور حماية النسخة (اختياري)")) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (backupFeedback.isNotBlank()) {
                            Text(
                                text = backupFeedback,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.primary,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                                    exportFileLauncher.launch("vaelith-backup-$stamp.json")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("حفظ نسخة احتياطية")) }
                            OutlinedButton(
                                onClick = { importFileLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                                border = BorderStroke(1.dp, c.primary),
                                modifier = Modifier.weight(1f),
                            ) { Text(tr("استعادة نسخة"), color = c.primary) }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        // Dedicated Google Drive Cloud Backup & Restore (Zero Network Permissions — Native Drive / SAF!)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.surfaceElevated,
                            border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = c.secondary, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tr("النسخ الاحتياطي عبر Google Drive"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                        val lastDriveLabel = if (settings.lastDriveBackupAtMs > 0L) {
                                            tr("آخر نسخة لـ Drive: ") + java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US)
                                                .format(java.util.Date(settings.lastDriveBackupAtMs))
                                        } else {
                                            tr("يحفظ خزنتك (ملاحظات + أشجار + خطاطات) مباشرة في Google Drive دون أي صلاحية إنترنت داخل التطبيق")
                                        }
                                        Text(lastDriveLabel, style = MaterialTheme.typography.labelSmall, color = c.muted)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                                                val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                                MoriyumiNoteTools.shareBackupToGoogleDrive(context, exported, stamp)
                                                    .onSuccess {
                                                        vm.recordDriveBackupSuccess()
                                                        backupFeedback = tr("تم إرسال النسخة إلى Google Drive بنجاح")
                                                    }
                                                    .onFailure {
                                                        Toast.makeText(context, tr("اختر Google Drive من قائمة الحفظ"), Toast.LENGTH_SHORT).show()
                                                        exportFileLauncher.launch("Vaelith_Drive_Backup_$stamp.json")
                                                    }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.background),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(tr("نسخ إلى Drive"), style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            importFileLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                        },
                                        border = BorderStroke(1.dp, c.secondary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(tr("استعادة من Drive"), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                val stamp = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                                obsidianZipLauncher.launch("vaelith-vault-$stamp.zip")
                            },
                            border = BorderStroke(1.dp, c.secondary),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("تصدير الخزنة كملف مضغوط (.zip)"), color = c.secondary) }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { safMirrorLauncher.launch(null) },
                            border = BorderStroke(1.dp, c.primary),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("مزامنة مع مجلد محلي على الجهاز"), color = c.primary) }
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val exported = vm.exportBackupJson(backupPass.ifBlank { null })
                                        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                                        val outFile = File(exportDir, "vaelith_backup_${System.currentTimeMillis()}.json")
                                        outFile.writeText(exported, Charsets.UTF_8)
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
                            },
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text(tr("مشاركة ملف النسخة الاحتياطية"), color = c.foreground) }
                    }
                }
            }
            }

            // Quick Organization Buttons
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.BACKUP,
                    "مجلدات وسوم سلة محذوفات folders trash",
                )
            ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onOpenFolders, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("المجلدات والوسوم"), color = c.foreground)
                    }
                    OutlinedButton(onClick = onOpenTrash, border = BorderStroke(1.dp, c.border), modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("سلة المحذوفات"), color = c.foreground)
                    }
                }
            }
            }

            // Focus Writing Timer, Daily Word Goal & Guided Tour Assistant Card (v5.1)
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.WRITING_SOUND,
                    "مؤقت هدف يومي جولة مساعد تركيز timer goal tour",
                )
            ) {
            item {
                AtelierCard(borderColor = c.primary.copy(alpha = 0.35f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                        Text(tr("مؤقت الكتابة الصارم، الهدف اليومي، ومساعد الجولة"), style = MaterialTheme.typography.titleSmall, color = c.primary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tr("اضبط هدفك اليومي للكلمات والتصعيد التلقائي والستريك، وخصّص رسالة العودة للكتابة في المؤقت، أو أعد تشغيل جولة المساعد التعريفية."),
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

            // Zero-Permission Smart Check for Updates Card
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.ABOUT,
                    "تحديث تحديثات إصدار نيون 1.2 update version",
                )
            ) {
            item {
                AtelierCard(borderColor = c.secondary.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("التحقق من التحديثات"), style = MaterialTheme.typography.titleSmall, color = c.secondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = trf("الإصدار المثبّت: %1\$s — يفتح صفحة التحميل الرسمية في متصفحك دون أي اتصال داخل التطبيق.", com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DISPLAY_TAG_AR),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val checkUrl = "https://moryjin.github.io/Vaelith/?check_update=${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.VERSION_NAME}&code=${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.VERSION_CODE}"
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(checkUrl)))
                            }.onFailure {
                                Toast.makeText(context, tr("تعذر فتح المتصفح للتحقق من التحديثات"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.background),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(tr("التحقق من وجود تحديث جديد الآن"), fontWeight = FontWeight.Bold)
                    }
                }
            }
            }

            // About, Lead Developer & Contributors Credit Card (VÆLITH 1.2 NEON)
            if (showSection(
                    com.moryjin.moriyumi.ui.screens.settings.SettingsHubCategory.ABOUT,
                    "مطور مساهمين بارنيس علي السعداوي حسن الوحيشي سفيان اكنير موري حول about credits",
                )
            ) {
            item {
                AtelierCard(containerColor = c.surfaceTint.copy(alpha = 0.72f), borderColor = c.primary.copy(alpha = 0.35f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
                            Text(tr("عن فاليث (VÆLITH) والمطوّر والمساهمين"), style = MaterialTheme.typography.titleSmall, color = c.primary)
                        }
                        AtelierChip(
                            label = com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DISPLAY_TAG_AR,
                            containerColor = c.primary.copy(alpha = 0.18f),
                            contentColor = c.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(tr("المطوّر ومؤسس المشروع"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                            Text(
                                text = "${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DEVELOPER_AR} (${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DEVELOPER_EN})",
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
                        com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR.forEachIndexed { idx, contributor ->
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
                }
            }
            }

            item { Spacer(modifier = Modifier.height(104.dp)) }
        }
    }
}

