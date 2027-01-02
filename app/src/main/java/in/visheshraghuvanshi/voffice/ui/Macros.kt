package `in`.visheshraghuvanshi.voffice.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import documents.core.*
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.MacroRules
import `in`.visheshraghuvanshi.voffice.ui.theme.Mono
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a button in a document does: it starts its macro, after a yes for the file. */
internal val LocalMacroPress = staticCompositionLocalOf<((MacroPress) -> Unit)?> { null }

/** What a macro left: why it stopped (null: it came to its end), and whether it asked to save the file. */
class MacroEnd(val failure: MacroFailure?, val save: Boolean)

/** A macro that works now. What it says comes on its own thread and goes over to the one of the screen. */
internal class MacroWork(val name: String) : MacroWindow {
    val run = MacroRun(this)
    private val main = Handler(Looper.getMainLooper())
    /** The message or the question that waits for an answer. */
    var asks by mutableStateOf<MacroTalk?>(null)
    /** How many messages it showed. */
    var shown = 0; private set
    /** It works for a while already, so the screen says so. */
    var slow by mutableStateOf(false)
    var stopped = false; private set
    var status by mutableStateOf("")
    val printed = ArrayDeque<String>()
    val dialogs = mutableStateListOf<MacroDialogState>()

    override fun say(talk: MacroTalk) { main.post { hear(talk) } }

    private fun hear(t: MacroTalk) {
        when (t) {
            is MacroTalk.Message, is MacroTalk.Ask -> { shown++; asks = t }
            is MacroTalk.Status -> status = t.text
            // Only the end of a very long output stays.
            is MacroTalk.Print -> { if (printed.size >= 200) printed.removeFirst(); printed += t.text }
            is MacroTalk.Open -> dialogs += MacroDialogState(t.id, t.dialog)
            is MacroTalk.Change -> dialogs.firstOrNull { it.id == t.id }?.change(t.change)
            is MacroTalk.Close -> dialogs.removeAll { it.id == t.id }
        }
    }
    fun answer(a: MacroAnswer) { asks = null; run.answer(a) }
    fun write(t: String?) { asks = null; run.write(t) }
    fun stop() { stopped = true; asks = null; run.stop() }
}

/** The macros of one open file: they are off until the person says yes. The engine and its limits are in the Rust core. */
@Stable
internal class MacroState(private val ctx: Context) {
    val policy: MacroPolicy get() = MacroRules.of(ctx)
    var project by mutableStateOf<MacroProject?>(null)
        private set
    var answered by mutableStateOf(MacroAnswered.NOTHING)
        private set
    /** The list of the macros shows, at a module and a line of it when a fault is there. */
    var open by mutableStateOf(false)
    var at by mutableStateOf<Pair<String, Int>?>(null)
    /** The macro that waits for the yes of the person. */
    var waits by mutableStateOf<MacroStart?>(null)
    var work by mutableStateOf<MacroWork?>(null)
    /** What the last macro left to say: the title, the text and the line of a fault. */
    var said by mutableStateOf<Triple<String, String, MacroFailure?>?>(null)

    /** Looks for macros in the bytes of the file. */
    suspend fun look(bytes: () -> ByteArray?) {
        val p = withContext(Dispatchers.IO) { runCatching { bytes()?.let { readMacros(it) } }.getOrNull() }
        project = p; refresh()
    }
    /** The person changed the macros: the next save puts them into the file. */
    var changed by mutableStateOf(false)
    /** The module whose text the person writes, and the line to begin at. */
    var edits by mutableStateOf<Pair<MacroModule, Int?>?>(null)
    /** Some macros are more than the empty modules that Office gives each file. */
    private val worth by derivedStateOf { project?.let { p -> p.locked() || p.modules().any { it.text.isNotBlank() } } == true }
    /** What the next save must put into the file: changed macros, or those of an old file that is saved under a new name. */
    fun toSave(copy: Boolean): MacroProject? = project?.takeIf { changed || copy && worth }
    fun change(new: MacroProject?) {
        val old = project
        if (new == null || old == null) return
        policy.changed(old, new); MacroRules.keep(ctx)
        project = new; changed = true; refresh()
    }
    /** [write] with the macros [p] in what it makes, for a new file [name]. */
    fun into(name: String, p: MacroProject?, first: () -> ByteArray?, write: (java.io.OutputStream) -> Unit): (java.io.OutputStream) -> Unit = if (p == null) write else { os ->
        val b = java.io.ByteArrayOutputStream().also(write).toByteArray()
        val r = saveMacros(name, first() ?: ByteArray(0), b, p)
        r.refusal?.let { throw java.io.IOException(why(it)) }
        os.write(r.bytes ?: b)
    }
    fun why(r: MacroRefusal): String = when (r) {
        MacroRefusal.Locked -> ctx.getString(R.string.macros_locked)
        is MacroRefusal.Letter -> ctx.getString(R.string.macro_letter, r.letter)
        MacroRefusal.Damaged -> ctx.getString(R.string.macros_damaged)
    }
    /** A draft that came back has the macros that the person changed in it. */
    suspend fun restore(f: java.io.File) {
        val p = withContext(Dispatchers.IO) { runCatching { readMacros(f.readBytes()) }.getOrNull() } ?: return
        project = p; changed = true; refresh()
    }
    fun refresh() { answered = project?.let { policy.answered(it) } ?: MacroAnswered.NOTHING }
    /** The file closed: a yes for this time ends, and a macro that still works stops. */
    fun closed() { work?.stop(); project?.let { policy.closed(it) } }
    fun allow(always: Boolean) { project?.let { policy.allow(it, always) }; if (always) MacroRules.keep(ctx); refresh() }

