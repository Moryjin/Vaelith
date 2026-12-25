package com.moryjin.moriyumi.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.VaelithPrimitives

/**
 * VÆLITH 1.2 «NEON» — Official Cutout-Aware Interactive Notch Capsule (`W1.3`).
 *
 * Reads real `WindowInsets.displayCutout.union(WindowInsets.statusBars)` so interactive
 * tap targets always sit cleanly below the physical camera cutout dead-zone in portrait
 * and landscape (never hardcoded `dp` offsets).
 *
 * Unifies live Soundscape Mixer playback, Focus Timer countdown, and calm status pulses
 * into one quiet capsule instead of scattered banners.
 */
data class VaelithCapsuleState(
    val title: String,
    val subtitle: String = "",
    val isSoundscapeActive: Boolean = false,
    val isTimerActive: Boolean = false,
    val canStop: Boolean = false,
)

@Composable
fun VaelithDynamicCapsule(
    state: VaelithCapsuleState?,
    enabled: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    onStopAction: () -> Unit = {},
    onStopTimerAction: () -> Unit = {},
    onOpenHub: () -> Unit = {},
    onOpenFocusHub: () -> Unit = {},
) {
    var expanded by remember(state != null) { mutableStateOf(false) }
    val c = MoriyumiTheme.colors

    AnimatedVisibility(
        visible = enabled && state != null,
        enter = if (reduceMotion) fadeIn() else fadeIn() + scaleIn(initialScale = 0.90f),
        exit = if (reduceMotion) fadeOut() else fadeOut() + scaleOut(targetScale = 0.90f),
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.statusBars))
            .padding(top = 4.dp, start = 20.dp, end = 20.dp),
    ) {
        val current = state ?: return@AnimatedVisibility
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(if (expanded) 22.dp else 999.dp),
                color = VaelithPrimitives.Obsidian950.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, VaelithPrimitives.Violet300.copy(alpha = 0.55f)),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .clip(RoundedCornerShape(if (expanded) 22.dp else 999.dp))
                    .clickable { expanded = !expanded }
                    .then(
                        if (reduceMotion) Modifier
                        else Modifier.animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ),
                    ),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = if (expanded) 12.dp else 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (current.isSoundscapeActive) Icons.Rounded.GraphicEq else Icons.Rounded.Timer,
                            contentDescription = null,
                            tint = VaelithPrimitives.Violet300,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = VaelithPrimitives.Ivory100,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (current.subtitle.isNotBlank()) {
                            Text(
                                text = current.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = VaelithPrimitives.Violet300,
                                maxLines = 1,
                            )
                        }
                        if (current.canStop) {
                            IconButton(
                                onClick = {
                                    expanded = false
                                    onStopAction()
                                },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = if (current.isSoundscapeActive) tr("إيقاف الصوت") else tr("إيقاف جلسة التركيز"),
                                    tint = VaelithPrimitives.Platinum200,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    if (expanded) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = VaelithPrimitives.Violet300.copy(alpha = 0.20f),
                                border = BorderStroke(1.dp, VaelithPrimitives.Violet300.copy(alpha = 0.48f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        expanded = false
                                        onOpenHub()
                                    },
                            ) {
                                Text(
                                    text = if (current.isSoundscapeActive) tr("فتح خلاط الأصوات") else tr("فتح جلسة التركيز"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = VaelithPrimitives.Ivory100,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                            if (current.isSoundscapeActive && current.isTimerActive) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = VaelithPrimitives.Violet300.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, VaelithPrimitives.Violet300.copy(alpha = 0.40f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            expanded = false
                                            onOpenFocusHub()
                                        },
                                ) {
                                    Text(
                                        text = tr("فتح جلسة التركيز"),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = VaelithPrimitives.Ivory100,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        expanded = false
                                        onStopTimerAction()
                                    },
                                    modifier = Modifier.size(26.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = tr("إيقاف جلسة التركيز"),
                                        tint = VaelithPrimitives.Violet300,
                                        modifier = Modifier.size(16.dp),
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
