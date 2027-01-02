package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import documents.core.MacroFailure
import documents.core.MacroModule
import documents.core.MacroProject
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.quietly
import `in`.visheshraghuvanshi.voffice.ui.theme.Mono
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The text of the module [m] on a page of its own. [line]: where the cursor stands at first, from 1. [onDone] gets the text when the
 * page closes, because a text that a person wrote must not go away with the back key.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MacroEditor(p: MacroProject, m: MacroModule, line: Int?, onDone: (String) -> Unit) {
    val v = remember(m) {
        val t = m.text.replace("\r\n", "\n")
        // In a new macro the empty line waits for the first words.
        val at = line ?: (t.lines().indexOfFirst { it.trimStart().startsWith("sub ", true) } + 2).takeIf { it >= 2 && t.lines().getOrNull(it - 1)?.isBlank() == true } ?: 1
        val before = t.lines().take(at - 1).sumOf { it.length + 1 }
        androidx.compose.foundation.text.input.TextFieldState(t, TextRange((before + (t.lines().getOrNull(at - 1)?.length ?: 0)).coerceIn(0, t.length)))
    }
    val text by remember(v) { derivedStateOf { v.text.toString() } }
    val keys = remember { FocusRequester() }
    LaunchedEffect(Unit) { quietly { keys.requestFocus() } }
    var letter by remember { mutableStateOf("") }; var fault by remember { mutableStateOf<MacroFailure?>(null) }
    // A moment after the person stops to type: a letter that the file cannot hold, or a line that the engine cannot read.
    LaunchedEffect(text) {
        delay(500)
        withContext(Dispatchers.Default) { p.foreign(text) to p.change(m.library, m.name, text)?.check() }.let { letter = it.first; fault = it.second?.takeIf { f -> f.module.equals(m.name, true) } }
    }
    FullPage(onDismiss = { onDone(text) }) {
        Scaffold(topBar = {
            TopAppBar(navigationIcon = { ExIconButton(onClick = { onDone(text) }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                title = { Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis) })
        }) { pad ->
            Column(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
                val say = if (letter.isNotEmpty()) stringResource(R.string.macro_letter, letter)
                    else fault?.let { it.text + "\n" + stringResource(R.string.macro_module_line, it.module, p.change(m.library, m.name, text)?.shownLine(it.module, it.line)?.toInt() ?: it.line.toInt()) }
                if (say != null) Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) { Text(say, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium) }
                val name = stringResource(R.string.macro_text)
                BasicTextField(v, Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(16.dp).widthIn(min = 600.dp).focusRequester(keys).semantics { contentDescription = name },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono, color = MaterialTheme.colorScheme.onSurface), cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii))
            }
        }
    }
}

/** Asks for the new name of a module. */
@Composable
internal fun RenameModule(p: MacroProject, m: MacroModule, onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf(m.name) }
    AlertDialog(onDismissRequest = { onDone(null) }, title = { Text(stringResource(R.string.macro_rename_module)) },
        text = { OutlinedTextField(name, { if (it.length <= 31) name = it }, singleLine = true, label = { Text(stringResource(R.string.macro_module_name)) }, supportingText = { Text(stringResource(R.string.macro_name_rule)) }) },
        confirmButton = { ExTextButton(enabled = name == m.name || p.goodName(m.library, name), onClick = { onDone(name) }) { Text(stringResource(R.string.rename)) } },
        dismissButton = { ExTextButton(onClick = { onDone(null) }) { Text(stringResource(R.string.cancel)) } })
}
