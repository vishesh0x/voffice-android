package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.AssistChip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import `in`.visheshraghuvanshi.voffice.office.PStyle
import `in`.visheshraghuvanshi.voffice.office.Para
import `in`.visheshraghuvanshi.voffice.office.Run
import `in`.visheshraghuvanshi.voffice.office.Runs
import `in`.visheshraghuvanshi.voffice.office.TextCase
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Html
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.layoutPages
import `in`.visheshraghuvanshi.voffice.office.Odf
import `in`.visheshraghuvanshi.voffice.office.Rtf
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import java.io.OutputStream
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Word's find bar: the matches are counted as you type, the arrows step through them (each one selected and scrolled to), and the
 * replace row replaces the current match or all of them. Match case and whole words narrow the search.
 */
@Composable
fun FindBar(m: DocModel, onJump: (para: Int, start: Int, end: Int) -> Unit, onChanged: () -> Unit, onClose: () -> Unit, edits: Int = 0) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var find by remember { mutableStateOf("") }
    var rep by remember { mutableStateOf("") }
    var matchCase by remember { mutableStateOf(false) }
    var whole by remember { mutableStateOf(false) }
    var showReplace by remember { mutableStateOf(false) }
    var at by remember { mutableIntStateOf(-1) }
    var ver by remember { mutableIntStateOf(0) }
    // Matches are found off the main thread (a short pause first in a long document, so each key does not search it all), and at most
    // [FIND_LIMIT] are kept: one letter can match millions of times in a large file.
    var hits by remember { mutableStateOf<List<Triple<Int, Int, Int>>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    LaunchedEffect(find, matchCase, whole, ver, edits, m) {
        if (find.isEmpty()) { hits = emptyList(); more = false; return@LaunchedEffect }
        if (m.paras.size > 2_000) kotlinx.coroutines.delay(250)
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { m.matches(find, matchCase, whole, FIND_LIMIT + 1) }
        more = found.size > FIND_LIMIT; hits = if (more) found.subList(0, FIND_LIMIT) else found
    }
    fun go(i: Int) { if (hits.isEmpty()) return; at = ((i % hits.size) + hits.size) % hits.size; val (p, s, e) = hits[at]; onJump(p, s, e) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(find, { find = it; at = -1 }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.find)) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go(at + 1) }),
                    supportingText = { if (find.isNotEmpty()) Text(if (hits.isEmpty()) stringResource(R.string.no_matches) else if (at >= 0) stringResource(R.string.n_of_m_matches, at + 1, hits.size) else if (more) stringResource(R.string.matches_many, FIND_LIMIT) else pluralStringResource(R.plurals.matches, hits.size, hits.size)) })
                ExIconButton(onClick = { go(at - 1) }, enabled = hits.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.previous_match)) }
                ExIconButton(onClick = { go(at + 1) }, enabled = hits.isNotEmpty()) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.next_match)) }
                ExIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(matchCase, { matchCase = !matchCase; at = -1 }, label = { Text(stringResource(R.string.match_case)) })
                FilterChip(whole, { whole = !whole; at = -1 }, label = { Text(stringResource(R.string.whole_words)) })
                FilterChip(showReplace, { showReplace = !showReplace }, label = { Text(stringResource(R.string.replace)) })
            }
            if (showReplace) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(rep, { rep = it }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.replace_with)) })
                ExTextButton(enabled = hits.isNotEmpty(), onClick = {
                    val i = at.coerceAtLeast(0); val (p, s, e) = hits[i]
                    m.replaceAt(p, s, e, rep); onChanged(); ver++
                    // Stay on the next match after the replaced one.
                    val again = m.matches(find, matchCase, whole, FIND_LIMIT); val next = again.indexOfFirst { (pp, ss, _) -> pp > p || (pp == p && ss >= s + rep.length) }
                    if (next >= 0) { at = next; val (np, ns, ne) = again[next]; onJump(np, ns, ne) } else at = -1
                }) { Text(stringResource(R.string.replace)) }
                ExTextButton(enabled = hits.isNotEmpty(), onClick = { val n = m.replaceAll(find, rep, matchCase, whole); onChanged(); ver++; at = -1
                    android.widget.Toast.makeText(ctx, ctx.getString(R.string.replaced_n, n), android.widget.Toast.LENGTH_SHORT).show() }) { Text(stringResource(R.string.replace_all)) }   // it gave no count and no sign
            }
        }
    }
}

