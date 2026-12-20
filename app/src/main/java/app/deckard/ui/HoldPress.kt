package app.deckard.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A button that acts only once A (or a finger) has been held on it: the hold is the confirmation. */
class HoldPress(private val seconds: Int) {
    internal var holding by mutableStateOf(false)
    /** 0 to 1 while it's held. */
    var progress by mutableFloatStateOf(0f)
        internal set
    /** Held to the end. */
    var done by mutableStateOf(false)
        internal set
    /** Whole seconds still to hold. */
    val left: Int get() = kotlin.math.ceil((1f - progress) * seconds).toInt().coerceAtLeast(1)

    /** For the button, before its own press: letting go, or leaving it, starts over. */
    val modifier: Modifier = Modifier
        .onFocusChanged { if (!it.hasFocus) holding = false }
        .onPreviewKeyEvent { e ->
            when (e.key.nativeKeyCode) {
                android.view.KeyEvent.KEYCODE_BUTTON_A, android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (e.type == KeyEventType.KeyUp) holding = false
                    else if (e.nativeKeyEvent.repeatCount == 0) holding = true
                    true
                }
                else -> false
            }
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                holding = true
                try { waitForUpOrCancellation() } finally { holding = false }
            }
        }
}

@Composable
fun rememberHoldPress(seconds: Int, onHeld: () -> Unit): HoldPress {
    val hold = remember { HoldPress(seconds) }
    val act by rememberUpdatedState(onHeld)
    LaunchedEffect(hold.holding) {
        hold.progress = 0f
        if (!hold.holding || hold.done) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (hold.progress < 1f) withFrameMillis { hold.progress = ((it - start) / (seconds * 1000f)).coerceIn(0f, 1f) }
        hold.done = true
        act()
    }
    // It didn't happen after all: the button works again.
    LaunchedEffect(hold.done) { if (hold.done) { kotlinx.coroutines.delay(15_000); hold.done = false } }
    return hold
}

/** How far a [HoldPress] is, as a ring that closes. */
@Composable
fun HoldRing(progress: Float, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = 3.dp.toPx()
        val at = Offset(w / 2, w / 2)
        val box = Size(this.size.width - w, this.size.height - w)
        drawArc(Palette.Track, 0f, 360f, false, at, box, style = Stroke(w))
        drawArc(Palette.Accent, -90f, 360f * progress, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
    }
}
