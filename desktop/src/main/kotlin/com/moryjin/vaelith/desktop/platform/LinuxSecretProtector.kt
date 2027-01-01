package com.moryjin.vaelith.desktop.platform

import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.hexToBytes
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine.toHex
import com.moryjin.vaelith.desktop.win32.SecretProtector
import com.moryjin.vaelith.desktop.win32.WindowsDpapiBridge
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Thrown when Linux `org.freedesktop.secrets` (GNOME Keyring / KWallet) is active in the session
 * but temporarily locked, dismissed by the user, or busy. Callers MUST treat this as recoverable
 * (prompting retry) and NEVER silently downgrade or corrupt existing keyfiles.
 */
class KeyringUnavailableException(
    message: String,
    cause: Throwable? = null,
) : IllegalStateException(message, cause)

enum class LinuxKeyProtectionBackend {
    SECRET_SERVICE,
    LOCAL_KEYFILE_0600,
    PIN_ONLY,
}

interface LinuxKeyringBackend {
    fun isServiceAvailable(): Boolean
    fun lookupMasterKeyHex(vaultId: String): String?
    fun storeMasterKeyHex(vaultId: String, keyHex: String)
}

/**
 * Direct JNA binding to preinstalled `libsecret-1.so.0` (GNOME Keyring / KWallet Secret Service)
 * so AppImage, `.deb`, `.rpm`, and `.tar.gz` work out of the box without requiring `libsecret-tools`.
 */
