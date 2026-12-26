package com.moryjin.moriyumi.ui.screens

import com.moryjin.moriyumi.core.model.tr
import com.moryjin.moriyumi.core.model.trf

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moryjin.moriyumi.MoriyumiViewModel
import com.moryjin.moriyumi.core.data.MoriyumiKnowledgeEngine
import com.moryjin.moriyumi.core.data.NoteTemplate
import com.moryjin.moriyumi.core.data.TemplateCategory
import com.moryjin.moriyumi.core.model.MORIYUMI_STICKERS_POOL
import com.moryjin.moriyumi.core.model.deriveDisplayTitle
import com.moryjin.moriyumi.core.ui.components.AnimatedFolderChevron
import com.moryjin.moriyumi.core.ui.components.AtelierChip
import com.moryjin.moriyumi.core.ui.components.MoriyumiMotion
import com.moryjin.moriyumi.core.ui.components.RollingOdometerText
import com.moryjin.moriyumi.core.ui.components.tactilePressScale
import com.moryjin.moriyumi.core.ui.theme.MoriyumiTheme
import com.moryjin.moriyumi.core.ui.theme.parseHexColor

/**
 * Obsidian-Inspired RTL Vault File Explorer Drawer (v4.0):
 * Shows Pinned Sticker Vault Emblem, 1-tap MD/PDF/Word Document Importer, collapsible
 * Folder Tree, inline #tag tree, and quick 3D Planet / Daily / Templates shortcuts.
 */
