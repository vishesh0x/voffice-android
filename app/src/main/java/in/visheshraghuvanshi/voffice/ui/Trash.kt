package `in`.visheshraghuvanshi.voffice.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.TrashEntry
import `in`.visheshraghuvanshi.voffice.core.deleteLibraryForever
import `in`.visheshraghuvanshi.voffice.core.niceDate
import `in`.visheshraghuvanshi.voffice.core.niceSize
import `in`.visheshraghuvanshi.voffice.core.trashedEntries
import `in`.visheshraghuvanshi.voffice.core.untrashLibrary
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The files of this app that are in the system trash (Android 11 and later). Each one can go back to Documents/Voffice or be
 * deleted for good; the system deletes them by itself 30 days after they went in. [onChanged] runs after each change, so the
 * list behind the dialog loads again.
 */
@Composable
fun TrashDialog(onDismiss: () -> Unit, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val entries by produceState<List<TrashEntry>?>(null, tick) { value = withContext(Dispatchers.IO) { ctx.trashedEntries() } }
    var forever by remember { mutableStateOf<TrashEntry?>(null) }
    var emptyAll by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }

    fun changed() { tick++; onChanged() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snack) }, topBar = {
            TopAppBar(title = { Text(stringResource(R.string.trash), Modifier.screenTitle()) },
                navigationIcon = { ExIconButton(onDismiss) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = { if (!entries.isNullOrEmpty()) ExTextButton({ emptyAll = true }) { Text(stringResource(R.string.empty_trash), color = MaterialTheme.colorScheme.error) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        }) { pad ->
            val list = entries
            when {
                list == null -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                list.isEmpty() -> EmptyState(Icons.Rounded.DeleteOutline, stringResource(R.string.trash_empty), stringResource(R.string.trash_intro),
                    Modifier.padding(pad).fillMaxWidth().padding(top = 48.dp))
                else -> LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item(key = "intro") {
                        Text(stringResource(R.string.trash_intro), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    items(list, key = { it.doc.uri }) { t ->
                        HairCard(Modifier.listMotion(this).fillMaxWidth()) {
                            Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                DocThumb(Uri.parse(t.doc.uri), t.doc.kind, 44.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(t.doc.name, style = MaterialTheme.typography.titleSmall.asName(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(if (t.doc.size > 0) niceSize(t.doc.size) else null, if (t.expires > 0) stringResource(R.string.deleted_for_good_on, niceDate(t.expires)) else null).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                                ExIconButton({
                                    scope.launch {
                                        val ok = withContext(Dispatchers.IO) { ctx.untrashLibrary(Uri.parse(t.doc.uri)) }
                                        changed()
                                        snack.showSnackbar(ctx.getString(if (ok) R.string.restored_file else R.string.cant_restore_file, t.doc.name))
                                    }
                                }) { Icon(Icons.Rounded.RestoreFromTrash, stringResource(R.string.restore)) }
                                ExIconButton({ forever = t }) { Icon(Icons.Rounded.DeleteForever, stringResource(R.string.delete_forever)) }
                            }
                        }
                    }
                }
            }
        }
    }

    forever?.let { t ->
        AlertDialog(onDismissRequest = { forever = null }, title = { Text(stringResource(R.string.delete_forever_title, t.doc.name)) },
            text = { Text(stringResource(R.string.cant_undo)) },
            confirmButton = { ExTextButton({
                forever = null
                scope.launch { withContext(Dispatchers.IO) { ctx.deleteLibraryForever(Uri.parse(t.doc.uri)) }; changed() }
            }) { Text(stringResource(R.string.delete_forever), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { ExTextButton({ forever = null }) { Text(stringResource(R.string.cancel)) } })
    }
    if (emptyAll) {
        val n = entries?.size ?: 0
        AlertDialog(onDismissRequest = { emptyAll = false }, title = { Text(pluralStringResource(R.plurals.empty_trash_title, n, n)) },
            text = { Text(stringResource(R.string.cant_undo)) },
            confirmButton = { ExTextButton({
                emptyAll = false
                val all = entries.orEmpty()
                scope.launch { withContext(Dispatchers.IO) { all.forEach { ctx.deleteLibraryForever(Uri.parse(it.doc.uri)) } }; changed() }
            }) { Text(stringResource(R.string.empty_trash), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { ExTextButton({ emptyAll = false }) { Text(stringResource(R.string.cancel)) } })
    }
}
