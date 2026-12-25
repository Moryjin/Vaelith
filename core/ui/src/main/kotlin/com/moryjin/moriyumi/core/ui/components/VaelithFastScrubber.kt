package com.moryjin.moriyumi.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure math helpers for VaelithFastScrubber so scroll fraction mapping and
 * heading lookup remain deterministic and unit-testable.
 */
object VaelithFastScrubberMath {
    private const val MIN_SCROLL_VELOCITY_FOR_BOOST = 900f
    private const val MAX_FLING_VELOCITY_PX = 18_500f

    fun fractionFromScroll(value: Int, maxValue: Int): Float {
        if (maxValue <= 0) return 0f
        return (value.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
    }

    fun targetOffsetForFraction(fraction: Float, maxValue: Int): Int {
        if (maxValue <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * maxValue.toFloat()).roundToInt().coerceIn(0, maxValue)
    }

    fun fractionFromLazy(
        firstVisibleIndex: Int,
        visibleItemCount: Int,
        totalItemCount: Int,
    ): Float {
        val maxFirst = (totalItemCount - visibleItemCount).coerceAtLeast(0)
        if (maxFirst <= 0) return 0f
        return (firstVisibleIndex.toFloat() / maxFirst.toFloat()).coerceIn(0f, 1f)
    }

    fun targetLazyIndexForFraction(
        fraction: Float,
        visibleItemCount: Int,
        totalItemCount: Int,
    ): Int {
        if (totalItemCount <= 1) return 0
        val maxFirst = (totalItemCount - visibleItemCount.coerceAtLeast(1)).coerceAtLeast(0)
        val effectiveMax = if (maxFirst > 0) maxFirst else (totalItemCount - 1)
        return (fraction.coerceIn(0f, 1f) * effectiveMax.toFloat()).roundToInt().coerceIn(0, totalItemCount - 1)
    }

    fun fractionFromTouchY(
        touchY: Float,
        trackHeightPx: Float,
        thumbHeightPx: Float,
    ): Float {
        val travel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
        return ((touchY - thumbHeightPx / 2f) / travel).coerceIn(0f, 1f)
    }

    fun boostFastFlingVelocity(
        initialVelocity: Float,
        velocityMultiplier: Float = 1.38f,
    ): Float {
        if (abs(initialVelocity) <= MIN_SCROLL_VELOCITY_FOR_BOOST) return initialVelocity
        return (initialVelocity * velocityMultiplier).coerceIn(-MAX_FLING_VELOCITY_PX, MAX_FLING_VELOCITY_PX)
    }

    fun formatPercentWithContext(fraction: Float, contextTitle: String?): String {
        val pct = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()
        val clean = contextTitle?.trim().orEmpty()
        return if (clean.isNotEmpty()) "$pct% · $clean" else "$pct%"
    }

    fun formatItemCounter(fraction: Float, totalCount: Int): String? {
        if (totalCount <= 1) return null
        val index = (fraction.coerceIn(0f, 1f) * (totalCount - 1).toFloat()).roundToInt().coerceIn(0, totalCount - 1)
        return "${index + 1} / $totalCount"
    }

    fun findNearestLineHeading(
        fraction: Float,
        totalLines: Int,
        headingsByLine: List<Pair<Int, String>>,
    ): String? {
        if (headingsByLine.isEmpty()) return null
        val maxLine = (totalLines - 1).coerceAtLeast(1)
        val targetLine = (fraction.coerceIn(0f, 1f) * maxLine.toFloat()).roundToInt()
        return headingsByLine.lastOrNull { it.first <= targetLine }?.second
            ?: headingsByLine.firstOrNull()?.second
    }
}

/**
 * Responsive fling behavior that keeps slow precision scrolls untouched
 * while letting fast flicks glide further across long notes and note lists.
 */
@Composable
fun rememberVaelithSmoothFlingBehavior(
    velocityMultiplier: Float = 1.38f,
): FlingBehavior {
    val base = ScrollableDefaults.flingBehavior()
    return remember(base, velocityMultiplier) {
        object : FlingBehavior {
            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val boosted = VaelithFastScrubberMath.boostFastFlingVelocity(initialVelocity, velocityMultiplier)
                return with(base) { performFling(boosted) }
            }
        }
    }
}

