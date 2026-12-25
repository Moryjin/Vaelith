package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.IdeaTreeGrowthEngine
import com.moryjin.moriyumi.core.model.CounterUnitMode
import com.moryjin.moriyumi.core.model.IdeaTreeBranchNode
import com.moryjin.moriyumi.core.model.IdeaTreeStage
import com.moryjin.moriyumi.core.model.IdeaTreeStatus
import com.moryjin.moriyumi.core.model.IdeaTreeVisualStyle
import com.moryjin.moriyumi.core.model.NoteItem
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.ui.components.AtelierCard
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.AtelierTopBar
import com.moryjin.moriyumi.core.ui.components.MoriGlassBackdrop
import com.moryjin.moriyumi.core.ui.components.MoriGlassSurface
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import kotlinx.coroutines.launch

@Composable
internal fun TreeStudioHeroCard(
    tree: IdeaTreeStatus,
    selectedNode: IdeaTreeBranchNode?,
    counterUnitMode: CounterUnitMode = CounterUnitMode.BOTH,
    isPlacementDragMode: Boolean,
    onToggleDragMode: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onSelectStyle: (IdeaTreeVisualStyle) -> Unit,
    onSelectNode: (String) -> Unit,
    onDragCommitPosition: (noteId: String, normX: Float, normY: Float) -> Unit,
    onResetNodePos: (String) -> Unit,
    onOpenSelected: () -> Unit,
    onBranchFromSelected: () -> Unit,
    onPickImageForSelected: () -> Unit,
    onRemoveImageForSelected: () -> Unit,
    onClaimReward: () -> Unit,
) {
    val c = MoriyumiTheme.colors

    AtelierCard(
        containerColor = c.surface,
        borderColor = when (tree.stage) {
            IdeaTreeStage.BLOOMING_GOLD -> Color(0xFFF2B84B)
            IdeaTreeStage.BLOOMING_SILVER -> c.secondary
            else -> c.border
        },
        contentPadding = PaddingValues(14.dp),
    ) {
        // Header + Fullscreen + Drag-to-Place Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(tree.rootTitle, style = MaterialTheme.typography.titleLarge, color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (counterUnitMode) {
                        CounterUnitMode.WORDS -> trf("%1\$s / %2\$s كلمة · %3\$s عقدة · %4\$s", tree.totalSubstantiveWords, tree.wordGoal, tree.nodes.size, tr(tree.stage.badgeAr))
                        CounterUnitMode.CHARACTERS -> trf("%1\$s حرف · %2\$s عقدة · %3\$s", tree.totalCharacters, tree.nodes.size, tr(tree.stage.badgeAr))
                        CounterUnitMode.BOTH -> trf("%1\$s / %2\$s كلمة · %3\$s حرف · %4\$s عقدة · %5\$s", tree.totalSubstantiveWords, tree.wordGoal, tree.totalCharacters, tree.nodes.size, tr(tree.stage.badgeAr))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onToggleDragMode, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.OpenWith,
                        contentDescription = tr("تحديد موضع العقد بالسحب"),
                        tint = if (isPlacementDragMode) c.secondary else c.muted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = tr("ملء الشاشة"),
                        tint = c.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // 4 Visual Shape Selector Strip (Organic Tree / Pie / Inverted Pyramid / 3D Sphere)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(IdeaTreeVisualStyle.entries) { style ->
                val active = tree.visualStyle == style
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (active) c.primary.copy(alpha = 0.22f) else c.background.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, if (active) c.primary else c.border.copy(alpha = 0.5f)),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSelectStyle(style) },
                ) {
                    Text(
                        text = tr(style.badgeAr),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) c.primary else c.muted,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Tall 430dp Interactive Living Canvas (Zoomable, Pannable, Draggable, Photo-Rich!)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            border = BorderStroke(
                1.2.dp,
                when (tree.visualStyle) {
                    IdeaTreeVisualStyle.SKILL_TREE_RPG -> Color(0xFF56E3FF).copy(alpha = 0.42f)
                    IdeaTreeVisualStyle.ORGANIC_TREE -> Color(0xFF34D399).copy(alpha = 0.38f)
                    else -> c.primary.copy(alpha = 0.34f)
                },
            ),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(372.dp),
        ) {
            InteractiveIdeaTreeCanvas(
                tree = tree,
                selectedNodeId = selectedNode?.noteId,
                isPlacementDragMode = isPlacementDragMode,
                onSelectNode = onSelectNode,
                onDragCommitPosition = onDragCommitPosition,
                allowSingleFingerPan = false,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (isPlacementDragMode && tree.visualStyle != IdeaTreeVisualStyle.SPHERE_3D) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = tr("وضع التحريك الحر مفعّل: اسحب أي عقدة بإصبعك لتثبيتها في المكان الذي تريده!"),
                style = MaterialTheme.typography.labelSmall,
                color = c.secondary,
            )
        }

        // Selected Node Quick Action Bar (Open / Branch Here / Attach Image / Reset Pos)
        if (selectedNode != null) {
            Spacer(Modifier.height(10.dp))
            MoriGlassSurface(
                shape = RoundedCornerShape(16.dp),
                containerColor = c.background.copy(alpha = 0.55f),
                accentColor = c.primary,
                shadowElevation = 2.dp,
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = trf("العقدة المختارة: %1\$s", selectedNode.displayTitle),
                            style = MaterialTheme.typography.labelLarge,
                            color = c.foreground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            when (counterUnitMode) {
                                CounterUnitMode.WORDS -> trf("%1\$s كلمة", selectedNode.substantiveWords)
                                CounterUnitMode.CHARACTERS -> trf("%1\$s حرف", selectedNode.charCount)
                                CounterUnitMode.BOTH -> trf("%1\$s كلمة · %2\$s حرف", selectedNode.substantiveWords, selectedNode.charCount)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.primary,
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.primary,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onOpenSelected),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(14.dp))
                                    Text(tr("فتح"), style = MaterialTheme.typography.labelSmall, color = c.onPrimary)
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.secondary.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, c.secondary.copy(alpha = 0.55f)),
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onBranchFromSelected),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = c.secondary, modifier = Modifier.size(14.dp))
                                    Text(tr("وضع ملاحظة هنا"), style = MaterialTheme.typography.labelSmall, color = c.secondary)
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.surfaceTint,
                                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.4f)),
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onPickImageForSelected),
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = c.primary, modifier = Modifier.size(14.dp))
                                    Text(if (selectedNode.imageUri != null) tr("تغيير الصورة") else tr("إضافة صورة"), style = MaterialTheme.typography.labelSmall, color = c.primary)
                                }
                            }
                        }
                        if (selectedNode.imageUri != null) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.error.copy(alpha = 0.16f),
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onRemoveImageForSelected),
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Rounded.ImageNotSupported, contentDescription = null, tint = c.error, modifier = Modifier.size(14.dp))
                                        Text(tr("إزالة الصورة"), style = MaterialTheme.typography.labelSmall, color = c.error)
                                    }
                                }
                            }
                        }
                        if (selectedNode.posX != null) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = c.background,
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onResetNodePos(selectedNode.noteId) },
                                ) {
                                    Row(modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = c.muted, modifier = Modifier.size(14.dp))
                                        Text(tr("موضع تلقائي"), style = MaterialTheme.typography.labelSmall, color = c.muted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { tree.overallProgress },
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
            color = if (tree.stage == IdeaTreeStage.BLOOMING_GOLD) c.primary else c.secondary,
            trackColor = c.border,
        )

        if (tree.canClaimReward) {
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onClaimReward,
                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(trf("استلام %1\$s (+%2\$s XP)", tr(tree.rewardTier.labelAr), tree.rewardTier.xpBonus), fontWeight = FontWeight.Bold)
            }
        } else if (tree.rewardAlreadyClaimed) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceTint,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = c.primary)
                    Text(tr("شجرة مكتملة ومكافأتها محفوظة في غابتك 🏆"), style = MaterialTheme.typography.labelLarge, color = c.primary)
                }
            }
        }
    }
}

