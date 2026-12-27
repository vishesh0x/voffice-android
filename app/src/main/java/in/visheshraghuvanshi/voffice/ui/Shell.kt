package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

/** False on desktop-class devices unless scanning was turned on in Settings: every scan entry point checks it. */
val LocalScanEnabled = androidx.compose.runtime.compositionLocalOf { true }

/** Space screens keep free at the end of scrolling content (the compact bar is docked, so only breathing room is needed). */
val PillClearance = 16.dp

enum class Dest(@androidx.annotation.StringRes val label: Int, val icon: ImageVector, val route: String) {
    Files(R.string.files, Icons.Rounded.FolderOpen, "home"),
    Tools(R.string.tools, Icons.Rounded.Handyman, "tools"),
    Scan(R.string.scans, Icons.Rounded.DocumentScanner, "scans"),
    Settings(R.string.settings, Icons.Rounded.Settings, "settings"),
}

/**
 * Adaptive navigation. Compact windows get a docked bar (hairline on top, labelled tabs, a vermilion create key in the middle);
 * medium and larger windows get a collapsible [WideNavigationRail] with the create button as its FAB.
 */
@Composable
fun NavShell(current: Dest?, onNavigate: (Dest) -> Unit, onAdd: () -> Unit, content: @Composable () -> Unit) {
    val win = LocalWin.current
    val scanOn = LocalScanEnabled.current
    // One shell for the whole app: it stays put while screens move, and slides away on full-screen destinations.
    var last by remember { mutableStateOf(Dest.Files) }
    if (current != null) last = current
    // The window is drawn behind the keyboard too, so the shell keeps every screen above it: a field or the text cursor that is typed
    // in stays in view, and the end of a list can be reached. The bar of tabs gives its place to the screen meanwhile.
    val density = androidx.compose.ui.platform.LocalDensity.current
    val ime = WindowInsets.ime
    val typing by remember(density, ime) { derivedStateOf { ime.getBottom(density) > 0 } }
    val visible = current != null && !(typing && win.compact)
    if (win.compact) {
        // The bar takes the navigation-bar inset itself, so the screen above it does not pad for it again.
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth().then(if (visible) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) { content() }
            AnimatedVisibility(visible,
                enter = expandVertically(Motion.enter(), expandFrom = Alignment.Top) + fadeIn(Motion.enter()),
                exit = shrinkVertically(Motion.exit(), shrinkTowards = Alignment.Top) + fadeOut(Motion.exit())) { PillNav(last, onNavigate, onAdd) }
        }
    } else {
        // A short window (a phone held sideways is about 360-412 dp tall) has no room for the menu key, the create button and four
        // items: Settings fell off the bottom. There the rail stays narrow, the create button moves in with the items, and they scroll.
        val short = win.heightDp < 560
        val state = rememberWideNavigationRailState(initialValue = if (win.large && !short) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed)
        LaunchedEffect(short) { if (short) state.collapse() }
        val scope = rememberCoroutineScope()
        val fab: @Composable () -> Unit = {
            FloatingActionButton(onClick = onAdd, shape = `in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.fab, containerColor = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) { Icon(Icons.Rounded.Add, stringResource(R.string.create_or_open)) }
        }
        val items: @Composable () -> Unit = {
            val railInk = MaterialTheme.colorScheme.onSurface
            Dest.entries.filter { it != Dest.Scan || scanOn }.forEach {
                // Material's indicator is always a pill; the theme's box is drawn behind the selected item instead.
                val on = it == last
                WideNavigationRailItem(railExpanded = state.targetValue == WideNavigationRailValue.Expanded,
                    icon = { Icon(it.icon, null) }, label = { Text(stringResource(it.label)) },
                    selected = on, onClick = { onNavigate(it) },
                    colors = WideNavigationRailItemDefaults.colors().copy(selectedIndicatorColor = Color.Transparent),
                    // The box alone was 1.2:1 against the paper; a 3dp ink bar at the start edge marks the selected place, as the phone bar's top bar does.
                    modifier = Modifier.padding(horizontal = 8.dp).clip(`in`.visheshraghuvanshi.voffice.ui.theme.LocalControls.current.button)
                        .background(if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .then(if (on) Modifier.drawBehind { drawRect(railInk, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) } else Modifier))
            }
        }
        // The rail takes the start-side system bar and cutout insets itself, so the page beside it does not pad for them again.
        val railInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start)
        Row(Modifier.fillMaxSize().imePadding()) {
            // The rail's width change re-lays out the page beside it every frame, so it uses short fixed tweens (no spring tail).
            AnimatedVisibility(visible, enter = expandHorizontally(Motion.enter()) + fadeIn(Motion.enter()), exit = shrinkHorizontally(Motion.exit()) + fadeOut(Motion.exit())) {
            if (short) WideNavigationRail(state = state, contentPadding = PaddingValues(top = 8.dp)) {
                Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    fab(); Spacer(Modifier.height(12.dp)); items()
                }
            } else WideNavigationRail(
                state = state,
                header = {
                    Column(Modifier.padding(start = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ExIconButton(onClick = { scope.launch { if (state.targetValue == WideNavigationRailValue.Expanded) state.collapse() else state.expand() } }) {
                            Icon(if (state.targetValue == WideNavigationRailValue.Expanded) Icons.AutoMirrored.Rounded.MenuOpen else Icons.Rounded.Menu,
                                stringResource(if (state.targetValue == WideNavigationRailValue.Expanded) R.string.collapse_navigation else R.string.expand_navigation))
                        }
                        fab()
                    }
                },
            ) { items() }
            }
            Box(Modifier.weight(1f).fillMaxHeight().then(if (visible) Modifier.consumeWindowInsets(railInsets) else Modifier)) { content() }
        }
    }
}

@Composable
private fun PillNav(current: Dest, onNavigate: (Dest) -> Unit, onAdd: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val reduce = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    @Composable fun RowScope.Item(d: Dest) {
        val on = d == current
        val label = stringResource(d.label)
        val src = remember { MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val fg by animateColorAsState(if (on) cs.onSurface else cs.onSurfaceVariant, Motion.small(), label = "navFg")
        // The indicator grows from its middle by scale (drawn by the compositor, no layout per frame).
        val bar by animateFloatAsState(if (on) 1f else 0f, if (reduce) snap() else tween(Motion.ENTER - 40, 0, Motion.emphasized), label = "navBar")
        val iconLift by animateFloatAsState(if (on) 1f else 0f, if (reduce) snap() else Motion.small(), label = "navIcon")
        Column(Modifier.weight(1f).fillMaxHeight()
            // selectable() gives Tab semantics with the selected state; the ripple doubles as the keyboard / D-pad focus indicator.
            .selectable(selected = on, interactionSource = src, indication = ripple(bounded = false, radius = 36.dp), role = Role.Tab) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); onNavigate(d)
            }
            .semantics { contentDescription = label }
            .pressFeedback(src), horizontalAlignment = Alignment.CenterHorizontally) {
            // The current tab is marked like a ruled line: a short ink bar on the bar's top edge.
            Box(Modifier.width(20.dp).height(2.dp).graphicsLayer { scaleX = bar; alpha = bar }.clip(RoundedCornerShape(1.dp)).background(cs.onSurface))
            Spacer(Modifier.height(9.dp))
            // The chosen tab's icon grows a touch, so the change is seen on the icon and not only on the thin bar.
            Icon(d.icon, null, Modifier.size(24.dp).graphicsLayer { val k = 1f + 0.08f * iconLift; scaleX = k; scaleY = k }, tint = fg)
            // Long labels in some languages (German "Einstellungen") shrink to fit the item instead of being cut.
            val st = if (on) MaterialTheme.typography.labelSmallEmphasized else MaterialTheme.typography.labelSmall
            // Not below 10sp (8sp could not be read); a label that still does not fit ends in "…" and TalkBack reads it whole.
            androidx.compose.foundation.text.BasicText(label, Modifier.padding(top = 3.dp, start = 2.dp, end = 2.dp), style = st.copy(color = fg), maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = st.fontSize))
        }
    }
    val addSrc = remember { MutableInteractionSource() }
    val addLabel = stringResource(R.string.create_or_open)
    Surface(color = cs.background) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = cs.outlineVariant)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 64.dp).selectableGroup(), verticalAlignment = Alignment.CenterVertically) {   // grows with large text (the items fill its height)
                Item(Dest.Files); Item(Dest.Tools)
                // The single hero action of the shell: the vermilion key.
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(48.dp).pressFeedback(addSrc).clip(RoundedCornerShape(14.dp)).background(cs.tertiary)
                        .clickable(interactionSource = addSrc, indication = ripple(color = cs.onTertiary), role = Role.Button, onClickLabel = addLabel) {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm); onAdd()
                        }
                        .semantics { contentDescription = addLabel }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Add, null, tint = cs.onTertiary, modifier = Modifier.size(26.dp))
                    }
                }
                if (LocalScanEnabled.current) Item(Dest.Scan)
                Item(Dest.Settings)
            }
        }
    }
}
