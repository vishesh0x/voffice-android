package `in`.visheshraghuvanshi.voffice.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.annotation.StringRes
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import `in`.visheshraghuvanshi.voffice.core.ThemeMode

/*
 * Voffice colour — "paper and ink". Documents are the subject, so the app around them is quiet: warm paper surfaces, near-black
 * ink for text, controls and selection, hairline rules instead of tinted blobs, and one vermilion accent (tertiary) kept for the
 * create action and the few moments that need a mark. File types keep their own muted inks (documents blue, sheets green,
 * slides orange, PDFs red, pictures violet), used only where a file's type is the information: tags, spines, the create sheet.
 */

private val Ink = Color(0xFF1A1917)
private val Paper = Color(0xFFF7F5F0)
private val Vermilion = Color(0xFFC4421A)
private val DarkAccentInk = Color(0xFFFF8F66)

private val LightScheme = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    primaryContainer = Color(0xFFE6E2D8),
    onPrimaryContainer = Ink,
    secondary = Color(0xFF55514A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E2D8),
    onSecondaryContainer = Ink,
    tertiary = Vermilion,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF9DCD0),
    onTertiaryContainer = Color(0xFF3D1000),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE9E5DC),
    onSurfaceVariant = Color(0xFF5C5850),
    outline = Color(0xFF8C877D),
    outlineVariant = Color(0xFFC9C3B6),   // card and row hairlines a step darker (0xFFDCD7CC was 1.3:1 on the paper)
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF2B2A27),
    inverseOnSurface = Color(0xFFF2EFE8),
    inversePrimary = Color(0xFFEDEAE3),
    surfaceDim = Color(0xFFE2DED5),
    surfaceBright = Color(0xFFFCFBF8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2EFE9),
    surfaceContainer = Color(0xFFEDEAE3),
    surfaceContainerHigh = Color(0xFFE8E4DC),
    surfaceContainerHighest = Color(0xFFE2DED5),
    surfaceTint = Color.Transparent,
    primaryFixed = Color(0xFFE6E2D8),
    primaryFixedDim = Color(0xFFCFCABE),
    onPrimaryFixed = Ink,
    onPrimaryFixedVariant = Color(0xFF3B3934),
    secondaryFixed = Color(0xFFE6E2D8),
    secondaryFixedDim = Color(0xFFCFCABE),
    onSecondaryFixed = Ink,
    onSecondaryFixedVariant = Color(0xFF3B3934),
    tertiaryFixed = Color(0xFFF9DCD0),
    tertiaryFixedDim = Color(0xFFFFB59A),
    onTertiaryFixed = Color(0xFF3D1000),
    onTertiaryFixedVariant = Color(0xFF8A2B0B),
)

/** The app's dark colours; the slide show uses them too, so it is not the stock purple. */
internal val DarkScheme = darkColorScheme(
    primary = Color(0xFFEDEAE3),
    onPrimary = Color(0xFF1A1917),
    primaryContainer = Color(0xFF34322E),
    onPrimaryContainer = Color(0xFFEDEAE3),
    secondary = Color(0xFFC9C4B9),
    onSecondary = Color(0xFF1A1917),
    secondaryContainer = Color(0xFF34322E),
    onSecondaryContainer = Color(0xFFEDEAE3),
    tertiary = Color(0xFFC94E22),   // as on the desktop, with white text (it was the light one of [DarkAccentInk], with dark text)
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF5C1E08),
    onTertiaryContainer = Color(0xFFFFDBCF),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
    background = Color(0xFF141311),
    onBackground = Color(0xFFEDEAE3),
    surface = Color(0xFF141311),
    onSurface = Color(0xFFEDEAE3),
    surfaceVariant = Color(0xFF2A2825),
    onSurfaceVariant = Color(0xFFB3AEA4),
    outline = Color(0xFF85807A),
    outlineVariant = Color(0xFF45423D),   // a step lighter, for the same reason (0xFF33312D)
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFFEDEAE3),
    inverseOnSurface = Color(0xFF2B2A27),
    inversePrimary = Color(0xFF1A1917),
    surfaceDim = Color(0xFF141311),
    surfaceBright = Color(0xFF3A3834),
    surfaceContainerLowest = Color(0xFF0F0E0D),
    surfaceContainerLow = Color(0xFF1B1A18),
    surfaceContainer = Color(0xFF201F1C),
    surfaceContainerHigh = Color(0xFF2A2825),
    surfaceContainerHighest = Color(0xFF34322E),
    surfaceTint = Color.Transparent,
    primaryFixed = Color(0xFFE6E2D8),
    primaryFixedDim = Color(0xFFCFCABE),
    onPrimaryFixed = Color(0xFF1A1917),
    onPrimaryFixedVariant = Color(0xFF3B3934),
    secondaryFixed = Color(0xFFE6E2D8),
    secondaryFixedDim = Color(0xFFCFCABE),
    onSecondaryFixed = Color(0xFF1A1917),
    onSecondaryFixedVariant = Color(0xFF3B3934),
    tertiaryFixed = Color(0xFFF9DCD0),
    tertiaryFixedDim = Color(0xFFFFB59A),
    onTertiaryFixed = Color(0xFF3D1000),
    onTertiaryFixedVariant = Color(0xFF8A2B0B),
)

