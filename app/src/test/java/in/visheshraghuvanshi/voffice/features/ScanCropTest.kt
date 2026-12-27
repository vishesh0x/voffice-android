package `in`.visheshraghuvanshi.voffice.features

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.FullCorners
import `in`.visheshraghuvanshi.voffice.core.ImageProc
import `in`.visheshraghuvanshi.voffice.core.Pt
import `in`.visheshraghuvanshi.voffice.core.ScanFilter
import `in`.visheshraghuvanshi.voffice.ui.EditablePage
import `in`.visheshraghuvanshi.voffice.ui.ScanPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The crop of a scan with a finger. The colour of each point of the photo tells its place, so the test can read from the screen
 * which point is under the cross of the magnified view, and from the result which point the crop used.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h1280dp-mdpi")
class ScanCropTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** Red goes from left to right, green from top to bottom, and blue is on everywhere (the ring and the empty space are not like it). */
    private fun photo(w: Int, h: Int): ScanPage {
        val px = IntArray(w * h) { Color.rgb((it % w) * 255 / (w - 1), (it / w) * 255 / (h - 1), 128) }
        val f = File(ctx.cacheDir, "place_${w}x$h.png")
        f.outputStream().use { Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        return ScanPage(f)
    }

    /** The place that a colour stands for in the picture as it is turned, or null when it is not a colour of the photo. */
    private fun place(c: Int, rotation: Int): Offset? {
        if (abs(Color.blue(c) - 128) > 6) return null
        val x = Color.red(c) / 255f; val y = Color.green(c) / 255f
        return when (rotation) { 90 -> Offset(1 - y, x); 180 -> Offset(1 - x, 1 - y); 270 -> Offset(y, 1 - x); else -> Offset(x, y) }
    }

    private data class Case(val name: String, val screen: DpSize, val photo: Pair<Int, Int>, val rotation: Int = 0, val dir: LayoutDirection = LayoutDirection.Ltr)

    private val cases = listOf(
        Case("phone", DpSize(360.dp, 560.dp), 900 to 1200),
        Case("phone, turned once", DpSize(360.dp, 560.dp), 900 to 1200, 90),
        Case("phone, upside down", DpSize(360.dp, 560.dp), 900 to 1200, 180),
        Case("phone, turned three times", DpSize(360.dp, 560.dp), 900 to 1200, 270),
        Case("phone on its side", DpSize(500.dp, 260.dp), 900 to 1200),
        Case("tablet", DpSize(1000.dp, 1000.dp), 1050 to 1400),
        Case("photo larger than the screen", DpSize(360.dp, 560.dp), 2700 to 3600),
        Case("long receipt", DpSize(360.dp, 560.dp), 400 to 1400),
        Case("language from right to left", DpSize(360.dp, 560.dp), 900 to 1200, 0, LayoutDirection.Rtl),
    )
    private val names = listOf(R.string.corner_top_left, R.string.corner_top_right, R.string.corner_bottom_right, R.string.corner_bottom_left)
    /** For each corner: in the page, then on both edges next to it, then past them. */
    private val goals = listOf(Offset(0.3f, 0.3f), Offset(0f, 0.2f), Offset(0.2f, 0f), Offset(0.08f, 0.05f), Offset(-0.05f, -0.05f))

    @Test fun theCrossShowsThePointThatTheCropUses() {
        var case by mutableStateOf(cases[0])
        var page by mutableStateOf<ScanPage?>(null)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides case.dir) { Box(Modifier.size(case.screen)) { page?.let { EditablePage(it, crop = true) } } }
        }
        for (c in cases) {
            val p = photo(c.photo.first, c.photo.second).apply { rotation = c.rotation; filter = ScanFilter.ORIGINAL }
            page = null; rule.waitForIdle(); case = c; page = p   // a new page, so no picture of the last one is left
            rule.waitUntil(10_000) { runCatching { photoBox() }.isSuccess }
            for (corner in 0..3) for (g in goals) {
                p.corners = FullCorners
                rule.waitForIdle()
                val box = photoBox()
                fun of(o: Offset) = Offset(if (corner == 1 || corner == 2) 1 - o.x else o.x, if (corner >= 2) 1 - o.y else o.y)
                val to = of(g); val what = "${c.name}, corner $corner to $to"
                val start = of(Offset(0.02f, 0.02f)).let { Offset(box.left + it.x * box.width, box.top + it.y * box.height) }
                val from = FullCorners[corner]
                val move = Offset((to.x - from.x) * box.width, (to.y - from.y) * box.height)
                rule.onRoot().performTouchInput { down(start); for (k in 1..8) moveTo(start + move * (k / 8f)) }
                rule.waitForIdle()
                val at = p.corners[corner]
                val want = Offset(to.x.coerceIn(0f, 1f), to.y.coerceIn(0f, 1f))
                assertTrue("$what: the corner follows the finger, it is on $at", abs(at.x - want.x) * box.width < 1.5f && abs(at.y - want.y) * box.height < 1.5f)
                check(what, box, at, c.rotation, start + move)
                val target = rule.onNodeWithContentDescription(ctx.getString(names[corner])).getBoundsInRoot().let { Offset((it.left + it.right).value / 2, (it.top + it.bottom).value / 2) }
                assertTrue("$what: the focus target is on the corner", (target - Offset(box.left + at.x * box.width, box.top + at.y * box.height)).getDistance() < 2f)
                rule.onRoot().performTouchInput { up() }
            }
        }
    }

    private class Area(val left: Float, val top: Float, val width: Float, val height: Float)

    /** The photo on the screen, from the picture's own bounds. */
    private fun photoBox(): Area = rule.onNodeWithContentDescription(ctx.getString(R.string.scanned_page)).getBoundsInRoot().let { Area(it.left.value, it.top.value, (it.right - it.left).value, (it.bottom - it.top).value) }

    /** Finds the magnified view on the screen by what is in it: a place whose colour tells another place than its own. */
    private fun check(what: String, box: Area, corner: Pt, rotation: Int, finger: Offset) {
        val shot = rule.onRoot().captureToImage().asAndroidBitmap()
        val l = documents.core.scanLoupe(corner.x, corner.y, box.width, box.height, 132f, 12f, 28f, 2.5f)
        val mid = Offset(box.left + l.left + l.size / 2, box.top + l.top + l.size / 2)
        assertTrue("$what: the finger is not on the view", (mid - finger).getDistance() > l.size / 2)
        var seen = 0
        val near = 9; val far = (l.size * 0.3f).toInt()
        for ((dx, dy) in listOf(near, far).flatMap { listOf(-it to -it, it to -it, it to it, -it to it) }) {
            val expected = Offset(corner.x + dx / 2.5f / box.width, corner.y + dy / 2.5f / box.height)
            val px = shot.getPixel((mid.x + dx).toInt(), (mid.y + dy).toInt())
            val inside = expected.x in 0.01f..0.99f && expected.y in 0.01f..0.99f
            val outside = expected.x < -0.01f || expected.y < -0.01f || expected.x > 1.01f || expected.y > 1.01f
            if (outside) assertEquals("$what: empty next to the photo", Color.BLACK, px)
            if (inside) {
                val got = place(px, rotation) ?: throw AssertionError("$what: no photo at $dx, $dy but ${Integer.toHexString(px)}")
                assertTrue("$what: $dx, $dy from the cross shows $got, not $expected", abs(got.x - expected.x) < 0.015f && abs(got.y - expected.y) < 0.015f); seen++
            }
        }
        assertTrue("$what: the view shows the photo", seen > 0)
    }

    /** The first point of the cropped page is the point that was under the cross. */
    @Test fun theCropStartsAtTheCorner() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val p = photo(900, 1200)
            val corners = listOf(Pt(0.2f, 0.1f), Pt(0.85f, 0.15f), Pt(0.8f, 0.9f), Pt(0.1f, 0.75f))
            val out = ImageProc.process(p.base(), rotation, corners, ScanFilter.ORIGINAL)
            val ends = listOf(2 to 2, out.width - 3 to 2, out.width - 3 to out.height - 3, 2 to out.height - 3)
            ends.forEachIndexed { i, (x, y) ->
                val got = place(out.getPixel(x, y), rotation)!!
                assertTrue("turned $rotation, corner $i: $got, not ${corners[i]}", abs(got.x - corners[i].x) < 0.015f && abs(got.y - corners[i].y) < 0.015f)
            }
        }
    }
}
