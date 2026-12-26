package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

enum class ProofreadCategory(val labelAr: String) {
    SPELLING("إملاء وتهجئة"),
    HAMZA_AR("همزات وتاء مربوطة"),
    PUNCTUATION("ترقيم ومسافات"),
    REPETITION("تكرار كلمة"),
    BRACKETS("أقواس وروابط"),
}

data class ProofreadIssue(
    val start: Int,
    val end: Int,
    val original: String,
    val suggestion: String,
    val reason: String,
    val category: ProofreadCategory,
    val canAutoFix: Boolean = true,
)

/**
 * 100% Offline Multilingual Proofreading & Spell-Check Engine (Zero INTERNET Permission).
 * Shared across Android & Windows Desktop:
 * - High-precision Arabic orthography (hamza, common ة/ه confusions, tanween, phrases)
 * - Common English typos & missing apostrophe contractions (case-preserving)
 * - Universal 12-language style checks (duplicate consecutive words, space before punctuation,
 *   double spaces outside Markdown code blocks, unclosed brackets / [[WikiLinks]])
 */
object VaelithProofreadingEngine {

    private val arabicPhraseRules: List<Pair<Regex, String>> = listOf(
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])(?:انشاء|إنشاء|ان\s+شاء)\s+الله(?![\p{L}\p{Mn}\p{N}_])""") to "إن شاء الله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])ماشاء\s+الله(?![\p{L}\p{Mn}\p{N}_])""") to "ما شاء الله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])جزاك\s+اللة(?![\p{L}\p{Mn}\p{N}_])""") to "جزاك الله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])بسم\s+اللة(?![\p{L}\p{Mn}\p{N}_])""") to "بسم الله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])الحمد\s+للة(?![\p{L}\p{Mn}\p{N}_])""") to "الحمد لله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])علي\s+كل\s+حال(?![\p{L}\p{Mn}\p{N}_])""") to "على كل حال",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])بأذن\s+الله(?![\p{L}\p{Mn}\p{N}_])""") to "بإذن الله",
        Regex("""(?<![\p{L}\p{Mn}\p{N}_])ان\s+شالله(?![\p{L}\p{Mn}\p{N}_])""") to "إن شاء الله",
    )

    // Unambiguous Arabic orthographic corrections (hamza, ة/ه, common typos, tanween).
    // Contextual homographs (انه/انها/انهم/اسف/طريقه/كلمه/حياه/قراءه) are intentionally excluded
    // from auto-fix so valid literary prose is never corrupted.
    private val arabicWordFixes: Map<String, Pair<String, ProofreadCategory>> = linkedMapOf(
        // Hamza & Alif
        "الى" to ("إلى" to ProofreadCategory.HAMZA_AR),
        "اذا" to ("إذا" to ProofreadCategory.HAMZA_AR),
        "ايضا" to ("أيضاً" to ProofreadCategory.HAMZA_AR),
        "ايضاً" to ("أيضاً" to ProofreadCategory.HAMZA_AR),
        "احيانا" to ("أحياناً" to ProofreadCategory.HAMZA_AR),
        "احياناً" to ("أحياناً" to ProofreadCategory.HAMZA_AR),
        "اخيرا" to ("أخيراً" to ProofreadCategory.HAMZA_AR),
        "اخيراً" to ("أخيراً" to ProofreadCategory.HAMZA_AR),
        "اولا" to ("أولاً" to ProofreadCategory.HAMZA_AR),
        "اولاً" to ("أولاً" to ProofreadCategory.HAMZA_AR),
        "اكثر" to ("أكثر" to ProofreadCategory.HAMZA_AR),
        "اقل" to ("أقل" to ProofreadCategory.HAMZA_AR),
        "افضل" to ("أفضل" to ProofreadCategory.HAMZA_AR),
        "اهم" to ("أهم" to ProofreadCategory.HAMZA_AR),
        "الان" to ("الآن" to ProofreadCategory.HAMZA_AR),
        "الاول" to ("الأول" to ProofreadCategory.HAMZA_AR),
        "الاسلام" to ("الإسلام" to ProofreadCategory.HAMZA_AR),
        "الانسان" to ("الإنسان" to ProofreadCategory.HAMZA_AR),
        "الاصدار" to ("الإصدار" to ProofreadCategory.HAMZA_AR),
        "الافكار" to ("الأفكار" to ProofreadCategory.HAMZA_AR),
        "الاهداف" to ("الأهداف" to ProofreadCategory.HAMZA_AR),
        "الالوان" to ("الألوان" to ProofreadCategory.HAMZA_AR),
        "الاصوات" to ("الأصوات" to ProofreadCategory.HAMZA_AR),
        "الامان" to ("الأمان" to ProofreadCategory.HAMZA_AR),
        "الاداء" to ("الأداء" to ProofreadCategory.HAMZA_AR),
        "اهلا" to ("أهلاً" to ProofreadCategory.HAMZA_AR),
        "مساءاً" to ("مساءً" to ProofreadCategory.HAMZA_AR),
        "شئ" to ("شيء" to ProofreadCategory.HAMZA_AR),
        "شيئ" to ("شيء" to ProofreadCategory.HAMZA_AR),
        "جزئ" to ("جزء" to ProofreadCategory.HAMZA_AR),
        // Common Arabic spelling mistakes
        "لاكن" to ("لكن" to ProofreadCategory.SPELLING),
        "لاكنه" to ("لكنه" to ProofreadCategory.SPELLING),
        "لاكنها" to ("لكنها" to ProofreadCategory.SPELLING),
        "لاكنني" to ("لكنني" to ProofreadCategory.SPELLING),
        "هاذا" to ("هذا" to ProofreadCategory.SPELLING),
        "هاذه" to ("هذه" to ProofreadCategory.SPELLING),
        "هاؤلاء" to ("هؤلاء" to ProofreadCategory.SPELLING),
        "هاولاء" to ("هؤلاء" to ProofreadCategory.SPELLING),
        "ذالك" to ("ذلك" to ProofreadCategory.SPELLING),
        "كذالك" to ("كذلك" to ProofreadCategory.SPELLING),
        "اللذي" to ("الذي" to ProofreadCategory.SPELLING),
        "اللتي" to ("التي" to ProofreadCategory.SPELLING),
        "اللة" to ("الله" to ProofreadCategory.SPELLING),
        "شكرا" to ("شكراً" to ProofreadCategory.SPELLING),
        "عفوا" to ("عفواً" to ProofreadCategory.SPELLING),
        "مرحبا" to ("مرحباً" to ProofreadCategory.SPELLING),
        "جدا" to ("جداً" to ProofreadCategory.SPELLING),
        "فعلا" to ("فعلاً" to ProofreadCategory.SPELLING),
        "طبعا" to ("طبعاً" to ProofreadCategory.SPELLING),
        "مثلا" to ("مثلاً" to ProofreadCategory.SPELLING),
        "دائما" to ("دائماً" to ProofreadCategory.SPELLING),
        "غالبا" to ("غالباً" to ProofreadCategory.SPELLING),
        "فورا" to ("فوراً" to ProofreadCategory.SPELLING),
        "خصوصا" to ("خصوصاً" to ProofreadCategory.SPELLING),
        "عموما" to ("عموماً" to ProofreadCategory.SPELLING),
        "تحديدا" to ("تحديداً" to ProofreadCategory.SPELLING),
        "تقريبا" to ("تقريباً" to ProofreadCategory.SPELLING),
        "سريعا" to ("سريعاً" to ProofreadCategory.SPELLING),
        "كثيرا" to ("كثيراً" to ProofreadCategory.SPELLING),
        "قليلا" to ("قليلاً" to ProofreadCategory.SPELLING),
        "رسميا" to ("رسمياً" to ProofreadCategory.SPELLING),
        "فعليا" to ("فعلياً" to ProofreadCategory.SPELLING),
        // Unambiguous Taa Marbuta (ة) vs Haa (ه)
        "مدرسه" to ("مدرسة" to ProofreadCategory.HAMZA_AR),
        "جامعه" to ("جامعة" to ProofreadCategory.HAMZA_AR),
        "فكره" to ("فكرة" to ProofreadCategory.HAMZA_AR),
        "ملاحظه" to ("ملاحظة" to ProofreadCategory.HAMZA_AR),
        "مشكله" to ("مشكلة" to ProofreadCategory.HAMZA_AR),
        "بدايه" to ("بداية" to ProofreadCategory.HAMZA_AR),
        "نهايه" to ("نهاية" to ProofreadCategory.HAMZA_AR),
        "حقيقه" to ("حقيقة" to ProofreadCategory.HAMZA_AR),
        "تجربه" to ("تجربة" to ProofreadCategory.HAMZA_AR),
        "نسخه" to ("نسخة" to ProofreadCategory.HAMZA_AR),
        "صفحه" to ("صفحة" to ProofreadCategory.HAMZA_AR),
        "شجره" to ("شجرة" to ProofreadCategory.HAMZA_AR),
        "غابه" to ("غابة" to ProofreadCategory.HAMZA_AR),
        "خزنه" to ("خزنة" to ProofreadCategory.HAMZA_AR),
        "لغه" to ("لغة" to ProofreadCategory.HAMZA_AR),
        "دوله" to ("دولة" to ProofreadCategory.HAMZA_AR),
        "صوره" to ("صورة" to ProofreadCategory.HAMZA_AR),
        "قصه" to ("قصة" to ProofreadCategory.HAMZA_AR),
        "جمله" to ("جملة" to ProofreadCategory.HAMZA_AR),
        "فتره" to ("فترة" to ProofreadCategory.HAMZA_AR),
        "خطوه" to ("خطوة" to ProofreadCategory.HAMZA_AR),
        "مجموعه" to ("مجموعة" to ProofreadCategory.HAMZA_AR),
        "رساله" to ("رسالة" to ProofreadCategory.HAMZA_AR),
        "مشاركه" to ("مشاركة" to ProofreadCategory.HAMZA_AR),
        "حمايه" to ("حماية" to ProofreadCategory.HAMZA_AR),
        "مراجعه" to ("مراجعة" to ProofreadCategory.HAMZA_AR),
    ).filter { (k, v) -> k != v.first }

    // Common English misspellings & missing apostrophes (case-preserved on output)
    private val englishWordFixes: Map<String, String> = mapOf(
        "teh" to "the",
        "recieve" to "receive",
        "recieved" to "received",
        "beleive" to "believe",
        "acheive" to "achieve",
        "definately" to "definitely",
        "seperate" to "separate",
        "occured" to "occurred",
        "untill" to "until",
        "tommorow" to "tomorrow",
        "wierd" to "weird",
        "freind" to "friend",
        "thier" to "their",
        "becuase" to "because",
        "wich" to "which",
        "alot" to "a lot",
        "dont" to "don't",
        "wont" to "won't",
        "didnt" to "didn't",
        "doesnt" to "doesn't",
        "isnt" to "isn't",
        "arent" to "aren't",
        "wasnt" to "wasn't",
        "werent" to "weren't",
        "hasnt" to "hasn't",
        "havent" to "haven't",
        "wouldnt" to "wouldn't",
        "couldnt" to "couldn't",
        "shouldnt" to "shouldn't",
        "ive" to "I've",
        "youre" to "you're",
        "theyre" to "they're",
        "goverment" to "government",
        "enviroment" to "environment",
        "independant" to "independent",
        "langauge" to "language",
        "developement" to "development",
        "managment" to "management",
        "necesary" to "necessary",
        "accomodate" to "accommodate",
        "adress" to "address",
        "begining" to "beginning",
        "calender" to "calendar",
        "commitee" to "committee",
        "concious" to "conscious",
        "existance" to "existence",
        "foriegn" to "foreign",
        "guaratee" to "guarantee",
        "knowlege" to "knowledge",
        "occassion" to "occasion",
        "posession" to "possession",
        "priviledge" to "privilege",
        "publically" to "publicly",
        "recomend" to "recommend",
        "refrence" to "reference",
        "sucessful" to "successful",
        "truely" to "truly",
    )

    // Include combining diacritical marks (\p{Mn}) so Arabic tanween/harakat stay attached to words
    // and valid words like "شكراً" are never double-marked into "شكراًً".
    private val wordRegex = Regex("""[\p{L}\p{Mn}']+""")
    private val duplicateWordRegex = Regex("""(?<![\p{L}\p{Mn}\p{N}_])([\p{L}\p{Mn}]{2,})[ \t]+\1(?![\p{L}\p{Mn}\p{N}_])""", RegexOption.IGNORE_CASE)
    // Preserve flashcard " :: " delimiter by excluding double-colon `:(?!:)`
    private val spaceBeforePunctRegex = Regex("""(?<=[^\s])[ \t]+([،؛؟.,!?;]|:(?!:))""")
    private val multiSpaceRegex = Regex("""(?<=[^\s\n])[ ]{2,}(?=[^\s\n])""")
    private val codeFenceRegex = Regex("""```[\s\S]*?```|`[^`\n]+`""")

    /**
     * Analyzes [text] completely offline and returns sorted, non-overlapping [ProofreadIssue]s.
     * Skips fenced and inline Markdown code spans so code snippets are never mangled.
     */
    fun analyze(text: String, maxIssues: Int = 80): List<ProofreadIssue> {
        if (text.isBlank()) return emptyList()

        val excludedRanges = codeFenceRegex.findAll(text).map { it.range }.toList()
        fun isExcluded(start: Int, endExclusive: Int): Boolean =
            excludedRanges.any { start < it.last + 1 && endExclusive > it.first }

        val raw = mutableListOf<ProofreadIssue>()

        // 1. Multi-word Arabic phrase fixes
        for ((regex, replacement) in arabicPhraseRules) {
            for (m in regex.findAll(text)) {
                val s = m.range.first
                val e = m.range.last + 1
                if (isExcluded(s, e) || m.value == replacement) continue
                raw.add(
                    ProofreadIssue(
                        start = s,
                        end = e,
                        original = m.value,
                        suggestion = replacement,
                        reason = trf("تصحيح عبارة شائعة: «%1\$s» ← «%2\$s»", m.value, replacement),
                        category = ProofreadCategory.HAMZA_AR,
                    ),
                )
            }
        }

        // 2. Single-word Arabic & English fixes
        for (m in wordRegex.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            if (isExcluded(s, e)) continue
            val token = m.value
            val arFix = arabicWordFixes[token]
            if (arFix != null) {
                raw.add(
                    ProofreadIssue(
                        start = s,
                        end = e,
                        original = token,
                        suggestion = arFix.first,
                        reason = trf("تصحيح إملائي: «%1\$s» ← «%2\$s»", token, arFix.first),
                        category = arFix.second,
                    ),
                )
                continue
            }
            val lower = token.lowercase()
            val enFix = englishWordFixes[lower]
            if (enFix != null) {
                val cased = matchCase(token, enFix)
                if (cased != token) {
                    raw.add(
                        ProofreadIssue(
                            start = s,
                            end = e,
                            original = token,
                            suggestion = cased,
                            reason = trf("تصحيح إملائي: «%1\$s» ← «%2\$s»", token, cased),
                            category = ProofreadCategory.SPELLING,
                        ),
                    )
                }
            }
        }

        // 3. Consecutive duplicate words (all 12 languages)
        for (m in duplicateWordRegex.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            if (isExcluded(s, e)) continue
            val single = m.groupValues[1]
            raw.add(
                ProofreadIssue(
                    start = s,
                    end = e,
                    original = m.value,
                    suggestion = single,
                    reason = trf("كلمة مكررة متتالية: «%1\$s»", single),
                    category = ProofreadCategory.REPETITION,
                ),
            )
        }

        // 4. Space before punctuation (all 12 languages)
        for (m in spaceBeforePunctRegex.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            if (isExcluded(s, e)) continue
            val punct = m.groupValues[1]
            raw.add(
                ProofreadIssue(
                    start = s,
                    end = e,
                    original = m.value,
                    suggestion = punct,
                    reason = tr("مسافة زائدة قبل علامة الترقيم"),
                    category = ProofreadCategory.PUNCTUATION,
                ),
            )
        }

        // 5. Multiple inline spaces
        for (m in multiSpaceRegex.findAll(text)) {
            val s = m.range.first
            val e = m.range.last + 1
            if (isExcluded(s, e)) continue
            raw.add(
                ProofreadIssue(
                    start = s,
                    end = e,
                    original = m.value,
                    suggestion = " ",
                    reason = tr("مسافات متعددة متتالية"),
                    category = ProofreadCategory.PUNCTUATION,
                ),
            )
        }

        // 6. Unclosed [[WikiLinks]] or Arabic guillemets «...»
        checkUnclosedDelimiter(text, "[[", "]]", ::isExcluded)?.let { raw.add(it) }
        checkUnclosedDelimiter(text, "«", "»", ::isExcluded)?.let { raw.add(it) }

        // Sort & deduplicate overlapping spans (prefer earlier & longer matches, e.g., phrase over word)
        val sorted = raw.sortedWith(compareBy<ProofreadIssue> { it.start }.thenByDescending { it.end - it.start })
        val result = mutableListOf<ProofreadIssue>()
        var lastEnd = -1
        for (issue in sorted) {
            if (issue.start < lastEnd) continue
            result.add(issue)
            lastEnd = issue.end
            if (result.size >= maxIssues) break
        }
        return result
    }

    fun applyFix(text: String, issue: ProofreadIssue): String {
        if (!issue.canAutoFix) return text
        if (issue.start < 0 || issue.end > text.length || issue.start > issue.end) return text
        if (text.substring(issue.start, issue.end) != issue.original) return text
        return buildString(text.length + issue.suggestion.length) {
            append(text, 0, issue.start)
            append(issue.suggestion)
            append(text, issue.end, text.length)
        }
    }

    fun applyAllFixes(text: String, issues: List<ProofreadIssue> = analyze(text)): String {
        val fixable = issues
            .filter { it.canAutoFix && it.start >= 0 && it.end <= text.length && it.start <= it.end }
            .sortedByDescending { it.start }
        var cur = text
        var minStart = Int.MAX_VALUE
        for (issue in fixable) {
            if (issue.end > minStart) continue
            if (cur.substring(issue.start, issue.end) == issue.original) {
                cur = cur.substring(0, issue.start) + issue.suggestion + cur.substring(issue.end)
                minStart = issue.start
            }
        }
        return cur
    }

    private fun checkUnclosedDelimiter(
        text: String,
        open: String,
        close: String,
        isExcluded: (Int, Int) -> Boolean,
    ): ProofreadIssue? {
        var idx = 0
        var openPos = -1
        while (idx < text.length) {
            if (text.startsWith(open, idx) && !isExcluded(idx, idx + open.length)) {
                openPos = idx
                idx += open.length
            } else if (text.startsWith(close, idx) && !isExcluded(idx, idx + close.length)) {
                openPos = -1
                idx += close.length
            } else {
                idx++
            }
        }
        if (openPos < 0) return null
        val end = (openPos + open.length).coerceAtMost(text.length)
        return ProofreadIssue(
            start = openPos,
            end = end,
            original = open,
            suggestion = "$open...$close",
            reason = trf("قوس أو رابط غير مغلق: %1\$s بدون %2\$s", open, close),
            category = ProofreadCategory.BRACKETS,
            canAutoFix = false,
        )
    }

    private fun matchCase(original: String, replacement: String): String {
        if (original.isEmpty()) return replacement
        if (original.all { !it.isLetter() || it.isUpperCase() } && original.any { it.isLetter() }) {
            return replacement.uppercase()
        }
        if (original[0].isUpperCase()) {
            return replacement.replaceFirstChar { it.uppercase() }
        }
        return replacement
    }
}
