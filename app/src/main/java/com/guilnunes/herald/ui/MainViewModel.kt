package com.guilnunes.herald.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.guilnunes.herald.HeraldApp
import com.guilnunes.herald.data.LibraryOps
import com.guilnunes.herald.data.PageRef
import com.guilnunes.herald.data.TextUtil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class Screen { SETUP, HOME, READER, SETTINGS }

/** What the Settings screen knows about the Notion connection. */
sealed interface Connection {
    data object Checking : Connection
    data class Ok(val workspace: String?, val visiblePages: Int, val more: Boolean) : Connection
    data class Failed(val message: String) : Connection
}

enum class HomeTab(val label: String) { LIBRARY("Library"), PLAYLISTS("Playlists"), SEARCH("Search") }

data class SearchState(
    val query: String = "",
    val results: List<PageRef> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val herald = app as HeraldApp
    val repo = herald.repo
    val engine = herald.engine
    val smart = herald.smart

    private val _screen = MutableStateFlow(if (repo.prefs.token == null) Screen.SETUP else Screen.HOME)
    val screen: StateFlow<Screen> = _screen

    private val _search = MutableStateFlow(SearchState())
    val search: StateFlow<SearchState> = _search

    private val _setupError = MutableStateFlow<String?>(null)
    val setupError: StateFlow<String?> = _setupError
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking

    private var searchJob: Job? = null

    val library = repo.library.data

    private val _tab = MutableStateFlow(if (repo.library.data.value.pages.isEmpty()) HomeTab.SEARCH else HomeTab.LIBRARY)
    val tab: StateFlow<HomeTab> = _tab

    /** Playlist open in the Playlists tab, or null for the list of playlists. */
    private val _openPlaylist = MutableStateFlow<String?>(null)
    val openPlaylist: StateFlow<String?> = _openPlaylist

    /** Short description of library work in progress ("Adding 2 pages…"), shown as a progress bar. */
    private val _working = MutableStateFlow<String?>(null)
    val working: StateFlow<String?> = _working

    fun selectTab(t: HomeTab) { _tab.value = t }

    private val _connection = MutableStateFlow<Connection>(Connection.Checking)
    val connection: StateFlow<Connection> = _connection

    fun openSettings() {
        _setupError.value = null
        _screen.value = Screen.SETTINGS
        checkConnection()
    }

    /** Asks Notion who this connection is and how many pages it can see. */
    fun checkConnection() {
        viewModelScope.launch {
            _connection.value = Connection.Checking
            _connection.value = try {
                val workspace = runCatching { repo.api.workspaceName() }.getOrNull()
                val (pages, next) = repo.api.search("")
                Connection.Ok(workspace, pages.size, next != null)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Connection.Failed(e.message ?: "Couldn't reach Notion.")
            }
        }
    }

    /** Forgets the secret. Library, playlists and offline copies stay on the phone. */
    fun disconnect() {
        engine.close()
        repo.prefs.token = null
        _search.value = SearchState()
        _setupError.value = null
        _screen.value = Screen.SETUP
    }
    fun showPlaylist(id: String?) { _openPlaylist.value = id }

    private fun toast(msg: String) =
        android.widget.Toast.makeText(getApplication(), msg, android.widget.Toast.LENGTH_LONG).show()

    private fun work(label: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            _working.value = label
            try { block() } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                toast(e.message ?: "Something went wrong.")
            } finally { _working.value = null }
        }
    }

    fun addToLibrary(ids: List<String>) = work(if (ids.size == 1) "Adding to library…" else "Adding ${ids.size} pages…") {
        val (added, failed) = repo.addToLibrary(ids)
        toast(when {
            added.isEmpty() -> "Herald can't see that page. In Notion, add the Herald connection to it or a page above it."
            failed.isNotEmpty() -> "Added ${added.size}. ${failed.size} couldn't be reached."
            added.size == 1 -> "Added to library: ${added[0].title}"
            else -> "Added ${added.size} pages to the library."
        })
    }

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    /** Pull to refresh on the Library: re-sync playlists that follow Notion pages and update every page. */
    fun refreshLibrary() {
        if (_refreshing.value) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                val r = repo.refreshLibrary { done, total -> _working.value = "Updating $done of $total pages…" }
                toast(buildString {
                    append(if (r.pages == 1) "1 page up to date." else "${r.pages} pages checked.")
                    if (r.playlists > 0) append(" ${r.playlists} ${if (r.playlists == 1) "playlist" else "playlists"} synced.")
                    if (r.unreachable > 0) append(" ${r.unreachable} not shared with Herald in Notion.")
                    if (r.failed > 0) append(" ${r.failed} couldn't update: ${r.error ?: "network error"}")
                })
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                toast(e.message ?: "Couldn't refresh.")
            } finally {
                _working.value = null
                _refreshing.value = false
            }
        }
    }

    fun removeFromLibrary(id: String) { repo.library.update { LibraryOps.removePage(it, id) } }

    fun createPlaylist(name: String, firstPage: String? = null): String {
        var id = ""
        repo.library.update { d ->
            val (next, pl) = LibraryOps.createPlaylist(d, name)
            id = pl.id
            if (firstPage != null) LibraryOps.addToPlaylist(next, pl.id, firstPage) else next
        }
        return id
    }

    fun renamePlaylist(id: String, name: String) { repo.library.update { LibraryOps.rename(it, id, name) } }
    fun deletePlaylist(id: String) {
        repo.library.update { LibraryOps.deletePlaylist(it, id) }
        if (_openPlaylist.value == id) _openPlaylist.value = null
    }
    fun addToPlaylist(playlistId: String, pageId: String) { repo.library.update { LibraryOps.addToPlaylist(it, playlistId, pageId) } }
    fun removeFromPlaylist(playlistId: String, index: Int) { repo.library.update { LibraryOps.removeFromPlaylist(it, playlistId, index) } }
    fun movePlaylistItem(playlistId: String, from: Int, to: Int) { repo.library.update { LibraryOps.move(it, playlistId, from, to) } }

    /** Turns a Notion page into a playlist of the pages it links to (or re-syncs that playlist). */
    fun syncFromNotion(sourcePageId: String) = work("Reading the links on that page…") {
        val (pl, failed) = repo.syncFromNotion(sourcePageId)
        _tab.value = HomeTab.PLAYLISTS
        _openPlaylist.value = pl.id
        toast(buildString {
            append("${pl.name}: ${pl.pageIds.size} ${if (pl.pageIds.size == 1) "page" else "pages"}.")
            if (failed > 0) {
                append(" $failed linked ${if (failed == 1) "page" else "pages"} Herald can't see.")
                repo.lastError?.let { append(" $it") }
            }
        })
    }

    fun playPlaylist(id: String, start: Int = 0) {
        val pl = repo.library.playlist(id) ?: return
        if (pl.pageIds.isEmpty()) { toast("This playlist is empty."); return }
        engine.playPlaylist(pl.id, pl.name, pl.pageIds, start)
        _screen.value = Screen.READER
    }

    init {
        if (repo.prefs.token != null) {
            runSearch("", immediate = true)
            viewModelScope.launch { runCatching { repo.repairTitles() } }
        }
    }

    fun go(s: Screen) { _screen.value = s }

    fun openPage(id: String) {
        engine.open(id)
        _screen.value = Screen.READER
    }

    /** A Notion link shared to Herald goes into the library (several links at once are fine). */
    fun handleShared(text: String): Boolean {
        val ids = TextUtil.extractPageIds(text)
        if (ids.isEmpty() || repo.prefs.token == null) return false
        _screen.value = Screen.HOME
        _tab.value = HomeTab.LIBRARY
        addToLibrary(ids)
        return true
    }

    fun onQuery(q: String) {
        _search.value = _search.value.copy(query = q)
        runSearch(q, immediate = false)
    }

    fun retrySearch() = runSearch(_search.value.query, immediate = true)

    private fun runSearch(q: String, immediate: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (!immediate) delay(450)
            _search.value = _search.value.copy(loading = true, error = null)
            try {
                val (pages, _) = repo.api.search(q.trim())
                _search.value = _search.value.copy(results = pages, loading = false)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _search.value = _search.value.copy(loading = false, error = e.message ?: "Search failed.")
            }
        }
    }

    fun saveToken(token: String, fromSettings: Boolean = false) {
        val t = token.trim()
        if (t.isEmpty()) { _setupError.value = "Paste the token first."; return }
        val previous = repo.prefs.token
        repo.prefs.token = t
        _checking.value = true
        _setupError.value = null
        viewModelScope.launch {
            try {
                val (pages, _) = repo.api.search("")
                _checking.value = false
                _search.value = SearchState(results = pages)
                _setupError.value = if (pages.isEmpty()) "Token works, but no pages are connected yet. Do step 2, then search again." else null
                if (fromSettings) {
                    _screen.value = Screen.SETTINGS
                    checkConnection()
                } else _screen.value = Screen.HOME
            } catch (e: Exception) {
                repo.prefs.token = previous
                _checking.value = false
                _setupError.value = e.message ?: "That token didn't work."
            }
        }
    }
}
