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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import com.moryjin.vaelith.desktop.win32.WindowsStartupRegistry
import kotlinx.coroutines.launch
import java.nio.file.Path

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsAndBackupStudio(
    controller: DesktopVaultController,
    onChangePin: (currentPin: String?, newPin: String) -> String = { _, _ -> "غير مفعّل في هذا الوضع" },
    onDisablePin: (currentPin: String) -> String = { "غير مفعّل في هذا الوضع" },
    onExportPortableBundle: suspend (targetDir: Path, portablePin: String) -> String = { _, _ -> "غير مفعّل" },
) {
    val c = VaelithDesktopTheme.colors
    val settings by controller.repo.settings.collectAsState()
    val uiScope = rememberCoroutineScope()

    var vaultNameInput by remember(settings.vaultName) { mutableStateOf(settings.vaultName) }
    var backupPassphrase by remember { mutableStateOf("") }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var portablePinInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 1. Visual Identity & Themes
        item {
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = c.primary)
                    Text("الهوية البصرية والمظهر (${MoriyumiReleaseInfo.BRAND_NAME})", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                controller.repo.updateSettings { it.copy(vaultName = vaultNameInput.trim().ifEmpty { "خزنة فاليث" }) }
                                controller.postStatusMessage("تم تحديث اسم الخزنة")
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoriyumiThemeMode.entries.forEach { mode ->
                        val active = settings.themeMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable { uiScope.launch { controller.setTheme(mode) } },
                        ) {
                            Text(mode.labelAr, style = MaterialTheme.typography.labelLarge, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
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
                        "مقياس الشاشة والواجهة (Screen Scale): ${(settings.uiScale * 100f).toInt()}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.foreground,
                    )
                    Text(
                        "اختصارات: Ctrl+= / Ctrl+- / Ctrl+0",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                    )
                }
                Slider(
                    value = settings.uiScale.coerceIn(0.75f, 1.40f),
                    onValueChange = { scale ->
                        uiScope.launch { controller.setUiScale(scale) }
                    },
                    valueRange = 0.75f..1.40f,
                    steps = 12,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.80f to "80% مضغوط", 0.90f to "90% مريح", 1.00f to "100% افتراضي", 1.15f to "115% واضح", 1.30f to "130% كبير").forEach { (preset, label) ->
                        val active = kotlin.math.abs(settings.uiScale - preset) < 0.025f
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable { uiScope.launch { controller.setUiScale(preset) } },
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text("حجم خط المحرر: ${settings.fontSizeSp.toInt()} pt", style = MaterialTheme.typography.labelMedium, color = c.muted)
                Slider(
                    value = settings.fontSizeSp.coerceIn(13f, 26f),
                    onValueChange = { size ->
                        uiScope.launch { controller.repo.updateSettings { it.copy(fontSizeSp = size) } }
                    },
                    valueRange = 13f..26f,
                )
                SettingToggleRow(
                    title = "تقليل الحركات والانتقالات (Reduce Motion)",
                    subtitle = "يخفف الانتقالات والرسوميات للراحة البصرية وسرعة الاستجابة",
                    checked = settings.reduceMotion,
                    onCheckedChange = { enabled ->
                        uiScope.launch { controller.repo.updateSettings { it.copy(reduceMotion = enabled) } }
                    },
                )
                SettingToggleRow(
                    title = "إنجازات هادئة بدون إزعاج (Quiet Achievements)",
                    subtitle = "يُسجّل التقدّم والملصقات بصمت في سجل الإنجازات",
                    checked = settings.quietAchievements,
                    onCheckedChange = { enabled ->
                        uiScope.launch { controller.repo.updateSettings { it.copy(quietAchievements = enabled) } }
                    },
                )
            }
        }

        // 2. Windows Desktop Integration & Local Markdown Mirror
        item {
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Text("تكامل سطح المكتب وويندوز", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                Spacer(modifier = Modifier.height(10.dp))
                SettingToggleRow(
                    title = "التصغير إلى شريط النظام (System Tray) عند الإغلاق",
                    subtitle = "يُبقي فاليث جاهزاً للتذكيرات والالتقاط السريع عند الضغط على زر الإغلاق ×",
                    checked = settings.minimizeToTrayOnClose,
                    onCheckedChange = { enabled ->
                        uiScope.launch { controller.repo.updateSettings { it.copy(minimizeToTrayOnClose = enabled) } }
                    },
                )
                SettingToggleRow(
                    title = "التشغيل التلقائي مع ويندوز",
                    subtitle = "يبدأ فاليث مصغّراً في شريط النظام عند تسجيل الدخول إلى ويندوز",
                    checked = settings.startWithWindows,
                    onCheckedChange = { enabled ->
                        uiScope.launch {
                            val exePath = WindowsStartupRegistry.resolveCurrentExecutablePath()
                            if (exePath != null) {
                                WindowsStartupRegistry.setEnabled(enabled, exePath)
                            }
                            controller.repo.updateSettings { it.copy(startWithWindows = enabled) }
                            controller.postStatusMessage(if (enabled) "تم تفعيل التشغيل مع ويندوز" else "تم إيقاف التشغيل مع ويندوز")
                        }
                    },
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("المزامنة المرآتية لمجلد Markdown محلي", style = MaterialTheme.typography.titleSmall, color = c.foreground)
                        Text(settings.markdownMirrorDir ?: "لم يتم اختيار مجلد مرآتي بعد", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VaelithPrimaryButton(
                            text = "اختيار مجلد",
                            icon = Icons.Rounded.FolderCopy,
                            onClick = {
                                val picked = WindowsFileDialogs.pickDirectory(title = "اختر مجلد المزامنة المرآتية لـ Markdown")
                                if (picked != null) {
                                    uiScope.launch {
                                        controller.repo.updateSettings { it.copy(markdownMirrorDir = picked.toString(), markdownMirrorAutoSync = true) }
                                        val synced = controller.mirrorService.syncAllToFolder(picked)
                                        controller.postStatusMessage("تمت مزامنة $synced ملاحظة إلى المجلد المرآتي")
                                    }
                                }
                            },
                        )
                        if (!settings.markdownMirrorDir.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.clickable {
                                    uiScope.launch {
                                        val dir = Path.of(settings.markdownMirrorDir!!)
                                        val synced = controller.mirrorService.syncAllToFolder(dir)
                                        controller.postStatusMessage("تم تحديث $synced ملف Markdown")
                                    }
                                },
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, tint = c.primary)
                                    Text("مزامنة الآن", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. PIN-Only Security (Zero Windows Hello)
        item {
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.primary)
                    Text("قفل الخزنة والخصوصية", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                }
                Text("الوضع الحالي: ${if (controller.storageMode == VaultStorageMode.PORTABLE) "محمول (مشفّر برمز الدخول)" else "قياسي (مشفّر بالكامل على جهازك)"}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                Spacer(modifier = Modifier.height(10.dp))
                Text("مهلة القفل التلقائي عند الخمول (مع تفعيل PIN):", style = MaterialTheme.typography.labelMedium, color = c.muted)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "إيقاف", 1 to "1 دقيقة", 5 to "5 دقائق", 15 to "15 دقيقة", 30 to "30 دقيقة").forEach { (mins, label) ->
                        val active = settings.autoLockMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable {
                                uiScope.launch {
                                    controller.repo.updateSettings { it.copy(autoLockMinutes = mins) }
                                    controller.postStatusMessage(if (mins == 0) "تم إيقاف القفل التلقائي" else "مهلة القفل التلقائي: $label")
                                }
                            },
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPinInput,
                        onValueChange = { currentPinInput = it },
                        label = { Text("الرمز الحالي (إن وُجد)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { newPinInput = it },
                        label = { Text("الرمز الجديد (6 خانات فأكثر)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VaelithPrimaryButton(
                        text = "تفعيل / تغيير رمز PIN",
                        icon = Icons.Rounded.Lock,
                        onClick = {
                            val msg = onChangePin(currentPinInput.ifBlank { null }, newPinInput)
                            controller.postStatusMessage(msg)
                            currentPinInput = ""
                            newPinInput = ""
                        },
                    )
                    if (controller.storageMode == VaultStorageMode.STANDARD) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.error.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, c.error.copy(alpha = 0.4f)),
                            modifier = Modifier.clickable {
                                val msg = onDisablePin(currentPinInput)
                                controller.postStatusMessage(msg)
                                currentPinInput = ""
                            },
                        ) {
                            Text("إلغاء قفل PIN", style = MaterialTheme.typography.labelLarge, color = c.error, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                        }
                    }
                }
            }
        }

        // 4. MYV3 Android v7 Backup, Obsidian ZIP & Portable USB Export
        item {
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Text("النسخ الاحتياطي المشفّر MYV3 (توافق 100% مع أندرويد v7)", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = backupPassphrase,
                    onValueChange = { backupPassphrase = it },
                    label = { Text("كلمة مرور التشفير لملف .mori") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VaelithPrimaryButton(
                        text = "تصدير .mori مشفّر",
                        icon = Icons.Rounded.Backup,
                        onClick = {
                            if (backupPassphrase.isBlank()) {
                                controller.postStatusMessage("أدخل كلمة مرور لتشفير النسخة الاحتياطية أولاً")
                                return@VaelithPrimaryButton
                            }
                            val target = WindowsFileDialogs.pickSaveFile(
                                title = "تصدير نسخة فاليث المشفّرة",
                                defaultFileName = "vaelith-backup.mori",
                                allowedExtensions = listOf("mori"),
                            )
                            if (target != null) {
                                uiScope.launch {
                                    runCatching {
                                        controller.backupService.exportMoriV3(target, backupPassphrase)
                                        controller.postStatusMessage("تم تصدير النسخة المشفّرة بنجاح")
                                    }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                                }
                            }
                        },
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clickable {
                            val src = WindowsFileDialogs.pickOpenFile(
                                title = "استعادة نسخة فاليث (.mori / .json)",
                                allowedExtensions = listOf("mori", "json"),
                            )
                            if (src != null) {
                                uiScope.launch {
                                    runCatching {
                                        val report = controller.backupService.importMoriOrJson(src, backupPassphrase.ifBlank { null })
                                        controller.postStatusMessage("تمت استعادة ${report.notesCount} ملاحظة بنجاح")
                                    }.onFailure { controller.postStatusMessage("فشلت الاستعادة: ${it.message}") }
                                }
                            }
                        },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, tint = c.primary)
                            Text("استعادة نسخة", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clickable {
                            val zip = WindowsFileDialogs.pickSaveFile(
                                title = "تصدير أرشيف Obsidian ZIP",
                                defaultFileName = "vaelith-obsidian.zip",
                                allowedExtensions = listOf("zip"),
                            )
                            if (zip != null) {
                                uiScope.launch {
                                    runCatching {
                                        val count = controller.backupService.exportObsidianZip(zip)
                                        controller.postStatusMessage("تم تصدير $count ملاحظة إلى Obsidian ZIP")
                                    }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                                }
                            }
                        },
                    ) {
                        Text("تصدير Obsidian ZIP", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = portablePinInput,
                        onValueChange = { portablePinInput = it },
                        label = { Text("رمز PIN للنسخة البورتابل (6 خانات فأكثر)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    VaelithPrimaryButton(
                        text = "تصدير نسخة بورتابل (USB)",
                        icon = Icons.Rounded.Usb,
                        onClick = {
                            if (portablePinInput.trim().length < 6) {
                                controller.postStatusMessage("يجب أن يكون رمز PIN البورتابل 6 خانات على الأقل")
                                return@VaelithPrimaryButton
                            }
                            val dir = WindowsFileDialogs.pickDirectory(title = "اختر مجلد أو فلاشة USB لتصدير النسخة البورتابل")
                            if (dir != null) {
                                val pinCopy = portablePinInput
                                portablePinInput = ""
                                uiScope.launch {
                                    val msg = onExportPortableBundle(dir, pinCopy)
                                    controller.postStatusMessage(msg)
                                }
                            }
                        },
                    )
                }
            }
        }

        // 5. About VÆLITH 1.2.0 «NEON» & Contributors
        item {
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp)) {
                Text("${MoriyumiReleaseInfo.DISPLAY_TAG_FULL} · نسخة ويندوز", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                Spacer(modifier = Modifier.height(4.dp))
                Text("تطوير ${MoriyumiReleaseInfo.DEVELOPER_AR} (${MoriyumiReleaseInfo.DEVELOPER_EN}) — مساحة كتابة ومعرفة محلية بالكامل دون إنترنت، متوافقة مع نسختك على الهاتف ومشاركة ملفات فاليث.", style = MaterialTheme.typography.bodySmall, color = c.muted)
                Spacer(modifier = Modifier.height(10.dp))
                Text("المساهمون في الأفكار:", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR.forEach { contributor ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = c.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.38f)),
                        ) {
                            Text(contributor, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text("مكتشفو الأخطاء وتحسين الجودة:", style = MaterialTheme.typography.labelMedium, color = c.secondary)
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("محمد أمين", "موسى علي").forEach { qa ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = c.secondary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.38f)),
                        ) {
                            Text(qa, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                        }
                    }
                }
            }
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
