package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.data.OfflineQrNoteCodec
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.media.VoiceNoteRecorderPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Dedicated Android Security Contract & Attack-Simulation Test Suite for VÆLITH 1.2.
 * Verifies:
 * 1. AndroidManifest zero-INTERNET, allowBackup=false, usesCleartextTraffic=false, exported=false receivers & FileProvider.
 * 2. FileProvider strict exports/ confinement & canonical path traversal rejection.
 * 3. IntentInputValidator hostile Intent & URI rejection (file://, self-FileProvider, traversal, oversized payloads).
 * 4. NotificationRedactor & WidgetRedactor redaction under App Lock, Secret Notes, and Sealed Time Capsules.
 * 5. VoiceNoteRecorderPlayer audio source confinement strictly inside moriyumi_voice/.
 * 6. OfflineQrNoteCodec oversized payload OOM/DoS guard.
 * 7. Cache cleanup sweeping exports/, pdf_tmp/, and PDFBox*.tmp files.
 */
class VaelithAndroidSecurityAuditTest {

    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        return dir
    }

    @Test
    fun androidManifestAndXmlConfigsEnforceStrictOfflineAndZeroBackupInvariants() {
        val root = repoRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertFalse("Main manifest must NEVER request INTERNET", manifest.contains("android.permission.INTERNET"))
        assertFalse("Main manifest must NEVER request ACCESS_NETWORK_STATE", manifest.contains("ACCESS_NETWORK_STATE"))
        assertTrue("allowBackup must be false", manifest.contains("""android:allowBackup="false""""))
        assertTrue("usesCleartextTraffic must be false", manifest.contains("""android:usesCleartextTraffic="false""""))

        // All receivers and FileProvider must be non-exported
        val receiverBlocks = Regex("""<receiver\b[^>]*>""").findAll(manifest).map { it.value }.toList()
        assertTrue("Expected at least 6 receivers in main manifest", receiverBlocks.size >= 6)
        receiverBlocks.forEach { block ->
            assertTrue("Every receiver in main manifest must be exported=false: $block", block.contains("""android:exported="false""""))
        }
        val providerBlock = Regex("""<provider\b[^>]*>""").find(manifest)?.value ?: ""
        assertTrue("FileProvider must be exported=false", providerBlock.contains("""android:exported="false""""))

        // FileProvider XML must ONLY expose cache-path exports/
        val fpXml = File(root, "app/src/main/res/xml/moriyumi_file_paths.xml").readText(Charsets.UTF_8)
        assertTrue(fpXml.contains("""path="exports/""""))
        assertFalse("FileProvider must not expose root-path", fpXml.contains("root-path"))
        assertFalse("FileProvider must not expose files-path", fpXml.contains("files-path"))
        assertFalse("FileProvider must not expose external-path", fpXml.contains("external-path"))
    }

    @Test
    fun intentValidatorRejectsHostileSharedTextsSelfProviderUrisAndTraversalPaths() {
        val pkg = "com.moryjin.moriyumi"

        // Reject oversized shared text
        val huge = "A".repeat(IntentInputValidator.MAX_SHARED_TEXT_CHARS + 1)
        assertTrue(IntentInputValidator.validateSharedText("text/plain", huge, null).isFailure)
        assertTrue(IntentInputValidator.validateSharedText("text/plain", "   ", null).isFailure)
        assertTrue(IntentInputValidator.validateSharedText("application/octet-stream", "hi", null).isFailure)

        // Reject file:// and self-FileProvider image URIs
        assertTrue(
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "file",
                authority = "",
                appPackageName = pkg,
                resolvedMime = "image/png",
            ).isFailure,
        )
        assertTrue(
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "content",
                authority = "$pkg.fileprovider",
                appPackageName = pkg,
                resolvedMime = "image/png",
            ).isFailure,
        )
        assertTrue(
            IntentInputValidator.validateSharedImageUri(
                declaredMime = "image/png",
                scheme = "content",
                authority = "com.external.gallery",
                appPackageName = pkg,
                resolvedMime = "application/pdf", // spoofed MIME
            ).isFailure,
        )

        // FileProvider exports confinement defeats ../ and sibling-prefix tricks
        val tmpCache = Files.createTempDirectory("vaelith-sec-cache").toFile()
        try {
            val exportsDir = File(tmpCache, "exports").apply { mkdirs() }
            val safeExport = File(exportsDir, "safe.pdf").apply { writeText("%PDF-1.4") }
            val siblingDir = File(tmpCache, "exports_evil").apply { mkdirs() }
            val siblingFile = File(siblingDir, "leak.pdf").apply { writeText("secret") }
            val traversal = File(exportsDir, "../exports_evil/leak.pdf")

            assertTrue(IntentInputValidator.isFileConfinedToExportsDir(tmpCache, safeExport))
            assertFalse(IntentInputValidator.isFileConfinedToExportsDir(tmpCache, siblingFile))
            assertFalse(IntentInputValidator.isFileConfinedToExportsDir(tmpCache, traversal))
        } finally {
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun notificationAndWidgetRedactorsLeakZeroPlaintextForLockedSecretOrSealedNotes() {
        val now = 1_800_000_000_000L
        val secretCanary = "TOP_SECRET_CANARY_998877"
        val capsuleCanary = "SEALED_CAPSULE_CANARY_665544"

        val normal = NoteItem(id = "n1", title = secretCanary, content = secretCanary, isPinned = true)
        val secret = NoteItem(id = "n2", title = secretCanary, content = secretCanary, isSecretLocked = true)
        val sealed = NoteItem(id = "n3", title = capsuleCanary, content = capsuleCanary, timeCapsuleUnlockAtMs = now + 86_400_000L)

        // 1. App Lock ON -> even normal notes must redact
        val (lockedTitle, lockedBody) = NotificationRedactor.buildReminderContent(normal, now, appLockEnabled = true)
        assertFalse(lockedTitle.contains(secretCanary))
        assertFalse(lockedBody.contains(secretCanary))

        // 2. Secret note -> always redacted even when App Lock OFF
        val (secTitle, secBody) = NotificationRedactor.buildReminderContent(secret, now, appLockEnabled = false)
        assertFalse(secTitle.contains(secretCanary))
        assertFalse(secBody.contains(secretCanary))

        // 3. Sealed Time Capsule -> redacted even when App Lock OFF
        val (capTitle, capBody) = NotificationRedactor.buildReminderContent(sealed, now, appLockEnabled = false)
        assertFalse(capTitle.contains(capsuleCanary))
        assertFalse(capBody.contains(capsuleCanary))

        // 4. Sticky Widget payload excludes secret and sealed notes, and redacts everything when App Lock ON
        val lockedWidget = WidgetRedactor.buildStickyWidgetPayload(listOf(normal), appLockEnabled = true)
        assertTrue(lockedWidget != null && lockedWidget.isRedacted)
        assertNull(lockedWidget?.noteId)
        assertFalse(lockedWidget?.title.orEmpty().contains(secretCanary))
        assertFalse(lockedWidget?.body.orEmpty().contains(secretCanary))

        val secretOnlyWidget = WidgetRedactor.buildStickyWidgetPayload(listOf(secret, sealed), appLockEnabled = false, nowMs = now)
        assertNull(secretOnlyWidget)
    }

    @Test
    fun voiceAudioPathConfinementAndQrDoSGuardAndCacheCleanupEnforceBoundaries() {
        val tmpRoot = Files.createTempDirectory("vaelith-voice-sec").toFile()
        try {
            val voiceDir = File(tmpRoot, "moriyumi_voice").apply { mkdirs() }
            val otherDir = File(tmpRoot, "datastore").apply { mkdirs() }
            val safeMemo = File(voiceDir, "memo_1.m4a").apply { writeText("audio") }
            val secretPrefs = File(otherDir, "prefs.preferences_pb").apply { writeText("secret") }

            assertTrue(VoiceNoteRecorderPlayer.isSafeAudioSourcePath(safeMemo.absolutePath, voiceDir, "com.moryjin.moriyumi"))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath(secretPrefs.absolutePath, voiceDir, "com.moryjin.moriyumi"))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("CONTENT://com.moryjin.moriyumi.fileprovider/exports/x.m4a", voiceDir, "com.moryjin.moriyumi"))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("file://${safeMemo.absolutePath}", voiceDir, "com.moryjin.moriyumi"))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("${safeMemo.absolutePath}\u0000.m4a", voiceDir, "com.moryjin.moriyumi"))

            // QR decoder rejects oversized payload immediately without OOM
            val oversizedQr = "VQ1:00000000:" + "A".repeat(OfflineQrNoteCodec.MAX_QR_CHARS * 3)
            assertTrue(OfflineQrNoteCodec.decode(oversizedQr).isFailure)

            // Cache cleanup purges exports/, pdf_tmp/, and PDFBox*.tmp
            val exportsDir = File(tmpRoot, "exports").apply { mkdirs() }
            val pdfTmpDir = File(tmpRoot, "pdf_tmp").apply { mkdirs() }
            File(exportsDir, "a.pdf").writeText("1")
            File(pdfTmpDir, "b.pdf").writeText("2")
            File(tmpRoot, "PDFBox12345.tmp").writeText("3")

            val removed = MoriyumiNoteTools.cleanupStaleExportCache(tmpRoot, maxAgeMs = 0L)
            assertEquals(3, removed)
            assertTrue(exportsDir.listFiles().orEmpty().isEmpty())
            assertTrue(pdfTmpDir.listFiles().orEmpty().isEmpty())
            assertFalse(File(tmpRoot, "PDFBox12345.tmp").exists())
        } finally {
            tmpRoot.deleteRecursively()
        }
    }
}
