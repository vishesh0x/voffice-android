package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.visheshraghuvanshi.voffice.R

/** One third-party part of the app (see tools/licenses/gen.py, which writes assets/licenses/). */
data class Licence(val group: String, val name: String, val version: String, val licence: String, val text: String)

/** Every entry of licenses/index.tsv (both builds have the same parts). Lines are group, name, version, licence, text file. */
fun readLicences(ctx: android.content.Context): List<Licence> = listOf("licenses/index.tsv").flatMap { f ->
    runCatching { ctx.assets.open(f).bufferedReader().readLines() }.getOrDefault(emptyList()).mapNotNull { line ->
        val c = line.split('\t'); if (c.size < 5) null else Licence(c[0], c[1], c[2], c[3], c[4])
    }
}

/**
 * Open source licences: a full-screen list grouped by kind (Android, Fonts, Rust, Text recognition); a tap shows the licence text,
 * which is in the app, because the app has no internet permission.
 */
@Composable
fun LicencesDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val all = remember { readLicences(ctx) }
    var open by remember { mutableStateOf<Licence?>(null) }
    Dialog(onDismissRequest = { if (open != null) open = null else onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column {
                TopAppBar(
                    title = { Text(open?.name ?: stringResource(R.string.open_source_licences), maxLines = 1) },
                    navigationIcon = { ExIconButton({ if (open != null) open = null else onDismiss() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
                val shown = open
                if (shown != null) {
                    val text = remember(shown) { runCatching { ctx.assets.open("licenses/texts/" + shown.text).bufferedReader().readText() }.getOrNull() }
                    SelectionContainer(Modifier.weight(1f)) {
                        Text(text ?: shown.licence, Modifier.verticalScroll(rememberScrollState()).padding(16.dp), style = MaterialTheme.typography.bodySmall)
                    }
                } else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
                    item { Text(stringResource(R.string.licences_intro), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    all.groupBy { it.group }.forEach { (group, rows) ->
                        item(key = "g:$group") {
                            Text(group, Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        }
                        items(rows, key = { "${it.group}:${it.name}:${it.version}" }) { l ->
                            Column(Modifier.fillMaxWidth().clickable(enabled = l.text.isNotEmpty(), role = androidx.compose.ui.semantics.Role.Button, onClickLabel = stringResource(R.string.open)) { open = l }.padding(vertical = 10.dp)) {   // TalkBack says it opens
                                Text(if (l.version.isEmpty()) l.name else "${l.name} ${l.version}", style = MaterialTheme.typography.bodyMedium)
                                Text(l.licence, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}
