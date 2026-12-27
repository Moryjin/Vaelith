package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.data.GraphEdge
import com.moryjin.moriyumi.core.data.GraphEdgeKind
import com.moryjin.moriyumi.core.data.GraphFilter
import com.moryjin.moriyumi.core.data.GraphNode
import com.moryjin.moriyumi.core.data.GraphPhysicsSolver
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.PhysicsNodeState
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.LocalReduceMotion
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithIconPill
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class CappedKnowledgeGraph(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>,
    val totalNoteCount: Int,
    val wasCapped: Boolean,
)

data class SettledPhysicsResult(
    val positions: List<PhysicsNodeState>,
    val stepsRun: Int,
    val finalEnergy: Float,
)

data class Projected3DPoint(
    val screenX: Float,
    val screenY: Float,
    val depthZ: Float,
    val scale: Float,
)

/**
 * Pure-Kotlin 3D Tactical Knowledge Globe projection (ported from Android KnowledgeGraphScreen).
 */
object TacticalGlobeProjection {
    private const val GOLDEN_ANGLE = 2.399963229728653

    fun fibonacciSpherePoint(index: Int, total: Int): Triple<Float, Float, Float> {
        val n = total.coerceAtLeast(1)
        val y = 1.0 - (2.0 * (index + 0.5) / n.toDouble())
        val r = sqrt((1.0 - y * y).coerceAtLeast(0.0))
        val theta = GOLDEN_ANGLE * index
        val x = cos(theta) * r
        val z = sin(theta) * r
        return Triple(x.toFloat(), y.toFloat(), z.toFloat())
    }

    fun project3D(
        nx: Float,
        ny: Float,
        nz: Float,
        yawRad: Float,
        pitchRad: Float,
        radius: Float,
        centerX: Float,
        centerY: Float,
    ): Projected3DPoint {
        val cy = cos(yawRad.toDouble())
        val sy = sin(yawRad.toDouble())
        val cp = cos(pitchRad.toDouble())
        val sp = sin(pitchRad.toDouble())

        val x1 = nx * cy - nz * sy
        val z1 = nx * sy + nz * cy
        val y2 = ny * cp - z1 * sp
        val z2 = ny * sp + z1 * cp

        val fov = 3.2
        val persp = (fov / (fov - z2)).coerceIn(0.45, 1.85)
        return Projected3DPoint(
            screenX = centerX + (x1 * radius * persp).toFloat(),
            screenY = centerY + (y2 * radius * persp).toFloat(),
            depthZ = z2.toFloat(),
            scale = persp.toFloat(),
        )
    }
}

object KnowledgeGraphEngine {
    const val DEFAULT_MAX_NODES = 250

    fun buildCappedGraph(
        notes: List<NoteItem>,
        filter: GraphFilter = GraphFilter.ALL,
        maxNodes: Int = DEFAULT_MAX_NODES,
    ): CappedKnowledgeGraph {
        val nowMs = System.currentTimeMillis()
        val visible = notes.filter {
            !it.isTrashed && !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs
        }
        val ranked = visible.sortedWith(
            compareByDescending<NoteItem> { it.isPinned }
                .thenByDescending { it.updatedAtMs },
        )
        val wasCapped = ranked.size > maxNodes
        val slice = if (wasCapped) ranked.take(maxNodes) else ranked
        val raw = MoriyumiKnowledgeEngine.buildGraph(slice, filter)
        val finalNodes = if (raw.nodes.size > maxNodes) raw.nodes.take(maxNodes) else raw.nodes
        val keptIds = finalNodes.mapTo(HashSet()) { it.noteId }
        val finalEdges = raw.edges.filter { it.fromId in keptIds && it.toId in keptIds }
        return CappedKnowledgeGraph(
            nodes = finalNodes,
            edges = finalEdges,
            totalNoteCount = visible.size,
            wasCapped = wasCapped || raw.nodes.size > maxNodes,
        )
    }

    fun runPhysicsUntilSettled(
        nodes: List<GraphNode>,
        edges: List<GraphEdge>,
        maxSteps: Int = 220,
        settleThreshold: Float = 0.25f,
    ): SettledPhysicsResult {
        val states = GraphPhysicsSolver.createInitialLayout(nodes)
        var energy = Float.MAX_VALUE
        var steps = 0
        while (steps < maxSteps && energy > settleThreshold) {
            energy = GraphPhysicsSolver.step(states, edges)
            steps += 1
        }
        return SettledPhysicsResult(positions = states, stepsRun = steps, finalEnergy = energy)
    }
}

