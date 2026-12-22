package com.moryjin.moriyumi.ui.screens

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.AmbientSoundKind
import com.moryjin.moriyumi.core.data.SoundscapeLayer
import com.moryjin.moriyumi.core.data.VaelithSoundscapeMixer
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf
import com.moryjin.moriyumi.core.ui.components.VaelithHaptics
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.media.AmbientSoundPreset
import java.util.Locale

/**
 * VÆLITH 1.2 «NEON» — Dedicated Standalone Soundscape Hub (`W1.6`).
 *
 * Independent from note properties: supports all 13 offline focus soundscapes (including
 * Vintage AC, Ceiling Fan, Night Train, Quiet Typewriter & Upgraded Fireplace), simultaneous
 * 3-track mixing with per-layer sliders, curated mood combos, and a sleep fade-out timer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SoundscapeHubSheet(
    vm: MoriyumiViewModel,
    onDismiss: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val view = LocalView.current
    val settings by vm.settings.collectAsState()
    val hapticsPreset = settings.resolvedHapticsPreset
    val activeLayers by vm.ambientSounds.activeMixLayers.collectAsState()
    val sleepRemSec by vm.ambientSounds.sleepRemainingSec.collectAsState()

    var masterVolume by remember { mutableFloatStateOf(0.86f) }
    var selectedSleepMin by remember {
        mutableStateOf<Int?>(null)
    }

    // Keep selectedSleepMin synced when the sleep timer naturally finishes or stops externally
    LaunchedEffect(sleepRemSec) {
        if (sleepRemSec == null) {
            selectedSleepMin = null
        } else if (selectedSleepMin == null) {
            val mins = ((sleepRemSec ?: 0) + 59) / 60
            selectedSleepMin = listOf(15, 30, 60).firstOrNull { mins in (it - 2)..it }
        }
    }

    fun applyMix(nextLayers: List<SoundscapeLayer>, sleepMin: Int? = selectedSleepMin) {
        if (nextLayers.isEmpty()) {
            selectedSleepMin = null
            vm.ambientSounds.stop()
        } else {
            vm.setAmbientMixLayers(
                layers = nextLayers,
                masterVolume = masterVolume,
                sleepTimerMinutes = sleepMin,
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheetSurface,
        scrimColor = c.sheetScrim,
        contentColor = c.foreground,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = c.primary)
                    Column {
                        Text(
                            text = tr("أصوات التركيز"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.foreground,
                        )
                        Text(
                            text = if (sleepRemSec != null) {
                                val sec = sleepRemSec ?: 0
                                trf("يتوقّف بعد %1\$s", String.format(Locale.US, "%02d:%02d", sec / 60, sec % 60))
                            } else {
                                tr("امزج حتى 3 أصوات هادئة معاً · بدون إنترنت")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.muted,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (activeLayers.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                VaelithHaptics.tick(view, hapticsPreset)
                                selectedSleepMin = null
                                vm.ambientSounds.stop()
                            },
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = tr("إيقاف"), tint = c.error)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                    }
                }
            }

            // Curated 1-tap Mood Combos
            Text(
                text = tr("أجواء جاهزة"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = c.muted,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val combos = listOf(
                    tr("❄️ كتابة ليلية") to listOf(
                        SoundscapeLayer(AmbientSoundKind.VINTAGE_AC, 0.78f),
                        SoundscapeLayer(AmbientSoundKind.SOFT_RAIN, 0.48f),
                    ),
                    tr("🔥 دفء ومطر") to listOf(
                        SoundscapeLayer(AmbientSoundKind.FIREPLACE, 0.72f),
                        SoundscapeLayer(AmbientSoundKind.SOFT_RAIN, 0.52f),
                    ),
                    tr("🚆 قطار ليلي") to listOf(
                        SoundscapeLayer(AmbientSoundKind.NIGHT_TRAIN, 0.76f),
                        SoundscapeLayer(AmbientSoundKind.NIGHT_WIND, 0.36f),
                    ),
                )
                combos.forEach { (title, layers) ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.40f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                VaelithHaptics.confirm(view, hapticsPreset)
                                applyMix(layers)
                            },
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = c.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // All 13 Offline Soundscapes (tap to toggle into 3-track mixer)
            Text(
                text = tr("الأصوات"),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = c.muted,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AmbientSoundPreset.entries.filter { it != AmbientSoundPreset.OFF }.forEach { preset ->
                    val isSelected = activeLayers.any { it.kind == preset.kind }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) c.primary.copy(alpha = 0.22f) else c.background.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (isSelected) c.primary else c.border),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                VaelithHaptics.tick(view, hapticsPreset)
                                val next = activeLayers.toMutableList()
                                val idx = next.indexOfFirst { it.kind == preset.kind }
                                if (idx >= 0) {
                                    next.removeAt(idx)
                                } else {
                                    if (next.size >= VaelithSoundscapeMixer.MAX_LAYERS) next.removeAt(0)
                                    next.add(SoundscapeLayer(preset.kind, 0.72f))
                                }
                                applyMix(next)
                            },
                    ) {
                        Text(
                            text = "${preset.emoji} ${tr(preset.labelAr)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) c.foreground else c.muted,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            // Active Per-Track Sliders
            if (activeLayers.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.background.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, c.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        activeLayers.forEach { layer ->
                            val preset = AmbientSoundPreset.entries.firstOrNull { it.kind == layer.kind }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "${preset?.emoji.orEmpty()} ${tr(preset?.labelAr ?: layer.kind.name)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.foreground,
                                )
                                Text(
                                    text = "${(layer.volume * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.primary,
                                )
                            }
                            Slider(
                                value = layer.volume,
                                onValueChange = { v ->
                                    val updated = activeLayers.map {
                                        if (it.kind == layer.kind) it.copy(volume = v.coerceIn(0.05f, 1f)) else it
                                    }
                                    vm.ambientSounds.updateLayerVolumes(updated)
                                },
                                valueRange = 0.05f..1f,
                                colors = SliderDefaults.colors(thumbColor = c.primary, activeTrackColor = c.primary),
                            )
                        }

                        // Sleep Fade-Out Timer Pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Nightlight, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                            listOf(
                                null to tr("مستمر"),
                                15 to tr("15 د"),
                                30 to tr("30 د"),
                                60 to tr("60 د"),
                            ).forEach { (minsVal, lbl) ->
                                val active = selectedSleepMin == minsVal
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (active) c.secondary.copy(alpha = 0.22f) else c.surface,
                                    border = BorderStroke(1.dp, if (active) c.secondary else c.border),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .clickable {
                                            VaelithHaptics.tick(view, hapticsPreset)
                                            selectedSleepMin = minsVal
                                            applyMix(activeLayers, sleepMin = minsVal)
                                        },
                                ) {
                                    Text(
                                        text = lbl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) c.foreground else c.muted,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
