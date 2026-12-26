package com.moryjin.moriyumi.core.ui.components

import com.moryjin.moriyumi.core.model.tr

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Moriyumi v3.0 Flagship Motion & Choreography System ("MoriyumiChoreography").
 * Physics-driven springs, rolling odometers, staggered reveals, tactile swipe gestures,
 * and ambient breathing aura — all respecting Reduce Motion accessibility.
 */
object MoriyumiMotion {
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val NavCurve = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    fun <T> snappySpring() = spring<T>(dampingRatio = 0.78f, stiffness = 460f)
    fun <T> bouncyPillSpring() = spring<T>(dampingRatio = 0.72f, stiffness = 420f)
    fun <T> heroSpring() = spring<T>(dampingRatio = 0.84f, stiffness = 380f)
    fun <T> drawerSpring() = spring<T>(dampingRatio = 0.88f, stiffness = 340f)
}

fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) pressedScale else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 550f),
        label = "tactileScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Gentle staggered fade + vertical lift reveal for cards and workspace sections.
 */
@Composable
fun StaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    // H2: Only animate the initial above-the-fold cards; never allocate Animatable/LaunchedEffect/graphicsLayer while flinging!
    if (reduceMotion || index >= 6) {
        Box(modifier = modifier) { content() }
        return
    }
    val progress = remember(index) { Animatable(0f) }
    LaunchedEffect(index) {
        delay(index * 28L)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
        )
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 20f
        },
    ) {
        content()
    }
}

/**
 * Mechanical-style rolling vertical digit odometer for word count, links, and streak counters.
 */
@Composable
fun RollingOdometerText(
    value: Int,
    suffix: String = "",
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MoriyumiTheme.colors.foreground,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            } else if (targetState >= initialState) {
                (slideInVertically(tween(220, easing = MoriyumiMotion.EaseOut)) { it / 2 } + fadeIn(tween(220)))
                    .togetherWith(slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(180)))
            } else {
                (slideInVertically(tween(220, easing = MoriyumiMotion.EaseOut)) { -it / 2 } + fadeIn(tween(220)))
                    .togetherWith(slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(180)))
            }
        },
        modifier = modifier,
        label = "odometer",
    ) { count ->
        Text(
            text = if (suffix.isBlank()) "$count" else "$count $suffix",
            style = style,
            color = color,
            maxLines = 1,
        )
    }
}

/**
 * Smoothly rotating RTL chevron for Obsidian folder trees & collapsible sections.
 */
@Composable
fun AnimatedFolderChevron(
    expanded: Boolean,
    tint: Color = MoriyumiTheme.colors.muted,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    val angle by animateFloatAsState(
        targetValue = if (expanded) -90f else 0f,
        animationSpec = if (reduceMotion) tween(0) else MoriyumiMotion.snappySpring(),
        label = "chevronRotation",
    )
    Icon(
        imageVector = Icons.Rounded.ChevronLeft,
        contentDescription = null,
        tint = tint,
        modifier = modifier
            .size(18.dp)
            .graphicsLayer { rotationZ = angle },
    )
}

/**
 * Tactile horizontal swipeable wrapper for note cards:
 * swipe right -> toggle pin, swipe left -> move to trash/archive, with haptic threshold click & spring return.
 */
@Composable
fun SwipeableNoteActionRow(
    isPinned: Boolean,
    onSwipePin: () -> Unit,
    onSwipeTrash: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val maxOffsetPx = with(density) { 112.dp.toPx() }
    val triggerPx = with(density) { 74.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp)),
    ) {
        val fraction = (abs(offsetX.value) / triggerPx).coerceIn(0f, 1f)
        if (abs(offsetX.value) > 4f) {
            val isPinAction = offsetX.value > 0f
            val bgColor = if (isPinAction) c.primary.copy(alpha = 0.16f + fraction * 0.18f) else c.error.copy(alpha = 0.14f + fraction * 0.18f)
            val tint = if (isPinAction) c.primary else c.error
            Row(
                modifier = Modifier
                    .matchParentSize()
                    .background(bgColor, RoundedCornerShape(22.dp))
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isPinAction) Arrangement.Start else Arrangement.End,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.graphicsLayer {
                        val s = 0.85f + fraction * 0.2f
                        scaleX = s
                        scaleY = s
                        alpha = fraction.coerceAtLeast(0.35f)
                    },
                ) {
                    Icon(
                        imageVector = if (isPinAction) Icons.Rounded.PushPin else Icons.Rounded.Archive,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = if (isPinAction) {
                            if (isPinned) tr("إلغاء التثبيت") else tr("تثبيت")
                        } else {
                            tr("نقل للسلة")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = tint,
                    )
                }
            }
        }

        val isRtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .draggable(
                    orientation = Orientation.Horizontal,
                    reverseDirection = isRtl,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            val next = (offsetX.value + delta).coerceIn(-maxOffsetPx, maxOffsetPx)
                            val nowCrossed = abs(next) >= triggerPx
                            if (nowCrossed && !crossedThreshold) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            crossedThreshold = nowCrossed
                            offsetX.snapTo(next)
                        }
                    },
                    onDragStopped = {
                        scope.launch {
                            val finalOffset = offsetX.value
                            if (finalOffset >= triggerPx) {
                                onSwipePin()
                            } else if (finalOffset <= -triggerPx) {
                                onSwipeTrash()
                            }
                            crossedThreshold = false
                            offsetX.animateTo(0f, animationSpec = MoriyumiMotion.snappySpring())
                        }
                    },
                ),
        ) {
            content()
        }
    }
}

/**
 * Subtle animated breathing radial aura for the Knowledge Graph and Obsidian Hero headers.
 */
@Composable
fun AtelierAmbientOrbBackdrop(
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val pulseState = if (reduceMotion) {
        null
    } else {
        val infinite = rememberInfiniteTransition(label = "ambientOrb")
        infinite.animateFloat(
            initialValue = 0.82f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5400, easing = MoriyumiMotion.EaseOut),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "orbPulse",
        )
    }

    // H3 + EXTRA-01: Cache radial gradient shaders via drawWithCache and read pulseState ONLY in graphicsLayer (draw phase!)
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = pulseState?.value ?: 0.92f
            }
            .drawWithCache {
                val r1 = (size.minDimension * 0.52f).coerceAtLeast(1f)
                val r2 = (size.minDimension * 0.44f).coerceAtLeast(1f)
                val c1 = Offset(size.width * 0.82f, size.height * 0.16f)
                val c2 = Offset(size.width * 0.18f, size.height * 0.78f)
                val b1 = Brush.radialGradient(
                    colors = listOf(c.primary.copy(alpha = 0.11f), Color.Transparent),
                    center = c1,
                    radius = r1,
                )
                val b2 = Brush.radialGradient(
                    colors = listOf(c.secondary.copy(alpha = 0.09f), Color.Transparent),
                    center = c2,
                    radius = r2,
                )
                onDrawBehind {
                    drawCircle(brush = b1, radius = r1, center = c1)
                    drawCircle(brush = b2, radius = r2, center = c2)
                }
            },
    )
}
