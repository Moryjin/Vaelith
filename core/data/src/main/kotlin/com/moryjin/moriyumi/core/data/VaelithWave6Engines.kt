package com.moryjin.moriyumi.core.data

import com.moryjin.moriyumi.core.model.AudioTimestampAnchor
import com.moryjin.moriyumi.core.model.ImageOcclusionCard
import com.moryjin.moriyumi.core.model.NormalizedPoint
import com.moryjin.moriyumi.core.model.PdfInkStroke
import com.moryjin.moriyumi.core.model.StudyMaskingTapeRect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * VÆLITH 1.2 «NEON» — Wave W6A & W6B Shared Pure-Kotlin Engines.
 * 1. InkStudio2Engine: Chaikin stroke smoothing, Ramer-Douglas-Peucker simplification,
 *    Hold-to-Snap geometric recognition (Line / Rectangle / Circle), and Lasso selection/translation.
 * 2. PdfInkAndStudyEngine: Direct ink-on-PDF stroke layer queries, Study Masking Tape reveal/hide,
 *    Tap-to-Hear audio anchor lookup, and Image Occlusion SM-2 spaced repetition.
 * 3. SmartMathAndLatexEngine: Safe recursive-descent inline math evaluator (=expr),
 *    Markdown Table AUTO-SUM totals, and 100% offline LaTeX-to-Unicode pretty math renderer.
 */

enum class SnappedShapeKind {
    FREEHAND,
    LINE,
    RECTANGLE,
    CIRCLE,
}

data class SnappedShapeResult(
    val kind: SnappedShapeKind,
    val points: List<NormalizedPoint>,
)

object InkStudio2Engine {
    /**
     * Chaikin corner-cutting algorithm for silky-smooth stylus ink curves.
     */
    fun smoothStrokeChaikin(points: List<NormalizedPoint>, iterations: Int = 2): List<NormalizedPoint> {
        if (points.size < 3 || iterations <= 0) return points
        var current = points
        repeat(iterations.coerceAtMost(4)) {
            val next = ArrayList<NormalizedPoint>(current.size * 2)
            next += current.first()
            for (i in 0 until current.lastIndex) {
                val p0 = current[i]
                val p1 = current[i + 1]
                next += NormalizedPoint(
                    x = 0.75f * p0.x + 0.25f * p1.x,
                    y = 0.75f * p0.y + 0.25f * p1.y,
                    pressure = 0.75f * p0.pressure + 0.25f * p1.pressure,
                )
                next += NormalizedPoint(
                    x = 0.25f * p0.x + 0.75f * p1.x,
                    y = 0.25f * p0.y + 0.75f * p1.y,
                    pressure = 0.25f * p0.pressure + 0.75f * p1.pressure,
                )
            }
            next += current.last()
            current = next
        }
        return current
    }

