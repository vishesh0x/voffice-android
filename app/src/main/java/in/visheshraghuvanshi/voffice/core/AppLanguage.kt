package `in`.visheshraghuvanshi.voffice.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * The app's own language, chosen in Settings.
 *
 * On Android 13+ the choice goes to the system's per-app language ([LocaleManager]), so it also shows in system settings.
 * On older versions the tag is kept in plain shared preferences (read before the first frame, in [wrap]) and the activity restarts.
 */
object AppLanguage {
    /** Language tag to its own name, written in that language. An empty tag follows the system. */
    val choices = listOf(
        "en" to "English",
        "hi" to "हिन्दी",
        "es" to "Español",
        "pt-BR" to "Português (Brasil)",
        "fr" to "Français",
        "de" to "Deutsch",
        "in" to "Bahasa Indonesia",
    )

    private const val FILE = "app_language"
    private const val KEY = "tag"

    /** The chosen tag, or "" when the app follows the system. */
    fun current(ctx: Context): String =
        if (Build.VERSION.SDK_INT >= 33) ctx.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()?.let(::closest).orEmpty()
        else ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()

    /** Maps a system tag such as "pt-BR" or "id" onto one of [choices]. */
    internal fun closest(tag: String): String {
        val norm = if (tag.startsWith("id")) "in" + tag.removePrefix("id") else tag
        return choices.firstOrNull { it.first.equals(norm, true) }?.first
            ?: choices.firstOrNull { norm.substringBefore('-').equals(it.first.substringBefore('-'), true) }?.first
            ?: norm
    }

    @android.annotation.SuppressLint("ApplySharedPref") // the tag must be on disk before recreate() reads it in attachBaseContext
    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit(commit = true) { putString(KEY, tag) }
            activity.recreate()
        }
    }

    /** For [Activity.attachBaseContext] before Android 13: a context that uses the chosen language. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = base.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        if (tag.isEmpty()) return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply { setLocales(LocaleList(locale)) }
        return base.createConfigurationContext(config)
    }
}
