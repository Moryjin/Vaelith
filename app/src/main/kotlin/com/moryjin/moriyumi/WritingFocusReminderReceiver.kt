package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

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
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Pure-offline Strict Focus Writing Timer leave-app reminder receiver.
 * Zero network permissions: uses local AlarmManager + high-priority local NotificationChannel.
 * When a writing focus session is active and the user leaves Moriyumi, fires persistent
 * recurring reminders after [graceMinutes] every [repeatMinutes] until the user returns
 * to the app or explicitly stops the session.
 */
class WritingFocusReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        when (intent?.action) {
            ACTION_STOP_SESSION -> {
                WritingFocusAlarmScheduler.stopSession(context)
            }
            ACTION_LEAVE_WARNING -> {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val active = prefs.getBoolean(KEY_ACTIVE, false)
                val inBg = prefs.getBoolean(KEY_IN_BACKGROUND, false)
                if (!active || !inBg) {
                    WritingFocusAlarmScheduler.cancelPendingAlarmsOnly(context)
                    return
                }
                val warningCount = prefs.getInt(KEY_WARNING_COUNT, 0) + 1
                prefs.edit().putInt(KEY_WARNING_COUNT, warningCount).apply()

                val customMsg = prefs.getString(KEY_CUSTOM_MESSAGE, "").orEmpty().trim()
                val todayWords = prefs.getInt(KEY_TODAY_WORDS, 0)
                val dailyGoal = prefs.getInt(KEY_DAILY_GOAL, 500).coerceAtLeast(50)
                val repeatMin = prefs.getInt(KEY_REPEAT_MIN, 2).coerceIn(1, 30)

                val pending = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        val appLockEnabled = runCatching {
                            com.moryjin.moriyumi.core.database.MoriyumiStorage(context.applicationContext)
                                .settings.first().securityEnabled
                        }.getOrDefault(true) // Fail closed on lock screen
                        postLeaveWarningNotification(
                            context = context,
                            warningCount = warningCount,
                            customMessage = if (appLockEnabled) "" else customMsg,
                            todayWords = todayWords,
                            dailyGoal = dailyGoal,
                            redacted = appLockEnabled,
                        )
                    } catch (_: Throwable) {
                        // Never crash background receiver
                    } finally {
                        pending.finish()
                    }
                }

                // Keep reminding relentlessly until the user comes back (capped at 20 consecutive alerts)
                if (warningCount < MAX_CONSECUTIVE_WARNINGS) {
                    WritingFocusAlarmScheduler.scheduleWarningAfterMinutes(context, repeatMin)
                }
            }
        }
    }

    private fun postLeaveWarningNotification(
        context: Context,
        warningCount: Int,
        customMessage: String,
        todayWords: Int,
        dailyGoal: Int,
        redacted: Boolean = false,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(context, WritingFocusReminderReceiver::class.java).apply {
            action = ACTION_STOP_SESSION
        }
        val stopPending = PendingIntent.getBroadcast(
            context,
            REQ_STOP_SESSION,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val defaultMessages = DEFAULT_RETURN_REMINDERS
        val headline = if (warningCount == 1) {
            tr("ارجع للكتابة الآن! مؤقت فاليث يعمل")
        } else {
            trf("تذكير #%1\$s — صفحتك بانتظارك في فاليث!", warningCount)
        }
        val bodyMessage = if (redacted) {
            tr("جلسة الكتابة نشطة داخل فاليث.")
        } else if (customMessage.isNotBlank()) {
            trf("%1\$s\nتقدمك اليوم: %2\$s / %3\$s كلمة", customMessage, todayWords, dailyGoal)
        } else {
            val picked = defaultMessages[(warningCount - 1) % defaultMessages.size]
            trf("%1\$s\nتقدمك اليوم: %2\$s / %3\$s كلمة", picked, todayWords, dailyGoal)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_vaelith)
            .setContentTitle(headline)
            .setContentText(
                when {
                    redacted -> tr("جلسة الكتابة نشطة داخل فاليث.")
                    customMessage.isNotBlank() -> customMessage
                    else -> defaultMessages[(warningCount - 1) % defaultMessages.size]
                },
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyMessage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(openPending)
            .addAction(0, tr("العودة للكتابة"), openPending)
            .addAction(0, tr("إيقاف المؤقت"), stopPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_ID = "moriyumi_writing_focus"
        const val NOTIFICATION_ID = 5101
        const val ACTION_LEAVE_WARNING = "com.moryjin.moriyumi.ACTION_FOCUS_LEAVE_WARNING"
        const val ACTION_STOP_SESSION = "com.moryjin.moriyumi.ACTION_FOCUS_STOP_SESSION"

        private const val REQ_ALARM = 5102
        private const val REQ_OPEN_APP = 5103
        private const val REQ_STOP_SESSION = 5104
        private const val MAX_CONSECUTIVE_WARNINGS = 20

        internal const val PREFS_NAME = "moriyumi_focus_state"
        internal const val KEY_ACTIVE = "session_active"
        internal const val KEY_IN_BACKGROUND = "is_in_background"
        internal const val KEY_WARNING_COUNT = "warning_count"
        internal const val KEY_GRACE_MIN = "grace_minutes"
        internal const val KEY_REPEAT_MIN = "repeat_minutes"
        internal const val KEY_CUSTOM_MESSAGE = "custom_message"
        internal const val KEY_TODAY_WORDS = "today_words"
        internal const val KEY_DAILY_GOAL = "daily_goal"

        val DEFAULT_RETURN_REMINDERS: List<String>
            get() = listOf(
                tr("أفكارك لا تزال حية — ارجع الآن واكتب بضعة أسطر قبل أن تبرد!"),
                tr("التشتيت لحظي، لكن ما تكتبه يبقى! عُد إلى فاليث وأكمل جلستك."),
                tr("مؤقت الكتابة الصارم يناديك — حافظ على سلسلتك اليومية ولا تنقطع!"),
                tr("خطوة واحدة صغيرة الآن تصنع فصلاً كاملاً — ارجع لصفحتك فوراً."),
            )

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        tr("مؤقت الكتابة الصارم"),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply {
                        description = tr("تنبيهات مستمرة تُعيدك إلى الكتابة عند مغادرة التطبيق أثناء جلسة التركيز")
                        enableVibration(true)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        internal fun alarmPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, WritingFocusReminderReceiver::class.java).apply {
                action = ACTION_LEAVE_WARNING
            }
            return PendingIntent.getBroadcast(
                context,
                REQ_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}

object WritingFocusAlarmScheduler {
    fun startSession(
        context: Context,
        graceMinutes: Int,
        repeatMinutes: Int,
        customMessage: String,
        todayWords: Int,
        dailyGoal: Int,
    ) {
        WritingFocusReminderReceiver.ensureNotificationChannel(context)
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(WritingFocusReminderReceiver.KEY_ACTIVE, true)
            .putBoolean(WritingFocusReminderReceiver.KEY_IN_BACKGROUND, false)
            .putInt(WritingFocusReminderReceiver.KEY_WARNING_COUNT, 0)
            .putInt(WritingFocusReminderReceiver.KEY_GRACE_MIN, graceMinutes.coerceIn(1, 30))
            .putInt(WritingFocusReminderReceiver.KEY_REPEAT_MIN, repeatMinutes.coerceIn(1, 30))
            .putString(WritingFocusReminderReceiver.KEY_CUSTOM_MESSAGE, customMessage.trim())
            .putInt(WritingFocusReminderReceiver.KEY_TODAY_WORDS, todayWords.coerceAtLeast(0))
            .putInt(WritingFocusReminderReceiver.KEY_DAILY_GOAL, dailyGoal.coerceAtLeast(50))
            .apply()
        cancelPendingAlarmsOnly(context)
        dismissNotification(context)
    }

    fun syncSessionMetadata(
        context: Context,
        graceMinutes: Int,
        repeatMinutes: Int,
        customMessage: String,
        todayWords: Int,
        dailyGoal: Int,
    ) {
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(WritingFocusReminderReceiver.KEY_GRACE_MIN, graceMinutes.coerceIn(1, 30))
            .putInt(WritingFocusReminderReceiver.KEY_REPEAT_MIN, repeatMinutes.coerceIn(1, 30))
            .putString(WritingFocusReminderReceiver.KEY_CUSTOM_MESSAGE, customMessage.trim())
            .putInt(WritingFocusReminderReceiver.KEY_TODAY_WORDS, todayWords.coerceAtLeast(0))
            .putInt(WritingFocusReminderReceiver.KEY_DAILY_GOAL, dailyGoal.coerceAtLeast(50))
            .apply()
    }

    fun stopSession(context: Context) {
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(WritingFocusReminderReceiver.KEY_ACTIVE, false)
            .putBoolean(WritingFocusReminderReceiver.KEY_IN_BACKGROUND, false)
            .putInt(WritingFocusReminderReceiver.KEY_WARNING_COUNT, 0)
            .apply()
        cancelPendingAlarmsOnly(context)
        dismissNotification(context)
    }

    fun onAppMovedToBackground(
        context: Context,
        graceMinutes: Int,
        repeatMinutes: Int,
        customMessage: String,
        todayWords: Int,
        dailyGoal: Int,
    ) {
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(WritingFocusReminderReceiver.KEY_ACTIVE, false)) return
        prefs.edit()
            .putBoolean(WritingFocusReminderReceiver.KEY_IN_BACKGROUND, true)
            .putInt(WritingFocusReminderReceiver.KEY_WARNING_COUNT, 0)
            .putInt(WritingFocusReminderReceiver.KEY_GRACE_MIN, graceMinutes.coerceIn(1, 30))
            .putInt(WritingFocusReminderReceiver.KEY_REPEAT_MIN, repeatMinutes.coerceIn(1, 30))
            .putString(WritingFocusReminderReceiver.KEY_CUSTOM_MESSAGE, customMessage.trim())
            .putInt(WritingFocusReminderReceiver.KEY_TODAY_WORDS, todayWords.coerceAtLeast(0))
            .putInt(WritingFocusReminderReceiver.KEY_DAILY_GOAL, dailyGoal.coerceAtLeast(50))
            .apply()
        scheduleWarningAfterMinutes(context, graceMinutes.coerceIn(1, 30))
    }

    fun onAppReturnedToForeground(context: Context): Int {
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        val count = prefs.getInt(WritingFocusReminderReceiver.KEY_WARNING_COUNT, 0)
        prefs.edit()
            .putBoolean(WritingFocusReminderReceiver.KEY_IN_BACKGROUND, false)
            .putInt(WritingFocusReminderReceiver.KEY_WARNING_COUNT, 0)
            .apply()
        cancelPendingAlarmsOnly(context)
        dismissNotification(context)
        return count
    }

    fun isPersistedSessionActive(context: Context): Boolean {
        val prefs = context.getSharedPreferences(WritingFocusReminderReceiver.PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(WritingFocusReminderReceiver.KEY_ACTIVE, false)
    }

    internal fun scheduleWarningAfterMinutes(context: Context, minutes: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = SystemClock.elapsedRealtime() + (minutes.coerceIn(1, 30) * 60_000L)
        val pi = WritingFocusReminderReceiver.alarmPendingIntent(context)
        am.cancel(pi)
        runCatching {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }
    }

    internal fun cancelPendingAlarmsOnly(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(WritingFocusReminderReceiver.alarmPendingIntent(context))
    }

    private fun dismissNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(WritingFocusReminderReceiver.NOTIFICATION_ID)
        }
    }
}
