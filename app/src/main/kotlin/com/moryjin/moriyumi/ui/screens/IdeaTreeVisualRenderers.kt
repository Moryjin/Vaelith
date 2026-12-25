package com.moryjin.moriyumi.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.IntentInputValidator
import com.moryjin.moriyumi.core.data.ImageSafetyValidator
import com.moryjin.moriyumi.core.model.IdeaTreeBranchNode
import com.moryjin.moriyumi.core.model.IdeaTreeStage
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Computed screen layout for a tree node across RPG Skill Tree, Organic Tree,
 * Pie/Sunburst, Inverted Pyramid, and 3D Sphere renderers.
 */
data class RenderedTreeNodeHit(
    val node: IdeaTreeBranchNode,
    val center: Offset,
    val radius: Float,
    val accentColor: Color,
    val depthZ: Float = 1f,
)

private val TREE_NODE_PALETTE: List<Color> = listOf(
    Color(0xFF56E3FF),
    Color(0xFFF6C863),
    Color(0xFF4ADE80),
    Color(0xFFB388FF),
    Color(0xFFFF7AA2),
    Color(0xFF60A5FA),
    Color(0xFF2DD4BF),
    Color(0xFFFBBF24),
)

private fun cubicBezierPoint(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val u = 1f - t
    val tt = t * t
    val uu = u * u
    val uuu = uu * u
    val ttt = tt * t
    val x = uuu * p0.x + 3f * uu * t * p1.x + 3f * u * tt * p2.x + ttt * p3.x
    val y = uuu * p0.y + 3f * uu * t * p1.y + 3f * u * tt * p2.y + ttt * p3.y
    return Offset(x, y)
}

private fun cubicBezierTangent(p0: Offset, p1: Offset, p2: Offset, p3: Offset, t: Float): Offset {
    val u = 1f - t
    val dx = 3f * u * u * (p1.x - p0.x) + 6f * u * t * (p2.x - p1.x) + 3f * t * t * (p3.x - p2.x)
    val dy = 3f * u * u * (p1.y - p0.y) + 6f * u * t * (p2.y - p1.y) + 3f * t * t * (p3.y - p2.y)
    return Offset(dx, dy)
}

private fun regularPolygonPath(center: Offset, radius: Float, sides: Int, startAngleDeg: Float = -90f): Path {
    val path = Path()
    for (i in 0 until sides) {
        val rad = Math.toRadians((startAngleDeg + i * (360f / sides)).toDouble())
        val x = center.x + (cos(rad) * radius).toFloat()
        val y = center.y + (sin(rad) * radius).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun starPath(center: Offset, outerR: Float, innerR: Float, points: Int, rotationRad: Float = 0f): Path {
    val path = Path()
    val total = points * 2
    for (i in 0 until total) {
        val r = if (i % 2 == 0) outerR else innerR
        val ang = rotationRad + (-PI / 2.0) + (i * PI / points.toDouble())
        val x = center.x + (cos(ang) * r).toFloat()
        val y = center.y + (sin(ang) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/**
 * Safely decodes downsampled square thumbnails off the main thread for tree node image medallions,
 * enforcing URI safety confinement and pixel-bomb dimension caps.
 */
@Composable
fun rememberTreeNodeBitmaps(nodes: List<IdeaTreeBranchNode>): Map<String, ImageBitmap> {
    val context = LocalContext.current
    val cache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val uris = remember(nodes) { nodes.mapNotNull { n -> n.imageUri?.takeIf { it.isNotBlank() }?.let { n.noteId to it } } }

    LaunchedEffect(uris) {
        val activeKeys = uris.map { (noteId, uriStr) -> "$noteId|$uriStr" }.toSet()
        // Evict stale thumbnails no longer referenced by the current tree
        cache.keys.filter { it !in activeKeys }.forEach { cache.remove(it) }
        uris.take(48).forEach { (noteId, uriStr) ->
            val key = "$noteId|$uriStr"
            if (key !in cache) {
                val bmp = withContext(Dispatchers.IO) { decodeThumbnailSafe(context, uriStr, 180) }
                if (bmp != null) {
                    cache[key] = bmp.asImageBitmap()
                }
            }
        }
    }
    return cache
}

private fun decodeThumbnailSafe(context: Context, uriStr: String, targetPx: Int): Bitmap? = runCatching {
    val mediaDir = File(context.filesDir, "moriyumi_media")
    if (!IntentInputValidator.isSafeMediaSourceUri(uriStr, context.packageName, listOf(mediaDir))) {
        return null
    }
    fun openStream() = if (uriStr.startsWith("content://", ignoreCase = true)) {
        context.contentResolver.openInputStream(Uri.parse(uriStr))
    } else {
        File(uriStr).takeIf { it.exists() }?.inputStream()
    }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    openStream()?.use { BitmapFactory.decodeStream(it, null, opts) }
    val rawW = opts.outWidth
    val rawH = opts.outHeight
    if (ImageSafetyValidator.validateImageDimensions(rawW, rawH).isFailure) return null
    var sample = 1
    while ((rawW / sample) > targetPx * 2 || (rawH / sample) > targetPx * 2) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    val raw = openStream()?.use { BitmapFactory.decodeStream(it, null, decodeOpts) } ?: return null
    var cropped: Bitmap? = null
    return try {
        val side = min(raw.width, raw.height)
        val x0 = (raw.width - side) / 2
        val y0 = (raw.height - side) / 2
        cropped = Bitmap.createBitmap(raw, x0, y0, side, side)
        if (cropped !== raw && !raw.isRecycled) raw.recycle()
        val scaled = Bitmap.createScaledBitmap(cropped, targetPx, targetPx, true)
        if (scaled !== cropped && !cropped.isRecycled) cropped.recycle()
        scaled
    } catch (t: Throwable) {
        if (!raw.isRecycled) raw.recycle()
        if (cropped != null && !cropped.isRecycled) cropped.recycle()
        throw t
    }
}.getOrNull()

/**
 * Interactive Multi-Shape Idea & Skill Tree Studio Canvas:
 * - Celestial AAA RPG Skill Constellation, Botanical Living Tree, Pie/Sunburst, Inverted Pyramid, 3D Sphere
 * - Pinch-to-Zoom & Pan, Tap-to-Select, and Drag-to-Place custom coordinates
 * - Frosted glass pill nameplates, rarity mastery arcs, and photo medallions
 */
@Composable
fun InteractiveIdeaTreeCanvas(
    tree: IdeaTreeStatus,
    selectedNodeId: String?,
    isPlacementDragMode: Boolean,
    onSelectNode: (String) -> Unit,
    onDragCommitPosition: (noteId: String, normX: Float, normY: Float) -> Unit,
    modifier: Modifier = Modifier,
    allowSingleFingerPan: Boolean = true,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val bitmaps = rememberTreeNodeBitmaps(tree.nodes)
    val currentOnSelectNode by androidx.compose.runtime.rememberUpdatedState(onSelectNode)
    val currentOnDragCommitPosition by androidx.compose.runtime.rememberUpdatedState(onDragCommitPosition)

    val animGrowthState = animateFloatAsState(
        targetValue = tree.overallProgress.coerceAtLeast(0.16f),
        animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = 200f),
        label = "v6TreeGrowth",
    )
    val swayState = if (reduceMotion || tree.visualStyle != IdeaTreeVisualStyle.ORGANIC_TREE) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val infinite = rememberInfiniteTransition(label = "v6TreeAmbient")
        infinite.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(4400, easing = LinearEasing), RepeatMode.Reverse),
            label = "sway",
        )
    }
    val shimmerState = if (reduceMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val infinite = rememberInfiniteTransition(label = "v6TreeShimmer")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing), RepeatMode.Restart),
            label = "shimmer",
        )
    }

    var zoom by remember(tree.treeId, tree.visualStyle) { mutableFloatStateOf(1f) }
    var panOffset by remember(tree.treeId, tree.visualStyle) { mutableStateOf(Offset.Zero) }
    var sphereYaw by remember(tree.treeId) { mutableFloatStateOf(0.45f) }
    var spherePitch by remember(tree.treeId) { mutableFloatStateOf(-0.20f) }

    var draggingNodeId by remember { mutableStateOf<String?>(null) }
    var dragPreviewPos by remember { mutableStateOf<Offset?>(null) }
    val latestHitsRef = remember { AtomicReference<List<RenderedTreeNodeHit>>(emptyList()) }
    val canvasSizeRef = remember { AtomicReference(Size.Zero) }

    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    val backdropBrush = remember(tree.visualStyle, c.isDark) {
        when (tree.visualStyle) {
            IdeaTreeVisualStyle.SKILL_TREE_RPG -> Brush.radialGradient(
                colors = listOf(Color(0xFF151C3D), Color(0xFF0A0F24), Color(0xFF040712)),
            )
            IdeaTreeVisualStyle.ORGANIC_TREE -> Brush.verticalGradient(
                colors = listOf(Color(0xFF071126), Color(0xFF0C1D35), Color(0xFF102A2E)),
            )
            IdeaTreeVisualStyle.PIE_SUNBURST -> Brush.radialGradient(
                colors = listOf(Color(0xFF152442), Color(0xFF0A1123), Color(0xFF050914)),
            )
            IdeaTreeVisualStyle.INVERTED_PYRAMID -> Brush.verticalGradient(
                colors = listOf(Color(0xFF161A38), Color(0xFF0C1329), Color(0xFF060B18)),
            )
            IdeaTreeVisualStyle.SPHERE_3D -> Brush.radialGradient(
                colors = listOf(Color(0xFF102242), Color(0xFF070F21), Color(0xFF030710)),
            )
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(backdropBrush)
            .pointerInput(tree.treeId, tree.visualStyle, isPlacementDragMode) {
                detectTapGestures { tap ->
                    val hit = latestHitsRef.get()
                        .sortedByDescending { it.depthZ }
                        .firstOrNull { hypot(tap.x - it.center.x, tap.y - it.center.y) <= (it.radius + 22f) }
                    if (hit != null) {
                        currentOnSelectNode(hit.node.noteId)
                    }
                }
            }
            .pointerInput(tree.treeId, tree.visualStyle, isPlacementDragMode, allowSingleFingerPan) {
                if (isPlacementDragMode && tree.visualStyle != IdeaTreeVisualStyle.SPHERE_3D) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val hit = latestHitsRef.get().firstOrNull {
                                hypot(start.x - it.center.x, start.y - it.center.y) <= (it.radius + 28f)
                            }
                            if (hit != null) {
                                draggingNodeId = hit.node.noteId
                                dragPreviewPos = hit.center
                                currentOnSelectNode(hit.node.noteId)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (draggingNodeId != null) {
                                change.consume()
                                val sz = canvasSizeRef.get()
                                val prev = dragPreviewPos ?: change.position
                                dragPreviewPos = Offset(
                                    (prev.x + dragAmount.x).coerceIn(28f, (sz.width - 28f).coerceAtLeast(28f)),
                                    (prev.y + dragAmount.y).coerceIn(28f, (sz.height - 28f).coerceAtLeast(28f)),
                                )
                            }
                        },
                        onDragEnd = {
                            val id = draggingNodeId
                            val pos = dragPreviewPos
                            val sz = canvasSizeRef.get()
                            if (id != null && pos != null && sz.width > 1f && sz.height > 1f) {
                                val nx = ((pos.x - panOffset.x - sz.width / 2f) / zoom + sz.width / 2f) / sz.width
                                val ny = ((pos.y - panOffset.y - sz.height / 2f) / zoom + sz.height / 2f) / sz.height
                                currentOnDragCommitPosition(id, nx.coerceIn(0.06f, 0.94f), ny.coerceIn(0.08f, 0.92f))
                            }
                            draggingNodeId = null
                            dragPreviewPos = null
                        },
                        onDragCancel = {
                            draggingNodeId = null
                            dragPreviewPos = null
                        },
                    )
                } else if (allowSingleFingerPan && tree.visualStyle == IdeaTreeVisualStyle.SPHERE_3D) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        sphereYaw += pan.x * 0.0085f
                        spherePitch = (spherePitch + pan.y * 0.0065f).coerceIn(-1.25f, 1.25f)
                        zoom = (zoom * gestureZoom).coerceIn(0.75f, 2.2f)
                    }
                } else if (allowSingleFingerPan) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        val nextZoom = (zoom * gestureZoom).coerceIn(0.72f, 2.5f)
                        zoom = nextZoom
                        val sz = canvasSizeRef.get()
                        val maxPanX = sz.width * 0.48f * nextZoom
                        val maxPanY = sz.height * 0.48f * nextZoom
                        panOffset = Offset(
                            (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                            (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY),
                        )
                    }
                } else {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val gestureZoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                if (gestureZoom != 1f || pan != Offset.Zero) {
                                    if (tree.visualStyle == IdeaTreeVisualStyle.SPHERE_3D) {
                                        sphereYaw += pan.x * 0.0085f
                                        spherePitch = (spherePitch + pan.y * 0.0065f).coerceIn(-1.25f, 1.25f)
                                        zoom = (zoom * gestureZoom).coerceIn(0.75f, 2.2f)
                                    } else {
                                        val nextZoom = (zoom * gestureZoom).coerceIn(0.72f, 2.5f)
                                        zoom = nextZoom
                                        val sz = canvasSizeRef.get()
                                        val maxPanX = sz.width * 0.48f * nextZoom
                                        val maxPanY = sz.height * 0.48f * nextZoom
                                        panOffset = Offset(
                                            (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                            (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY),
                                        )
                                    }
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            canvasSizeRef.set(size)
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val animGrowth = animGrowthState.value
            val shimmer = shimmerState.value
            val effectiveSway = if (reduceMotion) 0f else swayState.value

            fun toScreen(raw: Offset): Offset = Offset(
                cx + (raw.x - cx) * zoom + panOffset.x,
                cy + (raw.y - cy) * zoom + panOffset.y,
            )

            // Volumetric nebula clouds + deep parallax starfield
            drawCosmicAtmosphere(w, h, shimmer, tree.visualStyle, reduceMotion)

            val computedHits = when (tree.visualStyle) {
                IdeaTreeVisualStyle.SKILL_TREE_RPG -> drawRpgSkillTreeConstellation(
                    tree = tree,
                    shimmer = shimmer,
                    reduceMotion = reduceMotion,
                    selectedNodeId = selectedNodeId,
                    draggingNodeId = draggingNodeId,
                    dragPreviewPos = dragPreviewPos,
                    bitmaps = bitmaps,
                    labelPaint = labelPaint,
                    toScreen = ::toScreen,
                    zoom = zoom,
                )
                IdeaTreeVisualStyle.ORGANIC_TREE -> drawOrganicTree(
                    tree = tree,
                    animGrowth = animGrowth,
                    sway = effectiveSway,
                    shimmer = shimmer,
                    selectedNodeId = selectedNodeId,
                    draggingNodeId = draggingNodeId,
                    dragPreviewPos = dragPreviewPos,
                    bitmaps = bitmaps,
                    labelPaint = labelPaint,
                    toScreen = ::toScreen,
                    zoom = zoom,
                )
                IdeaTreeVisualStyle.PIE_SUNBURST -> drawPieSunburstTree(
                    tree = tree,
                    selectedNodeId = selectedNodeId,
                    draggingNodeId = draggingNodeId,
                    dragPreviewPos = dragPreviewPos,
                    bitmaps = bitmaps,
                    labelPaint = labelPaint,
                    toScreen = ::toScreen,
                    zoom = zoom,
                )
                IdeaTreeVisualStyle.INVERTED_PYRAMID -> drawInvertedPyramidTree(
                    tree = tree,
                    selectedNodeId = selectedNodeId,
                    draggingNodeId = draggingNodeId,
                    dragPreviewPos = dragPreviewPos,
                    bitmaps = bitmaps,
                    labelPaint = labelPaint,
                    toScreen = ::toScreen,
                    zoom = zoom,
                )
                IdeaTreeVisualStyle.SPHERE_3D -> drawSphere3DTree(
                    tree = tree,
                    yaw = sphereYaw,
                    pitch = spherePitch,
                    zoom = zoom,
                    selectedNodeId = selectedNodeId,
                    bitmaps = bitmaps,
                    labelPaint = labelPaint,
                )
            }
            latestHitsRef.set(computedHits)
        }
    }
}

