package com.moryjin.vaelith.desktop.win32

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.LinuxFileDialogs
import com.moryjin.vaelith.desktop.storage.sanitizeWindowsPathSegment
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * Native Windows file and folder picker wrappers:
 * - Uses Win32 `Comdlg32.GetOpenFileNameW` / `GetSaveFileNameW` via JNA with real `lpstrFilter`
 *   dropdowns, proper owner HWND, Unicode Arabic path support, and `OFN_NOCHANGEDIR`.
 * - Falls back cleanly to AWT [FileDialog] anchored to the active Vaelith window on non-Windows
 *   hosts or if native invocation is unavailable.
 */
object WindowsFileDialogs {

    private val lafInitialized = AtomicBoolean(false)
    private val isWindowsOs: Boolean =
        System.getProperty("os.name", "").lowercase(Locale.ROOT).contains("win")

    private const val OFN_OVERWRITEPROMPT = 0x00000002
    private const val OFN_NOCHANGEDIR = 0x00000008
    private const val OFN_PATHMUSTEXIST = 0x00000800
    private const val OFN_FILEMUSTEXIST = 0x00001000
    private const val OFN_EXPLORER = 0x00080000
    private const val MAX_UNICODE_PATH_CHARS = 16_384

    @Structure.FieldOrder(
        "lStructSize",
        "hwndOwner",
        "hInstance",
        "lpstrFilter",
        "lpstrCustomFilter",
        "nMaxCustFilter",
        "nFilterIndex",
        "lpstrFile",
        "nMaxFile",
        "lpstrFileTitle",
        "nMaxFileTitle",
        "lpstrInitialDir",
        "lpstrTitle",
        "Flags",
        "nFileOffset",
        "nFileExtension",
        "lpstrDefExt",
        "lCustData",
        "lpfnHook",
        "lpTemplateName",
        "pvReserved",
        "dwReserved",
        "FlagsEx",
    )
    open class OPENFILENAMEW : Structure() {
        @JvmField var lStructSize: Int = 0
        @JvmField var hwndOwner: Pointer? = null
        @JvmField var hInstance: Pointer? = null
        @JvmField var lpstrFilter: Pointer? = null
        @JvmField var lpstrCustomFilter: Pointer? = null
        @JvmField var nMaxCustFilter: Int = 0
        @JvmField var nFilterIndex: Int = 1
        @JvmField var lpstrFile: Pointer? = null
        @JvmField var nMaxFile: Int = 0
        @JvmField var lpstrFileTitle: Pointer? = null
        @JvmField var nMaxFileTitle: Int = 0
        @JvmField var lpstrInitialDir: WString? = null
        @JvmField var lpstrTitle: WString? = null
        @JvmField var Flags: Int = 0
        @JvmField var nFileOffset: Short = 0
        @JvmField var nFileExtension: Short = 0
        @JvmField var lpstrDefExt: WString? = null
        @JvmField var lCustData: Pointer? = null
        @JvmField var lpfnHook: Pointer? = null
        @JvmField var lpTemplateName: Pointer? = null
        @JvmField var pvReserved: Pointer? = null
        @JvmField var dwReserved: Int = 0
        @JvmField var FlagsEx: Int = 0
    }

    private interface Comdlg32 : StdCallLibrary {
        fun GetOpenFileNameW(ofn: OPENFILENAMEW): Boolean
        fun GetSaveFileNameW(ofn: OPENFILENAMEW): Boolean
        fun CommDlgExtendedError(): Int

