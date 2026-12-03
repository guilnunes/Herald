package com.guilnunes.herald

import com.guilnunes.herald.data.TableContext
import com.guilnunes.herald.data.TableItem
import com.guilnunes.herald.data.TableSummary
import com.guilnunes.herald.data.TextUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TableSummaryTest {

    private fun table(vararg rows: List<String>) = TableItem(rows.toList(), hasColumnHeader = true, hasRowHeader = false, section = 0)

    private fun assertHas(summary: List<String>, expected: String) =
        assertTrue("Missing: $expected\nGot:\n${summary.joinToString("\n")}", summary.contains(expected))

    @Test
    fun saysWhatTheTableIsForAndWhatItCompares() {
        val t = table(
            listOf("Plan", "Price", "Needs a server", "Best for"),
            listOf("Starter (monthly)", "US$9/month", "No", "Trying it out"),
            listOf("Team", "US$29/month", "Yes, a small one", "Shared work"),
            listOf("Business", "Usage based", "Yes", "Large teams"),
        )
        val s = TableSummary.summarize(t, TableContext("Pricing notes", listOf("Options", "Hosting plans")))
        assertHas(s, "This table, under “Hosting plans”, compares 3 plans: Starter, Team, and Business.")
        assertHas(s, "For each, it gives price, needs a server, and best for.")
        assertHas(s, "Price ranges from US$9/month for Starter to US$29/month for Team; one gives no figure.")
        assertHas(s, "Needs a server: yes for Team and Business; no for Starter.")
        assertEquals("Tap any row on screen to hear it in full.", s.last())
    }

    @Test
    fun countsRepeatedValuesAndNamesTheOddOneOut() {
        val t = table(
            listOf("Task", "Status", "Due"),
            listOf("Write brief", "Done", "2026-11-02"),
            listOf("Draw icons", "Done", "2026-11-20"),
            listOf("Record demo", "In progress", "2026-12-10"),
            listOf("Ship", "Blocked", ""),
        )
        val s = TableSummary.summarize(t)
        assertHas(s, "This table compares 4 tasks: Write brief, Draw icons, Record demo, and Ship.")
        assertHas(s, "Status: 2 Done (Write brief and Draw icons), 1 In progress (Record demo), and 1 Blocked (Ship).")
        assertHas(s, "Due runs from 2026-11-02 for Write brief to 2026-12-10 for Record demo; blank for Ship.")
    }

    @Test
    fun textOnlyTablesGetPurposeAndRowsWithoutReadingCells() {
        val t = table(
            listOf("System", "Duration model", "Main pain point"),
            listOf("Engine A (Unreal)", "A field on the asset with three policies", "Steep learning curve"),
            listOf("Engine B", "Ticks until removed by a trigger", "Performance with many effects"),
        )
        val s = TableSummary.summarize(t, TableContext("Research", listOf("Comparison")))
        assertEquals(
            listOf(
                "This table, under “Comparison”, compares 2 systems: Engine A and Engine B.",
                "For each, it gives duration model and main pain point.",
                "Tap any row on screen to hear it in full.",
            ),
            s,
        )
    }

    @Test
    fun longTablesListOnlyTheFirstRows() {
        val rows = listOf(listOf("City", "Population")) + (1..12).map { listOf("City $it", "${it * 1000}") }
        val s = TableSummary.summarize(table(*rows.toTypedArray()))
        assertHas(s, "This table compares 12 cities: City 1, City 2, City 3, City 4, City 5, and 7 more.")
        assertHas(s, "Population ranges from 1000 for City 1 to 12000 for City 12.")
    }

    @Test
    fun parsesNumbersDatesAndYesNo() {
        assertEquals(19.99, TableSummary.parseNumber("US$19.99/month")!!, 1e-9)
        assertEquals(1234.5, TableSummary.parseNumber("R$ 1.234,50")!!, 1e-9)
        assertEquals(42.0, TableSummary.parseNumber("42%")!!, 1e-9)
        assertEquals(1.5, TableSummary.parseNumber("1,5 GB")!!, 1e-9)
        assertNull(TableSummary.parseNumber("Free tier: 15 tasks per day"))
        assertNull(TableSummary.parseNumber("0.5 GB per project, up to 100"))
        assertEquals(20261203, TableSummary.parseDate("03/12/2026"))
        assertEquals(true, TableSummary.yesNo("Yes, with Claude Code running"))
        assertEquals(false, TableSummary.yesNo("Não"))
        assertNull(TableSummary.yesNo("Anthropic cloud"))
        assertEquals("agents", TableSummary.nounFor("Agent", 2))
        assertEquals("GAS", TableSummary.lowerFirst("GAS"))
    }

    @Test
    fun wordAtFindsTheWordUnderAnOffset() {
        val s = "Read this aloud"
        assertEquals(5..8, TextUtil.wordAt(s, 6))
        assertEquals(5..8, TextUtil.wordAt(s, 4))
        assertNull(TextUtil.wordAt(s, 40))
    }
}
