package com.guilnunes.herald.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File

enum class Lang(val code: String, val label: String) { EN("en-US", "EN"), PT("pt-BR", "PT") }

@Serializable
data class SavedPage(val id: String, val title: String, val icon: String? = null, val lastOpened: Long, val percent: Int = 0)

class Prefs(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("herald", Context.MODE_PRIVATE)

    var token: String?
        get() = p.getString("token", null)?.takeIf { it.isNotBlank() }
        set(v) { p.edit().putString("token", v?.trim()).apply() }

    var rate: Float
        get() = p.getFloat("rate", 1.0f)
        set(v) { p.edit().putFloat("rate", v).apply() }

    fun position(pageId: String): Int = p.getInt("pos:$pageId", 0)
    fun setPosition(pageId: String, item: Int) { p.edit().putInt("pos:$pageId", item).apply() }

    /** True once the pages read before the library existed were copied into it. */
    var libraryMigrated: Boolean
        get() = p.getBoolean("libraryMigrated", false)
        set(v) { p.edit().putBoolean("libraryMigrated", v).apply() }

    /** Speech engine package chosen in Settings, or null for the phone's default engine. */
    var ttsEngine: String?
        get() = p.getString("ttsEngine", null)
        set(v) { p.edit().putString("ttsEngine", v).apply() }

    /** Voice chosen for a language (Android voice name), or null to let Herald pick the best offline voice. */
    fun voice(lang: Lang): String? = p.getString("voice:${lang.name}", null)
    fun setVoice(lang: Lang, name: String?) { p.edit().putString("voice:${lang.name}", name).apply() }

    fun lang(pageId: String): Lang = runCatching { Lang.valueOf(p.getString("lang:$pageId", null) ?: "EN") }.getOrDefault(Lang.EN)
    fun setLang(pageId: String, l: Lang) { p.edit().putString("lang:$pageId", l.name).apply() }
}

/** Fetches pages from Notion, flattens them and keeps an offline copy of everything opened. */
class Repository(context: Context, val prefs: Prefs) {