private fun DrawScope.drawCosmicAtmosphere(
    w: Float,
    h: Float,
    shimmer: Float,
    style: IdeaTreeVisualStyle,
    reduceMotion: Boolean,
) {
    // Soft volumetric nebula clouds
    val (nebulaA, nebulaB) = when (style) {
        IdeaTreeVisualStyle.SKILL_TREE_RPG -> Color(0xFF4F46E5) to Color(0xFF06B6D4)
        IdeaTreeVisualStyle.ORGANIC_TREE -> Color(0xFF10B981) to Color(0xFF38BDF8)
        IdeaTreeVisualStyle.PIE_SUNBURST -> Color(0xFF7C3AED) to Color(0xFFF59E0B)
        IdeaTreeVisualStyle.INVERTED_PYRAMID -> Color(0xFF6366F1) to Color(0xFFEC4899)
        IdeaTreeVisualStyle.SPHERE_3D -> Color(0xFF0EA5E9) to Color(0xFF8B5CF6)
    }
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(nebulaA.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.22f, h * 0.24f),
            radius = min(w, h) * 0.62f,
        ),
        radius = min(w, h) * 0.62f,
        center = Offset(w * 0.22f, h * 0.24f),
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(nebulaB.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(w * 0.80f, h * 0.72f),
            radius = min(w, h) * 0.56f,
        ),
        radius = min(w, h) * 0.56f,
        center = Offset(w * 0.80f, h * 0.72f),
    )

    // Twinkling multi-depth starfield + cross-glint hero stars
    for (s in 0 until 42) {
        val sx = ((s * 97 + 23) % 100) / 100f * w
        val sy = ((s * 59 + 11) % 100) / 100f * h * 0.90f
        val twinkle = if (reduceMotion) 0.55f else ((sin(shimmer * 1.2f + s * 0.85f) + 1f) * 0.5f)
        val alpha = 0.12f + 0.36f * twinkle
        val rad = if (s % 7 == 0) 2.2f else if (s % 3 == 0) 1.5f else 1.0f
        val starCol = when (s % 5) {
            0 -> Color(0xFFE0F2FE)
            1 -> Color(0xFFFEF3C7)
            2 -> Color(0xFFDDD6FE)
            else -> Color.White
        }
        drawCircle(starCol.copy(alpha = alpha), radius = rad, center = Offset(sx, sy))
        if (s % 11 == 0) {
            val glint = (4.5f + twinkle * 3.5f)
            drawLine(starCol.copy(alpha = alpha * 0.7f), Offset(sx - glint, sy), Offset(sx + glint, sy), strokeWidth = 1.1f)
            drawLine(starCol.copy(alpha = alpha * 0.7f), Offset(sx, sy - glint), Offset(sx, sy + glint), strokeWidth = 1.1f)
        }
    }
}

private fun DrawScope.drawFrostedNodeLabelPill(
    text: String,
    anchorCenterX: Float,
    topY: Float,
    accentColor: Color,
    isSelected: Boolean,
    isRoot: Boolean,
    labelPaint: Paint,
    zoom: Float,
    subBadgeText: String? = null,
) {
    val maxChars = if (isRoot) 18 else 11
    val cleanLabel = text.trim().let { raw ->
        if (raw.length <= maxChars) raw
        else {
            val cut = raw.take(maxChars)
            val lastSpace = cut.lastIndexOf(' ')
            (if (lastSpace >= maxChars / 2) cut.substring(0, lastSpace) else cut.take((maxChars - 1).coerceAtLeast(4))) + "…"
        }
    }
    if (cleanLabel.isEmpty()) return

    val scaledTextSize = (if (isRoot) 22.5f else 17.5f) * zoom.coerceIn(0.82f, 1.24f)
    labelPaint.textSize = scaledTextSize
    labelPaint.clearShadowLayer()

    val fullText = if (!subBadgeText.isNullOrBlank()) "$cleanLabel · $subBadgeText" else cleanLabel
    val measuredW = labelPaint.measureText(fullText)
    val padH = (if (isRoot) 13f else 10f) * zoom.coerceIn(0.85f, 1.2f)
    val padV = (if (isRoot) 6.5f else 5f) * zoom.coerceIn(0.85f, 1.2f)
    val pillW = (measuredW + padH * 2f).coerceAtLeast(46f * zoom.coerceIn(0.85f, 1.2f))
    val pillH = scaledTextSize * 1.18f + padV * 2f
    val marginX = 14f
    val left = (anchorCenterX - pillW / 2f).coerceIn(marginX, (size.width - pillW - marginX).coerceAtLeast(marginX))
    val clampedCenterX = left + pillW / 2f
    val top = topY.coerceIn(8f, (size.height - pillH - 8f).coerceAtLeast(8f))
    val cr = CornerRadius(pillH / 2f, pillH / 2f)

    // Soft ambient shadow under pill
    drawRoundRect(
        color = Color(0x9902050D),
        topLeft = Offset(left, top + 3f),
        size = Size(pillW, pillH),
        cornerRadius = cr,
    )
    // Frosted obsidian glass pill fill
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = if (isSelected) {
                listOf(Color(0xEE182647), Color(0xF20B1329))
            } else {
                listOf(Color(0xE00C152B), Color(0xEB070C1B))
            },
            startY = top,
            endY = top + pillH,
        ),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = cr,
    )
    // Crisp metallic-glass pill rim
    drawRoundRect(
        color = if (isSelected) Color(0xFFFDE68A).copy(alpha = 0.92f) else accentColor.copy(alpha = if (isRoot) 0.72f else 0.44f),
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = cr,
        style = Stroke(width = if (isSelected) 2.2f else 1.25f),
    )

    labelPaint.color = if (isSelected) Color(0xFFFEF08A).toArgb() else Color(0xFFF8FAFC).toArgb()
    val metrics = labelPaint.fontMetrics
    val baselineY = top + pillH / 2f - (metrics.ascent + metrics.descent) / 2f
    drawContext.canvas.nativeCanvas.drawText(fullText, clampedCenterX, baselineY, labelPaint)
}

