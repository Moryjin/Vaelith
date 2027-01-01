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
import com.moryjin.vaelith.desktop.platform.DesktopPaths
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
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
import com.moryjin.vaelith.desktop.win32.WindowsCommandLine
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
import java.awt.AWTEvent
import java.awt.Dimension
import java.awt.Frame
import java.awt.Toolkit
import java.awt.event.AWTEventListener
import java.net.URI
import java.nio.charset.StandardCharsets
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
        val dbKeyHex: String,
        val sessionSecretKey: ByteArray,
    ) : VaultAppSession
    data class KeyringLocked(val message: String) : VaultAppSession
    data class FatalError(val message: String) : VaultAppSession
}

private data class DesktopPinLockoutState(
    val failedAttempts: Int = 0,
    val lockoutUntilWallMs: Long = 0L,
)

private fun readPersistedPinLockout(vaultDir: Path): DesktopPinLockoutState = runCatching {
    val f = vaultDir.resolve("pin_lockout.state")
    if (!Files.isRegularFile(f) || Files.size(f) > 128L) return@runCatching DesktopPinLockoutState()
    val parts = Files.readString(f, Charsets.UTF_8).trim().split(":")
    if (parts.size != 2) return@runCatching DesktopPinLockoutState()
    val fails = parts[0].toIntOrNull()?.coerceIn(0, 100) ?: 0
    val until = parts[1].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val now = System.currentTimeMillis()
    val maxLock = MoriyumiSecurityEngine.computeLockoutDurationMs(fails)
    val clampedUntil = if (maxLock > 0L && until > now) until.coerceAtMost(now + maxLock) else 0L
    DesktopPinLockoutState(failedAttempts = fails, lockoutUntilWallMs = clampedUntil)
}.getOrDefault(DesktopPinLockoutState())

private fun persistPinLockout(vaultDir: Path, state: DesktopPinLockoutState) {
    runCatching {
        Files.createDirectories(vaultDir)
        DesktopPaths.enforcePrivateDirectoryPermissions(vaultDir)
        val f = vaultDir.resolve("pin_lockout.state")
        if (state.failedAttempts <= 0 && state.lockoutUntilWallMs <= 0L) {
            Files.deleteIfExists(f)
        } else {
            Files.writeString(f, "${state.failedAttempts}:${state.lockoutUntilWallMs}", Charsets.UTF_8)
            DesktopPaths.enforcePrivateFilePermissions(f)
        }
    }
}

private fun resolveVaultLaunchConfig(): VaultLaunchConfig {
    val resolved = DesktopPaths.resolveVaultLocation()
    runCatching { Files.createDirectories(resolved.vaultDir) }
    DesktopPaths.enforcePrivateDirectoryPermissions(resolved.vaultDir)
    return VaultLaunchConfig(
        vaultDir = resolved.vaultDir,
        mode = resolved.mode,
    )
}

internal fun normalizeCliFileArgToPath(raw: String): Path? {
    val cleaned = raw.trim().trim('"').trim()
    if (cleaned.isEmpty() || cleaned.startsWith("-")) return null
    if (cleaned.startsWith("file://", ignoreCase = true)) {
        val decodedUriPath = decodeFileUriToPathString(cleaned) ?: return null
        return runCatching { Path.of(decodedUriPath).toAbsolutePath().normalize() }.getOrNull()
    }
    return runCatching { Path.of(cleaned).toAbsolutePath().normalize() }.getOrNull()
}