@Composable
internal fun TreeGrowthGuidanceCard(
    tree: IdeaTreeStatus,
    onOpenRoot: () -> Unit,
    onAddRootBranch: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    AtelierCard(
        containerColor = c.surface,
        borderColor = c.secondary.copy(alpha = 0.4f),
        contentPadding = PaddingValues(14.dp),
    ) {
        Text(tr("الخطوة التالية لنمو الشجرة"), style = MaterialTheme.typography.titleSmall, color = c.secondary)
        Spacer(Modifier.height(4.dp))
        Text(tree.nextMilestoneHintAr, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onOpenRoot,
                border = BorderStroke(1.dp, c.primary),
                modifier = Modifier.weight(1f),
            ) {
                Text(tr("فتح الجذر"), color = c.primary)
            }
            Button(
                onClick = onAddRootBranch,
                colors = ButtonDefaults.buttonColors(containerColor = c.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(tr("إضافة ملاحظة / غصن"))
            }
        }
    }
}

@Composable
internal fun TreeBranchNodeCard(
    node: IdeaTreeBranchNode,
    isSelected: Boolean,
    counterUnitMode: CounterUnitMode = CounterUnitMode.BOTH,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
    onBranchFromHere: () -> Unit,
    onPickImage: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val indent = (node.depth * 14).coerceAtMost(42).dp
    AtelierCard(
        modifier = Modifier.padding(start = indent),
        containerColor = if (isSelected) c.surfaceTint else c.surface,
        borderColor = if (isSelected) c.primary else c.border,
        contentPadding = PaddingValues(12.dp),
        onClick = onSelect,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = if (node.depth == 0) Icons.Rounded.Eco else Icons.Rounded.AccountTree,
                        contentDescription = null,
                        tint = if (node.depth == 0) c.primary else c.secondary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = node.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = c.foreground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val imgSuffix = if (node.imageUri != null) tr(" · صورة") else ""
                Text(
                    text = when (counterUnitMode) {
                        CounterUnitMode.WORDS -> trf("%1\$s كلمة · عمق %2\$s%3\$s", node.substantiveWords, node.depth, imgSuffix)
                        CounterUnitMode.CHARACTERS -> trf("%1\$s حرف · عمق %2\$s%3\$s", node.charCount, node.depth, imgSuffix)
                        CounterUnitMode.BOTH -> trf("%1\$s كلمة · %2\$s حرف · عمق %3\$s%4\$s", node.substantiveWords, node.charCount, node.depth, imgSuffix)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = c.muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onPickImage, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = tr("صورة للعقدة"), tint = c.primary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onBranchFromHere, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.AccountTree, contentDescription = tr("تفريع غصن"), tint = c.secondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onOpen, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = tr("فتح الملاحظة"), tint = c.foreground, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
