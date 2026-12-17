package `in`.visheshraghuvanshi.voffice.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CrashLogTest {
    @Test fun formatCarriesTheContextAndTheTrace() {
        val error = IllegalStateException("boom", RuntimeException("cause"))
        val text = CrashLog.format("20261217-141530", "2.3.0 (13)", "16", "Google Pixel", "main", error)
        assertTrue(text.contains("Time: 20261217-141530"))
        assertTrue(text.contains("App: 2.3.0 (13)"))
        assertTrue(text.contains("Android: 16"))
        assertTrue(text.contains("Device: Google Pixel"))
        assertTrue(text.contains("Thread: main"))
        assertTrue(text.contains("IllegalStateException: boom"))
        assertTrue(text.contains("Caused by: java.lang.RuntimeException: cause"))
    }

    @Test fun retentionKeepsOnlyTheNewest() {
        val names = (1..15).map { CrashLog.fileName("20261217-1415%02d".format(it)) } + "notes.txt"
        val stale = CrashLog.stale(names, keep = 10)
        assertEquals(5, stale.size)
        assertTrue(stale.contains(CrashLog.fileName("20261217-141501")))   // the oldest goes
        assertTrue(CrashLog.fileName("20261217-141515") !in stale)          // the newest stays
        assertTrue("notes.txt" !in stale)                                   // unrelated files are never touched
        assertEquals(emptyList<String>(), CrashLog.stale(names.take(3), keep = 10))
    }

    @Test fun writeListPruneAndClear() {
        val dir = Files.createTempDirectory("crashlog").toFile()
        try {
            repeat(CrashLog.KEEP + 3) { i ->
                CrashLog.write(dir, "20261217-1415%02d".format(i), "2.3.0 (13)", "16", "Pixel", "main", RuntimeException("e$i"))
            }
            val logs = CrashLog.list(dir)
            assertEquals(CrashLog.KEEP, logs.size)
            assertEquals(CrashLog.fileName("20261217-141512"), logs.first().name)   // newest first
            assertTrue(CrashLog.read(logs.first()).contains("RuntimeException: e12"))

            // A second crash in the same second gets its own file instead of overwriting the first.
            val again = CrashLog.write(dir, "20261217-141512", "2.3.0 (13)", "16", "Pixel", "main", RuntimeException("again"))
            assertTrue(again.name != logs.first().name && again.isFile)

            CrashLog.clear(dir)
            assertEquals(emptyList<File>(), CrashLog.list(dir))
        } finally {
            dir.deleteRecursively()
        }
    }
}
