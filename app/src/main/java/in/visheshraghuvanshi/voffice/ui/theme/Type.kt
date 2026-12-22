package `in`.visheshraghuvanshi.voffice.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.visheshraghuvanshi.voffice.R

/*
 * Paper Mono (SIL OFL 1.1, res/font/paper_mono.ttf, variable 100–800, from Geist Mono): one monospaced voice for the Paper theme.
 * Monospace sets wide, so the scale is a step tighter than Material's and headlines are drawn with slightly negative tracking;
 * body and labels keep 0 tracking (a mono's own spacing is already even).
 */
private fun mono(vararg w: Int) = FontFamily(w.map { Font(R.font.paper_mono, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
val PaperMono = mono(300, 400, 500, 600, 700, 800)
private fun m(size: Int, line: Int, w: Int, ls: Double = 0.0) =
    TextStyle(fontFamily = PaperMono, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = line.sp, letterSpacing = ls.sp)
val Mono = FontFamily.Monospace

/*
 * File names: Atkinson Hyperlegible Next (SIL OFL 1.1, res/font/names_atkinson.ttf, variable 200–800, Braille Institute / Applied Design).
 * A proportional face for the one place where mono hurts: long file names. Measured on six real-looking names at weight 500 it sets 22 %
 * narrower than Paper Mono (so about a quarter more of a name shows before the ellipsis) and it keeps the letters people mix up in IDs
 * apart: I has serifs, l has a tail, 1 has a flag and 0 is slashed (IMG_0012, Invoice Il1). It is also the smallest file of the
 * candidates (112 KB). Numbers beside a name (pages, size, date) stay in Paper Mono. See DESIGN.md "Type".
 */
private fun names(vararg w: Int) = FontFamily(w.map { Font(R.font.names_atkinson, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
val NameFamily = names(400, 500, 600, 700, 800)

/** A user-imported font (Settings > Custom font), when one is set; file/document names use it instead of [NameFamily]. */
val CustomNameFamily = androidx.compose.runtime.mutableStateOf<FontFamily?>(null)

/** Loads the imported font file (if any) as the name face. Safe to call on every start / import / removal. */
fun loadCustomFont(ctx: android.content.Context) {
    val file = `in`.visheshraghuvanshi.voffice.core.CustomFonts.activeFile(ctx)
    CustomNameFamily.value = file?.let { f ->
        runCatching { FontFamily(Font(f, FontWeight.Normal), Font(f, FontWeight.Medium), Font(f, FontWeight.SemiBold), Font(f, FontWeight.Bold)) }.getOrNull()
    }
}

/** The same size and weight as [this], set in the file-name face. Use it for every file or document name the user typed or received. */
fun TextStyle.asName(): TextStyle = copy(fontFamily = CustomNameFamily.value ?: NameFamily, letterSpacing = 0.sp)

/*
 * Body text, buttons, chips and other labels (v2.5): Atkinson Hyperlegible Next, the name face, at Material's own sizes. Paper Mono sets
 * about 20 % wider, and on a phone at the normal display size it cut labels ("Spreadshee", "PDF too…", "On this", "20 De…").
 * Display, headline and title styles stay in Paper Mono, so the app keeps its voice in headings.
 */
private fun a(size: Int, line: Int, w: Int, ls: Double = 0.0) =
    TextStyle(fontFamily = NameFamily, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = line.sp, letterSpacing = ls.sp)

val PaperType = Typography(
    displayLarge = m(52, 58, 500, -2.0),
    displayMedium = m(42, 48, 500, -1.5),
    displaySmall = m(34, 40, 500, -1.0),
    headlineLarge = m(30, 36, 500, -0.9),
    headlineMedium = m(26, 32, 500, -0.7),
    headlineSmall = m(22, 28, 500, -0.5),
    titleLarge = m(19, 26, 600, -0.3),
    titleMedium = m(15, 22, 600, -0.1),
    titleSmall = m(13, 20, 600, 0.0),
    bodyLarge = a(16, 24, 400),
    bodyMedium = a(14, 20, 400),
    bodySmall = a(12, 16, 400),
    labelLarge = a(14, 20, 600),
    labelMedium = a(12, 16, 600),
    labelSmall = a(11, 16, 600, 0.2),
    displayLargeEmphasized = m(52, 58, 700, -2.2),
    displayMediumEmphasized = m(42, 48, 700, -1.7),
    displaySmallEmphasized = m(34, 40, 700, -1.2),
    headlineLargeEmphasized = m(30, 36, 700, -1.0),
    headlineMediumEmphasized = m(26, 32, 700, -0.8),
    headlineSmallEmphasized = m(22, 28, 700, -0.6),
    titleLargeEmphasized = m(19, 26, 700, -0.3),
    titleMediumEmphasized = m(15, 22, 700, -0.1),
    titleSmallEmphasized = m(13, 20, 700),
    bodyLargeEmphasized = a(16, 24, 700),
    bodyMediumEmphasized = a(14, 20, 700),
    bodySmallEmphasized = a(12, 16, 700),
    labelLargeEmphasized = a(14, 20, 800),
    labelMediumEmphasized = a(12, 16, 800),
    labelSmallEmphasized = a(11, 16, 800, 0.2),
)

/** Paper: boxes — small, even corners everywhere (2 / 4 / 6 / 8 / 10 / 12 / 14 / 16 dp), so cards, sheets and controls match. */
val PaperShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    largeIncreased = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp),
    extraLargeIncreased = RoundedCornerShape(14.dp),
    extraExtraLarge = RoundedCornerShape(16.dp),
)