internal class JnaLibSecretBackend(
    private val env: Map<String, String> = System.getenv(),
) : LinuxKeyringBackend {

    @Structure.FieldOrder("name", "type")
    open class SecretSchemaAttribute : Structure() {
        @JvmField var name: String? = null
        @JvmField var type: Int = 0 // 0 = SECRET_SCHEMA_ATTRIBUTE_STRING

        class ByValue : SecretSchemaAttribute(), Structure.ByValue
    }

    @Structure.FieldOrder(
        "name",
        "flags",
        "attributes",
        "reserved",
        "reserved1",
        "reserved2",
        "reserved3",
        "reserved4",
        "reserved5",
        "reserved6",
        "reserved7",
    )
    open class SecretSchema : Structure() {
        @JvmField var name: String = SCHEMA_NAME
        @JvmField var flags: Int = 0 // SECRET_SCHEMA_NONE
        @JvmField var attributes: Array<SecretSchemaAttribute.ByValue> = Array(32) { SecretSchemaAttribute.ByValue() }
        @JvmField var reserved: Int = 0
        @JvmField var reserved1: Pointer? = null
        @JvmField var reserved2: Pointer? = null
        @JvmField var reserved3: Pointer? = null
        @JvmField var reserved4: Pointer? = null
        @JvmField var reserved5: Pointer? = null
        @JvmField var reserved6: Pointer? = null
        @JvmField var reserved7: Pointer? = null
    }

    @Structure.FieldOrder("domain", "code", "message")
    open class GError(p: Pointer) : Structure(p) {
        @JvmField var domain: Int = 0
        @JvmField var code: Int = 0
        @JvmField var message: String? = null

        init {
            read()
        }
    }

    private interface LibSecret : Library {
        fun secret_password_lookup_sync(
            schema: SecretSchema,
            cancellable: Pointer?,
            error: PointerByReference,
            vararg attrs: Any?,
        ): Pointer?

        fun secret_password_store_sync(
            schema: SecretSchema,
            collection: String?,
            label: String,
            password: String,
            cancellable: Pointer?,
            error: PointerByReference,
            vararg attrs: Any?,
        ): Boolean

        fun secret_password_free(password: Pointer?)
        fun g_error_free(error: Pointer?)
    }

    private val lib: LibSecret? by lazy {
        if (!DesktopPlatform.isLinux) {
            null
        } else {
            runCatching { Native.load("secret-1", LibSecret::class.java) }.getOrNull()
        }
    }

    private val schema: SecretSchema by lazy {
        SecretSchema().apply {
            name = SCHEMA_NAME
            flags = 0
            attributes[0].name = "application"
            attributes[0].type = 0
            attributes[1].name = "key"
            attributes[1].type = 0
            attributes[2].name = "vault_id"
            attributes[2].type = 0
            write()
        }
    }

    fun isLibraryLoaded(): Boolean = lib != null

    private fun hasDbusSession(): Boolean {
        if (!env["DBUS_SESSION_BUS_ADDRESS"].isNullOrBlank()) return true
        val xdgRuntime = env["XDG_RUNTIME_DIR"]?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        return runCatching { Files.exists(Path.of(xdgRuntime).resolve("bus")) }.getOrDefault(false)
    }

    override fun isServiceAvailable(): Boolean {
        val secretLib = lib ?: return false
        if (!hasDbusSession()) return false
        val errRef = PointerByReference()
        val resPtr = try {
            secretLib.secret_password_lookup_sync(
                schema,
                null,
                errRef,
                "application", "vaelith",
                "key", "vault-probe",
                "vault_id", "probe",
                null,
            )
        } catch (_: Throwable) {
            return false
        }
        if (resPtr != null) {
            runCatching { secretLib.secret_password_free(resPtr) }
            return true
        }
        val errPtr = errRef.value ?: return true
        val msg = readAndFreeGError(secretLib, errPtr)
        return !isNoServiceError(msg)
    }

    override fun lookupMasterKeyHex(vaultId: String): String? {
        val secretLib = lib ?: throw KeyringUnavailableException("libsecret-1 is not loaded")
        val errRef = PointerByReference()
        val resPtr = secretLib.secret_password_lookup_sync(
            schema,
            null,
            errRef,
            "application", "vaelith",
            "key", "vault-master-key",
            "vault_id", vaultId,
            null,
        )
        val errPtr = errRef.value
        if (errPtr != null) {
            val msg = readAndFreeGError(secretLib, errPtr)
            if (resPtr != null) runCatching { secretLib.secret_password_free(resPtr) }
            throw KeyringUnavailableException("سلسلة مفاتيح النظام مقفلة أو غير متاحة مؤقتاً: $msg")
        }
        if (resPtr == null) return null
        return try {
            resPtr.getString(0L, "UTF-8").trim().takeIf { it.isNotEmpty() }
        } finally {
            runCatching { secretLib.secret_password_free(resPtr) }
        }
    }

    override fun storeMasterKeyHex(vaultId: String, keyHex: String) {
        val secretLib = lib ?: throw KeyringUnavailableException("libsecret-1 is not loaded")
        val errRef = PointerByReference()
        val ok = secretLib.secret_password_store_sync(
            schema,
            SECRET_COLLECTION_DEFAULT,
            "VÆLITH Vault Master Key ($vaultId)",
            keyHex,
            null,
            errRef,
            "application", "vaelith",
            "key", "vault-master-key",
            "vault_id", vaultId,
            null,
        )
        val errPtr = errRef.value
        if (!ok || errPtr != null) {
            val msg = if (errPtr != null) readAndFreeGError(secretLib, errPtr) else "Secret Service store rejected"
            throw KeyringUnavailableException("تعذّر حفظ مفتاح الخزنة في سلسلة مفاتيح النظام: $msg")
        }
    }

    private fun readAndFreeGError(secretLib: LibSecret, errPtr: Pointer): String = try {
        GError(errPtr).message ?: "unknown libsecret error"
    } finally {
        runCatching { secretLib.g_error_free(errPtr) }
    }

    private fun isNoServiceError(msg: String): Boolean {
        val lower = msg.lowercase(Locale.ROOT)
        return lower.contains("serviceunknown") ||
            lower.contains("cannot autolaunch d-bus") ||
            lower.contains("failed to execute child process") ||
            lower.contains("no such file or directory") ||
            lower.contains("was not provided by any .service") ||
            lower.contains("cannot connect to")
    }

    companion object {
        private const val SCHEMA_NAME = "io.github.moryjin.Vaelith.VaultKey"
        private const val SECRET_COLLECTION_DEFAULT = "default"
    }
}

/**
 * Secondary CLI fallback using `secret-tool` (passes secrets strictly over stdin, never argv).
 */
internal class SecretToolCliBackend : LinuxKeyringBackend {

    private fun isToolPresent(): Boolean = LinuxProcessUtil.isExecutableOnPath("secret-tool")

