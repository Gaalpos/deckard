package app.deckard.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex

/** A list's row being dragged with a finger, and how far it is from where it sits. */
class DragState {
    var dragging by mutableStateOf<Any?>(null)
    var offset by mutableFloatStateOf(0f)
}

/**
 * Drag and drop for a row of a list: hold it, then drag it up or down.
 * [move] moves the row one place (-1 up, 1 down) and says whether it could;
 * [gap] is the space between rows, in pixels.
 */
fun Modifier.dragToReorder(key: Any, state: DragState, gap: Float, move: (Int) -> Boolean): Modifier = this
    .zIndex(if (state.dragging == key) 1f else 0f)
    .graphicsLayer {
        if (state.dragging == key) {
            translationY = state.offset
            scaleX = 1.03f
            scaleY = 1.03f
        }
    }
    .pointerInput(key) {
        detectDragGesturesAfterLongPress(
            onDragStart = { state.dragging = key; state.offset = 0f },
            onDragEnd = { state.dragging = null; state.offset = 0f },
            onDragCancel = { state.dragging = null; state.offset = 0f },
        ) { change, amount ->
            change.consume()
            state.offset += amount.y
            // Past half the next row, it takes that row's place.
            val step = size.height + gap
            if (state.offset > step / 2 && move(1)) state.offset -= step
            else if (state.offset < -step / 2 && move(-1)) state.offset += step
        }
    }
