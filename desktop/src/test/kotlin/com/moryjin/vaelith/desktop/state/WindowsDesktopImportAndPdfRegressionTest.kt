package com.moryjin.vaelith.desktop.state

import com.moryjin.moriyumi.core.data.MoriyumiDocxEngine
import com.moryjin.moriyumi.core.model.InkNotebook
import com.moryjin.moriyumi.core.model.PaperTemplate
import com.moryjin.vaelith.desktop.app.extractImportableFilePathsFromArgs
import com.moryjin.vaelith.desktop.media.DesktopPdfEngine
import com.moryjin.vaelith.desktop.storage.DesktopMarkdownMirrorService
import com.moryjin.vaelith.desktop.storage.DesktopVaultRepository
import com.moryjin.vaelith.desktop.storage.VaelithBackupService
import com.moryjin.vaelith.desktop.storage.VaelithDesktopDatabase
import com.moryjin.vaelith.desktop.storage.VaultKeyManager
import com.moryjin.vaelith.desktop.storage.VaultStorageMode
import com.moryjin.vaelith.desktop.win32.WindowsCommandLine
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path

class WindowsDesktopImportAndPdfRegressionTest {

    private fun withController(block: suspend (DesktopVaultController, Path) -> Unit) = runBlocking {
        val dir = Files.createTempDirectory("vaelith-win-import-test")
        val db = VaelithDesktopDatabase(dir.resolve("vaelith.db"), "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
        val secretKey = ByteArray(32) { (it + 7).toByte() }
        val repo = DesktopVaultRepository(dir, db, secretKey)
        val keyManager = VaultKeyManager(dir, VaultStorageMode.PORTABLE)
        val backup = VaelithBackupService(repo, keyManager)
        val mirror = DesktopMarkdownMirrorService(repo)
        val tabs = TabsCoordinator()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val controller = DesktopVaultController(
            repo = repo,
            backupService = backup,
            mirrorService = mirror,
            tabs = tabs,
            storageMode = VaultStorageMode.PORTABLE,
            scope = scope,
            searchDebounceMs = 0L,
            autoSaveDebounceMs = 50L,
        )
        try {
            block(controller, dir)
        } finally {
            controller.close()
            scope.cancel()
            repo.close()
            runCatching { dir.toFile().deleteRecursively() }
        }
    }

    @Test
    fun droppingOrImportingPdfOpensPdfViewerAndRendersImageBitmap() = withController { controller, dir ->
        val samplePdf = dir.resolve("دليل فاليث.pdf")
        DesktopPdfEngine.exportInkNotebookToPdf(
            notebook = InkNotebook(id = "nb-test", title = "اختبار", paperTemplate = PaperTemplate.RULED),
            sourcePdf = null,
            outputPdf = samplePdf,
        )
        // Verify full PDFBox -> ARGB -> Compose ImageBitmap rendering path
        val bitmap = DesktopPdfEngine.renderPageToImageBitmap(samplePdf, pageIndex = 0, dpi = 120f)
        assertTrue(bitmap.width > 100 && bitmap.height > 100)

        // Verify dropping a PDF opens DesktopStudio.PDF_VIEWER and sets activePdf
        controller.importDroppedFiles(listOf(samplePdf))
        val activePdf = controller.activePdf.value
        assertNotNull("Expected activePdf to be populated after PDF drop", activePdf)
        assertEquals(1, activePdf!!.pageCount)
        assertTrue(Files.isRegularFile(activePdf.path))
        val activeTab = controller.tabs.state.value.activeTab as? WorkspaceTab.StudioTab
        assertEquals(DesktopStudio.PDF_VIEWER, activeTab?.studio)
    }

    @Test
    fun droppingOrImportingDocxAndMultiEncodingMarkdownCreatesAndOpensNotes() = withController { controller, dir ->
        // 1. Real Arabic DOCX file
        val docxPath = dir.resolve("مستند تجريبي.docx")
        Files.newOutputStream(docxPath).use { out ->
            MoriyumiDocxEngine.exportDocx("فصل الافتتاح", "مرحبا من مستند وورد العربي\n\nفقرة ثانية للاختبار", out)
        }
        controller.importDroppedFiles(listOf(docxPath))
        val docxNote = controller.activeEditor.value?.note
        assertNotNull(docxNote)
        assertTrue(docxNote!!.content.contains("مرحبا من مستند وورد العربي"))

        // 2. UTF-8 BOM Markdown file
        val utf8BomMd = dir.resolve("ملاحظة_utf8.md")
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "# عنوان ماركداون\nمحتوى عربي".toByteArray(Charsets.UTF_8)
        Files.write(utf8BomMd, bomBytes)
        controller.importDroppedFiles(listOf(utf8BomMd))
        assertTrue(controller.activeEditor.value!!.note.content.startsWith("# عنوان ماركداون"))

        // 3. UTF-16LE (Windows Notepad) Markdown file
        val utf16Md = dir.resolve("ملاحظة_utf16.md")
        val utf16Bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "نص من المفكرة بترميز UTF-16".toByteArray(Charsets.UTF_16LE)
        Files.write(utf16Md, utf16Bytes)
        controller.importDroppedFiles(listOf(utf16Md))
        assertTrue(controller.activeEditor.value!!.note.content.contains("UTF-16"))

        // 4. Windows-1256 (Arabic ANSI) Markdown file
        val cp1256Md = dir.resolve("ملاحظة_ansi.txt")
        val cp1256 = runCatching { Charset.forName("windows-1256") }.getOrNull()
        if (cp1256 != null) {
            Files.write(cp1256Md, "تجربة ترميز ويندوز العربي".toByteArray(cp1256))
            controller.importDroppedFiles(listOf(cp1256Md))
            assertTrue(controller.activeEditor.value!!.note.content.contains("تجربة ترميز ويندوز العربي"))
        }
    }

    @Test
    fun win32FilterStringAndCliFileArgsAreWellFormed() {
        val filter = WindowsFileDialogs.buildWin32FilterString(listOf("pdf", "docx", "md", "txt"))
        assertTrue(filter.endsWith("\u0000\u0000"))
        assertTrue(filter.contains("*.pdf"))
        assertTrue(filter.contains("*.docx"))
        assertTrue(filter.contains("*.md"))

        val sep = java.io.File.separator
        val docsRoot = if (sep == "\\") "C:\\Docs" else "/tmp/Docs"
        val extracted = extractImportableFilePathsFromArgs(
            listOf(
                "--minimized",
                "\"$docsRoot${sep}استبيان سابقة سير العمل.pdf\"",
                "$docsRoot${sep}فصل.docx",
                "$docsRoot${sep}ملاحظات.md",
                "$docsRoot${sep}vault.mori",
            ),
        )
        assertEquals(3, extracted.size)
        assertTrue(extracted.any { it.fileName.toString() == "استبيان سابقة سير العمل.pdf" })
        assertTrue(extracted.any { it.fileName.toString() == "فصل.docx" })
        assertTrue(extracted.any { it.fileName.toString() == "ملاحظات.md" })

        // Verify Win32 OPENFILENAMEW struct size (152 bytes on x64 Windows) and GetCommandLineW extraction
        val ofnSize = WindowsFileDialogs.OPENFILENAMEW().size()
        assertTrue("Unexpected OPENFILENAMEW struct size: $ofnSize", ofnSize == 152 || ofnSize == 88)
        val appArgs = WindowsCommandLine.extractAppArgs(
            rawWin32Argv = listOf("C:\\Program Files\\Vaelith\\Vaelith.exe", "C:\\Users\\mori\\Desktop\\استبيان سابقة سير العمل.pdf"),
            fallbackArgs = listOf("C:\\Users\\mori\\Desktop\\???????.pdf"),
            mainClassName = "com.moryjin.vaelith.desktop.app.MainKt",
        )
        assertEquals(listOf("C:\\Users\\mori\\Desktop\\استبيان سابقة سير العمل.pdf"), appArgs)
        if (System.getProperty("os.name", "").lowercase().contains("win")) {
            val liveArgv = WindowsCommandLine.readRawWin32Argv()
            assertNotNull("Expected live Win32 GetCommandLineW/CommandLineToArgvW to succeed", liveArgv)
            assertTrue("Expected live argv to contain executable path", liveArgv!!.isNotEmpty())
        }
    }
}
