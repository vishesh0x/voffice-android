package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/** How a list scrolls to the text cursor when a bar floats over its lower [bar]: the cursor comes to rest above the bar. */
@Composable
fun keepClearOf(bar: Dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { bar.toPx() }
    return remember(px) { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = distanceClearOf(px, offset, size, containerSize) } }
}

/** The way to scroll so that [offset] to [offset] + [size] shows in [container] without the last [bar] pixels; 0 when it does already. */
internal fun distanceClearOf(bar: Float, offset: Float, size: Float, container: Float): Float {
    val room = if (container > bar * 2) container - bar else container
    val end = offset + size
    return when {
        offset >= 0f && end <= room -> 0f
        offset < 0f && end > room -> 0f
        kotlin.math.abs(offset) < kotlin.math.abs(end - room) -> offset
        else -> end - room
    }
}
