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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine
import com.moryjin.moriyumi.core.model.AttachmentType
import com.moryjin.moriyumi.core.model.IdeaTreeRewardTier
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import com.moryjin.vaelith.desktop.win32.WindowsFileDialogs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object IdeaForestLayoutEngine {
    fun computeNodePositions(
        status: IdeaTreeStatus,
        style: IdeaTreeVisualStyle,
    ): Map<String, Pair<Float, Float>> {
        val nodes = status.nodes
        if (nodes.isEmpty()) return emptyMap()
        val byDepth = nodes.groupBy { it.depth }
        val maxDepth = (nodes.maxOfOrNull { it.depth } ?: 0).coerceAtLeast(1)
        val out = LinkedHashMap<String, Pair<Float, Float>>(nodes.size)

        nodes.forEachIndexed { globalIdx, node ->
            if (node.posX != null && node.posY != null) {
                out[node.noteId] = node.posX!!.coerceIn(0.06f, 0.94f) to node.posY!!.coerceIn(0.06f, 0.94f)
                return@forEachIndexed
            }
            val siblings = byDepth[node.depth].orEmpty()
            val idxInDepth = siblings.indexOfFirst { it.noteId == node.noteId }.coerceAtLeast(0)
            val countInDepth = siblings.size.coerceAtLeast(1)
            val frac = (idxInDepth + 1f) / (countInDepth + 1f)
            val depthFrac = node.depth.toFloat() / maxDepth.toFloat()

            val pos = when (style) {
                IdeaTreeVisualStyle.SKILL_TREE_RPG -> {
                    val x = 0.12f + frac * 0.76f
                    val y = 0.84f - depthFrac * 0.66f
                    x to y
                }
                IdeaTreeVisualStyle.ORGANIC_TREE -> {
                    val spread = 0.14f + depthFrac * 0.34f
                    val x = (0.5f + (frac - 0.5f) * (spread * 2f)).coerceIn(0.10f, 0.90f)
                    val y = (0.85f - depthFrac * 0.64f).coerceIn(0.12f, 0.88f)
                    x to y
                }
                IdeaTreeVisualStyle.PIE_SUNBURST -> {
                    if (node.depth == 0) 0.5f to 0.5f else {
                        val angle = (2.0 * PI * idxInDepth / countInDepth) - PI / 2.0
                        val r = (0.16f + depthFrac * 0.24f).coerceAtMost(0.40f)
                        (0.5f + cos(angle).toFloat() * r) to (0.5f + sin(angle).toFloat() * r)
                    }
                }
                IdeaTreeVisualStyle.INVERTED_PYRAMID -> {
                    val x = 0.12f + frac * 0.76f
                    val y = 0.16f + depthFrac * 0.66f
                    x to y
                }
                IdeaTreeVisualStyle.SPHERE_3D -> {
                    if (node.depth == 0) 0.5f to 0.5f else {
                        val phi = globalIdx * 2.3999632f
                        val r = 0.14f + (globalIdx.toFloat() / nodes.size.coerceAtLeast(1)) * 0.28f
                        (0.5f + cos(phi) * r) to (0.5f + sin(phi) * r * 0.72f)
                    }
                }
            }
            out[node.noteId] = pos.first.coerceIn(0.06f, 0.94f) to pos.second.coerceIn(0.06f, 0.94f)
        }
        return out
    }
}

