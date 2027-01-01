package `in`.visheshraghuvanshi.voffice.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import android.content.ClipData
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.prefs

@Composable
fun ScanEditScreen(vm: ScanViewModel, onAddMore: () -> Unit, onBack: () -> Unit, onSaved: (Uri) -> Unit, fromCamera: Boolean = true) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val clipboard = LocalClipboard.current
    val win = LocalWin.current
    val pages = vm.pages
    // Pages imported from the photo picker are not kept by Back (they came back in the strip of the next new scan): Back asks,
    // and Discard throws them away. From the camera, Back goes on keeping them ("back to camera").
    val leave = rememberLeaveGuard(!fromCamera && pages.isNotEmpty()) { if (!fromCamera) vm.clear(); onBack() }
    if (pages.isEmpty()) { LaunchedEffect(Unit) { onBack() }; return }
    val pager = rememberPagerState { pages.size }
    var crop by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var ocrText by remember { mutableStateOf<String?>(null) }
    var ocrBusy by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var askLast by remember { mutableStateOf(false) }
    if (askLast) AlertDialog(onDismissRequest = { askLast = false }, title = { Text(stringResource(R.string.scan_discard_title)) },
        text = { Text(pluralStringResource(R.plurals.scan_discard_body, 1, 1)) },
        confirmButton = { ExTextButton(onClick = { askLast = false; vm.clear() }) { Text(stringResource(R.string.discard), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { ExTextButton(onClick = { askLast = false }) { Text(stringResource(R.string.cancel)) } })
    val cur = pages.getOrNull(pager.currentPage.coerceAtMost(pages.lastIndex))!!

    val tools: @Composable (Modifier) -> Unit = { m ->
        Column(m.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ConnectedChoice(listOf(stringResource(R.string.filters), stringResource(R.string.crop)), if (crop) 1 else 0, { crop = it == 1 })
            if (!crop) {
                Text(stringResource(R.string.filter), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ScanFilter.entries.size) { i -> val f = ScanFilter.entries[i]
                        FilterChip(selected = cur.filter == f, onClick = { cur.filter = f }, label = { Text(stringResource(f.label), style = if (cur.filter == f) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge) }) }
                }
                // One filter for the whole scan, in place of one page at a time.
                if (pages.size > 1 && pages.any { it.filter != cur.filter }) ExTextButton(onClick = { val f = cur.filter; pages.forEach { it.filter = f } }) {
                    Icon(Icons.Rounded.DoneAll, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.filter_all_pages, pages.size))
                }
                // Rust edit adjustments for this page.
                @Composable fun adjust(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, set: (Float) -> Unit) {
                    // The name sits above the slider with its value and a reset (a 96dp label box wrapped at large text), and the
                    // slider carries the name for TalkBack (it said only "50 percent").
                    val name = stringResource(label)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name + ": " + (if (value > 0.005f && range.start < 0f) "+" else "") + kotlin.math.round(value * 100).toInt(), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                            if (kotlin.math.abs(value) > 0.005f) ExTextButton(onClick = { set(0f) }) { Text(stringResource(R.string.reset)) }
                        }
                        ExSlider(value, set, Modifier.fillMaxWidth().semantics { contentDescription = name }, range)
                    }
                }
                adjust(R.string.scan_brightness, cur.brightness, -1f..1f) { cur.brightness = it }
                adjust(R.string.scan_contrast, cur.contrast, -1f..1f) { cur.contrast = it }
                adjust(R.string.scan_sharpness, cur.sharpness, 0f..1f) { cur.sharpness = it }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = cur.removeGlare, onClick = { cur.removeGlare = !cur.removeGlare }, label = { Text(stringResource(R.string.scan_remove_glare)) })
                    FilterChip(selected = cur.removeShadows, onClick = { cur.removeShadows = !cur.removeShadows }, label = { Text(stringResource(R.string.scan_remove_shadows)) })
                    FilterChip(selected = cur.deskew, onClick = { cur.deskew = !cur.deskew }, label = { Text(stringResource(R.string.scan_deskew)) })
                }
            } else Text(stringResource(R.string.drag_the_four_corners_onto), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExOutlinedButton(onClick = { scope.launch { withContext(Dispatchers.Default) { cur.autoCrop() } } }) { Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.auto_crop)) }
                ExOutlinedButton(onClick = {
                    // The crop turns with the picture (it was thrown away): a quarter turn right maps (x, y) to (1 - y, x), and the
                    // old bottom-left corner becomes the new top-left.
                    val c = cur.corners.map { Pt(1f - it.y, it.x) }
                    cur.rotation = (cur.rotation + 90) % 360; cur.corners = listOf(c[3], c[0], c[1], c[2]) }) { Icon(Icons.AutoMirrored.Rounded.RotateRight, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.rotate)) }
                ExOutlinedButton(onClick = { cur.corners = FullCorners }) { Icon(Icons.Rounded.CropFree, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.reset_crop)) }
                // Book mode: an open book in one photo becomes its two pages, cut through the spine.
                ExOutlinedButton(onClick = { val page = cur; scope.launch {
                    val split = withContext(Dispatchers.Default) { runCatching { page.splitBook(ctx.cacheDir) }.getOrNull() }
                    val i = pages.indexOf(page)
                    if (split == null || i < 0) { split?.let { it.first.file.delete(); it.second.file.delete() }; return@launch }
                    pages.removeAt(i).file.delete(); pages.add(i, split.first); pages.add(i + 1, split.second)
                    android.widget.Toast.makeText(ctx, R.string.book_split_done, android.widget.Toast.LENGTH_SHORT).show()
                } }) { Icon(Icons.Rounded.AutoStories, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.split_book_pages)) }
                // A business card: read it and open the system's new-contact screen filled in; the user checks and saves it there.
                if (OCR_AVAILABLE) ExOutlinedButton(enabled = !ocrBusy, onClick = { scope.launch {
                    ocrBusy = true
                    val card = withContext(Dispatchers.Default) {
                        runCatching { BusinessCard.parse(ocrLines(ImageProc.process(cur.base(), cur.rotation, cur.corners, ScanFilter.ORIGINAL, cur.brightness, cur.contrast, cur.sharpness, cur.removeGlare, cur.removeShadows, cur.deskew), ctx.prefs.settings.first().ocrScript).orEmpty()) }.getOrNull()
                    }
                    ocrBusy = false
                    if (card == null || card.isEmpty) android.widget.Toast.makeText(ctx, R.string.no_contact_details, android.widget.Toast.LENGTH_LONG).show()
                    else runCatching { ctx.startActivity(contactIntent(card)) }.onFailure { android.widget.Toast.makeText(ctx, R.string.no_contacts_app, android.widget.Toast.LENGTH_LONG).show() }
                } }) { Icon(Icons.Rounded.ContactPage, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.add_to_contacts)) }
            }
            // Wraps: four buttons in one row did not fit a phone, and Move earlier / later were cut off.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (OCR_AVAILABLE) ExOutlinedButton(enabled = !ocrBusy, onClick = { scope.launch {
                    ocrBusy = true
                    val found = withContext(Dispatchers.Default) { runCatching { ocr(ImageProc.process(cur.base(), cur.rotation, cur.corners, ScanFilter.ORIGINAL, cur.brightness, cur.contrast, cur.sharpness, cur.removeGlare, cur.removeShadows, cur.deskew), ctx.prefs.settings.first().ocrScript) }.getOrDefault("") }
                    // No text: a short message, not a dialog whose Copy put that message on the clipboard.
                    if (found.isBlank()) android.widget.Toast.makeText(ctx, R.string.no_text_page, android.widget.Toast.LENGTH_LONG).show() else ocrText = found
                    ocrBusy = false } }) { Icon(Icons.Rounded.TextFields, null); Spacer(Modifier.width(6.dp)); Text(if (ocrBusy) stringResource(R.string.reading_ellipsis) else stringResource(R.string.copy_text)) }
                ExOutlinedButton(onClick = {
                    // Without a page this screen closes, and with it the message that has Undo: the last page asks first.
                    if (pages.size == 1) { askLast = true; return@ExOutlinedButton }
                    // Undo in the snackbar puts the page back where it was; its file is deleted only when the message goes.
                    val i = pager.currentPage; val gone = pages.removeAt(i)
                    scope.launch {
                        snack.currentSnackbarData?.dismiss()
                        val r = snack.showSnackbar(ctx.getString(R.string.page_deleted), ctx.getString(R.string.undo), withDismissAction = true, duration = SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) pages.add(i.coerceAtMost(pages.size), gone) else gone.file.delete()
                    }
                }) { Icon(Icons.Rounded.Delete, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.delete_page)) }
                // Batch reorder: move this page earlier/later in the scan.
                if (pages.size > 1) {
                    ExOutlinedButton(enabled = pager.currentPage > 0, onClick = {
                        val i = pager.currentPage; val p = pages.removeAt(i); pages.add(i - 1, p)
                        scope.launch { pager.scrollToPage(i - 1) }
                    }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_move_earlier)) }
                    ExOutlinedButton(enabled = pager.currentPage < pages.lastIndex, onClick = {
                        val i = pager.currentPage; val p = pages.removeAt(i); pages.add(i + 1, p)
                        scope.launch { pager.scrollToPage(i + 1) }
                    }) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.scan_move_later)) }
                }
            }
        }
    }
    val pager_: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), userScrollEnabled = !crop, pageSpacing = 16.dp, contentPadding = PaddingValues(16.dp)) { i ->
                pages.getOrNull(i)?.let { EditablePage(it, crop) }
            }
            Text(stringResource(R.string.page_x_of_y, pager.currentPage + 1, pages.size), Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp), style = MaterialTheme.typography.labelMedium)
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.review_scan), Modifier.screenTitle(), style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { ExIconButton(onClick = leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(if (fromCamera) R.string.back_to_camera else R.string.back)) } })
    }, bottomBar = {
        // Save stays in view: it was at the end of the tools, below about twelve buttons, on a phone.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(belowTheBar()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                ExOutlinedButton(onClick = onAddMore, Modifier.weight(1f).heightIn(min = 52.dp)) { Icon(Icons.Rounded.AddAPhoto, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.add_page_short), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                ExButton(onClick = { showSave = true }, Modifier.weight(1f).heightIn(min = 52.dp)) { Icon(Icons.Rounded.PictureAsPdf, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.save_as_pdf_count, pages.size), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
            }
        }
    }) { pad ->
        if (win.compact) Column(Modifier.padding(pad).fillMaxSize()) { pager_(Modifier.weight(1f)); tools(Modifier.heightIn(max = 300.dp).padding(16.dp)) }
        else Row(Modifier.padding(pad).fillMaxSize()) { pager_(Modifier.weight(1f).fillMaxHeight()); tools(Modifier.width(340.dp).fillMaxHeight().padding(16.dp)) }
    }

    if (showSave) {
        var name by remember { mutableStateOf("Scan " + SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.US).format(Date())) }
        var format by remember { mutableStateOf(ScanExport.PDF) }
        var sheet by remember { mutableStateOf(ScanSheet.FIT) }
        var dpi by remember { mutableIntStateOf(200) }
        var searchable by remember { mutableStateOf(true) }
        // ID card / passport capture mode already chose the one-sheet layout; the switch can still turn it off.
        var idCard by remember { mutableStateOf(vm.idLayout != null) }
        // A name from the first page's text (its title, in the largest type), offered as a chip; the date name stays the default.
        val suggested by produceState<String?>(null) {
            val first = pages.firstOrNull() ?: return@produceState
            if (!OCR_AVAILABLE) return@produceState
            value = withContext(Dispatchers.Default) {
                runCatching {
                    val b = ImageProc.process(first.base(), first.rotation, first.corners, ScanFilter.ORIGINAL, first.brightness, first.contrast, first.sharpness, first.removeGlare, first.removeShadows, first.deskew)
                    ScanNames.suggest(ocrLines(b, ctx.prefs.settings.first().ocrScript).orEmpty())
                }.getOrNull()
            }
        }
        AlertDialog(onDismissRequest = { if (!saving) showSave = false }, title = { Text(stringResource(R.string.save_scan)) },
            text = { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, singleLine = true, suffix = { Text("." + format.extension) }, label = { Text(stringResource(R.string.file_name)) })
                suggested?.let { t ->
                    val full = t + " " + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    if (name != full) SuggestionChip(onClick = { name = full }, label = { Text(t, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        icon = { Icon(Icons.Rounded.AutoAwesome, stringResource(R.string.name_from_page), Modifier.size(18.dp)) })
                }
                Text(stringResource(R.string.scan_save_as), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val labels = listOf(R.string.scan_export_pdf, R.string.scan_export_jpeg, R.string.scan_export_png,
                        R.string.scan_export_text, R.string.scan_export_word, R.string.scan_export_table, R.string.scan_export_receipt)
                    ScanExport.entries.forEachIndexed { i, f ->
                        if (!f.needsText || OCR_AVAILABLE)
                            FilterChip(selected = format == f, onClick = { format = f }, label = { Text(stringResource(labels[i])) })
                    }
                }
                if (format == ScanExport.PDF && !idCard) {
                    ConnectedChoice(listOf(stringResource(R.string.scan_sheet_fit), "A4", stringResource(R.string.paper_letter), stringResource(R.string.paper_legal), "A5"),
                        ScanSheet.entries.indexOf(sheet), { sheet = ScanSheet.entries[it] })
                    // Plain words (not "150 dpi"), and the chips wrap: in one row they were cut off on a phone.
                    Text(stringResource(R.string.scan_dpi), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(150 to R.string.quality_small, 200 to R.string.quality_balanced, 300 to R.string.quality_sharp).forEach { (d, label) ->
                            FilterChip(selected = dpi == d, onClick = { dpi = d }, label = { Text(stringResource(label)) })
                        }
                    }
                }
                // Two pages (front and back of a card, or two passport pages): both on one A4 page at real size.
                if (pages.size == 2 && format == ScanExport.PDF) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (vm.idLayout == IdLayout.PASSPORT) R.string.scan_passport_one_page else R.string.id_card_one_page), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.id_card_one_page_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    BoxSwitch(idCard, { idCard = it })
                }
                if (OCR_AVAILABLE && format == ScanExport.PDF) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.searchable_pdf), style = MaterialTheme.typography.titleSmall); Text(stringResource(R.string.adds_an_invisible_text_layer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    BoxSwitch(searchable, { searchable = it })
                }
                if (saving) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                saveError?.let { Text(stringResource(R.string.couldnt_save_reason, it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            } },
            confirmButton = { ExTextButton(enabled = name.isNotBlank() && !saving, onClick = {
                scope.launch {
                    saving = true; saveError = null
                    val snapshot = pages.toList()
                    val r = withContext(Dispatchers.IO) { runCatching {
                        val cfg = ctx.prefs.settings.first()
                        val script = cfg.ocrScript
                        val sq = ScanQuality.of(cfg.scanQuality)
                        // The chosen DPI caps how much detail the PDF pages keep (sheet size x dpi, via the Rust core).
                        val exportSide = if (format == ScanExport.PDF && sheet != ScanSheet.FIT)
                            ScanTools.targetPixels(sheet, dpi, 0.707f).let { maxOf(it.first, it.second) } else sq.exportSide
                        fun pageBitmap(p: ScanPage): Bitmap {
                            val decoded = ImageProc.decode(p.file.path, exportSide)
                            val b = ImageProc.process(decoded, p.rotation, p.corners, p.filter,
                                p.brightness, p.contrast, p.sharpness, p.removeGlare, p.removeShadows, p.deskew)
                            if (b !== decoded) decoded.recycle()   // the caller frees b; the decoded page is ours to free
                            return b
                        }
                        var textLost = false
                        val uri = when (format) {
                            ScanExport.PDF -> {
                                val out = uniqueFile(ctx.libraryDir(), name.trim() + ".pdf")
                                val card = idCard && snapshot.size == 2
                                PdfOps.writeScanPdfSized(out, if (card) 1 else snapshot.size, sq.jpeg,
                                    if (card) ScanSheet.A4 else sheet, dpi) { i ->
                                    val b = if (card) ImageProc.idCardSheet(pageBitmap(snapshot[0]), pageBitmap(snapshot[1]),
                                        vm.idLayout ?: IdLayout.ID_CARD) else pageBitmap(snapshot[i])
                                    val lines = if (searchable && OCR_AVAILABLE) ocrLines(b, script) else emptyList()
                                    if (lines == null) textLost = true
                                    b to lines.orEmpty()
                                }
                                ctx.publish(out)
                            }
                            ScanExport.JPEG, ScanExport.PNG -> {
                                // One image file per page: name.jpg, or name-1.jpg, name-2.jpg, ... for a batch.
                                var first: Uri? = null
                                snapshot.forEachIndexed { i, p ->
                                    val suffix = if (snapshot.size == 1) "" else "-${i + 1}"
                                    val out = uniqueFile(ctx.libraryDir(), name.trim() + suffix + "." + format.extension)
                                    val b = pageBitmap(p)
                                    out.outputStream().use { b.compress(
                                        if (format == ScanExport.JPEG) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG,
                                        (sq.jpeg * 100).toInt(), it) }
                                    b.recycle()
                                    val u = ctx.publish(out)
                                    if (first == null) first = u
                                }
                                first!!
                            }
                            else -> {
                                // Text / Word / table / receipt: OCR every page, structure and write in the Rust core.
                                // A table also gets each page picture, so lines are assigned to cells by the ruling
                                // lines detected on it (column guessing when the page is borderless).
                                val pagesLines = mutableListOf<List<`in`.visheshraghuvanshi.voffice.core.OcrLine>>()
                                val pagesImages = mutableListOf<Pair<List<`in`.visheshraghuvanshi.voffice.core.OcrLine>, `in`.visheshraghuvanshi.voffice.core.ScanPixels?>>()
                                for (p in snapshot) {
                                    val b = pageBitmap(p)
                                    val lines = ocrLines(b, script)
                                    if (lines == null) textLost = true
                                    val ls = lines.orEmpty()
                                    pagesLines += ls
                                    pagesImages += ls to if (format == ScanExport.TABLE) {
                                        val s = if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)
                                        try {
                                            val buf = java.nio.ByteBuffer.allocate(s.width * s.height * 4)
                                            s.copyPixelsToBuffer(buf)
                                            `in`.visheshraghuvanshi.voffice.core.ScanPixels(buf.array(), s.width, s.height)
                                        } finally { if (s !== b) s.recycle() }
                                    } else null
                                    b.recycle()
                                }
                                val out = uniqueFile(ctx.libraryDir(), name.trim() + "." + format.extension)
                                out.writeBytes(if (format == ScanExport.TABLE) ScanTools.tableXlsxFromImages(pagesImages)
                                    else ScanTools.export(format, pagesLines))
                                ctx.publish(out)
                            }
                        }
                        uri to textLost
                    } }
                    saving = false
                    r.onSuccess { (uri, textLost) ->
                        if (textLost) android.widget.Toast.makeText(ctx, R.string.saved_without_text_layer, android.widget.Toast.LENGTH_LONG).show()
                        vm.clear(); vm.idLayout = null; showSave = false; onSaved(uri)
                    }
                        .onFailure { saveError = ctx.failureText(it, ctx.getString(R.string.something_went_wrong)) }
                }
            }) { Text(stringResource(R.string.save)) } },
            dismissButton = { ExTextButton(enabled = !saving, onClick = { showSave = false }) { Text(stringResource(R.string.cancel)) } })
    }
    ocrText?.let { t ->
        AlertDialog(onDismissRequest = { ocrText = null }, title = { Text(stringResource(R.string.recognised_text)) },
            // Selectable, so one line can be copied and not only all of it.
            text = { androidx.compose.foundation.text.selection.SelectionContainer { Text(t, Modifier.verticalScroll(rememberScrollState()).heightIn(max = 360.dp)) } },
            confirmButton = { ExTextButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("scan text", t))) }; ocrText = null }) { Text(stringResource(R.string.copy)) } },
            dismissButton = { ExTextButton(onClick = { ocrText = null }) { Text(stringResource(R.string.close)) } })
    }
}

