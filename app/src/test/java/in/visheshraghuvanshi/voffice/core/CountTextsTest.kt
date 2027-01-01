package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Texts with a count: one thing is "1 record" and not "1 records" or "1 problem(s)". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CountTextsTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources
    private fun one(id: Int, vararg more: Any) = res.getQuantityString(id, 1, 1, *more)

    @Test fun english() {
        assertEquals("1 possible problem", one(R.plurals.grammar_found))
        assertEquals("1 record", one(R.plurals.merge_records))
        assertEquals("Merged 1 record", one(R.plurals.merge_saved))
        assertEquals("Extracted 1 file to Documents/Voffice", one(R.plurals.extracted_n, "Voffice"))
        assertEquals("Flash fill filled 1 cell", one(R.plurals.sheet_flash_done))
        assertEquals("1 line has no numbers and is left out", one(R.plurals.chart_lines_dropped))
        assertEquals("3 records", res.getQuantityString(R.plurals.merge_records, 3, 3))
    }
    @Test @Config(qualifiers = "fr") fun french() = assertEquals("1 enregistrement fusionné", one(R.plurals.merge_saved))
    @Test @Config(qualifiers = "pt-rBR") fun portuguese() = assertEquals("2000000 registros", res.getQuantityString(R.plurals.merge_records, 2_000_000, 2_000_000))
    @Test @Config(qualifiers = "in") fun indonesian() = assertEquals("1 data", one(R.plurals.merge_records))
}
