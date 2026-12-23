package com.moryjin.moriyumi.core.security

import com.moryjin.moriyumi.core.model.tr

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Security Vault & Cryptographic Engine for Moriyumi / VÆLITH.
 * - PBKDF2-HMAC-SHA256 >= 600,000 iterations for newly created/upgraded PINs & MYV3 backups
 *   (with transparent backward-compatible verification of legacy 120,000-iteration hashes & MYV2 backups).
 * - Composite secret-note key derivation: 256-bit Android Keystore root secret + PIN additional factor,
 *   preventing offline brute-force against 6-digit PINs alone.
 * - AES-256-GCM authenticated encryption with strict IV/tag validation and explicit AAD binding.
 * - Exponential failed-PIN backoff policy and backward-compatible 6-digit minimum for new PINs only.
 */
object MoriyumiSecurityEngine {
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    const val PBKDF2_ITERATIONS_V3 = 600_000
    const val PBKDF2_ITERATIONS_LEGACY = 120_000
    private const val MIN_ALLOWED_ITERATIONS = 100_000
    private const val MAX_ALLOWED_ITERATIONS = 2_000_000
    const val MIN_NEW_PIN_LENGTH = 6
    const val MAX_ENVELOPE_CHARS = 50_000_000

    private const val KEY_LENGTH_BITS = 256
    private const val KEY_LENGTH_BYTES = 32
    private const val GCM_IV_LEN = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_MIN_CIPHERTEXT_BYTES = 16 // 128-bit GCM auth tag

    private val secureRandom = SecureRandom()
    private val recoveryAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789" // Base32 without 0/O/1/I

    fun generateSaltHex(bytes: Int = 16): String {
        require(bytes in 16..64) { "Salt length must be 16..64 bytes" }
        val buf = ByteArray(bytes)
        secureRandom.nextBytes(buf)
        return buf.toHex()
    }

    fun generateRandomKeyBytes(bytes: Int = KEY_LENGTH_BYTES): ByteArray {
        val buf = ByteArray(bytes)
        secureRandom.nextBytes(buf)
        return buf
    }

    fun wipe(bytes: ByteArray?) {
        bytes?.fill(0)
    }

    /** Enforces 6-character minimum ONLY for newly created or changed PINs. */
    fun validateNewPin(pin: String): Boolean =
        pin.isNotBlank() && pin.length >= MIN_NEW_PIN_LENGTH && pin.length <= 64

    /** Identifies existing legacy users with < 6-digit PINs for a non-blocking upgrade prompt. */
    fun isLegacyShortPin(pin: String): Boolean =
        pin.isNotBlank() && pin.length < MIN_NEW_PIN_LENGTH

    fun needsPinHashUpgrade(storedHash: String): Boolean =
        storedHash.isNotBlank() && !storedHash.startsWith("v3:")

    /**
     * Exponential backoff after 5 consecutive failed PIN attempts:
     * 5 -> 30s, 6 -> 60s, 7 -> 120s, 8 -> 300s, >=9 -> 900s.
     */
    const val MAX_LOCKOUT_DURATION_MS = 900_000L

    fun computeLockoutDurationMs(consecutiveFailures: Int): Long = when {
        consecutiveFailures < 5 -> 0L
        consecutiveFailures == 5 -> 30_000L
        consecutiveFailures == 6 -> 60_000L
        consecutiveFailures == 7 -> 120_000L
        consecutiveFailures == 8 -> 300_000L
        else -> MAX_LOCKOUT_DURATION_MS
    }

    /**
     * Computes remaining PIN lockout milliseconds resilient to forward & backward wall-clock tampering:
     * - Within the same boot session (`nowElapsedMs >= startedElapsed`), monotonic `elapsedRealtime`
     *   is authoritative even if the device wall clock is moved forward or backward.
     * - Across reboots (where `elapsedRealtime` resets below `startedElapsed`) or legacy records
     *   (`lockoutUntilElapsedMs == 0`), falls back to wall-clock remaining clamped to the attempt cap.
     */
    fun computeEffectiveLockoutRemainingMs(
        failedAttempts: Int,
        lockoutUntilWallMs: Long,
        lockoutUntilElapsedMs: Long,
        nowWallMs: Long,
        nowElapsedMs: Long,
    ): Long {
        val maxForAttempts = computeLockoutDurationMs(failedAttempts)
        if (maxForAttempts <= 0L) return 0L
        val startedElapsed = (lockoutUntilElapsedMs - maxForAttempts).coerceAtLeast(0L)
        if (lockoutUntilElapsedMs > 0L && nowElapsedMs >= startedElapsed) {
            return (lockoutUntilElapsedMs - nowElapsedMs).coerceIn(0L, maxForAttempts)
        }
        return (lockoutUntilWallMs - nowWallMs).coerceIn(0L, maxForAttempts)
    }