    /**
     * Iterative Ramer-Douglas-Peucker simplification (stack-safe on long stylus strokes).
     */
    fun simplifyStrokeRdp(points: List<NormalizedPoint>, epsilon: Float = 0.0025f): List<NormalizedPoint> {
        if (points.size <= 2) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)
        while (stack.isNotEmpty()) {
            val (firstIdx, lastIdx) = stack.removeLast()
            if (lastIdx - firstIdx <= 1) continue
            var maxDist = 0f
            var splitIdx = firstIdx
            val start = points[firstIdx]
            val end = points[lastIdx]
            for (i in (firstIdx + 1) until lastIdx) {
                val d = perpendicularDistance(points[i], start, end)
                if (d > maxDist) {
                    maxDist = d
                    splitIdx = i
                }
            }
            if (maxDist > epsilon && splitIdx != firstIdx) {
                keep[splitIdx] = true
                stack.addLast(firstIdx to splitIdx)
                stack.addLast(splitIdx to lastIdx)
            }
        }
        return buildList {
            for (i in points.indices) {
                if (keep[i]) add(points[i])
            }
        }
    }

    /**
     * Hold-to-Snap geometric recognizer (GoodNotes / JNotes style):
     * detects Straight Lines, Circles, or Rectangles from hand-drawn strokes.
     */
    fun detectAndSnapShape(points: List<NormalizedPoint>): SnappedShapeResult {
        if (points.size < 4) return SnappedShapeResult(SnappedShapeKind.FREEHAND, points)
        val first = points.first()
        val last = points.last()
        val endToEnd = hypot((last.x - first.x).toDouble(), (last.y - first.y).toDouble()).toFloat()

        var pathLen = 0f
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (i in points.indices) {
            val p = points[i]
            minX = min(minX, p.x); maxX = max(maxX, p.x)
            minY = min(minY, p.y); maxY = max(maxY, p.y)
            if (i > 0) {
                val prev = points[i - 1]
                pathLen += hypot((p.x - prev.x).toDouble(), (p.y - prev.y).toDouble()).toFloat()
            }
        }
        val boxW = (maxX - minX).coerceAtLeast(1e-5f)
        val boxH = (maxY - minY).coerceAtLeast(1e-5f)
        val boxDiag = hypot(boxW.toDouble(), boxH.toDouble()).toFloat()
        if (pathLen < 0.02f || boxDiag < 0.02f) return SnappedShapeResult(SnappedShapeKind.FREEHAND, points)

        // 1. Straight line check: path length closely matches direct endpoint distance
        if (endToEnd > 0.03f && pathLen / endToEnd <= 1.09f) {
            val maxDev = points.maxOf { perpendicularDistance(it, first, last) }
            if (maxDev <= endToEnd * 0.075f) {
                return SnappedShapeResult(SnappedShapeKind.LINE, listOf(first, last))
            }
        }

        // 2. Closed shape check (Circle vs Rectangle)
        val isClosed = endToEnd <= boxDiag * 0.30f
        if (isClosed && points.size >= 8) {
            val cx = (minX + maxX) * 0.5f
            val cy = (minY + maxY) * 0.5f
            val rx = boxW * 0.5f
            val ry = boxH * 0.5f
            val aspect = min(boxW, boxH) / max(boxW, boxH)

            // Circle test: normalized radial distance variance from ellipse/circle center
            val radii = points.map { p ->
                val dx = (p.x - cx) / rx
                val dy = (p.y - cy) / ry
                hypot(dx.toDouble(), dy.toDouble()).toFloat()
            }
            val meanR = radii.average().toFloat()
            val radialErr = radii.map { abs(it - meanR) }.average().toFloat()

            // Rectangle test: distance of every point to nearest bounding-box edge
            val rectErr = points.map { p ->
                min(min(abs(p.x - minX), abs(p.x - maxX)), min(abs(p.y - minY), abs(p.y - maxY)))
            }.average().toFloat() / boxDiag

            if (aspect >= 0.72f && radialErr <= 0.13f && radialErr < rectErr * 1.4f) {
                val r = (rx + ry) * 0.5f
                val circlePts = (0..36).map { degIdx ->
                    val rad = (degIdx * 10.0) * PI / 180.0
                    NormalizedPoint(
                        x = (cx + r * cos(rad)).toFloat().coerceIn(0f, 1f),
                        y = (cy + r * sin(rad)).toFloat().coerceIn(0f, 1f),
                        pressure = 0.5f,
                    )
                }
                return SnappedShapeResult(SnappedShapeKind.CIRCLE, circlePts)
            }
            if (rectErr <= 0.085f) {
                val rectPts = listOf(
                    NormalizedPoint(minX, minY),
                    NormalizedPoint(maxX, minY),
                    NormalizedPoint(maxX, maxY),
                    NormalizedPoint(minX, maxY),
                    NormalizedPoint(minX, minY),
                )
                return SnappedShapeResult(SnappedShapeKind.RECTANGLE, rectPts)
            }
        }
        return SnappedShapeResult(SnappedShapeKind.FREEHAND, points)
    }

    /**
     * Ray-casting Point-in-Polygon for Lasso stroke selection.
     */
    fun isPointInsidePolygon(point: NormalizedPoint, polygon: List<NormalizedPoint>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val intersects = ((pi.y > point.y) != (pj.y > point.y)) &&
                (point.x < (pj.x - pi.x) * (point.y - pi.y) / ((pj.y - pi.y).takeIf { it != 0f } ?: 1e-6f) + pi.x)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }

    fun selectStrokesByLasso(
        strokes: List<PdfInkStroke>,
        lassoPolygon: List<NormalizedPoint>,
    ): Set<String> {
        if (lassoPolygon.size < 3) return emptySet()
        return strokes.filter { stroke ->
            if (stroke.points.isEmpty()) return@filter false
            val insideCount = stroke.points.count { isPointInsidePolygon(it, lassoPolygon) }
            insideCount * 2 >= stroke.points.size
        }.map { it.id }.toSet()
    }

    fun translateStrokes(
        strokes: List<PdfInkStroke>,
        selectedIds: Set<String>,
        dx: Float,
        dy: Float,
    ): List<PdfInkStroke> {
        return strokes.map { stroke ->
            if (stroke.id !in selectedIds) stroke
            else stroke.copy(
                points = stroke.points.map { p ->
                    p.copy(
                        x = (p.x + dx).coerceIn(0f, 1f),
                        y = (p.y + dy).coerceIn(0f, 1f),
                    )
                },
            )
        }
    }

    private fun perpendicularDistance(
        p: NormalizedPoint,
        a: NormalizedPoint,
        b: NormalizedPoint,
    ): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val denom = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (denom < 1e-6f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        return abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / denom
    }
}

