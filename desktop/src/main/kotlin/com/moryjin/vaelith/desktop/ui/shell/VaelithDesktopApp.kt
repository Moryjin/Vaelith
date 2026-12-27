package com.moryjin.vaelith.desktop.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragData
import androidx.compose.ui.draganddrop.awtTransferable
import androidx.compose.ui.draganddrop.dragData
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.NoteAttachment
import com.moryjin.moriyumi.core.model.NoteKind
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.media.DesktopAmbientSoundEngine
import com.moryjin.vaelith.desktop.state.DesktopStudio
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.state.FocusAndReminderScheduler
import com.moryjin.vaelith.desktop.state.WorkspaceTab
import com.moryjin.vaelith.desktop.ui.studios.AchievementsStudio
import com.moryjin.vaelith.desktop.ui.studios.CalendarKanbanStudio
import com.moryjin.vaelith.desktop.ui.studios.DiagramStudio
import com.moryjin.vaelith.desktop.ui.studios.FlashcardsAndQuoteStudio
import com.moryjin.vaelith.desktop.ui.studios.FocusStudio
import com.moryjin.vaelith.desktop.ui.studios.IdeaForestStudio
import com.moryjin.vaelith.desktop.ui.studios.InkNotebookStudio
import com.moryjin.vaelith.desktop.ui.studios.KnowledgeGraphStudio
import com.moryjin.vaelith.desktop.ui.studios.NotesWorkspaceStudio
import com.moryjin.vaelith.desktop.ui.studios.OrganizeFoldersAndTagsStudio
import com.moryjin.vaelith.desktop.ui.studios.PdfViewerStudio
import com.moryjin.vaelith.desktop.ui.studios.SettingsAndBackupStudio
import com.moryjin.vaelith.desktop.ui.studios.SolarSystemAndEarthStudio
import com.moryjin.vaelith.desktop.ui.studios.TrashStudio
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassBackdrop
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.paletteForMode
import com.moryjin.vaelith.desktop.win32.DwmWindowEffects
import com.moryjin.vaelith.desktop.win32.WindowsBackdropMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Component
import java.awt.Container
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.awt.event.ContainerAdapter
import java.awt.event.ContainerEvent
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities

