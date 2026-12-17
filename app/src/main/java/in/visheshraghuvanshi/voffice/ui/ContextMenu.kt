package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.quietly
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import kotlin.math.roundToInt

/*
 * Context menus inside documents. A right-click (mouse or touchpad) opens a menu at the pointer; on touch, a long press opens
 * the same menu where the screen has no text selection of its own (cells, slides). Text fields keep the system's selection
 * toolbar on a long press and get this menu on a right-click, because a right-click alone does nothing in them.
 */

/**
 * Calls [onOpen] with the pointer position when the right mouse button is pressed here. It reads the press before the content
 * below (Initial pass) and consumes the whole gesture, so a text field keeps its selection and a cell is not also tapped.
 */
fun Modifier.onRightClick(onOpen: (Offset) -> Unit): Modifier = composed {
    val open by rememberUpdatedState(onOpen)
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type == PointerType.Mouse && currentEvent.buttons.isSecondaryPressed) {
                down.consume()
                open(down.position)
                do { val ev = awaitPointerEvent(PointerEventPass.Initial); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
            }
        }
    }
}

/** Places a menu at [at] (a point in the parent's coordinates). Put it in a Box around the content that was clicked. */
@Composable
fun MenuAt(at: Offset?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (at == null) return
    Box(Modifier.offset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.size(0.dp)) {
        DropdownMenu(expanded = true, onDismissRequest = onDismiss, content = content)
    }
}

private fun clipboard(ctx: android.content.Context) = ctx.getSystemService(android.content.ClipboardManager::class.java)

/** Puts [text] on the clipboard (Android 13 and later show their own confirmation). */
fun copyText(ctx: android.content.Context, text: String) {
    if (text.isEmpty()) return
    quietly { clipboard(ctx)?.setPrimaryClip(android.content.ClipData.newPlainText("Voffice", text)) }
    if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(ctx, R.string.text_copied, android.widget.Toast.LENGTH_SHORT).show()
}

/** The clipboard's text, or null. */
fun pasteText(ctx: android.content.Context): String? = runCatching {
    clipboard(ctx)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
}.getOrNull()?.takeIf { it.isNotEmpty() }

/**
 * Cut, copy, paste and select all for a text field's [value]. Changes go through [onValue] (the field's own onValueChange), so
 * undo, tracked changes and paragraph splits work as for typing. [extra] adds rows for the document (format, comment...).
 */
@Composable
fun TextEditMenu(at: Offset?, value: TextFieldValue, onValue: (TextFieldValue) -> Unit, onDismiss: () -> Unit, readOnly: Boolean = false,
                 extra: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null) {
    val ctx = LocalContext.current
    MenuAt(at, onDismiss) {
        val sel = value.selection
        val picked = value.text.substring(sel.min.coerceIn(0, value.text.length), sel.max.coerceIn(0, value.text.length))
        fun replace(with: String) {
            val s = sel.min.coerceIn(0, value.text.length); val e = sel.max.coerceIn(0, value.text.length)
            onValue(TextFieldValue(value.text.substring(0, s) + with + value.text.substring(e), TextRange(s + with.length)))
        }
        if (!readOnly) MenuRow(R.string.cut, Icons.Rounded.ContentCut, enabled = picked.isNotEmpty()) { onDismiss(); copyText(ctx, picked); replace("") }
        MenuRow(R.string.copy, Icons.Rounded.ContentCopy, enabled = picked.isNotEmpty()) { onDismiss(); copyText(ctx, picked) }
        if (!readOnly) MenuRow(R.string.paste, Icons.Rounded.ContentPaste) { onDismiss(); pasteText(ctx)?.let { replace(it) } }
        MenuRow(R.string.select_all, Icons.Rounded.SelectAll, enabled = value.text.isNotEmpty()) { onDismiss(); onValue(value.copy(selection = TextRange(0, value.text.length))) }
        if (extra != null) { HorizontalDivider(); extra(onDismiss) }
    }
}