    /** A file without macros gets its first ones. */
    fun begin(empty: MacroProject) { project = empty }

    /** The macro of a button, or null after a message that says why there is none. */
    fun press(p: MacroPress, toast: (String) -> Unit): MacroStart? {
        when (val f = project?.find(p) ?: MacroFound.Elsewhere) {
            is MacroFound.Start -> return f.start
            is MacroFound.Unknown -> toast(ctx.getString(R.string.macro_no_name, f.name))
            MacroFound.Elsewhere -> toast(ctx.getString(R.string.macro_no_button))
            MacroFound.Nothing -> {}
        }
        return null
    }

    /** Starts a macro, after the question for the file when there was no yes yet. */
    fun start(s: MacroStart, scope: CoroutineScope, job: suspend (MacroRun, MacroProject, MacroPolicy, MacroStart) -> MacroEnd, toast: (String) -> Unit, save: () -> Unit) {
        val p = project ?: return
        if (work != null) return
        if (policy.answered(p) != MacroAnswered.ALLOWED) { waits = s; return }
        val w = MacroWork(s.name); work = w
        scope.launch {
            val slow = launch { delay(600); w.slow = true }
            val end = runCatching { job(w.run, p, policy, s) }
            slow.cancel()
            // What the macro said last is still on its way.
            kotlinx.coroutines.yield()
            work = null
            val f = end.getOrNull()?.failure
            when {
                end.isFailure -> said = Triple(ctx.getString(R.string.macro_stopped), ctx.getString(R.string.macro_fault), null)
                f != null && w.stopped -> toast(ctx.getString(R.string.macro_stopped))
                // A limit stopped it.
                f != null && f.number < 0 -> said = Triple(ctx.getString(R.string.macro_stopped), f.text, null)
                f != null -> {
                    val line = if (f.line > 0u) "\n\n" + ctx.getString(R.string.macro_module_line, f.module, p.shownLine(f.module, f.line).toInt()) else ""
                    said = Triple(ctx.getString(R.string.macro_stopped_error), f.text + line + "\n\n" + ctx.getString(R.string.macro_undo_hint), f.takeIf { it.line > 0u && !p.locked() })
                }
                w.printed.isNotEmpty() -> said = Triple(ctx.getString(R.string.macro_done), w.printed.joinToString("\n"), null)
                else -> toast(ctx.getString(R.string.macro_x_done, s.name))
            }
            if (end.getOrNull()?.save == true) save()
        }
    }
}

/** The macros of the file at [uri]: looked for when the document is open ([ready]), because then its password is known. */
@Composable
internal fun rememberMacros(uri: android.net.Uri?, ready: Boolean): MacroState {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st = remember(uri) { MacroState(ctx.applicationContext) }
    LaunchedEffect(st, ready) { if (ready && uri != null && st.project == null) st.look { `in`.visheshraghuvanshi.voffice.core.OfficePassword.plain(ctx, uri) } }
    DisposableEffect(st) { onDispose { st.closed() } }
    return st
}

/** The formulas of [wb] use the functions of the macros, after a yes for the file [name]. */
@Composable
internal fun MacroFormulas(st: MacroState, wb: `in`.visheshraghuvanshi.voffice.office.Workbook, name: String) {
    LaunchedEffect(wb, st.project, st.answered) {
        val p = st.project?.takeIf { st.answered == MacroAnswered.ALLOWED }
        wb.useFunctions(withContext(Dispatchers.Default) { p?.let { runCatching { macroFunctions(it, st.policy, name) }.getOrNull() } }, FormulaThread)
    }
}

