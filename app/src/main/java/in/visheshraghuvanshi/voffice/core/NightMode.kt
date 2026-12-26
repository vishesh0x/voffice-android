package `in`.visheshraghuvanshi.voffice.core

import android.app.UiModeManager
import android.content.Context
import android.os.Build

/**
 * Tells the system which theme the user chose in Settings. The parts that Android draws for the app (the start screen, the text
 * selection toolbar, the window before the first frame) follow the system's night mode, so an app set to Dark on a light phone
 * started with a bright flash, and the reverse.
 *
 * Android keeps the choice for the next start. Before Android 12 there is no such call; those parts then follow the phone.
 */
object NightMode {
    fun of(theme: ThemeMode): Int = when (theme) {
        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO   // for one app, "auto" means: as the phone
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK, ThemeMode.AMOLED -> UiModeManager.MODE_NIGHT_YES
    }

    fun follow(ctx: Context, theme: ThemeMode) {
        if (Build.VERSION.SDK_INT >= 31) runCatching { ctx.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(of(theme)) }
    }
}
