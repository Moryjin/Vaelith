package com.moryjin.moriyumi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Stage 3P (P3-04, P3-05, P3-06) regression guard:
 * - Manifest hardening: allowBackup=false, dataExtractionRules, fullBackupContent,
 *   usesCleartextTraffic=false, explicit android:exported on all components, zero INTERNET.
 * - Every PendingIntent.get* call uses FLAG_IMMUTABLE.
 * - FileProvider paths confined strictly to cacheDir/exports/ (PDF & quote cards allowed;
 *   traversal, sibling prefix, root cache, and files/databases rejected).
 * - ACTION_SEND & note-open Intents validated via IntentInputValidator.
 */
class Stage3pManifestIntentFileProviderTest {

    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return dir
    }

    private fun extractBalancedCall(text: String, openParenIdx: Int): String {
        var depth = 0
        var i = openParenIdx
        while (i < text.length) {
            when (text[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0) return text.substring(openParenIdx, i + 1)
                }
            }
            i++
        }
        return text.substring(openParenIdx)
    }

    @Test
    fun manifestDeclaresBackupExclusionCleartextFalseAndZeroInternet() {
        val root = repoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertFalse("Manifest must never request INTERNET", manifest.contains("android.permission.INTERNET"))
        assertTrue("allowBackup must be false", manifest.contains("""android:allowBackup="false""""))
        assertTrue(
            "dataExtractionRules must be declared",
            manifest.contains("""android:dataExtractionRules="@xml/data_extraction_rules""""),
        )
        assertTrue(
            "fullBackupContent must be declared",
            manifest.contains("""android:fullBackupContent="@xml/backup_rules""""),
        )
        assertTrue(
            "usesCleartextTraffic must be false",
            manifest.contains("""android:usesCleartextTraffic="false""""),
        )

        val extractionFile = File(root, "app/src/main/res/xml/data_extraction_rules.xml")
        val backupFile = File(root, "app/src/main/res/xml/backup_rules.xml")
        assertTrue("data_extraction_rules.xml must exist", extractionFile.exists())
        assertTrue("backup_rules.xml must exist", backupFile.exists())

        val extractionXml = extractionFile.readText()
        assertTrue(extractionXml.contains("<cloud-backup>"))
        assertTrue(extractionXml.contains("<device-transfer>"))
        assertTrue(extractionXml.contains("""<exclude domain="root""""))
        assertTrue(extractionXml.contains("""<exclude domain="database""""))
        assertTrue(extractionXml.contains("""<exclude domain="sharedpref""""))
        assertTrue(extractionXml.contains("""<exclude domain="file""""))
    }

    @Test
    fun everyManifestComponentHasExplicitExportedAndPendingIntentsAreImmutable() {
        val root = repoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        val componentTagRegex = Regex("""<(activity|activity-alias|service|receiver|provider)\b[^>]*>""", RegexOption.DOT_MATCHES_ALL)
        val matches = componentTagRegex.findAll(manifest).toList()
        assertTrue("Expected manifest components", matches.isNotEmpty())
        matches.forEach { m ->
            val tag = m.value
            assertTrue("Component missing explicit android:exported:\n$tag", tag.contains("android:exported="))
        }

        val pendingStartRegex = Regex("""PendingIntent\.get(?:Activity|Broadcast|Service|ForegroundService)\s*\(""")
        var totalPendingChecked = 0
        File(root, "app/src/main").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                pendingStartRegex.findAll(text).forEach { match ->
                    totalPendingChecked++
                    val openIdx = match.range.last
                    val callArgs = extractBalancedCall(text, openIdx)
                    assertTrue(
                        "PendingIntent in ${file.name} missing FLAG_IMMUTABLE:\n$callArgs",
                        callArgs.contains("FLAG_IMMUTABLE"),
                    )
                }
            }
        assertTrue("Expected at least 10 PendingIntent calls audited, saw $totalPendingChecked", totalPendingChecked >= 10)
    }

    @Test
    fun fileProviderPathsAndCanonicalConfinementRejectExternalPaths() {
        val root = repoRoot()
        val xml = File(root, "app/src/main/res/xml/moriyumi_file_paths.xml").readText()
        assertTrue(xml.contains("""<cache-path name="exports" path="exports/" />"""))
        assertFalse("Never expose root-path", xml.contains("root-path"))
        assertFalse("Never expose external-path", xml.contains("external-path"))
        assertFalse("Never expose files-path", xml.contains("files-path"))
        assertFalse("Never expose external-files-path", xml.contains("external-files-path"))
        assertFalse("Never expose cache root", xml.contains("""path=".""") || xml.contains("""path="/"""") || xml.contains("""path="""""))

        val sandbox = Files.createTempDirectory("vaelith_fp_test").toFile()
        try {
            val cacheDir = File(sandbox, "cache").apply { mkdirs() }
            val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
            val pdfFile = File(exportsDir, "annotated_doc.pdf").apply { writeText("pdf") }
            val quoteCard = File(exportsDir, "quote_card.png").apply { writeText("png") }
            val cacheRootFile = File(cacheDir, "leaked.txt").apply { writeText("nope") }
            val siblingEvilDir = File(cacheDir, "exports_evil").apply { mkdirs() }
            val siblingEvilFile = File(siblingEvilDir, "stolen.png").apply { writeText("nope") }
            val traversalFile = File(exportsDir, "../leaked.txt")
            val dbFile = File(sandbox, "databases/moriyumi_db").apply { parentFile?.mkdirs(); writeText("db") }

            assertTrue("PDF inside cache/exports/ must be allowed", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, pdfFile))
            assertTrue("Quote card inside cache/exports/ must be allowed", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, quoteCard))
            assertFalse("Cache root file must be rejected", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, cacheRootFile))
            assertFalse("Sibling prefix exports_evil/ must be rejected", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, siblingEvilFile))
            assertFalse("Parent traversal ../ must be rejected", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, traversalFile))
            assertFalse("Database path must be rejected", IntentInputValidator.isFileConfinedToExportsDir(cacheDir, dbFile))
        } finally {
            sandbox.deleteRecursively()
        }
    }

    @Test
    fun intentInputValidatorRejectsOversizedSpoofedAndSelfUris() {
        val main = File(repoRoot(), "app/src/main/kotlin/com/moryjin/moriyumi/MainActivity.kt").readText()
        assertTrue(main.contains("IntentInputValidator"))

        // Text validation
        val okText = IntentInputValidator.validateSharedText("text/plain", "Hello\u0000Vaelith", "A".repeat(700))
        assertTrue(okText.isSuccess)
        assertEquals("HelloVaelith", okText.getOrThrow().first)
        assertEquals(IntentInputValidator.MAX_SHARED_SUBJECT_CHARS, okText.getOrThrow().second?.length)

        val hugeText = IntentInputValidator.validateSharedText(
            "text/plain",
            "x".repeat(IntentInputValidator.MAX_SHARED_TEXT_CHARS + 1),
            null,
        )
        assertTrue("Oversized EXTRA_TEXT must be rejected", hugeText.isFailure)
        assertTrue(
            "Non-text MIME must be rejected",
            IntentInputValidator.validateSharedText("application/octet-stream", "hi", null).isFailure,
        )

        // Image URI validation
        assertTrue(
            "Valid external content:// image URI must pass",
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "content",
                authority = "com.android.providers.media.documents",
                appPackageName = "com.moryjin.moriyumi",
                resolvedMime = "image/png",
            ).isSuccess,
        )
        assertTrue(
            "file:// URI must be rejected",
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "file",
                authority = "",
                appPackageName = "com.moryjin.moriyumi",
                resolvedMime = "image/png",
            ).isFailure,
        )
        assertTrue(
            "Self FileProvider URI must be rejected",
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "content",
                authority = "com.moryjin.moriyumi.fileprovider",
                appPackageName = "com.moryjin.moriyumi",
                resolvedMime = "image/png",
            ).isFailure,
        )
        assertTrue(
            "Spoofed MIME where ContentResolver reports non-image must be rejected",
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "content",
                authority = "com.evil.app.provider",
                appPackageName = "com.moryjin.moriyumi",
                resolvedMime = "application/x-sqlite3",
            ).isFailure,
        )

        // Note ID validation
        assertNotNull(IntentInputValidator.validateNoteId("note-uuid_123:45"))
        assertNull(IntentInputValidator.validateNoteId("../databases/moriyumi_db"))
        assertNull(IntentInputValidator.validateNoteId("id; DROP TABLE notes"))
        assertNull(IntentInputValidator.validateNoteId("a".repeat(200)))
    }

    @Test
    fun openWithDocumentIntentsAndValidatorEnforceStrictContentSchemeAndAllowlist() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml").readText()
        assertTrue("Manifest must declare ACTION_VIEW for Open With", manifest.contains("android.intent.action.VIEW"))
        assertTrue("Manifest must declare content scheme for VIEW", manifest.contains("""android:scheme="content""""))
        assertTrue("Manifest must declare application/pdf", manifest.contains("""android:mimeType="application/pdf""""))
        assertTrue(
            "Manifest must declare docx MIME",
            manifest.contains("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
        )
        assertTrue("Manifest must declare text/markdown", manifest.contains("""android:mimeType="text/markdown""""))
        assertFalse("Manifest must never claim http URLs", manifest.contains("""android:scheme="http""""))
        assertFalse("Manifest must never claim https URLs", manifest.contains("""android:scheme="https""""))

        val pkg = "com.moryjin.moriyumi"
        assertEquals(
            IntentInputValidator.ExternalDocumentKind.PDF,
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "application/pdf",
                scheme = "content",
                authority = "com.mi.android.globalFileexplorer.myprovider",
                appPackageName = pkg,
                resolvedMime = "application/pdf",
            ).getOrThrow(),
        )
        assertEquals(
            IntentInputValidator.ExternalDocumentKind.DOCX,
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                scheme = "content",
                authority = "com.android.providers.downloads.documents",
                appPackageName = pkg,
                resolvedMime = "application/octet-stream",
            ).getOrThrow(),
        )
        assertEquals(
            IntentInputValidator.ExternalDocumentKind.TEXT_OR_MARKDOWN,
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "text/markdown",
                scheme = "content",
                authority = "com.android.externalstorage.documents",
                appPackageName = pkg,
                resolvedMime = null,
            ).getOrThrow(),
        )
        assertTrue(
            "file:// document URI must be rejected",
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "application/pdf",
                scheme = "file",
                authority = "",
                appPackageName = pkg,
                resolvedMime = "application/pdf",
            ).isFailure,
        )
        assertTrue(
            "Self FileProvider document URI must be rejected",
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "application/pdf",
                scheme = "content",
                authority = "$pkg.fileprovider",
                appPackageName = pkg,
                resolvedMime = "application/pdf",
            ).isFailure,
        )
        assertTrue(
            "Spoofed SQLite MIME must be rejected even if declared as PDF",
            IntentInputValidator.validateExternalDocumentUri(
                declaredMime = "application/pdf",
                scheme = "content",
                authority = "com.evil.provider",
                appPackageName = pkg,
                resolvedMime = "application/x-sqlite3",
            ).isFailure,
        )
    }

    @Test
    fun and02_externalDocumentImportIsDetachedFromSelfCancellingLaunchedEffectKeys() {
        val main = File(repoRoot(), "app/src/main/kotlin/com/moryjin/moriyumi/MainActivity.kt").readText()
        val vm = File(repoRoot(), "app/src/main/kotlin/com/moryjin/moriyumi/MoriyumiViewModel.kt").readText()

        assertTrue(
            "MainActivity ACTION_VIEW must enqueue external document imports onto ViewModel's viewModelScope queue",
            main.contains("vm.enqueueExternalDocumentImport(docUri)"),
        )
        assertTrue(
            "MoriyumiShell must collect externalDocImportEvents in a stable LaunchedEffect(vm)",
            main.contains("LaunchedEffect(vm)") && main.contains("vm.externalDocImportEvents.collect"),
        )
        assertFalse(
            "Old self-cancelling pendingExternalDocImportTrigger LaunchedEffect must not exist",
            main.contains("LaunchedEffect(pendingExternalDocImportTrigger)"),
        )
        assertTrue(
            "MoriyumiViewModel must isolate external document imports with ExternalImportSessionCoordinator and lock/decoy invalidation",
            vm.contains("externalImportCoordinator") &&
                vm.contains("fun enqueueExternalDocumentImport") &&
                vm.contains("onVaultSessionInvalidated"),
        )
    }
}
