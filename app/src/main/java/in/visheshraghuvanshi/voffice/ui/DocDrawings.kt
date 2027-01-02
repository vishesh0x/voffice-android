package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DocScene
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.draw

/** Draws [d] with [pxPerPt] pixels for a point, at the origin. */
internal fun DrawScope.scene(d: DocScene, pxPerPt: Float, paper: Color) = drawIntoCanvas { d.draw(it.nativeCanvas, pxPerPt, paper.toArgb()) }

/**
 * The charts, shapes and groups of a paragraph that take room in the text, over its words. They are only for the eye: the file keeps
 * them. [all]: also those that lie on the sheet, for a view without sheets. [indent]: that of the paragraph, in points. [onSelect]: the paragraph has nothing else, so a tap
 * selects it, and it can be removed.
 */
@Composable
internal fun DrawingsView(list: List<DocScene>, all: Boolean, indent: Float = 0f, selected: Boolean = false, onSelect: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
    val r = LocalDocRender.current
    val name = stringResource(R.string.picture); val start = LocalMacroPress.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (d in list) if (all || d.place == null) BoxWithConstraints(Modifier.fillMaxWidth()) {
            val paper = r.paper; val press = d.press
            val k = r.scale.safePt(8f)
            // One on the page has its own size and side, also where that is in the margins.
            val page = r.looks.page
            val free = d.x?.takeIf { !all && page.cols <= 1 && d.w <= page.wPt }
            val w = (d.w * k).dp.safePad(8192.dp).coerceIn(1.dp, if (free != null) 8192.dp else maxWidth.coerceAtLeast(1.dp))
            val h = (w * (d.h / d.w)).safePad(8192.dp).coerceAtLeast(1.dp)
            val place = if (free != null) Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset((free * k).dp - textStart(r.marginL, indent, r.scale)).requiredSize(w, h)
                else Modifier.size(w, h).align(when (d.align) { 1 -> Alignment.TopCenter; 2 -> Alignment.TopEnd; else -> Alignment.TopStart })
            Canvas(place
                .then(if (selected) Modifier.border(2.dp, r.accent) else Modifier)
                .then(if (press != null && start != null) Modifier.clickable(onClickLabel = stringResource(R.string.macro_run)) { start(press) }
                    else if (onSelect != null) Modifier.clickable(onClickLabel = stringResource(R.string.select_picture)) { onSelect() } else Modifier)
                .semantics { contentDescription = d.said(name); role = if (press != null) Role.Button else Role.Image }) { scene(d, size.width / d.w, paper) }
        }
        if (selected && onDelete != null) OnPage { ExIconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) } }
    }
}

/** What a screen reader says for an object: the words of a button, what the file says about it, the words in its shapes, or [name]. */
private fun DocScene.said(name: String): String =
    press?.words?.ifBlank { null } ?: alt.ifBlank { null } ?: slide.shapes.flatMap { it.lines }.map { it.text }.filter { it.isNotBlank() }.joinToString("\n").ifBlank { name }

/** An object on a sheet: [x] and [y] in points from the corner of the sheet. [para]: the paragraph that a tap on it opens. */
internal class SheetArt(val scene: DocScene, val x: Float, val y: Float, val para: Para? = null)

/** What lies on the part of a sheet that a row of the editor shows; [top] is how far down the sheet the row starts, in points. */
internal class SheetInk(val arts: List<SheetArt>, val top: Float)

/** Draws the part of the objects of [ink] that is in this box: those behind the text under it, the others over it. */
internal fun Modifier.sheetInk(ink: SheetInk?, r: DocRender): Modifier = if (ink == null || ink.arts.isEmpty()) this else drawWithContent {
    val k = r.scale.safePt(8f) * density
    fun part(behind: Boolean) {
        for (a in ink.arts) {
            if (a.scene.place?.behind != behind || (a.y - ink.top) * k > size.height || (a.y + a.scene.h - ink.top) * k < 0f) continue
            clipRect { translate(a.x * k, (a.y - ink.top) * k) { scene(a.scene, k, r.paper) } }
        }
    }
    part(true); drawContent(); part(false)
}

/** The words of the objects that lie on the sheet, for a screen reader, at the paragraph that they belong to. */
@Composable
internal fun SheetArtWords(p: Para, list: List<DocScene>, onOpen: (() -> Unit)? = null) {
    val name = stringResource(R.string.picture); val open = stringResource(R.string.select_picture); val run = stringResource(R.string.macro_run); val start = LocalMacroPress.current
    Column { for (d in list) if (d.place != null) Spacer(Modifier.size(1.dp).semantics {
        val press = d.press
        contentDescription = if (press == null && p.textBox?.text.isNullOrBlank().not()) p.textBox?.text.orEmpty() else d.said(name); role = if (press != null) Role.Button else Role.Image
        if (press != null && start != null) onClick(run) { start(press); true }
        else if (onOpen != null) onClick(open) { onOpen(); true }
    }) }
}

/** The places of the objects of [ink] in this row that a tap opens, and the buttons that start a macro: those behind the text are under it, the others over it. */
@Composable
internal fun BoxScope.SheetArtTaps(ink: SheetInk?, behind: Boolean, onOpen: (Para) -> Unit) {
    val start = LocalMacroPress.current
    val arts = ink?.arts?.filter { (it.para != null || it.scene.press != null && start != null) && it.scene.place?.behind == behind }.orEmpty()
    if (ink == null || arts.isEmpty()) return
    val k = LocalDocRender.current.scale.safePt(8f)
    Box(Modifier.matchParentSize().clipToBounds()) {
        for (a in arts) Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).offset((a.x * k).dp, ((a.y - ink.top) * k).dp)
            .requiredSize((a.scene.w * k).dp.safePad(8192.dp), (a.scene.h * k).dp.safePad(8192.dp)).pointerInput(a) { detectTapGestures { a.scene.press?.let { start?.invoke(it) } ?: a.para?.let(onOpen) } })
    }
}
