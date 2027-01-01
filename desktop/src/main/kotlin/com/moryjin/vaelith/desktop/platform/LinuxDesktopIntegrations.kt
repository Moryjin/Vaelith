package com.moryjin.vaelith.desktop.platform

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale
import java.util.concurrent.TimeUnit

internal object LinuxProcessUtil {
    fun resolveExecutable(tool: String): String? {
        val pathEnv = System.getenv("PATH").orEmpty()
        if (pathEnv.isBlank()) return null
        for (entry in pathEnv.split(java.io.File.pathSeparatorChar)) {
            if (entry.isBlank()) continue
            val candidate = runCatching { Path.of(entry).resolve(tool) }.getOrNull() ?: continue
            if (runCatching { Files.isRegularFile(candidate) && Files.isExecutable(candidate) }.getOrDefault(false)) {
                return candidate.toAbsolutePath().normalize().toString()
            }
        }
        return null
    }

    fun isExecutableOnPath(tool: String): Boolean = resolveExecutable(tool) != null

    data class ProcessOutput(
        val exitCode: Int,
        val stdout: String,
        val stderr: String,
    )

    fun runCommand(
        args: List<String>,
        timeoutSeconds: Long = 300L,
    ): ProcessOutput? = runCatching {
        val proc = ProcessBuilder(args).start()
        var outBytes = ByteArray(0)
        var errBytes = ByteArray(0)
        val outThread = Thread {
            outBytes = runCatching { proc.inputStream.readBytes() }.getOrDefault(ByteArray(0))
        }.apply { isDaemon = true; start() }
        val errThread = Thread {
            errBytes = runCatching { proc.errorStream.readBytes() }.getOrDefault(ByteArray(0))
        }.apply { isDaemon = true; start() }

        val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            outThread.join(500)
            errThread.join(500)
            return@runCatching null
        }
        outThread.join(1000)
        errThread.join(1000)
        ProcessOutput(
            exitCode = proc.exitValue(),
            stdout = outBytes.toString(StandardCharsets.UTF_8),
            stderr = errBytes.toString(StandardCharsets.UTF_8),
        )
    }.getOrNull()
}

/**
 * Native Linux file and folder pickers using `zenity` (GNOME/XFCE/Cinnamon) or `kdialog` (KDE Plasma)
 * with UTF-8 Arabic path support and zero shell interpolation.
 */
object LinuxFileDialogs {

    fun buildZenityOpenArgs(
        title: String,
        normalizedExts: List<String>,
        initialDirectory: Path?,
    ): List<String> = buildList {
        add("zenity")
        add("--file-selection")
        add("--title=$title")
        initialDirectory?.takeIf { Files.isDirectory(it) }?.let {
            val dirStr = it.toAbsolutePath().normalize().toString().trimEnd('/') + "/"
            add("--filename=$dirStr")
        }
        if (normalizedExts.isNotEmpty()) {
            val globs = normalizedExts.joinToString(" ") { "*.$it" }
            add("--file-filter=الملفات المدعومة ($globs) | $globs")
            add("--file-filter=جميع الملفات | *")
        }
    }

    fun buildZenitySaveArgs(
        title: String,
        defaultFileName: String,
        normalizedExts: List<String>,
        initialDirectory: Path?,
    ): List<String> = buildList {
        add("zenity")
        add("--file-selection")
        add("--save")
        add("--confirm-overwrite")
        add("--title=$title")
        val targetHint = buildSaveHintPath(initialDirectory, defaultFileName)
        if (targetHint != null) {
            add("--filename=$targetHint")
        }
        if (normalizedExts.isNotEmpty()) {
            val globs = normalizedExts.joinToString(" ") { "*.$it" }
            add("--file-filter=الملفات المدعومة ($globs) | $globs")
            add("--file-filter=جميع الملفات | *")
        }
    }

    fun buildZenityDirectoryArgs(
        title: String,
        initialDirectory: Path?,
    ): List<String> = buildList {
        add("zenity")
        add("--file-selection")
        add("--directory")
        add("--title=$title")
        initialDirectory?.takeIf { Files.isDirectory(it) }?.let {
            val dirStr = it.toAbsolutePath().normalize().toString().trimEnd('/') + "/"
            add("--filename=$dirStr")
        }
    }

    fun buildKdialogOpenArgs(
        title: String,
        normalizedExts: List<String>,
        initialDirectory: Path?,
    ): List<String> = buildList {
        add("kdialog")
        add("--title")
        add(title)
        add("--getopenfilename")
        add(initialDirectory?.takeIf { Files.isDirectory(it) }?.toAbsolutePath()?.normalize()?.toString() ?: ".")
        if (normalizedExts.isNotEmpty()) {
            val globs = normalizedExts.joinToString(" ") { "*.$it" }
            add("$globs | الملفات المدعومة")
        }
    }

