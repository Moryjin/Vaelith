package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.HeatmapCell
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.StickerCollection
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.moriyumi.core.model.formatTimeSpent
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.components.RollingOdometerText
import com.moryjin.moriyumi.core.ui.components.StaggeredReveal
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private enum class StickerAlbumFilter(val labelAr: String) {
    ALL("الكل"),
    UNLOCKED("المفتوحة"),
    LOCKED("المغلقة"),
    MYTHIC("خرافي"),
    LEGENDARY("أسطوري"),
    EPIC("ملحمي"),
    RARE("نادر"),
    COMMON("شائع"),
}

internal fun stickerCollectionIcon(collection: StickerCollection): androidx.compose.ui.graphics.vector.ImageVector = when (collection) {
    StickerCollection.ATELIER -> Icons.Rounded.Edit
    StickerCollection.COSMOS -> Icons.Rounded.Star
    StickerCollection.NATURE -> Icons.Rounded.Park
    StickerCollection.WISDOM -> Icons.Rounded.AutoStories
    StickerCollection.CALM -> Icons.Rounded.Nightlight
    StickerCollection.VOYAGE -> Icons.Rounded.Public
    StickerCollection.CRAFT -> Icons.Rounded.Palette
    StickerCollection.BRAIN -> Icons.Rounded.AccountTree
    StickerCollection.IMAGINATION -> Icons.Rounded.AutoAwesome
    StickerCollection.LEGENDS -> Icons.Rounded.EmojiEvents
}

private val REWARDS_MONTHS_AR = listOf(
    "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
)

private fun formatNaturalDateForRewards(dateKey: String): String {
    val parts = dateKey.split('-')
    if (parts.size != 3) return dateKey
    val year = parts[0].toIntOrNull() ?: return dateKey
    val month = parts[1].toIntOrNull() ?: return dateKey
    val day = parts[2].toIntOrNull() ?: return dateKey
    if (month !in 1..12) return dateKey
    return "$day ${tr(REWARDS_MONTHS_AR[month - 1])} $year"
}

/**
 * Daily Notes, 12-Week Writing Contribution Heatmap & 100-Sticker Collectible Album
 * with 5 Rarity Tiers and Pinned Vault Emblem selection.
 */
