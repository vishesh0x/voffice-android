package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.quietly
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R

/** Covers the app while it is locked. The system prompt opens at once; the button opens it again after a cancel. */
@Composable
fun LockScreen(onUnlock: () -> Unit, onLeave: () -> Unit) {
    // Focus moves here, so keyboard shortcuts of the screen below (print, find) do not work while the app is locked.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { quietly { focus.requestFocus() }; onUnlock() }
    BackHandler(onBack = onLeave)
    Surface(Modifier.fillMaxSize().focusRequester(focus).focusable(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            BrandMark(size = 64.dp)
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.app_locked_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.screenTitle())
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.app_locked_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            ExButton(onClick = onUnlock) { Icon(Icons.Rounded.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.unlock)) }
        }
    }
}
