package `in`.visheshraghuvanshi.voffice.office

/**
 * One thing over the cells of a sheet. It goes from a place in the cell ([row], [col]) to a place in the cell ([row2], [col2]):
 * [x], [y], [x2] and [y2] are shares of those cells, so it covers the cells that it has in the file, with each size of the cells.
 */
class SheetOver(
    /** [PICTURE], [CHART] or [SHAPES]. */
    val kind: Int,
    /** The number of a picture in [Sheet.pictures], which has its place. */
    val index: Int,
    val row: Int = 0, val col: Int = 0, val x: Float = 0f, val y: Float = 0f, val row2: Int = 0, val col2: Int = 0, val x2: Float = 0f, val y2: Float = 0f,
    /** Null for a chart of a kind that Voffice does not draw: it stays in the file, and [words] is its title. */
    val chart: SChart? = null,
    /** The shapes of an object; their boxes are shares of its place. None: a box with [words], such as a button. */
    val shapes: List<SShape> = emptyList(),
    val words: String = "",
    /** It does not print. */
    val screenOnly: Boolean = false,
    /** The macro that a press on it starts, after a yes for the file. */
    val press: documents.core.MacroPress? = null,
) {
    companion object { const val PICTURE = 0; const val CHART = 1; const val SHAPES = 2 }
}
