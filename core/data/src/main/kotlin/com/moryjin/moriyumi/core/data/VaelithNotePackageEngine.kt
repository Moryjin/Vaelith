package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.security.MoriyumiSecurityEngine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class VaelithPackageManifest(
    val format: String = FORMAT_ID,
    val formatVersion: Int = 1,
    val appVersion: String = MoriyumiReleaseInfo.VERSION_NAME,
    val createdAtMs: Long = System.currentTimeMillis(),
    val encrypted: Boolean = false,
    val payloadSha256: String = "",
    val noteTitle: String = "",
) {
    companion object {
        const val FORMAT_ID = "VAELITH_NOTE_PACKAGE"
    }
}

@Serializable
data class VaelithNotePayload(
    val note: NoteItem,
    val folderName: String? = null,
    val tagNames: List<String> = emptyList(),
)

data class DecodedVaelithPackage(
    val manifest: VaelithPackageManifest,
    val payload: VaelithNotePayload,
)

/**
 * VÆLITH 1.2 «NEON» — Official `.vaelith` Portable Note Package Format (`W4.1`).
 *
 * Container layout:
 * - Magic header bytes: `VLTH1\n` (allows reliable sniffing even when messaging apps strip `.vaelith`)
 * - Mode 0 (`PLAIN`): `VLTH1\nP\n` + standard ZIP containing `manifest.json` + `note.json`
 * - Mode 1 (`ENCRYPTED`): `VLTH1\nE\n` + UTF-8 `MYV3` AES-256-GCM authenticated envelope
 *   (derived via PBKDF2-HMAC-SHA256 600,000 iterations) wrapping the Base64-encoded ZIP container.
 *
 * Hardening:
 * - Strict Zip-Slip path rejection (`..`, `/`, `\`, unexpected entries)
 * - Strict Zip-Bomb decompression limit (20 MB max)
 * - SHA-256 payload integrity verification
 */
object VaelithNotePackageEngine {

    private val MAGIC_PLAIN = "VLTH1\nP\n".toByteArray(Charsets.UTF_8)
    private val MAGIC_ENCRYPTED = "VLTH1\nE\n".toByteArray(Charsets.UTF_8)
    private const val MAX_DECOMPRESSED_BYTES = 20 * 1024 * 1024 // 20 MB Zip-Bomb guard
    private const val MAX_ZIP_ENTRIES = 16

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun isVaelithPackage(bytes: ByteArray): Boolean =
        startsWith(bytes, MAGIC_PLAIN) || startsWith(bytes, MAGIC_ENCRYPTED)

    fun isEncryptedPackage(bytes: ByteArray): Boolean =
        startsWith(bytes, MAGIC_ENCRYPTED)

