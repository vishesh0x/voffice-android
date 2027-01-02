package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.AppLock
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import `in`.visheshraghuvanshi.voffice.core.*
import `in`.visheshraghuvanshi.voffice.prefs
import androidx.compose.ui.res.stringResource
import `in`.visheshraghuvanshi.voffice.R

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by ctx.prefs.settings.collectAsState(Settings())
    val desktop = remember { Device.isDesktop(ctx) }
    val scanOn = !desktop || s.scanOnDesktop
    val scroll = screenBarScroll()
    var licences by remember { mutableStateOf(false) }
    if (licences) LicencesDialog { licences = false }
    // Messages on this screen are snackbars, as on Home (they were toasts here).
    val snack = remember { SnackbarHostState() }
    Scaffold(Modifier.nestedScroll(scroll.nestedScrollConnection), snackbarHost = { SnackbarHost(snack) }, topBar = {
        ScreenBar(stringResource(R.string.settings), stringResource(R.string.appearance_reading_and_storage), scroll,
            TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer))
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 680.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (LocalWin.current.compact) PillClearance else 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // Order: how it looks and reads first, then saving, privacy, scanning, text and the rest; About at the end.
                HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.Palette, stringResource(R.string.appearance))
                    ConnectedChoice(listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark), "AMOLED"), s.theme.ordinal, { scope.launch { ctx.prefs.setTheme(ThemeMode.entries[it]) } })
                    when (s.theme) { ThemeMode.AMOLED -> stringResource(R.string.amoled_hint); ThemeMode.SYSTEM -> stringResource(R.string.theme_system_hint); else -> null }
                        ?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (Build.VERSION.SDK_INT >= 31) SwitchRow(stringResource(R.string.material_you_colours), stringResource(R.string.material_you_hint), s.dynamic) { scope.launch { ctx.prefs.setDynamic(it) } }
                } }
                LanguageCard()
                HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.AutoStories, stringResource(R.string.reading))
                    Text(stringResource(R.string.page_appearance), style = MaterialTheme.typography.titleSmall)
                    ConnectedChoice(PageModes.map { stringResource(it) }, s.pageMode, { scope.launch { ctx.prefs.setPageMode(it) } })
                    Text(stringResource(R.string.pages_always_open_exactly_as), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SwitchRow(stringResource(R.string.keep_screen_on), null, s.keepAwake) { scope.launch { ctx.prefs.setAwake(it) } }
                } }
                HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.Save, stringResource(R.string.auto_save_title))
                    SwitchRow(stringResource(R.string.auto_save_title), stringResource(R.string.auto_save_hint), s.autoSave) { scope.launch { ctx.prefs.setAutoSave(it) } }
                } }
                HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardTitle(Icons.Rounded.FolderOpen, stringResource(R.string.where_files_are_saved))
                    Text(stringResource(R.string.storage_location_info, APP_FOLDER), style = MaterialTheme.typography.bodyMedium)
                } }
                HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.Lock, stringResource(R.string.privacy))
                    // Turning the lock on or off asks the system prompt first, so the person holding the phone is the owner.
                    SwitchRow(stringResource(R.string.app_lock_title), stringResource(R.string.app_lock_hint), s.appLock) { on ->
                        val act = ctx.findActivity()
                        if (!AppLock.canUse(ctx) || act == null) scope.launch { snack.showSnackbar(ctx.getString(R.string.app_lock_needs_screen_lock)) }
                        else AppLock.authenticate(act, ctx.getString(if (on) R.string.app_lock_title else R.string.app_lock_off)) { ok -> if (ok) scope.launch { ctx.prefs.setAppLock(on) } }
                    }
                } }
                if (scanOn) HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.DocumentScanner, stringResource(R.string.scan_quality_title))
                    ConnectedChoice(listOf(stringResource(R.string.quality_standard), stringResource(R.string.quality_high), stringResource(R.string.quality_maximum)), s.scanQuality, { scope.launch { ctx.prefs.setScanQuality(it) } })
                    Text(stringResource(R.string.scan_quality_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                if (desktop) HairCard { Column(Modifier.padding(16.dp)) {
                    SwitchRow(stringResource(R.string.scan_on_computer), stringResource(R.string.scan_on_computer_hint), s.scanOnDesktop) { scope.launch { ctx.prefs.setScanOnDesktop(it) } }
                } }
                if (OCR_AVAILABLE) HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CardTitle(Icons.Rounded.TextFields, stringResource(R.string.text_recognition))
                    ConnectedChoice(listOf(stringResource(R.string.latin), "देवनागरी", "中文", "日本語", "한국어"), s.ocrScript.ordinal, { scope.launch { ctx.prefs.setOcrScript(OcrScript.entries[it]) } })
                    Text(stringResource(R.string.ocr_script_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } }
                MacroCard()
                CustomFontCard { scope.launch { snack.showSnackbar(it) } }
                // Keyboard shortcuts only where there is a keyboard (a phone without one listed Ctrl keys).
                if (desktop || androidx.compose.ui.platform.LocalConfiguration.current.keyboard != android.content.res.Configuration.KEYBOARD_NOKEYS) HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardTitle(Icons.Rounded.Keyboard, stringResource(R.string.keyboard_shortcuts))
                    listOf("Ctrl + O" to stringResource(R.string.open_a_file), "Ctrl + S" to stringResource(R.string.shortcut_save), "Ctrl + F" to stringResource(R.string.shortcut_find), "Ctrl + B / I / U" to stringResource(R.string.shortcut_format),
                        "Ctrl + Z" to stringResource(R.string.shortcut_undo), "← → PgUp PgDn" to stringResource(R.string.shortcut_turn_pages), "Esc" to stringResource(R.string.shortcut_leave)).forEach { (k, v) ->
                        Row { Text(k, Modifier.width(150.dp), style = MaterialTheme.typography.labelLarge); Text(v, style = MaterialTheme.typography.bodyMedium) } }
                } }
                CrashLogCard()
                ExOutlinedButton(onClick = { scope.launch { ctx.prefs.setOnboarded(false) } }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Replay, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.replay_the_intro)) }
                // Who we are: the mark, the version and the offline promise, quietly on paper.
                HairCard {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BrandMark(size = 48.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(aboutLine(), style = MaterialTheme.typography.headlineSmall)
                            Text(stringResource(R.string.this_app_has_no_internet), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExOutlinedButton({ openWeb(ctx, PRIVACY_URL) }) {
                                    Icon(Icons.Rounded.PrivacyTip, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.privacy_policy))
                                }
                                ExOutlinedButton({ licences = true }) {
                                    Icon(Icons.Rounded.Gavel, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.open_source_licences))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Card heading: the section icon in plain ink, then the title. */
@Composable
private fun CardTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.semantics { heading() }) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is the switch, so TalkBack reads its title and state together and the label is a touch target too.
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.titleSmall); sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        BoxSwitch(checked, null)
    }
}

