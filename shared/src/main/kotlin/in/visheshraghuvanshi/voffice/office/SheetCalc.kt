package `in`.visheshraghuvanshi.voffice.office

import documents.core.BookEngine
import documents.core.CellEntry

/**
 * The link between the editable [Sheet]s and the Rust workbook engine (rust/core/src/book.rs) that calculates them. Each workbook
 * (or a sheet that belongs to none) has one native [BookEngine]. Typed cells are sent to it as they change; edits that replace many
 * cells (undo, structural edits, renames) send the whole sheet again. The engine is built lazily, on the first formula value asked
 * for, so a sheet without formulas never copies its cells into native memory.
 *
 * This is state and FFI-seam glue (engine lifetime, change tracking, locking); the calculation itself and the
 * packed-value decoding are Rust.
 */
internal object SheetCalc {
    /** Serialises every call into the native engines and the bookkeeping below. */
    val lock = Any()

    /** Above this many single-cell changes the whole sheet is sent instead (one bulk call is cheaper). */
    private const val MAX_PENDING = 20_000

    /** What a sheet changed since the engine last saw it. Written from the UI thread, read under [lock]. */
    class Changes {
        private val pending = LinkedHashMap<Long, String>()
        private var full = true
        /** The engine that last received this sheet. */
        internal var syncedTo: Native? = null
        @Synchronized fun edited(k: Long, v: String) { if (full) return; pending[k] = v; if (pending.size > MAX_PENDING) all() }
        @Synchronized fun all() { full = true; pending.clear() }
        @Synchronized internal fun clean(to: Native) { full = false; pending.clear(); syncedTo = to }
        /** The changes to send: null when the whole sheet must go (or went to another engine); clears them. */
        @Synchronized internal fun take(to: Native): List<CellEntry>? {
            if (full || syncedTo !== to) return null
            val out = pending.map { (k, v) -> CellEntry((k shr 20).toUInt(), (k and 0xFFFFF).toUInt(), v) }
            pending.clear()
            return out
        }
    }

    internal class Native(standalone: Boolean) {
        val engine = BookEngine(standalone)
        var order: List<Sheet> = emptyList()
        var names: List<String> = emptyList()
        /** The workbook names last sent to the engine (null = none sent yet). */
        var sentNames: Map<String, String>? = null
        /** The functions of macros that the engine has. */
        var functions: documents.core.MacroFunctions? = null
        /** The rules of each sheet as the engine has them (see [rulesText]). */
        val sentRules = java.util.WeakHashMap<Sheet, Any>()
    }

    private val books = java.util.WeakHashMap<Workbook, Native>()
    private val alone = java.util.WeakHashMap<Sheet, Native>()

    /** Sends every pending change of [s]'s workbook to its engine; returns the engine and [s]'s index there. Call under [lock]. */
    private fun sync(s: Sheet): Pair<Native, Int> {
        val wb = s.book?.takeIf { b -> b.sheets.any { it === s } }
        val list: List<Sheet> = wb?.sheets?.toList() ?: listOf(s)
        val n = if (wb != null) books.getOrPut(wb) { Native(false) } else alone.getOrPut(s) { Native(true) }
        val names = list.map { it.name }
        if (n.order.size != list.size || n.order.indices.any { n.order[it] !== list[it] }) {
            n.engine.reset(names); n.order = list; n.names = names
            list.forEach { it.calc.all() }
        } else if (names != n.names) { n.engine.rename(names); n.names = names }
        // Workbook names (named ranges, constants, LAMBDAs) for formula evaluation; resent whenever they change.
        val wbNames: Map<String, String> = wb?.names?.toMap() ?: emptyMap()
        if (wbNames != n.sentNames) {
            n.engine.setNames(wbNames.keys.toList(), wbNames.values.toList())
            n.sentNames = wbNames
        }
        if (wb != null && wb.functions !== n.functions) { n.engine.useFunctions(wb.functions); n.functions = wb.functions }
        list.forEachIndexed { i, sh ->
            val changes = sh.calc.take(n)
            when {
                changes == null -> { putCells(n.engine, i, sh); sh.calc.clean(n); n.sentRules[sh] = sh.rulesText() }
                changes.isNotEmpty() -> n.engine.setCells(i.toUInt(), changes)
            }
        }
        return n to list.indexOfFirst { it === s }
    }

    /** Sends the cells of [sh] (formats are not needed to calculate). */
    private fun putCells(e: BookEngine, i: Int, sh: Sheet) {
        documents.core.SheetEngine().use { one ->
            one.load(sh.cells.map { (k, v) -> CellEntry((k shr 20).toUInt(), (k and 0xFFFFF).toUInt(), v) })
            one.setName(sh.name)
            // Excel Tables, array formulas, links and the calculation settings of the file; formulas in rules follow the cells.
            RustCore.startFrom(one, sh)
            RustCore.putRules(one, sh)
            if (sh.savedValues.isNotEmpty()) one.setSavedValues(sh.savedValues.values.toList())
            e.putSheet(i.toUInt(), one)
        }
    }

    /** The values of every formula cell of [s], by cell key. */
    fun values(s: Sheet): Map<Long, Any> = synchronized(lock) {
        val (n, i) = sync(s)
        decode(n.engine.formulaValues(i.toUInt()))
    }

