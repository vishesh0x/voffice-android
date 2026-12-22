package `in`.visheshraghuvanshi.voffice.ui

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.PdfSource
import `in`.visheshraghuvanshi.voffice.office.DocModel
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.pagesOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The document's printed pages, side by side: swipe left and right from page to page. A wide window shows two pages at a time,
 * as a book lies open. The pages are the ones PDF export and printing make (same layout, same page breaks), so what shows here is
 * what prints. Tapping a page goes back to the editor at that page's first paragraph.
 */
@Composable
fun PageSpread(m: DocModel, twoUp: Boolean, onGo: (Int) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var src by remember { mutableStateOf<PdfSource?>(null) }
    var starts by remember { mutableStateOf(IntArray(0)) }
    var failed by remember { mutableStateOf(false) }
    val file = remember { File(ctx.cacheDir, "spread-${System.nanoTime()}.pdf") }
    LaunchedEffect(m) {
        val r = withContext(Dispatchers.IO) {
            runCatching {
                file.outputStream().use { Docx.exportPdf(m, it) }
                Docx.pagesOf(m) to PdfSource.open(ctx, Uri.fromFile(file))
            }.getOrNull()
        }
        if (r == null) failed = true else { starts = r.first; src = r.second }
    }
    DisposableEffect(Unit) { onDispose { src?.close(); file.delete() } }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                val s = src
                val pager = rememberPagerState { s?.pageCount ?: 0 }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    ExIconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
                    Text(stringResource(R.string.pages_side_by_side), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    if (s != null && s.pageCount > 0)
                        Text(stringResource(R.string.page_x_of_y, pager.currentPage + 1, s.pageCount), style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(end = 12.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when {
                        failed -> Text(stringResource(R.string.cant_open_document_msg))
                        s == null -> CircularProgressIndicator()
                        else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                            val per = if (twoUp && s.pageCount > 1) 2 else 1
                            val widthPx = with(LocalDensity.current) { (maxWidth / per).toPx() }.toInt().coerceAtLeast(100)
                            HorizontalPager(pager, Modifier.fillMaxSize(), pageSize = if (per == 2) PageSize.Fixed(maxWidth / 2) else PageSize.Fill,
                                pageSpacing = 0.dp) { i ->
                                val label = stringResource(R.string.page_n, i + 1)
                                Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                                    val bmp by produceState<android.graphics.Bitmap?>(null, i, widthPx) {
                                        value = withContext(Dispatchers.IO) { runCatching { s.render(i, widthPx) }.getOrNull() }
                                    }
                                    val b = bmp
                                    val ratio = remember(i) { runCatching { s.ratio(i) }.getOrDefault(0.707f) }
                                    Box(Modifier.fillMaxWidth().aspectRatio(ratio, matchHeightConstraintsFirst = true)
                                        .background(androidx.compose.ui.graphics.Color.White)
                                        .semantics { contentDescription = label }
                                        .clickable { onGo(firstParaOn(starts, i + 1)) }) {
                                        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The paragraph to go to for [page] (1-based), from the page each paragraph starts on: the first one that starts there, else the
 * one that runs over it from an earlier page.
 */
internal fun firstParaOn(pages: IntArray, page: Int): Int {
    val i = pages.indexOfFirst { it >= page }
    return when {
        i < 0 -> (pages.size - 1).coerceAtLeast(0)
        pages[i] > page && i > 0 -> i - 1
        else -> i
    }
}
