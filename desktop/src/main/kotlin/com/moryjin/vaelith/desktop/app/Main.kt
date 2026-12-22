package com.moryjin.vaelith.desktop.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.vaelith.desktop.media.DesktopAmbientPreset
import com.moryjin.vaelith.desktop.media.DesktopAmbientSoundEngine
import com.moryjin.vaelith.desktop.media.DesktopAudioRecorder
import com.moryjin.vaelith.desktop.media.WindowsMediaFoundationPlayer
import com.moryjin.vaelith.desktop.media.WindowsSapiTtsEngine
import com.moryjin.vaelith.desktop.state.DesktopStudio
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.state.FocusAndReminderScheduler
import com.moryjin.vaelith.desktop.state.TabsCoordinator
import com.moryjin.vaelith.desktop.storage.DesktopMarkdownMirrorService
import com.moryjin.vaelith.desktop.storage.DesktopVaultRepository
import com.moryjin.vaelith.desktop.storage.LegacyV6VaultMigrator
import com.moryjin.vaelith.desktop.storage.MigrationStatus
import com.moryjin.vaelith.desktop.storage.UnlockResult
import com.moryjin.vaelith.desktop.storage.VaelithBackupService
import com.moryjin.vaelith.desktop.storage.VaelithDesktopDatabase
import com.moryjin.vaelith.desktop.storage.VaultKeyManager
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.ui.shell.LockOverlay
import com.moryjin.vaelith.desktop.ui.shell.VaelithDesktopApp
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassBackdrop
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.paletteForMode
import com.moryjin.vaelith.desktop.win32.DwmWindowEffects
import com.moryjin.vaelith.desktop.win32.WindowsBackdropMode
import com.moryjin.vaelith.desktop.win32.WindowsTrayAndToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import java.awt.Dimension
import java.awt.Frame
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private data class VaultLaunchConfig(
    val vaultDir: Path,
    val mode: VaultStorageMode,
)

private sealed interface VaultAppSession {
    data class Locked(val errorMessage: String? = null) : VaultAppSession
    data class Unlocked(
        val db: VaelithDesktopDatabase,
        val repo: DesktopVaultRepository,
        val scope: CoroutineScope,
        val controller: DesktopVaultController,
        val scheduler: FocusAndReminderScheduler,
        val audioPlayer: WindowsMediaFoundationPlayer,
        val ttsEngine: WindowsSapiTtsEngine,
        val ambientEngine: DesktopAmbientSoundEngine,
        val audioRecorder: DesktopAudioRecorder,
    ) : VaultAppSession
    data class FatalError(val message: String) : VaultAppSession
}

private fun resolveVaultLaunchConfig(): VaultLaunchConfig {
    // Check executable directory first so portable mode works even when launched via file association double-click
    val exeDir = runCatching {
        ProcessHandle.current().info().command().orElse(null)?.let { Path.of(it).toAbsolutePath().parent }
    }.getOrNull()
    val userDir = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()
    val candidateDirs = listOfNotNull(exeDir, userDir).distinct()
    for (dir in candidateDirs) {
        if (Files.isRegularFile(dir.resolve("portable.flag"))) {
            return VaultLaunchConfig(
                vaultDir = dir.resolve("VaelithData"),
                mode = VaultStorageMode.PORTABLE,
            )
        }
    }

    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
    val standardDir = if (appData != null) {
        Path.of(appData).resolve("Vaelith")
    } else {
        Path.of(System.getProperty("user.home")).resolve(".vaelith")
    }
    return VaultLaunchConfig(
        vaultDir = standardDir.toAbsolutePath().normalize(),
        mode = VaultStorageMode.STANDARD,
    )
}

internal fun extractMoriPathFromArgs(args: List<String>): Path? {
    for (raw in args) {
        val cleaned = raw.trim().trim('"').trim()
        if (cleaned.isEmpty() || cleaned.startsWith("-")) continue
        if (cleaned.lowercase(Locale.ROOT).endsWith(".mori")) {
            val path = runCatching { Path.of(cleaned).toAbsolutePath().normalize() }.getOrNull()
            if (path != null) return path
        }
    }
    return null
}

