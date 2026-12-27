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
import app.deckard.tr
import app.deckard.ui.HintBar
import app.deckard.ui.Palette
import app.deckard.ui.Type
import app.deckard.ui.requestFocusWhenReady
import kotlin.math.roundToInt

/**
 * Moving and resizing the DS's screens for the Custom layout, over the
 * paused game. With the pad: A picks the other screen, the D-pad moves it,
 * L1 and R1 snap it to whole multiples of the DS's 256 × 192, L2 and R2
 * resize it a little, Select and Start center it across and up and down, X
 * hides or shows it, Y hides or shows the guide (held: starts over); B
 * keeps it. By touch: drag a screen to move it, drag a corner or pinch to
 * resize it, tap an empty spot for the guide.
 */
@Composable
internal fun DsScreenEditor(a: PlayerActivity) {
    val vw = a.viewW.coerceAtLeast(1f)
    val vh = a.viewH.coerceAtLeast(1f)
    DsLayoutEditor(
        vw, vh,
        screens = a.dsScreens ?: DsScreens.stacked(vw, vh).also { a.dsScreens = it },
        onChange = { a.dsScreens = it; a.sendDsScreens() },
        preview = false,
    )
}

/**
 * The editor itself, on a view [vw] × [vh] pixels. [preview]: no game behind
 * it (Settings), so the screens are drawn as filled placeholders.
 * B is left to whoever shows it (it means done).
 */
