package com.guilnunes.herald.data

/** Where a table sits on the page, so the summary can say what the table is for. */
data class TableContext(
    val pageTitle: String = "",
    /** Headings above the table, outermost first. */
    val sectionPath: List<String> = emptyList(),
)

/**
 * Spoken table summaries built on the phone, with no AI model: what the table is about (its heading,
 * what it compares and on which points) and the takeaways Herald can compute from the cells
 * (number ranges with the rows that hold them, yes and no splits, repeated values, date spans,
 * blank cells). Long free-text cells are not read here; tap a row to hear it in full.
 */
object TableSummary {
    private const val MAX_LISTED = 8
    private const val MAX_ASPECTS = 6
    private const val MAX_FACTS = 5

    fun prompt(t: TableItem): String =
        "Table with ${t.rowCount - if (t.hasColumnHeader) 1 else 0} rows and ${t.columnCount} columns. Summarize or skip?"

    /** A spoken summary in three parts, so a smart summary can replace [intro] and keep the computed [takeaways]. */
    data class Parts(val intro: List<String>, val takeaways: List<String>, val ending: List<String>) {
        val all: List<String> get() = intro + takeaways + ending
    }

    fun summarize(t: TableItem, ctx: TableContext = TableContext()): List<String> = parts(t, ctx).all

    fun parts(t: TableItem, ctx: TableContext = TableContext()): Parts {
        val out = mutableListOf<String>()
        val header = if (t.hasColumnHeader) t.rows.first().map { it.trim() } else null
        val body = (if (t.hasColumnHeader) t.rows.drop(1) else t.rows).map { r -> r.map { it.trim() } }
        val filled = body.filter { r -> r.any { it.isNotBlank() } }
        val cols = t.columnCount
        val n = filled.size
        val section = ctx.sectionPath.lastOrNull()?.takeIf { it.isNotBlank() && it != ctx.pageTitle }
        val where = if (section != null) "This table, under “$section”," else "This table"

        if (n == 0) return Parts(listOf("$where is empty."), emptyList(), emptyList())

        val labels = filled.map { r -> shortLabel(r.firstOrNull { it.isNotBlank() } ?: "") }
        val noun = header?.getOrNull(0)?.let { nounFor(it, n) } ?: if (n == 1) "row" else "rows"
        val aspects = header?.drop(1)?.filter { it.isNotBlank() }.orEmpty()

        // 1. What it is about.
        if (cols >= 2) {
            val listed = if (n <= MAX_LISTED) labels else labels.take(5)
            val more = n - listed.size
            out += if (n == 1) "$where describes one ${noun}: ${listed[0]}."
            else "$where compares $n $noun: ${listing(listed, more)}."
            if (aspects.isNotEmpty()) {
                val shown = aspects.take(MAX_ASPECTS).map { lowerFirst(it) }
                val rest = aspects.size - shown.size
                out += "For each, it gives ${joinList(shown + if (rest > 0) listOf("$rest more") else emptyList())}."
            }
        } else {
            val listed = labels.take(MAX_LISTED)
            val more = n - listed.size
            out += "$where lists $n ${if (n == 1) "item" else "items"}: ${listing(listed, more)}."
        }

        // 2. Takeaways computed from the cells.
        val facts = mutableListOf<String>()
        if (n >= 2) {
            for (c in 1 until cols) {
                val name = header?.getOrNull(c)?.takeIf { it.isNotBlank() } ?: "Column ${c + 1}"
                val cells = filled.map { it.getOrNull(c).orEmpty() }
                columnFact(name, cells, labels)?.let { facts += it }
            }
        }
        val takeaways = facts.take(MAX_FACTS).toMutableList()
        val empty = body.size - n
        if (empty > 0) takeaways += "$empty ${if (empty == 1) "row is" else "rows are"} empty."
        return Parts(out, takeaways, listOf(TAP_ROW))
    }

    const val TAP_ROW = "Tap any row on screen to hear it in full."

