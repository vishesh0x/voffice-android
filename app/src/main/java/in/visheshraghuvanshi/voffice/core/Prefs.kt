package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.store by preferencesDataStore("documents_prefs")

enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamic: Boolean = false,
    /** Id of the look (ui.theme.AppThemes): colours, fonts and shapes. null = the default theme. */
    val look: String? = null,
    /** 0 as printed (default), 1 sepia, 2 dim, 3 invert-keep-colours. Never switched automatically by the app theme. */
    val pageMode: Int = 0,
    val keepAwake: Boolean = true,
    val onboarded: Boolean = false,
    /** Script used by text recognition. */
    val ocrScript: OcrScript = OcrScript.LATIN,
    /** 0 standard, 1 high (default), 2 maximum: camera photo size and the detail kept in the saved PDF. */
    val scanQuality: Int = 1,
    /** Desktop-class devices hide the scanner unless this is on. */
    val scanOnDesktop: Boolean = false,
    /** Ask for the device's fingerprint, face or screen lock when the app opens ([AppLock]). */
    val appLock: Boolean = false,
    /** How Home orders files ([FileSort]). */
    val fileSort: FileSort = FileSort.DATE_DESC,
    /** SAF tree the user picked for the folder browser on Home (persisted read permission), or null. */
    val browseFolder: String? = null,
    /** Overwrite the original file automatically while editing (see AutoSave). Off unless the user turns it on. */
    val autoSave: Boolean = false,
)

class Prefs(private val ctx: Context) {
    private val THEME = stringPreferencesKey("theme")
    private val DYNAMIC = booleanPreferencesKey("dynamic")
    private val LOOK = stringPreferencesKey("look")
    private val PAGEMODE = intPreferencesKey("page_mode")
    private val AWAKE = booleanPreferencesKey("awake")
    private val ONBOARDED = booleanPreferencesKey("onboarded")
    private val OCR = stringPreferencesKey("ocr_script")
    private val SCANQ = intPreferencesKey("scan_quality")
    private val SCANDESK = booleanPreferencesKey("scan_on_desktop")
    private val APPLOCK = booleanPreferencesKey("app_lock")
    private val RECENTS = stringPreferencesKey("recents")
    private val STARRED = stringSetPreferencesKey("starred")
    private val SCANS = stringSetPreferencesKey("scans")
    private val POSITIONS = stringPreferencesKey("positions")
    private val RECENT_TOOLS = stringPreferencesKey("recent_tools")
    private val TAGS = stringPreferencesKey("tags")
    private val SORT = stringPreferencesKey("file_sort")
    private val FOLDER = stringPreferencesKey("browse_folder")
    private val AUTOSAVE = booleanPreferencesKey("auto_save")
    private val REVIEW = stringPreferencesKey("review_ask")

