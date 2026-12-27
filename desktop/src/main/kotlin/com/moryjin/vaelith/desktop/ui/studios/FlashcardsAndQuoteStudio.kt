package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.data.FlashcardSm2Engine
import com.moryjin.moriyumi.core.model.FlashcardGrade
import com.moryjin.moriyumi.core.model.FlashcardItem
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.launch
import java.awt.Color as AwtColor
import java.awt.Font as AwtFont
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import javax.imageio.ImageIO

object QuoteCardPngExporter {
    fun exportPng(
        quoteText: String,
        authorLine: String,
        outputFile: Path,
        width: Int = 1080,
        height: Int = 1350,
    ) {
        outputFile.parent?.let { Files.createDirectories(it) }
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            // VÆLITH Obsidian & Royal Violet luxury gradient backdrop
            g.paint = GradientPaint(0f, 0f, AwtColor(0x10, 0x10, 0x19), width.toFloat(), height.toFloat(), AwtColor(0x23, 0x1E, 0x3D))
            g.fillRect(0, 0, width, height)

            // Platinum frame border
            g.color = AwtColor(0xA7, 0x8B, 0xFA, 110)
            g.drawRoundRect(56, 56, width - 112, height - 112, 42, 42)

            // Load bundled Arabic font if available on classpath
            val baseFont = runCatching {
                val stream = QuoteCardPngExporter::class.java.getResourceAsStream("/fonts/ibm_plex_sans_arabic_semibold.ttf")
                if (stream != null) stream.use { AwtFont.createFont(AwtFont.TRUETYPE_FONT, it) } else null
            }.getOrNull() ?: AwtFont("SansSerif", AwtFont.BOLD, 42)

            val quoteFont = baseFont.deriveFont(AwtFont.BOLD, 46f)
            val authorFont = baseFont.deriveFont(AwtFont.PLAIN, 28f)

            // Wrap & draw centered quote lines
            g.font = quoteFont
            g.color = AwtColor(0xF2, 0xF0, 0xF8)
            val fm = g.fontMetrics
            val maxLineWidth = width - 200
            val lines = mutableListOf<String>()
            val rawParagraphs = quoteText.replace("\r\n", "\n").trim().split("\n")
            for (para in rawParagraphs) {
                val words = para.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (words.isEmpty()) {
                    lines += ""
                    continue
                }
                var current = StringBuilder()
                for (word in words) {
                    val probe = if (current.isEmpty()) word else "$current $word"
                    if (fm.stringWidth(probe) > maxLineWidth && current.isNotEmpty()) {
                        lines += current.toString()
                        current = StringBuilder(word)
                    } else {
                        current = StringBuilder(probe)
                    }
                }
                if (current.isNotEmpty()) lines += current.toString()
            }

            val visibleLines = lines.take(12)
            val lineH = fm.height + 16
            var y = (height - visibleLines.size * lineH) / 2 + fm.ascent
            val frc = g.fontRenderContext
            for (line in visibleLines) {
                if (line.isBlank()) {
                    y += lineH / 2
                    continue
                }
                val attr = java.text.AttributedString(line).apply {
                    addAttribute(java.awt.font.TextAttribute.FONT, quoteFont)
                    if (line.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC || Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT }) {
                        addAttribute(java.awt.font.TextAttribute.RUN_DIRECTION, java.awt.font.TextAttribute.RUN_DIRECTION_RTL)
                    }
                }
                val layout = java.awt.font.TextLayout(attr.iterator, frc)
                layout.draw(g, ((width - layout.advance) / 2f).coerceAtLeast(72f), y.toFloat())
                y += lineH
            }

