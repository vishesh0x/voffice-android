package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow

/**
 * The scroll behaviour for a top-level screen's bar: the large bar collapses as the list scrolls, but on a short window (a phone
 * held sideways) the bar is a small one that stays pinned, so the screen's content has the height.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun screenBarScroll(): TopAppBarScrollBehavior =
    if (LocalWin.current.shortH) TopAppBarDefaults.pinnedScrollBehavior() else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

/**
 * The bar of a top-level screen (Tools, Scans, Settings): a large flexible bar with the title and a subtitle, or on a short window
 * one line "Title · subtitle" in a small bar (a large bar there took a third of the height before the content started).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScreenBar(title: String, subtitle: String, scroll: TopAppBarScrollBehavior, colors: TopAppBarColors, actions: @Composable RowScope.() -> Unit = {}) {
    if (LocalWin.current.shortH) TopAppBar(title = {
        Text(if (subtitle.isBlank()) title else androidx.compose.ui.res.stringResource(`in`.visheshraghuvanshi.voffice.R.string.title_with_sub, title, subtitle), Modifier.screenTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }, actions = actions, scrollBehavior = scroll, colors = colors)
    else LargeFlexibleTopAppBar(title = { Text(title, Modifier.screenTitle()) }, subtitle = { Text(subtitle) }, actions = actions, scrollBehavior = scroll, colors = colors)
}
