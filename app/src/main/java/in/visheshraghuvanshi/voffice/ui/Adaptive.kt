package `in`.visheshraghuvanshi.voffice.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

enum class WSize { Compact, Medium, Expanded }

/** Window size class + fold posture, recomputed on every resize / fold / free-form window change. */
@Immutable
data class WinInfo(val size: WSize, val widthDp: Int, val heightDp: Int, val tabletop: Boolean, val book: Boolean) {
    val compact get() = size == WSize.Compact
    val expanded get() = widthDp >= 840
    /** M3 breakpoints: compact <600, medium 600–839, expanded 840–1199, large 1200–1599, extra-large 1600+. */
    val large get() = widthDp >= 1200
    /** Landscape phones: too short for a large collapsing app bar. */
    val shortH get() = heightDp < 480
    /** Room for a panel beside the content (an outline, a side list): wide, and tall enough that the panel is worth its width. */
    val sidePanels get() = expanded && !shortH
}

val LocalWin = staticCompositionLocalOf { WinInfo(WSize.Compact, 360, 800, false, false) }

fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

@Composable
fun rememberWinInfo(): WinInfo {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val size = LocalWindowInfo.current.containerSize
    val wDp = with(density) { size.width.toDp().value }.toInt()
    val hDp = with(density) { size.height.toDp().value }.toInt()
    val activity = ctx.findActivity()
    val fold by produceState<FoldingFeature?>(null, activity) {
        if (activity == null) return@produceState
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
            value = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
        }
    }
    val half = fold?.state == FoldingFeature.State.HALF_OPENED
    return WinInfo(
        size = when { wDp >= 840 -> WSize.Expanded; wDp >= 600 -> WSize.Medium; else -> WSize.Compact },
        widthDp = wDp, heightDp = hDp,
        tabletop = half && fold?.orientation == FoldingFeature.Orientation.HORIZONTAL,
        book = half && fold?.orientation == FoldingFeature.Orientation.VERTICAL,
    )
}

/** True when the user has turned animations off; provided once at the root (see AppNav) for decorative motion such as press bounce. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * True when the user has animations turned off: Settings > Accessibility > Remove animations, or either system animation scale
 * set to off in Developer options. Read again each time the app comes back to the front, so a change there applies at once.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    fun read(): Boolean = runCatching {
        val r = ctx.contentResolver
        Settings.Global.getFloat(r, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
            Settings.Global.getFloat(r, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    var reduce by remember { mutableStateOf(read()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { reduce = read(); onPauseOrDispose { } }
    return reduce
}

/**
 * A phone held sideways has little height (a Galaxy S24 is about 780 x 360 dp): while [on], the status and navigation bars of the
 * app's window are hidden, so an editor gets their height back. A swipe from the edge shows them for a moment. They come back when
 * the screen leaves or the window gets taller.
 */
@Composable
fun HideSystemBarsWhen(on: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view, on) {
        val window = view.context.findActivity()?.window
        val bars = if (on) window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) } else null
        bars?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
}
