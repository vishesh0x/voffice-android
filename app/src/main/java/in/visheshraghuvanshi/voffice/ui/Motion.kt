package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/*
 * Motion shared by the screens: a staggered entrance for the first items of a list or grid, and list item moves.
 * Screens change with the transitions in [Motion]: tabs fade through with a small shift, deeper screens move on the shared X axis,
 * documents grow out of the card that opened them (DocMotion: the bounds move while the contents fade through, clipped to the card's
 * shape, so nothing is drawn as a shrinking box).
 * Everything is skipped when the user has turned animations off (LocalReducedMotion).
 */

/**
 * The app's motion spec: every duration, curve and transition comes from here, so that screens, bars and controls move alike.
 *
 * Budgets: press and small state changes 120-200 ms; tabs, bars and sheets 200-300 ms; opening and closing a document 320 ms.
 * Entrances decelerate (they start fast, so the app answers at once); exits accelerate and are shorter (crisper). Tweens, not
 * springs: a tween ends at a known time, a spring's long tail reads as sluggish on full-screen moves. Only alpha, scale and
 * translation animate in these helpers (drawn by the compositor, no layout per frame).
 */
object Motion {
    /** Material's emphasized curves. */
    val emphasized = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val decelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val accelerate = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    /** A plain ease-out for small changes (press, colour, indicator). */
    val easeOut = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    const val PRESS = 120          // press down
    const val RELEASE = 180        // press release, colour and indicator changes
    const val ENTER = 240          // bars, sheets, panels coming in
    const val EXIT = 140           // and going out
    const val TAB = 240            // tab to tab
    const val TRANSFORM = 300      // one screen to the next (shared axis)
    const val DOCUMENT = 320       // a document opening over the list, or closing back to it
    const val REDUCED = 150        // the only motion left with animations off: a short cross-fade

    /** How far a pressed control shrinks: nav items, the create key, tiles. Cards use [PRESS_SCALE_CARD]. */
    const val PRESS_SCALE = 0.96f
    const val PRESS_SCALE_CARD = 0.985f

    fun <T> enter(delay: Int = 0) = tween<T>(ENTER, delay, decelerate)
    fun <T> exit() = tween<T>(EXIT, 0, accelerate)
    fun <T> small() = tween<T>(RELEASE, 0, easeOut)

    // Screen transitions. Each set is used for both directions; Back plays the pop set, and a Back gesture scrubs it.
    private val axis = tween<IntOffset>(TRANSFORM, 0, emphasized)
    private val axisIn = tween<Float>(210, 90, LinearEasing)
    private val axisOut = tween<Float>(90, 0, LinearEasing)

    /** Reduced motion: no movement, only a short cross-fade, so the change is still seen. */
    val reducedIn: EnterTransition = fadeIn(tween(REDUCED, 0, LinearEasing))
    val reducedOut: ExitTransition = fadeOut(tween(REDUCED, 0, LinearEasing))

    /** Shared X axis, one level deeper (forward = 1) or back (forward = -1). [shift] is the slide distance in px. */
    fun axisIn(forward: Int, shift: Int): EnterTransition = slideInHorizontally(axis) { shift * forward } + fadeIn(axisIn)
    fun axisOut(forward: Int, shift: Int): ExitTransition = slideOutHorizontally(axis) { -shift * forward } + fadeOut(axisOut)

    /**
     * Tab to tab: fade through with a small shift in the direction of travel (a tab to the right comes in from the right). The old
     * tab is gone before the new one is half in, so two pages never show on top of each other.
     */
    fun tabIn(dir: Int, shift: Int): EnterTransition =
        fadeIn(tween(TAB - 60, 60, decelerate)) + slideInHorizontally(tween(TAB, 0, emphasized)) { shift / 2 * dir }
    fun tabOut(dir: Int, shift: Int): ExitTransition =
        fadeOut(tween(80, 0, accelerate)) + slideOutHorizontally(tween(TAB, 0, emphasized)) { -shift / 2 * dir }

    /**
     * A document opened from somewhere with no card (the picker, a shortcut, a share): the list fades out at once and the document
     * fades in after it with a short rise ([rise] px), so the two never show as a double image. Close is the reverse. Nothing scales:
     * a page that shrinks reads as a box. A document opened from a card grows out of that card instead (DocMotion).
     */
    fun documentIn(rise: Int): EnterTransition = fadeIn(tween(DOCUMENT - 100, 90, decelerate)) + androidx.compose.animation.slideInVertically(tween(DOCUMENT, 0, emphasized)) { rise }
    val listOut: ExitTransition = fadeOut(tween(90, 0, accelerate))
    fun documentOut(rise: Int): ExitTransition = fadeOut(tween(90, 0, accelerate)) + androidx.compose.animation.slideOutVertically(tween(DOCUMENT - 60, 0, emphasized)) { rise }
    val listIn: EnterTransition = fadeIn(tween(DOCUMENT - 140, 90, decelerate))
}

