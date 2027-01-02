package `in`.visheshraghuvanshi.voffice.core

import `in`.visheshraghuvanshi.voffice.office.CoreFailure
import `in`.visheshraghuvanshi.voffice.office.coreFailure
import `in`.visheshraghuvanshi.voffice.R
import androidx.annotation.StringRes
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import `in`.visheshraghuvanshi.voffice.ui.persistRead
import java.text.DateFormat
import java.util.Date
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.kindOf
import `in`.visheshraghuvanshi.voffice.prefs

/** The document families Documents understands. */
enum class Kind(@StringRes val label: Int, val exts: Set<String>) {
    PDF(R.string.kind_pdf, setOf("pdf")),
    DOC(R.string.kind_document, setOf("docx", "doc", "odt", "rtf", "txt", "md", "docm", "dotx", "dotm", "dot", "ott", "fodt", "markdown", "text", "epub", "wps", "html", "htm", "xhtml", "sxw", "stw")),
    SLIDES(R.string.slides, setOf("pptx", "ppt", "odp", "pptm", "ppsx", "ppsm", "potx", "potm", "pps", "pot", "otp", "fodp", "sxi", "sti")),
    SHEET(R.string.kind_sheet, setOf("xlsx", "xls", "ods", "csv", "xlsm", "xltx", "xltm", "xlt", "ots", "fods", "tsv", "xlsb", "sxc", "stc", "slk", "dif")),
    IMAGE(R.string.kind_image, setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "avif"));

    companion object {
        fun ofName(name: String): Kind? {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.exts }
        }
        val openMimes = arrayOf(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/msword", "application/vnd.oasis.opendocument.text",
            "application/rtf", "text/rtf", "text/plain", "text/markdown",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/vnd.ms-powerpoint", "application/vnd.oasis.opendocument.presentation",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-excel", "application/vnd.oasis.opendocument.spreadsheet",
            "text/csv", "text/comma-separated-values", "text/tab-separated-values", "text/x-markdown",
            "application/vnd.ms-word.document.macroenabled.12", "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
            "application/vnd.ms-powerpoint.presentation.macroenabled.12", "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
            "application/vnd.openxmlformats-officedocument.presentationml.template", "application/vnd.ms-excel.sheet.macroenabled.12",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.template", "application/x-rtf", "application/mspowerpoint",
            "application/x-mspowerpoint", "application/excel", "application/x-excel", "application/x-msexcel", "application/zip",
            "image/jpeg", "image/png", "image/webp", "image/heic", "image/heif",
            "application/epub+zip", "application/xhtml+xml", "text/html", "application/vnd.ms-excel.sheet.binary.macroenabled.12",
            "application/vnd.sun.xml.writer", "application/vnd.sun.xml.calc", "application/vnd.sun.xml.impress", "application/octet-stream",
        )
    }
}

data class DocEntry(val uri: String, val name: String, val size: Long, val time: Long) {
    val kind: Kind get() = Kind.ofName(name) ?: Kind.PDF
}

data class Meta(val name: String, val size: Long)

/** Shared-storage folder for everything the user saves: Documents/<APP_FOLDER>/ (change the name here). */
const val APP_FOLDER = "Voffice"
private const val REL = "Documents/$APP_FOLDER/"

/** Private scratch space where files are written before they are published. */
fun Context.libraryDir(): File = File(cacheDir, "work").apply { mkdirs() }

fun mimeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "pdf" -> "application/pdf"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "doc" -> "application/msword"; "odt" -> "application/vnd.oasis.opendocument.text"; "rtf" -> "application/rtf"
    "ppt" -> "application/vnd.ms-powerpoint"; "odp" -> "application/vnd.oasis.opendocument.presentation"
    "xls" -> "application/vnd.ms-excel"; "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
    "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; "heic" -> "image/heic"; "heif" -> "image/heif"
    "gif" -> "image/gif"; "bmp" -> "image/bmp"; "avif" -> "image/avif"
    "csv" -> "text/csv"; "md" -> "text/markdown"; "txt" -> "text/plain"; "epub" -> "application/epub+zip"
    "xlsm" -> "application/vnd.ms-excel.sheet.macroenabled.12"; "docm" -> "application/vnd.ms-word.document.macroenabled.12"
    "pptm" -> "application/vnd.ms-powerpoint.presentation.macroenabled.12"; "tsv" -> "text/tab-separated-values"
    "html", "htm" -> "text/html"; "wps" -> "application/vnd.ms-works"
    else -> "application/octet-stream"
}

