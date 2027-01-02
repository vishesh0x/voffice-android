package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import documents.core.MacroPolicy
import java.io.File

/**
 * Which files may run their macros. All macros are off at first; the person says yes for each file. The list stays on the device and
 * holds no file names, only a number for the text of the macros: when one letter of it changes, Voffice asks again.
 */
object MacroRules {
    private fun file(ctx: Context) = File(ctx.filesDir, "macros.txt")
    @Volatile private var policy: MacroPolicy? = null

    fun of(ctx: Context): MacroPolicy = policy ?: synchronized(this) { policy ?: MacroPolicy(runCatching { file(ctx).readText() }.getOrDefault("")).also { policy = it } }

    /** Writes the files that may always run their macros. */
    fun keep(ctx: Context) = quietly { file(ctx).writeText(of(ctx).toText()) }

    /** All macros are off again. */
    fun forgetAll(ctx: Context) { of(ctx).forgetAll(); keep(ctx) }
}
