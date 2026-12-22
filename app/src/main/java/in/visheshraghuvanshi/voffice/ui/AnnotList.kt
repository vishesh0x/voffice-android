package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import documents.core.AnnotInfoRec
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.AnnotGroup
import `in`.visheshraghuvanshi.voffice.core.PdfAnnotOps
import `in`.visheshraghuvanshi.voffice.core.annotGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The filter chips of the annotation list, in order, with their labels. */
internal val AnnotFilters = listOf(null to R.string.all, AnnotGroup.DRAWING to R.string.annot_filter_drawings, AnnotGroup.SHAPE to R.string.annot_filter_shapes,
    AnnotGroup.TEXT to R.string.annot_filter_text, AnnotGroup.STAMP to R.string.annot_filter_stamps, AnnotGroup.MARKUP to R.string.annot_filter_markup,
    AnnotGroup.NOTE to R.string.annot_filter_notes)

/** The annotations of one kind group ([group] null: all), in page order. */
internal fun filterAnnots(list: List<AnnotInfoRec>, group: AnnotGroup?): List<AnnotInfoRec> =
    list.filter { group == null || annotGroup(it.kind) == group }.sortedWith(compareBy({ it.page }, { it.index }))

@Composable
internal fun annotKindLabel(kind: String) = stringResource(when (kind) {
    "Text" -> R.string.kind_note; "Highlight" -> R.string.kind_highlight; "Underline", "Squiggly" -> R.string.kind_underline; "StrikeOut" -> R.string.kind_strike
    "FreeText" -> R.string.kind_text_box; "FreeTextCallout" -> R.string.annot_callout; "Ink" -> R.string.kind_drawing; "Stamp" -> R.string.annot_kind_stamp
    else -> R.string.kind_shape
})

/**
 * Every annotation of the PDF at [path] (a private copy of the shown file): filter by kind, tap to go to its page, delete one, or flatten
 * all of them into the pages. Changes go through [onEdit] (the viewer saves them to the edited copy and opens it again).
 */
@Composable
fun AnnotListSheet(path: String, onGo: (Int) -> Unit, onEdit: (PdfEdit) -> Unit, onDismiss: () -> Unit) {
    val confirm = rememberConfirmDelete(R.string.pdf_delete_saves_body)   // one tap deleted the annotation and saved the PDF
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val all by produceState<List<AnnotInfoRec>?>(null, path) { value = withContext(Dispatchers.IO) { runCatching { PdfAnnotOps.list(path) }.getOrDefault(emptyList()) } }
    var group by remember { mutableStateOf<AnnotGroup?>(null) }
    var flatten by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = (LocalWin.current.heightDp * 0.75f).dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.annot_list_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                ExTextButton(onClick = { flatten = true }, enabled = !all.isNullOrEmpty()) {
                    Icon(Icons.Rounded.Layers, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.annot_flatten_all))
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnnotFilters.forEach { (g, label) ->
                    val n = all?.count { g == null || annotGroup(it.kind) == g } ?: 0
                    if (g == null || n > 0) FilterChip(selected = group == g, onClick = { group = g }, label = { Text(stringResource(label) + " · $n") })
                }
            }
            val shown = all?.let { filterAnnots(it, group) }
            when {
                shown == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(48.dp)) }
                shown.isEmpty() -> Text(stringResource(R.string.annot_list_empty), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(Modifier.fillMaxWidth()) {
                    items(shown, key = { "${it.page}/${it.index}" }) { a ->
                        Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.go_to_page_2)) { onDismiss(); onGo(a.page.toInt()) }
                            .padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0xFF000000.toInt() or (a.rgb.toInt() and 0xFFFFFF)))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text(listOf(stringResource(R.string.page_n, a.page.toInt() + 1), annotKindLabel(a.kind), a.author).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val text = a.contents.ifBlank { a.label }
                                if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            ExIconButton(onClick = {
                                val pg = a.page.toInt(); val ix = a.index.toInt()
                                confirm.ask = R.string.delete_annot_q to { onEdit { src, out -> PdfAnnotOps.delete(ctx, src, listOf(pg to ix), out) } }
                            }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
                        }
                    }
                }
            }
        }
    }
    if (flatten) AlertDialog(onDismissRequest = { flatten = false }, icon = { Icon(Icons.Rounded.Layers, null) },
        title = { Text(stringResource(R.string.annot_flatten_title)) }, text = { Text(stringResource(R.string.annot_flatten_body)) },
        confirmButton = { ExButton(onClick = { flatten = false; onDismiss(); onEdit { src, out -> PdfAnnotOps.flatten(ctx, src, out) } }) { Text(stringResource(R.string.annot_flatten_all)) } },
        dismissButton = { ExTextButton(onClick = { flatten = false }) { Text(stringResource(R.string.cancel)) } })
}
