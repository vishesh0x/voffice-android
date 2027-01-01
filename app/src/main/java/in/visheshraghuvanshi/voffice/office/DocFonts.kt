package `in`.visheshraghuvanshi.voffice.office

import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontStyle
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.text.font.FontFamily
import java.nio.ByteBuffer

/**
 * The fonts that open documents carry inside them (see [EmbeddedFont]), by family name. A document that names a font it
 * carries shows in that font; a font it names but does not carry falls back to the phone's sans, serif or mono font
 * ([DocLooks.family]), and so does each character that the carried font has no glyph for.
 */
object DocFonts {
    private val faces = mutableStateMapOf<String, Typeface>()
    private val built = HashMap<String, Int>()

    private fun key(name: String) = name.trim().lowercase()

    /** Makes the fonts of a document ready to draw. Cheap when the same fonts were made ready before. */
    fun use(fonts: List<EmbeddedFont>) {
        if (fonts.isEmpty()) return
        for ((family, styles) in fonts.groupBy { key(it.family) }) {
            val sig = styles.fold(17) { h, f -> h * 31 + f.data.contentHashCode() + (if (f.bold) 2 else 0) + (if (f.italic) 1 else 0) }
            synchronized(built) { if (built[family] == sig) return@synchronized null else sig }?.let { s ->
                build(styles)?.let { faces[family] = it }
                synchronized(built) { built[family] = s }
            }
        }
    }

    private fun build(styles: List<EmbeddedFont>): Typeface? = runCatching {
        val fam = android.graphics.fonts.FontFamily.Builder(font(styles.first()))
        // A family takes one font per style; the first one of a style wins.
        val seen = hashSetOf(styles.first().bold to styles.first().italic)
        for (f in styles.drop(1)) if (seen.add(f.bold to f.italic)) fam.addFont(font(f))
        val fallback = when (DocLooks.family(styles.first().family)) { 1 -> "serif"; 2 -> "monospace"; else -> "sans-serif" }
        Typeface.CustomFallbackBuilder(fam.build()).setSystemFallback(fallback).build()
    }.getOrNull()

    private fun font(f: EmbeddedFont): Font {
        val buf = ByteBuffer.allocateDirect(f.data.size).put(f.data).also { it.flip() }
        return Font.Builder(buf)
            .setWeight(if (f.bold) FontStyle.FONT_WEIGHT_BOLD else FontStyle.FONT_WEIGHT_NORMAL)
            .setSlant(if (f.italic) FontStyle.FONT_SLANT_ITALIC else FontStyle.FONT_SLANT_UPRIGHT)
            .build()
    }

    /** The carried font for [name] in the given style, or null when no open document carries it. */
    fun typeface(name: String?, bold: Boolean, italic: Boolean): Typeface? {
        val tf = name?.let { faces[key(it)] } ?: return null
        return Typeface.create(tf, if (bold) 700 else 400, italic)
    }

    /** Whether an open document carries the font [name]. */
    fun has(name: String): Boolean = key(name) in faces

    /** The carried font for [name] as a Compose family, or null when no open document carries it. */
    fun family(name: String?): FontFamily? = name?.let { faces[key(it)] }?.let { FontFamily(it) }

    /** Forgets all fonts (for tests). */
    fun clear() { faces.clear(); synchronized(built) { built.clear() } }
}