/**
 * Auto-hiding translucent side fast-scrubber for Compose [ScrollState].
 */
@Composable
fun VaelithScrollStateFastScrubber(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
    bubbleLabelProvider: (Float) -> String? = { VaelithFastScrubberMath.formatPercentWithContext(it, null) },
) {
    val scope = rememberCoroutineScope()
    var scrubJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val isScrollable by remember(scrollState) {
        derivedStateOf { scrollState.maxValue > 64 }
    }
    val fraction by remember(scrollState) {
        derivedStateOf { VaelithFastScrubberMath.fractionFromScroll(scrollState.value, scrollState.maxValue) }
    }
    VaelithFastScrubberOverlay(
        fraction = fraction,
        isScrollable = isScrollable,
        isScrolling = scrollState.isScrollInProgress,
        scrollActivityKey = scrollState.value,
        onScrubToFraction = { targetFraction ->
            val targetPx = VaelithFastScrubberMath.targetOffsetForFraction(targetFraction, scrollState.maxValue)
            scrubJob?.cancel()
            scrubJob = scope.launch { scrollState.scrollTo(targetPx) }
        },
        bubbleLabelProvider = bubbleLabelProvider,
        modifier = modifier,
    )
}

/**
 * Auto-hiding translucent side fast-scrubber for [LazyListState].
 */
@Composable
fun VaelithLazyListFastScrubber(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    bubbleLabelProvider: (Float) -> String? = { VaelithFastScrubberMath.formatPercentWithContext(it, null) },
) {
    val scope = rememberCoroutineScope()
    var scrubJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val isScrollable by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && (listState.canScrollForward || listState.canScrollBackward)
        }
    }
    val fraction by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val firstVis = info.visibleItemsInfo.firstOrNull()
            val itemFraction = if (firstVis != null && firstVis.size > 0) {
                (listState.firstVisibleItemScrollOffset.toFloat() / firstVis.size.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val maxFirst = (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)
            if (maxFirst > 0) {
                ((listState.firstVisibleItemIndex.toFloat() + itemFraction) / maxFirst.toFloat()).coerceIn(0f, 1f)
            } else if (listState.canScrollForward || listState.canScrollBackward) {
                itemFraction
            } else 0f
        }
    }
    val activityKey by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex * 31 + (listState.firstVisibleItemScrollOffset / 16) }
    }
    VaelithFastScrubberOverlay(
        fraction = fraction,
        isScrollable = isScrollable,
        isScrolling = listState.isScrollInProgress,
        scrollActivityKey = activityKey,
        onScrubToFraction = { targetFraction ->
            val info = listState.layoutInfo
            val targetIdx = VaelithFastScrubberMath.targetLazyIndexForFraction(
                fraction = targetFraction,
                visibleItemCount = info.visibleItemsInfo.size,
                totalItemCount = info.totalItemsCount,
            )
            scrubJob?.cancel()
            scrubJob = scope.launch { listState.scrollToItem(targetIdx) }
        },
        bubbleLabelProvider = bubbleLabelProvider,
        modifier = modifier,
    )
}

/**
 * Auto-hiding translucent side fast-scrubber for [LazyGridState].
 */