/** Formulas that use macros calculate on one thread of their own. */
private object FormulaThread : `in`.visheshraghuvanshi.voffice.office.CalcAway {
    private val one by lazy { java.util.concurrent.Executors.newSingleThreadExecutor { Thread(it, "formulas").apply { isDaemon = true } } }
    override val onScreen get() = Looper.myLooper() == Looper.getMainLooper()
    override fun later(job: () -> Unit) = one.execute(job)
}

/** The line over the document that says that the macros are off. */
@Composable
internal fun MacroNote(st: MacroState, modifier: Modifier = Modifier) {
    if (st.answered != MacroAnswered.OFF) return
    Surface(modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Code, null, Modifier.size(20.dp))
            Text(stringResource(R.string.macros_off), Modifier.weight(1f).padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyMedium)
            ExTextButton(onClick = { st.at = null; st.open = true }) { Text(stringResource(R.string.macros_dots)) }
        }
    }
}

@Composable
private fun wantText(w: MacroWant) = stringResource(when (w) {
    MacroWant.START -> R.string.macro_want_start
    MacroWant.FILES -> R.string.macro_want_files
    MacroWant.PROGRAMS -> R.string.macro_want_programs
    MacroWant.SYSTEM -> R.string.macro_want_system
    MacroWant.NETWORK -> R.string.macro_want_network
    MacroWant.SETTINGS -> R.string.macro_want_settings
    MacroWant.KEYS -> R.string.macro_want_keys
    MacroWant.MACROS -> R.string.macro_want_macros
    MacroWant.HIDDEN -> R.string.macro_want_hidden
})

/** All that the macros of a file show: the list, the question for the file, messages, dialogs, and the way to stop a macro. */
@Composable
internal fun MacroLayer(st: MacroState, file: String, onChange: () -> Unit, start: (MacroStart) -> Unit) {
    fun change(new: MacroProject?) { if (new != null) { st.change(new); onChange() } }
    if (st.open) MacroList(st, file, ::change, start)
    st.edits?.let { (m, line) -> st.project?.let { p -> MacroEditor(p, m, line) { t -> st.edits = null; if (t != m.text.replace("\r\n", "\n")) change(p.change(m.library, m.name, t)) } } }
    st.waits?.let { s ->
        val p = st.project ?: return@let
        val wants = remember(p) { p.wants() }
        fun yes(always: Boolean) { st.waits = null; st.allow(always); start(s) }
        // Three answers under each other: they are long, and none of them stands out.
        AlertDialog(onDismissRequest = { st.waits = null }, title = { Text(stringResource(R.string.macro_allow_q, file)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.macro_allow_body))
                    if (wants.isNotEmpty()) {
                        Text(stringResource(R.string.macro_wants))
                        Column { wants.forEach { Text("• " + wantText(it)) } }
                        Text(stringResource(R.string.macro_wants_no))
                    }
                }
            },
            confirmButton = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                    ExTextButton(onClick = { st.waits = null }) { Text(stringResource(R.string.macro_keep_off)) }
                    ExTextButton(onClick = { yes(false) }) { Text(stringResource(R.string.macro_allow_once)) }
                    ExTextButton(onClick = { yes(true) }) { Text(stringResource(R.string.macro_allow_always)) }
                }
            })
    }
    st.work?.let { w ->
        w.dialogs.forEach { d -> key(d.id) { MacroDialogWindow(d, w, file) } }
        when (val t = w.asks) {
            is MacroTalk.Message -> MacroMessage(t, w, file)
            is MacroTalk.Ask -> MacroAsk(t, w, file)
            else -> if (w.slow && w.dialogs.isEmpty()) AlertDialog(onDismissRequest = {}, title = { Text(stringResource(R.string.macro_working, w.name)) },
                text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { LinearProgressIndicator(Modifier.fillMaxWidth()); if (w.status.isNotEmpty()) Text(w.status) } },
                confirmButton = { ExTextButton(onClick = { w.stop() }) { Icon(Icons.Rounded.Stop, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.macro_stop)) } })
        }
    }
    st.said?.let { (title, text, fault) ->
        AlertDialog(onDismissRequest = { st.said = null }, title = { Text(title) }, text = { SelectionContainer { Text(text, Modifier.verticalScroll(rememberScrollState())) } },
            confirmButton = { ExTextButton(onClick = { st.said = null }) { Text(stringResource(R.string.ok)) } },
            dismissButton = fault?.let { f -> { ExTextButton(onClick = { st.said = null; st.at = f.module to (st.project?.shownLine(f.module, f.line)?.toInt() ?: 1); st.open = true }) { Text(stringResource(R.string.macro_show_line)) } } })
    }
}

