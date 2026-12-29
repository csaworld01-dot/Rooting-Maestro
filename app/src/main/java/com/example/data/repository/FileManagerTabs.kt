package com.example.data.repository

/**
 * Pure, testable browser-tab state for Maestro File Commander (Material 3 & Award BIOS).
 * Each tab owns its own path, backend mode, back/forward history, scroll offset, and filter state.
 */
data class FileManagerTab(
    val id: Long,
    val path: String,
    val preferredBackend: FileAccessBackend = FileAccessBackend.AUTO,
    val history: List<String> = listOf(FileManagerEngine.normalizePath(path)),
    val historyIndex: Int = 0,
    val scrollOffsetPx: Int = 0,
    val showHidden: Boolean = false,
    val searchQuery: String = ""
) {
    val title: String
        get() = FileManagerTabController.folderDisplayName(path)

    val canGoBack: Boolean
        get() = historyIndex > 0

    val canGoForward: Boolean
        get() = historyIndex < history.lastIndex
}

data class FileManagerTabsState(
    val tabs: List<FileManagerTab>,
    val activeTabId: Long,
    val nextTabId: Long
) {
    val activeTab: FileManagerTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()
}

object FileManagerTabController {

    fun initial(homePath: String): FileManagerTabsState {
        val norm = FileManagerEngine.normalizePath(homePath)
        val first = FileManagerTab(id = 1L, path = norm, history = listOf(norm), historyIndex = 0)
        return FileManagerTabsState(tabs = listOf(first), activeTabId = 1L, nextTabId = 2L)
    }

    fun folderDisplayName(rawPath: String): String {
        val norm = FileManagerEngine.normalizePath(rawPath)
        if (norm == "/") return "/"
        return norm.substringAfterLast('/').ifBlank { "/" }
    }

    fun selectTab(state: FileManagerTabsState, tabId: Long): FileManagerTabsState {
        if (state.tabs.none { it.id == tabId }) return state
        return state.copy(activeTabId = tabId)
    }

    /**
     * Opens a new tab at the SAME path (and backend mode) as the current active tab.
     */
    fun openNewTab(state: FileManagerTabsState): FileManagerTabsState {
        val current = state.activeTab
        val newId = state.nextTabId
        val newTab = FileManagerTab(
            id = newId,
            path = current.path,
            preferredBackend = current.preferredBackend,
            history = listOf(current.path),
            historyIndex = 0,
            scrollOffsetPx = 0,
            showHidden = current.showHidden,
            searchQuery = ""
        )
        return state.copy(
            tabs = state.tabs + newTab,
            activeTabId = newId,
            nextTabId = newId + 1L
        )
    }

    /**
     * Duplicates a tab right next to the original, keeping its full path, mode, history, and scroll position.
     */
    fun duplicateTab(state: FileManagerTabsState, tabId: Long): FileManagerTabsState {
        val idx = state.tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return state
        val source = state.tabs[idx]
        val newId = state.nextTabId
        val copy = source.copy(id = newId)
        val updated = state.tabs.toMutableList().apply { add(idx + 1, copy) }
        return state.copy(
            tabs = updated,
            activeTabId = newId,
            nextTabId = newId + 1L
        )
    }

    /**
     * Closes a tab. If only 1 tab remains, resets that tab to [homePath] instead of closing File Manager.
     */
    fun closeTab(state: FileManagerTabsState, tabId: Long, homePath: String): FileManagerTabsState {
        val normHome = FileManagerEngine.normalizePath(homePath)
        if (state.tabs.size <= 1) {
            val only = state.tabs.first()
            val reset = only.copy(
                path = normHome,
                history = listOf(normHome),
                historyIndex = 0,
                scrollOffsetPx = 0,
                searchQuery = ""
            )
            return state.copy(tabs = listOf(reset), activeTabId = reset.id)
        }
        val removeIdx = state.tabs.indexOfFirst { it.id == tabId }
        if (removeIdx < 0) return state
        val remaining = state.tabs.toMutableList().apply { removeAt(removeIdx) }
        val nextActiveId = if (state.activeTabId == tabId) {
            remaining[(removeIdx - 1).coerceIn(0, remaining.lastIndex)].id
        } else {
            state.activeTabId
        }
        return state.copy(tabs = remaining, activeTabId = nextActiveId)
    }

    fun navigateTo(state: FileManagerTabsState, tabId: Long, rawPath: String): FileManagerTabsState {
        val norm = FileManagerEngine.normalizePath(rawPath)
        return updateTab(state, tabId) { tab ->
            if (tab.path == norm) return@updateTab tab
            val truncated = tab.history.take(tab.historyIndex + 1)
            val newHistory = (truncated + norm).takeLast(40)
            tab.copy(
                path = norm,
                history = newHistory,
                historyIndex = newHistory.lastIndex,
                scrollOffsetPx = 0,
                searchQuery = ""
            )
        }
    }

    fun goBack(state: FileManagerTabsState, tabId: Long): FileManagerTabsState =
        updateTab(state, tabId) { tab ->
            if (!tab.canGoBack) return@updateTab tab
            val nextIdx = tab.historyIndex - 1
            tab.copy(
                path = tab.history[nextIdx],
                historyIndex = nextIdx,
                scrollOffsetPx = 0,
                searchQuery = ""
            )
        }

    fun goForward(state: FileManagerTabsState, tabId: Long): FileManagerTabsState =
        updateTab(state, tabId) { tab ->
            if (!tab.canGoForward) return@updateTab tab
            val nextIdx = tab.historyIndex + 1
            tab.copy(
                path = tab.history[nextIdx],
                historyIndex = nextIdx,
                scrollOffsetPx = 0,
                searchQuery = ""
            )
        }

    fun setBackend(
        state: FileManagerTabsState,
        tabId: Long,
        backend: FileAccessBackend
    ): FileManagerTabsState = updateTab(state, tabId) { it.copy(preferredBackend = backend) }

    fun setScrollOffset(
        state: FileManagerTabsState,
        tabId: Long,
        scrollOffsetPx: Int
    ): FileManagerTabsState = updateTab(state, tabId) {
        val clamped = scrollOffsetPx.coerceAtLeast(0)
        if (it.scrollOffsetPx == clamped) it else it.copy(scrollOffsetPx = clamped)
    }

    fun setShowHidden(
        state: FileManagerTabsState,
        tabId: Long,
        showHidden: Boolean
    ): FileManagerTabsState = updateTab(state, tabId) { it.copy(showHidden = showHidden) }

    fun setSearchQuery(
        state: FileManagerTabsState,
        tabId: Long,
        query: String
    ): FileManagerTabsState = updateTab(state, tabId) { it.copy(searchQuery = query) }

    fun syncResolvedPath(
        state: FileManagerTabsState,
        tabId: Long,
        rawResolvedPath: String
    ): FileManagerTabsState {
        val norm = FileManagerEngine.normalizePath(rawResolvedPath)
        return updateTab(state, tabId) { tab ->
            if (tab.path == norm) tab
            else {
                val updatedHistory = tab.history.toMutableList().apply {
                    if (tab.historyIndex in indices) this[tab.historyIndex] = norm
                }
                tab.copy(path = norm, history = updatedHistory)
            }
        }
    }

    private inline fun updateTab(
        state: FileManagerTabsState,
        tabId: Long,
        transform: (FileManagerTab) -> FileManagerTab
    ): FileManagerTabsState {
        val idx = state.tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return state
        val old = state.tabs[idx]
        val updated = transform(old)
        if (updated == old) return state
        val list = state.tabs.toMutableList().apply { set(idx, updated) }
        return state.copy(tabs = list)
    }
}
