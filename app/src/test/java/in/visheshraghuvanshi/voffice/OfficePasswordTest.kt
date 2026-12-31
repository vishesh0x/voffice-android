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

    /** Office 97 to 2003: the first open asks, a wrong password asks again, and the right one shows what is in the file. */
    @Test fun oldOfficeFilesOpenWithTheirPassword() {
        fun check(name: String, secret: String, read: (ByteArray, String) -> String, expected: String) {
            val f = File(ctx.cacheDir, "protected-$name").also { File("../voffice-core/rust/core/tests/fixtures/encrypted/$name").copyTo(it, overwrite = true) }
            val uri = Uri.fromFile(f)
            val format = Formats.detect(f.name) { f.inputStream() }
            assertEquals(name.substringAfterLast('.'), format)
            val first = runCatching { read(f.readBytes(), format) }.exceptionOrNull() ?: throw AssertionError("$name opened without its password")
            assertTrue(name, OfficePassword.shouldAsk(ctx, uri, first, null))
            val wrong = runCatching { OfficePassword.open(ctx, uri, "wrong") }.exceptionOrNull()!!
            assertTrue(name, OfficePassword.shouldAsk(ctx, uri, wrong, "wrong"))
            val text = read(OfficePassword.open(ctx, uri, secret), format)
            assertTrue("$name: $text", expected in text)
        }
        check("rc4-tika.doc", "tika", { b, k -> Formats.readDoc(b.inputStream(), k).paras.joinToString { p -> p.runs.joinToString("") { it.text } } }, "This is an encrypted Word 2007 File.")
        check("xor-abc.xls", "abc", { b, k -> Formats.readSheet(b.inputStream(), k).sheets[0].let { s -> (0..2).joinToString { s.raw(it, 0) } } }, "1, 2, 3")
        // As the slides screen does it: real slides, or the text where they cannot be read.
        check("rc4-hello.ppt", "hello", { b, _ -> runCatching { Formats.openDeck(b, "ppt") }.getOrNull()?.deck()?.slides?.joinToString { d -> d.shapes.joinToString { x -> x.lines.joinToString { it.text } } } ?: Formats.legacy { `in`.visheshraghuvanshi.voffice.office.Legacy.readPpt(b) }.toString() }, "This is a protected document")
    }

    /** Files that Voffice 2.5.2 protected (encrypted/README.md): they open in this version, and a save keeps the password and its kind. */
    @Test fun filesThatVersion252ProtectedOpenAndKeepTheirPassword() {
        val kinds = documents.core.FileProtection.entries
        for ((name, kind) in listOf(
            "v252-report.docx" to kinds[0], "v252-sales.xlsx" to kinds[0], "v252-launch.pptx" to kinds[0],
            "v252-report.odt" to kinds[1], "v252-sales.ods" to kinds[1], "v252-launch.odp" to kinds[1],
            "v252-whole-report.odt" to kinds[2], "v252-whole-sales.ods" to kinds[2], "v252-whole-launch.odp" to kinds[2],
        )) {
            val f = copy(name)
            val uri = Uri.fromFile(f)
            val ext = name.substringAfterLast('.')
            assertTrue(name, OfficePassword.isProtected(ctx, uri))
            val wrong = runCatching { OfficePassword.open(ctx, uri, "wrong") }.exceptionOrNull()!!
            assertEquals(name, CoreFailure.WRONG_PASSWORD, wrong.coreFailure())
            val plain = OfficePassword.open(ctx, uri, password)
            val expected = words(File(javaClass.classLoader!!.getResource("corpus/${name.substringAfterLast('-')}").toURI()).readBytes(), ext)
            assertTrue("$name: $expected", expected.length > 40)
            assertEquals(name, expected, words(plain, ext))
            // The same steps as a save on the screen: the new package over the same file.
            val write: (java.io.OutputStream) -> Unit = when (ext) {
                "docx", "odt" -> Formats.readDoc(plain.inputStream(), ext).let { d -> { os -> Formats.writeDoc(d, f.name, os) } }
                "xlsx", "ods" -> Formats.readSheet(plain.inputStream(), ext).let { b -> { os -> Formats.writeSheet(b, f.name, os) } }
                else -> { os -> Formats.openDeck(plain, ext).write(os) }
            }
            assertEquals(name, WriteBack.Saved, ctx.writeBackChecked(uri, allowLoss = true) { os -> write(os) })
            val saved = f.readBytes()
            assertEquals(name, kind, documents.core.fileProtection(saved))
            assertEquals("$name after a save", expected, words(documents.core.fileUnprotect(saved, password), ext))
        }
    }

    private fun words(b: ByteArray, ext: String): String = when (ext) {
        "docx", "odt" -> Formats.readDoc(b.inputStream(), ext).paras.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }
        "xlsx", "ods" -> Formats.readSheet(b.inputStream(), ext).sheets[0].let { s -> (0..8).joinToString { r -> (0..4).joinToString("|") { c -> s.raw(r, c) } } }
        else -> Formats.openDeck(b, ext).deck().slides.joinToString("\n") { d -> d.shapes.joinToString { x -> x.lines.joinToString { it.text } } }
    }

    @Test fun anOrdinaryDamagedFileDoesNotAskForAPassword() {
        val f = File(ctx.cacheDir, "broken.docx").apply { writeBytes(ByteArray(64)) }
        val e = runCatching { f.inputStream().use { Formats.readDoc(it, "docx") } }.exceptionOrNull()!!
        assertFalse(OfficePassword.shouldAsk(ctx, Uri.fromFile(f), e, null))
    }
}
