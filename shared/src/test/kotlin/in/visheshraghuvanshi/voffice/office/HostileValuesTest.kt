package `in`.visheshraghuvanshi.voffice.office

import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.random.Random
import kotlin.reflect.KClass
import kotlin.reflect.KFunction
import kotlin.reflect.KType
import kotlin.reflect.full.primaryConstructor
import kotlin.reflect.jvm.kotlinFunction

/**
 * Each function of the core that the app calls (found in its source) gets values that a damaged file can hold: no number, infinity, the smallest and the
 * largest whole numbers, lists of other lengths, odd text. An answer may be anything, and a refusal is fine; a panic is not, because
 * it stops the app when a screen draws, and neither is a call that takes seconds.
 */
class HostileValuesTest {
    private val ints = intArrayOf(0, 1, -1, 2, 3, 5, 7, 100, 255, 1_048_576, Int.MAX_VALUE, Int.MIN_VALUE, Int.MAX_VALUE - 1)
    private val floats = floatArrayOf(0f, 1f, -1f, 0.5f, 0.001f, 12f, 1e9f, -1e9f, 1e38f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MIN_VALUE)
    private val doubles = doubleArrayOf(0.0, 1.0, -1.0, 0.5, 45351.25, 1e15, -1e15, 1e308, -1e308, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e-320)
    private val texts = listOf("", " ", "a", "A1", "A1:XFD1048576", "\$A\$1", "Sheet1!B2", "=1/0", "=SUM(A1:B2)", "=", "((((", "\"", "'", "%", "0.00%", "#,##0.00;[Red]-#,##0.00", "yyyy-mm-dd hh:mm:ss", "[h]:mm", "# ?/?",
        "General", "\\", "{PAGE}", "«Name»", "1.", "-", "1e999", "00000000000000000000000000000001", "é\u0301", "😀👨‍👩‍👧", "\u0000", "\uD800", "مرحبا", "a\nb\r\nc\td", "rect", "star5", "title", "tbl", "xlsx", "docx", "Title 1", "x".repeat(600),
        "<p>a<table><tr><td rowspan=99999 colspan=99999>b", "**a** [b](c) `d`", "1,2;3\t4", "\\frac{a}{b}", "x^2_1")

    private fun make(t: KType, r: Random, deep: Int = 0): Any? {
        if (t.isMarkedNullable && r.nextInt(3) == 0) return null
        val c = t.classifier as KClass<*>
        // An object of the library, such as what a document keeps of its file: only the core makes one.
        if (t.isMarkedNullable && documents.core.Disposable::class.java.isAssignableFrom(c.java) && c.primaryConstructor == null && !c.isSealed) return null
        return when (c) {
            Boolean::class -> r.nextBoolean()
            Int::class -> ints.random(r); Long::class -> if (r.nextBoolean()) ints.random(r).toLong() else Long.MAX_VALUE
            Short::class -> ints.random(r).toShort(); Byte::class -> ints.random(r).toByte()
            UInt::class -> ints.random(r).toUInt(); ULong::class -> ints.random(r).toULong(); UShort::class -> ints.random(r).toUShort(); UByte::class -> r.nextInt(if (r.nextBoolean()) 6 else 256).toUByte()
            Float::class -> floats.random(r); Double::class -> doubles.random(r)
            String::class -> texts.random(r)
            ByteArray::class -> if (r.nextBoolean()) ByteArray(r.nextInt(40)) { r.nextInt().toByte() } else texts.random(r).toByteArray()
            List::class -> List(if (deep > 3) 0 else r.nextInt(5)) { make(t.arguments[0].type!!, r, deep + 1) }
            Map::class -> (0 until r.nextInt(3)).associate { make(t.arguments[0].type!!, r, deep + 1) to make(t.arguments[1].type!!, r, deep + 1) }
            else -> when {
                c.java.isEnum -> c.java.enumConstants.random(r)
                c.isSealed -> c.sealedSubclasses.random(r).let { it.objectInstance ?: it.primaryConstructor!!.let { k -> k.call(*k.parameters.map { p -> make(p.type, r, deep + 1) }.toTypedArray()) } }
                else -> c.primaryConstructor!!.let { k -> k.call(*k.parameters.map { p -> make(p.type, r, deep + 1) }.toTypedArray()) }
            }
        }
    }

    /** Not called: functions that read or write files by a path, and the ones that take an object of the library. */
    private fun fits(f: KFunction<*>): Boolean = listOf("write", "file", "pdf", "zip", "scan", "open", "uniffi").none { f.name.startsWith(it) } &&
        f.parameters.none { p -> p.name.orEmpty().lowercase().let { it.contains("path") || it == "input" || it == "output" } } && f.name.first().isLowerCase() &&
        runCatching { val r = Random(1); repeat(5) { f.parameters.forEach { make(it.type, r) } } }.isSuccess

    @Test fun noFunctionOfTheCorePanics() {
        val used = listOf("src/main", "../app/src/main").flatMap { d -> java.io.File(d).walk().filter { it.extension == "kt" }.toList() }
            .flatMapTo(HashSet()) { f -> Regex("documents\\.core\\.([a-z]\\w*)").findAll(f.readText()).map { it.groupValues[1] }.toList() }
        val all = Class.forName("documents.core.Documents_ffiKt").declaredMethods.filter { java.lang.reflect.Modifier.isPublic(it.modifiers) }.mapNotNull { runCatching { it.kotlinFunction }.getOrNull() }
            .distinctBy { it.toString() }.filter { it.name in used && fits(it) }.sortedBy { it.name }
        assertTrue("only ${all.size} functions", all.size > 100)
        val rounds = Integer.getInteger("hostile.rounds", 100)
        val last = java.io.File("build/hostile-last.txt").apply { parentFile.mkdirs() }
        val bad = LinkedHashMap<String, String>()
        val pool = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        for (f in all) for (k in 0 until rounds) {
            val r = Random(f.name.hashCode() * 31L + k)
            // How many answers the app asks for is its own number, not one of a file.
            val args = f.parameters.map { if (it.name == "n" || it.name == "count") r.nextInt(0, 50).let { v -> if (it.type.classifier == UInt::class) v.toUInt() else v } else make(it.type, r) }
            last.writeText(f.name + "\n" + args.joinToString("\n") { it.toString().take(2000) })   // what stopped the whole run, when one does
            val call = pool.submit(java.util.concurrent.Callable { f.call(*args.toTypedArray()) })
            val fault = try { call.get(10, TimeUnit.SECONDS); null } catch (e: TimeoutException) { "takes more than 10 s" } catch (e: ExecutionException) {
                val x = (e.cause as? InvocationTargetException)?.targetException ?: e.cause
                if (x is documents.core.InternalException) "panic: ${x.message}" else null
            } ?: continue
            bad[f.name] = "$fault\n      " + args.joinToString { it.toString().take(300) }
            break
        }
        assertTrue("${bad.size} of ${all.size}:\n" + bad.entries.joinToString("\n") { "  ${it.key}: ${it.value}" }, bad.isEmpty())
    }
}
