package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import documents.core.DeckEditHandle

/**
 * Feature flag for the core-edit Slides slice. Default off: DeckScreen keeps
 * [DeckSnapshotHistory] until edits are routed through [DeckEditHandle] command
 * by command (docs/CORE_EDIT_MIGRATION.md). Turning this on alone does NOT
 * move history: a [CoreDeckHistory] only sees edits made through its own
 * handle, so DeckScreen must route an edit through [CoreDeckHistory.edit]
 * for that edit to be undoable here. Edits made directly on DeckDoc while a
 * CoreDeckHistory exists would desync the two copies and must not happen.
 */
object CoreEditFlags {
    var deckHistory: Boolean = false
}

/** The slice of [DeckEditHandle] that history needs, so tests can fake it. */
interface DeckEditPort {
    val version: Long
    val canUndo: Boolean
    val canRedo: Boolean
    fun undo(): Boolean
    fun redo(): Boolean

    /** The next edit does not join the undo step before it. */
    fun pause()

    /** Current package bytes, for reopening the rendering DeckDoc. */
    fun bytes(name: String): ByteArray
}

class DeckEditHandlePort(private val handle: DeckEditHandle) : DeckEditPort {
    override val version: Long get() = handle.version()
    override val canUndo: Boolean get() = handle.canUndo()
    override val canRedo: Boolean get() = handle.canRedo()
    override fun undo(): Boolean = handle.undo()
    override fun redo(): Boolean = handle.redo()
    override fun pause() = handle.pause()
    override fun bytes(name: String): ByteArray = handle.save(name).bytes
}

/**
 * Deck history backed by the core DeckEdit undo, replacing whole-package
 * snapshots. The core handle owns the edited copy; DeckDoc/DeckHandle stays
 * the rendering model, so after every core edit, undo and redo this hands
 * the current package bytes to [restore], which reopens the DeckDoc.
 *
 * Semantics differ from [DeckSnapshotHistory] in one way: [record] cannot
 * capture an edit made elsewhere. Core edit operations create their own
 * undo steps, so [record] only breaks typing grouping for a non-typing
 * edit (core `pause`); the edit itself must go through [edit] (or directly
 * through the handle, followed by [sync]).
 *
 * canUndo/canRedo/version are Compose snapshot state, republished after
 * every mutation, as DeckDoc.version must be (see CORE_EDIT_MIGRATION.md).
 */
class CoreDeckHistory(
    private val port: DeckEditPort,
    private val name: String,
    /** The core handle edits run on; null only in tests with a fake port. */
    val handle: DeckEditHandle? = null,
    private val restore: (ByteArray) -> Unit,
) : EditorHistory {
    constructor(
        handle: DeckEditHandle,
        name: String,
        restore: (ByteArray) -> Unit,
    ) : this(DeckEditHandlePort(handle), name, handle, restore)

    private var canUndoState by mutableStateOf(port.canUndo)
    private var canRedoState by mutableStateOf(port.canRedo)
    private var versionState by mutableIntStateOf(port.version.toInt())

    override val canUndo: Boolean get() = canUndoState
    override val canRedo: Boolean get() = canRedoState

    /** Core revision, observable; changes after edit, undo and redo. */
    val version: Int get() = versionState

    private fun publish() {
        canUndoState = port.canUndo
        canRedoState = port.canRedo
        versionState = port.version.toInt()
    }

    /** Reopens the rendering DeckDoc from the core copy and republishes state. */
    fun sync() {
        restore(port.bytes(name))
        publish()
    }

    override fun record(typing: Boolean) {
        if (!typing) port.pause()
    }

    /**
     * Runs one edit command group on the core handle, then syncs the
     * rendering DeckDoc. This is the only safe way to edit while this
     * history is active.
     */
    fun <T> edit(typing: Boolean = false, block: (DeckEditHandle) -> T): T {
        val h = requireNotNull(handle) { "CoreDeckHistory.edit needs a DeckEditHandle" }
        record(typing)
        val r = block(h)
        sync()
        return r
    }

    override fun undo(): Boolean {
        if (!port.undo()) {
            publish()
            return false
        }
        sync()
        return true
    }

    override fun redo(): Boolean {
        if (!port.redo()) {
            publish()
            return false
        }
        sync()
        return true
    }
}