/** The privacy policy (Google Play asks for one inside the app as well as on the store listing). */
private const val PRIVACY_URL = "https://voffice.visheshraghuvanshi.in/privacy"

/** The app has no internet permission: this only hands the address to a browser, if there is one. */
private fun openWeb(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, url.toUri())) }
        .onFailure { android.widget.Toast.makeText(ctx, url, android.widget.Toast.LENGTH_LONG).show() }
}

/** "Voffice 2.0.0": the name and the installed version, read from the app itself. */
@Composable
private fun aboutLine(): String {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val version = remember {
        runCatching {
            @Suppress("DEPRECATION") // the pre-33 call, kept for minSdk 29
            val info = if (android.os.Build.VERSION.SDK_INT >= 33) {
                ctx.packageManager.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
            info.versionName
        }.getOrNull() ?: ""
    }
    return stringResource(R.string.app_name) + " " + version
}

/** The app's language: the system language or one of the translated ones ([AppLanguage]). Works on every Android version. */
@Composable
private fun LanguageCard() {
    val ctx = LocalContext.current
    val act = ctx as? android.app.Activity
    var open by remember { mutableStateOf(false) }
    val tag = remember(open) { AppLanguage.current(ctx) }
    val system = stringResource(R.string.theme_system)
    val label = AppLanguage.choices.firstOrNull { it.first == tag }?.second ?: system
    HairCard(onClick = { open = true }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.language), style = MaterialTheme.typography.titleMedium)
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf("" to system) + AppLanguage.choices).forEach { (t, name) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = t == tag, role = androidx.compose.ui.semantics.Role.RadioButton) {
                        open = false
                        if (t != tag && act != null) AppLanguage.set(act, t)
                    }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = t == tag, onClick = null); Spacer(Modifier.width(12.dp))
                        Text(name, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Import a .ttf/.otf font for file and document names (kept in private storage; nothing leaves the device). */
@Composable
private fun CustomFontCard(say: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(CustomFonts.activeName(ctx)) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val family = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CustomFonts.import(ctx, uri) }
            if (family == null) say(ctx.getString(R.string.font_not_valid))
            else {
                name = CustomFonts.activeName(ctx)
                `in`.visheshraghuvanshi.voffice.ui.theme.loadCustomFont(ctx)
                say(ctx.getString(R.string.font_imported, family))
            }
        }
    }
    HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardTitle(Icons.Rounded.FontDownload, stringResource(R.string.custom_font))
        Text(name ?: stringResource(R.string.no_custom_font), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.custom_font_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExOutlinedButton(onClick = { picker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream")) }) {
                Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.import_font))
            }
            if (name != null) ExOutlinedButton(onClick = {
                CustomFonts.remove(ctx); name = null
                `in`.visheshraghuvanshi.voffice.ui.theme.loadCustomFont(ctx)
            }) { Text(stringResource(R.string.remove_font)) }
        }
    } }
}

