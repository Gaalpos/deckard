package app.deckard.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.io.File

/**
 * The liquid glass look (Settings → Look and feel): see-through cards with a
 * lit edge over a soft picture, and panels that blur what's behind them.
 * [Palette] gives the colors; here is what they show through to.
 */
object Glass {
    const val DEFAULT = 60

    var on by mutableStateOf(false)
    /** How see-through, 0 to 1. */
    var amount by mutableFloatStateOf(DEFAULT / 100f)
    /** [amount], or 0 with the look off. */
    val a: Float get() = if (on) amount else 0f

    /** Android blurs what's on the screen from 12 on. */
    val blurs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun read(p: app.deckard.data.Prefs) { on = p.glass; amount = p.glassAmount / 100f }

    /** [Palette.panel] with a blurred picture behind it: it can be clearer and still be read. */
    fun panel(blurred: Boolean) = Palette.Solid.copy(alpha = 0.97f - a * if (blurred) 0.62f else 0.3f)

    /** Dimming of [alpha] over a game or a screen: less with a blur doing its part. */
    fun dim(alpha: Float) = Color.Black.copy(alpha = alpha * (1f - 0.55f * a))

    /** A copy of [shot] small and soft enough to be stretched over the screen as a blur of it, on any Android. */
    fun soften(shot: Bitmap): ImageBitmap {
        val w = 96
        val h = (w * shot.height / shot.width).coerceIn(1, 200)
        val small = Bitmap.createScaledBitmap(shot, w, h, true)
        var px = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        repeat(3) { px = box(box(px, w, h, 1, 0), w, h, 0, 1) }
        // Darker, or the menus' text would be lost over a bright game.
        for (i in px.indices) {
            val c = px[i]
            px[i] = (255 shl 24) or ((c shr 16 and 255) * 6 / 10 shl 16) or ((c shr 8 and 255) * 6 / 10 shl 8) or ((c and 255) * 6 / 10)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** One pass of a blur along ([dx], [dy]): each pixel is its neighbors' average. */
    private fun box(px: IntArray, w: Int, h: Int, dx: Int, dy: Int): IntArray = IntArray(px.size) { i ->
        var r = 0; var g = 0; var b = 0
        for (k in -2..2) {
            val c = px[(i / w + k * dy).coerceIn(0, h - 1) * w + (i % w + k * dx).coerceIn(0, w - 1)]
            r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255
        }
        (255 shl 24) or (r / 5 shl 16) or (g / 5 shl 8) or (b / 5)
    }
}

/** A glass card's light: a sheen from the top and a lit edge. Nothing with the look off. */
fun Modifier.glassEdge(shape: Shape): Modifier = if (!Glass.on) this else this
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f * Glass.a), Color.Transparent)), shape)
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.40f * Glass.a), Color.White.copy(alpha = 0.06f * Glass.a))), shape)

/** Blurs what this draws while [now] (a panel is over it), from Android 12 on. */
fun Modifier.glassBlur(now: Boolean): Modifier = if (!now || !Glass.on || !Glass.blurs) this else graphicsLayer {
    val r = 28.dp.toPx() * Glass.a
    renderEffect = if (r < 1f) null else BlurEffect(r, r, TileMode.Clamp)
}

/** [picture] of the whole screen, behind this as if it could be seen through it. */
fun Modifier.frosted(picture: ImageBitmap?): Modifier = if (picture == null) this else composed {
    var at by remember { mutableStateOf(Offset.Zero) }
    val view = LocalView.current
    onGloballyPositioned { at = it.positionInRoot() }.drawBehind {
        drawImage(
            picture, dstOffset = IntOffset(-at.x.toInt(), -at.y.toInt()), dstSize = IntSize(view.width, view.height),
            filterQuality = FilterQuality.Low,
        )
    }
}

/** What Deckard's own glass shows through to: the accent's lights, and the game in focus, soft and dark enough to read over. */
@Composable
fun GlassBackdrop(vm: AppViewModel) {
    val game = vm.shelfGame
    val art by produceState<File?>(null, game) { value = game?.let { vm.heroFor(it) } }
    val a = Glass.a
    val cool = lerp(Palette.Accent, Color(0xFF3D6BFF), 0.7f)
    Box(
        Modifier.fillMaxSize().background(Palette.Solid).drawBehind {
            fun light(c: Color, x: Float, y: Float) = drawRect(
                Brush.radialGradient(listOf(c.copy(alpha = 0.9f * a), Color.Transparent), Offset(size.width * x, size.height * y), size.width * 0.55f),
            )
            light(Palette.Accent, 0.1f, 0.05f)
            light(cool, 0.95f, 0.95f)
        },
    ) {
        Crossfade(art, animationSpec = tween(220), label = "glass") { f ->
            if (f != null) {
                val context = LocalContext.current
                val request = remember(f) { ImageRequest.Builder(context).data(f).size(240, 135).build() }
                AsyncImage(
                    model = request, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(36.dp).graphicsLayer { alpha = 0.8f * a.coerceAtLeast(0.2f) },
                )
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
    }
}