internal fun extractVaelithPackagePathFromArgs(args: List<String>): Path? {
    for (raw in args) {
        val cleaned = raw.trim().trim('"').trim()
        if (cleaned.isEmpty() || cleaned.startsWith("-")) continue
        if (cleaned.lowercase(Locale.ROOT).endsWith(".vaelith")) {
            val path = runCatching { Path.of(cleaned).toAbsolutePath().normalize() }.getOrNull()
            if (path != null) return path
        }
    }
    return null
}

private fun openUnlockedSession(
    config: VaultLaunchConfig,
    keyManager: VaultKeyManager,
    success: UnlockResult.Success,
    tray: WindowsTrayAndToast,
): VaultAppSession {
    val dbPath = config.vaultDir.resolve("vaelith.db")
    return try {
        val db = VaelithDesktopDatabase(dbPath, success.dbKeyHex)
        val repo = DesktopVaultRepository(config.vaultDir, db, success.secretNoteKey)
        val backupService = VaelithBackupService(repo, keyManager)
        val mirrorService = DesktopMarkdownMirrorService(repo)
        val tabs = TabsCoordinator()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = DesktopVaultController(
            repo = repo,
            backupService = backupService,
            mirrorService = mirrorService,
            tabs = tabs,
            storageMode = config.mode,
            scope = scope,
        )
        val scheduler = FocusAndReminderScheduler(
            repo = repo,
            scope = scope,
            onReminderDue = { event ->
                tray.showNotification("تذكير VÆLITH", event.title)
            },
            onFocusComplete = { completedSessions ->
                tray.showNotification(
                    "اكتملت جلسة التركيز",
                    "أنجزت $completedSessions جلسة تركيز عميق بنجاح",
                )
            },
            onReminderRescheduled = controller::syncNoteReminderFromScheduler,
        ).apply {
            setFocusMinutes(repo.settings.value.defaultFocusMinutes)
            startLoop()
        }

        // Safe legacy v6 auto-migration check (never modifies source file, skips if vault non-empty)
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (repo.activeSummaries.value.isEmpty()) {
                    val migrator = LegacyV6VaultMigrator()
                    val legacyFiles = migrator.detectLegacyVaults()
                    for (legacyFile in legacyFiles) {
                        val report = migrator.migrateIfNeeded(legacyFile, repo)
                        if (report.status == MigrationStatus.MIGRATED) {
                            controller.postStatusMessage("تم ترحيل ${report.migratedNotes} ملاحظة من خزنة قديمة بأمان")
                            break
                        }
                    }
                }
            }
        }

        val audioPlayer = WindowsMediaFoundationPlayer()
        val ttsEngine = WindowsSapiTtsEngine()
        val ambientEngine = DesktopAmbientSoundEngine()
        val audioRecorder = DesktopAudioRecorder()

        VaultAppSession.Unlocked(
            db = db,
            repo = repo,
            scope = scope,
            controller = controller,
            scheduler = scheduler,
            audioPlayer = audioPlayer,
            ttsEngine = ttsEngine,
            ambientEngine = ambientEngine,
            audioRecorder = audioRecorder,
        )
    } catch (t: Throwable) {
        VaultAppSession.FatalError(
            "تعذّر فتح قاعدة البيانات المشفّرة: ${t.message ?: t::class.simpleName}",
        )
    } finally {
        MoriyumiSecurityEngine.wipe(success.secretNoteKey)
    }
}

private fun closeSessionCleanly(session: VaultAppSession?) {
    if (session is VaultAppSession.Unlocked) {
        runCatching { session.audioRecorder.close() }
        runCatching { session.ambientEngine.close() }
        runCatching { session.ttsEngine.close() }
        runCatching { session.audioPlayer.close() }
        runCatching { session.scheduler.close() }
        runCatching {
            runBlocking { session.controller.flushPendingSave() }
        }
        runCatching { session.scope.cancel() }
        runCatching { session.repo.close() }
    }
}