private fun decodeFileUriToPathString(rawUri: String): String? {
    val uriObj = runCatching { URI(rawUri) }.getOrNull()
    val candidate = if (uriObj != null) {
        if (!uriObj.scheme.equals("file", ignoreCase = true)) return null
        val authority = uriObj.authority
        if (!authority.isNullOrEmpty() && !authority.equals("localhost", ignoreCase = true)) {
            return null
        }
        uriObj.path?.takeIf { it.isNotEmpty() } ?: return null
    } else {
        val withoutScheme = rawUri.substring("file://".length)
        val pathPart = when {
            withoutScheme.startsWith("localhost/", ignoreCase = true) ->
                withoutScheme.substring("localhost".length)
            withoutScheme.startsWith("/") -> withoutScheme
            else -> return null
        }
        percentDecodeUtf8(pathPart)
    }

    val normalized = if (
        DesktopPlatform.isWindows &&
        candidate.length >= 3 &&
        candidate[0] == '/' &&
        candidate[1].isLetter() &&
        candidate[2] == ':'
    ) {
        candidate.substring(1)
    } else {
        candidate
    }
    return normalized.takeIf { it.isNotBlank() }
}

private fun percentDecodeUtf8(input: String): String {
    val out = java.io.ByteArrayOutputStream(input.length)
    var i = 0
    while (i < input.length) {
        val ch = input[i]
        if (ch == '%' && i + 2 < input.length) {
            val hi = Character.digit(input[i + 1], 16)
            val lo = Character.digit(input[i + 2], 16)
            if (hi >= 0 && lo >= 0) {
                out.write((hi shl 4) or lo)
                i += 3
                continue
            }
        }
        val bytes = ch.toString().toByteArray(StandardCharsets.UTF_8)
        out.write(bytes)
        i += 1
    }
    return out.toString(StandardCharsets.UTF_8)
}

internal fun extractMoriPathFromArgs(args: List<String>): Path? {
    for (raw in args) {
        val path = normalizeCliFileArgToPath(raw) ?: continue
        val fileName = path.fileName?.toString().orEmpty()
        if (fileName.lowercase(Locale.ROOT).endsWith(".mori")) {
            return path
        }
    }
    return null
}

internal fun extractVaelithPackagePathFromArgs(args: List<String>): Path? {
    for (raw in args) {
        val path = normalizeCliFileArgToPath(raw) ?: continue
        val fileName = path.fileName?.toString().orEmpty()
        if (fileName.lowercase(Locale.ROOT).endsWith(".vaelith")) {
            return path
        }
    }
    return null
}

private val DIRECT_OPEN_IMPORT_EXTENSIONS = setOf(
    "pdf", "docx", "doc", "md", "markdown", "txt", "png", "jpg", "jpeg", "webp", "gif", "bmp",
)

internal fun extractImportableFilePathsFromArgs(args: List<String>): List<Path> =
    args.mapNotNull { raw ->
        val path = normalizeCliFileArgToPath(raw) ?: return@mapNotNull null
        val fileName = path.fileName?.toString().orEmpty()
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext !in DIRECT_OPEN_IMPORT_EXTENSIONS) return@mapNotNull null
        path
    }

