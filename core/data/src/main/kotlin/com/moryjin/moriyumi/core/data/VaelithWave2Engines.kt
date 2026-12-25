package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.NoteSummary
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * VÆLITH 1.2 «NEON» — Wave W2 Pure-Kotlin Engines:
 * 1. [CustomFontValidator]: Magic-header validation (`TTF` / `OTF`) + Zip-Slip/size-guarded `.zip` font bundle extractor.
 * 2. [VaelithWrappedEngine]: Privacy-first offline writing analytics built strictly from [NoteSummary] (`H1` compliant).
 */
object CustomFontValidator {

    const val MAX_SINGLE_FONT_BYTES = 15 * 1024 * 1024 // 15 MB per font file
    const val MAX_ZIP_FONTS = 30

    data class ExtractedFontFile(
        val fileName: String,
        val format: String, // "TTF" or "OTF"
        val bytes: ByteArray,
    ) {
        val displayName: String
            get() = fileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
    }

    /**
     * Validates TrueType (`00 01 00 00` / `true`) or OpenType (`OTTO`) binary magic header.
     */
    fun detectValidFontFormat(bytes: ByteArray): String? {
        if (bytes.size < 12 || bytes.size > MAX_SINGLE_FONT_BYTES) return null
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return when {
            // OpenType CFF ('O','T','T','O')
            b0 == 0x4F && b1 == 0x54 && b2 == 0x54 && b3 == 0x4F -> "OTF"
            // TrueType (0x00010000) or Apple TrueType ('t','r','u','e')
            (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) ||
                (b0 == 0x74 && b1 == 0x72 && b2 == 0x75 && b3 == 0x65) -> "TTF"
            else -> null
        }
    }