private fun DrawScope.drawRpgNodeSigil(
    center: Offset,
    radius: Float,
    color: Color,
    isRoot: Boolean,
    tier: Int,
) {
    val r = radius * 0.46f
    if (isRoot) {
        // Sovereign 4-point celestial crown/star crest
        val crown = starPath(center, outerR = r * 1.15f, innerR = r * 0.42f, points = 4)
        drawPath(crown, brush = Brush.radialGradient(listOf(Color.White, color), center, r * 1.15f))
        drawCircle(Color.White.copy(alpha = 0.9f), radius = r * 0.24f, center = center)
    } else when (tier) {
        3 -> {
            // Mastered radiant 8-point arcane sun
            val sun = starPath(center, outerR = r * 1.05f, innerR = r * 0.48f, points = 6)
            drawPath(sun, brush = Brush.radialGradient(listOf(Color.White, color), center, r))
        }
        2 -> {
            // Flourishing crystalline diamond with inner facet
            val diamond = regularPolygonPath(center, r * 0.95f, sides = 4, startAngleDeg = -90f)
            drawPath(diamond, color = color.copy(alpha = 0.35f))
            drawPath(diamond, color = Color.White.copy(alpha = 0.92f), style = Stroke(width = 2.1f, join = StrokeJoin.Round))
            drawCircle(color, radius = r * 0.28f, center = center)
        }
        1 -> {
            // Awakened rune chevron / spearhead
            val rune = Path().apply {
                moveTo(center.x, center.y - r * 0.9f)
                lineTo(center.x + r * 0.72f, center.y + r * 0.3f)
                lineTo(center.x, center.y + r * 0.05f)
                lineTo(center.x - r * 0.72f, center.y + r * 0.3f)
                close()
            }
            drawPath(rune, color = color.copy(alpha = 0.9f))
            drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.18f, center = Offset(center.x, center.y - r * 0.18f))
        }
        else -> {
            // Dormant seed core
            drawCircle(color.copy(alpha = 0.35f), radius = r * 0.62f, center = center)
            drawCircle(color.copy(alpha = 0.92f), radius = r * 0.32f, center = center)
        }
    }
}

