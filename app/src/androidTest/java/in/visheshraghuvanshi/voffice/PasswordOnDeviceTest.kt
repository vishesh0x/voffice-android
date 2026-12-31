package `in`.visheshraghuvanshi.voffice

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import documents.core.FileProtection
import `in`.visheshraghuvanshi.voffice.core.OfficePassword
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Files with a password on a real Android: the encryption runs in the library that is built for Android, where the processor
 * decides which code of the packages runs. The v252 files are from Voffice 2.5.2 (encrypted/README.md in voffice-core).
 */
@RunWith(AndroidJUnit4::class)
class PasswordOnDeviceTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val password = "Voffice-p\u00e4ssword 1"

    private fun copy(asset: String) = File(ctx.cacheDir, asset).apply { inst.context.assets.open(asset).use { i -> outputStream().use { i.copyTo(it) } } }

    @Test fun filesOf252OpenAndSaveWithTheirPassword() {
        for ((name, kind) in listOf(
            "v252-report.docx" to FileProtection.OFFICE, "v252-sales.xlsx" to FileProtection.OFFICE, "v252-launch.pptx" to FileProtection.OFFICE,
            "v252-report.odt" to FileProtection.OPEN_DOCUMENT, "v252-sales.ods" to FileProtection.OPEN_DOCUMENT, "v252-launch.odp" to FileProtection.OPEN_DOCUMENT,
            "v252-whole-report.odt" to FileProtection.OPEN_DOCUMENT_WHOLE, "v252-whole-sales.ods" to FileProtection.OPEN_DOCUMENT_WHOLE,
            "v252-whole-launch.odp" to FileProtection.OPEN_DOCUMENT_WHOLE,
        )) {
            val f = copy(name)
            val uri = Uri.fromFile(f)
            assertTrue(name, OfficePassword.isProtected(ctx, uri))
            assertTrue("$name opens with a wrong password", runCatching { OfficePassword.open(ctx, uri, "wrong") }.isFailure)
            val plain = OfficePassword.open(ctx, uri, password)
            assertEquals(name, "PK", String(plain, 0, 2, Charsets.US_ASCII))
            f.writeBytes(OfficePassword.protect(uri, plain))
            assertEquals(name, kind, documents.core.fileProtection(f.readBytes()))
            val again = OfficePassword.open(ctx, uri, password)
            // An OpenDocument package with each file encrypted is packed again at each save, so only the others have the same bytes.
            if (kind != FileProtection.OPEN_DOCUMENT) assertArrayEquals(name, plain, again)
            else assertEquals(name, "PK", String(again, 0, 2, Charsets.US_ASCII))
        }
    }

    @Test fun aPdfOf252OpensWithItsPassword() {
        val f = copy("v252-letter.pdf")
        val out = File(ctx.cacheDir, "v252-letter-open.pdf")
        assertTrue(runCatching { documents.core.pdfUnlock(f.path, "wrong", out.path) }.isFailure)
        documents.core.pdfUnlock(f.path, password, out.path)
        assertTrue(documents.core.pdfText(out.path, "").isNotBlank())
        documents.core.pdfProtect(out.path, password, f.path)
        assertEquals(documents.core.pdfText(out.path, ""), documents.core.pdfText(f.path, password))
    }
}
