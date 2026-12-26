package com.moryjin.vaelith.desktop.win32

import com.sun.jna.Platform
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg

/**
 * Manages the per-user Windows Startup entry under
 * `HKCU\Software\Microsoft\Windows\CurrentVersion\Run\Vaelith` without requiring admin rights.
 */
object WindowsStartupRegistry {
    const val RUN_KEY_PATH = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    const val VALUE_NAME = "Vaelith"

    fun isEnabled(): Boolean {
        if (!Platform.isWindows()) return false
        return runCatching {
            if (!Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME)) {
                return@runCatching false
            }
            val value = Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, RUN_KEY_PATH, VALUE_NAME)
            value.isNotBlank()
        }.getOrDefault(false)
    }

    fun setEnabled(enabled: Boolean, exePath: String): Boolean {
        if (!Platform.isWindows()) return false
        return runCatching {
            if (enabled) {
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
                true
            }
        }.getOrDefault(false)
    }

    fun resolveCurrentExecutablePath(): String? = runCatching {
        val cmd = ProcessHandle.current().info().command().orElse(null)?.takeIf { it.isNotBlank() }
            ?: return@runCatching null
        val lower = cmd.lowercase(java.util.Locale.ROOT)
        // Refuse registering generic JVM launchers during dev runs; only packaged app executables qualify.
        if (lower.endsWith("\\java.exe") || lower.endsWith("\\javaw.exe") || lower.endsWith("/java") || lower.endsWith("/javaw")) {
            return@runCatching null
        }
        cmd
    }.getOrNull()

    internal fun formatStartupCommand(exePath: String): String? {
        val cleaned = exePath.trim().trim('"').trim()
        if (cleaned.isEmpty()) return null
        return "\"$cleaned\" --minimized"
    }
}