/** Characters people reach for most (punctuation, currency, maths, arrows, Greek, marks). */
private val Symbols = ("© ® ™ § ¶ † ‡ • · … – — ‘ ’ “ ” « » ¡ ¿ € £ ¥ ¢ ₹ ₩ ₽ ₺ ± × ÷ ≠ ≈ ≤ ≥ ∞ √ ∑ ∏ ∫ ∂ ∆ ∇ ∈ ∉ ∩ ∪ ⊂ ⊃ ∧ ∨ ¬ ∀ ∃ ° ′ ″ ‰ ½ ⅓ ¼ ¾ ¹ ² ³ " +
    "← → ↑ ↓ ↔ ⇐ ⇒ ⇔ ✓ ✗ ★ ☆ ♥ ♦ ♣ ♠ ☐ ☑ ■ □ ● ○ ▲ △ ▶ ◀ α β γ δ ε θ λ μ π σ τ φ ω Δ Σ Ω µ ¤ ¦ ¨ ß æ ø å ç ñ").split(' ')

@Composable
fun SymbolDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.symbol)) },
        text = {
            LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.heightIn(max = 360.dp)) {
                items(Symbols) { c ->
                    Surface(onClick = { onPick(c) }, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(2.dp).size(44.dp)) {
                        Box(contentAlignment = Alignment.Center) { Text(c, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center) }
                    }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** Today's date and the time in the formats Word offers (in the device's language). */
@Composable
fun DateTimeDialog(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val now = remember { Date() }
    val loc = androidx.compose.ui.platform.LocalLocale.current.platformLocale
    val choices = remember(loc) {
        listOf(DateFormat.getDateInstance(DateFormat.FULL, loc), DateFormat.getDateInstance(DateFormat.LONG, loc), DateFormat.getDateInstance(DateFormat.MEDIUM, loc),
            DateFormat.getDateInstance(DateFormat.SHORT, loc), SimpleDateFormat("yyyy-MM-dd", Locale.ROOT), DateFormat.getTimeInstance(DateFormat.SHORT, loc),
            DateFormat.getDateTimeInstance(DateFormat.LONG, DateFormat.SHORT, loc)).map { it.format(now) }.distinct()
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.date_and_time)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { choices.forEach { c -> Surface(onClick = { onPick(c) }, color = Color.Transparent) { ListItem(colors = dialogRow()) { Text(c) } } } } },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Format painter: the first tap copies the format where the cursor is (character format, and the paragraph's style, alignment,
 * spacing and indent); the next tap paints it on the selection, or on the whole paragraph when nothing is selected.
 */
object FormatPainter {
    private class Copied(val run: Run, val style: PStyle, val styleId: String?, val align: Int, val before: Float?, val after: Float?, val line: Float?, val indent: Float)
    private var copied by mutableStateOf<Copied?>(null)
    val armed: Boolean get() = copied != null
    fun copy(p: Para) { copied = Copied(p.formatHere(), p.style, p.styleId, p.align, p.before, p.after, p.line, p.indent) }
    fun cancel() { copied = null }
    fun paint(p: Para) {
        val c = copied ?: return
        val fmt: (Run) -> Run = { r -> c.run.copy(text = r.text, link = r.link) }
        val a = minOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length); val b = maxOf(p.sel.start, p.sel.end).coerceIn(0, p.text.length)
        if (a != b) p.runs = Runs.apply(p.runs, a, b, fmt)
        else {
            p.style = c.style; p.styleId = c.styleId; p.align = c.align; p.before = c.before; p.after = c.after; p.line = c.line; p.indent = c.indent
            p.runs = Runs.apply(p.runs, 0, p.text.length, fmt)
        }
        copied = null
    }
}

