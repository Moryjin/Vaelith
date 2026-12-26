package com.moryjin.moriyumi

import com.moryjin.moriyumi.core.model.tr

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramNodeShape
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class ChecklistLineItem(
    val lineIndex: Int,
    val checked: Boolean,
    val label: String,
)

object MoriyumiNoteTools {
    private val checklistRegex = Regex("""^(\s*[-*]\s*)\[([ xX])]\s*(.*)$""")
    private val headingPrefixRegex = Regex("""^#{1,6}\s+""")
    private val boldStarRegex = Regex("""\*\*(.+?)\*\*""")
    private val boldUnderscoreRegex = Regex("""__(.+?)__""")
    private val strikeRegex = Regex("""~~(.+?)~~""")
    private val inlineCodeRegex = Regex("""`([^`]+)`""")
    private val wikiAliasRegex = Regex("""\[\[([^\]|]+)\|([^\]]+)]]""")
    private val wikiLinkRegex = Regex("""\[\[([^\]]+)]]""")

    fun parseChecklistItems(content: String): List<ChecklistLineItem> {
        if (content.isBlank()) return emptyList()
        return content.lines().mapIndexedNotNull { index, raw ->
            val match = checklistRegex.matchEntire(raw) ?: return@mapIndexedNotNull null
            val checked = match.groupValues[2].equals("x", ignoreCase = true)
            val label = match.groupValues[3].trim()
            ChecklistLineItem(
                lineIndex = index,
                checked = checked,
                label = label.ifEmpty { tr("مهمة بدون عنوان") },
            )
        }
    }

    fun toggleChecklistItem(content: String, lineIndex: Int): String {
        val lines = content.lines().toMutableList()
        if (lineIndex !in lines.indices) return content
        val match = checklistRegex.matchEntire(lines[lineIndex]) ?: return content
        val prefix = match.groupValues[1]
        val wasChecked = match.groupValues[2].equals("x", ignoreCase = true)
        val rest = match.groupValues[3]
        val nextMark = if (wasChecked) " " else "x"
        lines[lineIndex] = "$prefix[$nextMark] $rest"
        return lines.joinToString("\n")
    }

    fun exportMarkdown(title: String, content: String): String {
        val cleanTitle = title.trim().ifEmpty { tr("ملاحظة بدون عنوان") }
        return "# $cleanTitle\n\n${content.trim()}\n"
    }

    /**
     * Strips Markdown syntax cleanly while preserving Arabic RTL prose, headings, and lists for .txt export.
     */
    fun exportPlainText(title: String, content: String): String {
        val cleanTitle = title.trim().ifEmpty { tr("ملاحظة بدون عنوان") }
        val stripped = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(content)
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { line ->
                line
                    .replace(headingPrefixRegex, "")
                    .replace(boldStarRegex, "$1")
                    .replace(boldUnderscoreRegex, "$1")
                    .replace(strikeRegex, "$1")
                    .replace(inlineCodeRegex, "$1")
                    .replace(wikiAliasRegex, "$2")
                    .replace(wikiLinkRegex, "$1")
            }
            .trim()
        return "$cleanTitle\n${"─".repeat(24)}\n\n$stripped\n"
    }