private val CTRL_DIGIT_STUDIOS: List<DesktopStudio> = listOf(
    DesktopStudio.NOTES,
    DesktopStudio.CALENDAR_KANBAN,
    DesktopStudio.IDEA_FOREST,
    DesktopStudio.SOLAR_SYSTEM,
    DesktopStudio.KNOWLEDGE_GRAPH,
    DesktopStudio.DIAGRAMS,
    DesktopStudio.INK_NOTEBOOK,
    DesktopStudio.PDF_VIEWER,
    DesktopStudio.FLASHCARDS,
)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun VaelithDesktopApp(
    controller: DesktopVaultController,
    windowScope: WindowScope,
    isWindowVisible: Boolean = true,
    isMaximized: Boolean = false,
    onMinimize: () -> Unit = {},
    onToggleMaximize: () -> Unit = {},
    onCloseRequest: () -> Unit = {},
    onLockNow: () -> Unit = {},
    onPlayAudio: (NoteAttachment) -> Unit = {},
    onRecordAudio: () -> Unit = {},
    onReadAloud: (String) -> Unit = {},
    onAmbientClick: () -> Unit = {},
    focusCountdownText: String? = null,
    ambientPresetLabel: String? = null,
    scheduler: FocusAndReminderScheduler? = null,
    ambientEngine: DesktopAmbientSoundEngine? = null,
    onChangePin: suspend (currentPin: String?, newPin: String) -> String = { _, _ -> "غير مفعّل في هذا الوضع" },
    onDisablePin: suspend (currentPin: String) -> String = { "غير مفعّل في هذا الوضع" },
    onExportPortableBundle: suspend (targetDir: Path, portablePin: String) -> String = { _, _ -> "غير مفعّل" },
    onUserActivity: () -> Unit = {},
    registerWindowKeyHandler: (((androidx.compose.ui.input.key.KeyEvent) -> Boolean)?) -> Unit = {},
    studioContentOverride: (@Composable (DesktopStudio) -> Unit)? = null,
) {
    val settings by controller.repo.settings.collectAsState()
    val tabsState by controller.tabs.state.collectAsState()
    val summaries by controller.repo.activeSummaries.collectAsState()
    val trashedNotes by controller.repo.trashedNotes.collectAsState()
    val gamification by controller.repo.gamification.collectAsState()
    val activeEditor by controller.activeEditor.collectAsState()
    val statusMessage by controller.statusMessage.collectAsState()
    val pendingMoriImportPath by controller.pendingMoriImportPath.collectAsState()

    val uiScope = rememberCoroutineScope()
    var commandPaletteVisible by remember { mutableStateOf(false) }
    var neonStudiosVisible by remember { mutableStateOf(false) }
    var neonStudiosInitialTab by remember { mutableStateOf(0) }
    var isFileDragHovering by remember { mutableStateOf(false) }

    // Apply native Windows DWM dark mode + rounded corners + Mica/Acrylic backdrop on theme, backdrop, or restore
    LaunchedEffect(settings.themeMode, settings.windowsBackdropMode, isWindowVisible) {
        if (!isWindowVisible) return@LaunchedEffect
        val isDark = paletteForMode(settings.themeMode).isDark
        val backdrop = runCatching { WindowsBackdropMode.valueOf(settings.windowsBackdropMode) }
            .getOrDefault(WindowsBackdropMode.MICA)
        DwmWindowEffects.applyWindowsBackdrop(windowScope.window, isDark = isDark, backdropMode = backdrop)
    }

    // Shared file-drop extractor & deduplicator used by BOTH Compose DragAndDropTarget AND heavyweight SkiaLayer$1 DropTarget
    val lastDropKeyRef = remember { AtomicReference<String>("") }
    val lastDropMsRef = remember { AtomicLong(0L) }

    fun dispatchDroppedPathsOnce(paths: List<Path>): Boolean {
        if (paths.isEmpty()) return false
        val key = paths.joinToString("|") { it.toAbsolutePath().normalize().toString() }
        val now = System.currentTimeMillis()
        if (lastDropKeyRef.get() == key && (now - lastDropMsRef.get()) < 600L) {
            return true
        }
        lastDropKeyRef.set(key)
        lastDropMsRef.set(now)
        controller.scope.launch { controller.importDroppedFiles(paths) }
        return true
    }

    fun extractPathsFromTransferable(transferable: Transferable): List<Path> {
        if (transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
            @Suppress("UNCHECKED_CAST")
            val files = runCatching {
                transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
            }.getOrNull().orEmpty()
            if (files.isNotEmpty()) return files.map { it.toPath() }
        }
        val uriFlavor = transferable.transferDataFlavors.firstOrNull {
            it.primaryType == "text" && it.subType == "uri-list" && it.representationClass == String::class.java
        }
        if (uriFlavor != null) {
            val raw = runCatching { transferable.getTransferData(uriFlavor) as? String }.getOrNull().orEmpty()
            return raw.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { line ->
                    runCatching {
                        if (line.startsWith("file:", ignoreCase = true)) Path.of(URI(line)) else Path.of(line)
                    }.getOrNull()
                }
                .toList()
        }
        return emptyList()
    }

    // Native Compose Multiplatform 1.8.2 Drag-and-Drop Target wired into ComposeWindowPanel's AwtDragAndDropManager
    val composeDropTarget = remember(controller) {
        fun extractPathsFromEvent(event: DragAndDropEvent): List<Path> {
            val fromAwt = runCatching { extractPathsFromTransferable(event.awtTransferable) }.getOrDefault(emptyList())
            if (fromAwt.isNotEmpty()) return fromAwt

            val data = runCatching { event.dragData() }.getOrNull()
            if (data is DragData.FilesList) {
                return data.readFiles().mapNotNull { rawUri ->
                    runCatching {
                        val trimmed = rawUri.trim()
                        if (trimmed.startsWith("file:", ignoreCase = true)) {
                            Path.of(URI(trimmed))
                        } else {
                            Path.of(trimmed)
                        }
                    }.getOrElse {
                        runCatching {
                            val decoded = URLDecoder.decode(
                                rawUri.removePrefix("file:///").removePrefix("file:/").replace("+", "%2B"),
                                Charsets.UTF_8,
                            )
                            Path.of(decoded)
                        }.getOrNull()
                    }
                }
            }
            return emptyList()
        }

        fun isSupportedFileEvent(event: DragAndDropEvent): Boolean {
            val hasAwtFiles = runCatching {
                event.awtTransferable.transferDataFlavors.any {
                    it.equals(DataFlavor.javaFileListFlavor) ||
                        (it.primaryType == "text" && it.subType == "uri-list")
                }
            }.getOrDefault(false)
            if (hasAwtFiles) return true
            return runCatching { event.dragData() is DragData.FilesList }.getOrDefault(false)
        }

        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) {
                if (isSupportedFileEvent(event)) {
                    isFileDragHovering = true
                }
            }

            override fun onExited(event: DragAndDropEvent) {
                isFileDragHovering = false
            }

            override fun onEnded(event: DragAndDropEvent) {
                isFileDragHovering = false
            }

            override fun onDrop(event: DragAndDropEvent): Boolean {
                isFileDragHovering = false
                if (!isSupportedFileEvent(event)) return false
                return dispatchDroppedPathsOnce(extractPathsFromEvent(event))
            }
        }
    }

    // Critical Windows 11 fix: Compose 1.8.2 leaves the heavyweight SkiaLayer$1 HardwareLayer canvas with dropTarget = null,
    // which blocks Win32 OLE RegisterDragDrop over the entire client area. Attach a dedicated DropTarget ONLY to
    // heavyweight child canvases (!comp.isLightweight && comp !== window) without disturbing ComposeWindowPanel's DropTarget.
    DisposableEffect(windowScope.window, controller) {
        val attachedHeavyweight = LinkedHashMap<Component, DropTarget?>()
        val watchedContainers = LinkedHashMap<Container, ContainerAdapter>()

        fun isSupportedFlavors(flavors: Array<DataFlavor>): Boolean =
            flavors.any {
                it.equals(DataFlavor.javaFileListFlavor) ||
                    (it.primaryType == "text" && it.subType == "uri-list")
            }

        val heavyweightListener = object : DropTargetAdapter() {
            override fun dragEnter(dtde: DropTargetDragEvent) {
                if (isSupportedFlavors(dtde.currentDataFlavors)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    SwingUtilities.invokeLater { isFileDragHovering = true }
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dragOver(dtde: DropTargetDragEvent) {
                if (isSupportedFlavors(dtde.currentDataFlavors)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    if (!isFileDragHovering) {
                        SwingUtilities.invokeLater { isFileDragHovering = true }
                    }
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dropActionChanged(dtde: DropTargetDragEvent) {
                if (isSupportedFlavors(dtde.currentDataFlavors)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dragExit(dte: DropTargetEvent) {
                SwingUtilities.invokeLater { isFileDragHovering = false }
            }

            override fun drop(dtde: DropTargetDropEvent) {
                SwingUtilities.invokeLater { isFileDragHovering = false }
                runCatching {
                    if (isSupportedFlavors(dtde.currentDataFlavors)) {
                        dtde.acceptDrop(DnDConstants.ACTION_COPY)
                        val paths = extractPathsFromTransferable(dtde.transferable)
                        val ok = dispatchDroppedPathsOnce(paths)
                        dtde.dropComplete(ok)
                    } else {
                        dtde.rejectDrop()
                    }
                }.onFailure {
                    runCatching { dtde.dropComplete(false) }
                }
            }
        }

        fun scanAndAttachHeavyweight(comp: Component) {
            if (!comp.isLightweight && comp !== windowScope.window && !attachedHeavyweight.containsKey(comp)) {
                if (comp.dropTarget == null) {
                    attachedHeavyweight[comp] = null
                    runCatching {
                        comp.dropTarget = DropTarget(comp, DnDConstants.ACTION_COPY_OR_MOVE, heavyweightListener, true)
                    }
                }
            }
            if (comp is Container) {
                if (!watchedContainers.containsKey(comp)) {
                    val cl = object : ContainerAdapter() {
                        override fun componentAdded(e: ContainerEvent) {
                            e.child?.let { child ->
                                SwingUtilities.invokeLater { scanAndAttachHeavyweight(child) }
                            }
                        }
                    }
                    watchedContainers[comp] = cl
                    comp.addContainerListener(cl)
                }
                comp.components.forEach { child -> scanAndAttachHeavyweight(child) }
            }
        }

        val retryJob = controller.scope.launch {
            for (waitMs in listOf(0L, 120L, 450L, 1200L)) {
                if (waitMs > 0L) delay(waitMs)
                SwingUtilities.invokeLater { scanAndAttachHeavyweight(windowScope.window) }
            }
        }

        onDispose {
            retryJob.cancel()
            isFileDragHovering = false
            watchedContainers.forEach { (container, cl) ->
                runCatching { container.removeContainerListener(cl) }
            }
            attachedHeavyweight.forEach { (comp, prev) ->
                runCatching { comp.dropTarget = prev }
            }
        }
    }

    // Keep activeEditor synced when user clicks a NoteTab in the titlebar
    val activeTab = tabsState.activeTab
    LaunchedEffect(activeTab) {
        if (activeTab is WorkspaceTab.NoteTab) {
            val currentId = controller.activeEditor.value?.note?.id
            if (currentId != activeTab.noteId) {
                controller.openNote(activeTab.noteId)
            }
        }
    }

    val zenMode = activeEditor?.zenMode == true &&
        (activeTab is WorkspaceTab.NoteTab || (activeTab as? WorkspaceTab.StudioTab)?.studio == DesktopStudio.NOTES)

    // Register global shortcuts at Window(onPreviewKeyEvent) level so shortcuts ALWAYS work even when no TextField has focus!
    val handleGlobalShortcut: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
        onUserActivity()
        if (event.type != KeyEventType.KeyDown) {
            false
        } else {
            val ctrl = event.isCtrlPressed || event.isMetaPressed
            val shift = event.isShiftPressed
            when {
                event.key == Key.F11 -> {
                    controller.toggleZenMode()
                    true
                }
                event.key == Key.Escape && zenMode -> {
                    controller.toggleZenMode()
                    true
                }
                ctrl && event.key == Key.K -> {
                    commandPaletteVisible = !commandPaletteVisible
                    true
                }
                ctrl && shift && event.key == Key.U -> {
                    neonStudiosInitialTab = 0
                    neonStudiosVisible = !neonStudiosVisible
                    true
                }
                ctrl && shift && event.key == Key.H -> {
                    neonStudiosInitialTab = 4
                    neonStudiosVisible = true
                    true
                }
                ctrl && shift && event.key == Key.F -> {
                    controller.tabs.openStudio(DesktopStudio.FOCUS)
                    true
                }
                ctrl && shift && event.key == Key.T -> {
                    uiScope.launch { controller.cycleTheme() }
                    true
                }
                ctrl && shift && event.key == Key.A -> {
                    controller.tabs.openStudio(DesktopStudio.ACHIEVEMENTS)
                    true
                }
                ctrl && shift && event.key == Key.O -> {
                    controller.tabs.openStudio(DesktopStudio.ORGANIZE)
                    true
                }
                ctrl && !shift && event.key == Key.Comma -> {
                    controller.tabs.openStudio(DesktopStudio.SETTINGS)
                    true
                }
                ctrl && shift && event.key == Key.N -> {
                    uiScope.launch {
                        controller.createNewNote(
                            kind = NoteKind.CHECKLIST,
                            folderId = controller.filterState.value.folderId,
                        )
                    }
                    true
                }
                ctrl && event.key == Key.N -> {
                    uiScope.launch {
                        controller.createNewNote(
                            kind = NoteKind.TEXT,
                            folderId = controller.filterState.value.folderId,
                        )
                    }
                    true
                }
                ctrl && shift && event.key == Key.S -> {
                    uiScope.launch { controller.saveActiveNoteNow(createSnapshot = true) }
                    true
                }
                ctrl && event.key == Key.S -> {
                    uiScope.launch { controller.saveActiveNoteNow(createSnapshot = false) }
                    true
                }
                ctrl && event.key == Key.E -> {
                    controller.toggleSplitPreview()
                    true
                }
                ctrl && event.key == Key.W -> {
                    controller.tabs.closeTab(tabsState.activeTabId)
                    true
                }
                ctrl && shift && event.key == Key.Tab -> {
                    controller.tabs.prevTab()
                    true
                }
                ctrl && event.key == Key.Tab -> {
                    controller.tabs.nextTab()
                    true
                }
                ctrl && shift && event.key == Key.L -> {
                    uiScope.launch {
                        controller.flushPendingSave()
                        onLockNow()
                    }
                    true
                }
                ctrl && event.key == Key.One -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[0]); true
                }
                ctrl && event.key == Key.Two -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[1]); true
                }
                ctrl && event.key == Key.Three -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[2]); true
                }
                ctrl && event.key == Key.Four -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[3]); true
                }
                ctrl && event.key == Key.Five -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[4]); true
                }
                ctrl && event.key == Key.Six -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[5]); true
                }
                ctrl && event.key == Key.Seven -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[6]); true
                }
                ctrl && event.key == Key.Eight -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[7]); true
                }
                ctrl && event.key == Key.Nine -> {
                    controller.tabs.openStudio(CTRL_DIGIT_STUDIOS[8]); true
                }
                ctrl && (event.key == Key.Equals || event.key == Key.Plus || event.key == Key.NumPadAdd) -> {
                    uiScope.launch { controller.stepUiScale(0.05f) }; true
                }
                ctrl && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                    uiScope.launch { controller.stepUiScale(-0.05f) }; true
                }
                ctrl && (event.key == Key.Zero || event.key == Key.NumPad0) -> {
                    uiScope.launch { controller.resetUiScale() }; true
                }
                else -> false
            }
        }
    }

    DisposableEffect(handleGlobalShortcut) {
        registerWindowKeyHandler(handleGlobalShortcut)
        onDispose { registerWindowKeyHandler(null) }
    }

    VaelithDesktopTheme(
        mode = settings.themeMode,
        reduceMotion = settings.reduceMotion,
        uiScale = settings.uiScale,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { ev ->
                        runCatching {
                            ev.awtTransferable.transferDataFlavors.any {
                                it.equals(DataFlavor.javaFileListFlavor) ||
                                    (it.primaryType == "text" && it.subType == "uri-list")
                            }
                        }.getOrDefault(false) || runCatching { ev.dragData() is DragData.FilesList }.getOrDefault(false)
                    },
                    target = composeDropTarget,
                )
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            onUserActivity()
                        }
                    }
                },
        ) {
            VaelithGlassBackdrop()

            Column(modifier = Modifier.fillMaxSize()) {
                if (!zenMode) {
                    CustomTitlebarAndTabs(
                        windowScope = windowScope,
                        tabsState = tabsState,
                        isMaximized = isMaximized,
                        onMinimize = onMinimize,
                        onToggleMaximize = onToggleMaximize,
                        onClose = {
                            uiScope.launch {
                                controller.flushPendingSave()
                                onCloseRequest()
                            }
                        },
                        onSelectTab = controller.tabs::selectTab,
                        onCloseTab = controller.tabs::closeTab,
                        onNewNoteTab = {
                            uiScope.launch {
                                controller.createNewNote(
                                    kind = NoteKind.TEXT,
                                    folderId = controller.filterState.value.folderId,
                                )
                            }
                        },
                        onOpenCommandPalette = { commandPaletteVisible = true },
                        onCycleTheme = { uiScope.launch { controller.cycleTheme() } },
                        onLockNow = {
                            uiScope.launch {
                                controller.flushPendingSave()
                                onLockNow()
                            }
                        },
                    )
                }

                // Main Workspace Row (RTL: ActivityRail is far right -> Workspace canvas fills remaining width)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    if (!zenMode) {
                        val highlightedStudio = when (activeTab) {
                            is WorkspaceTab.NoteTab -> DesktopStudio.NOTES
                            is WorkspaceTab.StudioTab -> activeTab.studio
                            null -> DesktopStudio.NOTES
                        }
                        ActivityRail(
                            activeStudio = highlightedStudio,
                            notesCount = summaries.size,
                            trashCount = trashedNotes.size,
                            unseenAchievements = gamification.unseenAchievementsCount,
                            onSelectStudio = controller.tabs::openStudio,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    ) {
                        when (activeTab) {
                            is WorkspaceTab.NoteTab, null -> {
                                NotesWorkspaceStudio(
                                    controller = controller,
                                    onPlayAudio = onPlayAudio,
                                    onRecordAudio = onRecordAudio,
                                    onReadAloud = onReadAloud,
                                )
                            }
                            is WorkspaceTab.StudioTab -> {
                                when {
                                    activeTab.studio == DesktopStudio.NOTES -> {
                                        NotesWorkspaceStudio(
                                            controller = controller,
                                            onPlayAudio = onPlayAudio,
                                            onRecordAudio = onRecordAudio,
                                            onReadAloud = onReadAloud,
                                        )
                                    }
                                    studioContentOverride != null -> studioContentOverride(activeTab.studio)
                                    activeTab.studio == DesktopStudio.CALENDAR_KANBAN -> CalendarKanbanStudio(controller)
                                    activeTab.studio == DesktopStudio.IDEA_FOREST -> IdeaForestStudio(controller)
                                    activeTab.studio == DesktopStudio.SOLAR_SYSTEM -> SolarSystemAndEarthStudio(controller)
                                    activeTab.studio == DesktopStudio.KNOWLEDGE_GRAPH -> KnowledgeGraphStudio(controller)
                                    activeTab.studio == DesktopStudio.DIAGRAMS -> DiagramStudio(controller)
                                    activeTab.studio == DesktopStudio.INK_NOTEBOOK -> InkNotebookStudio(controller)
                                    activeTab.studio == DesktopStudio.PDF_VIEWER -> PdfViewerStudio(controller)
                                    activeTab.studio == DesktopStudio.FLASHCARDS -> FlashcardsAndQuoteStudio(controller)
                                    activeTab.studio == DesktopStudio.ORGANIZE -> OrganizeFoldersAndTagsStudio(controller)
                                    activeTab.studio == DesktopStudio.TRASH -> TrashStudio(controller)
                                    activeTab.studio == DesktopStudio.FOCUS -> FocusStudio(controller, scheduler, ambientEngine)
                                    activeTab.studio == DesktopStudio.ACHIEVEMENTS -> AchievementsStudio(controller)
                                    activeTab.studio == DesktopStudio.SETTINGS -> SettingsAndBackupStudio(
                                        controller = controller,
                                        onChangePin = onChangePin,
                                        onDisablePin = onDisablePin,
                                        onExportPortableBundle = onExportPortableBundle,
                                    )
                                    else -> {
                                        StudioPlaceholderPane(
                                            studio = activeTab.studio,
                                            controller = controller,
                                            onReturnToNotes = { controller.tabs.openStudio(DesktopStudio.NOTES) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!zenMode) {
                    val activeNote = activeEditor?.note
                    val saveLabel = statusMessage ?: activeEditor?.saveStatusText ?: "جاهز"
                    Statusbar(
                        wordCount = activeNote?.wordCount ?: 0,
                        readingMinutes = activeNote?.readingTimeMinutes ?: 1,
                        saveStatusText = saveLabel,
                        focusCountdownText = focusCountdownText,
                        ambientPresetLabel = ambientPresetLabel,
                        storageMode = controller.storageMode,
                        onFocusClick = { controller.tabs.openStudio(DesktopStudio.FOCUS) },
                        onAmbientClick = onAmbientClick,
                        uiScale = settings.uiScale,
                        onZoomOut = { uiScope.launch { controller.stepUiScale(-0.05f) } },
                        onZoomIn = { uiScope.launch { controller.stepUiScale(0.05f) } },
                        onResetZoom = { uiScope.launch { controller.resetUiScale() } },
                    )
                }
            }

            CommandPaletteDialog(
                visible = commandPaletteVisible,
                notes = summaries,
                onDismiss = { commandPaletteVisible = false },
                onOpenNote = { id -> uiScope.launch { controller.openNote(id) } },
                onSelectStudio = controller.tabs::openStudio,
                onNewNote = {
                    uiScope.launch {
                        controller.createNewNote(
                            kind = NoteKind.TEXT,
                            folderId = controller.filterState.value.folderId,
                        )
                    }
                },
                onNewChecklist = {
                    uiScope.launch {
                        controller.createNewNote(
                            kind = NoteKind.CHECKLIST,
                            folderId = controller.filterState.value.folderId,
                        )
                    }
                },
                onOpenNeonStudios = {
                    neonStudiosInitialTab = 0
                    neonStudiosVisible = true
                },
                onToggleTheme = { uiScope.launch { controller.cycleTheme() } },
                onLockNow = {
                    uiScope.launch {
                        controller.flushPendingSave()
                        onLockNow()
                    }
                },
            )

            com.moryjin.vaelith.desktop.ui.studios.NeonStudiosDialog(
                visible = neonStudiosVisible,
                controller = controller,
                initialTab = neonStudiosInitialTab,
                onDismiss = { neonStudiosVisible = false },
            )

            OnboardingTourOverlay(
                visible = !settings.onboardingCompleted,
                onFinish = {
                    uiScope.launch {
                        controller.repo.updateSettings { it.copy(onboardingCompleted = true) }
                    }
                },
            )

            if (isFileDragHovering) {
                val c = VaelithDesktopTheme.colors
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.background.copy(alpha = 0.78f))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = c.surfaceElevated.copy(alpha = 0.96f),
                        border = BorderStroke(2.dp, c.primary),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 36.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "أفلت الملفات هنا للفتح أو الاستيراد",
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.foreground,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "يدعم: PDF • Word (.docx) • Markdown (.md) • نصوص (.txt) • صور • نسخ (.mori / .vaelith)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.primary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            pendingMoriImportPath?.let { moriPath ->
                MoriRestorePromptDialog(
                    moriPath = moriPath,
                    onDismiss = controller::clearPendingMoriImport,
                    onRestore = { passphrase ->
                        val result = runCatching {
                            controller.importBackup(
                                sourceFile = moriPath,
                                passphrase = passphrase.takeIf { it.isNotBlank() },
                            )
                        }
                        result.onSuccess { report ->
                            controller.clearPendingMoriImport()
                            controller.postStatusMessage(
                                "تمت استعادة النسخة بنجاح (${report.notesCount} ملاحظة)",
                            )
                        }
                        result.exceptionOrNull()?.let { err ->
                            err.message ?: "تعذّرت استعادة ملف النسخة الاحتياطية"
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun StudioPlaceholderPane(
    studio: DesktopStudio,
    controller: DesktopVaultController,
    onReturnToNotes: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val uiScope = rememberCoroutineScope()

    when (studio) {
        DesktopStudio.TRASH -> {
            val trashed by controller.repo.trashedNotes.collectAsState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = c.primary,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = "سلة المهملات (${trashed.size})",
                            style = MaterialTheme.typography.headlineSmall,
                            color = c.foreground,
                        )
                    }
                    if (trashed.isNotEmpty()) {
                        VaelithIconPill(
                            icon = Icons.Rounded.DeleteForever,
                            label = "إفراغ السلة",
                            onClick = { uiScope.launch { controller.repo.emptyTrash() } },
                        )
                    }
                }
                if (trashed.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "سلة المهملات فارغة.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.muted,
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(trashed, key = { it.id }) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceElevated.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, c.border),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = if (item.isSecretLocked) "ملاحظة سرّية" else deriveDisplayTitle(item.title, item.content),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = c.foreground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        VaelithIconPill(
                                            icon = Icons.Rounded.RestoreFromTrash,
                                            label = "استعادة",
                                            active = true,
                                            onClick = { uiScope.launch { controller.repo.restoreFromTrash(item.id) } },
                                        )
                                        VaelithIconPill(
                                            icon = Icons.Rounded.DeleteForever,
                                            label = "حذف نهائي",
                                            onClick = { uiScope.launch { controller.repo.deleteNoteForever(item.id) } },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        else -> {
            val subtitle = when (studio) {
                DesktopStudio.CALENDAR_KANBAN -> "تقويم الملاحظات الشهري ولوحة كانبان ثلاثية الأعمدة"
                DesktopStudio.IDEA_FOREST -> "غابة الأفكار الشجرية المتفرعة مع تتبّع أهداف الكلمات"
                DesktopStudio.SOLAR_SYSTEM -> "المجموعة الشمسية والكوكب الأرضي التفاعلي لخريطة الملاحظات"
                DesktopStudio.KNOWLEDGE_GRAPH -> "خريطة المعرفة الفيزيائية للروابط [[WikiLinks]] والوسوم المشتركة"
                DesktopStudio.DIAGRAMS -> "محرر المخططات الانسيابية والعقد المترابطة"
                DesktopStudio.INK_NOTEBOOK -> "دفتر الحبر الرقمي وأشرطة المذاكرة التفاعلية"
                DesktopStudio.PDF_VIEWER -> "قارئ ومعلّق ملفات PDF المحلي بالكامل"
                DesktopStudio.FLASHCARDS -> "بطاقات الحفظ والمراجعة المتباعدة"
                DesktopStudio.FOCUS -> "جلسة التركيز العميق ومؤقت بومودورو والأصوات الهادئة"
                DesktopStudio.ACHIEVEMENTS -> "سجل الإنجازات، السلاسل، وملصقات فاليث الهادئة"
                DesktopStudio.ORGANIZE -> "إدارة المجلدات والوسوم المتداخلة والبحث المعمّق"
                else -> "مساحة عمل VÆLITH Desktop"
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                VaelithGlassCard(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .padding(24.dp),
                    containerColor = c.surfaceElevated,
                    contentPadding = PaddingValues(28.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(c.surfaceTint),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = desktopStudioIcon(studio),
                                contentDescription = null,
                                tint = c.primary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = studio.labelAr,
                        style = MaterialTheme.typography.headlineSmall,
                        color = c.foreground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    VaelithPrimaryButton(
                        text = "العودة إلى استوديو الملاحظات",
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = onReturnToNotes,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MoriRestorePromptDialog(
    moriPath: Path,
    onDismiss: () -> Unit,
    onRestore: suspend (passphrase: String) -> String?,
) {
    val c = VaelithDesktopTheme.colors
    val scope = rememberCoroutineScope()
    var passphrase by remember(moriPath) { mutableStateOf("") }
    var isRestoring by remember(moriPath) { mutableStateOf(false) }
    var errorMessage by remember(moriPath) { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(enabled = !isRestoring, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        VaelithGlassCard(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .padding(24.dp)
                .clickable(enabled = false, onClick = {}),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "استعادة نسخة فاليث (.mori)",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isRestoring,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "إغلاق",
                        tint = c.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = moriPath.fileName?.toString() ?: moriPath.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = c.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "أدخل كلمة مرور النسخة المشفّرة للاستعادة (سيتم استبدال محتوى الخزنة الحالية بالنسخة).",
                style = MaterialTheme.typography.bodySmall,
                color = c.muted,
            )

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = passphrase,
                onValueChange = {
                    passphrase = it
                    errorMessage = null
                },
                label = { Text("كلمة مرور النسخة الاحتياطية") },
                singleLine = true,
                enabled = !isRestoring,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.error,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isRestoring,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("إلغاء", color = c.muted)
                }
                VaelithPrimaryButton(
                    text = if (isRestoring) "جارٍ الاستعادة..." else "استعادة النسخة",
                    icon = Icons.Rounded.Restore,
                    enabled = !isRestoring,
                    onClick = {
                        if (isRestoring) return@VaelithPrimaryButton
                        isRestoring = true
                        errorMessage = null
                        scope.launch {
                            val err = onRestore(passphrase)
                            isRestoring = false
                            if (err != null) {
                                errorMessage = err
                            }
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                )
            }
        }
    }
}
