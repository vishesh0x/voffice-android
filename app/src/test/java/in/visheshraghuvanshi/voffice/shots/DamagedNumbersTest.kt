package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/**
 * Files of the corpus with some numbers of their XML changed to values that no program writes: nothing, less than nothing, billions.
 * Each file goes through the real screen, and through the pages for print. A crash names the file and its seed, so it can be made again
 * (`-Pdamaged.first=<seed> -Pdamaged.files=1`).
 */
class DamagedNumbersTest : ScreenTestBase() {
    private val first = System.getProperty("damaged.first")?.toInt() ?: 1
    private val files = System.getProperty("damaged.files")?.toInt() ?: 6
    private val number = Regex("=\"(-?\\d+(?:\\.\\d+)?)(pt|in|cm|mm|%)?\"")
    private val wild = listOf("0", "-1", "1", "-2147483648", "2147483647", "4294967295", "9223372036854775807", "1e38", "NaN", "0.0000001", "-914400", "100000000", "1048576", "65535")

    private fun damaged(name: String, seed: Int): File {
        val rnd = Random(seed); val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            ZipInputStream(File(corpus(name).path!!).inputStream()).use { from ->
                while (true) {
                    val e = from.nextEntry ?: break
                    var b = from.readBytes()
                    if (e.name.endsWith(".xml") && "Content_Types" !in e.name && "/theme/" !in e.name) {
                        // Some parts get one damaged number, some get many.
                        val share = listOf(0.0, 0.01, 0.05, 0.3)[rnd.nextInt(4)]
                        b = number.replace(b.decodeToString()) { m -> if (rnd.nextDouble() < share) "=\"${wild.random(rnd)}${m.groupValues[2]}\"" else m.value }.toByteArray()
                    }
                    z.putNextEntry(ZipEntry(e.name)); z.write(b); z.closeEntry()
                }
            }
        }
        val dir = ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir
        return File(dir, "$seed-$name").apply { writeBytes(out.toByteArray()) }
    }

    private fun all(names: List<String>, pages: (File) -> Unit, screen: @Composable (Uri) -> Unit) {
        val seeds = names.flatMap { n -> (first until first + files).map { n to it } }
        var at by mutableStateOf<Uri?>(null)
        var what = ""
        try {
            for ((i, one) in seeds.withIndex()) {
                val (name, seed) = one; val f = damaged(name, seed)
                what = "$name with seed $seed, pages"; File("build/damaged-last.txt").writeText(what)
                val t = System.nanoTime()
                pages(f)
                what = "$name with seed $seed, screen"; File("build/damaged-last.txt").writeText(what)
                at = Uri.fromFile(f)
                if (i == 0) shot("damaged") { at?.let { key(it) { screen(it) } } } else settle(12)
                val s = (System.nanoTime() - t) / 1_000_000_000
                check(s < 30) { "took $s s" }
            }
        } catch (e: Throwable) { throw AssertionError("$what: $e", e) }
        check(opened > seeds.size / 2) { "only $opened of ${seeds.size} files opened" }
    }

    private val spare = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888))

    private var opened = 0
    /** A file that says that it cannot be read is a good answer, but most of them open. */
    private fun <T> read(f: File, how: (File) -> T): T? = runCatching { how(f).also { opened++ } }.onFailure { check(it !is Error && "panic" !in "$it" && "Internal" !in it.javaClass.simpleName) { "$it" } }.getOrNull()

    @Test fun documents() = all(listOf("report.docx", "hf-notes.docx", "comments.docx", "lo-report.docx", "report.odt", "hf-notes.odt"), { f ->
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        read(f) { Formats.readDoc(ctx, Uri.fromFile(it), it.name) }?.let { m -> var n = 0; Docx.layoutPages(m, begin = { check(++n < 5000) { "5,000 pages" }; spare }, end = {}) }
    }) { WordScreen(it, {}, {}) }

    @Test fun sheets() = all(listOf("sales.xlsx", "lo-sales.xlsx", "sales.ods"), { f ->
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        read(f) { Formats.readSheet(ctx, Uri.fromFile(it), it.name) }?.sheets?.forEach { s -> var n = 0; SheetRender.layoutPages(s, begin = { check(++n < 5000) { "5,000 pages" }; spare }, end = {}) }
    }) { SheetScreen(it, {}) }

    @Test fun decks() = all(listOf("launch.pptx", "classic-4x3.pptx", "poi-table_test.pptx", "lo-launch.pptx", "launch.odp"), { f -> read(f) { if (it.extension == "odp") OdpDoc(readZip(it.inputStream())).deck() else PptxDoc(readZip(it.inputStream())).deck() } }) { DeckScreen(it, {}) }
}