fun main(args: Array<String>) {
    val launchArgs = args.toList()
    val config = resolveVaultLaunchConfig()
    val singleInstanceBridge = SingleInstanceBridge(config.vaultDir)
    val incomingArgsChannel = Channel<List<String>>(Channel.UNLIMITED)

    if (!singleInstanceBridge.tryAcquirePrimary { forwarded -> incomingArgsChannel.trySend(forwarded) }) {
        singleInstanceBridge.forwardArgsToRunningInstance(launchArgs)
        singleInstanceBridge.close()
        return
    }

    val startMinimized = launchArgs.any { it.equals("--minimized", ignoreCase = true) }
    val initialMoriPath = extractMoriPathFromArgs(launchArgs)
    val initialVaelithPkgPath = extractVaelithPackagePathFromArgs(launchArgs)

    application {
        val keyManager = remember(config) { VaultKeyManager(config.vaultDir, config.mode) }
        val sessionRef = remember { AtomicReference<VaultAppSession?>(null) }
        val shutdownStarted = remember { AtomicBoolean(false) }

        val windowState = rememberWindowState(
            width = 1360.dp,
            height = 860.dp,
            position = WindowPosition(Alignment.Center),
        )

        var isWindowVisible by remember { mutableStateOf(true) }
        var showWindowSignal by remember { mutableStateOf(0L) }
        var pendingMoriPath by remember { mutableStateOf(initialMoriPath) }
        var pendingVaelithPkgPath by remember { mutableStateOf(initialVaelithPkgPath) }
        var session by remember { mutableStateOf<VaultAppSession>(VaultAppSession.Locked()) }

        fun bringWindowToFront() {
            isWindowVisible = true
            windowState.isMinimized = false
            showWindowSignal += 1L
        }

        lateinit var tray: WindowsTrayAndToast

        fun releaseAllResourcesOnce() {
            if (!shutdownStarted.compareAndSet(false, true)) return
            closeSessionCleanly(sessionRef.getAndSet(null))
            runCatching { incomingArgsChannel.close() }
            runCatching { tray.close() }
            runCatching { singleInstanceBridge.close() }
        }

        fun exitAppCleanly() {
            releaseAllResourcesOnce()
            exitApplication()
        }

        fun lockVaultIfPinEnabled() {
            val active = sessionRef.get() as? VaultAppSession.Unlocked ?: return
            val keyState = keyManager.inspectState()
            if (keyState.pinRequired) {
                closeSessionCleanly(active)
                val locked = VaultAppSession.Locked()
                sessionRef.set(locked)
                session = locked
            } else {
                val msg = "فعّل رمز PIN من الإعدادات لتفعيل القفل الفوري"
                active.controller.postStatusMessage(msg)
                if (!isWindowVisible) {
                    tray.showNotification("قفل الخزنة", msg)
                }
            }
        }

        tray = remember {
            WindowsTrayAndToast(
                onShowWindow = {
                    SwingUtilities.invokeLater { bringWindowToFront() }
                },
                onQuickNote = {
                    SwingUtilities.invokeLater {
                        bringWindowToFront()
                        val active = sessionRef.get() as? VaultAppSession.Unlocked
                        if (active != null) {
                            active.controller.tabs.openStudio(DesktopStudio.NOTES)
                            active.scope.launch {
                                active.controller.createNewNote(
                                    kind = NoteKind.TEXT,
                                    folderId = active.controller.filterState.value.folderId,
                                )
                            }
                        }
                    }
                },
                onLockNow = {
                    SwingUtilities.invokeLater { lockVaultIfPinEnabled() }
                },
                onExitApp = {
                    SwingUtilities.invokeLater { exitAppCleanly() }
                },
            )
        }

        val trayInstalled = remember(tray) {
            val installed = tray.install()
            if (startMinimized && installed) {
                isWindowVisible = false
            }
            installed
        }

        // Open initial vault session once after tray is constructed
        remember(tray) {
            val initialSession = when (val initial = keyManager.unlockOrInitialize(pin = null)) {
                is UnlockResult.Success -> openUnlockedSession(config, keyManager, initial, tray)
                UnlockResult.PinRequired -> VaultAppSession.Locked()
                UnlockResult.InvalidPin -> VaultAppSession.Locked("رمز PIN غير صالح")
                is UnlockResult.CorruptedKeyFile -> VaultAppSession.FatalError(
                    "تعذّر قراءة ملف مفتاح الخزنة (لم يتم المساس بقاعدة البيانات): ${initial.reason}",
                )
            }
            sessionRef.set(initialSession)
            session = initialSession
            true
        }

        DisposableEffect(Unit) {
            onDispose {
                releaseAllResourcesOnce()
            }
        }

        // Listen for forwarded arguments from secondary instances (including Arabic Unicode .mori & .vaelith paths)
        LaunchedEffect(Unit) {
            for (forwardedArgs in incomingArgsChannel) {
                bringWindowToFront()
                val forwardedMori = extractMoriPathFromArgs(forwardedArgs)
                if (forwardedMori != null) {
                    pendingMoriPath = forwardedMori
                }
                val forwardedPkg = extractVaelithPackagePathFromArgs(forwardedArgs)
                if (forwardedPkg != null) {
                    pendingVaelithPkgPath = forwardedPkg
                }
            }
        }

        // Hand off pending .mori restore path as soon as the vault is unlocked
        LaunchedEffect(session, pendingMoriPath) {
            val active = session as? VaultAppSession.Unlocked ?: return@LaunchedEffect
            val moriPath = pendingMoriPath ?: return@LaunchedEffect
            pendingMoriPath = null
            bringWindowToFront()
            active.controller.enqueueMoriRestore(moriPath)
        }

        // Hand off pending .vaelith portable note package import as soon as the vault is unlocked
        LaunchedEffect(session, pendingVaelithPkgPath) {
            val active = session as? VaultAppSession.Unlocked ?: return@LaunchedEffect
            val pkgPath = pendingVaelithPkgPath ?: return@LaunchedEffect
            pendingVaelithPkgPath = null
            bringWindowToFront()
            active.scope.launch(Dispatchers.IO) {
                runCatching {
                    require(Files.isRegularFile(pkgPath)) { "الملف غير موجود" }
                    require(Files.size(pkgPath) <= 20L * 1024L * 1024L) { "حجم الملف يتجاوز 20 MB" }
                    val raw = Files.readAllBytes(pkgPath)
                    if (com.moryjin.moriyumi.core.data.VaelithNotePackageEngine.isEncryptedPackage(raw)) {
                        active.controller.postStatusMessage("حزمة .vaelith محمية بكلمة مرور — افتحها من أدوات فاليث (Ctrl+Shift+U) مع إدخال كلمة المرور")
                        return@runCatching
                    }
                    active.controller.importVaelithPackage(pkgPath).getOrThrow()
                }.onFailure { err ->
                    active.controller.postStatusMessage("تعذّر فتح حزمة .vaelith: ${err.message ?: "ملف غير صالح"}")
                }
            }
        }

        fun handleWindowCloseRequest() {
            val active = sessionRef.get()
            if (active is VaultAppSession.Unlocked) {
                runCatching {
                    runBlocking { active.controller.flushPendingSave() }
                }
                val shouldMinimizeToTray = trayInstalled && active.repo.settings.value.minimizeToTrayOnClose
                if (shouldMinimizeToTray) {
                    isWindowVisible = false
                    return
                }
            }
            exitAppCleanly()
        }

        Window(
            visible = isWindowVisible,
            onCloseRequest = ::handleWindowCloseRequest,
            state = windowState,
            title = MoriyumiReleaseInfo.DISPLAY_TAG_FULL,
            undecorated = false,
            resizable = true,
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(960, 620)
                runCatching {
                    val iconStream = object {}.javaClass.classLoader?.getResourceAsStream("icons/vaelith_a1_256.png")
                    if (iconStream != null) {
                        window.iconImage = javax.imageio.ImageIO.read(iconStream)
                    }
                }
                DwmWindowEffects.applyWindowsBackdrop(window, isDark = true)
            }

            LaunchedEffect(showWindowSignal, isWindowVisible) {
                if (isWindowVisible) {
                    if (showWindowSignal > 0L) {
                        runCatching {
                            window.isVisible = true
                            window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                            window.toFront()
                            window.requestFocus()
                        }
                    }
                    val curSettings = (sessionRef.get() as? VaultAppSession.Unlocked)?.repo?.settings?.value
                    val resolvedDark = curSettings?.let { paletteForMode(it.themeMode).isDark } ?: true
                    val resolvedBackdrop = curSettings?.windowsBackdropMode?.let { name ->
                        runCatching { WindowsBackdropMode.valueOf(name) }.getOrDefault(WindowsBackdropMode.MICA)
                    } ?: WindowsBackdropMode.MICA
                    DwmWindowEffects.applyWindowsBackdrop(
                        window = window,
                        isDark = resolvedDark,
                        backdropMode = resolvedBackdrop,
                    )
                }
            }

            when (val active = session) {
                is VaultAppSession.Unlocked -> {
                    val focusState by active.scheduler.focusState.collectAsState()
                    val ambientPreset by active.ambientEngine.activePreset.collectAsState()
                    val isRecording by active.audioRecorder.isRecording.collectAsState()
                    val unlockedSettings by active.repo.settings.collectAsState()
                    val lastActivityMs = remember(active) { AtomicLong(System.currentTimeMillis()) }
                    var pendingRecordingPath by remember { mutableStateOf<Path?>(null) }
                    val focusCountdownText = remember(focusState) {
                        active.scheduler.formattedCountdown()
                    }
                    val ambientLabel = if (ambientPreset == DesktopAmbientPreset.OFF) null else ambientPreset.labelAr

                    LaunchedEffect(active, unlockedSettings.autoLockMinutes) {
                        val minutes = unlockedSettings.autoLockMinutes
                        if (minutes <= 0) return@LaunchedEffect
                        val timeoutMs = minutes * 60_000L
                        while (true) {
                            delay(5_000L)
                            val idle = System.currentTimeMillis() - lastActivityMs.get()
                            if (idle >= timeoutMs && keyManager.inspectState().pinRequired) {
                                lockVaultIfPinEnabled()
                                break
                            }
                        }
                    }

                    VaelithDesktopApp(
                        controller = active.controller,
                        windowScope = this,
                        isWindowVisible = isWindowVisible,
                        isMaximized = windowState.placement == WindowPlacement.Maximized,
                        onMinimize = { windowState.isMinimized = true },
                        onToggleMaximize = {
                            windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                WindowPlacement.Floating
                            } else {
                                WindowPlacement.Maximized
                            }
                        },
                        onCloseRequest = ::handleWindowCloseRequest,
                        onLockNow = ::lockVaultIfPinEnabled,
                        onPlayAudio = { attachment ->
                            val resolved = active.controller.resolveAttachmentPath(attachment.uri)
                            if (resolved == null) {
                                active.controller.postStatusMessage("الملف الصوتي غير متوفر محلياً — يرجى إعادة ربطه")
                            } else {
                                active.audioPlayer.play(resolved)
                                val err = active.audioPlayer.state.value.errorMessage
                                if (err != null) {
                                    active.controller.postStatusMessage(err)
                                } else {
                                    active.controller.postStatusMessage("جاري تشغيل: ${attachment.name}")
                                }
                            }
                        },
                        onRecordAudio = {
                            if (!isRecording) {
                                val target = active.repo.vaultDir
                                    .resolve("attachments")
                                    .resolve("voice_${System.currentTimeMillis()}.wav")
                                if (active.audioRecorder.startRecording(target)) {
                                    pendingRecordingPath = target
                                    active.controller.postStatusMessage("بدأ التسجيل الصوتي — اضغط مجدداً للإيقاف والحفظ")
                                } else {
                                    active.controller.postStatusMessage("تعذّر الوصول للميكروفون على هذا الجهاز")
                                }
                            } else {
                                val sec = active.audioRecorder.stopRecording()
                                val wavFile = pendingRecordingPath
                                pendingRecordingPath = null
                                if (wavFile != null && Files.isRegularFile(wavFile)) {
                                    active.scope.launch {
                                        runCatching {
                                            val attached = active.repo.saveAttachmentFromFile(
                                                source = wavFile,
                                                type = AttachmentType.AUDIO,
                                                durationSec = sec,
                                            )
                                            runCatching { Files.deleteIfExists(wavFile) }
                                            active.controller.updateActiveNote { note ->
                                                note.copy(attachments = note.attachments + attached)
                                            }
                                            active.controller.saveActiveNoteNow()
                                            active.controller.postStatusMessage("تم حفظ التسجيل الصوتي (${sec} ث)")
                                        }.onFailure {
                                            active.controller.postStatusMessage("تعذّر إرفاق التسجيل الصوتي")
                                        }
                                    }
                                }
                            }
                        },
                        onReadAloud = { text ->
                            if (active.ttsEngine.isSpeaking.value) {
                                active.ttsEngine.stop()
                                active.controller.postStatusMessage("تم إيقاف القراءة الصوتية")
                            } else {
                                active.ttsEngine.speak(text)
                                active.controller.postStatusMessage("جاري القراءة الصوتية الآن")
                            }
                        },
                        onAmbientClick = {
                            val presets = DesktopAmbientPreset.entries
                            val next = presets[(presets.indexOf(ambientPreset) + 1) % presets.size]
                            active.ambientEngine.setPreset(next)
                            active.controller.postStatusMessage("الصوت المحيطي: ${next.labelAr}")
                        },
                        focusCountdownText = focusCountdownText,
                        ambientPresetLabel = ambientLabel,
                        scheduler = active.scheduler,
                        ambientEngine = active.ambientEngine,
                        onChangePin = { currentPin, newPin ->
                            withContext(Dispatchers.IO) {
                                when (val res = keyManager.enableOrChangePin(currentPin, newPin)) {
                                    is UnlockResult.Success -> {
                                        try {
                                            active.repo.updateSettings { it.copy(securityEnabled = true) }
                                        } finally {
                                            MoriyumiSecurityEngine.wipe(res.secretNoteKey)
                                        }
                                        "تم تحديث رمز PIN للخزنة بنجاح"
                                    }
                                    UnlockResult.InvalidPin -> "الرمز الحالي غير صحيح أو الرمز الجديد أقل من 6 خانات"
                                    UnlockResult.PinRequired -> "يرجى إدخال الرمز الحالي أولاً"
                                    is UnlockResult.CorruptedKeyFile -> "تعذّر تحديث ملف المفتاح"
                                }
                            }
                        },
                        onDisablePin = { currentPin ->
                            withContext(Dispatchers.IO) {
                                when (val res = keyManager.disablePin(currentPin)) {
                                    is UnlockResult.Success -> {
                                        try {
                                            active.repo.updateSettings { it.copy(securityEnabled = false) }
                                        } finally {
                                            MoriyumiSecurityEngine.wipe(res.secretNoteKey)
                                        }
                                        "تم إلغاء قفل PIN والعودة لحماية النظام التلقائية"
                                    }
                                    else -> "الرمز الحالي غير صحيح"
                                }
                            }
                        },
                        onExportPortableBundle = { targetDir, portablePin ->
                            runCatching {
                                active.controller.flushPendingSave()
                                val keyRes = keyManager.unlockOrInitialize(pin = null) as? UnlockResult.Success
                                    ?: throw IllegalStateException("استخدم تصدير .mori المشفّر عند تفعيل رمز PIN أو أعد إدخال الرمز")
                                try {
                                    active.controller.backupService.exportPortableBundle(
                                        appImageDir = null,
                                        targetDir = targetDir,
                                        dbKeyHex = keyRes.dbKeyHex,
                                        secretNoteKey = keyRes.secretNoteKey,
                                        portablePin = portablePin,
                                    )
                                } finally {
                                    MoriyumiSecurityEngine.wipe(keyRes.secretNoteKey)
                                }
                                "تم تصدير الخزنة البورتابل المشفّرة بنجاح إلى: $targetDir"
                            }.getOrElse { err ->
                                "تعذّر تصدير النسخة البورتابل: ${err.message}"
                            }
                        },
                        onUserActivity = { lastActivityMs.set(System.currentTimeMillis()) },
                    )
                }
                is VaultAppSession.Locked -> {
                    VaelithDesktopTheme(mode = MoriyumiThemeMode.MORI_GLASS) {
                        val lockScope = rememberCoroutineScope()
                        var failedPinAttempts by remember { mutableStateOf(0) }
                        var pinLockoutUntilNano by remember { mutableStateOf(0L) }
                        var isUnlocking by remember { mutableStateOf(false) }

                        LockOverlay(
                            isPortableMode = config.mode == VaultStorageMode.PORTABLE,
                            errorMessage = active.errorMessage,
                            onUnlock = { enteredPin ->
                                if (isUnlocking) return@LockOverlay
                                val nowNano = System.nanoTime()
                                if (pinLockoutUntilNano > nowNano) {
                                    val remSec = (((pinLockoutUntilNano - nowNano) / 1_000_000_000L) + 1L).coerceAtLeast(1L)
                                    val locked = VaultAppSession.Locked("تم تقييد المحاولات مؤقتاً — انتظر $remSec ثانية")
                                    sessionRef.set(locked)
                                    session = locked
                                    return@LockOverlay
                                }
                                isUnlocking = true
                                lockScope.launch(Dispatchers.Default) {
                                    try {
                                        val res = keyManager.unlockOrInitialize(pin = enteredPin)
                                        val nextSession = when (res) {
                                            is UnlockResult.Success -> {
                                                failedPinAttempts = 0
                                                pinLockoutUntilNano = 0L
                                                openUnlockedSession(config, keyManager, res, tray)
                                            }
                                            UnlockResult.InvalidPin -> {
                                                failedPinAttempts += 1
                                                val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(failedPinAttempts)
                                                if (lockMs > 0L) {
                                                    pinLockoutUntilNano = System.nanoTime() + lockMs * 1_000_000L
                                                    VaultAppSession.Locked("رمز PIN غير صحيح — تم القفل المؤقت لمدة ${lockMs / 1000L} ثانية")
                                                } else {
                                                    VaultAppSession.Locked("رمز PIN غير صحيح — حاول مرة أخرى")
                                                }
                                            }
                                            UnlockResult.PinRequired -> {
                                                VaultAppSession.Locked("يرجى إدخال رمز PIN للخزنة")
                                            }
                                            is UnlockResult.CorruptedKeyFile -> {
                                                VaultAppSession.FatalError(
                                                    "ملف مفتاح الخزنة تالف (لم يتم المساس ببياناتك): ${res.reason}",
                                                )
                                            }
                                        }
                                        withContext(Dispatchers.Main) {
                                            sessionRef.set(nextSession)
                                            session = nextSession
                                        }
                                    } finally {
                                        isUnlocking = false
                                    }
                                }
                            },
                        )
                    }
                }
                is VaultAppSession.FatalError -> {
                    VaultFatalErrorScreen(
                        message = active.message,
                        onExit = ::exitAppCleanly,
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultFatalErrorScreen(
    message: String,
    onExit: () -> Unit,
) {
    VaelithDesktopTheme(mode = MoriyumiThemeMode.MORI_GLASS) {
        val c = VaelithDesktopTheme.colors
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            VaelithGlassBackdrop()
            VaelithGlassCard(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .padding(24.dp),
                containerColor = c.surfaceElevated,
                contentPadding = PaddingValues(28.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = c.error,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "تنبيه أمان الخزنة",
                    style = MaterialTheme.typography.titleLarge,
                    color = c.foreground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(20.dp))
                VaelithPrimaryButton(
                    text = "إغلاق التطبيق بأمان",
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
