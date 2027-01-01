package com.moryjin.vaelith.desktop.platform

import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files

class DesktopPlatformTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun resolveVaultLocation_linuxUsesXdgDataHomeByDefault() {
        val root = tempFolder.newFolder("linux-xdg").toPath()
        val home = root.resolve("home")
        val xdg = root.resolve("xdg-data")
        Files.createDirectories(home)

        val withXdg = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.LINUX,
            env = mapOf("XDG_DATA_HOME" to xdg.toString()),
            userHome = home,
            executablePath = root.resolve("opt/vaelith/bin/Vaelith"),
            userDir = root,
        )
        assertEquals(VaultStorageMode.STANDARD, withXdg.mode)
        assertEquals(xdg.resolve("vaelith").toAbsolutePath().normalize(), withXdg.vaultDir)

        val withoutXdg = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.LINUX,
            env = emptyMap(),
            userHome = home,
            executablePath = root.resolve("opt/vaelith/bin/Vaelith"),
            userDir = root,
        )
        assertEquals(VaultStorageMode.STANDARD, withoutXdg.mode)
        assertEquals(home.resolve(".local/share/vaelith").toAbsolutePath().normalize(), withoutXdg.vaultDir)
    }

    @Test
    fun resolveVaultLocation_linuxPreservesLegacyHomeDotVaelithIfDbExists() {
        val root = tempFolder.newFolder("linux-legacy").toPath()
        val home = root.resolve("home")
        val legacyDir = home.resolve(".vaelith")
        Files.createDirectories(legacyDir)
        Files.writeString(legacyDir.resolve("vaelith.db"), "existing-db")

        val resolved = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.LINUX,
            env = emptyMap(),
            userHome = home,
            executablePath = root.resolve("opt/vaelith/bin/Vaelith"),
            userDir = root,
        )
        assertEquals(VaultStorageMode.STANDARD, resolved.mode)
        assertEquals(legacyDir.toAbsolutePath().normalize(), resolved.vaultDir)
    }

    @Test
    fun resolveVaultLocation_appImagePortableFlagResolvedFromAppImageParentNotTmpMount() {
        val root = tempFolder.newFolder("linux-appimage").toPath()
        val appImageDir = root.resolve("apps")
        val tmpMountDir = root.resolve("tmp/.mount_VaelithXYZ/usr/bin")
        Files.createDirectories(appImageDir)
        Files.createDirectories(tmpMountDir)
        Files.writeString(appImageDir.resolve("portable.flag"), "portable")

        val appImagePath = appImageDir.resolve("Vaelith-1.2.0-Neon-x86_64.AppImage")
        val resolved = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.LINUX,
            env = mapOf("APPIMAGE" to appImagePath.toString()),
            userHome = root.resolve("home"),
            executablePath = tmpMountDir.resolve("Vaelith"),
            userDir = root,
        )
        assertEquals(VaultStorageMode.PORTABLE, resolved.mode)
        assertEquals(appImageDir.resolve("VaelithData").toAbsolutePath().normalize(), resolved.vaultDir)
    }

    @Test
    fun resolveVaultLocation_honorsVaelithPortableDirEnvWithoutChangingUserDir() {
        val portableRoot = tempFolder.newFolder("vaelith-portable-tar").toPath()
        Files.writeString(portableRoot.resolve("portable.flag"), "")
        val home = tempFolder.newFolder("home-tar").toPath()
        val randomCwd = tempFolder.newFolder("random-cwd").toPath()

        val resolved = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.LINUX,
            env = mapOf("VAELITH_PORTABLE_DIR" to portableRoot.toString()),
            userHome = home,
            executablePath = portableRoot.resolve("app/bin/vaelith"),
            userDir = randomCwd,
        )
        assertEquals(VaultStorageMode.PORTABLE, resolved.mode)
        assertEquals(portableRoot.resolve("VaelithData").toAbsolutePath().normalize(), resolved.vaultDir)
    }

    @Test
    fun resolveCanonicalExecutablePath_prefersAppImageEnvOverTmpMount() {
        val root = tempFolder.newFolder("exec-appimage").toPath()
        val appImage = root.resolve("Vaelith.AppImage")
        Files.writeString(appImage, "fake-appimage")

        val canonical = DesktopPaths.resolveCanonicalExecutablePath(
            env = mapOf("APPIMAGE" to appImage.toString()),
            processCommand = "/tmp/.mount_Vaelith999/usr/lib/vaelith/bin/Vaelith",
        )
        assertEquals(appImage.toAbsolutePath().normalize(), canonical)
    }

    @Test
    fun resolveVaultLocation_windowsPreservesAppDataBehavior() {
        val root = tempFolder.newFolder("win-appdata").toPath()
        val appData = root.resolve("Roaming")
        val resolved = DesktopPaths.resolveVaultLocation(
            os = DesktopOs.WINDOWS,
            env = mapOf("APPDATA" to appData.toString()),
            userHome = root.resolve("Users/mori"),
            executablePath = root.resolve("ProgramFiles/Vaelith/Vaelith.exe"),
            userDir = root,
        )
        assertEquals(VaultStorageMode.STANDARD, resolved.mode)
        assertEquals(appData.resolve("Vaelith").toAbsolutePath().normalize(), resolved.vaultDir)
    }

    @Test
    fun defaultOsKeyFileName_separatesWindowsAndLinux() {
        assertEquals("vault.key.dpapi", DesktopPlatform.defaultOsKeyFileName(DesktopOs.WINDOWS))
        assertEquals("vault.key.linux", DesktopPlatform.defaultOsKeyFileName(DesktopOs.LINUX))
        assertTrue(DesktopPlatform.currentOs("Linux") == DesktopOs.LINUX)
        assertTrue(DesktopPlatform.currentOs("Windows 11") == DesktopOs.WINDOWS)
    }
}
