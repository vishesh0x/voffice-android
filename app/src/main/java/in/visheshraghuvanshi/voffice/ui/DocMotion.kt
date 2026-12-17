package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/*
 * Opening a file: a container transform. The card or row that was tapped grows into the document, and on Back (a tap or the
 * gesture, which scrubs it) the document goes back into that same card. The two contents cross-fade while the bounds move, clipped
 * to the card's rounded shape, so there is never a box with a page drawn on it that shrinks and then pops.
 *
 * The same file can show in more than one place at once (Starred, Jump back in, Recent files), so only the place that was tapped
 * takes part: [DocOrigin] keeps it. A file opened from somewhere with no card (the system picker, a shortcut, a share) has no
 * partner, and the document only fades in.
 */

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
/** The screen's own enter/exit scope (each NavHost destination provides it). */
val LocalScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Which card or row opened the current document: "<place>|<uri>". */
object DocOrigin {
    var tag by mutableStateOf<String?>(null)
    fun tap(place: String, uri: String) { tag = "$place|$uri" }
}

/** The document screen's part of the transform, for the document at [uri]. */
@Composable
fun Modifier.documentBounds(uri: String): Modifier = docBounds(DocOrigin.tag?.substringAfter('|') == uri, uri, null)

/** A card or row at [place] that opens [uri]: call [DocOrigin.tap] in its onClick, and put this on the card. */
@Composable
fun Modifier.originBounds(place: String, uri: String, shape: Shape): Modifier = docBounds(DocOrigin.tag == "$place|$uri", uri, shape)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.docBounds(active: Boolean, uri: String, shape: Shape?): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    if (!active || LocalReducedMotion.current) return this
    return with(shared) {
        this@docBounds.sharedBounds(
            rememberSharedContentState("doc:$uri"), screen,
            // The card's content is gone quickly and the document's comes in after it: a fade-through inside the moving bounds.
            enter = fadeIn(tween(Motion.DOCUMENT - 100, 100, Motion.decelerate)),
            exit = fadeOut(tween(110, 0, Motion.accelerate)),
            boundsTransform = DocBoundsTransform,
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(shape ?: androidx.compose.material3.MaterialTheme.shapes.large),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
private val DocBoundsTransform = BoundsTransform { _, _ -> tween(Motion.DOCUMENT, 0, Motion.emphasized) }
