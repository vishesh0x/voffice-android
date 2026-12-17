package `in`.visheshraghuvanshi.voffice.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileOpsTest {
    @Test fun copyNames() {
        assertEquals("Report copy.docx", copyName("Report.docx", emptySet()))
        assertEquals("Report copy 2.docx", copyName("Report.docx", setOf("Report copy.docx")))
        assertEquals("README copy", copyName("README", emptySet()))
        assertEquals("a.tar copy.gz", copyName("a.tar.gz", emptySet()))
    }

    @Test fun zipDetectionByName() {
        assertTrue(DocEntry("content://x/1", "files.ZIP", 1, 1).isZip())
        assertFalse(DocEntry("content://x/1", "report.docx", 1, 1).isZip())
    }
}