/** Local crash logs (see core/CrashLog.kt): list, read, share by hand, or delete. Nothing leaves the device on its own. */
/** The files that may always run their macros: how many there are, and a way to turn them all off again. */
@Composable
private fun MacroCard() {
    val ctx = LocalContext.current
    var n by remember { mutableIntStateOf(`in`.visheshraghuvanshi.voffice.core.MacroRules.of(ctx).kept().toInt()) }
    HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardTitle(Icons.Rounded.Code, stringResource(R.string.macros))
        Text(stringResource(R.string.macro_files, n.toString()), style = MaterialTheme.typography.bodyMedium)
        ExOutlinedButton(enabled = n > 0, onClick = { `in`.visheshraghuvanshi.voffice.core.MacroRules.forgetAll(ctx); n = 0 }) { Text(stringResource(R.string.macro_all_off)) }
    } }
}

@Composable
private fun CrashLogCard() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var logs by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
    var open by remember { mutableStateOf<java.io.File?>(null) }
    LaunchedEffect(Unit) { logs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CrashLog.list(ctx) } }
    HairCard { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardTitle(Icons.Rounded.BugReport, stringResource(R.string.crash_logs))
        Text(stringResource(R.string.crash_logs_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (logs.isEmpty()) Text(stringResource(R.string.crash_logs_none), style = MaterialTheme.typography.bodyMedium)
        logs.forEach { f ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(f.name.removePrefix("crash-").removeSuffix(".txt"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                ExTextButton(onClick = { open = f }) { Text(stringResource(R.string.open)) }
            }
        }
        // Asks first: the logs went at once, with no way back.
        val confirm = rememberConfirmDelete(R.string.cant_undo)
        if (logs.isNotEmpty()) ExOutlinedButton(onClick = {
            confirm.ask = R.string.crash_log_clear to { scope.launch { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CrashLog.clear(ctx) }; logs = emptyList() } }
        }) { Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.crash_log_clear)) }
    } }
    open?.let { f ->
        var text by remember(f) { mutableStateOf("") }
        LaunchedEffect(f) { text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CrashLog.read(f) } }
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(f.name, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
                }
            },
            confirmButton = {
                ExTextButton(onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, f.name)
                        putExtra(android.content.Intent.EXTRA_TEXT, text.take(100_000))
                    }
                    quietly { ctx.startActivity(android.content.Intent.createChooser(send, ctx.getString(R.string.crash_log_share))) }
                }) { Text(stringResource(R.string.crash_log_share)) }
            },
            dismissButton = { ExTextButton(onClick = { open = null }) { Text(stringResource(R.string.close)) } },
        )
    }
}
