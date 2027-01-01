package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.automirrored.rounded.*
import `in`.visheshraghuvanshi.voffice.ui.theme.asName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.prefs
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R
import androidx.compose.ui.res.pluralStringResource

/** The last lists the home screen showed, kept for this process. */
private object HomeCache {
    var recents: List<DocEntry> = emptyList()
    var starred: Set<String> = emptySet()
    var tags: Map<String, Set<String>> = emptyMap()
    var library: List<DocEntry> = emptyList()
}

/** Files another app lent for this session only (no lasting permission): they would not open again later, so they are not kept in Recents. */
object TransientUris {
    private val set = java.util.Collections.synchronizedSet(HashSet<String>())
    fun add(u: Uri) { set.add(u.toString()) }
    operator fun contains(u: Uri) = u.toString() in set
}

suspend fun Context.recordOpened(uri: Uri) = withContext(Dispatchers.IO) {
    if (uri in TransientUris) return@withContext
    val m = queryMeta(uri)
    val e = DocEntry(uri.toString(), m.name, m.size, System.currentTimeMillis())
    prefs.addRecent(e)
    prefs.reviewOpened()
    // Home starts from this list when it comes back: the file is first in it at once, so the document can close into its card.
    HomeCache.recents = (listOf(e) + HomeCache.recents.filter { it.uri != e.uri }).take(60)
}

fun Context.persistRead(uri: Uri) {
    try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
    catch (_: Exception) { try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {} }
}

