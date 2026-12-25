package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.graphics.Paint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.GraphEdgeKind
import com.moryjin.moriyumi.core.data.GraphFilter
import com.moryjin.moriyumi.core.data.GraphNode
import com.moryjin.moriyumi.core.data.GraphPhysicsSolver
import com.moryjin.moriyumi.core.data.KnowledgeGraphData
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.PhysicsNodeState
import com.moryjin.moriyumi.core.ui.components.AtelierAmbientOrbBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierDotBackdrop
import com.moryjin.moriyumi.core.ui.components.AtelierEmptyState
import com.moryjin.moriyumi.core.ui.components.AtelierSearchBar
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private class GraphMutableRef<T>(var value: T)

private enum class MindMapViewMode(val labelAr: String) {
    SOLAR_SYSTEM("المجموعة الشمسية"),
    GLOBE_3D("كوكب الروابط"),
    PHYSICS_2D("شبكة 2D"),
}

private data class GlobePoint(
    val noteId: String,
    val title: String,
    val lat: Float,
    val lon: Float,
    val meta: GraphNode,
)

private data class ProjectedGlobeNode(
    val point: GlobePoint,
    val screenX: Float,
    val screenY: Float,
    val depthZ: Float,
    val radius: Float,
)

/**
 * Full-Screen Dual-Mode Knowledge Mind-Map ("خريطة المعرفة"):
 * 1) Black Ops II-Inspired 3D Holographic Rotating Planet ("كوكب 3D"):
 *    Spin the 3D planet freely, tap any note node or orbital waypoint chip, and watch the globe
 *    dramatically rotate & zoom-lock onto that coordinate with curved great-circle orbital arcs
 *    and pulsing tactical lock-on radar rings!
 * 2) Live 2D Force-Directed Spring Physics Graph ("شبكة 2D").
 */
