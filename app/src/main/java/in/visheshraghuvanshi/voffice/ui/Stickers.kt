package `in`.visheshraghuvanshi.voffice.ui

import android.app.Activity
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.Kind
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalKindColors
import `in`.visheshraghuvanshi.voffice.ui.theme.PaperMono

/** The words, colours and turn of a sticker. Linux and Windows have the same ones (`brand.rs`). */
internal data class Sticker(@StringRes val word: Int, val turn: Float)

private val TextFiles = setOf("txt", "md", "markdown", "text", "log")

/** The sticker of a file. A plain text file is a document here, but it has a sticker of its own. */
internal fun stickerOf(kind: Kind, name: String): Sticker = when {
    kind == Kind.DOC && name.substringAfterLast('.', "").lowercase() in TextFiles -> Sticker(R.string.sticker_text, -1.5f)
    kind == Kind.DOC -> Sticker(R.string.sticker_doc, -2f)
    kind == Kind.SHEET -> Sticker(R.string.sticker_sheet, 1.5f)
    kind == Kind.SLIDES -> Sticker(R.string.sticker_slides, -1f)
    kind == Kind.PDF -> Sticker(R.string.sticker_pdf, 2f)
    else -> Sticker(R.string.sticker_picture, 1f)
}

/**
 * The small label that is stuck a little crooked on the picture of a file: DOC, SHEET, SLIDES, PDF, TEXT or PIC. It is for the eye only
 * (the row that holds it says the kind in words), so its size does not follow the text size of the device: it would hide the picture.
 */
@Composable
internal fun KindSticker(kind: Kind, name: String, modifier: Modifier = Modifier) {
    val s = stickerOf(kind, name)
    val k = LocalKindColors.current; val cs = MaterialTheme.colorScheme
    val (ink, on) = when {
        s.word == R.string.sticker_text -> cs.onSurfaceVariant to cs.surface
        else -> when (kind) { Kind.PDF -> k.pdf; Kind.DOC -> k.doc; Kind.SLIDES -> k.slides; Kind.SHEET -> k.sheet; Kind.IMAGE -> k.image }.let { it.color to it.onColor }
    }
    val size = with(LocalDensity.current) { 9.dp.toSp() }
    Text(stringResource(s.word), modifier.clearAndSetSemantics { testTag = "sticker" }.graphicsLayer { rotationZ = s.turn }
        .background(ink, RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.5.dp), color = on, maxLines = 1, softWrap = false,
        style = TextStyle(fontFamily = PaperMono, fontWeight = FontWeight.Bold, fontSize = size, letterSpacing = size * 0.07f, lineHeight = size * 1.25f))
}

/**
 * The rubber stamp that lands on the screen when a piece of work is done: the first save of a new file, an export, a signed, split or
 * smaller PDF. The next save of the same file has only its short message. It belongs to the window where the work was done, and it stays
 * while another screen opens (a signed PDF opens in the viewer).
 */
object Stamps {
    internal class Stamp(@StringRes val word: Int, window: Activity?) { val window = java.lang.ref.WeakReference(window) }
    internal var last by mutableStateOf<Stamp?>(null)

    fun land(ctx: Context, @StringRes word: Int) { last = Stamp(word, ctx.findActivity()) }
}

/** Shows the stamp of this window over everything else, for 2.4 seconds. Touches go through it. */
@Composable
internal fun StampPlace(modifier: Modifier = Modifier) {
    val window = LocalContext.current.findActivity()
    val stamp = Stamps.last?.takeIf { it.window.get() === window } ?: return
    val still = LocalReducedMotion.current
    val t = remember(stamp) { Animatable(if (still) 1f else 0f) }
    val fade = remember(stamp) { Animatable(1f) }
    LaunchedEffect(stamp) {
        t.animateTo(1f, tween(160, easing = LinearEasing))
        kotlinx.coroutines.delay(2_400)
        fade.animateTo(0f, tween(if (still) 0 else 160))
        if (Stamps.last === stamp) Stamps.last = null
    }
    val red = LocalAccentInk.current; val shape = RoundedCornerShape(4.dp)
    Box(modifier.navigationBarsPadding().imePadding().padding(bottom = 88.dp)) {
        Text(stringResource(stamp.word), Modifier.clearAndSetSemantics { testTag = "stamp" }.graphicsLayer {
            // It lands a little too hard and comes back.
            val at = t.value; val k = 1f + 0.35f * (1f - at) * (1f - at) * (1f - 1.6f * at)
            scaleX = k; scaleY = k; rotationZ = -4f; alpha = fade.value
        }.background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), shape).border(2.dp, red, shape).padding(horizontal = 14.dp, vertical = 6.dp),
            color = red, maxLines = 1, softWrap = false, style = MaterialTheme.typography.titleMedium.copy(fontFamily = PaperMono, fontWeight = FontWeight.Bold))
    }
}
