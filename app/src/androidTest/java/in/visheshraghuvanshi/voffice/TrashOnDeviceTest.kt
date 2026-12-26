package `in`.visheshraghuvanshi.voffice

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import `in`.visheshraghuvanshi.voffice.core.deleteLibraryForever
import `in`.visheshraghuvanshi.voffice.core.libraryEntries
import `in`.visheshraghuvanshi.voffice.core.saveToLibrary
import `in`.visheshraghuvanshi.voffice.core.trashLibrary
import `in`.visheshraghuvanshi.voffice.core.trashedEntries
import `in`.visheshraghuvanshi.voffice.core.untrashLibrary
import org.junit.After
import org.junit.Before
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Delete, Trash and restore with Android's own file store (the JVM tests have none), for every type that a scan can be saved as. */
@RunWith(AndroidJUnit4::class)
class TrashOnDeviceTest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val made = ArrayList<Uri>()
    private val types = listOf("pdf", "jpg", "png", "docx", "txt", "xlsx")

    private fun save(name: String, text: String = name): Uri = ctx.saveToLibrary(name) { it.write(text.toByteArray()) }.also { made += it }

    /** What the file store holds for [uri], for the message of a test that fails. */
    private fun row(uri: Uri): String {
        val out = StringBuilder(uri.toString())
        for (match in listOf(MediaStore.MATCH_DEFAULT, MediaStore.MATCH_INCLUDE)) runCatching {
            ctx.contentResolver.query(uri, null, Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, match) }, null)?.use { c ->
                while (c.moveToNext()) out.append("\n[$match] ").append(listOf("_display_name", "relative_path", "_data", "is_trashed", "date_expires", "owner_package_name", "mime_type", "volume_name")
                    .joinToString { k -> k + "=" + c.getColumnIndex(k).let { i -> if (i < 0) "?" else c.getString(i) } })
            }
        }.onFailure { out.append("\n[$match] ").append(it) }
        // Which way of asking for the trash finds it: the file store of a device may not answer each one.
        val files = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val only = { b: Bundle.() -> Unit -> Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY); b() } }
        val path: Bundle.() -> Unit = { putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "relative_path = ?"); putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf("Documents/Voffice/")) }
        val ways = mapOf("all" to only {}, "folder" to only(path), "folder, sorted" to only { path(); putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "date_expires ASC") },
            "include" to Bundle().apply { putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE); path() })
        for ((name, args) in ways) runCatching {
            ctx.contentResolver.query(files, arrayOf("_id", "_display_name", "is_trashed", "date_expires", "relative_path"), args, null).use { c ->
                out.append("\n$name: "); if (c == null) out.append("null") else while (c.moveToNext()) out.append((0 until c.columnCount).map { c.getString(it) })
            }
        }.onFailure { out.append("\n$name: ").append(it) }
        return out.toString()
    }

    /** What the system says to the trash, now and two seconds later. */
    private fun why(uri: Uri): String = listOf(0L, 2000L).joinToString { ms ->
        android.os.SystemClock.sleep(ms)
        runCatching { ctx.contentResolver.update(uri, android.content.ContentValues().apply { put(MediaStore.MediaColumns.IS_TRASHED, 1) }, null).toString() }.getOrElse { it.toString() }
    }

    @Before
    fun trashOnly() = assumeTrue("Android has a trash", Build.VERSION.SDK_INT >= 30)

    @After
    fun clean() = made.forEach { ctx.deleteLibraryForever(it) }

    @Test
    fun aDeletedFileOfEachTypeIsInTheTrashAndComesBack() {
        for (t in types) {
            val name = "Scan trash test.$t"
            val uri = save(name)
            assertTrue("listed: ${row(uri)}", ctx.libraryEntries().any { it.uri == uri.toString() && it.name == name })
            assertTrue("goes to the trash: ${row(uri)}", ctx.trashLibrary(uri))
            assertTrue("not in the list any more: ${row(uri)}", ctx.libraryEntries().none { it.uri == uri.toString() })
            val inTrash = ctx.trashedEntries().firstOrNull { it.doc.uri == uri.toString() }
            assertTrue("the trash shows it: ${row(uri)}", inTrash != null)
            assertEquals(name, inTrash!!.doc.name)
            val days = (inTrash.expires - System.currentTimeMillis()) / 86_400_000.0
            assertTrue("30 days, not $days", days in 28.0..31.0)
            assertTrue("comes back: ${row(uri)}", ctx.untrashLibrary(uri))
            assertTrue("listed again: ${row(uri)}", ctx.libraryEntries().any { it.uri == uri.toString() && it.name == name })
            assertArrayEquals(name.toByteArray(), ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
        }
    }

    @Test
    fun aRestoredFileWhoseNameIsTakenKeepsBothFiles() {
        val first = save("Scan same name.pdf", "first")
        assertTrue(ctx.trashLibrary(first))
        val second = save("Scan same name.pdf", "second")
        assertTrue("comes back: ${row(first)}", ctx.untrashLibrary(first))
        val names = ctx.libraryEntries().filter { it.uri == first.toString() || it.uri == second.toString() }.map { it.name }
        assertEquals("two files, two names: $names", 2, names.toSet().size)
        assertEquals("first", ctx.contentResolver.openInputStream(first)!!.use { String(it.readBytes()) })
        assertEquals("second", ctx.contentResolver.openInputStream(second)!!.use { String(it.readBytes()) })
    }

    @Test
    fun twoFilesOfOneNameAreBothInTheTrash() {
        val first = save("Scan twice.pdf", "first"); assertTrue(ctx.trashLibrary(first))
        val second = save("Scan twice.pdf", "second")
        if (!ctx.trashLibrary(second)) throw AssertionError("the second one too: ${why(second)}\n${row(first)}\n${row(second)}")
        val shown = ctx.trashedEntries().map { it.doc.uri }
        assertTrue("both: ${row(first)}\n${row(second)}", first.toString() in shown && second.toString() in shown)
        assertTrue(ctx.deleteLibraryForever(first))
        assertTrue("only the first is gone", ctx.trashedEntries().map { it.doc.uri }.let { first.toString() !in it && second.toString() in it })
    }
}
