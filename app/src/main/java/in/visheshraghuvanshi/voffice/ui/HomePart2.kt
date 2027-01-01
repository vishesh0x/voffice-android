package `in`.visheshraghuvanshi.voffice.ui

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

@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, placeholder: String = stringResource(R.string.search_files)) {
    val cs = MaterialTheme.colorScheme
    val none = androidx.compose.ui.graphics.Color.Transparent
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
        placeholder = { Text(placeholder, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) ExIconButton(onClick = { onChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_search)) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = cs.surfaceContainerLowest, unfocusedContainerColor = cs.surfaceContainerLowest,
            focusedBorderColor = cs.onSurface, unfocusedBorderColor = cs.outline, unfocusedLeadingIconColor = cs.onSurfaceVariant),   // outline: 3.5:1, so the field can be found (the hairline was 1.4:1)
    )
}

@Composable
internal fun DocRow(
    modifier: Modifier = Modifier,
    e: DocEntry, starred: Boolean, enterIndex: Int, selected: Boolean, snippet: String? = null, onClick: () -> Unit, onStar: () -> Unit, onShare: () -> Unit,
    onRemove: () -> Unit, onRename: (() -> Unit)?, removeLabel: String,
    picking: Boolean = false, checked: Boolean = false, onPick: () -> Unit = {},
    onDuplicate: (() -> Unit)? = null, onExtract: (() -> Unit)? = null, onSharePdf: (() -> Unit)? = null, onMove: (() -> Unit)? = null,
) {
    var menu by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    val ctx = LocalContext.current
    // Rename only where the storage allows it (a read-only provider or a shared link does not): checked when the menu opens.
    val renamable by produceState(false, e.uri, menu) { if (menu && onRename != null) value = withContext(Dispatchers.IO) { ctx.canRename(e.uri.toUri()) } }
    // Right-click (mouse or touchpad) opens the same menu as the ⋮ button; a long press starts selection. While files are picked, a tap
    // adds or takes away this file.
    val hi = selected || checked
    val stateText = if (picking) stringResource(if (checked) R.string.state_selected else R.string.state_not_selected) else null
    Surface(onClick = { if (picking) onPick() else onClick() }, interactionSource = src,
        modifier = modifier.originBounds("recent", e.uri, MaterialTheme.shapes.large).staggeredEntrance(enterIndex).bouncy(src, Motion.PRESS_SCALE_CARD)
            .onSecondaryClick(onLongPress = onPick) { menu = true }
            .semantics { if (stateText != null) stateDescription = stateText },
        shape = MaterialTheme.shapes.large,
        color = if (hi) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (hi) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant)) {
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DocThumb(e.uri.toUri(), e.kind, 52.dp, version = e.time xor e.size, name = e.name)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.name, Modifier.weight(1f, fill = false), style = (if (selected) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.titleMedium).asName(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (starred) Icon(Icons.Rounded.Star, stringResource(R.string.starred_badge), Modifier.padding(start = 4.dp).size(15.dp), tint = `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current)
                }
                // A content match: the line it is on, under the name.
                snippet?.let { Text(it, style = MaterialTheme.typography.bodySmall.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Text(listOfNotNull(stringResource(e.kind.label), if (e.size > 0) niceSize(e.size) else null, if (e.time > 0) niceDate(e.time) else null).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (picking) Icon(if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.padding(12.dp).size(24.dp),
                tint = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
            else Box {
                ExIconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(if (starred) R.string.unstar else R.string.star)) }, leadingIcon = { Icon(if (starred) Icons.Rounded.StarBorder else Icons.Rounded.Star, null) }, onClick = { menu = false; onStar() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.open_in_new_window)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { menu = false; ctx.openInNewWindow(e.uri.toUri()) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; onShare() })
                    onSharePdf?.let { DropdownMenuItem(text = { Text(stringResource(R.string.share_as_pdf)) }, leadingIcon = { Icon(Icons.Rounded.PictureAsPdf, null) }, onClick = { menu = false; it() }) }
                    onDuplicate?.let { DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { menu = false; it() }) }
                    onExtract?.let { DropdownMenuItem(text = { Text(stringResource(R.string.extract_zip)) }, leadingIcon = { Icon(Icons.Rounded.Archive, null) }, onClick = { menu = false; it() }) }
                    onMove?.let { DropdownMenuItem(text = { Text(stringResource(R.string.move_to_folder)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) }, onClick = { menu = false; it() }) }
                    onRename?.takeIf { renamable }?.let { DropdownMenuItem(text = { Text(stringResource(R.string.rename)) }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, onClick = { menu = false; it() }) }
                    DropdownMenuItem(text = { Text(removeLabel) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; onRemove() })
                }
            }
        }
    }
}

/**
 * The toolbar while files are picked: the count with a way out, then select all, star, share, merge (two or more PDFs) and delete.
 * It floats at the bottom, as the page organizer's does.
 */
@Composable
internal fun SelectionBar(
    chosen: List<DocEntry>, allStarred: Boolean, merging: Boolean,
    onClear: () -> Unit, onAll: () -> Unit, onStar: (Boolean) -> Unit, onShare: () -> Unit, onTag: () -> Unit, onMerge: () -> Unit, onRemove: () -> Unit,
    onZip: () -> Unit = {},
) {
    val some = chosen.isNotEmpty()
    val canMerge = chosen.size >= 2 && chosen.all { it.kind == Kind.PDF } && !merging
    Box(Modifier.fillMaxWidth().windowInsetsPadding(belowTheBar()).padding(bottom = 16.dp), contentAlignment = Alignment.Center) {
        HorizontalFloatingToolbar(expanded = true, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.toolbar,
            leadingContent = {
                ExIconButton(onClear) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_selection)) }
                Text(stringResource(R.string.n_selected, chosen.size), Modifier.padding(end = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge)
            },
            trailingContent = {
                ExIconButton(onRemove, enabled = some) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete)) }
            },
            content = {
                // A phone is too narrow for eight buttons (about 480dp): there, Select all, Tags, Zip and Merge go in a More menu,
                // so Delete and the count always stay on screen.
                val narrow = LocalWin.current.widthDp < 520
                if (!narrow) ExIconButton(onAll) { Icon(Icons.Rounded.SelectAll, stringResource(R.string.select_all)) }
                ExIconButton({ onStar(!allStarred) }, enabled = some) {
                    Icon(if (allStarred) Icons.Rounded.StarBorder else Icons.Rounded.Star, stringResource(if (allStarred) R.string.unstar else R.string.star))
                }
                ExIconButton(onShare, enabled = some) { Icon(Icons.Rounded.Share, stringResource(R.string.share)) }
                if (narrow) {
                    var more by remember { mutableStateOf(false) }
                    Box {
                        if (merging) LoadingIndicator(Modifier.padding(horizontal = 12.dp).size(24.dp))
                        else ExIconButton({ more = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more_actions)) }
                        DropdownMenu(more, { more = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.select_all)) }, leadingIcon = { Icon(Icons.Rounded.SelectAll, null) }, onClick = { more = false; onAll() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.tags)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null) }, enabled = some, onClick = { more = false; onTag() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.make_zip)) }, leadingIcon = { Icon(Icons.Rounded.Archive, null) }, enabled = some, onClick = { more = false; onZip() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.merge)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.CallMerge, null) }, enabled = canMerge, onClick = { more = false; onMerge() })
                        }
                    }
                } else {
                    ExIconButton(onTag, enabled = some) { Icon(Icons.AutoMirrored.Rounded.Label, stringResource(R.string.tags)) }
                    ExIconButton(onZip, enabled = some) { Icon(Icons.Rounded.Archive, stringResource(R.string.make_zip)) }
                    if (merging) LoadingIndicator(Modifier.padding(horizontal = 12.dp).size(24.dp))
                    else ExIconButton(onMerge, enabled = canMerge) { Icon(Icons.AutoMirrored.Rounded.CallMerge, stringResource(R.string.merge)) }
                }
            })
    }
}

/**
 * Tags for the files picked on Home: every tag in use with a box (ticked when all the files have it, a dash when some do), and a field
 * for a new tag. Each change is kept at once.
 */
@Composable
internal fun TagDialog(uris: List<String>, all: List<String>, tags: Map<String, Set<String>>, onSet: (String, Boolean) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    fun add() { val t = name.trim(); if (t.isNotEmpty()) { onSet(t, true); name = "" } }
    AlertDialog(onDismissRequest = onClose,
        title = { Text(pluralStringResource(R.plurals.tag_n_files, uris.size, uris.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (all.isEmpty()) Text(stringResource(R.string.tags_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (t in all) {
                    val n = uris.count { tags[it]?.contains(t) == true }
                    val state = when (n) { 0 -> androidx.compose.ui.state.ToggleableState.Off; uris.size -> androidx.compose.ui.state.ToggleableState.On; else -> androidx.compose.ui.state.ToggleableState.Indeterminate }
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                        .toggleable(value = n == uris.size, role = androidx.compose.ui.semantics.Role.Checkbox) { onSet(t, n != uris.size) }
                        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TriStateCheckbox(state, null)
                        Text(t, Modifier.padding(start = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                    label = { Text(stringResource(R.string.new_tag)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { add() }),
                    trailingIcon = { ExIconButton(::add, enabled = name.isNotBlank()) { Icon(Icons.Rounded.Add, stringResource(R.string.add_tag)) } })
            }
        },
        confirmButton = { ExTextButton(onClose) { Text(stringResource(R.string.done)) } })
}

/** Four quick actions in one row: white index cards edged with a hairline, ink icon over a label; Scan carries the vermilion mark. */
@Composable
internal fun QuickActions(onScan: () -> Unit, onOpen: () -> Unit, onTools: () -> Unit, onConvert: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    @Composable fun RowScope.Act(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, go: () -> Unit) {
        val src = remember { MutableInteractionSource() }
        Surface(onClick = go, interactionSource = src, shape = MaterialTheme.shapes.large, color = c.surfaceContainerLowest, contentColor = c.onSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, c.outlineVariant),
            modifier = Modifier.weight(1f).height(76.dp).bouncy(src).semantics { contentDescription = label }) {
            Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = tint)
                Text(label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (LocalScanEnabled.current) Act(stringResource(R.string.scan), Icons.Rounded.DocumentScanner, `in`.visheshraghuvanshi.voffice.ui.theme.LocalAccentInk.current, onScan)
        Act(stringResource(R.string.open), Icons.Rounded.FileOpen, c.onSurface, onOpen)
        Act(stringResource(R.string.convert), Icons.Rounded.SwapHoriz, c.onSurface, onConvert)
        Act(stringResource(R.string.pdf_tools), Icons.Rounded.Handyman, c.onSurface, onTools)
    }
}

internal val groupLabels = listOf(R.string.group_today, R.string.group_yesterday, R.string.group_this_week, R.string.group_earlier)

/** 0 today, 1 yesterday, 2 earlier this week (last 7 days), 3 earlier. */
internal fun dateGroup(time: Long): Int {
    if (time <= 0) return 3
    val day = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    return when { time >= day -> 0; time >= day - 86_400_000L -> 1; time >= day - 6 * 86_400_000L -> 2; else -> 3 }
}

/** Quick access: the starred files as one row of small cards with a preview. Tap opens; right-click or long press shows a menu. */
@Composable
internal fun StarredStrip(entries: List<DocEntry>, onOpen: (DocEntry) -> Unit, onUnstar: (DocEntry) -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.starred), Modifier.padding(start = 4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.uri }) { e ->
                var menu by remember { mutableStateOf(false) }
                val src = remember { MutableInteractionSource() }
                val uri = remember(e.uri) { e.uri.toUri() }
                Surface(onClick = { onOpen(e) }, interactionSource = src, shape = MaterialTheme.shapes.large, color = cs.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.width(208.dp).originBounds("starred", e.uri, MaterialTheme.shapes.large).bouncy(src, 0.97f).onSecondaryClick { menu = true }) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DocThumb(uri, e.kind, 40.dp, version = e.time xor e.size, name = e.name)
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.titleSmall.asName(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(e.kind.label), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.unstar)) }, leadingIcon = { Icon(Icons.Rounded.StarBorder, null) }, onClick = { menu = false; onUnstar(e) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.open_in_new_window)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { menu = false; ctx.openInNewWindow(uri) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; ctx.share(uri) })
                    }
                }
            }
        }
    }
}

/** What Delete does to [e]: a file in the app's folder goes to the trash, all others only leave the recents. */
@Composable
internal fun removeLabel(e: DocEntry) = stringResource(if (`in`.visheshraghuvanshi.voffice.core.isLibraryUri(e.uri)) R.string.delete_file else R.string.remove_from_recents)

/** "Jump back in": the latest documents as a carousel of large previews (M3 multi-browse carousel). */
@Composable
internal fun JumpBackIn(entries: List<DocEntry>, starred: Set<String>, onOpen: (DocEntry) -> Unit, onStar: (DocEntry) -> Unit, onShare: (DocEntry) -> Unit, onRemove: (DocEntry) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.jump_back_in), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        val state = androidx.compose.material3.carousel.rememberCarouselState { entries.size }
        androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel(
            state = state, preferredItemWidth = 200.dp, itemSpacing = 8.dp, modifier = Modifier.fillMaxWidth().height(232.dp),
        ) { i ->
            val e = entries[i]
            val uri = e.uri.toUri()
            val px = with(androidx.compose.ui.platform.LocalDensity.current) { 220.dp.roundToPx() }
            val ver = e.time xor e.size
            val bmp by produceState(Previews.cached(uri, px, ver), uri, ver) { value = Previews.cached(uri, px, ver) ?: withContext(Dispatchers.IO) { Previews.render(ctx, uri, e.kind, px, ver) } }
            val st = e.kind.style()
            val label = stringResource(R.string.open_named, e.name)
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().maskClip(MaterialTheme.shapes.large).originBounds("hero", e.uri, MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(onClickLabel = label) { onOpen(e) }.semantics { contentDescription = label }.onSecondaryClick { menu = true }) {
                val b = bmp
                // Right-click or long press: the same menu as a file row (every kind of file).
                DropdownMenu(menu, { menu = false }) {
                    val star = e.uri in starred
                    DropdownMenuItem(text = { Text(stringResource(if (star) R.string.unstar else R.string.star)) }, leadingIcon = { Icon(if (star) Icons.Rounded.StarBorder else Icons.Rounded.Star, null) }, onClick = { menu = false; onStar(e) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.open_in_new_window)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = { menu = false; ctx.openInNewWindow(uri) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { menu = false; onShare(e) })
                    // A file in the app's folder goes to the trash, as from its row: the menu said that it only leaves the recents.
                    DropdownMenuItem(text = { Text(removeLabel(e)) }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; onRemove(e) })
                }
                Column(Modifier.fillMaxSize()) {
                    // The preview keeps the file's real shape: a page for documents and PDFs, a 16:9 slide, a sheet corner.
                    val aspect = Previews.aspect(e.kind)
                    Box(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp), contentAlignment = if (aspect >= 1f) Alignment.Center else Alignment.TopCenter) {
                        val paper = if (aspect >= 1f) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxHeight().aspectRatio(aspect, matchHeightConstraintsFirst = true)
                        Box(paper) {
                            Box(Modifier.fillMaxSize().shadow(1.dp, MaterialTheme.shapes.extraSmall).clip(MaterialTheme.shapes.extraSmall).background(androidx.compose.ui.graphics.Color.White), contentAlignment = Alignment.Center) {
                                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
                                else Icon(st.icon, null, Modifier.size(40.dp), tint = e.kind.paperInk())
                            }
                            KindSticker(e.kind, e.name, Modifier.align(Alignment.BottomEnd).offset(5.dp, 4.dp))
                        }
                    }
                    // The carousel narrows items at its edges by masking, not by laying them out again, so a label would be cut in the
                    // middle of a word. The label starts at the visible edge and fades out as the item narrows.
                    val info = carouselItemDrawInfo
                    Column(Modifier.fillMaxWidth().graphicsLayer {
                        val full = info.maxSize
                        val shown = if (full > 0f) (info.maskRect.width / full) else 1f
                        alpha = ((shown - 0.7f) / 0.25f).coerceIn(0f, 1f)
                        translationX = info.maskRect.left
                    }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(e.name, style = MaterialTheme.typography.titleSmall.asName(), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.dot).background(st.accent))
                            Text(stringResource(e.kind.label), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
