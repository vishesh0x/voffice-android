package `in`.visheshraghuvanshi.voffice.ui

import `in`.visheshraghuvanshi.voffice.core.quietly
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.ParcelFileDescriptor
import `in`.visheshraghuvanshi.voffice.office.Deck
import `in`.visheshraghuvanshi.voffice.office.Pptx
import `in`.visheshraghuvanshi.voffice.office.SlideM
import `in`.visheshraghuvanshi.voffice.office.draw
import androidx.compose.ui.geometry.Offset
import androidx.core.graphics.createBitmap
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** One pen stroke drawn while presenting: its colour (ARGB) and points in fractions of the slide. */
class InkStroke(val colorArgb: Int, val points: List<Offset>)

/**
 * Slide export as pictures and video. The frame schedule and picture size come from the Rust core
 * (`slides/export.rs`) when the native library is there; the small fallbacks below mirror it so export
 * still works without it. Rendering itself is the one slide renderer ([Pptx.draw]).
 */
object DeckExport {
    /** Pixel size for a slide picture whose long edge is [longEdge] px. */
    fun imageSize(deck: Deck, longEdge: Int = 1920): Pair<Int, Int> {
        runCatching { documents.core.slideImageSize(deck.wPt, deck.hPt, longEdge.toUInt()) }
            .getOrNull()?.let { return it.widthPx.toInt() to it.heightPx.toInt() }
        val scale = longEdge / maxOf(deck.wPt, deck.hPt)
        return maxOf(1, (deck.wPt * scale).toInt()) to maxOf(1, (deck.hPt * scale).toInt())
    }

    fun renderSlide(deck: Deck, slide: SlideM, longEdge: Int = 1920): Bitmap {
        val (w, h) = imageSize(deck, longEdge)
        val b = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(slide.bg ?: android.graphics.Color.WHITE)
        Pptx.draw(c, slide, w.toFloat(), h.toFloat(), deck.wPt)
        return b
    }

    /** One slide as a PNG. */
    fun writePng(deck: Deck, slide: SlideM, out: OutputStream) {
        renderSlide(deck, slide).compress(Bitmap.CompressFormat.PNG, 100, out)
    }

    /** One slide as a JPG (on its own background, white when it has none: JPG has no transparency). */
    fun writeJpg(deck: Deck, slide: SlideM, out: OutputStream) {
        renderSlide(deck, slide).compress(Bitmap.CompressFormat.JPEG, 90, out)
    }

    /** Every slide (hidden ones too, in deck order) as slide-01.png, slide-02.png, … in a zip. */
    fun writePngZip(deck: Deck, out: OutputStream) = writeImageZip(deck, out, jpg = false)

    /** Every slide as slide-01.jpg, slide-02.jpg, … in a zip. */
    fun writeJpgZip(deck: Deck, out: OutputStream) = writeImageZip(deck, out, jpg = true)

    private fun writeImageZip(deck: Deck, out: OutputStream, jpg: Boolean) {
        ZipOutputStream(out).use { zip ->
            deck.slides.forEachIndexed { i, s ->
                zip.putNextEntry(ZipEntry("slide-%02d.%s".format(i + 1, if (jpg) "jpg" else "png")))
                if (jpg) writeJpg(deck, s, zip) else writePng(deck, s, zip)
                zip.closeEntry()
            }
        }
    }

    /** A slide picture with the presenter's ink ([strokes], fractions of the slide) drawn over it. */
    fun renderAnnotated(deck: Deck, slide: SlideM, strokes: List<InkStroke>, longEdge: Int = 1920): Bitmap {
        val b = renderSlide(deck, slide, longEdge)
        if (strokes.isEmpty()) return b
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = b.width * 0.005f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        for (s in strokes) {
            if (s.points.isEmpty()) continue
            p.color = s.colorArgb
            if (s.points.size == 1) {
                p.style = Paint.Style.FILL
                c.drawCircle(s.points[0].x * b.width, s.points[0].y * b.height, p.strokeWidth / 2, p)
                p.style = Paint.Style.STROKE
            } else {
                val path = android.graphics.Path()
                path.moveTo(s.points[0].x * b.width, s.points[0].y * b.height)
                for (q in s.points.drop(1)) path.lineTo(q.x * b.width, q.y * b.height)
                c.drawPath(path, p)
            }
        }
        return b
    }

