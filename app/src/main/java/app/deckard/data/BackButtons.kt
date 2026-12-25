package app.deckard.data

import android.view.InputDevice
import android.view.KeyEvent

/**
 * Buttons on the back of a handheld or a pad (M1, M2, paddles…). Android has no
 * names for them, and controllers list spare buttons they don't have, so Deckard
 * learns them: Settings → Emulation → Back buttons, then a press. Each one then
 * does what a game button or a shortcut does ([PlayerSettings.backButtons]).
 *
 * One that the handheld's own software already turned into an ordinary button
 * (A, L1…) can't be told apart from it.
 */
object BackButtons {
    /** The code [e]'s button is kept under when it's a spare one, else null; one Android has no key for goes by its scan code, below zero. */
    fun code(e: KeyEvent): Int? = when {
        isMenuButton(e) || MenuButtons.isHomeButton(e) -> null
        e.keyCode == KeyEvent.KEYCODE_BUTTON_C || e.keyCode == KeyEvent.KEYCODE_BUTTON_Z -> e.keyCode
        e.keyCode in KeyEvent.KEYCODE_BUTTON_1..KeyEvent.KEYCODE_BUTTON_16 -> e.keyCode
        e.keyCode in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 && isPad(e) -> e.keyCode
        e.keyCode == KeyEvent.KEYCODE_UNKNOWN && e.scanCode > 0 && isPad(e) -> -e.scanCode
        else -> null
    }

    private fun isPad(e: KeyEvent) =
        e.device?.let { !it.isVirtual && it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD } == true

    fun name(code: Int): String = if (code < 0) "Button ${-code}" else "Button ${keyName(code)}"
}

/** What a back button does: a game button or one of the menu button's shortcuts, on its own. */
sealed interface BackTarget {
    val id: String

    data class Button(val action: PlayerAction) : BackTarget { override val id get() = "button:${action.name}" }
    data class Direct(val shortcut: Shortcut) : BackTarget { override val id get() = "shortcut:${shortcut.name}" }

    val label: String get() = when (this) { is Button -> action.label; is Direct -> shortcut.label }

    companion object {
        fun from(id: String): BackTarget? = when (id.substringBefore(':')) {
            "button" -> PlayerAction.entries.firstOrNull { it.name == id.substringAfter(':') }?.let { Button(it) }
            "shortcut" -> Shortcut.entries.firstOrNull { it.name == id.substringAfter(':') }?.let { Direct(it) }
            else -> null
        }
    }
}