    fun hashPin(pin: String, saltHex: String): String {
        val derived = derivePbkdf2Bytes(pin, saltHex, PBKDF2_ITERATIONS_V3)
        return try {
            "v3:$PBKDF2_ITERATIONS_V3:${derived.toHex()}"
        } finally {
            wipe(derived)
        }
    }

    internal fun hashPinLegacy(pin: String, saltHex: String): String {
        val derived = derivePbkdf2Bytes(pin, saltHex, PBKDF2_ITERATIONS_LEGACY)
        return try {
            derived.toHex()
        } finally {
            wipe(derived)
        }
    }

    fun verifyPin(candidatePin: String, saltHex: String, expectedHashHex: String): Boolean {
        if (candidatePin.isBlank() || saltHex.isBlank() || expectedHashHex.isBlank()) return false
        val trimmed = expectedHashHex.trim()
        return if (trimmed.startsWith("v3:")) {
            val parts = trimmed.split(":")
            if (parts.size != 3) return false
            val iters = parts[1].toIntOrNull() ?: return false
            if (iters !in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) return false
            val expected = runCatching { parts[2].hexToBytes() }.getOrNull() ?: return false
            val actual = runCatching { derivePbkdf2Bytes(candidatePin, saltHex, iters) }.getOrNull() ?: return false
            try {
                MessageDigest.isEqual(actual, expected)
            } finally {
                wipe(actual)
                wipe(expected)
            }
        } else {
            // Backward compatibility for legacy 120k PBKDF2 hashes
            val expected = runCatching { trimmed.hexToBytes() }.getOrNull() ?: return false
            val actual = runCatching { derivePbkdf2Bytes(candidatePin, saltHex, PBKDF2_ITERATIONS_LEGACY) }.getOrNull() ?: return false
            try {
                MessageDigest.isEqual(actual, expected)
            } finally {
                wipe(actual)
                wipe(expected)
            }
        }
    }

    /**
     * Real inactivity Auto-Lock evaluator.
     * Locks cleanly when elapsed time since last user interaction meets or exceeds delayMinutes.
     */
    fun shouldAutoLock(
        securityEnabled: Boolean,
        lastUserInteractionMs: Long,
        nowMs: Long,
        delayMinutes: Int,
    ): Boolean {
        if (!securityEnabled) return false
        if (delayMinutes <= 0) return true
        val elapsedMs = (nowMs - lastUserInteractionMs).coerceAtLeast(0L)
        return elapsedMs >= delayMinutes.toLong() * 60_000L
    }

    /**
     * Authenticated MYV3 backup encryption:
     * - Domain-separated PBKDF2-HMAC-SHA256 (600,000 iterations), never reusing hashPin directly.
     * - Header `MYV3:<iters>:<saltHex>` authenticated as GCM AAD.
     */
    fun encryptAesGcmHex(plaintext: String, passphrase: String): String {
        require(passphrase.isNotBlank()) { "Passphrase must not be blank" }
        val saltHex = generateSaltHex(16)
        val keyBytes = derivePbkdf2Bytes("MYV3-BACKUP:$passphrase", saltHex, PBKDF2_ITERATIONS_V3)
        return try {
            val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
            val aad = "MYV3:$PBKDF2_ITERATIONS_V3:$saltHex"
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
            val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            "$aad:${iv.toHex()}:${ciphertext.toHex()}"
        } finally {
            wipe(keyBytes)
        }
    }

