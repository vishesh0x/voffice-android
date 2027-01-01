package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.quietly
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.core.graphics.createBitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import `in`.visheshraghuvanshi.voffice.core.OcrLine
import `in`.visheshraghuvanshi.voffice.core.OcrScript
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Text recognition: Google ML Kit Text Recognition v2 with the bundled models (Latin, Devanagari, Chinese, Japanese, Korean). The
 * models are in the APK, so recognition runs on the device with no download and no Google Play services. Every non-Latin model
 * also reads Latin text.
 */
const val OCR_AVAILABLE = true

/** A recognized line and the block (paragraph) it belongs to, counted from 0 on each picture. */
private data class BlockLine(val block: Int, val line: OcrLine)

private object Recognizers {
    private val clients = HashMap<OcrScript, TextRecognizer>()
    private var running = 0

    /** Takes the recognizer for [script] and counts the run, so that [release] does not close it while it runs. */
    @Synchronized
    fun acquire(script: OcrScript): TextRecognizer {
        running++
        return clients.getOrPut(script) {
            when (script) {
                OcrScript.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                OcrScript.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                OcrScript.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                OcrScript.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
            }
        }
    }

    @Synchronized
    fun done() { running-- }

    /** Closes the recognizers (each holds its model in memory) when none runs. The next run opens them again. */
    @Synchronized
    fun release() {
        if (running > 0) return
        clients.values.forEach { quietly { it.close() } }
        clients.clear()
    }
}

/** Frees the memory of the text recognition models. Called when the app goes to the background. */
fun releaseOcr() = Recognizers.release()

/**
 * The bitmap as an opaque ARGB_8888 picture at a size that ML Kit reads well and fast: transparent parts become white (else they
 * read as black), and the long side is at most 4096 pixels. Small pictures are enlarged to 1280, so that small text has enough
 * pixels (ML Kit needs about 16 pixels for each character). Returns the picture and the factor from [bmp] pixels to its pixels.
 */
private fun prepare(bmp: Bitmap): Pair<Bitmap, Float> {
    val long = max(bmp.width, bmp.height).toFloat()
    val s = when { long > 4096f -> 4096f / long; long < 1280f -> 1280f / long; else -> 1f }
    val w = (bmp.width * s).roundToInt().coerceAtLeast(1)
    val h = (bmp.height * s).roundToInt().coerceAtLeast(1)
    // A software canvas cannot draw a hardware bitmap (as ImageDecoder may return).
    val src = if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    try {
        val b = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            drawColor(Color.WHITE)
            drawBitmap(src, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return b to s
    } finally { if (src !== bmp) src.recycle() }
}

/** Runs the listeners on the thread that completes the task, so that a busy main thread does not delay the result. */
private val direct = Executor { it.run() }

/**
 * Lines with boxes in [bmp] pixels, in reading order: empty when there is no text, null when recognition failed. A failure never
 * throws, so that a scan still saves without its text layer.
 */
private suspend fun recognize(bmp: Bitmap, script: OcrScript): List<BlockLine>? = withContext(Dispatchers.Default) {
    val (pic, s) = runCatching { prepare(bmp) }.getOrElse { android.util.Log.w("Ocr", "picture not ready", it); return@withContext null }
    try {
        // ML Kit reads upright text only. A photo taken sideways or upside down gives little text with low confidence, so then
        // the other three turns are tried and the one that reads best is kept.
        var best = read(pic, script, 0) ?: return@withContext null
        if (weak(best)) for (deg in intArrayOf(90, 270, 180)) {
            val t = read(pic, script, deg) ?: continue
            if (score(t) > score(best) * 1.5f) best = t
            if (!weak(best)) break
        }
        best.text.textBlocks.flatMapIndexed { i, block ->
            block.lines.mapNotNull { l ->
                val r = l.boundingBox ?: return@mapNotNull null
                val b = unturn(r, best.degrees, pic.width, pic.height)
                BlockLine(i, OcrLine(l.text, (b.left / s).toInt(), (b.top / s).toInt(), (b.right / s).roundToInt(), (b.bottom / s).roundToInt()))
            }
        }
    } finally { pic.recycle() }
}

private class Reading(val text: Text, val degrees: Int)

/** Characters read, each counted by the confidence of its line. */
private fun score(r: Reading): Float = r.text.textBlocks.sumOf { b -> b.lines.sumOf { l -> (l.text.count { !it.isWhitespace() } * l.confidence.coerceIn(0f, 1f)).toDouble() } }.toFloat()

/** Little text or text read with low confidence: the picture may be turned. */
internal fun weakReading(chars: Int, meanConfidence: Float) = chars < 12 || meanConfidence < 0.55f

private fun weak(r: Reading): Boolean {
    val lines = r.text.textBlocks.flatMap { it.lines }
    val chars = lines.sumOf { l -> l.text.count { !it.isWhitespace() } }
    val mean = if (chars == 0) 0f else score(r) / chars
    return weakReading(chars, mean)
}

/**
 * A box from a picture read turned by [degrees] (clockwise) back in the picture's own pixels ([w] x [h] unturned).
 */
internal fun unturn(r: Rect, degrees: Int, w: Int, h: Int): Rect = when (degrees) {
    90 -> Rect(r.top, h - r.right, r.bottom, h - r.left)
    180 -> Rect(w - r.right, h - r.bottom, w - r.left, h - r.top)
    270 -> Rect(w - r.bottom, r.left, w - r.top, r.right)
    else -> r
}

/** One ML Kit pass over [pic] turned by [degrees]; null when recognition failed. Never throws. */
private suspend fun read(pic: Bitmap, script: OcrScript, degrees: Int): Reading? = suspendCancellableCoroutine { c ->
    try {
        Recognizers.acquire(script).process(InputImage.fromBitmap(pic, degrees)).addOnCompleteListener(direct) { t ->
            Recognizers.done()
            if (!t.isSuccessful) android.util.Log.w("Ocr", "text recognition failed", t.exception)
            if (c.isActive) c.resume(if (t.isSuccessful) Reading(t.result, degrees) else null)
        }
    } catch (e: Throwable) {
        // Also when the recognizer throws before its task starts, for example when ML Kit is not ready.
        Recognizers.done()
        android.util.Log.w("Ocr", "text recognition failed", e)
        if (c.isActive) c.resume(null)
    }
}

/** Plain text: the lines of a block on separate lines, a blank line between blocks. */
private fun plain(lines: List<BlockLine>): String = buildString {
    lines.forEachIndexed { i, l ->
        if (i > 0) append(if (l.block != lines[i - 1].block) "\n\n" else "\n")
        append(l.line.text)
    }
}

/** The text on [bmp]; empty when there is none or recognition failed. */
internal suspend fun ocr(bmp: Bitmap, script: OcrScript = OcrScript.LATIN): String = recognize(bmp, script)?.let(::plain).orEmpty()

/** Each line of text on [bmp] with its box in bitmap pixels: empty when there is no text, null when recognition failed. */
internal suspend fun ocrLines(bmp: Bitmap, script: OcrScript = OcrScript.LATIN): List<OcrLine>? = recognize(bmp, script)?.map { it.line }
