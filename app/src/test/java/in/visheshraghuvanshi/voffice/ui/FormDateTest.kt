package `in`.visheshraghuvanshi.voffice.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class FormDateTest {
    @Test fun acrobatFormatsBecomeJavaPatterns() {
        assertEquals("dd/MM/yyyy", acrobatDatePattern("dd/mm/yyyy"))
        assertEquals("M/d/yy", acrobatDatePattern("m/d/yy"))
        assertEquals("MMMM d, yyyy", acrobatDatePattern("mmmm d, yyyy"))
        assertEquals("dd-MMM-yyyy", acrobatDatePattern("dd-mmm-yyyy"))
        assertEquals("HH:mm", acrobatDatePattern("HH:MM"))
        assertEquals("hh:mm a", acrobatDatePattern("hh:MM tt"))
        assertEquals("yyyy-MM-dd HH:mm:ss", acrobatDatePattern("yyyy-mm-dd HH:MM:ss"))
    }

    @Test fun convertedPatternFormatsAndParses() {
        val fmt = SimpleDateFormat(acrobatDatePattern("dd/mm/yyyy"), Locale.UK)
        val date = Calendar.getInstance().apply { clear(); set(2026, 11, 17) }.time
        assertEquals("17/12/2026", fmt.format(date))
        assertEquals(date, fmt.parse("17/12/2026"))
    }
}
