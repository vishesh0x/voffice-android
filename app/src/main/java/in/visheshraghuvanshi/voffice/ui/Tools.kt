package `in`.visheshraghuvanshi.voffice.ui

import androidx.annotation.StringRes
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.saveable.rememberSaveable
import `in`.visheshraghuvanshi.voffice.prefs
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.ClipEntry
import android.content.ClipData
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.office.*
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalKindColors
import java.io.File
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.res.pluralStringResource
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.kindOf
import `in`.visheshraghuvanshi.voffice.office.readDoc

enum class Tool(
    @StringRes val title: Int, @StringRes val sub: Int, val icon: ImageVector,
    val multi: Boolean = false, val images: Boolean = false, val range: Boolean = false, val password: Boolean = false, val text: Boolean = false,
    val convert: Boolean = false,
) {
    MERGE(R.string.merge, R.string.merge_sub, Icons.AutoMirrored.Rounded.CallMerge, multi = true),
    SPLIT(R.string.split, R.string.split_sub, Icons.AutoMirrored.Rounded.CallSplit, range = true),
    EXTRACT(R.string.extract_pages, R.string.extract_pages_sub, Icons.Rounded.ContentCut, range = true),
    DELETE(R.string.delete_pages, R.string.delete_pages_sub, Icons.Rounded.DeleteSweep, range = true),
    ROTATE(R.string.rotate, R.string.rotate_sub, Icons.AutoMirrored.Rounded.RotateRight),
    COMPRESS(R.string.compress, R.string.compress_sub, Icons.Rounded.Compress),
    PROTECT(R.string.protect, R.string.protect_sub, Icons.Rounded.Lock, password = true),
    UNLOCK(R.string.unlock, R.string.unlock_sub, Icons.Rounded.LockOpen, password = true),
    WATERMARK(R.string.watermark, R.string.watermark_sub, Icons.Rounded.WaterDrop, text = true),
    NUMBERS(R.string.page_numbers, R.string.page_numbers_sub, Icons.Rounded.Tag),
    IMAGES_TO_PDF(R.string.images_to_pdf, R.string.images_to_pdf_sub_tool, Icons.Rounded.PhotoLibrary, multi = true, images = true),
    TO_IMAGES(R.string.pdf_to_images, R.string.pdf_to_images_sub, Icons.Rounded.Image),
    TEXT(R.string.extract_text, R.string.extract_text_sub, Icons.AutoMirrored.Rounded.Article, password = true),
    CONVERT(R.string.convert_to_pdf, R.string.convert_to_pdf_sub, Icons.Rounded.PictureAsPdf, convert = true),
    CROP(R.string.crop_pages, R.string.crop_pages_sub, Icons.Rounded.Crop, range = true),
    PROPERTIES(R.string.pdf_properties, R.string.pdf_properties_sub, Icons.Rounded.Info),
    TO_WORD(R.string.pdf_to_word, R.string.pdf_to_word_sub, Icons.Rounded.Description, password = true),
    TO_EXCEL(R.string.pdf_to_excel, R.string.pdf_to_excel_sub, Icons.Rounded.TableChart, password = true),
    COMPARE(R.string.compare_pdfs, R.string.compare_pdfs_sub, Icons.Rounded.Difference, multi = true),
    TO_PPTX(R.string.pdf_to_pptx, R.string.pdf_to_pptx_sub, Icons.Rounded.Slideshow, password = true),
    TO_EPUB(R.string.pdf_to_epub, R.string.pdf_to_epub_sub, Icons.AutoMirrored.Rounded.Article, password = true),
    BATES(R.string.bates_numbering, R.string.bates_numbering_sub, Icons.Rounded.Numbers, text = true),
    HEADER_FOOTER(R.string.header_footer_pdf, R.string.header_footer_pdf_sub, Icons.Rounded.Tag, text = true),
    SPLIT_EVERY(R.string.split_every, R.string.split_every_sub, Icons.AutoMirrored.Rounded.CallSplit, range = true),
    OPTIMIZE(R.string.optimize_pdf, R.string.optimize_pdf_sub, Icons.Rounded.Compress),
    VERIFY_SIG(R.string.verify_signatures, R.string.verify_signatures_sub, Icons.Rounded.CheckCircle),
    SIGN(R.string.sign_pdf, R.string.sign_pdf_sub, Icons.Rounded.Draw),
    XFDF_EXPORT(R.string.xfdf_export, R.string.xfdf_export_sub, Icons.Rounded.UploadFile),
    XFDF_IMPORT(R.string.xfdf_import, R.string.xfdf_import_sub, Icons.Rounded.Download),
    PDFA(R.string.pdfa_convert, R.string.pdfa_convert_sub, Icons.Rounded.Verified),
}

/** Tools whose password field is only for protected PDFs. */
private val OptionalPassword = setOf(Tool.TEXT, Tool.TO_WORD, Tool.TO_EXCEL, Tool.TO_PPTX, Tool.TO_EPUB)

/** Settings of the tools that need more than the common fields: crop margins (left, top, right, bottom) and document properties. */
class ToolExtra(val margins: List<Float> = listOf(0f, 0f, 0f, 0f), val meta: List<String> = listOf("", "", "", ""))

/** Options of the round-2 PDF tools (protect permissions, Bates/header placement, signing, XFDF, PDF/A). */
class PdfToolOptions(
    var ownerPw: String = "", var aes256: Boolean = true,
    var allowed: PdfPermissions = PdfPermissions.ALL,
    var place: Int = 5, var batesStart: String = "1", var batesDigits: String = "6", var batesSuffix: String = "",
    var footerText: String = "{page} / {pages}", var headerPlace: Int = 1, var footerPlace: Int = 4, var hfSize: Int = 1,
    var identity: SignIdentityStore.Stored? = null, var identityPw: String = "",
    var signReason: String = "", var signLocation: String = "", var signPage: String = "",
    var signPlace: Int = 0, var signVisible: Boolean = true, var signPicture: Boolean = true,
    var xfdfUri: Uri? = null, var pdfaCheckOnly: Boolean = false,
)

