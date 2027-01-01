package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import `in`.visheshraghuvanshi.voffice.MainActivity
import `in`.visheshraghuvanshi.voffice.R
import androidx.core.net.toUri

/**
 * The launcher shortcuts (long press on the app icon): Scan (where the scanner is on), Create new and Open a file, then the most
 * recent files to fill the rest. The actions come back to [MainActivity] as an intent with one of the ACTION_ values; a recent
 * file comes back as ACTION_VIEW with [EXTRA_FROM_SHORTCUT], so closing it goes to Home and not out of the app.
 */
object AppShortcuts {
    const val ACTION_SCAN = "in.visheshraghuvanshi.voffice.action.SCAN"
    const val ACTION_NEW = "in.visheshraghuvanshi.voffice.action.NEW"
    const val ACTION_OPEN = "in.visheshraghuvanshi.voffice.action.OPEN"
    const val EXTRA_FROM_SHORTCUT = "in.visheshraghuvanshi.voffice.extra.FROM_SHORTCUT"
    val actions = setOf(ACTION_SCAN, ACTION_NEW, ACTION_OPEN)

    /** Launchers show about four; more only crowd the menu. */
    private const val MAX = 4
    private var last: List<String>? = null

    /** Sets the shortcuts when they changed. Only files the app can still open (a kept permission, or the app's own folder) are listed. */
    fun update(ctx: Context, scan: Boolean, recents: List<DocEntry>) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return
        val max = runCatching { sm.maxShortcutCountPerActivity }.getOrDefault(MAX).coerceIn(1, MAX)
        val held = runCatching { ctx.contentResolver.persistedUriPermissions.filter { it.isReadPermission }.map { it.uri.toString() }.toSet() }.getOrDefault(emptySet())
        fun to(action: String) = Intent(action).setClass(ctx, MainActivity::class.java)
        fun shortcut(id: String, short: String, long: String, icon: Int, intent: Intent, rank: Int) = ShortcutInfo.Builder(ctx, id)
            .setShortLabel(short.take(25)).setLongLabel(long.take(25)).setIcon(Icon.createWithResource(ctx, icon)).setIntent(intent).setRank(rank).build()
        val list = buildList {
            if (scan) add(shortcut("scan", ctx.getString(R.string.scan), ctx.getString(R.string.scan), R.drawable.ic_shortcut_scan, to(ACTION_SCAN), size))
            add(shortcut("new", ctx.getString(R.string.create_new), ctx.getString(R.string.create_new), R.drawable.ic_shortcut_new, to(ACTION_NEW), size))
            add(shortcut("open", ctx.getString(R.string.open_a_file), ctx.getString(R.string.open_a_file), R.drawable.ic_shortcut_open, to(ACTION_OPEN), size))
            recents.asSequence().filter { it.uri.startsWith("content://") && (it.uri in held || isLibraryUri(it.uri)) && it.name.isNotBlank() }
                .take((max - size).coerceAtLeast(0)).toList().forEach { e ->
                    add(shortcut("file:" + e.uri, e.name, e.name, R.drawable.ic_shortcut_file,
                        Intent(Intent.ACTION_VIEW, e.uri.toUri()).setClass(ctx, MainActivity::class.java).putExtra(EXTRA_FROM_SHORTCUT, true), size))
                }
        }.take(max)
        val key = list.map { it.id + "|" + it.shortLabel }
        if (key == last) return
        if (runCatching { sm.setDynamicShortcuts(list) }.getOrDefault(false)) last = key
    }
}