    private fun runSecretTool(
        args: List<String>,
        stdinData: ByteArray? = null,
        timeoutSeconds: Long = 10L,
    ): Triple<Int, String, String>? {
        val proc = ProcessBuilder(args).start()
        var outBytes = ByteArray(0)
        var errBytes = ByteArray(0)
        val outT = Thread { outBytes = runCatching { proc.inputStream.readBytes() }.getOrDefault(ByteArray(0)) }.apply { isDaemon = true; start() }
        val errT = Thread { errBytes = runCatching { proc.errorStream.readBytes() }.getOrDefault(ByteArray(0)) }.apply { isDaemon = true; start() }
        if (stdinData != null) {
            runCatching {
                proc.outputStream.use { os ->
                    os.write(stdinData)
                    os.flush()
                }
            }
        } else {
            runCatching { proc.outputStream.close() }
        }
        val finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            outT.join(500)
            errT.join(500)
            return null
        }
        outT.join(1000)
        errT.join(1000)
        return Triple(
            proc.exitValue(),
            outBytes.toString(StandardCharsets.UTF_8).trim(),
            errBytes.toString(StandardCharsets.UTF_8).trim(),
        )
    }

    override fun isServiceAvailable(): Boolean {
        if (!DesktopPlatform.isLinux || !isToolPresent()) return false
        return runCatching {
            val res = runSecretTool(
                args = listOf(
                    "secret-tool", "lookup",
                    "application", "vaelith",
                    "key", "vault-probe",
                    "vault_id", "probe",
                ),
                timeoutSeconds = 3L,
            ) ?: return@runCatching true
            val err = res.third.lowercase(Locale.ROOT)
            !(err.contains("serviceunknown") ||
                err.contains("cannot autolaunch d-bus") ||
                err.contains("was not provided by any .service") ||
                err.contains("cannot connect to") ||
                err.contains("no such file"))
        }.getOrDefault(false)
    }

    override fun lookupMasterKeyHex(vaultId: String): String? {
        val res = runSecretTool(
            args = listOf(
                "secret-tool", "lookup",
                "application", "vaelith",
                "key", "vault-master-key",
                "vault_id", vaultId,
            ),
            timeoutSeconds = 10L,
        ) ?: throw KeyringUnavailableException("انتهت مهلة انتظار فتح سلسلة مفاتيح النظام")
        val (exitCode, out, err) = res
        if (exitCode == 0 && out.isNotEmpty()) return out
        if (err.isNotEmpty()) {
            throw KeyringUnavailableException("سلسلة مفاتيح النظام غير متاحة أو مقفلة: ${err.take(160)}")
        }
        if (exitCode == 1 && out.isEmpty()) return null
        throw KeyringUnavailableException("تعذّرت قراءة سلسلة مفاتيح النظام (رمز الخروج $exitCode)")
    }

    override fun storeMasterKeyHex(vaultId: String, keyHex: String) {
        val res = runSecretTool(
            args = listOf(
                "secret-tool", "store",
                "--label=VÆLITH Vault Master Key ($vaultId)",
                "application", "vaelith",
                "key", "vault-master-key",
                "vault_id", vaultId,
            ),
            stdinData = keyHex.toByteArray(StandardCharsets.UTF_8),
            timeoutSeconds = 10L,
        ) ?: throw KeyringUnavailableException("انتهت مهلة حفظ المفتاح عبر secret-tool")
        val (exitCode, _, err) = res
        if (exitCode != 0) {
            throw KeyringUnavailableException("تعذّر حفظ المفتاح عبر secret-tool: ${err.ifBlank { "exit=$exitCode" }}")
        }
    }
}

internal class CompositeLinuxKeyringBackend(
    private val jnaBackend: JnaLibSecretBackend = JnaLibSecretBackend(),
    private val cliBackend: SecretToolCliBackend = SecretToolCliBackend(),
) : LinuxKeyringBackend {

    override fun isServiceAvailable(): Boolean {
        if (jnaBackend.isLibraryLoaded()) {
            val jnaResult = runCatching { jnaBackend.isServiceAvailable() }.getOrNull()
            if (jnaResult == true) return true
        }
        return cliBackend.isServiceAvailable()
    }

    override fun lookupMasterKeyHex(vaultId: String): String? {
        if (jnaBackend.isLibraryLoaded()) {
            try {
                return jnaBackend.lookupMasterKeyHex(vaultId)
            } catch (e: KeyringUnavailableException) {
                throw e
            } catch (_: Throwable) {
                // Fall back to secret-tool CLI only on JNA linkage/ABI failure
            }
        }
        return cliBackend.lookupMasterKeyHex(vaultId)
    }

    override fun storeMasterKeyHex(vaultId: String, keyHex: String) {
        if (jnaBackend.isLibraryLoaded()) {
            try {
                jnaBackend.storeMasterKeyHex(vaultId, keyHex)
                return
            } catch (e: KeyringUnavailableException) {
                throw e
            } catch (_: Throwable) {
                // Fall back to secret-tool CLI only on JNA linkage/ABI failure
            }
        }
        cliBackend.storeMasterKeyHex(vaultId, keyHex)
    }
}

