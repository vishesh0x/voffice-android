package `in`.visheshraghuvanshi.voffice.ui

import androidx.compose.foundation.verticalScroll
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import `in`.visheshraghuvanshi.voffice.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Signatures the user drew or imported, kept on the device (noBackupFilesDir/signatures, transparent PNGs) so the next document can
 * be signed with one tap. The newest [MAX] are kept.
 */
object SavedSignatures {
    const val MAX = 8

    private fun dir(ctx: Context) = File(ctx.noBackupFilesDir, "signatures").apply { mkdirs() }

    fun list(ctx: Context): List<File> = dir(ctx).listFiles { f -> f.name.endsWith(".png") }.orEmpty().sortedByDescending { it.lastModified() }

    fun save(ctx: Context, bmp: Bitmap): File {
        val f = File(dir(ctx), "sig_${System.currentTimeMillis()}.png")
        val part = File(f.path + ".part")
        part.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        part.renameTo(f)
        list(ctx).drop(MAX).forEach { it.delete() }
        return f
    }

    fun load(f: File): Bitmap? = runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull()
}

/** Turns finger strokes (in pad pixels) into a transparent picture cropped to the ink, drawn at twice the size for a sharp print. */
internal fun strokesToBitmap(strokes: List<List<Offset>>, argb: Int, widthPx: Float): Bitmap? {
    val pts = strokes.flatten()
    if (pts.size < 2) return null
    val pad = widthPx * 2
    val l = pts.minOf { it.x } - pad; val t = pts.minOf { it.y } - pad
    val r = pts.maxOf { it.x } + pad; val b = pts.maxOf { it.y } + pad
    val scale = 2f
    val bmp = Bitmap.createBitmap(((r - l) * scale).toInt().coerceAtLeast(1), ((b - t) * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = argb; style = android.graphics.Paint.Style.STROKE; strokeWidth = widthPx * scale
        strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
    }
    val c = android.graphics.Canvas(bmp)
    for (s in strokes) {
        if (s.isEmpty()) continue
        val p = android.graphics.Path().apply { moveTo((s[0].x - l) * scale, (s[0].y - t) * scale); s.drop(1).forEach { lineTo((it.x - l) * scale, (it.y - t) * scale) } }
        if (s.size == 1) c.drawPoint((s[0].x - l) * scale, (s[0].y - t) * scale, paint) else c.drawPath(p, paint)
    }
    return bmp
}

/** Pick a saved signature, draw a new one or import a picture. [onPick] gets the picture to place on the page. */
@Composable
fun SignatureSheet(ink: Int, onPick: (Bitmap) -> Unit, onImport: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rev by remember { mutableIntStateOf(0) }
    val saved by produceState(emptyList<Pair<File, Bitmap>>(), rev) {
        value = withContext(Dispatchers.IO) { SavedSignatures.list(ctx).mapNotNull { f -> SavedSignatures.load(f)?.let { f to it } } }
    }
    var drawing by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<File?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.signatures), style = MaterialTheme.typography.titleLarge, modifier = Modifier.screenTitle())
            if (saved.isEmpty()) Text(stringResource(R.string.signatures_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(saved, key = { it.first.name }) { (f, b) ->
                    Box {
                        Box(Modifier.size(140.dp, 72.dp).clip(RoundedCornerShape(12.dp)).background(Color.White)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = stringResource(R.string.place_signature)) { onPick(b) }.padding(8.dp), contentAlignment = Alignment.Center) {
                            Image(b.asImageBitmap(), stringResource(R.string.signature_image), Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        }
                        ExIconButton(onClick = { removing = f }, modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-8).dp)) {   // full touch size, set off the tile corner
                            Icon(Icons.Rounded.Delete, stringResource(R.string.remove_x, stringResource(R.string.signature_image)), Modifier.size(18.dp),
                                tint = `in`.visheshraghuvanshi.voffice.ui.theme.LocalPaperScheme.current.onSurfaceVariant)   // on the white tile
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {   // wraps at large text
                ExButton(onClick = { drawing = true }) { Icon(Icons.Rounded.Gesture, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.draw_signature)) }
                ExOutlinedButton(onClick = onImport) { Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.from_a_picture)) }
            }
        }
    }
    if (drawing) SignaturePad(ink, onDone = { bmp ->
        drawing = false
        scope.launch { withContext(Dispatchers.IO) { runCatching { SavedSignatures.save(ctx, bmp) } }; rev++ }
        onPick(bmp)
    }, onDismiss = { drawing = false })
    removing?.let { f ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text(stringResource(R.string.remove_x, stringResource(R.string.signature_image))) },
            confirmButton = { ExTextButton(onClick = { removing = null; scope.launch { withContext(Dispatchers.IO) { f.delete() }; rev++ } }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { ExTextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

/** A white pad to sign on with a finger or a stylus. Save keeps the signature for next time and places it. */
@Composable
private fun SignaturePad(ink: Int, onDone: (Bitmap) -> Unit, onDismiss: () -> Unit) {
    var strokes by remember { mutableStateOf<List<List<Offset>>>(emptyList()) }
    var live by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val widthPx = with(LocalDensity.current) { 3.dp.toPx() }
    // A full-screen pad: in a dialog the 200dp pad with its title and buttons did not fit a phone held sideways, and it was
    // narrow for a signature. The pad takes all the room left under the bar.
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                TopAppBar(title = { Text(stringResource(R.string.draw_signature), Modifier.screenTitle(), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                    navigationIcon = { ExIconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) } },
                    actions = {
                        ExIconButton(onClick = { strokes = strokes.dropLast(1) }, enabled = strokes.isNotEmpty()) { Icon(Icons.AutoMirrored.Rounded.Undo, stringResource(R.string.undo)) }
                        ExTextButton(enabled = strokes.isNotEmpty(), onClick = { strokes = emptyList() }) { Text(stringResource(R.string.clear)) }
                        ExButton(enabled = strokes.sumOf { it.size } > 1, modifier = Modifier.padding(end = 8.dp), onClick = { strokesToBitmap(strokes, ink, widthPx)?.let(onDone) }) { Text(stringResource(R.string.save)) }
                    })
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            // From the touch itself: the first 8 dp of each stroke were missing, and a dot (on an i) did not come at all.
                            dragFromTouch(atOnce = true, onStart = { live = listOf(it) }, onEnd = { strokes = strokes + listOf(live); live = emptyList() },
                                onCancel = { live = emptyList() }) { live = live + it }
                        }) {
                        // The line to sign on, a quarter from the bottom.
                        drawLine(Color(0xFFBDBDBD), Offset(16.dp.toPx(), size.height * 0.75f), Offset(size.width - 16.dp.toPx(), size.height * 0.75f), 1.dp.toPx())
                        (strokes + listOf(live)).forEach { s ->
                            if (s.size > 1) drawPath(Path().apply { moveTo(s[0].x, s[0].y); s.drop(1).forEach { lineTo(it.x, it.y) } }, Color(ink),
                                style = Stroke(widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            else if (s.size == 1) drawCircle(Color(ink), widthPx / 2, s[0])
                        }
                    }
                    Text(stringResource(R.string.signature_kept_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