private data class Card(val id: String, @StringRes val title: Int, @StringRes val sub: Int, val icon: ImageVector)
private val Sections = listOf(
    R.string.section_organize to listOf(Card("organize", R.string.organize_pages, R.string.organize_pages_sub, Icons.Rounded.ViewModule)) + listOf(Tool.MERGE, Tool.SPLIT, Tool.SPLIT_EVERY, Tool.EXTRACT, Tool.DELETE, Tool.ROTATE, Tool.CROP).map { Card(it.name, it.title, it.sub, it.icon) },
    R.string.section_edit_protect to listOf(Card("annotate", R.string.draw_sign, R.string.annotate_sub, Icons.Rounded.Draw), Card("form", R.string.fill_form, R.string.fill_form_sub, Icons.Rounded.EditNote), Card("redact", R.string.redact, R.string.redact_sub, Icons.Rounded.VisibilityOff)) + listOf(Tool.WATERMARK, Tool.NUMBERS, Tool.HEADER_FOOTER, Tool.PROTECT, Tool.UNLOCK, Tool.SIGN, Tool.COMPARE).map { Card(it.name, it.title, it.sub, it.icon) },
    R.string.section_convert_export to listOf(Tool.IMAGES_TO_PDF, Tool.TO_IMAGES, Tool.TEXT, Tool.TO_WORD, Tool.TO_EXCEL, Tool.TO_PPTX, Tool.TO_EPUB, Tool.CONVERT, Tool.COMPRESS).map { Card(it.name, it.title, it.sub, it.icon) },
    // Expert tools last, so the common ones are not lost among 15 cards (PDF/A, XFDF and Bates are words most people do not know).
    R.string.section_advanced to listOf(Tool.OPTIMIZE, Tool.BATES, Tool.VERIFY_SIG, Tool.XFDF_EXPORT, Tool.XFDF_IMPORT, Tool.PDFA, Tool.PROPERTIES).map { Card(it.name, it.title, it.sub, it.icon) },
)

@Composable
fun ToolsScreen(onTool: (String, Uri?) -> Unit, onScan: () -> Unit) {
    val ctx = LocalContext.current
    val scanEnabled = LocalScanEnabled.current
    val scroll = screenBarScroll()
    var pendingId by remember { mutableStateOf<String?>(null) }
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pendingId; pendingId = null
        if (uri != null && id != null) { ctx.persistRead(uri); onTool(id, uri) }
    }
    val cs = MaterialTheme.colorScheme; val k = LocalKindColors.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    val recentTools by ctx.prefs.recentTools.collectAsState(emptyList())
    fun use(c: Card) {
        scope.launch { ctx.prefs.useTool(c.id) }
        if (c.id == "organize" || c.id == "annotate" || c.id == "form" || c.id == "redact") { pendingId = c.id; pdfPicker.launch(arrayOf("application/pdf")) } else onTool(c.id, null)
    }
    Scaffold(Modifier.nestedScroll(scroll.nestedScrollConnection), topBar = {
        ScreenBar(stringResource(R.string.tools), stringResource(R.string.pdf_workshop_converters_and_the), scroll,
            TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer))
    }) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.padding(pad), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, if (LocalWin.current.compact) PillClearance else 32.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (scanEnabled) item(span = { GridItemSpan(maxLineSpan) }) {
                // The one emphasised tool: the scanner, with the vermilion accent and a serif title.
                HairCard(onClick = onScan) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(cs.tertiary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.DocumentScanner, null, Modifier.size(28.dp), tint = cs.onTertiary)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.scan_to_pdf), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(R.string.camera_or_gallery_crop_filters), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = cs.onSurfaceVariant)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }, key = "search") {
                SearchField(query, { query = it }, Modifier.padding(top = 4.dp), placeholder = stringResource(R.string.search_tools))
            }
            // One ink per section, so related tools read as a group.
            val inks = listOf(k.pdf.color, cs.onSurface, k.doc.color, cs.onSurfaceVariant)
            val inkOf = Sections.flatMapIndexed { si, (_, cards) -> cards.map { it.id to inks[si.coerceAtMost(3)] } }.toMap()
            val all = Sections.flatMap { it.second }
            val q = query.trim()
            if (q.isNotEmpty()) {
                // Searching: one flat list of the tools whose name or line of help has the words.
                val found = all.filter { c -> ctx.getString(c.title).contains(q, true) || ctx.getString(c.sub).contains(q, true) || c.id.contains(q, true) }
                if (found.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "none") {
                    EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.no_tool_matches), stringResource(R.string.no_tool_matches_body), Modifier.padding(top = 16.dp))
                }
                else itemsIndexed(found, key = { _, c -> "f:" + c.id }) { i, c -> ToolCard(c, inkOf[c.id] ?: cs.onSurface, i, Modifier.listMotion(this)) { use(c) } }
                return@LazyVerticalGrid
            }
            // The tools used last, so a repeated job is one tap away.
            val lastUsed = recentTools.mapNotNull { id -> all.firstOrNull { it.id == id } }
            if (lastUsed.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "recent-title") { SectionTitle(stringResource(R.string.recently_used), Modifier.padding(top = 12.dp)) }
                itemsIndexed(lastUsed, key = { _, c -> "r:" + c.id }) { i, c -> ToolCard(c, inkOf[c.id] ?: cs.onSurface, i, Modifier.listMotion(this)) { use(c) } }
            }
            // Position of each tool across all sections: picks its badge shape and its place in the entrance.
            val starts = Sections.runningFold(0) { a, sec -> a + sec.second.size }
            Sections.forEachIndexed { si, (title, cards) ->
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(title), Modifier.padding(top = 12.dp)) }
                // A short last row would leave one card alone beside a gap: that card takes the rest of the row, so every row is full.
                itemsIndexed(cards, key = { _, c -> c.id }, span = { i, _ ->
                    val rest = cards.size % maxLineSpan
                    GridItemSpan(if (rest != 0 && i == cards.lastIndex) maxLineSpan - rest + 1 else 1)
                }) { i, c ->
                    ToolCard(c, inkOf[c.id] ?: cs.onSurface, starts[si] + i, Modifier) { use(c) }
                }
            }
        }
    }
}

