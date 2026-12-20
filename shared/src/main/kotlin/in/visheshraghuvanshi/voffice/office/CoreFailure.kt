package `in`.visheshraghuvanshi.voffice.office

import documents.core.CoreException

/**
 * Why a call into the core failed, as the app tells the user. The core gives each failure a kind (`CoreError` in
 * rust/ffi/src/lib.rs, sorted by documents_core::error::kind_of), so the screens can show a message in the user's
 * language for each kind instead of the core's English text.
 */
enum class CoreFailure {
    /** The file is encrypted and needs a password (or Voffice cannot open this kind of protected file yet). */
    PASSWORD_REQUIRED,
    /** The password does not open the file. */
    WRONG_PASSWORD,
    /** The file is damaged, cut short or not well formed. */
    CORRUPT,
    /** The file uses a feature or version that Voffice does not support. */
    UNSUPPORTED,
    /** The file, or a part inside it, is above a size limit. */
    TOO_LARGE,
    /** The file is not of the type that was asked for. */
    WRONG_FORMAT,
    /** Anything else: a bad argument, a page out of range, a value the user typed. */
    OTHER,
    ;

    companion object {
        /** The kind of one core exception. */
        fun of(e: CoreException): CoreFailure = when (e) {
            is CoreException.PasswordRequired -> PASSWORD_REQUIRED
            is CoreException.WrongPassword -> WRONG_PASSWORD
            is CoreException.Corrupt -> CORRUPT
            is CoreException.Unsupported -> UNSUPPORTED
            is CoreException.TooLarge -> TOO_LARGE
            is CoreException.WrongFormat -> WRONG_FORMAT
            is CoreException.Invalid -> OTHER
        }
    }
}

/**
 * The kind of core failure behind this exception: the codecs wrap the core's exception in an [java.io.IOException], so
 * this looks along the causes. Null when no core call failed.
 */
fun Throwable.coreFailure(): CoreFailure? =
    generateSequence(this) { it.cause?.takeIf { c -> c !== it } }.take(16).filterIsInstance<CoreException>().firstOrNull()?.let(CoreFailure::of)
