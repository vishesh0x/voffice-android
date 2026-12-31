package `in`.visheshraghuvanshi.voffice.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.office.DeckDoc
import `in`.visheshraghuvanshi.voffice.office.SHit
import `in`.visheshraghuvanshi.voffice.office.Sheet
import `in`.visheshraghuvanshi.voffice.office.findCells
import `in`.visheshraghuvanshi.voffice.office.nextHit
import `in`.visheshraghuvanshi.voffice.office.replaceCells
import `in`.visheshraghuvanshi.voffice.office.stepCell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** What the find bar looks for, and how. */
internal class FindState {
    var find by mutableStateOf("")
    var replace by mutableStateOf("")
    var matchCase by mutableStateOf(false)
    var whole by mutableStateOf(false)
    var showReplace by mutableStateOf(false)
}

/**
 * The find bar as every editor shows it, under the top bar: [at] is the match that is selected (-1 for none) of [count]. The file stays in
 * view below it. Back and Esc close it. [onQuery] runs when the text or an option changes.
 */
@Composable
internal fun FindBarView(q: FindState, at: Int, count: Int, more: Boolean, onQuery: () -> Unit, onStep: (Int) -> Unit, onReplace: () -> Unit, onReplaceAll: () -> Unit,
                         onClose: () -> Unit, modifier: Modifier = Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { quietly { focus.requestFocus() } }
    BackHandler(onBack = onClose)
    val any = count > 0
    val options: @Composable () -> Unit = {
        FilterChip(q.matchCase, { q.matchCase = !q.matchCase; onQuery() }, label = { Text(stringResource(R.string.match_case)) })
        FilterChip(q.whole, { q.whole = !q.whole; onQuery() }, label = { Text(stringResource(R.string.whole_words)) })
        FilterChip(q.showReplace, { q.showReplace = !q.showReplace }, label = { Text(stringResource(R.string.replace)) })
    }
    // A low window (a phone on its side) has the options beside the text, so the file keeps its room.
    val oneRow = LocalWin.current.shortH && !LocalWin.current.compact
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth().onPreviewKeyEvent { e ->
        (e.key == Key.Escape).also { if (it && e.type == KeyEventType.KeyDown) onClose() }
    }) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(q.find, { q.find = it; onQuery() }, Modifier.weight(1f).focusRequester(focus), singleLine = true, label = { Text(stringResource(R.string.find)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onStep(1) }),
                    supportingText = { if (q.find.isNotEmpty()) Text(if (!any) stringResource(R.string.no_matches) else if (at >= 0) stringResource(R.string.n_of_m_matches, at + 1, count) else if (more) stringResource(R.string.matches_many, FIND_LIMIT) else pluralStringResource(R.plurals.matches, count, count)) })
                if (oneRow) options()
                ExIconButton(onClick = { onStep(-1) }, enabled = any) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.previous_match)) }
                ExIconButton(onClick = { onStep(1) }, enabled = any) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.next_match)) }
                ExIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
            if (!oneRow) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { options() }
            if (q.showReplace) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(q.replace, { q.replace = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.replace_with)) })
                ExTextButton(enabled = any, onClick = onReplace) { Text(stringResource(R.string.replace)) }
                ExTextButton(enabled = any, onClick = onReplaceAll) { Text(stringResource(R.string.replace_all)) }
            }
        }
    }
}

/** Find and replace in the sheet [sh]. The match is the selected cell, so the arrows go on from any cell that is tapped. */
@Composable
internal fun SheetFindBar(st: SheetState, sh: Sheet, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val q = remember { FindState() }
    var hits by remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    var more by remember { mutableStateOf(false) }
    // Found again after each change of the cells, off the main thread, and after a short pause in a large sheet (each shown value can need
    // a formula worked out).
    LaunchedEffect(q.find, q.matchCase, q.whole, sh) {
        if (q.find.isEmpty()) { hits = emptyList(); more = false; return@LaunchedEffect }
        snapshotFlow { sh.cells.toMap() }.collectLatest { cells ->
            if (cells.size > 20_000) delay(250)
            val found = withContext(Dispatchers.Default) { findCells(sh, q.find, FIND_LIMIT + 1, q.matchCase, q.whole) }
            more = found.size > FIND_LIMIT; hits = if (more) found.subList(0, FIND_LIMIT) else found
        }
    }
    /** Goes to a match; false when the text that is being typed in a cell is refused. */
    fun select(to: Pair<Int, Int>?): Boolean {
        if (st.editing) st.commit(false)
        if (st.editing || to == null) return false
        st.selR = to.first; st.selC = to.second; st.ancR = -1; st.ancC = -1
        return true
    }
    val at = remember(hits, st.selR, st.selC) { hits.indexOf(st.selR to st.selC) }
    // The grid takes typed letters and arrows for itself, but not while the bar has them.
    DisposableEffect(Unit) { onDispose { st.finding = false } }
    FindBarView(q, at, hits.size, more, onQuery = {}, onStep = { select(stepCell(hits, st.selR, st.selC, it)) }, onReplace = {
        val to = stepCell(hits, st.selR, st.selC, 0)
        if (select(to) && to != null && !st.blockedEdit(to.first, to.second)) {
            st.push(); if (replaceCells(sh, q.find, q.replace, q.matchCase, q.whole, only = to) > 0) st.dirty = true
            select(stepCell(hits, to.first, to.second, 1))
        }
    }, onReplaceAll = {
        if (!st.blocked()) {
            st.push(); val n = replaceCells(sh, q.find, q.replace, q.matchCase, q.whole); if (n > 0) st.dirty = true
            st.toast(ctx.getString(R.string.replaced_n, n))
        }
    }, onClose = onClose, modifier = Modifier.onFocusChanged { st.finding = it.hasFocus })
}

/**
 * Find and replace in the slides of [d]. [found] is the match that the slide shows with a mark, and [onFound] goes to another one. The
 * arrows go on from the slide that is open ([slide]). [edit] makes a change with its undo step.
 */
@Composable
internal fun DeckFindBar(d: DeckDoc, slide: Int, found: SHit?, onFound: (SHit?) -> Unit, edit: ((DeckDoc) -> Unit) -> Unit, say: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val q = remember { FindState() }
    var hits by remember { mutableStateOf(emptyList<SHit>()) }
    var more by remember { mutableStateOf(false) }
    fun look() {
        val l = d.find(q.find, q.matchCase, q.whole, FIND_LIMIT + 1)
        more = l.size > FIND_LIMIT; hits = if (more) l.subList(0, FIND_LIMIT) else l
    }
    // The slides are already read for the screen, so this is quick. It looks again after each change, also one on the slide itself.
    LaunchedEffect(q.find, q.matchCase, q.whole, d, d.version) { look() }
    DisposableEffect(Unit) { onDispose { onFound(null) } }
    FindBarView(q, found?.let { hits.indexOf(it) } ?: -1, hits.size, more, onQuery = { onFound(null) }, onStep = { onFound(nextHit(hits, slide, found, it)) }, onReplace = {
        nextHit(hits, slide, found, 0)?.let { h ->
            edit { it.replace(listOf(h), q.replace) }
            look()   // the next match after the new words
            onFound(nextHit(hits, h.slide, SHit(h.slide, h.shape, h.from + q.replace.length, 0), 0))
        }
    }, onReplaceAll = {
        var n = 0; edit { n = it.replaceAll(q.find, q.replace, q.matchCase, q.whole) }
        onFound(null); say(ctx.getString(R.string.replaced_n, n))
    }, onClose = onClose)
}
