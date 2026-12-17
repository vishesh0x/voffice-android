package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import `in`.visheshraghuvanshi.voffice.office.Docx
import `in`.visheshraghuvanshi.voffice.office.Formats
import `in`.visheshraghuvanshi.voffice.office.OdpDoc
import `in`.visheshraghuvanshi.voffice.office.Pptx
import `in`.visheshraghuvanshi.voffice.office.PptxDoc
import `in`.visheshraghuvanshi.voffice.office.SheetRender
import `in`.visheshraghuvanshi.voffice.office.detect
import `in`.visheshraghuvanshi.voffice.office.exportPdf
import `in`.visheshraghuvanshi.voffice.office.kindOf
import `in`.visheshraghuvanshi.voffice.office.readDoc
import `in`.visheshraghuvanshi.voffice.office.readSheet
import `in`.visheshraghuvanshi.voffice.office.readZip
import java.io.File

/**
 * File-manager operations Home offers on top of [Files.kt]: duplicate, zip/unzip, share as PDF and
 * browsing a user-picked folder (SAF tree). Everything is local; archives are built/extracted with
 * the shared, bounded [ZipFiles] logic.
 */

/** "Report.docx" -> "Report copy.docx", then "Report copy 2.docx" when [taken] already has it. */
fun copyName(name: String, taken: Set<String>): String {
    val base = name.substringBeforeLast('.', name)
    val ext = name.substringAfterLast('.', "")
    fun candidate(suffix: String) = if (ext.isEmpty()) "$base$suffix" else "$base$suffix.$ext"
    if (candidate(" copy") !in taken) return candidate(" copy")
    var i = 2
    while (candidate(" copy $i") in taken) i++
    return candidate(" copy $i")
}

/** Duplicates [e] into Documents/[APP_FOLDER]/ and returns the new entry. Call off the main thread. */
fun Context.duplicate(e: DocEntry): DocEntry {
    val name = copyName(e.name, libraryEntries().mapTo(HashSet()) { it.name })
    val uri = saveToLibrary(name) { o ->
        (contentResolver.openInputStream(Uri.parse(e.uri)) ?: throw java.io.FileNotFoundException(e.name)).use { it.copyTo(o) }
    }
    return DocEntry(uri.toString(), name, e.size, System.currentTimeMillis())
}

/**
 * Zips [entries] into Documents/[APP_FOLDER]/<name>.zip and returns it. Streamed entry by entry
 * ([ZipFiles.zipStreaming]): a large selection is never held in memory. Call off the main thread.
 */
fun Context.zipEntries(entries: List<DocEntry>, name: String): DocEntry {
    val zipName = cleanFileName(name).ifBlank { "Archive" } + ".zip"
    var written = 0
    val uri = saveToLibrary(zipName) { o ->
        written = ZipFiles.zipStreaming(entries.map { e ->
            e.name to { contentResolver.openInputStream(Uri.parse(e.uri)) ?: throw java.io.FileNotFoundException(e.name) }
        }, o)
    }
    if (written == 0) throw java.io.IOException("Nothing could be added to the archive")
    val meta = queryMeta(uri)
    return DocEntry(uri.toString(), zipName, meta.size, System.currentTimeMillis())
}

/** How a move ended. The original is only ever deleted after the copy is verified byte for byte. */
enum class MoveResult { MOVED, COPIED_ONLY, FAILED }

/**
 * Moves [e] into the SAF folder [treeUri] (a tree the user picked with write permission).
 *
 * Safe order, so a failure can never lose the file: create the destination (name deduped against the
 * folder), stream-copy while hashing, re-read the destination and compare size + SHA-256, and only then
 * delete the original. Any failure before verification deletes the partial destination and returns
 * [MoveResult.FAILED] with the original untouched; a verified copy whose original cannot be deleted
 * (read-only provider) returns [MoveResult.COPIED_ONLY] — both copies exist, nothing is lost.
 * Returns the result and the new entry (null on failure). Call off the main thread.
 */
