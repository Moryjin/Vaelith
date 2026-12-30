package com.moryjin.moriyumi.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.moryjin.moriyumi.core.model.NoteItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * SEC-03 Test-First Regression Guard:
 * 1. Saving a secret-locked note (`isSecretLocked = true`) NEVER leaves plaintext title
 *    or content bytes in either the SQLite database file or its `-wal` journal.
 * 2. Locking (`wipeActiveDek`) prevents reading plaintext without re-authenticating PIN;
 *    wrong PIN fails, valid PIN unwraps Keystore+PIN composite key and decrypts cleanly.
 */
@RunWith(AndroidJUnit4::class)
class Sec03SecretNoteDiskLeakTest {

    @Test
    fun secretLockedNotePlaintextMustNotAppearInDbOrWalBytesAndRequiresPinUnlock() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = MoriyumiStorage(context)

        // Configure hardware Keystore root + 6-digit PIN composite protection
        storage.secretKeyManager.configurePinProtection("654321")

        val secretTitleSentinel = "SECRET_TITLE_SENTINEL_7731_VAELITH"
        val secretBodySentinel = "TOP_SECRET_BODY_SENTINEL_99481_VAELITH"

        val note = NoteItem(
            id = "sec03-disk-leak-test",
            title = secretTitleSentinel,
            content = secretBodySentinel,
            isSecretLocked = true,
        )

        storage.saveNote(note)

        val dbFile = context.getDatabasePath("moriyumi_studio_v2.db")
        val walFile = File(dbFile.absolutePath + "-wal")
        val dbText = if (dbFile.exists()) dbFile.readBytes().toString(Charsets.ISO_8859_1) else ""
        val walText = if (walFile.exists()) walFile.readBytes().toString(Charsets.ISO_8859_1) else ""

        // 1. Verify ZERO plaintext leaked to DB or WAL
        assertFalse("SEC-03 FAIL: Secret BODY leaked into SQLite DB!", dbText.contains(secretBodySentinel))
        assertFalse("SEC-03 FAIL: Secret BODY leaked into SQLite WAL!", walText.contains(secretBodySentinel))
        assertFalse("SEC-03 FAIL: Secret TITLE leaked into SQLite DB!", dbText.contains(secretTitleSentinel))
        assertFalse("SEC-03 FAIL: Secret TITLE leaked into SQLite WAL!", walText.contains(secretTitleSentinel))

        // 2. Wipe RAM DEK (simulating lock / app restart) -> locked read MUST fail & wrong PIN MUST fail
        storage.secretKeyManager.wipeActiveDek()
        assertTrue(storage.getUnlockedNoteById(note.id).isFailure)
        assertFalse(storage.secretKeyManager.unlockWithPin("000000"))
        assertTrue(storage.getUnlockedNoteById(note.id).isFailure)

        // 3. Valid PIN unwraps Keystore+PIN composite KEK and restores exact title & body
        assertTrue(storage.secretKeyManager.unlockWithPin("654321"))
        val decrypted = storage.getUnlockedNoteById(note.id).getOrThrow()!!
        assertEquals(secretTitleSentinel, decrypted.title)
        assertEquals(secretBodySentinel, decrypted.content)
        assertFalse(decrypted.isLockedContentUnavailable)

