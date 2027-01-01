package `in`.visheshraghuvanshi.voffice

import documents.core.DocData
import documents.core.DocDrawing
import documents.core.SlideDeck
import `in`.visheshraghuvanshi.voffice.office.RustDeck
import `in`.visheshraghuvanshi.voffice.office.RustDoc
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.reflect.KClass
import kotlin.reflect.KType
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.typeOf

/**
 * The Kotlin model is written by hand next to the Rust records that UniFFI generates. When a record gets a field and the
 * Kotlin model does not carry it, the value is lost between the core and the screens without an error (this broke
 * DeckDoc.version and failed 5 UI tests). These tests fill every field of a record, all nested records included, with a
 * different value, send it through the Kotlin model and back, and list each field that did not come back.
 *
 * A field that the model drops on purpose goes in the list of the test, with the reason. Any other field that does not come
 * back fails the test: carry it through the model (RustDeck.kt, RustDoc.kt).
 */
class ModelSyncTest {
    /** Distinct values for every field, so a field that takes another field's value shows too. */
    private class Filler(val overrides: Map<String, () -> Any?>) {
        var n = 0
        fun value(t: KType, name: String = "", depth: Int = 0): Any? {
            overrides[name]?.let { return it() }
            val c = t.classifier as? KClass<*> ?: return null
            n++
            return when (c) {
                Int::class -> n
                Long::class -> n.toLong()
                Float::class -> n + 0.5f
                Double::class -> n + 0.25
                Boolean::class -> n % 2 == 0
                String::class -> "v$n"
                ByteArray::class -> byteArrayOf(n.toByte(), 2, 3)
                UByte::class -> n.toUByte()
                UShort::class -> n.toUShort()
                UInt::class -> n.toUInt()
                ULong::class -> n.toULong()
                List::class -> if (depth > 8) emptyList<Any?>() else listOf(value(t.arguments[0].type!!, name, depth + 1))
                Map::class -> if (depth > 8) emptyMap<Any?, Any?>() else mapOf(value(t.arguments[0].type!!, name, depth + 1) to value(t.arguments[1].type!!, name, depth + 1))
                else -> if (c.java.isEnum) c.java.enumConstants.last() else {
                    // One of several kinds of record: the last of them that has fields.
                    val kind = if (c.isSealed) c.sealedSubclasses.last { k -> k.primaryConstructor?.parameters?.isNotEmpty() == true } else c
                    val ctor = kind.primaryConstructor ?: return null
                    ctor.callBy(ctor.parameters.associateWith { value(it.type, it.name ?: "", depth + 1) })
                }
            }
        }
    }

    /** The paths of the fields that differ between [a] and [b]. */
    private fun diff(a: Any?, b: Any?, path: String, out: MutableList<String>) {
        if (a == b) return
        when {
            a is ByteArray && b is ByteArray -> if (!a.contentEquals(b)) out += path
            a is List<*> && b is List<*> ->
                if (a.size != b.size) out += "$path.size" else a.indices.forEach { diff(a[it], b[it], "$path[]", out) }
            a != null && b != null && a::class == b::class && a::class.isData ->
                a::class.memberProperties.forEach { p -> diff(p.getter.call(a), p.getter.call(b), "$path.${p.name}", out) }
            else -> out += path
        }
    }

    private fun lost(a: Any?, b: Any?): Set<String> = mutableListOf<String>().also { diff(a, b, "", it) }.toSortedSet()

    @Test
    fun everyDeckFieldSurvivesTheKotlinModel() {
        val orig = Filler(
            mapOf(
                // A line's reference is kept as a node attribute: a number reads back as the same number.
                "refId" to { 41L },
            ),
        ).value(typeOf<SlideDeck>()) as SlideDeck
        val back = with(RustDeck) { orig.kotlin().native() }
        assertEquals("Deck fields lost between Rust and Kotlin", KNOWN_DECK, lost(orig, back))
    }

    @Test
    fun everyDocumentFieldSurvivesTheKotlinModel() {
        val orig = Filler(
            mapOf(
                // Paragraph styles are an index into PStyle: a valid one.
                "style" to { 1.toUByte() },
                // Pictures must decode (the model leaves out a picture the platform cannot read), and their size comes from
                // the picture itself.
                "bytes" to { PNG_1x1 }, "ext" to { "png" }, "wPx" to { 1 }, "hPx" to { 1 }, "w" to { 1 }, "h" to { 1 },
                // In range: picture width fraction and crops are fractions, turns are degrees, wrap and text-box shape are small codes.
                "frac" to { 0.5f }, "cropL" to { 0.1f }, "cropT" to { 0.2f }, "cropR" to { 0.3f }, "cropB" to { 0.15f }, "rotation" to { 90 }, "wrap" to { 3 },
                "shape" to { 2 },
                // Bookmarks and comments name a paragraph by its index: the one paragraph of the filled document.
                "para" to { 0.toUInt() },
                // A reply names the comment it answers by its index; the filled document has one comment, which answers none
                // (CommentThreadsTest sends replies through the model).
                "parent" to { null },
                // A stand-in paragraph is left out on purpose when its pictures are kept: the filled one is a real paragraph.
                "standIn" to { false },
                // Drawings and the look of a text box go one way, from the core to the screen: a save takes them from the kept original (the core tests this).
                "drawings" to { emptyList<DocDrawing>() }, "piece" to { null },
            ),
        ).value(typeOf<DocData>()) as DocData
        val back = RustDoc.data(RustDoc.model(orig))
        assertEquals("Document fields lost between Rust and Kotlin", KNOWN_DOC, lost(orig, back))
    }

    companion object {
        /** A 1 x 1 PNG. */
        val PNG_1x1: ByteArray = java.util.Base64.getDecoder()
            .decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==")

        /** Deck fields the Kotlin model does not carry, on purpose. Empty: every field must come back. */
        val KNOWN_DECK: Set<String> = sortedSetOf()

        /** Document fields the Kotlin model does not carry, on purpose. Empty: every field must come back. */
        val KNOWN_DOC: Set<String> = sortedSetOf()
    }
}