@Composable
fun ChangeCaseItems(onPick: (TextCase) -> Unit) {
    val labels = listOf(R.string.case_sentence, R.string.case_lower, R.string.case_upper, R.string.case_title, R.string.case_toggle)
    TextCase.entries.forEachIndexed { i, c ->
        androidx.compose.material3.DropdownMenuItem(text = { Text(stringResource(labels[i])) }, onClick = { onPick(c) })
    }
}

/** The formats a document can be saved as (a copy: the open file keeps its own format). */
enum class CopyFormat(val ext: String, val mime: String, val label: Int, val write: (DocModel, String, OutputStream) -> Unit) {
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", R.string.fmt_docx, { m, _, o -> Docx.write(m, o) }),
    ODT("odt", "application/vnd.oasis.opendocument.text", R.string.fmt_odt, { m, _, o -> Odf.writeOdt(m, o) }),
    RTF("rtf", "application/rtf", R.string.fmt_rtf, { m, _, o -> o.write(RustDoc.writeRtf(m)) }),
    PDF("pdf", "application/pdf", R.string.fmt_pdf, { m, _, o -> Docx.exportPdf(m, o) }),
    HTML("html", "text/html", R.string.fmt_html, { m, t, o -> o.write(Html.write(m.accepted(), t).toByteArray()) }),
    EPUB("epub", "application/epub+zip", R.string.fmt_epub, { m, t, o -> o.write(RustDoc.toEpub(m, t.ifBlank { "Document" },
        modifiedUtc = java.time.Instant.now().toString().substringBefore('.') + "Z")) }),
    PNG("png", "image/png", R.string.fmt_png, { m, _, o -> writeFirstPagePng(m, o) }),
    MD("md", "text/markdown", R.string.fmt_md, { m, _, o -> o.write(Docx.toMarkdown(m.accepted()).toByteArray()) }),
    TXT("txt", "text/plain", R.string.fmt_txt, { m, _, o -> o.write(Docx.toPlain(m.accepted()).toByteArray()) }),
}

/** CreateDocument whose file type is chosen at launch: input is (mime type, suggested file name). */
object CreateTypedDocument : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>) =
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(input.first).putExtra(Intent.EXTRA_TITLE, input.second)
    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
}

/** List rows inside a dialog show the dialog's own colour (their default is the page colour: a black block in dark mode). */
@Composable
private fun dialogRow() = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
fun SaveAsDialog(onPick: (CopyFormat) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.save_a_copy_as)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { CopyFormat.entries.forEach { f ->
            Surface(onClick = { onPick(f) }, color = Color.Transparent) { ListItem(colors = dialogRow(), supportingContent = { Text(".${f.ext}") }) { Text(stringResource(f.label)) } }
        } } },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Read aloud with the device's text-to-speech voice, paragraph by paragraph from where the cursor is. [at] is the paragraph
 * being read (the editor scrolls to it); pausing stops the voice and remembers the paragraph, so resuming starts it again.
 */
