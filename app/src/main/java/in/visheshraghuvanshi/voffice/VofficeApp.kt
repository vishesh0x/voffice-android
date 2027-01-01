package `in`.visheshraghuvanshi.voffice

import android.app.Application
import android.content.Context
import `in`.visheshraghuvanshi.voffice.core.CrashLog
import `in`.visheshraghuvanshi.voffice.core.Prefs
import `in`.visheshraghuvanshi.voffice.office.AndroidPictures
import `in`.visheshraghuvanshi.voffice.office.MetaDraw
import `in`.visheshraghuvanshi.voffice.office.Pictures
import `in`.visheshraghuvanshi.voffice.ui.releaseOcr

class VofficeApp : Application() {
    lateinit var prefs: Prefs
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)   // local crash log in private storage; nothing leaves the device
        Pictures.codec = AndroidPictures   // the shared document readers re-encode pictures through Android's decoders
        documents.core.setMetafilePainter(MetaDraw)   // and keep EMF, WMF and SVG pictures, because MetaDraw draws them
        prefs = Prefs(this)
        `in`.visheshraghuvanshi.voffice.ui.theme.loadCustomFont(this)   // user-imported name font, if any
    }

    // The text recognition models use several megabytes; free them when the app goes to the background.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) releaseOcr()
    }
}

val Context.prefs: Prefs get() = (applicationContext as VofficeApp).prefs
