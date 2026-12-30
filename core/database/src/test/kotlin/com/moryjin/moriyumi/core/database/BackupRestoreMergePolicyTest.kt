package com.moryjin.moriyumi.core.database

import com.moryjin.moriyumi.core.model.NoteItem
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Regression suite for AND-01 (secret-note backup restore merge policy):
 * Ensures strictly older secret notes in a backup never overwrite newer local edits,
 * unavailable locked stubs are always skipped, and plain backups can never downgrade secret notes.
 */
class BackupRestoreMergePolicyTest {

    @Test
    fun olderSecretBackupDoesNotOverwriteNewerLocalSecretEdit() {
        val local = ExistingNoteRestoreMeta(id = "sec-1", isSecretLocked = true, updatedAtMs = 2_000L)
        val olderIncoming = NoteItem(
            id = "sec-1",
            title = "الإصدار الأول",
            content = "نص قديم",
            isSecretLocked = true,
            isLockedContentUnavailable = false,
            updatedAtMs = 1_000L,
        )
        assertEquals(
            NoteRestoreDecision.SKIP_SECRET_OLDER,
            BackupRestoreMergePolicy.decideNoteMerge(local, olderIncoming),
        )
    }

    @Test
    fun newerOrEqualSecretBackupAndBrandNewSecretAreApplied() {
        val local = ExistingNoteRestoreMeta(id = "sec-1", isSecretLocked = true, updatedAtMs = 2_000L)
        val equalIncoming = NoteItem(
            id = "sec-1",
            title = "نفس الوقت",
            content = "محتوى",
            isSecretLocked = true,
            updatedAtMs = 2_000L,
        )
        val newerIncoming = equalIncoming.copy(title = "أحدث", updatedAtMs = 3_000L)
        val brandNew = equalIncoming.copy(id = "sec-new", updatedAtMs = 500L)

        assertEquals(NoteRestoreDecision.APPLY_SECRET, BackupRestoreMergePolicy.decideNoteMerge(local, equalIncoming))
        assertEquals(NoteRestoreDecision.APPLY_SECRET, BackupRestoreMergePolicy.decideNoteMerge(local, newerIncoming))
        assertEquals(NoteRestoreDecision.APPLY_SECRET, BackupRestoreMergePolicy.decideNoteMerge(null, brandNew))
    }

    @Test
    fun lockedUnavailableSecretStubIsAlwaysSkipped() {
        val local = ExistingNoteRestoreMeta(id = "sec-1", isSecretLocked = true, updatedAtMs = 100L)
        val unavailable = NoteItem(
            id = "sec-1",
            title = "",
            content = "",
            isSecretLocked = true,
            isLockedContentUnavailable = true,
            updatedAtMs = 9_999L,
        )
        assertEquals(
            NoteRestoreDecision.SKIP_SECRET_UNAVAILABLE,
            BackupRestoreMergePolicy.decideNoteMerge(local, unavailable),
        )
        assertEquals(
            NoteRestoreDecision.SKIP_SECRET_UNAVAILABLE,
            BackupRestoreMergePolicy.decideNoteMerge(null, unavailable),
        )
    }

    @Test
    fun plainBackupCannotDowngradeExistingSecretNoteEvenIfNewer() {
        val localSecret = ExistingNoteRestoreMeta(id = "sec-1", isSecretLocked = true, updatedAtMs = 100L)
        val newerPlain = NoteItem(
            id = "sec-1",
            title = "Downgrade attempt",
            content = "Plaintext body",
            isSecretLocked = false,
            updatedAtMs = 9_999L,
        )
        assertEquals(
            NoteRestoreDecision.SKIP_SECRET_DOWNGRADE,
            BackupRestoreMergePolicy.decideNoteMerge(localSecret, newerPlain),
        )
    }

    @Test
    fun plainNoteMergeRespectsTimestampComparison() {
        val localPlain = ExistingNoteRestoreMeta(id = "n-1", isSecretLocked = false, updatedAtMs = 2_000L)
        val olderPlain = NoteItem(id = "n-1", title = "old", content = "old", updatedAtMs = 1_000L)
        val newerPlain = NoteItem(id = "n-1", title = "new", content = "new", updatedAtMs = 3_000L)

        assertEquals(NoteRestoreDecision.SKIP_PLAIN_OLDER, BackupRestoreMergePolicy.decideNoteMerge(localPlain, olderPlain))
        assertEquals(NoteRestoreDecision.APPLY_PLAIN, BackupRestoreMergePolicy.decideNoteMerge(localPlain, newerPlain))
        assertEquals(NoteRestoreDecision.APPLY_PLAIN, BackupRestoreMergePolicy.decideNoteMerge(null, olderPlain))
    }
}
