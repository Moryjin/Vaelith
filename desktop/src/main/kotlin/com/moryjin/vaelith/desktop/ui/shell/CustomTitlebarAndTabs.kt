package com.moryjin.vaelith.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo
import com.moryjin.vaelith.desktop.state.TabsState
import com.moryjin.vaelith.desktop.state.WorkspaceTab
import com.moryjin.vaelith.desktop.ui.theme.VaelithDesktopTheme
import com.moryjin.vaelith.desktop.ui.theme.VaelithDisplayFont
import com.moryjin.vaelith.desktop.ui.theme.VaelithEmblemCanvas

@Composable
fun CustomTitlebarAndTabs(
    windowScope: WindowScope,
    tabsState: TabsState,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewNoteTab: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onCycleTheme: () -> Unit,
    onLockNow: () -> Unit,
    showWindowControls: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = VaelithDesktopTheme.colors
    val tabScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(c.surface.copy(alpha = if (c.isGlass) 0.88f else 1f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Brand emblem + title inside draggable region
            with(windowScope) {
                WindowDraggableArea {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VaelithEmblemCanvas(size = 24.dp)
                        Text(
                            text = MoriyumiReleaseInfo.BRAND_NAME,
                            fontFamily = VaelithDisplayFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 1.2.sp,
                            color = c.foreground,
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = c.surfaceTint,
                        ) {
                            Text(
                                text = "«${MoriyumiReleaseInfo.CODENAME_AR}»",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Multi-tab strip + new tab button over full-width draggable background
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterStart,
            ) {
                with(windowScope) {
                    WindowDraggableArea(
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Spacer(modifier = Modifier.fillMaxSize())
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .horizontalScroll(tabScrollState),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tabsState.tabs.forEach { tab ->
                            WorkspaceTabChip(
                                tab = tab,
                                active = tab.id == tabsState.activeTabId,
                                onSelect = { onSelectTab(tab.id) },
                                onClose = { onCloseTab(tab.id) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    TitlebarIconButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "ملاحظة جديدة",
                        onClick = onNewNoteTab,
                    )

                    // Guaranteed minimum drag handle even when tabs overflow
                    Spacer(modifier = Modifier.width(40.dp))
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Command palette quick trigger (Ctrl+K)
            CommandPaletteTriggerPill(onClick = onOpenCommandPalette)

            Spacer(modifier = Modifier.width(4.dp))

            // Quick theme cycle & lock controls
            TitlebarIconButton(
                icon = Icons.Rounded.Palette,
                contentDescription = "تبديل المظهر",
                onClick = onCycleTheme,
            )
            TitlebarIconButton(
                icon = Icons.Rounded.Lock,
                contentDescription = "قفل الخزنة",
                onClick = onLockNow,
            )

            if (showWindowControls) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .width(1.dp)
                        .height(18.dp)
                        .background(c.border),
                )

                // Optional frameless window controls (hidden when native Windows 11 titlebar is active)
                TitlebarIconButton(
                    icon = Icons.Rounded.Minimize,
                    contentDescription = "تصغير",
                    onClick = onMinimize,
                )
                TitlebarIconButton(
                    icon = if (isMaximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                    contentDescription = if (isMaximized) "استعادة الحجم" else "تكبير",
                    onClick = onToggleMaximize,
                )
                TitlebarIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "إغلاق",
                    isDestructive = true,
                    onClick = onClose,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.border),
        )
    }
}

@Composable
private fun WorkspaceTabChip(
    tab: WorkspaceTab,
    active: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val tabBg = when {
        active -> c.surfaceElevated
        isHovered -> c.surfaceElevated.copy(alpha = 0.62f)
        else -> Color.Transparent
    }
    val borderColor = if (active) c.primary.copy(alpha = 0.55f) else Color.Transparent
    val icon = when (tab) {
        is WorkspaceTab.NoteTab -> Icons.Rounded.Description
        is WorkspaceTab.StudioTab -> desktopStudioIcon(tab.studio)
    }

    Row(
        modifier = Modifier
            .height(32.dp)
            .widthIn(min = 96.dp, max = 210.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(9.dp))
            .background(tabBg)
            .border(1.dp, borderColor, RoundedCornerShape(9.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onSelect,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) c.primary else c.muted,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = tab.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) c.foreground else c.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(RoundedCornerShape(5.dp))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "إغلاق التبويب",
                tint = if (active || isHovered) c.muted else c.muted.copy(alpha = 0.45f),
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun CommandPaletteTriggerPill(
    onClick: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .height(28.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isHovered) c.surfaceElevated else c.background.copy(alpha = 0.55f))
            .border(1.dp, c.border, RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = "لوحة الأوامر",
            tint = c.muted,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = "بحث سريع",
            style = MaterialTheme.typography.labelSmall,
            color = c.muted,
        )
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = c.surfaceTint,
        ) {
            Text(
                text = "Ctrl+K",
                style = MaterialTheme.typography.labelSmall,
                color = c.primary,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun TitlebarIconButton(
    icon: ImageVector,
    contentDescription: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val c = VaelithDesktopTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        isHovered && isDestructive -> c.error
        isHovered -> c.surfaceElevated
        else -> Color.Transparent
    }
    val tint = when {
        isHovered && isDestructive -> Color.White
        isHovered -> c.foreground
        else -> c.muted
    }

    Box(
        modifier = Modifier
            .size(30.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}
