package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle

private const val STICKY_WIDGET_PREFS = "moriyumi_sticky_widget_v7"

/**
 * Moriyumi v7.0 «رين» (Ren) — ColorNote-inspired Mori Glass Sticky Note Home Widget.
 * Displays the user's pinned or latest colored note / checklist right on Android Home Screen.
 */
class MoriyumiStickyNoteWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.applyLocale(
            context,
            com.moryjin.moriyumi.core.ui.i18n.VaelithAndroidI18n.readSavedLanguageTag(context),
        )
        val prefs = context.getSharedPreferences(STICKY_WIDGET_PREFS, Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean(KEY_APP_LOCKED, false)
        val noteId = if (isLocked) null else prefs.getString(KEY_NOTE_ID, null)
        val title = if (isLocked) tr(WidgetRedactor.LOCKED_WIDGET_TITLE) else (prefs.getString(KEY_TITLE, tr("ملاحظة لاصقة — فاليث")) ?: tr("ملاحظة لاصقة"))
        val body = if (isLocked) tr(WidgetRedactor.LOCKED_WIDGET_BODY) else (prefs.getString(KEY_BODY, tr("ثبّت أي ملاحظة ملونة أو قائمة مهام لتظهر هنا فوراً")) ?: "")
        val badge = if (isLocked) tr(WidgetRedactor.LOCKED_WIDGET_BADGE) else (prefs.getString(KEY_BADGE, "VÆLITH") ?: "VÆLITH")
        val colorHex = if (isLocked) "#A78BFA" else (prefs.getString(KEY_COLOR_HEX, "#38BDF8") ?: "#38BDF8")

        val bgBmp = renderStickyBackdrop(colorHex)
        try {
            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_moriyumi_sticky)
                views.setImageViewBitmap(R.id.widget_sticky_bg, bgBmp)
                views.setTextViewText(R.id.widget_sticky_title, title)
                views.setTextViewText(R.id.widget_sticky_badge, badge)
                views.setTextViewText(R.id.widget_sticky_body, body)

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    when {
                        isLocked -> {
                            // Locked vault: simply open the app to the lock screen without spawning a blank note on unlock
                            action = Intent.ACTION_MAIN
                        }
                        !noteId.isNullOrBlank() -> {
                            action = MainActivity.ACTION_OPEN_NOTE
                            putExtra(MainActivity.EXTRA_OPEN_NOTE_ID, noteId)
                        }
                        else -> {
                            action = MoriyumiQuickNoteWidget.ACTION_QUICK_NEW_NOTE
                        }
                    }
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    307,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_sticky_root, pending)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        } finally {
            if (!bgBmp.isRecycled) bgBmp.recycle()
        }
    }

    private fun renderStickyBackdrop(colorHex: String): Bitmap {
        val w = 420
        val h = 300
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val accent = runCatching { Color.parseColor(colorHex) }.getOrDefault(Color.parseColor("#38BDF8"))
        val topTint = Color.argb(
            238,
            (Color.red(accent) * 0.28f + 9).toInt().coerceIn(0, 255),
            (Color.green(accent) * 0.28f + 16).toInt().coerceIn(0, 255),
            (Color.blue(accent) * 0.28f + 30).toInt().coerceIn(0, 255),
        )
        val bottomTint = Color.parseColor("#EE081224")
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), topTint, bottomTint, Shader.TileMode.CLAMP)
        }
        val rect = RectF(4f, 4f, w - 4f, h - 4f)
        canvas.drawRoundRect(rect, 34f, 34f, bgPaint)

        // Top colored Mori Glass ribbon
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRoundRect(RectF(24f, 12f, w - 24f, 20f), 4f, 4f, ribbonPaint)

        // Specular rim
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            color = Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent))
        }
        canvas.drawRoundRect(rect, 34f, 34f, rimPaint)
        return bmp
    }

    companion object {
        private const val KEY_NOTE_ID = "note_id"
        private const val KEY_TITLE = "title"
        private const val KEY_BODY = "body"
        private const val KEY_BADGE = "badge"
        private const val KEY_COLOR_HEX = "color_hex"
        private const val KEY_APP_LOCKED = "app_locked"

        fun refreshFromNotes(context: Context, notes: List<NoteItem>, appLockEnabled: Boolean = false) {
            val prefs = context.getSharedPreferences(STICKY_WIDGET_PREFS, Context.MODE_PRIVATE)
            val payload = WidgetRedactor.buildStickyWidgetPayload(notes, appLockEnabled)
            if (payload == null) {
                prefs.edit().clear().apply()
            } else if (payload.isRedacted) {
                // Stage 3P (P3-03): scrub all cached plaintext when App Lock is enabled
                prefs.edit()
                    .clear()
                    .putBoolean(KEY_APP_LOCKED, true)
                    .apply()
            } else {
                prefs.edit()
                    .putBoolean(KEY_APP_LOCKED, false)
                    .putString(KEY_NOTE_ID, payload.noteId)
                    .putString(KEY_TITLE, payload.title)
                    .putString(KEY_BODY, payload.body)
                    .putString(KEY_BADGE, payload.badge)
                    .putString(KEY_COLOR_HEX, payload.colorHex)
                    .apply()
            }

            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, MoriyumiStickyNoteWidget::class.java))
            if (ids.isNotEmpty()) {
                val updateIntent = Intent(context, MoriyumiStickyNoteWidget::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                context.sendBroadcast(updateIntent)
            }
        }
    }
}