@Composable
internal fun EditablePage(p: ScanPage, crop: Boolean) {
    val bmp by produceState<Bitmap?>(null, p, p.rotation, p.filter, p.brightness, p.contrast, p.sharpness, p.removeGlare, p.removeShadows, p.deskew, if (crop) null else p.corners, crop) {
        value = withContext(Dispatchers.Default) {
            runCatching { if (crop) ImageProc.rotate(p.base(), p.rotation)
                else ImageProc.process(p.base(), p.rotation, p.corners, p.filter, p.brightness, p.contrast, p.sharpness, p.removeGlare, p.removeShadows, p.deskew) }.getOrNull()
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val b = bmp
        if (b == null) { LoadingIndicator(Modifier.size(48.dp)); return@Box }
        var size by remember { mutableStateOf(IntSize(1, 1)) }
        var active by remember { mutableIntStateOf(-1) }
        // Drawn on the photo of a (mostly white) page, so in the light colours in dark mode too: a near-white frame could not be seen.
        val handle = `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current.primary
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        val cornerNames = listOf(stringResource(R.string.corner_top_left), stringResource(R.string.corner_top_right), stringResource(R.string.corner_bottom_right), stringResource(R.string.corner_bottom_left))
        val moveHint = stringResource(R.string.corner_move_hint)
        // Places on a photo go from left to right in every language: the focus targets of the corners were mirrored on a right-to-left phone.
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) { Box(Modifier.aspectRatio(b.width.toFloat() / b.height).border(1.dp, MaterialTheme.colorScheme.outline).onSizeChanged { size = it }
            .then(if (crop) Modifier.pointerInput(p) {
                // The corner keeps its distance to the finger from the touch on, also after the finger went past an edge and came back.
                var hold = Offset.Zero
                fun at(i: Int) = Offset(p.corners[i].x * size.width, p.corners[i].y * size.height)
                dragFromTouch(atOnce = true, onStart = { o ->
                    active = p.corners.indices.minByOrNull { (at(it) - o).getDistance() } ?: -1
                    if (active >= 0) { hold = at(active) - o; haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick) }
                }, onEnd = { active = -1 }) { o ->
                    val to = o + hold
                    if (active >= 0) p.corners = p.corners.toMutableList().also { it[active] = Pt((to.x / size.width).coerceIn(0f, 1f), (to.y / size.height).coerceIn(0f, 1f)) }
                }
            } else Modifier)) {
            Image(b.asImageBitmap(), stringResource(R.string.scanned_page), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            if (crop) Canvas(Modifier.fillMaxSize()) {
                val pts = p.corners.map { Offset(it.x * size.width, it.y * size.height) }
                val path = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) }; close() }
                drawPath(path, handle.copy(alpha = 0.14f))
                drawPath(path, Color.White, style = Stroke(5.dp.toPx()))   // a white edge, for a dark table behind the page
                drawPath(path, handle, style = Stroke(3.dp.toPx()))
                pts.forEachIndexed { i, o -> drawCircle(Color.White, if (i == active) 16.dp.toPx() else 12.dp.toPx(), o); drawCircle(handle, if (i == active) 16.dp.toPx() else 12.dp.toPx(), o, style = Stroke(2.dp.toPx())) }
            }
            // Each corner is also a 48 dp target that takes focus: arrow keys move it (Shift for a larger step), and TalkBack names it.
            if (crop) p.corners.forEachIndexed { i, c ->
                Box(Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((c.x * size.width - 24.dp.toPx()).toInt(), (c.y * size.height - 24.dp.toPx()).toInt()) }
                    .size(48.dp)
                    .onFocusChanged { if (it.isFocused) active = i else if (active == i) active = -1 }
                    .onKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                        val st = if (e.isShiftPressed) 0.05f else 0.01f
                        val (dx, dy) = when (e.key) {
                            Key.DirectionLeft -> -st to 0f; Key.DirectionRight -> st to 0f
                            Key.DirectionUp -> 0f to -st; Key.DirectionDown -> 0f to st
                            else -> return@onKeyEvent false
                        }
                        val k = p.corners[i]
                        p.corners = p.corners.toMutableList().also { it[i] = Pt((k.x + dx).coerceIn(0f, 1f), (k.y + dy).coerceIn(0f, 1f)) }
                        true
                    }
                    .focusable()
                    .semantics { contentDescription = cornerNames[i]; stateDescription = moveHint })
            }
            // The magnified view while a corner moves. The core puts the corner under its cross, and the view away from the finger.
            if (crop && active >= 0) {
                val c = p.corners[active]
                val image = remember(b) { b.asImageBitmap() }
                Canvas(Modifier.fillMaxSize()) {
                    val l = documents.core.scanLoupe(c.x, c.y, size.width.toFloat(), size.height.toFloat(), 132.dp.toPx(), 12.dp.toPx(), 28.dp.toPx(), LOUPE_ZOOM)
                    val r = l.size / 2f
                    val middle = Offset(l.left + r, l.top + r)
                    val circle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(middle, r)) }
                    clipPath(circle) {
                        drawRect(Color.Black)   // next to the picture
                        withTransform({ translate(l.left + l.pictureLeft, l.top + l.pictureTop); scale(l.pictureWidth / b.width, l.pictureHeight / b.height, Offset.Zero) }) { drawImage(image) }
                    }
                    drawCircle(handle, r + 1.5.dp.toPx(), middle, style = Stroke(1.dp.toPx()))   // for a white page
                    drawCircle(Color.White, r, middle, style = Stroke(3.dp.toPx()))
                    val arm = 14.dp.toPx()
                    for ((colour, w) in listOf(Color.White to 4.dp.toPx(), handle to 2.dp.toPx())) {
                        drawLine(colour, middle - Offset(arm, 0f), middle + Offset(arm, 0f), w)
                        drawLine(colour, middle - Offset(0f, arm), middle + Offset(0f, arm), w)
                    }
                }
            }
        } }
    }
}

/** How much larger than the page on the screen the magnified view of the crop is. */
private const val LOUPE_ZOOM = 2.5f

/** The system's "new contact" screen with the card's details filled in. Nothing is saved until the user saves it there. */
private fun contactIntent(c: CardContact): android.content.Intent {
    return android.content.Intent(android.provider.ContactsContract.Intents.Insert.ACTION).apply {
        type = android.provider.ContactsContract.RawContacts.CONTENT_TYPE
        c.name?.let { putExtra(android.provider.ContactsContract.Intents.Insert.NAME, it) }
        c.company?.let { putExtra(android.provider.ContactsContract.Intents.Insert.COMPANY, it) }
        c.title?.let { putExtra(android.provider.ContactsContract.Intents.Insert.JOB_TITLE, it) }
        c.phones.getOrNull(0)?.let { putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, it) }
        c.phones.getOrNull(1)?.let { putExtra(android.provider.ContactsContract.Intents.Insert.SECONDARY_PHONE, it) }
        c.phones.getOrNull(2)?.let { putExtra(android.provider.ContactsContract.Intents.Insert.TERTIARY_PHONE, it) }
        c.emails.getOrNull(0)?.let { putExtra(android.provider.ContactsContract.Intents.Insert.EMAIL, it) }
        c.emails.getOrNull(1)?.let { putExtra(android.provider.ContactsContract.Intents.Insert.SECONDARY_EMAIL, it) }
        c.website?.let { putExtra(android.provider.ContactsContract.Intents.Insert.NOTES, it) }
    }
}