        companion object {
            val INSTANCE: Comdlg32 by lazy {
                Native.load("comdlg32", Comdlg32::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }

    fun pickOpenFile(
        parent: Frame? = null,
        title: String = "اختيار ملف",
        allowedExtensions: List<String> = emptyList(),
        initialDirectory: Path? = null,
    ): Path? {
        val normalizedExts = normalizeExtensions(allowedExtensions)
        val owner = resolveParentFrame(parent)
        if (isWindowsOs) {
            val win32Attempt = runCatching {
                pickFileWin32(
                    owner = owner,
                    title = title,
                    defaultFileName = "",
                    normalizedExts = normalizedExts,
                    initialDirectory = initialDirectory,
                    isSave = false,
                )
            }
            if (win32Attempt.isSuccess) {
                return win32Attempt.getOrNull()
            }
        } else if (DesktopPlatform.isLinux) {
            val linuxAttempt = LinuxFileDialogs.pickOpenFile(title, normalizedExts, initialDirectory)
            if (linuxAttempt.isSuccess) {
                return linuxAttempt.getOrNull()
            }
        }
        return runOnEdtBlocking {
            val dialog = FileDialog(owner, title, FileDialog.LOAD).apply {
                initialDirectory?.takeIf { Files.isDirectory(it) }?.let { directory = it.toAbsolutePath().toString() }
                // Only set FileDialog.file for a single extension; semicolon globs misbehave in AWT FileDialog on Windows 11
                if (normalizedExts.size == 1) {
                    file = "*.${normalizedExts.first()}"
                }
                if (normalizedExts.isNotEmpty()) {
                    filenameFilter = FilenameFilter { _, name ->
                        val lower = name.lowercase(Locale.ROOT)
                        normalizedExts.any { ext -> lower.endsWith(".$ext") }
                    }
                }
                isVisible = true
            }
            try {
                val dir = dialog.directory ?: return@runOnEdtBlocking null
                val selectedFile = dialog.file ?: return@runOnEdtBlocking null
                Paths.get(dir, selectedFile)
            } finally {
                dialog.dispose()
            }
        }
    }

    fun pickSaveFile(
        parent: Frame? = null,
        title: String = "حفظ ملف",
        defaultFileName: String = "",
        allowedExtensions: List<String> = emptyList(),
        initialDirectory: Path? = null,
    ): Path? {
        val normalizedExts = normalizeExtensions(allowedExtensions)
        val owner = resolveParentFrame(parent)
        if (isWindowsOs) {
            val win32Attempt = runCatching {
                pickFileWin32(
                    owner = owner,
                    title = title,
                    defaultFileName = defaultFileName,
                    normalizedExts = normalizedExts,
                    initialDirectory = initialDirectory,
                    isSave = true,
                )
            }
            if (win32Attempt.isSuccess) {
                return win32Attempt.getOrNull()
            }
        } else if (DesktopPlatform.isLinux) {
            val safeDefault = if (defaultFileName.isNotBlank()) sanitizeDefaultSaveFileName(defaultFileName, normalizedExts) else ""
            val linuxAttempt = LinuxFileDialogs.pickSaveFile(title, safeDefault, normalizedExts, initialDirectory)
            if (linuxAttempt.isSuccess) {
                return linuxAttempt.getOrNull()
            }
        }
        return runOnEdtBlocking {
            val dialog = FileDialog(owner, title, FileDialog.SAVE).apply {
                initialDirectory?.takeIf { Files.isDirectory(it) }?.let { directory = it.toAbsolutePath().toString() }
                if (defaultFileName.isNotBlank()) {
                    file = defaultFileName
                } else if (normalizedExts.size == 1) {
                    file = "*.${normalizedExts.first()}"
                }
                if (normalizedExts.isNotEmpty()) {
                    filenameFilter = FilenameFilter { _, name ->
                        val lower = name.lowercase(Locale.ROOT)
                        normalizedExts.any { ext -> lower.endsWith(".$ext") }
                    }
                }
                isVisible = true
            }
            try {
                val dir = dialog.directory ?: return@runOnEdtBlocking null
                val rawName = dialog.file ?: return@runOnEdtBlocking null
                val finalName = ensureExtension(rawName, normalizedExts)
                Paths.get(dir, finalName)
            } finally {
                dialog.dispose()
            }
        }
    }

    fun pickDirectory(
        parent: Frame? = null,
        title: String = "اختيار مجلد",
        initialDirectory: Path? = null,
    ): Path? {
        if (DesktopPlatform.isLinux) {
            val linuxAttempt = LinuxFileDialogs.pickDirectory(title, initialDirectory)
            if (linuxAttempt.isSuccess) {
                return linuxAttempt.getOrNull()
            }
        }
        return runOnEdtBlocking {
        ensureSystemLookAndFeel()
        val owner = resolveParentFrame(parent)
        val startDir: File? = initialDirectory
            ?.takeIf { Files.isDirectory(it) }
            ?.toFile()
        val chooser = JFileChooser(startDir).apply {
            dialogTitle = title
            fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            isAcceptAllFileFilterUsed = false
        }
        val result = chooser.showOpenDialog(owner)
        if (result == JFileChooser.APPROVE_OPTION) {
            chooser.selectedFile?.toPath()
        } else {
            null
        }
    }
    }

    private fun pickFileWin32(
        owner: Frame?,
        title: String,
        defaultFileName: String,
        normalizedExts: List<String>,
        initialDirectory: Path?,
        isSave: Boolean,
    ): Path? {
        // Initialize COM STA on this thread so modern Windows 11 Comdlg32 / IFileDialog shell extensions never fail
        val comHr = runCatching { Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED) }.getOrNull()
        val shouldUninitCom = comHr != null && (comHr.toInt() == 0 || comHr.toInt() == 1)
        try {
            val hwndOwner = owner?.takeIf { it.isDisplayable }?.let {
                runCatching { Native.getComponentPointer(it) }.getOrNull()
            }
            val fileBuffer = Memory(MAX_UNICODE_PATH_CHARS.toLong() * 2L).apply { clear() }
            if (defaultFileName.isNotBlank()) {
                val safeDefault = sanitizeDefaultSaveFileName(defaultFileName, normalizedExts)
                fileBuffer.setWideString(0L, safeDefault)
            }
            val (filterString, allFilesFilterIndex) = buildWin32FilterSpec(normalizedExts)
            val filterChars = filterString.toCharArray()
            val filterMem = Memory((filterChars.size.toLong() + 2L) * 2L).apply {
                clear()
                write(0L, filterChars, 0, filterChars.size)
            }

            val ofn = OPENFILENAMEW().apply {
                lStructSize = size()
                this.hwndOwner = hwndOwner
                lpstrFilter = filterMem
                nFilterIndex = 1
                lpstrFile = fileBuffer
                nMaxFile = MAX_UNICODE_PATH_CHARS
                lpstrInitialDir = initialDirectory?.takeIf { Files.isDirectory(it) }?.toAbsolutePath()?.toString()?.let { WString(it) }
                lpstrTitle = WString(title)
                Flags = if (isSave) {
                    OFN_EXPLORER or OFN_OVERWRITEPROMPT or OFN_PATHMUSTEXIST or OFN_NOCHANGEDIR
                } else {
                    OFN_EXPLORER or OFN_FILEMUSTEXIST or OFN_PATHMUSTEXIST or OFN_NOCHANGEDIR
                }
                lpstrDefExt = if (isSave) normalizedExts.firstOrNull()?.let { WString(it) } else null
            }

            val accepted = if (isSave) {
                Comdlg32.INSTANCE.GetSaveFileNameW(ofn)
            } else {
                Comdlg32.INSTANCE.GetOpenFileNameW(ofn)
            }
            if (!accepted) {
                val errCode = Comdlg32.INSTANCE.CommDlgExtendedError()
                if (errCode != 0) {
                    error("Win32 common file dialog failed with error code 0x${errCode.toString(16)}")
                }
                return null
            }
            val chosen = fileBuffer.getWideString(0L).trim()
            if (chosen.isEmpty()) return null
            val path = Paths.get(chosen)
            // Respect user selecting "جميع الملفات (*.*)" when saving with an intentional custom extension
            val pickedAllFilesFilter = ofn.nFilterIndex >= allFilesFilterIndex
            return if (isSave && normalizedExts.isNotEmpty() && !pickedAllFilesFilter) {
                val name = path.fileName?.toString().orEmpty()
                val fixed = ensureExtension(name, normalizedExts)
                if (fixed != name) path.resolveSibling(fixed) else path
            } else {
                path
            }
        } finally {
            if (shouldUninitCom) {
                runCatching { Ole32.INSTANCE.CoUninitialize() }
            }
            // Restore focus cleanly to owner window after cross-thread modal dialog closes
            if (owner != null && owner.isShowing) {
                SwingUtilities.invokeLater {
                    runCatching { owner.toFront() }
                }
            }
        }
    }

    internal fun buildWin32FilterString(normalizedExts: List<String>): String =
        buildWin32FilterSpec(normalizedExts).first

    private fun buildWin32FilterSpec(normalizedExts: List<String>): Pair<String, Int> {
        val sb = StringBuilder()
        var filterCount = 0
        if (normalizedExts.isNotEmpty()) {
            val allPattern = normalizedExts.joinToString(";") { "*.$it" }
            val label = when {
                normalizedExts.size == 1 && normalizedExts.first() == "pdf" -> "ملفات PDF (*.pdf)"
                normalizedExts.size == 1 && normalizedExts.first() == "docx" -> "مستندات Word (*.docx)"
                normalizedExts.size == 1 && normalizedExts.first() == "md" -> "ملفات Markdown (*.md)"
                normalizedExts.size == 1 && normalizedExts.first() == "mori" -> "نسخة فاليث المشفّرة (*.mori)"
                normalizedExts.size == 1 && normalizedExts.first() == "vaelith" -> "حزمة ملاحظة فاليث (*.vaelith)"
                normalizedExts.size == 1 -> "ملفات ${normalizedExts.first().uppercase(Locale.ROOT)} (*.${normalizedExts.first()})"
                else -> "كل الملفات المدعومة ($allPattern)"
            }
            sb.append(label).append('\u0000').append(allPattern).append('\u0000')
            filterCount++

            // Helpful per-format dropdown entries when importing multiple file kinds
            if (normalizedExts.size > 1) {
                if ("pdf" in normalizedExts) {
                    sb.append("ملفات PDF (*.pdf)").append('\u0000').append("*.pdf").append('\u0000')
                    filterCount++
                }
                if ("docx" in normalizedExts || "doc" in normalizedExts) {
                    val wordPat = listOfNotNull(
                        "*.docx".takeIf { "docx" in normalizedExts },
                        "*.doc".takeIf { "doc" in normalizedExts },
                    ).joinToString(";")
                    sb.append("مستندات Word ($wordPat)").append('\u0000').append(wordPat).append('\u0000')
                    filterCount++
                }
                if ("md" in normalizedExts || "markdown" in normalizedExts || "txt" in normalizedExts) {
                    val mdPat = listOfNotNull(
                        "*.md".takeIf { "md" in normalizedExts },
                        "*.markdown".takeIf { "markdown" in normalizedExts },
                        "*.txt".takeIf { "txt" in normalizedExts },
                    ).joinToString(";")
                    sb.append("ملفات Markdown ونص ($mdPat)").append('\u0000').append(mdPat).append('\u0000')
                    filterCount++
                }
            }
        }
        sb.append("جميع الملفات (*.*)").append('\u0000').append("*.*").append('\u0000')
        filterCount++
        sb.append('\u0000')
        return sb.toString() to filterCount
    }

    private fun sanitizeDefaultSaveFileName(raw: String, normalizedExts: List<String>): String {
        val cleaned = sanitizeWindowsPathSegment(raw.take(200), fallback = "vaelith-export")
        return ensureExtension(cleaned, normalizedExts)
    }

    private fun ensureExtension(rawName: String, normalizedExts: List<String>): String =
        if (normalizedExts.isNotEmpty() && normalizedExts.none { ext -> rawName.lowercase(Locale.ROOT).endsWith(".$ext") }) {
            "$rawName.${normalizedExts.first()}"
        } else {
            rawName
        }

    private fun resolveParentFrame(explicit: Frame?): Frame? {
        if (explicit != null && explicit.isDisplayable) return explicit
        val frames = runCatching { Frame.getFrames().toList() }.getOrDefault(emptyList())
        return frames.firstOrNull { it.isShowing && it.isActive }
            ?: frames.firstOrNull { it.isShowing }
            ?: explicit
    }

    private fun normalizeExtensions(extensions: List<String>): List<String> =
        extensions.mapNotNull { ext ->
            val cleaned = ext.trim().removePrefix("*.").removePrefix(".").lowercase(Locale.ROOT)
            cleaned.takeIf { it.isNotEmpty() }
        }.distinct()

    private fun ensureSystemLookAndFeel() {
        if (lafInitialized.compareAndSet(false, true)) {
            runCatching {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
            }
        }
    }

    private fun <T> runOnEdtBlocking(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) {
            return block()
        }
        val ref = AtomicReference<T>()
        val err = AtomicReference<Throwable?>()
        SwingUtilities.invokeAndWait {
            try {
                ref.set(block())
            } catch (t: Throwable) {
                err.set(t)
            }
        }
        err.get()?.let { throw it }
        return ref.get()
    }
}
