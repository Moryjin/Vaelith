package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import com.moryjin.moriyumi.core.model.FolderItem
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class DocumentSection(
    val index: Int,
    val label: String,
    val content: String,
)

/**
 * Pure-Kotlin Markdown (.md) + YAML Frontmatter + Obsidian-Compatible Vault (.zip) Engine,
 * plus Smart Document Section Splitter for zero-lag editing of massive 100,000+ word books.
 */
object MoriyumiMarkdownVaultEngine {
    const val MAX_MARKDOWN_BYTES = 15L * 1024L * 1024L

    /**
     * Stage 3P (P3-07): Safe Markdown / SAF file import enforcing filename sanitization,
     * path-traversal rejection, symlink refusal, size cap, and binary NUL rejection.
     */
    fun importMarkdownSafe(
        fileName: String,
        contentBytes: ByteArray,
        canonicalRoot: File? = null,
        candidateFile: File? = null,
        maxBytes: Long = MAX_MARKDOWN_BYTES,
    ): Result<ImportedDocument> = runCatching {
        val cleanName = fileName.trim()
        require(
            cleanName.isNotEmpty() &&
                (candidateFile == null || !cleanName.contains("..")) &&
                !cleanName.contains('/') &&
                !cleanName.contains('\\') &&
                !cleanName.contains('\u0000'),
        ) {
            tr("اسم الملف غير آمن أو يحتوي على مسار اجتياز (Path Traversal)")
        }
        if (candidateFile != null) {
            require(!VaelithApi24Compat.isLikelySymbolicLink(candidateFile)) {
                tr("لا يُسمح باستيراد الروابط الرمزية (Symlinks)")
            }
            if (canonicalRoot != null) {
                val rootPath = canonicalRoot.canonicalFile.path
                val filePath = candidateFile.canonicalFile.path
                require(filePath.startsWith(rootPath + File.separator)) {
                    tr("مسار الملف يخرج عن المجلد المصرح به")
                }
            }
        }
        require(contentBytes.size.toLong() <= maxBytes) {
            tr("حجم الملف النصي يتجاوز الحد الآمن (15 ميجابايت)")
        }
        require(contentBytes.none { it == 0.toByte() }) {
            tr("الملف يحتوي بيانات ثنائية غير نصية ولا يمكن استيراده كمستند Markdown")
        }
        val rawText = String(contentBytes, Charsets.UTF_8)
        importMarkdown(rawText, cleanName)
    }

    fun importMarkdown(rawText: String, fileName: String): ImportedDocument {
        val normalized = rawText.replace("\r\n", "\n").trimStart('\uFEFF')
        var body = normalized
        var frontmatterTitle = ""
        val frontmatterTags = mutableListOf<String>()

        if (normalized.startsWith("---\n")) {
            val nlEnd = normalized.indexOf("\n---\n", startIndex = 4)
            val eofEnd = if (nlEnd < 0 && normalized.endsWith("\n---")) normalized.length - 4 else -1
            val endIdx = if (nlEnd >= 4) nlEnd else eofEnd
            if (endIdx >= 4) {
                val fmBlock = normalized.substring(4, endIdx)
                val looksLikeYaml = fmBlock.lines().any { line ->
                    val t = line.trim()
                    t.isNotEmpty() && Regex("""^[A-Za-z0-9_-]+\s*:""").containsMatchIn(t)
                }
                if (looksLikeYaml) {
                    body = if (nlEnd >= 4) normalized.substring(endIdx + 5).trimStart('\n') else ""
                    var inTagsList = false
                    fmBlock.lines().forEach { line ->
                        val trimmed = line.trim()
                        when {
                            trimmed.startsWith("title:", ignoreCase = true) -> {
                                inTagsList = false
                                frontmatterTitle = trimmed.substringAfter(":").trim().trim('"', '\'')
                            }
                            trimmed.startsWith("tags:", ignoreCase = true) -> {
                                val rawAfter = trimmed.substringAfter(":").trim()
                                inTagsList = rawAfter.isEmpty()
                                val inline = rawAfter.trim('[', ']')
                                inline.split(',', ' ').map { it.trim().trimStart('#', '"', '\'') }
                                    .filter { it.isNotBlank() }
                                    .forEach { frontmatterTags.add(it) }
                            }
                            inTagsList && trimmed.startsWith("- ") -> {
                                val tag = trimmed.drop(2).trim().trimStart('#', '"', '\'')
                                if (tag.isNotBlank()) frontmatterTags.add(tag)
                            }
                            trimmed.isNotEmpty() && !trimmed.startsWith("#") -> {
                                inTagsList = false
                            }
                        }
                    }
                }
            }
        }

        val fallbackTitle = fileName
            .removeSuffix(".md")
            .removeSuffix(".MD")
            .removeSuffix(".markdown")
            .removeSuffix(".txt")
            .trim()

        val finalTitle = frontmatterTitle.ifBlank { fallbackTitle }.ifBlank { deriveDisplayTitle("", body) }
        val existingTags = MoriyumiKnowledgeEngine.extractInlineTags(body).map { it.lowercase() }.toSet()
        val missingTags = frontmatterTags.distinct().filter { it.lowercase() !in existingTags }
        val finalBody = if (missingTags.isNotEmpty()) {
            "$body\n\n${missingTags.joinToString(" ") { "#$it" }}".trim()
        } else {
            body
        }

        return ImportedDocument(
            title = finalTitle,
            content = finalBody,
            sourceFormat = "MD",
            extractedTags = frontmatterTags.distinct(),
        )
    }