@Composable
fun ObsidianVaultDrawerContent(
    vm: MoriyumiViewModel,
    onCloseDrawer: () -> Unit,
    onSelectWorkspaceFilter: () -> Unit = {},
    onOpenNote: (String) -> Unit,
    onOpenDailyNote: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenForest: () -> Unit = {},
    onOpenDiagrams: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenInkNotebooks: () -> Unit = {},
    onOpenFlashcards: () -> Unit = {},
    onOpenRewards: () -> Unit = {},
    onOpenQuickSwitcher: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenBookCompiler: () -> Unit = {},
    onImportDocument: () -> Unit,
    onOpenFolders: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFocusTimer: () -> Unit = {},
    onCreateNote: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val settings by vm.settings.collectAsState()
    val gam by vm.gamification.collectAsState()
    val notes by vm.activeSummaries.collectAsState()
    val folders by vm.folders.collectAsState()
    val vaultTags by vm.tags.collectAsState()
    val selectedFolderId by vm.selectedFolderFilter.collectAsState()
    val selectedTag by vm.selectedInlineTagFilter.collectAsState()

    val pinnedEmblem = remember(settings.pinnedEmblemId) {
        MORIYUMI_STICKERS_POOL.firstOrNull { it.id == settings.pinnedEmblemId }
    }
    val expandedFolders = remember { mutableStateMapOf<String, Boolean>() }
    val inlineTags = remember(notes, vaultTags) {
        val tagNameById = vaultTags.associate { it.id to it.name.trim().removePrefix("#") }
        val displayByLower = LinkedHashMap<String, String>()
        val countsByLower = LinkedHashMap<String, Int>()
        vaultTags.forEach { t ->
            val clean = t.name.trim().removePrefix("#")
            val lower = clean.lowercase(java.util.Locale.ROOT)
            if (lower.isNotEmpty()) {
                displayByLower.putIfAbsent(lower, clean)
                countsByLower.putIfAbsent(lower, 0)
            }
        }
        notes.forEach { n ->
            if (!n.isSecretLocked) {
                val perNoteLower = LinkedHashSet<String>()
                n.cachedInlineTags.forEach { raw ->
                    val clean = raw.trim().removePrefix("#")
                    val lower = clean.lowercase(java.util.Locale.ROOT)
                    if (lower.isNotEmpty()) {
                        displayByLower.putIfAbsent(lower, clean)
                        perNoteLower.add(lower)
                    }
                }
                n.tagIds.mapNotNull { tagNameById[it] }.forEach { clean ->
                    val lower = clean.lowercase(java.util.Locale.ROOT)
                    if (lower.isNotEmpty()) {
                        displayByLower.putIfAbsent(lower, clean)
                        perNoteLower.add(lower)
                    }
                }
                perNoteLower.forEach { lower -> countsByLower[lower] = (countsByLower[lower] ?: 0) + 1 }
            }
        }
        countsByLower.entries
            .map { (lower, count) -> (displayByLower[lower] ?: lower) to count }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase(java.util.Locale.ROOT) })
    }
    val totalLinks = remember(notes) { notes.sumOf { if (it.isSecretLocked) 0 else it.cachedLinkCount } }
    val totalWords = remember(notes) { notes.sumOf { if (it.isSecretLocked) 0 else it.cachedWordCount } }
    val pinnedNotes = remember(notes) { notes.filter { it.isPinned }.take(5) }
    val notesByFolder = remember(notes) { notes.groupBy { it.folderId } }

    ModalDrawerSheet(
        modifier = Modifier
            .width(316.dp)
            .fillMaxHeight(),
        drawerContainerColor = if (c.isGlass) c.background.copy(alpha = 0.94f) else c.surface,
        drawerContentColor = c.foreground,
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Vault Identity Header with Optional Pinned Sticker Emblem
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceTint.copy(alpha = 0.72f))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (pinnedEmblem != null) {
                            val emblemColor = parseHexColor(pinnedEmblem.rarity.colorHex, c.primary)
                            Surface(
                                shape = CircleShape,
                                color = emblemColor.copy(alpha = 0.22f),
                                border = BorderStroke(1.5.dp, emblemColor),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = stickerCollectionIcon(pinnedEmblem.collection),
                                        contentDescription = tr(pinnedEmblem.nameAr),
                                        tint = emblemColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = c.background,
                                border = BorderStroke(1.dp, c.border),
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Image(
                                        painter = painterResource(id = com.moryjin.moriyumi.core.ui.R.drawable.ic_vaelith_emblem),
                                        contentDescription = "VÆLITH",
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.vaultName,
                                style = MaterialTheme.typography.titleLarge,
                                color = c.foreground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (com.moryjin.moriyumi.core.model.VaelithI18n.isRtl) com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.DISPLAY_TAG_AR else "${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.BRAND_NAME} v${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.VERSION_NAME} «${com.moryjin.moriyumi.core.model.MoriyumiReleaseInfo.CODENAME_EN}»",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { vm.cycleThemeMode() }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Palette, contentDescription = tr("تبديل المظهر"), tint = c.primary, modifier = Modifier.size(20.dp))
                        }
                        Surface(
                            shape = CircleShape,
                            color = c.primary,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    onCloseDrawer()
                                    onCreateNote()
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = tr("ملاحظة جديدة"), tint = c.onPrimary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VaultMiniMetric(value = notes.size, label = tr("ملاحظة"), modifier = Modifier.weight(1f))
                    VaultMiniMetric(value = totalLinks, label = tr("رابط"), modifier = Modifier.weight(1f))
                    VaultMiniMetric(value = totalWords, label = tr("كلمة"), modifier = Modifier.weight(1f))
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Quick Actions Strip
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        DrawerQuickTile(
                            icon = Icons.Rounded.CalendarToday,
                            label = tr("اليومية"),
                            accent = c.primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onCloseDrawer(); onOpenDailyNote() },
                        )
                        if (!settings.simpleModeEnabled) {
                            DrawerQuickTile(
                                icon = Icons.Rounded.Public,
                                label = tr("الكوكب"),
                                accent = c.secondary,
                                modifier = Modifier.weight(1f),
                                onClick = { onCloseDrawer(); onOpenGraph() },
                            )
                        }
                        DrawerQuickTile(
                            icon = Icons.Rounded.UploadFile,
                            label = tr("استيراد"),
                            accent = c.primary,
                            modifier = Modifier.weight(1f),
                            onClick = { onCloseDrawer(); onImportDocument() },
                        )
                        DrawerQuickTile(
                            icon = Icons.Rounded.AutoStories,
                            label = tr("قالب"),
                            accent = c.secondary,
                            modifier = Modifier.weight(1f),
                            onClick = { onCloseDrawer(); onOpenTemplates() },
                        )
                    }
                }

                // Zen Mori Glass v7.0 «رين» — Clean 3-Section Side Drawer (streamlined when Simple Mode is active)
                if (!settings.simpleModeEnabled) {
                    item { DrawerSectionHeader(tr("1 · التنظيم والوقت")) }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.CalendarToday,
                            iconTint = c.primary,
                            label = tr("التقويم وذكريات اليوم"),
                            onClick = { onCloseDrawer(); onOpenCalendar() },
                        )
                    }
                    item { DrawerSectionHeader(tr("2 · الاستوديوهات الإبداعية")) }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.Draw,
                            iconTint = c.primary,
                            label = tr("دفاتر الحبر والورق"),
                            onClick = { onCloseDrawer(); onOpenInkNotebooks() },
                        )
                    }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.Style,
                            iconTint = c.secondary,
                            label = tr("بطاقات الحفظ"),
                            onClick = { onCloseDrawer(); onOpenFlashcards() },
                        )
                    }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.Park,
                            iconTint = c.secondary,
                            label = tr("شجرة المهارات والأفكار"),
                            onClick = {
                                onCloseDrawer()
                                onOpenForest()
                            },
                        )
                    }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.Public,
                            iconTint = c.primary,
                            label = tr("المجموعة الشمسية وكوكب الأرض"),
                            onClick = {
                                onCloseDrawer()
                                onOpenGraph()
                            },
                        )
                    }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.AccountTree,
                            iconTint = c.primary,
                            label = tr("استوديو صناعة الخطاطات"),
                            onClick = {
                                onCloseDrawer()
                                onOpenDiagrams()
                            },
                        )
                    }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.Timer,
                            iconTint = c.secondary,
                            label = tr("مؤقت التركيز والهدف اليومي"),
                            badge = trf("%1\$s كلمة", gam.dailyWordGoal),
                            onClick = {
                                onCloseDrawer()
                                onOpenFocusTimer()
                            },
                        )
                    }
                    item { DrawerSectionHeader(tr("3 · الخزنة والنظام")) }
                    item {
                        DrawerRowItem(
                            icon = Icons.Rounded.EmojiEvents,
                            iconTint = c.primary,
                            label = tr("صالة الإنجازات"),
                            badge = if (gam.unseenAchievementsCount > 0) "\u2066+${gam.unseenAchievementsCount}\u2069" else "${gam.unlockedStickerIds.size}",
                            selected = false,
                            onClick = {
                                onCloseDrawer()
                                onOpenRewards()
                            },
                        )
                    }
                } else {
                    item { DrawerSectionHeader(tr("الوضع البسيط")) }
                }

                // Import Document Highlight Row
                item {
                    DrawerRowItem(
                        icon = Icons.Rounded.AutoStories,
                        iconTint = c.primary,
                        label = tr("تجميع الرواية والكتاب"),
                        onClick = {
                            onCloseDrawer()
                            onOpenBookCompiler()
                        },
                    )
                }
                item {
                    DrawerRowItem(
                        icon = Icons.Rounded.UploadFile,
                        iconTint = c.secondary,
                        label = tr("استيراد مستند"),
                        onClick = {
                            onCloseDrawer()
                            onImportDocument()
                        },
                    )
                }

                item {
                    DrawerRowItem(
                        icon = Icons.Rounded.Search,
                        iconTint = c.primary,
                        label = tr("الانتقال السريع والأوامر"),
                        onClick = {
                            onCloseDrawer()
                            onOpenQuickSwitcher()
                        },
                    )
                }

                // All Notes Reset Row
                item {
                    DrawerRowItem(
                        icon = Icons.Rounded.Description,
                        label = tr("كل ملاحظات الخزنة"),
                        badge = "${notes.size}",
                        selected = selectedFolderId == null && selectedTag == null,
                        onClick = {
                            vm.clearWorkspaceFilters()
                            onCloseDrawer()
                            onSelectWorkspaceFilter()
                        },
                    )
                }

                // Pinned Section
                if (pinnedNotes.isNotEmpty()) {
                    item { DrawerSectionHeader(tr("المثبّتة")) }
                    items(pinnedNotes, key = { "pin-${it.id}" }, contentType = { "pinned_note" }) { note ->
                        DrawerRowItem(
                            icon = Icons.Rounded.PushPin,
                            iconTint = c.primary,
                            label = if (note.isSecretLocked) tr("ملاحظة سرّية") else deriveDisplayTitle(note.title, note.excerpt),
                            selected = false,
                            onClick = {
                                onCloseDrawer()
                                onOpenNote(note.id)
                            },
                        )
                    }
                }

                // Collapsible Folder Tree
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("مجلدات الخزنة"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                        Text(
                            text = tr("إدارة"),
                            style = MaterialTheme.typography.labelSmall,
                            color = c.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onCloseDrawer(); onOpenFolders() }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                items(folders, key = { "fld-${it.id}" }, contentType = { "folder_row" }) { folder ->
                    val folderNotes = notesByFolder[folder.id].orEmpty()
                    val isExpanded = expandedFolders[folder.id] ?: false
                    val folderColor = parseHexColor(folder.colorHex, c.primary)
                    val isSelected = selectedFolderId == folder.id

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) c.surfaceTint else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    expandedFolders[folder.id] = !isExpanded
                                    vm.selectFolderFilter(if (isSelected) null else folder.id)
                                    onSelectWorkspaceFilter()
                                },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AnimatedFolderChevron(expanded = isExpanded, tint = c.muted)
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = folderColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) c.primary else c.foreground,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text("${folderNotes.size}", style = MaterialTheme.typography.labelSmall, color = c.muted)
                            }
                        }

                        AnimatedVisibility(
                            visible = isExpanded && folderNotes.isNotEmpty(),
                            enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(tween(180)),
                            exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(tween(140)),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 26.dp, top = 2.dp, bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                folderNotes.take(8).forEach { nested ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                onCloseDrawer()
                                                onOpenNote(nested.id)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(folderColor.copy(alpha = 0.7f)),
                                        )
                                        Text(
                                            text = if (nested.isSecretLocked) tr("ملاحظة سرّية") else deriveDisplayTitle(nested.title, nested.excerpt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.foreground.copy(alpha = 0.88f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline #Tag Tree
                if (inlineTags.isNotEmpty()) {
                    item { DrawerSectionHeader(tr("الوسوم المعرفية (#)")) }
                    items(inlineTags.take(16), key = { "tag-${it.first}" }, contentType = { "inline_tag" }) { (tag, count) ->
                        DrawerRowItem(
                            icon = Icons.Rounded.Tag,
                            iconTint = c.secondary,
                            label = "#$tag",
                            badge = "$count",
                            selected = selectedTag == tag,
                            onClick = {
                                vm.selectInlineTagFilter(if (selectedTag == tag) null else tag)
                                onCloseDrawer()
                                onSelectWorkspaceFilter()
                            },
                        )
                    }
                }
            }

            HorizontalDivider(color = c.border.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onCloseDrawer(); onOpenSettings() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                    Text(tr("الإعدادات"), style = MaterialTheme.typography.labelMedium, color = c.foreground)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onCloseDrawer(); onOpenTrash() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = c.error, modifier = Modifier.size(18.dp))
                    Text(tr("السلة"), style = MaterialTheme.typography.labelMedium, color = c.muted)
                }
            }
        }
    }
}