/** A tool: its badge in the section's ink, the name and one line of help. */
@Composable
private fun ToolCard(c: Card, ink: androidx.compose.ui.graphics.Color, n: Int, modifier: Modifier, onClick: () -> Unit) {
    HairCard(onClick = onClick, modifier = modifier.fillMaxWidth().staggeredEntrance(n)) {
        // Two lines are kept for the title and for the subtitle, so every card has the same height, whatever its text.
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconTile(c.icon, ink)
            Text(stringResource(c.title), style = MaterialTheme.typography.titleSmallEmphasized, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(c.sub), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private data class Picked(val uri: Uri, val name: String, val size: Long, val pages: Int?)
private val PickedListSaver = androidx.compose.runtime.saveable.Saver<List<Picked>, ArrayList<String>>(
    save = { l -> ArrayList(l.flatMap { listOf(it.uri.toString(), it.name, it.size.toString(), (it.pages ?: -1).toString()) }) },
    restore = { a -> a.chunked(4).map { (u, n, z, p) -> Picked(Uri.parse(u), n, z.toLong(), p.toInt().takeIf { it >= 0 }) } })
private val UriListSaver = androidx.compose.runtime.saveable.Saver<List<Uri>, ArrayList<String>>(
    save = { l -> ArrayList(l.map { it.toString() }) }, restore = { a -> a.map { Uri.parse(it) } })

@Composable
fun ToolScreen(tool: Tool, initial: Uri?, onBack: () -> Unit, onOpen: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    // The chosen files and the typed options are kept through a rotation, a fold or a theme change (all of it was lost).
    var inputs by rememberSaveable(stateSaver = PickedListSaver) { mutableStateOf(listOf<Picked>()) }
    var range by rememberSaveable { mutableStateOf("") }
    val pwField = androidx.compose.foundation.text.input.rememberTextFieldState()
    val pw = pwField.text.toString()
    // Only the watermark starts with a word (translated); Bates and Header & footer start empty, so a Bates run no longer stamps
    // "CONFIDENTIAL000001" when the field is left as it was.
    val wmDefault = stringResource(R.string.watermark_default)
    var wm by rememberSaveable(tool) { mutableStateOf(if (tool == Tool.WATERMARK) wmDefault else "") }
    // The option row's default: "medium" for compression, but "rotate right" (not 180°) for rotation.
    var choice by rememberSaveable { mutableIntStateOf(if (tool == Tool.ROTATE) 0 else 1) }
    var flatten by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var results by rememberSaveable(stateSaver = UriListSaver) { mutableStateOf(listOf<Uri>()) }
    var textOut by remember { mutableStateOf<String?>(null) }
    var margins by remember { mutableStateOf(listOf(0.05f, 0.05f, 0.05f, 0.05f)) }
    var meta by remember { mutableStateOf(listOf("", "", "", "")) }
    val opts = remember { PdfToolOptions() }
    var optsTick by remember { mutableIntStateOf(0) }   // bumped when an option changes, to recompose the panels
    fun bump() { optsTick++ }

    suspend fun pick(uris: List<Uri>) {
        val list = withContext(Dispatchers.IO) {
            uris.map { u -> ctx.persistRead(u); val m = ctx.queryMeta(u)
                Picked(u, m.name, m.size, if (!tool.images && !tool.convert) runCatching { ctx.pdfPageCount(u) }.getOrNull() else null) }
        }
        inputs = if (tool.multi) inputs + list else list.take(1)
        results = emptyList(); error = null; message = null
        if (tool == Tool.PROPERTIES) inputs.firstOrNull()?.let { p ->
            val m = withContext(Dispatchers.IO) { runCatching { PdfOps.metadata(ctx, p.uri) }.getOrDefault(emptyMap()) }
            meta = listOf(m["Title"].orEmpty(), m["Author"].orEmpty(), m["Subject"].orEmpty(), m["Keywords"].orEmpty())
        }
    }
    LaunchedEffect(initial) { if (inputs.isEmpty()) initial?.let { pick(listOf(it)) } }   // not again after a rotation (the file is kept)

    val mimes = when { tool.images -> arrayOf("image/*"); tool.convert -> arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword", "application/vnd.oasis.opendocument.text", "application/rtf", "text/rtf", "text/plain", "text/markdown", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/vnd.ms-powerpoint", "application/vnd.oasis.opendocument.presentation", "application/octet-stream"); else -> arrayOf("application/pdf") }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) scope.launch { pick(l) } }
    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { pick(listOf(u)) } }

    fun run() {
        scope.launch {
            busy = true; error = null; message = null; results = emptyList(); textOut = null
            try {
                val outs = withContext(Dispatchers.IO) { execute(ctx, tool, inputs, range, pw, wm, choice, flatten, ToolExtra(margins, meta), opts) { message = it; if (it.startsWith("TEXT\n")) textOut = it.removePrefix("TEXT\n") }.map { f -> ctx.publish(f) } }
                results = outs
            } catch (e: Throwable) {
                error = when {
                    e is PasswordRequired || e.message?.contains("password protected", ignoreCase = true) == true -> ctx.getString(R.string.pdf_password_protected)
                    else -> ctx.failureText(e, ctx.getString(R.string.something_went_wrong))
                }
            } finally { busy = false }
        }
    }

    val ready = inputs.isNotEmpty() && (!tool.password || tool in OptionalPassword || pw.isNotEmpty() || (tool == Tool.PROTECT && opts.ownerPw.isNotEmpty())) && (!tool.text || tool == Tool.BATES || wm.isNotBlank() || (tool == Tool.HEADER_FOOTER && opts.footerText.isNotBlank())) && (!tool.range || tool == Tool.SPLIT || tool == Tool.CROP || range.isNotBlank()) && (tool != Tool.COMPARE || inputs.size == 2) && (tool != Tool.SIGN || opts.identity != null) && (tool != Tool.XFDF_IMPORT || opts.xfdfUri != null) && !busy

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(tool.title), Modifier.screenTitle(), style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = { ExIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } })
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            // After a run the error or the result is brought into view: on a long form (Protect, Sign, Header & footer) it came
            // below the fold, and the only sign of the end was the button going back to its label.
            val scroll = rememberScrollState()
            LaunchedEffect(results, error, textOut) {
                if (results.isNotEmpty() || error != null || textOut != null) { androidx.compose.runtime.withFrameNanos { }; scroll.animateScrollTo(scroll.maxValue) }
            }
            Column(Modifier.widthIn(max = 680.dp).verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(tool.sub), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

                HairCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (inputs.isEmpty()) Text(if (tool.images) stringResource(R.string.no_images_chosen) else stringResource(R.string.no_file_chosen), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inputs.forEachIndexed { i, p ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (tool.images) Icons.Rounded.Image else Icons.Rounded.PictureAsPdf, null, Modifier.padding(end = 12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall.asName())
                                    Text(listOfNotNull(p.pages?.let { pluralStringResource(R.plurals.pages_n, it, it) }, if (p.size > 0) niceSize(p.size) else null).joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                                }
                                if (tool.multi && inputs.size > 1) {
                                    ExIconButton(onClick = { if (i > 0) inputs = inputs.toMutableList().also { it.add(i - 1, it.removeAt(i)) } }, enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.move_up)) }
                                    ExIconButton(onClick = { if (i < inputs.lastIndex) inputs = inputs.toMutableList().also { it.add(i + 1, it.removeAt(i)) } }, enabled = i < inputs.lastIndex) { Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.move_down)) }
                                }
                                ExIconButton(onClick = { inputs = inputs.filterIndexed { k, _ -> k != i } }) { Icon(Icons.Rounded.Close, stringResource(R.string.remove_x, p.name)) }
                            }
                        }
                        ExTonalButton(onClick = { if (tool.multi) multiPicker.launch(mimes) else singlePicker.launch(mimes) }) {
                            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(if (inputs.isEmpty()) (if (tool.multi) stringResource(R.string.choose_files) else stringResource(R.string.choose_a_file)) else if (tool.multi) stringResource(R.string.add_more) else stringResource(R.string.choose_another))
                        }
                    }
                }

                if (tool.range) OutlinedTextField(range, { range = it }, Modifier.fillMaxWidth(), label = { Text(when (tool) { Tool.SPLIT -> stringResource(R.string.ranges_blank_all); Tool.CROP -> stringResource(R.string.pages_blank_all); Tool.SPLIT_EVERY -> stringResource(R.string.split_every_hint); else -> stringResource(R.string.pages_example) }) },
                    supportingText = { inputs.firstOrNull()?.pages?.let { Text(pluralStringResource(R.plurals.doc_has_pages, it, it)) } }, singleLine = true)
                if (tool == Tool.ROTATE) ConnectedChoice(listOf(stringResource(R.string.rot_right), "180°", stringResource(R.string.rot_left)), choice.coerceIn(0, 2), { choice = it })
                if (tool == Tool.COMPRESS) ConnectedChoice(listOf(stringResource(R.string.smallest), stringResource(R.string.balanced), stringResource(R.string.best_quality)), choice.coerceIn(0, 2), { choice = it })
                if (tool == Tool.TO_IMAGES) ConnectedChoice(listOf("JPEG", "PNG"), choice.coerceIn(0, 1), { choice = it })
                if (tool.text) OutlinedTextField(wm, { wm = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(when (tool) {
                    Tool.BATES -> R.string.bates_prefix_hint; Tool.HEADER_FOOTER -> R.string.header_text; else -> R.string.watermark_text })) })
                if (tool.password) OutlinedSecureTextField(pwField, Modifier.fillMaxWidth(), label = { Text(if (tool in OptionalPassword) stringResource(R.string.password_if_protected) else stringResource(R.string.password)) },
                    textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (tool == Tool.CROP) CropMargins(inputs.firstOrNull()?.uri, margins) { margins = it }
                if (tool == Tool.PROPERTIES && inputs.isNotEmpty()) {
                    val labels = listOf(R.string.prop_title, R.string.prop_author, R.string.prop_subject, R.string.prop_keywords)
                    labels.forEachIndexed { i, l ->
                        OutlinedTextField(meta[i], { v -> meta = meta.toMutableList().also { it[i] = v } }, Modifier.fillMaxWidth(), label = { Text(stringResource(l)) }, singleLine = true)
                    }
                }
                if (tool == Tool.COMPARE && inputs.size > 2) Text(stringResource(R.string.compare_two_only), color = MaterialTheme.colorScheme.error)
                if (tool == Tool.COMPRESS) {
                    Row(Modifier.toggleable(flatten, role = Role.Switch, onValueChange = { flatten = it }), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.flatten_pages_to_images), style = MaterialTheme.typography.titleSmall)
                            Text(if (flatten) stringResource(R.string.flatten_on_hint) else stringResource(R.string.flatten_off_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BoxSwitch(flatten, null)
                    }
                }

                if (optsTick >= 0) PdfToolPanels(tool, opts, ::bump)
                ExButton(onClick = { run() }, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (busy) stringResource(R.string.working) else stringResource(tool.title)) }
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                // Polite live regions, so TalkBack says that the run failed or finished.
                error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error) }
                message?.takeIf { !it.startsWith("TEXT\n") }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

                textOut?.let { t ->
                    HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t.take(6000) + if (t.length > 6000) "\n…" else "", style = MaterialTheme.typography.bodyMedium)
                        ExOutlinedButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("text", t))) } }) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.copy_all_text)) }
                    } }
                }
                results.forEachIndexed { i, u ->
                    // Name and size are read off the main thread, and the name has its own line above the buttons (it was squeezed to a few letters).
                    val m by produceState<`in`.visheshraghuvanshi.voffice.core.Meta?>(null, u) { value = withContext(Dispatchers.IO) { runCatching { ctx.queryMeta(u) }.getOrNull() } }
                    HairCard(if (i == 0) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier, container = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.CheckCircle, null)
                                Column(Modifier.weight(1f)) {
                                    Text(m?.name.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                    m?.let { Text(niceSize(it.size), style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                ExTextButton(onClick = { ctx.share(u) }) { Text(stringResource(R.string.share)) }
                                ExButton(onClick = { onOpen(u) }) { Text(stringResource(R.string.open)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun execute(ctx: android.content.Context, tool: Tool, inputs: List<Picked>, range: String, pw: String, wm: String, choice: Int, flatten: Boolean, extra: ToolExtra, opts: PdfToolOptions, report: (String) -> Unit): List<File> {
    val dir = ctx.libraryDir()
    val first = inputs.firstOrNull()?.uri
    val base = inputs.firstOrNull()?.name?.substringBeforeLast('.') ?: ctx.getString(R.string.name_document)
    // Every file this run creates, so a failure part-way (a damaged page, a wrong password, a full disk) leaves nothing half-written behind.
    val made = mutableListOf<File>()
    fun fresh(name: String) = uniqueFile(dir, name).also { made += it }
    fun out(suffix: String) = fresh("$base $suffix.pdf")
    try { return when (tool) {
        Tool.MERGE -> { require(inputs.size >= 2) { ctx.getString(R.string.choose_two_pdfs) }; listOf(PdfOps.merge(ctx, inputs.map { it.uri }, fresh(ctx.getString(R.string.merged_file_name) + ".pdf"))) }
        Tool.SPLIT, Tool.EXTRACT, Tool.DELETE -> {
            val src = first!!
            val n = ctx.pdfPageCount(src, pw.ifEmpty { null })
            val ranges = if (tool == Tool.SPLIT && range.isBlank()) (0 until n).map { it..it } else parseRanges(range, n) ?: error(ctx.getString(R.string.pages_range_error, n))
            val key = pw.ifEmpty { null }
            when (tool) {
                Tool.SPLIT -> ranges.mapIndexed { i, r -> PdfOps.subset(ctx, src, r.toList(), out("(part ${i + 1})"), key) }.also { report(ctx.resources.getQuantityString(R.plurals.created_n_files, it.size, it.size)) }
                Tool.EXTRACT -> listOf(PdfOps.subset(ctx, src, ranges.flatMap { it.toList() }, out("(pages)"), key))
                else -> { val del = ranges.flatMap { it.toList() }.toSet(); val keep = (0 until n).filter { it !in del }
                    require(keep.isNotEmpty()) { ctx.getString(R.string.delete_every_page) }; listOf(PdfOps.subset(ctx, src, keep, out("(edited)"), key)) }
            }
        }
        Tool.ROTATE -> listOf(PdfOps.rotateAll(ctx, first!!, intArrayOf(90, 180, 270)[choice.coerceIn(0, 2)], out("(rotated)")))
        Tool.COMPRESS -> { val o = PdfOps.compress(ctx, first!!, choice.coerceIn(0, 2), flatten, out("(compressed)"))
            if (inputs[0].size > 0 && o.length() >= inputs[0].size) { o.delete(); report(ctx.getString(R.string.already_optimised, niceSize(inputs[0].size))); emptyList() }
            else { report("${niceSize(inputs[0].size)} → ${niceSize(o.length())}"); listOf(o) } }
        Tool.PROTECT -> listOf(PdfOps.protectWith(ctx, first!!, pw, opts.ownerPw, opts.allowed, out("(locked)"), opts.aes256))
        Tool.UNLOCK -> listOf(PdfOps.unlock(ctx, first!!, pw, out("(unlocked)")))
        Tool.WATERMARK -> listOf(PdfOps.watermark(ctx, first!!, wm.trim(), out("(watermarked)")))
        Tool.NUMBERS -> listOf(PdfOps.pageNumbers(ctx, first!!, out("(numbered)")))
        Tool.IMAGES_TO_PDF -> listOf(PdfOps.imagesToPdf(ctx, inputs.map { it.uri }, fresh("Images.pdf")))
        Tool.TO_IMAGES -> { val n = PdfOps.toImages(ctx, first!!, base, choice == 1); report(ctx.resources.getQuantityString(R.plurals.saved_n_images, n, n, APP_FOLDER)); emptyList() }
        Tool.TEXT -> { val t = PdfOps.text(ctx, first!!, pw.ifEmpty { null }); report("TEXT\n$t")
            listOf(fresh("$base.txt").also { it.writeText(t) }) }
        Tool.CROP -> {
            val pages = if (range.isBlank()) emptyList() else ctx.pdfPageCount(first!!).let { n -> (parseRanges(range, n) ?: error(ctx.getString(R.string.pages_range_error, n))).flatMap { it.toList() }.distinct() }
            val (l, t, r, b) = extra.margins
            listOf(PdfOps.crop(ctx, first!!, pages, l, t, r, b, out("(cropped)")))
        }
        Tool.PROPERTIES -> { val (t, a, s, k) = extra.meta.map { it.trim() }; listOf(PdfOps.setMetadata(ctx, first!!, t, a, s, k, out("(edited)"))) }
        Tool.TO_WORD -> {
            val texts = PdfOps.pageTexts(ctx, first!!, pw.ifEmpty { null })
            if (texts.all { it.isBlank() }) error(ctx.getString(R.string.pdf_no_text))
            listOf(fresh("$base.docx").also { f -> f.outputStream().use { Docx.write(PdfConvert.toDoc(texts), it) } })
        }
        Tool.TO_EXCEL -> {
            val rows = PdfOps.pageRows(ctx, first!!, pw.ifEmpty { null })
            if (rows.all { it.isEmpty() }) error(ctx.getString(R.string.pdf_no_text))
            listOf(fresh("$base.xlsx").also { it.writeBytes(RustCore.writeXlsx(PdfConvert.toWorkbook(rows))) })
        }
        Tool.COMPARE -> {
            require(inputs.size == 2) { ctx.getString(R.string.compare_two_only) }
            val a = PdfOps.pageTexts(ctx, inputs[0].uri); val b = PdfOps.pageTexts(ctx, inputs[1].uri)
            val diff = PdfConvert.compare(a, b)
            val text = PdfConvert.report(diff, inputs[0].name, inputs[1].name)
            report("TEXT\n$text")
            listOf(fresh("Comparison.txt").also { it.writeText(text) })
        }
        Tool.TO_PPTX -> {
            val texts = PdfOps.pageTexts(ctx, first!!, pw.ifEmpty { null })
            if (texts.all { it.isBlank() }) error(ctx.getString(R.string.pdf_no_text))
            listOf(fresh("$base.pptx").also { f -> f.outputStream().use { Pptx.write(PdfConvert.toDeck(texts), it) } })
        }
        Tool.TO_EPUB -> listOf(PdfOps.toEpub(ctx, first!!, base, "", java.util.Locale.getDefault().language, fresh("$base.epub"), pw.ifEmpty { null }))
        Tool.BATES -> {
            val places = MutableList(6) { "" }; places[opts.place.coerceIn(0, 5)] = "{bates}"
            listOf(PdfOps.headerFooter(ctx, first!!, HeaderFooterSpec(places = places,
                batesPrefix = wm.trim(), batesSuffix = opts.batesSuffix,
                batesStart = opts.batesStart.toLongOrNull() ?: 1,
                batesDigits = (opts.batesDigits.toIntOrNull() ?: 6).coerceIn(1, 12)), out("(bates)")))
        }
        Tool.HEADER_FOOTER -> {
            val places = MutableList(6) { "" }
            places[opts.headerPlace.coerceIn(0, 5)] = wm.trim()
            val fp = opts.footerPlace.coerceIn(0, 5)
            places[fp] = if (places[fp].isBlank()) opts.footerText.trim() else places[fp] + "  " + opts.footerText.trim()
            listOf(PdfOps.headerFooter(ctx, first!!, HeaderFooterSpec(places = places,
                size = floatArrayOf(8f, 10f, 13f)[opts.hfSize.coerceIn(0, 2)],
                date = java.text.DateFormat.getDateInstance().format(java.util.Date())), out("(header-footer)")))
        }
        Tool.SPLIT_EVERY -> {
            val every = range.trim().toIntOrNull()?.takeIf { it > 0 } ?: error(ctx.getString(R.string.split_every_hint))
            PdfOps.splitEvery(ctx, first!!, every, dir, base, pw.ifEmpty { null })
                .also { made += it; report(ctx.resources.getQuantityString(R.plurals.created_n_files, it.size, it.size)) }
        }
        Tool.OPTIMIZE -> { val o = PdfOps.optimize(ctx, first!!, out("(optimized)"))
            report("${niceSize(inputs[0].size)} → ${niceSize(o.length())}"); listOf(o) }
        Tool.VERIFY_SIG -> {
            val reports = PdfOps.verifySignatures(ctx, first!!)
            val text = if (reports.isEmpty()) ctx.getString(R.string.no_signatures) else reports.joinToString("\n\n") { r ->
                val lines = mutableListOf<String>()
                lines += (if (r.valid) "✓ " else "✗ ") + r.signer.ifBlank { r.fieldName }
                if (r.email.isNotBlank()) lines += r.email
                if (r.signingTime.isNotBlank()) lines += ctx.getString(R.string.sig_signed_at, r.signingTime)
                if (r.page >= 0) lines += ctx.getString(R.string.page_n, r.page + 1)
                if (r.reason.isNotBlank()) lines += ctx.getString(R.string.sig_reason, r.reason)
                if (r.location.isNotBlank()) lines += ctx.getString(R.string.sig_location, r.location)
                lines += when {
                    r.problem.isNotBlank() -> ctx.getString(R.string.sig_problem, r.problem)
                    !r.digestOk -> ctx.getString(R.string.sig_changed)
                    !r.signatureOk -> ctx.getString(R.string.sig_bad_signature)
                    r.laterChanges -> ctx.getString(R.string.sig_later_changes)
                    !r.coversWholeFile -> ctx.getString(R.string.sig_partial_coverage)
                    else -> ctx.getString(R.string.sig_intact)
                }
                if (r.selfSigned) lines += ctx.getString(R.string.sig_self_signed)
                // SHA-1 is broken for collisions: someone can make a second document with the same digest.
                if (r.digestAlgorithm.equals("SHA-1", ignoreCase = true)) lines += ctx.getString(R.string.sig_weak_sha1)
                r.cert?.let { c ->
                    if (c.issuerCn.isNotBlank()) lines += ctx.getString(R.string.sig_issuer, c.issuerCn)
                    if (c.notAfter.isNotBlank()) lines += ctx.getString(R.string.cert_valid_until, c.notAfter.substringBefore(' '))
                    if (c.fingerprintHex.isNotBlank()) lines += "SHA-256: " + c.fingerprintHex.chunked(8).joinToString(" ")
                }
                if (r.signatureAlgorithm.isNotBlank()) lines += r.signatureAlgorithm + " · " + r.digestAlgorithm
                lines.joinToString("\n")
            }
            report("TEXT\n$text")
            emptyList()
        }
        Tool.SIGN -> {
            val stored = opts.identity ?: error(ctx.getString(R.string.no_identity_yet))
            val identity = SignIdentityStore.unlock(ctx, stored, opts.identityPw)
            try {
                val pages = ctx.pdfPageCount(first!!)
                val page = (opts.signPage.toIntOrNull()?.minus(1) ?: (pages - 1)).coerceIn(0, (pages - 1).coerceAtLeast(0))
                val rect = if (!opts.signVisible) null else when (opts.signPlace) {
                    1 -> NRect(0.04f, 0.84f, 0.46f, 0.96f)
                    2 -> NRect(0.54f, 0.04f, 0.96f, 0.16f)
                    3 -> NRect(0.04f, 0.04f, 0.46f, 0.16f)
                    else -> NRect(0.54f, 0.84f, 0.96f, 0.96f)
                }
                val picture = if (opts.signVisible && opts.signPicture)
                    SavedSignatures.list(ctx).firstOrNull()?.let { SavedSignatures.load(it) }?.let { PdfOps.signaturePicture(it) }
                else null
                listOf(PdfOps.sign(ctx, first, identity, SignOptions(page = page, rect = rect,
                    reason = opts.signReason.trim(), location = opts.signLocation.trim(),
                    contact = stored.email, picture = picture), out("(signed)")))
            } finally { identity.keyDer.fill(0) }
        }
        Tool.XFDF_EXPORT -> listOf(fresh("$base.xfdf").also { it.writeText(PdfOps.exportXfdf(ctx, first!!)) })
        Tool.XFDF_IMPORT -> listOf(PdfOps.importXfdf(ctx, first!!, opts.xfdfUri ?: error(ctx.getString(R.string.no_xfdf_chosen)), out("(comments)")))
        Tool.PDFA -> {
            if (opts.pdfaCheckOnly) {
                report("TEXT\n" + pdfaText(ctx, PdfOps.pdfaReport(ctx, first!!)))
                emptyList()
            } else {
                val o = out("(PDF-A)")
                val r = PdfOps.convertPdfa(ctx, first!!, base, "", o)
                report("TEXT\n" + pdfaText(ctx, r))
                listOf(o)
            }
        }
        Tool.CONVERT -> inputs.map { p ->
            val o = fresh(p.name.substringBeforeLast('.') + ".pdf")
            o.outputStream().use { os ->
                val format = Formats.detect(ctx, p.uri, p.name)
                when (Formats.kindOf(format)) {
                    Kind.SLIDES -> Pptx.exportPdf(when (format) {
                        "odp" -> ctx.contentResolver.openInputStream(p.uri)!!.use { Odf.readOdp(it) }
                        "ppt" -> ctx.contentResolver.openInputStream(p.uri)!!.use { it.readBytes() }.let { b -> runCatching { PptRead.read(b).first }.getOrElse { outlineToDeck(Formats.legacy { Legacy.readPpt(b) }, BThemes[0]) } }
                        else -> ctx.contentResolver.openInputStream(p.uri)!!.use { Pptx.read(it) }
                    }, os)
                    Kind.DOC -> Docx.exportPdf(Formats.readDoc(ctx, p.uri, p.name), os)
                    else -> error(ctx.getString(R.string.convert_choose_document))
                }
            }; o
        }
    } } catch (e: Throwable) { made.forEach { it.delete() }; throw e }
}

/** A PDF/A report as readable lines. */
private fun pdfaText(ctx: android.content.Context, r: PdfAReport): String {
    val lines = mutableListOf<String>()
    lines += if (r.compliant) ctx.getString(R.string.pdfa_compliant, r.part) else ctx.getString(R.string.pdfa_not_compliant)
    lines += ctx.getString(R.string.pdfa_fonts, r.fontsEmbedded, r.fontsTotal)
    if (r.unembeddedFonts.isNotEmpty()) lines += ctx.getString(R.string.pdfa_unembedded, r.unembeddedFonts.joinToString(", "))
    lines += r.issues.map { "• $it" }
    return lines.joinToString("\n")
}

/** Four margin sliders with a preview of the first chosen page and the part that stays. */
@Composable
private fun CropMargins(uri: Uri?, margins: List<Float>, onChange: (List<Float>) -> Unit) {
    val ctx = LocalContext.current
    val thumb by produceState<android.graphics.Bitmap?>(null, uri) { value = uri?.let { u -> withContext(Dispatchers.IO) { runCatching { PdfSource.thumbnail(ctx, u, 0, 360) }.getOrNull() } } }
    val cs = MaterialTheme.colorScheme
    HairCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            thumb?.let { b ->
                Box(Modifier.align(Alignment.CenterHorizontally).width(180.dp).aspectRatio(b.width.toFloat() / b.height.coerceAtLeast(1))) {
                    androidx.compose.foundation.Image(b.asImageBitmap(), null, Modifier.fillMaxSize())
                    Canvas(Modifier.fillMaxSize()) {
                        val (l, t, r, bt) = margins
                        val keep = androidx.compose.ui.geometry.Rect(size.width * l, size.height * t, size.width * (1 - r), size.height * (1 - bt))
                        val shade = cs.scrim.copy(alpha = 0.45f)
                        drawRect(shade, size = androidx.compose.ui.geometry.Size(size.width, keep.top))
                        drawRect(shade, androidx.compose.ui.geometry.Offset(0f, keep.bottom), androidx.compose.ui.geometry.Size(size.width, size.height - keep.bottom))
                        drawRect(shade, androidx.compose.ui.geometry.Offset(0f, keep.top), androidx.compose.ui.geometry.Size(keep.left, keep.height))
                        drawRect(shade, androidx.compose.ui.geometry.Offset(keep.right, keep.top), androidx.compose.ui.geometry.Size(size.width - keep.right, keep.height))
                        drawRect(cs.primary, keep.topLeft, keep.size, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    }
                }
            }
            val names = listOf(R.string.margin_left, R.string.margin_top, R.string.margin_right, R.string.margin_bottom)
            names.forEachIndexed { i, n ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(n), Modifier.width(72.dp), style = MaterialTheme.typography.labelMedium)
                    ExSlider(margins[i], { v -> onChange(margins.toMutableList().also { it[i] = v }) }, Modifier.weight(1f), 0f..0.4f)
                    Text("${(margins[i] * 100).roundToInt()}%", Modifier.width(44.dp), style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        }
    }
}

/** The six header/footer/Bates places, in [HeaderFooterSpec] order. */
@Composable
private fun placeLabels() = listOf(
    stringResource(R.string.place_top_left), stringResource(R.string.place_top_centre), stringResource(R.string.place_top_right),
    stringResource(R.string.place_bottom_left), stringResource(R.string.place_bottom_centre), stringResource(R.string.place_bottom_right))

@Composable
private fun PlaceChoice(selected: Int, onSelect: (Int) -> Unit) {
    val labels = placeLabels()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ConnectedChoice(labels.take(3), if (selected < 3) selected else -1, { onSelect(it) })
        ConnectedChoice(labels.drop(3), if (selected >= 3) selected - 3 else -1, { onSelect(it + 3) })
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        BoxSwitch(checked, null)
    }
}

/** Extra option panels for protect / Bates / header-footer / sign / XFDF import / PDF-A. */
@Composable
private fun PdfToolPanels(tool: Tool, opts: PdfToolOptions, bump: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    when (tool) {
        Tool.PROTECT -> HairCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val ownerField = androidx.compose.foundation.text.input.rememberTextFieldState(opts.ownerPw)
                LaunchedEffect(ownerField.text) { opts.ownerPw = ownerField.text.toString() }
                OutlinedSecureTextField(ownerField, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.owner_password)) },
                    supportingText = { Text(stringResource(R.string.owner_password_hint)) },
                    textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                ConnectedChoice(listOf("AES-256", "AES-128"), if (opts.aes256) 0 else 1, { opts.aes256 = it == 0; bump() })
                Text(stringResource(R.string.permissions_with_open_password), style = MaterialTheme.typography.titleSmall)
                val a = opts.allowed
                SwitchRow(stringResource(R.string.perm_print), a.print) { opts.allowed = a.copy(print = it); bump() }
                SwitchRow(stringResource(R.string.perm_print_high), a.printHigh) { opts.allowed = a.copy(printHigh = it); bump() }
                SwitchRow(stringResource(R.string.perm_copy), a.copy) { opts.allowed = a.copy(copy = it); bump() }
                SwitchRow(stringResource(R.string.perm_edit), a.edit) { opts.allowed = a.copy(edit = it); bump() }
                SwitchRow(stringResource(R.string.perm_annotate), a.annotate) { opts.allowed = a.copy(annotate = it); bump() }
                SwitchRow(stringResource(R.string.perm_fill_forms), a.fillForms) { opts.allowed = a.copy(fillForms = it); bump() }
                SwitchRow(stringResource(R.string.perm_assemble), a.assemble) { opts.allowed = a.copy(assemble = it); bump() }
            }
        }
        Tool.BATES -> HairCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.bates_place), style = MaterialTheme.typography.titleSmall)
                PlaceChoice(opts.place) { opts.place = it; bump() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(opts.batesStart, { opts.batesStart = it.filter { c -> c.isDigit() || c == '-' }; bump() },
                        Modifier.weight(1f), label = { Text(stringResource(R.string.bates_start)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(opts.batesDigits, { opts.batesDigits = it.filter { c -> c.isDigit() }; bump() },
                        Modifier.weight(1f), label = { Text(stringResource(R.string.bates_digits)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(opts.batesSuffix, { opts.batesSuffix = it; bump() },
                        Modifier.weight(1f), label = { Text(stringResource(R.string.bates_suffix)) }, singleLine = true)
                }
            }
        }
        Tool.HEADER_FOOTER -> HairCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(opts.footerText, { opts.footerText = it; bump() }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.footer_text)) },
                    supportingText = { Text(stringResource(R.string.header_footer_tokens)) }, singleLine = true)
                Text(stringResource(R.string.header_place), style = MaterialTheme.typography.titleSmall)
                PlaceChoice(opts.headerPlace) { opts.headerPlace = it; bump() }
                Text(stringResource(R.string.footer_place), style = MaterialTheme.typography.titleSmall)
                PlaceChoice(opts.footerPlace) { opts.footerPlace = it; bump() }
                ConnectedChoice(listOf(stringResource(R.string.size_small), stringResource(R.string.size_medium), stringResource(R.string.size_large)),
                    opts.hfSize.coerceIn(0, 2), { opts.hfSize = it; bump() })
            }
        }
        Tool.SIGN -> SignPanel(opts, bump)
        Tool.XFDF_IMPORT -> HairCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                var name by remember { mutableStateOf<String?>(null) }
                val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
                    if (u != null) { ctx.persistRead(u); opts.xfdfUri = u; name = ctx.queryMeta(u).name; bump() }
                }
                Text(name ?: stringResource(R.string.no_xfdf_chosen), color = MaterialTheme.colorScheme.onSurfaceVariant)
                ExTonalButton(onClick = { picker.launch(arrayOf("application/vnd.adobe.xfdf", "text/xml", "application/xml", "*/*")) }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.choose_xfdf))
                }
            }
        }
        Tool.PDFA -> HairCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConnectedChoice(listOf(stringResource(R.string.pdfa_convert_action), stringResource(R.string.pdfa_check_only)),
                    if (opts.pdfaCheckOnly) 1 else 0, { opts.pdfaCheckOnly = it == 1; bump() })
                Text(stringResource(R.string.pdfa_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        else -> Unit
    }
}

