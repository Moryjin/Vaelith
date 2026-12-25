package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.FlashcardSm2Engine
import com.moryjin.moriyumi.core.model.FlashcardGrade
import com.moryjin.moriyumi.core.model.QuoteCardStyle
import com.moryjin.moriyumi.core.ui.components.AtelierAmbientOrbBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * RemNote/Anki-style SM-2 Spaced Repetition Flashcards Study Hub.
 * Auto-populated from any note line written as "السؤال :: الإجابة".
 */
@Composable
fun FlashcardsStudyScreen(
    vm: MoriyumiViewModel,
    onBack: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val allCards by vm.flashcards.collectAsState()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val dueCards = remember(allCards, nowMs) { FlashcardSm2Engine.dueCards(allCards, nowMs) }
    var showAnswer by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<com.moryjin.moriyumi.core.model.FlashcardItem?>(null) }
    var editFrontDraft by remember { mutableStateOf("") }
    var editBackDraft by remember { mutableStateOf("") }

    val currentCard = dueCards.firstOrNull()

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        AtelierAmbientOrbBackdrop()
        Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
            AtelierTopBar(
                title = tr("بطاقات الحفظ"),
                subtitle = trf("%1\$s مستحقة اليوم · %2\$s بطاقة", dueCards.size, allCards.size),
                onBack = onBack,
            )

            Column(
                modifier = Modifier.weight(1f).padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (currentCard == null) {
                    Surface(
                        shape = RoundedCornerShape(26.dp),
                        color = if (c.isGlass) c.surface.copy(alpha = 0.78f) else c.surface,
                        border = BorderStroke(1.2.dp, c.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Rounded.Style, contentDescription = null, tint = c.primary, modifier = Modifier.size(44.dp))
                            Text(
                                text = if (allCards.isEmpty()) tr("لا توجد بطاقات حفظ بعد") else tr("أنهيت كل مراجعات اليوم! 🎉"),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = c.foreground,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = tr("اكتب داخل أي ملاحظة سطراً بالصيغة التالية:"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted,
                                textAlign = TextAlign.Center,
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.38f)),
                            ) {
                                Text(
                                    text = tr("السؤال :: الإجابة"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = c.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                            Text(
                                text = tr("مثل: عاصمة فلسطين :: القدس\nوسيحوّلها فاليث تلقائياً إلى بطاقات للمراجعة المتباعدة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = if (c.isGlass) c.surface.copy(alpha = 0.82f) else c.surface,
                        border = BorderStroke(1.3.dp, c.primary.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 260.dp, max = 380.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .clickable { showAnswer = !showAnswer },
                    ) {
                        AnimatedContent(targetState = showAnswer, label = "flashcard_flip") { revealed ->
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = if (revealed) tr("✨ الإجابة") else tr("🧠 السؤال (اضغط للكشف)"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (revealed) c.secondary else c.primary,
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 190.dp)
                                        .verticalScroll(rememberScrollState()),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (revealed) currentCard.back else currentCard.front,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = c.foreground,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = trf("المراجعات: %1\$s · الفاصل القادم: %2\$s يوم", currentCard.repetitions, currentCard.intervalDays),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.muted,
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    TextButton(
                                        onClick = {
                                            editFrontDraft = currentCard.front
                                            editBackDraft = currentCard.back
                                            editingCard = currentCard
                                        },
                                    ) { Text(tr("تعديل"), color = c.primary, style = MaterialTheme.typography.labelSmall) }
                                    TextButton(
                                        onClick = {
                                            vm.deleteFlashcard(currentCard.id)
                                            showAnswer = false
                                        },
                                    ) { Text(tr("حذف"), color = c.error, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    if (!showAnswer) {
                        Button(
                            onClick = { showAnswer = true },
                            colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) {
                            Text(tr("اكشف الإجابة"), fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FlashcardGrade.entries.forEach { grade ->
                                val btnColor = when (grade) {
                                    FlashcardGrade.AGAIN -> Color(0xFFFB7185)
                                    FlashcardGrade.HARD -> Color(0xFFF59E0B)
                                    FlashcardGrade.GOOD -> c.primary
                                    FlashcardGrade.EASY -> Color(0xFF34D399)
                                }
                                Button(
                                    onClick = {
                                        vm.reviewFlashcard(currentCard, grade)
                                        showAnswer = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = btnColor.copy(alpha = 0.22f), contentColor = btnColor),
                                    border = BorderStroke(1.dp, btnColor.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(vertical = 12.dp, horizontal = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(tr(grade.labelAr), fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetEdit = editingCard
    if (targetEdit != null) {
        AlertDialog(
            onDismissRequest = { editingCard = null },
            containerColor = c.sheetSurface,
            title = { Text(tr("تعديل البطاقة"), color = c.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editFrontDraft,
                        onValueChange = { editFrontDraft = it },
                        label = { Text(tr("السؤال")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editBackDraft,
                        onValueChange = { editBackDraft = it },
                        label = { Text(tr("الإجابة")) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.updateFlashcard(targetEdit, editFrontDraft, editBackDraft)
                        editingCard = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("حفظ")) }
            },
            dismissButton = {
                TextButton(onClick = { editingCard = null }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }
}

/**
 * Craft-inspired Mori Glass Quote Card PNG Studio:
 * Turns any quote, poem, or note excerpt into a crisp shareable 1080x1350 Arabic PNG card.
 */
@Composable
fun QuoteCardStudioDialog(
    initialQuote: String,
    sourceTitle: String,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var quoteText by remember { mutableStateOf(initialQuote.trim().take(340)) }
    var authorFooter by remember { mutableStateOf(sourceTitle.ifBlank { tr("خزنة فاليث") }) }
    var selectedStyle by remember { mutableStateOf(QuoteCardStyle.MORI_GLASS) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = c.surface,
            border = BorderStroke(1.2.dp, c.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary)
                    Text(tr("✨ بطاقة اقتباس فنية (PNG)"), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c.foreground)
                }

                // Live Preview Card
                val topCol = parseHexColor(selectedStyle.bgTopHex, c.background)
                val botCol = parseHexColor(selectedStyle.bgBottomHex, c.surface)
                val accCol = parseHexColor(selectedStyle.accentHex, c.primary)
                val txtCol = parseHexColor(selectedStyle.textHex, c.foreground)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(listOf(topCol, botCol)))
                        .padding(16.dp),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("❝", color = accCol, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = quoteText.ifBlank { tr("اكتب اقتباسك هنا...") },
                            color = txtCol,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
                            maxLines = 4,
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("— $authorFooter", color = accCol, style = MaterialTheme.typography.labelSmall)
                            Text(com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME, color = txtCol.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QuoteCardStyle.entries) { style ->
                        val active = style == selectedStyle
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surfaceTint.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { selectedStyle = style },
                        ) {
                            Text(
                                text = tr(style.labelAr),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = quoteText,
                    onValueChange = { quoteText = it.take(360) },
                    label = { Text(tr("نص الاقتباس")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = authorFooter,
                    onValueChange = { authorFooter = it.take(60) },
                    label = { Text(tr("المصدر أو التوقيع")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(tr("إغلاق"), color = c.muted) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val qSnap = quoteText
                            val fSnap = authorFooter
                            val styleSnap = selectedStyle
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        renderQuoteCardPng(context.cacheDir, qSnap, fSnap, styleSnap)
                                    }
                                }
                                result.onSuccess { file ->
                                    com.moryjin.moriyumi.MoriyumiNoteTools.shareCacheFile(
                                        context = context,
                                        file = file,
                                        mimeType = "image/png",
                                        chooserTitle = tr("مشاركة بطاقة الاقتباس"),
                                    ).onFailure {
                                        Toast.makeText(context, trf("تعذر إنشاء البطاقة: %1\$s", it.message), Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure {
                                    Toast.makeText(context, trf("تعذر إنشاء البطاقة: %1\$s", it.message), Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(tr("تصدير ومشاركة PNG"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun renderQuoteCardPng(
    cacheDir: File,
    quote: String,
    footer: String,
    style: QuoteCardStyle,
): File {
    val w = 1080
    val h = 1350
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bmp)

        val topColor = AndroidColor.parseColor(style.bgTopHex)
        val botColor = AndroidColor.parseColor(style.bgBottomHex)
        val accent = AndroidColor.parseColor(style.accentHex)
        val textCol = AndroidColor.parseColor(style.textHex)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), topColor, botColor, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Frosted Mori Glass inner card
        val cardRect = RectF(72f, 120f, w - 72f, h - 120f)
        val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(30, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, 54f, 54f, glassPaint)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 4f
            color = AndroidColor.argb(150, AndroidColor.red(accent), AndroidColor.green(accent), AndroidColor.blue(accent))
        }
        canvas.drawRoundRect(cardRect, 54f, 54f, rimPaint)

        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 120f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("❝", w - 130f, 290f, markPaint)

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textCol
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val textWidth = w - 260
        val safeQuote = quote.ifBlank { com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME }
        val layout = StaticLayout.Builder.obtain(safeQuote, 0, safeQuote.length, bodyPaint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(16f, 1.12f)
            .build()
        canvas.save()
        canvas.translate(130f, (h - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 36f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("— $footer", w - 130f, h - 205f, footerPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(170, AndroidColor.red(textCol), AndroidColor.green(textCol), AndroidColor.blue(textCol))
            textSize = 30f
            textAlign = Paint.Align.LEFT
        }
        canvas.drawText(com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME, 130f, h - 205f, brandPaint)

        val exportDir = File(cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "vaelith_quote_${System.currentTimeMillis()}.png")
        outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 96, it) }
        return outFile
    } finally {
        if (!bmp.isRecycled) bmp.recycle()
    }
}