@Composable
fun VaelithLazyGridFastScrubber(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
    bubbleLabelProvider: (Float) -> String? = { VaelithFastScrubberMath.formatPercentWithContext(it, null) },
) {
    val scope = rememberCoroutineScope()
    var scrubJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val isScrollable by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            info.totalItemsCount > 0 && (gridState.canScrollForward || gridState.canScrollBackward)
        }
    }
    val fraction by remember(gridState) {
        derivedStateOf {
            val info = gridState.layoutInfo
            VaelithFastScrubberMath.fractionFromLazy(
                firstVisibleIndex = gridState.firstVisibleItemIndex,
                visibleItemCount = info.visibleItemsInfo.size,
                totalItemCount = info.totalItemsCount,
            )
        }
    }
    val activityKey by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex * 31 + (gridState.firstVisibleItemScrollOffset / 16) }
    }
    VaelithFastScrubberOverlay(
        fraction = fraction,
        isScrollable = isScrollable,
        isScrolling = gridState.isScrollInProgress,
        scrollActivityKey = activityKey,
        onScrubToFraction = { targetFraction ->
            val info = gridState.layoutInfo
            val targetIdx = VaelithFastScrubberMath.targetLazyIndexForFraction(
                fraction = targetFraction,
                visibleItemCount = info.visibleItemsInfo.size,
                totalItemCount = info.totalItemsCount,
            )
            scrubJob?.cancel()
            scrubJob = scope.launch { gridState.scrollToItem(targetIdx) }
        },
        bubbleLabelProvider = bubbleLabelProvider,
        modifier = modifier,
    )
}

/**
 * Auto-hiding translucent side fast-scrubber for [LazyStaggeredGridState].
 */
@Composable
fun VaelithLazyStaggeredGridFastScrubber(
    staggeredState: LazyStaggeredGridState,
    modifier: Modifier = Modifier,
    bubbleLabelProvider: (Float) -> String? = { VaelithFastScrubberMath.formatPercentWithContext(it, null) },
) {
    val scope = rememberCoroutineScope()
    val isScrollable by remember(staggeredState) {
        derivedStateOf {
            val info = staggeredState.layoutInfo
            info.totalItemsCount > 0 && (staggeredState.canScrollForward || staggeredState.canScrollBackward)
        }
    }
    val fraction by remember(staggeredState) {
        derivedStateOf {
            val info = staggeredState.layoutInfo
            VaelithFastScrubberMath.fractionFromLazy(
                firstVisibleIndex = staggeredState.firstVisibleItemIndex,
                visibleItemCount = info.visibleItemsInfo.size,
                totalItemCount = info.totalItemsCount,
            )
        }
    }
    val activityKey by remember(staggeredState) {
        derivedStateOf { staggeredState.firstVisibleItemIndex * 31 + (staggeredState.firstVisibleItemScrollOffset / 16) }
    }
    VaelithFastScrubberOverlay(
        fraction = fraction,
        isScrollable = isScrollable,
        isScrolling = staggeredState.isScrollInProgress,
        scrollActivityKey = activityKey,
        onScrubToFraction = { targetFraction ->
            val info = staggeredState.layoutInfo
            val targetIdx = VaelithFastScrubberMath.targetLazyIndexForFraction(
                fraction = targetFraction,
                visibleItemCount = info.visibleItemsInfo.size,
                totalItemCount = info.totalItemsCount,
            )
            scope.launch { staggeredState.scrollToItem(targetIdx) }
        },
        bubbleLabelProvider = bubbleLabelProvider,
        modifier = modifier,
    )
}

/**
 * Core auto-hiding translucent fast-scrubber overlay.
 *
 * Stays completely invisible (alpha = 0, zero touch interception) while idle,
 * fades in smoothly as soon as the user scrolls up or down, auto-hides after
 * 1.25s of inactivity, and allows instant 0%..100% thumb scrubbing with a
 * contextual floating bubble and subtle haptic ticks.
 */