        // Clean up
        storage.deleteNoteForever(note.id)
        storage.secretKeyManager.downgradePinToDeviceKeystore()
        storage.secretKeyManager.wipeActiveDek()
    }

    @Test
    fun and01_secretNoteRestoreRespectsUpdatedAtMsAndBlocksDowngradeOrPlaintextSnapshots() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = MoriyumiStorage(context)

        storage.secretKeyManager.configurePinProtection("654321")
        val secId = "and01-secret-restore-test"
        val newSecId = "and01-secret-new-test"

        try {
            // 1. Create v1 secret note (t=1000) and then update locally to v2 (t=2000)
            val v1Backup = NoteItem(
                id = secId,
                title = "سر قديم",
                content = "الإصدار الأول",
                isSecretLocked = true,
                isLockedContentUnavailable = false,
                createdAtMs = 1_000L,
                updatedAtMs = 1_000L,
            )
            storage.saveNote(v1Backup)
            val v2Local = v1Backup.copy(
                title = "سر محدث محلياً",
                content = "الإصدار الثاني",
                updatedAtMs = 2_000L,
            )
            storage.saveNote(v2Local)

            // 2. Restore older backup (t=1000) + unavailable stub + brand new secret -> older MUST be skipped!
            val restoreOlder = storage.restoreFromBackup(
                notes = listOf(
                    v1Backup,
                    NoteItem(
                        id = newSecId,
                        title = "سر جديد من النسخة",
                        content = "محتوى سر جديد",
                        isSecretLocked = true,
                        updatedAtMs = 1_500L,
                    ),
                ),
                folders = emptyList(),
                tags = emptyList(),
                gam = com.moryjin.moriyumi.core.model.GamificationState(),
            )
            assertFalse("Older secret note must NOT be applied", secId in restoreOlder.appliedNoteIds)
            assertTrue("Older secret note MUST be recorded as skipped", secId in restoreOlder.skippedNoteIds)
            assertTrue("Brand new secret note MUST be applied", newSecId in restoreOlder.appliedNoteIds)

            // Re-authenticate after lock and verify v2Local survived untouched
            storage.secretKeyManager.wipeActiveDek()
            assertTrue(storage.secretKeyManager.unlockWithPin("654321"))
            val afterOlder = storage.getUnlockedNoteById(secId).getOrThrow()!!
            assertEquals("الإصدار الثاني", afterOlder.content)
            assertEquals("سر محدث محلياً", afterOlder.title)
            assertEquals(2_000L, afterOlder.updatedAtMs)
            assertTrue(afterOlder.isSecretLocked)

            val newRestored = storage.getUnlockedNoteById(newSecId).getOrThrow()!!
            assertEquals("محتوى سر جديد", newRestored.content)
            assertTrue(newRestored.isSecretLocked)

            // 3. Unavailable locked stub (even with newer t=9999) and plaintext downgrade attempt MUST be skipped
            val restoreBlocked = storage.restoreFromBackup(
                notes = listOf(
                    v2Local.copy(isLockedContentUnavailable = true, title = "", content = "", updatedAtMs = 9_999L),
                    NoteItem(id = secId, title = "محاولة فك السرية", content = "نص مكشوف", isSecretLocked = false, updatedAtMs = 9_999L),
                ),
                folders = emptyList(),
                tags = emptyList(),
                gam = com.moryjin.moriyumi.core.model.GamificationState(),
            )
            assertTrue(restoreBlocked.appliedNoteIds.isEmpty())
            val stillV2 = storage.getUnlockedNoteById(secId).getOrThrow()!!
            assertEquals("الإصدار الثاني", stillV2.content)
            assertTrue(stillV2.isSecretLocked)

            // 4. Strictly newer secret backup (t=3000) MUST update cleanly
            val v3Newer = v2Local.copy(title = "سر أحدث", content = "الإصدار الثالث", updatedAtMs = 3_000L)
            val restoreNewer = storage.restoreFromBackup(
                notes = listOf(v3Newer),
                folders = emptyList(),
                tags = emptyList(),
                gam = com.moryjin.moriyumi.core.model.GamificationState(),
            )
            assertTrue(secId in restoreNewer.appliedNoteIds)
            val afterNewer = storage.getUnlockedNoteById(secId).getOrThrow()!!
            assertEquals("الإصدار الثالث", afterNewer.content)
            assertEquals(3_000L, afterNewer.updatedAtMs)
            assertTrue(afterNewer.isSecretLocked)

            // Verify zero plaintext snapshots were ever created for secret note
            val snaps = storage.getAllSnapshotsOnce().filter { it.noteId == secId || it.noteId == newSecId }
            assertTrue("Secret notes must NEVER have plaintext snapshots", snaps.isEmpty())
        } finally {
            storage.deleteNoteForever(secId)
            storage.deleteNoteForever(newSecId)
            storage.secretKeyManager.downgradePinToDeviceKeystore()
            storage.secretKeyManager.wipeActiveDek()
        }
    }
}
