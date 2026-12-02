package com.guilnunes.herald.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.util.UUID

/** A page the user chose to keep in Herald (shared to Herald, added from search or brought in by a synced playlist). */
@Serializable
data class LibraryPage(
    val id: String,
    val title: String,
    val icon: String? = null,
    val addedAt: Long = 0,
    /** True when Notion last refused Herald access to this page (not shared with the connection). */
    val unreachable: Boolean = false,
)

/**
 * An ordered list of library pages. When [sourcePageId] is set, the playlist follows a Notion page:
 * every page linked from it, in the order it appears, replaces the list on each sync.
 */
@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val pageIds: List<String> = emptyList(),
    val sourcePageId: String? = null,
    val syncedAt: Long = 0,
) {
    val synced: Boolean get() = sourcePageId != null
}

@Serializable
data class LibraryData(
    val pages: List<LibraryPage> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
)

/** Pure library operations, kept separate from storage so they can be unit tested. */
object LibraryOps {

    /** Adds pages (or refreshes title and icon of pages already there). New pages go to the top. */
    fun addPages(d: LibraryData, pages: List<LibraryPage>): LibraryData {
        val existing = d.pages.associateBy { it.id }
        val fresh = pages.filter { it.id !in existing }.distinctBy { it.id }
        val updated = d.pages.map { old ->
            val p = pages.firstOrNull { it.id == old.id } ?: return@map old
            old.copy(title = p.title.ifBlank { old.title }, icon = p.icon ?: old.icon, unreachable = p.unreachable)
        }
        return d.copy(pages = fresh.reversed() + updated)
    }

    /** Records whether Herald could reach a page the last time it tried. */
    fun setReachable(d: LibraryData, id: String, reachable: Boolean): LibraryData =
        d.copy(pages = d.pages.map { if (it.id == id && it.unreachable == reachable) it.copy(unreachable = !reachable) else it })

    /** Removes a page from the library and from every playlist that was built by hand. */
    fun removePage(d: LibraryData, id: String): LibraryData = d.copy(
        pages = d.pages.filterNot { it.id == id },
        playlists = d.playlists.map { pl -> if (pl.synced) pl else pl.copy(pageIds = pl.pageIds - id) },
    )

    fun createPlaylist(d: LibraryData, name: String, id: String = UUID.randomUUID().toString(), sourcePageId: String? = null): Pair<LibraryData, Playlist> {
        val pl = Playlist(id = id, name = name.trim().ifBlank { "Playlist" }, sourcePageId = sourcePageId)
        return d.copy(playlists = d.playlists + pl) to pl
    }

    fun rename(d: LibraryData, playlistId: String, name: String): LibraryData =
        edit(d, playlistId) { it.copy(name = name.trim().ifBlank { it.name }) }

    fun deletePlaylist(d: LibraryData, playlistId: String): LibraryData =
        d.copy(playlists = d.playlists.filterNot { it.id == playlistId })

    fun addToPlaylist(d: LibraryData, playlistId: String, pageId: String): LibraryData =
        edit(d, playlistId) { if (pageId in it.pageIds) it else it.copy(pageIds = it.pageIds + pageId) }

    fun removeFromPlaylist(d: LibraryData, playlistId: String, index: Int): LibraryData =
        edit(d, playlistId) { pl -> pl.copy(pageIds = pl.pageIds.filterIndexed { i, _ -> i != index }) }

    fun move(d: LibraryData, playlistId: String, from: Int, to: Int): LibraryData = edit(d, playlistId) { pl ->
        if (from !in pl.pageIds.indices || to !in pl.pageIds.indices || from == to) return@edit pl
        val list = pl.pageIds.toMutableList()
        list.add(to, list.removeAt(from))
        pl.copy(pageIds = list)
    }

    fun setSyncedPages(d: LibraryData, playlistId: String, pageIds: List<String>, now: Long): LibraryData =
        edit(d, playlistId) { it.copy(pageIds = pageIds.distinct(), syncedAt = now) }

    private inline fun edit(d: LibraryData, playlistId: String, f: (Playlist) -> Playlist): LibraryData =
        d.copy(playlists = d.playlists.map { if (it.id == playlistId) f(it) else it })
}

/** A page linked from another page, with the title the link shows (may be blank). */
data class LinkedPage(val id: String, val titleHint: String)

/**
 * Finds every Notion page a page points to, in reading order: page mentions (also inside tables),
 * links to Notion pages, "link to page" blocks and child pages. Databases and outside links are ignored.
 */
object LinkExtractor {

    fun linkedPages(tree: List<BlockNode>, selfId: String): List<LinkedPage> {
        val self = TextUtil.normalizeId(selfId)
        val out = LinkedHashMap<String, LinkedPage>()
        fun add(rawId: String?, title: String) {
            val id = rawId?.let { runCatching { TextUtil.normalizeId(it) }.getOrNull() } ?: return
            if (id.length != 36 || id == self) return
            val old = out[id]
            if (old == null) out[id] = LinkedPage(id, title.trim())
            else if (old.titleHint.isBlank() && title.isNotBlank()) out[id] = old.copy(titleHint = title.trim())
        }

        fun walkJson(e: JsonElement) {
            when (e) {
                is JsonArray -> e.forEach(::walkJson)
                is JsonObject -> {
                    val type = e.str("type")
                    val mention = e["mention"] as? JsonObject
                    if (type == "mention" && mention != null) {
                        if (mention.str("type") == "page") add((mention["page"] as? JsonObject)?.str("id"), e.str("plain_text") ?: "")
                        return
                    }
                    if (type == "text") {
                        val href = e.str("href") ?: ((e["text"] as? JsonObject)?.get("link") as? JsonObject)?.str("url")
                        if (href != null && isNotionLink(href)) add(TextUtil.extractPageId(href), e.str("plain_text") ?: "")
                        return
                    }
                    e.values.forEach(::walkJson)
                }
                else -> Unit
            }
        }

        fun walk(nodes: List<BlockNode>) {
            for (n in nodes) {
                when (n.type) {
                    "child_page" -> add(n.id, n.body?.str("title") ?: "")
                    "link_to_page" -> if (n.body?.str("type") == "page_id") add(n.body?.str("page_id"), "")
                    "child_database" -> Unit
                    else -> n.body?.let(::walkJson)
                }
                walk(n.children)
            }
        }

        walk(tree)
        return out.values.toList()
    }

    private fun isNotionLink(href: String): Boolean {
        val h = href.trim().lowercase()
        return h.startsWith("/") || "notion.so" in h || "notion.site" in h || "notion.com" in h
    }
}

/** Library storage: one small JSON file, observed through [data]. */
class Library(private val file: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryData> = _data

    private fun load(): LibraryData =
        runCatching { json.decodeFromString<LibraryData>(file.readText()) }.getOrDefault(LibraryData())

    @Synchronized
    fun update(f: (LibraryData) -> LibraryData): LibraryData {
        val next = f(_data.value)
        _data.value = next
        runCatching { file.writeText(json.encodeToString(next)) }
        return next
    }

    fun page(id: String): LibraryPage? = _data.value.pages.firstOrNull { it.id == id }
    fun playlist(id: String): Playlist? = _data.value.playlists.firstOrNull { it.id == id }
}