@Composable
fun KnowledgeGraphScreen(
    vm: MoriyumiViewModel,
    onOpenDrawer: () -> Unit,
    onOpenQuickSwitcher: () -> Unit,
    onOpenNote: (String) -> Unit,
) {
    val c = MoriyumiTheme.colors
    var viewMode by remember { mutableStateOf(MindMapViewMode.SOLAR_SYSTEM) }
    var filter by remember { mutableStateOf(GraphFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var resetCounter by remember { mutableIntStateOf(0) }
    var nodeCap by remember { mutableIntStateOf(DEFAULT_GRAPH_NODE_CAP) }

    if (viewMode == MindMapViewMode.SOLAR_SYSTEM) {
        SolarSystemAndEarthScreen(
            vm = vm,
            onOpenDrawer = onOpenDrawer,
            onOpenNote = onOpenNote,
            onOpenKnowledgeGraph = { viewMode = MindMapViewMode.GLOBE_3D },
        )
        return
    }

    val notes by vm.activeNotes.collectAsState()

    // PERF-05 RC1 guard: exclude secret notes and sealed Time Capsules, cap visible nodes, and build graph off the Main thread
    val eligibleNotes = remember(notes) {
        val nowMs = System.currentTimeMillis()
        notes.filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }
    }
    val cappedNotes = remember(eligibleNotes, nodeCap) { eligibleNotes.take(nodeCap) }
    var graphData by remember { mutableStateOf(KnowledgeGraphData(emptyList(), emptyList())) }
    LaunchedEffect(cappedNotes, filter) {
        graphData = withContext(Dispatchers.Default) {
            MoriyumiKnowledgeEngine.buildGraph(cappedNotes, filter = filter)
        }
    }
    val hasMoreNodes = eligibleNotes.size > nodeCap && nodeCap < MAX_GRAPH_NODE_CAP
    val selectedNote = remember(eligibleNotes, selectedNodeId) {
        eligibleNotes.firstOrNull { it.id == selectedNodeId }
    }
    val selectedNodeMeta = remember(graphData, selectedNodeId) {
        graphData.nodes.firstOrNull { it.noteId == selectedNodeId }
    }

    Box(modifier = Modifier.fillMaxSize().background(c.background)) {
        AtelierAmbientOrbBackdrop()
        AtelierDotBackdrop(dotColor = c.primary.copy(alpha = 0.08f))

        Column(modifier = Modifier.fillMaxSize()) {
            AtelierTopBar(
                title = if (viewMode == MindMapViewMode.GLOBE_3D) tr("كوكب المعرفة 3D") else tr("شبكة المعرفة"),
                subtitle = trf(
                    "%1\$s عقدة · %2\$s رابط · %3\$s",
                    graphData.nodes.size,
                    graphData.edges.size,
                    if (viewMode == MindMapViewMode.GLOBE_3D) tr("حرّك الكوكب واختر أي نقطة!") else tr("اسحب أي عقدة!"),
                ),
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
                actions = {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = c.surfaceTint,
                        border = BorderStroke(1.dp, c.primary.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                viewMode = when (viewMode) {
                                    MindMapViewMode.GLOBE_3D -> MindMapViewMode.PHYSICS_2D
                                    MindMapViewMode.PHYSICS_2D -> MindMapViewMode.SOLAR_SYSTEM
                                    MindMapViewMode.SOLAR_SYSTEM -> MindMapViewMode.GLOBE_3D
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = if (viewMode == MindMapViewMode.GLOBE_3D) Icons.Rounded.Public else Icons.Rounded.Hub,
                                contentDescription = tr(viewMode.labelAr),
                                tint = c.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    IconButton(onClick = { resetCounter += 1; selectedNodeId = null }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.CenterFocusStrong, contentDescription = tr("إعادة التوسيط"), tint = c.foreground, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onOpenQuickSwitcher, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Search, contentDescription = tr("انتقال سريع"), tint = c.foreground, modifier = Modifier.size(20.dp))
                    }
                },
            )

            // Search + Filter Row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AtelierSearchBar(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = tr("ابحث عن عقدة للتحليق إليها على الكوكب..."),
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (hasMoreNodes) {
                        item(key = "graph-show-more") {
                            val step = minOf(GRAPH_NODE_CAP_STEP, eligibleNotes.size - nodeCap)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = c.surfaceTint,
                                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { nodeCap = (nodeCap + GRAPH_NODE_CAP_STEP).coerceAtMost(MAX_GRAPH_NODE_CAP) },
                            ) {
                                Text(
                                    text = trf("عرض المزيد (+%1\$s · %2\$s/%3\$s)", step, cappedNotes.size, eligibleNotes.size),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.secondary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    items(GraphFilter.entries) { f ->
                        val active = f == filter
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) c.primary else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    filter = f
                                    nodeCap = DEFAULT_GRAPH_NODE_CAP
                                },
                        ) {
                            Text(
                                text = tr(f.labelAr),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) c.onPrimary else c.foreground,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (graphData.nodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    AtelierEmptyState(
                        title = tr("لا توجد عقد في هذا العرض"),
                        subtitle = tr("اربط ملاحظاتك باستخدام [[اسم الملاحظة]] أو الوسوم #وسم لتنمو خريطتك المعرفية هنا."),
                    )
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AnimatedContent(
                        targetState = viewMode,
                        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                        label = "mindMapModeSwitch",
                    ) { mode ->
                        if (mode == MindMapViewMode.GLOBE_3D) {
                            TacticalGlobeGraphCanvas(
                                graphData = graphData,
                                selectedNodeId = selectedNodeId,
                                highlightQuery = searchQuery.trim(),
                                resetTrigger = resetCounter,
                                onSelectNode = { selectedNodeId = it },
                                onDoubleTapNode = { onOpenNote(it) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            InteractivePhysicsGraphCanvas(
                                graphData = graphData,
                                selectedNodeId = selectedNodeId,
                                highlightQuery = searchQuery.trim(),
                                resetTrigger = resetCounter,
                                onSelectNode = { selectedNodeId = it },
                                onDoubleTapNode = { onOpenNote(it) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Bottom Overlay: Black Ops II Orbital Waypoint Selector + Locked-On Inspector Card
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(bottom = 116.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Tactical Waypoint Strip — tap any note chip to spin the 3D globe directly to it!
                        if (viewMode == MindMapViewMode.GLOBE_3D) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(graphData.nodes.take(18), key = { "wp-${it.noteId}" }) { node ->
                                    val locked = node.noteId == selectedNodeId
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (locked) c.primary else c.surface.copy(alpha = 0.88f),
                                        border = BorderStroke(1.dp, if (locked) c.primary else c.border),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable { selectedNodeId = node.noteId },
                                    ) {
                                        Text(
                                            text = node.title.take(20),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (locked) c.onPrimary else c.foreground,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = selectedNote != null && selectedNodeMeta != null,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            enter = slideInVertically(MoriyumiMotion.snappySpring()) { it / 2 } + fadeIn(tween(180)),
                            exit = slideOutVertically(tween(150)) { it / 2 } + fadeOut(tween(140)),
                        ) {
                            val note = selectedNote ?: return@AnimatedVisibility
                            val meta = selectedNodeMeta ?: return@AnimatedVisibility
                            val backlinksCount = remember(eligibleNotes, note.id) {
                                MoriyumiKnowledgeEngine.findBacklinks(note, eligibleNotes).size
                            }
                            val outgoingCount = remember(note.content) {
                                MoriyumiKnowledgeEngine.extractWikiLinks(note.content).size
                            }
                            AtelierCard(
                                containerColor = c.surface.copy(alpha = 0.96f),
                                borderColor = c.primary.copy(alpha = 0.6f),
                                contentPadding = PaddingValues(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.title.ifBlank { tr("بدون عنوان") },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = c.foreground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AtelierChip(label = trf("%1\$s اتصال", meta.connectionCount))
                                            AtelierChip(
                                                label = trf("%1\$s صادر · %2\$s خلفي", outgoingCount, backlinksCount),
                                                containerColor = c.secondarySoft,
                                                contentColor = c.secondary,
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = { onOpenNote(note.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(tr("فتح"))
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

/**
 * Black Ops II-Inspired 3D Holographic Rotating Planet Mind-Map!
 * - Maps notes onto a Fibonacci 3D sphere with glowing wireframe latitude/longitude grid.
 * - Curved 3D orbital great-circle arcs connect [[WikiLinks]] with traveling radar photons.
 * - Smooth spring fly-to rotation & tactical lock-on radar reticle when selecting any note!
 */
@Composable
fun TacticalGlobeGraphCanvas(
    graphData: KnowledgeGraphData,
    selectedNodeId: String?,
    onSelectNode: (String?) -> Unit,
    onDoubleTapNode: (String) -> Unit,
    modifier: Modifier = Modifier,
    highlightQuery: String = "",
    resetTrigger: Int = 0,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val yaw = remember { Animatable(0.4f) }
    val pitch = remember { Animatable(-0.22f) }
    val zoom = remember { Animatable(1.0f) }
    var isDragging by remember { mutableStateOf(false) }

    // Distribute notes evenly on a 3D unit sphere via Golden-Angle Fibonacci lattice
    val globePoints = remember(graphData.nodes) {
        val n = graphData.nodes.size.coerceAtLeast(1)
        val goldenAngle = (PI * (3.0 - sqrt(5.0))).toFloat()
        graphData.nodes.mapIndexed { idx, node ->
            val y = if (n == 1) 0f else 1f - ((idx + 0.5f) / n.toFloat()) * 2f
            val clampedY = y.coerceIn(-0.82f, 0.82f)
            val lat = kotlin.math.asin(clampedY)
            val lon = (idx * goldenAngle) % (2f * PI.toFloat())
            GlobePoint(node.noteId, node.title, lat, lon, node)
        }
    }
    val pointById = remember(globePoints) { globePoints.associateBy { it.noteId } }

    // Black Ops II Fly-To Lock-On Animation whenever selectedNodeId changes!
    LaunchedEffect(selectedNodeId, globePoints) {
        val target = selectedNodeId?.let { pointById[it] }
        if (target != null) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val targetYaw = -target.lon
            val targetPitch = -target.lat.coerceIn(-1.05f, 1.05f)
            val twoPi = (2.0 * PI).toFloat()
            var deltaYaw = (targetYaw - yaw.value) % twoPi
            if (deltaYaw > PI) deltaYaw -= twoPi
            if (deltaYaw < -PI) deltaYaw += twoPi
            val shortestYaw = yaw.value + deltaYaw

            if (reduceMotion) {
                yaw.snapTo(shortestYaw)
                pitch.snapTo(targetPitch)
                zoom.snapTo(1.16f)
            } else {
                launch { yaw.animateTo(shortestYaw, spring(dampingRatio = 0.82f, stiffness = 120f)) }
                launch { pitch.animateTo(targetPitch, spring(dampingRatio = 0.82f, stiffness = 120f)) }
                launch { zoom.animateTo(1.18f, spring(dampingRatio = 0.85f, stiffness = 140f)) }
            }
        } else if (!reduceMotion) {
            launch { zoom.animateTo(1.0f, spring(dampingRatio = 0.9f, stiffness = 160f)) }
        }
    }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            launch { yaw.animateTo(0.4f, spring(dampingRatio = 0.88f, stiffness = 140f)) }
            launch { pitch.animateTo(-0.22f, spring(dampingRatio = 0.88f, stiffness = 140f)) }
            launch { zoom.animateTo(1.0f, spring(dampingRatio = 0.88f, stiffness = 140f)) }
        }
    }

    // Gentle ambient planet orbit when idle and no node is locked
    LaunchedEffect(selectedNodeId, isDragging, reduceMotion) {
        if (reduceMotion || selectedNodeId != null || isDragging) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            val ns = withFrameNanos { it }
            if (lastNs != 0L) {
                val dtSec = ((ns - lastNs) / 1_000_000_000f).coerceAtMost(0.05f)
                yaw.snapTo(yaw.value + dtSec * 0.22f)
            }
            lastNs = ns
        }
    }

    // Tactical radar pulse & traveling orbital arc photon
    val radarPhase = if (reduceMotion) {
        0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "bo2Radar")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
            label = "radarPulse",
        )
        v
    }

    val labelPaint = remember(c.foreground) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c.foreground.toArgb()
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
    }

    val latestProjectedRef = remember { GraphMutableRef<List<ProjectedGlobeNode>>(emptyList()) }

    val reusableGlobeArcPath = remember { Path() }
    val globeSharedTagDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) }

    Canvas(
        modifier = modifier
            .pointerInput(globePoints) {
                detectTapGestures(
                    onTap = { tap ->
                        val frontHit = latestProjectedRef.value
                            .filter { it.depthZ > -0.15f }
                            .minByOrNull { hypot((it.screenX - tap.x).toDouble(), (it.screenY - tap.y).toDouble()) }
                        if (frontHit != null && hypot((frontHit.screenX - tap.x).toDouble(), (frontHit.screenY - tap.y).toDouble()) <= frontHit.radius + 32f) {
                            onSelectNode(frontHit.point.noteId)
                        } else {
                            onSelectNode(null)
                        }
                    },
                    onDoubleTap = { tap ->
                        val frontHit = latestProjectedRef.value
                            .filter { it.depthZ > -0.15f }
                            .minByOrNull { hypot((it.screenX - tap.x).toDouble(), (it.screenY - tap.y).toDouble()) }
                        if (frontHit != null && hypot((frontHit.screenX - tap.x).toDouble(), (frontHit.screenY - tap.y).toDouble()) <= frontHit.radius + 32f) {
                            onDoubleTapNode(frontHit.point.noteId)
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            yaw.snapTo(yaw.value + dragAmount.x * 0.0065f)
                            pitch.snapTo((pitch.value + dragAmount.y * 0.0065f).coerceIn(-1.25f, 1.25f))
                        }
                    },
                )
            },
    ) {
        val cx = size.width / 2f
        val cy = size.height * 0.44f
        val globeR = (size.minDimension * 0.37f) * zoom.value

        val cyaw = cos(yaw.value)
        val syaw = sin(yaw.value)
        val cpitch = cos(pitch.value)
        val spitch = sin(pitch.value)

        fun project3D(lat: Float, lon: Float, altitude: Float = 1f): Triple<Float, Float, Float> {
            val clat = cos(lat)
            val x0 = clat * sin(lon) * altitude
            val y0 = sin(lat) * altitude
            val z0 = clat * cos(lon) * altitude

            // Rotate around Y (yaw)
            val x1 = x0 * cyaw + z0 * syaw
            val z1 = -x0 * syaw + z0 * cyaw
            // Rotate around X (pitch)
            val y2 = y0 * cpitch - z1 * spitch
            val z2 = y0 * spitch + z1 * cpitch

            val sx = cx + x1 * globeR
            val sy = cy - y2 * globeR
            return Triple(sx, sy, z2)
        }

        // 1. Deep Atmospheric Outer Halo + Planet Sphere Core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    c.primary.copy(alpha = 0.24f),
                    c.secondary.copy(alpha = 0.08f),
                    Color.Transparent,
                ),
                center = Offset(cx, cy),
                radius = globeR * 1.42f,
            ),
            radius = globeR * 1.42f,
            center = Offset(cx, cy),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    c.surfaceElevated.copy(alpha = 0.94f),
                    c.surface.copy(alpha = 0.96f),
                    c.background.copy(alpha = 0.98f),
                ),
                center = Offset(cx - globeR * 0.25f, cy - globeR * 0.28f),
                radius = globeR * 1.15f,
            ),
            radius = globeR,
            center = Offset(cx, cy),
        )
        drawCircle(
            color = c.primary.copy(alpha = 0.45f),
            radius = globeR,
            center = Offset(cx, cy),
            style = Stroke(width = 2.2f),
        )

        // 2. Holographic Latitude Parallels & Longitude Meridians (Black Ops II Grid)
        val latSteps = listOf(-60f, -30f, 0f, 30f, 60f)
        latSteps.forEach { deg ->
            val latRad = (deg * PI / 180.0).toFloat()
            val segments = 48
            for (s in 0 until segments) {
                val lon1 = (s.toFloat() / segments) * 2f * PI.toFloat()
                val lon2 = ((s + 1).toFloat() / segments) * 2f * PI.toFloat()
                val (x1, y1, z1) = project3D(latRad, lon1)
                val (x2, y2, z2) = project3D(latRad, lon2)
                val front = (z1 + z2) * 0.5f > 0f
                drawLine(
                    color = (if (deg == 0f) c.primary else c.secondary).copy(alpha = if (front) 0.24f else 0.06f),
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = if (deg == 0f && front) 1.8f else 1.0f,
                )
            }
        }
        val lonCount = 12
        for (m in 0 until lonCount) {
            val lonRad = (m.toFloat() / lonCount) * 2f * PI.toFloat()
            val segments = 32
            for (s in 0 until segments) {
                val lat1 = (-PI / 2.0 + (s.toDouble() / segments) * PI).toFloat()
                val lat2 = (-PI / 2.0 + ((s + 1).toDouble() / segments) * PI).toFloat()
                val (x1, y1, z1) = project3D(lat1, lonRad)
                val (x2, y2, z2) = project3D(lat2, lonRad)
                val front = (z1 + z2) * 0.5f > 0f
                drawLine(
                    color = c.primary.copy(alpha = if (front) 0.20f else 0.05f),
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = 1.0f,
                )
            }
        }

        // 3. Curved 3D Orbital Great-Circle Arcs connecting WikiLinks & Shared Tags (zero-allocation Path)
        graphData.edges.forEach { edge ->
            val pA = pointById[edge.fromId] ?: return@forEach
            val pB = pointById[edge.toId] ?: return@forEach
            val isHighlighted = selectedNodeId != null && (edge.fromId == selectedNodeId || edge.toId == selectedNodeId)
            val arcColor = if (edge.kind == GraphEdgeKind.WIKILINK) c.primary else c.secondary
            reusableGlobeArcPath.rewind()
            val arcSteps = 16
            var visibleDepthSum = 0f
            var photonPos: Offset? = null
            val photonStep = (radarPhase * arcSteps).toInt().coerceIn(0, arcSteps)

            for (s in 0..arcSteps) {
                val t = s.toFloat() / arcSteps
                val lat = pA.lat + (pB.lat - pA.lat) * t
                var dLon = pB.lon - pA.lon
                if (dLon > PI) dLon -= (2f * PI.toFloat())
                if (dLon < -PI) dLon += (2f * PI.toFloat())
                val lon = pA.lon + dLon * t
                val lift = 1f + sin(t * PI).toFloat() * (if (edge.kind == GraphEdgeKind.WIKILINK) 0.26f else 0.14f)
                val (sx, sy, sz) = project3D(lat, lon, altitude = lift)
                visibleDepthSum += sz
                if (s == 0) reusableGlobeArcPath.moveTo(sx, sy) else reusableGlobeArcPath.lineTo(sx, sy)
                if (s == photonStep) photonPos = Offset(sx, sy)
            }
            val avgDepth = visibleDepthSum / (arcSteps + 1)
            val alpha = when {
                isHighlighted -> 0.92f
                avgDepth > 0f -> if (edge.kind == GraphEdgeKind.WIKILINK) 0.52f else 0.28f
                else -> 0.08f
            }
            drawPath(
                path = reusableGlobeArcPath,
                color = arcColor.copy(alpha = alpha),
                style = Stroke(
                    width = if (isHighlighted) 3.4f else 1.8f,
                    pathEffect = if (edge.kind == GraphEdgeKind.SHARED_TAG) globeSharedTagDash else null,
                ),
            )
            if (isHighlighted && photonPos != null && !reduceMotion) {
                drawCircle(color = Color.White, radius = 4.2f, center = photonPos)
                drawCircle(color = arcColor.copy(alpha = 0.5f), radius = 9f, center = photonPos)
            }
        }

        // 4. Depth-Sorted 3D Nodes + Tactical Black Ops II Lock-On Reticle
        val projected = globePoints.map { gp ->
            val (sx, sy, sz) = project3D(gp.lat, gp.lon, altitude = 1.02f)
            val baseR = 9f + (gp.meta.connectionCount.coerceAtMost(7) * 1.9f) + if (gp.meta.isPinned) 2.5f else 0f
            val depthScale = (0.62f + ((sz + 1f) * 0.28f)).coerceIn(0.55f, 1.25f)
            ProjectedGlobeNode(gp, sx, sy, sz, baseR * depthScale)
        }.sortedBy { it.depthZ }

        latestProjectedRef.value = projected

        projected.forEach { item ->
            val isSelected = item.point.noteId == selectedNodeId
            val isMatch = highlightQuery.isNotBlank() && item.point.title.contains(highlightQuery, ignoreCase = true)
            val isFront = item.depthZ > -0.1f
            val alpha = when {
                isSelected || isMatch -> 1f
                isFront -> (0.55f + item.depthZ * 0.45f).coerceIn(0.45f, 1f)
                else -> 0.16f
            }
            val color = when {
                isMatch -> c.success
                isSelected -> c.primary
                item.point.meta.isDaily -> c.secondary
                item.point.meta.isPinned -> c.primary
                else -> c.primary.copy(alpha = 0.9f)
            }.copy(alpha = alpha)

            val center = Offset(item.screenX, item.screenY)

            // Tactical Black Ops II Rotating Lock-On Reticle & Pulsing Sonar Ring on Selected Node!
            if (isSelected) {
                val pulseR = item.radius * (2.2f + radarPhase * 1.8f)
                drawCircle(
                    color = c.primary.copy(alpha = (1f - radarPhase) * 0.65f),
                    radius = pulseR,
                    center = center,
                    style = Stroke(width = 2.4f),
                )
                val reticleR = item.radius * 2.15f
                drawCircle(
                    color = c.secondary.copy(alpha = 0.85f),
                    radius = reticleR,
                    center = center,
                    style = Stroke(width = 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), radarPhase * 44f)),
                )
                // Four tactical crosshair ticks
                val tickLen = 9f
                drawLine(c.primary, Offset(center.x - reticleR - tickLen, center.y), Offset(center.x - reticleR + 2f, center.y), 2.5f)
                drawLine(c.primary, Offset(center.x + reticleR - 2f, center.y), Offset(center.x + reticleR + tickLen, center.y), 2.5f)
                drawLine(c.primary, Offset(center.x, center.y - reticleR - tickLen), Offset(center.x, center.y - reticleR + 2f), 2.5f)
                drawLine(c.primary, Offset(center.x, center.y + reticleR - 2f), Offset(center.x, center.y + reticleR + tickLen), 2.5f)
            }

            if (isFront || isSelected || isMatch) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = 0.42f), Color.Transparent),
                        center = center,
                        radius = item.radius * 2.4f,
                    ),
                    radius = item.radius * 2.4f,
                    center = center,
                )
            }
            drawCircle(color = color, radius = item.radius, center = center)
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.45f),
                radius = item.radius * 0.36f,
                center = Offset(center.x - item.radius * 0.2f, center.y - item.radius * 0.2f),
            )

            if (isFront || isSelected || isMatch) {
                labelPaint.textSize = if (isSelected) 27f else 22f
                labelPaint.alpha = (alpha * 245f).toInt().coerceIn(40, 255)
                val shortLabel = if (item.point.title.length > 16) item.point.title.take(15) + "…" else item.point.title
                drawContext.canvas.nativeCanvas.drawText(
                    shortLabel,
                    center.x,
                    center.y + item.radius + 24f,
                    labelPaint,
                )
            }
        }
    }
}

