package `in`.visheshraghuvanshi.voffice

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.core.OfficePassword
import `in`.visheshraghuvanshi.voffice.core.WriteBack
import `in`.visheshraghuvanshi.voffice.core.writeBackChecked
import `in`.visheshraghuvanshi.voffice.office.CoreFailure
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.coreFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Password-protected Office and OpenDocument files open with their password, and a save over them keeps it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OfficePasswordTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val password = "Voffice-pässword 1"

    private fun copy(name: String): File {
        val src = File(javaClass.classLoader!!.getResource("encrypted/$name").toURI())
        return File(ctx.cacheDir, "protected-$name").also { src.copyTo(it, overwrite = true) }
    }

    @Test fun opensWithThePasswordAndSavesWithIt() {
        val f = copy("agile-sales.xlsx")
        val uri = Uri.fromFile(f)
        // The ordinary open fails, and the screen asks for the password.
        val first = runCatching { f.inputStream().use { Formats.readSheet(it, Formats.detect(f.name) { f.inputStream() }) } }.exceptionOrNull()!!
        assertTrue(OfficePassword.shouldAsk(ctx, uri, first, null))
        // A wrong password asks again.
        val wrong = runCatching { OfficePassword.open(ctx, uri, "wrong") }.exceptionOrNull()!!
        assertEquals(CoreFailure.WRONG_PASSWORD, wrong.coreFailure())
        assertTrue(OfficePassword.shouldAsk(ctx, uri, wrong, "wrong"))
        // The right one opens the workbook.
        val wb = OfficePassword.open(ctx, uri, password).inputStream().use { Formats.readSheet(it, "xlsx") }
        assertTrue(wb.sheets.isNotEmpty())
        // A save over the file protects it again with the same password.
        assertEquals(WriteBack.Saved, ctx.writeBackChecked(uri, allowLoss = false) { os -> Formats.writeSheet(wb, f.name, os) })
        val saved = f.readBytes()
        assertTrue(documents.core.officeIsEncrypted(saved))
        val again = documents.core.officeDecrypt(saved, password).inputStream().use { Formats.readSheet(it, "xlsx") }
        assertEquals(wb.sheets.size, again.sheets.size)
    }

    @Test fun anOpenDocumentFileOpensAndSavesWithItsPasswordToo() {
        val f = copy("lo-report.odt")
        val uri = Uri.fromFile(f)
        val secret = "test1234"   // the file comes from LibreOffice, see encrypted/README.md
        val first = runCatching { f.inputStream().use { Formats.readDoc(it, Formats.detect(f.name) { f.inputStream() }) } }.exceptionOrNull()!!
        assertEquals(CoreFailure.PASSWORD_REQUIRED, first.coreFailure())
        assertTrue(OfficePassword.shouldAsk(ctx, uri, first, null))
        val wrong = runCatching { OfficePassword.open(ctx, uri, "wrong") }.exceptionOrNull()!!
        assertTrue(OfficePassword.shouldAsk(ctx, uri, wrong, "wrong"))
        val doc = OfficePassword.open(ctx, uri, secret).inputStream().use { Formats.readDoc(it, "odt") }
        val text = doc.paras.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }
        assertTrue(text.isNotBlank())
        assertEquals(WriteBack.Saved, ctx.writeBackChecked(uri, allowLoss = true) { os -> Formats.writeDoc(doc, f.name, os) })
        val saved = f.readBytes()
        assertEquals(documents.core.FileProtection.OPEN_DOCUMENT, documents.core.fileProtection(saved))
        val again = documents.core.fileUnprotect(saved, secret).inputStream().use { Formats.readDoc(it, "odt") }
        assertEquals(text, again.paras.joinToString("\n") { p -> p.runs.joinToString("") { it.text } })
    }

    @Test fun anOrdinaryDamagedFileDoesNotAskForAPassword() {
        val f = File(ctx.cacheDir, "broken.docx").apply { writeBytes(ByteArray(64)) }
        val e = runCatching { f.inputStream().use { Formats.readDoc(it, "docx") } }.exceptionOrNull()!!
        assertFalse(OfficePassword.shouldAsk(ctx, Uri.fromFile(f), e, null))
    }
}
