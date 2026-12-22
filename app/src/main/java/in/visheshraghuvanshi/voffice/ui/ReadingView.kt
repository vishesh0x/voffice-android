package `in`.visheshraghuvanshi.voffice.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.PdfOps
import `in`.visheshraghuvanshi.voffice.core.Reflow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface ReadItem { data class Head(val page: Int, val empty: Boolean) : ReadItem; data class Para(val text: String) : ReadItem }

/**
 * Reading view of a PDF: the text of every page, joined into paragraphs that wrap to the screen, in a size the reader chooses.
 * Opens at [startPage]. Pages without a text layer (scans that were not recognised) say so.
 */
@Composable
fun ReadingView(uri: Uri, startPage: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var size by rememberSaveable { mutableFloatStateOf(18f) }
    val content by produceState<List<ReadItem>?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { PdfOps.pageTexts(ctx, uri) }.getOrDefault(emptyList()).flatMapIndexed { i, t ->
                val paras = Reflow.paragraphs(t)
                listOf<ReadItem>(ReadItem.Head(i, paras.isEmpty())) + paras.map { ReadItem.Para(it) }
            }
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text(stringResource(R.string.reading_view), Modifier.screenTitle()) },
                navigationIcon = { ExIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) } },
                actions = {
                    ExIconButton(onClick = { size = (size - 2f).coerceAtLeast(14f) }, enabled = size > 14f) { Icon(Icons.Rounded.Remove, stringResource(R.string.smaller_text)) }
                    ExIconButton(onClick = { size = (size + 2f).coerceAtMost(40f) }, enabled = size < 40f) { Icon(Icons.Rounded.Add, stringResource(R.string.larger_text)) }
                })
        }) { pad ->
            val list = content
            if (list == null) Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { LoadingWithText(stringResource(R.string.reading_ellipsis)) }
            // The text could not be read at all (an error gives no pages): say so, not a blank screen under the bar.
            else if (list.isEmpty()) Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_read_pdf_msg), stringResource(R.string.reading_view_failed),
                    action = { ExTextButton(onClick = onClose) { Text(stringResource(R.string.close)) } })
            }
            else {
                val state = rememberLazyListState()
                LaunchedEffect(list) {
                    val at = list.indexOfFirst { it is ReadItem.Head && it.page == startPage }
                    if (at > 0) state.scrollToItem(at)
                }
                // Pinch (or Ctrl + wheel) makes the text larger or smaller, from 14 to 40 sp; the text reflows, so nothing goes off screen.
                val pinch = remember { ViewZoom(14f / 18f, 40f / 18f).also { it.set(size / 18f) } }
                LaunchedEffect(pinch.value) { size = (pinch.value * 18f).coerceIn(14f, 40f) }
                LaunchedEffect(size) { if (kotlin.math.abs(pinch.value * 18f - size) > 0.5f) pinch.set(size / 18f) }
                SelectionContainer(Modifier.padding(pad).fillMaxSize().zoomGestures(pinch)) {
                    LazyColumn(state = state, modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)) {
                        items(list) { item ->
                            val m = Modifier.widthIn(max = 680.dp).fillMaxWidth()
                            when (item) {
                                is ReadItem.Head -> Column(m.padding(top = if (item.page > 0) 20.dp else 0.dp, bottom = 8.dp)) {
                                    Text(stringResource(R.string.page_n, item.page + 1), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    if (item.empty) Text(stringResource(R.string.reading_view_no_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                is ReadItem.Para -> Text(item.text, m.padding(bottom = (size * 0.6f).dp),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = size.sp, lineHeight = (size * 1.55f).sp))
                            }
                        }
                    }
                }
            }
        }
    }
}