    val settings: Flow<Settings> = ctx.store.data.map { p ->
        Settings(
            theme = runCatching { ThemeMode.valueOf(p[THEME] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            dynamic = p[DYNAMIC] ?: false,
            look = p[LOOK],
            pageMode = p[PAGEMODE] ?: 0,
            keepAwake = p[AWAKE] ?: true,
            onboarded = p[ONBOARDED] ?: false,
            ocrScript = p[OCR]?.let { runCatching { OcrScript.valueOf(it) }.getOrNull() } ?: OcrScript.forLanguage(java.util.Locale.getDefault().language),
            scanQuality = (p[SCANQ] ?: 1).coerceIn(0, 2),
            scanOnDesktop = p[SCANDESK] ?: false,
            appLock = p[APPLOCK] ?: false,
            fileSort = p[SORT]?.let { runCatching { FileSort.valueOf(it) }.getOrNull() } ?: FileSort.DATE_DESC,
            browseFolder = p[FOLDER],
            autoSave = p[AUTOSAVE] ?: false,
        )
    }

    suspend fun setTheme(m: ThemeMode) = ctx.store.edit { it[THEME] = m.name }
    suspend fun setDynamic(v: Boolean) = ctx.store.edit { it[DYNAMIC] = v }
    suspend fun setPageMode(v: Int) = ctx.store.edit { it[PAGEMODE] = v }
    suspend fun setAwake(v: Boolean) = ctx.store.edit { it[AWAKE] = v }
    suspend fun setOnboarded(v: Boolean) = ctx.store.edit { it[ONBOARDED] = v }
    suspend fun setOcrScript(v: OcrScript) = ctx.store.edit { it[OCR] = v.name }
    suspend fun setScanQuality(v: Int) = ctx.store.edit { it[SCANQ] = v.coerceIn(0, 2) }
    suspend fun setScanOnDesktop(v: Boolean) = ctx.store.edit { it[SCANDESK] = v }
    suspend fun setAppLock(v: Boolean) = ctx.store.edit { it[APPLOCK] = v }
    suspend fun setFileSort(v: FileSort) = ctx.store.edit { it[SORT] = v.name }
    suspend fun setBrowseFolder(uri: String?) = ctx.store.edit { if (uri == null) it.remove(FOLDER) else it[FOLDER] = uri }
    suspend fun setAutoSave(v: Boolean) = ctx.store.edit { it[AUTOSAVE] = v }

    // When to ask for a rating (the rule and the text of its state are in the Rust core, review_ask.rs).
    private fun today() = java.time.LocalDate.now().toEpochDay()
    /** Counts a file that was opened. */
    suspend fun reviewOpened() = ctx.store.edit { it[REVIEW] = documents.core.reviewAskOpened(it[REVIEW] ?: "", today()) }
    /** Whether the card shows today; when it does, that counts as one of its times. */
    suspend fun reviewDue(): Boolean {
        val day = today()
        if (!documents.core.reviewAskDue(ctx.store.data.first()[REVIEW] ?: "", day)) return false
        ctx.store.edit { it[REVIEW] = documents.core.reviewAskShown(it[REVIEW] ?: "", day) }
        return true
    }
    /** 0 rate, 1 not now, 2 don't show again. */
    suspend fun reviewAnswered(answer: Int) = ctx.store.edit { it[REVIEW] = documents.core.reviewAskAnswered(it[REVIEW] ?: "", answer) }

    /** The current settings, once (for non-Compose callers such as AutoSave). */
    suspend fun settingsFirst(): Settings = settings.first()

    val recents: Flow<List<DocEntry>> = ctx.store.data.map { p -> decode(p[RECENTS]) }
    val starred: Flow<Set<String>> = ctx.store.data.map { it[STARRED] ?: emptySet() }
    /** Files the scanner saved, so the Scans tab finds them even after a rename. */
    val scans: Flow<Set<String>> = ctx.store.data.map { it[SCANS] ?: emptySet() }
    suspend fun addScan(uri: String) = ctx.store.edit { p -> p[SCANS] = (p[SCANS] ?: emptySet()) + uri }

    private fun decode(s: String?): List<DocEntry> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { DocEntry(it.getString("u"), it.getString("n"), it.optLong("s"), it.optLong("t")) } }
    }.getOrDefault(emptyList())

    private fun encode(l: List<DocEntry>) = JSONArray().also { a ->
        l.forEach { a.put(JSONObject().put("u", it.uri).put("n", it.name).put("s", it.size).put("t", it.time)) }
    }.toString()

    suspend fun addRecent(e: DocEntry) = ctx.store.edit { p ->
        val l = decode(p[RECENTS]).filter { it.uri != e.uri }
        p[RECENTS] = encode((listOf(e) + l).take(60))
    }

    suspend fun removeRecent(uri: String) = ctx.store.edit { p ->
        p[RECENTS] = encode(decode(p[RECENTS]).filter { it.uri != uri })
    }

    /** Undo of [removeRecent]: the entry goes back to the place it had. */
    suspend fun putRecentAt(e: DocEntry, index: Int) = ctx.store.edit { p ->
        val l = decode(p[RECENTS]).filter { it.uri != e.uri }.toMutableList()
        l.add(index.coerceIn(0, l.size), e)
        p[RECENTS] = encode(l.take(60))
    }

