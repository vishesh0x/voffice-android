package `in`.visheshraghuvanshi.voffice.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

/** Fill in AcroForm fields (text, check boxes, radio groups, drop-downs) and save a filled copy. */
@Composable
fun FormScreen(uri: Uri, onBack: () -> Unit, onSaved: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fields by remember { mutableStateOf<List<FormField>?>(null) }
    // An XFA form (Adobe LiveCycle) with no normal fields: say that Voffice cannot fill it, not that it has no fields.
    var xfaOnly by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val values = remember { mutableStateMapOf<String, String>() }
    var flatten by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        try {
            val f = withContext(Dispatchers.IO) { PdfOps.formFields(ctx, uri) }
            f.forEach { values[it.name] = it.value }
            if (f.isEmpty()) xfaOnly = withContext(Dispatchers.IO) { runCatching { PdfOps.hasXfa(ctx, uri) }.getOrDefault(false) }
            fields = f
        } catch (e: Throwable) { error = if (e.message?.contains("password", true) == true) ctx.getString(R.string.pdf_protected_unlock_first) else ctx.openFailure(uri, e, ctx.getString(R.string.cant_read_pdf_msg)) }
    }
    val original = remember(fields) { fields.orEmpty().associate { it.name to it.value } }
    val changed = values.any { (k, v) -> original[k] != v }
    val leave = rememberLeaveGuard(changed && !saving, onBack)   // marks not saved yet are not lost to a stray Back
    val win = LocalWin.current

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.fill_form), Modifier.screenTitle(), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { ExIconButton(onClick = leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
            actions = {
                ExButton(enabled = changed && !saving, modifier = Modifier.padding(end = 8.dp), onClick = {
                    scope.launch {
                        saving = true
                        val r = withContext(Dispatchers.IO) { runCatching {
                            val res = PdfOps.fillForm(ctx, uri, values.toMap(), flatten, uniqueFile(ctx.libraryDir(), ctx.queryMeta(uri).name.substringBeforeLast('.') + " (filled).pdf"))
                            ctx.publish(res.file) to res.skipped } }
                        saving = false
                        r.onSuccess { (u, skipped) -> if (skipped.isNotEmpty()) ctx.sayLong(ctx.getString(R.string.form_fields_redraw, skipped.joinToString())); onSaved(u) }
                            .onFailure { ctx.saveFailed() }   // the typed values stay on screen
                    }
                }) { Text(if (saving) stringResource(R.string.saving) else stringResource(R.string.save)) }
            })
    }) { pad ->
        val list = fields
        when {
            error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_fill_form), error!!, Modifier.padding(pad).fillMaxSize(), action = { ExButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
            list == null -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }
            list.isEmpty() && xfaOnly -> EmptyState(Icons.Rounded.EditNote, stringResource(R.string.no_fillable_fields), stringResource(R.string.xfa_form_hint), Modifier.padding(pad).fillMaxSize())
            list.isEmpty() -> EmptyState(Icons.Rounded.EditNote, stringResource(R.string.no_fillable_fields), stringResource(R.string.no_form_fields_hint), Modifier.padding(pad).fillMaxSize())
            else -> LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val byPage = list.groupBy { it.page }.toSortedMap()
                byPage.forEach { (pg, fs) ->
                    item(key = "h$pg") { SectionTitle(if (pg >= 0) stringResource(R.string.page_n, pg + 1) else stringResource(R.string.other_fields)) }
                    // By place: a file can have two fields of one name, and two equal keys stop the app.
                    items(fs.size, key = { "$pg/$it" }) { k -> val f = fs[k]; FieldRow(f, values[f.name] ?: "", { values[f.name] = it }, Modifier.widthIn(max = 640.dp)) }
                }
                item(key = "flatten") {
                    Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.widthIn(max = 640.dp)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.make_answers_permanent), style = MaterialTheme.typography.titleSmall)
                                Text(stringResource(R.string.turns_the_fields_into_plain), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            BoxSwitch(flatten, { flatten = it })
                        }
                    }
                }
                note?.let { n -> item(key = "note") { Text(n, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } }
            }
        }
    }
}

@Composable
private fun FieldRow(f: FormField, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    // The file's own words for the field (its tooltip) first: real forms name fields with codes like "f1_01[0]".
    val label = f.altName.ifBlank { f.name.substringAfterLast('.').replace(Regex("[_\\[\\]]+"), " ").trim().ifBlank { f.name } }
    when (f.type) {
        FType.TEXT -> OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            // A date field shows the form it wants ("dd/mm/yyyy"), so the value is typed in that form.
            supportingText = if (f.isDate) { { Text(f.dateFormat) } } else null,
            enabled = !f.readOnly, singleLine = !f.multiline, minLines = if (f.multiline) 3 else 1)
        FType.CHECK -> Surface(shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier.fillMaxWidth()) {
            // The whole row toggles, and TalkBack reads the label and the state as one item (only the 48dp box took a tap).
            Row(Modifier.toggleable(value == "true", enabled = !f.readOnly, role = androidx.compose.ui.semantics.Role.Checkbox) { onChange(it.toString()) }
                .padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Checkbox(value == "true", null, enabled = !f.readOnly)
            }
        }
        FType.RADIO, FType.CHOICE -> {
            var open by remember { mutableStateOf(false) }
            Box(modifier.fillMaxWidth()) {
                ExOutlinedButton(onClick = { open = true }, enabled = !f.readOnly, modifier = Modifier.fillMaxWidth()) {
                    Text(label + ": ", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Text(value.ifBlank { stringResource(R.string.choose_ellipsis) }, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ArrowDropDown, null)
                }
                DropdownMenu(open, { open = false }) {
                    f.options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onChange(o) }) }
                }
            }
        }
    }
}

/** Convert an Acrobat form date/time format (m = month, M = minute, tt = AM/PM)
 *  to a java.text.SimpleDateFormat pattern (M = month, m = minute, a = AM/PM). */
internal fun acrobatDatePattern(acrobat: String): String {
    val tokens = listOf(
        "mmmm" to "\u0001", "mmm" to "\u0002", "mm" to "\u0003", "m" to "\u0004",
        "MM" to "\u0005", "M" to "\u0006", "tt" to "\u0007", "t" to "\u0008",
    )
    var s = acrobat
    for ((from, placeholder) in tokens) s = s.replace(from, placeholder)
    val back = mapOf(
        "\u0001" to "MMMM", "\u0002" to "MMM", "\u0003" to "MM", "\u0004" to "M",
        "\u0005" to "mm", "\u0006" to "m", "\u0007" to "a", "\u0008" to "a",
    )
    for ((placeholder, to) in back) s = s.replace(placeholder, to)
    return s
}
