package com.moryjin.moriyumi.core.data

/**
 * VÆLITH 1.2 «NEON» — Shared Pure-Kotlin Writing, List, Harakat, Poetry & Voice Punctuation Engines.
 * Zero Android dependencies: powers both Android (`:app`) and Windows Desktop (`:desktop`).
 */

enum class WordListStyle(val labelAr: String, val previewPrefix: String) {
    WESTERN_DECIMAL("أرقام (1. 2. 3.)", "1. "),
    ARABIC_DECIMAL("أرقام عربية (١. ٢. ٣.)", "١. "),
    ROMAN_UPPER("روماني كبير (I. II. III.)", "I. "),
    ROMAN_LOWER("روماني صغير (i. ii. iii.)", "i. "),
    ARABIC_LETTERS("حروف عربية (أ. ب. ج.)", "أ. "),
    LATIN_LOWER("حروف لاتينية (a. b. c.)", "a. "),
    BULLET_DOT("نقاط كلاسيكية (•)", "• "),
    BULLET_DIAMOND("معين هندسي (◆)", "◆ "),
    EMOJI_STAR("إيموجي مخصّص (✨)", "✨ "),
}

object SmartListEngine {

    private val ARABIC_LETTERS = listOf(
        "أ", "ب", "ج", "د", "هـ", "و", "ز", "ح", "ط", "ي",
        "ك", "ل", "م", "ن", "س", "ع", "ف", "ص", "ق", "ر",
        "ش", "ت", "ث", "خ", "ذ", "ض", "ظ", "غ",
    )

    private val ROMAN_TABLE = listOf(
        1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
        100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
        10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
    )

    fun intToRoman(number: Int, lowercase: Boolean = false): String {
        val clamped = number.coerceIn(1, 3999)
        var rem = clamped
        val sb = StringBuilder()
        for ((value, symbol) in ROMAN_TABLE) {
            while (rem >= value) {
                sb.append(symbol)
                rem -= value
            }
        }
        return if (lowercase) sb.toString().lowercase() else sb.toString()
    }

