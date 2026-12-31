package `in`.visheshraghuvanshi.voffice.core

import android.os.Build
import android.view.Window
import androidx.core.view.WindowCompat

/**
 * Lets the app draw behind the status bar, the navigation bar and the camera cut-out; the screens keep their content clear of them with
 * window insets. Android 15 and later do this for every app by themselves. On older versions the window must ask for it, and the
 * theme makes the bars transparent (res/values/themes.xml).
 *
 * This is in place of `enableEdgeToEdge()` of androidx.activity: that one sets the bar colours in code, with calls that Android 15
 * deprecated, and Google Play reports them. The dark or light bar icons follow the theme of the app (VofficeTheme), and behind the
 * three-button navigation bar the system keeps its own light veil (navigationBarContrastEnforced, on by default).
 */
fun Window.drawEdgeToEdge() {
    if (Build.VERSION.SDK_INT < 35) WindowCompat.setDecorFitsSystemWindows(this, false)
}