    fun buildKdialogSaveArgs(
        title: String,
        defaultFileName: String,
        normalizedExts: List<String>,
        initialDirectory: Path?,
    ): List<String> = buildList {
        add("kdialog")
        add("--title")
        add(title)
        add("--getsavefilename")
        add(buildSaveHintPath(initialDirectory, defaultFileName) ?: defaultFileName.ifBlank { "." })
        if (normalizedExts.isNotEmpty()) {
            val globs = normalizedExts.joinToString(" ") { "*.$it" }
            add("$globs | الملفات المدعومة")
        }
    }

    fun buildKdialogDirectoryArgs(
        title: String,
        initialDirectory: Path?,
    ): List<String> = listOf(
        "kdialog",
        "--title",
        title,
        "--getexistingdirectory",
        initialDirectory?.takeIf { Files.isDirectory(it) }?.toAbsolutePath()?.normalize()?.toString() ?: ".",
    )

    private fun buildSaveHintPath(initialDirectory: Path?, defaultFileName: String): String? {
        val cleanName = defaultFileName.trim()
        val validDir = initialDirectory?.takeIf { Files.isDirectory(it) }?.toAbsolutePath()?.normalize()
        return when {
            validDir != null && cleanName.isNotEmpty() -> validDir.resolve(cleanName).toString()
            validDir != null -> validDir.toString().trimEnd('/') + "/"
            cleanName.isNotEmpty() -> cleanName
            else -> null
        }
    }

    /**
     * Returns `Result.success(pickedPathOrNull)` when a native Linux dialog ran (even if cancelled),
     * or `Result.failure(...)` when neither `zenity` nor `kdialog` is installed so callers fall back to Swing/AWT.
     */
    fun pickOpenFile(
        title: String,
        allowedExtensions: List<String>,
        initialDirectory: Path?,
    ): Result<Path?> {
        val prefersKde = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().lowercase(Locale.ROOT).contains("kde")
        val tools = if (prefersKde) listOf("kdialog", "zenity") else listOf("zenity", "kdialog")
        for (tool in tools) {
            if (!LinuxProcessUtil.isExecutableOnPath(tool)) continue
            val args = if (tool == "zenity") {
                buildZenityOpenArgs(title, allowedExtensions, initialDirectory)
            } else {
                buildKdialogOpenArgs(title, allowedExtensions, initialDirectory)
            }
            val output = LinuxProcessUtil.runCommand(args) ?: continue
            return when (output.exitCode) {
                0 -> {
                    val line = output.stdout.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                    Result.success(line?.let { runCatching { Paths.get(it) }.getOrNull() })
                }
                1 -> Result.success(null) // User cancelled
                else -> continue
            }
        }
        return Result.failure(IllegalStateException("No native Linux file dialog (zenity/kdialog) available"))
    }

    fun pickSaveFile(
        title: String,
        defaultFileName: String,
        allowedExtensions: List<String>,
        initialDirectory: Path?,
    ): Result<Path?> {
        val prefersKde = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().lowercase(Locale.ROOT).contains("kde")
        val tools = if (prefersKde) listOf("kdialog", "zenity") else listOf("zenity", "kdialog")
        for (tool in tools) {
            if (!LinuxProcessUtil.isExecutableOnPath(tool)) continue
            val args = if (tool == "zenity") {
                buildZenitySaveArgs(title, defaultFileName, allowedExtensions, initialDirectory)
            } else {
                buildKdialogSaveArgs(title, defaultFileName, allowedExtensions, initialDirectory)
            }
            val output = LinuxProcessUtil.runCommand(args) ?: continue
            return when (output.exitCode) {
                0 -> {
                    val line = output.stdout.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                    val path = line?.let { runCatching { Paths.get(it) }.getOrNull() }
                    val ensured = if (path != null && allowedExtensions.isNotEmpty()) {
                        val name = path.fileName?.toString().orEmpty()
                        if (allowedExtensions.none { ext -> name.lowercase(Locale.ROOT).endsWith(".$ext") }) {
                            path.resolveSibling("$name.${allowedExtensions.first()}")
                        } else {
                            path
                        }
                    } else {
                        path
                    }
                    Result.success(ensured)
                }
                1 -> Result.success(null)
                else -> continue
            }
        }
        return Result.failure(IllegalStateException("No native Linux save dialog (zenity/kdialog) available"))
    }