    fun exportMarkdownWithFrontmatter(
        title: String,
        content: String,
        checklistItems: List<com.moryjin.moriyumi.core.model.ChecklistItem> = emptyList(),
    ): String {
        val cleanTitle = deriveDisplayTitle(title, content)
        val tags = MoriyumiKnowledgeEngine.extractInlineTags(content)
        val sb = StringBuilder(content.length + 128 + checklistItems.size * 32)
        sb.append("---\n")
        val yamlSafeTitle = cleanTitle
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\r", " ")
            .replace("\n", " ")
        sb.append("title: \"").append(yamlSafeTitle).append("\"\n")
        if (tags.isNotEmpty()) {
            sb.append("tags: [").append(tags.joinToString(", ")).append("]\n")
        }
        sb.append("---\n\n")
        val trimmedContent = content.trim()
        if (trimmedContent.isNotEmpty()) {
            sb.append(trimmedContent)
            sb.append("\n")
        }
        val extraChecklist = if (checklistItems.isEmpty() || trimmedContent.isEmpty()) {
            checklistItems
        } else {
            val taskRegex = Regex("""^\s*[-*]\s+\[[ xX]\]\s+(.+)$""")
            val existingTasks = trimmedContent.lines().mapNotNull { line ->
                taskRegex.matchEntire(line)?.groupValues?.get(1)?.trim()
            }.toHashSet()
            checklistItems.filterNot { it.text.trim() in existingTasks }
        }
        if (extraChecklist.isNotEmpty()) {
            if (trimmedContent.isNotEmpty()) sb.append("\n")
            extraChecklist.forEach { item ->
                sb.append(if (item.isDone) "- [x] " else "- [ ] ").append(item.text.trim()).append("\n")
            }
        }
        return sb.toString()
    }

    /**
     * Exports all notes as an Obsidian-compatible folder hierarchy ZIP archive of .md files.
     */
    fun exportVaultAsObsidianZip(
        notes: List<NoteItem>,
        folders: List<FolderItem>,
        output: OutputStream,
    ) {
        val folderNameById = folders.associate { it.id to sanitizePathSegment(it.name) }
        val usedPaths = HashSet<String>()
        ZipOutputStream(output).use { zos ->
            val nowMs = System.currentTimeMillis()
            // SEC-06: never export secret-locked or sealed Time Capsule notes into plaintext Obsidian ZIP archives
            notes.filter {
                !it.isTrashed &&
                    !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
            }.forEach { note ->
                val folderPrefix = note.folderId?.let { folderNameById[it] }?.takeIf { it.isNotBlank() }?.let { "$it/" } ?: ""
                val baseName = sanitizePathSegment(deriveDisplayTitle(note.title, note.content)).ifBlank { note.id }
                var path = "$folderPrefix$baseName.md"
                var suffix = 2
                while (!usedPaths.add(path.lowercase())) {
                    path = "$folderPrefix${baseName}_$suffix.md"
                    suffix++
                }
                zos.putNextEntry(ZipEntry(path))
                zos.write(exportMarkdownWithFrontmatter(note.title, note.content, note.checklistItems).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    /**
     * Splits a large document into logical heading/size sections for sectioned editing.
     */
    fun splitIntoSections(content: String, maxCharsPerSection: Int = 8_000): List<DocumentSection> {
        if (content.length <= maxCharsPerSection) {
            return listOf(DocumentSection(0, tr("المستند الكامل"), content))
        }
        val lines = content.split("\n")
        val sections = mutableListOf<DocumentSection>()
        val buf = StringBuilder()
        var hasLinesInBuf = false
        var currentLabel = tr("البداية")

        fun flush() {
            if (hasLinesInBuf || sections.isEmpty()) {
                sections.add(DocumentSection(sections.size, currentLabel, buf.toString()))
                buf.setLength(0)
                hasLinesInBuf = false
            }
        }

        for (line in lines) {
            val trimmed = line.trim()
            val isHeadingBreak = (trimmed.startsWith("# ") || trimmed.startsWith("## ")) && buf.length >= 600
            val isSizeBreak = buf.length + line.length >= maxCharsPerSection && hasLinesInBuf
            if (isHeadingBreak || isSizeBreak) {
                flush()
                currentLabel = if (trimmed.startsWith("#")) {
                    trimmed.trimStart('#', ' ').take(32).ifBlank { trf("القسم %1\$s", sections.size + 1) }
                } else {
                    trf("القسم %1\$s", sections.size + 1)
                }
            }
            if (hasLinesInBuf) buf.append("\n")
            buf.append(line)
            hasLinesInBuf = true
        }
        flush()
        return sections
    }

    fun joinSections(sections: List<DocumentSection>): String =
        sections.joinToString("\n") { it.content }

    private val WINDOWS_RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    private fun sanitizePathSegment(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim('.', ' ')
            .take(64)
        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") return "note"
        return if (cleaned.uppercase(java.util.Locale.US) in WINDOWS_RESERVED_NAMES) "_$cleaned" else cleaned
    }
}
