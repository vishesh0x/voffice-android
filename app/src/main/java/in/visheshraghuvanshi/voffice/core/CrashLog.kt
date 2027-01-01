package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local crash log: when the app crashes, the stack trace is written to a file in the app's private storage
 * (files/crashes/) so it can be read later in Settings and shared by hand if the user chooses. Nothing is sent
 * anywhere — the app has no internet permission, and this stays that way. Only the newest [KEEP] logs are kept.
 *
 * The formatting and retention logic is pure (no Android types) so it is unit-tested on a plain JVM; the Android
 * parts are only [install] and the Context wrappers around the File functions.
 */
object CrashLog {
    const val KEEP = 10
    private const val DIR = "crashes"
    private const val PREFIX = "crash-"
    private const val SUFFIX = ".txt"

    @Volatile private var installed = false

    /**
     * Installs the uncaught-exception handler. Call once, early in Application.onCreate. The previous handler is
     * always delegated to afterwards, so the crash itself behaves exactly as it would without this log.
     */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            quietly {
                val now = System.currentTimeMillis()
                write(dir(app), stamp(now), appVersion(app), Build.VERSION.RELEASE ?: "?", device(), thread.name, error)
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                // No previous handler (not the case on Android, where the runtime installs one): end the process
                // rather than leaving a crashed app half-alive.
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /** The crash logs on this device, newest first. */
    fun list(context: Context): List<File> = list(dir(context))

    /** The text of one crash log, or "" if it can no longer be read. */
    fun read(file: File): String = runCatching { file.readText() }.getOrDefault("")

    /** Deletes every crash log. */
    fun clear(context: Context) = clear(dir(context))

    private fun dir(context: Context) = File(context.filesDir, DIR)

    @Suppress("DEPRECATION") // the pre-33 call, kept for minSdk 29
    private fun appVersion(context: Context): String = runCatching {
        val info = if (android.os.Build.VERSION.SDK_INT >= 33) {
            context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        "${info.versionName} (${info.longVersionCode})"
    }.getOrDefault("?")

    private fun device(): String =
        listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrBlank() }.joinToString(" ").ifBlank { "?" }

    /** Sortable local timestamp, e.g. 20261217-141530. Lexical order is chronological order, which retention relies on. */
    fun stamp(millis: Long): String = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(millis))

    // ---- Pure logic (unit-tested) ----

    fun fileName(stamp: String) = "$PREFIX$stamp$SUFFIX"

    /** One crash log as text: when, which build, which device, which thread, then the stack trace with causes. */
    fun format(stamp: String, appVersion: String, androidVersion: String, device: String, thread: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Voffice crash log")
            appendLine("Time: $stamp")
            appendLine("App: $appVersion")
            appendLine("Android: $androidVersion")
            appendLine("Device: $device")
            appendLine("Thread: $thread")
            appendLine()
            append(trace)
        }
    }

    /** Of [names] (crash log file names), the ones to delete so only the newest [keep] remain. Other files are ignored. */
    fun stale(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter { it.startsWith(PREFIX) && it.endsWith(SUFFIX) }
            .sortedDescending()
            .drop(keep.coerceAtLeast(0))

    /** Writes one crash log into [dir] (created if needed), prunes to the newest [KEEP], and returns the file. */
    fun write(dir: File, stamp: String, appVersion: String, androidVersion: String, device: String, thread: String, error: Throwable): File {
        dir.mkdirs()
        // Two crashes in the same second must not overwrite each other.
        var file = File(dir, fileName(stamp))
        var n = 2
        while (file.exists()) file = File(dir, fileName("$stamp-${n++}"))
        file.writeText(format(stamp, appVersion, androidVersion, device, thread, error))
        prune(dir)
        return file
    }

    fun list(dir: File): List<File> =
        dir.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }
            ?.sortedByDescending { it.name } ?: emptyList()

    fun prune(dir: File, keep: Int = KEEP) {
        val files = list(dir)
        stale(files.map { it.name }, keep).forEach { name -> files.firstOrNull { it.name == name }?.delete() }
    }

    fun clear(dir: File) {
        list(dir).forEach { it.delete() }
    }
}