/**
 * Direct Ink-on-PDF, Study Masking Tape, Tap-to-Hear Audio Anchors & Image Occlusion SM-2 Engine.
 */
object PdfInkAndStudyEngine {
    fun strokesForPage(allStrokes: List<PdfInkStroke>, pageIndex: Int): List<PdfInkStroke> =
        allStrokes.filter { it.pageIndex == pageIndex }

    fun toggleTape(tapes: List<StudyMaskingTapeRect>, tapeId: String): List<StudyMaskingTapeRect> =
        tapes.map { if (it.id == tapeId) it.copy(isRevealed = !it.isRevealed) else it }

    fun setAllTapesRevealed(
        tapes: List<StudyMaskingTapeRect>,
        pageIndex: Int,
        revealed: Boolean,
    ): List<StudyMaskingTapeRect> =
        tapes.map { if (it.pageIndex == pageIndex) it.copy(isRevealed = revealed) else it }

    fun findNearestAudioAnchor(
        anchors: List<AudioTimestampAnchor>,
        paragraphTag: String,
    ): AudioTimestampAnchor? =
        anchors.firstOrNull { it.paragraphTag.equals(paragraphTag, ignoreCase = true) }

    /**
     * SM-2 spaced repetition review scheduler for Image Occlusion cards (quality 0..5).
     */
    fun reviewOcclusionCard(
        card: ImageOcclusionCard,
        quality: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): ImageOcclusionCard {
        val q = quality.coerceIn(0, 5)
        val newEase = (card.easeFactor + (0.1f - (5 - q) * (0.08f + (5 - q) * 0.02f))).coerceAtLeast(1.3f)
        val (newReps, newInterval) = if (q < 3) {
            0 to 1
        } else {
            val reps = card.repetitions + 1
            val interval = when (reps) {
                1 -> 1
                2 -> 6
                else -> (card.intervalDays * newEase).roundToInt().coerceAtLeast(1)
            }
            reps to interval
        }
        val dayMs = 86_400_000L
        return card.copy(
            repetitions = newReps,
            easeFactor = newEase,
            intervalDays = newInterval,
            nextReviewAtMs = nowMs + newInterval * dayMs,
        )
    }
}

/**
 * Safe Recursive-Descent Smart Math Evaluator + Markdown Table Auto-Sum + 100% Offline LaTeX-to-Unicode Renderer.
 */