private fun DrawScope.drawRpgSkillTreeConstellation(
    tree: IdeaTreeStatus,
    shimmer: Float,
    reduceMotion: Boolean,
    selectedNodeId: String?,
    draggingNodeId: String?,
    dragPreviewPos: Offset?,
    bitmaps: Map<String, ImageBitmap>,
    labelPaint: Paint,
    toScreen: (Offset) -> Offset,
    zoom: Float,
): List<RenderedTreeNodeHit> {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h * 0.50f
    val minDim = min(w, h)
    val screenCenter = toScreen(Offset(cx, cy))

    // 1. Sacred Celestial Astrolabe Compass Rings + Degree Ticks + Rotating Runes
    val innerOrbitR = minDim * 0.135f * zoom
    val midOrbitR = minDim * 0.255f * zoom
    val outerOrbitR = minDim * 0.395f * zoom

    // Subtle glowing sanctuary backdrop disc
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.14f), Color(0xFF6366F1).copy(alpha = 0.06f), Color.Transparent),
            center = screenCenter,
            radius = outerOrbitR * 1.18f,
        ),
        radius = outerOrbitR * 1.18f,
        center = screenCenter,
    )

    // Outer calibrated compass ring + 36 fine ticks
    drawCircle(Color(0xFF7BE3FF).copy(alpha = 0.16f), radius = outerOrbitR, center = screenCenter, style = Stroke(width = 1.4f))
    drawCircle(
        color = Color(0xFFF5C469).copy(alpha = 0.14f),
        radius = outerOrbitR + 7f * zoom,
        center = screenCenter,
        style = Stroke(width = 1.0f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 10f))),
    )
    for (t in 0 until 36) {
        val deg = t * 10.0
        val rad = Math.toRadians(deg)
        val isMajor = t % 9 == 0
        val len = if (isMajor) 10f * zoom else 4.5f * zoom
        val pIn = Offset(screenCenter.x + (cos(rad) * (outerOrbitR - len)).toFloat(), screenCenter.y + (sin(rad) * (outerOrbitR - len)).toFloat())
        val pOut = Offset(screenCenter.x + (cos(rad) * outerOrbitR).toFloat(), screenCenter.y + (sin(rad) * outerOrbitR).toFloat())
        drawLine(
            color = if (isMajor) Color(0xFFF5C469).copy(alpha = 0.50f) else Color(0xFF7BE3FF).copy(alpha = 0.22f),
            start = pIn,
            end = pOut,
            strokeWidth = if (isMajor) 2.0f else 1.0f,
        )
    }

    // Mid rotating dashed arcane orbit + inner sanctuary ring
    val rotDeg = if (reduceMotion) 0f else (shimmer * 180f / PI.toFloat()) * 0.18f
    drawArc(
        color = Color(0xFF7BE3FF).copy(alpha = 0.26f),
        startAngle = rotDeg,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(screenCenter.x - midOrbitR, screenCenter.y - midOrbitR),
        size = Size(midOrbitR * 2f, midOrbitR * 2f),
        style = Stroke(width = 1.8f, cap = StrokeCap.Round),
    )
    drawArc(
        color = Color(0xFFA882FF).copy(alpha = 0.24f),
        startAngle = rotDeg + 180f,
        sweepAngle = 72f,
        useCenter = false,
        topLeft = Offset(screenCenter.x - midOrbitR, screenCenter.y - midOrbitR),
        size = Size(midOrbitR * 2f, midOrbitR * 2f),
        style = Stroke(width = 1.8f, cap = StrokeCap.Round),
    )
    drawCircle(
        color = Color(0xFF7BE3FF).copy(alpha = 0.13f),
        radius = midOrbitR,
        center = screenCenter,
        style = Stroke(width = 1.1f),
    )
    drawCircle(
        color = Color(0xFFF5C469).copy(alpha = 0.18f),
        radius = innerOrbitR,
        center = screenCenter,
        style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))),
    )

    val root = tree.nodes.firstOrNull { it.depth == 0 } ?: tree.nodes.firstOrNull() ?: return emptyList()
    val primary = tree.nodes.filter { it.depth == 1 }
    val secondary = tree.nodes.filter { it.depth >= 2 }

    // 2. Compute ALL positions in canonical RAW canvas space first (fixes pan/zoom secondary distortion bug!)
    val rawPosById = mutableMapOf<String, Offset>()
    val rootRaw = run {
        val px = root.posX
        val py = root.posY
        if (px != null && py != null) Offset(px * w, py * h) else Offset(cx, cy)
    }
    rawPosById[root.noteId] = rootRaw

    primary.forEachIndexed { idx, node ->
        val px = node.posX
        val py = node.posY
        val raw = if (px != null && py != null) {
            Offset(px * w, py * h)
        } else {
            val count = primary.size.coerceAtLeast(1)
            val startOffset = if (count == 2) -PI / 4.0 else -PI / 2.0
            val angle = startOffset + (idx.toDouble() / count.toDouble()) * (2.0 * PI)
            Offset(
                (cx + (cos(angle) * minDim * 0.245f).toFloat()).coerceIn(w * 0.18f, w * 0.82f),
                (cy + (sin(angle) * minDim * 0.235f).toFloat()).coerceIn(h * 0.16f, h * 0.78f),
            )
        }
        rawPosById[node.noteId] = raw
    }

    // Group secondary nodes by parent so siblings fan out evenly with generous radial separation
    val secondaryByParent = secondary.groupBy { it.parentNoteId ?: root.noteId }
    secondaryByParent.forEach { (parentId, siblings) ->
        val parentRaw = rawPosById[parentId] ?: rootRaw
        val baseAngle = atan2((parentRaw.y - cy).toDouble(), (parentRaw.x - cx).toDouble())
        siblings.forEachIndexed { sIdx, node ->
            val px = node.posX
            val py = node.posY
            val raw = if (px != null && py != null) {
                Offset(px * w, py * h)
            } else {
                val spreadStep = 0.56
                val offsetIndex = sIdx - (siblings.size - 1) / 2.0
                val angle = baseAngle + offsetIndex * spreadStep
                val tierDist = if (node.depth == 2) minDim * 0.395f else minDim * 0.435f
                Offset(
                    (cx + (cos(angle) * tierDist).toFloat()).coerceIn(w * 0.16f, w * 0.84f),
                    (cy + (sin(angle) * tierDist * 0.92f).toFloat()).coerceIn(h * 0.14f, h * 0.82f),
                )
            }
            rawPosById[node.noteId] = raw
        }
    }

    // Project once to screen space (honoring live drag preview)
    val posById = mutableMapOf<String, Offset>()
    tree.nodes.forEach { node ->
        val raw = rawPosById[node.noteId] ?: Offset(cx, cy)
        posById[node.noteId] = if (draggingNodeId == node.noteId && dragPreviewPos != null) dragPreviewPos else toScreen(raw)
    }

    // Inviting dormant skill sockets around core when the tree has no branches yet
    if (primary.isEmpty()) {
        val corePos = posById[root.noteId] ?: screenCenter
        for (slotIdx in 0 until 4) {
            val ang = (-PI / 4.0) + slotIdx * (PI / 2.0)
            val sockPos = toScreen(Offset(cx + (cos(ang) * minDim * 0.30f).toFloat(), cy + (sin(ang) * minDim * 0.27f).toFloat()))
            drawLine(
                color = Color(0xFF7BE3FF).copy(alpha = 0.22f),
                start = corePos,
                end = sockPos,
                strokeWidth = 1.6f * zoom,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
            )
            val hex = regularPolygonPath(sockPos, 15f * zoom, sides = 6)
            drawPath(hex, color = Color(0xFF0B152A).copy(alpha = 0.72f))
            drawPath(
                hex,
                color = Color(0xFF7BE3FF).copy(alpha = 0.34f),
                style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f))),
            )
            drawCircle(Color(0xFF7BE3FF).copy(alpha = 0.45f), radius = 3.2f * zoom, center = sockPos)
        }
    }

    // 3. Draw Multi-Layered Arcane Plasma Energy Conduits with Flowing Starlight Orbs
    val pulseT = if (reduceMotion) 0.5f else ((shimmer / (2f * PI.toFloat())) % 1f)
    tree.nodes.filter { it.depth > 0 }.forEachIndexed { edgeIdx, node ->
        val from = posById[node.parentNoteId] ?: posById[root.noteId] ?: return@forEachIndexed
        val to = posById[node.noteId] ?: return@forEachIndexed
        val words = node.substantiveWords
        val isActiveEdge = node.noteId == selectedNodeId || node.parentNoteId == selectedNodeId
        val (conduitColor, strokeW, isMastered) = when {
            words >= 300 -> Triple(Color(0xFFF6C863), 4.2f * zoom, true)
            words >= 140 -> Triple(Color(0xFF34D399), 3.6f * zoom, false)
            words >= 50 -> Triple(Color(0xFF56E3FF), 3.1f * zoom, false)
            else -> Triple(Color(0xFF64748B), 2.0f * zoom, false)
        }
        // Subtle organic curve bowed tangentially away from center
        val mid = Offset((from.x + to.x) * 0.5f, (from.y + to.y) * 0.5f)
        val dx = to.x - from.x
        val dy = to.y - from.y
        val dist = hypot(dx, dy).coerceAtLeast(1f)
        val perpSign = if (edgeIdx % 2 == 0) 1f else -1f
        val bow = (dist * 0.11f).coerceIn(8f, 26f * zoom) * perpSign
        val ctrl = Offset(mid.x - (dy / dist) * bow, mid.y + (dx / dist) * bow)

        val path = Path().apply {
            moveTo(from.x, from.y)
            quadraticTo(ctrl.x, ctrl.y, to.x, to.y)
        }

        if (words >= 50 || isActiveEdge) {
            // Wide outer plasma bloom
            drawPath(
                path = path,
                color = conduitColor.copy(alpha = if (isActiveEdge) 0.34f else 0.20f),
                style = Stroke(width = strokeW * 3.4f, cap = StrokeCap.Round),
            )
            // Mid gradient energy beam
            drawPath(
                path = path,
                brush = Brush.linearGradient(listOf(conduitColor.copy(alpha = 0.72f), conduitColor), start = from, end = to),
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
            // Razor-bright inner plasma filament
            drawPath(
                path = path,
                color = Color.White.copy(alpha = if (isMastered || isActiveEdge) 0.78f else 0.45f),
                style = Stroke(width = (strokeW * 0.36f).coerceAtLeast(1.1f), cap = StrokeCap.Round),
            )
            // Dual staggered traveling light sparks along active conduits
            if (!reduceMotion) {
                val sparkCount = if (isMastered) 2 else 1
                for (sp in 0 until sparkCount) {
                    val t = (pulseT + edgeIdx * 0.17f + sp * 0.5f) % 1f
                    val u = 1f - t
                    val sx = u * u * from.x + 2f * u * t * ctrl.x + t * t * to.x
                    val sy = u * u * from.y + 2f * u * t * ctrl.y + t * t * to.y
                    drawCircle(conduitColor.copy(alpha = 0.42f), radius = (if (isMastered) 11f else 8f) * zoom, center = Offset(sx, sy))
                    drawCircle(Color.White.copy(alpha = 0.96f), radius = (if (isMastered) 4.4f else 3.2f) * zoom, center = Offset(sx, sy))
                }
            }
        } else {
            // Crisp glowing dashed arcane channel for early/dormant skill nodes (still clearly legible!)
            drawPath(
                path = path,
                color = Color(0xFF94A3B8).copy(alpha = 0.22f),
                style = Stroke(width = strokeW * 2.4f, cap = StrokeCap.Round),
            )
            drawPath(
                path = path,
                color = Color(0xFFCBD5E1).copy(alpha = 0.62f),
                style = Stroke(
                    width = (strokeW * 1.15f).coerceAtLeast(2.2f),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f * zoom, 6f * zoom)),
                ),
            )
        }
    }

    // 4. Draw Tiered Ornate RPG Skill Medallions (Root Crest, Hex Tier-1, Faceted Diamond Tier-2+)
    val hits = mutableListOf<RenderedTreeNodeHit>()
    // Draw non-selected nodes first, then selected node on top so its aura & label always stay unobstructed
    val drawOrder = tree.nodes.sortedBy { if (it.noteId == selectedNodeId) 2 else if (it.depth == 0) 1 else 0 }

    drawOrder.forEach { node ->
        val center = posById[node.noteId] ?: return@forEach
        val isRoot = node.depth == 0
        val isSelected = node.noteId == selectedNodeId
        val baseR = (if (isRoot) 36f else if (node.depth == 1) 25f else 20f) * zoom
        val radius = if (isSelected) baseR * 1.12f else baseR

        val tier = when {
            node.substantiveWords >= 300 || (isRoot && tree.stage.stageIndex >= 3) -> 3 // Royal Gold Mastered
            node.substantiveWords >= 140 -> 2 // Emerald Flourishing
            node.substantiveWords >= 50 -> 1 // Cyan Awakened
            else -> 0 // Bronze Seed
        }
        val (rarityPrimary, rarityLight) = when (tier) {
            3 -> Color(0xFFF6C863) to Color(0xFFFFF3C4)
            2 -> Color(0xFF34D399) to Color(0xFFA7F3D0)
            1 -> Color(0xFF56E3FF) to Color(0xFFCFFAFE)
            else -> Color(0xFFD08B5B) to Color(0xFFFED7AA)
        }

        // Volumetric outer glow aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(rarityPrimary.copy(alpha = if (isSelected) 0.52f else 0.34f), Color.Transparent),
                center = center,
                radius = radius * (if (isRoot) 2.25f else 1.85f),
            ),
            radius = radius * (if (isRoot) 2.25f else 1.85f),
            center = center,
        )

        // Selected node dual pulsing target halo + cardinal brackets
        if (isSelected) {
            val pulse = if (reduceMotion) 0.5f else ((sin(shimmer * 2.2f) + 1f) * 0.5f)
            val haloR = radius * (1.36f + 0.16f * pulse)
            drawCircle(rarityLight.copy(alpha = 0.55f), radius = haloR, center = center, style = Stroke(width = 2.4f))
            drawCircle(
                rarityPrimary.copy(alpha = 0.30f),
                radius = haloR * 1.14f,
                center = center,
                style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
            )
        }

        // Outer Ornate Frame Geometry per depth tier
        if (isRoot) {
            // Rotating 8-point celestial sunburst behind Sovereign Core
            val starburst = starPath(
                center = center,
                outerR = radius * 1.48f,
                innerR = radius * 1.12f,
                points = 8,
                rotationRad = if (reduceMotion) 0f else shimmer * 0.14f,
            )
            drawPath(
                starburst,
                brush = Brush.radialGradient(listOf(rarityPrimary.copy(alpha = 0.38f), Color.Transparent), center, radius * 1.52f),
            )
            val octagon = regularPolygonPath(center, radius * 1.24f, sides = 8, startAngleDeg = 22.5f)
            drawPath(octagon, color = Color(0xFF091224).copy(alpha = 0.92f))
            drawPath(
                octagon,
                brush = Brush.linearGradient(
                    listOf(rarityLight, rarityPrimary, rarityPrimary.copy(alpha = 0.55f), rarityLight),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius),
                ),
                style = Stroke(width = 3.2f, join = StrokeJoin.Round),
            )
            // 4 cardinal sovereign jewel studs
            for (cIdx in 0 until 4) {
                val cRad = cIdx * PI / 2.0
                val jx = center.x + (cos(cRad) * radius * 1.24f).toFloat()
                val jy = center.y + (sin(cRad) * radius * 1.24f).toFloat()
                drawCircle(rarityLight, radius = 3.4f * zoom, center = Offset(jx, jy))
            }
        } else if (node.depth == 1) {
            // Tier-1 Major Skill: Ornate Hexagonal Socket Frame
            val hexOuter = regularPolygonPath(center, radius * 1.16f, sides = 6, startAngleDeg = -90f)
            drawPath(hexOuter, color = Color(0xFF0A1326).copy(alpha = 0.90f))
            drawPath(
                hexOuter,
                brush = Brush.linearGradient(
                    listOf(rarityLight.copy(alpha = 0.9f), rarityPrimary, rarityPrimary.copy(alpha = 0.45f)),
                    start = Offset(center.x - radius, center.y - radius),
                    end = Offset(center.x + radius, center.y + radius),
                ),
                style = Stroke(width = 2.6f, join = StrokeJoin.Round),
            )
        } else {
            // Tier-2+ Sub-Skill: Faceted Diamond Bezel
            val diamondOuter = regularPolygonPath(center, radius * 1.22f, sides = 4, startAngleDeg = -90f)
            drawPath(diamondOuter, color = Color(0xFF0A1326).copy(alpha = 0.90f))
            drawPath(
                diamondOuter,
                color = rarityPrimary.copy(alpha = 0.85f),
                style = Stroke(width = 2.2f, join = StrokeJoin.Round),
            )
        }

        // Inner Obsidian Medallion Core
        val innerR = radius * 0.90f
        drawCircle(Color(0xFF070F20), radius = innerR, center = center)

        // Photo Medallion OR Crystalline RPG Core + Vector Sigil
        val imgUri = node.imageUri
        val bmp = if (!imgUri.isNullOrBlank()) bitmaps["${node.noteId}|$imgUri"] else null
        if (bmp != null) {
            val clipCircle = Path().apply {
                addOval(Rect(center.x - innerR + 2f, center.y - innerR + 2f, center.x + innerR - 2f, center.y + innerR - 2f))
            }
            clipPath(clipCircle) {
                val side = ((innerR - 2f) * 2f).roundToInt().coerceAtLeast(1)
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset((center.x - innerR + 2f).roundToInt(), (center.y - innerR + 2f).roundToInt()),
                    dstSize = IntSize(side, side),
                )
            }
        } else {
            // Deep faceted crystalline gradient core
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(rarityPrimary.copy(alpha = 0.42f), Color(0xFF101C36), Color(0xFF050A16)),
                    center = Offset(center.x - innerR * 0.25f, center.y - innerR * 0.25f),
                    radius = innerR * 1.25f,
                ),
                radius = innerR - 1.5f,
                center = center,
            )
            // Top-left glass specular crescent
            drawArc(
                color = Color.White.copy(alpha = 0.34f),
                startAngle = 205f,
                sweepAngle = 70f,
                useCenter = false,
                topLeft = Offset(center.x - innerR * 0.78f, center.y - innerR * 0.78f),
                size = Size(innerR * 1.56f, innerR * 1.56f),
                style = Stroke(width = 2.2f, cap = StrokeCap.Round),
            )
            // Crisp Vector RPG Skill Sigil
            drawRpgNodeSigil(center, innerR, rarityPrimary, isRoot, tier)
        }

        // XP / Word Mastery Progress Arc with glowing tip gem
        val progressRatio = (node.substantiveWords.toFloat() / 300f).coerceIn(0.08f, 1f)
        val arcR = radius * 1.01f
        drawCircle(rarityPrimary.copy(alpha = 0.22f), radius = arcR, center = center, style = Stroke(width = 2.4f))
        drawArc(
            brush = Brush.sweepGradient(listOf(rarityPrimary, rarityLight, rarityPrimary), center = center),
            startAngle = -90f,
            sweepAngle = progressRatio * 360f,
            useCenter = false,
            topLeft = Offset(center.x - arcR, center.y - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = 3.2f, cap = StrokeCap.Round),
        )
        // Tip spark on progress arc
        val tipRad = Math.toRadians((-90f + progressRatio * 360f).toDouble())
        drawCircle(
            color = Color.White,
            radius = 2.8f * zoom,
            center = Offset(center.x + (cos(tipRad) * arcR).toFloat(), center.y + (sin(tipRad) * arcR).toFloat()),
        )

        // Mastery Rank Pips (1..3 golden pips perched cleanly at the top edge of unlocked nodes)
        if (tier >= 1) {
            val pipGap = 7.5f * zoom
            val pipY = center.y - radius * (if (isRoot) 1.38f else 1.28f)
            for (p in 0 until tier) {
                val px = center.x + (p - (tier - 1) / 2f) * pipGap
                drawCircle(rarityPrimary.copy(alpha = 0.45f), radius = 4.2f * zoom, center = Offset(px, pipY))
                drawCircle(rarityLight, radius = 2.2f * zoom, center = Offset(px, pipY))
            }
        }

        // Anti-collision Frosted Glass Nameplate Pill:
        // If this node has child nodes positioned below it, anchor pill ABOVE the medallion so it never collides with children or conduits!
        val childPositions = secondaryByParent[node.noteId].orEmpty().mapNotNull { posById[it.noteId] }
        val hasChildBelow = !isRoot && childPositions.any { it.y > center.y + 4f }
        val pillApproxH = (if (isRoot) 38f else 32f) * zoom.coerceIn(0.85f, 1.2f)
        val labelTopY = if (hasChildBelow) {
            center.y - radius * 1.30f - pillApproxH - 6f * zoom
        } else {
            center.y + radius * (if (isRoot) 1.32f else 1.24f) + 6f * zoom
        }
        drawFrostedNodeLabelPill(
            text = node.displayTitle,
            anchorCenterX = center.x,
            topY = labelTopY,
            accentColor = rarityPrimary,
            isSelected = isSelected,
            isRoot = isRoot,
            labelPaint = labelPaint,
            zoom = zoom,
        )

        hits += RenderedTreeNodeHit(
            node = node,
            center = center,
            radius = radius * 1.15f,
            accentColor = rarityPrimary,
            depthZ = if (isSelected) 3f else if (isRoot) 2f else 1f,
        )
    }

    // 5. Sleek Translucent Constellation Minimap when zoomed in
    if (zoom > 1.15f && hits.isNotEmpty()) {
        val mapW = 114f
        val mapH = 74f
        val mapTopLeft = Offset(16f, 16f)
        drawRoundRect(
            color = Color(0xCC060D1E),
            topLeft = mapTopLeft,
            size = Size(mapW, mapH),
            cornerRadius = CornerRadius(14f, 14f),
        )
        drawRoundRect(
            color = Color(0x667BE3FF),
            topLeft = mapTopLeft,
            size = Size(mapW, mapH),
            cornerRadius = CornerRadius(14f, 14f),
            style = Stroke(width = 1.5f),
        )
        hits.forEach { hit ->
            val mx = mapTopLeft.x + (hit.center.x / w.coerceAtLeast(1f)).coerceIn(0.06f, 0.94f) * mapW
            val my = mapTopLeft.y + (hit.center.y / h.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f) * mapH
            drawCircle(hit.accentColor, radius = if (hit.node.depth == 0) 4.2f else 2.6f, center = Offset(mx, my))
        }
    }

    return hits
}