/** Says that the words come from the file, so that a macro cannot pretend to be Voffice. */
@Composable
internal fun FromMacro(file: String) =
    Text(stringResource(R.string.macro_from, file), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** After some messages the person can stop a macro that never ends to ask. */
@Composable
private fun WayOut(w: MacroWork) { if (w.shown > 3) ExTextButton(onClick = { w.stop() }) { Text(stringResource(R.string.macro_stop_it), color = MaterialTheme.colorScheme.error) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroMessage(t: MacroTalk.Message, w: MacroWork, file: String) {
    val l = when (t.buttons) {
        MacroButtons.OK -> listOf(MacroAnswer.OK)
        MacroButtons.OK_CANCEL -> listOf(MacroAnswer.OK, MacroAnswer.CANCEL)
        MacroButtons.ABORT_RETRY_IGNORE -> listOf(MacroAnswer.ABORT, MacroAnswer.RETRY, MacroAnswer.IGNORE)
        MacroButtons.YES_NO_CANCEL -> listOf(MacroAnswer.YES, MacroAnswer.NO, MacroAnswer.CANCEL)
        MacroButtons.YES_NO -> listOf(MacroAnswer.YES, MacroAnswer.NO)
        MacroButtons.RETRY_CANCEL -> listOf(MacroAnswer.RETRY, MacroAnswer.CANCEL)
    }
    // Back gives the answer that takes the least.
    val close = l.firstOrNull { it == MacroAnswer.CANCEL } ?: l.firstOrNull { it == MacroAnswer.NO || it == MacroAnswer.ABORT } ?: l[0]
    AlertDialog(onDismissRequest = { w.answer(close) },
        icon = if (t.sign == MacroSign.STOP || t.sign == MacroSign.WARNING) { { Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.error) } } else null,
        title = { Text(t.title.ifEmpty { file }) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(t.text); FromMacro(file) } },
        confirmButton = {
            FlowRow(horizontalArrangement = Arrangement.End) {
                WayOut(w)
                l.forEach { a -> ExTextButton(onClick = { w.answer(a) }) { Text(stringResource(when (a) {
                    MacroAnswer.OK -> R.string.ok; MacroAnswer.CANCEL -> R.string.cancel; MacroAnswer.ABORT -> R.string.macro_abort
                    MacroAnswer.RETRY -> R.string.macro_retry; MacroAnswer.IGNORE -> R.string.macro_ignore; MacroAnswer.YES -> R.string.macro_yes; MacroAnswer.NO -> R.string.macro_no
                })) } }
            }
        })
}

@Composable
private fun MacroAsk(t: MacroTalk.Ask, w: MacroWork, file: String) {
    var text by remember(t) { mutableStateOf(t.now) }
    AlertDialog(onDismissRequest = { w.write(null) }, title = { Text(t.title.ifEmpty { file }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(t.text) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { w.write(text) }))
                FromMacro(file)
            }
        },
        confirmButton = { Row { WayOut(w); ExTextButton(onClick = { w.write(text) }) { Text(stringResource(R.string.ok)) } } },
        dismissButton = { ExTextButton(onClick = { w.write(null) }) { Text(stringResource(R.string.cancel)) } })
}

/** The line where a macro starts, from 0. */
private fun lineOf(text: String, name: String): Int =
    text.lineSequence().indexOfFirst { l -> l.lowercase().split(Regex("[^\\p{L}\\p{N}_]+")).dropWhile { it != "sub" }.getOrNull(1) == name.lowercase() }.coerceAtLeast(0)

