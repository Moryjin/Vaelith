package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.LinuxKeyProtectionBackend
import com.moryjin.vaelith.desktop.platform.LinuxSecretProtector
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsBackdropMode
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import com.moryjin.vaelith.desktop.win32.WindowsStartupRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Path

private enum class DesktopSettingsGroup {
    APPEARANCE,
    DESKTOP_SYNC,
    SECURITY,
    BACKUP,
    ABOUT,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndBackupStudio(
    controller: DesktopVaultController,
    onChangePin: suspend (currentPin: String?, newPin: String) -> String = { _, _ -> "غير مفعّل في هذا الوضع" },
    onDisablePin: suspend (currentPin: String) -> String = { "غير مفعّل في هذا الوضع" },
    onExportPortableBundle: suspend (targetDir: Path, portablePin: String) -> String = { _, _ -> "غير مفعّل" },
) {
    val c = VaelithDesktopTheme.colors
    val settings by controller.repo.settings.collectAsState()
    val uiScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var expandedGroups by remember { mutableStateOf(setOf(DesktopSettingsGroup.APPEARANCE)) }

    var vaultNameInput by remember(settings.vaultName) { mutableStateOf(settings.vaultName) }
    var scaleDraft by remember(settings.uiScale) { mutableFloatStateOf(settings.uiScale.coerceIn(0.75f, 1.40f)) }
    var fontDraft by remember(settings.fontSizeSp) { mutableFloatStateOf(settings.fontSizeSp.coerceIn(13f, 26f)) }
    var backupPassphrase by remember { mutableStateOf("") }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var portablePinInput by remember { mutableStateOf("") }
    var pinBusy by remember { mutableStateOf(false) }

    val q = searchQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean =
        q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    val showAppearance = matches("مظهر", "سمة", "ثيم", "خط", "حجم", "مقياس", "شاشة", "اسم", "خزنة", "خلفية", "ميكا", "أكريليك", "حركة", "إنجازات", "theme", "font", "scale", "mica", "acrylic")
    val showDesktopSync = matches("ويندوز", "لينكس", "النظام", "شريط", "تشغيل", "تلقائي", "مزامنة", "مرآة", "مجلد", "markdown", "windows", "linux", "tray", "mirror", "sync")
    val showSecurity = matches("أمان", "قفل", "رمز", "خصوصية", "تلقائي", "خمول", "pin", "lock", "security")
    val showBackup = matches("نسخ", "احتياطي", "استعادة", "تصدير", "محمول", "بورتابل", "mori", "obsidian", "zip", "usb", "backup", "restore")
    val showAbout = matches("حول", "فاليث", "مساهم", "إصدار", "مطور", "جودة", "about", "vaelith")

    fun isExpanded(group: DesktopSettingsGroup): Boolean =
        q.isNotEmpty() || group in expandedGroups

    fun toggleGroup(group: DesktopSettingsGroup) {
        expandedGroups = if (group in expandedGroups) expandedGroups - group else expandedGroups + group
    }

    val activeBackdrop = remember(settings.windowsBackdropMode) {
        runCatching { WindowsBackdropMode.valueOf(settings.windowsBackdropMode) }
            .getOrDefault(WindowsBackdropMode.MICA)
    }

    val mirrorDirText = settings.markdownMirrorDir.ifBlank { "لم يتم اختيار مجلد مرآتي بعد" }
    var startupToggleChecked by remember { mutableStateOf(settings.startWithWindows) }
    var pendingRestorePath by remember { mutableStateOf<Path?>(null) }
    var linuxKeyBackend by remember { mutableStateOf<LinuxKeyProtectionBackend?>(null) }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val actualEnabled = withContext(Dispatchers.IO) {
            runCatching { WindowsStartupRegistry.isEnabled() }.getOrDefault(settings.startWithWindows)
        }
        startupToggleChecked = actualEnabled
        if (actualEnabled != settings.startWithWindows) {
            runCatching { controller.repo.updateSettings { it.copy(startWithWindows = actualEnabled) } }
        }
    }

