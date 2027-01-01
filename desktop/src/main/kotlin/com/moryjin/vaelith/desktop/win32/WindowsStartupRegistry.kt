package com.moryjin.vaelith.desktop.win32

import com.moryjin.vaelith.desktop.platform.DesktopPaths
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.LinuxAutostartManager
import com.sun.jna.Platform
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import java.nio.file.Path

/**
 * Manages the per-user Windows Startup entry under
 * `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\Vaelith`, while also inspecting
 * `HKLM\...\Run\Vaelith` created by All-Users installer runs so UI state never lies.
 */
object WindowsStartupRegistry {
    const val RUN_KEY_PATH = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    const val VALUE_NAME = "Vaelith"

    fun isAllUsersEnabled(): Boolean {
        if (!Platform.isWindows()) return false
        return runCatching {
            Advapi32Util.registryValueExists(WinReg.HKEY_LOCAL_MACHINE, RUN_KEY_PATH, VALUE_NAME) &&
                Advapi32Util.registryGetStringValue(WinReg.HKEY_LOCAL_MACHINE, RUN_KEY_PATH, VALUE_NAME).isNotBlank()
        }.getOrDefault(false)
    }

    fun isEnabled(): Boolean {
        if (DesktopPlatform.isLinux) {
            return LinuxAutostartManager.isEnabled()
        }
        if (!Platform.isWindows()) return false
        val perUser = runCatching {
            Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME) &&
                Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME).isNotBlank()
        }.getOrDefault(false)
        return perUser || isAllUsersEnabled()
    }

    fun setEnabled(enabled: Boolean, exePath: String): Boolean {
        if (DesktopPlatform.isLinux) {
            if (!enabled) {
                return runCatching { LinuxAutostartManager.setEnabled(false, null) }.getOrDefault(false)
            }
            val cleaned = exePath.trim().trim('"').trim()
            if (cleaned.isEmpty()) return false
            return runCatching { LinuxAutostartManager.setEnabled(true, Path.of(cleaned)) }.getOrDefault(false)
        }
        if (!Platform.isWindows()) return false
        return runCatching {
            if (enabled) {
                // Avoid writing a duplicate HKCU entry if HKLM already launches Vaelith for all users
                if (isAllUsersEnabled()) return@runCatching true
                val formatted = formatStartupCommand(exePath) ?: return@runCatching false
                if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH)) {
                    Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH)
                }
                Advapi32Util.registrySetStringValue(
                    WinReg.HKEY_CURRENT_USER,
                    RUN_KEY_PATH,
                    VALUE_NAME,
                    formatted,
                )
                true
            } else {
                if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME)) {
                    Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME)
                }
                if (isAllUsersEnabled()) {
                    // Attempt removing HKLM if elevated; otherwise report failure instead of silently lying
                    val removedHklm = runCatching {
                        Advapi32Util.registryDeleteValue(WinReg.HKEY_LOCAL_MACHINE, RUN_KEY_PATH, VALUE_NAME)
                        true
                    }.getOrDefault(false)
                    return@runCatching removedHklm
                }
                true
            }
        }.getOrDefault(false)
    }

    fun resolveCurrentExecutablePath(): String? = runCatching {
        val canonical = DesktopPaths.resolveCanonicalExecutablePath()?.toString()
            ?: return@runCatching null
        val lower = canonical.lowercase(java.util.Locale.ROOT)
        if (lower.endsWith("\\java.exe") || lower.endsWith("\\javaw.exe") || lower.endsWith("/java") || lower.endsWith("/javaw")) {
            return@runCatching null
        }
        canonical
    }.getOrNull()

    internal fun formatStartupCommand(exePath: String): String? {
        val cleaned = exePath.trim().trim('"').trim()
        if (cleaned.isEmpty()) return null
        return "\"$cleaned\" --minimized"
    }
}
