package com.moryjin.vaelith.desktop.packaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class InstallerScriptContractTest {

    private fun repoRoot(): Path {
        val cwd = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()
        return if (Files.isDirectory(cwd.resolve("desktop"))) cwd else cwd.parent
    }

    @Test
    fun brandNewInnoSetupScriptMeetsVaelithContractAndRemovesLegacyDesktopWindows() {
        val root = repoRoot()
        val issPath = root.resolve("desktop/packaging/windows/vaelith-setup.iss")
        assertTrue("Brand-new Inno Setup script must exist at $issPath", Files.isRegularFile(issPath))

        val script = Files.readString(issPath, Charsets.UTF_8)
        assertTrue("Must brand app as Vaelith / VÆLITH", script.contains("Vaelith") && script.contains("VÆLITH"))
        assertTrue("Must target Vaelith.exe binary", script.contains("Vaelith.exe"))
        assertTrue("Must register .mori file association in HKCU", script.contains(".mori") && script.contains("Vaelith.EncryptedVault"))
        assertTrue("Must register .vaelith note package association in HKCU", script.contains(".vaelith") && script.contains("Vaelith.NotePackage"))
        assertTrue("Must bump version to 1.2.0 Neon", script.contains("1.2.0") && script.contains("Neon"))
        assertTrue("Must support Arabic language", script.contains("Arabic") || script.contains("arabic"))
        assertTrue("Must allow user/admin install dialog", script.contains("PrivilegesRequiredOverridesAllowed=dialog"))
        assertTrue("Must detect and clean up legacy Moriyumi v6 installation", script.contains("Moriyumi") && script.contains("Uninstall\\Moriyumi"))
        assertFalse("Must never reference WebView2", script.contains("WebView2", ignoreCase = true))
        assertFalse("Must never launch Moriyumi.exe as target binary", script.contains("AppExeName \"Moriyumi.exe\""))

        // Clean slate enforcement: legacy C#/WebView2 desktop-windows/ folder must be completely gone
        val legacyDir = root.resolve("desktop-windows")
        assertFalse("Legacy desktop-windows/ directory must be deleted completely", Files.exists(legacyDir))
    }

    @Test
    fun windowsBuildScriptAndPortableReadmeExistAndAreClean() {
        val root = repoRoot()
        val ps1 = root.resolve("desktop/packaging/windows/build-windows-dist.ps1")
        val readme = root.resolve("desktop/packaging/windows/README-Portable.txt")
        val ico = root.resolve("desktop/packaging/windows/vaelith.ico")
        assertTrue("build-windows-dist.ps1 must exist", Files.isRegularFile(ps1))
        assertTrue("README-Portable.txt must exist", Files.isRegularFile(readme))
        assertTrue("vaelith.ico must exist", Files.isRegularFile(ico) && Files.size(ico) > 256L)

        val psText = Files.readString(ps1, Charsets.UTF_8)
        assertTrue("Build script must invoke createDistributable", psText.contains("createDistributable"))
        assertTrue("Build script must create portable.flag", psText.contains("portable.flag"))
        assertTrue("Build script must output SHA256SUMS.txt", psText.contains("SHA256SUMS.txt"))
        assertFalse("Build script must have zero dotnet references", psText.contains("dotnet", ignoreCase = true))
    }
}
