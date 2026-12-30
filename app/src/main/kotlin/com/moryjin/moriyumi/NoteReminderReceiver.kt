package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * 100% Offline Note Reminders (AlarmManager) & Status Bar Pinning.
 * - SEC-06: Never stores private note text inside AlarmManager Intents; fetches latest note state
 *   from Room at fire time and redacts secret or sealed time-capsule notes to a generic alert.
 * - DATA-04: DST-safe wall-clock recurrence, updates Room reminderAtMs on fire, and reschedules
 *   across device reboot, package replacement, timezone, and clock changes.
 */
class NoteReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        when (intent?.action) {
            ACTION_FIRE_REMINDER -> {
                val noteId = intent.getStringExtra(EXTRA_NOTE_ID) ?: return
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val storage = MoriyumiStorage(context.applicationContext)
                        val note = storage.getNoteById(noteId)
                        val nowMs = System.currentTimeMillis()
                        when (val decision = NoteReminderScheduler.evaluateReminderFire(note, nowMs)) {
                            NoteReminderScheduler.ReminderFireDecision.CancelAndIgnore -> {
                                NoteReminderScheduler.cancelReminder(context, noteId)
                                return@launch
                            }
                            is NoteReminderScheduler.ReminderFireDecision.RescheduleOnly -> {
                                NoteReminderScheduler.scheduleReminder(
                                    context = context,
                                    noteId = noteId,
                                    triggerAtMs = decision.triggerAtMs,
                                    repeat = decision.repeat,
                                )
                                return@launch
                            }
                            is NoteReminderScheduler.ReminderFireDecision.FireNow -> {
                                val activeNote = note ?: return@launch
                                // Fail closed: if settings cannot be read, treat vault as locked so no plaintext leaks on lock screen
                                val appLockEnabled = runCatching { storage.settings.first().securityEnabled }.getOrDefault(true)
                                val (title, preview) = NotificationRedactor.buildReminderContent(
                                    note = activeNote,
                                    nowMs = nowMs,
                                    appLockEnabled = appLockEnabled,
                                )
                                NoteReminderScheduler.postReminderNotification(context, noteId, title, preview)
                                storage.updateNoteReminderAt(noteId, decision.nextRecurrenceMs)
                                if (decision.nextRecurrenceMs != null) {
                                    NoteReminderScheduler.scheduleReminder(
                                        context = context,
                                        noteId = noteId,
                                        triggerAtMs = decision.nextRecurrenceMs,
                                        repeat = activeNote.reminderRepeat,
                                    )
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        // Never crash background receiver on transient SQLite/DataStore failure
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_UNPIN_STATUS_BAR -> {
                val noteId = intent.getStringExtra(EXTRA_NOTE_ID) ?: return
                NoteReminderScheduler.unpinFromStatusBar(context, noteId)
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        MoriyumiStorage(context.applicationContext).clearNoteStatusBarPin(noteId)
                    } catch (_: Throwable) {
                    } finally {
                        pending.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> {
                if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
                    // Clear stale focus session prefs whose ELAPSED_REALTIME alarms were wiped by device reboot
                    runCatching { WritingFocusAlarmScheduler.stopSession(context.applicationContext) }
                }
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val storage = MoriyumiStorage(context.applicationContext)
                        val appLockEnabled = runCatching { storage.settings.first().securityEnabled }.getOrDefault(true)
                        val active = storage.getNotesWithActiveReminders()
                        val nowMs = System.currentTimeMillis()
                        active.forEach { note ->
                            val at = note.reminderAtMs ?: return@forEach
                            val targetMs = if (at > nowMs) {
                                at
                            } else {
                                NoteReminderScheduler.computeNextRecurrenceMs(at, nowMs, note.reminderRepeat)
                            }
                            if (targetMs != null) {
                                if (targetMs != at) storage.updateNoteReminderAt(note.id, targetMs)
                                NoteReminderScheduler.scheduleReminder(context, note.id, targetMs, note.reminderRepeat)
                            } else {
                                // Clear expired one-shot reminder from DB and surface it if missed within the last 24h
                                storage.updateNoteReminderAt(note.id, null)
                                if (nowMs - at in 0L..(24L * 60L * 60_000L)) {
                                    val (title, preview) = NotificationRedactor.buildReminderContent(
                                        note = note,
                                        nowMs = nowMs,
                                        appLockEnabled = appLockEnabled,
                                    )
                                    NoteReminderScheduler.postReminderNotification(context, note.id, title, preview)
                                }
                            }
                        }
                        // Sync status-bar pins after reboot/app upgrade
                        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                            if (appLockEnabled) {
                                storage.clearAllStatusBarPins()
                            } else {
                                storage.getStatusBarPinnedNotes().forEach { pinnedNote ->
                                    NoteReminderScheduler.pinNoteToStatusBar(context, pinnedNote, appLockEnabled = false)
                                }
                            }
                        }
                    } catch (_: Throwable) {
                        // Never crash system boot/time-change receiver on transient DB failure
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val CHANNEL_REMINDERS = "moriyumi_note_reminders"
        const val CHANNEL_PINNED = "moriyumi_status_bar_pins"
        const val ACTION_FIRE_REMINDER = "com.moryjin.moriyumi.ACTION_FIRE_NOTE_REMINDER"
        const val ACTION_UNPIN_STATUS_BAR = "com.moryjin.moriyumi.ACTION_UNPIN_STATUS_BAR"
        const val EXTRA_NOTE_ID = "extra_note_id"
        const val EXTRA_REPEAT = "extra_repeat"
    }
}

object NoteReminderScheduler {
    const val EARLY_FIRE_TOLERANCE_MS = 60_000L

    sealed interface ReminderSyncAction {
        data class Schedule(
            val noteId: String,
            val triggerAtMs: Long,
            val repeat: ReminderRepeat,
            val updatePersistedAtMs: Boolean = false,
        ) : ReminderSyncAction

        data class Cancel(val noteId: String) : ReminderSyncAction
    }

    sealed interface ReminderFireDecision {
        data object CancelAndIgnore : ReminderFireDecision
        data class RescheduleOnly(val triggerAtMs: Long, val repeat: ReminderRepeat) : ReminderFireDecision
        data class FireNow(val nextRecurrenceMs: Long?) : ReminderFireDecision
    }

    /**
     * Reconciles AlarmManager state against the final persisted Room records for applied notes:
     * - Schedules active non-trashed upcoming reminders (`at > nowMs`, including imminent reminders `< 3s` away).
     * - Advances past repeating reminders (`DAILY`/`WEEKLY`) to their next valid future occurrence.
     * - Cancels stale alarms when a restored note removed its reminder, expired (one-shot `<= nowMs`), or was trashed.
     */
    fun planReminderSyncForNotes(
        notes: Collection<NoteItem>,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<ReminderSyncAction> = notes.map { note ->
        val at = note.reminderAtMs
        when {
            note.isTrashed || at == null -> ReminderSyncAction.Cancel(note.id)
            at > nowMs -> ReminderSyncAction.Schedule(
                noteId = note.id,
                triggerAtMs = at,
                repeat = note.reminderRepeat,
                updatePersistedAtMs = false,
            )
            else -> {
                val next = computeNextRecurrenceMs(at, nowMs, note.reminderRepeat, timeZone = timeZone)
                if (next != null) {
                    ReminderSyncAction.Schedule(
                        noteId = note.id,
                        triggerAtMs = next,
                        repeat = note.reminderRepeat,
                        updatePersistedAtMs = true,
                    )
                } else {
                    ReminderSyncAction.Cancel(note.id)
                }
            }
        }
    }

    /**
     * Validates an incoming AlarmManager broadcast against the live Room note record so cancelled,
     * trashed, or rescheduled reminders never fire prematurely or resurrect old schedules.
     */
    fun evaluateReminderFire(
        note: NoteItem?,
        nowMs: Long,
        earlyFireToleranceMs: Long = EARLY_FIRE_TOLERANCE_MS,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): ReminderFireDecision {
        val persistedAt = note?.reminderAtMs
        if (note == null || note.isTrashed || persistedAt == null) {
            return ReminderFireDecision.CancelAndIgnore
        }
        if (persistedAt > nowMs + earlyFireToleranceMs) {
            return ReminderFireDecision.RescheduleOnly(
                triggerAtMs = persistedAt,
                repeat = note.reminderRepeat,
            )
        }
        val next = computeNextRecurrenceMs(
            anchorAtMs = persistedAt,
            nowMs = maxOf(nowMs, persistedAt),
            repeat = note.reminderRepeat,
            timeZone = timeZone,
        )
        return ReminderFireDecision.FireNow(nextRecurrenceMs = next)
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * DST-safe wall-clock recurrence calculator: anchors hour/minute/second to the original
     * scheduled timestamp and advances calendar days/weeks until strictly after `nowMs`.
     */
    fun computeNextRecurrenceMs(
        anchorAtMs: Long,
        nowMs: Long,
        repeat: ReminderRepeat,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long? {
        if (repeat == ReminderRepeat.NONE) return null
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = anchorAtMs }
        val stepField = if (repeat == ReminderRepeat.DAILY) Calendar.DAY_OF_YEAR else Calendar.WEEK_OF_YEAR
        var guard = 0
        while (cal.timeInMillis <= nowMs + 3_000L && guard < 10_000) {
            cal.add(stepField, 1)
            guard++
        }
        return cal.timeInMillis
    }

    private fun stableRequestCode(prefix: String, noteId: String): Int {
        var h = 1125899906842597L
        val key = "$prefix:$noteId"
        for (ch in key) h = 31L * h + ch.code
        return ((h xor (h ushr 32)).toInt() and 0x7FFFFFFF)
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(NoteReminderReceiver.CHANNEL_REMINDERS) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    NoteReminderReceiver.CHANNEL_REMINDERS,
                    tr("تذكيرات ملاحظات فاليث"),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            )
        }
        if (nm.getNotificationChannel(NoteReminderReceiver.CHANNEL_PINNED) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    NoteReminderReceiver.CHANNEL_PINNED,
                    tr("الملاحظات المثبتة في شريط الإشعارات"),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    /** Backward-compatible overload ignoring title/preview so private text is never placed in alarm Intents. */
    fun scheduleReminder(
        context: Context,
        noteId: String,
        @Suppress("UNUSED_PARAMETER") title: String,
        @Suppress("UNUSED_PARAMETER") preview: String,
        triggerAtMs: Long,
        repeat: ReminderRepeat,
    ) = scheduleReminder(context, noteId, triggerAtMs, repeat)

    fun scheduleReminder(
        context: Context,
        noteId: String,
        triggerAtMs: Long,
        repeat: ReminderRepeat,
    ) {
        if (triggerAtMs <= System.currentTimeMillis()) return
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, NoteReminderReceiver::class.java).apply {
            action = NoteReminderReceiver.ACTION_FIRE_REMINDER
            putExtra(NoteReminderReceiver.EXTRA_NOTE_ID, noteId)
            putExtra(NoteReminderReceiver.EXTRA_REPEAT, repeat.name)
        }
        val reqCode = stableRequestCode("rem", noteId)
        val pi = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pi)
        }
    }

    fun cancelReminder(context: Context, noteId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, NoteReminderReceiver::class.java).apply {
            action = NoteReminderReceiver.ACTION_FIRE_REMINDER
        }
        val pi = PendingIntent.getBroadcast(
            context,
            stableRequestCode("rem", noteId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            runCatching { am.cancel(pi) }
        }
    }

    fun postReminderNotification(context: Context, noteId: String, title: String, preview: String) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_NOTE
            putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, noteId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            stableRequestCode("open", noteId),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, NoteReminderReceiver.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_vaelith)
            .setContentTitle("🔔 $title")
            .setContentText(preview.ifBlank { tr("افتح الملاحظة في فاليث") })
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview.ifBlank { tr("افتح الملاحظة في فاليث") }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(stableRequestCode("rem_n", noteId), notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied or revoked at runtime — degrade quietly
        } catch (_: Throwable) {
            // Ignore platform notification manager glitches
        }
    }

