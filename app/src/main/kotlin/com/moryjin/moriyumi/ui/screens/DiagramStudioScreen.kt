package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moryjin.moriyumi.MoriyumiNoteTools
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.MoriyumiDiagramEngine
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramNodeShape
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private val DIAGRAM_COLORS = listOf("#F2B84B", "#5CD6C0", "#A882FF", "#F472B6", "#38BDF8", "#34D399")

/**
 * Moriyumi v5.0 — Interactive Flowchart & Diagram Studio (Excalidraw / Obsidian Canvas Style):
 * Drag nodes freely, link with labeled arrows, zoom/pan, save to Room v4, and export crisp PNGs!
 */
@Composable
fun DiagramStudioScreen(
    vm: MoriyumiViewModel,
    onOpenNote: (String) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val c = MoriyumiTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val diagrams by vm.diagrams.collectAsState()
    val vaultNotes by vm.activeSummaries.collectAsState()
    var activeDiagramId by remember { mutableStateOf<String?>(null) }
    var workingDoc by remember { mutableStateOf<DiagramDocument?>(null) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var connectSourceId by remember { mutableStateOf<String?>(null) }
    var pendingEdgeToId by remember { mutableStateOf<String?>(null) }
    var edgeLabelInput by remember { mutableStateOf("") }

    var showNewDiagramDialog by remember { mutableStateOf(false) }
    var newDiagramTitle by remember { mutableStateOf("") }
    var showAddNodeDialog by remember { mutableStateOf(false) }
    var nodeLabelInput by remember { mutableStateOf("") }
    var nodeShapeInput by remember { mutableStateOf(DiagramNodeShape.PROCESS) }
    var nodeColorInput by remember { mutableStateOf(DIAGRAM_COLORS.first()) }
    var nodeLinkedNoteIdInput by remember { mutableStateOf<String?>(null) }
    var editingNodeId by remember { mutableStateOf<String?>(null) }

    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var draggingNodeId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteDiagram by remember { mutableStateOf<DiagramDocument?>(null) }

    androidx.activity.compose.BackHandler(enabled = workingDoc != null) {
        workingDoc = null
        activeDiagramId = null
    }

    LaunchedEffect(activeDiagramId, diagrams) {
        val targetId = activeDiagramId ?: return@LaunchedEffect
        val found = diagrams.firstOrNull { it.id == targetId }
        if (found != null && workingDoc?.id != found.id) {
            workingDoc = found
            panX = 0f
            panY = 0f
            zoom = 1f
            selectedNodeId = null
            connectSourceId = null
        }
    }

    fun commitDoc(next: DiagramDocument) {
        workingDoc = next
        vm.saveDiagram(next)
    }

    Column(modifier = Modifier.fillMaxSize().background(c.background)) {
        val cur = workingDoc
        AtelierTopBar(
            title = cur?.title ?: tr("استوديو الخطاطات"),
            subtitle = if (cur != null) trf("%1\$s عقدة · %2\$s سهم", cur.nodes.size, cur.edges.size) else tr("خطاطات ومخططات انسيابية دون إنترنت"),
            onBack = if (cur != null) {
                { workingDoc = null; activeDiagramId = null }
            } else {
                onBack
            },
            actions = {
                if (cur != null) {
                    val exportScope = rememberCoroutineScope()
                    IconButton(onClick = {
                        val snapshot = cur
                        exportScope.launch {
                            val res = withContext(Dispatchers.IO) {
                                MoriyumiNoteTools.exportDiagramToPngFile(context, snapshot)
                            }
                            res.onSuccess { file ->
                                vm.markExternalPickerOrShareInFlight()
                                MoriyumiNoteTools.shareCacheFile(context, file, "image/png", tr("تصدير ومشاركة الخطاطة كصورة PNG"))
                                    .onFailure {
                                        Toast.makeText(context, tr("تعذر تصدير الصورة"), Toast.LENGTH_SHORT).show()
                                    }
                            }.onFailure {
                                Toast.makeText(context, tr("تعذر تصدير الصورة"), Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(Icons.Rounded.Share, contentDescription = tr("تصدير PNG"), tint = c.primary)
                    }
                } else if (diagrams.isNotEmpty()) {
                    Button(
                        onClick = { showNewDiagramDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("خطاطة جديدة"), style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
        )

        if (cur == null) {
            if (diagrams.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 112.dp), contentAlignment = Alignment.Center) {
                    AtelierCard(contentPadding = PaddingValues(24.dp), borderColor = c.primary.copy(alpha = 0.45f)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = c.primary, modifier = Modifier.size(44.dp))
                            Text(tr("صانع الخطاطات والمخططات الانسيابية"), style = MaterialTheme.typography.headlineSmall, color = c.foreground, textAlign = TextAlign.Center)
                            Text(
                                tr("أضف عُقداً بأشكال متعددة (فكرة، قرار، بداية/نهاية، ملاحظة)، اسحبها بحرية على اللوحة، اربطها بأسهم مُعنونة، وصدّرها كصورة PNG عالية الدقة."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.muted,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = { showNewDiagramDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Text(tr("إنشاء أول خطاطة الآن"))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(diagrams, key = { it.id }) { d ->
                        AtelierCard(
                            onClick = {
                                if (workingDoc?.id != d.id) {
                                    panX = 0f
                                    panY = 0f
                                    zoom = 1f
                                    selectedNodeId = null
                                    connectSourceId = null
                                }
                                activeDiagramId = d.id
                                workingDoc = d
                            },
                            contentPadding = PaddingValues(16.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.title, style = MaterialTheme.typography.titleMedium, color = c.foreground)
                                    Text(trf("%1\$s عقدة · %2\$s رابط سهمي", d.nodes.size, d.edges.size), style = MaterialTheme.typography.bodySmall, color = c.muted)
                                }
                                IconButton(onClick = { pendingDeleteDiagram = d }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = tr("حذف الخطاطة"), tint = c.error)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Live Canvas Toolbar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    Button(
                        onClick = {
                            editingNodeId = null
                            nodeLabelInput = ""
                            nodeShapeInput = DiagramNodeShape.PROCESS
                            nodeLinkedNoteIdInput = null
                            showAddNodeDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("عقدة"))
                    }
                }
                item {
                    val isLinking = connectSourceId != null
                    OutlinedButton(
                        onClick = {
                            if (selectedNodeId != null) {
                                connectSourceId = if (isLinking) null else selectedNodeId
                                if (!isLinking) {
                                    Toast.makeText(context, tr("اضغط على العقدة الهدف لرسم السهم"), Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, tr("حدّد عقدة بالضغط عليها أولاً ثم اضغط ربط"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        border = BorderStroke(1.dp, if (isLinking) c.secondary else c.border),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, tint = if (isLinking) c.secondary else c.foreground, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isLinking) tr("اختر الهدف...") else tr("ربط بسهم"), color = if (isLinking) c.secondary else c.foreground)
                    }
                }
                if (selectedNodeId != null) {
                    val selectedNode = cur.nodes.firstOrNull { it.id == selectedNodeId }
                    val linkedTargetId = selectedNode?.linkedNoteId
                    if (!linkedTargetId.isNullOrBlank()) {
                        item {
                            Button(
                                onClick = { onOpenNote(linkedTargetId) },
                                colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tr("فتح الملاحظة"))
                            }
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                val sel = cur.nodes.firstOrNull { it.id == selectedNodeId } ?: return@OutlinedButton
                                editingNodeId = sel.id
                                nodeLabelInput = sel.label
                                nodeShapeInput = sel.shape
                                nodeColorInput = sel.colorHex
                                nodeLinkedNoteIdInput = sel.linkedNoteId
                                showAddNodeDialog = true
                            },
                            border = BorderStroke(1.dp, c.border),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, tint = c.foreground, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("تعديل"), color = c.foreground)
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = {
                                val idToDel = selectedNodeId ?: return@OutlinedButton
                                commitDoc(MoriyumiDiagramEngine.deleteNode(cur, idToDel))
                                selectedNodeId = null
                                connectSourceId = null
                            },
                            border = BorderStroke(1.dp, c.error.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("حذف"), color = c.error)
                        }
                    }
                }
                item {
                    IconButton(onClick = { zoom = (zoom * 1.18f).coerceAtMost(2.2f) }) {
                        Icon(Icons.Rounded.ZoomIn, contentDescription = tr("تكبير"), tint = c.foreground)
                    }
                }
                item {
                    IconButton(onClick = { zoom = (zoom / 1.18f).coerceAtLeast(0.5f) }) {
                        Icon(Icons.Rounded.ZoomOut, contentDescription = tr("تصغير"), tint = c.foreground)
                    }
                }
                item {
                    IconButton(onClick = { panX = 0f; panY = 0f; zoom = 1f }) {
                        Icon(Icons.Rounded.CenterFocusStrong, contentDescription = tr("توسيط"), tint = c.secondary)
                    }
                }
            }

            // Interactive 60fps Pan/Zoom/Drag Flowchart Canvas
            val latestDoc by rememberUpdatedState(cur)
            val latestZoom by rememberUpdatedState(zoom)
            val latestPanX by rememberUpdatedState(panX)
            val latestPanY by rememberUpdatedState(panY)
            val latestConnectSource by rememberUpdatedState(connectSourceId)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0D1022)),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(cur.id) {
                            detectTapGestures { tap ->
                                val z = latestZoom
                                val cx = size.width / 2f + latestPanX
                                val cy = size.height / 2f + latestPanY
                                val hit = latestDoc.nodes.lastOrNull { n ->
                                    val nx = cx + n.x * z
                                    val ny = cy + n.y * z
                                    abs(tap.x - nx) <= 84f * z && abs(tap.y - ny) <= 34f * z
                                }
                                if (hit != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val src = latestConnectSource
                                    if (src != null && src != hit.id) {
                                        pendingEdgeToId = hit.id
                                        edgeLabelInput = ""
                                    } else {
                                        selectedNodeId = hit.id
                                    }
                                } else {
                                    selectedNodeId = null
                                    connectSourceId = null
                                }
                            }
                        }
                        .pointerInput(cur.id, zoom) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val cx = size.width / 2f + panX
                                    val cy = size.height / 2f + panY
                                    val hit = latestDoc.nodes.lastOrNull { n ->
                                        val nx = cx + n.x * zoom
                                        val ny = cy + n.y * zoom
                                        abs(start.x - nx) <= 88f * zoom && abs(start.y - ny) <= 38f * zoom
                                    }
                                    draggingNodeId = hit?.id
                                    if (hit != null) selectedNodeId = hit.id
                                },
                                onDragEnd = {
                                    val dragged = draggingNodeId
                                    draggingNodeId = null
                                    if (dragged != null) {
                                        workingDoc?.let { d ->
                                            val node = d.nodes.firstOrNull { it.id == dragged }
                                            if (node != null) {
                                                commitDoc(MoriyumiDiagramEngine.moveNode(d, dragged, node.x, node.y, snapToGrid = true))
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    val dragged = draggingNodeId
                                    draggingNodeId = null
                                    if (dragged != null) {
                                        workingDoc?.let { d ->
                                            val node = d.nodes.firstOrNull { it.id == dragged }
                                            if (node != null) {
                                                commitDoc(MoriyumiDiagramEngine.moveNode(d, dragged, node.x, node.y, snapToGrid = true))
                                            }
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val dragged = draggingNodeId
                                    if (dragged != null) {
                                        workingDoc?.let { d ->
                                            val node = d.nodes.firstOrNull { it.id == dragged }
                                            if (node != null) {
                                                workingDoc = MoriyumiDiagramEngine.moveNode(
                                                    d,
                                                    dragged,
                                                    node.x + dragAmount.x / zoom,
                                                    node.y + dragAmount.y / zoom,
                                                    snapToGrid = false,
                                                )
                                            }
                                        }
                                    } else {
                                        panX += dragAmount.x
                                        panY += dragAmount.y
                                    }
                                },
                            )
                        },
                ) {
                    val w = size.width
                    val h = size.height
                    val cx = w / 2f + panX
                    val cy = h / 2f + panY

                    // Subtle Excalidraw-style dot grid
                    val step = 36f * zoom
                    if (step >= 14f) {
                        var gx = ((cx % step) + step) % step
                        while (gx < w) {
                            var gy = ((cy % step) + step) % step
                            while (gy < h) {
                                drawCircle(color = Color(0xFF252D4A), radius = 1.6f, center = Offset(gx, gy))
                                gy += step
                            }
                            gx += step
                        }
                    }

                    val docNow = workingDoc ?: cur
                    val nodeById = docNow.nodes.associateBy { it.id }

                    // Draw edges with arrowheads & labels
                    val edgeLabelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.parseColor("#F2B84B")
                        textSize = (24f * zoom).coerceIn(16f, 36f)
                        textAlign = android.graphics.Paint.Align.CENTER
                    }
                    docNow.edges.forEach { edge ->
                        val from = nodeById[edge.fromNodeId] ?: return@forEach
                        val to = nodeById[edge.toNodeId] ?: return@forEach
                        val x1 = cx + from.x * zoom
                        val y1 = cy + from.y * zoom
                        val x2 = cx + to.x * zoom
                        val y2 = cy + to.y * zoom
                        drawLine(
                            color = Color(0xFF9AA6C8),
                            start = Offset(x1, y1),
                            end = Offset(x2, y2),
                            strokeWidth = 3f * zoom,
                        )
                        val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                        val mx = (x1 + x2) / 2f
                        val my = (y1 + y2) / 2f
                        val aLen = 14f * zoom
                        val arrowPath = Path().apply {
                            moveTo(mx + (cos(ang) * aLen).toFloat(), my + (sin(ang) * aLen).toFloat())
                            lineTo(mx + (cos(ang + 2.4) * aLen).toFloat(), my + (sin(ang + 2.4) * aLen).toFloat())
                            lineTo(mx + (cos(ang - 2.4) * aLen).toFloat(), my + (sin(ang - 2.4) * aLen).toFloat())
                            close()
                        }
                        drawPath(arrowPath, color = Color(0xFFF2B84B))
                        if (edge.label.isNotBlank()) {
                            drawContext.canvas.nativeCanvas.drawText(edge.label, mx, my - 10f * zoom, edgeLabelPaint)
                        }
                    }

                    // Draw nodes
                    val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = (26f * zoom).coerceIn(18f, 40f)
                        textAlign = android.graphics.Paint.Align.CENTER
                        isFakeBoldText = true
                    }
                    docNow.nodes.forEach { node ->
                        val nx = cx + node.x * zoom
                        val ny = cy + node.y * zoom
                        val halfW = 84f * zoom
                        val halfH = 30f * zoom
                        val accent = Color(runCatching { android.graphics.Color.parseColor(node.colorHex) }.getOrDefault(android.graphics.Color.parseColor("#A882FF")))
                        val isSelected = node.id == selectedNodeId || node.id == connectSourceId
                        val fill = Color(0xFF181E38)
                        val strokeW = if (isSelected) 4.5f * zoom else 2.6f * zoom

                        when (node.shape) {
                            DiagramNodeShape.DECISION -> {
                                val diamond = Path().apply {
                                    moveTo(nx, ny - halfH - 12f * zoom)
                                    lineTo(nx + halfW + 10f * zoom, ny)
                                    lineTo(nx, ny + halfH + 12f * zoom)
                                    lineTo(nx - halfW - 10f * zoom, ny)
                                    close()
                                }
                                drawPath(diamond, color = fill)
                                drawPath(diamond, color = if (isSelected) Color.White else accent, style = Stroke(width = strokeW))
                            }
                            DiagramNodeShape.START_END -> {
                                drawRoundRect(
                                    color = fill,
                                    topLeft = Offset(nx - halfW, ny - halfH),
                                    size = Size(halfW * 2f, halfH * 2f),
                                    cornerRadius = CornerRadius(halfH, halfH),
                                )
                                drawRoundRect(
                                    color = if (isSelected) Color.White else accent,
                                    topLeft = Offset(nx - halfW, ny - halfH),
                                    size = Size(halfW * 2f, halfH * 2f),
                                    cornerRadius = CornerRadius(halfH, halfH),
                                    style = Stroke(width = strokeW),
                                )
                            }
                            else -> {
                                drawRoundRect(
                                    color = fill,
                                    topLeft = Offset(nx - halfW, ny - halfH),
                                    size = Size(halfW * 2f, halfH * 2f),
                                    cornerRadius = CornerRadius(16f * zoom, 16f * zoom),
                                )
                                drawRoundRect(
                                    color = if (isSelected) Color.White else accent,
                                    topLeft = Offset(nx - halfW, ny - halfH),
                                    size = Size(halfW * 2f, halfH * 2f),
                                    cornerRadius = CornerRadius(16f * zoom, 16f * zoom),
                                    style = Stroke(width = strokeW),
                                )
                            }
                        }
                        drawContext.canvas.nativeCanvas.drawText(node.label.take(18), nx, ny + 8f * zoom, textPaint)
                    }
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    if (showNewDiagramDialog) {
        AlertDialog(
            onDismissRequest = { showNewDiagramDialog = false },
            containerColor = c.surface,
            title = { Text(tr("إنشاء خطاطة جديدة"), color = c.foreground) },
            text = {
                OutlinedTextField(
                    value = newDiagramTitle,
                    onValueChange = { newDiagramTitle = it },
                    label = { Text(tr("اسم الخطاطة")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val t = newDiagramTitle.trim().ifBlank { tr("خطاطة أفكار") }
                        showNewDiagramDialog = false
                        newDiagramTitle = ""
                        scope.launch {
                            val id = vm.createNewDiagram(t)
                            activeDiagramId = id
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("إنشاء")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewDiagramDialog = false }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }

    if (showAddNodeDialog && workingDoc != null) {
        AlertDialog(
            onDismissRequest = { showAddNodeDialog = false },
            containerColor = c.surface,
            title = { Text(if (editingNodeId != null) tr("تعديل العقدة") else tr("إضافة عقدة للخطاطة"), color = c.foreground) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nodeLabelInput,
                        onValueChange = { nodeLabelInput = it },
                        label = { Text(tr("نص العقدة")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(DiagramNodeShape.entries) { sh ->
                            val active = nodeShapeInput == sh
                            Surface(
                                onClick = { nodeShapeInput = sh },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) c.primary else c.surfaceElevated,
                            ) {
                                Text(
                                    tr(sh.labelAr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) c.onPrimary else c.foreground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DIAGRAM_COLORS.forEach { hex ->
                            val col = Color(android.graphics.Color.parseColor(hex))
                            Surface(
                                onClick = { nodeColorInput = hex },
                                shape = RoundedCornerShape(50),
                                color = col,
                                border = if (nodeColorInput == hex) BorderStroke(2.5.dp, Color.White) else null,
                                modifier = Modifier.size(28.dp),
                            ) {}
                        }
                    }
                    if (nodeShapeInput == DiagramNodeShape.VAULT_LINK) {
                        val linkableNotes = remember(vaultNotes) {
                            val nowMs = System.currentTimeMillis()
                            vaultNotes.filter { !it.isSecretLocked && (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs }.take(20)
                        }
                        if (linkableNotes.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(linkableNotes, key = { it.id }) { summary ->
                                    val chosen = nodeLinkedNoteIdInput == summary.id
                                    val label = summary.title.ifBlank { summary.excerpt.take(24).ifBlank { summary.id.take(6) } }
                                    Surface(
                                        onClick = {
                                            nodeLinkedNoteIdInput = if (chosen) null else summary.id
                                            if (!chosen && nodeLabelInput.isBlank()) nodeLabelInput = label
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (chosen) c.primary.copy(alpha = 0.22f) else c.surfaceElevated,
                                        border = BorderStroke(1.dp, if (chosen) c.primary else c.border),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (chosen) c.primary else c.foreground,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val doc = workingDoc ?: return@Button
                        val eId = editingNodeId
                        val resolvedLinkedId = if (nodeShapeInput == DiagramNodeShape.VAULT_LINK) nodeLinkedNoteIdInput else null
                        val next = if (eId != null) {
                            doc.copy(
                                nodes = doc.nodes.map {
                                    if (it.id == eId) it.copy(
                                        label = nodeLabelInput.trim().ifBlank { it.label },
                                        shape = nodeShapeInput,
                                        colorHex = nodeColorInput,
                                        linkedNoteId = resolvedLinkedId,
                                    ) else it
                                },
                            )
                        } else {
                            MoriyumiDiagramEngine.addNode(
                                doc = doc,
                                label = nodeLabelInput,
                                shape = nodeShapeInput,
                                x = (-panX / zoom),
                                y = (-panY / zoom),
                                colorHex = nodeColorInput,
                                linkedNoteId = resolvedLinkedId,
                            )
                        }
                        commitDoc(next)
                        nodeLinkedNoteIdInput = null
                        showAddNodeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                ) { Text(tr("حفظ")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddNodeDialog = false }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }

    val diagramToDelete = pendingDeleteDiagram
    if (diagramToDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteDiagram = null },
            containerColor = c.surface,
            title = { Text(tr("حذف الخطاطة"), color = c.foreground) },
            text = { Text(diagramToDelete.title, color = c.muted) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteDiagram(diagramToDelete.id)
                        if (activeDiagramId == diagramToDelete.id) {
                            activeDiagramId = null
                            workingDoc = null
                        }
                        pendingDeleteDiagram = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = Color.White),
                ) { Text(tr("حذف")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDiagram = null }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }

    if (pendingEdgeToId != null && connectSourceId != null && workingDoc != null) {
        AlertDialog(
            onDismissRequest = { pendingEdgeToId = null; connectSourceId = null },
            containerColor = c.surface,
            title = { Text(tr("ربط بسهم"), color = c.foreground) },
            text = {
                OutlinedTextField(
                    value = edgeLabelInput,
                    onValueChange = { edgeLabelInput = it },
                    label = { Text(tr("تسمية السهم (اختياري: نعم / لا / يؤدي إلى)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val doc = workingDoc ?: return@Button
                        val src = connectSourceId ?: return@Button
                        val dst = pendingEdgeToId ?: return@Button
                        commitDoc(MoriyumiDiagramEngine.connectNodes(doc, src, dst, edgeLabelInput))
                        pendingEdgeToId = null
                        connectSourceId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = c.background),
                ) { Text(tr("رسم السهم")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingEdgeToId = null; connectSourceId = null }) { Text(tr("إلغاء"), color = c.muted) }
            },
        )
    }
}