            // Author & VÆLITH signature
            g.font = authorFont
            g.color = AwtColor(0xA7, 0x8B, 0xFA)
            val sig = authorLine.ifBlank { MoriyumiReleaseInfo.BRAND_NAME }
            val sigAttr = java.text.AttributedString(sig).apply {
                addAttribute(java.awt.font.TextAttribute.FONT, authorFont)
                if (sig.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC || Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT }) {
                    addAttribute(java.awt.font.TextAttribute.RUN_DIRECTION, java.awt.font.TextAttribute.RUN_DIRECTION_RTL)
                }
            }
            val sigLayout = java.awt.font.TextLayout(sigAttr.iterator, frc)
            sigLayout.draw(g, ((width - sigLayout.advance) / 2f).coerceAtLeast(72f), (height - 124).toFloat())
        } finally {
            g.dispose()
        }
        val written = ImageIO.write(img, "PNG", outputFile.toFile())
        check(written) { "تعذّر حفظ صورة PNG على القرص" }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FlashcardsAndQuoteStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val cards by controller.repo.flashcards.collectAsState()
    val uiScope = rememberCoroutineScope()

    val dueCards = remember(cards) { FlashcardSm2Engine.dueCards(cards) }
    val currentCard = dueCards.firstOrNull()
    var revealed by remember(currentCard?.id) { mutableStateOf(false) }

    var frontInput by remember { mutableStateOf("") }
    var backInput by remember { mutableStateOf("") }
    var quoteInput by remember { mutableStateOf("الأفكار العظيمة تحتاج خزنة هادئة تنمو فيها بلا ضجيج.") }
    var quoteAuthor by remember { mutableStateOf("${MoriyumiReleaseInfo.BRAND_NAME} · ${MoriyumiReleaseInfo.BRAND_AR}") }
    var frontFocused by remember { mutableStateOf(false) }
    var backFocused by remember { mutableStateOf(false) }
    var quoteFocused by remember { mutableStateOf(false) }
    var authorFocused by remember { mutableStateOf(false) }
    val anyTextFieldFocused = frontFocused || backFocused || quoteFocused || authorFocused

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown || currentCard == null || anyTextFieldFocused) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Spacebar -> { revealed = !revealed; true }
                    Key.One -> if (revealed) { uiScope.launch { controller.repo.upsertFlashcard(FlashcardSm2Engine.review(currentCard, FlashcardGrade.AGAIN)) }; true } else false
                    Key.Two -> if (revealed) { uiScope.launch { controller.repo.upsertFlashcard(FlashcardSm2Engine.review(currentCard, FlashcardGrade.HARD)) }; true } else false
                    Key.Three -> if (revealed) { uiScope.launch { controller.repo.upsertFlashcard(FlashcardSm2Engine.review(currentCard, FlashcardGrade.GOOD)) }; true } else false
                    Key.Four -> if (revealed) { uiScope.launch { controller.repo.upsertFlashcard(FlashcardSm2Engine.review(currentCard, FlashcardGrade.EASY)) }; true } else false
                    else -> false
                }
            },
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Left: SM-2 Flashcards Review & Creator
        VaelithGlassCard(
            modifier = Modifier.weight(1.25f).fillMaxHeight().verticalScroll(rememberScrollState()),
            contentPadding = PaddingValues(20.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.School, contentDescription = null, tint = c.primary)
                    Column {
                        Text("بطاقات الحفظ والمراجعة المتباعدة", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("المستحقة الآن: ${dueCards.size} · الإجمالي: ${cards.size} (اختصارات: Space للقلب، 1-4 للتقييم)", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                VaelithPrimaryButton(
                    text = "استخراج من ملاحظاتي",
                    icon = Icons.Rounded.AutoAwesome,
                    onClick = {
                        uiScope.launch {
                            val nowMs = System.currentTimeMillis()
                            val notes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
                                .filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
                            var added = 0
                            notes.forEach { note ->
                                val existingForNote = cards.filter { it.noteId == note.id }
                                val cleanBody = com.moryjin.moriyumi.core.model.VaelithParagraphAlignCodec.stripMetadata(note.content)
                                val extracted = FlashcardSm2Engine.extractFromNote(note.id, cleanBody, existingForNote)
                                extracted.forEach { card ->
                                    if (existingForNote.none { it.id == card.id }) {
                                        controller.repo.upsertFlashcard(card)
                                        added += 1
                                    }
                                }
                            }
                            controller.postStatusMessage("تم استخراج $added بطاقة جديدة بصيغة (سؤال :: إجابة)")
                        }
                    },
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (currentCard != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surfaceElevated,
                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().height(210.dp).clickable { revealed = !revealed },
                ) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(if (revealed) "الإجابة" else "السؤال", style = MaterialTheme.typography.labelMedium, color = c.primary)
                            Text(
                                text = if (revealed) currentCard.back else currentCard.front,
                                style = MaterialTheme.typography.headlineSmall,
                                color = c.foreground,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (!revealed) {
                    VaelithPrimaryButton(
                        text = "إظهار الإجابة (Space)",
                        icon = Icons.Rounded.Flip,
                        onClick = { revealed = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlashcardGrade.entries.forEachIndexed { idx, grade ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.weight(1f).clickable {
                                    uiScope.launch {
                                        controller.repo.upsertFlashcard(FlashcardSm2Engine.review(currentCard, grade))
                                    }
                                },
                            ) {
                                Text(
                                    text = "${idx + 1}. ${grade.labelAr}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.foreground,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    Text("أنجزت كل بطاقاتك المستحقة اليوم!", style = MaterialTheme.typography.titleMedium, color = c.success)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Text("إضافة بطاقة جديدة يدوياً", style = MaterialTheme.typography.titleSmall, color = c.foreground)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = frontInput, onValueChange = { frontInput = it }, label = { Text("الوجه الأمامي (السؤال)") }, singleLine = true, modifier = Modifier.fillMaxWidth().onFocusChanged { frontFocused = it.isFocused })
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(value = backInput, onValueChange = { backInput = it }, label = { Text("الوجه الخلفي (الإجابة)") }, singleLine = true, modifier = Modifier.fillMaxWidth().onFocusChanged { backFocused = it.isFocused })
            Spacer(modifier = Modifier.height(10.dp))
            VaelithPrimaryButton(
                text = "حفظ البطاقة",
                icon = Icons.Rounded.Add,
                enabled = frontInput.isNotBlank() && backInput.isNotBlank(),
                onClick = {
                    if (frontInput.isNotBlank() && backInput.isNotBlank()) {
                        val f = frontInput.trim(); val b = backInput.trim()
                        frontInput = ""; backInput = ""
                        uiScope.launch {
                            val active = controller.activeEditor.value
                            val safeNoteId = active?.note?.takeIf {
                                !it.isSecretLocked && !active.isTimeCapsuleLocked &&
                                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= System.currentTimeMillis()
                            }?.id ?: "manual"
                            controller.repo.upsertFlashcard(
                                FlashcardItem(
                                    id = UUID.randomUUID().toString(),
                                    noteId = safeNoteId,
                                    front = f,
                                    back = b,
                                    nextReviewAtMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                },
            )
        }

        // Right: Luxury Quote Card PNG Studio
        VaelithGlassCard(
            modifier = Modifier.weight(0.95f).fillMaxHeight().verticalScroll(rememberScrollState()),
            contentPadding = PaddingValues(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.FormatQuote, contentDescription = null, tint = c.primary)
                Text("استوديو بطاقات الاقتباس PNG", style = MaterialTheme.typography.titleLarge, color = c.foreground)
            }
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = quoteInput,
                onValueChange = { quoteInput = it },
                label = { Text("نص الاقتباس") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth().onFocusChanged { quoteFocused = it.isFocused },
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = quoteAuthor,
                onValueChange = { quoteAuthor = it },
                label = { Text("التوقيع / المصدر") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().onFocusChanged { authorFocused = it.isFocused },
            )
            Spacer(modifier = Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VaelithPrimaryButton(
                    text = "تصدير عمودي (1080×1350)",
                    icon = Icons.Rounded.Image,
                    onClick = {
                        uiScope.launch {
                            val out = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                WindowsFileDialogs.pickSaveFile(title = "حفظ بطاقة الاقتباس PNG", defaultFileName = "vaelith-quote.png", allowedExtensions = listOf("png"))
                            } ?: return@launch
                            runCatching {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    QuoteCardPngExporter.exportPng(quoteInput, quoteAuthor, out, 1080, 1350)
                                }
                                controller.postStatusMessage("تم تصدير بطاقة الاقتباس بدقة 1080×1350")
                            }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                        }
                    },
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.clickable {
                        uiScope.launch {
                            val out = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                WindowsFileDialogs.pickSaveFile(title = "حفظ بطاقة عرضية PNG", defaultFileName = "vaelith-quote-wide.png", allowedExtensions = listOf("png"))
                            } ?: return@launch
                            runCatching {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    QuoteCardPngExporter.exportPng(quoteInput, quoteAuthor, out, 1920, 1080)
                                }
                                controller.postStatusMessage("تم تصدير بطاقة الاقتباس بدقة 1920×1080")
                            }.onFailure { controller.postStatusMessage("فشل التصدير: ${it.message}") }
                        }
                    },
                ) {
                    Text("عرضي 1920×1080", style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
    }
}
