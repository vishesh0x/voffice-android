package `in`.visheshraghuvanshi.voffice.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.APP_FOLDER
import `in`.visheshraghuvanshi.voffice.core.queryMeta
import `in`.visheshraghuvanshi.voffice.core.saveToLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A file another app lent for this session only (a chat app's attachment, a mail): it will not open again from Recents. A small bar
 * near the top offers to keep a copy in Documents/Voffice, so it is in the library and in Recents later. It goes away by itself.
 */
@Composable
fun BoxScope.KeepCopyBar(uri: Uri) {
    if (uri !in TransientUris) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var visible by remember(uri) { mutableStateOf(true) }
    var state by remember(uri) { mutableIntStateOf(0) }    // 0 offer, 1 copying, 2 saved, 3 failed
    // The offer stays while TalkBack is on (the 12 s were too short to reach the button), and otherwise follows the
    // "Time to take action" setting, at least 12 s.
    val a11y = androidx.compose.ui.platform.LocalAccessibilityManager.current
    val talkBack = remember { (ctx.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true }
    LaunchedEffect(uri, state) {
        if (state == 1 || (state == 0 && talkBack)) return@LaunchedEffect
        val base = if (state == 0) 12_000L else 4_000L
        delay(a11y?.calculateRecommendedTimeoutMillis(base, containsIcons = false, containsText = true, containsControls = state == 0) ?: base)
        visible = false
    }
    val reduce = LocalReducedMotion.current
    AnimatedVisibility(visible, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp, start = 16.dp, end = 16.dp),
        enter = if (reduce) fadeIn() else slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { -it } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
        exit = if (reduce) fadeOut() else slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { -it } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.widthIn(max = 560.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(when (state) {
                    2 -> stringResource(R.string.copy_kept, APP_FOLDER)
                    3 -> stringResource(R.string.cant_keep_copy)
                    else -> stringResource(R.string.lent_file)
                }, Modifier.weight(1f, fill = false).padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
                if (state == 0 || state == 1) TextButton(enabled = state == 0, onClick = {
                    state = 1
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                val name = ctx.queryMeta(uri).name
                                val saved = ctx.saveToLibrary(name) { o -> (ctx.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException()).use { it.copyTo(o) } }
                                ctx.recordOpened(saved)
                            }.isSuccess
                        }
                        state = if (ok) 2 else 3
                    }
                }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)) { Text(stringResource(R.string.keep_a_copy)) }
                ExIconButton({ visible = false }) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
        }
    }
}
