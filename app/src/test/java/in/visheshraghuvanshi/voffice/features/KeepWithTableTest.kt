package `in`.visheshraghuvanshi.voffice.features

import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.TableData
import `in`.visheshraghuvanshi.voffice.office.pagesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A heading that keeps with next stays on the page of the table after it (its first row), as in Word. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeepWithTableTest {
    private fun doc(bodyParas: Int, keep: Boolean): DocModel {
        val paras = ArrayList<Para>()
        repeat(bodyParas) { paras.add(Para(PStyle.BODY, "Line $it of the text before the heading.")) }
        paras.add(Para(PStyle.H2, "Results").also { it.keepNext = keep })
        paras.add(Para().also { it.table = TableData(listOf(listOf("Name", "Value"), listOf("A", "1"), listOf("B", "2"))) })
        paras.add(Para(PStyle.BODY, "After the table."))
        return DocModel(paras)
    }

    @Test fun headingStaysWithTheTable() {
        var pushed = 0
        for (n in 20..80) {
            val pages = Docx.pagesOf(doc(n, keep = true))
            assertEquals("$n paragraphs: the heading and the table start on the same page", pages[n + 1], pages[n])
            if (pages[n] > pages[n - 1]) pushed++
        }
        // For some counts the heading only fits at the foot of the page: then it moves to the next page with the table.
        assertTrue("the heading never moved to the table's page", pushed > 0)
    }

    @Test fun withoutKeepTheHeadingCanStayBehind() {
        val apart = (20..80).count { n -> val pages = Docx.pagesOf(doc(n, keep = false)); pages[n + 1] > pages[n] }
        assertTrue("without keep with next, a heading at the foot of a page is left there", apart > 0)
    }
}