private fun DrawScope.drawTaperedOrganicTrunk(
    sp0: Offset,
    sp1: Offset,
    sp2: Offset,
    sp3: Offset,
    baseHalfW: Float,
    topHalfW: Float,
    barkDark: Color,
    barkMid: Color,
    barkRim: Color,
) {
    val samples = 24
    val leftPts = ArrayList<Offset>(samples + 1)
    val rightPts = ArrayList<Offset>(samples + 1)
    for (i in 0..samples) {
        val t = i / samples.toFloat()
        val pt = cubicBezierPoint(sp0, sp1, sp2, sp3, t)
        val tan = cubicBezierTangent(sp0, sp1, sp2, sp3, t)
        val len = hypot(tan.x, tan.y).coerceAtLeast(1f)
        val nx = -tan.y / len
        val ny = tan.x / len
        // Flared root base tapering smoothly toward the crown
        val flare = if (t < 0.2f) (1f - t / 0.2f) * baseHalfW * 0.48f else 0f
        val halfW = (baseHalfW * (1f - t) + topHalfW * t) + flare
        leftPts.add(Offset(pt.x + nx * halfW, pt.y + ny * halfW))
        rightPts.add(Offset(pt.x - nx * halfW, pt.y - ny * halfW))
    }
    val trunkPath = Path().apply {
        moveTo(leftPts.first().x, leftPts.first().y)
        for (i in 1 until leftPts.size) lineTo(leftPts[i].x, leftPts[i].y)
        for (i in rightPts.lastIndex downTo 0) lineTo(rightPts[i].x, rightPts[i].y)
        close()
    }
    drawPath(
        path = trunkPath,
        brush = Brush.horizontalGradient(
            colors = listOf(barkRim, barkMid, barkDark),
            startX = sp0.x - baseHalfW * 1.5f,
            endX = sp0.x + baseHalfW * 1.5f,
        ),
    )
    // Moonlight highlight ridge along left edge of trunk
    val rimPath = Path().apply {
        moveTo(leftPts.first().x, leftPts.first().y)
        for (i in 1 until leftPts.size) lineTo(leftPts[i].x, leftPts[i].y)
    }
    drawPath(
        path = rimPath,
        color = barkRim.copy(alpha = 0.55f),
        style = Stroke(width = 2.0f, cap = StrokeCap.Round),
    )
}