    /** Whether the validations of [s] take [text] in (r, c). */
    fun takesEntry(s: Sheet, r: Int, c: Int, text: String): Boolean = synchronized(lock) {
        val (n, i) = sync(s)
        if (s.rulesText() != n.sentRules[s]) { putCells(n.engine, i, s); n.sentRules[s] = s.rulesText() }
        n.engine.takesEntry(i.toUInt(), r.toUInt(), c.toUInt(), text)
    }

    /** What the conditional formats of [s] give the cells of rows [r1] to [r2], by cell key. */
    fun condLooks(s: Sheet, r1: Int, r2: Int): Map<Long, documents.core.CondLookRec> = synchronized(lock) {
        val (n, i) = sync(s)
        if (s.rulesText() != n.sentRules[s]) { putCells(n.engine, i, s); n.sentRules[s] = s.rulesText() }
        n.engine.condLooks(i.toUInt(), r1.toUInt(), 0u, r2.toUInt(), UInt.MAX_VALUE).associateBy { cellKey(it.row.toInt(), it.col.toInt()) }
    }

    /** What is over the cells of [s] (see [Sheet.overCells]). */
    fun overCells(s: Sheet): List<SheetOver> = synchronized(lock) {
        val (n, i) = sync(s)
        n.engine.overCells(i.toUInt(), s.charts.map { RustCore.chartInfo(it) }, s.pictures.size.toUInt()).map { RustCore.over(it) }
    }

    /**
     * Runs a structural [op] (insert or delete a row or column, sort) on [s] in the engine and copies the result back: cells, formats,
     * merges, charts, filters, rules and widths all move there by the same rules.
     */
    fun edit(s: Sheet, op: (BookEngine, UInt) -> Unit) {
        synchronized(lock) {
            val (n, i) = sync(s)
            val wb = s.book?.takeIf { b -> b.sheets.any { it === s } }
            val others = n.order.filter { it !== s }
            others.forEach { if (it.rulesText() != n.sentRules[it]) { putCells(n.engine, n.order.indexOf(it), it); n.sentRules[it] = it.rulesText() } }
            RustCore.engineFor(s).use { n.engine.putSheet(i.toUInt(), it) }
            val names = n.engine.sheet(i.toUInt()).use { e -> e.names().associate { it.name to it.formula } }
            val before = s.layout()
            op(n.engine, i.toUInt())
            val after = n.engine.sheet(i.toUInt()).use { e -> RustCore.copyInto(e, s); e.names().associate { it.name to it.formula } }
            s.calc.clean(n)
            if (wb != null) follow(wb, n, s, before, names, after)
        }
        s.changedAll()
    }

    /** Rules and the rest of the file whose formulas can point to another sheet: sent again when they changed. */
    private fun Sheet.rulesText(): Any = Triple(base, cond.toList(), validations.toList())

    /** The other sheets and the names after a change of [s]: their formulas keep pointing to the same cells. */
    private fun follow(wb: Workbook, n: Native, s: Sheet, before: SheetLayout, names: Map<String, String>, after: Map<String, String>) {
        val layouts = arrayListOf(Triple(s, before, s.layout()))
        val cells = ArrayList<Pair<Sheet, List<Triple<Long, String, String>>>>()
        n.order.forEachIndexed { j, sh ->
            if (sh === s) return@forEachIndexed
            val linked = sh.cells.any { (_, v) -> v.startsWith("=") && '!' in v }
            if (!linked && sh.base == null && sh.cond.isEmpty() && sh.validations.isEmpty()) return@forEachIndexed
            n.engine.sheet(j.toUInt()).use { e ->
                if (linked) {
                    val moved = e.entries().mapNotNull { c ->
                        val k = cellKey(c.row.toInt(), c.col.toInt()); val old = sh.cells[k]
                        if (old != null && old != c.raw && '!' in old && old.startsWith("=")) Triple(k, old, c.raw) else null
                    }
                    if (moved.isNotEmpty()) { moved.forEach { (k, _, new) -> sh.cells[k] = new }; cells += sh to moved }
                }
                val old = sh.layout()
                val cond = RustCore.condOf(e); val validations = RustCore.validationsOf(e)
                val new = SheetLayout(old.charts, old.pictures, old.colWidths, old.bands, old.freezeRows, old.freezeCols,
                    if (cond != old.cond) cond else old.cond, if (validations != old.validations) validations else old.validations, old.base?.let { e.base() })
                sh.relayout(old, new)
                layouts += Triple(sh, old, new)
                n.sentRules[sh] = sh.rulesText()
            }
        }
        val moved = names.mapNotNull { (k, a) -> after[k]?.takeIf { it != a }?.let { b -> wb.names[k]?.let { Triple(k, it, b) } } }
        moved.forEach { (k, _, b) -> wb.names[k] = b }
        n.sentNames = wb.names.toMap()
        wb.step = StructureStep(wb.step, layouts, cells, moved)
    }

    /** Reads [buf] from BookEngine.formula_values (decoded by the Rust core): the values by cell key. */
    private fun decode(buf: ByteArray): Map<Long, Any> {
        val out = HashMap<Long, Any>()
        for (v in documents.core.decodeFormulaValues(buf)) {
            out[(v.row.toLong() shl 20) or v.col.toLong()] = when (v.kind) {
                0 -> v.num
                1 -> v.text
                2 -> v.flag
                else -> SheetErr(v.text)
            }
        }
        return out
    }
}