    fun pickDirectory(
        title: String,
        initialDirectory: Path?,
    ): Result<Path?> {
        val prefersKde = System.getenv("XDG_CURRENT_DESKTOP").orEmpty().lowercase(Locale.ROOT).contains("kde")
        val tools = if (prefersKde) listOf("kdialog", "zenity") else listOf("zenity", "kdialog")
        for (tool in tools) {
            if (!LinuxProcessUtil.isExecutableOnPath(tool)) continue
            val args = if (tool == "zenity") {
                buildZenityDirectoryArgs(title, initialDirectory)
            } else {
                buildKdialogDirectoryArgs(title, initialDirectory)
            }
            val output = LinuxProcessUtil.runCommand(args) ?: continue
            return when (output.exitCode) {
                0 -> {
                    val line = output.stdout.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                    Result.success(line?.let { runCatching { Paths.get(it) }.getOrNull() })
                }
                1 -> Result.success(null)
                else -> continue
            }
        }
        return Result.failure(IllegalStateException("No native Linux directory dialog (zenity/kdialog) available"))
    }
}

/**
 * XDG Autostart manager (`~/.config/autostart/vaelith.desktop`) for Linux desktops.
 */
object LinuxAutostartManager {
    const val DESKTOP_FILE_NAME = "vaelith.desktop"

    fun isEnabled(autostartDir: Path = DesktopPaths.resolveAutostartDir()): Boolean = runCatching {
        val file = autostartDir.resolve(DESKTOP_FILE_NAME)
        if (!Files.isRegularFile(file)) return@runCatching false
        var hasExec = false
        for (rawLine in Files.readAllLines(file, StandardCharsets.UTF_8)) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("[")) continue
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            if (key == "Exec" && value.isNotEmpty()) hasExec = true
            if (key.equals("Hidden", ignoreCase = true) && value.equals("true", ignoreCase = true)) {
                return@runCatching false
            }
            if (key.equals("X-GNOME-Autostart-enabled", ignoreCase = true) && value.equals("false", ignoreCase = true)) {
                return@runCatching false
            }
        }
        hasExec
    }.getOrDefault(false)

    fun setEnabled(
        enabled: Boolean,
        executablePath: Path?,
        autostartDir: Path = DesktopPaths.resolveAutostartDir(),
    ): Boolean = runCatching {
        val entryFile = autostartDir.resolve(DESKTOP_FILE_NAME)
        if (enabled) {
            val target = executablePath ?: return@runCatching false
            Files.createDirectories(autostartDir)
            val content = renderDesktopEntry(target)
            Files.writeString(entryFile, content, StandardCharsets.UTF_8)
            true
        } else {
            Files.deleteIfExists(entryFile)
            true
        }
    }.getOrDefault(false)

    fun renderDesktopEntry(executablePath: Path): String {
        val escaped = escapeDesktopExecArg(executablePath.toAbsolutePath().normalize().toString())
        return buildString {
            appendLine("[Desktop Entry]")
            appendLine("Type=Application")
            appendLine("Version=1.0")
            appendLine("Name=VÆLITH")
            appendLine("Comment=Offline-First Arabic/RTL Knowledge Studio & SQLCipher Vault")
            appendLine("Exec=\"$escaped\" --minimized")
            appendLine("Icon=vaelith")
            appendLine("Terminal=false")
            appendLine("Categories=Office;")
            appendLine("X-GNOME-Autostart-enabled=true")
        }
    }

    private fun escapeDesktopExecArg(raw: String): String = buildString(raw.length + 8) {
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '`' -> append("\\`")
                '$' -> append("\\$")
                '%' -> append("%%")
                else -> append(ch)
            }
        }
    }
}

/**
 * Native Linux desktop notification bridge backed by `notify-send` (`libnotify`) without shell invocation.
 */
object LinuxNotifier {

    fun buildNotifySendArgs(title: String, message: String): List<String> = listOf(
        "notify-send",
        "-a",
        "VÆLITH",
        "-i",
        "vaelith",
        "--",
        title.ifBlank { "VÆLITH" },
        message.ifBlank { "تذكير فاليث" },
    )

    fun send(title: String, message: String): Boolean {
        if (!DesktopPlatform.isLinux || !LinuxProcessUtil.isExecutableOnPath("notify-send")) return false
        val out = LinuxProcessUtil.runCommand(buildNotifySendArgs(title, message), timeoutSeconds = 5L)
        return out != null && out.exitCode == 0
    }
}
