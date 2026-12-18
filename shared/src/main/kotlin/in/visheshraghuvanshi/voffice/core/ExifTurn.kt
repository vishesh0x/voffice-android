package `in`.visheshraghuvanshi.voffice.core

/**
 * What a picture's EXIF orientation (1 to 8) asks for, as a turn clockwise in degrees and then a mirror left to right.
 * The mirrored values (2, 4, 5, 7) come from some front cameras and editors; they were shown unmirrored (and 5 and 7 unturned).
 * Unknown values are treated as 1 (no change).
 */
data class ExifTurn(val degrees: Int, val mirror: Boolean) {
    companion object {
        fun of(orientation: Int): ExifTurn = when (orientation) {
            2 -> ExifTurn(0, true)     // flip left to right
            3 -> ExifTurn(180, false)
            4 -> ExifTurn(180, true)   // flip top to bottom
            5 -> ExifTurn(90, true)    // transpose
            6 -> ExifTurn(90, false)
            7 -> ExifTurn(270, true)   // transverse
            8 -> ExifTurn(270, false)
            else -> ExifTurn(0, false)
        }
    }
}
