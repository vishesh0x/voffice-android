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
}

/** Tools whose password field is only for protected PDFs. */
private val OptionalPassword = setOf(Tool.TEXT, Tool.TO_WORD, Tool.TO_EXCEL, Tool.TO_PPTX, Tool.TO_EPUB)

/** Settings of the tools that need more than the common fields: crop margins (left, top, right, bottom) and document properties. */
class ToolExtra(val margins: List<Float> = listOf(0f, 0f, 0f, 0f), val meta: List<String> = listOf("", "", "", ""))

private data class Card(val id: String, @StringRes val title: Int, @StringRes val sub: Int, val icon: ImageVector)
private val Sections = listOf(
    R.string.section_organize to listOf(Card("organize", R.string.organize_pages, R.string.organize_pages_sub, Icons.Rounded.ViewModule)) + listOf(Tool.MERGE, Tool.SPLIT, Tool.SPLIT_EVERY, Tool.EXTRACT, Tool.DELETE, Tool.ROTATE, Tool.CROP).map { Card(it.name, it.title, it.sub, it.icon) },
    R.string.section_edit_protect to listOf(Card("annotate", R.string.draw_sign, R.string.annotate_sub, Icons.Rounded.Draw), Card("form", R.string.fill_form, R.string.fill_form_sub, Icons.Rounded.EditNote), Card("redact", R.string.redact, R.string.redact_sub, Icons.Rounded.VisibilityOff)) + listOf(Tool.WATERMARK, Tool.NUMBERS, Tool.BATES, Tool.HEADER_FOOTER, Tool.PROTECT, Tool.UNLOCK, Tool.VERIFY_SIG, Tool.PROPERTIES, Tool.COMPARE).map { Card(it.name, it.title, it.sub, it.icon) },
    R.string.section_convert_export to listOf(Tool.IMAGES_TO_PDF, Tool.TO_IMAGES, Tool.TEXT, Tool.TO_WORD, Tool.TO_EXCEL, Tool.TO_PPTX, Tool.TO_EPUB, Tool.CONVERT, Tool.COMPRESS, Tool.OPTIMIZE).map { Card(it.name, it.title, it.sub, it.icon) },
)

@Composable
fun ToolsScreen(onTool: (String, Uri?) -> Unit, onScan: () -> Unit) {
    val ctx = LocalContext.current
    val scanEnabled = LocalScanEnabled.current
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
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
        LargeFlexibleTopAppBar(title = { Text(stringResource(R.string.tools), Modifier.screenTitle()) },
            subtitle = { Text(stringResource(R.string.pdf_workshop_converters_and_the)) }, scrollBehavior = scroll,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer))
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
            val inks = listOf(k.pdf.color, cs.onSurface, k.doc.color)
            val inkOf = Sections.flatMapIndexed { si, (_, cards) -> cards.map { it.id to inks[si.coerceAtMost(2)] } }.toMap()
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