/**
 * Press feedback for anything tappable: it shrinks to [pressedScale] while pressed (fast ease-out) and comes back a little slower,
 * with no bounce. A tap that ends before the press shows still gets the full dip. Off when the user turned animations off.
 */
@Composable
fun Modifier.pressFeedback(source: androidx.compose.foundation.interaction.InteractionSource, pressedScale: Float = Motion.PRESS_SCALE): Modifier {
    val reduce = LocalReducedMotion.current
    val pressed by source.collectIsPressedAsState()
    val s = remember { Animatable(1f) }
    val seen = remember { booleanArrayOf(false) }   // pressed at least once (the first composition must not dip)
    LaunchedEffect(pressed, reduce) {
        if (reduce) { s.snapTo(1f); return@LaunchedEffect }
        if (pressed) { seen[0] = true; s.animateTo(pressedScale, tween(Motion.PRESS, 0, Motion.easeOut)) }
        else if (seen[0]) {
            // A quick tap lets go before the dip shows: finish a short dip first, so every press is seen.
            if (s.value > (1f + pressedScale) / 2f) s.animateTo(pressedScale, tween(Motion.PRESS / 2, 0, Motion.easeOut))
            s.animateTo(1f, tween(Motion.RELEASE, 0, Motion.easeOut))
        }
    }
    return this.graphicsLayer { scaleX = s.value; scaleY = s.value }
}

private object Entrance { var until = 0L }

/**
 * Entrance for item [index] of a list or grid: it rises a little and fades in, each item slightly after the one before.
 * Only the first screenful animates (items further down appear as they scroll in, without replaying an entrance).
 */
fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    // Once per launch: coming back from a document must not replay the list's entrance.
    val now = android.os.SystemClock.uptimeMillis()
    if (Entrance.until == 0L) Entrance.until = now + 900
    if (LocalReducedMotion.current || index >= 8 || now > Entrance.until) return@composed this
    val p = remember { Animatable(0f) }
    val rise = with(LocalDensity.current) { 12.dp.toPx() }
    LaunchedEffect(Unit) { p.animateTo(1f, tween(durationMillis = 260, delayMillis = 25 * index, easing = Motion.decelerate)) }
    graphicsLayer { alpha = p.value; translationY = (1f - p.value) * rise }
}

/**
 * A list or grid item that slides to its new place when the list changes (star, rename, delete, sort, filter) and fades in or out,
 * on the theme's springs: default spatial for the move, default effects (no bounce) for the fade. Nothing moves with animations off.
 */
@Composable
fun Modifier.listMotion(scope: androidx.compose.foundation.lazy.grid.LazyGridItemScope): Modifier {
    if (LocalReducedMotion.current) return this
    val m = MaterialTheme.motionScheme
    return with(scope) { this@listMotion.animateItem(fadeInSpec = m.defaultEffectsSpec(), placementSpec = m.defaultSpatialSpec(), fadeOutSpec = m.defaultEffectsSpec()) }
}

/** [listMotion] for a LazyColumn or LazyRow item. */
@Composable
fun Modifier.listMotion(scope: androidx.compose.foundation.lazy.LazyItemScope): Modifier {
    if (LocalReducedMotion.current) return this
    val m = MaterialTheme.motionScheme
    return with(scope) { this@listMotion.animateItem(fadeInSpec = m.defaultEffectsSpec(), placementSpec = m.defaultSpatialSpec(), fadeOutSpec = m.defaultEffectsSpec()) }
}

/**
 * A bar or panel over the page that comes and goes (selection bar, floating toolbar, search field): it slides a short way in from
 * the edge it sits on while it fades, and leaves the same way, quicker. With animations off it only fades. Nothing changes size,
 * so the page under it is not laid out again.
 */
@Composable
fun Reveal(visible: Boolean, modifier: Modifier = Modifier, fromBottom: Boolean = true, content: @Composable () -> Unit) {
    val reduce = LocalReducedMotion.current
    val d = with(LocalDensity.current) { 24.dp.roundToPx() }
    val sign = if (fromBottom) 1 else -1
    androidx.compose.animation.AnimatedVisibility(visible, modifier,
        enter = if (reduce) Motion.reducedIn else androidx.compose.animation.slideInVertically(tween(Motion.ENTER, 0, Motion.decelerate)) { d * sign } + fadeIn(Motion.enter()),
        exit = if (reduce) Motion.reducedOut else androidx.compose.animation.slideOutVertically(tween(Motion.EXIT, 0, Motion.accelerate)) { d * sign } + fadeOut(Motion.exit()),
        label = "reveal") { content() }
}
