package `in`.visheshraghuvanshi.voffice.shots

import android.view.View.MeasureSpec
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.SlideEditText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every text of every slide of the decks that the tests have, and of a folder of real ones (-Psamples=/path/to/folder): a tap in
 * its middle opens it, its rows are where the slide draws them, and a letter typed and taken away changes nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class SlideTextSweep {
    private fun decks(): List<File> = File(javaClass.classLoader!!.getResource("corpus/launch.pptx").toURI()).parentFile!!.listFiles()!!.filter { it.extension in setOf("pptx", "odp") } +
        System.getProperty("samples.dir")?.let(::File)?.listFiles().orEmpty().filter { it.extension in setOf("pptx", "odp") }

    private fun looks(s: SShape) = s.lines.map { l -> listOf(l.words, l.sizePt, l.bold, l.italic, l.color, l.font, l.list, l.level, l.align) + l.runs.map { r -> listOf(r.end, r.sizePt, r.bold, r.color, r.font) } }

    @Test fun everyTextOpensLooksTheSameAndTakesALetter() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val wrong = ArrayList<String>(); var texts = 0; var missed = 0
        for (f in decks().sortedBy { it.name }) {
            System.gc(); Runtime.getRuntime().runFinalization()   // the deck before is held outside the Java heap
            val z = runCatching { f.inputStream().use { readZip(it, maxTotal = 1_000_000_000L) } }.getOrNull() ?: continue
            val d: DeckDoc = runCatching { if (f.extension == "odp") OdpDoc(z) else PptxDoc(z) }.getOrNull() ?: continue
            val t0 = System.currentTimeMillis(); var n = 0; var typing = 0L
            for (i in d.deck().slides.indices) {
                val s = d.deck().slides[i]; val objs = d.objects(i).mapNotNull { o -> o.key?.let { it to o.id } }.toMap()
                s.shapes.forEachIndexed { k, sh ->
                    if (sh.lines.none { it.ref != null } || sh.w <= 0f || sh.h <= 0f) return@forEachIndexed
                    val name = "${f.name} slide ${i + 1} shape $k \"${sh.lines.first().words.take(20)}\""
                    val id = sh.key?.let { objs[it] }
                    if (id == null) { wrong += "$name: no object to tap"; return@forEachIndexed }
                    n++
                    val got = d.openText(i, id, sh.x + sh.w / 2, sh.y + sh.h / 2)
                    if (got != k) { if (got == null) wrong += "$name: does not open" else missed++ }   // another text of the group lies over it
                    // The rows of the field and of the slide.
                    val pt = 1.5f; val bw = sh.w * d.deck().wPt * pt; val bh = sh.h * d.deck().hPt * pt
                    val laid = SlideText.lay(sh, bw, bh, pt, false, forEdit = true) ?: return@forEachIndexed
                    val v = SlideEditText(ctx).apply { show(sh, laid.k, false) }
                    v.measure(MeasureSpec.makeMeasureSpec(laid.width, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED); v.layout(0, 0, v.measuredWidth, v.measuredHeight)
                    val a = (0 until laid.layout.lineCount).map { laid.layout.getLineEnd(it) to laid.layout.getLineBaseline(it) }
                    val b = (0 until v.layout.lineCount).map { v.layout.getLineEnd(it) to v.layout.getLineBaseline(it) }
                    if (a.map { it.first } != b.map { it.first } || a.zip(b).any { (x, y) -> kotlin.math.abs(x.second - y.second) > 1 }) wrong += "$name: rows $a on the slide, $b in the field"
                    // A letter in and out again.
                    val was = looks(sh); val text = SlideText.words(sh.lines, true); val at = text.length / 2
                    val t = System.currentTimeMillis()
                    d.setShapeText(i, k, text.substring(0, at) + "x" + text.substring(at), at + 1, at)
                    val mid = SlideText.words(d.shape(i, k)!!.lines, true)   // what the screen reads after a letter
                    typing += System.currentTimeMillis() - t
                    if (mid != text.substring(0, at) + "x" + text.substring(at)) wrong += "$name: typed, and it reads \"$mid\""
                    d.setShapeText(i, k, text, at, at + 1)
                    val now = looks(d.shape(i, k)!!)
                    if (now != was && sh.place == null) wrong += "$name: was $was, is $now"
                }
            }
            texts += n
            println("SWEEP ${f.name}: $n texts, ${System.currentTimeMillis() - t0} ms, a letter ${if (n > 0) typing / n else 0} ms")
        }
        println("SWEEP $texts texts, $missed taps on a text of the group over it, ${wrong.size} wrong"); wrong.forEach { println("SWEEP $it") }
        assertEquals(emptyList<String>(), wrong)
    }
}
