package com.moryjin.moriyumi.core.database

import com.moryjin.moriyumi.core.model.NoteItem

/**
 * Result summary for [MoriyumiStorage.restoreFromBackup], separating notes actually written
 * to Room from notes skipped because a newer local edit or secret-protection guard won.
 */
data class BackupRestoreResult(
    val appliedNoteIds: Set<String>,
    val skippedNoteIds: Set<String>,
)

data class ExistingNoteRestoreMeta(
    val id: String,
    val isSecretLocked: Boolean,
    val updatedAtMs: Long,
)

enum class NoteRestoreDecision {
    APPLY_SECRET,
    SKIP_SECRET_UNAVAILABLE,
    SKIP_SECRET_OLDER,
    SKIP_SECRET_DOWNGRADE,
    SKIP_PLAIN_OLDER,
    APPLY_PLAIN,
}

/**
 * Deterministic, pure note-merge policy used by [MoriyumiStorage.restoreFromBackup]:
 * - Never overwrites an intact row (or inserts an empty shell) from an unavailable locked stub.
 * - Never downgrades an existing secret-locked local note to plaintext.
 * - Never overwrites a strictly newer local edit (secret OR plain) with an older backup copy.
 * - Accepts equal or newer timestamps (`incoming.updatedAtMs >= existing.updatedAtMs`) idempotently.
 */
object BackupRestoreMergePolicy {
    fun decideNoteMerge(
        existing: ExistingNoteRestoreMeta?,
        incoming: NoteItem,
    ): NoteRestoreDecision {
        if (incoming.isSecretLocked) {
            if (incoming.isLockedContentUnavailable) {
                return NoteRestoreDecision.SKIP_SECRET_UNAVAILABLE
            }
            if (existing != null && existing.updatedAtMs > incoming.updatedAtMs) {
                return NoteRestoreDecision.SKIP_SECRET_OLDER
            }
            return NoteRestoreDecision.APPLY_SECRET
        }
        if (existing != null && existing.isSecretLocked) {
            return NoteRestoreDecision.SKIP_SECRET_DOWNGRADE
        }
        if (existing != null && existing.updatedAtMs > incoming.updatedAtMs) {
            return NoteRestoreDecision.SKIP_PLAIN_OLDER
        }
        return NoteRestoreDecision.APPLY_PLAIN
    }
}
