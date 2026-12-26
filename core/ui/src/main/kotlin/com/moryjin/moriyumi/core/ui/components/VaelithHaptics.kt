package com.moryjin.moriyumi.core.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset

/**
 * VÆLITH 1.2 «NEON» — Semantic Haptics Engine (`W1.3`).
 *
 * Maps tactile actions (tick, confirm, reject, swipe threshold) to native Android
 * `HapticFeedbackConstants` with strict `SDK_INT` guards (API 24–36) and full respect
 * for [VaelithHapticsPreset.OFF]. Never vibrates during ordinary scrolling.
 */
object VaelithHaptics {

    fun tick(view: View, preset: VaelithHapticsPreset = VaelithHapticsPreset.SOFT) {
        if (preset == VaelithHapticsPreset.OFF) return
        val constant = if (preset == VaelithHapticsPreset.CRISP) {
            HapticFeedbackConstants.KEYBOARD_TAP
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }

    fun confirm(view: View, preset: VaelithHapticsPreset = VaelithHapticsPreset.SOFT) {
        if (preset == VaelithHapticsPreset.OFF) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(constant)
    }

    fun reject(view: View, preset: VaelithHapticsPreset = VaelithHapticsPreset.SOFT) {
        if (preset == VaelithHapticsPreset.OFF) return
        val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(constant)
    }

    fun gestureThreshold(view: View, preset: VaelithHapticsPreset = VaelithHapticsPreset.SOFT) {
        if (preset == VaelithHapticsPreset.OFF) return
        val constant = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 ->
                HapticFeedbackConstants.TEXT_HANDLE_MOVE
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    }
}