    fun sanitizeFontFileName(rawName: String, format: String): String {
        val ext = if (format == "OTF") ".otf" else ".ttf"
        val rawLeaf = rawName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^\p{L}\p{N}_.\-]+"""), "_")
            .trim('_', '.')
        val rawStem = when {
            rawLeaf.endsWith(".ttf", true) -> rawLeaf.dropLast(4)
            rawLeaf.endsWith(".otf", true) -> rawLeaf.dropLast(4)
            else -> rawLeaf
        }.trim('_', '.').take(60).ifBlank { "custom_font" }
        return "$rawStem$ext"
    }

    /**
     * Extracts valid `.ttf`/`.otf` fonts from a single font file or a `.zip` bundle with strict
     * Zip-Slip and Zip-Bomb guards (`<= 15 MB` per font, `<= 30` fonts per archive).
     */
    fun extractFontsFromInput(fileName: String, rawBytes: ByteArray): Result<List<ExtractedFontFile>> = runCatching {
        require(rawBytes.isNotEmpty()) { "الملف فارغ" }
        val directFormat = detectValidFontFormat(rawBytes)
        if (directFormat != null) {
            return@runCatching listOf(
                ExtractedFontFile(
                    fileName = sanitizeFontFileName(fileName, directFormat),
                    format = directFormat,
                    bytes = rawBytes,
                ),
            )
        }

        // Check ZIP magic header (`PK\x03\x04`)
        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() && rawBytes[3] == 0x04.toByte()
        require(isZip) { "الملف ليس خطاً صالحاً (.ttf / .otf) ولا أرشيف .zip" }

        val extracted = mutableListOf<ExtractedFontFile>()
        val usedFileNames = HashSet<String>()
        val buf = ByteArray(8192)
        var entryCount = 0
        var totalDecompressedBytes = 0L
        val maxZipEntries = 200
        val maxTotalBytes = 32L * 1024L * 1024L
        ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                require(entryCount <= maxZipEntries) { "عدد الملفات داخل حزمة الخطوط يتجاوز الحد الآمن" }
                val name = entry.name
                val hasTraversalSegment = name.split('/', '\\').any { it == ".." }
                require(
                    !hasTraversalSegment && !name.startsWith("/") && !name.startsWith("\\") && !name.contains(':'),
                ) { "مسار غير آمن داخل حزمة الخطوط: $name" }

                if (!entry.isDirectory && (name.endsWith(".ttf", true) || name.endsWith(".otf", true))) {
                    require(extracted.size < MAX_ZIP_FONTS) { "الحد الأقصى هو $MAX_ZIP_FONTS خطاً في الحزمة الواحدة" }
                    val out = ByteArrayOutputStream()
                    var size = 0
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        size += read
                        totalDecompressedBytes += read
                        require(size <= MAX_SINGLE_FONT_BYTES) { "حجم الخط يتجاوز الحد الآمن (15 MB)" }
                        require(totalDecompressedBytes <= maxTotalBytes) { "الحجم الإجمالي لحزمة الخطوط يتجاوز الحد الآمن (32 MB)" }
                        out.write(buf, 0, read)
                    }
                    val fontBytes = out.toByteArray()
                    val fmt = detectValidFontFormat(fontBytes)
                    if (fmt != null) {
                        val baseName = sanitizeFontFileName(name, fmt)
                        var uniqueName = baseName
                        var suffix = 2
                        val stem = baseName.substringBeforeLast('.')
                        val ext = baseName.substringAfterLast('.', "")
                        while (!usedFileNames.add(uniqueName.lowercase())) {
                            uniqueName = if (ext.isNotEmpty()) "${stem}_$suffix.$ext" else "${stem}_$suffix"
                            suffix++
                        }
                        extracted += ExtractedFontFile(
                            fileName = uniqueName,
                            format = fmt,
                            bytes = fontBytes,
                        )
                    }
                } else if (!entry.isDirectory) {
                    // Drain skipped non-font entries under the global decompressed byte cap to defeat Zip-Bombs
                    val skipBudget = (maxTotalBytes - totalDecompressedBytes).coerceAtLeast(0L)
                    val drained = VaelithApi24Compat.drainZipEntryBounded(zis, skipBudget)
                    require(drained >= 0L) { "الحجم الإجمالي لحزمة الخطوط يتجاوز الحد الآمن (32 MB)" }
                    totalDecompressedBytes += drained
                }
                zis.closeEntry()
            }
        }
        require(extracted.isNotEmpty()) { "لم يُعثر على خطوط .ttf أو .otf صالحة داخل الحزمة" }
        extracted
    }
}

data class VaelithWrappedReport(
    val totalNotes: Int,
    val totalWords: Int,
    val totalReadingMinutes: Int,
    val pinnedCount: Int,
    val favoriteCount: Int,
    val linkedNotesCount: Int,
    val topTags: List<Pair<String, Int>>,
    val writerArchetypeAr: String,
    val writerArchetypeEn: String,
    val longestNoteTitle: String? = null,
) {
    val topTag: String?
        get() = topTags.firstOrNull()?.first
}

object VaelithWrappedEngine {

    /** Computes rich personal writing insights purely from [NoteSummary] (zero full content read — H1 safe). */
    fun buildReport(
        summaries: List<NoteSummary>,
        nowMs: Long = System.currentTimeMillis(),
        tags: List<com.moryjin.moriyumi.core.model.TagItem> = emptyList(),
    ): VaelithWrappedReport {
        val publicNotes = summaries.filter {
            !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val tagNameById = tags.associate { it.id to it.name.trim().lowercase().removePrefix("#") }
        val totalWords = publicNotes.sumOf { it.cachedWordCount.coerceAtLeast(0) }
        val totalReadingMin = ((totalWords + 179) / 180).coerceAtLeast(if (totalWords > 0) 1 else 0)
        val tagFreq = HashMap<String, Int>()
        for (n in publicNotes) {
            val perNoteTags = HashSet<String>()
            for (tag in n.cachedInlineTags) {
                val clean = tag.trim().lowercase().removePrefix("#")
                if (clean.isNotEmpty()) perNoteTags.add(clean)
            }
            for (tid in n.tagIds) {
                val clean = tagNameById[tid].orEmpty()
                if (clean.isNotEmpty()) perNoteTags.add(clean)
            }
            for (clean in perNoteTags) {
                tagFreq[clean] = (tagFreq[clean] ?: 0) + 1
            }
        }
        val topTags = tagFreq.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value }
        val linkedCount = publicNotes.count { it.cachedLinkCount > 0 }
        val longestPublicTitle = publicNotes
            .maxByOrNull { it.cachedWordCount }
            ?.title
            ?.takeIf { it.isNotBlank() }
        val (archAr, archEn) = when {
            totalWords >= 25_000 -> "روائيّ العوالم العميقة" to "Grand Novelist"
            linkedCount >= 12 -> "مهندس المعرفة المترابطة" to "Knowledge Architect"
            publicNotes.size >= 40 -> "حافظ الأفكار السريع" to "Prolific Thinker"
            totalWords >= 3_000 -> "كاتب الأتيليه الهادئ" to "Atelier Writer"
            else -> "بداية رحلة نيون" to "Neon Explorer"
        }
        return VaelithWrappedReport(
            totalNotes = publicNotes.size,
            totalWords = totalWords,
            totalReadingMinutes = totalReadingMin,
            pinnedCount = publicNotes.count { it.isPinned },
            favoriteCount = publicNotes.count { it.isFavorite },
            linkedNotesCount = linkedCount,
            topTags = topTags,
            writerArchetypeAr = archAr,
            writerArchetypeEn = archEn,
            longestNoteTitle = longestPublicTitle,
        )
    }
}
