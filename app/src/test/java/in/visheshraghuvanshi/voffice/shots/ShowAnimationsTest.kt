package `in`.visheshraghuvanshi.voffice.shots

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.BLUE
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.GREEN
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.RED
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.Seen
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.box
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.deck
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.look
import `in`.visheshraghuvanshi.voffice.shots.ShowOnScreen.slide
import `in`.visheshraghuvanshi.voffice.ui.LocalReducedMotion
import `in`.visheshraghuvanshi.voffice.ui.SlidePlay
import `in`.visheshraghuvanshi.voffice.ui.TransitionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** The animations of a slide as they are on the screen while the show runs: the tests look at the pixels over time, not at the data. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w800dp-h450dp-mdpi")
class ShowAnimationsTest {
    @get:Rule val rule = createComposeRule()
    private var page by mutableIntStateOf(0)
    private var step by mutableIntStateOf(0)
    private var replay by mutableIntStateOf(0)

    private fun open(d: Deck, still: Boolean = false) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalReducedMotion provides still) { Box(Modifier.fillMaxSize().background(Color.Black)) { TransitionStage(d, page, step, replay) } } }
        go(32)
    }
    /** Frame by frame: a change is on the screen only after the frame that follows it. */
    private fun go(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(minOf(16, left)); rule.waitForIdle(); left -= 16 } }
    private fun click() { step++; go(32) }
    private fun shot(): Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
    private fun see(colour: Int): Seen = look(shot(), colour)
    private fun hidden(what: String, colour: Int) { val s = see(colour); assertNull("$what is not on the slide: $s", s.at) }
    private fun solid(what: String, colour: Int): Seen { val s = see(colour); assertTrue("$what is there: $s", s.at != null && s.strength > 0.95f); return s }
    private fun partly(what: String, colour: Int): Seen { val s = see(colour); assertTrue("$what is on its way: $s", s.at != null && s.strength in 0.05f..0.95f); return s }
    private fun near(what: String, want: Float, got: Int, by: Float = 8f) = assertTrue("$what: $got is near $want", abs(want - got) <= by)

    @Test fun aFadeComesInOnItsClick() {
        open(deck(slide(box(4, RED, 10, 10, 20, 20), listOf(ShowOnScreen.fadeIn(4)))))
        hidden("Before the click, the box", RED)
        click(); go(200)
        partly("In the middle of its fade, the box", RED)
        go(500)
        solid("After its fade, the box", RED)
    }

    @Test fun aReplayPlaysTheAnimationsAgain() {
        open(deck(slide(box(4, RED, 10, 10, 20, 20) + box(5, BLUE, 60, 60, 20, 20), listOf(ShowOnScreen.fadeIn(4), ShowOnScreen.fadeIn(5, "afterEffect")))))
        click(); go(2000); solid("The box", RED)
        // The Replay button, and the preview from the editor: back to the start, then each click again.
        step = 0; replay++; go(32)
        hidden("At the start of a replay, the red box", RED)
        hidden("At the start of a replay, the blue box", BLUE)
        click(); go(200)
        partly("In the replay, the red box", RED)
        hidden("In the replay, the blue box", BLUE)
        go(500); partly("In the replay, the blue box", BLUE)
        go(700); solid("At the end of the replay, the blue box", BLUE)
    }

    @Test fun textComesInOneParagraphAtATime() {
        val fx = listOf(ShowOnScreen.fadeIn(4, para = 0), ShowOnScreen.fadeIn(4, para = 2), ShowOnScreen.fadeIn(4, para = 3))
        open(deck(slide(ShowOnScreen.text(4, listOf(RED, null, GREEN, BLUE), 10, 5, 80, 90), fx)))
        hidden("Before the first click, paragraph 1", RED); hidden("Before the first click, paragraph 3", GREEN); hidden("Before the first click, paragraph 4", BLUE)
        click(); go(200)
        partly("Paragraph 1", RED); hidden("After one click, paragraph 3", GREEN)
        go(500); val first = solid("Paragraph 1", RED)
        click(); go(200)
        assertEquals("Paragraph 1 stays in its place", first.at, solid("Paragraph 1 stays while the next one comes in, it", RED).at)
        partly("Paragraph 3", GREEN); hidden("After two clicks, paragraph 4", BLUE)
        go(500); click(); go(600)
        val a = solid("Paragraph 1", RED).at!!; val b = solid("Paragraph 3", GREEN).at!!; val c = solid("Paragraph 4", BLUE).at!!
        assertTrue("From top to bottom: $a $b $c", a.bottom <= b.top && b.bottom <= c.top)
    }

    @Test fun flyInComesFromTheSideOfTheFile() {
        open(deck(slide(box(4, RED, 60, 40, 20, 20), listOf(ShowOnScreen.flyInLeft(4)))))
        hidden("Before the click, the box", RED)
        click(); go(450)
        val mid = solid("On its way, the box", RED).at!!
        near("It moves along its own line", 180f, mid.top)
        assertTrue("It comes from the left: $mid", mid.left < 470)
        go(900)
        val end = solid("At the end, the box", RED).at!!
        near("left", 480f, end.left); near("top", 180f, end.top)
    }

    @Test fun aWipeUncoversTheShape() {
        open(deck(slide(box(4, RED, 20, 20, 60, 40), listOf(ShowOnScreen.wipeLeft(4)))))
        click(); go(470)
        val mid = solid("The uncovered part", RED).at!!
        near("The left side is there first", 160f, mid.left)
        assertTrue("The right side is not there yet: $mid", mid.right < 600)
        go(900); near("right", 640f, solid("All of the box", RED).at!!.right)
    }

    @Test fun withAndAfterPreviousAndDelays() {
        val fx = listOf(ShowOnScreen.fadeIn(4, "withEffect", 400), ShowOnScreen.fadeIn(5, "withEffect", 400, delay = 600), ShowOnScreen.appear(6, "afterEffect", delay = 300))
        open(deck(slide(box(4, RED, 5, 5, 20, 20) + box(5, GREEN, 40, 5, 20, 20) + box(6, BLUE, 70, 5, 20, 20), fx)))
        // It plays by itself when the slide opens: no click.
        go(150); partly("The red box", RED); hidden("Before its delay, the green box", GREEN); hidden("The blue box", BLUE)
        go(350); solid("The red box", RED); hidden("Before its delay, the green box", GREEN)
        go(300); partly("The green box", GREEN); hidden("The blue box", BLUE)
        go(300); solid("The green box", GREEN); hidden("Before its delay, the blue box", BLUE)
        go(400); solid("The blue box", BLUE)
    }

    @Test fun anExitFadesTheShapeOut() {
        open(deck(slide(box(4, RED, 10, 10, 20, 20), listOf(ShowOnScreen.fadeOut(4)))))
        solid("Before the click, the box", RED)
        click(); go(250); partly("The box", RED)
        go(500); hidden("After its exit, the box", RED)
        step = 0; go(64); solid("One step back, the box", RED)
    }

    @Test fun growTakesTheSizeOfTheFileAndRepeats() {
        open(deck(slide(box(4, RED, 40, 40, 20, 20), listOf(ShowOnScreen.grow(4, 200, ms = 1000, attrs = " repeatCount=\"2000\"")))))
        assertEquals(160f, solid("The box", RED).at!!.width().toFloat(), 4f)
        click(); go(960); val one = solid("At the end of the first time, the box", RED).at!!.width()
        assertTrue("Twice its size, not one and a half: $one", one > 300)
        go(250); val again = solid("At the start of the second time, the box", RED).at!!.width()
        assertTrue("It starts again: $again", again < 230)
        go(1500); assertEquals("It keeps its size at the end", 320f, solid("The box", RED).at!!.width().toFloat(), 6f)
    }

    @Test fun anEffectThatRepeatsUntilTheEndGoesOn() {
        open(deck(slide(box(4, RED, 40, 40, 20, 20), listOf(ShowOnScreen.grow(4, 200, ms = 1000, attrs = " repeatCount=\"indefinite\" autoRev=\"1\"")))))
        click(); go(6000)
        val sizes = (0 until 10).map { go(210); solid("The box", RED).at!!.width() }
        assertTrue("It still moves after 6 seconds: $sizes", sizes.max() - sizes.min() > 80)
    }

    @Test fun aMotionPathMovesTheShapeAndAnExitLeavesItThere() {
        open(deck(slide(box(4, RED, 10, 40, 20, 20), listOf(ShowOnScreen.path(4, "M 0 0 L 0.5 0 E"), ShowOnScreen.fadeOut(4)))))
        click(); go(470); val mid = solid("On its path, the box", RED).at!!.left
        assertTrue("Between the start and the end: $mid", mid in 120..440)
        go(900); near("At the end of its path", 480f, solid("The box", RED).at!!.left)
        click(); go(200); near("It fades out where it is", 480f, partly("The box", RED).at!!.left)
    }

    @Test fun aCurvedPathIsRound() {
        // PowerPoint's circle: four curves. Half way round, the shape is a full diameter under its start.
        open(deck(slide(box(4, RED, 40, 10, 20, 20), listOf(ShowOnScreen.path(4,
            "M 0 0 C 0.069 0 0.125 0.056 0.125 0.125 C 0.125 0.194 0.069 0.25 0 0.25 C -0.069 0.25 -0.125 0.194 -0.125 0.125 C -0.125 0.056 -0.069 0 0 0 Z")))))
        click()
        val pts = (1..9).map { go(100); val r = solid("The box", RED).at!!; (r.left - 320) / 800f to (r.top - 45) / 450f }
        for ((x, y) in pts) { val dist = Math.hypot(x.toDouble(), y - 0.125); assertTrue("On the circle, not on a straight line inside it: $x $y ($dist)", abs(dist - 0.125) < 0.02) }
    }

    @Test fun anOdpFileAnimatesToo() {
        val f = File(javaClass.classLoader!!.getResource("corpus/launch.odp")!!.toURI())
        val doc = OdpDoc(f.inputStream().use { readZip(it) })
        doc.addShape(0, "rect", 0xFFFF0000.toInt())
        val key = doc.deck().slides[0].shapes.last().key!!
        doc.setAnims(0, listOf(SlideFx.anim(key, SlideFx.ENTRANCE, Effects.FADE), SlideFx.anim(key, SlideFx.EXIT, 0)))
        val again = OdpDoc(readZip(java.io.ByteArrayOutputStream().also { doc.write(it) }.toByteArray().inputStream()))
        open(again.deck())
        val before = see(RED).strength
        click(); go(200); val mid = see(RED).strength
        go(500); val on = see(RED).strength
        click(); go(700); val off = see(RED).strength
        assertTrue("hidden $before, on its way $mid, there $on, gone $off", before < mid && mid < on && on > 0.9f && off <= before + 0.02f)
    }

    // ------------------------------------------------------------------------------------------------------- slide changes

    private val fade = "<mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"><mc:Choice xmlns:p14=\"http://schemas.microsoft.com/office/powerpoint/2010/main\" Requires=\"p14\">" +
        "<p:transition spd=\"slow\" p14:dur=\"1000\"><p:fade/></p:transition></mc:Choice><mc:Fallback><p:transition spd=\"slow\"><p:fade/></p:transition></mc:Fallback></mc:AlternateContent>"

    @Test fun everyTransitionMovesFromSlideToSlide() {
        val kinds = listOf("<p:fade/>", "<p:push dir=\"l\"/>", "<p:wipe dir=\"r\"/>", "<p:cover dir=\"u\"/>", "<p:zoom/>", "<p:split orient=\"vert\" dir=\"out\"/>", "<p:pull dir=\"l\"/>", "<p:dissolve/>")
        val slides = kinds.mapIndexed { i, k -> slide(box(4, if (i % 2 == 0) RED else BLUE, 0, 0, 100, 100), transition = "<p:transition spd=\"slow\">$k</p:transition>") }
        open(deck(*slides.take(5).toTypedArray())); go(2000)
        fun check(n: Int, name: String) { for (i in 1 until n) {
            page = i; go(32); go(450)
            val b = shot(); val old = look(b, if (i % 2 == 0) BLUE else RED); val new = look(b, if (i % 2 == 0) RED else BLUE)
            assertTrue("$name $i: the slide before is still seen ($old) and the new one is on its way ($new)", old.at != null || new.strength < 0.95f)
            assertTrue("$name $i: something of the new slide is seen: $new", new.at != null || b.getPixel(400, 225) != 0)
            go(2500); assertNull("$name $i: the slide before is gone", see(if (i % 2 == 0) BLUE else RED).at)
        } }
        check(5, "transition")
    }

    @Test fun theFirstSlideComesInWithItsTransition() {
        open(deck(slide(box(4, RED, 0, 0, 100, 100), transition = fade)))
        go(400); val mid = shot().getPixel(400, 225) shr 16 and 255
        assertTrue("The first slide comes in over black: red $mid of 255", mid in 20..235)
        go(1500); solid("The first slide", RED)
    }

    @Test fun animationsWaitForTheTransition() {
        val d = deck(slide(box(4, RED, 10, 10, 20, 20)), slide(box(5, BLUE, 10, 10, 20, 20), listOf(ShowOnScreen.appear(5, "afterEffect")), transition = fade))
        open(d); page = 1; go(32); go(500)
        hidden("In the transition, the blue box", BLUE)
        go(900); solid("After the transition, the blue box", BLUE)
    }

    @Test fun goingBackDoesNotPlayTheSlideAgain() {
        val d = deck(slide(box(4, RED, 10, 10, 20, 20), listOf(ShowOnScreen.fadeIn(4, "withEffect", 1000))), slide(box(5, BLUE, 10, 10, 20, 20)))
        open(d); go(1500); solid("The box", RED)
        page = 1; go(500); page = 0; go(64)
        solid("Back on the slide, the box", RED)
    }

    @Test fun aSlideThatLeavesAfterAReplayKeepsItsLook() {
        val d = deck(slide(box(4, RED, 10, 10, 20, 20), listOf(ShowOnScreen.fadeIn(4, "withEffect", 1000))), slide(box(5, BLUE, 60, 60, 20, 20), transition = fade))
        open(d); go(1500); replay++; go(3000); solid("The box", RED)
        page = 1; go(48)
        val s = see(RED); assertTrue("The slide that leaves does not start again: $s", s.strength > 0.9f)
    }

    @Test fun aClickWhileTheSlideComesInPlaysAtOnce() {
        open(deck(slide(box(4, RED, 10, 10, 20, 20)), slide(box(5, BLUE, 10, 10, 20, 20) + box(6, GREEN, 60, 60, 20, 20), listOf(ShowOnScreen.fadeIn(5)), transition = fade)))
        go(1200); page = 1; step = 0; go(200)
        click(); go(200)
        partly("The blue box", BLUE); solid("The rest of the slide", GREEN); hidden("The slide before", RED)
    }

    @Test fun withAnimationsOffOnTheDeviceShapesFadeAndDoNotMove() {
        val d = deck(slide(box(4, RED, 60, 40, 20, 20), listOf(ShowOnScreen.flyInLeft(4), ShowOnScreen.path(4, "M 0 0 L 0.1 0 E"))),
            slide(box(5, BLUE, 60, 40, 20, 20), transition = fade.replace("<p:fade/>", "<p:push dir=\"l\"/>")))
        open(d, still = true); hidden("Before the click, the box", RED)
        click(); go(200); near("It is in its place", 480f, partly("The box", RED).at!!.left)
        go(600); click(); go(100); near("It is at the end of its path", 560f, solid("The box", RED).at!!.left)
        page = 1; step = 0; go(350); near("The new slide is in its place", 480f, partly("The blue box", BLUE).at!!.left)
    }

    private val morph = "<mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"><mc:Choice xmlns:p159=\"http://schemas.microsoft.com/office/powerpoint/2015/09/main\" Requires=\"p159\">" +
        "<p:transition spd=\"slow\"><p159:morph option=\"byObject\"/></p:transition></mc:Choice><mc:Fallback><p:transition spd=\"slow\"><p:fade/></p:transition></mc:Fallback></mc:AlternateContent>"

    /** Most shapes of PowerPoint have a text with one empty paragraph: such a shape has no words, and is matched by its kind and colour. */
    @Test fun aMorphMatchesShapesWithAnEmptyText() {
        fun empty(b: String) = b.replace("</p:sp>", "<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:endParaRPr lang=\"en-US\"/></a:p></p:txBody></p:sp>")
        open(deck(slide(empty(box(4, RED, 0, 10, 20, 20))), slide(empty(box(5, RED, 70, 10, 20, 20)), transition = morph)))
        page = 1; go(500)
        val mid = see(RED).at!!; assertTrue("The red box is on its way: $mid", mid.left in 60..500 && mid.width() < 200)
    }

    @Test fun aMorphLeavesOutWhatIsNotThereYet() {
        val d = deck(slide(box(4, RED, 0, 10, 20, 20)), slide(box(4, RED, 70, 10, 20, 20) + box(6, BLUE, 40, 60, 20, 20), listOf(ShowOnScreen.fadeIn(6)), transition = morph))
        open(d); page = 1; go(500)
        val mid = see(RED).at!!; assertTrue("The red box is on its way: $mid", mid.left in 60..500)
        hidden("Before its click, the blue box", BLUE)
        go(1500); hidden("Before its click, the blue box", BLUE); near("left", 560f, solid("The red box", RED).at!!.left)
        click(); go(700); solid("The blue box", BLUE)
    }

    @Test fun textComesInLetterByLetter() {
        // One paragraph, and a whole text box with two of them: each letter fades for 500 ms, and starts 500 ms after the one before it.
        val fx = listOf(ShowOnScreen.each(ShowOnScreen.fadeIn(4, para = 0), "lt", 500), ShowOnScreen.each(ShowOnScreen.fadeIn(5), "lt", 500))
        open(deck(slide(ShowOnScreen.text(4, listOf(RED), 10, 5, 80, 30) + ShowOnScreen.text(5, listOf(GREEN, BLUE), 10, 40, 80, 50), fx)))
        hidden("Before the click, the first text", RED)
        click(); go(700)
        val some = solid("The first letter", RED).at!!
        go(1000); val more = solid("Three letters", RED).at!!
        assertTrue("More letters are there later: $some $more", more.right > some.right + 20 && more.left == some.left)
        go(2000); val all = solid("All letters", RED).at!!
        // Six letters of the same width; at 700 ms the second one is on its way.
        near("The part that is there at first", all.width() / 3f, some.width(), all.width() / 12f)
        near("The part that is there later", all.width() * 4 / 6f, more.width(), all.width() / 12f)
        click(); go(1200); solid("The second text", GREEN); hidden("Its second paragraph has its turn later, it", BLUE)
        go(3000); solid("Its second paragraph", BLUE); assertEquals("The first text stays", all, solid("The first text", RED).at)
        go(2000); step = 1; go(32); hidden("One step back, the second text", GREEN); assertEquals(all, solid("The first text", RED).at)
    }

    @Test fun textThatWentByWordLooksAsTextThatFaded() {
        fun one(fx: ShowOnScreen.Fx) = slide(ShowOnScreen.text(4, listOf(RED, GREEN), 10, 5, 80, 60), listOf(fx))
        step = 1
        open(deck(one(ShowOnScreen.each(ShowOnScreen.fadeIn(4), "wd", 100)), one(ShowOnScreen.fadeIn(4))))
        go(1500); val byWord = shot()
        page = 1; go(1500); val whole = shot()
        assertTrue("There is text", look(whole, RED).at != null && look(whole, GREEN).at != null)
        assertTrue("After its effects the text is the same", byWord.sameAs(whole))
    }

    /** The first run brings the bullet; the numbers and bullets of the other paragraphs wait for theirs. */
    @Test fun aBulletComesWithTheFirstLetter() {
        fun listed(s: String) = s.replace("<a:p><a:r>", "<a:p><a:pPr marL=\"742950\" indent=\"-742950\"><a:buClr><a:srgbClr val=\"0000FF\"/></a:buClr><a:buFont typeface=\"Arial\"/><a:buAutoNum type=\"arabicPeriod\"/></a:pPr><a:r>")
        val d = deck(listed(slide(ShowOnScreen.text(4, listOf(RED, RED), 10, 5, 80, 60), listOf(ShowOnScreen.each(ShowOnScreen.fadeIn(4), "lt", 500)))))
        fun at(ms: Int) = Bitmap.createBitmap(800, 450, Bitmap.Config.ARGB_8888).also { b ->
            PieceText.of(d.slides[0], 0, 800f, 450f, d.wPt)!!.draw(android.graphics.Canvas(b), SlidePlay.of(d.slides[0]).runs(1, ms).values.first()) }
        val some = at(700); val all = at(4000)
        assertEquals("The number is there with the first letter", look(all, BLUE).at, look(some, BLUE).at)
        assertTrue("One number only: ${look(all, BLUE)}", look(all, BLUE).at!!.height() < 40)
        assertTrue("Two of six letters: ${look(some, RED)} ${look(all, RED)}", look(some, RED).at!!.width() < look(all, RED).at!!.width() / 2 && look(some, RED).at!!.left == look(all, RED).at!!.left)
    }

    @Test fun aLineThatIsNotThereYetShowsNoTopsUnderTheFirstLine() {
        // Letters with high tops on the second line reach into the box of the first one.
        fun first(words: String): Bitmap {
            val d = deck(slide(ShowOnScreen.text(4, listOf(RED), 5, 5, 60, 90).replace("MMMMMM</a:t></a:r>", words), listOf(ShowOnScreen.each(ShowOnScreen.fadeIn(4), "wd", 1000))))
            val out = Bitmap.createBitmap(800, 450, Bitmap.Config.ARGB_8888)
            PieceText.of(d.slides[0], 0, 800f, 450f, d.wPt)!!.draw(android.graphics.Canvas(out), SlidePlay.of(d.slides[0]).runs(1, 700).values.first())
            return out
        }
        val one = first("MMMM</a:t></a:r>"); val two = first("MMMM</a:t></a:r><a:br/><a:r><a:rPr sz=\"4000\" b=\"1\"/><a:t>\u0939\u093f\u0928\u094d\u0926\u0940 \u00c5fh</a:t></a:r>")
        assertTrue("The first line is there", look(one, RED).at != null)
        assertTrue("Only the first line is there: ${look(one, RED)} ${look(two, RED)}", one.sameAs(two))
    }
}