    fun encodePackage(
        note: NoteItem,
        folderName: String? = null,
        tagNames: List<String> = emptyList(),
        passphrase: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): ByteArray {
        // Strip private sender device paths & orphan IDs before serializing portable package
        val portableNote = note.copy(
            folderId = null,
            tagIds = emptyList(),
            attachments = emptyList(),
            sourcePdfUri = null,
            sourcePdfPage = null,
            treeNodeImageUri = null,
            reminderAtMs = null,
            isStatusBarPinned = false,
            isSecretLocked = false,
            isLockedContentUnavailable = false,
        )
        val payload = VaelithNotePayload(
            note = portableNote,
            folderName = folderName,
            tagNames = tagNames,
        )
        val noteJsonBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val payloadHash = sha256Hex(noteJsonBytes)
        val isEncrypted = !passphrase.isNullOrBlank()
        val manifest = VaelithPackageManifest(
            createdAtMs = nowMs,
            encrypted = isEncrypted,
            payloadSha256 = payloadHash,
            noteTitle = if (isEncrypted) "" else note.title.take(120),
        )
        val manifestBytes = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)

        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifestBytes)
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("note.json"))
                zos.write(noteJsonBytes)
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        return if (isEncrypted) {
            val b64Zip = VaelithApi24Compat.encodeBase64(zipBytes)
            val pass = passphrase?.trim().orEmpty()
            val envelope = MoriyumiSecurityEngine.encryptAesGcmHex(b64Zip, pass)
            MAGIC_ENCRYPTED + envelope.toByteArray(Charsets.UTF_8)
        } else {
            MAGIC_PLAIN + zipBytes
        }
    }

    fun decodePackage(
        bytes: ByteArray,
        passphrase: String? = null,
    ): Result<DecodedVaelithPackage> = runCatching {
        val isEncryptedPkg = startsWith(bytes, MAGIC_ENCRYPTED)
        // Base64 (4/3) + hex (2x) expands encrypted ZIP payloads ~2.67x; allow up to 3x outer cap while readSafeZipEntries still enforces MAX_DECOMPRESSED_BYTES on inner entries.
        val maxOuterBytes = if (isEncryptedPkg) MAX_DECOMPRESSED_BYTES * 3 else MAX_DECOMPRESSED_BYTES
        require(bytes.size <= maxOuterBytes) { "حجم حزمة .vaelith يتجاوز الحد الآمن" }
        val zipBytes = when {
            startsWith(bytes, MAGIC_PLAIN) -> {
                bytes.copyOfRange(MAGIC_PLAIN.size, bytes.size)
            }
            isEncryptedPkg -> {
                val pass = passphrase?.trim().orEmpty()
                require(pass.isNotEmpty()) { "هذه الحزمة محمية بكلمة مرور — أدخل كلمة المرور لفتحها" }
                val envelope = String(bytes, MAGIC_ENCRYPTED.size, bytes.size - MAGIC_ENCRYPTED.size, Charsets.UTF_8)
                require(envelope.startsWith("MYV3:")) { "صيغة تشفير حزمة .vaelith غير مدعومة" }
                val b64Zip = MoriyumiSecurityEngine.decryptAesGcmHex(envelope, pass).getOrThrow()
                VaelithApi24Compat.decodeBase64(b64Zip)
            }
            else -> error("الملف ليس حزمة .vaelith صالحة")
        }

        val entries = readSafeZipEntries(zipBytes)
        val manifestBytes = entries["manifest.json"] ?: error("ملف manifest.json مفقود داخل حزمة .vaelith")
        val noteBytes = entries["note.json"] ?: error("ملف note.json مفقود داخل حزمة .vaelith")

        val manifest = json.decodeFromString<VaelithPackageManifest>(String(manifestBytes, Charsets.UTF_8))
        require(manifest.format == VaelithPackageManifest.FORMAT_ID) { "معرّف صيغة حزمة .vaelith غير معروف" }
        require(manifest.encrypted == isEncryptedPkg) { "تعارض في حالة تشفير حزمة .vaelith" }
        require(manifest.payloadSha256.isNotBlank()) { "بصمة التحقق مفقودة داخل حزمة .vaelith" }
        val actualHash = sha256Hex(noteBytes)
        require(actualHash.equals(manifest.payloadSha256, ignoreCase = true)) {
            "فشل التحقق من سلامة ملف الملاحظة داخل .vaelith"
        }
        val payload = json.decodeFromString<VaelithNotePayload>(String(noteBytes, Charsets.UTF_8))
        DecodedVaelithPackage(manifest = manifest, payload = payload)
    }

    private fun readSafeZipEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0
        val buf = ByteArray(8192)
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ZIP_ENTRIES) { "عدد الملفات داخل الحزمة يتجاوز الحد الآمن" }
                val name = entry.name
                // Strict segment-based Zip-Slip guard: reject absolute paths, drive letters, backslashes, or `..` segments
                require(
                    name.isNotBlank() &&
                        name.split('/', '\\').none { it == ".." } &&
                        !name.contains('\\') &&
                        !name.startsWith("/") &&
                        !name.contains(':'),
                ) { "مسار غير آمن داخل الأرشيف: $name" }

                if (!entry.isDirectory) {
                    val out = ByteArrayOutputStream()
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_DECOMPRESSED_BYTES) {
                            "الحجم المفكوك لحزمة .vaelith يتجاوز الحد الآمن (Zip-Bomb Guard)"
                        }
                        out.write(buf, 0, read)
                    }
                    result[name] = out.toByteArray()
                }
                zis.closeEntry()
            }
        }
        return result
    }

    private fun startsWith(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }
}
