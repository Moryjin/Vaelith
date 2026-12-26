package com.moryjin.moriyumi.viewmodel

import android.content.Context
import android.os.SystemClock
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.WritingFocusAlarmScheduler
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.GamificationState
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Isolated coordinator for the Strict Focus Writing Timer, daily word-goal
 * celebrations, and onboarding tour state.
 */
internal class FocusAndTourCoordinator(
    private val appContext: Context,
    private val storage: MoriyumiStorage,
    private val scope: CoroutineScope,
    private val settingsFlow: StateFlow<MoriyumiSettings>,
    private val gamificationFlow: StateFlow<GamificationState>,
    private val todayDateKeyProvider: () -> String,
) {
    private val _focusSession = MutableStateFlow(MoriyumiViewModel.FocusSessionUiState())
    val focusSession: StateFlow<MoriyumiViewModel.FocusSessionUiState> = _focusSession.asStateFlow()

    private val _dailyGoalBannerMessage = MutableStateFlow<String?>(null)
    val dailyGoalBannerMessage: StateFlow<String?> = _dailyGoalBannerMessage.asStateFlow()

    private var focusTickerJob: Job? = null
    private var focusStartedElapsedMs: Long = 0L

    init {
        // Reconcile orphaned focus alarm left active across process death so background alerts don't fire while UI shows inactive
        if (WritingFocusAlarmScheduler.isPersistedSessionActive(appContext)) {
            WritingFocusAlarmScheduler.stopSession(appContext)
        }
    }

    fun setDailyGoalBanner(message: String?) {
        _dailyGoalBannerMessage.value = message
    }

    fun dismissDailyGoalBanner() {
        _dailyGoalBannerMessage.value = null
    }

    fun addSessionWords(addedWords: Int) {
        if (addedWords > 0 && _focusSession.value.isActive) {
            _focusSession.value = _focusSession.value.copy(
                sessionWordsWritten = _focusSession.value.sessionWordsWritten + addedWords,
            )
            syncFocusPrefsWithCurrentState()
        }
    }

    fun startFocusWritingSession() {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()
        focusStartedElapsedMs = nowElapsed
        val s = settingsFlow.value
        val g = gamificationFlow.value
        val todayWords = g.wordsWrittenOn(todayDateKeyProvider())
        WritingFocusAlarmScheduler.startSession(
            context = appContext,
            graceMinutes = s.focusLeaveGraceMinutes,
            repeatMinutes = s.focusRepeatWarningMinutes,
            customMessage = s.focusCustomReturnMessage,
            todayWords = todayWords,
            dailyGoal = g.dailyWordGoal,
        )
        _focusSession.value = MoriyumiViewModel.FocusSessionUiState(
            isActive = true,
            startedAtMs = nowWall,
            elapsedSeconds = 0L,
            sessionWordsWritten = 0,
            lastReturnWarningsCount = 0,
        )
        startFocusTicker(nowElapsed)
    }

    fun stopFocusWritingSession() {
        focusTickerJob?.cancel()
        focusTickerJob = null
        WritingFocusAlarmScheduler.stopSession(appContext)
        _focusSession.value = MoriyumiViewModel.FocusSessionUiState(isActive = false)
    }

    fun onAppMovedToBackground() {
        if (!_focusSession.value.isActive) return
        val s = settingsFlow.value
        val g = gamificationFlow.value
        WritingFocusAlarmScheduler.onAppMovedToBackground(
            context = appContext,
            graceMinutes = s.focusLeaveGraceMinutes,
            repeatMinutes = s.focusRepeatWarningMinutes,
            customMessage = s.focusCustomReturnMessage,
            todayWords = g.wordsWrittenOn(todayDateKeyProvider()),
            dailyGoal = g.dailyWordGoal,
        )
    }

    fun onAppReturnedToForeground() {
        val persistedActive = WritingFocusAlarmScheduler.isPersistedSessionActive(appContext)
        val warningsFired = WritingFocusAlarmScheduler.onAppReturnedToForeground(appContext)
        if (_focusSession.value.isActive && !persistedActive) {
            stopFocusWritingSession()
        } else if (_focusSession.value.isActive && warningsFired > 0) {
            _focusSession.value = _focusSession.value.copy(lastReturnWarningsCount = warningsFired)
        }
    }

    fun updateFocusTimerSettings(
        graceMinutes: Int,
        repeatMinutes: Int,
        customReturnMessage: String,
    ) {
        val safeGrace = graceMinutes.coerceIn(1, 30)
        val safeRepeat = repeatMinutes.coerceIn(1, 30)
        val cleanMsg = customReturnMessage.trim().take(240)
        scope.launch {
            storage.updateSettings {
                it.copy(
                    focusLeaveGraceMinutes = safeGrace,
                    focusRepeatWarningMinutes = safeRepeat,
                    focusCustomReturnMessage = cleanMsg,
                )
            }
            if (_focusSession.value.isActive) {
                val g = gamificationFlow.value
                WritingFocusAlarmScheduler.syncSessionMetadata(
                    context = appContext,
                    graceMinutes = safeGrace,
                    repeatMinutes = safeRepeat,
                    customMessage = cleanMsg,
                    todayWords = g.wordsWrittenOn(todayDateKeyProvider()),
                    dailyGoal = g.dailyWordGoal,
                )
            }
        }
    }

    fun updateDailyGoalSettings(
        dailyWordGoal: Int,
        autoIncreaseEnabled: Boolean,
        increaseStep: Int,
        increaseEveryDays: Int,
    ) {
        scope.launch {
            storage.updateGamification { cur ->
                MoriyumiGamificationEngine.updateDailyGoalConfig(
                    current = cur,
                    dailyWordGoal = dailyWordGoal,
                    autoIncreaseEnabled = autoIncreaseEnabled,
                    increaseStep = increaseStep,
                    increaseEveryDays = increaseEveryDays,
                )
            }
            if (_focusSession.value.isActive) {
                syncFocusPrefsWithCurrentState()
            }
        }
    }

    fun completeOnboardingTour() {
        scope.launch {
            storage.updateSettings { it.copy(hasCompletedOnboardingTour = true) }
        }
    }

    fun replayOnboardingTour() {
        scope.launch {
            storage.updateSettings { it.copy(hasCompletedOnboardingTour = false) }
        }
    }

    private fun startFocusTicker(startedElapsedMs: Long) {
        focusTickerJob?.cancel()
        focusTickerJob = scope.launch {
            while (_focusSession.value.isActive) {
                val elapsed = ((SystemClock.elapsedRealtime() - startedElapsedMs) / 1000L).coerceAtLeast(0L)
                _focusSession.value = _focusSession.value.copy(elapsedSeconds = elapsed)
                delay(1_000L)
            }
        }
    }

    fun syncFocusPrefsWithCurrentState() {
        val s = settingsFlow.value
        val g = gamificationFlow.value
        WritingFocusAlarmScheduler.syncSessionMetadata(
            context = appContext,
            graceMinutes = s.focusLeaveGraceMinutes,
            repeatMinutes = s.focusRepeatWarningMinutes,
            customMessage = s.focusCustomReturnMessage,
            todayWords = g.wordsWrittenOn(todayDateKeyProvider()),
            dailyGoal = g.dailyWordGoal,
        )
    }
}