@Composable
fun IdeaForestStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val summaries by controller.repo.activeSummaries.collectAsState()
    val gamification by controller.repo.gamification.collectAsState()
    val uiScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    var allNotes by remember { mutableStateOf<List<NoteItem>>(emptyList()) }
    LaunchedEffect(summaries) {
        allNotes = controller.repo.getAllActiveNotesOnce(unlockSecrets = false)
    }

    val trees = remember(allNotes, gamification.completedTreeIds) {
        IdeaTreeGrowthEngine.evaluateAllTrees(allNotes, gamification.completedTreeIds.toSet())
    }
    var selectedTreeId by remember { mutableStateOf<String?>(null) }
    val activeTree = trees.firstOrNull { it.treeId == selectedTreeId } ?: trees.firstOrNull()
    var selectedNodeId by remember(activeTree?.treeId) { mutableStateOf(activeTree?.rootNoteId) }
    var dragOffsets by remember(activeTree?.treeId) { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }
    var draggingId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = c.primary)
                    Column {
                        Text("غابة الأفكار (شجرة المهارات RPG و4 أشكال)", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("${trees.size} شجرة نشطة · اسحب أي عقدة لإعادة تموضعها بحرية على السطح الرسومي", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                VaelithPrimaryButton(
                    text = "زراعة شجرة جديدة",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        uiScope.launch {
                            val newTreeId = "tree_${UUID.randomUUID().toString().take(8)}"
                            val root = NoteItem(
                                id = UUID.randomUUID().toString(),
                                title = "شجرة فكرة جديدة ${trees.size + 1}",
                                content = "اكتب نواة الفكرة هنا لتبدأ الشجرة بالنمو وتتفّرع إلى أغصان عميقة.",
                                treeId = newTreeId,
                                treeVisualStyle = IdeaTreeVisualStyle.SKILL_TREE_RPG.name,
                            )
                            controller.repo.upsertNote(root)
                            selectedTreeId = newTreeId
                            selectedNodeId = root.id
                        }
                    },
                )
            }
        }

        if (trees.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(trees, key = { it.treeId }) { tree ->
                    val selected = tree.treeId == activeTree?.treeId
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier.clickable { selectedTreeId = tree.treeId },
                    ) {
                        Text(tree.rootTitle, style = MaterialTheme.typography.labelLarge, color = if (selected) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
        }

        if (activeTree == null) {
            VaelithGlassCard(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("ازرع أول شجرة فكرة لتبدأ بناء غابتك التفاعلية", color = c.muted)
                }
            }
        } else {
            val basePositions = remember(activeTree, activeTree.visualStyle) {
                IdeaForestLayoutEngine.computeNodePositions(activeTree, activeTree.visualStyle)
            }
            val effectivePositions = remember(basePositions, dragOffsets) { basePositions + dragOffsets }
            var nodeBitmaps by remember(activeTree.treeId) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
            val imageUrisKey = activeTree.nodes.map { it.noteId to it.imageUri }
            LaunchedEffect(imageUrisKey) {
                val loaded = withContext(Dispatchers.IO) {
                    val out = LinkedHashMap<String, ImageBitmap>()
                    activeTree.nodes.forEach { node ->
                        val uri = node.imageUri ?: return@forEach
                        val path = controller.resolveAttachmentPath(uri) ?: return@forEach
                        runCatching {
                            val img = ImageIO.read(path.toFile()) ?: return@runCatching
                            out[node.noteId] = img.toComposeImageBitmap()
                        }
                    }
                    out
                }
                nodeBitmaps = loaded
            }

            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                // Main Skia GPU Canvas
                VaelithGlassCard(modifier = Modifier.weight(1.7f).fillMaxHeight(), contentPadding = PaddingValues(14.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IdeaTreeVisualStyle.entries.forEach { style ->
                                val isCurrent = activeTree.visualStyle == style
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isCurrent) c.primary.copy(alpha = 0.22f) else c.surface,
                                    border = BorderStroke(1.dp, if (isCurrent) c.primary else c.border),
                                    modifier = Modifier.clickable {
                                        uiScope.launch {
                                            val root = controller.repo.getNoteById(activeTree.rootNoteId) ?: return@launch
                                            controller.repo.upsertNote(root.copy(treeVisualStyle = style.name))
                                        }
                                    },
                                ) {
                                    Text(style.labelAr, style = MaterialTheme.typography.labelSmall, color = if (isCurrent) c.foreground else c.muted, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.clickable {
                                dragOffsets = emptyMap()
                                uiScope.launch {
                                    activeTree.nodes.forEach { bn ->
                                        val note = controller.repo.getNoteById(bn.noteId) ?: return@forEach
                                        if (note.treeNodePosX != null || note.treeNodePosY != null) {
                                            controller.repo.upsertNote(note.copy(treeNodePosX = null, treeNodePosY = null))
                                        }
                                    }
                                }
                            },
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                Text("توزيع تلقائي", style = MaterialTheme.typography.labelSmall, color = c.muted)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxSize()) {
                        val latestPositions by rememberUpdatedState(effectivePositions)
                        val latestOffsets by rememberUpdatedState(dragOffsets)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(activeTree.treeId) {
                                    detectTapGestures { tap ->
                                        val positions = latestPositions
                                        val hit = positions.entries.minByOrNull { (_, p) ->
                                            hypot((p.first * size.width - tap.x).toDouble(), (p.second * size.height - tap.y).toDouble())
                                        }
                                        if (hit != null) {
                                            val dist = hypot((hit.value.first * size.width - tap.x).toDouble(), (hit.value.second * size.height - tap.y).toDouble())
                                            if (dist <= 44.0) selectedNodeId = hit.key
                                        }
                                    }
                                }
                                .pointerInput(activeTree.treeId) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            val positions = latestPositions
                                            val hit = positions.entries.minByOrNull { (_, p) ->
                                                hypot((p.first * size.width - start.x).toDouble(), (p.second * size.height - start.y).toDouble())
                                            }
                                            if (hit != null && hypot((hit.value.first * size.width - start.x).toDouble(), (hit.value.second * size.height - start.y).toDouble()) <= 44.0) {
                                                draggingId = hit.key
                                                selectedNodeId = hit.key
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            val id = draggingId ?: return@detectDragGestures
                                            change.consume()
                                            val cur = latestPositions[id] ?: return@detectDragGestures
                                            val nx = (cur.first + dragAmount.x / size.width.coerceAtLeast(1)).coerceIn(0.06f, 0.94f)
                                            val ny = (cur.second + dragAmount.y / size.height.coerceAtLeast(1)).coerceIn(0.06f, 0.94f)
                                            dragOffsets = latestOffsets + (id to (nx to ny))
                                        },
                                        onDragEnd = {
                                            val id = draggingId ?: return@detectDragGestures
                                            draggingId = null
                                            val finalPos = latestOffsets[id] ?: return@detectDragGestures
                                            uiScope.launch {
                                                runCatching {
                                                    val note = controller.repo.getNoteById(id) ?: return@runCatching
                                                    controller.repo.upsertNote(note.copy(treeNodePosX = finalPos.first, treeNodePosY = finalPos.second))
                                                }
                                                dragOffsets = dragOffsets - id
                                            }
                                        },
                                        onDragCancel = {
                                            draggingId?.let { id -> dragOffsets = dragOffsets - id }
                                            draggingId = null
                                        },
                                    )
                                },
                        ) {
                            // Style-specific backdrop visuals (Sunburst / Pyramid tiers / 3D Sphere rings)
                            when (activeTree.visualStyle) {
                                IdeaTreeVisualStyle.PIE_SUNBURST -> {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val maxR = minOf(size.width, size.height) * 0.42f
                                    listOf(0.35f, 0.65f, 0.95f).forEachIndexed { i, frac ->
                                        drawCircle(c.primary.copy(alpha = 0.06f + i * 0.02f), radius = maxR * frac, center = Offset(cx, cy), style = Stroke(width = 1.4f))
                                    }
                                    val wedges = activeTree.nodes.count { it.depth == 1 }.coerceAtLeast(3)
                                    val sweep = 360f / wedges
                                    for (w in 0 until wedges) {
                                        drawArc(
                                            color = (if (w % 2 == 0) c.primary else c.success).copy(alpha = 0.07f),
                                            startAngle = w * sweep - 90f,
                                            sweepAngle = sweep - 2f,
                                            useCenter = true,
                                            topLeft = Offset(cx - maxR, cy - maxR),
                                            size = Size(maxR * 2f, maxR * 2f),
                                        )
                                    }
                                }
                                IdeaTreeVisualStyle.INVERTED_PYRAMID -> {
                                    for (tier in 0..3) {
                                        val y = size.height * (0.12f + tier * 0.21f)
                                        val inset = size.width * (0.04f + tier * 0.08f)
                                        drawLine(c.border.copy(alpha = 0.45f), Offset(inset, y), Offset(size.width - inset, y), strokeWidth = 1.2f)
                                    }
                                }
                                IdeaTreeVisualStyle.SPHERE_3D -> {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = minOf(size.width, size.height) * 0.40f
                                    drawCircle(Brush.radialGradient(listOf(c.primary.copy(alpha = 0.14f), Color.Transparent), Offset(cx, cy), r * 1.2f), radius = r * 1.2f, center = Offset(cx, cy))
                                    drawCircle(c.primary.copy(alpha = 0.28f), radius = r, center = Offset(cx, cy), style = Stroke(1.4f))
                                    drawOval(c.secondary.copy(alpha = 0.18f), topLeft = Offset(cx - r, cy - r * 0.38f), size = Size(r * 2f, r * 0.76f), style = Stroke(1.2f))
                                    drawOval(c.secondary.copy(alpha = 0.16f), topLeft = Offset(cx - r * 0.38f, cy - r), size = Size(r * 0.76f, r * 2f), style = Stroke(1.2f))
                                }
                                else -> Unit
                            }

                            // Draw style-adapted branches between parent and child
                            activeTree.nodes.forEach { node ->
                                val parentId = node.parentNoteId ?: return@forEach
                                val p1 = effectivePositions[parentId] ?: return@forEach
                                val p2 = effectivePositions[node.noteId] ?: return@forEach
                                val start = Offset(p1.first * size.width, p1.second * size.height)
                                val end = Offset(p2.first * size.width, p2.second * size.height)
                                val branchColor = when (activeTree.visualStyle) {
                                    IdeaTreeVisualStyle.ORGANIC_TREE -> Color(0xFF9C7248).copy(alpha = 0.78f)
                                    IdeaTreeVisualStyle.SKILL_TREE_RPG -> if (node.substantiveWords >= 45) Color(0xFFF5C469).copy(alpha = 0.75f) else c.primary.copy(alpha = 0.45f)
                                    else -> c.primary.copy(alpha = 0.55f)
                                }
                                val strokeW = if (activeTree.visualStyle == IdeaTreeVisualStyle.ORGANIC_TREE) (5.5f - node.depth * 1.1f).coerceAtLeast(2f) else 3f
                                val ctrl = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f - if (activeTree.visualStyle == IdeaTreeVisualStyle.INVERTED_PYRAMID) -18f else 28f)
                                val path = Path().apply {
                                    moveTo(start.x, start.y)
                                    quadraticTo(ctrl.x, ctrl.y, end.x, end.y)
                                }
                                drawPath(path = path, color = branchColor, style = Stroke(width = strokeW))
                            }

                            // Draw style-specific nodes + real clipped thumbnails + Arabic labels
                            activeTree.nodes.forEach { node ->
                                val pos = effectivePositions[node.noteId] ?: return@forEach
                                val center = Offset(pos.first * size.width, pos.second * size.height)
                                val isRoot = node.parentNoteId == null
                                val isSelected = node.noteId == selectedNodeId
                                val radius = if (isRoot) 32f else 24f
                                val fill = when {
                                    isRoot -> c.primary
                                    node.substantiveWords >= 45 -> c.success
                                    else -> c.surfaceElevated
                                }
                                if (isSelected) {
                                    drawCircle(color = c.primary.copy(alpha = 0.28f), radius = radius + 13f, center = center)
                                }
                                if (activeTree.visualStyle == IdeaTreeVisualStyle.ORGANIC_TREE && !isRoot) {
                                    drawCircle(color = c.success.copy(alpha = 0.18f), radius = radius + 9f, center = center)
                                }

                                val bmp = nodeBitmaps[node.noteId]
                                if (activeTree.visualStyle == IdeaTreeVisualStyle.SKILL_TREE_RPG) {
                                    val hexPath = Path().apply {
                                        for (i in 0 until 6) {
                                            val ang = (i * 60.0 - 30.0) * PI / 180.0
                                            val hx = center.x + (cos(ang) * radius).toFloat()
                                            val hy = center.y + (sin(ang) * radius).toFloat()
                                            if (i == 0) moveTo(hx, hy) else lineTo(hx, hy)
                                        }
                                        close()
                                    }
                                    drawPath(hexPath, color = fill)
                                    if (bmp != null) {
                                        clipPath(hexPath) {
                                            val d = (radius * 2f).roundToInt().coerceAtLeast(1)
                                            drawImage(
                                                image = bmp,
                                                dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
                                                dstSize = IntSize(d, d),
                                            )
                                        }
                                    }
                                    drawPath(hexPath, color = if (isSelected) Color.White else Color(0xFFF5C469).copy(alpha = 0.85f), style = Stroke(width = if (isSelected) 3f else 2f))
                                } else {
                                    drawCircle(color = fill, radius = radius, center = center)
                                    if (bmp != null) {
                                        val circleClip = Path().apply {
                                            addOval(androidx.compose.ui.geometry.Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
                                        }
                                        clipPath(circleClip) {
                                            val d = (radius * 2f).roundToInt().coerceAtLeast(1)
                                            drawImage(
                                                image = bmp,
                                                dstOffset = IntOffset((center.x - radius).roundToInt(), (center.y - radius).roundToInt()),
                                                dstSize = IntSize(d, d),
                                            )
                                        }
                                    }
                                    drawCircle(color = if (isSelected) Color.White else c.border, radius = radius, center = center, style = Stroke(width = if (isSelected) 3f else 1.6f))
                                }
                                val measured = textMeasurer.measure(
                                    text = node.displayTitle.take(18),
                                    style = TextStyle(color = c.foreground, fontSize = 11.sp),
                                )
                                drawText(
                                    textLayoutResult = measured,
                                    topLeft = Offset(center.x - measured.size.width / 2f, center.y + radius + 6f),
                                )
                            }
                        }
                    }
                }

                // Side Details & Actions Panel
                VaelithGlassCard(modifier = Modifier.weight(0.9f).fillMaxHeight(), contentPadding = PaddingValues(16.dp)) {
                    Text(activeTree.rootTitle, style = MaterialTheme.typography.titleMedium, color = c.foreground)
                    Text("${activeTree.stage.labelAr} · ${activeTree.totalSubstantiveWords} / ${activeTree.wordGoal} كلمة · ${activeTree.totalCharacters} حرف", style = MaterialTheme.typography.bodySmall, color = c.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { activeTree.overallProgress }, modifier = Modifier.fillMaxWidth().height(6.dp))
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(activeTree.nextMilestoneHintAr, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    if (activeTree.canClaimReward) {
                        Spacer(modifier = Modifier.height(10.dp))
                        val isGold = activeTree.rewardTier == IdeaTreeRewardTier.GOLD_1000
                        val xpBonus = activeTree.rewardTier.xpBonus
                        VaelithPrimaryButton(
                            text = if (isGold) "استلام مكافأة الإزهار الذهبي (+$xpBonus XP)" else "استلام مكافأة الإزهار الفضي (+$xpBonus XP)",
                            icon = Icons.Rounded.EmojiEvents,
                            onClick = {
                                uiScope.launch {
                                    val stickerId = IdeaTreeGrowthEngine.pickRewardStickerId(
                                        completedCount = gamification.completedTreeIds.size,
                                        isGold = isGold,
                                    )
                                    controller.repo.updateGamification { g ->
                                        if (activeTree.treeId in g.completedTreeIds) g
                                        else g.copy(
                                            totalXp = g.totalXp + xpBonus,
                                            completedTreeIds = (g.completedTreeIds + activeTree.treeId).distinct(),
                                            unlockedStickerIds = (g.unlockedStickerIds + stickerId).distinct(),
                                            unseenAchievementsCount = g.unseenAchievementsCount + 1,
                                        )
                                    }
                                    controller.postStatusMessage("مبارك! استلمت مكافأة الشجرة (+$xpBonus XP وشارة نباتية)")
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else if (activeTree.rewardAlreadyClaimed) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("تم استلام مكافأة إكمال هذه الشجرة بنجاح", style = MaterialTheme.typography.labelSmall, color = c.success)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val targetNode = activeTree.nodes.firstOrNull { it.noteId == selectedNodeId } ?: activeTree.nodes.firstOrNull()
                    if (targetNode != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VaelithPrimaryButton(
                                text = "فتح الملاحظة",
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                onClick = { uiScope.launch { controller.openNote(targetNode.noteId) } },
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.surface,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.clickable {
                                    uiScope.launch {
                                        val branch = NoteItem(
                                            id = UUID.randomUUID().toString(),
                                            title = "غصن جديد من ${targetNode.displayTitle.take(16)}",
                                            content = "",
                                            treeId = activeTree.treeId,
                                            parentNoteId = targetNode.noteId,
                                        )
                                        controller.repo.upsertNote(branch)
                                        selectedNodeId = branch.id
                                    }
                                },
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = c.primary, modifier = Modifier.size(16.dp))
                                    Text("إضافة غصن", style = MaterialTheme.typography.labelLarge, color = c.foreground)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.border),
                            modifier = Modifier.clickable {
                                uiScope.launch {
                                    val img = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        WindowsFileDialogs.pickOpenFile(title = "اختر صورة للعقدة", allowedExtensions = listOf("png", "jpg", "jpeg", "webp"))
                                    } ?: return@launch
                                    val note = controller.repo.getNoteById(targetNode.noteId, unlockSecret = false) ?: return@launch
                                    if (note.isSecretLocked || (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()) {
                                        controller.postStatusMessage("لا يمكن تعديل صورة عقدة سرّية أو مختومة")
                                        return@launch
                                    }
                                    runCatching {
                                        val saved = controller.repo.saveAttachmentFromFile(img, AttachmentType.IMAGE)
                                        controller.repo.upsertNote(note.copy(treeNodeImageUri = saved.uri))
                                        controller.postStatusMessage("تم تعيين صورة العقدة بنجاح")
                                    }.onFailure { err ->
                                        controller.postStatusMessage("تعذّر حفظ صورة العقدة: ${err.message ?: "خطأ غير متوقع"}")
                                    }
                                }
                            },
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = c.secondary, modifier = Modifier.size(16.dp))
                                Text("تعيين صورة للعقدة", style = MaterialTheme.typography.labelMedium, color = c.foreground)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize()) {
                        items(activeTree.nodes, key = { it.noteId }) { bn ->
                            val isSel = bn.noteId == selectedNodeId
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) c.primary.copy(alpha = 0.16f) else c.surfaceElevated,
                                border = BorderStroke(1.dp, if (isSel) c.primary else c.border),
                                modifier = Modifier.fillMaxWidth().clickable { selectedNodeId = bn.noteId },
                            ) {
                                Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(bn.displayTitle, style = MaterialTheme.typography.bodySmall, color = c.foreground)
                                    Text("${bn.substantiveWords} ك", style = MaterialTheme.typography.labelSmall, color = c.muted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