    fun romanToInt(raw: String): Int? {
        val s = raw.trim().uppercase()
        if (s.isEmpty() || !s.all { it in "IVXLCDM" }) return null
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10, 'L' to 50, 'C' to 100, 'D' to 500, 'M' to 1000)
        var total = 0
        var prev = 0
        for (i in s.length - 1 downTo 0) {
            val v = values[s[i]] ?: return null
            if (v < prev) total -= v else total += v
            prev = v
        }
        if (total <= 0 || total > 3999) return null
        // Validate canonical Roman representation so words like "I" or "IV" match cleanly
        return if (intToRoman(total) == s) total else null
    }

    fun toArabicIndicDigits(number: Int): String =
        number.toString().map { ch ->
            if (ch in '0'..'9') ('٠'.code + (ch - '0')).toChar() else ch
        }.joinToString("")

    fun parseArabicIndicDigits(raw: String): Int? {
        val ascii = raw.map { ch ->
            if (ch in '٠'..'٩') ('0'.code + (ch - '٠')).toChar() else ch
        }.joinToString("")
        return ascii.toIntOrNull()
    }

    fun formatPrefix(style: WordListStyle, index: Int, customEmoji: String = "✨"): String {
        val safeIdx = index.coerceAtLeast(1)
        return when (style) {
            WordListStyle.WESTERN_DECIMAL -> "$safeIdx. "
            WordListStyle.ARABIC_DECIMAL -> "${toArabicIndicDigits(safeIdx)}. "
            WordListStyle.ROMAN_UPPER -> "${intToRoman(safeIdx, lowercase = false)}. "
            WordListStyle.ROMAN_LOWER -> "${intToRoman(safeIdx, lowercase = true)}. "
            WordListStyle.ARABIC_LETTERS -> "${ARABIC_LETTERS[(safeIdx - 1) % ARABIC_LETTERS.size]}. "
            WordListStyle.LATIN_LOWER -> "${('a'.code + ((safeIdx - 1) % 26)).toChar()}. "
            WordListStyle.BULLET_DOT -> "• "
            WordListStyle.BULLET_DIAMOND -> "◆ "
            WordListStyle.EMOJI_STAR -> "${customEmoji.trim().ifEmpty { "✨" }} "
        }
    }

    /**
     * Given the line before the cursor when the user presses Enter, returns:
     * - The next automatic list prefix (e.g. `"IV. "` after `"III. text"`), OR
     * - `null` if the line is not a list item, OR
     * - `""` (empty string) to signal exiting the list cleanly when the current item is empty.
     */
    fun nextLinePrefixOnEnter(currentLine: String): String? {
        val indent = currentLine.takeWhile { it == ' ' || it == '\t' }
        val body = currentLine.substring(indent.length)

        // 1. Western decimal: "3. item"
        Regex("""^(\d+)\.\s+(.*)$""").matchEntire(body)?.let { m ->
            val content = m.groupValues[2]
            if (content.isBlank()) return ""
            val nextNum = (m.groupValues[1].toIntOrNull() ?: 1) + 1
            return "$indent$nextNum. "
        }

        // 2. Arabic-Indic decimal: "٣. عنصر"
        Regex("""^([٠-٩]+)\.\s+(.*)$""").matchEntire(body)?.let { m ->
            val content = m.groupValues[2]
            if (content.isBlank()) return ""
            val nextNum = (parseArabicIndicDigits(m.groupValues[1]) ?: 1) + 1
            return "$indent${toArabicIndicDigits(nextNum)}. "
        }

        // 3. Roman numerals: "IV. item", "I. item", or lowercase "i. / ii. / iv. item"
        // Exclude single lowercase Latin letters (c, d, l, m, v, x) so Latin lists ("c. -> d.") are not hijacked as Roman.
        Regex("""^([IVXLCDM]+|[ivxlcdm]+)\.\s+(.*)$""").matchEntire(body)?.let { m ->
            val token = m.groupValues[1]
            val isSingleLowerLatinLetter = token.length == 1 && token[0] in "cdlmvx"
            if (!isSingleLowerLatinLetter) {
                val parsed = romanToInt(token)
                if (parsed != null) {
                    val content = m.groupValues[2]
                    if (content.isBlank()) return ""
                    val lower = token.first().isLowerCase()
                    return "$indent${intToRoman(parsed + 1, lowercase = lower)}. "
                }
            }
        }

        // 4. Arabic letter list: "ب. عنصر" (covers full Arabic alphabet including ف ق ك ل م ن ه و ي)
        Regex("""^([أ-ي]ـ?)\.\s+(.*)$""").matchEntire(body)?.let { m ->
            val letter = m.groupValues[1]
            val idx = ARABIC_LETTERS.indexOf(letter)
            if (idx >= 0) {
                val content = m.groupValues[2]
                if (content.isBlank()) return ""
                val nextLetter = ARABIC_LETTERS[(idx + 1) % ARABIC_LETTERS.size]
                return "$indent$nextLetter. "
            }
        }

        // 5. Latin lowercase letter list: "b. item" (skip single "i" which matched Roman above)
        Regex("""^([a-z])\.\s+(.*)$""").matchEntire(body)?.let { m ->
            val ch = m.groupValues[1][0]
            val content = m.groupValues[2]
            if (content.isBlank()) return ""
            val nextChar = if (ch == 'z') 'a' else (ch + 1)
            return "$indent$nextChar. "
        }

        // 6. Standard bullets & custom emoji prefixes: "• item", "◆ item", "✨ item"
        Regex("""^([•◆▪▸◦\-*]|\p{So}\uFE0F?)\s+(.*)$""").matchEntire(body)?.let { m ->
            val marker = m.groupValues[1]
            val content = m.groupValues[2]
            if (content.isBlank()) return ""
            return "$indent$marker "
        }

        return null
    }

    /** Formats a multi-line selection into the chosen Word-style list. */
    fun applyListToLines(text: String, style: WordListStyle, customEmoji: String = "✨"): String {
        val lines = text.replace("\r\n", "\n").split("\n")
        var itemIndex = 1
        return lines.joinToString("\n") { line ->
            if (line.isBlank()) {
                line
            } else {
                val stripped = stripListPrefix(line)
                val prefix = formatPrefix(style, itemIndex++, customEmoji)
                "$prefix$stripped"
            }
        }
    }

    fun stripListPrefix(line: String): String {
        val trimmed = line.trimStart()
        val patterns = listOf(
            Regex("""^\d+\.\s+"""),
            Regex("""^[٠-٩]+\.\s+"""),
            Regex("""^([IVXLCDM]+|[ivxlcdm]+)\.\s+"""),
            Regex("""^[أ-ي]ـ?\.\s+"""),
            Regex("""^[a-zA-Z]\.\s+"""),
            Regex("""^([•◆▪▸◦\-*]|\p{So}\uFE0F?)\s+"""),
        )
        for (p in patterns) {
            if (p.containsMatchIn(trimmed)) {
                return trimmed.replaceFirst(p, "")
            }
        }
        return trimmed
    }
}

object ArabicHarakatHelper {
    const val FATHA = "\u064E"
    const val DAMMA = "\u064F"
    const val KASRA = "\u0650"
    const val SUKUN = "\u0652"
    const val SHADDA = "\u0651"
    const val TANWIN_FATH = "\u064B"
    const val TANWIN_DAMM = "\u064C"
    const val TANWIN_KASR = "\u064D"

    val QUICK_HARAKAT: List<Pair<String, String>> = listOf(
        "فتحة" to FATHA,
        "ضمة" to DAMMA,
        "كسرة" to KASRA,
        "سكون" to SUKUN,
        "شدة" to SHADDA,
        "تنوين فتح" to TANWIN_FATH,
        "تنوين ضم" to TANWIN_DAMM,
        "تنوين كسر" to TANWIN_KASR,
    )