    /** The most useful single sentence about one column, or null when nothing stands out. */
    internal fun columnFact(name: String, cells: List<String>, labels: List<String>): String? {
        val idx = cells.indices.filter { cells[it].isNotBlank() }
        val blank = cells.indices.filter { cells[it].isBlank() }
        if (idx.isEmpty()) return null
        val blankNote = when {
            blank.isEmpty() -> ""
            blank.size <= 3 -> "; blank for ${joinList(blank.map { labels[it] })}"
            else -> "; blank for ${blank.size} rows"
        }

        // Numbers: range with the rows that hold the lowest and highest values.
        val nums = idx.mapNotNull { i -> parseNumber(cells[i])?.let { i to it } }
        if (nums.size >= 2 && nums.size * 2 >= idx.size) {
            val lo = nums.minBy { it.second }
            val hi = nums.maxBy { it.second }
            val others = idx.size - nums.size
            val tail = if (others > 0) "; ${if (others == 1) "one gives" else "$others give"} no figure" else ""
            return if (lo.second == hi.second) "$name is ${cells[lo.first]} for all ${nums.size} with a figure$tail$blankNote."
            else "$name ranges from ${cells[lo.first]} for ${labels[lo.first]} to ${cells[hi.first]} for ${labels[hi.first]}$tail$blankNote."
        }

        // Dates: the span.
        val dates = idx.mapNotNull { i -> parseDate(cells[i])?.let { i to it } }
        if (dates.size >= 2 && dates.size * 2 >= idx.size) {
            val first = dates.minBy { it.second }
            val last = dates.maxBy { it.second }
            if (first.second != last.second) {
                return "$name runs from ${cells[first.first]} for ${labels[first.first]} to ${cells[last.first]} for ${labels[last.first]}$blankNote."
            }
        }

        // Yes or no.
        val yn = idx.map { i -> i to yesNo(cells[i]) }
        if (idx.size >= 2 && yn.count { it.second != null } * 5 >= idx.size * 4) {
            val yes = yn.filter { it.second == true }.map { labels[it.first] }
            val no = yn.filter { it.second == false }.map { labels[it.first] }
            fun part(word: String, xs: List<String>) = when {
                xs.isEmpty() -> null
                xs.size <= 4 -> "$word for ${joinList(xs)}"
                else -> "$word for ${xs.size}"
            }
            if (yes.isEmpty() || no.isEmpty()) return "$name: ${if (no.isEmpty()) "yes" else "no"} for all ${idx.size}$blankNote."
            return "$name: ${listOfNotNull(part("yes", yes), part("no", no)).joinToString("; ")}$blankNote."
        }

        // A few repeated short values: count each one.
        val values = idx.map { cells[it] }
        if (values.all { it.length <= 30 }) {
            val groups = idx.groupBy { cells[it].lowercase() }.values.sortedByDescending { it.size }
            if (groups.size == 1 && idx.size >= 2) return "$name is ${cells[idx[0]]} for every row$blankNote."
            if (groups.size in 2..5 && groups.size < idx.size) {
                // Name the rows of small groups, so "2 Over budget (Engineering and Support)" says which.
                val parts = groups.map { g ->
                    val v = cells[g[0]]
                    if (g.size <= 2 || (g.size <= 3 && groups.size <= 3)) "${g.size} $v (${joinList(g.map { labels[it] })})" else "${g.size} $v"
                }
                return "$name: ${joinList(parts)}$blankNote."
            }
        }

        if (blank.isNotEmpty() && blank.size < cells.size) return "$name is blank for ${if (blank.size <= 3) joinList(blank.map { labels[it] }) else "${blank.size} rows"}."
        return null
    }

    /** One row read as "Column: value" pairs. */
    fun rowText(t: TableItem, rowIndex: Int): String {
        val header = if (t.hasColumnHeader) t.rows.first() else null
        val row = t.rows.getOrNull(rowIndex) ?: return ""
        return row.mapIndexedNotNull { i, cell ->
            if (cell.isBlank()) null
            else {
                val name = header?.getOrNull(i)?.takeIf { it.isNotBlank() && header !== row }
                if (name != null) "$name: $cell" else cell
            }
        }.joinToString(". ").let { if (it.isBlank()) "Empty row." else "$it." }
    }

    // ------------------------------------------------------------------ parsing helpers

    private val NUMBER = Regex(
        """^(?:[A-Za-z]{0,3}\$|R\$|€|£|¥|~|≈)?\s*([-+−]?\d(?:[\d.,]*\d)?)\s*(%|[kKmMbB]|[A-Za-z/]{1,12}(?:\s[A-Za-z/]{1,10})?)?\s*$""",
    )