private fun DrawScope.drawOrganicTree(
    tree: IdeaTreeStatus,
    animGrowth: Float,
    sway: Float,
    shimmer: Float,
    selectedNodeId: String?,
    draggingNodeId: String?,
    dragPreviewPos: Offset?,
    bitmaps: Map<String, ImageBitmap>,
    labelPaint: Paint,
    toScreen: (Offset) -> Offset,
    zoom: Float,
): List<RenderedTreeNodeHit> {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val groundY = h * 0.86f
    val hits = mutableListOf<RenderedTreeNodeHit>()

    val canopyPrimary = when (tree.stage) {
        IdeaTreeStage.BLOOMING_GOLD -> Color(0xFFFFD166)
        IdeaTreeStage.BLOOMING_SILVER -> Color(0xFFF472B6)
        else -> Color(0xFF34D399)
    }
    val canopySecondary = when (tree.stage) {
        IdeaTreeStage.BLOOMING_GOLD -> Color(0xFFF59E0B)
        IdeaTreeStage.BLOOMING_SILVER -> Color(0xFFC084FC)
        else -> Color(0xFF2DD4BF)
    }

    // Soft moonlight halo behind tree canopy
    val moonCenter = toScreen(Offset(cx, h * 0.34f))
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(canopyPrimary.copy(alpha = 0.16f), canopySecondary.copy(alpha = 0.08f), Color.Transparent),
            center = moonCenter,
            radius = w * 0.44f * zoom,
        ),
        radius = w * 0.44f * zoom,
        center = moonCenter,
    )

    // Layered rolling twilight hill mound
    val moundCenter = toScreen(Offset(cx, groundY + 18f))
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1F544C), Color(0xFF0E262E), Color.Transparent),
            center = moundCenter,
            radius = w * 0.50f * zoom,
        ),
        topLeft = Offset(moundCenter.x - w * 0.48f * zoom, moundCenter.y - h * 0.10f * zoom),
        size = Size(w * 0.96f * zoom, h * 0.22f * zoom),
    )

    val trunkHeight = h * (0.34f + animGrowth * 0.39f)
    val swayPx = sway * 5.2f * animGrowth
    val p0 = Offset(cx, groundY)
    val p1 = Offset(cx - w * 0.022f, groundY - trunkHeight * 0.36f)
    val p2 = Offset(cx + swayPx * 0.6f + w * 0.018f, groundY - trunkHeight * 0.72f)
    val p3 = Offset(cx + swayPx, groundY - trunkHeight)

    val sp0 = toScreen(p0)
    val sp1 = toScreen(p1)
    val sp2 = toScreen(p2)
    val sp3 = toScreen(p3)

    // Luminous underground root tendrils
    for (r in -2..2) {
        if (r == 0) continue
        val rootEnd = toScreen(Offset(cx + r * w * 0.095f, groundY + h * (0.045f + (2 - kotlin.math.abs(r)) * 0.014f)))
        val rootCtrl = toScreen(Offset(cx + r * w * 0.042f, groundY + h * 0.018f))
        val rootPath = Path().apply {
            moveTo(sp0.x, sp0.y)
            quadraticTo(rootCtrl.x, rootCtrl.y, rootEnd.x, rootEnd.y)
        }
        drawPath(rootPath, color = canopySecondary.copy(alpha = 0.14f), style = Stroke(width = 7f * zoom, cap = StrokeCap.Round))
        drawPath(rootPath, color = canopySecondary.copy(alpha = 0.42f), style = Stroke(width = 2.6f * zoom, cap = StrokeCap.Round))
    }

    // Lush layered translucent canopy foliage clouds behind trunk crown
    val crownCenter = sp3
    val canopyR = w * (0.20f + animGrowth * 0.14f) * zoom
    val foliageOffsets = listOf(
        Offset(0f, -canopyR * 0.16f) to 1.0f,
        Offset(-canopyR * 0.62f, canopyR * 0.14f) to 0.76f,
        Offset(canopyR * 0.62f, canopyR * 0.12f) to 0.76f,
        Offset(-canopyR * 0.34f, -canopyR * 0.44f) to 0.68f,
        Offset(canopyR * 0.36f, -canopyR * 0.42f) to 0.66f,
    )
    foliageOffsets.forEachIndexed { fIdx, (off, scale) ->
        val fc = Offset(crownCenter.x + off.x, crownCenter.y + off.y)
        val fr = canopyR * scale
        val col = if (fIdx % 2 == 0) canopyPrimary else canopySecondary
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(col.copy(alpha = 0.24f), col.copy(alpha = 0.09f), Color.Transparent),
                center = fc,
                radius = fr,
            ),
            radius = fr,
            center = fc,
        )
    }

    // Smooth tapered filled organic trunk polygon with bark shading & rim light
    val isGold = tree.stage == IdeaTreeStage.BLOOMING_GOLD
    drawTaperedOrganicTrunk(
        sp0 = sp0,
        sp1 = sp1,
        sp2 = sp2,
        sp3 = sp3,
        baseHalfW = (13.5f * (0.72f + animGrowth * 0.28f) * zoom).coerceAtLeast(6f),
        topHalfW = (4.2f * zoom).coerceAtLeast(2.2f),
        barkDark = if (isGold) Color(0xFFB47824) else Color(0xFF4E3829),
        barkMid = if (isGold) Color(0xFFE5A93B) else Color(0xFF7D5C43),
        barkRim = if (isGold) Color(0xFFFFE599) else Color(0xFFC59F7B),
    )

    val rootNode = tree.nodes.firstOrNull { it.noteId == tree.rootNoteId } ?: tree.nodes.firstOrNull()
    val childrenByParent = tree.nodes.filter { it.noteId != rootNode?.noteId }.groupBy { it.parentNoteId ?: rootNode?.noteId }
    val posByNoteId = mutableMapOf<String, Offset>()

    if (rootNode != null) {
        val rpx = rootNode.posX
        val rpy = rootNode.posY
        val rawRoot = if (rpx != null && rpy != null) Offset(rpx * w, rpy * h) else Offset(cx, groundY - 12f)
        posByNoteId[rootNode.noteId] = if (draggingNodeId == rootNode.noteId && dragPreviewPos != null) dragPreviewPos else toScreen(rawRoot)
    }

    val primaries = childrenByParent[rootNode?.noteId].orEmpty()
    val pCount = primaries.size
    primaries.forEachIndexed { idx, branch ->
        val slot = if (branch.slotIndex in 0..3) branch.slotIndex else idx
        val side = when (branch.slotIndex) {
            0 -> -1f
            1 -> 1f
            2 -> 0f
            else -> if (idx % 2 == 0) -1f else 1f
        }
        val tierFraction = if (pCount <= 1) 0.72f else (0.40f + (idx.toFloat() / pCount.toFloat()) * 0.54f).coerceIn(0.38f, 0.96f)
        val anchorOnTrunk = cubicBezierPoint(sp0, sp1, sp2, sp3, tierFraction)

        val defaultRaw = if (side == 0f) {
            Offset(cx + swayPx, groundY - trunkHeight - h * 0.11f)
        } else {
            val spreadX = side * w * (0.21f + (idx % 3) * 0.065f)
            val liftY = h * (0.10f + (idx / 2) * 0.055f)
            val baseRaw = cubicBezierPoint(p0, p1, p2, p3, tierFraction)
            Offset((baseRaw.x + spreadX).coerceIn(w * 0.17f, w * 0.83f), (baseRaw.y - liftY).coerceIn(h * 0.14f, groundY - 50f))
        }
        val bpx = branch.posX
        val bpy = branch.posY
        val chosenRaw = if (bpx != null && bpy != null) Offset(bpx * w, bpy * h) else defaultRaw
        val tipScreen = if (draggingNodeId == branch.noteId && dragPreviewPos != null) dragPreviewPos else toScreen(chosenRaw)
        posByNoteId[branch.noteId] = tipScreen

        val accent = TREE_NODE_PALETTE[slot % TREE_NODE_PALETTE.size]
        val ctrl1 = Offset(anchorOnTrunk.x + (tipScreen.x - anchorOnTrunk.x) * 0.35f, anchorOnTrunk.y - 16f * zoom)
        val ctrl2 = Offset(anchorOnTrunk.x + (tipScreen.x - anchorOnTrunk.x) * 0.72f, tipScreen.y + 16f * zoom)
        val branchPath = Path().apply {
            moveTo(anchorOnTrunk.x, anchorOnTrunk.y)
            cubicTo(ctrl1.x, ctrl1.y, ctrl2.x, ctrl2.y, tipScreen.x, tipScreen.y)
        }
        // Soft bioluminescent aura along branch
        drawPath(branchPath, color = accent.copy(alpha = 0.22f), style = Stroke(width = (12f * zoom).coerceAtLeast(5f), cap = StrokeCap.Round))
        drawPath(
            branchPath,
            brush = Brush.linearGradient(listOf(if (isGold) Color(0xFFE5A93B) else Color(0xFF9C7654), accent), start = anchorOnTrunk, end = tipScreen),
            style = Stroke(width = (6.2f * zoom).coerceAtLeast(2.8f), cap = StrokeCap.Round),
        )
        drawCircle(
            brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.32f), Color.Transparent), center = tipScreen, radius = 42f * zoom),
            radius = 42f * zoom,
            center = tipScreen,
        )

        drawSubBranchesRecursive(
            parentId = branch.noteId,
            parentPos = tipScreen,
            parentSide = if (side == 0f) 1f else side,
            childrenByParent = childrenByParent,
            posByNoteId = posByNoteId,
            w = w,
            h = h,
            zoom = zoom,
            draggingNodeId = draggingNodeId,
            dragPreviewPos = dragPreviewPos,
            toScreen = toScreen,
            accent = accent,
            depth = 2,
        )
    }

    if (primaries.isEmpty()) {
        listOf(-1f to 0.66f, 1f to 0.78f).forEach { (dir, t) ->
            val anchor = cubicBezierPoint(sp0, sp1, sp2, sp3, t)
            val tip = Offset(anchor.x + dir * w * 0.17f * zoom, anchor.y - h * 0.085f * zoom)
            val shoot = Path().apply {
                moveTo(anchor.x, anchor.y)
                quadraticTo(anchor.x + dir * 24f * zoom, anchor.y - 6f * zoom, tip.x, tip.y)
            }
            drawPath(shoot, canopySecondary.copy(alpha = 0.55f), style = Stroke(width = 3.8f * zoom, cap = StrokeCap.Round))
            drawCircle(canopyPrimary.copy(alpha = 0.28f), radius = 16f * zoom, center = tip)
            drawCircle(canopyPrimary, radius = 6.2f * zoom, center = tip)
        }
    }

    // Bioluminescent drifting fireflies & petals
    val fireflyCount = if (tree.stage.stageIndex >= 3) 20 else if (tree.stage.stageIndex >= 2) 12 else 6
    for (p in 0 until fireflyCount) {
        val ang = shimmer + p * 0.52f
        val px = crownCenter.x + cos(ang) * (w * 0.34f * zoom * ((p % 4 + 1) / 4f))
        val py = crownCenter.y + 10f + sin(ang * 1.25f) * (h * 0.24f * zoom)
        val col = if (isGold) Color(0xFFFFE599) else if (p % 2 == 0) canopyPrimary else Color(0xFF9CEBFF)
        drawCircle(col.copy(alpha = 0.24f), radius = (7f + (p % 3) * 2f) * zoom, center = Offset(px, py))
        drawCircle(Color.White.copy(alpha = 0.82f), radius = (2.2f + (p % 2)) * zoom, center = Offset(px, py))
    }

    val orderedNodes = tree.nodes.sortedBy { if (it.noteId == selectedNodeId) 2 else if (it.noteId == tree.rootNoteId) 1 else 0 }
    orderedNodes.forEachIndexed { idx, node ->
        val center = posByNoteId[node.noteId] ?: return@forEachIndexed
        val isRoot = node.noteId == tree.rootNoteId
        val isSelected = node.noteId == selectedNodeId
        val accent = if (isRoot) {
            if (isGold) Color(0xFFFFD166) else Color(0xFF56E3FF)
        } else {
            TREE_NODE_PALETTE[idx % TREE_NODE_PALETTE.size]
        }
        val radius = ((if (isRoot) 26f else if (node.depth == 1) 21f else 16f) * zoom).coerceIn(13f, 44f)
        drawNodeMedallion(
            node = node,
            center = center,
            radius = radius,
            accent = accent,
            isSelected = isSelected,
            isRoot = isRoot,
            bitmap = node.imageUri?.let { bitmaps["${node.noteId}|$it"] },
            labelPaint = labelPaint,
            zoom = zoom,
        )
        hits.add(RenderedTreeNodeHit(node, center, radius, accent, depthZ = if (isSelected) 3f else if (isRoot) 2f else 1f))
    }
    return hits
}

