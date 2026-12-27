package app.deckard.data

import android.view.KeyEvent
import app.deckard.tr

/**
 * The face buttons' layout in Deckard (menus and the built-in player):
 * Retro is as the device sends them; Xbox swaps A with B and X with Y,
 * like the Retroid's own Controller style switch, but only in Deckard. Where
 * the device has that switch, it's the one used instead ([ControllerStyle]).
 *
 * One per activity: a button keeps the layout it was pressed with until
 * it's let go, so switching while it's held can't turn its release into
 * the other button's.
 */
class ButtonSwap {
    private val held = HashMap<Int, Int>()

    /** [e] as Deckard sees it, with the layout [xbox] (or the one its press had). */
    fun apply(e: KeyEvent, xbox: Boolean): KeyEvent {
        val code = e.keyCode
        val to = when (e.action) {
            KeyEvent.ACTION_DOWN -> held.getOrPut(code) { if (xbox) swap(code) else code }
            KeyEvent.ACTION_UP -> held.remove(code) ?: if (xbox) swap(code) else code
            else -> if (xbox) swap(code) else code
        }
        if (to == code) return e
        return KeyEvent(e.downTime, e.eventTime, e.action, to, e.repeatCount, e.metaState, e.deviceId, e.scanCode, e.flags, e.source)
    }

    /**
     * Hands [original] to [handle] with the layout [xbox]. A swapped button
     * Deckard doesn't use gets the stand-in key Android would give it (A:
     * select, B: Back), for the button it now is: Android's own would be for
     * the button that was pressed, so it's held back (by answering "handled").
     */
    fun dispatch(original: KeyEvent, xbox: Boolean, handle: (KeyEvent) -> Boolean): Boolean {
        val e = apply(original, xbox)
        if (e === original) return handle(e)
        if (handle(e)) return true
        // Android's own key map's stand-ins (X and Y have none Deckard relies on).
        val stand = when (e.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_DPAD_CENTER
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BACK
            else -> null
        }
        if (stand != null) {
            handle(KeyEvent(e.downTime, e.eventTime, e.action, stand, e.repeatCount, e.metaState, e.deviceId, e.scanCode, e.flags or KeyEvent.FLAG_FALLBACK, e.source))
        }
        return true
    }

    companion object {
        fun swap(code: Int) = when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> KeyEvent.KEYCODE_BUTTON_B
            KeyEvent.KEYCODE_BUTTON_B -> KeyEvent.KEYCODE_BUTTON_A
            KeyEvent.KEYCODE_BUTTON_X -> KeyEvent.KEYCODE_BUTTON_Y
            KeyEvent.KEYCODE_BUTTON_Y -> KeyEvent.KEYCODE_BUTTON_X
            else -> code
        }

        val ABOUT_XBOX = tr("A and B, X and Y swapped, in Deckard and its games")
        val ABOUT_RETRO = tr("As the device sends them")
    }
}
