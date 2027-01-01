package com.moryjin.vaelith.desktop.platform

import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.util.Locale

enum class DesktopOs {
    WINDOWS,
    LINUX,
    MACOS,
    OTHER,
}

data class ResolvedVaultLocation(
    val vaultDir: Path,
    val mode: VaultStorageMode,
)

/**
 * Cross-platform OS detection and platform-specific keyfile naming for VÆLITH Desktop.
 */
object DesktopPlatform {

    fun currentOs(osName: String = System.getProperty("os.name", "")): DesktopOs {
        val lower = osName.lowercase(Locale.ROOT)
        return when {
            lower.contains("win") -> DesktopOs.WINDOWS
            lower.contains("nux") || lower.contains("nix") || lower.contains("aix") -> DesktopOs.LINUX
            lower.contains("mac") || lower.contains("darwin") -> DesktopOs.MACOS
            else -> DesktopOs.OTHER
        }
    }

    val isWindows: Boolean get() = currentOs() == DesktopOs.WINDOWS
    val isLinux: Boolean get() = currentOs() == DesktopOs.LINUX

    const val WINDOWS_OS_KEY_FILE = "vault.key.dpapi"
    const val LINUX_OS_KEY_FILE = "vault.key.linux"

    fun defaultOsKeyFileName(os: DesktopOs = currentOs()): String =
        if (os == DesktopOs.WINDOWS) WINDOWS_OS_KEY_FILE else LINUX_OS_KEY_FILE
}

/**
 * Cross-platform vault, configuration, autostart, and executable path resolution:
 * - Portable Mode: honors `portable.flag` beside `$APPIMAGE` (Linux AppImage), executable dir, or `user.dir`.
 * - Linux Standard Mode: follows XDG (`$XDG_DATA_HOME/vaelith` or `~/.local/share/vaelith`), while
 *   automatically preserving legacy `~/.vaelith` if `~/.vaelith/vaelith.db` already exists.
 * - Windows Standard Mode: preserves `%APPDATA%\Vaelith` unchanged.
 */
object DesktopPaths {

    fun resolveCanonicalExecutablePath(
        env: Map<String, String> = System.getenv(),
        processCommand: String? = runCatching { ProcessHandle.current().info().command().orElse(null) }.getOrNull(),
    ): Path? {
        val appImage = env["APPIMAGE"]?.trim()?.takeIf { it.isNotEmpty() }
        if (appImage != null) {
            val appImagePath = runCatching { Path.of(appImage).toAbsolutePath().normalize() }.getOrNull()
            if (appImagePath != null) return appImagePath
        }
        val cmd = processCommand?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { Path.of(cmd).toAbsolutePath().normalize() }.getOrNull()
    }