private fun DrawScope.drawSubBranchesRecursive(
    parentId: String,
    parentPos: Offset,
    parentSide: Float,
    childrenByParent: Map<String?, List<IdeaTreeBranchNode>>,
    posByNoteId: MutableMap<String, Offset>,
    w: Float,
    h: Float,
    zoom: Float,
    draggingNodeId: String?,
    dragPreviewPos: Offset?,
    toScreen: (Offset) -> Offset,
    accent: Color,
    depth: Int,
) {
    if (depth > 4) return
    val kids = childrenByParent[parentId].orEmpty()
    kids.forEachIndexed { idx, child ->
        val angleSpread = (-0.85f + (idx.toFloat() / kids.size.coerceAtLeast(1).toFloat()) * 1.7f)
        val dist = (68f - depth * 6f).coerceAtLeast(40f) * zoom
        val defaultPos = Offset(
            parentPos.x + (parentSide * 0.45f + sin(angleSpread)) * dist,
            parentPos.y - (0.75f + cos(angleSpread) * 0.35f) * dist,
        )
        val cpx = child.posX
        val cpy = child.posY
        val childPos = when {
            draggingNodeId == child.noteId && dragPreviewPos != null -> dragPreviewPos
            cpx != null && cpy != null -> toScreen(Offset(cpx * w, cpy * h))
            else -> defaultPos
        }
        posByNoteId[child.noteId] = childPos
        val subPath = Path().apply {
            moveTo(parentPos.x, parentPos.y)
            quadraticTo(
                (parentPos.x + childPos.x) * 0.5f,
                min(parentPos.y, childPos.y) - 10f * zoom,
                childPos.x,
                childPos.y,
            )
        }
        drawPath(
            subPath,
            color = accent.copy(alpha = 0.74f),
            style = Stroke(width = (4.0f - depth * 0.5f).coerceAtLeast(2f) * zoom, cap = StrokeCap.Round),
        )
        drawSubBranchesRecursive(
            parentId = child.noteId,
            parentPos = childPos,
            parentSide = parentSide,
            childrenByParent = childrenByParent,
            posByNoteId = posByNoteId,
            w = w,
            h = h,
            zoom = zoom,
            draggingNodeId = draggingNodeId,
            dragPreviewPos = dragPreviewPos,
            toScreen = toScreen,
            accent = accent,
            depth = depth + 1,
        )
    }
}

private fun DrawScope.drawPieSunburstTree(
    tree: IdeaTreeStatus,
    selectedNodeId: String?,
    draggingNodeId: String?,
    dragPreviewPos: Offset?,
    bitmaps: Map<String, ImageBitmap>,
    labelPaint: Paint,
    toScreen: (Offset) -> Offset,
    zoom: Float,
): List<RenderedTreeNodeHit> {
    val w = size.width
    val h = size.height
    val center = toScreen(Offset(w / 2f, h / 2f))
    val maxR = min(w, h) * 0.41f * zoom
    val hits = mutableListOf<RenderedTreeNodeHit>()

    val root = tree.nodes.firstOrNull { it.noteId == tree.rootNoteId } ?: tree.nodes.firstOrNull()
    val primaries = tree.nodes.filter { it.depth == 1 }
    val subByParent = tree.nodes.filter { it.depth >= 2 }.groupBy { it.parentNoteId }

    drawCircle(Color.White.copy(alpha = 0.10f), radius = maxR * 1.05f, center = center, style = Stroke(width = 1.4f))
    drawCircle(Color.White.copy(alpha = 0.07f), radius = maxR * 0.68f, center = center, style = Stroke(width = 1.2f))

    val innerR = maxR * 0.30f
    val midR = maxR * 0.70f
    val outerR = maxR * 0.98f

    if (primaries.isEmpty()) {
        drawArc(
            brush = Brush.sweepGradient(listOf(Color(0xFF56E3FF), Color(0xFFF6C863), Color(0xFFB388FF), Color(0xFF56E3FF)), center = center),
            startAngle = -90f,
            sweepAngle = (tree.overallProgress.coerceAtLeast(0.14f) * 360f),
            useCenter = false,
            topLeft = Offset(center.x - midR, center.y - midR),
            size = Size(midR * 2f, midR * 2f),
            style = Stroke(width = 24f * zoom, cap = StrokeCap.Round),
        )
    } else {
        val totalWeight = primaries.sumOf { it.substantiveWords.coerceAtLeast(25) }.toFloat().coerceAtLeast(1f)
        var startDeg = -90f
        primaries.forEachIndexed { idx, branch ->
            val weight = branch.substantiveWords.coerceAtLeast(25).toFloat()
            val sweep = (weight / totalWeight) * 360f
            val accent = TREE_NODE_PALETTE[idx % TREE_NODE_PALETTE.size]
            val selected = branch.noteId == selectedNodeId
            val wedgeGap = if (primaries.size > 1) 2.6f else 0f
            val arcR = (innerR + midR) * 0.5f
            val strokeW = (midR - innerR) * (if (selected) 0.98f else 0.88f)

            drawArc(
                color = accent.copy(alpha = if (selected) 0.52f else 0.30f),
                startAngle = startDeg + wedgeGap / 2f,
                sweepAngle = (sweep - wedgeGap).coerceAtLeast(4f),
                useCenter = false,
                topLeft = Offset(center.x - arcR, center.y - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = strokeW, cap = StrokeCap.Butt),
            )
            drawArc(
                color = accent.copy(alpha = if (selected) 0.95f else 0.68f),
                startAngle = startDeg + wedgeGap / 2f,
                sweepAngle = (sweep - wedgeGap).coerceAtLeast(4f),
                useCenter = false,
                topLeft = Offset(center.x - midR, center.y - midR),
                size = Size(midR * 2f, midR * 2f),
                style = Stroke(width = if (selected) 3.4f else 2f),
            )

            val midRad = Math.toRadians((startDeg + sweep / 2f).toDouble()).toFloat()
            val defaultNodePos = Offset(center.x + cos(midRad) * arcR, center.y + sin(midRad) * arcR)
            val bpx = branch.posX
            val bpy = branch.posY
            val nodePos = when {
                draggingNodeId == branch.noteId && dragPreviewPos != null -> dragPreviewPos
                bpx != null && bpy != null -> toScreen(Offset(bpx * w, bpy * h))
                else -> defaultNodePos
            }
            val nodeR = (19f * zoom).coerceIn(14f, 34f)
            drawNodeMedallion(
                node = branch,
                center = nodePos,
                radius = nodeR,
                accent = accent,
                isSelected = selected,
                isRoot = false,
                bitmap = branch.imageUri?.let { bitmaps["${branch.noteId}|$it"] },
                labelPaint = labelPaint,
                zoom = zoom,
            )
            hits.add(RenderedTreeNodeHit(branch, nodePos, nodeR, accent))

            val subs = subByParent[branch.noteId].orEmpty()
            if (subs.isNotEmpty()) {
                val subSweep = (sweep - wedgeGap).coerceAtLeast(8f) / subs.size
                subs.forEachIndexed { sIdx, sub ->
                    val subStart = startDeg + wedgeGap / 2f + sIdx * subSweep
                    val subR = (midR + outerR) * 0.5f
                    drawArc(
                        color = accent.copy(alpha = if (sub.noteId == selectedNodeId) 0.48f else 0.22f),
                        startAngle = subStart + 1f,
                        sweepAngle = (subSweep - 2f).coerceAtLeast(4f),
                        useCenter = false,
                        topLeft = Offset(center.x - subR, center.y - subR),
                        size = Size(subR * 2f, subR * 2f),
                        style = Stroke(width = (outerR - midR) * 0.82f),
                    )
                    val sRad = Math.toRadians((subStart + subSweep / 2f).toDouble()).toFloat()
                    val spx = sub.posX
                    val spy = sub.posY
                    val sPos = when {
                        draggingNodeId == sub.noteId && dragPreviewPos != null -> dragPreviewPos
                        spx != null && spy != null -> toScreen(Offset(spx * w, spy * h))
                        else -> Offset(center.x + cos(sRad) * subR, center.y + sin(sRad) * subR)
                    }
                    val sr = (14f * zoom).coerceIn(11f, 26f)
                    drawNodeMedallion(
                        node = sub,
                        center = sPos,
                        radius = sr,
                        accent = accent,
                        isSelected = sub.noteId == selectedNodeId,
                        isRoot = false,
                        bitmap = sub.imageUri?.let { bitmaps["${sub.noteId}|$it"] },
                        labelPaint = labelPaint,
                        zoom = zoom,
                    )
                    hits.add(RenderedTreeNodeHit(sub, sPos, sr, accent))
                }
            }
            startDeg += sweep
        }
    }

    if (root != null) {
        val rPos = if (draggingNodeId == root.noteId && dragPreviewPos != null) dragPreviewPos else center
        val rootR = (innerR * 0.78f).coerceIn(24f, 48f)
        drawNodeMedallion(
            node = root,
            center = rPos,
            radius = rootR,
            accent = Color(0xFFF6C863),
            isSelected = root.noteId == selectedNodeId,
            isRoot = true,
            bitmap = root.imageUri?.let { bitmaps["${root.noteId}|$it"] },
            labelPaint = labelPaint,
            zoom = zoom,
        )
        hits.add(RenderedTreeNodeHit(root, rPos, rootR, Color(0xFFF6C863), depthZ = 2f))
    }

    return hits
}

