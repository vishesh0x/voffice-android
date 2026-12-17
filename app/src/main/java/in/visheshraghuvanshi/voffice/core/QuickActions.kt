package `in`.visheshraghuvanshi.voffice.core

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import `in`.visheshraghuvanshi.voffice.MainActivity
import `in`.visheshraghuvanshi.voffice.R

/**
 * Ways to start the app's main tasks from outside it: a Quick Settings tile that opens the scanner, and a home screen widget with
 * Scan, New and Open. Both send the same actions as the launcher shortcuts ([AppShortcuts]); SINGLE_TOP gives the action to an open
 * app through onNewIntent, so a document that is open stays open under the scanner.
 */
object QuickActions {
    fun intent(ctx: Context, action: String): Intent = Intent(action).setClass(ctx, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun pending(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code, intent(ctx, action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun hasCamera(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
}

/** Quick Settings tile "Scan": opens the document scanner (after the device is unlocked). */
class ScanTileService : TileService() {
    override fun onStartListening() {
        val t = qsTile ?: return
        t.state = if (QuickActions.hasCamera(this)) Tile.STATE_INACTIVE else Tile.STATE_UNAVAILABLE
        t.label = getString(R.string.scan)
        t.icon = Icon.createWithResource(this, R.drawable.ic_tile_scan)
        t.updateTile()
    }

    // Below Android 14 the Intent form is the only one there is; from 14 on the PendingIntent form is used.
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val open = {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(QuickActions.pending(this, AppShortcuts.ACTION_SCAN, 10))
            else @Suppress("DEPRECATION") startActivityAndCollapse(QuickActions.intent(this, AppShortcuts.ACTION_SCAN))
        }
        if (isLocked) unlockAndRun(open) else open()
    }
}

/** Home screen widget with three buttons: Scan, New and Open. */
class QuickActionsWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(ctx.packageName, R.layout.widget_quick).apply {
            setOnClickPendingIntent(R.id.widget_scan, QuickActions.pending(ctx, AppShortcuts.ACTION_SCAN, 20))
            setOnClickPendingIntent(R.id.widget_new, QuickActions.pending(ctx, AppShortcuts.ACTION_NEW, 21))
            setOnClickPendingIntent(R.id.widget_open, QuickActions.pending(ctx, AppShortcuts.ACTION_OPEN, 22))
            setViewVisibility(R.id.widget_scan, if (QuickActions.hasCamera(ctx)) android.view.View.VISIBLE else android.view.View.GONE)
        }
        manager.updateAppWidget(ids, views)
    }
}
