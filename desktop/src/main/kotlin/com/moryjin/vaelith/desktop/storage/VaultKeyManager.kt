package com.moryjin.vaelith.desktop.storage

import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hexToBytes
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import com.moryjin.vaelith.desktop.platform.DesktopPaths
import com.moryjin.vaelith.desktop.platform.DesktopPlatform
import com.moryjin.vaelith.desktop.platform.KeyringUnavailableException
import com.moryjin.vaelith.desktop.platform.PlatformSecretProtectorFactory
import com.moryjin.vaelith.desktop.win32.SecretProtector
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class VaultStorageMode {
    STANDARD,
    PORTABLE,
}

data class VaultKeyState(
    val mode: VaultStorageMode,
    val initialized: Boolean,
    val pinRequired: Boolean,
    val keyFileExists: Boolean,
)

sealed interface UnlockResult {
    data class Success(
        val dbKeyHex: String,
        val secretNoteKey: ByteArray,
    ) : UnlockResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Success) return false
            return dbKeyHex == other.dbKeyHex && secretNoteKey.contentEquals(other.secretNoteKey)
        }

        override fun hashCode(): Int {
            var result = dbKeyHex.hashCode()
            result = 31 * result + secretNoteKey.contentHashCode()
            return result
        }

        override fun toString(): String =
            "Success(dbKeyHex=***, secretNoteKey=[REDACTED ${secretNoteKey.size}B])"
    }

    data object PinRequired : UnlockResult

    data object InvalidPin : UnlockResult

    data class KeyringUnavailable(val reason: String) : UnlockResult

    data class CorruptedKeyFile(val reason: String) : UnlockResult
}

/**
 * Manages the full-DB SQLCipher DEK (`dbKeyHex`, 256-bit) and SEC-03 secret-note key
 * (`secretNoteKey`, 256-bit) across Standard Mode (OS SecretProtector or PBKDF2-PIN) and
 * Portable Mode (cross-PC PBKDF2-PIN).
 *
 * Critical invariant: wrong PINs, locked OS keyrings, or corrupted keyfiles NEVER truncate,
 * overwrite, or re-initialize `vaelith.db` or existing keyfiles.
 */
