package `in`.visheshraghuvanshi.voffice.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.Comment
import `in`.visheshraghuvanshi.voffice.office.DocModel
import androidx.core.content.edit

private const val AUTHOR_KEY = "comment_author"
internal fun authorOf(ctx: Context) = ctx.getSharedPreferences("comments", Context.MODE_PRIVATE).getString(AUTHOR_KEY, "") ?: ""
internal fun saveAuthor(ctx: Context, name: String) { ctx.getSharedPreferences("comments", Context.MODE_PRIVATE).edit { putString(AUTHOR_KEY, name) } }

/**
 * The document's comments in reading order: what they are about, the comment, who and when; go to the paragraph or delete it.
 * Replies show under the comment they answer; a thread can be answered, resolved (shown faint) and opened again.
 * A new comment goes on the paragraph with the cursor ([focused]); the author name is remembered.
 */
@Composable
fun CommentsSheet(m: DocModel, focused: Int, onGo: (Int) -> Unit, onChange: () -> Unit, onDismiss: () -> Unit) {
    val confirm = rememberConfirmDelete(R.string.cant_undo)
    val ctx = LocalContext.current
    var author by remember { mutableStateOf(authorOf(ctx)) }
    var text by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<Comment?>(null) }
    var replyText by remember { mutableStateOf("") }
    val ordered = m.commentRows()
    fun now() = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text(stringResource(R.string.comments), style = MaterialTheme.typography.titleLarge) }
            item {
                val target = m.paras.getOrNull(focused)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    target?.text?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.comment_on, it.take(80)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.comment_hint)) }, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(author, { author = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.your_name)) })
                        ExButton(enabled = text.isNotBlank() && target != null && !target.isBlock, onClick = {
                            val name = author.trim().ifEmpty { "Voffice" }; saveAuthor(ctx, author.trim())
                            m.comments += Comment(name, now(), text.trim(), target)
                            text = ""; onChange()
                        }) { Text(stringResource(R.string.add_comment)) }
                    }
                }
            }
            if (ordered.isEmpty()) item { Text(stringResource(R.string.no_comments), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(ordered, key = { it.first.id }) { (c, depth) ->
                val at = m.paras.indexOfFirst { it === c.para }
                // A thread is resolved by its first comment: the whole thread then shows faint.
                val top = if (depth == 0) c else c.parent ?: c
                val faint = top.done
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth().padding(start = if (depth > 0) 24.dp else 0.dp).alpha(if (faint) 0.6f else 1f)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val about = c.quote.ifBlank { c.para?.text.orEmpty() }
                        if (depth == 0 && about.isNotBlank()) Text(stringResource(R.string.quoted, about), style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (depth == 0 && c.done) Text(stringResource(R.string.resolved), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(c.text, style = MaterialTheme.typography.bodyMedium)
                        Text(listOf(c.author, commentDate(c.date)).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            if (depth == 0) {
                                ExTextButton(onClick = { replyTo = if (replyTo === c) null else c; replyText = "" }) { Text(stringResource(R.string.reply)) }
                                ExTextButton(onClick = { c.done = !c.done; onChange() }) { Text(stringResource(if (c.done) R.string.reopen else R.string.resolve)) }
                            }
                            if (at >= 0) ExTextButton(onClick = { onGo(at) }) { Text(stringResource(R.string.go_to_comment)) }
                            ExTextButton(onClick = { confirm.ask = R.string.delete_comment_q to { if (replyTo === c) replyTo = null; m.deleteComment(c); onChange() } }) { Text(stringResource(R.string.delete)) }
                        }
                        if (replyTo === c) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(replyText, { replyText = it }, Modifier.weight(1f), label = { Text(stringResource(R.string.reply_hint)) })
                            ExButton(enabled = replyText.isNotBlank(), onClick = {
                                val name = author.trim().ifEmpty { "Voffice" }; saveAuthor(ctx, author.trim())
                                m.reply(c, name, now(), replyText.trim())
                                // Answering a resolved thread opens it again.
                                c.done = false
                                replyText = ""; replyTo = null; onChange()
                            }) { Text(stringResource(R.string.reply)) }
                        }
                    }
                }
            }
        }
    }
}

/** A comment's date in the device's language and form, with the time ("22 Dec 2026, 14:05"); the raw ISO text when it cannot be read. */
internal fun commentDate(iso: String): String = runCatching {
    val t = java.time.OffsetDateTime.parse(iso).toInstant()
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date.from(t))
}.recoverCatching {
    val t = java.time.LocalDateTime.parse(iso.removeSuffix("Z")).atZone(java.time.ZoneOffset.UTC).toInstant()
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date.from(t))
}.getOrElse { iso.take(10) }
