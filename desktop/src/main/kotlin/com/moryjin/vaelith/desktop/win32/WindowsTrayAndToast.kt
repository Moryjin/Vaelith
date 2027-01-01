package com.moryjin.vaelith.desktop.win32

import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.LinuxNotifier
import java.awt.BasicStroke
import java.awt.Color
import java.awt.ComponentOrientation
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.Font
import java.awt.GradientPaint
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import javax.swing.BorderFactory
import javax.swing.JDialog
import javax.swing.JMenuItem
import javax.swing.JPopupMenu
import javax.swing.JSeparator
import javax.swing.SwingConstants
import javax.swing.SwingUtilities
import javax.swing.event.PopupMenuEvent
import javax.swing.event.PopupMenuListener

/**
 * Windows System Tray icon, Unicode RTL Arabic Swing context menu, and native balloon/toast notification bridge.
 *
 * Uses a dark-themed Swing [JPopupMenu] with Windows's native Unicode `Segoe UI` font instead of
 * AWT `PopupMenu`, because AWT's native Win32 menu peer renders Arabic strings as tofu squares (`□□□`)
 * under JDK 17 on Windows.
 *
 * Degrades gracefully without throwing in headless environments or platforms where
 * [SystemTray.isSupported] is `false`.
 */
class WindowsTrayAndToast(
    private val onShowWindow: () -> Unit,
    private val onQuickNote: () -> Unit,
    private val onLockNow: () -> Unit,
    private val onExitApp: () -> Unit,
) : AutoCloseable {

    private val lock = Any()
    private var trayIcon: TrayIcon? = null
    private var popupOwner: JDialog? = null
    private var closed: Boolean = false

    val isInstalled: Boolean
        get() = synchronized(lock) { trayIcon != null && !closed }

    fun install(): Boolean = synchronized(lock) {
        if (closed) return false
        if (trayIcon != null) return true
        if (GraphicsEnvironment.isHeadless()) return false
        val supported = runCatching { SystemTray.isSupported() }.getOrDefault(false)
        if (!supported) return false

        return runCatching {
            val tray = SystemTray.getSystemTray()
            val icon = TrayIcon(renderVaelithEmblem(), "VÆLITH — فاليث").apply {
                isImageAutoSize = true
                // Double-click restores main window
                addActionListener { dispatchSafe(onShowWindow) }
                addMouseListener(object : MouseAdapter() {
                    override fun mouseReleased(e: MouseEvent) {
                        if (e.isPopupTrigger || SwingUtilities.isRightMouseButton(e)) {
                            showUnicodeTrayMenu(e.xOnScreen, e.yOnScreen)
                        }
                    }

                    override fun mousePressed(e: MouseEvent) {
                        if (e.isPopupTrigger) {
                            showUnicodeTrayMenu(e.xOnScreen, e.yOnScreen)
                        }
                    }
                })
            }

            tray.add(icon)
            trayIcon = icon
            true
        }.getOrDefault(false)
    }

    private fun showUnicodeTrayMenu(screenX: Int, screenY: Int) {
        SwingUtilities.invokeLater {
            runCatching {
                dismissPopupOwner()

                val bg = Color(0x16, 0x13, 0x24)
                val hoverBg = Color(0x2A, 0x23, 0x42)
                val borderCol = Color(0x4C, 0x3F, 0x72)
                val fg = Color(0xF4, 0xF2, 0xFA)
                val dangerFg = Color(0xFB, 0x71, 0x85)
                val arabicFont = resolveUnicodeArabicFont()

                val owner = JDialog().apply {
                    isUndecorated = true
                    type = java.awt.Window.Type.UTILITY
                    isAlwaysOnTop = true
                    size = Dimension(1, 1)
                    // Translucent windows throw UnsupportedOperationException on non-composited X11 WMs
                    runCatching { opacity = 0.0f }
                    addWindowFocusListener(object : WindowFocusListener {
                        override fun windowGainedFocus(e: WindowEvent?) = Unit
                        override fun windowLostFocus(e: WindowEvent?) {
                            dismissPopupOwner()
                        }
                    })
                }
                synchronized(lock) { popupOwner = owner }

                val menu = JPopupMenu().apply {
                    background = bg
                    border = BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(borderCol, 1),
                        BorderFactory.createEmptyBorder(6, 4, 6, 4),
                    )
                    componentOrientation = ComponentOrientation.RIGHT_TO_LEFT
                    addPopupMenuListener(object : PopupMenuListener {
                        override fun popupMenuWillBecomeVisible(e: PopupMenuEvent?) = Unit
                        override fun popupMenuWillBecomeInvisible(e: PopupMenuEvent?) {
                            dismissPopupOwner()
                        }
                        override fun popupMenuCanceled(e: PopupMenuEvent?) {
                            dismissPopupOwner()
                        }
                    })
                }

                fun styledItem(label: String, textColor: Color = fg, action: () -> Unit): JMenuItem =
                    JMenuItem(label).apply {
                        font = arabicFont
                        foreground = textColor
                        background = bg
                        isOpaque = true
                        componentOrientation = ComponentOrientation.RIGHT_TO_LEFT
                        horizontalAlignment = SwingConstants.RIGHT
                        border = BorderFactory.createEmptyBorder(7, 16, 7, 16)
                        addMouseListener(object : MouseAdapter() {
                            override fun mouseEntered(e: MouseEvent?) { background = hoverBg }
                            override fun mouseExited(e: MouseEvent?) { background = bg }
                        })
                        addActionListener {
                            dismissPopupOwner()
                            dispatchSafe(action)
                        }
                    }

                menu.add(styledItem("فتح فاليث") { onShowWindow() })
                menu.add(styledItem("ملاحظة سريعة") { onQuickNote() })
                menu.add(styledItem("قفل الخزنة") { onLockNow() })
                menu.add(
                    JSeparator().apply {
                        foreground = borderCol
                        background = bg
                    },
                )
                menu.add(styledItem("إغلاق نهائي", textColor = dangerFg) { onExitApp() })

                val pref = menu.preferredSize
                val ge = GraphicsEnvironment.getLocalGraphicsEnvironment()
                val targetConfig = ge.screenDevices
                    .mapNotNull { runCatching { it.defaultConfiguration }.getOrNull() }
                    .firstOrNull { it.bounds.contains(screenX, screenY) }
                    ?: ge.defaultScreenDevice.defaultConfiguration
                val bounds = targetConfig.bounds
                val insets = runCatching { java.awt.Toolkit.getDefaultToolkit().getScreenInsets(targetConfig) }.getOrNull()
                val minX = bounds.x + (insets?.left ?: 0) + 6
                val maxX = (bounds.x + bounds.width - (insets?.right ?: 0) - pref.width - 6).coerceAtLeast(minX)
                val minY = bounds.y + (insets?.top ?: 0) + 6
                val maxY = (bounds.y + bounds.height - (insets?.bottom ?: 0) - pref.height - 6).coerceAtLeast(minY)
                val x = (screenX - pref.width).coerceIn(minX, maxX)
                val aboveY = screenY - pref.height - 8
                val y = if (aboveY >= minY) aboveY.coerceIn(minY, maxY) else (screenY + 8).coerceIn(minY, maxY)
                owner.setLocation(x, y)
                owner.isVisible = true
                menu.show(owner, 0, 0)
            }
        }
    }

    private fun dismissPopupOwner() {
        val current = synchronized(lock) {
            val d = popupOwner
            popupOwner = null
            d
        }
        current?.let { d ->
            runCatching {
                d.isVisible = false
                d.dispose()
            }
        }
    }

    private fun resolveUnicodeArabicFont(): Font {
        val bundled = bundledArabicTrayFont
        if (DesktopPlatform.isLinux && bundled != null) return bundled
        val preferred = listOf("Segoe UI", "Tahoma", "Noto Sans Arabic", "DejaVu Sans", "Arial", Font.SANS_SERIF)
        val available = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().availableFontFamilyNames.toSet()
        }.getOrDefault(emptySet())
        val chosen = preferred.firstOrNull { it in available }
        return when {
            chosen != null -> Font(chosen, Font.PLAIN, 13)
            bundled != null -> bundled
            else -> Font(Font.SANS_SERIF, Font.PLAIN, 13)
        }
    }

    fun showNotification(title: String, message: String) {
        val safeTitle = title.ifBlank { "VÆLITH" }
        val safeMessage = message.ifBlank { "تذكير فاليث" }
        if (DesktopPlatform.isLinux && LinuxNotifier.send(safeTitle, safeMessage)) {
            return
        }
        val icon = synchronized(lock) { trayIcon } ?: return
        val action = Runnable {
            runCatching {
                icon.displayMessage(safeTitle, safeMessage, TrayIcon.MessageType.INFO)
            }
        }
        if (EventQueue.isDispatchThread()) {
            action.run()
        } else {
            runCatching { EventQueue.invokeLater(action) }
        }
    }

    override fun close() {
        dismissPopupOwner()
        val iconToRemove = synchronized(lock) {
            closed = true
            val current = trayIcon
            trayIcon = null
            current
        } ?: return

        runCatching {
            if (!GraphicsEnvironment.isHeadless() && SystemTray.isSupported()) {
                SystemTray.getSystemTray().remove(iconToRemove)
            }
        }
    }

    private fun dispatchSafe(callback: () -> Unit) {
        runCatching { callback() }
    }

    internal companion object {
        private val bundledArabicTrayFont: Font? by lazy {
            runCatching {
                val stream = WindowsTrayAndToast::class.java.classLoader
                    ?.getResourceAsStream("fonts/ibm_plex_sans_arabic_regular.ttf")
                stream?.use { Font.createFont(Font.TRUETYPE_FONT, it).deriveFont(Font.PLAIN, 13f) }
            }.getOrNull()
        }

        fun renderVaelithEmblem(size: Int = 64): BufferedImage {
            val clamped = size.coerceIn(16, 128)
            val image = BufferedImage(clamped, clamped, BufferedImage.TYPE_INT_ARGB)
            val g = image.createGraphics()
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)

                val pad = clamped * 0.06f
                val boxSize = clamped - pad * 2f
                val arc = clamped * 0.28f

                // Deep obsidian-glass rounded emblem backdrop
                val bgRect = RoundRectangle2D.Float(pad, pad, boxSize, boxSize, arc, arc)
                g.paint = GradientPaint(
                    pad,
                    pad,
                    Color(0x16, 0x13, 0x29),
                    clamped - pad,
                    clamped - pad,
                    Color(0x0B, 0x16, 0x26),
                )
                g.fill(bgRect)

                // Luminous violet-to-cyan rim
                g.paint = GradientPaint(
                    pad,
                    pad,
                    Color(0xA7, 0x8B, 0xFA),
                    clamped - pad,
                    clamped - pad,
                    Color(0x38, 0xBD, 0xF8),
                )
                g.stroke = BasicStroke((clamped * 0.06f).coerceAtLeast(1.2f))
                g.draw(bgRect)

                // Crisp geometric "V" VÆLITH glyph
                val vPath = Path2D.Float().apply {
                    moveTo(clamped * 0.26f, clamped * 0.28f)
                    lineTo(clamped * 0.50f, clamped * 0.74f)
                    lineTo(clamped * 0.74f, clamped * 0.28f)
                }
                g.paint = GradientPaint(
                    clamped * 0.26f,
                    clamped * 0.28f,
                    Color(0xF8, 0xFA, 0xFC),
                    clamped * 0.74f,
                    clamped * 0.74f,
                    Color(0x7D, 0xD3, 0xFC),
                )
                g.stroke = BasicStroke(
                    (clamped * 0.11f).coerceAtLeast(2.0f),
                    BasicStroke.CAP_ROUND,
                    BasicStroke.JOIN_ROUND,
                )
                g.draw(vPath)
            } finally {
                g.dispose()
            }
            return image
        }
    }
}
