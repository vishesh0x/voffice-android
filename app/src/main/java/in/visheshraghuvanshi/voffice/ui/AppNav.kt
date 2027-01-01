package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import androidx.annotation.StringRes
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.MaterialTheme
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.key.*
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.tween
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.prefs
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.ui.theme.LocalKindColors
import `in`.visheshraghuvanshi.voffice.ui.theme.Tone
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.sp

private fun enc(u: Uri) = Uri.encode(u.toString())

@Composable
fun AppNav(external: Uri?, onExternalConsumed: () -> Unit, note: String? = null, onNoteDismiss: () -> Unit = {}, launchedForFile: Boolean = false,
           shortcut: String? = null, onShortcutConsumed: () -> Unit = {}) {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val win = LocalWin.current
    val reduce = rememberReducedMotion()
    val nav = rememberNavController()
    val scan: ScanViewModel = viewModel()
    val scope = rememberCoroutineScope()
    var showCreate by remember { mutableStateOf(false) }
    val settings by ctx.prefs.settings.collectAsState(`in`.visheshraghuvanshi.voffice.core.Settings())
    val scanEnabled = remember(settings.scanOnDesktop) { `in`.visheshraghuvanshi.voffice.core.Device.scanAvailable(ctx, settings) }

    fun routeFor(uri: Uri) = when (ctx.kindOf(uri)) {
        Kind.PDF -> "pdf?uri=${enc(uri)}"; Kind.DOC -> "word?uri=${enc(uri)}"
        Kind.SLIDES -> "deck?uri=${enc(uri)}"; Kind.SHEET -> "sheet?uri=${enc(uri)}"; Kind.IMAGE -> "image?uri=${enc(uri)}"
    }
    // Which viewer a file opens in is read from the file itself; a cloud provider can take seconds to answer, so that read
    // runs on Dispatchers.IO, never on the main thread (it could freeze the app). A second tap while a file is being
    // looked at does nothing, so one tap opens one screen.
    suspend fun routeOf(uri: Uri) = withContext(Dispatchers.IO) { routeFor(uri) }
    var opening by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun openDoc(uri: Uri) {
        if (opening?.isActive == true) return
        opening = scope.launch { nav.navigate(routeOf(uri)) }
    }
    fun goTool(id: String, uri: Uri?) {
        nav.navigate(when (id) {
            "organize" -> "organize?uri=${enc(uri!!)}"; "annotate" -> "annotate?uri=${enc(uri!!)}"; "form" -> "form?uri=${enc(uri!!)}"; "redact" -> "redact?uri=${enc(uri!!)}"
            else -> "tool/$id?uri=${uri?.let { enc(it) } ?: ""}"
        })
    }
    fun top(d: Dest) { nav.navigate(d.route) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true } }
    fun newScan() = nav.navigate("camera")
    // Images to scan pages: a picture that cannot be read is said, and with none read the editor does not open empty.
    fun importImages(uris: List<Uri>) {
        scope.launch {
            val failed = withContext(Dispatchers.IO) { uris.count { u -> runCatching { scan.importImage(ctx, u) }.isFailure } }
            when {
                failed == uris.size -> android.widget.Toast.makeText(ctx, R.string.cant_read_image, android.widget.Toast.LENGTH_LONG).show()
                else -> {
                    if (failed > 0) android.widget.Toast.makeText(ctx, res.getQuantityString(R.plurals.images_not_read, failed, failed, uris.size), android.widget.Toast.LENGTH_LONG).show()
                    nav.navigate("scanedit")
                }
            }
        }
    }
    fun scanImage(u: Uri) = importImages(listOf(u))
    fun opened(u: Uri) { scope.launch { val r = routeOf(u); nav.navigate(r) { popUpTo("home") } } }

    // The file another app opened us for: closing it (back, or the X in its bar) returns to that app instead of to Home.
    var outsideEntry by rememberSaveable { mutableStateOf<String?>(null) }
    var firstExternal by remember { mutableStateOf(launchedForFile) }
    LaunchedEffect(external) { external?.let {
        nav.navigate(routeOf(it))
        outsideEntry = if (firstExternal) nav.currentBackStackEntry?.id else null
        firstExternal = false
        onExternalConsumed()
    } }
    fun isOutside(b: androidx.navigation.NavBackStackEntry) = b.id == outsideEntry
    fun close(b: androidx.navigation.NavBackStackEntry) { if (isOutside(b)) ctx.findActivity()?.finish() else nav.popBackStack() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) { ctx.persistRead(u); openDoc(u) } }
    // A launcher shortcut: Scan opens the camera, Create new the "+" sheet, Open a file the system picker.
    LaunchedEffect(shortcut) { shortcut?.let { a ->
        when (a) {
            `in`.visheshraghuvanshi.voffice.core.AppShortcuts.ACTION_SCAN -> if (scanEnabled) newScan()
            `in`.visheshraghuvanshi.voffice.core.AppShortcuts.ACTION_NEW -> showCreate = true
            `in`.visheshraghuvanshi.voffice.core.AppShortcuts.ACTION_OPEN -> quietly { picker.launch(Kind.openMimes) }
        }
        onShortcutConsumed()
    } }

    androidx.compose.runtime.CompositionLocalProvider(LocalScanEnabled provides scanEnabled, LocalReducedMotion provides reduce) {
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.isCtrlPressed && e.key == Key.O) { picker.launch(Kind.openMimes); true } else false
        }) {
            val entry by nav.currentBackStackEntryAsState()
            val route = entry?.destination?.route
            val shellDest = Dest.entries.firstOrNull { it.route == route }
            // Screen changes, all from Motion: tab to tab fades through with a small shift toward the tab chosen; a document grows
            // out of the card that opened it, or fades in with a short rise; every other screen moves on the shared X axis. Back,
            // and the Back gesture, play the same transitions in reverse. With animations off, everything only cross-fades.
            fun isTop(r: String?) = r == "home" || r == "tools" || r == "scans" || r == "settings"
            fun isDoc(r: String?) = r != null && (r.startsWith("pdf") || r.startsWith("word") || r.startsWith("deck") || r.startsWith("sheet") || r.startsWith("image"))
            fun tabIndex(r: String?) = Dest.entries.indexOfFirst { it.route == r }
            val shift = with(androidx.compose.ui.platform.LocalDensity.current) { 30.dp.roundToPx() }
            val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.roundToPx() }
            // A document opened from a card or row grows out of it (a container transform, see DocMotion); the screens around it
            // then hold still. Otherwise a document fades through with a short rise. No screen change scales the page.
            fun fromCard(b: androidx.navigation.NavBackStackEntry) = isDoc(b.destination.route) && DocOrigin.tag?.substringAfter('|') == b.arguments?.getString("uri")
            val enter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition = {
                val from = initialState.destination.route; val to = targetState.destination.route
                when {
                    reduce -> Motion.reducedIn
                    isTop(from) && isTop(to) -> Motion.tabIn(if (tabIndex(to) > tabIndex(from)) 1 else -1, shift)
                    isDoc(to) && fromCard(targetState) -> androidx.compose.animation.EnterTransition.None
                    isDoc(to) -> Motion.documentIn(rise)
                    else -> Motion.axisIn(1, shift)
                } }
            val exit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition = {
                val from = initialState.destination.route; val to = targetState.destination.route
                when {
                    reduce -> Motion.reducedOut
                    isTop(from) && isTop(to) -> Motion.tabOut(if (tabIndex(to) > tabIndex(from)) 1 else -1, shift)
                    isDoc(to) && fromCard(targetState) -> androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished
                    isDoc(to) -> Motion.listOut
                    else -> Motion.axisOut(1, shift)
                } }
            val popEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.EnterTransition = {
                val from = initialState.destination.route; val to = targetState.destination.route
                when {
                    reduce -> Motion.reducedIn
                    isTop(from) && isTop(to) -> Motion.tabIn(if (tabIndex(to) > tabIndex(from)) 1 else -1, shift)
                    isDoc(from) && fromCard(initialState) -> androidx.compose.animation.EnterTransition.None
                    isDoc(from) -> Motion.listIn
                    else -> Motion.axisIn(-1, shift)
                } }
            val popExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> androidx.compose.animation.ExitTransition = {
                val from = initialState.destination.route; val to = targetState.destination.route
                when {
                    reduce -> Motion.reducedOut
                    isTop(from) && isTop(to) -> Motion.tabOut(if (tabIndex(to) > tabIndex(from)) 1 else -1, shift)
                    isDoc(from) && fromCard(initialState) -> androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished
                    isDoc(from) -> Motion.documentOut(rise)
                    else -> Motion.axisOut(-1, shift)
                } }
            NavShell(shellDest, ::top, { showCreate = true }) {
            @OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
            androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) {
            androidx.compose.runtime.CompositionLocalProvider(LocalSharedScope provides this) {
            // The predictive set is given too: without it navigation-compose plays its own default during a Back gesture, which
            // scales the leaving screen down to 70 % (the "box that shrinks" over the screen behind). A gesture now scrubs the
            // same transition as a tap on Back.
            NavHost(nav, startDestination = "home", modifier = Modifier.fillMaxSize(),
                enterTransition = enter, exitTransition = exit, popEnterTransition = popEnter, popExitTransition = popExit,
                predictivePopEnterTransition = { _ -> popEnter() }, predictivePopExitTransition = { _ -> popExit() }) {

                screen("home") {
                    HomeScreen(openDoc = ::openDoc, onScan = ::newScan, onCreate = { showCreate = true },
                        onTools = { top(Dest.Tools) }, onConvert = { goTool("CONVERT", null) },
                        pane = { uri, close -> DocHost(uri, close, ::goTool, ::scanImage, nav) }, onSettings = { top(Dest.Settings) })
                }
                screen("tools") { ToolsScreen(onTool = ::goTool, onScan = ::newScan) }
                screen("scans") {
                    ScansScreen(onOpen = ::openDoc, onNewScan = ::newScan, onImport = { uris ->
                        if (uris.isNotEmpty()) importImages(uris)
                    })
                }
                screen("settings") { SettingsScreen() }

                val uriArg = listOf(navArgument("uri") { type = NavType.StringType; defaultValue = "" })
                screen("image?uri={uri}", uriArg) { b ->
                    val u = Uri.parse(b.arguments!!.getString("uri"))
                    BackHandler(isOutside(b)) { close(b) }
                    Box(Modifier.fillMaxSize().documentBounds(b.arguments!!.getString("uri")!!)) { ImageScreen(u, { close(b) }, ::scanImage, { goTool("IMAGES_TO_PDF", it) }, closeIcon = isOutside(b)); KeepCopyBar(u) }
                }
                screen("pdf?uri={uri}", uriArg) { b ->
                    val a = b.arguments!!.getString("uri")!!
                    BackHandler(isOutside(b)) { close(b) }
                    Box(Modifier.fillMaxSize().documentBounds(a)) { PdfViewerScreen(a.toUri(), { close(b) }, ::goTool, closeIcon = isOutside(b)); KeepCopyBar(a.toUri()) }
                }
                screen("word?uri={uri}", uriArg) { b ->
                    val a = b.arguments!!.getString("uri")!!
                    BackHandler(isOutside(b)) { close(b) }
                    Box(Modifier.fillMaxSize().documentBounds(a)) { WordScreen(if (a == "new" || a.startsWith("template:")) null else a.toUri(), { close(b) }, ::opened, closeIcon = isOutside(b), template = a.removePrefix("template:").takeIf { a.startsWith("template:") }); KeepCopyBar(a.toUri()) }
                }
                screen("deck?uri={uri}", uriArg) { b ->
                    val a = b.arguments!!.getString("uri")!!
                    BackHandler(isOutside(b)) { close(b) }
                    Box(Modifier.fillMaxSize().documentBounds(a)) { DeckScreen(if (a == "new" || a.startsWith("template:")) null else a.toUri(), { close(b) }, closeIcon = isOutside(b), template = a.removePrefix("template:").takeIf { a.startsWith("template:") }); KeepCopyBar(a.toUri()) }
                }
                screen("sheet?uri={uri}", uriArg) { b ->
                    val a = b.arguments!!.getString("uri")!!
                    BackHandler(isOutside(b)) { close(b) }
                    Box(Modifier.fillMaxSize().documentBounds(a)) { SheetScreen(if (a == "new" || a.startsWith("template:")) null else a.toUri(), { close(b) }, closeIcon = isOutside(b), template = a.removePrefix("template:").takeIf { a.startsWith("template:") }); KeepCopyBar(a.toUri()) }
                }
                screen("templates/{kind}", listOf(navArgument("kind") { type = NavType.StringType })) { b ->
                    val kind = runCatching { Kind.valueOf(b.arguments!!.getString("kind")!!) }.getOrDefault(Kind.DOC)
                    TemplatesScreen(kind, { nav.popBackStack() }) { id ->
                        val route = when (kind) { Kind.SLIDES -> "deck"; Kind.SHEET -> "sheet"; else -> "word" }
                        nav.navigate("$route?uri=template:$id") { popUpTo("templates/{kind}") { inclusive = true } }
                    }
                }
                screen("organize?uri={uri}", uriArg) { b -> PageOrganizerScreen(Uri.parse(b.arguments!!.getString("uri")), { nav.popBackStack() }, ::opened) }
                screen("annotate?uri={uri}", uriArg) { b -> AnnotateScreen(Uri.parse(b.arguments!!.getString("uri")), { nav.popBackStack() }, ::opened) }
                screen("redact?uri={uri}", uriArg) { b -> RedactScreen(Uri.parse(b.arguments!!.getString("uri")), { nav.popBackStack() }, ::opened) }
                screen("form?uri={uri}", uriArg) { b -> FormScreen(Uri.parse(b.arguments!!.getString("uri")), { nav.popBackStack() }, ::opened) }
                screen("tool/{id}?uri={uri}", listOf(navArgument("id") { type = NavType.StringType }) + uriArg) { b ->
                    val tool = runCatching { Tool.valueOf(b.arguments!!.getString("id")!!) }.getOrDefault(Tool.MERGE)
                    val u = b.arguments!!.getString("uri")!!.ifEmpty { null }?.let { it.toUri() }
                    ToolScreen(tool, u, { nav.popBackStack() }, ::opened)
                }
                screen("camera") { ScanScreen(scan, onBack = { nav.popBackStack() }, onReview = { nav.navigate("scanedit") }) }
                screen("scanedit") {
                    // "Add more" goes back to the camera, or opens it when the pages came from the photo picker on the Scans tab.
                    val fromCamera = nav.previousBackStackEntry?.destination?.route == "camera"
                    ScanEditScreen(scan, onAddMore = { if (nav.previousBackStackEntry?.destination?.route == "camera") nav.popBackStack() else nav.navigate("camera") { popUpTo("scanedit") { inclusive = true } } },
                        onBack = { nav.popBackStack() }, fromCamera = fromCamera,
                        onSaved = { u ->
                            scope.launch { ctx.prefs.addScan(u.toString()) }
                            // Back from the saved scan returns to the tab the scan started from.
                            val fromScans = runCatching { nav.getBackStackEntry("scans") }.isSuccess
                            scope.launch { val r = routeOf(u); nav.navigate(r) { popUpTo(if (fromScans) "scans" else "home") } }
                        })
                }
            }
            }
            }
            }
            StampPlace(Modifier.align(Alignment.BottomCenter))
        }
    }
    if (showCreate) CreateSheet(
        onDismiss = { showCreate = false },
        onOpen = { showCreate = false; picker.launch(Kind.openMimes) },
        onScan = { showCreate = false; newScan() },
        onNew = { k -> showCreate = false; nav.navigate("templates/${k.name}") },
        onImages = { showCreate = false; goTool("IMAGES_TO_PDF", null) })
    note?.let { n ->
        androidx.compose.material3.AlertDialog(onDismissRequest = onNoteDismiss, title = { androidx.compose.material3.Text(stringResource(R.string.continue_on_this_device)) },
            text = { androidx.compose.material3.Text(n) }, confirmButton = { ExTextButton(onClick = onNoteDismiss) { androidx.compose.material3.Text(stringResource(R.string.ok)) } })
    }
}

