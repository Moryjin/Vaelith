package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VaelithBrandContractTest {

    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return dir
    }

    @Test
    fun brandConstantsMatchVaelith120NeonIdentity() {
        assertEquals("VÆLITH", MoriyumiReleaseInfo.BRAND_NAME)
        assertEquals("Vaelith", MoriyumiReleaseInfo.BRAND_ASCII)
        assertEquals("فاليث", MoriyumiReleaseInfo.BRAND_AR)
        assertEquals("Beyond the Ordinary.", MoriyumiReleaseInfo.TAGLINE_EN)
        assertEquals("Moriyumi", MoriyumiReleaseInfo.LEGACY_NAME)
        assertEquals("1.2.0", MoriyumiReleaseInfo.VERSION_NAME)
        assertEquals("نيون", MoriyumiReleaseInfo.CODENAME_AR)
        assertEquals("Neon", MoriyumiReleaseInfo.CODENAME_EN)
        assertTrue("Barnes must be listed in Idea Contributors", "بارنيس" in MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR)
        assertTrue("Ali Al-Saadawi must be listed in Idea Contributors", "علي السعداوي" in MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR)
        assertTrue("Hassan Al-Wahishi must be listed in Idea Contributors", "حسن الوحيشي" in MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR)
        assertTrue("Sufyan Aknir must be listed in Idea Contributors", "سفيان اكنير" in MoriyumiReleaseInfo.IDEA_CONTRIBUTORS_AR)
        assertTrue(
            "versionCode must strictly exceed v1.1.0 (80002) for in-place upgrades",
            MoriyumiReleaseInfo.VERSION_CODE > 80002,
        )
    }

    @Test
    fun legacyThemeModeEnumNamesRemainStableForUpgrades() {
        val names = MoriyumiThemeMode.entries.map { it.name }.toSet()
        assertTrue("MORI_GLASS" in names)
        assertTrue("DARK" in names)
        assertTrue("OBSIDIAN_VIOLET" in names)
        assertTrue("LIGHT" in names)
        assertTrue("AMOLED" in names)
    }

    @Test
    fun zeroLegacyArabicBrandNameInUserFacingAndroidSources() {
        val root = repoRoot()
        val offenders = mutableListOf<String>()
        listOf(
            "app/src/main",
            "core/ui/src/main",
            "core/data/src/main",
            "core/model/src/main",
        ).map { File(root, it) }
            .filter { it.exists() }
            .forEach { src ->
                src.walkTopDown()
                    .filter { it.isFile && (it.extension == "kt" || it.extension == "xml") }
                    .forEach { file ->
                        val lines = file.readLines()
                        lines.forEachIndexed { idx, line ->
                            // Allow explicit historical attribution line if mentioning "سابقاً"
                            if (line.contains("موريومي") && !line.contains("سابق")) {
                                offenders += "${file.relativeTo(root).path}:${idx + 1}"
                            }
                        }
                    }
            }
        assertTrue(
            "Legacy Arabic brand name 'موريومي' must be replaced with 'فاليث' in user-facing sources: $offenders",
            offenders.isEmpty(),
        )
    }

    @Test
    fun noInternalDeveloperJargonInUserFacingUiText() {
        val root = repoRoot()
        val forbiddenTokens = listOf(
            "AES-256-GCM",
            "Android Keystore",
            "PBKDF2",
            "Liquid Glass",
            "Syncthing",
            "(Build ",
            "v6 «ريماي»",
            "v6 ريماي",
            "1.2 NEON",
            "1.2 نيون",
            "أوضاع العمل الأربعة",
            "النوتش التفاعلي",
            "VQ1",
            "Apache PDFBox",
            "Skia GPU",
        )
        val uiDirs = listOf(
            File(root, "app/src/main/kotlin/com/moryjin/moriyumi/ui"),
            File(root, "desktop/src/main/kotlin/com/moryjin/vaelith/desktop/ui"),
            File(root, "core/ui/src/main/res"),
        )
        val xmlExtraForbidden = listOf("PBKDF2", "Flexcil", "Jnotes", "Mori Glass", "موري غلاس")
        val leaks = mutableListOf<String>()
        uiDirs.filter { it.exists() }.forEach { uiDir ->
            uiDir.walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.name == "strings.xml") }
                .forEach { file ->
                    val tokens = if (file.name == "strings.xml") forbiddenTokens + xmlExtraForbidden else forbiddenTokens
                    file.readLines().forEachIndexed { idx, line ->
                        val trimmed = line.trim()
                        if (!trimmed.startsWith("//") && !trimmed.startsWith("*")) {
                            tokens.forEach { token ->
                                if (line.contains(token)) {
                                    leaks += "${file.relativeTo(root).path}:${idx + 1} ($token)"
                                }
                            }
                        }
                    }
                }
        }
        assertTrue(
            "Internal developer jargon must not appear in user-facing UI: $leaks",
            leaks.isEmpty(),
        )
    }
}