    /** One annotated slide as a PNG. */
    fun writeAnnotatedPng(deck: Deck, slide: SlideM, strokes: List<InkStroke>, out: OutputStream) {
        renderAnnotated(deck, slide, strokes).compress(Bitmap.CompressFormat.PNG, 100, out)
    }

    /** The whole deck as a PDF with the presenter's ink baked in, one slide per page at slide size. */
    fun writeAnnotatedPdf(deck: Deck, ink: Map<Int, List<InkStroke>>, out: OutputStream) {
        val pdf = android.graphics.pdf.PdfDocument()
        try {
            deck.slides.forEachIndexed { i, s ->
                val page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(
                    deck.wPt.toInt().coerceAtLeast(1), deck.hPt.toInt().coerceAtLeast(1), i + 1).create())
                val bmp = renderAnnotated(deck, s, ink[i].orEmpty())
                page.canvas.drawBitmap(bmp, null, android.graphics.RectF(0f, 0f, deck.wPt, deck.hPt), Paint(Paint.FILTER_BITMAP_FLAG))
                pdf.finishPage(page)
            }
            pdf.writeTo(out)
        } finally { pdf.close() }
    }

    /**
     * A page range as typed ("1-3, 5, 8-") over [count] slides: the slide indexes, in order, each once.
     * Blank means every slide; null when the text cannot be read or names a slide outside the deck.
     */
    fun parsePageRange(text: String, count: Int): List<Int>? {
        if (count <= 0) return null
        if (text.isBlank()) return (0 until count).toList()
        val out = sortedSetOf<Int>()
        for (part in text.split(',')) {
            val t = part.trim()
            if (t.isEmpty()) return null
            val dash = t.indexOf('-', 1)
            if (dash < 0) {
                val n = t.toIntOrNull() ?: return null
                if (n !in 1..count) return null
                out += n - 1
            } else {
                val a = t.substring(0, dash).trim().toIntOrNull() ?: return null
                val bText = t.substring(dash + 1).trim()
                val b = if (bText.isEmpty()) count else bText.toIntOrNull() ?: return null
                if (a !in 1..count || b !in 1..count || b < a) return null
                for (n in a..b) out += n - 1
            }
        }
        return out.toList().takeIf { it.isNotEmpty() }
    }

    /** One video segment: show [slide] at build [step] from [startMs] for [durationMs], crossfading in over [fadeMs]. */
    class Segment(val slide: Int, val step: Int, val startMs: Long, val durationMs: Long, val fadeMs: Long)

    /**
     * The video schedule: hidden slides are skipped (unless all are hidden), each build click step is its
     * own segment, a slide's auto-advance time (when set) is its length, otherwise [secsPerStep] each.
     */
    fun videoPlan(deck: Deck, secsPerStep: Float = 3f, fadeMs: Long = 500): List<Segment> {
        runCatching {
            documents.core.slideVideoPlan(
                deck.slides.map { it.hidden },
                deck.slides.map { it.clicks.toUInt() },
                deck.slides.map { it.fx?.durationMs ?: 0u },
                deck.slides.map { it.fx?.advanceAfterMs?.toLong() ?: -1L },
                30u, secsPerStep,
            )
        }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { plan ->
            return plan.map { Segment(it.slideIndex.toInt(), it.step.toInt(), it.startMs.toLong(), it.durationMs.toLong(), minOf(fadeMs, it.transitionInMs.toLong())) }
        }
        val shown = deck.slides.indices.filter { !deck.slides[it].hidden }.ifEmpty { deck.slides.indices.toList() }
        val out = mutableListOf<Segment>()
        var at = 0L
        for (i in shown) {
            val s = deck.slides[i]
            val steps = s.clicks + 1
            val total = s.fx?.advanceAfterMs?.toInt()?.takeIf { it > 0 }?.toLong() ?: (steps * secsPerStep * 1000).toLong()
            val each = maxOf(500L, total / steps)
            for (step in 0 until steps) {
                out += Segment(i, step, at, each, if (out.isEmpty() || step > 0) 0 else fadeMs)
                at += each
            }
        }
        return out
    }

    /**
     * The deck as an H.264 MP4 (no sound): 1280 px long edge, 30 fps, each segment from [videoPlan],
     * crossfading between slides. Written straight to [dst] (a CreateDocument uri).
     */
    /** [progress] gets 0..1 as frames are written; [stop] true ends the export (it throws [java.util.concurrent.CancellationException]). */
    fun writeMp4(ctx: Context, deck: Deck, dst: Uri, progress: (Float) -> Unit = {}, stop: () -> Boolean = { false }) {
        val plan = videoPlan(deck)
        require(plan.isNotEmpty()) { "no slides" }
        var (w, h) = imageSize(deck, 1280)
        w = w / 2 * 2; h = h / 2 * 2                       // H.264 wants even dimensions
        val fps = 30
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 4_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var muxer: MediaMuxer? = null
        var fd: ParcelFileDescriptor? = null
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()
            fd = ctx.contentResolver.openFileDescriptor(dst, "w") ?: throw java.io.IOException("cannot open output")
            muxer = MediaMuxer(fd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var track = -1
            var muxing = false
            val info = MediaCodec.BufferInfo()
            fun drain(end: Boolean) {
                while (true) {
                    val idx = codec.dequeueOutputBuffer(info, if (end) 10_000 else 0)
                    when {
                        idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat); muxer.start(); muxing = true
                        }
                        idx >= 0 -> {
                            val buf = codec.getOutputBuffer(idx)
                            if (buf != null && info.size > 0 && muxing && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                buf.position(info.offset); buf.limit(info.offset + info.size)
                                muxer.writeSampleData(track, buf, info)
                            }
                            val done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(idx, false)
                            if (done) return
                        }
                        else -> return
                    }
                }
            }
            // Render each segment once; crossfade frames blend the previous slide's picture over the new one.
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            var prev: Bitmap? = null
            val totalMs = plan.last().startMs + plan.last().durationMs
            val frames = maxOf(1L, totalMs * fps / 1000)
            var segIdx = 0
            var cur: Bitmap? = null
            var curSegIdx = -1
            for (f in 0 until frames) {
                if (stop()) throw java.util.concurrent.CancellationException("stopped")
                if (f % fps == 0L) progress(f.toFloat() / frames)
                val tMs = f * 1000 / fps
                while (segIdx < plan.lastIndex && tMs >= plan[segIdx].startMs + plan[segIdx].durationMs) segIdx++
                val seg = plan[segIdx]
                if (cur == null || segIdx != curSegIdx) {
                    prev = cur
                    cur = renderSlide(deck, deck.slides[seg.slide].atStep(seg.step), 1280)
                    curSegIdx = segIdx
                }
                val canvas = surface.lockCanvas(null)
                try {
                    canvas.drawColor(android.graphics.Color.BLACK)
                    val into = tMs - seg.startMs
                    if (prev != null && seg.fadeMs > 0 && into < seg.fadeMs) {
                        paint.alpha = 255
                        canvas.drawBitmap(prev, null, android.graphics.Rect(0, 0, w, h), paint)
                        paint.alpha = (255 * into / seg.fadeMs).toInt().coerceIn(0, 255)
                        canvas.drawBitmap(cur, null, android.graphics.Rect(0, 0, w, h), paint)
                        paint.alpha = 255
                    } else canvas.drawBitmap(cur, null, android.graphics.Rect(0, 0, w, h), paint)
                } finally {
                    surface.unlockCanvasAndPost(canvas)
                }
                drain(false)
                // Pace the encoder: surface frames carry no explicit timestamp, so wait one frame interval
                // of wall time between posts (the muxer stamps them at the format's frame rate).
                Thread.sleep(1000L / fps)
            }
            codec.signalEndOfInputStream()
            drain(true)
            if (muxing) muxer.stop()
        } finally {
            quietly { codec.stop() }; codec.release()
            quietly { muxer?.release() }
            quietly { fd?.close() }
        }
    }
}
