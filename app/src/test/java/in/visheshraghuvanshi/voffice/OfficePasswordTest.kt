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

/** A password-protected .xlsx opens with its password, and a save over it keeps the password. */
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

    @Test fun anOrdinaryDamagedFileDoesNotAskForAPassword() {
        val f = File(ctx.cacheDir, "broken.docx").apply { writeBytes(ByteArray(64)) }
        val e = runCatching { f.inputStream().use { Formats.readDoc(it, "docx") } }.exceptionOrNull()!!
        assertFalse(OfficePassword.shouldAsk(ctx, Uri.fromFile(f), e, null))
    }
}
