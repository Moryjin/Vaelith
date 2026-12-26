package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class MoriyumiQuickNoteWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean(KEY_APP_LOCKED, false)
        val noteCount = if (isLocked) 0 else prefs.getInt(KEY_NOTE_COUNT, 0)
        val streak = if (isLocked) 0 else prefs.getInt(KEY_STREAK, 0)
        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_moriyumi_quick_note)
            views.setTextViewText(
                R.id.widget_moriyumi_stats,
                when {
                    isLocked -> tr(WidgetRedactor.LOCKED_WIDGET_STATS)
                    noteCount > 0 -> trf("%1\$s ملاحظة · التزام %2\$s يوم", noteCount, streak)
                    else -> tr("مرسم فاليث جاهز")
                },
            )
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                101,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_moriyumi_root, openPending)

            val newNoteIntent = Intent(context, MainActivity::class.java).apply {
                action = if (isLocked) Intent.ACTION_MAIN else ACTION_QUICK_NEW_NOTE
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val newNotePending = PendingIntent.getActivity(
                context,
                102,
                newNoteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_moriyumi_new_btn, newNotePending)

            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        const val ACTION_QUICK_NEW_NOTE = "com.moryjin.moriyumi.ACTION_QUICK_NEW_NOTE"
        private const val PREFS_NAME = "moriyumi_widget_cache"
        private const val KEY_NOTE_COUNT = "note_count"
        private const val KEY_STREAK = "streak_days"
        private const val KEY_APP_LOCKED = "app_locked"

        fun refreshAll(context: Context, noteCount: Int, streakDays: Int, appLockEnabled: Boolean = false) {
            runCatching {
                val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                if (appLockEnabled) {
                    editor.clear().putBoolean(KEY_APP_LOCKED, true)
                } else {
                    editor.putBoolean(KEY_APP_LOCKED, false)
                        .putInt(KEY_NOTE_COUNT, noteCount)
                        .putInt(KEY_STREAK, streakDays)
                }
                editor.apply()
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, MoriyumiQuickNoteWidget::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, MoriyumiQuickNoteWidget::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