    /** A cell that is a number with at most a currency and a short unit ("US$19.99/month", "42%", "1.5 GB"). */
    internal fun parseNumber(cell: String): Double? {
        val m = NUMBER.matchEntire(cell.trim()) ?: return null
        var s = m.groupValues[1].replace('−', '-')
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        s = when {
            lastDot >= 0 && lastComma >= 0 ->
                if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            lastComma >= 0 ->
                if (s.length - lastComma - 1 == 3 && s.count { it == ',' } >= 1 && !s.startsWith("0,")) s.replace(",", "") else s.replace(',', '.')
            lastDot >= 0 && s.count { it == '.' } > 1 -> s.replace(".", "")
            else -> s
        }
        return s.toDoubleOrNull()
    }

    private val ISO_DATE = Regex("""^(\d{4})-(\d{2})-(\d{2})""")
    private val DMY_DATE = Regex("""^(\d{1,2})/(\d{1,2})/(\d{4})$""")

    /** ISO (2026-12-03) or day first (03/12/2026) dates, as a sortable number. */
    internal fun parseDate(cell: String): Int? {
        val s = cell.trim()
        ISO_DATE.find(s)?.let { m -> return m.groupValues[1].toInt() * 10000 + m.groupValues[2].toInt() * 100 + m.groupValues[3].toInt() }
        DMY_DATE.matchEntire(s)?.let { m -> return m.groupValues[3].toInt() * 10000 + m.groupValues[2].toInt() * 100 + m.groupValues[1].toInt() }
        return null
    }

    private val YES = setOf("yes", "y", "sim", "s", "true", "✅", "✔", "✔️", "☑", "✓", "x")
    private val NO = setOf("no", "n", "não", "nao", "false", "❌", "✗", "✘", "☐", "-", "—")

    /** Yes or no from the first word of a cell ("Yes, with Claude Code running" is yes). */
    internal fun yesNo(cell: String): Boolean? {
        val first = cell.trim().lowercase().split(Regex("[\\s,.;:()]+")).firstOrNull { it.isNotEmpty() } ?: cell.trim()
        return when (first) {
            in YES -> true
            in NO -> false
            else -> null
        }
    }

    /** A row name short enough to say: drops a trailing explanation in parentheses or after a colon. */
    internal fun shortLabel(s: String): String {
        var t = s.trim()
        for (sep in listOf(" (", ": ", " - ", " – ")) {
            val i = t.indexOf(sep)
            if (i >= 3) t = t.substring(0, i)
        }
        if (t.length > 40) t = t.substring(0, 40).substringBeforeLast(' ')
        return t.ifBlank { "an unnamed row" }
    }

    /** "Mode" with 3 rows gives "modes"; long or blank headers give "rows". */
    internal fun nounFor(header: String, n: Int): String {
        val h = header.trim()
        if (h.isBlank() || h.length > 30 || h.any { it == '/' || it == '+' }) return if (n == 1) "row" else "rows"
        val base = lowerFirst(h)
        if (n == 1) return base
        val lower = base.lowercase()
        return when {
            lower.endsWith("s") || lower.endsWith("x") || lower.endsWith("ch") || lower.endsWith("sh") -> if (lower.endsWith("ss") || !lower.endsWith("s")) base + "es" else base
            lower.endsWith("y") && lower.length > 1 && lower[lower.length - 2] !in "aeiou" -> base.dropLast(1) + "ies"
            else -> base + "s"
        }
    }

    /** Lower-cases the first letter unless the word looks like an acronym or a name ("GAS", "WoW"). */
    internal fun lowerFirst(s: String): String {
        if (s.length < 2) return s.lowercase()
        val first = s.substringBefore(' ')
        return if (first.drop(1).any { it.isUpperCase() } || first.any { it.isDigit() }) s else s[0].lowercase() + s.substring(1)
    }

    /** "A, B, and C", or "A, B, C, and 4 more" when only the first ones are named. */
    private fun listing(xs: List<String>, more: Int): String =
        if (more > 0) xs.joinToString(", ") + ", and $more more" else joinList(xs)

    internal fun joinList(xs: List<String>): String = when (xs.size) {
        0 -> ""
        1 -> xs[0]
        2 -> "${xs[0]} and ${xs[1]}"
        else -> xs.dropLast(1).joinToString(", ") + ", and " + xs.last()
    }
}
