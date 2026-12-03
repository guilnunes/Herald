package com.guilnunes.herald

import com.guilnunes.herald.data.TableContext
import com.guilnunes.herald.data.TableItem
import com.guilnunes.herald.smart.SmartPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartPromptTest {
    private val table = TableItem(
        listOf(
            listOf("Team", "Budget", "Spent"),
            listOf("Design", "R$ 12.000", "R$ 9.500"),
            listOf("Engineering", "R$ 40.000", "R$ 46.200"),
        ),
        hasColumnHeader = true, hasRowHeader = false, section = 0,
    )

    @Test
    fun promptCarriesPageSectionAndTable() {
        val u = SmartPrompt.user(table, TableContext("Q4 budget", listOf("Money", "Spending by team")))
        assertTrue(u.startsWith("Page: Q4 budget\nSection: Spending by team\nTable:\n| Team | Budget | Spent |\n"))
        assertTrue(u.endsWith("What is this table about, and what is its main point?"))
    }

    @Test
    fun longTablesAreCut() {
        val rows = listOf(listOf("Name", "Note")) + (1..200).map { listOf("Row $it", "x".repeat(80)) }
        val md = SmartPrompt.markdown(TableItem(rows, true, false, 0))
        assertTrue(md.length < SmartPrompt.MAX_TABLE_CHARS + 200)
        assertTrue(md.trimEnd().endsWith("more rows)"))
    }

    @Test
    fun cleansRepliesIntoSpokenSentences() {
        val input = SmartPrompt.user(table, TableContext())
        val out = SmartPrompt.clean(
            "<think>\n\n</think>\n- This table shows **spending** by team.\n- Engineering spent 46.200, more than its 40.000 budget.\nDesign is under budget.\nThat is all.",
            input,
        )
        assertEquals(
            listOf("This table shows spending by team.", "Engineering spent 46.200, more than its 40.000 budget.", "Design is under budget."),
            out,
        )
    }

    @Test
    fun rejectsRepliesWithFiguresNotInTheTable() {
        val input = SmartPrompt.user(table, TableContext())
        assertNull(SmartPrompt.clean("Engineering spent 50.000 in total.", input))
        assertNull(SmartPrompt.clean("   ", input))
    }
}
