package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.TransitionStage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The slide show moving from one slide to the next, frame by frame, for every deck in a folder (only with -Psamples=/path/to/folder
 * -Pshots; frames go to build/outputs/show/<deck>/<from>-<to>-<ms>.png). Prints how much each frame after the transition differs from
 * the settled slide: a flash or a replay at the end of a transition shows there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w800dp-h450dp-mdpi")
class ShowFramesTest {
    @get:Rule val rule = createComposeRule()

    private fun diff(a: Bitmap, b: Bitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        var n = 0L; var sum = 0L
        for (y in 0 until a.height step 4) for (x in 0 until a.width step 4) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            sum += Math.abs((p shr 16 and 255) - (q shr 16 and 255)) + Math.abs((p shr 8 and 255) - (q shr 8 and 255)) + Math.abs((p and 255) - (q and 255)); n++
        }
        return sum / (n * 765.0)
    }

    @Test fun frames() {
        val dir = System.getProperty("samples.dir")?.let(::File)?.takeIf { it.isDirectory }
        assumeTrue(dir != null && System.getProperty("roborazzi.test.record") == "true")
        val only = System.getProperty("decks.only") ?: "morph-product|animated-swot|classroom|apple-event"
        val decks = dir!!.listFiles()!!.filter { it.extension == "pptx" && Regex(only).containsMatchIn(it.name) }.sortedBy { it.name }
        var page by mutableIntStateOf(0)
        var deck by androidx.compose.runtime.mutableStateOf<Deck?>(null)
        rule.setContent { Box(Modifier.fillMaxSize().background(Color.Black)) { deck?.let { TransitionStage(it, page) } } }
        rule.mainClock.autoAdvance = false
        for (f in decks) {
            val d = f.inputStream().use { PptxDoc(readZip(it, maxTotal = 1_000_000_000L)).deck() }
            val out = File("build/outputs/show/${f.nameWithoutExtension}").apply { mkdirs() }
            page = 0; deck = d
            repeat(20) { rule.waitForIdle(); Thread.sleep(50); rule.mainClock.advanceTimeBy(100) }
            for (to in 1 until minOf(d.slides.size, 6)) {
                page = to
                val shots = ArrayList<Pair<Long, Bitmap>>(); var t = 0L
                for (ms in listOf(0L, 16L, 150L, 350L, 600L, 900L, 1200L, 1600L, 2200L)) {
                    rule.mainClock.advanceTimeBy(ms - t); t = ms
                    val img = rule.onRoot().captureToImage().asAndroidBitmap()
                    shots += ms to img
                    File(out, "${to}-${to + 1}-${ms}.png").outputStream().use { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                repeat(10) { rule.waitForIdle(); Thread.sleep(30); rule.mainClock.advanceTimeBy(100) }
                val settled = rule.onRoot().captureToImage().asAndroidBitmap()
                File(out, "${to}-${to + 1}-settled.png").outputStream().use { settled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                println("SHOW ${f.name} ${to}->${to + 1} fx=${d.slides[to].fx?.kind} ${d.slides[to].fx?.durationMs}ms diff to settled: " +
                    shots.joinToString(" ") { (ms, b) -> "$ms:" + "%.3f".format(diff(b, settled)) })
            }
        }
    }
}
