package com.moryjin.moriyumi.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.MoriyumiSettings
import com.moryjin.moriyumi.core.model.MoriyumiThemeMode
import com.moryjin.moriyumi.core.model.VaelithLanguage
import com.moryjin.moriyumi.core.model.WorkspaceProfile
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.components.AnimatedFolderChevron
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme

/**
 * VÆLITH 1.2 — Calm, Apple-Settings-inspired Settings Hub Components.
 * Replaces dense stacked forms with a crisp search bar, 1-row category pills,
 * everyday quick essentials, and collapsible group cards with live status badges.
 */
enum class SettingsHubCategory(val labelAr: String, val keywords: String) {
    ALL("الكل", ""),
    WORKSPACE("الواجهة", "واجهة لغة خزنة اسم بسيط كاتب طالب كامل language locale vault profile"),
    APPEARANCE("المظهر", "مظهر ثيم ألوان داكن فاتح زجاج وورد عاج theme dark light glass word amoled"),
    WRITING_SOUND("الكتابة والصوت", "كتابة خط ورق سطور عداد pdf صوت حركة اهتزاز مؤقت writing font paper sound motion haptics timer"),
    PRIVACY("القفل والخصوصية", "قفل رمز بصمة استرداد بديل أمان خصوصية أوفلاين lock pin biometric decoy recovery offline"),
    BACKUP("النسخ الاحتياطي", "نسخ احتياطي استعادة تصدير استيراد مزامنة سلة مجلدات drive obsidian zip saf vaelith backup"),
    ABOUT("حول التطبيق", "حول مطور مساهمين تحديث إصدار فاليث about credits version update vaelith"),
}

@Composable
fun SettingsCalmSearchAndCategoriesBar(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: SettingsHubCategory,
    onSelectCategory: (SettingsHubCategory) -> Unit,
    onOpenSoundscapes: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val effectiveCategory = if (query.isNotBlank()) SettingsHubCategory.ALL else selectedCategory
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
            placeholder = {
                Text(
                    text = tr("ابحث في الإعدادات (قفل، خط، مظهر، صوت…)"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(SettingsHubCategory.entries, key = { it.name }) { cat ->
                val active = effectiveCategory == cat
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (active) c.primary.copy(alpha = 0.20f) else c.surface,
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
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    )
                }
            }
            item(key = "soundscapes_shortcut") {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = c.secondary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenSoundscapes),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
}

/**
 * Compact, zero-clutter top "Everyday Essentials" surface:
 * 1) 1-row Workspace Style segmented control
 * 2) 1-row tactile 6-Theme horizontal swatches
 * 3) 2-tile live quick status row (Language + Vault Security)
 */
@Composable
fun SettingsQuickEssentialsCard(
    settings: MoriyumiSettings,
    onSelectProfile: (WorkspaceProfile) -> Unit,
    onSelectTheme: (MoriyumiThemeMode) -> Unit,
    onTapLanguage: () -> Unit,
    onTapSecurity: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val view = LocalView.current
    val curProfile = settings.resolvedWorkspaceProfile
    val curHaptics = settings.resolvedHapticsPreset
    val activeLang = VaelithLanguage.selectableLanguages.firstOrNull {
        settings.appLanguage.equals(it.tag, ignoreCase = true)
    } ?: VaelithLanguage.SYSTEM
    val activeLangLabel = if (activeLang == VaelithLanguage.SYSTEM) tr("تلقائي") else activeLang.nativeLabel
    val lockStatusLabel = if (settings.securityEnabled) {
        if (settings.autoLockMinutes <= 0) tr("مفعّل") else trf("%1\$s د", settings.autoLockMinutes)
    } else {
        tr("محلي 100%")
    }

    val themeSwatches = listOf(
        Triple(MoriyumiThemeMode.MORI_GLASS, Color(0xFF0E1B33), Color(0xFF7BE3FF)),
        Triple(MoriyumiThemeMode.OBSIDIAN_VIOLET, Color(0xFF1B1B25), Color(0xFFA882FF)),
        Triple(MoriyumiThemeMode.DARK, Color(0xFF161820), Color(0xFFF2B84B)),
        Triple(MoriyumiThemeMode.OFFICE_WORD, Color(0xFFF3F2F1), Color(0xFF185ABD)),
        Triple(MoriyumiThemeMode.LIGHT, Color(0xFFF8F5EE), Color(0xFFB57414)),
        Triple(MoriyumiThemeMode.AMOLED, Color(0xFF040507), Color(0xFFF2B84B)),
    )

    AtelierCard(
        containerColor = c.surfaceTint.copy(alpha = 0.56f),
        borderColor = c.primary.copy(alpha = 0.30f),
        contentPadding = PaddingValues(14.dp),
    ) {
        // 1. Compact 1-row Workspace Style strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("أسلوب المساحة"), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = c.foreground)
            Text(
                text = tr(curProfile.subtitleAr),
                style = MaterialTheme.typography.labelSmall,
                color = c.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = c.background.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                WorkspaceProfile.entries.forEach { profile ->
                    val active = curProfile == profile
                    Surface(
                        shape = RoundedCornerShape(11.dp),
                        color = if (active) c.primary.copy(alpha = 0.22f) else Color.Transparent,
                        border = if (active) BorderStroke(1.dp, c.primary.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .clickable {
                                VaelithHaptics.confirm(view, curHaptics)
                                onSelectProfile(profile)
                            },
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = tr(profile.labelAr),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) c.primary else c.muted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Compact 1-row 6-Theme horizontal swatches
        Text(tr("المظهر"), style = MaterialTheme.typography.labelMedium, color = c.muted)
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(themeSwatches, key = { it.first.name }) { (mode, bgPreview, accentPreview) ->
                val active = settings.themeMode == mode
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) c.surfaceTint else c.background.copy(alpha = 0.65f),
                    border = BorderStroke(if (active) 1.5.dp else 1.dp, if (active) c.primary else c.border),
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            VaelithHaptics.tick(view, curHaptics)
                            onSelectTheme(mode)
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(bgPreview)
                                .border(1.dp, c.border.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(accentPreview))
                        }
                        Text(
                            text = tr(mode.labelAr),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (active) c.primary else c.foreground,
                            maxLines = 1,
                        )
                        if (active) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 3. Two-tile Quick Status Jump Row (Language + Security)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTapLanguage),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("لغة التطبيق"), style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1)
                        Text(
                            text = activeLangLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface.copy(alpha = 0.9f),
                border = BorderStroke(1.dp, if (settings.securityEnabled) c.primary.copy(alpha = 0.45f) else c.border),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTapSecurity),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (settings.securityEnabled) Icons.Rounded.Lock else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (settings.securityEnabled) c.primary else c.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("القفل والخصوصية"), style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1)
                        Text(
                            text = lockStatusLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (settings.securityEnabled) c.primary else c.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Calm Apple-Settings-style collapsible group card with live status badge.
 */
@Composable
fun SettingsExpandableGroupCard(
    icon: ImageVector,
    title: String,
    badge: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = MoriyumiTheme.colors.primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MoriyumiTheme.colors
    AtelierCard(
        borderColor = if (expanded) accentColor.copy(alpha = 0.42f) else c.border,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(19.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (badge.isNotBlank()) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = c.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            AnimatedFolderChevron(expanded = expanded, tint = if (expanded) accentColor else c.muted)
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = c.border.copy(alpha = 0.55f))
                Spacer(modifier = Modifier.height(12.dp))
                content()
            }
        }
    }
}