    /**
     * Decrypts both MYV3 (AAD-bound, explicit KDF params) and legacy MYV2 backups.
     * Strictly validates envelope length, salt length, IV == 12 bytes, and ciphertext >= 16 bytes.
     */
    fun decryptAesGcmHex(envelope: String, passphrase: String): Result<String> = runCatching {
        val trimmed = envelope.trim()
        require(trimmed.length <= MAX_ENVELOPE_CHARS) { tr("حجم النسخة المشفّرة يتجاوز الحد الآمن") }
        val parts = trimmed.split(":")
        when {
            parts.size == 5 && parts[0] == "MYV3" -> {
                val iters = parts[1].toIntOrNull()
                    ?: error(tr("معامل اشتقاق المفتاح غير صالح"))
                require(iters in MIN_ALLOWED_ITERATIONS..MAX_ALLOWED_ITERATIONS) {
                    tr("عدد دورات KDF خارج النطاق الآمن")
                }
                val saltHex = parts[2]
                val saltBytes = saltHex.hexToBytes()
                require(saltBytes.size in 16..64) { tr("طول الملح غير صالح") }
                val iv = parts[3].hexToBytes()
                require(iv.size == GCM_IV_LEN) { tr("طول IV غير صالح") }
                val ciphertext = parts[4].hexToBytes()
                require(ciphertext.size >= GCM_MIN_CIPHERTEXT_BYTES) { tr("النص المشفر تالف أو ناقص") }

                val keyBytes = derivePbkdf2Bytes("MYV3-BACKUP:$passphrase", saltHex, iters)
                try {
                    val aad = "MYV3:$iters:$saltHex"
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.updateAAD(aad.toByteArray(Charsets.UTF_8))
                    String(cipher.doFinal(ciphertext), Charsets.UTF_8)
                } finally {
                    wipe(keyBytes)
                }
            }
            parts.size == 4 && parts[0] == "MYV2" -> {
                val saltHex = parts[1]
                val saltBytes = saltHex.hexToBytes()
                require(saltBytes.size in 8..64) { tr("طول الملح غير صالح") }
                val iv = parts[2].hexToBytes()
                require(iv.size == GCM_IV_LEN) { tr("طول IV غير صالح") }
                val ciphertext = parts[3].hexToBytes()
                require(ciphertext.size >= GCM_MIN_CIPHERTEXT_BYTES) { tr("النص المشفر تالف أو ناقص") }

                val keyBytes = derivePbkdf2Bytes(passphrase, saltHex, PBKDF2_ITERATIONS_LEGACY)
                try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                    String(cipher.doFinal(ciphertext), Charsets.UTF_8)
                } finally {
                    wipe(keyBytes)
                }
            }
            else -> error(tr("تنسيق النسخة المشفّرة غير صالح"))
        }
    }

    // -------------------------------------------------------------------------
    // SEC-03: Composite Secret-Note Encryption (Android Keystore Root + PIN Factor)
    // -------------------------------------------------------------------------

    fun derivePinFactorBytes(
        pin: String,
        saltHex: String,
        iterations: Int = PBKDF2_ITERATIONS_V3,
    ): ByteArray {
        require(pin.isNotBlank()) { "PIN must not be blank" }
        return derivePbkdf2Bytes("VAELITH-PIN-FACTOR:$pin", saltHex, iterations)
    }

    /**
     * Combines the hardware-backed Android Keystore root secret (256-bit) with the PIN factor
     * so offline brute-force against a 6-digit PIN alone cannot recover the KEK.
     */
    fun deriveCompositeSecretKey(
        keystoreRootSecret: ByteArray,
        pinFactorBytes: ByteArray,
    ): ByteArray {
        require(keystoreRootSecret.size == KEY_LENGTH_BYTES) { "Keystore root secret must be 32 bytes" }
        require(pinFactorBytes.isNotEmpty()) { "PIN factor must not be empty" }
        val md = MessageDigest.getInstance("SHA-256")
        md.update("VAELITH-SECRET-KEK-V1".toByteArray(Charsets.UTF_8))
        md.update(ByteBuffer.allocate(4).putInt(keystoreRootSecret.size).array())
        md.update(keystoreRootSecret)
        md.update(ByteBuffer.allocate(4).putInt(pinFactorBytes.size).array())
        md.update(pinFactorBytes)
        return md.digest()
    }

    fun wrapKey(kek: ByteArray, targetKey: ByteArray, contextAad: String): String {
        require(kek.size == KEY_LENGTH_BYTES) { "KEK must be 32 bytes" }
        val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(contextAad.toByteArray(Charsets.UTF_8))
        val ct = cipher.doFinal(targetKey)
        return "WRAP1:${iv.toHex()}:${ct.toHex()}"
    }

    fun unwrapKey(kek: ByteArray, wrapped: String, contextAad: String): Result<ByteArray> = runCatching {
        require(kek.size == KEY_LENGTH_BYTES) { "KEK must be 32 bytes" }
        val parts = wrapped.trim().split(":")
        require(parts.size == 3 && parts[0] == "WRAP1") { "Invalid wrapped key envelope" }
        val iv = parts[1].hexToBytes()
        require(iv.size == GCM_IV_LEN) { "Invalid wrapped key IV" }
        val ct = parts[2].hexToBytes()
        require(ct.size >= GCM_MIN_CIPHERTEXT_BYTES) { "Invalid wrapped key ciphertext" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(kek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(contextAad.toByteArray(Charsets.UTF_8))
        cipher.doFinal(ct)
    }

    /** Encrypts secret note payload JSON under per-vault DEK, binding noteId as GCM AAD. */
    fun encryptSecretPayload(dek: ByteArray, noteId: String, payloadJson: String): String {
        require(dek.size == KEY_LENGTH_BYTES) { "DEK must be 32 bytes" }
        require(noteId.isNotBlank()) { "noteId must not be blank" }
        val iv = ByteArray(GCM_IV_LEN).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("SEC1:$noteId".toByteArray(Charsets.UTF_8))
        val ct = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))
        return "SEC1:${iv.toHex()}:${ct.toHex()}"
    }

    /** Decrypts secret note payload JSON; rejects wrong DEK, tampered ciphertext, or swapped noteId. */
    fun decryptSecretPayload(dek: ByteArray, noteId: String, envelope: String): Result<String> = runCatching {
        require(dek.size == KEY_LENGTH_BYTES) { "DEK must be 32 bytes" }
        val parts = envelope.trim().split(":")
        require(parts.size == 3 && parts[0] == "SEC1") { "Invalid secret note envelope" }
        val iv = parts[1].hexToBytes()
        require(iv.size == GCM_IV_LEN) { "Invalid secret note IV" }
        val ct = parts[2].hexToBytes()
        require(ct.size >= GCM_MIN_CIPHERTEXT_BYTES) { "Corrupted secret note ciphertext" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(dek, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD("SEC1:$noteId".toByteArray(Charsets.UTF_8))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    /** Generates an optional 24-character Base32 recovery key (~120 bits of entropy). */
    fun generateRecoveryKey(): String {
        val chars = CharArray(24) { recoveryAlphabet[secureRandom.nextInt(recoveryAlphabet.length)] }
        return chars.concatToString().chunked(4).joinToString("-")
    }

    fun deriveRecoveryKek(recoveryKey: String, saltHex: String): ByteArray {
        val normalized = recoveryKey.uppercase().replace("-", "").replace(" ", "").trim()
        require(normalized.length >= 16) { tr("مفتاح الاسترداد غير صالح") }
        return derivePbkdf2Bytes("VAELITH-RECOVERY:$normalized", saltHex, PBKDF2_ITERATIONS_V3)
    }

    // -------------------------------------------------------------------------
    // Contrast & Hex Utilities
    // -------------------------------------------------------------------------

    fun contrastRatio(fgArgb: Long, bgArgb: Long): Double {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun relativeLuminance(color: Long): Double {
        val r = linearize(((color shr 16) and 0xFF) / 255.0)
        val g = linearize(((color shr 8) and 0xFF) / 255.0)
        val b = linearize((color and 0xFF) / 255.0)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

    private fun derivePbkdf2Bytes(secret: String, saltHex: String, iterations: Int): ByteArray {
        val salt = saltHex.hexToBytes()
        val chars = secret.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            try {
                SecretKeyFactory.getInstance(PBKDF2_ALGO).generateSecret(spec).encoded
            } catch (_: java.security.NoSuchAlgorithmException) {
                // Android API 24-25 lacks PBKDF2WithHmacSHA256 in JCA; fall back to RFC 2898 using HmacSHA256 (API 1+)
                derivePbkdf2HmacSha256Fallback(secret, salt, iterations, KEY_LENGTH_BITS / 8)
            }
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
            wipe(salt)
        }
    }

    internal fun derivePbkdf2HmacSha256Fallback(
        secret: String,
        salt: ByteArray,
        iterations: Int,
        dkLenBytes: Int,
    ): ByteArray {
        require(iterations > 0) { "Iterations must be positive" }
        require(dkLenBytes > 0) { "Derived key length must be positive" }
        val passwordBytes = secret.toByteArray(Charsets.UTF_8)
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        val hLen = mac.macLength
        val blocks = (dkLenBytes + hLen - 1) / hLen
        val out = ByteArray(dkLenBytes)
        val blockIndex = ByteArray(4)
        var u = ByteArray(0)
        var t = ByteArray(hLen)
        try {
            mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
            var offset = 0
            for (block in 1..blocks) {
                blockIndex[0] = (block ushr 24).toByte()
                blockIndex[1] = (block ushr 16).toByte()
                blockIndex[2] = (block ushr 8).toByte()
                blockIndex[3] = block.toByte()

                mac.reset()
                mac.update(salt)
                mac.update(blockIndex)
                u = mac.doFinal()
                System.arraycopy(u, 0, t, 0, hLen)

                for (iter in 2..iterations) {
                    mac.reset()
                    val nextU = mac.doFinal(u)
                    wipe(u)
                    u = nextU
                    for (j in 0 until hLen) {
                        t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                    }
                }
                val copyLen = min(hLen, dkLenBytes - offset)
                System.arraycopy(t, 0, out, offset, copyLen)
                offset += copyLen
                wipe(u)
                wipe(t)
            }
            return out
        } finally {
            wipe(passwordBytes)
            wipe(u)
            wipe(t)
        }
    }

    fun ByteArray.toHex(): String = joinToString("") { java.lang.String.format(java.util.Locale.US, "%02x", it) }

    fun String.hexToBytes(): ByteArray {
        val clean = trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