/**
 * Reusable 2D Interactive Force-Directed Physics Canvas (used in 2D Mind-Map Mode & Local Mini-Graph).
 */
@Composable
fun InteractivePhysicsGraphCanvas(
    graphData: KnowledgeGraphData,
    selectedNodeId: String?,
    onSelectNode: (String?) -> Unit,
    onDoubleTapNode: (String) -> Unit,
    modifier: Modifier = Modifier,
    highlightQuery: String = "",
    resetTrigger: Int = 0,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current

    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var draggedNodeId by remember { mutableStateOf<String?>(null) }
    var renderedNodes by remember { mutableStateOf<List<PhysicsNodeState>>(emptyList()) }
    var physicsWakeTrigger by remember { mutableIntStateOf(0) }
    var lastGraphNodeIds by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(draggedNodeId) {
        if (draggedNodeId != null) physicsWakeTrigger += 1
    }

    // PERF-05 RC1 guard: run initial layout + force simulation strictly off the Main thread, stop once settled,
    // and wake cleanly on node drag without resetting existing coordinates.
    LaunchedEffect(graphData, reduceMotion, physicsWakeTrigger) {
        val currentIds = graphData.nodes.map { it.noteId }
        val isSameTopology = currentIds == lastGraphNodeIds && renderedNodes.size == graphData.nodes.size
        val working = if (isSameTopology) {
            renderedNodes.map { it.copy() }.toMutableList()
        } else {
            lastGraphNodeIds = currentIds
            val prevMap = renderedNodes.associateBy { it.id }
            withContext(Dispatchers.Default) {
                val layout = GraphPhysicsSolver.createInitialLayout(graphData.nodes, prevMap).toMutableList()
                val warmupSteps = if (reduceMotion) 40 else 24
                repeat(warmupSteps) {
                    GraphPhysicsSolver.step(layout, graphData.edges)
                }
                layout
            }
        }
        renderedNodes = working.map { it.copy() }
        if (reduceMotion || working.size <= 1) return@LaunchedEffect

        var idleFrames = 0
        var totalTicks = 0
        while (true) {
            withFrameNanos { }
            val activeDrag = draggedNodeId
            if (activeDrag != null) {
                val draggedPos = renderedNodes.firstOrNull { it.id == activeDrag }
                val target = working.firstOrNull { it.id == activeDrag }
                if (draggedPos != null && target != null) {
                    target.x = draggedPos.x
                    target.y = draggedPos.y
                    target.vx = 0f
                    target.vy = 0f
                }
            }
            val (energy, snapshot) = withContext(Dispatchers.Default) {
                val e = GraphPhysicsSolver.step(
                    nodes = working,
                    edges = graphData.edges,
                    draggedNodeId = activeDrag,
                )
                e to working.map { it.copy() }
            }
            renderedNodes = snapshot
            totalTicks++
            if (activeDrag == null) {
                if (energy < 0.08f) {
                    idleFrames++
                    if (idleFrames >= 15) break
                } else {
                    idleFrames = 0
                }
                if (totalTicks >= MAX_PHYSICS_SETTLE_TICKS) break
            } else {
                idleFrames = 0
                totalTicks = 0
            }
        }
    }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0) {
            panOffset = Offset.Zero
            zoom = 1f
        }
    }

    val pulsePhase = if (reduceMotion) {
        0.5f
    } else {
        val inf = rememberInfiniteTransition(label = "graphPulse")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
            label = "edgeSignal",
        )
        v
    }

    val nodeMetaById = remember(graphData.nodes) { graphData.nodes.associateBy { it.noteId } }
    val connectedToSelected = remember(graphData.edges, selectedNodeId) {
        if (selectedNodeId == null) {
            emptySet()
        } else {
            buildSet {
                add(selectedNodeId)
                graphData.edges.forEach { e ->
                    if (e.fromId == selectedNodeId) add(e.toId)
                    if (e.toId == selectedNodeId) add(e.fromId)
                }
            }
        }
    }

    val canvasCenterRef = remember { GraphMutableRef(Offset.Zero) }

    val labelPaint = remember(c.foreground) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c.foreground.toArgb()
            textSize = 28f
            textAlign = Paint.Align.CENTER
        }
    }
    val sharedTagDash2d = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }

    val latestZoom by androidx.compose.runtime.rememberUpdatedState(zoom)
    val latestPanOffset by androidx.compose.runtime.rememberUpdatedState(panOffset)

    Canvas(
        modifier = modifier
            .pointerInput(graphData) {
                detectTapGestures(
                    onTap = { tap ->
                        val z = latestZoom
                        val pan = latestPanOffset
                        val worldX = (tap.x - canvasCenterRef.value.x - pan.x) / z
                        val worldY = (tap.y - canvasCenterRef.value.y - pan.y) / z
                        val hit = renderedNodes.minByOrNull { hypot((it.x - worldX).toDouble(), (it.y - worldY).toDouble()) }
                        if (hit != null && hypot((hit.x - worldX).toDouble(), (hit.y - worldY).toDouble()) <= hit.radius + 26f) {
                            onSelectNode(hit.id)
                        } else {
                            onSelectNode(null)
                        }
                    },
                    onDoubleTap = { tap ->
                        val z = latestZoom
                        val pan = latestPanOffset
                        val worldX = (tap.x - canvasCenterRef.value.x - pan.x) / z
                        val worldY = (tap.y - canvasCenterRef.value.y - pan.y) / z
                        val hit = renderedNodes.minByOrNull { hypot((it.x - worldX).toDouble(), (it.y - worldY).toDouble()) }
                        if (hit != null && hypot((hit.x - worldX).toDouble(), (hit.y - worldY).toDouble()) <= hit.radius + 26f) {
                            onDoubleTapNode(hit.id)
                        }
                    },
                )
            }
            .pointerInput(graphData) {
                detectDragGestures(
                    onDragStart = { start ->
                        val z = latestZoom
                        val pan = latestPanOffset
                        val worldX = (start.x - canvasCenterRef.value.x - pan.x) / z
                        val worldY = (start.y - canvasCenterRef.value.y - pan.y) / z
                        val hit = renderedNodes.minByOrNull { hypot((it.x - worldX).toDouble(), (it.y - worldY).toDouble()) }
                        if (hit != null && hypot((hit.x - worldX).toDouble(), (hit.y - worldY).toDouble()) <= hit.radius + 30f) {
                            draggedNodeId = hit.id
                            onSelectNode(hit.id)
                        } else {
                            draggedNodeId = null
                        }
                    },
                    onDragEnd = { draggedNodeId = null },
                    onDragCancel = { draggedNodeId = null },
                    onDrag = { change, dragAmount ->
                        val dId = draggedNodeId
                        if (dId != null) {
                            change.consume()
                            val z = latestZoom
                            renderedNodes = renderedNodes.map { node ->
                                if (node.id == dId) {
                                    node.copy(x = node.x + dragAmount.x / z, y = node.y + dragAmount.y / z)
                                } else {
                                    node
                                }
                            }
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    if (draggedNodeId == null) {
                        zoom = (zoom * zoomChange).coerceIn(0.42f, 2.8f)
                        panOffset += pan
                    }
                }
            },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        canvasCenterRef.value = center
        val nodesSnapshot = renderedNodes
        val posMap = HashMap<String, Offset>(nodesSnapshot.size * 2)
        nodesSnapshot.forEach { n ->
            posMap[n.id] = Offset(
                x = center.x + panOffset.x + n.x * zoom,
                y = center.y + panOffset.y + n.y * zoom,
            )
        }

        val cullMargin = 64f
        val minVisX = -cullMargin
        val maxVisX = size.width + cullMargin
        val minVisY = -cullMargin
        val maxVisY = size.height + cullMargin

        graphData.edges.forEach { edge ->
            val p1 = posMap[edge.fromId] ?: return@forEach
            val p2 = posMap[edge.toId] ?: return@forEach
            // Viewport Culling: skip edges whose bounding box is completely outside visible canvas
            if ((p1.x < minVisX && p2.x < minVisX) || (p1.x > maxVisX && p2.x > maxVisX) ||
                (p1.y < minVisY && p2.y < minVisY) || (p1.y > maxVisY && p2.y > maxVisY)
            ) {
                return@forEach
            }
            val isHighlighted = selectedNodeId != null && (edge.fromId == selectedNodeId || edge.toId == selectedNodeId)
            val dimmed = selectedNodeId != null && !isHighlighted
            val baseColor = if (edge.kind == GraphEdgeKind.WIKILINK) c.primary else c.secondary
            val alpha = when {
                isHighlighted -> 0.88f
                dimmed -> 0.14f
                edge.kind == GraphEdgeKind.WIKILINK -> 0.45f
                else -> 0.28f
            }
            drawLine(
                color = baseColor.copy(alpha = alpha),
                start = p1,
                end = p2,
                strokeWidth = (if (isHighlighted) 3.2f else if (edge.kind == GraphEdgeKind.WIKILINK) 2f else 1.4f) * zoom.coerceIn(0.75f, 1.4f),
                pathEffect = if (edge.kind == GraphEdgeKind.SHARED_TAG) sharedTagDash2d else null,
            )
            if (isHighlighted && !reduceMotion) {
                val px = p1.x + (p2.x - p1.x) * pulsePhase
                val py = p1.y + (p2.y - p1.y) * pulsePhase
                drawCircle(
                    color = baseColor,
                    radius = 4.6f * zoom.coerceIn(0.8f, 1.3f),
                    center = Offset(px, py),
                )
            }
        }

        nodesSnapshot.forEach { n ->
            val pos = posMap[n.id] ?: return@forEach
            // Viewport Culling: skip off-screen nodes
            if (pos.x < minVisX || pos.x > maxVisX || pos.y < minVisY || pos.y > maxVisY) return@forEach
            val meta = nodeMetaById[n.id] ?: return@forEach
            val isSelected = n.id == selectedNodeId
            val isMatch = highlightQuery.isNotBlank() && meta.title.contains(highlightQuery, ignoreCase = true)
            val isNeighbor = n.id in connectedToSelected
            val dimmed = (selectedNodeId != null && !isNeighbor) || (highlightQuery.isNotBlank() && !isMatch)

            val nodeColor = when {
                isMatch -> c.success
                isSelected -> c.primary
                meta.isDaily -> c.secondary
                meta.isPinned -> c.primary
                meta.connectionCount > 0 -> c.primary.copy(alpha = 0.86f)
                else -> c.muted
            }.copy(alpha = if (dimmed) 0.28f else 1f)

            val scaledRadius = n.radius * zoom.coerceIn(0.65f, 1.65f)

            // Level-of-Detail (LOD): skip decorative halos when zoomed far out unless focused/matched
            if (isSelected || isMatch || (meta.connectionCount >= 2 && zoom >= 0.62f)) {
                val haloFactor = if (isSelected && !reduceMotion) 2.2f + pulsePhase * 0.8f else 2.1f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(nodeColor.copy(alpha = if (isSelected) 0.42f else 0.22f), Color.Transparent),
                        center = pos,
                        radius = scaledRadius * haloFactor,
                    ),
                    radius = scaledRadius * haloFactor,
                    center = pos,
                )
            }

            drawCircle(color = nodeColor, radius = scaledRadius, center = pos)
            drawCircle(
                color = Color.White.copy(alpha = if (dimmed) 0.1f else 0.35f),
                radius = scaledRadius * 0.38f,
                center = Offset(pos.x - scaledRadius * 0.22f, pos.y - scaledRadius * 0.22f),
            )

            // Level-of-Detail (LOD): show labels when zoomed in, or for selected/matched nodes
            if (isSelected || isMatch || ((!dimmed && zoom >= 0.62f) || zoom > 1.15f)) {
                labelPaint.textSize = (24f * zoom.coerceIn(0.75f, 1.2f))
                labelPaint.alpha = if (dimmed) 90 else 235
                val shortLabel = if (meta.title.length > 18) meta.title.take(17) + "…" else meta.title
                drawContext.canvas.nativeCanvas.drawText(
                    shortLabel,
                    pos.x,
                    pos.y + scaledRadius + (24f * zoom.coerceIn(0.8f, 1.15f)),
                    labelPaint,
                )
            }
        }
    }
}

private const val DEFAULT_GRAPH_NODE_CAP = 120
private const val GRAPH_NODE_CAP_STEP = 120
private const val MAX_GRAPH_NODE_CAP = 600
private const val MAX_PHYSICS_SETTLE_TICKS = 180
