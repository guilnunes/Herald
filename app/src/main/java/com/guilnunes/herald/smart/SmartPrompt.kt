package com.guilnunes.herald.smart

import com.guilnunes.herald.data.TableContext
import com.guilnunes.herald.data.TableItem
import com.guilnunes.herald.data.TextUtil

/**
 * What Herald sends to the on-device model for a table, and how it checks the reply.
 * Pure, so it is unit tested on the JVM. Tested by hand on real tables with Qwen3 0.6B (2026-12-03):
 * asking only for the purpose and main point gave vague but correct replies; asking for row by row
 * differences gave more detail but sometimes got a yes and a no backwards, so the computed takeaways
 * ([com.guilnunes.herald.data.TableSummary]) are always spoken after the model's sentences.
 */
object SmartPrompt {
    /** The model's context holds 1280 tokens; this keeps the table well inside it with room for the reply. */
    const val MAX_TABLE_CHARS = 2400
    const val MAX_CELL_CHARS = 90
    const val MAX_SENTENCES = 3

    const val SYSTEM =
        "You help someone who listens to a document and cannot see its tables. Given a table, say in 2 or 3 short " +
            "sentences what the table is about and the main point a reader should take from it. Be accurate: only state " +
            "what the table says. Plain sentences, no lists, no quotes, no markdown."

    fun user(t: TableItem, ctx: TableContext): String = buildString {
        if (ctx.pageTitle.isNotBlank()) appendLine("Page: ${ctx.pageTitle}")
        ctx.sectionPath.lastOrNull()?.takeIf { it.isNotBlank() }?.let { appendLine("Section: $it") }
        appendLine("Table:")
        append(markdown(t))
        appendLine()
        append("What is this table about, and what is its main point?")
    }

    /** The table as Markdown rows, cells shortened, rows dropped from the end when it gets too long. */
    fun markdown(t: TableItem): String {
        fun cell(s: String) = s.replace('\n', ' ').replace('|', '/').trim().let { if (it.length > MAX_CELL_CHARS) it.take(MAX_CELL_CHARS).substringBeforeLast(' ') + "…" else it }
        fun line(r: List<String>) = "| " + (0 until t.columnCount).joinToString(" | ") { cell(r.getOrNull(it).orEmpty()) } + " |\n"
        val rows = t.rows.filter { r -> r.any { it.isNotBlank() } }
        val sb = StringBuilder()
        for ((i, r) in rows.withIndex()) {
            val l = line(r)
            if (i > 0 && sb.length + l.length > MAX_TABLE_CHARS) {
                sb.append("(and ${rows.size - i} more rows)\n")
                break
            }
            sb.append(l)
        }
        return sb.toString()
    }

    private val THINK = Regex("(?s)<think>.*?</think>")
    private val NUMBER = Regex("\\d+(?:[.,]\\d+)*")

    /**
     * Cleans the reply into at most [MAX_SENTENCES] spoken sentences, or null when it can't be trusted:
     * empty, or quoting a number that is not in the table (a sign the model made something up).
     */
    fun clean(reply: String, input: String): List<String>? {
        var s = reply.replace(THINK, " ").replace("<think>", " ").replace("</think>", " ")
        s = s.lines().joinToString(" ") { it.trim().removePrefix("- ").removePrefix("* ").removePrefix("• ") }
        s = s.replace(Regex("[*_#`|]"), "").replace(Regex("\\s+"), " ").trim()
        if (s.isBlank()) return null
        val known = NUMBER.findAll(input).map { norm(it.value) }.toSet()
        if (NUMBER.findAll(s).any { norm(it.value) !in known }) return null
        val sentences = TextUtil.sentences(s).map { s.substring(it.first, it.last + 1).trim() }.filter { it.length > 2 }
        return sentences.take(MAX_SENTENCES).takeIf { it.isNotEmpty() }
    }

    private fun norm(n: String) = n.replace(",", "").replace(".", "")
}
