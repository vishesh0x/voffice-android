package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Comment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import documents.core.DeckComment
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DeckDoc

/** When a comment of a slide was written, in the device's language and form. Without a zone in the file it is the time of the clock there. */
internal fun clockOf(date: String): String = runCatching {
    val zone = java.time.ZoneId.systemDefault()
    val t = runCatching { java.time.OffsetDateTime.parse(date).toInstant() }.getOrElse { java.time.LocalDateTime.parse(date).atZone(zone).toInstant() }
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date.from(t))
}.getOrDefault(date)

/** How many comments the slide has, in a mark at its corner that opens them. */
@Composable
internal fun SlideCommentsMark(count: Int, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    if (count <= 0) return
    val label = stringResource(R.string.comments_on_slide, count)
    Surface(onClick = onOpen, modifier.padding(6.dp).clearAndSetSemantics { contentDescription = label; onClick { onOpen(); true } },
        shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shadowElevation = 2.dp) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.AutoMirrored.Rounded.Comment, null, Modifier.size(16.dp))
            Text("$count", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * The comments on a slide, in the order of the file with the answers under each: add, answer, resolve (where the file has room for that)
 * and delete. [version] changes with the deck; [edit] is one step for Undo.
 */
@Composable
internal fun SlideCommentsSheet(d: DeckDoc, slide: Int, version: Any?, edit: ((DeckDoc) -> Unit) -> Unit, onDismiss: () -> Unit) {
    val confirm = rememberConfirmDelete(R.string.cant_undo)
    val ctx = LocalContext.current
    var author by remember { mutableStateOf(authorOf(ctx)) }
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }
    val all = remember(d, slide, version) { d.comments(slide) }
    val states = remember(d, slide, version) { d.commentStates(slide) }
    fun put(words: String, parent: String = "") {
        val name = author.trim().ifEmpty { "Voffice" }; saveAuthor(ctx, author.trim())
        val now = java.time.OffsetDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx", java.util.Locale.ROOT))
        edit {
            it.putComment(slide, DeckComment("", parent, name, "", now, words.trim(), null, null, false))
            // Answering a resolved comment opens it again.
            all.firstOrNull { c -> c.id == parent && c.done }?.let { c -> it.putComment(slide, c.copy(done = false)) }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.comments), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.slide_n, slide + 1), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ExIconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.comment_on_slide_hint)) }, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(author, { author = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.your_name)) })
                        ExButton(enabled = text.isNotBlank(), onClick = { put(text); text = "" }) { Text(stringResource(R.string.add_comment)) }
                    }
                }
            }
            if (all.isEmpty()) item { Text(stringResource(R.string.no_comments_on_slide), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(all, key = { it.id }) { c ->
                val first = c.parent.isEmpty()
                // The whole thread of a resolved comment shows faint.
                val faint = (if (first) c else all.firstOrNull { it.id == c.parent })?.done == true
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(start = if (first) 0.dp else 24.dp).alpha(if (faint) 0.6f else 1f)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (first && c.done) Text(stringResource(R.string.resolved), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(c.text, style = MaterialTheme.typography.bodyMedium)
                        Text(listOf(c.author, clockOf(c.date)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (first) {
                                ExTextButton(onClick = { replyTo = if (replyTo == c.id) null else c.id; replyText = "" }) { Text(stringResource(R.string.reply)) }
                                if (states) ExTextButton(onClick = { edit { it.putComment(slide, c.copy(done = !c.done)) } }) { Text(stringResource(if (c.done) R.string.reopen else R.string.resolve)) }
                            }
                            ExTextButton(onClick = { confirm.ask = R.string.delete_comment_q to { if (replyTo == c.id) replyTo = null; edit { it.removeComment(slide, c.id) } } }) { Text(stringResource(R.string.delete)) }
                        }
                        if (replyTo == c.id) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(replyText, { replyText = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.reply_hint)) })
                            ExButton(enabled = replyText.isNotBlank(), onClick = { put(replyText, c.id); replyText = ""; replyTo = null }) { Text(stringResource(R.string.reply)) }
                        }
                    }
                }
            }
        }
    }
}