class ReadAloud(ctx: Context) {
    var at by mutableIntStateOf(-1); private set
    var playing by mutableStateOf(false); private set
    var unavailable by mutableStateOf(false); private set
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var ready = false
    private var queued: List<Pair<Int, String>> = emptyList()
    private var onDone: () -> Unit = {}
    private val tts: android.speech.tts.TextToSpeech = android.speech.tts.TextToSpeech(ctx.applicationContext) { status ->
        main.post {
            if (status == android.speech.tts.TextToSpeech.SUCCESS) { ready = true; if (playing) speakFrom(at.coerceAtLeast(0)) }
            else { unavailable = true; playing = false }
        }
    }.also { t ->
        t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String) { val i = id.substringBefore('.').toIntOrNull() ?: return; main.post { if (playing) at = i } }
            override fun onDone(id: String) { if (id == "end") main.post { playing = false; at = -1; onDone() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String) { main.post { playing = false } }
        })
    }

    /** Paragraphs as (index, text); chunks longer than the engine's limit are split at sentence ends. */
    fun start(paras: List<Pair<Int, String>>, from: Int, done: () -> Unit) {
        queued = paras; onDone = done; at = from; playing = true; if (ready) speakFrom(from)
    }
    private fun speakFrom(from: Int) {
        tts.stop()
        val max = (android.speech.tts.TextToSpeech.getMaxSpeechInputLength() - 1).coerceAtLeast(200)
        var first = true
        for ((i, t) in queued) {
            if (i < from || t.isBlank()) continue
            chunks(t, max).forEachIndexed { k, c ->
                tts.speak(c, if (first) android.speech.tts.TextToSpeech.QUEUE_FLUSH else android.speech.tts.TextToSpeech.QUEUE_ADD, null, "$i.$k"); first = false
            }
        }
        tts.playSilentUtterance(1, if (first) android.speech.tts.TextToSpeech.QUEUE_FLUSH else android.speech.tts.TextToSpeech.QUEUE_ADD, "end")
    }
    fun pause() { playing = false; tts.stop() }
    fun resume() { if (at < 0) return; playing = true; if (ready) speakFrom(at) }
    fun stop() { playing = false; at = -1; tts.stop() }
    fun shutdown() { tts.stop(); tts.shutdown() }

    companion object {
        fun chunks(t: String, max: Int): List<String> {
            if (t.length <= max) return listOf(t)
            val out = ArrayList<String>(); var s = 0
            while (s < t.length) {
                var e = (s + max).coerceAtMost(t.length)
                if (e < t.length) { val cut = t.lastIndexOfAny(charArrayOf('.', '!', '?', '।', '\n'), e - 1); if (cut > s) e = cut + 1 else t.lastIndexOf(' ', e - 1).let { if (it > s) e = it + 1 } }
                out += t.substring(s, e); s = e
            }
            return out
        }
    }
}

@Composable
fun ReadAloudBar(r: ReadAloud, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(androidx.compose.material.icons.Icons.Rounded.RecordVoiceOver, null, Modifier.padding(end = 8.dp))
            Text(stringResource(if (r.unavailable) R.string.tts_unavailable else R.string.reading_aloud), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            if (!r.unavailable) ExIconButton(onClick = { if (r.playing) r.pause() else r.resume() }) {
                Icon(if (r.playing) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow, stringResource(if (r.playing) R.string.pause else R.string.resume))
            }
            ExIconButton(onClick = { r.stop(); onClose() }) { Icon(Icons.Rounded.Close, stringResource(R.string.stop_reading)) }
        }
    }
}

/** Watermark text drawn over the editor's page, the way it prints: large, faint, corner to corner. */
@Composable
fun WatermarkOverlay(text: String, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val angle = -Math.toDegrees(kotlin.math.atan2(maxHeight.value.coerceAtMost(maxWidth.value * 1.41f).toDouble(), maxWidth.value.toDouble())).toFloat()
        Text(text, Modifier.graphicsLayer { rotationZ = angle }.semantics { hideFromAccessibility() }, maxLines = 1, softWrap = false,
            color = androidx.compose.ui.graphics.Color(0x2A888888), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            fontSize = (maxWidth.value * 1.3f / text.length.coerceAtLeast(4)).coerceIn(28f, 140f).sp)
    }
}

