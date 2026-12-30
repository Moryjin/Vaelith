package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.data.AudioMarkerParser
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.media.VoiceNoteRecorderPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Calendar
import java.util.TimeZone

class ReminderAndVoiceHardeningTest {

    @Test
    fun bug01_audioMarkerSecondsDoNotDoubleMultiplyToMillis() {
        val markers = AudioMarkerParser.extractMarkers("ملاحظة مهمة عند [⏱ 01:30] ثم [⏱ 00:05]")
        assertEquals(2, markers.size)
        assertEquals(90, markers[0].seconds)
        assertEquals(90_000, VoiceNoteRecorderPlayer.secondsToSeekMs(markers[0].seconds))
        assertEquals(5, markers[1].seconds)
        assertEquals(5_000, VoiceNoteRecorderPlayer.secondsToSeekMs(markers[1].seconds))
    }

    @Test
    fun sec05_voiceSourceRejectsRemoteAndPathTraversal() {
        val root = Files.createTempDirectory("moriyumi_voice_test").toFile()
        try {
            val inside = File(root, "moriyumi_voice/rec1.m4a")
            assertTrue(VoiceNoteRecorderPlayer.isSafeAudioSourcePath(inside.absolutePath, root))
            assertTrue(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("content://media/external/audio/123", root))

            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("https://evil.example/a.mp3", root))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("http://127.0.0.1/a.mp3", root))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("file:///etc/passwd", root))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath(File(root, "../outside.m4a").path, root))
            assertFalse(VoiceNoteRecorderPlayer.isSafeAudioSourcePath("", root))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun data04_dailyRecurrencePreservesWallClockAcrossDstSpringForward() {
        // America/New_York spring forward: 2026-03-08 02:00 -> 03:00 (23-hour day)
        val tz = TimeZone.getTimeZone("America/New_York")
        val anchor = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MARCH, 7, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nextMs = NoteReminderScheduler.computeNextRecurrenceMs(
            anchorAtMs = anchor.timeInMillis,
            nowMs = anchor.timeInMillis + 1_000L,
            repeat = ReminderRepeat.DAILY,
            timeZone = tz,
        )
        assertNotNull(nextMs)
        val nextCal = Calendar.getInstance(tz).apply { timeInMillis = nextMs!! }
        assertEquals(2026, nextCal.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, nextCal.get(Calendar.MONTH))
        assertEquals(8, nextCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, nextCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, nextCal.get(Calendar.MINUTE))
        // Exactly 23 hours elapsed, NOT 24 hours (which would drift to 10:00 AM)
        assertEquals(23L * 3_600_000L, nextMs!! - anchor.timeInMillis)
    }

    @Test
    fun data04_noneRepeatReturnsNullAndWeeklyAdvances7Days() {
        val tz = TimeZone.getTimeZone("UTC")
        val anchor = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MAY, 1, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertNull(
            NoteReminderScheduler.computeNextRecurrenceMs(
                anchorAtMs = anchor.timeInMillis,
                nowMs = anchor.timeInMillis + 5_000L,
                repeat = ReminderRepeat.NONE,
                timeZone = tz,
            ),
        )
        val weekly = NoteReminderScheduler.computeNextRecurrenceMs(
            anchorAtMs = anchor.timeInMillis,
            nowMs = anchor.timeInMillis + 5_000L,
            repeat = ReminderRepeat.WEEKLY,
            timeZone = tz,
        )
        assertNotNull(weekly)
        assertEquals(7L * 86_400_000L, weekly!! - anchor.timeInMillis)
    }

    @Test
    fun and03_planReminderSyncSchedulesFutureAndCancelsRemovedExpiredOrTrashed() {
        val nowMs = 1_800_000_000_000L
        val activeFuture = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-future",
            title = "Future",
            content = "",
            reminderAtMs = nowMs + 15 * 60_000L,
            reminderRepeat = ReminderRepeat.DAILY,
        )
        val removedReminder = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-removed",
            title = "Removed",
            content = "",
            reminderAtMs = null,
        )
        val trashedFuture = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-trashed",
            title = "Trashed",
            content = "",
            isTrashed = true,
            reminderAtMs = nowMs + 15 * 60_000L,
        )
        val expiredPast = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-expired",
            title = "Expired",
            content = "",
            reminderAtMs = nowMs - 60_000L,
        )

        val actions = NoteReminderScheduler.planReminderSyncForNotes(
            notes = listOf(activeFuture, removedReminder, trashedFuture, expiredPast),
            nowMs = nowMs,
        )
        assertEquals(
            listOf(
                NoteReminderScheduler.ReminderSyncAction.Schedule("n-future", nowMs + 15 * 60_000L, ReminderRepeat.DAILY),
                NoteReminderScheduler.ReminderSyncAction.Cancel("n-removed"),
                NoteReminderScheduler.ReminderSyncAction.Cancel("n-trashed"),
                NoteReminderScheduler.ReminderSyncAction.Cancel("n-expired"),
            ),
            actions,
        )
    }

    @Test
    fun and03_evaluateReminderFireRejectsCancelledTrashedOrRescheduledFutureAlarms() {
        val nowMs = 1_800_000_000_000L
        val tz = TimeZone.getTimeZone("UTC")

        // 1. Deleted, trashed, or cancelled reminder -> CancelAndIgnore
        assertEquals(
            NoteReminderScheduler.ReminderFireDecision.CancelAndIgnore,
            NoteReminderScheduler.evaluateReminderFire(null, nowMs, timeZone = tz),
        )
        assertEquals(
            NoteReminderScheduler.ReminderFireDecision.CancelAndIgnore,
            NoteReminderScheduler.evaluateReminderFire(
                com.moryjin.moriyumi.core.model.NoteItem(id = "n1", title = "t", content = "", isTrashed = true, reminderAtMs = nowMs),
                nowMs,
                timeZone = tz,
            ),
        )
        assertEquals(
            NoteReminderScheduler.ReminderFireDecision.CancelAndIgnore,
            NoteReminderScheduler.evaluateReminderFire(
                com.moryjin.moriyumi.core.model.NoteItem(id = "n2", title = "t", content = "", reminderAtMs = null),
                nowMs,
                timeZone = tz,
            ),
        )

        // 2. Stale alarm firing when persisted reminder was moved to +30 min -> RescheduleOnly (do NOT fire early!)
        val movedAt = nowMs + 30 * 60_000L
        assertEquals(
            NoteReminderScheduler.ReminderFireDecision.RescheduleOnly(movedAt, ReminderRepeat.WEEKLY),
            NoteReminderScheduler.evaluateReminderFire(
                com.moryjin.moriyumi.core.model.NoteItem(
                    id = "n3",
                    title = "t",
                    content = "",
                    reminderAtMs = movedAt,
                    reminderRepeat = ReminderRepeat.WEEKLY,
                ),
                nowMs,
                timeZone = tz,
            ),
        )

        // 3. Due one-shot reminder -> FireNow(null)
        assertEquals(
            NoteReminderScheduler.ReminderFireDecision.FireNow(null),
            NoteReminderScheduler.evaluateReminderFire(
                com.moryjin.moriyumi.core.model.NoteItem(id = "n4", title = "t", content = "", reminderAtMs = nowMs - 1_000L),
                nowMs,
                timeZone = tz,
            ),
        )

        // 4. Due repeating reminder -> FireNow(nextRecurrenceMs != null)
        val fireDaily = NoteReminderScheduler.evaluateReminderFire(
            com.moryjin.moriyumi.core.model.NoteItem(
                id = "n5",
                title = "t",
                content = "",
                reminderAtMs = nowMs,
                reminderRepeat = ReminderRepeat.DAILY,
            ),
            nowMs,
            timeZone = tz,
        )
        assertTrue(fireDaily is NoteReminderScheduler.ReminderFireDecision.FireNow)
        assertNotNull((fireDaily as NoteReminderScheduler.ReminderFireDecision.FireNow).nextRecurrenceMs)
    }

    @Test
    fun and03_backupImportReconcilesRemindersFromAppliedNotesOnlyNotRawBundle() {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return@repeat
            dir = dir.parentFile ?: return@repeat
        }
        val coord = File(dir, "app/src/main/kotlin/com/moryjin/moriyumi/viewmodel/BackupAndImportCoordinator.kt").readText()
        assertTrue(
            "importBackupJson must reconcile reminders using restoreResult.appliedNoteIds",
            coord.contains("restoreResult.appliedNoteIds") && coord.contains("planReminderSyncForNotes"),
        )
        assertFalse(
            "importBackupJson must NEVER schedule reminders directly from raw bundle.notes",
            coord.contains("bundle.notes.filter { !it.isTrashed && (it.reminderAtMs"),
        )
    }

    @Test
    fun and03_imminentRemindersUnderThreeSecondsAreScheduledNotCancelledAndPastRepeatingAdvance() {
        val nowMs = 1_800_000_000_000L
        val tz = TimeZone.getTimeZone("UTC")
        val imminentHalfSec = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-imminent-500ms",
            title = "Imminent 0.5s",
            content = "",
            reminderAtMs = nowMs + 500L,
            reminderRepeat = ReminderRepeat.NONE,
        )
        val imminentTwoSec = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-imminent-2s",
            title = "Imminent 2s",
            content = "",
            reminderAtMs = nowMs + 2_000L,
            reminderRepeat = ReminderRepeat.DAILY,
        )
        val exactNowOneShot = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-exact-now",
            title = "Exact Now",
            content = "",
            reminderAtMs = nowMs,
            reminderRepeat = ReminderRepeat.NONE,
        )
        val pastRepeating = com.moryjin.moriyumi.core.model.NoteItem(
            id = "n-past-daily",
            title = "Past Daily",
            content = "",
            reminderAtMs = nowMs - 3_600_000L,
            reminderRepeat = ReminderRepeat.DAILY,
        )

        val actions = NoteReminderScheduler.planReminderSyncForNotes(
            notes = listOf(imminentHalfSec, imminentTwoSec, exactNowOneShot, pastRepeating),
            nowMs = nowMs,
            timeZone = tz,
        )
        assertEquals(
            NoteReminderScheduler.ReminderSyncAction.Schedule("n-imminent-500ms", nowMs + 500L, ReminderRepeat.NONE, false),
            actions[0],
        )
        assertEquals(
            NoteReminderScheduler.ReminderSyncAction.Schedule("n-imminent-2s", nowMs + 2_000L, ReminderRepeat.DAILY, false),
            actions[1],
        )
        assertEquals(NoteReminderScheduler.ReminderSyncAction.Cancel("n-exact-now"), actions[2])
        val repeatedAction = actions[3] as NoteReminderScheduler.ReminderSyncAction.Schedule
        assertEquals("n-past-daily", repeatedAction.noteId)
        assertEquals(ReminderRepeat.DAILY, repeatedAction.repeat)
        assertTrue("Past repeating reminder must advance into the future", repeatedAction.triggerAtMs > nowMs + 3_000L)
        assertTrue("Past repeating reminder must persist advanced timestamp", repeatedAction.updatePersistedAtMs)

        // Early alarm delivery within tolerance (e.g. 10s before scheduled daily time) must advance to NEXT day, not re-fire in 10s
        val earlyFireDaily = NoteReminderScheduler.evaluateReminderFire(
            note = com.moryjin.moriyumi.core.model.NoteItem(
                id = "n-early-daily",
                title = "Early Daily",
                content = "",
                reminderAtMs = nowMs + 10_000L,
                reminderRepeat = ReminderRepeat.DAILY,
            ),
            nowMs = nowMs,
            timeZone = tz,
        ) as NoteReminderScheduler.ReminderFireDecision.FireNow
        val expectedNextDay = nowMs + 10_000L + 24L * 60L * 60_000L
        assertEquals(
            "Early-fired repeating reminder must advance by a full period instead of double-firing",
            expectedNextDay,
            earlyFireDaily.nextRecurrenceMs,
        )
    }
}
