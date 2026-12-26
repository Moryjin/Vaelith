package com.moryjin.moriyumi.core.database

import com.moryjin.moriyumi.core.model.tr

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hexToBytes
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

/**
 * Hardware-backed Android Keystore root + PIN composite key manager for SEC-03.
 *
 * Security hierarchy:
 * 1. Root Key: 256-bit AES/GCM key generated inside AndroidKeyStore (`moriyumi_secret_root_v1`).
 * 2. Root Secret: 256-bit random secret wrapped by the Keystore key (`KS1:<iv>:<ct>`).
 * 3. Vault DEK: 256-bit random Data Encryption Key used to encrypt secret note payloads (`SEC1`).
 *    - When a vault PIN is configured, DEK is wrapped by `deriveCompositeSecretKey(rootSecret, pbkdf2(PIN))`
 *      so neither offline PIN brute-force (without Keystore) nor Keystore access alone (without PIN) suffices.
 *    - Before a PIN is set, DEK is wrapped by Keystore-backed device root so zero plaintext ever touches SQLite/WAL,
 *      and seamlessly upgraded to Keystore+PIN wrapping the moment a PIN is configured.
 *    - Optional Recovery Key wraps an independent copy of DEK when the user opts in.
 */
class AndroidSecretKeyManager(
    private val dataStore: DataStore<Preferences>,
) {
    private val lock = Mutex()
    private val dekLock = Any()
    private var activeDek: ByteArray? = null

    fun isUnlocked(): Boolean = synchronized(dekLock) { activeDek != null }

    fun getActiveDekCopy(): ByteArray? = synchronized(dekLock) { activeDek?.copyOf() }

    private fun replaceActiveDekLocked(newDek: ByteArray?) {
        synchronized(dekLock) {
            val prev = activeDek
            activeDek = newDek
            MoriyumiSecurityEngine.wipe(prev)
        }
    }

    fun wipeActiveDek() {
        replaceActiveDekLocked(null)
    }

    /**
     * Ensures a DEK is available for encrypting newly locked secret notes.
     * If PIN-protected DEK is already configured and locked, returns null (caller must authenticate first).
     * If no PIN-protected DEK exists yet, uses/initializes Keystore-backed device DEK so plaintext never hits disk.
     */
    suspend fun getOrProvisionActiveDekForWrite(): ByteArray? = lock.withLock {
        getActiveDekCopy()?.let { return it }
        val prefs = dataStore.data.first()
        if (!prefs[KEY_DEK_PIN_WRAPPED].isNullOrBlank()) {
            // PIN-protected DEK exists; must unlock with PIN/biometric first
            return null
        }
        val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrNull() ?: return null
        try {
            val deviceKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(
                rootSecret,
                DEVICE_ONLY_FACTOR.toByteArray(Charsets.UTF_8),
            )
            try {
                val existingDeviceWrapped = prefs[KEY_DEK_DEVICE_WRAPPED]
                val dek = if (!existingDeviceWrapped.isNullOrBlank()) {
                    // Fail closed: never invent an unpersisted random DEK if unwrap fails
                    MoriyumiSecurityEngine.unwrapKey(deviceKek, existingDeviceWrapped, AAD_DEVICE_DEK)
                        .getOrNull() ?: return null
                } else {
                    val freshDek = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
                    val wrapped = MoriyumiSecurityEngine.wrapKey(deviceKek, freshDek, AAD_DEVICE_DEK)
                    dataStore.edit { p -> p[KEY_DEK_DEVICE_WRAPPED] = wrapped }
                    freshDek
                }
                replaceActiveDekLocked(dek.copyOf())
                return dek
            } finally {
                MoriyumiSecurityEngine.wipe(deviceKek)
            }
        } finally {
            MoriyumiSecurityEngine.wipe(rootSecret)
        }
    }

    /**
     * Atomically configures or rotates the PIN factor protecting the vault DEK (and optional biometric RSA wrapper)
     * in a SINGLE `dataStore.edit` transaction together with caller settings updates (`extraPrefs`).
     * Preserves any existing DEK (so already-encrypted secret notes remain 100% readable)
     * and returns whether biometric wrapping succeeded.
     */
    suspend fun configurePinProtectionAtomic(
        newPin: String,
        enableBiometric: Boolean,
        allowFreshEmptyVaultFallback: Boolean = false,
        extraPrefs: (MutablePreferences, Boolean) -> Unit = { _, _ -> },
    ): Boolean = lock.withLock {
        val prefs = dataStore.data.first()
        var freshRootWrapped: String? = null
        val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrElse { err ->
            if (!allowFreshEmptyVaultFallback) throw err
            val (root, wrapped) = generateFreshRootSecretCandidateLocked()
            freshRootWrapped = wrapped
            root
        }
        try {
            val existingDek = getActiveDekCopy() ?: run {
                if (!prefs[KEY_DEK_PIN_WRAPPED].isNullOrBlank()) {
                    if (allowFreshEmptyVaultFallback) {
                        null
                    } else {
                        throw IllegalStateException(tr("يجب فتح القفل بالرمز السري الحالي أولاً قبل تغيير الحماية"))
                    }
                } else {
                    val devWrapped = prefs[KEY_DEK_DEVICE_WRAPPED]
                    if (!devWrapped.isNullOrBlank()) {
                        val devKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(
                            rootSecret,
                            DEVICE_ONLY_FACTOR.toByteArray(Charsets.UTF_8),
                        )
                        try {
                            MoriyumiSecurityEngine.unwrapKey(devKek, devWrapped, AAD_DEVICE_DEK).getOrElse { err ->
                                if (allowFreshEmptyVaultFallback) null else throw err
                            }
                        } finally {
                            MoriyumiSecurityEngine.wipe(devKek)
                        }
                    } else {
                        null
                    }
                }
            } ?: MoriyumiSecurityEngine.generateRandomKeyBytes(32)

            val dekSalt = MoriyumiSecurityEngine.generateSaltHex(16)
            val pinFactor = MoriyumiSecurityEngine.derivePinFactorBytes(newPin, dekSalt)
            val compositeKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, pinFactor)
            try {
                val pinWrapped = MoriyumiSecurityEngine.wrapKey(compositeKek, existingDek, AAD_PIN_DEK)
                // Generate RSA keypair & encrypt DEK BEFORE opening the single atomic DataStore transaction
                val bioEnvelope: String? = if (enableBiometric) {
                    runCatching {
                        val keyPair = getOrCreateValidBiometricRsaKeyPair()
                        val cipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION)
                        cipher.init(Cipher.ENCRYPT_MODE, keyPair.public, rsaOaepSpec())
                        "KS2:${cipher.doFinal(existingDek).toHex()}"
                    }.getOrNull()
                } else {
                    null
                }
                val bioSynced = bioEnvelope != null
                dataStore.edit { p ->
                    freshRootWrapped?.let { p[KEY_ROOT_SECRET_WRAPPED] = it }
                    p[KEY_DEK_PIN_WRAPPED] = pinWrapped
                    p[KEY_DEK_SALT] = dekSalt
                    p.remove(KEY_DEK_DEVICE_WRAPPED)
                    if (bioEnvelope != null) {
                        p[KEY_DEK_BIO_WRAPPED] = bioEnvelope
                    } else {
                        p.remove(KEY_DEK_BIO_WRAPPED)
                    }
                    extraPrefs(p, bioSynced)
                }
                if (bioSynced) {
                    deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
                } else if (!enableBiometric) {
                    deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
                    deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
                }
                replaceActiveDekLocked(existingDek.copyOf())
                bioSynced
            } finally {
                MoriyumiSecurityEngine.wipe(pinFactor)
                MoriyumiSecurityEngine.wipe(compositeKek)
                MoriyumiSecurityEngine.wipe(existingDek)
            }
        } finally {
            MoriyumiSecurityEngine.wipe(rootSecret)
        }
    }

    /** Legacy non-atomic helper retained for callers/tests; delegates to atomic commit. */
    suspend fun configurePinProtection(newPin: String) {
        configurePinProtectionAtomic(newPin = newPin, enableBiometric = false)
    }

    /** Unlocks the vault DEK using Keystore root + user PIN composite key. */
    suspend fun unlockWithPin(pin: String): Boolean = lock.withLock {
        val prefs = dataStore.data.first()
        val pinWrapped = prefs[KEY_DEK_PIN_WRAPPED]
        val dekSalt = prefs[KEY_DEK_SALT]
        // Fail closed: if a PIN-wrapped DEK exists but its salt is missing/corrupt, NEVER overwrite it with a fresh DEK.
        if (!pinWrapped.isNullOrBlank() && dekSalt.isNullOrBlank()) {
            return false
        }
        if (pinWrapped.isNullOrBlank()) {
            // Upgrade from device-only DEK to PIN-protected composite DEK seamlessly (fail closed on unwrap failure)
            val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrNull() ?: return false
            try {
                val devWrapped = prefs[KEY_DEK_DEVICE_WRAPPED]
                val dek = if (!devWrapped.isNullOrBlank()) {
                    val devKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(
                        rootSecret,
                        DEVICE_ONLY_FACTOR.toByteArray(Charsets.UTF_8),
                    )
                    try {
                        MoriyumiSecurityEngine.unwrapKey(devKek, devWrapped, AAD_DEVICE_DEK).getOrNull()
                            ?: return false
                    } finally {
                        MoriyumiSecurityEngine.wipe(devKek)
                    }
                } else {
                    MoriyumiSecurityEngine.generateRandomKeyBytes(32)
                }
                val newSalt = MoriyumiSecurityEngine.generateSaltHex(16)
                val pinFactor = MoriyumiSecurityEngine.derivePinFactorBytes(pin, newSalt)
                val compositeKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, pinFactor)
                try {
                    val wrapped = MoriyumiSecurityEngine.wrapKey(compositeKek, dek, AAD_PIN_DEK)
                    dataStore.edit { p ->
                        p[KEY_DEK_PIN_WRAPPED] = wrapped
                        p[KEY_DEK_SALT] = newSalt
                        p.remove(KEY_DEK_DEVICE_WRAPPED)
                    }
                    replaceActiveDekLocked(dek.copyOf())
                    return true
                } finally {
                    MoriyumiSecurityEngine.wipe(pinFactor)
                    MoriyumiSecurityEngine.wipe(compositeKek)
                    MoriyumiSecurityEngine.wipe(dek)
                }
            } finally {
                MoriyumiSecurityEngine.wipe(rootSecret)
            }
        }

        val safeDekSalt = dekSalt ?: return false
        val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrNull() ?: return false
        val pinFactor = MoriyumiSecurityEngine.derivePinFactorBytes(pin, safeDekSalt)
        val compositeKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, pinFactor)
        return try {
            val unwrapped = MoriyumiSecurityEngine.unwrapKey(compositeKek, pinWrapped, AAD_PIN_DEK).getOrNull()
                ?: return false
            replaceActiveDekLocked(unwrapped)
            true
        } finally {
            MoriyumiSecurityEngine.wipe(rootSecret)
            MoriyumiSecurityEngine.wipe(pinFactor)
            MoriyumiSecurityEngine.wipe(compositeKek)
        }
    }

    /**
     * Atomically downgrades vault PIN lock to device Keystore root and clears biometric wrapper
     * in a single `dataStore.edit` transaction together with caller settings updates (`extraPrefs`).
     */
    suspend fun downgradePinToDeviceKeystoreAtomic(
        allowEmptyVaultReset: Boolean = false,
        extraPrefs: (MutablePreferences) -> Unit = {},
    ) {
        lock.withLock {
            val prefs = dataStore.data.first()
            val dek = getActiveDekCopy() ?: run {
                if (!prefs[KEY_DEK_PIN_WRAPPED].isNullOrBlank() && !allowEmptyVaultReset) {
                    throw IllegalStateException(tr("يجب فتح القفل بالرمز السري الحالي أولاً قبل تعطيل الحماية"))
                }
                if (allowEmptyVaultReset) {
                    MoriyumiSecurityEngine.generateRandomKeyBytes(32)
                } else {
                    dataStore.edit { p ->
                        p.remove(KEY_DEK_BIO_WRAPPED)
                        extraPrefs(p)
                    }
                    deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
                    deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
                    return@withLock
                }
            }
            var freshRootWrapped: String? = null
            // Do NOT destroy existing KEYSTORE_ROOT_ALIAS on transient errors unless empty vault reset is authorized
            val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrElse { err ->
                if (!allowEmptyVaultReset) throw err
                val (root, wrapped) = generateFreshRootSecretCandidateLocked()
                freshRootWrapped = wrapped
                root
            }
            val devKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(
                rootSecret,
                DEVICE_ONLY_FACTOR.toByteArray(Charsets.UTF_8),
            )
            try {
                val wrapped = MoriyumiSecurityEngine.wrapKey(devKek, dek, AAD_DEVICE_DEK)
                dataStore.edit { p ->
                    freshRootWrapped?.let { p[KEY_ROOT_SECRET_WRAPPED] = it }
                    p[KEY_DEK_DEVICE_WRAPPED] = wrapped
                    p.remove(KEY_DEK_PIN_WRAPPED)
                    p.remove(KEY_DEK_SALT)
                    p.remove(KEY_DEK_BIO_WRAPPED)
                    extraPrefs(p)
                }
                deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
                deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
                replaceActiveDekLocked(dek.copyOf())
            } finally {
                MoriyumiSecurityEngine.wipe(dek)
                MoriyumiSecurityEngine.wipe(rootSecret)
                MoriyumiSecurityEngine.wipe(devKek)
            }
        }
    }

    suspend fun downgradePinToDeviceKeystore() {
        downgradePinToDeviceKeystoreAtomic()
    }

    /** Enables optional Recovery Key wrapping for the currently unlocked DEK. */
    suspend fun enableOptionalRecoveryKey(): Result<String> = lock.withLock {
        runCatching {
            val dek = getActiveDekCopy()
                ?: error(tr("يجب فتح القفل أولاً لتوليد مفتاح الاسترداد"))
            val recoveryKey = MoriyumiSecurityEngine.generateRecoveryKey()
            val salt = MoriyumiSecurityEngine.generateSaltHex(16)
            val recKek = MoriyumiSecurityEngine.deriveRecoveryKek(recoveryKey, salt)
            try {
                val wrapped = MoriyumiSecurityEngine.wrapKey(recKek, dek, AAD_RECOVERY_DEK)
                dataStore.edit { p ->
                    p[KEY_DEK_RECOVERY_WRAPPED] = wrapped
                    p[KEY_RECOVERY_SALT] = salt
                }
                recoveryKey
            } finally {
                MoriyumiSecurityEngine.wipe(dek)
                MoriyumiSecurityEngine.wipe(recKek)
            }
        }
    }

    /** Atomically recovers the DEK using the user's optional recovery key, re-wraps under new PIN & optional biometric, and applies caller settings in one transaction. */
    suspend fun recoverWithRecoveryKeyAtomic(
        recoveryKey: String,
        newPin: String,
        syncBiometric: Boolean = false,
        extraPrefs: (MutablePreferences, Boolean) -> Unit = { _, _ -> },
    ): Result<Boolean> = lock.withLock {
        runCatching {
            require(MoriyumiSecurityEngine.validateNewPin(newPin)) { tr("الرمز الجديد يجب أن يكون 6 خانات على الأقل") }
            val prefs = dataStore.data.first()
            val wrapped = prefs[KEY_DEK_RECOVERY_WRAPPED]
                ?: error(tr("لم يتم تفعيل مفتاح استرداد سابقاً"))
            val salt = prefs[KEY_RECOVERY_SALT]
                ?: error(tr("بيانات مفتاح الاسترداد غير مكتملة"))
            val recKek = MoriyumiSecurityEngine.deriveRecoveryKek(recoveryKey, salt)
            val dek = try {
                MoriyumiSecurityEngine.unwrapKey(recKek, wrapped, AAD_RECOVERY_DEK).getOrThrow()
            } finally {
                MoriyumiSecurityEngine.wipe(recKek)
            }
            var freshRootWrapped: String? = null
            // If AndroidKeyStore lost/invalidated the old root secret, we already authenticated & recovered the DEK
            // via the user's Recovery Key — safely provision a fresh root secret and commit atomically with the new PIN wrapper.
            val rootSecret = runCatching { getOrCreateRootSecretLocked(prefs) }.getOrElse {
                val (root, rWrapped) = generateFreshRootSecretCandidateLocked()
                freshRootWrapped = rWrapped
                root
            }
            val newDekSalt = MoriyumiSecurityEngine.generateSaltHex(16)
            val pinFactor = MoriyumiSecurityEngine.derivePinFactorBytes(newPin, newDekSalt)
            val compositeKek = MoriyumiSecurityEngine.deriveCompositeSecretKey(rootSecret, pinFactor)
            try {
                val pinWrapped = MoriyumiSecurityEngine.wrapKey(compositeKek, dek, AAD_PIN_DEK)
                val bioEnvelope: String? = if (syncBiometric) {
                    runCatching {
                        val keyPair = getOrCreateValidBiometricRsaKeyPair()
                        val cipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION)
                        cipher.init(Cipher.ENCRYPT_MODE, keyPair.public, rsaOaepSpec())
                        "KS2:${cipher.doFinal(dek).toHex()}"
                    }.getOrNull()
                } else {
                    null
                }
                val bioSynced = bioEnvelope != null
                dataStore.edit { p ->
                    freshRootWrapped?.let { p[KEY_ROOT_SECRET_WRAPPED] = it }
                    p[KEY_DEK_PIN_WRAPPED] = pinWrapped
                    p[KEY_DEK_SALT] = newDekSalt
                    p.remove(KEY_DEK_DEVICE_WRAPPED)
                    if (bioEnvelope != null) p[KEY_DEK_BIO_WRAPPED] = bioEnvelope
                    extraPrefs(p, bioSynced)
                }
                replaceActiveDekLocked(dek.copyOf())
                bioSynced
            } finally {
                MoriyumiSecurityEngine.wipe(dek)
                MoriyumiSecurityEngine.wipe(rootSecret)
                MoriyumiSecurityEngine.wipe(pinFactor)
                MoriyumiSecurityEngine.wipe(compositeKek)
            }
        }
    }

    suspend fun recoverWithRecoveryKey(recoveryKey: String, newPin: String): Result<Unit> =
        recoverWithRecoveryKeyAtomic(recoveryKey = recoveryKey, newPin = newPin).map { Unit }

    /**
     * Enables hardware-enforced biometric DEK unwrapping using an asymmetric AndroidKeyStore RSA-2048 OAEP keypair.
     * - Encryption uses the public key (succeeds immediately after PIN login without an extra biometric prompt).
     * - Decryption uses the hardware-bound private key with `setUserAuthenticationRequired(true)` and
     *   `setInvalidatedByBiometricEnrollment(true)`, requiring a verified `BiometricPrompt.CryptoObject`.
     */
    suspend fun syncBiometricWrappedDek(): Boolean = lock.withLock {
        val dek = getActiveDekCopy() ?: return@withLock false
        try {
            val keyPair = getOrCreateValidBiometricRsaKeyPair()
            val cipher = Cipher.getInstance(RSA_OAEP_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, keyPair.public, rsaOaepSpec())
            val ct = cipher.doFinal(dek)
            val envelope = "KS2:${ct.toHex()}"
            dataStore.edit { p -> p[KEY_DEK_BIO_WRAPPED] = envelope }
            // Clean up any legacy unauthenticated symmetric biometric key
            deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
            true
        } catch (_: Throwable) {
            // Gracefully skip if device lacks enrolled biometrics or hardware keystore capability
            false
        } finally {
            MoriyumiSecurityEngine.wipe(dek)
        }
    }

    /** Removes the biometric DEK wrapper and deletes hardware biometric keystore aliases. */
    suspend fun clearBiometricWrappedDek() {
        lock.withLock {
            dataStore.edit { p -> p.remove(KEY_DEK_BIO_WRAPPED) }
            deleteKeystoreAliasQuietly(KEYSTORE_BIO_ALIAS)
            deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
        }
    }

    suspend fun hasBiometricWrappedDek(): Boolean = lock.withLock {
        !dataStore.data.first()[KEY_DEK_BIO_WRAPPED].isNullOrBlank()
    }

    suspend fun prepareBiometricDecryptCipher(): Cipher? = lock.withLock {
        val prefs = dataStore.data.first()
        val envelope = prefs[KEY_DEK_BIO_WRAPPED] ?: return null
        val parts = envelope.split(":")
        // Only allow hardware-authenticated KS2 RSA-OAEP envelopes; legacy KS1 prompts one-time PIN re-sync
        if (parts.size != 2 || parts[0] != "KS2") return null
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val privateKey = ks.getKey(KEYSTORE_BIO_RSA_ALIAS, null) as? PrivateKey ?: return null
            Cipher.getInstance(RSA_OAEP_TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, privateKey, rsaOaepSpec())
            }
        } catch (_: android.security.keystore.KeyPermanentlyInvalidatedException) {
            // New biometric enrolled -> purge invalidated alias so the next PIN unlock generates a fresh valid keypair.
            deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
            null
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun unlockWithBiometricCipher(authenticatedCipher: Cipher?): Boolean = lock.withLock {
        val prefs = dataStore.data.first()
        val envelope = prefs[KEY_DEK_BIO_WRAPPED] ?: return false
        val parts = envelope.split(":")
        if (parts.size != 2 || parts[0] != "KS2") return false
        val cipher = authenticatedCipher ?: return false
        return runCatching {
            val ct = parts[1].hexToBytes()
            val dek = cipher.doFinal(ct)
            if (dek.size != 32) {
                MoriyumiSecurityEngine.wipe(dek)
                return@runCatching false
            }
            replaceActiveDekLocked(dek)
            true
        }.getOrDefault(false)
    }

    private suspend fun getOrCreateRootSecretLocked(prefs: Preferences): ByteArray {
        val wrapped = prefs[KEY_ROOT_SECRET_WRAPPED]
        val ksKey = getOrCreateKeystoreKey(KEYSTORE_ROOT_ALIAS)
        if (!wrapped.isNullOrBlank()) {
            val parts = wrapped.split(":")
            if (parts.size == 3 && parts[0] == "KS1") {
                val decrypted = runCatching {
                    val iv = parts[1].hexToBytes()
                    val ct = parts[2].hexToBytes()
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, ksKey, GCMParameterSpec(128, iv))
                    cipher.doFinal(ct)
                }.getOrNull()
                if (decrypted != null && decrypted.size == 32) return decrypted
            }
            // Fail closed: NEVER overwrite an existing wrapped root secret on transient Keystore failure
            throw IllegalStateException("AndroidKeyStore root secret unwrap failed — refusing to overwrite existing root secret")
        }
        val freshRoot = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ksKey)
        val ct = cipher.doFinal(freshRoot)
        val newWrapped = "KS1:${cipher.iv.toHex()}:${ct.toHex()}"
        dataStore.edit { p -> p[KEY_ROOT_SECRET_WRAPPED] = newWrapped }
        return freshRoot
    }

    private fun generateFreshRootSecretCandidateLocked(): Pair<ByteArray, String> {
        deleteKeystoreAliasQuietly(KEYSTORE_ROOT_ALIAS)
        val ksKey = getOrCreateKeystoreKey(KEYSTORE_ROOT_ALIAS)
        val freshRoot = MoriyumiSecurityEngine.generateRandomKeyBytes(32)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, ksKey)
        val ct = cipher.doFinal(freshRoot)
        val newWrapped = "KS1:${cipher.iv.toHex()}:${ct.toHex()}"
        return freshRoot to newWrapped
    }

    private fun getOrCreateKeystoreKey(alias: String): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun getOrCreateValidBiometricRsaKeyPair(): KeyPair {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingPrivate = ks.getKey(KEYSTORE_BIO_RSA_ALIAS, null) as? PrivateKey
        val existingPublic = ks.getCertificate(KEYSTORE_BIO_RSA_ALIAS)?.publicKey
        if (existingPrivate != null && existingPublic != null) {
            val stillValid = try {
                Cipher.getInstance(RSA_OAEP_TRANSFORMATION).init(Cipher.DECRYPT_MODE, existingPrivate, rsaOaepSpec())
                true
            } catch (_: android.security.keystore.KeyPermanentlyInvalidatedException) {
                false
            } catch (_: Throwable) {
                false
            }
            if (stillValid) {
                return KeyPair(existingPublic, existingPrivate)
            }
            deleteKeystoreAliasQuietly(KEYSTORE_BIO_RSA_ALIAS)
        }
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            KEYSTORE_BIO_RSA_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setKeySize(2048)
            .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA1)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        } else {
            @Suppress("DEPRECATION")
            builder.setUserAuthenticationValidityDurationSeconds(-1)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setInvalidatedByBiometricEnrollment(true)
        }
        kpg.initialize(builder.build())
        return kpg.generateKeyPair()
    }

    private fun rsaOaepSpec(): OAEPParameterSpec =
        OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)

    private fun deleteKeystoreAliasQuietly(alias: String) {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(alias)) ks.deleteEntry(alias)
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ROOT_ALIAS = "moriyumi_secret_root_v1"
        private const val KEYSTORE_BIO_ALIAS = "moriyumi_secret_bio_v1"
        private const val KEYSTORE_BIO_RSA_ALIAS = "moriyumi_secret_bio_rsa_v2"
        private const val RSA_OAEP_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
        private const val DEVICE_ONLY_FACTOR = "VAELITH-DEVICE-KEYSTORE-ONLY-V1"
        private const val AAD_PIN_DEK = "VAELITH-PIN-DEK-V1"
        private const val AAD_DEVICE_DEK = "VAELITH-DEVICE-DEK-V1"
        private const val AAD_RECOVERY_DEK = "VAELITH-RECOVERY-DEK-V1"

        private val KEY_ROOT_SECRET_WRAPPED = stringPreferencesKey("sec_root_wrapped_ks1")
        private val KEY_DEK_PIN_WRAPPED = stringPreferencesKey("sec_dek_pin_wrapped")
        private val KEY_DEK_DEVICE_WRAPPED = stringPreferencesKey("sec_dek_device_wrapped")
        private val KEY_DEK_BIO_WRAPPED = stringPreferencesKey("sec_dek_bio_wrapped")
        private val KEY_DEK_RECOVERY_WRAPPED = stringPreferencesKey("sec_dek_recovery_wrapped")
        private val KEY_DEK_SALT = stringPreferencesKey("sec_dek_salt_hex")
        private val KEY_RECOVERY_SALT = stringPreferencesKey("sec_recovery_salt_hex")
    }
}
