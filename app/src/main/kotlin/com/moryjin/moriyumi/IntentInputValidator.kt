package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * Stage 3P (P3-05 & P3-06) + Defensive Media/Stream Confinement:
 * Strict boundary validation for incoming exported Activity Intents (ACTION_SEND, deep links),
 * canonical path confinement for FileProvider exports and local media attachments,
 * and bounded UTF-8 stream readers against OOM DoS.
 */
object IntentInputValidator {
    const val MAX_SHARED_TEXT_CHARS = 500_000
    const val MAX_SHARED_SUBJECT_CHARS = 512
    const val MAX_NOTE_ID_CHARS = 128
    const val MAX_BACKUP_IMPORT_BYTES = 65L * 1024L * 1024L
    private val SAFE_NOTE_ID_REGEX = Regex("^[A-Za-z0-9_\\-:.]{1,128}$")

    fun validateNoteId(rawId: String?): String? {
        val trimmed = rawId?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > MAX_NOTE_ID_CHARS) return null
        return if (SAFE_NOTE_ID_REGEX.matches(trimmed)) trimmed else null
    }

    fun validateSharedText(
        mimeType: String?,
        rawText: String?,
        rawSubject: String?,
    ): Result<Pair<String, String?>> = runCatching {
        val mime = mimeType?.trim()?.lowercase().orEmpty()
        require(mime.startsWith("text/")) { tr("نوع المحتوى المشارك غير مدعوم") }
        val text = rawText?.replace("\u0000", "").orEmpty()
        require(text.isNotBlank()) { tr("النص المشارك فارغ") }
        require(text.length <= MAX_SHARED_TEXT_CHARS) { trf("النص المشارك يتجاوز الحد الآمن (%1\$s حرف)", MAX_SHARED_TEXT_CHARS) }
        val cleanSubject = rawSubject
            ?.replace("\u0000", "")
            ?.trim()
            ?.take(MAX_SHARED_SUBJECT_CHARS)
            ?.ifBlank { null }
        text to cleanSubject
    }

    enum class ExternalDocumentKind {
        PDF,
        DOCX,
        TEXT_OR_MARKDOWN,
    }

    private const val MIME_PDF = "application/pdf"
    private const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private val ALLOWED_TEXT_DOC_MIMES = setOf("text/markdown", "text/x-markdown", "text/plain")

    private fun classifyDocumentMime(mime: String?): ExternalDocumentKind? {
        val norm = mime?.trim()?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        return when {
            norm == MIME_PDF -> ExternalDocumentKind.PDF
            norm == MIME_DOCX -> ExternalDocumentKind.DOCX
            norm in ALLOWED_TEXT_DOC_MIMES -> ExternalDocumentKind.TEXT_OR_MARKDOWN
            else -> null
        }
    }

    /**
     * Validates incoming ACTION_VIEW / ACTION_SEND document URIs (PDF, DOCX, Markdown, TXT):
     * - Enforces external `content://` scheme with non-empty, safe, non-self authority.
     * - Prevents MIME spoofing by trusting [resolvedMime] whenever the provider reports a concrete type
     *   (allowing fallback to [declaredMime] only when [resolvedMime] is blank or generic `application/octet-stream`).
     */
    fun validateExternalDocumentUri(
        declaredMime: String?,
        scheme: String?,
        authority: String?,
        appPackageName: String,
        resolvedMime: String?,
    ): Result<ExternalDocumentKind> = runCatching {
        require(scheme.equals("content", ignoreCase = true)) {
            tr("مصدر الملف غير مسموح (يجب أن يكون content://)")
        }
        val auth = authority?.trim()?.lowercase().orEmpty()
        val ownPkg = appPackageName.trim().lowercase()
        require(auth.isNotEmpty() && !auth.contains('@') && !auth.contains(':')) {
            tr("مصدر URI غير مكتمل")
        }
        val hostAuth = auth.substringAfterLast('@').substringBefore(':')
        require(hostAuth != "$ownPkg.fileprovider" && hostAuth != ownPkg && !hostAuth.startsWith("$ownPkg.")) {
            tr("لا يُسمح بإعادة فتح ملفات داخلية خاصة بالتطبيق")
        }

        val normResolved = resolvedMime?.trim()?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        val kind = when {
            normResolved.isNotEmpty() && normResolved != "application/octet-stream" -> {
                classifyDocumentMime(normResolved)
                    ?: error(tr("نوع الملف الفعلي غير مدعوم"))
            }
            else -> {
                classifyDocumentMime(declaredMime)
                    ?: error(tr("نوع الملف غير مدعوم"))
            }
        }
        kind
    }

    fun validateSharedImageUri(
        declaredMime: String?,
        scheme: String?,
        authority: String?,
        appPackageName: String,
        resolvedMime: String?,
    ): Result<Unit> = runCatching {
        val normDeclared = declaredMime?.trim()?.lowercase().orEmpty()
        require(normDeclared.startsWith("image/")) { tr("نوع الصورة غير صالح") }
        require(scheme.equals("content", ignoreCase = true)) { tr("مصدر الصورة غير مسموح (يجب أن يكون content://)") }
        val auth = authority?.trim()?.lowercase().orEmpty()
        val ownPkg = appPackageName.trim().lowercase()
        require(auth.isNotEmpty() && !auth.contains('@') && !auth.contains(':')) { tr("مصدر URI غير مكتمل") }
        val hostAuth = auth.substringAfterLast('@').substringBefore(':')
        require(hostAuth != "$ownPkg.fileprovider" && hostAuth != ownPkg && !hostAuth.startsWith("$ownPkg.")) {
            tr("لا يُسمح بإعادة مشاركة ملفات داخلية خاصة بالتطبيق")
        }
        if (!resolvedMime.isNullOrBlank()) {
            require(resolvedMime.trim().lowercase().startsWith("image/")) {
                tr("نوع MIME الفعلي للملف ليس صورة")
            }
        }
    }

    /**
     * Verifies via canonical paths that [targetFile] resides strictly inside `<cacheDir>/exports/`,
     * preventing traversal (`..`), sibling-prefix tricks (`exports_evil`), or exposure of `filesDir`/`databases`.
     */
    fun isFileConfinedToExportsDir(cacheDir: File, targetFile: File): Boolean = runCatching {
        val exportsRoot = File(cacheDir, "exports").canonicalFile
        val resolvedTarget = targetFile.canonicalFile
        val rootPath = exportsRoot.path
        val targetPath = resolvedTarget.path
        targetPath != rootPath && targetPath.startsWith(rootPath + File.separator)
    }.getOrDefault(false)

    /**
     * Validates attachment / tree-node / PDF source URIs against backup-injected local-file reads:
     * - Rejects `file://`, `http://`, `https://`, `javascript:`, NUL bytes, and self-FileProvider URIs.
     * - Allows external `content://` URIs whose authority is non-empty and not owned by this app.
     * - Allows raw filesystem paths ONLY when canonically confined strictly inside [allowedLocalDirs].
     */
    fun isSafeMediaSourceUri(
        uriString: String?,
        appPackageName: String,
        allowedLocalDirs: List<File> = emptyList(),
    ): Boolean {
        val trimmed = uriString?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.contains('\u0000')) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("file://") || lower.startsWith("http://") || lower.startsWith("https://")) {
            return false
        }
        if (lower.startsWith("content://")) {
            val afterScheme = trimmed.substring("content://".length)
            val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').trim().lowercase()
            if (authority.isEmpty() || authority.contains('@') || authority.contains(':')) return false
            val hostAuth = authority.substringAfterLast('@').substringBefore(':')
            val ownPkg = appPackageName.trim().lowercase()
            if (ownPkg.isNotEmpty() && (hostAuth == "$ownPkg.fileprovider" || hostAuth == ownPkg || hostAuth.startsWith("$ownPkg."))) {
                return false
            }
            return true
        }
        // Reject any other explicit URI scheme (e.g., data:, asset:, jar:)
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(trimmed)) return false
        if (allowedLocalDirs.isEmpty()) return false
        return runCatching {
            val resolvedTarget = File(trimmed).canonicalFile.path
            allowedLocalDirs.any { root ->
                val rootPath = root.canonicalFile.path
                resolvedTarget != rootPath && resolvedTarget.startsWith(rootPath + File.separator)
            }
        }.getOrDefault(false)
    }

    /**
     * Reads UTF-8 text from [input] up to [maxBytes], failing closed before allocating unbounded memory.
     */
    fun readBoundedUtf8Text(
        input: InputStream,
        maxBytes: Long = MAX_BACKUP_IMPORT_BYTES,
    ): Result<String> = runCatching {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= maxBytes) { tr("حجم النسخة المشفّرة يتجاوز الحد الآمن") }
            baos.write(buf, 0, n)
        }
        baos.toString(Charsets.UTF_8.name())
    }
}
