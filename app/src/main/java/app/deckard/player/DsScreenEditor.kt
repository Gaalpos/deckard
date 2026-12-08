package app.deckard.player

import android.view.KeyEvent
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.deckard.data.DsScreens
import app.deckard.data.ScreenRect
import app.deckard.ui.HintBar
import app.deckard.ui.Palette
import app.deckard.ui.Type
import app.deckard.ui.requestFocusWhenReady
import kotlin.math.roundToInt

/**
 * Moving and resizing the DS's screens for the Custom layout, over the
 * paused game. With the pad: A picks the other screen, the D-pad moves it,
 * L1 and R1 resize it, X hides or shows it, Y starts over; B keeps it.
 * By touch: drag a screen, pinch to resize it.
 */
@Composable
internal fun DsScreenEditor(a: PlayerActivity) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(focus) }
    /** 0: the top screen, 1: the touch screen. */
    var selected by remember { mutableIntStateOf(1) }
    /** Each screen's width from before it was hidden, to bring it back. */
    val hiddenWidth = remember { floatArrayOf(0f, 0f) }
    val vw = a.viewW.coerceAtLeast(1f)
    val vh = a.viewH.coerceAtLeast(1f)
    val screens = a.dsScreens ?: DsScreens.stacked(vw, vh).also { a.dsScreens = it }

    fun rect(i: Int) = if (i == 0) screens.top else screens.bottom
    fun set(i: Int, r: ScreenRect) {
        val c = clamp(r, vw, vh)
        a.dsScreens = if (i == 0) screens.copy(top = c) else screens.copy(bottom = c)
        a.sendDsScreens()
    }
    fun move(i: Int, dx: Float, dy: Float) = rect(i).let { set(i, it.copy(x = it.x + dx / vw, y = it.y + dy / vh)) }
    /** Resized by [factor] around its middle. */
    fun scale(i: Int, factor: Float) {
        val r = rect(i)
        if (r.w <= 0f) return
        val w = (r.w * factor).coerceIn(MIN_W, maxW(vw, vh))
        val cx = r.x + r.w / 2
        val cy = r.y + r.w * vw * 0.75f / vh / 2
        set(i, ScreenRect(cx - w / 2, cy - w * vw * 0.75f / vh / 2, w))
    }
    fun toggleHidden(i: Int) {
        val r = rect(i)
        if (r.w > 0f) { hiddenWidth[i] = r.w; set(i, r.copy(w = 0f)) }
        else set(i, r.copy(w = hiddenWidth[i].takeIf { it > 0f } ?: 0.4f))
    }

    Box(
        Modifier.fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = vw / 100
                when (it.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> move(selected, -step, 0f)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> move(selected, step, 0f)
                    KeyEvent.KEYCODE_DPAD_UP -> move(selected, 0f, -step)
                    KeyEvent.KEYCODE_DPAD_DOWN -> move(selected, 0f, step)
                    KeyEvent.KEYCODE_BUTTON_L1 -> scale(selected, 1 / 1.04f)
                    KeyEvent.KEYCODE_BUTTON_R1 -> scale(selected, 1.04f)
                    KeyEvent.KEYCODE_BUTTON_A -> selected = 1 - selected
                    KeyEvent.KEYCODE_BUTTON_X -> toggleHidden(selected)
                    KeyEvent.KEYCODE_BUTTON_Y -> { a.dsScreens = DsScreens.stacked(vw, vh); a.sendDsScreens() }
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(vw, vh) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // The screen under the finger (the touch screen first, as it's usually on top).
                    hit(a.dsScreens ?: return@awaitEachGesture, down.position, vw, vh)?.let { selected = it }
                    do {
                        val ev = awaitPointerEvent()
                        val pan = ev.calculatePan()
                        val zoom = ev.calculateZoom()
                        if (zoom != 1f) scale(selected, zoom)
                        if (pan != Offset.Zero) move(selected, pan.x, pan.y)
                        ev.changes.forEach { c -> c.consume() }
                    } while (ev.changes.any { c -> c.pressed })
                }
            },
    ) {
        val density = LocalDensity.current
        for (i in 0..1) {
            val r = rect(i)
            val on = i == selected
            val w = if (r.w > 0f) r.w * vw else vw * 0.3f
            val h = w * 0.75f
            val name = if (i == 0) "Top screen" else "Touch screen"
            Box(
                Modifier.offset { IntOffset((r.x * vw).roundToInt(), (r.y * vh).roundToInt()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .border(if (on) 3.dp else 1.5.dp, if (on) Palette.Accent else Palette.Text.copy(alpha = 0.5f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.TopStart,
            ) {
                Text(
                    if (r.w > 0f) name else "$name · hidden",
                    style = Type.label, color = if (on) Palette.OnAccent else Palette.Text,
                    modifier = Modifier.padding(6.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (on) Palette.Accent else Palette.Surface.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f))) {
            HintBar("A" to "Other screen", "✥" to "Move", "L1 R1" to "Size", "X" to "Hide", "Y" to "Reset", "B" to "Done")
        }
    }
}

private const val MIN_W = 0.12f

/** The widest a screen may be: the whole view, and no taller than it. */
private fun maxW(vw: Float, vh: Float) = minOf(1f, vh / (vw * 0.75f))

/** Kept on the view (at least partly) and within sensible sizes. */
private fun clamp(r: ScreenRect, vw: Float, vh: Float): ScreenRect {
    if (r.w <= 0f) return r.copy(w = 0f)
    val w = r.w.coerceIn(MIN_W, maxW(vw, vh))
    val hFrac = w * vw * 0.75f / vh
    return ScreenRect(r.x.coerceIn(0f, 1f - w), r.y.coerceIn(0f, (1f - hFrac).coerceAtLeast(0f)), w)
}

private fun hit(d: DsScreens, p: Offset, vw: Float, vh: Float): Int? {
    fun inside(r: ScreenRect): Boolean {
        if (r.w <= 0f) return false
        val l = r.x * vw
        val t = r.y * vh
        val w = r.w * vw
        return p.x in l..(l + w) && p.y in t..(t + w * 0.75f)
    }
    return when {
        inside(d.bottom) -> 1
        inside(d.top) -> 0
        else -> null
    }
}
