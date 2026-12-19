package com.moryjin.moriyumi.viewmodel

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Context
import android.os.SystemClock
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.MoriyumiVisualWidgets
import com.moryjin.moriyumi.NoteReminderScheduler
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher

/**
 * Isolated security, App Lock, monotonic PIN lockout, biometric cipher unlock,
 * and per-note secret encryption coordinator extracted from MoriyumiViewModel.
 */
internal class SecurityLockCoordinator(
    private val appContext: Context,
    private val storage: MoriyumiStorage,
    private val scope: CoroutineScope,
    private val settingsFlow: StateFlow<MoriyumiSettings>,
    private val onRefreshStickyWidget: () -> Unit,
    private val onDecoySessionChanged: (Boolean) -> Unit = {},
) {
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isDecoySessionActive = MutableStateFlow(false)
    val isDecoySessionActive: StateFlow<Boolean> = _isDecoySessionActive.asStateFlow()

    private fun setDecoySession(active: Boolean) {
        _isDecoySessionActive.value = active
        onDecoySessionChanged(active)
    }

    @Volatile
    private var lastInteractionMs: Long = System.currentTimeMillis()

    fun setInitialLocked(locked: Boolean) {
        _isLocked.value = locked
    }

    fun recordUserActivity() {
        lastInteractionMs = System.currentTimeMillis()
    }

    fun checkAutoLockOnResume() {
        val s = settingsFlow.value
        if (MoriyumiSecurityEngine.shouldAutoLock(s.securityEnabled, lastInteractionMs, System.currentTimeMillis(), s.autoLockMinutes)) {
            lockNow()
        }
    }

    fun onAppMovedToBackground() {
        val s = settingsFlow.value
        if (s.securityEnabled) {
            if (s.autoLockMinutes <= 0) {
                lockNow()
            } else {
                lastInteractionMs = System.currentTimeMillis()
            }
        }
    }

    fun lockNow() {
        if (settingsFlow.value.securityEnabled) {
            setDecoySession(false)
            _isLocked.value = true
            storage.secretKeyManager.wipeActiveDek()
            MoriyumiVisualWidgets.refreshAll(
                context = appContext,
                activeNotes = emptyList(),
                claimedTreeIds = emptySet(),
                streakDays = 0,
                appLockEnabled = true,
            )
        }
    }

    fun unlockWithBiometricSuccess(
        authenticatedCipher: Cipher? = null,
        onResult: ((Boolean) -> Unit)? = null,
    ) {
        scope.launch(Dispatchers.Default) {
            val bioWrappedExists = storage.secretKeyManager.hasBiometricWrappedDek()
            val dekOk = when {
                authenticatedCipher != null -> storage.secretKeyManager.unlockWithBiometricCipher(authenticatedCipher)
                bioWrappedExists -> false // Fail closed: never bypass hardware CryptoObject when DEK is wrapped
                else -> true
            }
            if (!dekOk) {
                withContext(Dispatchers.Main) { onResult?.invoke(false) }
                return@launch
            }
            storage.updateSettings {
                it.copy(failedPinAttempts = 0, pinLockoutUntilMs = 0L, pinLockoutUntilElapsedMs = 0L)
            }
            if (storage.secretKeyManager.isUnlocked()) {
                storage.migrateLegacyPlaintextSecretNotes()
            }
            lastInteractionMs = System.currentTimeMillis()
            setDecoySession(false)
            _isLocked.value = false
            withContext(Dispatchers.Main) { onResult?.invoke(true) }
        }
    }

    private fun remainingLockoutMs(s: MoriyumiSettings, nowWallMs: Long, nowElapsedMs: Long): Long =
        MoriyumiSecurityEngine.computeEffectiveLockoutRemainingMs(
            failedAttempts = s.failedPinAttempts,
            lockoutUntilWallMs = s.pinLockoutUntilMs,
            lockoutUntilElapsedMs = s.pinLockoutUntilElapsedMs,
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
        )

    suspend fun verifyPinAndUnlock(pin: String): MoriyumiViewModel.PinVerifyResult = withContext(Dispatchers.Default) {
        val s = settingsFlow.value
        val nowMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val remLockMs = remainingLockoutMs(s, nowMs, nowElapsedMs)
        if (remLockMs > 0L) {
            val remSec = ((remLockMs + 999L) / 1000L).coerceAtLeast(1L)
            return@withContext MoriyumiViewModel.PinVerifyResult(
                success = false,
                errorMessage = trf("تم تقييد المحاولات مؤقتاً — انتظر %1\$s ثانية", remSec),
                lockoutRemainingSec = remSec,
            )
        }
        val ok = MoriyumiSecurityEngine.verifyPin(pin, s.pinSaltHex, s.pinHashHex)
        if (ok) {
            val upgradedHash = if (MoriyumiSecurityEngine.needsPinHashUpgrade(s.pinHashHex)) {
                MoriyumiSecurityEngine.hashPin(pin, s.pinSaltHex)
            } else {
                s.pinHashHex
            }
            val recommendUpgrade = MoriyumiSecurityEngine.isLegacyShortPin(pin)
            storage.updateSettings {
                it.copy(
                    pinHashHex = upgradedHash,
                    failedPinAttempts = 0,
                    pinLockoutUntilMs = 0L,
                    pinLockoutUntilElapsedMs = 0L,
                    pinUpgradeRecommended = recommendUpgrade,
                )
            }
            storage.secretKeyManager.unlockWithPin(pin)
            if (s.biometricEnabled) {
                storage.secretKeyManager.syncBiometricWrappedDek()
            }
            storage.migrateLegacyPlaintextSecretNotes()
            lastInteractionMs = System.currentTimeMillis()
            setDecoySession(false)
            _isLocked.value = false
            MoriyumiViewModel.PinVerifyResult(success = true)
        } else {
            val isDecoyMatch = s.decoyPinSaltHex.isNotBlank() && s.decoyPinHashHex.isNotBlank() &&
                MoriyumiSecurityEngine.verifyPin(pin, s.decoyPinSaltHex, s.decoyPinHashHex)
            if (isDecoyMatch) {
                storage.secretKeyManager.wipeActiveDek()
                storage.updateSettings {
                    it.copy(failedPinAttempts = 0, pinLockoutUntilMs = 0L, pinLockoutUntilElapsedMs = 0L)
                }
                lastInteractionMs = System.currentTimeMillis()
                setDecoySession(true)
                _isLocked.value = false
                return@withContext MoriyumiViewModel.PinVerifyResult(success = true)
            }
            val nextFails = s.failedPinAttempts + 1
            val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
            val lockUntil = if (lockMs > 0L) nowMs + lockMs else 0L
            val lockUntilElapsed = if (lockMs > 0L) nowElapsedMs + lockMs else 0L
            storage.updateSettings {
                it.copy(
                    failedPinAttempts = nextFails,
                    pinLockoutUntilMs = lockUntil,
                    pinLockoutUntilElapsedMs = lockUntilElapsed,
                )
            }
            val remSec = lockMs / 1000L
            val msg = if (remSec > 0L) {
                trf("الرمز غير صحيح — تم القفل المؤقت لمدة %1\$s ثانية", remSec)
            } else {
                tr("الرمز السري غير صحيح")
            }
            MoriyumiViewModel.PinVerifyResult(success = false, errorMessage = msg, lockoutRemainingSec = remSec)
        }
    }

    suspend fun verifySecretNoteAccess(pin: String): MoriyumiViewModel.PinVerifyResult = withContext(Dispatchers.Default) {
        val s = settingsFlow.value
        if (!s.securityEnabled) {
            val provisioned = storage.secretKeyManager.getOrProvisionActiveDekForWrite()
            val ok = provisioned != null
            MoriyumiSecurityEngine.wipe(provisioned)
            if (ok) storage.migrateLegacyPlaintextSecretNotes()
            return@withContext if (ok) {
                MoriyumiViewModel.PinVerifyResult(true)
            } else {
                MoriyumiViewModel.PinVerifyResult(false, tr("تعذر فتح خزنة الجهاز الآمنة"))
            }
        }
        verifyPinAndUnlock(pin)
    }

    suspend fun unlockSecretVaultWithDeviceKeystore(): Boolean = withContext(Dispatchers.Default) {
        if (settingsFlow.value.securityEnabled) return@withContext false
        val provisioned = storage.secretKeyManager.getOrProvisionActiveDekForWrite()
        val ok = provisioned != null
        MoriyumiSecurityEngine.wipe(provisioned)
        if (ok) storage.migrateLegacyPlaintextSecretNotes()
        ok
    }

    suspend fun loadUnlockedNote(noteId: String): Result<NoteItem?> = withContext(Dispatchers.IO) {
        storage.getUnlockedNoteById(noteId)
    }

    suspend fun configurePinLock(
        newPin: String,
        biometricEnabled: Boolean,
        autoLockMinutes: Int,
        currentPin: String? = null,
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val s = settingsFlow.value
            if (s.securityEnabled) {
                require(!currentPin.isNullOrBlank()) { tr("يرجى إدخال الرمز السري الحالي أولاً") }
                val nowMs = System.currentTimeMillis()
                val nowElapsedMs = SystemClock.elapsedRealtime()
                val remLockMs = remainingLockoutMs(s, nowMs, nowElapsedMs)
                require(remLockMs <= 0L) {
                    val rem = ((remLockMs + 999L) / 1000L).coerceAtLeast(1L)
                    trf("تم تقييد المحاولات مؤقتاً — انتظر %1\$s ثانية", rem)
                }
                val verified = MoriyumiSecurityEngine.verifyPin(currentPin, s.pinSaltHex, s.pinHashHex)
                if (!verified) {
                    val nextFails = s.failedPinAttempts + 1
                    val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
                    storage.updateSettings {
                        it.copy(
                            failedPinAttempts = nextFails,
                            pinLockoutUntilMs = if (lockMs > 0L) nowMs + lockMs else 0L,
                            pinLockoutUntilElapsedMs = if (lockMs > 0L) nowElapsedMs + lockMs else 0L,
                        )
                    }
                    error(tr("الرمز السري الحالي غير صحيح"))
                }
                storage.secretKeyManager.unlockWithPin(currentPin)
            }
            require(MoriyumiSecurityEngine.validateNewPin(newPin)) {
                trf("الرمز السري الجديد يجب أن يتكون من %1\$s أرقام على الأقل", MoriyumiSecurityEngine.MIN_NEW_PIN_LENGTH)
            }
            val salt = MoriyumiSecurityEngine.generateSaltHex(16)
            val hash = MoriyumiSecurityEngine.hashPin(newPin, salt)
            storage.secretKeyManager.configurePinProtection(newPin)
            if (biometricEnabled) {
                storage.secretKeyManager.syncBiometricWrappedDek()
            }
            storage.updateSettings {
                it.copy(
                    securityEnabled = true,
                    biometricEnabled = biometricEnabled,
                    autoLockMinutes = autoLockMinutes,
                    pinSaltHex = salt,
                    pinHashHex = hash,
                    failedPinAttempts = 0,
                    pinLockoutUntilMs = 0L,
                    pinLockoutUntilElapsedMs = 0L,
                    pinUpgradeRecommended = false,
                )
            }
            storage.migrateLegacyPlaintextSecretNotes()
            lastInteractionMs = System.currentTimeMillis()
            MoriyumiVisualWidgets.refreshAll(appContext, emptyList(), emptySet(), 0, appLockEnabled = true)
        }
    }

    suspend fun disableSecurityLock(currentPin: String): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val s = settingsFlow.value
            if (s.securityEnabled) {
                val nowMs = System.currentTimeMillis()
                val nowElapsedMs = SystemClock.elapsedRealtime()
                val remLockMs = remainingLockoutMs(s, nowMs, nowElapsedMs)
                require(remLockMs <= 0L) {
                    val rem = ((remLockMs + 999L) / 1000L).coerceAtLeast(1L)
                    trf("تم تقييد المحاولات مؤقتاً — انتظر %1\$s ثانية", rem)
                }
                require(currentPin.isNotBlank()) { tr("أدخل الرمز السري الحالي لإيقاف القفل") }
                val ok = MoriyumiSecurityEngine.verifyPin(currentPin, s.pinSaltHex, s.pinHashHex)
                if (!ok) {
                    val nextFails = s.failedPinAttempts + 1
                    val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
                    storage.updateSettings {
                        it.copy(
                            failedPinAttempts = nextFails,
                            pinLockoutUntilMs = if (lockMs > 0L) nowMs + lockMs else 0L,
                            pinLockoutUntilElapsedMs = if (lockMs > 0L) nowElapsedMs + lockMs else 0L,
                        )
                    }
                    error(tr("الرمز السري الحالي غير صحيح"))
                }
                storage.secretKeyManager.unlockWithPin(currentPin)
                storage.secretKeyManager.downgradePinToDeviceKeystore()
            }
            storage.updateSettings {
                it.copy(
                    securityEnabled = false,
                    biometricEnabled = false,
                    pinSaltHex = "",
                    pinHashHex = "",
                    failedPinAttempts = 0,
                    pinLockoutUntilMs = 0L,
                    pinLockoutUntilElapsedMs = 0L,
                    pinUpgradeRecommended = false,
                )
            }
            _isLocked.value = false
            onRefreshStickyWidget()
        }
    }

    suspend fun enableRecoveryKey(): Result<String> = withContext(Dispatchers.Default) {
        storage.secretKeyManager.enableOptionalRecoveryKey().onSuccess {
            storage.updateSettings { s -> s.copy(recoveryKeyEnabled = true) }
        }
    }

    suspend fun recoverVaultWithRecoveryKey(recoveryKey: String, newPin: String): Result<Unit> =
        withContext(Dispatchers.Default) {
            storage.secretKeyManager.recoverWithRecoveryKey(recoveryKey, newPin).onSuccess {
                val salt = MoriyumiSecurityEngine.generateSaltHex(16)
                val hash = MoriyumiSecurityEngine.hashPin(newPin, salt)
                storage.updateSettings { s ->
                    s.copy(
                        securityEnabled = true,
                        pinSaltHex = salt,
                        pinHashHex = hash,
                        failedPinAttempts = 0,
                        pinLockoutUntilMs = 0L,
                        pinLockoutUntilElapsedMs = 0L,
                        pinUpgradeRecommended = false,
                    )
                }
                if (settingsFlow.value.biometricEnabled) {
                    storage.secretKeyManager.syncBiometricWrappedDek()
                }
                lastInteractionMs = System.currentTimeMillis()
                _isLocked.value = false
            }
        }

    fun toggleNoteSecretLock(noteId: String) {
        scope.launch {
            val cur = storage.getUnlockedNoteById(noteId).getOrNull()
                ?: storage.getNoteById(noteId)
                ?: return@launch
            if (cur.isSecretLocked && cur.isLockedContentUnavailable) {
                return@launch
            }
            val nextLocked = !cur.isSecretLocked
            val updated = cur.copy(
                isSecretLocked = nextLocked,
                isLockedContentUnavailable = false,
                updatedAtMs = System.currentTimeMillis(),
            )
            storage.saveNote(updated)
            if (updated.isStatusBarPinned) {
                NoteReminderScheduler.pinNoteToStatusBar(appContext, updated, appLockEnabled = settingsFlow.value.securityEnabled)
            }
            onRefreshStickyWidget()
        }
    }
}
