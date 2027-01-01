package com.moryjin.vaelith.desktop.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path

class LinuxDesktopIntegrationsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun zenityAndKdialogArgBuilders_supportArabicTitlesAndFiltersWithoutShell() {
        val dir = tempFolder.newFolder("arabic-docs").toPath()
        val zOpen = LinuxFileDialogs.buildZenityOpenArgs("اختر ملف PDF", listOf("pdf", "docx"), dir)
        assertEquals("zenity", zOpen.first())
        assertTrue(zOpen.contains("--file-selection"))
        assertTrue(zOpen.any { it == "--title=اختر ملف PDF" })
        assertTrue(zOpen.any { it.startsWith("--file-filter=") && it.contains("*.pdf") && it.contains("*.docx") })

        val zSave = LinuxFileDialogs.buildZenitySaveArgs("حفظ الكتاب", "كتابي.pdf", listOf("pdf"), dir)
        assertTrue(zSave.contains("--save"))
        assertTrue(zSave.contains("--confirm-overwrite"))
        assertTrue(zSave.any { it.startsWith("--filename=") && it.endsWith("كتابي.pdf") })

        val zDir = LinuxFileDialogs.buildZenityDirectoryArgs("اختر مجلد", dir)
        assertTrue(zDir.contains("--directory"))

        val kOpen = LinuxFileDialogs.buildKdialogOpenArgs("اختر ملف", listOf("pdf", "md"), dir)
        assertEquals("kdialog", kOpen.first())
        assertTrue(kOpen.contains("--getopenfilename"))
        assertTrue(kOpen.any { it.contains("*.pdf") && it.contains("*.md") })

        val kSave = LinuxFileDialogs.buildKdialogSaveArgs("حفظ", "note.md", listOf("md"), dir)
        assertTrue(kSave.contains("--getsavefilename"))

        val kDir = LinuxFileDialogs.buildKdialogDirectoryArgs("اختر مجلد", dir)
        assertTrue(kDir.contains("--getexistingdirectory"))
    }

    @Test
    fun linuxAutostart_writesReadsAndDeletesDesktopEntryWithQuotedExec() {
        val autostartDir = tempFolder.newFolder("autostart").toPath()
        val exePath = Path.of("/opt/My Apps/Vaelith-1.2.0-Neon-x86_64.AppImage")

        assertFalse(LinuxAutostartManager.isEnabled(autostartDir))
        assertTrue(LinuxAutostartManager.setEnabled(true, exePath, autostartDir))
        assertTrue(LinuxAutostartManager.isEnabled(autostartDir))

        val entry = autostartDir.resolve("vaelith.desktop")
        val content = Files.readString(entry, Charsets.UTF_8)
        assertTrue(content.contains("Type=Application"))
        assertTrue(content.contains("X-GNOME-Autostart-enabled=true"))
        val expectedExec = exePath.toAbsolutePath().normalize().toString().replace("\\", "\\\\")
        assertTrue(content.contains("Exec=\"$expectedExec\" --minimized"))

        assertTrue(LinuxAutostartManager.setEnabled(false, exePath, autostartDir))
        assertFalse(LinuxAutostartManager.isEnabled(autostartDir))
        assertFalse(Files.exists(entry))
    }

    @Test
    fun linuxAutostart_escapesSpecialExecCharsAndHonorsGnomeDisabledFlag() {
        val autostartDir = tempFolder.newFolder("autostart-special").toPath()
        val weirdPath = Path.of("/opt/my\$apps/100%/Vaelith.AppImage")
        val rendered = LinuxAutostartManager.renderDesktopEntry(weirdPath)
        assertTrue(
            "Rendered Exec must escape $, % properly: $rendered",
            rendered.contains("100%%") && rendered.contains("\\\$apps"),
        )

        val entryFile = autostartDir.resolve(LinuxAutostartManager.DESKTOP_FILE_NAME)
        Files.writeString(
            entryFile,
            "[Desktop Entry]\nType=Application\n# Hidden=true\nExec=\"/usr/bin/vaelith\" --minimized\n",
        )
        assertTrue("Commented # Hidden=true must not disable autostart", LinuxAutostartManager.isEnabled(autostartDir))

        Files.writeString(
            entryFile,
            "[Desktop Entry]\nType=Application\nX-GNOME-Autostart-enabled=false\nExec=\"/usr/bin/vaelith\" --minimized\n",
        )
        assertFalse("X-GNOME-Autostart-enabled=false must report disabled", LinuxAutostartManager.isEnabled(autostartDir))
    }

    @Test
    fun linuxNotifier_usesDoubleDashGuardAgainstTitleInjection() {
        val args = LinuxNotifier.buildNotifySendArgs("-u critical", "رسالة تذكير عربية")
        assertEquals("notify-send", args.first())
        val ddIdx = args.indexOf("--")
        assertTrue("notify-send must separate options with --", ddIdx > 0)
        assertEquals("-u critical", args[ddIdx + 1])
        assertEquals("رسالة تذكير عربية", args[ddIdx + 2])
    }
}
