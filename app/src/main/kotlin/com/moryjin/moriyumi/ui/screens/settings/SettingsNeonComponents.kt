package com.moryjin.moriyumi.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.VaelithHapticsPreset
import com.moryjin.moriyumi.core.model.VaelithMotionPreset
import com.moryjin.moriyumi.core.model.WorkspaceProfile
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme

/**
 * VÆLITH 1.2 «NEON» — Calm Settings Search & 6-Category Quick Filter (`W1.2`)
 * plus Workspace Profiles (`W1.1`), Motion/Haptics Presets & Interactive Notch (`W1.3`).
 */
enum class SettingsHubCategory(val labelAr: String, val keywords: String) {
    ALL("الكل", ""),
    WORKSPACE("العمل والواجهة", "وضع صافي روائي طالب استوديو نوتش واجهة لغة minimal novelist student notch language profile"),
    APPEARANCE("المظهر والخطوط", "ثيم مظهر خط خطوط ورق ألوان داكن فاتح theme font paper dark light amoled"),
    WRITING_SOUND("الكتابة والصوت", "كتابة صوت مكيف مطر نار تركيز اهتزاز حركة إملاء sound ambient ac motion haptics focus"),
    PRIVACY("الخصوصية والقفل", "قفل سر بصمة أمان رمز استرداد خصوصية lock pin biometric privacy security"),
    BACKUP("النسخ والبيانات", "نسخ احتياطي استعادة تصدير استيراد سلة مجلدات drive obsidian backup export import vaelith"),
    ABOUT("حول التطبيق", "حول مطور مساهمين بارنيس علي تحديث إصدار about credits version update"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsCalmSearchAndCategoriesBar(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: SettingsHubCategory,
    onSelectCategory: (SettingsHubCategory) -> Unit,
    onOpenSoundscapes: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("مسح"), tint = c.muted)
                    }
                }
            },
            placeholder = { Text(tr("ابحث في الإعدادات (مكيف، قفل، خط، نسخ، نوتش…)")) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            SettingsHubCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSelectCategory(cat) },
                ) {
                    Text(
                        text = tr(cat.labelAr),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (active) c.primary else c.muted,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = c.secondary.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSoundscapes),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = c.secondary, modifier = Modifier.size(15.dp))
                    Text(tr("أصوات التركيز"), style = MaterialTheme.typography.labelMedium, color = c.secondary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsNeonWorkspaceAndMotionCard(
    settings: MoriyumiSettings,
    onSelectProfile: (WorkspaceProfile) -> Unit,
    onSelectMotion: (VaelithMotionPreset) -> Unit,
    onSelectHaptics: (VaelithHapticsPreset) -> Unit,
    onToggleInteractiveNotch: (Boolean) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val view = LocalView.current
    val curProfile = settings.resolvedWorkspaceProfile
    val curMotion = settings.resolvedMotionPreset
    val curHaptics = settings.resolvedHapticsPreset

    AtelierCard(containerColor = c.surfaceTint.copy(alpha = 0.68f), borderColor = c.primary.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = c.primary, modifier = Modifier.size(20.dp))
            Text(tr("أوضاع العمل الأربعة والنوتش التفاعلي (1.2 NEON)"), style = MaterialTheme.typography.titleSmall, color = c.primary)
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            WorkspaceProfile.entries.forEach { profile ->
                val active = curProfile == profile
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            VaelithHaptics.confirm(view, curHaptics)
                            onSelectProfile(profile)
                        },
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = tr(profile.labelAr),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (active) c.primary else c.foreground,
                        )
                        Text(
                            text = tr(profile.subtitleAr),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tr("الكبسولة التفاعلية حول النوتش"), style = MaterialTheme.typography.titleSmall, color = c.foreground)
                Text(tr("عرض أصوات التركيز والمؤقت بهدوء حول ثقب الكاميرا"), style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
            Switch(
                checked = settings.interactiveNotchEnabled,
                onCheckedChange = {
                    VaelithHaptics.tick(view, curHaptics)
                    onToggleInteractiveNotch(it)
                },
                colors = SwitchDefaults.colors(checkedThumbColor = c.onPrimary, checkedTrackColor = c.primary),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Vibration, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
            Text(tr("شدة الحركة والتفاعل اللمسي:"), style = MaterialTheme.typography.labelMedium, color = c.muted)
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VaelithMotionPreset.entries.forEach { mp ->
                val active = curMotion == mp
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) c.primary.copy(alpha = 0.20f) else c.surface,
                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.tick(view, curHaptics)
                            onSelectMotion(mp)
                        },
                ) {
                    Text(
                        text = "${tr("حركة")}: ${tr(mp.labelAr)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) c.primary else c.foreground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            VaelithHapticsPreset.entries.forEach { hp ->
                val active = curHaptics == hp
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) c.secondary.copy(alpha = 0.20f) else c.surface,
                    border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            VaelithHaptics.confirm(view, hp)
                            onSelectHaptics(hp)
                        },
                ) {
                    Text(
                        text = "${tr("لمس")}: ${tr(hp.labelAr)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) c.secondary else c.foreground,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
