package `in`.visheshraghuvanshi.voffice.core

/**
 * Runs [block] and ignores any failure. It is the same as `runCatching { ... }` where the result is never read, without the
 * compiler's "unused return value" warning. It is inline, so suspend calls work inside it, as they do in runCatching.
 */
inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (ignored: Throwable) {
    }
}