/**
 * Linux OS-bound [SecretProtector] implementing two explicit versioned formats:
 * - `VLS1`: Secret Service (`libsecret-1` via JNA, fallback `secret-tool`) + AES-256-GCM.
 *   Fails closed with [KeyringUnavailableException] if the keyring is locked/cancelled (never downgrades).
 * - `VLF1`: Local `0600` keyfile bound with `/etc/machine-id` + username via SHA-256 + AES-256-GCM,
 *   used ONLY when no `org.freedesktop.secrets` daemon is available in the session.
 */
class LinuxSecretProtector(
    private val vaultDir: Path,
    private val configDir: Path = DesktopPaths.resolveConfigDir(DesktopOs.LINUX),
    private val keyringBackend: LinuxKeyringBackend = CompositeLinuxKeyringBackend(),
    private val machineIdProvider: () -> String = ::readLinuxMachineId,
    private val userNameProvider: () -> String = { System.getProperty("user.name", "linux-user") },
) : SecretProtector {

    private val vaultId: String = computeVaultId(vaultDir)

    fun inspectActiveBackend(): LinuxKeyProtectionBackend =
        if (keyringBackend.isServiceAvailable()) {
            LinuxKeyProtectionBackend.SECRET_SERVICE
        } else {
            LinuxKeyProtectionBackend.LOCAL_KEYFILE_0600
        }

    override fun protect(plain: ByteArray): ByteArray {
        require(plain.isNotEmpty()) { "Plaintext secret must not be empty" }
        return if (keyringBackend.isServiceAvailable()) {
            // Active Secret Service MUST NOT downgrade silently to VLF1 if locked/rejected
            val masterKey = getOrCreateSecretServiceMasterKey()
            try {
                encryptWithHeader(HEADER_VLS1, masterKey, plain)
            } finally {
                MoriyumiSecurityEngine.wipe(masterKey)
            }
        } else {
            val masterKey = deriveVlf1WrappingKey(createIfMissing = true)
            try {
                encryptWithHeader(HEADER_VLF1, masterKey, plain)
            } finally {
                MoriyumiSecurityEngine.wipe(masterKey)
            }
        }
    }

    override fun unprotect(blob: ByteArray): ByteArray {
        require(blob.size > HEADER_LEN + GCM_IV_BYTES + GCM_TAG_BYTES) {
            "Linux protected secret blob is truncated"
        }
        val header = blob.copyOfRange(0, HEADER_LEN)
        val iv = blob.copyOfRange(HEADER_LEN, HEADER_LEN + GCM_IV_BYTES)
        val ciphertext = blob.copyOfRange(HEADER_LEN + GCM_IV_BYTES, blob.size)
        return when {
            header.contentEquals(HEADER_VLS1) -> {
                val hex = keyringBackend.lookupMasterKeyHex(vaultId)
                    ?: throw KeyringUnavailableException("مفتاح الخزنة غير موجود في سلسلة مفاتيح النظام (تأكد من فتح Keyring)")
                val masterKey = runCatching { hex.hexToBytes() }.getOrNull()
                    ?.takeIf { it.size == KEY_BYTES }
                    ?: throw IllegalStateException("Malformed Secret Service master key")
                try {
                    decryptWithHeader(HEADER_VLS1, masterKey, iv, ciphertext)
                } finally {
                    MoriyumiSecurityEngine.wipe(masterKey)
                }
            }
            header.contentEquals(HEADER_VLF1) -> {
                val masterKey = deriveVlf1WrappingKey(createIfMissing = false)
                try {
                    decryptWithHeader(HEADER_VLF1, masterKey, iv, ciphertext)
                } finally {
                    MoriyumiSecurityEngine.wipe(masterKey)
                }
            }
            else -> throw IllegalStateException("Unknown Linux secret blob header")
        }
    }

    private fun getOrCreateSecretServiceMasterKey(): ByteArray {
        val existingHex = keyringBackend.lookupMasterKeyHex(vaultId)
        if (!existingHex.isNullOrBlank()) {
            val decoded = runCatching { existingHex.hexToBytes() }.getOrNull()
                ?.takeIf { it.size == KEY_BYTES }
                ?: throw IllegalStateException("Malformed Secret Service master key — refusing to overwrite existing keyring entry")
            return decoded
        }
        val fresh = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
        try {
            keyringBackend.storeMasterKeyHex(vaultId, fresh.toHex())
            return fresh.copyOf()
        } finally {
            MoriyumiSecurityEngine.wipe(fresh)
        }
    }

    private fun deriveVlf1WrappingKey(createIfMissing: Boolean): ByteArray {
        val keyFile = configDir.resolve("vault-master-$vaultId.key")
        val rawSeed = if (Files.isRegularFile(keyFile)) {
            val bytes = Files.readAllBytes(keyFile)
            require(bytes.size == KEY_BYTES) { "Corrupted VLF1 master keyfile length: ${bytes.size}" }
            bytes
        } else {
            if (!createIfMissing) {
                throw IllegalStateException("Missing VLF1 local master keyfile: ${keyFile.fileName}")
            }
            val fresh = MoriyumiSecurityEngine.generateRandomKeyBytes(KEY_BYTES)
            Files.createDirectories(configDir)
            DesktopPaths.enforcePrivateDirectoryPermissions(configDir)
            atomicWritePrivateKey(keyFile, fresh)
            fresh
        }
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update("VAELITH-VLF1-WRAP:".toByteArray(StandardCharsets.UTF_8))
            digest.update(rawSeed)
            digest.update(":".toByteArray(StandardCharsets.UTF_8))
            digest.update(machineIdProvider().trim().toByteArray(StandardCharsets.UTF_8))
            digest.update(":".toByteArray(StandardCharsets.UTF_8))
            digest.update(userNameProvider().trim().toByteArray(StandardCharsets.UTF_8))
            digest.digest()
        } finally {
            MoriyumiSecurityEngine.wipe(rawSeed)
        }
    }

    private fun encryptWithHeader(header: ByteArray, key: ByteArray, plain: ByteArray): ByteArray {
        val iv = MoriyumiSecurityEngine.generateRandomKeyBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(plain)
        return header + iv + ciphertext
    }

    private fun decryptWithHeader(header: ByteArray, key: ByteArray, iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(header)
        return cipher.doFinal(ciphertext)
    }

    private fun atomicWritePrivateKey(target: Path, content: ByteArray) {
        val tmp = target.resolveSibling("${target.fileName}.${UUID.randomUUID()}.tmp")
        try {
            FileChannel.open(tmp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { ch ->
                val buf = ByteBuffer.wrap(content)
                while (buf.hasRemaining()) ch.write(buf)
                ch.force(true)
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
        private val HEADER_VLS1 = "VLS1".toByteArray(Charsets.US_ASCII)
        private val HEADER_VLF1 = "VLF1".toByteArray(Charsets.US_ASCII)
        private const val HEADER_LEN = 4
        private const val KEY_BYTES = 32
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val GCM_TAG_BYTES = 16
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

        /**
         * Inspects the on-disk `vault.key.linux` header (`VLS1` vs `VLF1`) without touching D-Bus
         * or triggering a Secret Service unlock prompt.
         */
        fun inspectKeyFileBackend(vaultDir: Path): LinuxKeyProtectionBackend? = runCatching {
            val keyFile = vaultDir.resolve(DesktopPlatform.LINUX_OS_KEY_FILE)
            if (!Files.isRegularFile(keyFile) || Files.size(keyFile) < HEADER_LEN) return@runCatching null
            val header = Files.newInputStream(keyFile).use { input ->
                val buf = ByteArray(HEADER_LEN)
                if (input.read(buf) == HEADER_LEN) buf else null
            } ?: return@runCatching null
            when {
                header.contentEquals(HEADER_VLS1) -> LinuxKeyProtectionBackend.SECRET_SERVICE
                header.contentEquals(HEADER_VLF1) -> LinuxKeyProtectionBackend.LOCAL_KEYFILE_0600
                else -> null
            }
        }.getOrNull()

        fun computeVaultId(vaultDir: Path): String {
            val normalized = vaultDir.toAbsolutePath().normalize().toString()
            val hash = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(StandardCharsets.UTF_8))
            return hash.copyOfRange(0, 8).toHex()
        }

        fun readLinuxMachineId(): String {
            val candidates = listOf(Path.of("/etc/machine-id"), Path.of("/var/lib/dbus/machine-id"))
            for (p in candidates) {
                val id = runCatching {
                    if (Files.isRegularFile(p)) Files.readString(p, StandardCharsets.UTF_8).trim() else ""
                }.getOrDefault("")
                if (id.isNotEmpty()) return id
            }
            return "vaelith-linux-host-fallback"
        }
    }
}

object PlatformSecretProtectorFactory {
    fun createDefault(
        vaultDir: Path,
        os: DesktopOs = DesktopPlatform.currentOs(),
    ): SecretProtector = when (os) {
        DesktopOs.WINDOWS -> WindowsDpapiBridge()
        else -> LinuxSecretProtector(vaultDir = vaultDir)
    }
}
