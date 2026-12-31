package `in`.visheshraghuvanshi.voffice

import android.content.Intent
import `in`.visheshraghuvanshi.voffice.ui.TransientUris
import `in`.visheshraghuvanshi.voffice.ui.persistRead
import `in`.visheshraghuvanshi.voffice.ui.recordOpened
import android.net.Uri
import android.app.HandoffActivityData
import android.app.HandoffActivityDataRequestInfo
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import androidx.annotation.RequiresApi
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import `in`.visheshraghuvanshi.voffice.core.Handoff
import `in`.visheshraghuvanshi.voffice.core.drawEdgeToEdge
import `in`.visheshraghuvanshi.voffice.ui.LocalWin
import `in`.visheshraghuvanshi.voffice.ui.OnboardingScreen
import `in`.visheshraghuvanshi.voffice.ui.rememberWinInfo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.AppShortcuts
import `in`.visheshraghuvanshi.voffice.core.AppLock
import `in`.visheshraghuvanshi.voffice.core.NightMode
import `in`.visheshraghuvanshi.voffice.ui.LockScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.flow.map
import `in`.visheshraghuvanshi.voffice.core.Device
import androidx.lifecycle.lifecycleScope
import `in`.visheshraghuvanshi.voffice.core.Settings
import `in`.visheshraghuvanshi.voffice.ui.AppNav
import `in`.visheshraghuvanshi.voffice.ui.theme.VofficeTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) = super.attachBaseContext(`in`.visheshraghuvanshi.voffice.core.AppLanguage.wrap(newBase))

    /** The list the system shows for Meta + / (Search + / on Googlebooks and Chromebooks): every keyboard shortcut of the app. */
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: android.view.Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        val ctrl = KeyEvent.META_CTRL_ON; val shift = KeyEvent.META_SHIFT_ON
        fun k(label: Int, key: Int, mods: Int = ctrl) = KeyboardShortcutInfo(getString(label), key, mods)
        data += KeyboardShortcutGroup(getString(R.string.shortcuts_general), listOf(k(R.string.open_file, KeyEvent.KEYCODE_O), k(R.string.save, KeyEvent.KEYCODE_S),
            k(R.string.print, KeyEvent.KEYCODE_P), k(R.string.find_and_replace, KeyEvent.KEYCODE_F), k(R.string.undo, KeyEvent.KEYCODE_Z), k(R.string.redo, KeyEvent.KEYCODE_Y)))
        data += KeyboardShortcutGroup(getString(R.string.shortcuts_document), listOf(k(R.string.bold, KeyEvent.KEYCODE_B), k(R.string.italic, KeyEvent.KEYCODE_I),
            k(R.string.underline, KeyEvent.KEYCODE_U), k(R.string.redo, KeyEvent.KEYCODE_Z, ctrl or shift)))
        data += KeyboardShortcutGroup(getString(R.string.shortcuts_sheet), listOf(k(R.string.copy, KeyEvent.KEYCODE_C), k(R.string.cut, KeyEvent.KEYCODE_X),
            k(R.string.paste, KeyEvent.KEYCODE_V), k(R.string.select_all, KeyEvent.KEYCODE_A), k(R.string.extend_selection, KeyEvent.KEYCODE_DPAD_RIGHT, shift),
            k(R.string.start_editing_cell, KeyEvent.KEYCODE_F2, 0)))
        data += KeyboardShortcutGroup(getString(R.string.shortcuts_slides), listOf(k(R.string.present, KeyEvent.KEYCODE_F5, 0),
            k(R.string.next_slide, KeyEvent.KEYCODE_DPAD_RIGHT, 0), k(R.string.previous_slide, KeyEvent.KEYCODE_DPAD_LEFT, 0)))
        data += KeyboardShortcutGroup(getString(R.string.shortcuts_pdf), listOf(k(R.string.zoom_in, KeyEvent.KEYCODE_EQUALS), k(R.string.zoom_out, KeyEvent.KEYCODE_MINUS),
            k(R.string.actual_size, KeyEvent.KEYCODE_0)))
    }

    private var external by mutableStateOf<Uri?>(null)
    /** True when this window was started to show a file from another app: closing that file then goes back to the other app. */
    private var launchedForFile = false
    private var note by mutableStateOf<String?>(null)
    /** A launcher shortcut's action (AppShortcuts.ACTION_*), waiting for the app to show. */
    private var shortcut by mutableStateOf<String?>(null)
    /** App lock ([AppLock]): [locked] covers the app until the system prompt passes; [awayAt] is when the app was last hidden. */
    private var locked by mutableStateOf(false)
    private var lockOn = false
    private var awayAt = 0L

    override fun onStart() {
        super.onStart()
        if (lockOn && awayAt > 0 && android.os.SystemClock.elapsedRealtime() - awayAt > AppLock.GRACE_MS && AppLock.canUse(this)) locked = true
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) awayAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("unlocked", !locked)
    }

    private fun unlock() {
        if (!AppLock.canUse(this)) { locked = false; return }   // the screen lock was removed: nothing can check, so do not lock the user out
        AppLock.authenticate(this, getString(R.string.unlock_voffice)) { ok -> if (ok) { locked = false; awayAt = 0L } }
    }

    private fun takeHandoff(i: Intent?) {
        Handoff.receive(this, i)?.let { h ->
            if (h.file != null) external = h.file else note = getString(R.string.handoff_too_large, h.name, h.position + 1)
        }
    }

    @RequiresApi(37)
    private fun enableHandoff() { setHandoffEnabled(true, null) }

    /** Android 17 Continue On: called when the user picks this app in the Googlebook taskbar (or when we go to background). */
    @RequiresApi(37)
    override fun onHandoffActivityDataRequested(handoffRequestInfo: HandoffActivityDataRequestInfo): HandoffActivityData =
        HandoffActivityData.Builder(componentName).setExtras(Handoff.bundle(this)).build()

    private fun uriFrom(i: Intent?): Uri? = when (i?.action) {
        Intent.ACTION_VIEW, Intent.ACTION_EDIT -> i.data
        Intent.ACTION_SEND -> @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
        Intent.ACTION_SEND_MULTIPLE -> {
            @Suppress("DEPRECATION") val all = i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            // Several files shared at once: open the first, keep the rest in Recents for later.
            all.drop(1).forEach { u ->
                if (u.scheme == "content") persistRead(u)
                lifecycleScope.launch { recordOpened(u) }
            }
            all.firstOrNull()
        }
        else -> null
    }?.also { u ->
        // Keep access when the other app allows it; otherwise the grant ends with this window, so the file stays out of Recents.
        if (u.scheme == "content") {
            persistRead(u)
            if (contentResolver.persistedUriPermissions.none { it.uri == u && it.isReadPermission }) TransientUris.add(u)
        }
    }

    /** Settings as first read from DataStore; the splash screen stays up until they arrive (no blocking read on the main thread). */
    private var initial by mutableStateOf<Settings?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { initial == null }
        // Out with the splash: the mark settles a little smaller while the screen fades to the app (no hard cut). Animators follow
        // the system's animation scale, so with animations off this is instant. The system's own call, from Android 12 on: the one of
        // the library also sets the bar colours with calls that Android 15 deprecated.
        if (Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { splash ->
            splash.iconView?.animate()?.scaleX(0.86f)?.scaleY(0.86f)?.setDuration(220)?.setInterpolator(android.view.animation.PathInterpolator(0.3f, 0f, 0.8f, 0.15f))?.start()
            splash.animate().alpha(0f).setStartDelay(60).setDuration(200).setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                .withEndAction { splash.remove() }.start()
        }
        super.onCreate(savedInstanceState)
        window.drawEdgeToEdge()
        // Only a fresh start handles the launch intent: after recreation (process death, language change) the navigation state is
        // restored, and opening the same file again would push a duplicate screen on top of it.
        if (savedInstanceState == null) {
            external = uriFrom(intent)
            // A recent file from the app's own launcher shortcut is opened like one from Home: closing it shows Home.
            launchedForFile = external != null && !intent.hasCategory(Intent.CATEGORY_LAUNCHER) && !intent.getBooleanExtra(AppShortcuts.EXTRA_FROM_SHORTCUT, false)
            shortcut = intent.action?.takeIf { it in AppShortcuts.actions }
            if (external == null) takeHandoff(intent)
        }
        if (Build.VERSION.SDK_INT >= 37) enableHandoff()
        val wasUnlocked = savedInstanceState?.getBoolean("unlocked") == true
        lifecycleScope.launch {
            val first = prefs.settings.first()
            lockOn = first.appLock
            locked = first.appLock && !wasUnlocked && AppLock.canUse(this@MainActivity)
            initial = first
        }
        // With the lock on, the recent-apps view shows no picture of the open document (Android 13+).
        lifecycleScope.launch {
            prefs.settings.map { it.appLock }.distinctUntilChanged().collect { on ->
                lockOn = on
                if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!on)
            }
        }
        // The start screen and the system's own toolbars follow the theme chosen in Settings.
        lifecycleScope.launch { prefs.settings.map { it.theme }.distinctUntilChanged().collect { NightMode.follow(this@MainActivity, it) } }
        // Launcher shortcuts follow the scanner setting and the recent files.
        lifecycleScope.launch {
            combine(prefs.settings, prefs.recents) { s, r -> Device.scanAvailable(this@MainActivity, s) to r }.distinctUntilChanged()
                .collect { (scan, r) -> withContext(Dispatchers.IO) { AppShortcuts.update(this@MainActivity, scan, r) } }
        }
        setContent {
            val first = initial ?: return@setContent
            val s by prefs.settings.collectAsState(first)
            val scope = rememberCoroutineScope()
            VofficeTheme(s.theme, s.dynamic, s.look) {
                val win = rememberWinInfo()
                CompositionLocalProvider(LocalWin provides win) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(if (locked) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) {
                            // A file opened from another app on the first run opens at once; the intro waits for the next start from the
                            // launcher (a new user who tapped a PDF in a mail got a 4-page tour first).
                            val openedForFile = remember { external != null || launchedForFile }
                            if (!s.onboarded && !openedForFile) OnboardingScreen { scope.launch { prefs.setOnboarded(true) } }
                            else AppNav(external, { external = null }, note, { note = null }, launchedForFile, shortcut, { shortcut = null })
                        }
                        if (locked) LockScreen(onUnlock = ::unlock, onLeave = { moveTaskToBack(true) })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.action?.takeIf { it in AppShortcuts.actions }?.let { shortcut = it; return }
        uriFrom(intent)?.let { external = it } ?: takeHandoff(intent)
    }
}