fun Context.moveToFolder(e: DocEntry, treeUri: Uri): Pair<MoveResult, DocEntry?> {
    val src = Uri.parse(e.uri)
    if (src == treeUri) return MoveResult.FAILED to null
    val parentId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return MoveResult.FAILED to null
    val parentDoc = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
    val taken = folderEntries(treeUri).mapTo(HashSet()) { it.name.lowercase() }
    val name = ZipFiles.dedupeName(cleanFileName(e.name).ifBlank { "document" }, taken)
    val dest = runCatching {
        DocumentsContract.createDocument(contentResolver, parentDoc, mimeFor(name), name)
    }.getOrNull() ?: return MoveResult.FAILED to null
    fun dropDest() { quietly { DocumentsContract.deleteDocument(contentResolver, dest) } }
    val copied = runCatching {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        var size = 0L
        val input = contentResolver.openInputStream(src) ?: throw java.io.FileNotFoundException(e.name)
        input.use { s ->
            val out = contentResolver.openOutputStream(dest, "wt") ?: throw java.io.IOException("Cannot write to the folder")
            out.use { o ->
                val chunk = ByteArray(64 * 1024)
                while (true) {
                    val n = s.read(chunk); if (n < 0) break
                    digest.update(chunk, 0, n); o.write(chunk, 0, n); size += n
                }
            }
        }
        // Verify: the destination must re-read as exactly the bytes that were copied.
        val check = java.security.MessageDigest.getInstance("SHA-256")
        var checkSize = 0L
        val back = contentResolver.openInputStream(dest) ?: throw java.io.IOException("Cannot re-read the copy")
        back.use { s ->
            val chunk = ByteArray(64 * 1024)
            while (true) {
                val n = s.read(chunk); if (n < 0) break
                check.update(chunk, 0, n); checkSize += n
            }
        }
        check(size == checkSize && digest.digest().contentEquals(check.digest())) { "Copy did not verify" }
        size
    }
    val size = copied.getOrElse { dropDest(); return MoveResult.FAILED to null }
    val entry = DocEntry(dest.toString(), name, size, System.currentTimeMillis())
    if (dest == src) return MoveResult.COPIED_ONLY to entry
    val deleted = when {
        src.scheme == "file" -> runCatching { File(src.path ?: "").delete() }.getOrDefault(false)
        isLibraryUri(e.uri) -> deleteLibraryForever(src)
        DocumentsContract.isDocumentUri(this, src) -> runCatching { DocumentsContract.deleteDocument(contentResolver, src) }.getOrDefault(false)
        else -> false
    }
    return (if (deleted) MoveResult.MOVED else MoveResult.COPIED_ONLY) to entry
}

/**
 * Extracts a zip into Documents/[APP_FOLDER]/ (flat: entry folders become part of a safe name is avoided —
 * only the file name is kept, duplicates get " (1)" suffixes by the library). Returns the extracted entries
 * whose kind the app understands. Bounded by [ZipFiles] limits. Call off the main thread.
 */
