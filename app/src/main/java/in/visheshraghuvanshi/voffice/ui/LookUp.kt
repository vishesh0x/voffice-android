package `in`.visheshraghuvanshi.voffice.ui

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import `in`.visheshraghuvanshi.voffice.R

/**
 * Looks up the meaning of [word] in a dictionary app on the phone. The app has no dictionary of its own and no internet access,
 * so the word goes to the apps that offer a text action (dictionaries and translators take it as "Define" or "Translate"); with
 * none, to a web search for its meaning. Returns false when no app on the phone can take it.
 */
@Suppress("DEPRECATION") // the pre-33 query call, kept for minSdk 29
fun Context.lookUp(word: String): Boolean {
    val w = word.trim()
    if (w.isEmpty()) return false
    val text = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
        .putExtra(Intent.EXTRA_PROCESS_TEXT, w).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
    val found = if (android.os.Build.VERSION.SDK_INT >= 33) {
        packageManager.queryIntentActivities(text, android.content.pm.PackageManager.ResolveInfoFlags.of(0))
    } else {
        packageManager.queryIntentActivities(text, 0)
    }
    val others = found.filter { it.activityInfo.packageName != packageName }
    if (others.isNotEmpty()) {
        return runCatching { startActivity(Intent.createChooser(text, getString(R.string.look_up_word, w)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
    val web = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, getString(R.string.look_up_query, w)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching { startActivity(web) }.isSuccess
}
