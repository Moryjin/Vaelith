package com.moryjin.vaelith.desktop.ui.studios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Schema
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moryjin.moriyumi.core.model.DiagramDocument
import com.moryjin.moriyumi.core.model.DiagramEdge
import com.moryjin.moriyumi.core.model.DiagramNode
import com.moryjin.moriyumi.core.model.DiagramNodeShape
import com.moryjin.vaelith.desktop.state.DesktopVaultController
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithGlassCard
import com.moryjin.vaelith.desktop.ui.theme.VaelithPrimaryButton
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

object DiagramEditorLogic {
    fun addNode(
        doc: DiagramDocument,
        label: String,
        shape: DiagramNodeShape,
        x: Float,
        y: Float,
        colorHex: String = "#A78BFA",
        linkedNoteId: String? = null,
    ): Pair<DiagramDocument, DiagramNode> {
        val node = DiagramNode(
            id = UUID.randomUUID().toString(),
            label = label.trim().ifEmpty { shape.labelAr },
            shape = shape,
            x = x.coerceIn(0.08f, 0.92f),
            y = y.coerceIn(0.08f, 0.92f),
            colorHex = colorHex,
            linkedNoteId = linkedNoteId,
        )
        return doc.copy(nodes = doc.nodes + node, updatedAtMs = System.currentTimeMillis()) to node
    }

    fun connectNodes(
        doc: DiagramDocument,
        fromNodeId: String,
        toNodeId: String,
        label: String = "",
    ): DiagramDocument {
        if (fromNodeId == toNodeId) return doc
        if (doc.edges.any { it.fromNodeId == fromNodeId && it.toNodeId == toNodeId }) return doc
        val edge = DiagramEdge(id = UUID.randomUUID().toString(), fromNodeId = fromNodeId, toNodeId = toNodeId, label = label.trim())
        return doc.copy(edges = doc.edges + edge, updatedAtMs = System.currentTimeMillis())
    }

    fun removeNodeAndEdges(doc: DiagramDocument, nodeId: String): DiagramDocument =
        doc.copy(
            nodes = doc.nodes.filterNot { it.id == nodeId },
            edges = doc.edges.filterNot { it.fromNodeId == nodeId || it.toNodeId == nodeId },
            updatedAtMs = System.currentTimeMillis(),
        )
}

