package `in`.visheshraghuvanshi.voffice.features

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import `in`.visheshraghuvanshi.voffice.office.*
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A mail merge to PDF: each letter starts on a page of its own, with the header and footer of its own person. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MergeHeadersTest {
    private class Page : Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)) {
        val words = mutableListOf<String>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { words += text; super.drawText(text, x, y, paint) }
    }

    private fun pages(m: DocModel): List<List<String>> { val all = mutableListOf<Page>(); Docx.layoutPages(m, { Page().also { all += it } }, {}); return all.map { it.words } }

    @Test fun eachLetterHasItsOwnHeader() {
        val letter = DocModel(listOf(Para(PStyle.BODY, "Dear «Name»,"), Para(PStyle.BODY, "Goodbye"))).also { it.header = "For «Name»"; it.footer = "«Name», page {PAGE} of {PAGES}" }
        val out = MailMerge.merge(letter, listOf(mapOf("Name" to "Asha"), mapOf("Name" to "Ravi"), mapOf("Name" to "Mira")))
        assertEquals(listOf(listOf("For Asha", "Asha, page 1 of 3"), listOf("For Ravi", "Ravi, page 2 of 3"), listOf("For Mira", "Mira, page 3 of 3")), pages(out))
    }

    @Test fun aLongLetterKeepsItsHeaderOnTheNextPage() {
        val letter = DocModel(List(90) { Para(PStyle.BODY, "Line $it for «Name»") }).also { it.header = "For «Name»" }
        val p = pages(MailMerge.merge(letter, listOf(mapOf("Name" to "Asha"), mapOf("Name" to "Ravi"))))
        assertEquals(0, p.size % 2)
        assertEquals(List(p.size / 2) { "For Asha" } + List(p.size / 2) { "For Ravi" }, p.map { it.single() })
    }

    @Test fun withoutAFieldInTheHeaderThePagesAreAsBefore() {
        val letter = DocModel(listOf(Para(PStyle.BODY, "Dear «Name»,"))).also { it.header = "Letter"; it.evenOdd = true; it.evenHeader = "Even" }
        assertEquals(listOf(listOf("Letter"), listOf("Even")), pages(MailMerge.merge(letter, listOf(mapOf("Name" to "Asha"), mapOf("Name" to "Ravi")))))
    }
}
