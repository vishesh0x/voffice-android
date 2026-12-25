package `in`.visheshraghuvanshi.voffice.office

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import documents.core.DeckEditHandle

/**
 * Feature flag for the core-edit Slides slice. Default off. While it is on,
 * DeckScreen runs its slide commands in the core ([CoreDeck]), and every
 * other edit on DeckDoc as before (docs/CORE_EDIT_MIGRATION.md). The one
 * history of the deck stays [DeckSnapshotHistory] until all edits run in the
 * core: two histories for one document do not agree. [CoreDeckHistory] can
 * take over then, because it sees only the edits made through its own handle.
 */
object CoreEditFlags {
    var deckHistory: Boolean = false
}

/**
 * One slide-level command, the first group routed through the core edit
 * layer. [Add] adds after [after] with a [SlideLayouts] layout; the core
 * fills placeholders with empty text, where DeckDoc used localised
 * placeholder strings, so a core-added slide shows blank placeholders.
 */
sealed interface DeckSlideCommand {
    data class Add(val after: Int, val layout: Int) : DeckSlideCommand
    data class Duplicate(val index: Int) : DeckSlideCommand
    data class Delete(val index: Int) : DeckSlideCommand
    data class Move(val from: Int, val to: Int) : DeckSlideCommand
}

/** Slide commands on a deck package, run by the core. */
object CoreDeck {
    /**
     * The package of the deck in [deck] (a plain .pptx or .odp, named [name]) after [command], or null when the core
     * refuses the command (the last slide cannot be deleted). Throws when the core cannot read the deck. It takes a
     * while for a large deck, so call it off the main thread.
     */
    fun run(deck: ByteArray, name: String, command: DeckSlideCommand): ByteArray? =
        DeckEditHandle.open(name, deck, null).use { handle ->
            val port = DeckEditHandlePort(handle)
            if (port.apply(command)) port.bytes(name) else null
        }
}

/** Runs [command]; false only for a delete that the core refused (the last slide). */
internal fun DeckEditPort.apply(command: DeckSlideCommand): Boolean = when (command) {
    is DeckSlideCommand.Add -> { goSlide(command.after); addSlide(command.layout); true }
    is DeckSlideCommand.Duplicate -> { goSlide(command.index); duplicateSlide(); true }
    is DeckSlideCommand.Delete -> { goSlide(command.index); deleteSlide() }
    is DeckSlideCommand.Move -> { moveSlide(command.from, command.to); true }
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

    // Slide commands. Add/duplicate/delete act on the core's current slide,
    // so the caller goes to the target slide first.
    fun goSlide(index: Int)
    fun addSlide(layout: Int)
    fun duplicateSlide()
    fun deleteSlide(): Boolean
    fun moveSlide(from: Int, to: Int)
}

class DeckEditHandlePort(private val handle: DeckEditHandle) : DeckEditPort {
    override val version: Long get() = handle.version()
    override val canUndo: Boolean get() = handle.canUndo()
    override val canRedo: Boolean get() = handle.canRedo()
    override fun undo(): Boolean = handle.undo()
    override fun redo(): Boolean = handle.redo()
    override fun pause() = handle.pause()
    override fun bytes(name: String): ByteArray = handle.save(name).bytes
    override fun goSlide(index: Int) = handle.goSlide(index)
    override fun addSlide(layout: Int) = handle.addSlide(layout)
    override fun duplicateSlide() = handle.duplicateSlide()
    override fun deleteSlide(): Boolean = handle.deleteSlide()
    override fun moveSlide(from: Int, to: Int) = handle.moveSlide(from, to)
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
 * Call [close] when the document closes: the handle holds the whole deck.
 */
class CoreDeckHistory(
    private val port: DeckEditPort,
    private val name: String,
    /** The core handle edits run on; null only in tests with a fake port. */
    val handle: DeckEditHandle? = null,
    private val restore: (ByteArray) -> Unit,
) : EditorHistory, AutoCloseable {
    override fun close() { handle?.close() }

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

    /**
     * Runs one slide command on the core copy, then syncs the rendering
     * DeckDoc. False only for a delete the core refused (the last slide);
     * then nothing is synced.
     */
    fun slide(command: DeckSlideCommand): Boolean {
        record(typing = false)
        val done = port.apply(command)
        if (done) sync() else publish()
        return done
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