    androidx.compose.runtime.LaunchedEffect(controller.repo.vaultDir, settings.securityEnabled, controller.storageMode) {
        if (DesktopPlatform.isLinux && controller.storageMode == VaultStorageMode.STANDARD && !settings.securityEnabled) {
            linuxKeyBackend = withContext(Dispatchers.IO) {
                LinuxSecretProtector.inspectKeyFileBackend(controller.repo.vaultDir)
                    ?: runCatching { LinuxSecretProtector(controller.repo.vaultDir).inspectActiveBackend() }.getOrNull()
            }
        } else {
            linuxKeyBackend = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        // Tier 1: Calm Header + Instant Search
        item(key = "desktop_settings_header") {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "الإعدادات والنسخ الاحتياطي",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        Text(
                            text = "${settings.vaultName} · ${settings.themeMode.labelAr} · ${(settings.uiScale * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث في الإعدادات (المظهر، القفل، النسخ الاحتياطي، المزامنة…)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.muted) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "مسح البحث", tint = c.muted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Tier 2: Everyday Quick Essentials (shown when not filtering)
        if (q.isEmpty()) {
            item(key = "desktop_settings_essentials") {
                VaelithGlassCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Text(
                        text = "الوصول السريع",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = c.primary,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoriyumiThemeMode.entries.forEach { mode ->
                            val active = settings.themeMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { uiScope.launch { controller.setTheme(mode) } },
                            ) {
                                Text(
                                    text = mode.labelAr,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (active) c.primary else c.muted,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            0.85f to "85% مدمج",
                            1.00f to "100% افتراضي",
                            1.15f to "115% واضح",
                            1.30f to "130% كبير",
                        ).forEach { (preset, label) ->
                            val active = kotlin.math.abs(settings.uiScale - preset) < 0.03f
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) c.secondary.copy(alpha = 0.20f) else c.surface,
                                border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        scaleDraft = preset
                                        uiScope.launch { controller.setUiScale(preset) }
                                    },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) c.foreground else c.muted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tier 3 — Group 1: Appearance, Scale & Backdrop
        if (showAppearance) {
            item(key = "grp_appearance") {
                DesktopSettingsGroupCard(
                    icon = Icons.Rounded.Palette,
                    title = if (DesktopPlatform.isWindows) "المظهر والواجهة وخلفية ويندوز" else "المظهر والواجهة",
                    badge = "${settings.themeMode.labelAr} · ${settings.fontSizeSp.toInt()} pt",
                    expanded = isExpanded(DesktopSettingsGroup.APPEARANCE),
                    onToggle = { toggleGroup(DesktopSettingsGroup.APPEARANCE) },
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = vaultNameInput,
                            onValueChange = { vaultNameInput = it },
                            label = { Text("اسم الخزنة") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        VaelithPrimaryButton(
                            text = "حفظ الاسم",
                            onClick = {
                                uiScope.launch {
                                    controller.repo.updateSettings {
                                        it.copy(vaultName = vaultNameInput.trim().ifEmpty { "خزنة فاليث" })
                                    }
                                    controller.postStatusMessage("تم تحديث اسم الخزنة")
                                }
                            },
                        )
                    }

                    if (DesktopPlatform.isWindows) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("نمط خلفية نافذة ويندوز 11:", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            WindowsBackdropMode.entries.forEach { mode ->
                                val active = activeBackdrop == mode
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable { uiScope.launch { controller.setWindowsBackdropMode(mode) } },
                                ) {
                                    Text(
                                        text = mode.labelAr,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) c.primary else c.muted,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "مقياس الواجهة: ${(scaleDraft * 100f).toInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = c.foreground,
                        )
                        Text(
                            text = "Ctrl+= / Ctrl+- / Ctrl+0",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                    Slider(
                        value = scaleDraft,
                        onValueChange = { scaleDraft = it },
                        onValueChangeFinished = {
                            uiScope.launch { controller.setUiScale(scaleDraft) }
                        },
                        valueRange = 0.75f..1.40f,
                        steps = 12,
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("حجم خط المحرر: ${fontDraft.toInt()} pt", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                    Slider(
                        value = fontDraft,
                        onValueChange = { fontDraft = it },
                        onValueChangeFinished = {
                            val committed = fontDraft
                            uiScope.launch { controller.repo.updateSettings { it.copy(fontSizeSp = committed) } }
                        },
                        valueRange = 13f..26f,
                    )

                    SettingToggleRow(
                        title = "تقليل الحركات والانتقالات",
                        subtitle = "يخفف الانتقالات والرسوميات للراحة البصرية وسرعة الاستجابة",
                        checked = settings.reduceMotion,
                        onCheckedChange = { enabled ->
                            uiScope.launch { controller.repo.updateSettings { it.copy(reduceMotion = enabled) } }
                        },
                    )
                    SettingToggleRow(
                        title = "إنجازات هادئة بدون مقاطعة",
                        subtitle = "يُسجّل التقدّم والملصقات بصمت في سجل الإنجازات",
                        checked = settings.quietAchievements,
                        onCheckedChange = { enabled ->
                            uiScope.launch { controller.repo.updateSettings { it.copy(quietAchievements = enabled) } }
                        },
                    )
                }
            }
        }

        // Tier 3 — Group 2: OS Integration & Local Markdown Mirror
        if (showDesktopSync) {
            item(key = "grp_desktop_sync") {
                DesktopSettingsGroupCard(
                    icon = Icons.Rounded.DesktopWindows,
                    title = if (DesktopPlatform.isLinux) "تكامل لينكس والمزامنة المحلية" else "تكامل ويندوز والمزامنة المحلية",
                    badge = if (settings.markdownMirrorDir.isNotBlank()) "مرآة نشطة" else "محلي",
                    expanded = isExpanded(DesktopSettingsGroup.DESKTOP_SYNC),
                    onToggle = { toggleGroup(DesktopSettingsGroup.DESKTOP_SYNC) },
                ) {
                    SettingToggleRow(
                        title = "التصغير إلى شريط النظام عند الإغلاق",
                        subtitle = if (DesktopPlatform.isLinux) {
                            "يُبقي فاليث جاهزاً للتذكيرات عند الإغلاق (عند توفّر أيقونة شريط النظام في بيئتك)"
                        } else {
                            "يُبقي فاليث جاهزاً للتذكيرات والالتقاط السريع عند الضغط على زر الإغلاق ×"
                        },
                        checked = settings.minimizeToTrayOnClose,
                        onCheckedChange = { enabled ->
                            uiScope.launch { controller.repo.updateSettings { it.copy(minimizeToTrayOnClose = enabled) } }
                        },
                    )
                    SettingToggleRow(
                        title = if (DesktopPlatform.isLinux) "التشغيل التلقائي مع لينكس" else "التشغيل التلقائي مع ويندوز",
                        subtitle = if (DesktopPlatform.isLinux) {
                            "يبدأ فاليث تلقائياً عند تسجيل الدخول عبر ~/.config/autostart"
                        } else {
                            "يبدأ فاليث مصغّراً في شريط النظام عند تسجيل الدخول إلى ويندوز"
                        },
                        checked = startupToggleChecked,
                        onCheckedChange = { enabled ->
                            uiScope.launch {
                                val applied = withContext(Dispatchers.IO) {
                                    val exePath = WindowsStartupRegistry.resolveCurrentExecutablePath()
                                    if (!enabled && DesktopPlatform.isLinux) {
                                        WindowsStartupRegistry.setEnabled(false, exePath.orEmpty())
                                    } else if (exePath != null) {
                                        WindowsStartupRegistry.setEnabled(enabled, exePath)
                                    } else {
                                        false
                                    }
                                }
                                if (applied) {
                                    startupToggleChecked = enabled
                                    controller.repo.updateSettings { it.copy(startWithWindows = enabled) }
                                    controller.postStatusMessage(
                                        if (DesktopPlatform.isLinux) {
                                            if (enabled) "تم تفعيل التشغيل التلقائي مع لينكس" else "تم إيقاف التشغيل التلقائي مع لينكس"
                                        } else {
                                            if (enabled) "تم تفعيل التشغيل مع ويندوز" else "تم إيقاف التشغيل مع ويندوز"
                                        },
                                    )
                                } else {
                                    val allUsersLocked = !enabled && withContext(Dispatchers.IO) {
                                        runCatching { WindowsStartupRegistry.isAllUsersEnabled() }.getOrDefault(false)
                                    }
                                    controller.postStatusMessage(
                                        if (allUsersLocked) {
                                            "التشغيل التلقائي مفعّل لكل المستخدمين (HKLM) ويتطلب صلاحيات المسؤول لتعطيله"
                                        } else {
                                            "تعذّر تعديل إعداد التشغيل التلقائي — تأكد من تشغيل النسخة المثبّتة"
                                        },
                                    )
                                }
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("المزامنة المرآتية لمجلد Markdown محلي", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                    Text(mirrorDirText, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaelithPrimaryButton(
                            text = "اختيار مجلد",
                            icon = Icons.Rounded.FolderCopy,
                            onClick = {
                                uiScope.launch {
                                    val picked = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickDirectory(title = "اختر مجلد المزامنة المرآتية لـ Markdown")
                                    } ?: return@launch
                                    runCatching {
                                        controller.flushPendingSave()
                                        val synced = controller.mirrorService.syncAllToFolder(picked)
                                        controller.repo.updateSettings {
                                            it.copy(markdownMirrorDir = picked.toString(), markdownMirrorAutoSync = true)
                                        }
                                        controller.postStatusMessage("تمت مزامنة $synced ملاحظة إلى المجلد المرآتي")
                                    }.onFailure { err ->
                                        controller.postStatusMessage("تعذّرت المزامنة: ${err.message ?: "خطأ غير متوقع"}")
                                    }
                                }
                            },
                        )
                        if (settings.markdownMirrorDir.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        uiScope.launch {
                                            runCatching {
                                                val dir = Path.of(settings.markdownMirrorDir)
                                                val synced = controller.mirrorService.syncAllToFolder(dir)
                                                controller.postStatusMessage("تم تحديث $synced ملف Markdown")
                                            }.onFailure { err ->
                                                controller.postStatusMessage("تعذّر تحديث المجلد المرآتي: ${err.message ?: "المجلد غير متاح"}")
                                            }
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                    Text("مزامنة الآن", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.error.copy(alpha = 0.10f),
                                border = BorderStroke(1.dp, c.error.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        uiScope.launch {
                                            controller.repo.updateSettings {
                                                it.copy(markdownMirrorDir = "", markdownMirrorAutoSync = false)
                                            }
                                            controller.postStatusMessage("تم فصل مجلد المزامنة المرآتية")
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.LinkOff, contentDescription = null, tint = c.error, modifier = Modifier.size(16.dp))
                                    Text("فصل المجلد", style = MaterialTheme.typography.labelLarge, color = c.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tier 3 — Group 3: Vault Lock & Privacy
        if (showSecurity) {
            item(key = "grp_security") {
                val lockBadge = if (settings.securityEnabled || controller.storageMode == VaultStorageMode.PORTABLE) {
                    "محمي برمز"
                } else {
                    "حماية تلقائية"
                }
                DesktopSettingsGroupCard(
                    icon = Icons.Rounded.Lock,
                    title = "قفل الخزنة والخصوصية",
                    badge = lockBadge,
                    expanded = isExpanded(DesktopSettingsGroup.SECURITY),
                    onToggle = { toggleGroup(DesktopSettingsGroup.SECURITY) },
                ) {
                    Text(
                        text = "الوضع الحالي: ${if (controller.storageMode == VaultStorageMode.PORTABLE) "محمول (مشفّر برمز الدخول)" else "قياسي (مشفّر بالكامل على جهازك)"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    if (linuxKeyBackend == LinuxKeyProtectionBackend.LOCAL_KEYFILE_0600) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.primary.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "توصية أمان على لينكس: لم يتم اكتشاف خدمة سلسلة المفاتيح (GNOME Keyring / KWallet)، لذا تُحفظ المفاتيح محلياً بصلاحيات 0600. يُنصح بتعيين رمز PIN أدناه لرفع مستوى الحماية.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.foreground,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("مهلة القفل التلقائي عند الخمول:", style = MaterialTheme.typography.labelMedium, color = c.muted)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(0 to "إيقاف", 1 to "1 دقيقة", 5 to "5 دقائق", 15 to "15 دقيقة", 30 to "30 دقيقة").forEach { (mins, label) ->
                            val active = settings.autoLockMinutes == mins
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        uiScope.launch {
                                            controller.repo.updateSettings { it.copy(autoLockMinutes = mins) }
                                            controller.postStatusMessage(if (mins == 0) "تم إيقاف القفل التلقائي" else "مهلة القفل التلقائي: $label")
                                        }
                                    },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) c.foreground else c.muted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = { currentPinInput = it },
                            label = { Text("الرمز الحالي (إن وُجد)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !pinBusy,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = newPinInput,
                            onValueChange = { newPinInput = it },
                            label = { Text("الرمز الجديد (6 خانات فأكثر)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            enabled = !pinBusy,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaelithPrimaryButton(
                            text = if (pinBusy) "جارٍ الحفظ…" else "تفعيل / تغيير رمز القفل",
                            icon = Icons.Rounded.Lock,
                            enabled = !pinBusy,
                            onClick = {
                                val curSnap = currentPinInput.ifBlank { null }
                                val newSnap = newPinInput
                                pinBusy = true
                                uiScope.launch {
                                    val msg = runCatching { onChangePin(curSnap, newSnap) }
                                        .getOrElse { "تعذّر تحديث الرمز: ${it.message}" }
                                    pinBusy = false
                                    controller.postStatusMessage(msg)
                                    if (msg.startsWith("تم ")) {
                                        currentPinInput = ""
                                        newPinInput = ""
                                    }
                                }
                            },
                        )
                        if (controller.storageMode == VaultStorageMode.STANDARD) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.error.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.error.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !pinBusy) {
                                        val curSnap = currentPinInput
                                        pinBusy = true
                                        uiScope.launch {
                                            val msg = runCatching { onDisablePin(curSnap) }
                                                .getOrElse { "تعذّر إلغاء القفل: ${it.message}" }
                                            pinBusy = false
                                            controller.postStatusMessage(msg)
                                            if (msg.startsWith("تم ")) {
                                                currentPinInput = ""
                                            }
                                        }
                                    },
                            ) {
                                Text(
                                    text = "إلغاء قفل الرمز",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.error,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Tier 3 — Group 4: Encrypted Backup, Obsidian ZIP & Portable USB Export
        if (showBackup) {
            item(key = "grp_backup") {
                DesktopSettingsGroupCard(
                    icon = Icons.Rounded.Backup,
                    title = "النسخ الاحتياطي والنسخة المحمولة (USB)",
                    badge = "متوافق مع هاتفك",
                    expanded = isExpanded(DesktopSettingsGroup.BACKUP),
                    onToggle = { toggleGroup(DesktopSettingsGroup.BACKUP) },
                ) {
                    Text(
                        text = "صدّر خزنتك في ملف مشفّر متوافق بالكامل مع تطبيق فاليث على هاتفك، أو استعد نسخة سابقة، أو أنشئ نسخة محمولة على فلاشة USB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text("كلمة مرور التشفير لملف النسخة الاحتياطية") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaelithPrimaryButton(
                            text = "تصدير نسخة مشفّرة",
                            icon = Icons.Rounded.Backup,
                            onClick = {
                                if (backupPassphrase.isBlank()) {
                                    controller.postStatusMessage("أدخل كلمة مرور لتشفير النسخة الاحتياطية أولاً")
                                    return@VaelithPrimaryButton
                                }
                                uiScope.launch {
                                    val target = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickSaveFile(
                                            title = "تصدير نسخة فاليث المشفّرة",
                                            defaultFileName = "vaelith-backup.mori",
                                            allowedExtensions = listOf("mori"),
                                        )
                                    } ?: return@launch
                                    runCatching {
                                        controller.flushPendingSave()
                                        controller.backupService.exportMoriV3(target, backupPassphrase)
                                        controller.postStatusMessage("تم تصدير النسخة المشفّرة بنجاح")
                                    }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                                }
                            },
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    uiScope.launch {
                                        val src = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickOpenFile(
                                                title = "استعادة نسخة فاليث (.mori / .json)",
                                                allowedExtensions = listOf("mori", "json"),
                                            )
                                        } ?: return@launch
                                        pendingRestorePath = src
                                    }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                Text("استعادة نسخة", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    uiScope.launch {
                                        val zip = withContext(Dispatchers.IO) {
                                            WindowsFileDialogs.pickSaveFile(
                                                title = "تصدير أرشيف Obsidian ZIP",
                                                defaultFileName = "vaelith-obsidian.zip",
                                                allowedExtensions = listOf("zip"),
                                            )
                                        } ?: return@launch
                                        runCatching {
                                            controller.flushPendingSave()
                                            val count = controller.backupService.exportObsidianZip(zip)
                                            controller.postStatusMessage("تم تصدير $count ملاحظة إلى Obsidian ZIP")
                                        }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                                    }
                                },
                        ) {
                            Text(
                                text = "تصدير Obsidian ZIP",
                                style = MaterialTheme.typography.labelLarge,
                                color = c.foreground,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = portablePinInput,
                            onValueChange = { portablePinInput = it },
                            label = { Text("رمز القفل للنسخة المحمولة (6 خانات فأكثر)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        VaelithPrimaryButton(
                            text = "تصدير نسخة محمولة (USB)",
                            icon = Icons.Rounded.Usb,
                            onClick = {
                                if (portablePinInput.trim().length < 6) {
                                    controller.postStatusMessage("يجب أن يكون رمز النسخة المحمولة 6 خانات على الأقل")
                                    return@VaelithPrimaryButton
                                }
                                uiScope.launch {
                                    val dir = withContext(Dispatchers.IO) {
                                        WindowsFileDialogs.pickDirectory(title = "اختر مجلد أو فلاشة USB لتصدير النسخة المحمولة")
                                    } ?: return@launch
                                    val pinCopy = portablePinInput
                                    portablePinInput = ""
                                    val msg = onExportPortableBundle(dir, pinCopy)
                                    controller.postStatusMessage(msg)
                                }
                            },
                        )
                    }
                }
            }
        }

        // Tier 3 — Group 5: About VÆLITH & Contributors
        if (showAbout) {
            item(key = "grp_about") {
                DesktopSettingsGroupCard(
                    icon = Icons.Rounded.Info,
                    title = "حول فاليث والمساهمون",
                    badge = MoriyumiReleaseInfo.VERSION_NAME,
                    expanded = isExpanded(DesktopSettingsGroup.ABOUT),
                    onToggle = { toggleGroup(DesktopSettingsGroup.ABOUT) },
                ) {
                    Text(
                        text = "${MoriyumiReleaseInfo.DISPLAY_TAG_FULL} · ${if (DesktopPlatform.isLinux) "نسخة لينكس" else "نسخة ويندوز"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "تطوير ${MoriyumiReleaseInfo.DEVELOPER_AR} (${MoriyumiReleaseInfo.DEVELOPER_EN}) — مساحة كتابة ومعرفة محلية بالكامل دون إنترنت، متوافقة مع نسختك على الهاتف ومشاركة ملفات فاليث.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("المساهمون في الأفكار:", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR.forEach { contributor ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = c.primary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.38f)),
                            ) {
                                Text(
                                    text = contributor,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.foreground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("مكتشفو الأخطاء وتحسين الجودة:", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("محمد أمين", "موسى علي").forEach { qa ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = c.secondary.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.38f)),
                            ) {
                                Text(
                                    text = qa,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.foreground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!showAppearance && !showDesktopSync && !showSecurity && !showBackup && !showAbout) {
            item(key = "desktop_settings_empty") {
                VaelithGlassCard(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
                    contentPadding = PaddingValues(24.dp),
                ) {
                    Text("لا توجد إعدادات مطابقة", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("جرّب كلمة أخرى مثل: المظهر، القفل، النسخ الاحتياطي، أو المزامنة.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
    }

    pendingRestorePath?.let { restoreSrc ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { pendingRestorePath = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            VaelithGlassCard(
                modifier = Modifier.widthIn(min = 380.dp, max = 500.dp).padding(20.dp),
                containerColor = c.surfaceElevated,
                contentPadding = PaddingValues(20.dp),
            ) {
                Text("تأكيد استعادة النسخة الاحتياطية", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "سيتم دمج محتويات «${restoreSrc.fileName}» بأمان داخل خزنتك الحالية (مع حفظ لقطة قبل تحديث أي ملاحظة أقدم وحماية تعديلاتك الأحدث).",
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
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { pendingRestorePath = null },
                    ) {
                        Text("إلغاء", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp))
                    }
                    VaelithPrimaryButton(
                        text = "استعادة الآن",
                        icon = Icons.Rounded.Restore,
                        onClick = {
                            val srcToImport = restoreSrc
                            pendingRestorePath = null
                            uiScope.launch {
                                runCatching {
                                    controller.flushPendingSave()
                                    val report = controller.importBackup(srcToImport, backupPassphrase.ifBlank { null })
                                    controller.postStatusMessage("تمت استعادة ${report.notesCount} ملاحظة بنجاح")
                                }.onFailure { controller.postStatusMessage("فشلت الاستعادة: ${it.message}") }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopSettingsGroupCard(
    icon: ImageVector,
    title: String,
    badge: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    VaelithGlassCard(
        modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = c.foreground,
                modifier = Modifier.weight(1f),
            )
            if (badge.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.30f)),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.primary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(20.dp),
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = 4.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.foreground)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