/** Word's text watermark: a preset (DRAFT, CONFIDENTIAL…) or custom text; "No watermark" removes it. */
@Composable
fun WatermarkDialog(current: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(current) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.watermark)) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // "No watermark" is one of the choices; the buttons are Cancel and OK (the dismiss slot used to remove it).
                FilterChip(selected = t.isBlank(), onClick = { t = "" }, label = { Text(stringResource(R.string.no_watermark)) })
                listOf(R.string.wm_draft, R.string.wm_confidential, R.string.wm_sample, R.string.wm_do_not_copy, R.string.wm_urgent).forEach { id ->
                    val v = stringResource(id); FilterChip(selected = t == v, onClick = { t = v }, label = { Text(v) })
                }
            }
            OutlinedTextField(t, { t = it.replace("\n", " ").take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.watermark_text)) })
        } },
        confirmButton = { ExTextButton(onClick = { onDone(t.trim()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** The most matches that find keeps and counts. */
const val FIND_LIMIT = 10_000

/** Grammar and typing problems in the document (Rust core), each tappable to jump to its paragraph. */
@Composable
fun GrammarDialog(m: DocModel, onJump: (Int) -> Unit, onDismiss: () -> Unit) {
    // Checked away from the main thread: a long document froze the screen (and could show "App not responding").
    val texts = remember(m) { m.paras.mapIndexedNotNull { i, p -> if (p.isBlock) null else i to p.text } }
    val result by androidx.compose.runtime.produceState<List<Pair<Int, RustDoc.GrammarIssue>>?>(null, texts) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { texts.flatMap { (i, t) -> RustDoc.grammar(t).map { i to it } } }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.grammar)) },
        text = {
            val found = result
            if (found == null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.CircularProgressIndicator(); Text(stringResource(R.string.checking_spelling)) }
            else if (found.isEmpty()) Text(stringResource(R.string.grammar_ok))
            else Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.grammar_found, found.size), style = MaterialTheme.typography.bodySmall)
                found.forEach { (i, issue) ->
                    val p = m.paras[i]
                    val snippet = p.text.substring(issue.start.coerceIn(0, p.text.length), issue.end.coerceIn(0, p.text.length))
                    ListItem(colors = dialogRow(),
                        supportingContent = { Text(listOf(snippet, issue.suggestions.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" → ")) },
                        modifier = Modifier.clickable { onJump(i) }) { Text(issue.message) }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** Offline thesaurus for [word]; tapping a synonym replaces the word. */
@Composable
fun ThesaurusDialog(word: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(word) }
    val synonyms = remember(query) { RustDoc.synonyms(query.trim()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.thesaurus)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.thesaurus_word)) })
                if (synonyms.isEmpty()) Text(stringResource(R.string.thesaurus_none, query.trim()))
                else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    synonyms.forEach { s -> AssistChip(onClick = { onPick(s) }, label = { Text(s) }) }
                }
            }
        },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** The first page as a PNG at twice page size (144 dpi), drawn by the same layout as PDF export. */
private fun writeFirstPagePng(m: DocModel, o: OutputStream) {
    val pg = m.looks.page.sane()
    val w = (pg.wPt * 2).toInt().coerceAtLeast(1); val h = (pg.hPt * 2).toInt().coerceAtLeast(1)
    val out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        .apply { eraseColor(android.graphics.Color.WHITE) }
    val spare = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
    var first = true
    Docx.layoutPages(m, begin = {
        if (first) { first = false; android.graphics.Canvas(out).also { c -> c.scale(2f, 2f) } }
        else android.graphics.Canvas(spare)
    }, end = {})
    out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o)
}

/** A one-field name dialog (a bookmark, a custom style). */
@Composable
fun NameDialog(title: Int, label: Int, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(title)) },
        text = { OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(label)) }) },
        confirmButton = { ExTextButton(enabled = name.isNotBlank(), onClick = { onDone(name.trim()) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** The document's bookmarks: tap one to jump to it, the bin removes it. */
@Composable
fun BookmarksDialog(m: DocModel, onGo: (Int) -> Unit, onChanged: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.bookmarks_list)) },
        text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            if (m.bookmarks.isEmpty()) Text(stringResource(R.string.no_bookmarks_yet), style = MaterialTheme.typography.bodyMedium)
            m.bookmarks.toList().forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { val i = m.bookmarkAt(b.name); if (i >= 0) onGo(i) }, modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small, color = Color.Transparent) {
                        ListItem(colors = dialogRow(), supportingContent = { b.para?.text?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = 1) } }) { Text(b.name) }
                    }
                    ExIconButton(onClick = { m.bookmarks.remove(b); onChanged() }) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Delete, stringResource(R.string.delete_bookmark, b.name)) }
                }
            }
        } },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } })
}

