package `in`.visheshraghuvanshi.voffice.office

import java.io.InputStream
import java.io.OutputStream

/**
 * One place that knows every supported file extension. Legacy binaries (.doc/.xls/.ppt) are read-only; saving writes a modern copy.
 *
 * Every decision — detection rules, which reader/writer a format or name takes, what a zip/OLE package names
 * itself — is in the Rust core (`office_logic.rs` + `office_more.rs`). What stays here is the stream work:
 * opening the file again for each probe and handing bytes to the readers.
 */
object Formats {
    val legacy = setOf("doc", "xls", "ppt")
    fun ext(name: String): String = documents.core.formatExt(name)

    /**
     * The real format of a file ("docx", "pptx", "xlsx", "odt", "odp", "ods", "doc", "ppt", "xls", "rtf", "pdf", "csv", "md", "txt"),
     * decided from its content, with the name only as a hint. Files arrive with missing or wrong extensions (mail and chat attachments,
     * "application/octet-stream" from file managers, a .doc that is really RTF), so the bytes decide whenever they can.
     */
    fun detect(name: String, open: () -> InputStream?): String {
        val hint = documents.core.formatVariant(ext(name)) ?: ext(name)
        // 16 bytes: a WebP picture and the brand of an HEIF / AVIF picture (not a video) are at bytes 8 to 12.
        val head = runCatching { open()?.use { it.readUpTo(16) } }.getOrNull() ?: return hint
        val probes = documents.core.formatProbes(head)
        val zip = probes and 1 != 0
        val ole = probes and 2 != 0
        val known = probes and 4 != 0
        // Text, HTML and flat XML: the start of the file is enough for the Rust core (a web table with an Excel name is a sheet).
        if (!zip && !ole && !known) return runCatching { open()?.use { it.readUpTo(1 shl 20) } }.getOrNull()
            ?.let { documents.core.detectFormatBytes(name, it) } ?: hint
        // Gather the probes the Rust decision needs; the rules themselves are in the Rust core.
        return documents.core.detectFormat(name, head, html = false, zipKind = if (zip) zipKind(open) else null,
            oleKind = if (ole) oleKind(open) else null, flatKind = null, binary = false)
    }

    /**
     * ODF names itself in its first entry ("mimetype"); OOXML in [Content_Types].xml. Only the first entries are read.
     * Entries are gathered one at a time and the Rust decision is asked after each, so the scan stops exactly
     * where it used to (a naming entry ends it, known or not).
     */
    private fun zipKind(open: () -> InputStream?): String? = runCatching {
        open()?.use { input ->
            java.util.zip.ZipInputStream(input).use { z ->
                val names = ArrayList<String>()
                val contents = ArrayList<String>()
                var e = z.nextEntry; var seen = 0
                while (e != null && seen++ < 40) {
                    names += e.name
                    contents += when (e.name) {
                        "mimetype" -> String(z.readBounded(200) ?: ByteArray(0))
                        "[Content_Types].xml" -> String(z.readBounded(2_000_000) ?: ByteArray(0))
                        else -> ""
                    }
                    val kind = documents.core.zipPackageKind(names, contents)
                    if (kind != null || e.name == "mimetype" || e.name == "[Content_Types].xml") return@use kind
                    e = z.nextEntry
                }
                null
            }
        }
    }.getOrNull()

    private fun oleKind(open: () -> InputStream?): String? = runCatching {
        val bytes = open()?.use { it.readBounded(200_000_000) } ?: return null
        val cfb = Cfb(bytes)
        // Probed in the old short-circuit order; the decision table itself is Rust.
        val names = ArrayList<String>()
        if (cfb.open("WordDocument") != null) names += "WordDocument"
        else if (cfb.open("PowerPoint Document") != null) names += "PowerPoint Document"
        else {
            if (cfb.open("Workbook") != null) names += "Workbook"
            else if (cfb.open("Book") != null) names += "Book"
        }
        documents.core.olePackageKind(names)
    }.getOrNull()

    /**
     * True when saving cannot write back to the same file: legacy binaries, macro / template / show variants, and files whose content
     * is not what their name says. Those open as an editable copy and Save writes a new modern file.
     */
    fun opensAsCopy(name: String, format: String): Boolean = documents.core.formatOpensAsCopy(name, format)

    /** A file Voffice cannot open at all ([detect] said "unsupported": an archive, audio, video, a program, binary data). */
    class UnsupportedFormatException : java.io.IOException("Voffice can’t open this type of file")

    /** Hand-written binary readers report corrupt input as index errors; turn those into one readable message. */
    inline fun <T> legacy(read: () -> T): T = try { read() } catch (e: java.io.IOException) { throw e } catch (e: RuntimeException) {
        throw java.io.IOException("This file is damaged or uses a version that isn’t supported", e)
    }