    val api = NotionApi { prefs.token }
    private val dir = File(context.filesDir, "pages").apply { mkdirs() }
    private val indexFile = File(context.filesDir, "saved.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _saved = MutableStateFlow(loadIndex())
    val saved: StateFlow<List<SavedPage>> = _saved

    private val memory = HashMap<String, Script>()

    /** Pages kept in Herald and the playlists built from them. */
    val library = Library(File(context.filesDir, "library.json"))

    init {
        // Pages read before v1.0.21 lived only in the offline list. Copy them into the library once.
        if (!prefs.libraryMigrated) {
            val old = _saved.value.sortedBy { it.lastOpened }.map { LibraryPage(it.id, it.title, it.icon, it.lastOpened) }
            library.update { LibraryOps.addPages(it, old) }
            prefs.libraryMigrated = true
        }
    }

    /** Library titles follow the page: whenever a page is read, its library entry gets the current title and icon. */
    private fun syncLibraryEntry(id: String, title: String, icon: String?) {
        val entry = library.page(id) ?: return
        if (title.isBlank() || (entry.title == title && (icon == null || entry.icon == icon) && !entry.unreachable)) return
        library.update { LibraryOps.addPages(it, listOf(LibraryPage(id, title, icon ?: entry.icon, entry.addedAt))) }
    }

    /** Re-reads titles for library pages that show as Untitled or blank. Returns how many were fixed. */
    suspend fun repairTitles(): Int {
        var fixed = 0
        for (p in library.data.value.pages.filter { isPlaceholder(it.title) }) {
            val ref = runCatching { pageRef(p.id) }.getOrNull() ?: continue
            if (!isPlaceholder(ref.title)) { syncLibraryEntry(p.id, ref.title, ref.icon); fixed++ }
        }
        return fixed
    }

    /** Title and icon of a page, straight from Notion. */
    suspend fun pageRef(rawId: String): PageRef = withContext(Dispatchers.IO) {
        val id = TextUtil.normalizeId(rawId)
        val page = api.page(id)
        PageRef(id, NotionText.pageTitle(page), page.str("last_edited_time") ?: "", NotionText.pageIcon(page))
    }

    /**
     * Adds pages to the library, reading each title and icon from Notion.
     * Returns the pages added and the ids Herald could not reach.
     */
    /** Last Notion error met while adding pages, shown to the user when some pages fail. */
    var lastError: String? = null
        private set

    suspend fun addToLibrary(ids: List<String>, hints: Map<String, String> = emptyMap()): Pair<List<LibraryPage>, List<String>> {
        lastError = null
        val added = mutableListOf<LibraryPage>()
        val failed = mutableListOf<String>()
        val now = System.currentTimeMillis()
        for (raw in ids.distinct()) {
            val id = TextUtil.normalizeId(raw)
            try {
                val ref = pageRef(id)
                val hint = hints[id]
                val title = if (isPlaceholder(ref.title) && !hint.isNullOrBlank() && !isPlaceholder(hint)) hint else ref.title
                added += LibraryPage(id, title, ref.icon, now)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastError = e.message
                val hint = hints[id]
                when {
                    hint != null && !isPlaceholder(hint) -> added += LibraryPage(id, hint, null, now, unreachable = isAccessError(e))
                    // A page linked from a playlist source stays in the playlist; its title heals once Herald can read it.
                    id in hints -> { added += LibraryPage(id, "Untitled", null, now, unreachable = isAccessError(e)); failed += id }
                    else -> failed += id
                }
            }
        }
        library.update { LibraryOps.addPages(it, added) }
        return added to failed
    }

    /** Every page linked from a Notion page, in the order they appear. */
    suspend fun linkedPages(rawId: String): List<LinkedPage> = withContext(Dispatchers.IO) {
        val id = TextUtil.normalizeId(rawId)
        LinkExtractor.linkedPages(fetchTree(id) {}, id)
    }

    /**
     * Creates a playlist that follows a Notion page, or re-syncs it when one already exists for that page.
     * Returns the playlist and the number of linked pages Herald could not reach.
     */
    suspend fun syncFromNotion(sourceRawId: String): Pair<Playlist, Int> {
        val sourceId = TextUtil.normalizeId(sourceRawId)
        val source = pageRef(sourceId)
        val links = linkedPages(sourceId)
        val (added, failed) = addToLibrary(links.map { it.id }, links.associate { it.id to it.titleHint })
        val okIds = links.map { it.id }.filter { id -> added.any { it.id == id } }
        val existing = library.data.value.playlists.firstOrNull { it.sourcePageId == sourceId }
        val playlistId = existing?.id ?: run {
            var created: Playlist? = null
            library.update { d -> LibraryOps.createPlaylist(d, source.title, sourcePageId = sourceId).also { created = it.second }.first }
            created!!.id
        }
        library.update { d ->
            val renamed = LibraryOps.rename(d, playlistId, source.title)
            LibraryOps.setSyncedPages(renamed, playlistId, okIds, System.currentTimeMillis())
        }
        return library.playlist(playlistId)!! to failed.size
    }

    private fun loadIndex(): List<SavedPage> =
        runCatching { json.decodeFromString<List<SavedPage>>(indexFile.readText()) }.getOrDefault(emptyList())

    @Synchronized
    private fun writeIndex(list: List<SavedPage>) {
        _saved.value = list.sortedByDescending { it.lastOpened }
        runCatching { indexFile.writeText(json.encodeToString(_saved.value)) }
    }

    fun markOpened(script: Script, icon: String? = null) {
        val others = _saved.value.filterNot { it.id == script.pageId }
        val old = _saved.value.firstOrNull { it.id == script.pageId }
        writeIndex(others + SavedPage(script.pageId, script.title, icon ?: old?.icon, System.currentTimeMillis(), old?.percent ?: 0))
    }

    fun updatePercent(pageId: String, percent: Int) {
        val list = _saved.value
        val i = list.indexOfFirst { it.id == pageId }
        if (i < 0 || list[i].percent == percent) return
        _saved.value = list.toMutableList().also { it[i] = it[i].copy(percent = percent) }
        runCatching { indexFile.writeText(json.encodeToString(_saved.value)) }
    }

    fun forget(pageId: String) {
        File(dir, "$pageId.json").delete()
        memory.remove(pageId)
        writeIndex(_saved.value.filterNot { it.id == pageId })
    }

    private fun cached(id: String): Script? =
        memory[id] ?: runCatching { json.decodeFromString<Script>(File(dir, "$id.json").readText()) }.getOrNull()?.also { memory[id] = it }

    private fun store(s: Script) {
        memory[s.pageId] = s
        runCatching { File(dir, "${s.pageId}.json").writeText(json.encodeToString(s)) }
    }

    /**
     * Returns the page script. Uses the offline copy when Notion says nothing changed, or when offline.
     * [onProgress] receives the number of blocks fetched so far.
     */
    suspend fun load(rawId: String, forceRefresh: Boolean = false, onProgress: (Int) -> Unit = {}): Script = withContext(Dispatchers.IO) {
        val id = TextUtil.normalizeId(rawId)
        val local = cached(id)
        val page: JsonObject = try {
            api.page(id)
        } catch (e: NotionException) {
            if (local != null && e.status == 0) return@withContext local
            throw e
        } catch (e: java.io.IOException) {
            if (local != null) return@withContext local
            throw NotionException("You're offline and this page isn't saved yet.")
        }
        val edited = page.str("last_edited_time") ?: ""
        val icon = NotionText.pageIcon(page)
        if (!forceRefresh && local != null && local.lastEdited == edited) {
            syncLibraryEntry(id, local.title, icon)
            return@withContext local
        }
        var count = 0
        val tree = fetchTree(id) { count += it; onProgress(count) }
        val script = ScriptBuilder(id, NotionText.pageTitle(page), edited).build(tree)
        store(script)
        syncLibraryEntry(id, script.title, icon)
        script
    }

    fun cachedOnly(id: String): Script? = cached(TextUtil.normalizeId(id))

    private suspend fun fetchTree(blockId: String, onBlocks: (Int) -> Unit): List<BlockNode> {
        val blocks = api.children(blockId)
        onBlocks(blocks.size)
        return blocks.map { b ->
            val node = BlockNode(b)
            val type = node.type
            val childId = when {
                type == "child_page" || type == "child_database" -> null
                type == "synced_block" -> ((node.body?.get("synced_from") as? JsonObject)?.str("block_id")) ?: node.id.takeIf { b.bool("has_children") }
                b.bool("has_children") -> node.id
                else -> null
            }
            if (childId != null) node.copy(children = fetchTree(childId, onBlocks)) else node
        }
    }

    private fun isPlaceholder(t: String) = t.isBlank() || t.equals("Untitled", ignoreCase = true)

    private fun isAccessError(e: Exception) = e is NotionException && (e.status == 403 || e.status == 404)

    /** Result of pulling the whole library from Notion. */
    data class RefreshReport(val pages: Int, val unreachable: Int, val failed: Int, val playlists: Int, val error: String?)

    /**
     * Brings the whole library up to date: re-syncs playlists that follow a Notion page, then checks every page,
     * downloading the ones that changed (unchanged pages cost one small request each).
     */
    suspend fun refreshLibrary(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): RefreshReport {
        var playlists = 0
        var error: String? = null
        for (pl in library.data.value.playlists.filter { it.synced }) {
            try { syncFromNotion(pl.sourcePageId!!); playlists++ } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                error = e.message
            }
        }
        val pages = library.data.value.pages
        var unreachable = 0
        var failed = 0
        pages.forEachIndexed { i, p ->
            onProgress(i, pages.size)
            try {
                load(p.id)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (isAccessError(e)) {
                    unreachable++
                    library.update { LibraryOps.setReachable(it, p.id, false) }
                } else { failed++; error = e.message }
            }
        }
        return RefreshReport(pages.size, unreachable, failed, playlists, error)
    }
}