/** Insert a caption ("Figure 3: …") after the current paragraph; the model numbers it and anchors it for cross-references. */
@Composable
fun CaptionDialog(onInsert: (kind: String, text: String) -> Unit, onDismiss: () -> Unit) {
    var kind by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    // The label written into the document is the one the user picked, in their language ("चित्र 1", not "Figure 1").
    val kinds = listOf(stringResource(R.string.caption_kind_figure), stringResource(R.string.caption_kind_table), stringResource(R.string.caption_kind_equation))
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.insert_caption)) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectedChoice(kinds, kind, { kind = it })
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.caption_text)) })
        } },
        confirmButton = { ExTextButton(onClick = { onInsert(kinds[kind], text.trim()) }) { Text(stringResource(R.string.insert)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Pick a bookmark / caption to cross-refer to; the caller inserts its label as a "#name" link. */
@Composable
fun CrossRefDialog(m: DocModel, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.insert_cross_reference)) },
        text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.cross_reference_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
            if (m.bookmarks.isEmpty()) Text(stringResource(R.string.no_bookmarks_yet), style = MaterialTheme.typography.bodyMedium)
            m.bookmarks.toList().forEach { b ->
                Surface(onClick = { onPick(b.name) }, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth(), color = Color.Transparent) {
                    ListItem(colors = dialogRow(), supportingContent = { Text(b.name) }) { Text(m.crossRefText(b.name)) }
                }
            }
        } },
        confirmButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Equation editor: LaTeX in, a live Unicode preview from the Rust core, symbol chips append common snippets.
 * Inserting puts the preview text in as a centred paragraph (the LaTeX itself is not kept in the document).
 */