@Composable
private fun VaultMiniMetric(
    value: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    val c = MoriyumiTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = c.background.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, c.border.copy(alpha = 0.6f)),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RollingOdometerText(value = value, style = MaterialTheme.typography.titleSmall, color = c.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.muted)
        }
    }
}

@Composable
private fun DrawerQuickTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val interaction = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .tactilePressScale(interaction)
            .clip(RoundedCornerShape(14.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = c.background.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, c.border),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = c.foreground, maxLines = 1)
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    val c = MoriyumiTheme.colors
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = c.muted,
        modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun DrawerRowItem(
    icon: ImageVector,
    label: String,
    badge: String? = null,
    iconTint: Color = MoriyumiTheme.colors.muted,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) c.surfaceTint else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) c.primary else iconTint, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) c.primary else c.foreground,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!badge.isNullOrBlank()) {
                Text(badge, style = MaterialTheme.typography.labelSmall, color = c.muted)
            }
        }
    }
}

/**
 * Obsidian Quick Switcher & Command Palette Dialog.
 */
@Composable
fun QuickSwitcherDialog(
    vm: MoriyumiViewModel,
    onDismiss: () -> Unit,
    onOpenNote: (String) -> Unit,
    onCreateNoteWithTitle: (String) -> Unit,
    onRunDailyNote: () -> Unit,
    onOpenGraph: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenBookCompiler: () -> Unit = {},
    onImportDocument: () -> Unit,
) {
    val c = MoriyumiTheme.colors
    val notes by vm.activeSummaries.collectAsState()
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()

    val commands = remember {
        listOf(
            Triple(tr("/يومية"), tr("فتح أو إنشاء ملاحظة اليوم"), "daily"),
            Triple(tr("/كوكب"), tr("فتح كوكب الخريطة الذهنية 3D"), "graph"),
            Triple(tr("/استيراد"), tr("استيراد ملف MD أو PDF أو Word"), "import"),
            Triple(tr("/قالب"), tr("إنشاء ملاحظة من قالب جاهز"), "template"),
            Triple(tr("/كتاب"), tr("تجميع الرواية والكتاب"), "book"),
            Triple(tr("/مظهر"), tr("تبديل مظهر الاستوديو فوراً"), "theme"),
        )
    }

    val matchingCommands = remember(trimmed) {
        if (trimmed.isEmpty() || trimmed.startsWith("/")) {
            commands.filter { trimmed.isEmpty() || it.first.contains(trimmed, true) || it.second.contains(trimmed, true) }
        } else {
            emptyList()
        }
    }

    val matchingNotes = remember(notes, trimmed) {
        val nowMs = System.currentTimeMillis()
        if (trimmed.startsWith("/")) {
            emptyList()
        } else if (trimmed.isBlank()) {
            notes.take(8)
        } else {
            notes.filter {
                !it.isSecretLocked &&
                    (it.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) <= nowMs &&
                    (it.title.contains(trimmed, true) || it.excerpt.contains(trimmed, true))
            }.take(12)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                )
                .padding(horizontal = 16.dp, vertical = 48.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
                shape = RoundedCornerShape(26.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.primary.copy(alpha = 0.42f)),
                shadowElevation = 18.dp,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("الانتقال السريع والأوامر"), style = MaterialTheme.typography.titleMedium, color = c.primary)
                        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        placeholder = { Text(tr("ابحث عن ملاحظة أو اكتب / للأوامر..."), color = c.muted) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.primary,
                            unfocusedBorderColor = c.border,
                            focusedContainerColor = c.background,
                            unfocusedContainerColor = c.background,
                            focusedTextColor = c.foreground,
                            unfocusedTextColor = c.foreground,
                        ),
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(340.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (trimmed.isNotBlank() && !trimmed.startsWith("/") &&
                            matchingNotes.none { it.title.equals(trimmed, ignoreCase = true) }
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = c.surfaceTint,
                                    border = BorderStroke(1.dp, c.primary.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onDismiss()
                                            onCreateNoteWithTitle(trimmed)
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = c.primary)
                                        Text(trf("إنشاء ملاحظة جديدة «%1\$s»", trimmed), style = MaterialTheme.typography.titleSmall, color = c.primary)
                                    }
                                }
                            }
                        }

                        if (matchingCommands.isNotEmpty()) {
                            item {
                                Text(tr("أوامر سريعة"), style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.padding(start = 4.dp))
                            }
                            items(matchingCommands, key = { it.third }, contentType = { "quick_command" }) { (cmd, desc, actionId) ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = c.background.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, c.border),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onDismiss()
                                            when (actionId) {
                                                "daily" -> onRunDailyNote()
                                                "graph" -> onOpenGraph()
                                                "import" -> onImportDocument()
                                                "template" -> onOpenTemplates()
                                                "book" -> onOpenBookCompiler()
                                                "theme" -> vm.cycleThemeMode()
                                            }
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = c.foreground)
                                        AtelierChip(label = cmd, containerColor = c.secondarySoft, contentColor = c.secondary)
                                    }
                                }
                            }
                        }

                        if (matchingNotes.isNotEmpty()) {
                            item {
                                Text(tr("الملاحظات"), style = MaterialTheme.typography.labelSmall, color = c.muted, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
                            }
                            items(matchingNotes, key = { it.id }, contentType = { "quick_note" }) { note ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = c.background.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onDismiss()
                                            onOpenNote(note.id)
                                        },
                                ) {
                                    val isSealedCapsule = (note.timeCapsuleUnlockAtMs ?: Long.MIN_VALUE) > System.currentTimeMillis()
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Text(
                                            text = when {
                                                note.isSecretLocked -> tr("ملاحظة سرّية")
                                                isSealedCapsule -> note.title.ifBlank { tr("كبسولة زمنية مغلقة") }
                                                else -> deriveDisplayTitle(note.title, note.excerpt)
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = c.foreground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (!note.isSecretLocked && !isSealedCapsule && note.excerpt.isNotBlank()) {
                                            Text(
                                                text = note.excerpt.replace("\n", " ").take(90),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.muted,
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
            }
        }
    }
}

/**
 * VÆLITH 52-Template Curated Gallery Dialog (5 Domains × >=10 Deep Templates, Live Search & Structure Preview).
 */
@Composable
fun TemplatesPickerDialog(
    onDismiss: () -> Unit,
    onSelectTemplate: (NoteTemplate) -> Unit,
) {
    val c = MoriyumiTheme.colors
    val allTemplates = remember { MoriyumiKnowledgeEngine.BUILT_IN_TEMPLATES }
    var selectedCategory by remember { mutableStateOf<TemplateCategory?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var previewingId by remember { mutableStateOf<String?>(null) }

    val previewDateKey = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    }
    val previewTimeLabel = remember {
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
    }
    val previewDayAr = remember {
        when (java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)) {
            java.util.Calendar.SATURDAY -> tr("السبت")
            java.util.Calendar.SUNDAY -> tr("الأحد")
            java.util.Calendar.MONDAY -> tr("الاثنين")
            java.util.Calendar.TUESDAY -> tr("الثلاثاء")
            java.util.Calendar.WEDNESDAY -> tr("الأربعاء")
            java.util.Calendar.THURSDAY -> tr("الخميس")
            else -> tr("الجمعة")
        }
    }

    val visibleTemplates = remember(allTemplates, selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        allTemplates.filter { tpl ->
            val matchCat = selectedCategory == null || tpl.category == selectedCategory
            val matchQ = q.isBlank() ||
                tr(tpl.nameAr).contains(q, ignoreCase = true) ||
                tr(tpl.subtitleAr).contains(q, ignoreCase = true) ||
                tr(tpl.badge).contains(q, ignoreCase = true) ||
                tr(tpl.category.labelAr).contains(q, ignoreCase = true) ||
                tpl.nameAr.contains(q, ignoreCase = true) ||
                tpl.subtitleAr.contains(q, ignoreCase = true) ||
                tpl.bodyTemplate.contains(q, ignoreCase = true)
            matchCat && matchQ
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = c.surface.copy(alpha = 0.98f),
            border = BorderStroke(1.dp, c.primary.copy(alpha = 0.35f)),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 28.dp),
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("مكتبة القوالب الذكية"), style = MaterialTheme.typography.titleLarge, color = c.foreground)
                        Text(
                            trf("%1\$s قالباً منظّماً في 5 مجالات · اضغط للمعاينة أو الاستخدام", allTemplates.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.muted,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("إغلاق"), tint = c.muted)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Quick Search Bar inside Template Gallery
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(tr("ابحث في القوالب (رواية، كورنيل، PRD، يوتيوب...)"), style = MaterialTheme.typography.bodySmall, color = c.muted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = c.primary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = tr("مسح"), tint = c.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.primary,
                        unfocusedBorderColor = c.border,
                        focusedContainerColor = c.background.copy(alpha = 0.55f),
                        unfocusedContainerColor = c.background.copy(alpha = 0.45f),
                        focusedTextColor = c.foreground,
                        unfocusedTextColor = c.foreground,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(10.dp))

                // 5-Domain Category Filter Rail with Live Counts
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item(key = "cat-all") {
                        val active = selectedCategory == null
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedCategory = null },
                        ) {
                            Text(
                                text = "${tr("الكل")} (${allTemplates.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) c.primary else c.foreground,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                    }
                    items(TemplateCategory.entries, key = { it.name }) { cat ->
                        val active = selectedCategory == cat
                        val count = allTemplates.count { it.category == cat }
                        val catIcon = when (cat) {
                            TemplateCategory.NOVEL -> Icons.Rounded.AutoStories
                            TemplateCategory.STUDY -> Icons.Rounded.School
                            TemplateCategory.WORK -> Icons.Rounded.Work
                            TemplateCategory.LIFE -> Icons.Rounded.Favorite
                            TemplateCategory.CREATIVE -> Icons.Rounded.Campaign
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) c.primary.copy(alpha = 0.2f) else c.background.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (active) c.primary else c.border),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedCategory = if (active) null else cat },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(catIcon, contentDescription = null, tint = if (active) c.primary else c.muted, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "${tr(cat.labelAr)} ($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) c.primary else c.foreground,
                                )
                            }
                        }
                    }
                }

                if (visibleTemplates.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = tr("لا توجد قوالب مطابقة"),
                                style = MaterialTheme.typography.titleMedium,
                                color = c.foreground,
                            )
                            Text(
                                text = tr("جرّب كلمة أخرى أو استعرض جميع المجالات الخمسة."),
                                style = MaterialTheme.typography.bodySmall,
                                color = c.muted,
                            )
                            OutlinedButton(
                                onClick = {
                                    searchQuery = ""
                                    selectedCategory = null
                                },
                                border = BorderStroke(1.dp, c.primary),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(tr("مسح البحث"), color = c.primary)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.height(420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visibleTemplates, key = { it.id }, contentType = { "template_card" }) { tpl ->
                            val interaction = remember { MutableInteractionSource() }
                            val isPreviewing = previewingId == tpl.id
                            val catColor = when (tpl.category) {
                                TemplateCategory.NOVEL -> c.primary
                                TemplateCategory.STUDY -> c.secondary
                                TemplateCategory.WORK -> Color(0xFF4F8FF7)
                                TemplateCategory.LIFE -> Color(0xFF5AD6A0)
                                TemplateCategory.CREATIVE -> Color(0xFFF5A623)
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isPreviewing) c.surfaceTint.copy(alpha = 0.65f) else c.background.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, if (isPreviewing) catColor.copy(alpha = 0.78f) else c.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tactilePressScale(interaction)
                                    .clip(RoundedCornerShape(16.dp))
                                    // Tapping the card safely toggles structured live preview (zero accidental note spawns!)
                                    .clickable(interactionSource = interaction, indication = null) {
                                        previewingId = if (isPreviewing) null else tpl.id
                                    },
                            ) {
                                Column(modifier = Modifier.padding(13.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(catColor),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tr(tpl.nameAr),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = c.foreground,
                                            )
                                            Text(
                                                text = tr(tpl.subtitleAr),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.muted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        AtelierChip(
                                            label = tr(tpl.badge),
                                            containerColor = catColor.copy(alpha = 0.14f),
                                            contentColor = catColor,
                                        )
                                        // 40.dp dedicated 1-tap quick-use button on the row
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = catColor.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, catColor.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable {
                                                    onDismiss()
                                                    onSelectTemplate(tpl)
                                                },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = tr("استخدام هذا القالب الآن"),
                                                    tint = catColor,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isPreviewing,
                                        enter = expandVertically(MoriyumiMotion.snappySpring()) + fadeIn(),
                                        exit = shrinkVertically(MoriyumiMotion.snappySpring()) + fadeOut(),
                                    ) {
                                        val expandedPreviewBlocks = remember(tpl.id, previewDateKey, previewDayAr) {
                                            val resolvedTitle = MoriyumiKnowledgeEngine.expandTemplate(
                                                template = tr(tpl.defaultTitle),
                                                title = tr(tpl.nameAr),
                                                dateKey = previewDateKey,
                                                timeLabel = previewTimeLabel,
                                                dayNameAr = previewDayAr,
                                            )
                                            val expandedBody = MoriyumiKnowledgeEngine.expandTemplate(
                                                template = tpl.bodyTemplate,
                                                title = resolvedTitle,
                                                dateKey = previewDateKey,
                                                timeLabel = previewTimeLabel,
                                                dayNameAr = previewDayAr,
                                            )
                                            MoriyumiKnowledgeEngine.parseReadingBlocks(expandedBody).take(7)
                                        }
                                        Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = c.surface,
                                                border = BorderStroke(1.dp, c.border.copy(alpha = 0.7f)),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(11.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    expandedPreviewBlocks.forEach { block ->
                                                        ReadingBlockCard(
                                                            block = block,
                                                            fontSizeSp = 13f,
                                                            onToggleChecklist = {},
                                                            onClickWikiLink = {},
                                                        )
                                                    }
                                                }
                                            }
                                            Button(
                                                onClick = {
                                                    onDismiss()
                                                    onSelectTemplate(tpl)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = c.primary, contentColor = c.onPrimary),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(tr("استخدام هذا القالب الآن"), fontWeight = FontWeight.Bold)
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
    }
}
