package `in`.visheshraghuvanshi.voffice.office

/**
 * Undo/redo seam for an editor, so the screen does not know where history lives.
 *
 * Today each editor keeps its own Kotlin history (DocHistory snapshots, sheet
 * SheetSnap stacks, deck package snapshots). The Rust core now has an edit
 * layer (WordEdit/SheetEdit/DeckEdit/PdfEdit) with its own undo; when it is
 * exposed over UniFFI, an editor swaps its implementation of this interface
 * for a core-backed one and the screen code does not change.
 * See docs/CORE_EDIT_MIGRATION.md.
 */
interface EditorHistory {
    val canUndo: Boolean
    val canRedo: Boolean

    /** Records the state before an edit. Typing edits group: a typing edit
     *  shortly after the previous one does not add a new step. */
    fun record(typing: Boolean = false)

    /** Steps back; true when a step was taken. */
    fun undo(): Boolean

    /** Steps forward; true when a step was taken. */
    fun redo(): Boolean
}

/**
 * Deck history as snapshots: the state before each change, up to [maxSteps]
 * steps or [maxBytes] in total. DeckScreen keeps moments of the core
 * (DeckDoc.keep), which share the parts of the file that did not change; a
 * written package works too.
 *
 * [snapshot] keeps the current deck (sharing parts with [last]);
 * [restore] makes a snapshot the current deck. The clock is injected so
 * grouping is testable.
 */
class DeckSnapshotHistory<T : Any>(
    private val snapshot: () -> T?,
    private val restore: (T) -> Unit,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val maxSteps: Int = 30,
    private val maxBytes: Long = 64L shl 20,
    private val groupMs: Long = 1500,
) : EditorHistory {
    private val undos = ArrayDeque<T>()
    private val redos = ArrayDeque<T>()
    private var lastTyped: Long? = null

    override val canUndo: Boolean get() = undos.isNotEmpty()
    override val canRedo: Boolean get() = redos.isNotEmpty()
    val undoDepth: Int get() = undos.size
    val redoDepth: Int get() = redos.size

    /** The newest snapshot, which the next one can share parts with. */
    fun last(): T? = undos.lastOrNull() ?: redos.lastOrNull()

    private fun push(stack: ArrayDeque<T>, b: T) {
        stack.addLast(b)
        while (stack.size > 1 && (stack.size > maxSteps || stack.sumOf { (it as? ByteArray)?.size?.toLong() ?: 0L } > maxBytes)) {
            stack.removeFirst()
        }
    }

    override fun record(typing: Boolean) {
        val now = nowMs()
        if (!typing || lastTyped == null || now - lastTyped!! > groupMs) {
            snapshot()?.let { push(undos, it) }
            redos.clear()
        }
        lastTyped = if (typing) now else null
    }

    /** Records the state before an edit, which the caller has already. */
    fun record(before: T) {
        push(undos, before)
        redos.clear()
        lastTyped = null
    }

    override fun undo(): Boolean {
        val prev = undos.removeLastOrNull() ?: return false
        snapshot()?.let { push(redos, it) }
        restore(prev)
        lastTyped = null
        return true
    }

    override fun redo(): Boolean {
        val next = redos.removeLastOrNull() ?: return false
        snapshot()?.let { push(undos, it) }
        restore(next)
        lastTyped = null
        return true
    }
}
