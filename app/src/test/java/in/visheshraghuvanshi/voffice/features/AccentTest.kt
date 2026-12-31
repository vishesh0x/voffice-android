package `in`.visheshraghuvanshi.voffice.features

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import `in`.visheshraghuvanshi.voffice.ui.theme.AppThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The accent (the red of the logo) is the same as on the desktop: `RED` and `RED_TEXT` in its `brand.rs`. */
class AccentTest {
    private fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }
    private val t = AppThemes.default

    @Test fun aButtonIsTheRedOfTheDesktopWithWhiteText() {
        assertEquals(Color(0xFFC4421A), t.light.tertiary); assertEquals(Color(0xFFC94E22), t.dark.tertiary)
        assertEquals(Color.White, t.light.onTertiary); assertEquals(Color.White, t.dark.onTertiary)
    }

    /** That red is too dark for a word or a small picture on a dark page, so these have the lighter one. */
    @Test fun theAccentCanBeReadOnThePage() {
        assertEquals(Color(0xFFC4421A), t.lightAccentInk); assertEquals(Color(0xFFFF8F66), t.darkAccentInk)
        for ((scheme, ink) in listOf(t.light to t.lightAccentInk, t.dark to t.darkAccentInk)) {
            assertTrue(contrast(scheme.onTertiary, scheme.tertiary) >= 4.5f)
            assertTrue(contrast(ink, scheme.surface) >= 4.5f)
            for (c in listOf(scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh)) assertTrue(contrast(ink, c) >= 3f)
        }
    }
}