@Composable
fun DsLayoutEditor(vw: Float, vh: Float, screens: DsScreens, onChange: (DsScreens) -> Unit, preview: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(focus) }
    /** 0: the top screen, 1: the touch screen. */
    var selected by remember { mutableIntStateOf(1) }
    /** Each screen's width from before it was hidden, to bring it back. */
    val hiddenWidth = remember { floatArrayOf(0f, 0f) }
    val current by androidx.compose.runtime.rememberUpdatedState(screens)

    fun rect(i: Int) = if (i == 0) current.top else current.bottom
    fun set(i: Int, r: ScreenRect) {
        val c = clamp(r, vw, vh)
        onChange(if (i == 0) current.copy(top = c) else current.copy(bottom = c))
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
    /** The screen's size as a multiple of the DS's 256 × 192. */
    fun mult(r: ScreenRect) = r.w * vw / DS_W
    /** To the next whole multiple up ([dir] 1) or down (-1), around its middle, if it fits. */
    fun wholeStep(i: Int, dir: Int) {
        val r = rect(i)
        if (r.w <= 0f) return
        val m = mult(r)
        val next = (if (dir > 0) kotlin.math.floor(m + 0.01f) + 1 else kotlin.math.ceil(m - 0.01f) - 1).coerceAtLeast(1f)
        val w = next * DS_W / vw
        if (w > maxW(vw, vh) + 0.0001f) return
        val cx = r.x + r.w / 2
        val cy = r.y + r.w * vw * 0.75f / vh / 2
        set(i, ScreenRect(cx - w / 2, cy - w * vw * 0.75f / vh / 2, w))
    }
    fun hFrac(r: ScreenRect) = r.w * vw * 0.75f / vh
    /** The selected screen centered across ([vertical] false) or up and down. */
    fun center(vertical: Boolean) {
        val r = rect(selected)
        if (r.w <= 0f) return
        set(selected, if (vertical) r.copy(y = (1f - hFrac(r)) / 2) else r.copy(x = (1f - r.w) / 2))
    }
    fun toggleHidden(i: Int) {
        val r = rect(i)
        if (r.w > 0f) { hiddenWidth[i] = r.w; set(i, r.copy(w = 0f)) }
        else set(i, r.copy(w = hiddenWidth[i].takeIf { it > 0f } ?: 0.4f))
    }

    /** The button guide at the bottom: Y, or a tap on an empty spot, hides or shows it. */
    var guide by remember { mutableStateOf(true) }
    /** Y held long enough reset the screens: its release doesn't also hide the guide. */
    var yReset by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize()
            .then(if (preview) Modifier.background(Color.Black) else Modifier)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent {
                val code = it.key.nativeKeyCode
                if (code == KeyEvent.KEYCODE_BUTTON_Y) {
                    when {
                        it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0 -> yReset = false
                        // Held about a second: back to stacked.
                        it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount >= 10 && !yReset -> {
                            yReset = true
                            onChange(DsScreens.stacked(vw, vh))
                        }
                        it.type == KeyEventType.KeyUp && !yReset -> guide = !guide
                    }
                    return@onKeyEvent true
                }
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = vw / 100
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> move(selected, -step, 0f)
                    KeyEvent.KEYCODE_DPAD_RIGHT -> move(selected, step, 0f)
                    KeyEvent.KEYCODE_DPAD_UP -> move(selected, 0f, -step)
                    KeyEvent.KEYCODE_DPAD_DOWN -> move(selected, 0f, step)
                    KeyEvent.KEYCODE_BUTTON_L1 -> wholeStep(selected, -1)
                    KeyEvent.KEYCODE_BUTTON_R1 -> wholeStep(selected, 1)
                    KeyEvent.KEYCODE_BUTTON_L2 -> scale(selected, 1 / 1.04f)
                    KeyEvent.KEYCODE_BUTTON_R2 -> scale(selected, 1.04f)
                    KeyEvent.KEYCODE_BUTTON_SELECT -> center(vertical = false)
                    KeyEvent.KEYCODE_BUTTON_START -> center(vertical = true)
                    KeyEvent.KEYCODE_BUTTON_A -> selected = 1 - selected
                    KeyEvent.KEYCODE_BUTTON_X -> toggleHidden(selected)
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(vw, vh) {
                val reach = 36.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // A corner of a screen (the selected one first): dragging it resizes from the opposite corner.
                    val corner = cornerHit(current, selected, down.position, vw, vh, reach)
                    if (corner != null) {
                        val (i, ax, ay) = corner
                        selected = i
                        do {
                            val ev = awaitPointerEvent()
                            val p = ev.changes.first().position
                            var wPx = maxOf(kotlin.math.abs(p.x - ax), kotlin.math.abs(p.y - ay) / 0.75f)
                            // Close to a whole multiple of the DS's 256 × 192: right on it.
                            val m = wPx / DS_W
                            val whole = Math.round(m).toFloat()
                            if (whole >= 1f && kotlin.math.abs(m - whole) < 0.06f) wPx = whole * DS_W
                            val hPx = wPx * 0.75f
                            val x = if (p.x < ax) ax - wPx else ax
                            val y = if (p.y < ay) ay - hPx else ay
                            set(i, ScreenRect(x / vw, y / vh, wPx / vw))
                            ev.changes.forEach { c -> c.consume() }
                        } while (ev.changes.any { c -> c.pressed })
                        return@awaitEachGesture
                    }
                    // The screen under the finger (the touch screen first, as it's usually on top); none: a tap shows or hides the guide.
                    val under = hit(current, down.position, vw, vh)
                    under?.let { selected = it }
                    var moved = 0f
                    do {
                        val ev = awaitPointerEvent()
                        val pan = ev.calculatePan()
                        val zoom = ev.calculateZoom()
                        moved += pan.getDistance()
                        if (under != null) {
                            if (zoom != 1f) scale(selected, zoom)
                            if (pan != Offset.Zero) move(selected, pan.x, pan.y)
                        }
                        ev.changes.forEach { c -> c.consume() }
                    } while (ev.changes.any { c -> c.pressed })
                    if (under == null && moved < reach / 2) guide = !guide
                }
            },
    ) {
        val density = LocalDensity.current
        for (i in 0..1) {
            val r = rect(i)
            val on = i == selected
            val w = if (r.w > 0f) r.w * vw else vw * 0.3f
            val h = w * 0.75f
            val name = if (i == 0) tr("Top screen") else tr("Touch screen")
            Box(
                Modifier.offset { IntOffset((r.x * vw).roundToInt(), (r.y * vh).roundToInt()) }
                    .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                    .then(if (preview && r.w > 0f) Modifier.clip(RoundedCornerShape(4.dp)).background(Palette.Surface) else Modifier)
                    .border(if (on) 3.dp else 1.5.dp, if (on) Palette.Accent else Palette.Text.copy(alpha = 0.5f), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.TopStart,
            ) {
                // Handles at the corners: drag one to resize.
                if (on && r.w > 0f) for (al in listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.BottomStart, Alignment.BottomEnd)) {
                    Box(Modifier.align(al).size(16.dp).background(Palette.Accent, RoundedCornerShape(3.dp)))
                }
                val m = mult(r)
                val px = "${Math.round(r.w * vw)}×${Math.round(r.w * vw * 0.75f)}"
                val times = if (kotlin.math.abs(m - Math.round(m)) < 0.01f) "${Math.round(m)}×" else String.format(java.util.Locale.US, "%.2f×", m)
                Text(
                    if (r.w > 0f) "$name · $px · $times" else tr("{0} · hidden", name),
                    style = Type.label, color = if (on) Palette.OnAccent else Palette.Text,
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp, end = 6.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (on) Palette.Accent else Palette.Surface.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        // Y has its own way to hide this one, so the Button guide setting leaves it alone.
        if (guide) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f))) {
            HintBar("A" to tr("Other screen"), "✥" to tr("Move"), "L1 R1" to tr("Whole size"), "L2 R2" to tr("Size"), "B" to tr("Done"), always = true)
            HintBar("Select" to tr("Center across"), "Start" to tr("Center up and down"), "X" to tr("Hide"), "Y" to tr("Guide · hold: reset"), always = true)
        }
    }
}

/** The DS's screen width in its own pixels. */
private const val DS_W = 256f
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

/**
 * A screen's corner within [reach] of [p] (the [selected] screen's first):
 * that screen, and the opposite corner, which stays put while resizing.
 */
private fun cornerHit(d: DsScreens, selected: Int, p: Offset, vw: Float, vh: Float, reach: Float): Triple<Int, Float, Float>? {
    for (i in listOf(selected, 1 - selected)) {
        val r = if (i == 0) d.top else d.bottom
        if (r.w <= 0f) continue
        val l = r.x * vw
        val t = r.y * vh
        val w = r.w * vw
        val h = w * 0.75f
        val corners = listOf(Offset(l, t), Offset(l + w, t), Offset(l, t + h), Offset(l + w, t + h))
        val k = corners.indexOfFirst { (it - p).getDistance() <= reach }
        if (k >= 0) {
            val opposite = corners[3 - k]
            return Triple(i, opposite.x, opposite.y)
        }
    }
    return null
}
