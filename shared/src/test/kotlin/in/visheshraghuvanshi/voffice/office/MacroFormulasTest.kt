package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import documents.core.MacroPolicy
import documents.core.MacroProject
import documents.core.macroFunctions
import documents.core.noMacros
import org.junit.Assert.assertEquals
import org.junit.Test

/** Formulas that use functions of macros, as a screen sees them: it reads a value again only when a state that it read changes. */
class MacroFormulasTest {
    private fun project(text: String): MacroProject = noMacros("xlsm")!!.add()!!.let { p -> val m = p.modules().last(); p.change(m.library, m.name, text)!! }

    /** The thread of the screen, and a second one that works only when the test says so. */
    private class Away : CalcAway {
        val jobs = ArrayDeque<() -> Unit>()
        override var onScreen = true
        override fun later(job: () -> Unit) { jobs += job }
        fun work() { onScreen = false; while (jobs.isNotEmpty()) jobs.removeFirst()(); onScreen = true }
    }

    @Test fun theScreenReadsTheValuesAgainWhenTheFunctionsComeOrGo() {
        val p = project("Function Twice(x)\n Twice = x * 2\nEnd Function\n")
        val policy = MacroPolicy("").also { it.allow(p, false) }
        val s = Sheet("A"); val wb = Workbook(mutableListOf(s)); s.book = wb
        s.set(0, 0, "21"); s.set(0, 1, "=Twice(A1)")
        val screen by derivedStateOf { s.display(0, 1) }
        assertEquals("#NAME?", screen)
        // No cell changes here: only the yes of the person.
        val away = Away()
        wb.useFunctions(macroFunctions(p, policy, "a.xlsm")!!, away)
        screen; away.work()
        assertEquals("42", screen)
        wb.useFunctions(null, away)
        assertEquals("#NAME?", screen)
    }
}