object SmartMathAndLatexEngine {
    /**
     * Evaluates safe arithmetic expressions like `125 * 4 + (20 / 5)^2`, `sqrt(144)`, `sin(pi/2)`.
     */
    fun evaluateExpression(expression: String): Result<Double> {
        val clean = expression.trim().removePrefix("=").replace("×", "*").replace("÷", "/").replace("−", "-")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("التعبير الحسابي فارغ."))
        return runCatching {
            val parser = ExprParser(clean)
            val value = parser.parseExpression()
            parser.ensureEof()
            require(value.isFinite()) { "النتيجة غير معرفة (القسمة على صفر أو تجاوز الحد)." }
            value
        }
    }

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return value.toString()
        val clean = if (abs(value) < 1e-12) 0.0 else value
        if (abs(clean) >= 1e15) {
            return String.format(java.util.Locale.US, "%.6g", clean)
        }
        val rounded = kotlin.math.round(clean)
        return if (abs(clean - rounded) < 1e-9) {
            rounded.toLong().toString()
        } else {
            val formatted = String.format(java.util.Locale.US, "%.4f", clean).trimEnd('0').trimEnd('.')
            if (formatted == "-0") "0" else formatted
        }
    }

    /**
     * Evaluates inline `=expr` lines across a note, appending ` => result` when not already evaluated.
     */
    fun evaluateInlineLines(text: String): String {
        return text.lines().joinToString("\n") { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("=") && !trimmed.contains("=>") && trimmed.length > 1) {
                val res = evaluateExpression(trimmed.removePrefix("=")).getOrNull()
                if (res != null) "$line  => ${formatNumber(res)}" else line
            } else {
                line
            }
        }
    }

    /**
     * Sums numeric columns of a Markdown table.
     */
    fun computeMarkdownTableColumnSums(markdownTable: String): List<Double?> {
        val lines = markdownTable.lines().map { it.trim() }.filter { it.startsWith("|") && it.endsWith("|") }
        if (lines.size < 3) return emptyList()
        val dataRows = lines.drop(2).map { row ->
            row.trim('|').split('|').map { it.trim() }
        }
        val colCount = dataRows.maxOfOrNull { it.size } ?: return emptyList()
        return (0 until colCount).map { col ->
            val nums = dataRows.mapNotNull { r ->
                r.getOrNull(col)?.replace(",", "")?.toDoubleOrNull()
            }
            if (nums.isEmpty()) null else nums.sum()
        }
    }

    /**
     * 100% Offline LaTeX-to-Unicode pretty math renderer (zero WebView / zero CDN / zero APK bloat).
     */
    fun renderOfflineLatex(latex: String): String {
        var s = latex.trim().removeSurrounding("$$").removeSurrounding("$").trim()

        // Replace \frac{a}{b} -> (a)/(b) — escape \} strictly for Android ICU PatternNative!
        val fracRegex = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
        repeat(4) {
            s = fracRegex.replace(s) { m -> "(${m.groupValues[1]})/(${m.groupValues[2]})" }
        }
        // Replace \sqrt{x} -> √(x) (multi-pass for nested radicals)
        val sqrtRegex = Regex("""\\sqrt\{([^{}]+)\}""")
        repeat(4) {
            s = sqrtRegex.replace(s) { m -> "√(${m.groupValues[1]})" }
        }

        // Common LaTeX symbols & Greek letters (word-boundary guarded so \in never corrupts \inf or \index)
        val symbolMap = listOf(
            "\\rightarrow" to "→", "\\leftarrow" to "←", "\\Rightarrow" to "⇒",
            "\\epsilon" to "ε", "\\approx" to "≈", "\\partial" to "∂", "\\forall" to "∀",
            "\\exists" to "∃", "\\lambda" to "λ", "\\alpha" to "α", "\\delta" to "δ",
            "\\theta" to "θ", "\\sigma" to "σ", "\\omega" to "ω", "\\Delta" to "Δ",
            "\\Sigma" to "Σ", "\\Omega" to "Ω", "\\infty" to "∞", "\\times" to "×",
            "\\cdot" to "·", "\\beta" to "β", "\\gamma" to "γ", "\\prod" to "∏",
            "\\sum" to "∑", "\\int" to "∫", "\\leq" to "≤", "\\geq" to "≥",
            "\\neq" to "≠", "\\div" to "÷", "\\mu" to "μ", "\\pi" to "π",
            "\\phi" to "φ", "\\Pi" to "Π", "\\pm" to "±", "\\in" to "∈",
        )
        symbolMap.forEach { (k, v) ->
            s = Regex(Regex.escape(k) + "(?![A-Za-z])").replace(s, v)
        }

        // Superscripts ^{...} or ^x
        s = Regex("""\^\{([^{}]+)\}|\^([0-9a-zA-Z+\-])""").replace(s) { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
            raw.map { toSuperscript(it) }.joinToString("")
        }
        // Subscripts _{...} or _x
        s = Regex("""_\{([^{}]+)\}|_([0-9a-zA-Z+\-])""").replace(s) { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }
            raw.map { toSubscript(it) }.joinToString("")
        }
        return s.replace("{", "").replace("}", "").replace(Regex("""\s+"""), " ").trim()
    }

    private fun toSuperscript(c: Char): Char = when (c) {
        '0' -> '⁰'; '1' -> '¹'; '2' -> '²'; '3' -> '³'; '4' -> '⁴'
        '5' -> '⁵'; '6' -> '⁶'; '7' -> '⁷'; '8' -> '⁸'; '9' -> '⁹'
        '+' -> '⁺'; '-' -> '⁻'; 'n' -> 'ⁿ'; 'i' -> 'ⁱ'; 'x' -> 'ˣ'
        else -> c
    }

    private fun toSubscript(c: Char): Char = when (c) {
        '0' -> '₀'; '1' -> '₁'; '2' -> '₂'; '3' -> '₃'; '4' -> '₄'
        '5' -> '₅'; '6' -> '₆'; '7' -> '₇'; '8' -> '₈'; '9' -> '₉'
        '+' -> '₊'; '-' -> '₋'; 'i' -> 'ᵢ'; 'n' -> 'ₙ'; 'x' -> 'ₓ'
        else -> c
    }

    private class ExprParser(private val src: String) {
        private var pos = 0
        private var depth = 0
        private val maxDepth = 64

        private inline fun <T> withDepth(block: () -> T): T {
            require(++depth <= maxDepth) { "التعبير الرياضي متداخل أكثر من الحد الآمن." }
            return try {
                block()
            } finally {
                depth--
            }
        }

        fun ensureEof() {
            skipWs()
            require(pos == src.length) { "رمز غير متوقع عند الموضع $pos" }
        }

        fun parseExpression(): Double = withDepth {
            var x = parseTerm()
            while (true) {
                skipWs()
                when {
                    eat('+') -> x += parseTerm()
                    eat('-') -> x -= parseTerm()
                    else -> return@withDepth x
                }
            }
            x
        }

        private fun parseTerm(): Double {
            var x = parseUnary()
            while (true) {
                skipWs()
                when {
                    eat('*') -> x *= parseUnary()
                    eat('/') -> {
                        val d = parseUnary()
                        require(d != 0.0) { "لا يمكن القسمة على صفر." }
                        x /= d
                    }
                    eat('%') -> {
                        val d = parseUnary()
                        require(d != 0.0) { "لا يمكن باقي القسمة على صفر." }
                        x %= d
                    }
                    else -> return x
                }
            }
        }

        private fun parseUnary(): Double = withDepth {
            skipWs()
            if (eat('+')) return@withDepth parseUnary()
            if (eat('-')) return@withDepth -parseUnary()
            parsePower()
        }

        private fun parsePower(): Double = withDepth {
            var x = parsePrimary()
            skipWs()
            if (eat('^')) x = x.pow(parseUnary())
            x
        }

        private fun parsePrimary(): Double {
            skipWs()
            if (eat('(')) {
                val v = parseExpression()
                skipWs()
                require(eat(')')) { "قوس إغلاق مفقود ')'" }
                return v
            }
            val start = pos
            if (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) {
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                return src.substring(start, pos).toDouble()
            }
            if (pos < src.length && src[pos].isLetter()) {
                while (pos < src.length && src[pos].isLetter()) pos++
                val name = src.substring(start, pos).lowercase()
                return when (name) {
                    "pi" -> PI
                    "e" -> kotlin.math.E
                    else -> {
                        skipWs()
                        require(eat('(')) { "دالة غير معروفة أو قوس مفقود: $name" }
                        val arg = parseExpression()
                        skipWs()
                        require(eat(')')) { "قوس إغلاق مفقود بعد $name" }
                        when (name) {
                            "sqrt" -> sqrt(arg)
                            "abs" -> abs(arg)
                            "sin" -> sin(arg)
                            "cos" -> cos(arg)
                            "tan" -> tan(arg)
                            "ln" -> ln(arg)
                            "log" -> log10(arg)
                            else -> error("دالة غير مدعومة: $name")
                        }
                    }
                }
            }
            error("تعبير حسابي غير صالح عند الموضع $pos")
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun eat(ch: Char): Boolean {
            if (pos < src.length && src[pos] == ch) {
                pos++
                return true
            }
            return false
        }
    }
}