@Composable
fun VaelithFastScrubberOverlay(
    fraction: Float,
    isScrollable: Boolean,
    isScrolling: Boolean,
    scrollActivityKey: Int,
    onScrubToFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bubbleLabelProvider: (Float) -> String? = { VaelithFastScrubberMath.formatPercentWithContext(it, null) },
) {
    if (!isScrollable) return

    val c = MoriyumiTheme.colors
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val latestOnScrub by rememberUpdatedState(onScrubToFraction)

    var isVisible by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var lastSeenActivityKey by remember { mutableIntStateOf(scrollActivityKey) }
    var lastHapticBucket by remember { mutableIntStateOf(-1) }

    LaunchedEffect(isScrolling, isDragging, scrollActivityKey) {
        val activityChanged = scrollActivityKey != lastSeenActivityKey
        if (activityChanged) {
            lastSeenActivityKey = scrollActivityKey
        }
        if (isScrolling || isDragging) {
            isVisible = true
        } else if (activityChanged || isVisible) {
            isVisible = true
            delay(1_250L)
            isVisible = false
        }
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = when {
            isDragging -> 1f
            isVisible -> 1f
            else -> 0f
        },
        animationSpec = tween(durationMillis = if (isVisible || isDragging) 120 else 360),
        label = "scrubberAlpha",
    )

    val thumbWidth by animateDpAsState(
        targetValue = if (isDragging) 7.dp else 4.5.dp,
        animationSpec = tween(140),
        label = "scrubberWidth",
    )
    val thumbHeight by animateDpAsState(
        targetValue = if (isDragging) 58.dp else 44.dp,
        animationSpec = tween(140),
        label = "scrubberHeight",
    )

    val displayFraction = if (isDragging) dragFraction else fraction.coerceIn(0f, 1f)

    if (overlayAlpha <= 0.01f && !isDragging && !isVisible) return

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .alpha(overlayAlpha),
        contentAlignment = Alignment.TopEnd,
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val thumbHeightPx = with(density) { thumbHeight.toPx() }
        val latestTrackHeightPx by rememberUpdatedState(trackHeightPx)
        val latestThumbHeightPx by rememberUpdatedState(thumbHeightPx)
        val maxTravelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val safeFraction = if (displayFraction.isFinite()) displayFraction.coerceIn(0f, 1f) else 0f
        val thumbOffsetY = (safeFraction * maxTravelPx).roundToInt()

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(28.dp)
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            val f = VaelithFastScrubberMath.fractionFromTouchY(
                                touchY = startOffset.y,
                                trackHeightPx = latestTrackHeightPx,
                                thumbHeightPx = latestThumbHeightPx,
                            )
                            val safeF = if (f.isFinite()) f.coerceIn(0f, 1f) else 0f
                            dragFraction = safeF
                            lastHapticBucket = (safeF * 10f).roundToInt()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnScrub(safeF)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val f = VaelithFastScrubberMath.fractionFromTouchY(
                                touchY = change.position.y,
                                trackHeightPx = latestTrackHeightPx,
                                thumbHeightPx = latestThumbHeightPx,
                            )
                            val safeF = if (f.isFinite()) f.coerceIn(0f, 1f) else 0f
                            dragFraction = safeF
                            val bucket = (safeF * 10f).roundToInt()
                            if (bucket != lastHapticBucket) {
                                lastHapticBucket = bucket
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestOnScrub(safeF)
                        },
                        onDragEnd = {
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                    )
                },
            contentAlignment = Alignment.TopEnd,
        ) {
            if (isDragging) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(end = 3.dp)
                        .width(2.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.primary.copy(alpha = 0.16f)),
                )
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = thumbOffsetY) }
                    .padding(end = 1.dp)
                    .width(thumbWidth)
                    .height(thumbHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isDragging) c.primary.copy(alpha = 0.90f)
                        else c.primary.copy(alpha = 0.42f),
                    ),
            )
        }

        val bubbleLabel = if (isDragging) bubbleLabelProvider(displayFraction) else null
        AnimatedVisibility(
            visible = isDragging && !bubbleLabel.isNullOrBlank(),
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = 0, y = (thumbOffsetY - 4).coerceAtLeast(0)) }
                .padding(end = 34.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = c.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
                shadowElevation = 6.dp,
            ) {
                Text(
                    text = bubbleLabel.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = c.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 196.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
