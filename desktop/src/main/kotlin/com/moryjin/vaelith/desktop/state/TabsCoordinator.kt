package com.moryjin.vaelith.desktop.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Top-level workspaces / studios available in VÆLITH Desktop.
 */
enum class DesktopStudio(
    val id: String,
    val labelAr: String,
    val shortcutHint: String,
) {
    NOTES(id = "notes", labelAr = "الملاحظات", shortcutHint = "Ctrl+1"),
    CALENDAR_KANBAN(id = "calendar_kanban", labelAr = "التقويم وكانبان", shortcutHint = "Ctrl+2"),
    IDEA_FOREST(id = "idea_forest", labelAr = "غابة الأفكار", shortcutHint = "Ctrl+3"),
    SOLAR_SYSTEM(id = "solar_system", labelAr = "المجموعة الشمسية", shortcutHint = "Ctrl+4"),
    KNOWLEDGE_GRAPH(id = "knowledge_graph", labelAr = "خريطة المعرفة", shortcutHint = "Ctrl+5"),
    DIAGRAMS(id = "diagrams", labelAr = "المخططات", shortcutHint = "Ctrl+6"),
    INK_NOTEBOOK(id = "ink_notebook", labelAr = "دفتر الحبر", shortcutHint = "Ctrl+7"),
    PDF_VIEWER(id = "pdf_viewer", labelAr = "قارئ PDF", shortcutHint = "Ctrl+8"),
    FLASHCARDS(id = "flashcards", labelAr = "البطاقات التعليمية", shortcutHint = "Ctrl+9"),
    FOCUS(id = "focus", labelAr = "جلسة التركيز", shortcutHint = "Ctrl+Shift+F"),
    ACHIEVEMENTS(id = "achievements", labelAr = "الإنجازات والملصقات", shortcutHint = "Ctrl+Shift+A"),
    ORGANIZE(id = "organize", labelAr = "التنظيم والمجلدات", shortcutHint = "Ctrl+Shift+O"),
    TRASH(id = "trash", labelAr = "سلة المهملات", shortcutHint = ""),
    SETTINGS(id = "settings", labelAr = "الإعدادات", shortcutHint = "Ctrl+,"),
}

sealed interface WorkspaceTab {
    val id: String
    val title: String

    data class NoteTab(
        val noteId: String,
        override val title: String,
    ) : WorkspaceTab {
        override val id: String = "note:$noteId"
    }

    data class StudioTab(
        val studio: DesktopStudio,
    ) : WorkspaceTab {
        override val id: String = "studio:${studio.id}"
        override val title: String = studio.labelAr
    }
}

data class TabsState(
    val tabs: List<WorkspaceTab>,
    val activeTabId: String,
) {
    val activeTab: WorkspaceTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val activeStudio: DesktopStudio?
        get() = (activeTab as? WorkspaceTab.StudioTab)?.studio
}

/**
 * Coordinates open desktop workspace tabs (notes + studios), deduplication,
 * neighbor fallback on close, and Ctrl+Tab / Ctrl+Shift+Tab cycling.
 */
class TabsCoordinator(
    initialStudio: DesktopStudio = DesktopStudio.NOTES,
) {
    private val initialTab = WorkspaceTab.StudioTab(initialStudio)

    private val _state = MutableStateFlow(
        TabsState(
            tabs = listOf(initialTab),
            activeTabId = initialTab.id,
        ),
    )
    val state: StateFlow<TabsState> = _state.asStateFlow()

    fun openNote(noteId: String, title: String) {
        val tabId = "note:$noteId"
        val displayTitle = title.trim().ifEmpty { "ملاحظة جديدة" }
        _state.update { current ->
            val existingIndex = current.tabs.indexOfFirst { it.id == tabId }
            if (existingIndex >= 0) {
                val updatedTabs = current.tabs.toMutableList()
                val existing = updatedTabs[existingIndex]
                if (existing is WorkspaceTab.NoteTab && existing.title != displayTitle) {
                    updatedTabs[existingIndex] = existing.copy(title = displayTitle)
                }
                current.copy(
                    tabs = updatedTabs,
                    activeTabId = tabId,
                )
            } else {
                val newTab = WorkspaceTab.NoteTab(noteId = noteId, title = displayTitle)
                current.copy(
                    tabs = current.tabs + newTab,
                    activeTabId = newTab.id,
                )
            }
        }
    }

    fun openStudio(studio: DesktopStudio) {
        val tab = WorkspaceTab.StudioTab(studio)
        _state.update { current ->
            if (current.tabs.any { it.id == tab.id }) {
                current.copy(activeTabId = tab.id)
            } else {
                current.copy(
                    tabs = current.tabs + tab,
                    activeTabId = tab.id,
                )
            }
        }
    }

    fun closeAllNoteTabs() {
        _state.update { current ->
            val remaining = current.tabs.filterNot { it is WorkspaceTab.NoteTab }
            val safeTabs = remaining.ifEmpty { listOf(initialTab) }
            val nextActive = if (safeTabs.any { it.id == current.activeTabId }) current.activeTabId else safeTabs.first().id
            TabsState(tabs = safeTabs, activeTabId = nextActive)
        }
    }

    fun selectTab(tabId: String) {
        _state.update { current ->
            if (current.tabs.any { it.id == tabId }) {
                current.copy(activeTabId = tabId)
            } else {
                current
            }
        }
    }

    fun closeTab(tabId: String) {
        _state.update { current ->
            val closeIndex = current.tabs.indexOfFirst { it.id == tabId }
            if (closeIndex < 0) return@update current

            val remaining = current.tabs.filterNot { it.id == tabId }
            if (remaining.isEmpty()) {
                val fallback = WorkspaceTab.StudioTab(DesktopStudio.NOTES)
                return@update TabsState(
                    tabs = listOf(fallback),
                    activeTabId = fallback.id,
                )
            }

            val nextActiveId = if (current.activeTabId == tabId) {
                val neighborIndex = (closeIndex - 1).coerceAtLeast(0).coerceAtMost(remaining.lastIndex)
                remaining[neighborIndex].id
            } else {
                current.activeTabId
            }

            TabsState(
                tabs = remaining,
                activeTabId = nextActiveId,
            )
        }
    }

    fun nextTab() {
        _state.update { current ->
            if (current.tabs.size <= 1) return@update current
            val currentIndex = current.tabs.indexOfFirst { it.id == current.activeTabId }.coerceAtLeast(0)
            val nextIndex = (currentIndex + 1) % current.tabs.size
            current.copy(activeTabId = current.tabs[nextIndex].id)
        }
    }

    fun prevTab() {
        _state.update { current ->
            if (current.tabs.size <= 1) return@update current
            val currentIndex = current.tabs.indexOfFirst { it.id == current.activeTabId }.coerceAtLeast(0)
            val prevIndex = (currentIndex - 1 + current.tabs.size) % current.tabs.size
            current.copy(activeTabId = current.tabs[prevIndex].id)
        }
    }

    fun updateNoteTitle(noteId: String, newTitle: String) {
        val tabId = "note:$noteId"
        val cleanTitle = newTitle.trim().ifEmpty { "ملاحظة جديدة" }
        _state.update { current ->
            var changed = false
            val updatedTabs = current.tabs.map { tab ->
                if (tab is WorkspaceTab.NoteTab && tab.id == tabId && tab.title != cleanTitle) {
                    changed = true
                    tab.copy(title = cleanTitle)
                } else {
                    tab
                }
            }
            if (changed) current.copy(tabs = updatedTabs) else current
        }
    }
}
