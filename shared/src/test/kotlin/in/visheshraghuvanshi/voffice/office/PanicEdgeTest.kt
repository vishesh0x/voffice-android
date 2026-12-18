package `in`.visheshraghuvanshi.voffice.office

import documents.core.InternalException
import documents.core.panicProbe
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** A panic in the core comes to Kotlin as an exception that the screen can catch; the process does not stop. */
class PanicEdgeTest {
    @Test fun panicBecomesAnException() {
        try {
            panicProbe()
            fail("no exception")
        } catch (e: InternalException) {
            assertTrue(e.message.orEmpty().contains("panic probe"))
        }
        // The library still works after the panic.
        assertTrue(documents.core.notesTabParts("a\tb").isNotEmpty())
    }
}