    // Covers Arabic Tashkeel (U+064B..U+065F), superscript alef (U+0670), and Quranic marks (U+06D6..U+06ED)
    private val HARAKAT_REGEX = Regex("""[\u064B-\u065F\u0670\u06D6-\u06ED]""")

    fun stripHarakat(text: String): String = HARAKAT_REGEX.replace(text, "")

    fun hasHarakat(text: String): Boolean = HARAKAT_REGEX.containsMatchIn(text)
}

object ArabicDialogueHelper {
    fun formatDialogueLine(speakerText: String): String {
        val clean = speakerText.trim().trimStart('—', '-', ' ')
        return "— $clean"
    }

    fun wrapGuillemets(quote: String): String {
        val clean = quote.trim().trim('«', '»', '"', ' ')
        return "«$clean»"
    }
}

data class PoetryVerse(
    val sadr: String,
    val ajuz: String,
)

object ArabicPoetryFormatter {

    /**
     * Parses classical two-hemistich Arabic poetry lines separated by `***`, `///`, or `|`.
     */
    fun parseVerses(rawText: String): List<PoetryVerse> {
        val sepRegex = Regex("""\s*(?:\*\*\*|///|\|)\s*""")
        return rawText.replace("\r\n", "\n")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split(sepRegex, limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    PoetryVerse(parts[0].trim(), parts[1].trim())
                } else {
                    null
                }
            }
            .toList()
    }

    fun formatAsAlignedMarkdown(verses: List<PoetryVerse>): String =
        verses.joinToString("\n") { "${it.sadr}  ***  ${it.ajuz}" }
}

/**
 * VÆLITH 1.2 «NEON» — Deterministic Arabic & English Voice Punctuation Processor (`W1.7`).
 * Converts spoken punctuation cues into crisp written punctuation cleanly across Android & Windows.
 */
object VoicePunctuationProcessor {

    // ICU4C-safe boundaries (`(?<!\S)` / `(?!\S)`) — avoids variable-width lookbehind anchor issues on Android.
    private val AR_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""(?<!\S)فقرة جديدة(?!\S)""") to "\n\n",
        Regex("""(?<!\S)سطر جديد(?!\S)""") to "\n",
        Regex("""(?<!\S)علامة استفهام(?!\S)""") to "؟",
        Regex("""(?<!\S)علامة تعجب(?!\S)""") to "!",
        Regex("""(?<!\S)نقطتان رأسيتان(?!\S)""") to ":",
        Regex("""(?<!\S)نقطتان(?!\S)""") to ":",
        Regex("""(?<!\S)فاصلة منقوطة(?!\S)""") to "؛",
        Regex("""(?<!\S)فاصلة(?!\S)""") to "،",
        Regex("""(?<!\S)نقطة(?!\S)""") to ".",
        Regex("""(?<!\S)افتح قوس(?!\S)""") to "(",
        Regex("""(?<!\S)أغلق قوس(?!\S)""") to ")",
        Regex("""(?<!\S)افتح اقتباس(?!\S)""") to "«",
        Regex("""(?<!\S)أغلق اقتباس(?!\S)""") to "»",
    )

    private val EN_RULES: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\bnew paragraph\b""") to "\n\n",
        Regex("""(?i)\bnew line\b""") to "\n",
        Regex("""(?i)\bquestion mark\b""") to "?",
        Regex("""(?i)\bexclamation mark\b""") to "!",
        Regex("""(?i)\bsemicolon\b""") to ";",
        Regex("""(?i)\bcolon\b""") to ":",
        Regex("""(?i)\bcomma\b""") to ",",
        Regex("""(?i)\bperiod\b""") to ".",
        Regex("""(?i)\bfull stop\b""") to ".",
        Regex("""(?i)\bopen quote\b""") to "\"",
        Regex("""(?i)\bclose quote\b""") to "\"",
    )

    // Precompiled ICU4C-safe cleanup regexes (no non-ASCII escape sequences like `\«` or `\»`)
    private val CLEAN_BEFORE_CLOSE_PUNCT = Regex("""[ \t]+([.,،؛؟!:?)»])""")
    private val CLEAN_AFTER_OPEN_PUNCT = Regex("""([(«])[ \t]+""")
    private val CLEAN_NEWLINE_SPACES = Regex("""[ \t]*\n[ \t]*""")
    private val CLEAN_MULTI_SPACES = Regex("""[ \t]{2,}""")

    fun process(rawTranscript: String): String {
        if (rawTranscript.isBlank()) return ""
        var out = rawTranscript.trim()
        for ((regex, replacement) in AR_RULES) {
            out = regex.replace(out, replacement)
        }
        for ((regex, replacement) in EN_RULES) {
            out = regex.replace(out, replacement)
        }
        // Tighten spaces immediately before closing punctuation marks
        out = CLEAN_BEFORE_CLOSE_PUNCT.replace(out, "$1")
        out = CLEAN_AFTER_OPEN_PUNCT.replace(out, "$1")
        out = CLEAN_NEWLINE_SPACES.replace(out, "\n")
        out = CLEAN_MULTI_SPACES.replace(out, " ")
        return out.trim()
    }
}