private fun DrawScope.drawInvertedPyramidTree(
    tree: IdeaTreeStatus,
    selectedNodeId: String?,
    draggingNodeId: String?,
    dragPreviewPos: Offset?,
    bitmaps: Map<String, ImageBitmap>,
    labelPaint: Paint,
    toScreen: (Offset) -> Offset,
    zoom: Float,
): List<RenderedTreeNodeHit> {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val hits = mutableListOf<RenderedTreeNodeHit>()

    val topY = h * 0.10f
    val bottomY = h * 0.87f
    val topHalfW = w * 0.43f

    val pTopL = toScreen(Offset(cx - topHalfW, topY))
    val pTopR = toScreen(Offset(cx + topHalfW, topY))
    val pApex = toScreen(Offset(cx, bottomY))
    val pyramidPath = Path().apply {
        moveTo(pTopL.x, pTopL.y)
        lineTo(pTopR.x, pTopR.y)
        lineTo(pApex.x, pApex.y)
        close()
    }
    drawPath(
        pyramidPath,
        brush = Brush.verticalGradient(
            listOf(Color(0xFF56E3FF).copy(alpha = 0.16f), Color(0xFFB388FF).copy(alpha = 0.13f), Color(0xFFF6C863).copy(alpha = 0.25f)),
            startY = pTopL.y,
            endY = pApex.y,
        ),
    )
    drawPath(
        pyramidPath,
        brush = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.50f), Color(0xFF56E3FF).copy(alpha = 0.60f), Color(0xFFF6C863))),
        style = Stroke(width = 2.4f, join = StrokeJoin.Round),
    )

    val maxDepth = (tree.nodes.maxOfOrNull { it.depth } ?: 0).coerceAtLeast(2)
    val tiers = (0..maxDepth).map { d -> tree.nodes.filter { it.depth == d } }

    for (tierIdx in 1..maxDepth) {
        val f = tierIdx.toFloat() / (maxDepth + 1).toFloat()
        val y = bottomY - (bottomY - topY) * f
        val halfW = topHalfW * f
        drawLine(Color.White.copy(alpha = 0.22f), start = toScreen(Offset(cx - halfW, y)), end = toScreen(Offset(cx + halfW, y)), strokeWidth = 1.4f)
    }

    val posById = mutableMapOf<String, Offset>()
    tiers.forEachIndexed { depth, layerNodes ->
        if (layerNodes.isEmpty()) return@forEachIndexed
        val f = ((depth + 0.55f) / (maxDepth + 1f)).coerceIn(0.14f, 0.90f)
        val yRaw = bottomY - (bottomY - topY) * f
        val halfSpan = (topHalfW * f * 0.78f).coerceAtLeast(24f)
        layerNodes.forEachIndexed { idx, node ->
            val xRaw = if (layerNodes.size == 1) {
                cx
            } else {
                val frac = idx.toFloat() / (layerNodes.size - 1).toFloat()
                (cx - halfSpan) + frac * (halfSpan * 2f)
            }
            val npx = node.posX
            val npy = node.posY
            posById[node.noteId] = when {
                draggingNodeId == node.noteId && dragPreviewPos != null -> dragPreviewPos
                npx != null && npy != null -> toScreen(Offset(npx * w, npy * h))
                else -> toScreen(Offset(xRaw, yRaw))
            }
        }
    }

    tree.nodes.forEach { node ->
        val pId = node.parentNoteId ?: return@forEach
        val a = posById[node.noteId] ?: return@forEach
        val b = posById[pId] ?: return@forEach
        drawLine(
            brush = Brush.linearGradient(listOf(Color(0xFF56E3FF).copy(alpha = 0.62f), Color(0xFFF6C863).copy(alpha = 0.62f)), start = a, end = b),
            start = a,
            end = b,
            strokeWidth = (2.6f * zoom).coerceAtLeast(1.6f),
        )
    }

    tree.nodes.forEachIndexed { idx, node ->
        val pos = posById[node.noteId] ?: return@forEachIndexed
        val isRoot = node.noteId == tree.rootNoteId
        val accent = if (isRoot) Color(0xFFF6C863) else TREE_NODE_PALETTE[idx % TREE_NODE_PALETTE.size]
        val radius = ((if (isRoot) 24f else 19f) * zoom).coerceIn(13f, 38f)
        drawNodeMedallion(
            node = node,
            center = pos,
            radius = radius,
            accent = accent,
            isSelected = node.noteId == selectedNodeId,
            isRoot = isRoot,
            bitmap = node.imageUri?.let { bitmaps["${node.noteId}|$it"] },
            labelPaint = labelPaint,
            zoom = zoom,
        )
        hits.add(RenderedTreeNodeHit(node, pos, radius, accent, depthZ = if (isRoot) 2f else 1f))
    }

    return hits
}

private fun DrawScope.drawSphere3DTree(
    tree: IdeaTreeStatus,
    yaw: Float,
    pitch: Float,
    zoom: Float,
    selectedNodeId: String?,
    bitmaps: Map<String, ImageBitmap>,
    labelPaint: Paint,
): List<RenderedTreeNodeHit> {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val sphereR = min(w, h) * 0.37f * zoom
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val cosP = cos(pitch)
    val sinP = sin(pitch)

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF56E3FF).copy(alpha = 0.25f), Color(0xFF1A3566).copy(alpha = 0.36f), Color.Transparent),
            center = Offset(cx - sphereR * 0.22f, cy - sphereR * 0.24f),
            radius = sphereR * 1.25f,
        ),
        radius = sphereR * 1.18f,
        center = Offset(cx, cy),
    )
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.50f), Color(0xFF56E3FF).copy(alpha = 0.44f), Color(0xFFB388FF).copy(alpha = 0.24f)),
            start = Offset(cx - sphereR, cy - sphereR),
            end = Offset(cx + sphereR, cy + sphereR),
        ),
        radius = sphereR,
        center = Offset(cx, cy),
        style = Stroke(width = 2.2f),
    )

    for (latDeg in listOf(-45, 0, 45)) {
        val lat = Math.toRadians(latDeg.toDouble()).toFloat()
        val ringPath = Path()
        var started = false
        for (step in 0..36) {
            val lon = (step / 36f) * (2f * PI.toFloat())
            val x = cos(lat) * cos(lon)
            val y = sin(lat)
            val z = cos(lat) * sin(lon)
            val rx = x * cosY + z * sinY
            val rz = -x * sinY + z * cosY
            val ry = y * cosP - rz * sinP
            val px = cx + rx * sphereR
            val py = cy + ry * sphereR
            if (!started) {
                ringPath.moveTo(px, py)
                started = true
            } else {
                ringPath.lineTo(px, py)
            }
        }
        drawPath(ringPath, Color(0xFF56E3FF).copy(alpha = 0.15f), style = Stroke(width = 1.1f))
    }

    val n = tree.nodes.size.coerceAtLeast(1)
    val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
    val projected = tree.nodes.mapIndexed { idx, node ->
        val y0 = if (idx == 0) 0f else (1f - ((idx + 0.5f) / n.toFloat()) * 2f).coerceIn(-0.82f, 0.82f)
        val rLat = sqrt((1f - y0 * y0).coerceAtLeast(0f))
        val theta = if (idx == 0) 0f else idx * goldenAngle
        val x0 = cos(theta) * rLat
        val z0 = if (idx == 0) 1f else sin(theta) * rLat

        val rx = x0 * cosY + z0 * sinY
        val rz1 = -x0 * sinY + z0 * cosY
        val ry = y0 * cosP - rz1 * sinP
        val rz = y0 * sinP + rz1 * cosP

        val scale = (0.68f + (rz + 1f) * 0.24f).coerceIn(0.58f, 1.18f)
        val sx = cx + rx * sphereR
        val sy = cy + ry * sphereR
        val accent = if (node.noteId == tree.rootNoteId) Color(0xFFF6C863) else TREE_NODE_PALETTE[idx % TREE_NODE_PALETTE.size]
        val rad = ((if (node.noteId == tree.rootNoteId) 23f else 17f) * scale * zoom).coerceIn(10f, 36f)
        RenderedTreeNodeHit(node, Offset(sx, sy), rad, accent, depthZ = rz)
    }

    val byId = projected.associateBy { it.node.noteId }
    projected.forEach { hit ->
        val pId = hit.node.parentNoteId ?: return@forEach
        val parent = byId[pId] ?: return@forEach
        val mid = Offset((hit.center.x + parent.center.x) * 0.5f, (hit.center.y + parent.center.y) * 0.5f - 18f)
        val arc = Path().apply {
            moveTo(parent.center.x, parent.center.y)
            quadraticTo(mid.x, mid.y, hit.center.x, hit.center.y)
        }
        val alpha = ((hit.depthZ + parent.depthZ + 2f) * 0.22f).coerceIn(0.14f, 0.72f)
        drawPath(arc, hit.accentColor.copy(alpha = alpha), style = Stroke(width = 2.2f, cap = StrokeCap.Round))
    }

    val sorted = projected.sortedBy { it.depthZ }
    sorted.forEach { hit ->
        val isFront = hit.depthZ >= -0.15f
        drawNodeMedallion(
            node = hit.node,
            center = hit.center,
            radius = hit.radius,
            accent = hit.accentColor.copy(alpha = if (isFront) 1f else 0.45f),
            isSelected = hit.node.noteId == selectedNodeId,
            isRoot = hit.node.noteId == tree.rootNoteId,
            bitmap = if (isFront) hit.node.imageUri?.let { bitmaps["${hit.node.noteId}|$it"] } else null,
            labelPaint = labelPaint,
            zoom = zoom,
            showLabel = isFront,
        )
    }
    return sorted
}

private fun DrawScope.drawNodeMedallion(
    node: IdeaTreeBranchNode,
    center: Offset,
    radius: Float,
    accent: Color,
    isSelected: Boolean,
    isRoot: Boolean,
    bitmap: ImageBitmap?,
    labelPaint: Paint,
    zoom: Float,
    showLabel: Boolean = true,
) {
    // Volumetric soft bloom behind node
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = if (isSelected) 0.50f else 0.28f), Color.Transparent),
            center = center,
            radius = radius * (if (isSelected) 2.0f else 1.65f),
        ),
        radius = radius * (if (isSelected) 2.0f else 1.65f),
        center = center,
    )

    if (bitmap != null) {
        val clipCircle = Path().apply { addOval(Rect(center = center, radius = radius)) }
        clipPath(clipCircle) {
            drawImage(
                image = bitmap,
                dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
                dstSize = IntSize((radius * 2f).roundToInt().coerceAtLeast(1), (radius * 2f).roundToInt().coerceAtLeast(1)),
            )
        }
        drawCircle(
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.88f), accent),
                start = Offset(center.x - radius, center.y - radius),
                end = Offset(center.x + radius, center.y + radius),
            ),
            radius = radius,
            center = center,
            style = Stroke(width = if (isSelected) 3.4f else 2.2f),
        )
    } else {
        // Obsidian glass orb with metallic highlight & mastery core
        drawCircle(Color(0xFF0A1426), radius = radius, center = center)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.52f), accent.copy(alpha = 0.88f), Color(0xFF081224)),
                center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                radius = radius * 1.25f,
            ),
            radius = radius - 1.5f,
            center = center,
        )
        drawCircle(
            color = if (isSelected) Color(0xFFFEF08A) else Color.White.copy(alpha = 0.62f),
            radius = radius,
            center = center,
            style = Stroke(width = if (isSelected) 3.0f else 1.8f),
        )
    }

    // Subtle word-mastery progress ring around medallion
    val progressSweep = ((node.substantiveWords.toFloat() / 300f).coerceIn(0.08f, 1f)) * 360f
    drawArc(
        color = if (isSelected) Color(0xFFFEF08A) else accent,
        startAngle = -90f,
        sweepAngle = progressSweep,
        useCenter = false,
        topLeft = Offset(center.x - radius - 4f, center.y - radius - 4f),
        size = Size((radius + 4f) * 2f, (radius + 4f) * 2f),
        style = Stroke(width = 2.6f, cap = StrokeCap.Round),
    )

    if (showLabel) {
        drawFrostedNodeLabelPill(
            text = node.displayTitle,
            anchorCenterX = center.x,
            topY = center.y + radius + 8f,
            accentColor = accent,
            isSelected = isSelected,
            isRoot = isRoot,
            labelPaint = labelPaint,
            zoom = zoom,
        )
    }
}