/** One file-type ink with its text colour and a quiet container pair. */
@Immutable data class Tone(val color: Color, val onColor: Color, val container: Color, val onContainer: Color)
@Immutable data class KindColors(val doc: Tone, val sheet: Tone, val slides: Tone, val pdf: Tone, val image: Tone)
private val LightKinds = KindColors(
    doc = Tone(Color(0xFF2B5BA6), Color.White, Color(0xFFE4EAF4), Color(0xFF14305E)),
    sheet = Tone(Color(0xFF2B7148), Color.White, Color(0xFFE1EEE5), Color(0xFF133D24)),
    slides = Tone(Color(0xFFB9531E), Color.White, Color(0xFFF6E5DA), Color(0xFF5A240A)),
    pdf = Tone(Color(0xFFAF2A22), Color.White, Color(0xFFF5E1DE), Color(0xFF5C120D)),
    image = Tone(Color(0xFF6E4C9A), Color.White, Color(0xFFEBE4F3), Color(0xFF35224F)))
private val DarkKinds = KindColors(
    doc = Tone(Color(0xFF9DB8E8), Color(0xFF0F2547), Color(0xFF1E2D45), Color(0xFFD6E2F7)),
    sheet = Tone(Color(0xFF8FCBA4), Color(0xFF0E2D1A), Color(0xFF1B3325), Color(0xFFD3EEDC)),
    slides = Tone(Color(0xFFF0A57E), Color(0xFF431A06), Color(0xFF3D2618), Color(0xFFF8DFD0)),
    pdf = Tone(Color(0xFFEFA39C), Color(0xFF4A0E0A), Color(0xFF3E201D), Color(0xFFF7DAD6)),
    image = Tone(Color(0xFFC6B0E6), Color(0xFF2A1940), Color(0xFF2D2538), Color(0xFFE8DEF5)))
val LocalKindColors = staticCompositionLocalOf { LightKinds }

/**
 * The shapes of controls — the things you press — which Material takes from its components rather than the shape scale.
 * Buttons morph from [button] to [buttonPressed] while held; [segment] / [segmentInner] are the outer and joined corners of
 * connected choices; [icon] is the touch target and ripple of icon buttons and toggles; [dot] is page indicators and small
 * markers; [swatch] colour pickers; [switchTrack] / [switchThumb] the on/off switch.
 */
@Immutable data class ControlShapes(
    val button: CornerBasedShape, val buttonPressed: CornerBasedShape, val segment: Dp, val segmentInner: Dp, val icon: CornerBasedShape,
    val fab: Shape, val toolbar: Shape, val dot: Shape, val swatch: Shape, val switchTrack: Shape, val switchThumb: Shape,
)

/**
 * One theme: everything that changes how the app looks. To add a theme, build an [AppTheme] (colours for light and dark, file-type
 * inks, type, shape scale and control shapes) and add it to [AppThemes.all] with a name string; Settings lists every entry and the
 * choice is stored by [id], so ids must never change once released. Light / dark / AMOLED and Material You stay separate settings
 * that apply on top of any theme.
 */
@Immutable class AppTheme(
    val id: String, @StringRes val name: Int,
    val light: ColorScheme, val dark: ColorScheme, val lightKinds: KindColors, val darkKinds: KindColors,
    val type: Typography, val shapes: Shapes, val controls: ControlShapes,
    /** The accent for words and small pictures on the page. A button is filled with [ColorScheme.tertiary], which is too dark for them in dark mode. */
    val lightAccentInk: Color = light.tertiary, val darkAccentInk: Color = DarkAccentInk,
)

