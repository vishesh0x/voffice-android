package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.net.Uri
import `in`.visheshraghuvanshi.voffice.office.CoreFailure
import `in`.visheshraghuvanshi.voffice.office.coreFailure

/**
 * Password-protected Office files (.docx, .xlsx, .pptx; rust/core/src/office_crypto.rs). After the user types the
 * password, the file opens from its decrypted package, and each save over it ([writeBackChecked], auto-save too) protects
 * the new package with the same password, so the file stays protected. The passwords are kept in memory only, for the
 * files that are open in this run of the app; they are never written to disk.
 */
object OfficePassword {
    private val passwords = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The password that opened the file at [uri] in this run, or null. */
    fun of(uri: Uri): String? = passwords[uri.toString()]

    /**
     * True when an open of [uri] that failed with [e] should ask for a password: the password was wrong, or no password was
     * given and the file is a protected Office package. Reads the file only when it starts as an OLE2 file.
     */
    fun shouldAsk(ctx: Context, uri: Uri, e: Throwable, password: String?): Boolean = when {
        e.coreFailure() == CoreFailure.WRONG_PASSWORD -> true
        password != null -> false
        else -> isProtected(ctx, uri)
    }

    /** True when the file at [uri] is a password-protected Office package. */
    fun isProtected(ctx: Context, uri: Uri): Boolean = runCatching {
        val head = ByteArray(8)
        val n = input(ctx, uri)?.use { i -> var got = 0; while (got < 8) { val r = i.read(head, got, 8 - got); if (r < 0) break; got += r }; got } ?: 0
        n == 8 && head.contentEquals(OLE) && read(ctx, uri)?.let { documents.core.officeIsEncrypted(it) } == true
    }.getOrDefault(false)

    /**
     * The plain package (a zip) of the protected file at [uri]; [password] is kept for the saves over this file.
     * Throws the core's WrongPassword, Unsupported (an older kind of protection) or Corrupt exception.
     */
    fun open(ctx: Context, uri: Uri, password: String): ByteArray {
        val bytes = read(ctx, uri) ?: throw java.io.FileNotFoundException()
        val plain = documents.core.officeDecrypt(bytes, password)
        passwords[uri.toString()] = password
        return plain
    }

    /** [pkg] protected with the password of [uri] for a save over that file, or [pkg] itself when the file has none. */
    fun protect(uri: Uri, pkg: ByteArray): ByteArray = of(uri)?.let { documents.core.officeEncrypt(pkg, it) } ?: pkg

    /** The file at [uri] as it is now ([bytes]), decrypted when it is protected and its password is known. */
    fun unprotect(uri: Uri, bytes: ByteArray): ByteArray {
        val pw = of(uri) ?: return bytes
        if (!documents.core.officeIsEncrypted(bytes)) return bytes
        return runCatching { documents.core.officeDecrypt(bytes, pw) }.getOrDefault(bytes)
    }

    private val OLE = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())

    private fun input(ctx: Context, uri: Uri): java.io.InputStream? =
        if (uri.scheme == "file") uri.path?.let { java.io.File(it).inputStream() } else ctx.contentResolver.openInputStream(uri)

    private fun read(ctx: Context, uri: Uri): ByteArray? = input(ctx, uri)?.use { it.readBytes() }
}
