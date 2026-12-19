package com.moryjin.vaelith.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithEmblemCanvas
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton

private data class TourSlide(val title: String, val body: String)

private val TOUR_SLIDES = listOf(
    TourSlide(
        title = "مرحباً بك في ${MoriyumiReleaseInfo.BRAND_NAME} ${MoriyumiReleaseInfo.VERSION_NAME} «${MoriyumiReleaseInfo.CODENAME_AR}» لنظام ويندوز",
        body = "نسخة سطح مكتب أصلية تعمل بمحرك Skia GPU وبنفس قلب أندرويد 1:1 — بلا متصفح، وبأداء فائق، ومحلية 100% دون إنترنت.",
    ),
    TourSlide(
        title = "قوة سطح المكتب بين يديك",
        body = "اضغط Ctrl+K في أي لحظة للقفز الفوري لأي ملاحظة أو استوديو، افتح عدة تبويبات بجانب بعضها، واسحب الصور وملفات PDF وDOCX مباشرة إلى المحرر.",
    ),
    TourSlide(
        title = "تشفير كامل وتوافق ثنائي مع هاتفك",
        body = "قاعدة بياناتك مشفّرة بالكامل على القرص بـ SQLCipher، وملفات .mori (MYV3) تنتقل بين أندرويد وويندوز بتطابق تام لجميع الاستوديوهات الـ 13.",
    ),
)

@Composable
fun OnboardingTourOverlay(
    visible: Boolean,
    onFinish: () -> Unit,
) {
    if (!visible) return
    val c = VaelithDesktopTheme.colors
    var step by remember { mutableStateOf(0) }
    val slide = TOUR_SLIDES[step]

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background.copy(alpha = 0.82f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        VaelithGlassCard(
            modifier = Modifier.widthIn(max = 520.dp).padding(24.dp),
            containerColor = c.surfaceElevated,
            contentPadding = PaddingValues(28.dp),
        ) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                VaelithEmblemCanvas(modifier = Modifier.size(64.dp))
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = slide.title,
                style = MaterialTheme.typography.titleLarge,
                color = c.foreground,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = slide.body,
                style = MaterialTheme.typography.bodyMedium,
                color = c.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onFinish) {
                    Text("تخطي الجولة", color = c.muted)
                }
                Text("${step + 1} / ${TOUR_SLIDES.size}", style = MaterialTheme.typography.labelSmall, color = c.muted)
                if (step < TOUR_SLIDES.lastIndex) {
                    VaelithPrimaryButton(
                        text = "التالي",
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = { step += 1 },
                    )
                } else {
                    VaelithPrimaryButton(
                        text = "ابدأ الآن",
                        icon = Icons.Rounded.Check,
                        onClick = onFinish,
                    )
                }
            }
        }
    }
}
