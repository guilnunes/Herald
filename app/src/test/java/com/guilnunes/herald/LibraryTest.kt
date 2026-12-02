package com.guilnunes.herald

import com.guilnunes.herald.data.BlockNode
import com.guilnunes.herald.data.LibraryData
import com.guilnunes.herald.data.LibraryOps
import com.guilnunes.herald.data.LibraryPage
import com.guilnunes.herald.data.LinkExtractor
import com.guilnunes.herald.data.TextUtil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    private val a = "423fa617-db4f-8115-a650-c9a8780b4627"
    private val b = "41efa617-db4f-8183-bd38-ece36ec0a567"
    private val c = "410fa617-db4f-8113-b2ca-d0c8306beb7b"
    private val d = "3e5fa617-db4f-8111-bf35-f2fe0a4c5d12"
    private val self = "429fa617-db4f-8190-80a8-cc442808e0f8"

    private fun node(json: String, children: List<BlockNode> = emptyList()) = BlockNode(Json.parseToJsonElement(json).jsonObject, children)

    private fun mention(id: String, title: String) =
        """{"type":"mention","mention":{"type":"page","page":{"id":"$id"}},"plain_text":"$title","href":"https://www.notion.so/${id.replace("-", "")}"}"""

    @Test
    fun findsMentionsLinksTablesAndChildPagesInOrder() {
        val tree = listOf(
            node("""{"id":"p1","type":"paragraph","paragraph":{"rich_text":[{"type":"text","plain_text":"Read "},${mention(a, "Research index")}]}}"""),
            node(
                """{"id":"t1","type":"table","table":{"table_width":2},"has_children":true}""",
                listOf(node("""{"id":"r1","type":"table_row","table_row":{"cells":[[${mention(b, "Classification")}],[{"type":"text","plain_text":"2026"}]]}}""")),
            ),
            node("""{"id":"p2","type":"paragraph","paragraph":{"rich_text":[{"type":"text","plain_text":"Plan","href":"/${c.replace("-", "")}","text":{"content":"Plan","link":{"url":"/${c.replace("-", "")}"}}}]}}"""),
            node("""{"id":"l1","type":"link_to_page","link_to_page":{"type":"page_id","page_id":"$d"}}"""),
            node("""{"id":"$self","type":"paragraph","paragraph":{"rich_text":[${mention(self, "Itself")}]}}"""),
            node("""{"id":"p3","type":"paragraph","paragraph":{"rich_text":[{"type":"text","plain_text":"Google","href":"https://google.com/${a.replace("-", "")}"}]}}"""),
            node("""{"id":"p4","type":"paragraph","paragraph":{"rich_text":[${mention(a, "Again")}]}}"""),
            node("""{"id":"db","type":"child_database","child_database":{"title":"DB"}}"""),
            node("""{"id":"77ffa617-db4f-8000-8000-000000000001","type":"child_page","child_page":{"title":"Child"}}"""),
        )
        val links = LinkExtractor.linkedPages(tree, self)
        assertEquals(listOf(a, b, c, d, "77ffa617-db4f-8000-8000-000000000001"), links.map { it.id })
        assertEquals("Research index", links[0].titleHint)
        assertEquals("Classification", links[1].titleHint)
        assertEquals("Child", links[4].titleHint)
    }

    @Test
    fun extractsEverySharedLink() {
        val shared = "Look: https://www.notion.so/Research-index-${a.replace("-", "")}?pvs=4 and https://www.notion.so/${b.replace("-", "")} " +
            "again https://www.notion.so/x-${a.replace("-", "")}"
        assertEquals(listOf(a, b), TextUtil.extractPageIds(shared))
        assertTrue(TextUtil.extractPageIds("no links here").isEmpty())
    }

    @Test
    fun libraryAddsNewPagesOnTopAndRefreshesTitles() {
        var data = LibraryOps.addPages(LibraryData(), listOf(LibraryPage(a, "A"), LibraryPage(b, "B")))
        assertEquals(listOf(b, a), data.pages.map { it.id })
        data = LibraryOps.addPages(data, listOf(LibraryPage(a, "A renamed"), LibraryPage(c, "C")))
        assertEquals(listOf(c, b, a), data.pages.map { it.id })
        assertEquals("A renamed", data.pages.last().title)
    }

    @Test
    fun playlistsAddMoveRemoveAndFollowLibraryRemoval() {
        var data = LibraryOps.addPages(LibraryData(), listOf(LibraryPage(a, "A"), LibraryPage(b, "B"), LibraryPage(c, "C")))
        val (withList, pl) = LibraryOps.createPlaylist(data, "  Queue ", id = "q")
        assertEquals("Queue", pl.name)
        data = listOf(a, b, c, a).fold(withList) { acc, id -> LibraryOps.addToPlaylist(acc, "q", id) }
        assertEquals(listOf(a, b, c), data.playlists[0].pageIds)
        data = LibraryOps.move(data, "q", 2, 0)
        assertEquals(listOf(c, a, b), data.playlists[0].pageIds)
        data = LibraryOps.removeFromPlaylist(data, "q", 1)
        assertEquals(listOf(c, b), data.playlists[0].pageIds)

        val (withSynced, _) = LibraryOps.createPlaylist(data, "From Notion", id = "s", sourcePageId = self)
        data = LibraryOps.setSyncedPages(withSynced, "s", listOf(b, c, b), now = 5)
        assertEquals(listOf(b, c), data.playlists[1].pageIds)

        data = LibraryOps.removePage(data, b)
        assertEquals(listOf(c), data.playlists[0].pageIds)
        assertEquals(listOf(b, c), data.playlists[1].pageIds) // synced lists only change on sync
        data = LibraryOps.deletePlaylist(data, "q")
        assertEquals(listOf("s"), data.playlists.map { it.id })
    }
}

class LibraryTitleTest {
    @Test
    fun addPagesReplacesUntitledWithRealTitleAndKeepsOrder() {
        val a = "423fa617-db4f-8115-a650-c9a8780b4627"
        val b = "41efa617-db4f-8183-bd38-ece36ec0a567"
        var d = LibraryOps.addPages(LibraryData(), listOf(LibraryPage(a, "Untitled", addedAt = 1), LibraryPage(b, "B", addedAt = 2)))
        d = LibraryOps.addPages(d, listOf(LibraryPage(a, "Research index", "📚", 1)))
        assertEquals(listOf(b, a), d.pages.map { it.id })
        assertEquals("Research index", d.pages[1].title)
        assertEquals("📚", d.pages[1].icon)
    }
}

class LibraryReachTest {
    @Test
    fun unreachableFlagIsSetAndClearedByAFreshRead() {
        val a = "423fa617-db4f-8115-a650-c9a8780b4627"
        var d = LibraryOps.addPages(LibraryData(), listOf(LibraryPage(a, "Untitled", unreachable = true)))
        assertTrue(d.pages[0].unreachable)
        d = LibraryOps.setReachable(d, a, true)
        assertEquals(false, d.pages[0].unreachable)
        d = LibraryOps.setReachable(d, a, false)
        d = LibraryOps.addPages(d, listOf(LibraryPage(a, "Research index")))
        assertEquals(false, d.pages[0].unreachable)
        assertEquals("Research index", d.pages[0].title)
    }
}