object AppThemes {
    /** Box controls and Paper Mono: every control has the same small, square-ish corners as the cards around it. */
    val Paper = AppTheme("paper", R.string.theme_paper, LightScheme, DarkScheme, LightKinds, DarkKinds, PaperType, PaperShapes,
        ControlShapes(button = RoundedCornerShape(6.dp), buttonPressed = RoundedCornerShape(3.dp), segment = 6.dp, segmentInner = 2.dp,
            icon = RoundedCornerShape(6.dp), fab = RoundedCornerShape(10.dp), toolbar = RoundedCornerShape(10.dp), dot = RoundedCornerShape(1.dp),
            swatch = RoundedCornerShape(4.dp), switchTrack = RoundedCornerShape(6.dp), switchThumb = RoundedCornerShape(3.dp)))

    val all = listOf(Paper)
    val default = Paper
    /** Unknown ids fall back to [default]: "classic" (removed in 2.1.0) is still stored on some devices and now opens as Paper. */
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: default
}

val LocalAppTheme = staticCompositionLocalOf { AppThemes.default }
/** Control shapes of the current theme (read by ExButton, BoxSwitch, ExIconButton and the rest of Components.kt). */
val LocalControls = staticCompositionLocalOf { AppThemes.default.controls }

/**
 * The light colours of the current theme. Pages, slides and scans stay white in dark mode, so what the app draws on them (selections,
 * frames, handles, badges) takes its colours from here: the dark theme's near-white primary cannot be seen on a white page.
 */
val LocalPaperScheme = staticCompositionLocalOf { LightScheme }
/** The accent for words, lines and small pictures ([AppTheme.lightAccentInk]); with Material You it is the system's. */
val LocalAccentInk = staticCompositionLocalOf { Vermilion }
/** File-type inks for use on white paper, in light and dark mode. */
val LocalPaperKinds = staticCompositionLocalOf { LightKinds }

@Composable
fun VofficeTheme(mode: ThemeMode, dynamic: Boolean, themeId: String? = null, content: @Composable () -> Unit) {
    val theme = AppThemes.byId(themeId)
    val sysDark = isSystemInDarkTheme()
    val dark = when (mode) { ThemeMode.SYSTEM -> sysDark; ThemeMode.LIGHT -> false; else -> true }
    val ctx = LocalContext.current
    var scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> theme.dark
        else -> theme.light
    }
    val paper = if (!dark) scheme else if (dynamic && Build.VERSION.SDK_INT >= 31) dynamicLightColorScheme(ctx) else theme.light
    if (mode == ThemeMode.AMOLED) {
        scheme = scheme.copy(
            background = Color.Black, surface = Color.Black,
            surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0B0A09),
            surfaceContainer = Color(0xFF12110F), surfaceContainerHigh = Color(0xFF1A1917),
            surfaceContainerHighest = Color(0xFF23211E), surfaceVariant = Color(0xFF1E1C1A),
            surfaceDim = Color.Black, surfaceBright = Color(0xFF2C2A27), outlineVariant = Color(0xFF3D3A36),
        )
    }
    val view = LocalView.current
    val page = scheme.background
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            // Behind the screens too (seen for a moment when the window changes size or turns): the page colour of this theme.
            if ((w.decorView.background as? android.graphics.drawable.ColorDrawable)?.color != page.toArgb()) w.decorView.background = page.toArgb().toDrawable()
            WindowCompat.getInsetsController(w, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
        }
    }
    // A user-imported font (Settings > Custom font) also sets body text, not only file/document names.
    // Document pages keep the document's own fonts (DocPaper), so a file still looks like itself.
    val custom = CustomNameFamily.value
    val type = if (custom == null) theme.type else theme.type.copy(
        bodyLarge = theme.type.bodyLarge.copy(fontFamily = custom),
        bodyMedium = theme.type.bodyMedium.copy(fontFamily = custom),
        bodySmall = theme.type.bodySmall.copy(fontFamily = custom),
        bodyLargeEmphasized = theme.type.bodyLargeEmphasized.copy(fontFamily = custom),
        bodyMediumEmphasized = theme.type.bodyMediumEmphasized.copy(fontFamily = custom),
        bodySmallEmphasized = theme.type.bodySmallEmphasized.copy(fontFamily = custom),
    )
    CompositionLocalProvider(LocalKindColors provides if (dark) theme.darkKinds else theme.lightKinds, LocalAppTheme provides theme, LocalControls provides theme.controls,
        LocalAccentInk provides if (dynamic && Build.VERSION.SDK_INT >= 31) scheme.tertiary else if (dark) theme.darkAccentInk else theme.lightAccentInk,
        LocalPaperScheme provides paper, LocalPaperKinds provides theme.lightKinds) {
        MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.standard(), shapes = theme.shapes, typography = type, content = content)
    }
}
