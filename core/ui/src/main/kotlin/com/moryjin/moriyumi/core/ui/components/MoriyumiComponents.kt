package com.moryjin.moriyumi.core.ui.components

import com.moryjin.moriyumi.core.model.tr

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.widthIn
import com.moryjin.moriyumi.core.ui.theme.LocalReduceMotion
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme

/**
 * Subtle studio dot-grid vector canvas for the Atelier & Obsidian workspace backdrop.
 */
@Composable
fun AtelierDotBackdrop(
    modifier: Modifier = Modifier,
    dotColor: Color = MoriyumiTheme.colors.primary.copy(alpha = 0.13f),
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val spacing = 36f
                val points = ArrayList<Offset>(((size.width / spacing).toInt() + 1) * ((size.height / spacing).toInt() + 1))
                var x = spacing / 2f
                while (x < size.width) {
                    var y = spacing / 2f
                    while (y < size.height) {
                        points.add(Offset(x, y))
                        y += spacing
                    }
                    x += spacing
                }
                onDrawBehind {
                    drawPoints(
                        points = points,
                        pointMode = androidx.compose.ui.graphics.PointMode.Points,
                        color = dotColor,
                        strokeWidth = 3.2f,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            },
    )
}

@Composable
fun AtelierCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MoriyumiTheme.colors.surface,
    borderColor: Color = MoriyumiTheme.colors.border,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MoriyumiTheme.colors
    if (c.isGlass) {
        MoriGlassCard(
            modifier = modifier,
            containerColor = containerColor,
            accentColor = if (borderColor == c.border) c.primary else borderColor,
            contentPadding = contentPadding,
            onClick = onClick,
            content = content,
        )
        return
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

@Composable
fun AtelierTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    val c = MoriyumiTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        } else if (onBack != null) {
            Surface(
                shape = CircleShape,
                color = c.surface,
                border = BorderStroke(1.dp, c.border),
                modifier = Modifier.size(44.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("رجوع"), tint = c.foreground)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        actions()
    }
}

@Composable
fun AtelierChip(
    label: String,
    containerColor: Color = MoriyumiTheme.colors.surfaceTint,
    contentColor: Color = MoriyumiTheme.colors.primary,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, shape = RoundedCornerShape(50), color = containerColor) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AtelierSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = c.muted) },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("مسح"), tint = c.muted)
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = c.primary,
            unfocusedBorderColor = c.border,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            focusedTextColor = c.foreground,
            unfocusedTextColor = c.foreground,
        ),
    )
}

@Composable
fun AtelierEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = MoriyumiTheme.colors
    AtelierCard(contentPadding = PaddingValues(24.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = c.foreground)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.muted)
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(onClick = onAction, border = BorderStroke(1.dp, c.primary)) {
                    Text(actionLabel, color = c.primary)
                }
            }
        }
    }
}

enum class MoriyumiTab(val route: String, val label: String, val icon: ImageVector) {
    NOTES("notes", "الملاحظات", Icons.Rounded.Description),
    FOREST("forest", "الشجرة", Icons.Rounded.Park),
    DIAGRAMS("diagrams", "الخطاطات", Icons.Rounded.AccountTree),
    GRAPH("graph", "الكوكب", Icons.Rounded.Hub),
    REWARDS("rewards", "الإنجازات", Icons.Rounded.EmojiEvents),
    SETTINGS("settings", "الإعدادات", Icons.Rounded.Settings),
}

// Moriyumi v6.0 «ريماي» Minimum Standard: 3 crisp primary tabs on phone; power tools live in the Glass Side Drawer.
val PHONE_PRIMARY_TABS: List<MoriyumiTab> = listOf(
    MoriyumiTab.NOTES,
    MoriyumiTab.FOREST,
    MoriyumiTab.GRAPH,
)

/**
 * Adaptive Tablet Navigation Rail (>=600dp screens): displays all 6 studio workspaces cleanly.
 */
@Composable
fun AtelierTabletNavigationRail(
    currentRoute: String,
    onSelect: (MoriyumiTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(84.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.border),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val reduceMotion = LocalReduceMotion.current
            MoriyumiTab.entries.forEach { tab ->
                val selected = tab.route == currentRoute
                val interaction = remember { MutableInteractionSource() }
                val bgColor by animateColorAsState(
                    targetValue = if (selected) c.surfaceTint else Color.Transparent,
                    animationSpec = tween(190),
                    label = "railBg",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) c.primary.copy(alpha = 0.45f) else Color.Transparent,
                    animationSpec = tween(190),
                    label = "railBorder",
                )
                val tint by animateColorAsState(
                    targetValue = if (selected) c.primary else c.muted,
                    animationSpec = tween(190),
                    label = "railTint",
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !reduceMotion) 1.10f else 1f,
                    animationSpec = MoriyumiMotion.bouncyPillSpring(),
                    label = "railScale",
                )
                Surface(
                    onClick = {
                        if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(tab)
                    },
                    interactionSource = interaction,
                    shape = RoundedCornerShape(18.dp),
                    color = bgColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePressScale(interaction, pressedScale = 0.94f),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tr(tab.label),
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                        )
                        Text(
                            text = tr(tab.label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Floating VÆLITH Architectural Bottom Navigation with a restrained hairline capsule indicator.
 */
@Composable
fun AtelierFloatingBottomBar(
    currentRoute: String,
    onSelect: (MoriyumiTab) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val tabs = PHONE_PRIMARY_TABS
    val selectedIdx = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 316.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = c.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, c.border),
            shadowElevation = 6.dp,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                val tabWidth = maxWidth / tabs.size
                val pillOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIdx,
                    animationSpec = if (reduceMotion) tween(80) else MoriyumiMotion.snappySpring(),
                    label = "slidingPillOffset",
                )

                // Restrained Royal Violet architectural active capsule
                Box(
                    modifier = Modifier
                        .offset(x = pillOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(c.primary.copy(alpha = 0.16f))
                        .border(BorderStroke(1.dp, c.primary.copy(alpha = 0.42f)), RoundedCornerShape(18.dp)),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { tab ->
                        val selected = tab.route == currentRoute
                        val interaction = remember { MutableInteractionSource() }
                        val tint by animateColorAsState(
                            targetValue = if (selected) c.primary else c.muted,
                            animationSpec = tween(180),
                            label = "tabTint",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !reduceMotion) 1.12f else 1f,
                            animationSpec = MoriyumiMotion.bouncyPillSpring(),
                            label = "bottomTabIconScale",
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .tactilePressScale(interaction, pressedScale = 0.94f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(interactionSource = interaction, indication = null) {
                                    if (!selected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(tab)
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tr(tab.label),
                                tint = tint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = tr(tab.label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