/** Signing identity choice/creation plus visible-box placement. Keys stay encrypted (see SignIdentityStore). */
@Composable
private fun SignPanel(opts: PdfToolOptions, bump: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var identities by remember { mutableStateOf<List<SignIdentityStore.Stored>>(emptyList()) }
    var creating by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var org by remember { mutableStateOf("") }
    var years by remember { mutableStateOf("5") }
    val newPwField = androidx.compose.foundation.text.input.rememberTextFieldState()
    val idPwField = androidx.compose.foundation.text.input.rememberTextFieldState()
    LaunchedEffect(Unit) {
        identities = withContext(Dispatchers.IO) { SignIdentityStore.list(ctx) }
        if (opts.identity == null) opts.identity = identities.firstOrNull()
        bump()
    }
    HairCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.signing_identity), style = MaterialTheme.typography.titleSmall)
            if (identities.isEmpty() && !creating) Text(stringResource(R.string.no_identity_yet),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            identities.forEach { id ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(opts.identity?.id == id.id, { opts.identity = id; bump() })
                    Column(Modifier.weight(1f)) {
                        Text(id.name, style = MaterialTheme.typography.bodyLarge)
                        Text(listOf(id.email, id.org).filter { it.isNotBlank() }.joinToString(" · ") +
                            if (id.passwordProtected) " · 🔒" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val info = remember(id.id) { runCatching { PdfOps.identityInfo(id.certDer) }.getOrNull() }
                        info?.let {
                            Text(stringResource(R.string.cert_valid_until, it.notAfter.substringBefore(' ')) + " · " +
                                it.fingerprintHex.take(16) + "…",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    // The private key cannot come back, so Delete asks first.
                    var askDelete by remember(id.id) { mutableStateOf(false) }
                    ExIconButton(onClick = { askDelete = true }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete_identity)) }
                    if (askDelete) AlertDialog(onDismissRequest = { askDelete = false },
                        title = { Text(stringResource(R.string.delete_identity_title, id.name)) }, text = { Text(stringResource(R.string.delete_identity_body)) },
                        confirmButton = { TextButton(onClick = {
                            askDelete = false
                            scope.launch {
                                withContext(Dispatchers.IO) { SignIdentityStore.delete(ctx, id.id) }
                                identities = withContext(Dispatchers.IO) { SignIdentityStore.list(ctx) }
                                if (opts.identity?.id == id.id) opts.identity = identities.firstOrNull()
                                bump()
                            }
                        }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
                        dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.cancel)) } })
                }
            }
            if (creating) {
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.identity_name)) }, singleLine = true)
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.identity_email)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                OutlinedTextField(org, { org = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.identity_org)) }, singleLine = true)
                OutlinedTextField(years, { years = it.filter { c -> c.isDigit() } }, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.identity_years)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedSecureTextField(newPwField, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.identity_password_optional)) },
                    supportingText = { Text(stringResource(R.string.identity_password_hint)) },
                    textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExButton(enabled = name.isNotBlank(), onClick = {
                        scope.launch {
                            try {
                                val made = withContext(Dispatchers.IO) {
                                    SignIdentityStore.create(ctx, name, email, org, years.toIntOrNull() ?: 5, newPwField.text.toString())
                                }
                                identities = withContext(Dispatchers.IO) { SignIdentityStore.list(ctx) }
                                opts.identity = identities.firstOrNull { it.id == made.id } ?: made
                                creating = false; error = null; bump()
                            } catch (e: Throwable) { error = ctx.failureText(e, ctx.getString(R.string.something_went_wrong)) }   // the raw exception text showed, or nothing
                        }
                    }) { Text(stringResource(R.string.create_identity)) }
                    ExTextButton(onClick = { creating = false }) { Text(stringResource(R.string.cancel)) }
                }
            } else {
                ExTonalButton(onClick = { creating = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.new_identity))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (opts.identity?.passwordProtected == true) {
                LaunchedEffect(idPwField.text) { opts.identityPw = idPwField.text.toString() }
                OutlinedSecureTextField(idPwField, Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.identity_password)) },
                    textObfuscationMode = androidx.compose.foundation.text.input.TextObfuscationMode.Hidden,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            }
            OutlinedTextField(opts.signReason, { opts.signReason = it; bump() }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.sign_reason)) }, singleLine = true)
            OutlinedTextField(opts.signLocation, { opts.signLocation = it; bump() }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.sign_location)) }, singleLine = true)
            OutlinedTextField(opts.signPage, { opts.signPage = it.filter { c -> c.isDigit() }; bump() }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.sign_page)) },
                supportingText = { Text(stringResource(R.string.sign_page_hint)) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            SwitchRow(stringResource(R.string.sign_visible_box), opts.signVisible) { opts.signVisible = it; bump() }
            if (opts.signVisible) {
                ConnectedChoice(listOf(
                    stringResource(R.string.place_bottom_right), stringResource(R.string.place_bottom_left),
                    stringResource(R.string.place_top_right), stringResource(R.string.place_top_left)),
                    opts.signPlace.coerceIn(0, 3), { opts.signPlace = it; bump() })
                SwitchRow(stringResource(R.string.sign_use_drawn), opts.signPicture) { opts.signPicture = it; bump() }
            }
            Text(stringResource(R.string.sign_self_signed_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