@Composable
fun ToolScreen(tool: Tool, initial: Uri?, onBack: () -> Unit, onOpen: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    var inputs by remember { mutableStateOf(listOf<Picked>()) }
    var range by remember { mutableStateOf("") }
    val pwField = androidx.compose.foundation.text.input.rememberTextFieldState()
    val pw = pwField.text.toString()
    var wm by remember { mutableStateOf("CONFIDENTIAL") }
    // The option row's default: "medium" for compression, but "rotate right" (not 180°) for rotation.
    var choice by remember { mutableIntStateOf(if (tool == Tool.ROTATE) 0 else 1) }
    var flatten by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf(listOf<Uri>()) }
    var textOut by remember { mutableStateOf<String?>(null) }
    var margins by remember { mutableStateOf(listOf(0.05f, 0.05f, 0.05f, 0.05f)) }
    var meta by remember { mutableStateOf(listOf("", "", "", "")) }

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
    LaunchedEffect(initial) { initial?.let { pick(listOf(it)) } }

    val mimes = when { tool.images -> arrayOf("image/*"); tool.convert -> arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword", "application/vnd.oasis.opendocument.text", "application/rtf", "text/rtf", "text/plain", "text/markdown", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/vnd.ms-powerpoint", "application/vnd.oasis.opendocument.presentation", "application/octet-stream"); else -> arrayOf("application/pdf") }
    val multiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { l -> if (l.isNotEmpty()) scope.launch { pick(l) } }
    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { pick(listOf(u)) } }

    fun run() {
        scope.launch {
            busy = true; error = null; message = null; results = emptyList(); textOut = null
            try {
                val outs = withContext(Dispatchers.IO) { execute(ctx, tool, inputs, range, pw, wm, choice, flatten, ToolExtra(margins, meta)) { message = it; if (it.startsWith("TEXT\n")) textOut = it.removePrefix("TEXT\n") }.map { f -> ctx.publish(f) } }
                results = outs
            } catch (e: Throwable) {
                error = when {
                    e is PasswordRequired || e.message?.contains("password protected", ignoreCase = true) == true -> ctx.getString(R.string.pdf_password_protected)
                    else -> ctx.failureText(e, ctx.getString(R.string.something_went_wrong))
                }
            } finally { busy = false }
        }
    }

    val ready = inputs.isNotEmpty() && (!tool.password || tool in OptionalPassword || pw.isNotEmpty()) && (!tool.text || tool == Tool.BATES || wm.isNotBlank()) && (!tool.range || tool == Tool.SPLIT || tool == Tool.CROP || range.isNotBlank()) && (tool != Tool.COMPARE || inputs.size == 2) && !busy

    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(tool.title), Modifier.screenTitle(), style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = { ExIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } })
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                if (tool.text) OutlinedTextField(wm, { wm = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.watermark_text)) }, singleLine = true)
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.flatten_pages_to_images), style = MaterialTheme.typography.titleSmall)
                            Text(if (flatten) stringResource(R.string.flatten_on_hint) else stringResource(R.string.flatten_off_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BoxSwitch(flatten, { flatten = it })
                    }
                }

                ExButton(onClick = { run() }, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(if (busy) stringResource(R.string.working) else stringResource(tool.title)) }
                if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                message?.takeIf { !it.startsWith("TEXT\n") }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }

                textOut?.let { t ->
                    HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t.take(6000) + if (t.length > 6000) "\n…" else "", style = MaterialTheme.typography.bodyMedium)
                        ExOutlinedButton(onClick = { scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("text", t))) } }) { Icon(Icons.Rounded.ContentCopy, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.copy_all_text)) }
                    } }
                }
                results.forEach { u ->
                    val m = remember(u) { ctx.queryMeta(u) }
                    HairCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null)
                            Column(Modifier.weight(1f)) { Text(m.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); Text(niceSize(m.size), style = MaterialTheme.typography.labelSmall) }
                            ExTextButton(onClick = { ctx.share(u) }) { Text(stringResource(R.string.share)) }
                            ExButton(onClick = { onOpen(u) }) { Text(stringResource(R.string.open)) }
                        }
                    }
                }
            }
        }
    }
}

private fun execute(ctx: android.content.Context, tool: Tool, inputs: List<Picked>, range: String, pw: String, wm: String, choice: Int, flatten: Boolean, extra: ToolExtra, report: (String) -> Unit): List<File> {
    val dir = ctx.libraryDir()
    val first = inputs.firstOrNull()?.uri
    val base = inputs.firstOrNull()?.name?.substringBeforeLast('.') ?: ctx.getString(R.string.name_document)
    // Every file this run creates, so a failure part-way (a damaged page, a wrong password, a full disk) leaves nothing half-written behind.
    val made = mutableListOf<File>()
    fun fresh(name: String) = uniqueFile(dir, name).also { made += it }
    fun out(suffix: String) = fresh("$base $suffix.pdf")
    try { return when (tool) {
        Tool.MERGE -> { require(inputs.size >= 2) { ctx.getString(R.string.choose_two_pdfs) }; listOf(PdfOps.merge(ctx, inputs.map { it.uri }, fresh("Merged.pdf"))) }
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
        Tool.PROTECT -> listOf(PdfOps.protectWith(ctx, first!!, pw, "", PdfPermissions.ALL, out("(locked)")))   // AES-256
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
        Tool.BATES -> listOf(PdfOps.bates(ctx, first!!, wm.trim(), 1, 6, out("(bates)")))
        Tool.HEADER_FOOTER -> listOf(PdfOps.headerFooter(ctx, first!!,
            HeaderFooterSpec(places = listOf("", wm.trim(), "", "", "{page} / {pages}", ""),
                date = java.text.DateFormat.getDateInstance().format(java.util.Date())), out("(header-footer)")))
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
                listOf(r.signer.ifBlank { r.fieldName }, r.email, r.signingTime, r.reason,
                    if (r.valid) "✓" else "✗ " + r.problem).filter { it.isNotBlank() }.joinToString("\n")
            }
            report("TEXT\n$text")
            emptyList()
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