    /**
     * Stage 3P (P3-08): Deletes stale temporary share/export files inside `<cacheDir>/exports/`.
     * Called off the main thread on app startup so exported backups/PDFs/cards do not linger on disk.
     */
    fun cleanupStaleExportCache(
        cacheDir: File,
        maxAgeMs: Long = 10L * 60L * 1000L,
        nowMs: Long = System.currentTimeMillis(),
    ): Int {
        var removed = 0
        listOf(File(cacheDir, "exports"), File(cacheDir, "pdf_tmp")).forEach { dir ->
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { child ->
                    val age = nowMs - child.lastModified()
                    if (maxAgeMs <= 0L || age >= maxAgeMs) {
                        if (runCatching { child.deleteRecursively() }.getOrDefault(false)) {
                            removed++
                        }
                    }
                }
            }
        }
        cacheDir.listFiles()?.forEach { child ->
            if (child.isFile && child.name.startsWith("PDFBox") && child.name.endsWith(".tmp")) {
                val age = nowMs - child.lastModified()
                if (maxAgeMs <= 0L || age >= maxAgeMs) {
                    if (runCatching { child.delete() }.getOrDefault(false)) removed++
                }
            }
        }
        return removed
    }

    /**
     * Shares a generated cache file (PDF / DOCX / TXT / MD / PNG / Google Drive Backup) securely via FileProvider.
     */
    fun shareCacheFile(
        context: Context,
        file: File,
        mimeType: String,
        chooserTitle: String,
        targetPackage: String? = null,
    ): Result<Unit> = runCatching {
        require(IntentInputValidator.isFileConfinedToExportsDir(context.cacheDir, file)) {
            "FileProvider export path is outside cache/exports/"
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
        val canDirectTarget = !targetPackage.isNullOrBlank() &&
            baseIntent.resolveActivity(context.packageManager) != null
        if (canDirectTarget) {
            runCatching { context.startActivity(baseIntent) }
                .onFailure {
                    baseIntent.setPackage(null)
                    context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
                }
        } else {
            baseIntent.setPackage(null)
            context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
        }
    }

    fun shareBackupFileToGoogleDrive(context: Context, file: File): Result<Boolean> = runCatching {
        require(IntentInputValidator.isFileConfinedToExportsDir(context.cacheDir, file)) {
            "FileProvider export path is outside cache/exports/"
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val chooserTitle = tr("حفظ النسخة الاحتياطية في Google Drive")
        val targetPackage = "com.google.android.apps.docs"
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            setPackage(targetPackage)
        }
        val canDirectTarget = baseIntent.resolveActivity(context.packageManager) != null
        if (canDirectTarget) {
            runCatching {
                context.startActivity(baseIntent)
                true
            }.getOrElse {
                baseIntent.setPackage(null)
                context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
                false
            }
        } else {
            baseIntent.setPackage(null)
            context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
            false
        }
    }

    /**
     * Saves a complete JSON vault backup to cache and hands it directly to Google Drive (com.google.android.apps.docs)
     * with automatic fallback to system share sheet — zero network permissions inside Moriyumi!
     */
    fun shareBackupToGoogleDrive(context: Context, jsonPayload: String, dateKey: String): Result<Unit> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Vaelith_Backup_$dateKey.json")
        file.writeText(jsonPayload, Charsets.UTF_8)
        shareBackupFileToGoogleDrive(context, file).getOrThrow()
    }

    /**
     * Renders a DiagramDocument into a crisp 1600x1200 high-resolution PNG for sharing or saving.
     */
    fun exportDiagramToPngFile(context: Context, diagram: DiagramDocument): Result<File> = runCatching {
        val w = 1600
        val h = 1200
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            canvas.drawColor(Color.parseColor("#0D1022"))

            // Subtle studio dot grid
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#242B47") }
            var gx = 40f
            while (gx < w) {
                var gy = 40f
                while (gy < h) {
                    canvas.drawCircle(gx, gy, 2.2f, dotPaint)
                    gy += 48f
                }
                gx += 48f
            }

            val halfW = 136f
            val halfH = 48f
            val (scale, originX, originY) = if (diagram.nodes.isEmpty()) {
                Triple(1.45f, w / 2f, h / 2f)
            } else {
                val minX = diagram.nodes.minOf { it.x } - 120f
                val maxX = diagram.nodes.maxOf { it.x } + 120f
                val minY = diagram.nodes.minOf { it.y } - 80f
                val maxY = diagram.nodes.maxOf { it.y } + 80f
                val spanW = (maxX - minX).coerceAtLeast(360f)
                val spanH = (maxY - minY).coerceAtLeast(240f)
                val padX = 96f
                val padTop = 80f
                val padBottom = 110f
                val fitScale = minOf((w - padX * 2f) / spanW, (h - padTop - padBottom) / spanH).coerceIn(0.35f, 1.65f)
                val midX = (minX + maxX) * 0.5f
                val midY = (minY + maxY) * 0.5f
                Triple(fitScale, w / 2f - midX * fitScale, (padTop + (h - padTop - padBottom) / 2f) - midY * fitScale)
            }
            val cx = originX
            val cy = originY
            val nodeById = diagram.nodes.associateBy { it.id }

            val edgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#9AA6C8")
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
            val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F2B84B")
                style = Paint.Style.FILL
            }
            val edgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F2B84B")
                textSize = 24f
                textAlign = Paint.Align.CENTER
            }

            diagram.edges.forEach { edge ->
                val from = nodeById[edge.fromNodeId] ?: return@forEach
                val to = nodeById[edge.toNodeId] ?: return@forEach
                val x1 = cx + from.x * scale
                val y1 = cy + from.y * scale
                val x2 = cx + to.x * scale
                val y2 = cy + to.y * scale
                canvas.drawLine(x1, y1, x2, y2, edgePaint)
                val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                val mx = (x1 + x2) / 2f
                val my = (y1 + y2) / 2f
                val arrowLen = 18f
                val path = Path().apply {
                    moveTo(mx + (cos(angle) * arrowLen).toFloat(), my + (sin(angle) * arrowLen).toFloat())
                    lineTo(mx + (cos(angle + 2.4) * arrowLen).toFloat(), my + (sin(angle + 2.4) * arrowLen).toFloat())
                    lineTo(mx + (cos(angle - 2.4) * arrowLen).toFloat(), my + (sin(angle - 2.4) * arrowLen).toFloat())
                    close()
                }
                canvas.drawPath(path, arrowPaint)
                if (edge.label.isNotBlank()) {
                    canvas.drawText(edge.label, mx, my - 14f, edgeTextPaint)
                }
            }

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 28f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            diagram.nodes.forEach { node ->
                val nx = cx + node.x * scale
                val ny = cy + node.y * scale
                val halfW = 136f
                val halfH = 48f
                val accent = runCatching { Color.parseColor(node.colorHex) }.getOrDefault(Color.parseColor("#A882FF"))
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#181D36") }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    style = Paint.Style.STROKE
                    strokeWidth = 5f
                }
                val rect = RectF(nx - halfW, ny - halfH, nx + halfW, ny + halfH)
                when (node.shape) {
                    DiagramNodeShape.DECISION -> {
                        val diamond = Path().apply {
                            moveTo(nx, ny - halfH - 18f)
                            lineTo(nx + halfW + 14f, ny)
                            lineTo(nx, ny + halfH + 18f)
                            lineTo(nx - halfW - 14f, ny)
                            close()
                        }
                        canvas.drawPath(diamond, fillPaint)
                        canvas.drawPath(diamond, strokePaint)
                    }
                    DiagramNodeShape.START_END -> {
                        canvas.drawRoundRect(rect, 48f, 48f, fillPaint)
                        canvas.drawRoundRect(rect, 48f, 48f, strokePaint)
                    }
                    else -> {
                        canvas.drawRoundRect(rect, 20f, 20f, fillPaint)
                        canvas.drawRoundRect(rect, 20f, 20f, strokePaint)
                    }
                }
                canvas.drawText(node.label.take(24), nx, ny + 10f, textPaint)
            }

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#8D97B5")
                textSize = 24f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("${diagram.title} · VÆLITH Studio", w / 2f, h - 32f, brandPaint)

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(dir, "vaelith_diagram_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 95, out) }
            file
        } finally {
            bmp.recycle()
        }
    }

    fun exportPdfToStream(title: String, content: String, out: OutputStream) {
        val doc = PdfDocument()
        try {
            val pageWidth = 595
            val pageHeight = 842
            val margin = 44
            val textWidth = pageWidth - (margin * 2)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#181A20")
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2B2E38")
                textSize = 13f
            }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D99B26")
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7A8091")
                textSize = 10f
            }

            val cleanTitle = title.trim().ifEmpty { tr("ملاحظة فاليث") }
            val paragraphs = content.replace("\r\n", "\n").split("\n")

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas

            // Header bar & title on first page
            canvas.drawRect(margin.toFloat(), 36f, (pageWidth - margin).toFloat(), 40f, accentPaint)
            val titleLayout = StaticLayout.Builder.obtain(cleanTitle, 0, cleanTitle.length, titlePaint, textWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.15f)
                .build()
            canvas.save()
            canvas.translate(margin.toFloat(), 54f)
            titleLayout.draw(canvas)
            canvas.restore()

            var cursorY = 64f + titleLayout.height

            for (para in paragraphs) {
                val lineText = if (para.isBlank()) " " else para
                val layout = StaticLayout.Builder.obtain(lineText, 0, lineText.length, bodyPaint, textWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(3f, 1.25f)
                    .build()
                if (cursorY + layout.height > pageHeight - 64) {
                    canvas.drawText("VÆLITH · $pageNum", margin.toFloat(), (pageHeight - 26).toFloat(), footerPaint)
                    doc.finishPage(page)
                    pageNum += 1
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    cursorY = 48f
                }
                canvas.save()
                canvas.translate(margin.toFloat(), cursorY)
                layout.draw(canvas)
                canvas.restore()
                cursorY += layout.height + 6f
            }

            canvas.drawText("VÆLITH · $pageNum", margin.toFloat(), (pageHeight - 26).toFloat(), footerPaint)
            doc.finishPage(page)
            doc.writeTo(out)
        } finally {
            doc.close()
        }
    }
}