    /** A renamed file keeps its place in Recents and its star. */
    suspend fun renameRecent(old: String, e: DocEntry) = ctx.store.edit { p ->
        p[RECENTS] = encode(decode(p[RECENTS]).filter { it.uri != e.uri || e.uri == old }.map { if (it.uri == old) e else it })
        val s = p[STARRED] ?: emptySet()
        if (old in s && old != e.uri) p[STARRED] = s - old + e.uri
        val t = readTags(p[TAGS])
        t[old]?.let { if (old != e.uri) { t.remove(old); t[e.uri] = it; p[TAGS] = writeTags(t) } }
    }

    /** Tags the user put on files: file uri to its tags (a file can have several). */
    val tags: Flow<Map<String, Set<String>>> = ctx.store.data.map { readTags(it[TAGS]) }

    /** Puts [tag] on every one of [uris] ([on]) or takes it off. Names are trimmed and kept to 30 characters; a blank name does nothing. */
    suspend fun setTag(uris: Collection<String>, tag: String, on: Boolean) = ctx.store.edit { p ->
        val name = tag.trim().take(30)
        if (name.isEmpty()) return@edit
        val t = readTags(p[TAGS])
        for (u in uris) {
            val now = (t[u] ?: emptySet()).let { if (on) it + name else it - name }
            if (now.isEmpty()) t.remove(u) else t[u] = now
        }
        p[TAGS] = writeTags(t)
    }

    private fun readTags(json: String?): MutableMap<String, Set<String>> = runCatching {
        val o = JSONObject(json ?: "{}")
        o.keys().asSequence().associateWithTo(LinkedHashMap()) { k -> o.getJSONArray(k).let { a -> (0 until a.length()).map(a::getString).toSet() } }
    }.getOrDefault(LinkedHashMap())

    private fun writeTags(t: Map<String, Set<String>>): String =
        JSONObject().apply { t.forEach { (u, s) -> put(u, org.json.JSONArray(s.sorted())) } }.toString()

    /** The tools used last, newest first (ids, at most 3). */
    val recentTools: Flow<List<String>> = ctx.store.data.map { p -> (p[RECENT_TOOLS] ?: "").split(',').filter { it.isNotBlank() } }

    suspend fun useTool(id: String) = ctx.store.edit { p ->
        p[RECENT_TOOLS] = (listOf(id) + (p[RECENT_TOOLS] ?: "").split(',').filter { it.isNotBlank() && it != id }).take(3).joinToString(",")
    }

    /** The page where the reader stopped in this file (0 when unknown). */
    suspend fun position(uri: String): Int = runCatching { JSONObject(ctx.store.data.first()[POSITIONS] ?: "{}").optInt(uri, 0) }.getOrDefault(0)

    /** Keeps the page for the last 100 files read; the oldest goes first. */
    suspend fun setPosition(uri: String, page: Int) = ctx.store.edit { p ->
        val o = runCatching { JSONObject(p[POSITIONS] ?: "{}") }.getOrDefault(JSONObject())
        o.remove(uri); val keep = JSONObject()
        val keys = o.keys().asSequence().toList().takeLast(99)
        keys.forEach { keep.put(it, o.optInt(it)) }
        if (page > 0) keep.put(uri, page)
        p[POSITIONS] = keep.toString()
    }

    /** Stars ([on]) or unstars every one of [uris]. */
    suspend fun setStarred(uris: Collection<String>, on: Boolean) = ctx.store.edit { p ->
        val s = p[STARRED] ?: emptySet()
        p[STARRED] = if (on) s + uris else s - uris.toSet()
    }

    suspend fun toggleStar(uri: String) = ctx.store.edit { p ->
        val s = (p[STARRED] ?: emptySet()).toMutableSet()
        if (!s.add(uri)) s.remove(uri)
        p[STARRED] = s
    }
}
