package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.GameSystem
import app.deckard.data.Storage
import androidx.compose.foundation.layout.aspectRatio
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import androidx.compose.runtime.remember
import java.io.File

/**
 * A game's cover, fitted inside its box. Without one, a soft placeholder in
 * the system's color with its icon.
 */
@Composable
fun Cover(
    file: File?,
    system: GameSystem?,
    modifier: Modifier = Modifier,
    radius: Dp = 10.dp,
    fit: Boolean = true,
    /** Size the box to the picture's own shape (width from the caller), so nothing floats around it. */
    ownShape: Boolean = false,
    /** The game's title goes over the placeholder's lower half: the icon keeps to the upper one. */
    titled: Boolean = false,
) {
    val shape = RoundedCornerShape(radius)
    if (file != null) {
        // Where the picture really is in the file (some covers come drawn inside a dark game case).
        val trim = rememberCoverTrim(file)
        if (trim == null) {
            Box(if (ownShape) modifier.aspectRatio(0.75f) else modifier)
            return
        }
        val context = LocalContext.current
        val request = remember(file.path, trim) {
            ImageRequest.Builder(context).data(file).crossfade(110)
                .apply { if (!trim.whole) transformations(TrimCase(trim)) }
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = if (fit || ownShape) ContentScale.Fit else ContentScale.Crop,
            modifier = (if (ownShape) modifier.aspectRatio(trim.ratio) else modifier).clip(shape),
        )
    } else {
        val base = system?.let { lerp(Color(it.color), Palette.SolidSurface, 0.55f) } ?: Palette.Track
        Box(modifier.clip(shape).background(base), contentAlignment = BiasAlignment(0f, if (titled) -0.8f else 0f)) {
            if (system != null) Icon(
                systemIcon(system), contentDescription = system.short, tint = Color.White.copy(alpha = 0.6f),
                modifier = Modifier.sizeIn(maxWidth = 112.dp, maxHeight = 112.dp).fillMaxSize(if (titled) 0.5f else 0.7f),
            ) else Text("?", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp, fontWeight = FontWeight.Black)
        }
    }
}

/**
 * The part of a cover file that is the picture, as fractions of its size,
 * and that part's width / height. Some ES-DE covers are drawn inside a game
 * case: a band of translucent black above and below the art. The art is
 * fully opaque and the case isn't, so the case is easy to leave out.
 */
data class CoverTrim(val left: Float, val top: Float, val right: Float, val bottom: Float, val ratio: Float) {
    val whole get() = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    companion object {
        private val cache = java.util.concurrent.ConcurrentHashMap<String, CoverTrim>()

        fun cached(file: File): CoverTrim? = cache[file.path]

        /** Measured again next time (the file now holds another picture). */
        fun forget(file: File) { cache.remove(file.path) }

        /** For a file that can't be read: never kept, so the next look at it is a fresh one. */
        val unknown = CoverTrim(0f, 0f, 1f, 1f, 0.75f)

        /** Worked out once per file, from a small copy of it; null when the file can't be read. */
        fun of(file: File): CoverTrim? = cache[file.path] ?: measure(file)?.also { cache[file.path] = it }

        private fun measure(file: File): CoverTrim? {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, o)
            val w0 = o.outWidth
            val h0 = o.outHeight
            if (w0 <= 0 || h0 <= 0) return null
            val full = CoverTrim(0f, 0f, 1f, 1f, w0 / h0.toFloat())
            // JPEGs have no transparency: nothing to trim.
            if (o.outMimeType == "image/jpeg") return full
            var sample = 1
            while (maxOf(w0, h0) / (sample * 2) >= 160) sample *= 2
            val bmp = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return full
            try {
                if (!bmp.hasAlpha()) return full
                val w = bmp.width
                val h = bmp.height
                val px = IntArray(w * h)
                bmp.getPixels(px, 0, w, 0, 0, w, h)
                var l = w; var t = h; var r = -1; var b = -1
                for (y in 0 until h) for (x in 0 until w) {
                    // Opaque: the art. The case and empty edges are see-through, at least a little.
                    if ((px[y * w + x] ushr 24) >= 250) {
                        if (x < l) l = x
                        if (x > r) r = x
                        if (y < t) t = y
                        if (y > b) b = y
                    }
                }
                if (r < 0 || (r - l + 1) * (b - t + 1) < w * h / 4) return full   // no clear picture: keep it all
                val box = CoverTrim(l / w.toFloat(), t / h.toFloat(), (r + 1) / w.toFloat(), (b + 1) / h.toFloat(), 0f)
                return box.copy(ratio = (box.right - box.left) * w0 / ((box.bottom - box.top) * h0))
            } finally {
                bmp.recycle()
            }
        }
    }
}

/**
 * [file]'s [CoverTrim]: at once when it's known, otherwise after a quick look at the file (null until then).
 * Right after the device starts, that look waits for the storage: the cover then shows by itself, in its own shape.
 */
@Composable
fun rememberCoverTrim(file: File): CoverTrim? {
    CoverTrim.cached(file)?.let { return it }
    val t by produceState<CoverTrim?>(null, file) {
        value = withContext(Dispatchers.IO) {
            fun look() = runCatching { CoverTrim.of(file) }.getOrNull()
            look() ?: run { Storage.awaitReady(file.path); look() } ?: CoverTrim.unknown
        }
    }
    return t
}

/** Crops a decoded cover to its [CoverTrim]. */
private class TrimCase(private val t: CoverTrim) : coil3.transform.Transformation() {
    override val cacheKey = "trim(${t.left},${t.top},${t.right},${t.bottom})"

    override suspend fun transform(input: android.graphics.Bitmap, size: coil3.size.Size): android.graphics.Bitmap {
        val x = (t.left * input.width).toInt().coerceIn(0, input.width - 1)
        val y = (t.top * input.height).toInt().coerceIn(0, input.height - 1)
        val w = ((t.right - t.left) * input.width).toInt().coerceIn(1, input.width - x)
        val h = ((t.bottom - t.top) * input.height).toInt().coerceIn(1, input.height - y)
        return android.graphics.Bitmap.createBitmap(input, x, y, w, h)
    }
}
