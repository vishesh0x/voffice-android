package `in`.visheshraghuvanshi.voffice.ui

import android.content.Context
import android.net.Uri
import `in`.visheshraghuvanshi.voffice.R
import `in`.visheshraghuvanshi.voffice.core.writeBack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

/**
 * Writes an export (a copy as .docx, .pptx, .xlsx, .csv or .pdf) to [dst] off the main thread, then says [done], or that it failed.
 * The file is made in the cache first, so a full disk, a provider that refuses, or an error while writing gives a message instead of
 * stopping the app, and never leaves half a file at [dst].
 */
fun CoroutineScope.exportFile(ctx: Context, dst: Uri, done: String?, say: (String) -> Unit, write: (OutputStream) -> Unit) = launch {
    val ok = withContext(Dispatchers.IO) { ctx.writeBack(dst, write) }
    // A copy is a new file that is saved; every other kind of file is an export.
    if (ok) { Stamps.land(ctx, if (done == ctx.getString(R.string.saved)) R.string.stamp_saved else R.string.stamp_exported); done?.let(say) }
    else say(ctx.getString(R.string.export_failed))
}

/** A long message that stays readable after the screen it came from closes. */
fun Context.sayLong(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()

/** A save that failed in a PDF tool. The work stays on screen, so the user can try again. */
fun Context.saveFailed() = sayLong(getString(R.string.save_failed_try_again))
