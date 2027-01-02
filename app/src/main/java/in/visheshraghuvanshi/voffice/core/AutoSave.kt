package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.net.Uri
import java.io.OutputStream
import `in`.visheshraghuvanshi.voffice.prefs

/**
 * Auto-save to the original file (Settings > Auto-save). Off by default: editors keep unsaved work in a
 * [Drafts] journal and only overwrite the original when the user taps Save. When the user turns this on,
 * an editor may hand its serialiser to [saveIfEnabled] on the same cadence as its draft (every 30 s and
 * when it goes to the background — see DraftOnStop in Components.kt); the write goes through [writeBack],
 * which serialises to a scratch file first, so a failure mid-encode never truncates the original, and a
 * read-only provider simply returns false and the draft journal remains the safety net.
 *
 * Editor integration is one call where the draft is written today, e.g.:
 *   AutoSave.saveIfEnabled(ctx, uri, dirty, draftKey) { out -> doc.write(out) }
 * A successful auto-save clears the draft (the original now holds the work) and reports true so the
 * editor can clear its dirty flag; anything else leaves both untouched.
 */
object AutoSave {
    /** True when the user has turned auto-save on. Reads the stored setting; call off the main thread. */
    suspend fun enabled(ctx: Context): Boolean =
        runCatching { ctx.prefs.settingsFirst().autoSave }.getOrDefault(false)

    /**
     * Writes [write] back to [uri] when auto-save is on and [dirty]. Returns true only when the original
     * was actually overwritten (the draft at [draftKey], when given, is then cleared). Call off the main
     * thread. Never throws: a failed auto-save must not interrupt editing.
     */
    suspend fun saveIfEnabled(
        ctx: Context,
        uri: Uri?,
        dirty: Boolean,
        draftKey: String? = null,
        macros: documents.core.MacroProject? = null,
        write: (OutputStream) -> Unit,
    ): Boolean {
        if (uri == null || !dirty || !enabled(ctx)) return false
        // An auto-save never drops content that the file has (pivot tables, macros ...): then only the draft is kept, and the
        // editor asks before its next Save.
        val ok = runCatching { ctx.writeBackChecked(uri, allowLoss = false, macros, write) == WriteBack.Saved }.getOrDefault(false)
        if (ok && draftKey != null) Drafts.clear(ctx, draftKey)
        return ok
    }
}
