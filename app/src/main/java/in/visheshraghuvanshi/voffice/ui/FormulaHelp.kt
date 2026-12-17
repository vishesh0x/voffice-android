package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.ui.theme.Mono

/**
 * Help under the formula bar while a formula is typed: names of functions that start with the word at the cursor (a tap puts
 * `NAME(` in its place), and the signature of the function whose arguments hold the cursor, with that argument in bold.
 * The Rust core finds both (rust/core/src/formula_help.rs).
 */
@Composable
fun FormulaHelp(text: String, selection: TextRange, onPick: (String, TextRange) -> Unit) {
    if (!text.startsWith("=") || !selection.collapsed) return
    val cursor = selection.start
    val found = remember(text, cursor) {
        runCatching {
            documents.core.formulaSuggestions(text, cursor.toUInt(), 12u) to documents.core.formulaCallTip(text, cursor.toUInt())
        }.getOrNull()
    } ?: return
    val (sugg, tip) = found
    if (sugg == null && tip == null) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (sugg != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 2.dp)) {
                items(sugg.items, key = { it.name }) { f ->
                    SuggestionChip(onClick = {
                        val start = sugg.start.toInt().coerceIn(0, cursor)
                        val next = text.substring(0, start) + f.name + "(" + text.substring(cursor)
                        onPick(next, TextRange(start + f.name.length + 1))
                    }, label = { Text(f.name, fontFamily = Mono) }, modifier = Modifier.semantics { contentDescription = "${f.name}: ${f.summary}" })
                }
            }
        }
        val shown = tip?.function ?: sugg?.items?.firstOrNull()
        if (shown != null) {
            val arg = tip?.argument?.toInt() ?: -1
            Text(signature(shown.syntax, arg), style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(shown.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The signature with argument `arg` (from 0) in bold; past the listed arguments, the repeating "..." part is bold. */
private fun signature(syntax: String, arg: Int) = buildAnnotatedString {
    val open = syntax.indexOf('('); val close = syntax.lastIndexOf(')')
    if (open < 0 || close < open || arg < 0) { append(syntax); return@buildAnnotatedString }
    append(syntax.substring(0, open + 1))
    val parts = syntax.substring(open + 1, close).split(", ").filter { it.isNotEmpty() }
    val bold = if (arg < parts.size) arg else parts.indexOfLast { it.contains("...") }.takeIf { it >= 0 } ?: parts.lastIndex
    parts.forEachIndexed { i, p ->
        if (i > 0) append(", ")
        if (i == bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(p) } else append(p)
    }
    append(syntax.substring(close))
}