@Composable
fun KnowledgeGraphStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val summaries by controller.repo.activeSummaries.collectAsState()
    val uiScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    var filter by remember { mutableStateOf(GraphFilter.ALL) }
    var globe3DMode by remember { mutableStateOf(true) }
    var graphData by remember { mutableStateOf<CappedKnowledgeGraph?>(null) }
    var settledNodes by remember { mutableStateOf<List<PhysicsNodeState>>(emptyList()) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableStateOf(1f) }
    var globeYaw by remember { mutableStateOf(0.35f) }
    var globePitch by remember { mutableStateOf(0.24f) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(globe3DMode, reduceMotion) {
        if (!globe3DMode || reduceMotion) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dt = ((ns - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    globeYaw += dt * 0.14f
                }
                lastNs = ns
            }
        }
    }

    LaunchedEffect(summaries, filter) {
        val computed = withContext(Dispatchers.Default) {
            val all = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
            val capped = KnowledgeGraphEngine.buildCappedGraph(all, filter)
            val settled = KnowledgeGraphEngine.runPhysicsUntilSettled(capped.nodes, capped.edges)
            capped to settled.positions
        }
        graphData = computed.first
        settledNodes = computed.second
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, tint = c.primary)
                    Column {
                        Text("الشبكة المعرفية التفاعلية (Knowledge Graph)", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        val info = graphData?.let {
                            val capNote = if (it.wasCapped) " (سقف الأداء 250 عقدة)" else ""
                            "${it.nodes.size} عقدة · ${it.edges.size} رابط$capNote"
                        } ?: "جاري حساب الفيزياء..."
                        Text(info, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (globe3DMode) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (globe3DMode) c.primary else c.border),
                        modifier = Modifier.clickable { globe3DMode = !globe3DMode },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = if (globe3DMode) c.primary else c.muted, modifier = Modifier.width(15.dp))
                            Text(if (globe3DMode) "كرة 3D تكتيكية" else "شبكة 2D فيزيائية", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                        }
                    }
                    GraphFilter.entries.forEach { gf ->
                        val active = gf == filter
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable { filter = gf },
                        ) {
                            Text(gf.labelAr, style = MaterialTheme.typography.labelMedium, color = if (active) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                    VaelithIconPill(icon = Icons.Rounded.ZoomIn, contentDescription = "تكبير", onClick = { zoom = (zoom * 1.2f).coerceAtMost(3f) })
                    VaelithIconPill(icon = Icons.Rounded.ZoomOut, contentDescription = "تصغير", onClick = { zoom = (zoom / 1.2f).coerceAtLeast(0.35f) })
                }
            }
        }

        VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
            val g = graphData
            if (g == null || settledNodes.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("اربط ملاحظاتك عبر [[روابط معرفية]] أو #وسوم لترى شبكتك تنبض بالحياة", color = c.muted)
                }
            } else {
                val nodeById = remember(g.nodes) { g.nodes.associateBy { it.noteId } }
                val posById = remember(settledNodes) { settledNodes.associateBy { it.id } }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (globe3DMode) {
                        val spherePoints = remember(g.nodes) {
                            g.nodes.mapIndexed { idx, node ->
                                node.noteId to TacticalGlobeProjection.fibonacciSpherePoint(idx, g.nodes.size)
                            }.toMap()
                        }
                        val latestYaw by androidx.compose.runtime.rememberUpdatedState(globeYaw)
                        val latestPitch by androidx.compose.runtime.rememberUpdatedState(globePitch)
                        val latestZoom by androidx.compose.runtime.rememberUpdatedState(zoom)
                        val latestSpherePoints by androidx.compose.runtime.rememberUpdatedState(spherePoints)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures { change, drag ->
                                        change.consume()
                                        globeYaw += drag.x * 0.0065f
                                        globePitch = (globePitch + drag.y * 0.0055f).coerceIn(-1.25f, 1.25f)
                                    }
                                }
                                .pointerInput(g.nodes) {
                                    detectTapGestures { tap ->
                                        val cx = size.width / 2f
                                        val cy = size.height / 2f
                                        val r = (minOf(size.width, size.height) * 0.36f * latestZoom).coerceIn(90f, 460f)
                                        val hit = g.nodes.mapNotNull { n ->
                                            val sp = latestSpherePoints[n.noteId] ?: return@mapNotNull null
                                            val pr = TacticalGlobeProjection.project3D(sp.first, sp.second, sp.third, latestYaw, latestPitch, r, cx, cy)
                                            val d = hypot((pr.screenX - tap.x).toDouble(), (pr.screenY - tap.y).toDouble())
                                            if (d <= 22.0) Triple(n.noteId, d, pr.depthZ) else null
                                        }.maxByOrNull { it.third }
                                        if (hit != null) selectedNodeId = hit.first
                                    }
                                },
                        ) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val radius = (minOf(size.width, size.height) * 0.36f * zoom).coerceIn(90f, 460f)

                            // Tactical holographic sphere aura & graticule
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(c.primary.copy(alpha = 0.16f), Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = radius * 1.35f,
                                ),
                                radius = radius * 1.35f,
                                center = Offset(cx, cy),
                            )
                            drawCircle(color = c.primary.copy(alpha = 0.38f), radius = radius, center = Offset(cx, cy), style = Stroke(width = 1.6f))
                            // Latitude & Longitude wireframe rings
                            for (latDeg in listOf(-45, 0, 45)) {
                                val latRad = latDeg * PI / 180.0
                                val ringPath = Path()
                                var started = false
                                for (step in 0..48) {
                                    val lonRad = step * 2.0 * PI / 48.0
                                    val nx = (cos(latRad) * cos(lonRad)).toFloat()
                                    val ny = sin(latRad).toFloat()
                                    val nz = (cos(latRad) * sin(lonRad)).toFloat()
                                    val pr = TacticalGlobeProjection.project3D(nx, ny, nz, globeYaw, globePitch, radius, cx, cy)
                                    if (!started) { ringPath.moveTo(pr.screenX, pr.screenY); started = true } else { ringPath.lineTo(pr.screenX, pr.screenY) }
                                }
                                drawPath(ringPath, color = c.primary.copy(alpha = if (latDeg == 0) 0.24f else 0.12f), style = Stroke(width = 1f))
                            }
                            for (lonIdx in 0 until 6) {
                                val lonRad = lonIdx * PI / 3.0
                                val merPath = Path()
                                var started = false
                                for (step in 0..48) {
                                    val theta = step * 2.0 * PI / 48.0
                                    val nx = (cos(theta) * cos(lonRad)).toFloat()
                                    val ny = sin(theta).toFloat()
                                    val nz = (cos(theta) * sin(lonRad)).toFloat()
                                    val pr = TacticalGlobeProjection.project3D(nx, ny, nz, globeYaw, globePitch, radius, cx, cy)
                                    if (!started) { merPath.moveTo(pr.screenX, pr.screenY); started = true } else { merPath.lineTo(pr.screenX, pr.screenY) }
                                }
                                drawPath(merPath, color = c.secondary.copy(alpha = 0.10f), style = Stroke(width = 1f))
                            }

                            val projectedMap = g.nodes.associate { n ->
                                val sp = spherePoints[n.noteId] ?: Triple(0f, 0f, 1f)
                                n.noteId to TacticalGlobeProjection.project3D(sp.first, sp.second, sp.third, globeYaw, globePitch, radius, cx, cy)
                            }

                            // Curved tactical arcs between linked nodes
                            g.edges.forEach { edge ->
                                val pa = projectedMap[edge.fromId] ?: return@forEach
                                val pb = projectedMap[edge.toId] ?: return@forEach
                                val avgDepth = ((pa.depthZ + pb.depthZ) * 0.5f + 1f) * 0.5f
                                val alpha = (0.14f + avgDepth * 0.55f).coerceIn(0.10f, 0.72f)
                                val edgeColor = if (edge.kind == GraphEdgeKind.WIKILINK) c.primary.copy(alpha = alpha) else c.secondary.copy(alpha = alpha * 0.55f)
                                val midX = (pa.screenX + pb.screenX) / 2f + ((pa.screenX + pb.screenX) / 2f - cx) * 0.18f
                                val midY = (pa.screenY + pb.screenY) / 2f + ((pa.screenY + pb.screenY) / 2f - cy) * 0.18f
                                val arc = Path().apply {
                                    moveTo(pa.screenX, pa.screenY)
                                    quadraticTo(midX, midY, pb.screenX, pb.screenY)
                                }
                                drawPath(arc, color = edgeColor, style = Stroke(width = if (edge.kind == GraphEdgeKind.WIKILINK) 1.9f else 1.1f))
                            }

                            // Painter's algorithm depth-sorted nodes
                            g.nodes.sortedBy { projectedMap[it.noteId]?.depthZ ?: 0f }.forEach { meta ->
                                val pr = projectedMap[meta.noteId] ?: return@forEach
                                val depthAlpha = ((pr.depthZ + 1.15f) / 2.15f).coerceIn(0.22f, 1f)
                                val isSelected = meta.noteId == selectedNodeId
                                val nodeRadius = ((6.5f + (meta.connectionCount.coerceAtMost(8) * 1.4f)) * pr.scale).coerceIn(4f, 24f)
                                val pos = Offset(pr.screenX, pr.screenY)

                                if (isSelected || meta.connectionCount >= 3) {
                                    drawCircle(
                                        color = (if (meta.isPinned) Color(0xFFF5C469) else c.primary).copy(alpha = 0.25f * depthAlpha),
                                        radius = nodeRadius + 9f,
                                        center = pos,
                                    )
                                }
                                drawCircle(
                                    color = (if (meta.isPinned) Color(0xFFF5C469) else c.primary).copy(alpha = depthAlpha),
                                    radius = nodeRadius,
                                    center = pos,
                                )
                                drawCircle(
                                    color = (if (isSelected) Color.White else c.border).copy(alpha = depthAlpha),
                                    radius = nodeRadius,
                                    center = pos,
                                    style = Stroke(width = if (isSelected) 2.2f else 1.2f),
                                )
                                if (pr.depthZ > -0.15f && (isSelected || meta.connectionCount >= 1 || g.nodes.size <= 30)) {
                                    val layout = textMeasurer.measure(
                                        text = meta.title.take(18),
                                        style = TextStyle(color = c.foreground.copy(alpha = depthAlpha), fontSize = 11.sp),
                                    )
                                    drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y + nodeRadius + 4f))
                                }
                            }
                        }
                    } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    panOffset += dragAmount
                                }
                            }
                            .pointerInput(settledNodes, panOffset, zoom) {
                                detectTapGestures { tap ->
                                    val cx = size.width / 2f + panOffset.x
                                    val cy = size.height / 2f + panOffset.y
                                    val hit = settledNodes.minByOrNull { n ->
                                        hypot((cx + n.x * zoom - tap.x).toDouble(), (cy + n.y * zoom - tap.y).toDouble())
                                    }
                                    if (hit != null) {
                                        val dist = hypot((cx + hit.x * zoom - tap.x).toDouble(), (cy + hit.y * zoom - tap.y).toDouble())
                                        if (dist <= (hit.radius * zoom + 16f)) {
                                            selectedNodeId = hit.id
                                        }
                                    }
                                }
                            },
                    ) {
                        val cx = size.width / 2f + panOffset.x
                        val cy = size.height / 2f + panOffset.y

                        g.edges.forEach { edge ->
                            val a = posById[edge.fromId] ?: return@forEach
                            val b = posById[edge.toId] ?: return@forEach
                            val color = if (edge.kind == GraphEdgeKind.WIKILINK) c.primary.copy(alpha = 0.5f) else c.secondary.copy(alpha = 0.22f)
                            drawLine(
                                color = color,
                                start = Offset(cx + a.x * zoom, cy + a.y * zoom),
                                end = Offset(cx + b.x * zoom, cy + b.y * zoom),
                                strokeWidth = if (edge.kind == GraphEdgeKind.WIKILINK) 2f else 1.2f,
                            )
                        }

                        settledNodes.forEach { st ->
                            val meta = nodeById[st.id] ?: return@forEach
                            val center = Offset(cx + st.x * zoom, cy + st.y * zoom)
                            val r = (st.radius * zoom).coerceIn(6f, 40f)
                            val isSelected = st.id == selectedNodeId
                            if (isSelected) {
                                drawCircle(color = c.primary.copy(alpha = 0.25f), radius = r + 10f, center = center)
                            }
                            drawCircle(
                                color = if (meta.isPinned) Color(0xFFF5C469) else c.primary,
                                radius = r,
                                center = center,
                            )
                            drawCircle(color = c.border, radius = r, center = center, style = Stroke(width = 1.5f))
                            if (zoom >= 0.75f || isSelected || meta.connectionCount >= 2) {
                                val layout = textMeasurer.measure(
                                    text = meta.title.take(18),
                                    style = TextStyle(color = c.foreground, fontSize = 11.sp),
                                )
                                drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y + r + 4f))
                            }
                        }
                    }
                    }

                    // Floating Selected Node Card
                    val selMeta = selectedNodeId?.let { nodeById[it] }
                    if (selMeta != null) {
                        VaelithGlassCard(
                            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).width(300.dp),
                            containerColor = c.surfaceElevated,
                            contentPadding = PaddingValues(14.dp),
                        ) {
                            Text(selMeta.title, style = MaterialTheme.typography.titleSmall, color = c.foreground)
                            Text("${selMeta.connectionCount} رابط · ${selMeta.wordCount} كلمة", style = MaterialTheme.typography.labelSmall, color = c.muted)
                            Spacer(modifier = Modifier.height(10.dp))
                            VaelithPrimaryButton(
                                text = "فتح الملاحظة في تبويب",
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                onClick = { uiScope.launch { controller.openNote(selMeta.noteId) } },
                            )
                        }
                    }
                }
            }
        }
    }
}
