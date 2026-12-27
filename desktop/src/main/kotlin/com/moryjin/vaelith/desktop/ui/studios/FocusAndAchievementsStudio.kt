package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.data.MoriyumiGamificationEngine
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.StickerRarity
import com.moryjin.vaelith.desktop.media.DesktopAmbientPreset
import com.moryjin.vaelith.desktop.media.DesktopAmbientSoundEngine
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.state.FocusAndReminderScheduler
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusStudio(
    controller: DesktopVaultController,
    scheduler: FocusAndReminderScheduler?,
    ambientEngine: DesktopAmbientSoundEngine?,
) {
    val c = VaelithDesktopTheme.colors
    val gamification by controller.repo.gamification.collectAsState()
    val settings by controller.repo.settings.collectAsState()
    val focusState = scheduler?.focusState?.collectAsState()?.value
    val activeLayers = ambientEngine?.activeLayers?.collectAsState()?.value ?: emptyList()
    val volume = ambientEngine?.volume?.collectAsState()?.value ?: 0.55f
    val sleepRemSec = ambientEngine?.sleepRemainingSec?.collectAsState()?.value
    val uiScope = rememberCoroutineScope()

    var goalInput by remember(gamification.dailyWordGoal) { mutableStateOf(gamification.dailyWordGoal.toString()) }
    var customMessage by remember(settings.focusCustomReturnMessage) { mutableStateOf(settings.focusCustomReturnMessage) }

    val mins = (focusState?.remainingSeconds ?: (25 * 60)) / 60
    val secs = (focusState?.remainingSeconds ?: (25 * 60)) % 60
    val clockText = String.format(Locale.US, "%02d:%02d", mins, secs)

    Row(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Left: Pomodoro Focus Clock & Ambient Sound Mixer
        VaelithGlassCard(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            contentPadding = PaddingValues(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = c.primary)
                Text("مؤقت التركيز العميق", style = MaterialTheme.typography.titleLarge, color = c.foreground)
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = clockText,
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 62.sp, fontWeight = FontWeight.Bold),
                color = c.primary,
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 25, 45, 60).forEach { m ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.clickable {
                            scheduler?.setFocusMinutes(m)
                            uiScope.launch { controller.repo.updateSettings { it.copy(defaultFocusMinutes = m) } }
                        },
                    ) {
                        Text("$m دقيقة", style = MaterialTheme.typography.labelMedium, color = c.secondary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val running = focusState?.isRunning == true
                VaelithPrimaryButton(
                    text = if (running) "إيقاف مؤقت" else "بدء الجلسة",
                    icon = if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    onClick = { if (running) scheduler?.pauseFocus() else scheduler?.startFocus() },
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = c.surface,
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.clickable { scheduler?.resetFocus() },
                ) {
                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                        Text("إعادة", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = c.success)
                    Text("خلاط أصوات التركيز المستقل (حتى 3 مسارات)", style = MaterialTheme.typography.titleMedium, color = c.foreground)
                }
                if (sleepRemSec != null) {
                    Text(
                        String.format(Locale.US, "خفوت %02d:%02d", sleepRemSec / 60, sleepRemSec % 60),
                        style = MaterialTheme.typography.labelSmall,
                        color = c.primary,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DesktopAmbientPreset.entries.forEach { preset ->
                    val active = if (preset == DesktopAmbientPreset.OFF) {
                        activeLayers.isEmpty()
                    } else {
                        activeLayers.any { it.kind == preset.kind }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (active) c.primary else c.border),
                        modifier = Modifier.clickable {
                            if (preset == DesktopAmbientPreset.OFF) ambientEngine?.stop()
                            else ambientEngine?.toggleLayer(preset)
                        },
                    ) {
                        Text(preset.labelAr, style = MaterialTheme.typography.labelMedium, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }
            if (activeLayers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                activeLayers.forEach { layer ->
                    val label = DesktopAmbientPreset.entries.firstOrNull { it.kind == layer.kind }?.labelAr ?: layer.kind.name
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$label (${(layer.volume * 100).toInt()}%)", style = MaterialTheme.typography.labelSmall, color = c.secondary)
                        Slider(
                            value = layer.volume,
                            onValueChange = { ambientEngine?.setLayerVolume(layer.kind, it) },
                            valueRange = 0.05f..1f,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("مؤقت الخفوت:", style = MaterialTheme.typography.labelSmall, color = c.muted)
                    listOf(null to "مستمر", 15 to "15 د", 30 to "30 د", 60 to "60 د").forEach { (minsVal, lbl) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.clickable { ambientEngine?.setSleepTimerMinutes(minsVal) },
                        ) {
                            Text(lbl, style = MaterialTheme.typography.labelSmall, color = c.secondary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("الصوت الرئيسي: ${(volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = c.muted)
            Slider(
                value = volume,
                onValueChange = { ambientEngine?.setVolume(it) },
                valueRange = 0f..1f,
            )
        }

        // Right: Daily Word Goal & Motivation
        VaelithGlassCard(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            contentPadding = PaddingValues(24.dp),
        ) {
            Text("الهدف اليومي للكلمات", style = MaterialTheme.typography.titleLarge, color = c.foreground)
            Spacer(modifier = Modifier.height(12.dp))
            val ratio = (gamification.dailyWordsToday.toFloat() / gamification.dailyWordGoal.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            Text("${gamification.dailyWordsToday} / ${gamification.dailyWordGoal} كلمة اليوم", style = MaterialTheme.typography.titleMedium, color = c.primary)
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth().height(8.dp))
            Spacer(modifier = Modifier.height(18.dp))
            OutlinedTextField(
                value = goalInput,
                onValueChange = { goalInput = it.filter(Char::isDigit) },
                label = { Text("هدف الكلمات اليومي (50 – 20,000)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = customMessage,
                onValueChange = { customMessage = it },
                label = { Text("رسالتك التحفيزية الشخصية") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(16.dp))
            VaelithPrimaryButton(
                text = "حفظ إعدادات الهدف",
                icon = Icons.Rounded.CheckCircle,
                onClick = {
                    val goal = (goalInput.toIntOrNull() ?: 500).coerceIn(50, 20_000)
                    uiScope.launch {
                        controller.repo.updateGamification { it.copy(dailyWordGoal = goal) }
                        controller.repo.updateSettings { it.copy(focusCustomReturnMessage = customMessage.trim()) }
                        controller.postStatusMessage("تم تحديث هدف الكتابة اليومي إلى $goal كلمة")
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AchievementsStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val gamification by controller.repo.gamification.collectAsState()
    val milestones = remember(gamification) { MoriyumiGamificationEngine.milestoneProgressList(gamification) }
    val unlockedStickers = remember(gamification.unlockedStickerIds) { gamification.unlockedStickerIds.toSet() }
    var showStickersGallery by remember { mutableStateOf(false) }
    var rarityFilter by remember { mutableStateOf<StickerRarity?>(null) }

    val level = gamification.level
    val xpInLevel = gamification.xpIntoCurrentLevel
    val xpProgress = gamification.levelProgress.coerceIn(0f, 1f)

    LaunchedEffect(gamification.unseenAchievementsCount) {
        if (gamification.unseenAchievementsCount > 0) {
            controller.markAchievementsSeen()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = c.primary)
                    Column {
                        Text("صالة الإنجازات والملصقات — المستوى $level", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("إجمالي الكلمات: ${gamification.totalWords} · السلسلة الحالية: ${gamification.currentStreak} يوم · الخبرة: ${gamification.totalXp} XP ($xpInLevel / 200)", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (!showStickersGallery) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (!showStickersGallery) c.primary else c.border),
                        modifier = Modifier.clickable { showStickersGallery = false },
                    ) {
                        Text("الإنجازات (${milestones.count { it.isUnlocked }}/${milestones.size})", style = MaterialTheme.typography.labelLarge, color = if (!showStickersGallery) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (showStickersGallery) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (showStickersGallery) c.primary else c.border),
                        modifier = Modifier.clickable { showStickersGallery = true },
                    ) {
                        Text("معرض الشارات (${unlockedStickers.size}/${MORIYUMI_STICKERS_POOL.size})", style = MaterialTheme.typography.labelLarge, color = if (showStickersGallery) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(progress = { xpProgress }, modifier = Modifier.fillMaxWidth().height(7.dp))
        }

        VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
            if (!showStickersGallery) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(milestones, key = { it.def.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (item.isUnlocked) c.primary.copy(alpha = 0.14f) else c.surfaceElevated,
                            border = BorderStroke(1.dp, if (item.isUnlocked) c.primary else c.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.def.titleAr, style = MaterialTheme.typography.titleSmall, color = c.foreground)
                                    Text(
                                        text = if (item.isUnlocked) "مكتمل" else "${item.currentValue} / ${item.def.targetValue}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isUnlocked) c.success else c.muted,
                                    )
                                }
                                Text(item.def.subtitleAr, style = MaterialTheme.typography.bodySmall, color = c.muted)
                                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth().height(6.dp))
                            }
                        }
                    }
                }
            } else {
                val filteredStickers = remember(rarityFilter) {
                    if (rarityFilter == null) MORIYUMI_STICKERS_POOL
                    else MORIYUMI_STICKERS_POOL.filter { it.rarity == rarityFilter }
                }
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (rarityFilter == null) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (rarityFilter == null) c.primary else c.border),
                            modifier = Modifier.clickable { rarityFilter = null },
                        ) {
                            Text("الكل (${MORIYUMI_STICKERS_POOL.size})", style = MaterialTheme.typography.labelMedium, color = if (rarityFilter == null) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                        StickerRarity.entries.forEach { rarity ->
                            val rColor = parseHexColor(rarity.colorHex, c.primary)
                            val active = rarityFilter == rarity
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) rColor.copy(alpha = 0.22f) else c.surface,
                                border = BorderStroke(1.dp, if (active) rColor else c.border),
                                modifier = Modifier.clickable { rarityFilter = rarity },
                            ) {
                                Text(rarity.labelAr, style = MaterialTheme.typography.labelMedium, color = if (active) rColor else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                filteredStickers.forEach { sticker ->
                                    val unlocked = sticker.id in unlockedStickers
                                    val accent = parseHexColor(sticker.rarity.colorHex, c.primary)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (unlocked) accent.copy(alpha = 0.16f) else c.surfaceElevated.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, if (unlocked) accent else c.border),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = sticker.badgeCode,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (unlocked) accent else c.muted,
                                                )
                                                Text(
                                                    text = sticker.rarity.labelAr,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = accent.copy(alpha = if (unlocked) 0.95f else 0.45f),
                                                )
                                            }
                                            Text(
                                                text = sticker.nameAr,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (unlocked) c.foreground else c.muted,
                                            )
                                            Text(
                                                text = "${sticker.collection.labelAr} · ${if (unlocked) "مفتوح (+${sticker.rarity.xpBonus} XP)" else "مقفل"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (unlocked) c.success else c.muted.copy(alpha = 0.7f),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