@Composable
fun DiagramStudio(
    controller: DesktopVaultController,
) {
    val c = VaelithDesktopTheme.colors
    val diagrams by controller.repo.diagrams.collectAsState()
    val uiScope = rememberCoroutineScope()
    val textMeasurer = rememberTextMeasurer()

    var activeDiagramId by remember { mutableStateOf<String?>(null) }
    val activeDoc = diagrams.firstOrNull { it.id == activeDiagramId } ?: diagrams.firstOrNull()
    var selectedNodeId by remember(activeDoc?.id) { mutableStateOf<String?>(null) }
    var connectSourceId by remember(activeDoc?.id) { mutableStateOf<String?>(null) }
    var newNodeLabel by remember { mutableStateOf("") }
    var newNodeShape by remember { mutableStateOf(DiagramNodeShape.PROCESS) }
    var draggingNodeId by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Schema, contentDescription = null, tint = c.primary)
                    Column {
                        Text("استوديو المخططات والتدفقات (Diagram Studio)", style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text("${diagrams.size} مخطط محفوظ · اسحب العقد بحرية واربط بينها", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                VaelithPrimaryButton(
                    text = "مخطط جديد",
                    icon = Icons.Rounded.Add,
                    onClick = {
                        uiScope.launch {
                            val fresh = DiagramDocument(id = UUID.randomUUID().toString(), title = "مخطط معماري ${diagrams.size + 1}")
                            val (withStart, _) = DiagramEditorLogic.addNode(fresh, "نقطة البداية", DiagramNodeShape.START_END, 0.5f, 0.22f)
                            controller.repo.upsertDiagram(withStart)
                            activeDiagramId = withStart.id
                        }
                    },
                )
            }
        }

        if (diagrams.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(diagrams, key = { it.id }) { doc ->
                    val selected = doc.id == activeDoc?.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) c.primary.copy(alpha = 0.22f) else c.surface,
                        border = BorderStroke(1.dp, if (selected) c.primary else c.border),
                        modifier = Modifier.clickable { activeDiagramId = doc.id },
                    ) {
                        Text(doc.title, style = MaterialTheme.typography.labelLarge, color = c.foreground, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
        }

        if (activeDoc == null) {
            VaelithGlassCard(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("أنشئ أول مخطط تدفق للبدء بالرسم المتجهي", color = c.muted)
                }
            }
        } else {
            // Controls Bar
            @OptIn(ExperimentalLayoutApi::class)
            VaelithGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newNodeLabel,
                        onValueChange = { newNodeLabel = it },
                        placeholder = { Text("عنوان العقدة الجديدة...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(0.32f),
                    )
                    DiagramNodeShape.entries.forEach { shape ->
                        val active = shape == newNodeShape
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) c.primary.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier.clickable { newNodeShape = shape },
                        ) {
                            Text(shape.labelAr, style = MaterialTheme.typography.labelSmall, color = c.foreground, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
                        }
                    }
                    VaelithPrimaryButton(
                        text = "إضافة عقدة",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            uiScope.launch {
                                val x = (0.22f + (activeDoc.nodes.size % 4) * 0.18f).coerceIn(0.15f, 0.85f)
                                val y = (0.25f + (activeDoc.nodes.size / 4) * 0.20f).coerceIn(0.15f, 0.85f)
                                val (updated, node) = DiagramEditorLogic.addNode(activeDoc, newNodeLabel, newNodeShape, x, y)
                                newNodeLabel = ""
                                selectedNodeId = node.id
                                controller.repo.upsertDiagram(updated)
                            }
                        },
                    )
                    if (selectedNodeId != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (connectSourceId != null) c.success.copy(alpha = 0.22f) else c.surface,
                            border = BorderStroke(1.dp, if (connectSourceId != null) c.success else c.border),
                            modifier = Modifier.clickable {
                                connectSourceId = if (connectSourceId == null) selectedNodeId else null
                            },
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = c.primary)
                                Text(if (connectSourceId != null) "اضغط عقدة الهدف" else "ربط بعقدة", style = MaterialTheme.typography.labelSmall, color = c.foreground)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = c.error.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, c.error.copy(alpha = 0.4f)),
                            modifier = Modifier.clickable {
                                val toRemove = selectedNodeId ?: return@clickable
                                selectedNodeId = null
                                connectSourceId = null
                                uiScope.launch {
                                    controller.repo.upsertDiagram(DiagramEditorLogic.removeNodeAndEdges(activeDoc, toRemove))
                                }
                            },
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = c.error)
                                Text("حذف", style = MaterialTheme.typography.labelSmall, color = c.error)
                            }
                        }
                    }
                }
            }

            // Interactive Diagram Skia Canvas
            VaelithGlassCard(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
                val nodeById = remember(activeDoc.nodes) { activeDoc.nodes.associateBy { it.id } }
                var localDragPos by remember(activeDoc.id) { mutableStateOf<Map<String, Pair<Float, Float>>>(emptyMap()) }
                val latestDoc by rememberUpdatedState(activeDoc)
                val latestDragPos by rememberUpdatedState(localDragPos)
                val effectiveNodes = remember(activeDoc.nodes, localDragPos) {
                    if (localDragPos.isEmpty()) activeDoc.nodes
                    else activeDoc.nodes.map { n ->
                        localDragPos[n.id]?.let { (nx, ny) -> n.copy(x = nx, y = ny) } ?: n
                    }
                }
                val effectiveNodeById = remember(effectiveNodes) { effectiveNodes.associateBy { it.id } }

                val density = androidx.compose.ui.platform.LocalDensity.current
                val nodeW = with(density) { 152.dp.toPx() }
                val nodeH = with(density) { 52.dp.toPx() }
                val hitHalfW = nodeW / 2f + 4f
                val hitHalfH = nodeH / 2f + 4f

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeDoc.id, connectSourceId) {
                            detectTapGestures { tap ->
                                val docNow = latestDoc
                                val hit = docNow.nodes.firstOrNull { n ->
                                    val pos = latestDragPos[n.id] ?: (n.x to n.y)
                                    abs(pos.first * size.width - tap.x) <= hitHalfW && abs(pos.second * size.height - tap.y) <= hitHalfH
                                }
                                if (hit != null) {
                                    val src = connectSourceId
                                    if (src != null && src != hit.id) {
                                        connectSourceId = null
                                        uiScope.launch {
                                            controller.repo.upsertDiagram(DiagramEditorLogic.connectNodes(docNow, src, hit.id))
                                        }
                                    } else {
                                        selectedNodeId = hit.id
                                    }
                                }
                            }
                        }
                        .pointerInput(activeDoc.id) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val docNow = latestDoc
                                    draggingNodeId = docNow.nodes.firstOrNull { n ->
                                        val pos = latestDragPos[n.id] ?: (n.x to n.y)
                                        abs(pos.first * size.width - start.x) <= hitHalfW && abs(pos.second * size.height - start.y) <= hitHalfH
                                    }?.id
                                    if (draggingNodeId != null) selectedNodeId = draggingNodeId
                                },
                                onDrag = { change, drag ->
                                    val id = draggingNodeId ?: return@detectDragGestures
                                    change.consume()
                                    val docNow = latestDoc
                                    val base = latestDragPos[id] ?: docNow.nodes.firstOrNull { it.id == id }?.let { it.x to it.y } ?: return@detectDragGestures
                                    val nx = (base.first + drag.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                    val ny = (base.second + drag.y / size.height.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                                    localDragPos = localDragPos + (id to (nx to ny))
                                },
                                onDragEnd = {
                                    val id = draggingNodeId
                                    val finalPos = id?.let { latestDragPos[it] }
                                    draggingNodeId = null
                                    if (id != null && finalPos != null) {
                                        val docNow = latestDoc
                                        val updatedNodes = docNow.nodes.map { n ->
                                            if (n.id == id) n.copy(x = finalPos.first, y = finalPos.second) else n
                                        }
                                        localDragPos = localDragPos - id
                                        uiScope.launch {
                                            controller.repo.upsertDiagram(
                                                docNow.copy(
                                                    nodes = updatedNodes,
                                                    updatedAtMs = System.currentTimeMillis(),
                                                ),
                                            )
                                        }
                                    }
                                },
                                onDragCancel = {
                                    draggingNodeId?.let { localDragPos = localDragPos - it }
                                    draggingNodeId = null
                                },
                            )
                        },
                ) {
                    // Subtle grid background
                    val step = 36f
                    var gx = step
                    while (gx < size.width) {
                        drawLine(c.border.copy(alpha = 0.14f), Offset(gx, 0f), Offset(gx, size.height), 1f)
                        gx += step
                    }
                    var gy = step
                    while (gy < size.height) {
                        drawLine(c.border.copy(alpha = 0.14f), Offset(0f, gy), Offset(size.width, gy), 1f)
                        gy += step
                    }

                    // Edges
                    activeDoc.edges.forEach { edge ->
                        val a = effectiveNodeById[edge.fromNodeId] ?: return@forEach
                        val b = effectiveNodeById[edge.toNodeId] ?: return@forEach
                        drawLine(
                            color = c.primary.copy(alpha = 0.78f),
                            start = Offset(a.x * size.width, a.y * size.height),
                            end = Offset(b.x * size.width, b.y * size.height),
                            strokeWidth = 2.4f,
                        )
                    }

                    // Nodes
                    effectiveNodes.forEach { node ->
                        val cx = node.x * size.width
                        val cy = node.y * size.height
                        val w = nodeW
                        val h = nodeH
                        val isSel = node.id == selectedNodeId
                        val fill = runCatching { Color(("FF" + node.colorHex.removePrefix("#")).toLong(16)) }.getOrDefault(c.primary)
                        val strokeColor = if (isSel) c.foreground else fill
                        val strokeW = if (isSel) 2.6f else 1.6f
                        when (node.shape) {
                            DiagramNodeShape.DECISION -> {
                                val diamond = Path().apply {
                                    moveTo(cx, cy - h * 0.65f)
                                    lineTo(cx + w * 0.56f, cy)
                                    lineTo(cx, cy + h * 0.65f)
                                    lineTo(cx - w * 0.56f, cy)
                                    close()
                                }
                                drawPath(diamond, color = fill.copy(alpha = 0.22f))
                                drawPath(diamond, color = strokeColor, style = Stroke(width = strokeW))
                            }
                            DiagramNodeShape.NOTE_CARD -> {
                                val fold = 14f
                                val card = Path().apply {
                                    moveTo(cx - w / 2f, cy - h / 2f)
                                    lineTo(cx + w / 2f - fold, cy - h / 2f)
                                    lineTo(cx + w / 2f, cy - h / 2f + fold)
                                    lineTo(cx + w / 2f, cy + h / 2f)
                                    lineTo(cx - w / 2f, cy + h / 2f)
                                    close()
                                }
                                drawPath(card, color = fill.copy(alpha = 0.24f))
                                drawPath(card, color = strokeColor, style = Stroke(width = strokeW))
                            }
                            DiagramNodeShape.VAULT_LINK -> {
                                drawRoundRect(
                                    color = fill.copy(alpha = 0.28f),
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(14f),
                                )
                                drawRoundRect(
                                    color = strokeColor,
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(14f),
                                    style = Stroke(width = strokeW + 0.4f),
                                )
                            }
                            else -> {
                                val radius = if (node.shape == DiagramNodeShape.START_END) h / 2f else 12f
                                drawRoundRect(
                                    color = fill.copy(alpha = 0.22f),
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(radius),
                                )
                                drawRoundRect(
                                    color = strokeColor,
                                    topLeft = Offset(cx - w / 2f, cy - h / 2f),
                                    size = Size(w, h),
                                    cornerRadius = CornerRadius(radius),
                                    style = Stroke(width = strokeW),
                                )
                            }
                        }
                        val lbl = textMeasurer.measure(node.label.take(18), TextStyle(color = c.foreground, fontSize = 12.sp))
                        drawText(lbl, topLeft = Offset(cx - lbl.size.width / 2f, cy - lbl.size.height / 2f))
                    }
                }
            }
        }
    }
}
