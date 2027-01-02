package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.net.Uri
import `in`.visheshraghuvanshi.voffice.office.CoreFailure
import `in`.visheshraghuvanshi.voffice.office.coreFailure

/**
 * Password-protected Office and OpenDocument files (.docx, .xlsx, .pptx, .odt, .ods, .odp; rust/core/src/file/protect.rs). After the user types the
 * password, the file opens from its decrypted package, and each save over it ([writeBackChecked], auto-save too) protects
 * the new package with the same password and in the same kind, so the file stays protected. The passwords are kept in memory only, for the
 * files that are open in this run of the app; they are never written to disk.
 */
object OfficePassword {
    /** A password and the kind of protection that it opened. */
    private class Key(val password: String, val kind: documents.core.FileProtection)

    private val keys = java.util.concurrent.ConcurrentHashMap<String, Key>()

    /** The password that opened the file at [uri] in this run, or null. */
    fun of(uri: Uri): String? = keys[uri.toString()]?.password

    /**
     * True when an open of [uri] that failed with [e] should ask for a password: the password was wrong, or no password was
     * given and the file is protected. Reads the file only when it starts as an OLE2 file or a zip.
     */
    fun shouldAsk(ctx: Context, uri: Uri, e: Throwable, password: String?): Boolean = when {
        e.coreFailure() == CoreFailure.WRONG_PASSWORD -> true
        password != null -> false
        else -> isProtected(ctx, uri)
    }

    /** True when the file at [uri] is a password-protected Office or OpenDocument file. */
    fun isProtected(ctx: Context, uri: Uri): Boolean = runCatching {
        val head = ByteArray(8)
        val n = input(ctx, uri)?.use { i -> var got = 0; while (got < 8) { val r = i.read(head, got, 8 - got); if (r < 0) break; got += r }; got } ?: 0
        n == 8 && (head.contentEquals(OLE) || (head[0] == ZIP[0] && head[1] == ZIP[1])) && read(ctx, uri)?.let { documents.core.fileProtection(it) } != null
    }.getOrDefault(false)

    /**
     * The plain package (a zip) of the protected file at [uri]; [password] is kept for the saves over this file.
     * Throws the core's WrongPassword, Unsupported (an older kind of protection) or Corrupt exception.
     */
    fun open(ctx: Context, uri: Uri, password: String): ByteArray {
        val bytes = read(ctx, uri) ?: throw java.io.FileNotFoundException()
        val kind = documents.core.fileProtection(bytes) ?: return bytes   // its password was taken off in the meantime
        val plain = documents.core.fileUnprotect(bytes, password)
        keys[uri.toString()] = Key(password, kind)
        return plain
    }

    /** [pkg] protected with the password of [uri] for a save over that file, or [pkg] itself when the file has none. */
    fun protect(uri: Uri, pkg: ByteArray): ByteArray = keys[uri.toString()]?.let { documents.core.fileProtect(pkg, it.password, it.kind) } ?: pkg

    /** The file at [uri] as it is now ([bytes]), decrypted when it is protected and its password is known. */
    fun unprotect(uri: Uri, bytes: ByteArray): ByteArray {
        val pw = of(uri) ?: return bytes
        return runCatching { documents.core.fileUnprotect(bytes, pw) }.getOrDefault(bytes)
    }

    /** The file at [uri] without its password, or null when it cannot be read. */
    fun plain(ctx: Context, uri: Uri): ByteArray? = read(ctx, uri)?.let { unprotect(uri, it) }

    private val OLE = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())

    private val ZIP = byteArrayOf('P'.code.toByte(), 'K'.code.toByte())

    private fun input(ctx: Context, uri: Uri): java.io.InputStream? =
        if (uri.scheme == "file") uri.path?.let { java.io.File(it).inputStream() } else ctx.contentResolver.openInputStream(uri)

    private fun read(ctx: Context, uri: Uri): ByteArray? = input(ctx, uri)?.use { it.readBytes() }
}
