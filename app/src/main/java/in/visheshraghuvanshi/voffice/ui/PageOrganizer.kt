package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

/** Pages like cards on a table : select, rotate, delete, duplicate, move, insert blank. */
@Composable
fun PageOrganizerScreen(uri: Uri, onBack: () -> Unit, onSaved: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val win = LocalWin.current
    var src by remember { mutableStateOf<PdfSource?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val pages = remember { mutableStateListOf<PageEdit>() }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    var saving by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<List<PageEdit>>() }

    LaunchedEffect(uri) {
        try {
            val s = withContext(Dispatchers.IO) { PdfSource.open(ctx, uri) }
            src = s; pages.clear(); pages.addAll((0 until s.pageCount).map { PageEdit(it) })
        } catch (e: PasswordRequired) { error = ctx.getString(R.string.pdf_protected_unlock_first) } catch (e: Throwable) { error = ctx.openFailure(uri, e, ctx.getString(R.string.cant_read_pdf_msg)) }
    }
    DisposableEffect(Unit) { onDispose { src?.close() } }
    // Insert pages from another PDF: the two files are merged into a working copy, so the pages already arranged keep their
    // numbers and the new file's pages follow them; they go in after the selection (or at the end).
    var adding by remember { mutableStateOf(false) }
    val pickPdf = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { other ->
        val cur = src ?: return@rememberLauncherForActivityResult
        if (other != null) scope.launch {
            adding = true
            val r = withContext(Dispatchers.IO) { runCatching {
                val merged = PdfOps.merge(ctx, listOf(cur.effectiveUri, other), java.io.File.createTempFile("organize", ".pdf", ctx.cacheDir))
                PdfSource.open(ctx, Uri.fromFile(merged))
            } }
            adding = false
            r.onSuccess { s2 ->
                val at = (selected.maxOrNull() ?: pages.lastIndex) + 1; val n = cur.pageCount
                history.add(pages.toList()); pages.addAll(at, (n until s2.pageCount).map { PageEdit(it) })
                src = s2; cur.close(); selected = (at until at + s2.pageCount - n).toSet()
            }.onFailure { ctx.sayLong(ctx.getString(R.string.cant_read_pdf_msg)) }   // a bad PDF to add must not close the pages already set out
        }
    }

    fun edit(block: (MutableList<PageEdit>) -> Unit) { history.add(pages.toList()); val l = pages.toMutableList(); block(l); pages.clear(); pages.addAll(l) }
    val sel = selected.sorted()
    // Move to position: one step with the arrows took 29 taps to bring page 30 to the start.
    var askMove by remember { mutableStateOf(false) }
    if (askMove) GoToPageDialog(pages.size - sel.size + 1, onGo = { to ->
        edit { l -> val block = sel.map { l[it] }; sel.reversed().forEach { l.removeAt(it) }; l.addAll(to.coerceIn(0, l.size), block) }
        selected = (to until to + sel.size).toSet()
    }, onDismiss = { askMove = false }, title = R.string.move_pages_to, action = R.string.move)
    val dirty = history.isNotEmpty()
    val leave = rememberLeaveGuard(dirty && !saving, onBack)   // marks not saved yet are not lost to a stray Back

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (sel.isEmpty()) stringResource(R.string.organize_pages) else stringResource(R.string.n_selected, sel.size), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { ExIconButton(onClick = leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    ExIconButton(onClick = { selected = if (selected.size == pages.size) emptySet() else pages.indices.toSet() }) { Icon(Icons.Rounded.SelectAll, if (selected.size == pages.size) stringResource(R.string.clear_selection) else stringResource(R.string.select_all)) }
                    ExIconButton(onClick = { pages.clear(); pages.addAll(history.removeAt(history.lastIndex)); selected = emptySet() }, enabled = dirty) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                    ExButton(enabled = dirty && !saving && pages.isNotEmpty(), modifier = Modifier.padding(end = 8.dp), onClick = {
                        scope.launch {
                            saving = true
                            val out = withContext(Dispatchers.IO) {
                                runCatching { ctx.publish(PdfOps.organize(ctx, src!!.effectiveUri, pages.toList(), uniqueFile(ctx.libraryDir(), ctx.queryMeta(uri).name.substringBeforeLast('.') + " (organized).pdf"))) }
                            }
                            saving = false
                            out.onSuccess { onSaved(it) }.onFailure { ctx.saveFailed() }   // the new page order stays on screen
                        }
                    }) { Text(if (saving) stringResource(R.string.saving) else stringResource(R.string.save)) }
                },
            )
        },
        bottomBar = {
            val some = sel.isNotEmpty()
            Box(Modifier.fillMaxWidth().windowInsetsPadding(belowTheBar()).padding(bottom = 16.dp), contentAlignment = Alignment.Center) {
                HorizontalFloatingToolbar(expanded = true, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
                    leadingContent = {
                        IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.move_earlier), some && sel.first() > 0) {
                            edit { l -> sel.forEach { val p = l.removeAt(it); l.add(it - 1, p) } }; selected = sel.map { it - 1 }.toSet() }
                        IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.move_later), some && sel.last() < pages.lastIndex) {
                            edit { l -> sel.reversed().forEach { val p = l.removeAt(it); l.add(it + 1, p) } }; selected = sel.map { it + 1 }.toSet() }
                    },
                    trailingContent = {
                        IconBtn(Icons.Rounded.Delete, stringResource(R.string.delete), some && sel.size < pages.size) { edit { l -> sel.reversed().forEach { l.removeAt(it) } }; selected = emptySet() }
                    },
                    content = {
                        IconBtn(Icons.AutoMirrored.Rounded.RotateLeft, stringResource(R.string.rotate_left), some) { edit { l -> sel.forEach { l[it] = l[it].copy(rotation = (l[it].rotation + 270) % 360) } } }
                        IconBtn(Icons.AutoMirrored.Rounded.RotateRight, stringResource(R.string.rotate_right), some) { edit { l -> sel.forEach { l[it] = l[it].copy(rotation = (l[it].rotation + 90) % 360) } } }
                        val duplicate = { edit { l -> sel.reversed().forEach { l.add(it + 1, l[it]) } }; selected = emptySet<Int>() }
                        val insertPdf = { pickPdf.launch(arrayOf("application/pdf")) }
                        val insertBlank = { edit { l -> l.add((sel.lastOrNull() ?: l.lastIndex) + 1, PageEdit(-1)) }; selected = emptySet<Int>() }
                        // Eight buttons need about 400dp; a phone has less, so Duplicate and the two inserts go in a More menu there
                        // and Delete stays on screen.
                        if (LocalWin.current.widthDp < 520) {
                            var more by remember { mutableStateOf(false) }
                            Box {
                                IconBtn(Icons.Rounded.MoreVert, stringResource(R.string.more_actions), true) { more = true }
                                DropdownMenu(more, { more = false }) {
                                    DropdownMenuItem(text = { Text(stringResource(R.string.move_to_position)) }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) }, enabled = some && sel.size < pages.size, onClick = { more = false; askMove = true })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, enabled = some, onClick = { more = false; duplicate() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_pages_from_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PostAdd, null) }, enabled = !adding && src != null, onClick = { more = false; insertPdf() })
                                    DropdownMenuItem(text = { Text(stringResource(R.string.insert_blank_page_after)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.NoteAdd, null) }, onClick = { more = false; insertBlank() })
                                }
                            }
                        } else {
                            IconBtn(Icons.Rounded.SwapVert, stringResource(R.string.move_to_position), some && sel.size < pages.size) { askMove = true }
                            IconBtn(Icons.Rounded.ContentCopy, stringResource(R.string.duplicate), some) { duplicate() }
                            IconBtn(Icons.Rounded.PostAdd, stringResource(R.string.insert_pages_from_pdf), !adding && src != null) { insertPdf() }
                            IconBtn(Icons.AutoMirrored.Rounded.NoteAdd, stringResource(R.string.insert_blank_page_after), true) { insertBlank() }
                        }
                    })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val s = src
            when {
                error != null -> EmptyState(Icons.Rounded.ErrorOutline, stringResource(R.string.cant_organize), error!!, Modifier.align(Alignment.Center), action = { ExButton(onClick = onBack) { Text(stringResource(R.string.back)) } })
                s == null -> LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                else -> LazyVerticalGrid(GridCells.Adaptive(if (win.compact) 104.dp else 140.dp), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(pages.toList()) { idx, e ->
                        val bmp by produceState<Bitmap?>(null, s, e.src) { value = if (e.src < 0) null else withContext(Dispatchers.IO) { runCatching { s.render(e.src, 260) }.getOrNull() } }
                        val on = idx in selected
                        // Rotate turns the page the short way round (a quarter turn) on the spatial spring, not in one jump.
                        val angle = remember { androidx.compose.animation.core.Animatable(e.rotation.toFloat()) }
                        val spin = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
                        val still = LocalReducedMotion.current
                        LaunchedEffect(e.rotation) {
                            val now = ((angle.value % 360f) + 360f) % 360f
                            var d = e.rotation - now; if (d > 180f) d -= 360f; if (d < -180f) d += 360f
                            if (d != 0f) { if (still) angle.snapTo(angle.value + d) else angle.animateTo(angle.value + d, spin) }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics { this.selected = on }.clickable(onClickLabel = stringResource(R.string.select_page, idx + 1)) { selected = if (on) selected - idx else selected + idx }) {
                            // A4, and grey beside a page of another shape: on a white 3:4 tile no page showed where it ends.
                            Box(Modifier.fillMaxWidth().aspectRatio(0.707f).clip(RoundedCornerShape(10.dp)).background(if (e.src < 0 || bmp == null) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest)
                                .pickRing(on, RoundedCornerShape(10.dp), MaterialTheme.colorScheme.outlineVariant), contentAlignment = Alignment.Center) {
                                bmp?.let { Image(it.asImageBitmap(), stringResource(R.string.page_n, idx + 1), Modifier.fillMaxSize().graphicsLayer {
                                    // Turned and made smaller so the whole turned page fits the tile (a quarter turn cut off its top and bottom).
                                    val a = angle.value; rotationZ = a
                                    val r = Math.toRadians(a.toDouble()); val c = kotlin.math.abs(kotlin.math.cos(r)).toFloat(); val sn = kotlin.math.abs(kotlin.math.sin(r)).toFloat()
                                    val w = size.width; val h = size.height
                                    val k = if (w <= 0f || h <= 0f) 1f else minOf(1f, w / (w * c + h * sn), h / (w * sn + h * c))
                                    scaleX = k; scaleY = k
                                }, contentScale = ContentScale.Fit) }
                                if (e.src < 0) Text(stringResource(R.string.blank), color = Color(0xFF5F5F5F))   // 6:1 on white (grey was 3.5:1)
                                // A filled badge: the bare primary tick was almost invisible on a white page in the dark theme.
                                if (on) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text("${idx + 1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, desc: String, enabled: Boolean, onClick: () -> Unit) {
    ExIconButton(onClick = onClick, enabled = enabled) { Icon(icon, desc) }
}