    /**
     * Text from another program as a string: UTF-8 (with or without BOM), UTF-16 (with or without a byte-order mark), and otherwise
     * the legacy code page that Firefox's detector finds (Windows-1252, Windows-1251, Shift_JIS, GBK, Big5, EUC-KR ...).
     */
    fun decodeText(b: ByteArray): String = documents.core.decodeText(b)

    /** Whole-file reads are capped (the packages themselves are capped again when unzipped). */
    private fun java.io.InputStream.readBoundedOrThrow(limit: Int = 200_000_000): ByteArray =
        readBounded(limit) ?: throw java.io.IOException("This file is too large to open")

    /** OpenOffice 1 files, .xlsb and .ppt as the package that the readers open (Rust core); any other file as it is. */
    fun ByteArray.modern(): ByteArray = documents.core.modernPackage(this) ?: this

    /** Reads a document of a detected [format] (see [detect]). */
    fun readDoc(input: InputStream, format: String, rejectChanges: Boolean = false, keepChanges: Boolean = false): DocModel = input.use { i ->
        if (format == "unsupported") throw UnsupportedFormatException()
        when (documents.core.readDocKind(format)) {
            // Each file is read with the same cap as the others: readBytes() had no limit, so a very large file filled the memory.
            0 -> RustDoc.readDocx(i.readBoundedOrThrow(), rejectChanges, keepChanges)
            1 -> RustDoc.readOdt(i.readBoundedOrThrow().modern(), rejectChanges, keepChanges)
            2 -> RustDoc.readRtf(i.readBoundedOrThrow(), keepChanges)
            3 -> legacy { Legacy.readDoc(i.readBoundedOrThrow()) }
            // HTML in the charset its <meta> names (windows-1251, Shift_JIS ...), else as other text.
            4 -> RustDoc.fromHtml(documents.core.decodeHtml(i.readBoundedOrThrow()))
            5 -> Docx.readText(i, true)
            7 -> RustDoc.readEpub(i.readBoundedOrThrow())
            else -> Docx.readText(i, false)
        }
    }

    fun writeDoc(doc: DocModel, name: String, os: OutputStream) {
        val plan = documents.core.writeDocPlan(name)
        // .docx, .odt and .rtf keep tracked changes; other formats get the text with them accepted.
        val m = if (plan.accept) doc.accepted() else doc
        when (plan.action) {
            // A text file keeps the encoding, byte-order mark and line ends it was opened with (UTF-8 and LF for a new one).
            0 -> os.write(documents.core.encodeText(Docx.toMarkdown(m), doc.textForm))
            1 -> os.write(documents.core.encodeText(Docx.toPlain(m), doc.textForm))
            2 -> Odf.writeOdt(m, os)
            3 -> os.write(RustDoc.writeRtf(m))
            4 -> os.write(Html.write(m, plan.title).toByteArray())
            5 -> os.write(RustDoc.toEpub(m, plan.epubTitle,
                modifiedUtc = java.time.Instant.now().toString().substringBefore('.') + "Z"))
            else -> Docx.write(m, os)
        }
    }

    /**
     * Opens slides of a detected [format] for the editor. An old .ppt becomes a .pptx package with its masters and effects; a damaged
     * one is read shape by shape, and an error is left for the caller, who can still show its text ([Legacy.readPpt]).
     */
    fun openDeck(bytes: ByteArray, format: String): RustDeckDoc {
        val b = bytes.modern()
        return when {
            format == "odp" -> OdpDoc(readZip(b.inputStream()))
            format == "ppt" && b === bytes -> PptRead.open(bytes)
            else -> PptxDoc(readZip(b.inputStream()))
        }
    }

    /** The slides of a file, to draw them. */
    fun readDeck(bytes: ByteArray, format: String): Deck =
        if (format != "ppt") openDeck(bytes, format).deck()
        else runCatching { openDeck(bytes, format).deck() }.getOrElse { outlineToDeck(legacy { Legacy.readPpt(bytes) }, BThemes[0]) }

    /** Reads a sheet of a detected [format]: xlsx / ods / csv are decoded by the Rust core; the legacy .xls reader is still Kotlin. */
    fun readSheet(input: InputStream, format: String): Workbook = input.use { i ->
        if (format == "unsupported") throw UnsupportedFormatException()
        when (documents.core.readSheetKind(format)) {
            0 -> RustCore.readCsv(i.readBoundedOrThrow())
            1 -> i.readBoundedOrThrow().modern().let { b -> RustCore.readOds(if (FlatOdf.kind(b) != null) FlatOdf.toZip(b) else b) }
            2 -> legacy { Legacy.readXls(i.readBoundedOrThrow()) }
            else -> RustCore.readXlsx(i.readBoundedOrThrow().modern())
        }
    }

    fun writeSheet(wb: Workbook, name: String, os: OutputStream) {
        os.write(when (documents.core.writeSheetKind(name)) { 0 -> RustCore.writeCsv(wb, wb.active, name); 1 -> RustCore.writeOds(wb); else -> RustCore.writeXlsx(wb) })
    }
}
