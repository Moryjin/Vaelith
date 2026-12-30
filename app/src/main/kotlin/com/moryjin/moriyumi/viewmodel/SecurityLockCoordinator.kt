package com.moryjin.moriyumi.viewmodel

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.MoriyumiVisualWidgets
import com.moryjin.moriyumi.NoteReminderScheduler
import com.moryjin.moriyumi.WritingFocusReminderReceiver
import com.moryjin.moriyumi.core.database.MoriyumiStorage
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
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
    private val onVaultSessionInvalidated: () -> Unit = {},
) {
    // Fail closed until initial settings are loaded
    private val _isLocked = MutableStateFlow(true)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isDecoySessionActive = MutableStateFlow(false)
    val isDecoySessionActive: StateFlow<Boolean> = _isDecoySessionActive.asStateFlow()

    // Monotonic epoch incremented whenever activeDek is wiped so open per-note secret editors re-lock immediately
    private val _secretSessionEpoch = MutableStateFlow(0L)
    val secretSessionEpoch: StateFlow<Long> = _secretSessionEpoch.asStateFlow()

    private fun setDecoySession(active: Boolean) {
        _isDecoySessionActive.value = active
        if (active) {
            onVaultSessionInvalidated()
        }
        onDecoySessionChanged(active)
    }

    @Volatile
    private var lastInteractionElapsedMs: Long = SystemClock.elapsedRealtime()

    @Volatile
    private var externalFlowGraceUntilElapsedMs: Long = 0L

    @Volatile
    private var preLockFlushHandler: (() -> Unit)? = null

    fun registerPreLockFlushHandler(handler: (() -> Unit)?) {
        preLockFlushHandler = handler
    }

    /**
     * Grants a single-use short grace window (max 60s) when launching an in-app SAF picker or Share/Drive handoff,
     * so `autoLockMinutes == 0` neither unmounts SAF launchers nor deletes active `cacheDir/exports/` files mid-share.
     * Screen-off (`ACTION_SCREEN_OFF`) always bypasses this grace window and locks immediately.
     */
    fun markExternalPickerOrShareInFlight(ttlMs: Long = 60_000L) {
        externalFlowGraceUntilElapsedMs = SystemClock.elapsedRealtime() + ttlMs.coerceIn(5_000L, 60_000L)
    }

    private fun isExternalFlowGraceActive(): Boolean =
        SystemClock.elapsedRealtime() < externalFlowGraceUntilElapsedMs

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    fun setInitialLocked(locked: Boolean) {
        _isLocked.value = locked
    }

    fun recordUserActivity() {
        lastInteractionElapsedMs = SystemClock.elapsedRealtime()
    }

    fun remainingLockoutMsNow(): Long =
        remainingLockoutMs(settingsFlow.value, System.currentTimeMillis(), SystemClock.elapsedRealtime())

    fun checkAutoLockOnResume() {
        val wasInExternalFlow = isExternalFlowGraceActive()
        externalFlowGraceUntilElapsedMs = 0L
        val s = settingsFlow.value
        if (wasInExternalFlow) {
            lastInteractionElapsedMs = SystemClock.elapsedRealtime()
            return
        }
        // Only evaluate inactivity timeout on resume when autoLockMinutes > 0;
        // immediate lock (`autoLockMinutes == 0`) runs strictly on onStop()/ACTION_SCREEN_OFF.
        if (s.securityEnabled && s.autoLockMinutes > 0 &&
            MoriyumiSecurityEngine.shouldAutoLock(true, lastInteractionElapsedMs, SystemClock.elapsedRealtime(), s.autoLockMinutes)
        ) {
            lockNow()
        }
    }

    fun onAppMovedToBackground() {
        runCatching { preLockFlushHandler?.invoke() }
        if (isExternalFlowGraceActive()) {
            return
        }
        // Always wipe in-memory DEK & re-lock per-note secret views on background, even when App Lock is OFF
        storage.secretKeyManager.wipeActiveDek()
        _secretSessionEpoch.value += 1L
        runCatching { MoriyumiNoteTools.cleanupStaleExportCache(appContext.cacheDir, maxAgeMs = 60_000L) }
        val s = settingsFlow.value
        if (s.securityEnabled) {
            if (s.autoLockMinutes <= 0) {
                lockNow(purgeExportsImmediately = false)
            } else if (MoriyumiSecurityEngine.shouldAutoLock(true, lastInteractionElapsedMs, SystemClock.elapsedRealtime(), s.autoLockMinutes)) {
                lockNow(purgeExportsImmediately = false)
            }
        }
    }

    fun lockNow(purgeExportsImmediately: Boolean = true) {
        externalFlowGraceUntilElapsedMs = 0L
        onVaultSessionInvalidated()
        runCatching { preLockFlushHandler?.invoke() }
        storage.secretKeyManager.wipeActiveDek()
        _secretSessionEpoch.value += 1L
        val purgeAge = if (purgeExportsImmediately) 0L else 60_000L
        runCatching { MoriyumiNoteTools.cleanupStaleExportCache(appContext.cacheDir, maxAgeMs = purgeAge) }
        if (settingsFlow.value.securityEnabled) {
            setDecoySession(false)
            _isLocked.value = true
            NoteReminderScheduler.unpinAllStatusBarNotes(appContext)
            NoteReminderScheduler.cancelAllReminderNotifications(appContext)
            runCatching {
                androidx.core.app.NotificationManagerCompat.from(appContext)
                    .cancel(WritingFocusReminderReceiver.NOTIFICATION_ID)
            }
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
            val s = settingsFlow.value
            if (!s.biometricEnabled || remainingLockoutMs(s, System.currentTimeMillis(), SystemClock.elapsedRealtime()) > 0L) {
                withContext(Dispatchers.Main) { onResult?.invoke(false) }
                return@launch
            }
            val bioWrappedExists = storage.secretKeyManager.hasBiometricWrappedDek()
            val dekOk = when {
                authenticatedCipher != null -> storage.secretKeyManager.unlockWithBiometricCipher(authenticatedCipher)
                bioWrappedExists -> false // Fail closed: never bypass hardware CryptoObject when DEK is wrapped
                else -> false // Fail closed if biometric wrapping was never provisioned
            }
            if (!dekOk) {
                withContext(Dispatchers.Main) { onResult?.invoke(false) }
                return@launch
            }
            storage.updateSettings {
                it.copy(failedPinAttempts = 0, pinLockoutUntilMs = 0L, pinLockoutUntilElapsedMs = 0L, pinLockoutBootCount = -1)
            }
            if (storage.secretKeyManager.isUnlocked()) {
                storage.migrateLegacyPlaintextSecretNotes()
            }
            lastInteractionElapsedMs = SystemClock.elapsedRealtime()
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
            storedBootCount = s.pinLockoutBootCount,
            currentBootCount = currentBootCount(),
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
                    pinLockoutBootCount = -1,
                    pinUpgradeRecommended = recommendUpgrade,
                )
            }
            val dekUnlocked = storage.secretKeyManager.unlockWithPin(pin)
            if (dekUnlocked && s.biometricEnabled) {
                storage.secretKeyManager.syncBiometricWrappedDek()
            }
            if (dekUnlocked) {
                storage.migrateLegacyPlaintextSecretNotes()
            }
            lastInteractionElapsedMs = SystemClock.elapsedRealtime()
            setDecoySession(false)
            _isLocked.value = false
            MoriyumiViewModel.PinVerifyResult(success = true)
        } else {
            val isDecoyMatch = s.decoyPinSaltHex.isNotBlank() && s.decoyPinHashHex.isNotBlank() &&
                MoriyumiSecurityEngine.verifyPin(pin, s.decoyPinSaltHex, s.decoyPinHashHex)
            if (isDecoyMatch) {
                storage.secretKeyManager.wipeActiveDek()
                lastInteractionElapsedMs = SystemClock.elapsedRealtime()
                setDecoySession(true)
                _isLocked.value = false
                return@withContext MoriyumiViewModel.PinVerifyResult(success = true)
            }
            val nextFails = s.failedPinAttempts + 1
            val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
            val lockUntil = if (lockMs > 0L) nowMs + lockMs else 0L
            val lockUntilElapsed = if (lockMs > 0L) nowElapsedMs + lockMs else 0L
            val bootCnt = currentBootCount()
            storage.updateSettings {
                it.copy(
                    failedPinAttempts = nextFails,
                    pinLockoutUntilMs = lockUntil,
                    pinLockoutUntilElapsedMs = lockUntilElapsed,
                    pinLockoutBootCount = if (lockMs > 0L) bootCnt else -1,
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
        // Secret note access verifies strictly against the primary PIN (never activates Decoy Mode)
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
            storage.updateSettings {
                it.copy(failedPinAttempts = 0, pinLockoutUntilMs = 0L, pinLockoutUntilElapsedMs = 0L, pinLockoutBootCount = -1)
            }
            val dekOk = storage.secretKeyManager.unlockWithPin(pin)
            if (!dekOk) {
                return@withContext MoriyumiViewModel.PinVerifyResult(
                    success = false,
                    errorMessage = tr("تعذر فتح مفتاح التشفير بالرمز السري الحالي"),
                )
            }
            if (s.biometricEnabled) storage.secretKeyManager.syncBiometricWrappedDek()
            storage.migrateLegacyPlaintextSecretNotes()
            lastInteractionElapsedMs = SystemClock.elapsedRealtime()
            setDecoySession(false)
            _isLocked.value = false
            MoriyumiViewModel.PinVerifyResult(success = true)
        } else {
            val nextFails = s.failedPinAttempts + 1
            val lockMs = MoriyumiSecurityEngine.computeLockoutDurationMs(nextFails)
            val bootCnt = currentBootCount()
            storage.updateSettings {
                it.copy(
                    failedPinAttempts = nextFails,
                    pinLockoutUntilMs = if (lockMs > 0L) nowMs + lockMs else 0L,
                    pinLockoutUntilElapsedMs = if (lockMs > 0L) nowElapsedMs + lockMs else 0L,
                    pinLockoutBootCount = if (lockMs > 0L) bootCnt else -1,
                )
            }
            val remSec = lockMs / 1000L
            val msg = if (remSec > 0L) trf("الرمز غير صحيح — تم القفل المؤقت لمدة %1\$s ثانية", remSec) else tr("الرمز السري غير صحيح")
            MoriyumiViewModel.PinVerifyResult(success = false, errorMessage = msg, lockoutRemainingSec = remSec)
        }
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
    ): Result<Unit> = scope.async(Dispatchers.Default + NonCancellable) {
        runCatching {
            val s = settingsFlow.value
            var allowFreshEmptyVaultFallback = false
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
                    val bootCnt = currentBootCount()
                    storage.updateSettings {
                        it.copy(
                            failedPinAttempts = nextFails,
                            pinLockoutUntilMs = if (lockMs > 0L) nowMs + lockMs else 0L,
                            pinLockoutUntilElapsedMs = if (lockMs > 0L) nowElapsedMs + lockMs else 0L,
                            pinLockoutBootCount = if (lockMs > 0L) bootCnt else -1,
                        )
                    }
                    error(tr("الرمز السري الحالي غير صحيح"))
                }
                if (!storage.secretKeyManager.unlockWithPin(currentPin)) {
                    val encryptedCount = withContext(Dispatchers.IO) { storage.countEncryptedSecretNotes() }
                    if (encryptedCount == 0) {
                        allowFreshEmptyVaultFallback = true
                    } else {
                        error(tr("تعذر فتح مفتاح التشفير بالرمز السري الحالي"))
                    }
                }
            }
            require(MoriyumiSecurityEngine.validateNewPin(newPin)) {
                trf("الرمز السري الجديد يجب أن يتكون من %1\$s أرقام على الأقل", MoriyumiSecurityEngine.MIN_NEW_PIN_LENGTH)
            }
            if (s.decoyPinSaltHex.isNotBlank() && s.decoyPinHashHex.isNotBlank()) {
                require(!MoriyumiSecurityEngine.verifyPin(newPin, s.decoyPinSaltHex, s.decoyPinHashHex)) {
                    tr("لا يمكن أن يطابق رمز المساحة البديلة رمز القفل الأساسي.")
                }
            }
            val salt = MoriyumiSecurityEngine.generateSaltHex(16)
            val hash = MoriyumiSecurityEngine.hashPin(newPin, salt)
            storage.secretKeyManager.configurePinProtectionAtomic(
                newPin = newPin,
                enableBiometric = biometricEnabled,
                allowFreshEmptyVaultFallback = allowFreshEmptyVaultFallback,
            ) { prefs, bioSynced ->
                storage.applySettingsTransformInPlace(prefs) { cur ->
                    cur.copy(
                        securityEnabled = true,
                        biometricEnabled = biometricEnabled && bioSynced,
                        autoLockMinutes = autoLockMinutes,
                        pinSaltHex = salt,
                        pinHashHex = hash,
                        failedPinAttempts = 0,
                        pinLockoutUntilMs = 0L,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutBootCount = -1,
                        pinUpgradeRecommended = false,
                    )
                }
            }
            storage.migrateLegacyPlaintextSecretNotes()
            lastInteractionElapsedMs = SystemClock.elapsedRealtime()
            setDecoySession(false)
            NoteReminderScheduler.unpinAllStatusBarNotes(appContext)
            NoteReminderScheduler.cancelAllReminderNotifications(appContext)
            MoriyumiVisualWidgets.refreshAll(appContext, emptyList(), emptySet(), 0, appLockEnabled = true)
        }
    }.await()

    suspend fun disableSecurityLock(currentPin: String): Result<Unit> = scope.async(Dispatchers.Default + NonCancellable) {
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
                    val bootCnt = currentBootCount()
                    storage.updateSettings {
                        it.copy(
                            failedPinAttempts = nextFails,
                            pinLockoutUntilMs = if (lockMs > 0L) nowMs + lockMs else 0L,
                            pinLockoutUntilElapsedMs = if (lockMs > 0L) nowElapsedMs + lockMs else 0L,
                            pinLockoutBootCount = if (lockMs > 0L) bootCnt else -1,
                        )
                    }
                    error(tr("الرمز السري الحالي غير صحيح"))
                }
                var allowEmptyVaultReset = false
                if (!storage.secretKeyManager.unlockWithPin(currentPin)) {
                    val encryptedCount = withContext(Dispatchers.IO) { storage.countEncryptedSecretNotes() }
                    if (encryptedCount == 0) {
                        allowEmptyVaultReset = true
                    } else {
                        error(tr("تعذر فتح مفتاح التشفير بالرمز السري الحالي"))
                    }
                }
                storage.secretKeyManager.downgradePinToDeviceKeystoreAtomic(
                    allowEmptyVaultReset = allowEmptyVaultReset,
                ) { prefs ->
                    storage.applySettingsTransformInPlace(prefs) { cur ->
                        cur.copy(
                            securityEnabled = false,
                            biometricEnabled = false,
                            pinSaltHex = "",
                            pinHashHex = "",
                            decoyPinSaltHex = "",
                            decoyPinHashHex = "",
                            failedPinAttempts = 0,
                            pinLockoutUntilMs = 0L,
                            pinLockoutUntilElapsedMs = 0L,
                            pinLockoutBootCount = -1,
                            pinUpgradeRecommended = false,
                        )
                    }
                }
            } else {
                storage.updateSettings {
                    it.copy(
                        securityEnabled = false,
                        biometricEnabled = false,
                        pinSaltHex = "",
                        pinHashHex = "",
                        decoyPinSaltHex = "",
                        decoyPinHashHex = "",
                        failedPinAttempts = 0,
                        pinLockoutUntilMs = 0L,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutBootCount = -1,
                        pinUpgradeRecommended = false,
                    )
                }
            }
            setDecoySession(false)
            _isLocked.value = false
            onRefreshStickyWidget()
        }
    }.await()

    suspend fun enableRecoveryKey(): Result<String> = scope.async(Dispatchers.Default + NonCancellable) {
        storage.secretKeyManager.enableOptionalRecoveryKey().onSuccess {
            storage.updateSettings { s -> s.copy(recoveryKeyEnabled = true) }
        }
    }.await()

    suspend fun recoverVaultWithRecoveryKey(recoveryKey: String, newPin: String): Result<Unit> =
        scope.async(Dispatchers.Default + NonCancellable) {
            val currentSettings = settingsFlow.value
            val decoyCollides = currentSettings.decoyPinHashHex.isNotBlank() &&
                MoriyumiSecurityEngine.verifyPin(newPin, currentSettings.decoyPinSaltHex, currentSettings.decoyPinHashHex)
            val salt = MoriyumiSecurityEngine.generateSaltHex(16)
            val hash = MoriyumiSecurityEngine.hashPin(newPin, salt)
            storage.secretKeyManager.recoverWithRecoveryKeyAtomic(
                recoveryKey = recoveryKey,
                newPin = newPin,
                syncBiometric = currentSettings.biometricEnabled,
            ) { prefs, bioSynced ->
                storage.applySettingsTransformInPlace(prefs) { s ->
                    s.copy(
                        securityEnabled = true,
                        biometricEnabled = s.biometricEnabled && bioSynced,
                        pinSaltHex = salt,
                        pinHashHex = hash,
                        decoyPinSaltHex = if (decoyCollides) "" else s.decoyPinSaltHex,
                        decoyPinHashHex = if (decoyCollides) "" else s.decoyPinHashHex,
                        failedPinAttempts = 0,
                        pinLockoutUntilMs = 0L,
                        pinLockoutUntilElapsedMs = 0L,
                        pinLockoutBootCount = -1,
                        pinUpgradeRecommended = false,
                    )
                }
            }.map {
                lastInteractionElapsedMs = SystemClock.elapsedRealtime()
                setDecoySession(false)
                _isLocked.value = false
            }
        }.await()

    suspend fun toggleNoteSecretLockVerified(noteId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            storage.withNoteLock(noteId) {
                val cur = storage.getUnlockedNoteById(noteId).getOrNull()
                    ?: storage.getNoteById(noteId)
                    ?: error("Note not found")
                if (cur.isSecretLocked && cur.isLockedContentUnavailable) {
                    error("Cannot toggle secret lock while note is locked")
                }
                val nextLocked = !cur.isSecretLocked
                val updated = cur.copy(
                    isSecretLocked = nextLocked,
                    isLockedContentUnavailable = false,
                    updatedAtMs = System.currentTimeMillis(),
                )
                storage.saveNoteUnlocked(updated)
                if (nextLocked) {
                    runCatching { storage.deleteSnapshotsForNote(noteId) }
                    runCatching { storage.deleteFlashcardsForNote(noteId) }
                    runCatching { storage.scrubHiddenNoteFromAuthorStudio(noteId) }
                }
                if (updated.isStatusBarPinned) {
                    NoteReminderScheduler.pinNoteToStatusBar(appContext, updated, appLockEnabled = settingsFlow.value.securityEnabled)
                }
                onRefreshStickyWidget()
                nextLocked
            }
        }
    }

    fun toggleNoteSecretLock(noteId: String) {
        scope.launch { toggleNoteSecretLockVerified(noteId) }
    }
}