private fun filesUri() = android.provider.MediaStore.Files.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)

private fun Context.insertPending(name: String): Uri {
    val v = ContentValues().apply {
        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeFor(name))
        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, REL)
        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
    }
    return contentResolver.insert(filesUri(), v) ?: throw java.io.IOException("Can’t create a file in $REL")
}
private fun Context.finish(u: Uri) {
    contentResolver.update(u, ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
}

/** Writes a new document to Documents/<APP_FOLDER>/ (visible in the Files app) and returns its content Uri. */
fun Context.saveToLibrary(name: String, write: (java.io.OutputStream) -> Unit): Uri {
    val u = insertPending(name)
    try { (contentResolver.openOutputStream(u, "w") ?: throw java.io.IOException("Can’t write $name")).use(write); finish(u) } catch (e: Throwable) { contentResolver.delete(u, null, null); throw e }
    return u
}

/** Moves a finished scratch file into Documents/<APP_FOLDER>/. */
fun Context.publish(file: File): Uri = saveToLibrary(file.name) { o -> file.inputStream().use { it.copyTo(o) } }.also { file.delete() }

/**
 * True for a file in the app's own folder: this app saves them all as "file" rows of the main storage. A photo or a file that another
 * app lent has a content://media/ address too, but only its owner can delete or rename it.
 */
fun isLibraryUri(u: String) = LIBRARY_URI.matches(u)
private val LIBRARY_URI = Regex("content://media/external(_primary)?/file/\\d+")

/** Files this app saved in Documents/<APP_FOLDER>/ (an app can always list its own files, no permission needed). */
fun Context.libraryEntries(): List<DocEntry> {
    val base = filesUri(); val out = mutableListOf<DocEntry>()
    val cols = arrayOf(android.provider.MediaStore.MediaColumns._ID, android.provider.MediaStore.MediaColumns.DISPLAY_NAME, android.provider.MediaStore.MediaColumns.SIZE, android.provider.MediaStore.MediaColumns.DATE_MODIFIED)
    quietly {
        contentResolver.query(base, cols, "${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(REL), "${android.provider.MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (Kind.ofName(name) == null) continue
                out += DocEntry(android.content.ContentUris.withAppendedId(base, c.getLong(0)).toString(), name, c.getLong(2), c.getLong(3) * 1000)
            }
        }
    }
    return out
}

fun uniqueFile(dir: File, name: String): File {
    var f = File(dir, name)
    if (!f.exists()) return f
    val base = name.substringBeforeLast('.', name)
    val ext = name.substringAfterLast('.', "")
    var i = 1
    while (f.exists()) { f = File(dir, if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext"); i++ }
    return f
}

fun Context.queryMeta(uri: Uri): Meta {
    if (uri.scheme == "file") {
        val f = File(uri.path ?: "")
        return Meta(f.name, f.length())
    }
    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "document"
    var size = 0L
    try {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val s = c.getColumnIndex(OpenableColumns.SIZE)
                if (n >= 0) name = c.getString(n) ?: name
                if (s >= 0) size = c.getLong(s)
            }
        }
    } catch (_: Exception) {}
    return Meta(name, size)
}

/**
 * Which viewer a file opens in. Office files are recognised by their content ([Formats.detect]), so attachments without an extension,
 * "application/octet-stream" shares and mislabelled files still open in the right place; pictures and PDFs by name, then by content.
 */
fun Context.kindOf(uri: Uri): Kind {
    val name = queryMeta(uri).name
    val byName = Kind.ofName(name)
    if (byName == Kind.IMAGE) return byName
    val format = runCatching { `in`.visheshraghuvanshi.voffice.office.Formats.detect(this, uri, name) }.getOrNull()
    if (format == "image") return Kind.IMAGE
    if (format != null && (byName == null || format != "txt")) `in`.visheshraghuvanshi.voffice.office.Formats.kindOf(format)?.let { return it }
    byName?.let { return it }
    val t = contentResolver.getType(uri) ?: ""
    return when {
        t.contains("pdf") -> Kind.PDF
        t.startsWith("image/") -> Kind.IMAGE
        t.contains("wordprocessing") || t.contains("msword") || t.contains("opendocument.text") || t.contains("rtf") || t.startsWith("text/plain") || t.contains("markdown") || t.contains("epub") -> Kind.DOC
        t.contains("presentation") || t.contains("powerpoint") -> Kind.SLIDES
        t.contains("spreadsheet") || t.contains("excel") || t.contains("csv") -> Kind.SHEET
        else -> Kind.PDF
    }
}


fun Context.shareUri(uri: Uri): Uri =
    if (uri.scheme == "file") FileProvider.getUriForFile(this, "$packageName.fileprovider", File(uri.path!!)) else uri

fun Context.share(uri: Uri) {
    val name = queryMeta(uri).name
    val mime = contentResolver.getType(shareUri(uri)) ?: mimeFor(name)
    val i = Intent(Intent.ACTION_SEND).apply {
        type = mime; putExtra(Intent.EXTRA_STREAM, shareUri(uri)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(i, getString(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Offers the other apps that can open this file (for a file Voffice cannot open, or cannot open well). */
fun Context.openElsewhere(uri: Uri) {
    val target = shareUri(uri)
    val mime = runCatching { contentResolver.getType(target) }.getOrNull() ?: mimeFor(queryMeta(uri).name).takeIf { it != "application/octet-stream" } ?: "*/*"
    val i = Intent(Intent.ACTION_VIEW).apply { setDataAndType(target, mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    startActivity(Intent.createChooser(i, getString(R.string.open_in_another_app)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Shares more than one file in one go (one chooser); a single file goes through [share]. */
fun Context.shareMany(uris: List<Uri>) {
    if (uris.size <= 1) { uris.firstOrNull()?.let { share(it) }; return }
    val shared = uris.map { shareUri(it) }
    val mimes = shared.mapIndexed { i, u -> contentResolver.getType(u) ?: mimeFor(queryMeta(uris[i]).name) }.distinct()
    val type = mimes.singleOrNull() ?: mimes.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
    val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        this.type = type; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(shared)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    startActivity(Intent.createChooser(i, getString(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun Context.copyTo(src: Uri, dst: Uri) {
    val i = contentResolver.openInputStream(src) ?: throw java.io.FileNotFoundException("Can’t open $src")
    i.use { val o = contentResolver.openOutputStream(dst, "wt") ?: throw java.io.FileNotFoundException("Can’t write $dst"); o.use { out -> it.copyTo(out) } }
}

fun Context.copyToCache(uri: Uri, name: String = "tmp_${System.nanoTime()}"): File {
    val f = File(cacheDir, name)
    val input = contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException("Can’t open $uri")
    try { input.use { i -> f.outputStream().use { o -> i.copyTo(o) } } } catch (e: Throwable) { f.delete(); throw e }
    return f
}

/**
 * Writes a document back to where it came from; returns false if the provider is read-only or writing failed.
 * The new content is serialised to a scratch file first, so a failure while encoding (or an exception in [write]) never leaves the
 * original truncated: the original is only opened for writing once the complete new file exists.
 */
fun Context.writeBack(uri: Uri, write: (java.io.OutputStream) -> Unit): Boolean = writeBackChecked(uri, allowLoss = true, write = write) == WriteBack.Saved

/** The result of [writeBackChecked]. */
sealed interface WriteBack {
    data object Saved : WriteBack
    data object Failed : WriteBack
    /** Nothing was written: the save would drop these kinds of content that the file has now. */
    class WouldLose(val losses: List<documents.core.SaveLoss>) : WriteBack
    /** Nothing was written: the macros that the person changed cannot go into the file. */
    class NoMacros(val why: documents.core.MacroRefusal) : WriteBack
}

/** The formats whose writers make a new package from the model, so a save over the file can drop content. */
private val CHECKED_SAVE = setOf("docx", "docm", "dotx", "dotm", "xlsx", "xlsm", "xltx", "xltm", "odt", "ott", "ods", "ots", "rtf")

/**
 * [writeBack], with the check of a save over a package (rust/core/src/save_loss.rs): the parts of the file that can go back
 * unchanged (custom XML, custom properties, print setup, macros of OpenDocument files ...) are put back into what [write]
 * made, and when the save still drops content (pivot tables, Excel Tables, macros of Office files ...) and [allowLoss] is
 * false, nothing is written and the losses come back, so the editor can ask first. [macros]: those that the person changed.
 */
fun Context.writeBackChecked(uri: Uri, allowLoss: Boolean, macros: documents.core.MacroProject? = null, write: (java.io.OutputStream) -> Unit): WriteBack {
    val tmp = File(cacheDir, "wb_${System.nanoTime()}")
    return try {
        tmp.outputStream().buffered().use(write)
        var losses = checkSave(uri, tmp)
        if (macros != null) {
            val put = documents.core.saveMacros(queryMeta(uri).name, OfficePassword.plain(this, uri) ?: ByteArray(0), tmp.readBytes(), macros)
            put.refusal?.let { return WriteBack.NoMacros(it) }
            put.bytes?.let { b -> tmp.writeBytes(b); losses = losses.filter { it.id != "macros" } }
        }
        if (!allowLoss && losses.isNotEmpty()) return WriteBack.WouldLose(losses)
        // A file that opened with its password is saved with the same password.
        if (OfficePassword.of(uri) != null) tmp.writeBytes(OfficePassword.protect(uri, tmp.readBytes()))
        if (uri.scheme == "file") {
            val dst = File(uri.path!!)
            if (!tmp.renameTo(dst)) tmp.inputStream().use { i -> dst.outputStream().use { o -> i.copyTo(o) } }
            WriteBack.Saved
        } else {
            val os = contentResolver.openOutputStream(uri, "wt") ?: return WriteBack.Failed
            os.use { o -> tmp.inputStream().use { it.copyTo(o) } }
            WriteBack.Saved
        }
    } catch (_: Exception) { WriteBack.Failed } finally { tmp.delete() }
}

/**
 * Compares the file at [uri] (as it is now) with the new bytes in [tmp]: puts back into [tmp] what can go back, and returns
 * what the save still drops. A file that cannot be read (a new file, or one too large to hold twice) is not checked.
 */
private fun Context.checkSave(uri: Uri, tmp: File): List<documents.core.SaveLoss> {
    val name = runCatching { queryMeta(uri).name }.getOrDefault("")
    if (name.substringAfterLast('.', "").lowercase() !in CHECKED_SAVE) return emptyList()
    val original = runCatching {
        if (uri.scheme == "file") File(uri.path!!).takeIf { it.isFile && it.length() < 100_000_000 }?.readBytes()
        else contentResolver.openInputStream(uri)?.use { i ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val n = i.read(buf); if (n < 0) break
                total += n; if (total > 100_000_000) return@use null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }.getOrNull() ?: return emptyList()
    if (original.isEmpty()) return emptyList()
    val check = documents.core.saveCheck(name, OfficePassword.unprotect(uri, original), tmp.readBytes())
    if (check.kept.isNotEmpty()) tmp.writeBytes(check.bytes)
    return check.losses
}

fun niceSize(b: Long): String = when {
    b >= 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b B"
}
/** A date as people say it: "20 Dec" this year (it fits a phone row, "20 Dec 2026" was cut), with the year otherwise; in the device's language. */
fun niceDate(t: Long): String {
    val now = java.util.Calendar.getInstance(); val then = java.util.Calendar.getInstance().apply { timeInMillis = t }
    if (now.get(java.util.Calendar.YEAR) != then.get(java.util.Calendar.YEAR)) return DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))
    val loc = java.util.Locale.getDefault()
    return java.text.SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(loc, "dMMM"), loc).format(Date(t))
}

fun Context.saveImageToGallery(name: String, mime: String, write: (java.io.OutputStream) -> Unit) {
    val v = ContentValues().apply {
        put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
        put(android.provider.MediaStore.Images.Media.MIME_TYPE, mime)
        put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/$APP_FOLDER")
        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)   // hidden from other apps until it is complete
    }
    val u = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
        ?: throw java.io.IOException("Can’t create $name in Pictures/$APP_FOLDER")
    try {
        (contentResolver.openOutputStream(u) ?: throw java.io.IOException("Can’t write $name")).use(write)
        finish(u)
    } catch (e: Throwable) { contentResolver.delete(u, null, null); throw e }
}

/**
 * "1-3,5,7-9" -> list of 0-based ranges (one per token); null when invalid. Also takes what people type: en / em dashes
 * ("1–3", as keyboards autocorrect), spaces or semicolons between pages, and open ends ("5-" to the last page, "-3" from the first).
 */
fun parseRanges(spec: String, n: Int): List<IntRange>? {
    val out = mutableListOf<IntRange>()
    val norm = spec.replace('\u2013', '-').replace('\u2014', '-').replace('\u2212', '-').replace(Regex("\\s*-\\s*"), "-")
    for (tok in norm.split(',', ';', ' ', '\n', '\t').map { it.trim() }.filter { it.isNotEmpty() }) {
        val p = tok.split('-')
        if (p.size > 2) return null
        val a = if (p.size == 2 && p[0].isEmpty()) 1 else p[0].toIntOrNull() ?: return null
        val b = if (p.size == 1) a else if (p[1].isEmpty()) n else p[1].toIntOrNull() ?: return null
        if (a < 1 || b < a || b > n) return null
        out += (a - 1)..(b - 1)
    }
    return out.ifEmpty { null }
}

/**
 * What to tell someone whose file would not open: plain words instead of an exception's text. A file that was deleted or that the
 * app may no longer read is also taken off Recent, so the dead entry does not keep failing. [fallback] covers everything else.
 */
suspend fun Context.openFailure(uri: android.net.Uri, e: Throwable, fallback: String): String {
    val gone = e is java.io.FileNotFoundException || e is SecurityException
    if (gone) quietly { prefs.removeRecent(uri.toString()) }
    return failureText(e, fallback)
}

/**
 * Plain words for a failed open, save or tool run. Exception texts are written in English and can hold paths, so they are shown
 * only when the app is in English and the text reads like a sentence; [fallback] covers everything else.
 */
fun Context.failureText(e: Throwable, fallback: String): String {
    val msg = e.message
    // The core tells what kind of failure it was; that kind has a message in every language of the app.
    val kindText = when (e.coreFailure()) {
        CoreFailure.PASSWORD_REQUIRED -> getString(R.string.file_password_protected)
        CoreFailure.WRONG_PASSWORD -> getString(R.string.wrong_password_try_again)
        CoreFailure.CORRUPT -> getString(R.string.file_damaged)
        CoreFailure.UNSUPPORTED -> getString(R.string.file_feature_unsupported)
        CoreFailure.TOO_LARGE -> getString(R.string.file_too_big_for_device)
        CoreFailure.WRONG_FORMAT -> getString(R.string.file_wrong_type)
        CoreFailure.OTHER, null -> null
    }
    return when {
        e is java.io.FileNotFoundException -> getString(R.string.file_moved_or_deleted)
        e is SecurityException -> getString(R.string.file_access_lost)
        e is OutOfMemoryError -> getString(R.string.file_too_big_for_device)
        e is `in`.visheshraghuvanshi.voffice.office.Formats.UnsupportedFormatException -> getString(R.string.file_type_unsupported)
        e is UnsupportedProtection -> getString(R.string.pdf_protection_unsupported)
        // The size limits get the translated message; other exception texts are English, so another language gets [fallback].
        e.coreFailure() == CoreFailure.TOO_LARGE ||
            msg != null && (msg.contains("too large", ignoreCase = true) || msg.startsWith("Too many files")) && e is java.io.IOException -> getString(R.string.file_too_big_for_device)
        // In English the core's own sentence says more (which file type, which part); other languages get the kind.
        resources.configuration.locales[0].language != "en" -> kindText ?: fallback
        msg.isNullOrBlank() || msg.length > 200 || Regex("""Exception|Error:|ENOENT|EACCES|/storage/|content://|\bat [a-z]+\.""").containsMatchIn(msg) -> kindText ?: fallback
        else -> msg
    }
}

/** A file name every storage provider accepts: no path separators, reserved characters or trailing dots and spaces. */
fun cleanFileName(s: String): String = s.trim().replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").trimEnd('.', ' ').take(200)

/** Whether the file can be renamed from here: files in the app's folder, local files, and documents whose provider allows it. */
fun Context.canRename(uri: Uri): Boolean = when {
    uri.scheme == "file" || isLibraryUri(uri.toString()) -> true
    android.provider.DocumentsContract.isDocumentUri(this, uri) -> runCatching {
        contentResolver.query(uri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { c ->
            c.moveToFirst() && (c.getInt(0) and android.provider.DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0
        } ?: false
    }.getOrDefault(false)
    else -> false
}

/** Renames the file to [name] (extension included) and returns its address afterwards, which may differ; null when it failed. */
fun Context.renameDoc(uri: Uri, name: String): Uri? = runCatching {
    when {
        uri.scheme == "file" -> { val f = File(uri.path!!); val t = File(f.parentFile, name); if (t.exists() || !f.renameTo(t)) null else Uri.fromFile(t) }
        isLibraryUri(uri.toString()) -> uri.takeIf { contentResolver.update(it, ContentValues().apply { put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name) }, null, null) > 0 }
        else -> android.provider.DocumentsContract.renameDocument(contentResolver, uri, name)?.also { persistRead(it) }
    }
}.getOrNull()

/** True where the system keeps a trash (Android 11 and later): a file in it can be restored for 30 days, then the system deletes it. */
@get:androidx.annotation.ChecksSdkIntAtLeast(api = 30)
val hasTrash: Boolean get() = android.os.Build.VERSION.SDK_INT >= 30

@androidx.annotation.RequiresApi(30)
private fun trashArgs(match: Int) = android.os.Bundle().apply { putInt(android.provider.MediaStore.QUERY_ARG_MATCH_TRASHED, match) }

/**
 * Puts one of this app's library files in the system trash. False where there is no trash or the system refuses (then delete it after
 * the undo time). Call off the main thread. The name in the trash holds the second of the delete, and Android 17 refuses a second file of
 * the same name in that same second, so a refusal of that kind is tried once more in the next second.
 */
fun Context.trashLibrary(uri: Uri): Boolean {
    if (!hasTrash) return false
    fun put() = contentResolver.update(uri, ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_TRASHED, 1) }, null) > 0
    return runCatching { try { put() } catch (e: IllegalArgumentException) { Thread.sleep(1100); put() } }.getOrDefault(false)
}

/** Takes a library file out of the trash, back to its folder. */
fun Context.untrashLibrary(uri: Uri): Boolean = hasTrash && runCatching {
    contentResolver.update(uri, ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_TRASHED, 0) }, trashArgs(android.provider.MediaStore.MATCH_INCLUDE)) > 0
}.getOrDefault(false)

/** Deletes a library file for good, also when it is in the trash. */
fun Context.deleteLibraryForever(uri: Uri): Boolean = runCatching {
    if (hasTrash) contentResolver.delete(uri, trashArgs(android.provider.MediaStore.MATCH_INCLUDE)) > 0 else contentResolver.delete(uri, null, null) > 0
}.getOrDefault(false)

/** A file in the trash and the time (ms) at which the system deletes it for good (0 when unknown). */
data class TrashEntry(val doc: DocEntry, val expires: Long)

/**
 * This app's library files that are in the system trash, the ones deleted for good first at the top. Empty where there is no trash.
 * Up to Android 16 a file in the trash keeps its folder; Android 17 puts it in ".trash-storage/" with the same folder below it, so
 * a search for the folder itself found nothing there.
 */
fun Context.trashedEntries(): List<TrashEntry> {
    if (!hasTrash) return emptyList()
    val base = filesUri(); val out = mutableListOf<TrashEntry>()
    val cols = arrayOf(android.provider.MediaStore.MediaColumns._ID, android.provider.MediaStore.MediaColumns.DISPLAY_NAME, android.provider.MediaStore.MediaColumns.SIZE,
        android.provider.MediaStore.MediaColumns.DATE_MODIFIED, android.provider.MediaStore.MediaColumns.DATE_EXPIRES)
    val args = trashArgs(android.provider.MediaStore.MATCH_ONLY).apply {
        putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, "${android.provider.MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?")
        putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("%$REL"))
        putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${android.provider.MediaStore.MediaColumns.DATE_EXPIRES} ASC")
    }
    quietly {
        contentResolver.query(base, cols, args, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (Kind.ofName(name) == null) continue
                out += TrashEntry(DocEntry(android.content.ContentUris.withAppendedId(base, c.getLong(0)).toString(), name, c.getLong(2), c.getLong(3) * 1000), c.getLong(4) * 1000)
            }
        }
    }
    return out
}