/** The macros of the file, each with its module, and the text of a module to read. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MacroList(st: MacroState, file: String, change: (MacroProject?) -> Unit, start: (MacroStart) -> Unit) {
    val p = st.project
    val can = p == null || p.canChange()
    // A file without macros can get some when a file of its kind can hold them.
    val none = remember(p, file) { if (p == null) noMacros(file.substringAfterLast('.', "").lowercase()) else null }
    fun add() {
        val from = p ?: none ?: return
        val new = from.add() ?: return
        if (p == null) st.begin(from)
        change(new); new.modules().lastOrNull { m -> from.modules().none { it.name == m.name && it.library == m.library } }?.let { st.edits = it to null }
    }
    var renames by remember { mutableStateOf<MacroModule?>(null) }; var deletes by remember { mutableStateOf<MacroModule?>(null) }
    val modules = remember(p) { p?.modules().orEmpty() }
    val items = remember(p) { p?.list().orEmpty() }
    // The modules whose text shows: the one with the fault.
    val open = remember { mutableStateMapOf<String, Boolean>().also { m -> st.at?.let { m[it.first.lowercase()] = true } } }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { st.at?.let { a -> modules.indexOfFirst { it.name.equals(a.first, true) }.takeIf { it >= 0 }?.let { list.scrollToItem(it + 1) } } }
    ModalBottomSheet(onDismissRequest = { st.open = false; st.at = null }) {
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.macros), style = MaterialTheme.typography.titleLarge)
                    val note = when {
                        p == null -> stringResource(R.string.macros_none_hint)
                        p.locked() -> stringResource(R.string.macros_locked)
                        p.damaged() -> stringResource(R.string.macros_damaged)
                        p.others().isNotEmpty() -> stringResource(R.string.macros_other)
                        else -> null
                    }
                    if (p == null) Text(stringResource(R.string.macros_none), style = MaterialTheme.typography.titleSmall)
                    note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
            // A project with a password shows its macros and not their text.
            val rows = if (modules.isNotEmpty()) modules.map { Triple(it.library, it.name, it.text) } else items.map { Triple<String, String, String?>(it.library, it.module, null) }.distinct()
            itemsIndexed(rows) { _, (library, module, text) ->
                val key = module.lowercase(); val m0 = modules.firstOrNull { it.name == module && it.library == library }
                Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(Modifier.fillMaxWidth().then(if (text != null) Modifier.clickable(onClickLabel = stringResource(R.string.macro_text)) { open[key] = open[key] != true } else Modifier).heightIn(min = 48.dp).padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(module, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            if (m0 != null && can) {
                                ExIconButton(onClick = { st.edits = m0 to st.at?.takeIf { it.first.equals(module, true) }?.second }) { Icon(Icons.Rounded.Edit, stringResource(R.string.macro_text)) }
                                if (m0.kind != MacroModuleKind.DOCUMENT) Box {
                                    var menu by remember { mutableStateOf(false) }
                                    ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions) + ": " + module) }
                                    DropdownMenu(menu, { menu = false }) {
                                        if (m0.kind != MacroModuleKind.FORM) DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, onClick = { menu = false; renames = m0 })
                                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; deletes = m0 })
                                    }
                                }
                            }
                            if (text != null) Icon(if (open[key] == true) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                        }
                        items.filter { it.module == module && it.library == library }.forEach { m ->
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(m.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                ExTextButton(onClick = { st.open = false; st.at = null; start(MacroStart(m.module, m.name, emptyList(), emptyList())) }) {
                                    Icon(Icons.Rounded.PlayArrow, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.macro_run))
                                }
                            }
                        }
                        if (text != null && open[key] == true) MacroText(text, st.at?.takeIf { it.first.equals(module, true) }?.second)
                    }
                }
            }
            if (can && (p != null || none != null)) item {
                ExTonalButton(onClick = { add() }) { Icon(Icons.Rounded.Add, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(if (p == null || rows.isEmpty()) R.string.macro_write else R.string.macro_new_module)) }
            }
        }
    }
    renames?.let { m -> RenameModule(p ?: return@let, m) { to -> renames = null; if (to != null && to != m.name) change(p.rename(m.library, m.name, to)) } }
    deletes?.let { m ->
        AlertDialog(onDismissRequest = { deletes = null }, title = { Text(stringResource(R.string.macro_delete_q, m.name)) }, text = { Text(stringResource(R.string.macro_delete_body)) },
            confirmButton = { ExTextButton(onClick = { deletes = null; change(p?.remove(m.library, m.name)) }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { ExTextButton(onClick = { deletes = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

/** The text of a module, with the line of a fault marked. */
@Composable
private fun MacroText(text: String, line: Int?) {
    val mark = MaterialTheme.colorScheme.errorContainer; val ink = MaterialTheme.colorScheme.onErrorContainer
    val words = remember(text, line, mark) {
        buildAnnotatedString {
            text.lines().forEachIndexed { i, l -> if (i > 0) append('\n'); if (i + 1 == line) withStyle(SpanStyle(color = ink, background = mark)) { append(l) } else append(l) }
        }
    }
    SelectionContainer { Text(words, Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), fontFamily = Mono, style = MaterialTheme.typography.bodySmall, softWrap = false) }
}