fun Context.unzipToLibrary(e: DocEntry): List<DocEntry> {
    val input = contentResolver.openInputStream(Uri.parse(e.uri)) ?: throw java.io.FileNotFoundException(e.name)
    val entries = input.use { ZipFiles.unzip(it) }
    val taken = libraryEntries().mapTo(HashSet()) { it.name }
    val out = mutableListOf<DocEntry>()
    for (entry in entries) {
        val leaf = entry.name.substringAfterLast('/')
        if (Kind.ofName(leaf) == null) continue
        var name = leaf
        if (name in taken) {
            val base = leaf.substringBeforeLast('.', leaf); val ext = leaf.substringAfterLast('.', "")
            var i = 1
            do { name = if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext"; i++ } while (name in taken)
        }
        taken += name
        val uri = saveToLibrary(name) { o -> o.write(entry.bytes) }
        out += DocEntry(uri.toString(), name, entry.bytes.size.toLong(), System.currentTimeMillis())
    }
    return out
}

fun DocEntry.isZip(): Boolean = name.lowercase().endsWith(".zip")

/**
 * Renders [e] to a PDF in the cache and shares that (the original is untouched). PDFs share as they are.
 * Returns false when the kind cannot be rendered (images) or rendering failed. Call off the main thread
 * for the render; the chooser is started on the caller's thread.
 */
fun Context.shareAsPdf(e: DocEntry): Boolean {
    val uri = Uri.parse(e.uri)
    if (e.kind == Kind.PDF) { share(uri); return true }
    val file = runCatching {
        val format = Formats.detect(this, uri, e.name)
        Printing.render(this, e.name) { out ->
            when (Formats.kindOf(format) ?: e.kind) {
                Kind.DOC -> Docx.exportPdf(Formats.readDoc(this, uri, e.name, format), out)
                Kind.SHEET -> SheetRender.exportPdf(Formats.readSheet(this, uri, e.name, format).sheets.first(), out)
                Kind.SLIDES -> {
                    val bytes = (contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException(e.name)).use { it.readBytes() }
                    val deck = if (format == "odp") OdpDoc(readZip(bytes.inputStream())).deck()
                    else PptxDoc(readZip(bytes.inputStream())).deck()
                    Pptx.exportPdf(deck, out)
                }
                else -> throw java.io.IOException("Cannot render ${e.name} as PDF")
            }
        }
    }.getOrNull() ?: return false
    share(Uri.fromFile(file))
    return true
}

/** One row of a browsed folder: a document, or a subfolder to descend into. */
data class FolderEntry(val uri: String, val name: String, val size: Long, val time: Long, val isDir: Boolean) {
    fun toDocEntry() = DocEntry(uri, name, size, time)
}

/**
 * Lists one level of a SAF tree the user picked (persisted read permission). Folders first, then files
 * the app understands, each name-sorted. Returns empty when access was lost. Call off the main thread.
 */
fun Context.folderEntries(treeUri: Uri, documentId: String? = null): List<FolderEntry> {
    val parentId = documentId ?: runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
    val cols = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )
    val out = mutableListOf<FolderEntry>()
    quietly {
        contentResolver.query(childrenUri, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2) ?: ""
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                if (!isDir && Kind.ofName(name) == null && !name.lowercase().endsWith(".zip")) continue
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                out += FolderEntry(docUri.toString(), name, if (c.isNull(3)) 0 else c.getLong(3),
                    if (c.isNull(4)) 0 else c.getLong(4), isDir)
            }
        }
    }
    return out.sortedWith(compareByDescending<FolderEntry> { it.isDir }.thenBy { it.name.lowercase() })
}

/** The document id inside a tree document uri (for descending into a subfolder). */
fun folderDocumentId(uri: Uri): String? = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()

/** Imported user fonts, kept in private storage. One active font at a time; it sets file/document names. */
object CustomFonts {
    private fun dir(ctx: Context) = File(ctx.filesDir, "fonts").apply { mkdirs() }
    fun activeFile(ctx: Context): File? = dir(ctx).listFiles()?.firstOrNull { it.isFile && it.length() > 0 }

    /**
     * Imports a .ttf/.otf from [uri] after checking its magic bytes. Returns the family name (or file name),
     * null when it is not a font. Replaces any previously imported font. Call off the main thread.
     */
    fun import(ctx: Context, uri: Uri): String? {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 32 * 1024 * 1024 || !FontFiles.isFont(bytes)) return null
        val name = ctx.queryMeta(uri).name
        val family = FontFiles.familyName(bytes) ?: name.substringBeforeLast('.')
        val ext = FontFiles.extensionFor(bytes, name)
        dir(ctx).listFiles()?.forEach { it.delete() }
        File(dir(ctx), cleanFileName(family).ifBlank { "custom" } + "." + ext).writeBytes(bytes)
        return family
    }

    fun remove(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }
    fun activeName(ctx: Context): String? = activeFile(ctx)?.nameWithoutExtension
}