class VaultKeyManager(
    private val vaultDir: Path,
    private val mode: VaultStorageMode,
    private val dpapi: SecretProtector = PlatformSecretProtectorFactory.createDefault(vaultDir),
    osKeyFileName: String = DesktopPlatform.defaultOsKeyFileName(),
) {
    private val dpapiKeyFile: Path = vaultDir.resolve(osKeyFileName)
    private val pinKeyFile: Path = vaultDir.resolve(PIN_KEY_FILE)
    private val portableKeyFile: Path = vaultDir.resolve(PORTABLE_KEY_FILE)

    fun inspectState(): VaultKeyState {
        val hasPin = Files.exists(pinKeyFile)
        val hasDpapi = Files.exists(dpapiKeyFile)
        val hasPortable = Files.exists(portableKeyFile)
        return when (mode) {
            VaultStorageMode.STANDARD -> when {
                hasPin || hasPortable -> VaultKeyState(
                    mode = mode,
                    initialized = true,
                    pinRequired = true,
                    keyFileExists = true,
                )
                hasDpapi -> VaultKeyState(
                    mode = mode,
                    initialized = true,
                    pinRequired = false,
                    keyFileExists = true,
                )
                else -> VaultKeyState(
                    mode = mode,
                    initialized = false,
                    pinRequired = false,
                    keyFileExists = false,
                )
            }
            VaultStorageMode.PORTABLE -> when {
                hasPortable || hasPin -> VaultKeyState(
                    mode = mode,
                    initialized = true,
                    pinRequired = true,
                    keyFileExists = true,
                )
                hasDpapi -> VaultKeyState(
                    mode = mode,
                    initialized = true,
                    pinRequired = false,
                    keyFileExists = true,
                )
                else -> VaultKeyState(
                    mode = mode,
                    initialized = false,
                    pinRequired = true,
                    keyFileExists = false,
                )
            }
        }
    }

    fun unlockOrInitialize(
        pin: String? = null,
        allowTemporaryDpapiFallback: Boolean = false,
    ): UnlockResult {
        detectModeMismatch()?.let { return it }
        return when (mode) {
            VaultStorageMode.STANDARD -> when {
                Files.exists(pinKeyFile) -> unlockWrappedAndHealDpapi(pinKeyFile, VaultStorageMode.STANDARD, pin)
                Files.exists(dpapiKeyFile) -> unlockDpapiFile(dpapiKeyFile)
                else -> detectForeignOrUnkeyedVault() ?: initializeStandard(pin)
            }
            VaultStorageMode.PORTABLE -> when {
                Files.exists(portableKeyFile) -> unlockWrappedAndHealDpapi(portableKeyFile, VaultStorageMode.PORTABLE, pin)
                Files.exists(dpapiKeyFile) -> unlockDpapiFile(dpapiKeyFile)
                else -> detectForeignOrUnkeyedVault() ?: initializePortable(pin, allowTemporaryDpapiFallback)
            }
        }
    }

    private fun detectForeignOrUnkeyedVault(): UnlockResult.CorruptedKeyFile? {
        val activeOsKeyName = dpapiKeyFile.fileName?.toString() ?: DPAPI_KEY_FILE
        val otherOsKeyName = if (activeOsKeyName == DPAPI_KEY_FILE) {
            DesktopPlatform.LINUX_OS_KEY_FILE
        } else {
            DPAPI_KEY_FILE
        }
        val otherOsKeyExists = Files.isRegularFile(vaultDir.resolve(otherOsKeyName))
        val existingDbExists = Files.isRegularFile(vaultDir.resolve("vaelith.db"))
        if (otherOsKeyExists || existingDbExists) {
            return UnlockResult.CorruptedKeyFile(
                "تم العثور على خزنة قائمة بدون مفتاح متوافق مع هذا النظام ($otherOsKeyName / vaelith.db) — لم يتم المساس بقاعدة البيانات. فعّل رمز PIN على الجهاز الأصلي أو استعد من نسخة .mori مشفّرة.",
            )
        }
        return null
    }

    fun enableOrChangePin(currentPin: String?, newPin: String): UnlockResult {
        val normalizedNewPin = newPin.trim()
        val state = inspectState()

        if (!state.initialized) {
            if (!MoriyumiSecurityEngine.validateNewPin(normalizedNewPin)) {
                return UnlockResult.InvalidPin
            }
            return when (mode) {
                VaultStorageMode.STANDARD -> initializeStandard(normalizedNewPin)
                VaultStorageMode.PORTABLE -> initializePortable(normalizedNewPin, allowTemporaryDpapiFallback = false)
            }
        }

        val unlocked = unlockExisting(currentPin)
        if (unlocked !is UnlockResult.Success) {
            return unlocked
        }

        if (!MoriyumiSecurityEngine.validateNewPin(normalizedNewPin)) {
            MoriyumiSecurityEngine.wipe(unlocked.secretNoteKey)
            return UnlockResult.InvalidPin
        }

        val dbKeyBytes = unlocked.dbKeyHex.hexToBytes()
        var succeeded = false
        try {
            val targetKeyFile = when (mode) {
                VaultStorageMode.STANDARD -> pinKeyFile
                VaultStorageMode.PORTABLE -> portableKeyFile
            }
            val envelope = wrapPayloadWithPin(
                dbKeyBytes = dbKeyBytes,
                secretNoteKey = unlocked.secretNoteKey,
                pin = normalizedNewPin,
                envelopeMode = mode,
            )
            atomicWriteBytes(targetKeyFile, envelope.toByteArray(Charsets.UTF_8))
            // Remove DPAPI keyfile only AFTER the PIN-wrapped keyfile is durably moved into place.
            // If deletion transiently fails (e.g., AV file lock), the next successful PIN unlock self-heals it.
            runCatching { Files.deleteIfExists(dpapiKeyFile) }
            succeeded = true
            return unlocked
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
            if (!succeeded) {
                MoriyumiSecurityEngine.wipe(unlocked.secretNoteKey)
            }
        }
    }

    fun disablePin(
        currentPin: String,
        allowTemporaryDpapiFallback: Boolean = false,
    ): UnlockResult {
        detectModeMismatch()?.let { return it }

        if (mode == VaultStorageMode.PORTABLE && !allowTemporaryDpapiFallback) {
            return UnlockResult.PinRequired
        }

        val activePinFile = when (mode) {
            VaultStorageMode.STANDARD -> pinKeyFile
            VaultStorageMode.PORTABLE -> portableKeyFile
        }

        if (!Files.exists(activePinFile)) {
            return if (Files.exists(dpapiKeyFile)) {
                unlockDpapiFile(dpapiKeyFile)
            } else {
                UnlockResult.CorruptedKeyFile("Vault keyfile does not exist")
            }
        }

        val unlocked = unlockWrappedFile(activePinFile, mode, currentPin)
        if (unlocked !is UnlockResult.Success) {
            return unlocked
        }

        val dbKeyBytes = unlocked.dbKeyHex.hexToBytes()
        var succeeded = false
        try {
            val dpapiBlob = try {
                wrapPayloadWithDpapi(dbKeyBytes, unlocked.secretNoteKey)
            } catch (ke: KeyringUnavailableException) {
                return UnlockResult.KeyringUnavailable(ke.message ?: "OS keyring unavailable")
            }
            atomicWriteBytes(dpapiKeyFile, dpapiBlob)
            // Remove PIN-wrapped keyfile only AFTER OS-protected keyfile is durably moved into place.
            Files.deleteIfExists(activePinFile)
            succeeded = true
            return unlocked
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
            if (!succeeded) {
                MoriyumiSecurityEngine.wipe(unlocked.secretNoteKey)
            }
        }
    }

    fun exportPortableKeyBundle(
        targetDir: Path,
        currentDbKeyHex: String,
        currentSecretKey: ByteArray,
        portablePin: String,
    ) {
        val normalizedPin = portablePin.trim()
        require(MoriyumiSecurityEngine.validateNewPin(normalizedPin)) {
            "Portable PIN must be between ${MoriyumiSecurityEngine.MIN_NEW_PIN_LENGTH} and 64 characters"
        }
        val dbKeyBytes = currentDbKeyHex.hexToBytes()
        try {
            require(dbKeyBytes.size == KEY_BYTES) {
                "Database key must be $KEY_BYTES bytes (64 hex chars)"
            }
            require(currentSecretKey.size == KEY_BYTES) {
                "Secret note key must be $KEY_BYTES bytes"
            }
            Files.createDirectories(targetDir)
            val envelope = wrapPayloadWithPin(
                dbKeyBytes = dbKeyBytes,
                secretNoteKey = currentSecretKey,
                pin = normalizedPin,
                envelopeMode = VaultStorageMode.PORTABLE,
            )
            atomicWriteBytes(
                target = targetDir.resolve(PORTABLE_KEY_FILE),
                content = envelope.toByteArray(Charsets.UTF_8),
            )
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
        }
    }

    private fun detectModeMismatch(): UnlockResult.CorruptedKeyFile? {
        val otherKeyFile = when (mode) {
            VaultStorageMode.STANDARD -> portableKeyFile
            VaultStorageMode.PORTABLE -> pinKeyFile
        }
        return if (Files.exists(otherKeyFile)) {
            UnlockResult.CorruptedKeyFile("Mode mismatch: found ${otherKeyFile.fileName} in $mode mode")
        } else {
            null
        }
    }

    private fun unlockWrappedAndHealDpapi(
        file: Path,
        expectedMode: VaultStorageMode,
        pin: String?,
    ): UnlockResult {
        val result = unlockWrappedFile(file, expectedMode, pin)
        if (result is UnlockResult.Success) {
            runCatching { Files.deleteIfExists(dpapiKeyFile) }
        }
        return result
    }

    private fun unlockExisting(pin: String?): UnlockResult {
        detectModeMismatch()?.let { return it }
        return when (mode) {
            VaultStorageMode.STANDARD -> when {
                Files.exists(pinKeyFile) -> unlockWrappedFile(pinKeyFile, VaultStorageMode.STANDARD, pin)
                Files.exists(dpapiKeyFile) -> unlockDpapiFile(dpapiKeyFile)
                else -> UnlockResult.CorruptedKeyFile("Vault keyfile does not exist")
            }
            VaultStorageMode.PORTABLE -> when {
                Files.exists(portableKeyFile) -> unlockWrappedFile(portableKeyFile, VaultStorageMode.PORTABLE, pin)
                Files.exists(dpapiKeyFile) -> unlockDpapiFile(dpapiKeyFile)
                else -> UnlockResult.CorruptedKeyFile("Portable vault keyfile does not exist")
            }
        }
    }

    private fun initializeStandard(pin: String?): UnlockResult {
        if (pin != null) {
            val normalizedPin = pin.trim()
            if (!MoriyumiSecurityEngine.validateNewPin(normalizedPin)) {
                return UnlockResult.InvalidPin
            }
            return generateAndPersistWithPin(pinKeyFile, VaultStorageMode.STANDARD, normalizedPin)
        }
        return generateAndPersistWithDpapi()
    }

    private fun initializePortable(pin: String?, allowTemporaryDpapiFallback: Boolean): UnlockResult {
        if (pin == null) {
            return if (allowTemporaryDpapiFallback) {
                generateAndPersistWithDpapi()
            } else {
                UnlockResult.PinRequired
            }
        }
        val normalizedPin = pin.trim()
        if (!MoriyumiSecurityEngine.validateNewPin(normalizedPin)) {
            return UnlockResult.InvalidPin
        }
        return generateAndPersistWithPin(portableKeyFile, VaultStorageMode.PORTABLE, normalizedPin)
    }

    private fun generateAndPersistWithDpapi(): UnlockResult {
        val dbKeyBytes = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
        val secretNoteKey = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
        try {
            val dpapiBlob = try {
                wrapPayloadWithDpapi(dbKeyBytes, secretNoteKey)
            } catch (ke: KeyringUnavailableException) {
                return UnlockResult.KeyringUnavailable(ke.message ?: "OS keyring unavailable")
            }
            Files.createDirectories(vaultDir)
            DesktopPaths.enforcePrivateDirectoryPermissions(vaultDir)
            atomicWriteBytes(dpapiKeyFile, dpapiBlob)
            return UnlockResult.Success(
                dbKeyHex = dbKeyBytes.toHex(),
                secretNoteKey = secretNoteKey.copyOf(),
            )
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
            MoriyumiSecurityEngine.wipe(secretNoteKey)
        }
    }

    private fun generateAndPersistWithPin(
        targetFile: Path,
        envelopeMode: VaultStorageMode,
        normalizedPin: String,
    ): UnlockResult {
        val dbKeyBytes = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
        val secretNoteKey = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
        try {
            val envelope = wrapPayloadWithPin(
                dbKeyBytes = dbKeyBytes,
                secretNoteKey = secretNoteKey,
                pin = normalizedPin,
                envelopeMode = envelopeMode,
            )
            Files.createDirectories(vaultDir)
            atomicWriteBytes(targetFile, envelope.toByteArray(Charsets.UTF_8))
            return UnlockResult.Success(
                dbKeyHex = dbKeyBytes.toHex(),
                secretNoteKey = secretNoteKey.copyOf(),
            )
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
            MoriyumiSecurityEngine.wipe(secretNoteKey)
        }
    }

    private fun wrapPayloadWithDpapi(dbKeyBytes: ByteArray, secretNoteKey: ByteArray): ByteArray {
        val payload = encodePayload(dbKeyBytes, secretNoteKey)
        return try {
            val protectedBytes = dpapi.protect(payload)
            DPAPI_FILE_MAGIC + protectedBytes
        } finally {
            MoriyumiSecurityEngine.wipe(payload)
        }
    }

    private fun unlockDpapiFile(file: Path): UnlockResult {
        val raw = readKeyFileBounded(file)
            ?: return UnlockResult.CorruptedKeyFile("Unable to read DPAPI keyfile or file exceeds safe size")
        if (raw.size <= DPAPI_FILE_MAGIC.size) {
            return UnlockResult.CorruptedKeyFile("DPAPI keyfile is truncated")
        }
        val magicPrefix = raw.copyOfRange(0, DPAPI_FILE_MAGIC.size)
        if (!magicPrefix.contentEquals(DPAPI_FILE_MAGIC)) {
            return UnlockResult.CorruptedKeyFile("Invalid DPAPI keyfile magic header")
        }
        val blob = raw.copyOfRange(DPAPI_FILE_MAGIC.size, raw.size)
        val plainPayload = try {
            dpapi.unprotect(blob)
        } catch (ke: KeyringUnavailableException) {
            return UnlockResult.KeyringUnavailable(ke.message ?: "OS keyring unavailable")
        } catch (e: Exception) {
            return UnlockResult.CorruptedKeyFile("OS key unprotect failed: ${e.message ?: e::class.simpleName}")
        }
        return try {
            decodePayload(plainPayload)
        } finally {
            MoriyumiSecurityEngine.wipe(plainPayload)
        }
    }

    private fun wrapPayloadWithPin(
        dbKeyBytes: ByteArray,
        secretNoteKey: ByteArray,
        pin: String,
        envelopeMode: VaultStorageMode,
    ): String {
        val iterations = MoriyumiSecurityEngine.PBKDF2_ITERATIONS_V3
        val saltHex = MoriyumiSecurityEngine.generateSaltHex(SALT_BYTES)
        val iv = MoriyumiSecurityEngine.generateRandomKeyBytes(GCM_IV_BYTES)
        val aad = "$ENVELOPE_PREFIX:${envelopeMode.name}:$iterations:$saltHex"
        val payload = encodePayload(dbKeyBytes, secretNoteKey)
        val kek = deriveKek(pin = pin, modeName = envelopeMode.name, saltHex = saltHex, iterations = iterations)
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
            val ciphertext = cipher.doFinal(payload)
            "$aad:${iv.toHex()}:${ciphertext.toHex()}"
        } finally {
            MoriyumiSecurityEngine.wipe(kek)
            MoriyumiSecurityEngine.wipe(payload)
        }
    }

    private fun unlockWrappedFile(
        file: Path,
        expectedMode: VaultStorageMode,
        pin: String?,
    ): UnlockResult {
        val raw = readKeyFileBounded(file)
            ?: return UnlockResult.CorruptedKeyFile("Unable to read keyfile or file exceeds safe size")
        val text = raw.toString(Charsets.UTF_8).trim()
        val parsed = parseEnvelope(text, expectedMode)
            ?: return UnlockResult.CorruptedKeyFile("Malformed or corrupted ${expectedMode.name} keyfile envelope")

        if (pin == null) {
            return UnlockResult.PinRequired
        }
        val normalizedPin = pin.trim()
        if (normalizedPin.isBlank()) {
            return UnlockResult.InvalidPin
        }

        val kek = deriveKek(
            pin = normalizedPin,
            modeName = parsed.modeName,
            saltHex = parsed.saltHex,
            iterations = parsed.iterations,
        )
        var decrypted: ByteArray? = null
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(kek, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, parsed.iv),
            )
            cipher.updateAAD(parsed.aad.toByteArray(Charsets.UTF_8))
            decrypted = cipher.doFinal(parsed.ciphertext)
            decodePayload(decrypted)
        } catch (_: AEADBadTagException) {
            UnlockResult.InvalidPin
        } catch (e: Exception) {
            UnlockResult.CorruptedKeyFile("Failed to decrypt keyfile: ${e.message ?: e::class.simpleName}")
        } finally {
            MoriyumiSecurityEngine.wipe(kek)
            MoriyumiSecurityEngine.wipe(decrypted)
        }
    }

    private data class ParsedEnvelope(
        val modeName: String,
        val iterations: Int,
        val saltHex: String,
        val aad: String,
        val iv: ByteArray,
        val ciphertext: ByteArray,
    )

    private fun parseEnvelope(text: String, expectedMode: VaultStorageMode): ParsedEnvelope? {
        if (text.isEmpty()) return null
        val parts = text.split(":")
        if (parts.size != 6) return null
        if (parts[0] != ENVELOPE_PREFIX) return null
        if (parts[1] != expectedMode.name) return null
        val iterations = parts[2].toIntOrNull() ?: return null
        if (iterations !in MIN_KDF_ITERATIONS..MAX_KDF_ITERATIONS) return null
        val saltHex = parts[3]
        val saltBytes = runCatching { saltHex.hexToBytes() }.getOrNull() ?: return null
        if (saltBytes.size !in MIN_SALT_BYTES..MAX_SALT_BYTES) return null
        val iv = runCatching { parts[4].hexToBytes() }.getOrNull() ?: return null
        if (iv.size != GCM_IV_BYTES) return null
        val ciphertext = runCatching { parts[5].hexToBytes() }.getOrNull() ?: return null
        if (ciphertext.size != PAYLOAD_TOTAL_BYTES + GCM_TAG_BYTES) return null

        val aad = "$ENVELOPE_PREFIX:${parts[1]}:$iterations:$saltHex"
        return ParsedEnvelope(
            modeName = parts[1],
            iterations = iterations,
            saltHex = saltHex,
            aad = aad,
            iv = iv,
            ciphertext = ciphertext,
        )
    }

    private fun encodePayload(dbKeyBytes: ByteArray, secretNoteKey: ByteArray): ByteArray {
        require(dbKeyBytes.size == KEY_BYTES) { "dbKey must be $KEY_BYTES bytes" }
        require(secretNoteKey.size == KEY_BYTES) { "secretNoteKey must be $KEY_BYTES bytes" }
        val payload = ByteArray(PAYLOAD_TOTAL_BYTES)
        System.arraycopy(PAYLOAD_MAGIC, 0, payload, 0, PAYLOAD_MAGIC.size)
        System.arraycopy(dbKeyBytes, 0, payload, PAYLOAD_MAGIC.size, KEY_BYTES)
        System.arraycopy(secretNoteKey, 0, payload, PAYLOAD_MAGIC.size + KEY_BYTES, KEY_BYTES)
        return payload
    }

    private fun decodePayload(payload: ByteArray): UnlockResult {
        if (payload.size != PAYLOAD_TOTAL_BYTES) {
            return UnlockResult.CorruptedKeyFile("Invalid decrypted key payload length: ${payload.size}")
        }
        val magic = payload.copyOfRange(0, PAYLOAD_MAGIC.size)
        if (!magic.contentEquals(PAYLOAD_MAGIC)) {
            return UnlockResult.CorruptedKeyFile("Invalid decrypted key payload magic")
        }
        val dbKeyBytes = payload.copyOfRange(PAYLOAD_MAGIC.size, PAYLOAD_MAGIC.size + KEY_BYTES)
        return try {
            val secretNoteKey = payload.copyOfRange(PAYLOAD_MAGIC.size + KEY_BYTES, PAYLOAD_TOTAL_BYTES)
            UnlockResult.Success(
                dbKeyHex = dbKeyBytes.toHex(),
                secretNoteKey = secretNoteKey,
            )
        } finally {
            MoriyumiSecurityEngine.wipe(dbKeyBytes)
        }
    }

    private fun deriveKek(pin: String, modeName: String, saltHex: String, iterations: Int): ByteArray {
        val saltBytes = saltHex.hexToBytes()
        val secretChars = "$ENVELOPE_PREFIX:$modeName:$pin".toCharArray()
        val spec = PBEKeySpec(secretChars, saltBytes, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            secretChars.fill('\u0000')
            MoriyumiSecurityEngine.wipe(saltBytes)
        }
    }

    private fun readKeyFileBounded(file: Path): ByteArray? = runCatching {
        if (!Files.isRegularFile(file)) return null
        val size = Files.size(file)
        if (size <= 0L || size > MAX_KEY_FILE_BYTES) return null
        Files.readAllBytes(file)
    }.getOrNull()

    private fun atomicWriteBytes(target: Path, content: ByteArray) {
        target.parent?.let {
            Files.createDirectories(it)
            DesktopPaths.enforcePrivateDirectoryPermissions(it)
        }
        val tmp = target.resolveSibling("${target.fileName}.${UUID.randomUUID()}.tmp")
        try {
            FileChannel.open(
                tmp,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
            ).use { channel ->
                val buffer = ByteBuffer.wrap(content)
                while (buffer.hasRemaining()) {
                    channel.write(buffer)
                }
                channel.force(true)
            }
            DesktopPaths.enforcePrivateFilePermissions(tmp)
            try {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
            }
            DesktopPaths.enforcePrivateFilePermissions(target)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmp) }
            throw t
        }
    }

    companion object {
        @Suppress("kotlin:S6418")
        const val DPAPI_KEY_FILE = "vault.key.dpapi" // NOSONAR: filename constant, not an API key
        const val PIN_KEY_FILE = "vault.key.pin"
        const val PORTABLE_KEY_FILE = "vault.key.portable"

        private const val ENVELOPE_PREFIX = "VAELITH-KEY-V1"
        private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        private const val KEY_BYTES = 32
        private const val KEY_BITS = 256
        private const val SALT_BYTES = 16
        private const val MIN_SALT_BYTES = 16
        private const val MAX_SALT_BYTES = 64
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val MIN_KDF_ITERATIONS = 100_000
        private const val MAX_KDF_ITERATIONS = 2_000_000
        private const val MAX_KEY_FILE_BYTES = 64L * 1024L

        private val DPAPI_FILE_MAGIC = "VDP1".toByteArray(Charsets.US_ASCII)
        private val PAYLOAD_MAGIC = "VAELITH1".toByteArray(Charsets.US_ASCII)
        private const val PAYLOAD_TOTAL_BYTES = 8 + KEY_BYTES + KEY_BYTES
    }
}