    fun resolveVaultLocation(
        os: DesktopOs = DesktopPlatform.currentOs(),
        env: Map<String, String> = System.getenv(),
        userHome: Path = Path.of(System.getProperty("user.home")),
        executablePath: Path? = resolveCanonicalExecutablePath(env),
        userDir: Path = Path.of(System.getProperty("user.dir")),
    ): ResolvedVaultLocation {
        val explicitPortableDir = env["VAELITH_PORTABLE_DIR"]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Path.of(it).toAbsolutePath().normalize() }.getOrNull() }
        val appImageDir = env["APPIMAGE"]
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Path.of(it).toAbsolutePath().normalize().parent }.getOrNull() }
        val exeDir = executablePath?.toAbsolutePath()?.normalize()?.parent
        // Portable tar.gz extracts to <root>/app/bin/vaelith with <root>/portable.flag
        val tarPortableRoot = exeDir?.takeIf {
            it.fileName?.toString() == "bin" && it.parent?.fileName?.toString() == "app"
        }?.parent?.parent
        val normUserDir = userDir.toAbsolutePath().normalize()

        val portableCandidates = listOfNotNull(
            explicitPortableDir,
            appImageDir,
            exeDir,
            tarPortableRoot,
            normUserDir,
        ).distinct()
        for (dir in portableCandidates) {
            if (runCatching { Files.isRegularFile(dir.resolve("portable.flag")) }.getOrDefault(false)) {
                return ResolvedVaultLocation(
                    vaultDir = dir.resolve("VaelithData").toAbsolutePath().normalize(),
                    mode = VaultStorageMode.PORTABLE,
                )
            }
        }

        val normalizedHome = userHome.toAbsolutePath().normalize()
        val standardDir = when (os) {
            DesktopOs.WINDOWS -> {
                val appData = env["APPDATA"]?.trim()?.takeIf { it.isNotEmpty() }
                if (appData != null) {
                    Path.of(appData).resolve("Vaelith")
                } else {
                    normalizedHome.resolve(".vaelith")
                }
            }
            DesktopOs.LINUX -> {
                val xdgData = env["XDG_DATA_HOME"]?.trim()?.takeIf { it.isNotEmpty() }
                val xdgVault = if (xdgData != null) {
                    Path.of(xdgData).resolve("vaelith")
                } else {
                    normalizedHome.resolve(".local").resolve("share").resolve("vaelith")
                }
                val legacyVault = normalizedHome.resolve(".vaelith")
                val xdgHasDb = runCatching { Files.isRegularFile(xdgVault.resolve("vaelith.db")) }.getOrDefault(false)
                val legacyHasDb = runCatching { Files.isRegularFile(legacyVault.resolve("vaelith.db")) }.getOrDefault(false)
                if (!xdgHasDb && legacyHasDb) legacyVault else xdgVault
            }
            DesktopOs.MACOS -> {
                normalizedHome.resolve("Library").resolve("Application Support").resolve("Vaelith")
            }
            DesktopOs.OTHER -> {
                normalizedHome.resolve(".vaelith")
            }
        }

        return ResolvedVaultLocation(
            vaultDir = standardDir.toAbsolutePath().normalize(),
            mode = VaultStorageMode.STANDARD,
        )
    }

    fun resolveConfigDir(
        os: DesktopOs = DesktopPlatform.currentOs(),
        env: Map<String, String> = System.getenv(),
        userHome: Path = Path.of(System.getProperty("user.home")),
    ): Path {
        val normalizedHome = userHome.toAbsolutePath().normalize()
        val dir = when (os) {
            DesktopOs.LINUX -> {
                val xdgConfig = env["XDG_CONFIG_HOME"]?.trim()?.takeIf { it.isNotEmpty() }
                if (xdgConfig != null) {
                    Path.of(xdgConfig).resolve("vaelith")
                } else {
                    normalizedHome.resolve(".config").resolve("vaelith")
                }
            }
            DesktopOs.WINDOWS -> {
                val appData = env["APPDATA"]?.trim()?.takeIf { it.isNotEmpty() }
                if (appData != null) Path.of(appData).resolve("Vaelith") else normalizedHome.resolve(".vaelith")
            }
            DesktopOs.MACOS -> normalizedHome.resolve("Library").resolve("Application Support").resolve("Vaelith")
            DesktopOs.OTHER -> normalizedHome.resolve(".vaelith")
        }
        return dir.toAbsolutePath().normalize()
    }

    fun resolveAutostartDir(
        env: Map<String, String> = System.getenv(),
        userHome: Path = Path.of(System.getProperty("user.home")),
    ): Path {
        val xdgConfig = env["XDG_CONFIG_HOME"]?.trim()?.takeIf { it.isNotEmpty() }
        val configRoot = if (xdgConfig != null) {
            Path.of(xdgConfig)
        } else {
            userHome.toAbsolutePath().normalize().resolve(".config")
        }
        return configRoot.resolve("autostart").toAbsolutePath().normalize()
    }

    fun enforcePrivateDirectoryPermissions(dir: Path) {
        if (DesktopPlatform.isWindows) return
        runCatching {
            if (Files.exists(dir)) {
                Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"))
            }
        }
    }

    fun enforcePrivateFilePermissions(file: Path) {
        if (DesktopPlatform.isWindows) return
        runCatching {
            if (Files.exists(file)) {
                Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"))
            }
        }
    }
}
