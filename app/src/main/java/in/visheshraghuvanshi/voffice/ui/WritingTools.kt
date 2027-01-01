package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A problem that the person chose to ignore: it stays ignored when its paragraph moves, and comes back when its words change. */
private fun key(i: RustDoc.GrammarIssue) = i.rule + "\n" + i.before + "\n" + i.fault + "\n" + i.after

/**
 * Grammar and typing problems in the document (Rust core). Each shows the words around it: a tap on a suggestion puts it in the text,
 * Ignore takes it off the list, and a tap on the row goes to its paragraph. [ignored] is kept by the screen.
 */
@Composable
fun GrammarDialog(m: DocModel, ignored: MutableSet<String>, onChange: () -> Unit, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    val language = LocalConfiguration.current.locales[0].toLanguageTag()
    var found by remember(m) { mutableStateOf<List<RustDoc.GrammarIssue>?>(null) }
    var round by remember { mutableIntStateOf(0) }
    // Checked away from the main thread: a long document froze the screen (and could show "App not responding"). After a change the
    // list stays until the new one is ready.
    LaunchedEffect(m, round) {
        val text = RustDoc.CheckText(m)
        found = withContext(Dispatchers.Default) { RustDoc.grammar(text, language) }.filter { key(it) !in ignored }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.grammar)) },
        text = {
            val now = found
            when {
                now == null -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { LoadingIndicator(); Text(stringResource(R.string.checking_spelling)) }
                now.isEmpty() -> Text(stringResource(R.string.grammar_ok))
                else -> Column {
                    Text(androidx.compose.ui.res.pluralStringResource(R.plurals.grammar_found, now.size, now.size), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.labelLarge)
                    LazyColumn(Modifier.heightIn(max = 440.dp)) {
                        items(now) { issue ->
                            GrammarRow(issue, onFix = { k ->
                                // The other problems of this paragraph wait for the new check: their places can have moved.
                                if (m.fix(issue, k)) { found = now - issue; onChange() }
                                round++
                            }, onIgnore = { ignored += key(issue); found = now.filter { key(it) !in ignored } }, onJump = { onJump(issue.para) })
                        }
                    }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

@Composable
private fun GrammarRow(issue: RustDoc.GrammarIssue, onFix: (Int) -> Unit, onIgnore: () -> Unit, onJump: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider()
        Column(Modifier.fillMaxWidth().clickable(onClick = onJump).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val mark = SpanStyle(color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            // Spaces alone cannot be seen: they show as open boxes.
            Text(buildAnnotatedString { append(issue.before); withStyle(mark) { append(issue.fault.ifBlank { "␣".repeat(issue.fault.length) }) }; append(issue.after) },
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(issue.message, style = MaterialTheme.typography.bodySmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            issue.labels.forEachIndexed { k, s -> AssistChip(onClick = { onFix(k) }, label = { Text(s) }) }
            ExTextButton(onClick = onIgnore) { Text(stringResource(R.string.ignore)) }
        }
    }
}

/** Offline thesaurus for [word]; a tap on a synonym replaces the word. */
@Composable
fun ThesaurusDialog(word: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(word) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.thesaurus)) },
        text = { ThesaurusContent(query, { query = it }, onPick) },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** The word to look up, and under it the words for each of its meanings. */
@Composable
fun ThesaurusContent(query: String, onQuery: (String) -> Unit, onPick: (String) -> Unit) {
    val senses = remember(query) { RustDoc.thesaurus(query.trim()) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(query, onQuery, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.thesaurus_word)) })
        if (query.isNotBlank() && senses.isEmpty()) Text(stringResource(R.string.thesaurus_none, query.trim()))
        Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            senses.forEach { s ->
                Column {
                    val kind = stringResource(when (s.kind) {
                        RustDoc.WordKind.NOUN -> R.string.word_noun; RustDoc.WordKind.VERB -> R.string.word_verb
                        RustDoc.WordKind.ADJECTIVE -> R.string.word_adjective; RustDoc.WordKind.ADVERB -> R.string.word_adverb })
                    Text(kind, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    if (s.meaning.isNotBlank()) Text(s.meaning, style = MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { s.words.forEach { w -> AssistChip(onClick = { onPick(w) }, label = { Text(w) }) } }
                }
            }
        }
    }
}
