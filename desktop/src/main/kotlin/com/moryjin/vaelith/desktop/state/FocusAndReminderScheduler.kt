package com.moryjin.vaelith.desktop.state

import com.moryjin.moriyumi.core.model.ReminderRepeat
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.vaelith.desktop.storage.DesktopVaultRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

data class FocusTimerState(
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val completedSessions: Int = 0,
)

data class DueReminderEvent(
    val noteId: String,
    val title: String,
    val scheduledAtMs: Long,
    val repeat: ReminderRepeat,
)

/**
 * Coordinates background due-note reminder dispatching (with `NONE`, `DAILY`, and `WEEKLY` repeats)
 * and the Pomodoro focus countdown timer.
 */
class FocusAndReminderScheduler(
    private val repo: DesktopVaultRepository,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val onReminderDue: (DueReminderEvent) -> Unit,
    private val onFocusComplete: (Int) -> Unit = {},
    private val onReminderRescheduled: (noteId: String, nextReminderAtMs: Long?) -> Unit = { _, _ -> },
) : AutoCloseable {

    private val _focusState = MutableStateFlow(FocusTimerState())
    val focusState: StateFlow<FocusTimerState> = _focusState.asStateFlow()

    private val stateLock = Any()
    private val reminderMutex = Mutex()
    private var focusLoopJob: Job? = null
    private var reminderLoopJob: Job? = null
    private var closed: Boolean = false

    fun startLoop() {
        synchronized(stateLock) {
            if (closed) return
            if (focusLoopJob?.isActive != true) {
                focusLoopJob = scope.launch {
                    while (isActive) {
                        delay(FOCUS_TICK_MS)
                        tickFocusSecond()
                    }
                }
            }
            if (reminderLoopJob?.isActive != true) {
                reminderLoopJob = scope.launch {
                    while (isActive) {
                        runCatching { checkDueRemindersOnce() }
                        delay(REMINDER_POLL_INTERVAL_MS)
                    }
                }
            }
        }
    }

    suspend fun checkDueRemindersOnce(): List<DueReminderEvent> = reminderMutex.withLock {
        if (synchronized(stateLock) { closed }) return@withLock emptyList()

        val now = nowMs()
        val activeNotes = repo.getAllActiveNotesOnce(unlockSecrets = false)
        val firedEvents = mutableListOf<DueReminderEvent>()

        for (note in activeNotes) {
            if (note.isTrashed) continue
            val scheduledAt = note.reminderAtMs ?: continue
            if (scheduledAt > now) continue

            val nextReminderAtMs: Long? = when (note.reminderRepeat) {
                ReminderRepeat.NONE -> null
                ReminderRepeat.DAILY -> advancePastNow(scheduledAt, now, DAILY_INTERVAL_MS)
                ReminderRepeat.WEEKLY -> advancePastNow(scheduledAt, now, WEEKLY_INTERVAL_MS)
            }

            // Targeted column update so background reminder firing NEVER overwrites live note edits!
            repo.updateNoteReminderAt(note.id, nextReminderAtMs)
            runCatching { onReminderRescheduled(note.id, nextReminderAtMs) }

            val isSealedCapsule = note.timeCapsuleUnlockAtMs != null && note.timeCapsuleUnlockAtMs!! > now
            val displayTitle = when {
                note.isSecretLocked -> "ملاحظة سرّية"
                isSealedCapsule -> "كبسولة زمنية مغلقة"
                else -> deriveDisplayTitle(note.title, note.content)
            }
            val event = DueReminderEvent(
                noteId = note.id,
                title = displayTitle,
                scheduledAtMs = scheduledAt,
                repeat = note.reminderRepeat,
            )
            firedEvents.add(event)
            runCatching { onReminderDue(event) }
        }

        firedEvents
    }

    fun setFocusMinutes(minutes: Int) {
        val clampedSeconds = minutes.coerceIn(MIN_FOCUS_MINUTES, MAX_FOCUS_MINUTES) * 60
        synchronized(stateLock) {
            val current = _focusState.value
            _focusState.value = current.copy(
                totalSeconds = clampedSeconds,
                remainingSeconds = clampedSeconds,
                isRunning = false,
            )
        }
    }

    fun startFocus() {
        synchronized(stateLock) {
            if (closed) return
            val current = _focusState.value
            val startFrom = if (current.remainingSeconds <= 0) current.totalSeconds else current.remainingSeconds
            _focusState.value = current.copy(
                remainingSeconds = startFrom,
                isRunning = true,
            )
        }
    }

    fun pauseFocus() {
        synchronized(stateLock) {
            val current = _focusState.value
            if (!current.isRunning) return
            _focusState.value = current.copy(isRunning = false)
        }
    }

    fun resetFocus() {
        synchronized(stateLock) {
            val current = _focusState.value
            _focusState.value = current.copy(
                remainingSeconds = current.totalSeconds,
                isRunning = false,
            )
        }
    }

    fun formattedCountdown(): String? {
        val state = _focusState.value
        val activeOrPausedMidSession = state.isRunning ||
            (state.remainingSeconds in 1 until state.totalSeconds)
        if (!activeOrPausedMidSession) return null
        val mins = state.remainingSeconds / 60
        val secs = state.remainingSeconds % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    override fun close() {
        val jobsToCancel = synchronized(stateLock) {
            if (closed) return
            closed = true
            val jobs = listOfNotNull(focusLoopJob, reminderLoopJob)
            focusLoopJob = null
            reminderLoopJob = null
            val current = _focusState.value
            if (current.isRunning) {
                _focusState.value = current.copy(isRunning = false)
            }
            jobs
        }
        jobsToCancel.forEach { it.cancel() }
    }

    private fun tickFocusSecond() {
        var completedSessionCount: Int? = null
        synchronized(stateLock) {
            if (closed) return
            val current = _focusState.value
            if (!current.isRunning) return

            val nextRemaining = (current.remainingSeconds - 1).coerceAtLeast(0)
            if (nextRemaining == 0) {
                val nextCompleted = current.completedSessions + 1
                _focusState.value = current.copy(
                    remainingSeconds = 0,
                    isRunning = false,
                    completedSessions = nextCompleted,
                )
                completedSessionCount = nextCompleted
            } else {
                _focusState.value = current.copy(remainingSeconds = nextRemaining)
            }
        }
        completedSessionCount?.let { count ->
            runCatching { onFocusComplete(count) }
        }
    }

    companion object {
        private const val FOCUS_TICK_MS = 1_000L
        private const val REMINDER_POLL_INTERVAL_MS = 15_000L
        private const val DAILY_INTERVAL_MS = 86_400_000L
        private const val WEEKLY_INTERVAL_MS = 604_800_000L
        private const val MIN_FOCUS_MINUTES = 1
        private const val MAX_FOCUS_MINUTES = 180

        internal fun advancePastNow(scheduledAtMs: Long, nowMs: Long, intervalMs: Long): Long {
            if (intervalMs <= 0L) return scheduledAtMs
            if (scheduledAtMs > nowMs) return scheduledAtMs
            val steps = ((nowMs - scheduledAtMs) / intervalMs) + 1L
            return scheduledAtMs + steps * intervalMs
        }
    }
}