/**
 * Files hub. Compact/Medium: one list/grid, documents open full screen.
 * Expanded (tablet, unfolded foldable, Googlebook): list-detail — the document opens in the right pane.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    openDoc: (Uri) -> Unit,
    onScan: () -> Unit,
    onCreate: () -> Unit,
    onTools: () -> Unit,
    onConvert: () -> Unit,
    pane: @Composable (Uri, () -> Unit) -> Unit,
    onSettings: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val win = LocalWin.current
    val scope = rememberCoroutineScope()
    // Coming back to this screen, the lists start from what it showed last time, so no empty list shows for a frame and the
    // scroll position is kept; the stored values replace them a moment later.
    val recents by ctx.prefs.recents.collectAsState(HomeCache.recents)
    val starred by ctx.prefs.starred.collectAsState(HomeCache.starred)
    val tags by ctx.prefs.tags.collectAsState(HomeCache.tags)
    var tick by remember { mutableIntStateOf(0) }
    val library by produceState(HomeCache.library, tick) { value = withContext(Dispatchers.IO) { ctx.libraryEntries() } }
    SideEffect { HomeCache.recents = recents; HomeCache.starred = starred; HomeCache.tags = tags; HomeCache.library = library }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }

    var source by rememberSaveable { mutableIntStateOf(0) }      // 0 recent, 1 library, 2 browsed folder
    val settings by ctx.prefs.settings.collectAsState(Settings())
    // Folder browser: a stack of (name, documentId) below the picked SAF tree root.
    var folderStack by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val folderTree = settings.browseFolder
    val folderItems by produceState(emptyList<FolderEntry>(), source, folderTree, folderStack, tick) {
        value = if (source == 2 && folderTree != null) withContext(Dispatchers.IO) {
            ctx.folderEntries(folderTree.toUri(), folderStack.lastOrNull()?.second)
        } else emptyList()
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            quietly { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            folderStack = emptyList(); source = 2
            scope.launch { ctx.prefs.setBrowseFolder(uri.toString()) }
        }
    }
    var filter by rememberSaveable { mutableIntStateOf(0) }      // 0 all, 1..5 kinds, 6 starred
    var tagFilter by rememberSaveable { mutableStateOf<String?>(null) }   // one tag, on top of the filter above
    var tagging by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTargets by remember { mutableStateOf<List<DocEntry>>(emptyList()) }
    var renameTarget by remember { mutableStateOf<DocEntry?>(null) }
    var trashOpen by rememberSaveable { mutableStateOf(false) }
    // Move to folder: pick a destination tree (write permission), then copy-verify-delete (see FileOps.moveToFolder).
    var moveTarget by remember { mutableStateOf<DocEntry?>(null) }
    val snack = remember { SnackbarHostState() }
    // The card that asks for a rating: looked up once each time Home opens, so it never comes in while a person reads the list.
    val askReview by produceState(false) { value = withContext(Dispatchers.IO) { ctx.fromPlayStore() && ctx.prefs.reviewDue() } }
    var reviewDone by rememberSaveable { mutableStateOf(false) }
    val movePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val target = moveTarget; moveTarget = null
        if (uri != null && target != null) {
            quietly { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            scope.launch {
                val (result, entry) = withContext(Dispatchers.IO) { runCatching { ctx.moveToFolder(target, uri) }.getOrDefault(MoveResult.FAILED to null) }
                when (result) {
                    MoveResult.MOVED -> { ctx.prefs.removeRecent(target.uri); entry?.let { ctx.prefs.addRecent(it) }; tick++; snack.showSnackbar(ctx.getString(R.string.moved_to_folder, target.name)) }
                    MoveResult.COPIED_ONLY -> { entry?.let { ctx.prefs.addRecent(it) }; tick++; snack.showSnackbar(ctx.getString(R.string.copied_to_folder, target.name)) }
                    MoveResult.FAILED -> snack.showSnackbar(ctx.getString(R.string.move_failed))
                }
            }
        }
    }

    // Delete and remove are quick and can be undone: a library file goes to the system trash (Android 11+), a recent entry leaves the
    // list, and the snackbar's Undo puts each one back where it was. Without a system trash a delete is for good, so it asks first.
    fun undoable(message: String, undo: suspend () -> Unit) = scope.launch {
        snack.currentSnackbarData?.dismiss()
        if (snack.showSnackbar(message, ctx.getString(R.string.undo), withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) undo()
    }
    fun remove(list: List<DocEntry>) {
        if (list.isEmpty()) return
        if (list.any { it.uri == selected }) selected = null
        val at = list.associate { e -> e.uri to recents.indexOfFirst { it.uri == e.uri } }
        scope.launch {
            val lib = list.filter { isLibraryUri(it.uri) }
            val trashed = withContext(Dispatchers.IO) { lib.filter { ctx.trashLibrary(it.uri.toUri()) } }
            val gone = list.filter { !isLibraryUri(it.uri) } + trashed
            gone.forEach { ctx.prefs.removeRecent(it.uri) }; tick++
            (lib - trashed.toSet()).let { if (it.isNotEmpty()) deleteTargets = it }
            if (gone.isEmpty()) return@launch
            val one = gone.singleOrNull()
            val message = when {
                one == null -> res.getQuantityString(R.plurals.files_removed, gone.size, gone.size)
                isLibraryUri(one.uri) -> ctx.getString(R.string.moved_to_trash, one.name)
                else -> ctx.getString(R.string.removed_from_recents, one.name)
            }
            undoable(message) {
                val back = withContext(Dispatchers.IO) { trashed.filter { ctx.untrashLibrary(it.uri.toUri()) } }
                // In list order, so each entry goes back to the place it had.
                (gone.filter { !isLibraryUri(it.uri) } + back).sortedBy { at[it.uri] ?: -1 }.forEach { e -> at[e.uri]?.takeIf { it >= 0 }?.let { ctx.prefs.putRecentAt(e, it) } }
                tick++
                (trashed - back.toSet()).firstOrNull()?.let { snack.showSnackbar(ctx.getString(R.string.cant_restore_file, it.name)) }
            }
        }
    }

    // Wide window with a document open beside the list: Back closes that document (before, Back left the app). The pane follows the
    // back gesture (it slides toward the end edge and fades, with no scaling), so the user sees what Back does before letting go.
    var paneBack by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = win.expanded && selected != null) { events ->
        try { events.collect { paneBack = it.progress }; selected = null } finally { paneBack = 0f }
    }

    // Selection: a long press on a file starts it; then a tap adds or takes away a file, and the toolbar acts on all of them.
    var picked by remember { mutableStateOf(emptySet<String>()) }
    val picking = picked.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    fun pick(uri: String) {
        val on = uri !in picked
        haptic.performHapticFeedback(if (!picking) HapticFeedbackType.LongPress else if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        picked = if (on) picked + uri else picked - uri
    }
    BackHandler(picking) { picked = emptySet() }
    LaunchedEffect(source) { picked = emptySet() }
    var merging by remember { mutableStateOf(false) }

    fun open(uri: Uri) { if (win.expanded) selected = uri.toString() else openDoc(uri) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { ctx.persistRead(uri); open(uri) }
    }

    val dropTarget = remember {
        object : DragAndDropTarget {
            override fun onDrop(event: DragAndDropEvent): Boolean {
                val dev = event.toAndroidDragEvent()
                val clip = dev.clipData ?: return false
                ctx.findActivity()?.requestDragAndDropPermissions(dev)
                clip.getItemAt(0).uri?.let { open(it) }
                return true
            }
        }
    }

    // Searching inside files: for 2+ characters, the text of every listed file is searched in the background (read once, cached).
    val pool = when (source) { 0 -> recents; 2 -> folderItems.filter { !it.isDir }.map { it.toDocEntry() }; else -> library }
    var hits by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query, pool) {
        val q = query.trim()
        if (q.length < 2) { hits = emptyMap(); searching = false; return@LaunchedEffect }
        kotlinx.coroutines.delay(250)
        searching = true
        val found = LinkedHashMap<String, String>()
        for (e in pool) {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { `in`.visheshraghuvanshi.voffice.core.ContentIndex.textOf(ctx, e) }
            `in`.visheshraghuvanshi.voffice.office.PlainText.snippet(text, q)?.let { found[e.uri] = it; hits = LinkedHashMap(found) }
        }
        hits = found; searching = false
    }
    val shown = sortFiles(pool.filter { e ->
        (query.isBlank() || nameMatches(e.name, query) || e.uri in hits) && when (filter) {
            1 -> e.kind == Kind.PDF; 2 -> e.kind == Kind.DOC; 3 -> e.kind == Kind.SLIDES; 4 -> e.kind == Kind.SHEET
            5 -> e.kind == Kind.IMAGE; 6 -> e.uri in starred; else -> true
        } && tagFilter.let { t -> t == null || tags[e.uri]?.contains(t) == true }
    }, settings.fileSort, DocEntry::name, DocEntry::size, DocEntry::time, { it.kind.name })
    // The tags of the files that are still listed, so a tag whose files are all gone does not stay as a chip.
    val known = remember(recents, library) { (recents + library).mapTo(HashSet()) { it.uri } }
    val allTags = remember(tags, known) { tags.filterKeys { it in known }.values.flatten().toSortedSet(String.CASE_INSENSITIVE_ORDER).toList() }
    LaunchedEffect(allTags) { tagFilter?.let { if (it !in allTags) tagFilter = null } }

    val list: @Composable (Modifier) -> Unit = { mod ->
        val scroll = if (win.shortH) TopAppBarDefaults.pinnedScrollBehavior() else TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        val bg = MaterialTheme.colorScheme.background
        Scaffold(
            modifier = mod.nestedScroll(scroll.nestedScrollConnection),
            containerColor = bg,
            snackbarHost = { SnackbarHost(snack, Modifier.padding(bottom = PillClearance)) },
            bottomBar = {
                val reduce = LocalReducedMotion.current
                AnimatedVisibility(picking,
                    enter = if (reduce) EnterTransition.None else slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) { it } + fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
                    exit = if (reduce) ExitTransition.None else slideOutVertically(MaterialTheme.motionScheme.fastSpatialSpec()) { it } + fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())) {
                    // The files picked, in the order the list shows them.
                    val chosen = pool.filter { it.uri in picked }
                    SelectionBar(chosen, allStarred = chosen.isNotEmpty() && chosen.all { it.uri in starred }, merging = merging,
                        onClear = { picked = emptySet() },
                        onAll = { picked = shown.map { it.uri }.toSet() },
                        onStar = { on -> scope.launch { ctx.prefs.setStarred(chosen.map { it.uri }, on) } },
                        onShare = { ctx.shareMany(chosen.map { it.uri.toUri() }) },
                        onTag = { tagging = true },
                        onMerge = {
                            merging = true
                            scope.launch {
                                val out = uniqueFile(ctx.libraryDir(), ctx.getString(R.string.merged_file_name) + ".pdf")
                                val r = withContext(Dispatchers.IO) { runCatching { ctx.publish(PdfOps.merge(ctx, chosen.map { it.uri.toUri() }, out)) }.onFailure { out.delete() } }
                                merging = false
                                r.onSuccess { picked = emptySet(); tick++; open(it) }
                                    .onFailure { snack.showSnackbar(ctx.getString(R.string.cant_merge, ctx.failureText(it, ""))) }
                            }
                        },
                        onZip = {
                            val l = chosen
                            scope.launch {
                                val r = withContext(Dispatchers.IO) { runCatching { ctx.zipEntries(l, if (l.size == 1) l[0].name.substringBeforeLast('.') else ctx.getString(R.string.zip_default_name)) } }
                                r.onSuccess { picked = emptySet(); tick++; snack.showSnackbar(ctx.getString(R.string.zip_made, APP_FOLDER)) }
                                    .onFailure { snack.showSnackbar(ctx.getString(R.string.zip_failed)) }
                            }
                        },
                        onRemove = { val l = chosen; picked = emptySet(); remove(l) })
                }
            },
            topBar = {
                val barColors = TopAppBarDefaults.topAppBarColors(containerColor = bg, scrolledContainerColor = bg)
                val count = pluralStringResource(R.plurals.files_offline, shown.size, shown.size)
                // Settings one tap away from Home as well as from the bar (testers looked for it here first).
                val settingsAction: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    // The trash was only at the end of the On this device list, where few found it.
                    if (hasTrash) ExIconButton(onClick = { trashOpen = true }) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.trash)) }
                    ExIconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings)) }
                }
                if (win.shortH) TopAppBar(title = { Text(stringResource(R.string.title_with_sub, stringResource(R.string.app_name), count), Modifier.screenTitle(), maxLines = 1, overflow = TextOverflow.Ellipsis) }, actions = settingsAction, scrollBehavior = scroll, colors = barColors)
                else LargeFlexibleTopAppBar(title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { VMark(size = 30.dp); Text(stringResource(R.string.app_name), Modifier.screenTitle()) }
                }, subtitle = { Text(count) }, actions = settingsAction, scrollBehavior = scroll, colors = barColors)
            },
        ) { pad ->
            // One scrolling surface: search, quick actions, filters and files move together.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (win.expanded) 360.dp else 340.dp),
                modifier = Modifier.padding(pad),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = PillClearance + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) { SearchField(query, { query = it }, Modifier.widthIn(max = 640.dp)) }
                if (searching) item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(start = 8.dp)) {
                        LoadingIndicator(Modifier.size(20.dp)); Text(stringResource(R.string.searching_inside_files), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (query.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) { QuickActions(onScan, { picker.launch(Kind.openMimes) }, onTools, onConvert, Modifier.widthIn(max = 560.dp)) }
                // The one hero moment of the screen: the latest documents with large previews of their real content.
                val dashboard = source == 0 && filter == 0 && tagFilter == null && query.isBlank()
                // Quick access: starred files, one tap away, before the latest ones.
                val pinned = if (dashboard) (recents + library).distinctBy { it.uri }.filter { it.uri in starred }.take(12) else emptyList()
                if (pinned.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "starred-strip") {
                    StarredStrip(pinned, onOpen = { DocOrigin.tap("starred", it.uri); open(it.uri.toUri()) }, onUnstar = { scope.launch { ctx.prefs.toggleStar(it.uri) } })
                }
                val hero = if (dashboard) recents.take(8) else emptyList()
                if (hero.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    JumpBackIn(hero, starred, onOpen = { DocOrigin.tap("hero", it.uri); open(it.uri.toUri()) }, onStar = { scope.launch { ctx.prefs.toggleStar(it.uri) } },
                        onShare = { ctx.share(it.uri.toUri()) }, onRemove = { remove(listOf(it)) })
                }
                if (dashboard && askReview && !reviewDone) item(span = { GridItemSpan(maxLineSpan) }, key = "review") {
                    ReviewCard({ answer ->
                        reviewDone = true
                        scope.launch {
                            ctx.prefs.reviewAnswered(answer.ordinal)
                            if (answer == ReviewAnswer.RATE && !ctx.openStorePage()) snack.showSnackbar(ctx.getString(R.string.review_no_store))
                        }
                    }, Modifier.widthIn(max = 640.dp).animateItem())
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            // Weighted, so Sort and the auto-save chip are measured first: the choice used to take the whole row, and the
                            // Sort chip was squeezed to no width (it could not be seen or tapped, and its label stood up as a tall empty gap).
                            ConnectedChoice(listOf(stringResource(R.string.recent), stringResource(R.string.on_this_device), stringResource(R.string.folder)), source, {
                                // With no folder yet, Folder is chosen only when the picker returns one: a cancel left an empty list
                                // that said "No saved files" and gave no way to pick a folder.
                                if (it == 2 && folderTree == null) folderPicker.launch(null) else source = it
                            }, Modifier.weight(1f))
                            var sortMenu by remember { mutableStateOf(false) }
                            Box {
                                // On a phone Sort is an icon button, so the three places keep labels that can be read ("On this" was cut).
                                if (win.compact) ExIconToggle(checked = settings.fileSort != FileSort.DATE_DESC, onCheckedChange = { sortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.sort_by)) }
                                else FilterChip(selected = settings.fileSort != FileSort.DATE_DESC, onClick = { sortMenu = true },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(FilterChipDefaults.IconSize)) },
                                    label = { Text(stringResource(R.string.sort_by)) })
                                DropdownMenu(sortMenu, { sortMenu = false }) {
                                    listOf(
                                        FileSort.DATE_DESC to R.string.sort_newest, FileSort.DATE_ASC to R.string.sort_oldest,
                                        FileSort.NAME_ASC to R.string.sort_name_az, FileSort.NAME_DESC to R.string.sort_name_za,
                                        FileSort.SIZE_DESC to R.string.sort_largest, FileSort.SIZE_ASC to R.string.sort_smallest,
                                        FileSort.TYPE to R.string.sort_type,
                                    ).forEach { (order, label) ->
                                        DropdownMenuItem(text = { Text(stringResource(label)) },
                                            leadingIcon = { if (settings.fileSort == order) Icon(Icons.Rounded.Check, null) },
                                            onClick = { sortMenu = false; scope.launch { ctx.prefs.setFileSort(order) } })
                                    }
                                }
                            }
                            if (settings.autoSave && win.compact) ExIconButton(onClick = onSettings) { Icon(Icons.Rounded.Save, stringResource(R.string.auto_save_on)) }
                            // A plain chip that opens Settings: as a selected filter chip it looked like a filter of the list.
                            else if (settings.autoSave) AssistChip(onClick = onSettings,
                                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(AssistChipDefaults.IconSize)) },
                                label = { Text(stringResource(R.string.auto_save_on)) })
                        }
                        if (source == 2) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (folderStack.isNotEmpty()) ExTextButton(onClick = { folderStack = folderStack.dropLast(1) }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, null); Spacer(Modifier.width(4.dp))
                                Text(folderStack.last().first, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            ExTextButton(onClick = { folderPicker.launch(null) }) { Text(stringResource(R.string.change_folder)) }
                        }
                        val names = listOf(stringResource(R.string.all), "PDF", stringResource(R.string.documents), stringResource(R.string.slides), stringResource(R.string.sheets), stringResource(R.string.images), stringResource(R.string.starred))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(names.size) { i -> FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(names[i], style = if (filter == i) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge) }) }
                            // Tags: one at a time, on top of the kind chosen above; a second tap clears it.
                            items(allTags.size) { i -> val t = allTags[i]; val on = tagFilter == t
                                FilterChip(selected = on, onClick = { tagFilter = if (on) null else t }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null, Modifier.size(FilterChipDefaults.IconSize)) },
                                    label = { Text(t, style = if (on) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
                        }
                    }
                }
                if (source == 2 && folderTree != null) {
                    val dirs = folderItems.filter { it.isDir && (query.isBlank() || nameMatches(it.name, query)) }
                    items(dirs.size, key = { "dir-" + dirs[it].uri }) { i ->
                        val d = dirs[i]
                        Surface(onClick = { folderDocumentId(d.uri.toUri())?.let { folderStack = folderStack + (d.name to it) } },
                            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Rounded.Folder, null, tint = MaterialTheme.colorScheme.primary)
                                Text(d.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.asName(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                if (shown.isEmpty() && !(source == 2 && folderItems.any { it.isDir })) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        // A search or a filter that finds nothing says so (it said "Nothing opened yet", which looked like lost files).
                        when {
                            query.isNotBlank() -> EmptyState(Icons.Rounded.SearchOff, stringResource(R.string.no_match_query, query.trim()), stringResource(R.string.no_match_body),
                                Modifier.fillMaxWidth().padding(top = 32.dp), action = { ExTonalButton(onClick = { query = "" }) { Text(stringResource(R.string.clear_search)) } })
                            filter != 0 || tagFilter != null -> EmptyState(Icons.Rounded.FilterAltOff, stringResource(R.string.no_files_filter), stringResource(R.string.no_files_filter_body),
                                Modifier.fillMaxWidth().padding(top = 32.dp), action = { ExTonalButton(onClick = { filter = 0; tagFilter = null }) { Text(stringResource(R.string.show_all)) } })
                            else -> EmptyState(Icons.Rounded.FolderOpen, if (source == 0) stringResource(R.string.nothing_opened) else stringResource(R.string.no_saved_files),
                                if (LocalScanEnabled.current) stringResource(R.string.empty_home_scan) else stringResource(R.string.empty_home),
                                Modifier.fillMaxWidth().padding(top = 32.dp),
                                action = { ExTonalButton(onClick = { picker.launch(Kind.openMimes) }) { Icon(Icons.Rounded.FileOpen, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.open_a_file)) } })
                        }
                    }
                } else {
                    var lastGroup = -1
                    for ((n, e) in shown.withIndex()) {
                        val g = if (settings.fileSort == FileSort.DATE_DESC) dateGroup(e.time) else -2
                        // Only the date sort has groups (Today, Yesterday, ...); other sorts are one plain list with no header.
                        if (g >= 0 && g != lastGroup) {
                            lastGroup = g
                            item(span = { GridItemSpan(maxLineSpan) }, key = "group-$g", contentType = "header") {
                                SectionTitle(stringResource(groupLabels[g]), Modifier.listMotion(this).padding(top = 8.dp))
                            }
                        }
                    item(key = e.uri, contentType = "row") {
                        DocRow(modifier = Modifier.listMotion(this), e = e, starred = e.uri in starred, enterIndex = n, selected = selected == e.uri && win.expanded, snippet = if (query.isNotBlank() && !e.name.contains(query, true)) hits[e.uri] else null,
                            onClick = {
                                if (e.isZip()) scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { ctx.unzipToLibrary(e) } }
                                    r.onSuccess { tick++; snack.showSnackbar(res.getQuantityString(R.plurals.extracted_n, it.size, it.size, APP_FOLDER)) }
                                        .onFailure { snack.showSnackbar(ctx.getString(R.string.extract_failed)) }
                                } else { DocOrigin.tap("recent", e.uri); open(e.uri.toUri()) }
                            },
                            onStar = { scope.launch { ctx.prefs.toggleStar(e.uri) } },
                            onShare = { ctx.share(e.uri.toUri()) },
                            onRemove = { remove(listOf(e)) }, picking = picking, checked = e.uri in picked, onPick = { pick(e.uri) },
                            onRename = { renameTarget = e },
                            onDuplicate = {
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { ctx.duplicate(e) } }
                                    r.onSuccess { tick++; snack.showSnackbar(ctx.getString(R.string.duplicated, APP_FOLDER)) }
                                        .onFailure { snack.showSnackbar(ctx.getString(R.string.duplicate_failed)) }
                                }
                            },
                            onExtract = if (e.isZip()) ({
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { ctx.unzipToLibrary(e) } }
                                    r.onSuccess { tick++; snack.showSnackbar(res.getQuantityString(R.plurals.extracted_n, it.size, it.size, APP_FOLDER)) }
                                        .onFailure { snack.showSnackbar(ctx.getString(R.string.extract_failed)) }
                                }
                            }) else null,
                            onSharePdf = if (e.kind != Kind.IMAGE) ({
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) { runCatching { ctx.shareAsPdf(e) }.getOrDefault(false) }
                                    if (!ok) snack.showSnackbar(ctx.getString(R.string.share_pdf_failed))
                                }
                            }) else null,
                            onMove = { moveTarget = e; movePicker.launch(null) },
                            removeLabel = removeLabel(e))
                    }
                    }
                }
                // The way to the trash: under the files saved on this device, where a deleted file was before.
                if (source == 1 && hasTrash && query.isBlank()) item(span = { GridItemSpan(maxLineSpan) }, key = "trash", contentType = "trash") {
                    Box(Modifier.listMotion(this).fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        ExTextButton(onClick = { trashOpen = true }) { Icon(Icons.Rounded.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.trash)) }
                    }
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().dragAndDropTarget(shouldStartDragAndDrop = { true }, target = dropTarget)) {
        if (win.expanded) {
            Row(Modifier.fillMaxSize()) {
                // Nothing open: the files use the whole window (a grid of rows). A document opens beside a narrower list.
                val sel = selected
                val listW by androidx.compose.animation.core.animateDpAsState(if (sel == null) win.widthDp.dp else (win.widthDp * 0.36f).dp.coerceIn(320.dp, 420.dp), androidx.compose.animation.core.tween(Motion.TRANSFORM, 0, Motion.emphasized), label = "listPane")
                list(Modifier.width(listW).fillMaxHeight())
                if (sel != null) {
                    VerticalDivider()
                    val reduce = LocalReducedMotion.current
                    val toEnd = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1f else 1f
                    Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                        if (!reduce && paneBack > 0f) {
                            val p = paneBack
                            translationX = 48.dp.toPx() * p * toEnd
                            alpha = 1f - 0.35f * p
                        }
                    }) { key(sel) { pane(sel.toUri()) { selected = null } } }
                }
            }
        } else list(Modifier.fillMaxSize())
    }

    if (tagging) {
        val chosen = pool.filter { it.uri in picked }
        if (chosen.isEmpty()) tagging = false
        else TagDialog(chosen.map { it.uri }, allTags, tags, onSet = { t, on -> scope.launch { ctx.prefs.setTag(chosen.map { it.uri }, t, on) } }, onClose = { tagging = false })
    }

    if (deleteTargets.isNotEmpty()) {
        val ts = deleteTargets
        AlertDialog(onDismissRequest = { deleteTargets = emptyList() },
            title = { Text(ts.singleOrNull()?.let { stringResource(R.string.delete_file_title, it.name) } ?: pluralStringResource(R.plurals.delete_files_title, ts.size, ts.size)) },
            text = { Text(stringResource(R.string.delete_file_message, APP_FOLDER)) },
            confirmButton = { ExTextButton(onClick = {
                deleteTargets = emptyList()
                scope.launch {
                    val left = withContext(Dispatchers.IO) { ts.filterNot { ctx.deleteLibraryForever(it.uri.toUri()) } }
                    (ts - left.toSet()).forEach { ctx.prefs.removeRecent(it.uri) }; tick++
                    left.firstOrNull()?.let { snack.showSnackbar(ctx.getString(R.string.cant_delete_file, it.name)) }
                }
            }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { ExTextButton(onClick = { deleteTargets = emptyList() }) { Text(stringResource(R.string.cancel)) } })
    }
    if (trashOpen) TrashDialog(onDismiss = { trashOpen = false }, onChanged = { tick++ })
    renameTarget?.let { t ->
        // Kept through a rotation; Enter renames; the field has focus; a failure shows in the snackbar like the rest of Home.
        var name by rememberSaveable(t.uri) { mutableStateOf(t.name.substringBeforeLast('.')) }
        val focus = remember { androidx.compose.ui.focus.FocusRequester() }
        LaunchedEffect(t.uri) { quietly { focus.requestFocus() } }
        val failed = stringResource(R.string.rename_failed)
        fun doRename() {
            if (cleanFileName(name).isBlank()) return
            val ext = t.name.substringAfterLast('.', ""); val full = cleanFileName(name) + if (ext.isEmpty()) "" else ".$ext"
            scope.launch {
                val nu = withContext(Dispatchers.IO) { if (full == t.name) t.uri.toUri() else ctx.renameDoc(t.uri.toUri(), full) }
                if (nu == null) snack.showSnackbar(failed)
                else { val shown = withContext(Dispatchers.IO) { ctx.queryMeta(nu).name }; ctx.prefs.renameRecent(t.uri, t.copy(uri = nu.toString(), name = shown)); if (selected == t.uri) selected = nu.toString(); tick++ }
            }
            renameTarget = null
        }
        AlertDialog(onDismissRequest = { renameTarget = null }, title = { Text(stringResource(R.string.rename)) },
            // A name with no dot has no type to show (before, "README" showed ".README" after the field).
            text = { OutlinedTextField(name, { name = it }, Modifier.focusRequester(focus), singleLine = true, suffix = t.name.substringAfterLast('.', "").takeIf { it.isNotEmpty() }?.let { e -> { Text(".$e") } },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { doRename() })) },
            confirmButton = { ExTextButton(enabled = cleanFileName(name).isNotBlank(), onClick = { doRename() }) { Text(stringResource(R.string.rename)) } },
            dismissButton = { ExTextButton(onClick = { renameTarget = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