@Composable
fun EquationDialog(onInsert: (String) -> Unit, onDismiss: () -> Unit) {
    var latex by remember { mutableStateOf("") }
    val preview = remember(latex) { if (latex.isBlank()) "" else runCatching { RustDoc.equationText(latex) }.getOrDefault("") }
    val chips = listOf(
        "a/b" to "\\frac{a}{b}", "√" to "\\sqrt{x}", "x²" to "x^{2}", "xₙ" to "x_{n}",
        "∑" to "\\sum_{i=1}^{n}", "∫" to "\\int_{a}^{b}", "∏" to "\\prod_{i=1}^{n}", "lim" to "\\lim_{x \\to 0}",
        "α" to "\\alpha", "β" to "\\beta", "π" to "\\pi", "θ" to "\\theta", "λ" to "\\lambda", "∞" to "\\infty",
        "≤" to "\\leq", "≥" to "\\geq", "≠" to "\\neq", "≈" to "\\approx", "±" to "\\pm", "×" to "\\times",
        "→" to "\\to", "( )" to "\\left( \\right)")
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.insert_equation)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(latex, { latex = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.equation_latex)) },
                placeholder = { Text(stringResource(R.string.equation_hint)) })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { (label, snippet) ->
                    AssistChip(onClick = { latex = (latex.trimEnd() + " " + snippet).trim() }, label = { Text(label) })
                }
            }
            Text(stringResource(R.string.equation_preview), style = MaterialTheme.typography.labelLarge)
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Text(preview, Modifier.padding(16.dp).fillMaxWidth(), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge)
            }
        } },
        confirmButton = { ExTextButton(enabled = preview.isNotBlank(), onClick = { onInsert(preview) }) { Text(stringResource(R.string.insert)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/** Insert a text box / shape: its kind, its text and an optional fill. */
@Composable
fun TextBoxDialog(onInsert: (shape: Int, text: String, fill: Int) -> Unit, onDismiss: () -> Unit) {
    var shape by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var fill by remember { mutableIntStateOf(0) }
    val fills = listOf(0, 0xFFDDEBF7.toInt(), 0xFFFFF2CC.toInt(), 0xFFE2EFDA.toInt(), 0xFFFCE4EC.toInt(), 0xFFE4DFEC.toInt())
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.insert_text_box)) },
        text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ConnectedChoice(listOf(stringResource(R.string.shape_rectangle), stringResource(R.string.shape_rounded),
                stringResource(R.string.shape_oval), stringResource(R.string.shape_line)), shape, { shape = it })
            if (shape != 3) OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.text_box_text)) })
            Text(stringResource(R.string.shape_fill), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fills.forEach { c ->
                    val swatchName = if (c == 0) stringResource(R.string.no_fill) else colourName(c)   // spoken by TalkBack
                    Surface(onClick = { fill = c }, shape = MaterialTheme.shapes.small,
                        color = if (c == 0) androidx.compose.ui.graphics.Color.White else androidx.compose.ui.graphics.Color(c),   // none: the page shows
                        modifier = Modifier.minimumInteractiveComponentSize().size(36.dp).semantics { contentDescription = swatchName; this.selected = fill == c }) {
                        Box(Modifier.fillMaxSize().pickRing(fill == c, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                            if (c == 0) Box(Modifier.size(18.dp, 2.dp).background(Color(0xFFD93025))) } }
                }
            }
        } },
        confirmButton = { ExTextButton(onClick = { onInsert(shape, if (shape == 3) "" else text, fill) }) { Text(stringResource(R.string.insert)) } },
        dismissButton = { ExTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

/**
 * Page thumbnails: pages split at page breaks, or (with no breaks) chunked by an estimate of their lines.
 * Each thumbnail shows the page's first lines small; tapping one jumps to its first paragraph. An honest
 * approximation of the printed pagination, not a render of it.
 */
@Composable
fun PageThumbs(m: DocModel, paper: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, onGo: (Int) -> Unit) {
    val pages = remember(m, m.paras.size) {
        val starts = ArrayList<Int>()
        m.paras.forEachIndexed { i, p -> if (i == 0 || p.pageBreak) starts += i }
        if (starts.size > 1) starts
        else {
            // No page breaks: about 42 estimated lines to a page (70 characters a line, blocks count as ten).
            val out = ArrayList<Int>(); var lines = 0
            m.paras.forEachIndexed { i, p ->
                val n = if (p.isBlock) 10 else (p.text.length / 70 + 1)
                if (i == 0 || lines + n > 42) { out += i; lines = n } else lines += n
            }
            out.ifEmpty { listOf(0) }
        }
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(R.string.page_thumbnails), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 10.dp))
        LazyVerticalGrid(GridCells.Fixed(3), Modifier.heightIn(max = 520.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(pages.size) { k ->
                val start = pages[k]; val end = pages.getOrNull(k + 1) ?: m.paras.size
                // TalkBack reads one name per thumbnail ("Page 3"), not its tiny lines of text.
                val pageLabel = stringResource(R.string.page_n, k + 1)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(onClick = { onGo(start) }, color = paper, shape = MaterialTheme.shapes.extraSmall,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.707f).semantics { contentDescription = pageLabel }) {
                        Column(Modifier.padding(6.dp).clearAndSetSemantics { }) {
                            for (i in start until minOf(end, start + 14)) {
                                val p = m.paras[i]
                                val line = when {
                                    p.image != null -> "▦"; p.table != null -> "▤"; p.textBox != null -> p.textBox!!.text
                                    else -> p.text
                                }
                                if (line.isNotBlank()) Text(line, color = ink, fontSize = 6.sp, lineHeight = 7.sp,
                                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Text(pageLabel, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics { })
                }
            }
        }
    }
}
