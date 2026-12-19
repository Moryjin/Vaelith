package com.moryjin.vaelith.desktop.win32

import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

enum class WindowsBackdropMode(val dwmValue: Int, val labelAr: String) {
    MICA(2, "ميكا ويندوز 11 (Mica)"),
    MICA_ALT(4, "ميكا عميق (Mica Alt)"),
    ACRYLIC(3, "أكريليك شفاف (Acrylic)"),
    SOLID(1, "خلفية صافية (Solid)"),
}

/**
 * VÆLITH 1.2 «NEON» — Native Windows 11 Desktop Window Manager (DWM) & Theme Bridge.
 *
 * Applies:
 * - Immersive Dark Mode (`DWMWA_USE_IMMERSIVE_DARK_MODE`)
 * - Windows 11 Rounded Window Corners (`DWMWA_WINDOW_CORNER_PREFERENCE = DWMWCP_ROUND`)
 * - Windows 11 22H2+ Mica / Mica Alt / Acrylic System Backdrop (`DWMWA_SYSTEMBACKDROP_TYPE`)
 * - Royal Amethyst Window Border Tint (`DWMWA_BORDER_COLOR`) & Caption Tint (`DWMWA_CAPTION_COLOR`)
 * - Native Windows Registry Light/Dark OS theme detection (`AppsUseLightTheme`)
 *
 * All Win32 attributes degrade silently and safely on Windows 10 and non-Windows hosts.
 */
object DwmWindowEffects {

    private const val DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1: Int = 19
    private const val DWMWA_USE_IMMERSIVE_DARK_MODE: Int = 20
    private const val DWMWA_WINDOW_CORNER_PREFERENCE: Int = 33
    private const val DWMWA_BORDER_COLOR: Int = 34
    private const val DWMWA_CAPTION_COLOR: Int = 35
    private const val DWMWA_TEXT_COLOR: Int = 36
    private const val DWMWA_SYSTEMBACKDROP_TYPE: Int = 38

    private const val DWMWCP_ROUND: Int = 2

    // COLORREF is 0x00BBGGRR
    private const val VAELITH_AMETHYST_BORDER_BGR: Int = 0x00D67596 // Subtle Royal Amethyst (#9675D6)
    private const val VAELITH_LIGHT_BORDER_BGR: Int = 0x00D8D4CC    // Soft Editorial Stone (#CCD4D8)
    private const val VAELITH_DARK_CAPTION_BGR: Int = 0x00140C0D    // Deep Obsidian (#0D0C14)
    private const val VAELITH_LIGHT_CAPTION_BGR: Int = 0x00EEF5F8   // Warm Ivory (#F8F5EE)
    private const val VAELITH_DARK_TEXT_BGR: Int = 0x00FAF3F5       // Refined Ivory (#F5F3FA)
    private const val VAELITH_LIGHT_TEXT_BGR: Int = 0x001F1819      // Deep Charcoal (#19181F)

    private const val PERSONALIZE_REG_PATH =
        "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"

    private interface DwmApi : StdCallLibrary {
        fun DwmSetWindowAttribute(
            hwnd: WinDef.HWND,
            dwAttribute: Int,
            pvAttribute: Pointer,
            cbAttribute: Int,
        ): Int
    }

    private val dwmApi: DwmApi? by lazy {
        if (!Platform.isWindows()) {
            null
        } else {
            runCatching { Native.load("dwmapi", DwmApi::class.java) }.getOrNull()
        }
    }

    /**
     * Reads Windows 10/11 system app theme preference from HKCU (`AppsUseLightTheme`).
     * Returns `true` for Dark Mode (default when unavailable).
     */
    fun isWindowsSystemDarkTheme(): Boolean {
        if (!Platform.isWindows()) return true
        return runCatching {
            if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, PERSONALIZE_REG_PATH, "AppsUseLightTheme")) {
                Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, PERSONALIZE_REG_PATH, "AppsUseLightTheme") == 0
            } else {
                true
            }
        }.getOrDefault(true)
    }

    fun applyWindowsBackdrop(
        window: Window,
        isDark: Boolean,
        backdropMode: WindowsBackdropMode = WindowsBackdropMode.MICA,
    ) {
        if (!Platform.isWindows() || !window.isDisplayable) return
        val api = dwmApi ?: return

        runCatching {
            val pointer = Native.getComponentPointer(window) ?: return
            val hwnd = WinDef.HWND(pointer)

            val darkFlag = IntByReference(if (isDark) 1 else 0)
            val darkHr = api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_USE_IMMERSIVE_DARK_MODE,
                pvAttribute = darkFlag.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )
            if (darkHr != 0) {
                api.DwmSetWindowAttribute(
                    hwnd = hwnd,
                    dwAttribute = DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1,
                    pvAttribute = darkFlag.pointer,
                    cbAttribute = Int.SIZE_BYTES,
                )
            }

            // Windows 11 rounded window corners
            val cornerPref = IntByReference(DWMWCP_ROUND)
            api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_WINDOW_CORNER_PREFERENCE,
                pvAttribute = cornerPref.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )

            // Windows 11 branded window border & caption tint (ignored cleanly on Windows 10)
            val borderColor = IntByReference(if (isDark) VAELITH_AMETHYST_BORDER_BGR else VAELITH_LIGHT_BORDER_BGR)
            api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_BORDER_COLOR,
                pvAttribute = borderColor.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )
            val captionColor = IntByReference(if (isDark) VAELITH_DARK_CAPTION_BGR else VAELITH_LIGHT_CAPTION_BGR)
            api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_CAPTION_COLOR,
                pvAttribute = captionColor.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )
            val textColor = IntByReference(if (isDark) VAELITH_DARK_TEXT_BGR else VAELITH_LIGHT_TEXT_BGR)
            api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_TEXT_COLOR,
                pvAttribute = textColor.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )

            // Windows 11 22H2+ Mica / Mica Alt / Acrylic backdrop
            val backdropType = IntByReference(backdropMode.dwmValue)
            api.DwmSetWindowAttribute(
                hwnd = hwnd,
                dwAttribute = DWMWA_SYSTEMBACKDROP_TYPE,
                pvAttribute = backdropType.pointer,
                cbAttribute = Int.SIZE_BYTES,
            )
        }
    }
}
