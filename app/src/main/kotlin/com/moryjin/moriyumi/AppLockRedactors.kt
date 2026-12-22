package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.model.tr

/**
 * Pure, testable content redactors enforcing Stage 3P (P3-03):
 * When app-wide lock (`appLockEnabled`) is enabled, or when a note is secret/sealed,
 * neither notifications nor home-screen widgets may store or render note titles/excerpts.
 */
object NotificationRedactor {
    const val LOCKED_REMINDER_TITLE = "🔒 تذكير بملاحظة محمية"
    const val LOCKED_REMINDER_PREVIEW = "افتح فاليث للتحقق وعرض الملاحظة"
    const val LOCKED_PIN_TITLE = "🔒 ملاحظة محمية"
    const val LOCKED_PIN_PREVIEW = "اضغط لفتح الملاحظة بعد التحقق"

    fun buildReminderContent(
        note: NoteItem,
        nowMs: Long,
        appLockEnabled: Boolean,
    ): Pair<String, String> {
        val isSealedCapsule = (note.timeCapsuleUnlockAtMs ?: 0L) > nowMs
        val isPrivate = appLockEnabled || note.isSecretLocked || isSealedCapsule
        if (isPrivate) {
            return tr(LOCKED_REMINDER_TITLE) to tr(LOCKED_REMINDER_PREVIEW)
        }
        val title = deriveDisplayTitle(note.title, note.content)
        val preview = note.content.trim().take(160)
        return title to preview
    }

    fun buildStatusBarPinContent(
        note: NoteItem,
        nowMs: Long,
        appLockEnabled: Boolean,
    ): Pair<String, String> {
        val isSealed = (note.timeCapsuleUnlockAtMs ?: 0L) > nowMs
        val isPrivate = appLockEnabled || note.isSecretLocked || isSealed
        if (isPrivate) {
            return tr(LOCKED_PIN_TITLE) to tr(LOCKED_PIN_PREVIEW)
        }
        val title = deriveDisplayTitle(note.title, note.content)
        val body = if (note.checklistItems.isNotEmpty()) {
            val done = note.checklistItems.count { it.isDone }
            val previewItems = note.checklistItems.take(3).joinToString(" · ") {
                (if (it.isDone) "✓ " else "○ ") + it.text
            }
            "${tr("قائمة مهام")} ($done/${note.checklistItems.size}): $previewItems"
        } else {
            note.content.trim().take(180).ifBlank { tr("ملاحظة مثبتة في شريط الإشعارات") }
        }
        return title to body
    }
}

data class StickyWidgetPayload(
    val isRedacted: Boolean,
    val noteId: String?,
    val title: String,
    val body: String,
    val badge: String,
    val colorHex: String,
)

object WidgetRedactor {
    const val LOCKED_WIDGET_TITLE = "🔒 خزنة فاليث مقفلة"
    const val LOCKED_WIDGET_BODY = "افتح فاليث للوصول إلى ملاحظاتك"
    const val LOCKED_WIDGET_BADGE = "محمية"
    const val LOCKED_WIDGET_STATS = "🔒 الخزنة مقفلة"

    fun buildStickyWidgetPayload(
        notes: List<NoteItem>,
        appLockEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis(),
    ): StickyWidgetPayload? {
        if (appLockEnabled) {
            return StickyWidgetPayload(
                isRedacted = true,
                noteId = null,
                title = tr(LOCKED_WIDGET_TITLE),
                body = tr(LOCKED_WIDGET_BODY),
                badge = tr(LOCKED_WIDGET_BADGE),
                colorHex = "#A78BFA",
            )
        }
        val active = notes.filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val chosen = active.firstOrNull { it.isPinned && !it.colorHex.isNullOrBlank() }
            ?: active.firstOrNull { it.isPinned }
            ?: active.firstOrNull { !it.colorHex.isNullOrBlank() }
            ?: active.firstOrNull()
            ?: return null

        val title = deriveDisplayTitle(chosen.title, chosen.content)
        val body = if (chosen.checklistItems.isNotEmpty()) {
            chosen.checklistItems.take(5).joinToString("\n") {
                (if (it.isDone) "✓ " else "○ ") + it.text
            }
        } else {
            chosen.content.trim().take(210).ifBlank { tr("اضغط للكتابة...") }
        }
        val badge = if (chosen.checklistItems.isNotEmpty()) {
            val done = chosen.checklistItems.count { it.isDone }
            "☑️ $done/${chosen.checklistItems.size}"
        } else {
            chosen.moodEmoji ?: tr("📌 لاصقة")
        }
        return StickyWidgetPayload(
            isRedacted = false,
            noteId = chosen.id,
            title = title,
            body = body,
            badge = badge,
            colorHex = chosen.colorHex ?: "#38BDF8",
        )
    }
}
