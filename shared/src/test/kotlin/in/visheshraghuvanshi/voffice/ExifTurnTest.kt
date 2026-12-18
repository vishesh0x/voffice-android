package `in`.visheshraghuvanshi.voffice

import `in`.visheshraghuvanshi.voffice.core.ExifTurn
import org.junit.Assert.assertEquals
import org.junit.Test

/** P2: every EXIF orientation, also the mirrored ones (2, 4, 5, 7), gives the picture its camera meant. */
class ExifTurnTest {
    private fun cw(g: List<List<Int>>) = List(g[0].size) { x -> List(g.size) { y -> g[g.size - 1 - y][x] } }
    private fun mirror(g: List<List<Int>>) = g.map { it.reversed() }
    /** What ImageProc does: turn clockwise, then mirror left to right. */
    private fun apply(g: List<List<Int>>, t: ExifTurn): List<List<Int>> {
        var r = g
        repeat(t.degrees / 90) { r = cw(r) }
        return if (t.mirror) mirror(r) else r
    }

    @Test fun everyOrientationShowsThePictureUpright() {
        val stored = listOf(listOf(1, 2, 3), listOf(4, 5, 6))   // 3 wide, 2 high
        val transpose = List(3) { x -> List(2) { y -> stored[y][x] } }
        val want = mapOf(
            1 to stored,
            2 to mirror(stored),
            3 to cw(cw(stored)),
            4 to stored.reversed(),
            5 to transpose,
            6 to cw(stored),
            7 to cw(cw(transpose)),
            8 to cw(cw(cw(stored))),
        )
        for ((o, g) in want) assertEquals("orientation $o", g, apply(stored, ExifTurn.of(o)))
        assertEquals(ExifTurn(0, false), ExifTurn.of(0))
        assertEquals(ExifTurn(0, false), ExifTurn.of(99))
    }
}
