package com.moryjin.vaelith.desktop.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinuxLaunchArgsTest {

    @Test
    fun extractImportableFilePathsFromArgs_decodesPercentEncodedArabicFileUris() {
        val uriArg = "file:///home/mori/%D9%83%D8%AA%D8%A7%D8%A8%20%D9%81%D8%A7%D9%84%D9%8A%D8%AB.pdf"
        val extracted = extractImportableFilePathsFromArgs(listOf(uriArg))
        assertEquals(1, extracted.size)
        assertEquals("كتاب فاليث.pdf", extracted.first().fileName.toString())
        assertTrue(extracted.first().toString().replace('\\', '/').endsWith("/home/mori/كتاب فاليث.pdf"))
    }

    @Test
    fun extractVaelithPackageAndMoriArgs_decodeFileUrisAndKeepPlainPathsWithPercent() {
        val pkgUri = "file:///home/mori/%D9%85%D9%84%D8%A7%D8%AD%D8%B8%D8%A9.vaelith"
        val moriUri = "file:///home/mori/%D9%86%D8%B3%D8%AE%D8%A9%20%D8%A7%D8%AD%D8%AA%D9%8A%D8%A7%D8%B7%D9%8A%D8%A9.mori"
        val plainPercent = "/home/mori/report 100%.pdf"

        val pkg = extractVaelithPackagePathFromArgs(listOf("--minimized", pkgUri))
        assertNotNull(pkg)
        assertEquals("ملاحظة.vaelith", pkg!!.fileName.toString())

        val mori = extractMoriPathFromArgs(listOf(moriUri))
        assertNotNull(mori)
        assertEquals("نسخة احتياطية.mori", mori!!.fileName.toString())

        val imported = extractImportableFilePathsFromArgs(listOf(plainPercent))
        assertEquals(1, imported.size)
        assertEquals("report 100%.pdf", imported.first().fileName.toString())

        val normalized = normalizeCliFileArgToPath("file://localhost/home/mori/%D9%85%D9%84%D9%81.md")
        assertNotNull(normalized)
        assertEquals("ملف.md", normalized!!.fileName.toString())
    }
}