@Composable
fun GamificationScreen(
    vm: MoriyumiViewModel,
    onOpenDrawer: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val gam by vm.gamification.collectAsState()
    val settings by vm.settings.collectAsState()
    val notes by vm.activeNotes.collectAsState()
    val totalWritingSec = remember(notes) { notes.sumOf { it.timeSpentSec } }
    val unlockedSet = remember(gam.unlockedStickerIds) { gam.unlockedStickerIds.toSet() }
    val dateKeys = remember { vm.lastDaysKeys(84) }
    val heatmap = remember(notes, dateKeys) {
        val nowMs = System.currentTimeMillis()
        val eligible = notes.filter { !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
        MoriyumiKnowledgeEngine.buildHeatmap(eligible, dateKeys)
    }
    var selectedCell by remember { mutableStateOf<HeatmapCell?>(null) }
    var selectedSectionTab by remember { mutableIntStateOf(0) }
    var albumFilter by remember { mutableStateOf(StickerAlbumFilter.ALL) }
    val todayKey = remember { vm.todayDateKey() }
    val milestones = remember(gam) { MoriyumiGamificationEngine.milestoneProgressList(gam) }
    var selectedMilestoneTab by remember { mutableIntStateOf(0) }
    val filteredMilestones = remember(milestones, selectedMilestoneTab) {
        when (selectedMilestoneTab) {
            1 -> milestones.filter { it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.WORDS }
            2 -> milestones.filter { it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.STREAK }
            3 -> milestones.filter { it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.DAILY_GOALS }
            4 -> milestones.filter {
                it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.XP ||
                    it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.TREES ||
                    it.def.metric == com.moryjin.moriyumi.core.data.MilestoneMetric.STICKERS
            }
            else -> milestones
        }
    }
    var showAllMilestonesExpanded by remember { mutableStateOf(false) }
    val numberFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    LaunchedEffect(Unit) {
        vm.markAchievementsSeen()
    }

    val animatedProgress by animateFloatAsState(
        targetValue = gam.levelProgress,
        animationSpec = if (reduceMotion) tween(0) else MoriyumiMotion.heroSpring(),
        label = "xpRingProgress",
    )
    val albumCompletion by animateFloatAsState(
        targetValue = unlockedSet.size.toFloat() / MORIYUMI_STICKERS_POOL.size.toFloat(),
        animationSpec = if (reduceMotion) tween(0) else MoriyumiMotion.snappySpring(),
        label = "albumProgress",
    )

    val visibleStickers = remember(albumFilter, unlockedSet) {
        MORIYUMI_STICKERS_POOL.filter { st ->
            when (albumFilter) {
                StickerAlbumFilter.ALL -> true
                StickerAlbumFilter.UNLOCKED -> st.id in unlockedSet
                StickerAlbumFilter.LOCKED -> st.id !in unlockedSet
                StickerAlbumFilter.MYTHIC -> st.rarity == StickerRarity.MYTHIC
                StickerAlbumFilter.LEGENDARY -> st.rarity == StickerRarity.LEGENDARY
                StickerAlbumFilter.EPIC -> st.rarity == StickerRarity.EPIC
                StickerAlbumFilter.RARE -> st.rarity == StickerRarity.RARE
                StickerAlbumFilter.COMMON -> st.rarity == StickerRarity.COMMON
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        AtelierTopBar(
            title = tr("صالة الإنجازات والألبوم"),
            subtitle = trf("المستوى %1\$s · %2\$s/%3\$s إنجاز · %4\$s ملصق", gam.level, milestones.count { it.isUnlocked }, milestones.size, unlockedSet.size),
            leading = {
                Surface(
                    shape = CircleShape,
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.size(42.dp),
                ) {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Rounded.Menu, contentDescription = tr("مستكشف الخزنة"), tint = c.foreground)
                    }
                }
            },
        )
        // Calm 2-Tab Segmented Switcher (keeps Achievements & 100-Sticker Album 1 tap apart!)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    0 to tr("الإنجازات والنشاط"),
                    1 to trf("ألبوم الملصقات (%1\$s)", unlockedSet.size),
                ).forEach { (idx, label) ->
                    val active = selectedSectionTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) c.primary else androidx.compose.ui.graphics.Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { selectedSectionTab = idx },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (active) c.onPrimary else c.muted,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (selectedSectionTab == 0) {
            // Daily Note Hero Action Card
            item {
                StaggeredReveal(index = 0) {
                    AtelierCard(
                        containerColor = c.surfaceTint,
                        borderColor = c.primary.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.CalendarToday, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp))
                                    Text(tr("ملاحظة اليوم"), style = MaterialTheme.typography.titleMedium, color = c.primary)
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(trf("يوميات %1\$s · وثّق أهدافك وأفكارك في ثانية", formatNaturalDateForRewards(todayKey)), style = MaterialTheme.typography.bodySmall, color = c.foreground)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    scope.launch {
                                        val id = vm.openOrCreateDailyNote(todayKey)
                                        onOpenNote(id)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                            ) {
                                Text(tr("افتح اليوم"))
                            }
                        }
                    }
                }
            }

            // Calm Real Milestones Hub (v6.0 «ريماي» — zero spam, clear progress!)
            item {
                StaggeredReveal(index = 1) {
                    AtelierCard(borderColor = c.primary.copy(alpha = 0.35f)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                trf("محطات الإنجاز (%1\$s / %2\$s)", milestones.count { it.isUnlocked }, milestones.size),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.foreground,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.primary.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        vm.playAchievementPreviewSound()
                                    },
                                ) {
                                    Text(
                                        text = tr("🔊 نغمة الإنجاز"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = c.secondarySoft,
                                    border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.35f)),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        vm.setQuietAchievements(!settings.quietAchievements)
                                    },
                                ) {
                                    Text(
                                        text = if (settings.quietAchievements) tr("هادئ بلا مقاطعة") else tr("تنبيه فوري"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.secondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val tabs = listOf(
                                0 to tr("الكل"),
                                1 to tr("إنجازات الكلمات"),
                                2 to tr("إنجازات الاستمرارية"),
                                3 to tr("أهداف اليوم"),
                                4 to tr("الخزنة والألبوم"),
                            )
                            items(tabs, key = { it.first }) { (idx, label) ->
                                val active = selectedMilestoneTab == idx
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (active) c.primary.copy(alpha = 0.18f) else c.surfaceTint.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                                        selectedMilestoneTab = idx
                                        showAllMilestonesExpanded = false
                                    },
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) c.primary else c.muted,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        val visibleMilestones = if (showAllMilestonesExpanded) filteredMilestones else filteredMilestones.take(12)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            visibleMilestones.forEach { mp ->
                                val unitLabel = when (mp.def.metric) {
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.WORDS -> tr("كلمة")
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.STREAK -> tr("يوم")
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.DAILY_GOALS -> tr("هدف")
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.XP -> "XP"
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.TREES -> tr("شجرة")
                                    com.moryjin.moriyumi.core.data.MilestoneMetric.STICKERS -> tr("ملصق")
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = if (mp.isUnlocked) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = if (mp.isUnlocked) c.success else c.muted,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Text(
                                                text = tr(mp.def.titleAr),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (mp.isUnlocked) c.foreground else c.muted,
                                            )
                                        }
                                        Text(
                                            text = "\u2066${numberFmt.format(mp.currentValue.coerceAtMost(mp.def.targetValue))} / ${numberFmt.format(mp.def.targetValue)}\u2069 $unitLabel",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mp.isUnlocked) c.success else c.primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { mp.progress },
                                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                                        color = if (mp.isUnlocked) c.success else c.primary,
                                        trackColor = c.border,
                                    )
                                }
                            }
                            if (filteredMilestones.size > 12) {
                                androidx.compose.material3.TextButton(
                                    onClick = { showAllMilestonesExpanded = !showAllMilestonesExpanded },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text(
                                        text = if (showAllMilestonesExpanded) tr("عرض أقل") else trf("عرض كل المحطات (%1\$s)", filteredMilestones.size),
                                        color = c.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 12-Week Contribution Heatmap
            item {
                StaggeredReveal(index = 1) {
                    AtelierCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(tr("خريطة الالتزام (12 أسبوعاً)"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                            AtelierChip(
                                label = selectedCell?.let { trf("%1\$s: %2\$s كلمة", it.dateKey, it.wordCount) } ?: tr("اضغط أي مربع"),
                                containerColor = c.secondarySoft,
                                contentColor = c.secondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        val weeks = remember(heatmap) { heatmap.chunked(7) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            weeks.forEach { week ->
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    week.forEach { cell ->
                                        val tileColor = when (cell.intensity) {
                                            0 -> c.surfaceElevated
                                            1 -> c.primary.copy(alpha = 0.28f)
                                            2 -> c.primary.copy(alpha = 0.52f)
                                            3 -> c.primary.copy(alpha = 0.78f)
                                            else -> c.primary
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(tileColor)
                                                .clickable { selectedCell = cell },
                                        )
                                    }
                                }
                            }
                        }
                        if (selectedCell != null) {
                            val picked = selectedCell!!
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = trf("%1\$s · %2\$s ملاحظة · %3\$s كلمة", picked.dateKey, picked.noteCount, picked.wordCount),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.muted,
                                )
                                Text(
                                    text = tr("افتح يومية هذا التاريخ ←"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            scope.launch {
                                                val id = vm.openOrCreateDailyNote(picked.dateKey)
                                                onOpenNote(id)
                                            }
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Level, XP Ring & Writing Stats
            item {
                StaggeredReveal(index = 2) {
                    AtelierCard(borderColor = c.primary.copy(alpha = 0.35f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Box(modifier = Modifier.size(92.dp), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                    drawArc(c.border, -90f, 360f, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
                                    drawArc(c.primary, -90f, animatedProgress * 360f, false, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(tr("المستوى"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                    RollingOdometerText(value = gam.level, style = MaterialTheme.typography.headlineSmall, color = c.primary)
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                RollingOdometerText(value = gam.totalXp, suffix = tr("نقطة خبرة"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
                                Text(trf("السلسلة: %1\$s يوم · الكلمات: %2\$s · %3\$s", gam.currentStreak, gam.totalWords, formatTimeSpent(totalWritingSec)), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                AtelierChip(label = tr("اكتب أو استورد مستنداً لفتح ملصق جديد!"))
                            }
                        }
                    }
                }
            }
            } else {
            // 200-Sticker Album Header + Progress + Filters
            item {
                AtelierCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = c.primary)
                            Text(tr("ألبوم الـ 200 ملصق"), style = MaterialTheme.typography.titleMedium, color = c.foreground)
                        }
                        Text(
                            text = "\u2066${unlockedSet.size} / ${MORIYUMI_STICKERS_POOL.size}\u2069",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = c.primary,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = tr("اضغط على أي ملصق مفتوح لتعيينه كشعار مميز لخزنتك في المستكشف الجانبي."),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.muted,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { albumCompletion },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                        color = c.primary,
                        trackColor = c.surfaceElevated,
                        strokeCap = StrokeCap.Round,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(StickerAlbumFilter.entries) { f ->
                            val active = albumFilter == f
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (active) c.primary else c.background,
                                border = BorderStroke(1.dp, if (active) c.primary else c.border),
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { albumFilter = f },
                            ) {
                                Text(
                                    text = tr(f.labelAr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) c.onPrimary else c.foreground,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 3-Column Virtualized Grid of 100 Collectible Stickers
            val rows = visibleStickers.chunked(3)
            items(rows.size, key = { idx -> "row-${albumFilter.name}-$idx" }) { rowIdx ->
                val trio = rows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trio.forEach { st ->
                        val isUnlocked = st.id in unlockedSet
                        val isPinnedEmblem = settings.pinnedEmblemId == st.id
                        val rarityColor = parseHexColor(st.rarity.colorHex, c.primary)
                        val borderBrush = if (st.rarity == StickerRarity.MYTHIC && isUnlocked) {
                            Brush.linearGradient(listOf(rarityColor, c.primary, c.secondary))
                        } else {
                            null
                        }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isUnlocked) c.surface else c.surfaceElevated.copy(alpha = 0.55f),
                            border = if (borderBrush != null) {
                                BorderStroke(1.8.dp, borderBrush)
                            } else {
                                BorderStroke(
                                    width = if (isPinnedEmblem) 2.dp else 1.dp,
                                    color = if (isPinnedEmblem) c.primary else if (isUnlocked) rarityColor.copy(alpha = 0.7f) else c.border,
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    if (isUnlocked) {
                                        vm.setPinnedEmblem(if (isPinnedEmblem) "" else st.id)
                                        Toast.makeText(
                                            context,
                                            if (isPinnedEmblem) tr("تمت إزالة شعار الخزنة") else trf("تم تعيين «%1\$s» شعاراً لخزنتك!", tr(st.nameAr)),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    } else {
                                        Toast.makeText(context, trf("اكتب أكثر أو استورد مستنداً لفتح هذا الملصق (%1\$s)", tr(st.rarity.labelAr)), Toast.LENGTH_SHORT).show()
                                    }
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(contentAlignment = Alignment.TopEnd, modifier = Modifier.fillMaxWidth()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isUnlocked) rarityColor.copy(alpha = 0.22f) else c.background,
                                        modifier = Modifier.size(44.dp).align(Alignment.Center),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            if (isUnlocked) {
                                                Icon(
                                                    imageVector = stickerCollectionIcon(st.collection),
                                                    contentDescription = tr(st.nameAr),
                                                    tint = rarityColor,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            } else {
                                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    if (isPinnedEmblem) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = tr("شعار الخزنة"), tint = c.primary, modifier = Modifier.size(15.dp))
                                    }
                                }
                                Text(
                                    text = if (isUnlocked) tr(st.nameAr) else tr("مغلق"),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isUnlocked) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isUnlocked) c.foreground else c.muted,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${tr(st.rarity.labelAr)} · ${tr(st.collection.labelAr)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    color = if (isUnlocked) rarityColor else c.muted.copy(alpha = 0.7f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    repeat(3 - trio.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
            }
        }
    }
}
