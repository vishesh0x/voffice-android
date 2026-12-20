package `in`.visheshraghuvanshi.voffice

import `in`.visheshraghuvanshi.voffice.office.CoreFailure
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import `in`.visheshraghuvanshi.voffice.office.coreFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

/** The core's failure kinds reach Kotlin through the IOException the codecs throw, so the app can translate them. */
class CoreFailureTest {
    private fun failureOf(block: () -> Unit): CoreFailure? = try {
        block()
        null
    } catch (e: IOException) {
        e.coreFailure()
    }

    @Test
    fun wrongTypeIsWrongFormat() {
        assertEquals(CoreFailure.WRONG_FORMAT, failureOf { RustDoc.readDocx("plain text, not a package".toByteArray()) })
    }

    @Test
    fun theKindsOfTheCoreExceptions() {
        assertEquals(CoreFailure.PASSWORD_REQUIRED, IOException("x", documents.core.CoreException.PasswordRequired("p")).coreFailure())
        assertEquals(CoreFailure.CORRUPT, IOException("x", documents.core.CoreException.Corrupt("c")).coreFailure())
        assertNull(IOException("no core call").coreFailure())
    }
}