    fun pinNoteToStatusBar(context: Context, note: NoteItem, appLockEnabled: Boolean = false) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val (title, body) = NotificationRedactor.buildStatusBarPinContent(
            note = note,
            nowMs = System.currentTimeMillis(),
            appLockEnabled = appLockEnabled,
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_NOTE
            putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, note.id)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            stableRequestCode("pin_open", note.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val unpinIntent = Intent(context, NoteReminderReceiver::class.java).apply {
            action = NoteReminderReceiver.ACTION_UNPIN_STATUS_BAR
            putExtra(NoteReminderReceiver.EXTRA_NOTE_ID, note.id)
        }
        val unpinPending = PendingIntent.getBroadcast(
            context,
            stableRequestCode("pin_off", note.id),
            unpinIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notif = NotificationCompat.Builder(context, NoteReminderReceiver.CHANNEL_PINNED)
            .setSmallIcon(R.drawable.ic_stat_vaelith)
            .setContentTitle("📌 $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, tr("إلغاء التثبيت"), unpinPending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(stableRequestCode("pin", note.id), notif)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS denied or revoked at runtime — degrade quietly
        } catch (_: Throwable) {
            // Ignore platform notification manager glitches
        }
    }

    fun unpinFromStatusBar(context: Context, noteId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(stableRequestCode("pin", noteId))
        }
    }

    /** Cancels all active pinned status-bar note notifications (e.g. when vault locks or PIN is configured). */
    fun unpinAllStatusBarNotes(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.activeNotifications
                    .filter { it.notification.channelId == NoteReminderReceiver.CHANNEL_PINNED }
                    .forEach { nm.cancel(it.tag, it.id) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                nm.activeNotifications
                    .filter { (it.notification.flags and android.app.Notification.FLAG_ONGOING_EVENT) != 0 }
                    .forEach { nm.cancel(it.tag, it.id) }
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { MoriyumiStorage(context.applicationContext).clearAllStatusBarPins() }
        }
    }

    /** Cancels previously posted reminder notifications so plaintext reminders don't remain visible after App Lock enables. */
    fun cancelAllReminderNotifications(context: Context) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.activeNotifications
                    .filter { it.notification.channelId == NoteReminderReceiver.CHANNEL_REMINDERS }
                    .forEach { nm.cancel(it.tag, it.id) }
            }
        }
    }
}