/** Renders the right editor/viewer for a file — used by the expanded list-detail pane. */
@Composable
private fun DocHost(uri: Uri, close: () -> Unit, onTool: (String, Uri?) -> Unit, onScanImage: (Uri) -> Unit, nav: NavHostController) {
    val ctx = LocalContext.current
    // Read once for each file, off the main thread (it used to read the file again on every recomposition).
    val kind by produceState<Kind?>(null, uri) { value = withContext(Dispatchers.IO) { ctx.kindOf(uri) } }
    when (kind) {
        null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }
        Kind.PDF -> PdfViewerScreen(uri, close, { id, u -> onTool(id, u) }, closeIcon = true)
        Kind.DOC -> WordScreen(uri, close, { u -> nav.navigate("word?uri=${enc(u)}") }, closeIcon = true)
        Kind.SLIDES -> DeckScreen(uri, close, closeIcon = true)
        Kind.SHEET -> SheetScreen(uri, close, closeIcon = true)
        Kind.IMAGE -> ImageScreen(uri, close, onScanImage, { onTool("IMAGES_TO_PDF", it) }, closeIcon = true)
    }
}

/** Everything you can start from the centre "+" button: three "new" tiles in their family colours, then open, scan and images. */
@Composable
private fun CreateSheet(onDismiss: () -> Unit, onOpen: () -> Unit, onScan: () -> Unit, onNew: (Kind) -> Unit, onImages: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val k = LocalKindColors.current
    data class New(@StringRes val title: Int, @StringRes val a11y: Int, val icon: ImageVector, val tone: Tone, val kind: Kind)
    val news = listOf(New(R.string.kind_document, R.string.new_document, Icons.Rounded.Description, k.doc, Kind.DOC), New(R.string.spreadsheet, R.string.new_spreadsheet, Icons.Rounded.TableChart, k.sheet, Kind.SHEET),
        New(R.string.presentation, R.string.new_presentation, Icons.Rounded.Slideshow, k.slides, Kind.SLIDES))
    data class Row_(@StringRes val title: Int, @StringRes val sub: Int, val icon: ImageVector, val bg: Color, val fg: Color, val go: () -> Unit)
    val rows = buildList {
        add(Row_(R.string.open_a_file, R.string.create_open_sub, Icons.Rounded.FileOpen, c.onSurface, c.onSurface, onOpen))
        if (LocalScanEnabled.current) add(Row_(R.string.scan, R.string.create_scan_sub, Icons.Rounded.DocumentScanner, `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current, `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current, onScan))
        add(Row_(R.string.images_to_pdf, R.string.images_to_pdf_sub, Icons.Rounded.PhotoLibrary, k.image.color, k.image.color, onImages))
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = c.background) {
        // Scrolls when the window is short (a phone held sideways), so the last choices are not cut off.
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.create_new), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp).semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                news.forEach { n ->
                    val src = remember { MutableInteractionSource() }
                    val label = stringResource(n.a11y)
                    Surface(onClick = { onNew(n.kind) }, interactionSource = src, shape = MaterialTheme.shapes.large, color = c.surfaceContainerLowest, contentColor = c.onSurface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, c.outlineVariant),
                        modifier = Modifier.weight(1f).heightIn(min = 112.dp).bouncy(src).clearAndSetSemantics { contentDescription = label; role = androidx.compose.ui.semantics.Role.Button }) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            // A small page with its family's coloured spine, like the file thumbnails on Home.
                            Box(Modifier.size(34.dp, 42.dp).clip(MaterialTheme.shapes.extraSmall).background(n.tone.container)) {
                                Box(Modifier.fillMaxHeight().width(4.dp).background(n.tone.color))
                                Icon(n.icon, null, Modifier.size(18.dp).align(Alignment.Center), tint = n.tone.color)
                            }
                            Spacer(Modifier.height(14.dp))
                            // The label face (proportional) and two lines: in Paper Mono on one line "Spreadsheet" showed as "Spreadshee".
                            Text(stringResource(n.title), style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.labelLarge.fontSize))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            rows.forEach { r ->
                Surface(onClick = r.go, shape = MaterialTheme.shapes.large, color = c.surfaceContainerLowest, border = androidx.compose.foundation.BorderStroke(1.dp, c.outlineVariant)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(r.icon, r.fg, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(r.title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(r.sub), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** A NavHost destination that hands its enter/exit scope to the screen, for the shared document transform (DocMotion). */
private fun androidx.navigation.NavGraphBuilder.screen(route: String, arguments: List<androidx.navigation.NamedNavArgument> = emptyList(),
    content: @Composable androidx.compose.animation.AnimatedContentScope.(androidx.navigation.NavBackStackEntry) -> Unit) =
    composable(route, arguments) { b -> androidx.compose.runtime.CompositionLocalProvider(LocalScreenScope provides this) { content(b) } }
