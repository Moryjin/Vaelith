package com.moryjin.vaelith.desktop.win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import java.util.Locale

/**
 * Reads the lossless UTF-16 Windows command line directly from Win32 `GetCommandLineW` +
 * `CommandLineToArgvW`.
 *
 * Why this is mandatory on Windows 11 with English/Cp1252 locale:
 * JDK 17 `jpackage` launchers pass `argv` through the ANSI system codepage (`CP_ACP` = Cp1252),
 * which silently replaces every Arabic/Unicode character in "Open with Vaelith" file paths
 * with `?` before Kotlin's `main(args)` ever runs.
 */
object WindowsCommandLine {

    private val isWindowsOs: Boolean =
        System.getProperty("os.name", "").lowercase(Locale.ROOT).contains("win")

    private interface Kernel32Cmd : StdCallLibrary {
        fun GetCommandLineW(): Pointer?
        fun LocalFree(hMem: Pointer?): Pointer?

        companion object {
            val INSTANCE: Kernel32Cmd by lazy {
                Native.load("kernel32", Kernel32Cmd::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }

    private interface Shell32Cmd : StdCallLibrary {
        fun CommandLineToArgvW(lpCmdLine: Pointer, pNumArgs: IntByReference): Pointer?

        companion object {
            val INSTANCE: Shell32Cmd by lazy {
                Native.load("shell32", Shell32Cmd::class.java, W32APIOptions.UNICODE_OPTIONS)
            }
        }
    }

    /**
     * Returns the true Unicode application arguments (excluding the executable and JVM launcher args).
     * Falls back cleanly to [fallbackArgs] on non-Windows OSes or if native lookup is unavailable.
     */
    fun readUnicodeArgs(
        fallbackArgs: Array<String>,
        mainClassName: String = "com.moryjin.vaelith.desktop.app.MainKt",
    ): List<String> {
        if (!isWindowsOs) return fallbackArgs.toList()
        val rawArgv = readRawWin32Argv() ?: return fallbackArgs.toList()
        return extractAppArgs(rawArgv, fallbackArgs.toList(), mainClassName)
    }

    internal fun readRawWin32Argv(): List<String>? = runCatching {
        val cmdLinePtr = Kernel32Cmd.INSTANCE.GetCommandLineW() ?: return null
        val countRef = IntByReference(0)
        val argvPtr = Shell32Cmd.INSTANCE.CommandLineToArgvW(cmdLinePtr, countRef) ?: return null
        try {
            val count = countRef.value
            if (count <= 0) return emptyList()
            val ptrs = argvPtr.getPointerArray(0L, count)
            ptrs.mapNotNull { it?.getWideString(0L) }
        } finally {
            runCatching { Kernel32Cmd.INSTANCE.LocalFree(argvPtr) }
        }
    }.getOrNull()

    internal fun extractAppArgs(
        rawWin32Argv: List<String>,
        fallbackArgs: List<String>,
        mainClassName: String,
    ): List<String> {
        if (rawWin32Argv.isEmpty()) return fallbackArgs
        val exeName = rawWin32Argv.first().substringAfterLast('\\').substringAfterLast('/').lowercase(Locale.ROOT)
        // Standard java.exe / javaw.exe launch: find mainClassName and take trailing args
        if (exeName == "java.exe" || exeName == "javaw.exe" || exeName == "java" || exeName == "javaw") {
            val mainIdx = rawWin32Argv.indexOfFirst { it == mainClassName }
            return if (mainIdx >= 0) rawWin32Argv.drop(mainIdx + 1) else fallbackArgs
        }
        // Packaged jpackage native launcher (Vaelith.exe, 8.3 short name, or renamed portable exe)
        return rawWin32Argv.drop(1)
    }
}