private fun openUnlockedSession(
    config: VaultLaunchConfig,
    keyManager: VaultKeyManager,
    success: UnlockResult.Success,
    tray: WindowsTrayAndToast,
): VaultAppSession {
    val dbPath = config.vaultDir.resolve("vaelith.db")
    var db: VaelithDesktopDatabase? = null
    var repo: DesktopVaultRepository? = null
    var scope: CoroutineScope? = null
    var scheduler: FocusAndReminderScheduler? = null
    val sessionSecretCopy = success.secretNoteKey.copyOf()
    return try {
        val openedDb = VaelithDesktopDatabase(dbPath, success.dbKeyHex)
        db = openedDb
        val openedRepo = DesktopVaultRepository(config.vaultDir, openedDb, success.secretNoteKey)
        repo = openedRepo
        val backupService = VaelithBackupService(openedRepo, keyManager)
        val mirrorService = DesktopMarkdownMirrorService(openedRepo)
        val tabs = TabsCoordinator()
        val openedScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = openedScope
        val controller = DesktopVaultController(
            repo = openedRepo,
            backupService = backupService,
            mirrorService = mirrorService,
            tabs = tabs,
            storageMode = config.mode,
            scope = openedScope,
        )
        val openedScheduler = FocusAndReminderScheduler(
            repo = openedRepo,
            scope = openedScope,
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
            setFocusMinutes(openedRepo.settings.value.defaultFocusMinutes)
            startLoop()
        }
        scheduler = openedScheduler

        // Safe legacy v6 auto-migration check (never modifies source file, skips if vault non-empty)
        openedScope.launch(Dispatchers.IO) {
            runCatching {
                if (openedRepo.activeSummaries.value.isEmpty()) {
                    val migrator = LegacyV6VaultMigrator()
                    val legacyFiles = migrator.detectLegacyVaults()
                    for (legacyFile in legacyFiles) {
                        val report = migrator.migrateIfNeeded(legacyFile, openedRepo)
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
            db = openedDb,
            repo = openedRepo,
            scope = openedScope,
            controller = controller,
            scheduler = openedScheduler,
            audioPlayer = audioPlayer,
            ttsEngine = ttsEngine,
            ambientEngine = ambientEngine,
            audioRecorder = audioRecorder,
            dbKeyHex = success.dbKeyHex,
            sessionSecretKey = sessionSecretCopy,
        )
    } catch (t: Throwable) {
        MoriyumiSecurityEngine.wipe(sessionSecretCopy)
        runCatching { scheduler?.close() }
        runCatching { scope?.cancel() }
        runCatching { repo?.close() }
        if (repo == null) runCatching { db?.close() }
        VaultAppSession.FatalError(
            "تعذّر فتح قاعدة البيانات المشفّرة: ${t.message ?: t::class.simpleName}",
        )
    } finally {
        MoriyumiSecurityEngine.wipe(success.secretNoteKey)
    }
}

private fun closeSessionCleanly(session: VaultAppSession?) {
    if (session is VaultAppSession.Unlocked) {
        synchronized(session) {
            MoriyumiSecurityEngine.wipe(session.sessionSecretKey)
        }
        runCatching { session.audioRecorder.cancelAndDiscard() }
        runCatching { session.audioRecorder.close() }
        runCatching { session.ambientEngine.close() }
        runCatching { session.ttsEngine.close() }
        runCatching { session.audioPlayer.close() }
        runCatching { session.scheduler.close() }
        runCatching {
            runBlocking { session.controller.flushPendingSave() }
        }
        runCatching { session.controller.close() }
        runCatching { session.scope.cancel() }
        runCatching { session.repo.close() }
    }
}

fun main(args: Array<String>) {
    // Bypass JDK 17 jpackage Cp1252 argv truncation on Windows so Arabic filenames work 100% losslessly
    val launchArgs = WindowsCommandLine.readUnicodeArgs(args)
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
    val initialImportPaths = extractImportableFilePathsFromArgs(launchArgs)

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
        var pendingImportPaths by remember { mutableStateOf(initialImportPaths) }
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
            val initialSession = runCatching {
                when (val initial = keyManager.unlockOrInitialize(pin = null)) {
                    is UnlockResult.Success -> openUnlockedSession(config, keyManager, initial, tray)
                    UnlockResult.PinRequired -> VaultAppSession.Locked()
                    UnlockResult.InvalidPin -> VaultAppSession.Locked("رمز PIN غير صالح")
                    is UnlockResult.KeyringUnavailable -> VaultAppSession.KeyringLocked(
                        "سلسلة مفاتيح النظام مقفلة مؤقتاً (${initial.reason}). افتح GNOME Keyring أو KWallet ثم اضغط «إعادة المحاولة» (لم يتم المساس ببياناتك).",
                    )
                    is UnlockResult.CorruptedKeyFile -> VaultAppSession.FatalError(
                        "تعذّر قراءة ملف مفتاح الخزنة (لم يتم المساس بقاعدة البيانات): ${initial.reason}",
                    )
                }
            }.getOrElse { err ->
                VaultAppSession.FatalError(
                    "تعذّر تهيئة الخزنة المشفّرة: ${err.message ?: err::class.simpleName}",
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
                val forwardedFiles = extractImportableFilePathsFromArgs(forwardedArgs)
                if (forwardedFiles.isNotEmpty()) {
                    pendingImportPaths = pendingImportPaths + forwardedFiles
                }
            }
        }

        // Hand off pending PDF / Word / Markdown / image files opened via "Open With Vaelith"
        LaunchedEffect(session, pendingImportPaths) {
            val active = session as? VaultAppSession.Unlocked ?: return@LaunchedEffect
            val files = pendingImportPaths
            if (files.isEmpty()) return@LaunchedEffect
            pendingImportPaths = emptyList()
            bringWindowToFront()
            active.scope.launch {
                active.controller.importDroppedFiles(files)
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
                    val size = Files.size(pkgPath)
                    require(size in 1L..60L * 1024L * 1024L) { "حجم الملف يتجاوز 60 MB" }
                    val raw = Files.readAllBytes(pkgPath)
                    if (com.moryjin.moriyumi.core.data.VaelithNotePackageEngine.isEncryptedPackage(raw)) {
                        active.controller.postStatusMessage("حزمة .vaelith محمية بكلمة مرور — افتحها من أدوات فاليث (Ctrl+Shift+U) مع إدخال كلمة المرور")
                        return@runCatching
                    }
                    require(size <= 20L * 1024L * 1024L) { "حجم الملف يتجاوز 20 MB" }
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
                val shouldMinimizeToTray = trayInstalled && tray.isInstalled && active.repo.settings.value.minimizeToTrayOnClose
                if (shouldMinimizeToTray) {
                    isWindowVisible = false
                    return
                }
            }
            exitAppCleanly()
        }

        val windowKeyHandlerRef = remember { AtomicReference<((androidx.compose.ui.input.key.KeyEvent) -> Boolean)?>(null) }

        Window(
            visible = isWindowVisible,
            onCloseRequest = ::handleWindowCloseRequest,
            state = windowState,
            title = MoriyumiReleaseInfo.DISPLAY_TAG_FULL,
            undecorated = false,
            resizable = true,
            onPreviewKeyEvent = { ev -> windowKeyHandlerRef.get()?.invoke(ev) == true },
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(960, 620)
                runCatching {
                    val iconStream = object {}.javaClass.classLoader?.getResourceAsStream("icons/vaelith_a1_256.png")
                    if (iconStream != null) {
                        window.iconImage = javax.imageio.ImageIO.read(iconStream)
                    }
                }
                if (DesktopPlatform.isWindows) {
                    DwmWindowEffects.applyWindowsBackdrop(window, isDark = true)
                }
            }

            LaunchedEffect(showWindowSignal, isWindowVisible) {
                if (isWindowVisible) {
                    if (showWindowSignal > 0L) {
                        runCatching {
                            window.isVisible = true
                            window.extendedState = window.extendedState and Frame.ICONIFIED.inv()
                            // Reliably lift Vaelith in front of Windows Explorer when opened via "Open with"
                            val wasAlwaysOnTop = window.isAlwaysOnTop
                            window.isAlwaysOnTop = true
                            window.toFront()
                            window.requestFocus()
                            window.isAlwaysOnTop = wasAlwaysOnTop
                        }
                    }
                    if (DesktopPlatform.isWindows) {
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
            }

            when (val active = session) {
                is VaultAppSession.Unlocked -> {
                    val focusState by active.scheduler.focusState.collectAsState()
                    val ambientPreset by active.ambientEngine.activePreset.collectAsState()
                    val isRecording by active.audioRecorder.isRecording.collectAsState()
                    val unlockedSettings by active.repo.settings.collectAsState()
                    val lastActivityMs = remember(active) { AtomicLong(System.currentTimeMillis()) }
                    var pendingRecordingPath by remember { mutableStateOf<Path?>(null) }
                    var pendingRecordingNoteId by remember { mutableStateOf<String?>(null) }
                    val focusCountdownText = remember(focusState) {
                        active.scheduler.formattedCountdown()
                    }
                    val ambientLabel = if (ambientPreset == DesktopAmbientPreset.OFF) null else ambientPreset.labelAr

                    // Track pointer & keyboard activity across ALL AWT windows (including Compose Dialog modals)
                    DisposableEffect(active) {
                        val listener = AWTEventListener {
                            lastActivityMs.set(System.currentTimeMillis())
                        }
                        val mask = AWTEvent.KEY_EVENT_MASK or AWTEvent.MOUSE_EVENT_MASK or AWTEvent.MOUSE_WHEEL_EVENT_MASK
                        runCatching { Toolkit.getDefaultToolkit().addAWTEventListener(listener, mask) }
                        onDispose {
                            runCatching { Toolkit.getDefaultToolkit().removeAWTEventListener(listener) }
                            windowKeyHandlerRef.set(null)
                        }
                    }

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
                                active.scope.launch(Dispatchers.IO) {
                                    active.audioPlayer.play(resolved)
                                    val err = active.audioPlayer.state.value.errorMessage
                                    if (err != null) {
                                        active.controller.postStatusMessage(err)
                                    } else {
                                        active.controller.postStatusMessage("جاري تشغيل: ${attachment.name}")
                                    }
                                }
                            }
                        },
                        onRecordAudio = {
                            if (!isRecording) {
                                val ed = active.controller.activeEditor.value
                                if (ed == null || ed.note.isLockedContentUnavailable || ed.isTimeCapsuleLocked) {
                                    active.controller.postStatusMessage("افتح ملاحظة غير مقفلة أولاً لتسجيل صوت داخلها")
                                } else {
                                    val target = active.repo.vaultDir
                                        .resolve("attachments")
                                        .resolve("voice_${System.currentTimeMillis()}.wav")
                                    if (active.audioRecorder.startRecording(target)) {
                                        pendingRecordingPath = target
                                        pendingRecordingNoteId = ed.note.id
                                        active.controller.postStatusMessage("بدأ التسجيل الصوتي — اضغط مجدداً للإيقاف والحفظ")
                                    } else {
                                        active.controller.postStatusMessage("تعذّر الوصول للميكروفون على هذا الجهاز")
                                    }
                                }
                            } else {
                                val wavFile = pendingRecordingPath
                                val recordedNoteId = pendingRecordingNoteId
                                pendingRecordingPath = null
                                pendingRecordingNoteId = null
                                active.scope.launch(Dispatchers.IO) {
                                    val sec = active.audioRecorder.stopRecording()
                                    if (wavFile != null && Files.isRegularFile(wavFile)) {
                                        val ed = active.controller.activeEditor.value
                                        val targetStillMatches = ed != null &&
                                            (recordedNoteId == null || ed.note.id == recordedNoteId) &&
                                            !ed.note.isLockedContentUnavailable &&
                                            !ed.isTimeCapsuleLocked
                                        if (!targetStillMatches) {
                                            runCatching { Files.deleteIfExists(wavFile) }
                                            active.controller.postStatusMessage("تعذّر إرفاق التسجيل الصوتي لأن الملاحظة تبدّلت أو أُغلقت")
                                            return@launch
                                        }
                                        var savedPath: Path? = null
                                        runCatching {
                                            val attached = active.repo.saveAttachmentFromFile(
                                                source = wavFile,
                                                type = AttachmentType.AUDIO,
                                                durationSec = sec,
                                            )
                                            savedPath = active.controller.resolveAttachmentPath(attached.uri)
                                            runCatching { Files.deleteIfExists(wavFile) }
                                            active.controller.updateActiveNote { note ->
                                                note.copy(attachments = note.attachments + attached)
                                            }
                                            active.controller.saveActiveNoteNow()
                                            active.controller.postStatusMessage("تم حفظ التسجيل الصوتي (${sec} ث)")
                                        }.onFailure {
                                            runCatching { Files.deleteIfExists(wavFile) }
                                            savedPath?.let { p -> runCatching { Files.deleteIfExists(p) } }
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
                            } else if (active.ttsEngine.speak(text)) {
                                active.controller.postStatusMessage("جاري القراءة الصوتية الآن")
                            } else if (DesktopPlatform.isLinux) {
                                active.controller.postStatusMessage("لتفعيل القراءة الصوتية على لينكس ثبّت speech-dispatcher أو espeak-ng")
                            } else {
                                active.controller.postStatusMessage("تعذّر بدء القراءة الصوتية على هذا الجهاز")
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
                                    is UnlockResult.KeyringUnavailable -> "سلسلة مفاتيح النظام مقفلة مؤقتاً — أعد المحاولة بعد فتحها"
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
                                    is UnlockResult.KeyringUnavailable -> "سلسلة مفاتيح النظام مقفلة مؤقتاً — أبقينا قفل PIN مفعّلاً لحماية بياناتك"
                                    else -> "الرمز الحالي غير صحيح"
                                }
                            }
                        },
                        onExportPortableBundle = { targetDir, portablePin ->
                            runCatching {
                                active.controller.flushPendingSave()
                                val secretCopy = synchronized(active) {
                                    check(active.sessionSecretKey.any { it != 0.toByte() }) {
                                        "تم قفل الخزنة أثناء التصدير — أعد فتحها ثم كرّر التصدير."
                                    }
                                    active.sessionSecretKey.copyOf()
                                }
                                try {
                                    active.controller.backupService.exportPortableBundle(
                                        appImageDir = null,
                                        targetDir = targetDir,
                                        dbKeyHex = active.dbKeyHex,
                                        secretNoteKey = secretCopy,
                                        portablePin = portablePin,
                                    )
                                } finally {
                                    MoriyumiSecurityEngine.wipe(secretCopy)
                                }
                                "تم تصدير الخزنة البورتابل المشفّرة بنجاح إلى: $targetDir"
                            }.getOrElse { err ->
                                "تعذّر تصدير النسخة البورتابل: ${err.message}"
                            }
                        },
                        onUserActivity = { lastActivityMs.set(System.currentTimeMillis()) },
                        registerWindowKeyHandler = { handler -> windowKeyHandlerRef.set(handler) },
                    )
                }
                is VaultAppSession.Locked -> {
                    VaelithDesktopTheme(mode = MoriyumiThemeMode.MORI_GLASS) {
                        val lockScope = rememberCoroutineScope()
                        val initialLockout = remember(config.vaultDir) { readPersistedPinLockout(config.vaultDir) }
                        var failedPinAttempts by remember { mutableStateOf(initialLockout.failedAttempts) }
                        var pinLockoutUntilWallMs by remember { mutableStateOf(initialLockout.lockoutUntilWallMs) }
                        var isUnlocking by remember { mutableStateOf(false) }

                        LockOverlay(
                            isPortableMode = config.mode == VaultStorageMode.PORTABLE,
                            errorMessage = active.errorMessage,
                            onUnlock = { enteredPin ->
                                if (isUnlocking) return@LockOverlay
                                val nowMs = System.currentTimeMillis()
                                if (pinLockoutUntilWallMs > nowMs) {
                                    val remSec = (((pinLockoutUntilWallMs - nowMs) + 999L) / 1000L).coerceAtLeast(1L)
                                    val locked = VaultAppSession.Locked("تم تقييد المحاولات مؤقتاً — انتظر $remSec ثانية")
                                    sessionRef.set(locked)
                                    session = locked
                                    return@LockOverlay
                                }
                                isUnlocking = true
                                val currentFails = failedPinAttempts
                                lockScope.launch(Dispatchers.Default) {
                                    var nextFails = currentFails
                                    var nextUntil = 0L
                                    val nextSession = runCatching {
                                        when (val res = keyManager.unlockOrInitialize(pin = enteredPin)) {
                                            is UnlockResult.Success -> {
                                                nextFails = 0
                                                nextUntil = 0L
                                                persistPinLockout(config.vaultDir, DesktopPinLockoutState(0, 0L))
                                                openUnlockedSession(config, keyManager, res, tray)
                                            }
                                            UnlockResult.InvalidPin -> {
                                                nextFails = currentFails + 1
                                                val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
                                                nextUntil = if (lockMs > 0L) System.currentTimeMillis() + lockMs else 0L
                                                persistPinLockout(config.vaultDir, DesktopPinLockoutState(nextFails, nextUntil))
                                                if (lockMs > 0L) {
                                                    VaultAppSession.Locked("رمز PIN غير صحيح — تم القفل المؤقت لمدة ${lockMs / 1000L} ثانية")
                                                } else {
                                                    VaultAppSession.Locked("رمز PIN غير صحيح — حاول مرة أخرى")
                                                }
                                            }
                                            UnlockResult.PinRequired -> {
                                                VaultAppSession.Locked("يرجى إدخال رمز PIN للخزنة")
                                            }
                                            is UnlockResult.KeyringUnavailable -> {
                                                VaultAppSession.Locked("سلسلة مفاتيح النظام مقفلة مؤقتاً: ${res.reason}")
                                            }
                                            is UnlockResult.CorruptedKeyFile -> {
                                                VaultAppSession.FatalError(
                                                    "ملف مفتاح الخزنة تالف (لم يتم المساس ببياناتك): ${res.reason}",
                                                )
                                            }
                                        }
                                    }.getOrElse { err ->
                                        VaultAppSession.Locked("تعذّر التحقق من الرمز: ${err.message ?: err::class.simpleName}")
                                    }
                                    withContext(Dispatchers.Main) {
                                        failedPinAttempts = nextFails
                                        pinLockoutUntilWallMs = nextUntil
                                        sessionRef.set(nextSession)
                                        session = nextSession
                                        isUnlocking = false
                                    }
                                }
                            },
                        )
                    }
                }
                is VaultAppSession.KeyringLocked -> {
                    val retryScope = rememberCoroutineScope()
                    var isRetrying by remember { mutableStateOf(false) }
                    VaultKeyringLockedScreen(
                        message = active.message,
                        isRetrying = isRetrying,
                        onRetry = {
                            if (isRetrying) return@VaultKeyringLockedScreen
                            isRetrying = true
                            retryScope.launch(Dispatchers.IO) {
                                val nextSession = runCatching {
                                    when (val res = keyManager.unlockOrInitialize(pin = null)) {
                                        is UnlockResult.Success -> openUnlockedSession(config, keyManager, res, tray)
                                        UnlockResult.PinRequired -> VaultAppSession.Locked()
                                        UnlockResult.InvalidPin -> VaultAppSession.Locked("رمز PIN غير صالح")
                                        is UnlockResult.KeyringUnavailable -> VaultAppSession.KeyringLocked(
                                            "ما زالت سلسلة مفاتيح النظام مقفلة (${res.reason}). افتح GNOME Keyring أو KWallet ثم أعد المحاولة.",
                                        )
                                        is UnlockResult.CorruptedKeyFile -> VaultAppSession.FatalError(
                                            "تعذّر قراءة ملف مفتاح الخزنة (لم يتم المساس بقاعدة البيانات): ${res.reason}",
                                        )
                                    }
                                }.getOrElse { err ->
                                    VaultAppSession.KeyringLocked(
                                        "تعذّر الوصول لسلسلة مفاتيح النظام: ${err.message ?: err::class.simpleName}",
                                    )
                                }
                                withContext(Dispatchers.Main) {
                                    sessionRef.set(nextSession)
                                    session = nextSession
                                    isRetrying = false
                                }
                            }
                        },
                        onExit = ::exitAppCleanly,
                    )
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
private fun VaultKeyringLockedScreen(
    message: String,
    isRetrying: Boolean,
    onRetry: () -> Unit,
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
                    .widthIn(max = 480.dp)
                    .padding(24.dp),
                containerColor = c.surfaceElevated,
                contentPadding = PaddingValues(28.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = c.primary,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "سلسلة مفاتيح النظام مقفلة مؤقتاً",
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
                    text = if (isRetrying) "جارٍ التحقق…" else "إعادة المحاولة",
                    enabled = !isRetrying,
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(10.dp))
                VaelithPrimaryButton(
                    text = "إغلاق التطبيق بأمان",
                    enabled = !isRetrying,
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth(),
                )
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
