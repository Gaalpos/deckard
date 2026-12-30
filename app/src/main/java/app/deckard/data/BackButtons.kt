package app.deckard.data

import android.view.InputDevice
import android.view.KeyEvent
import app.deckard.tr

/**
 * Buttons on the back of a handheld or a pad (M1, M2, paddles…). Android has no
 * names for them, and controllers list spare buttons they don't have, so Deckard
 * learns them: Settings → Emulation → Back buttons, then a press. Each one then
 * does what a shortcut or one or more game buttons do ([PlayerSettings.backButtons]).
 * An ordinary button can be added too, to press several at once.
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

    /** The buttons of a shortcut someone made: "L1 + X". */
    fun names(codes: List<Int>): String = codes.joinToString(" + ") { if (it < 0) name(it) else keyName(it) }

    fun name(code: Int): String = if (code < 0) tr("Button {0}", -code) else tr("Button {0}", keyName(code))
}

/** What a back button does: game buttons, all pressed together, or one of the menu button's shortcuts, on its own. */
sealed interface BackTarget {
    val id: String

    /** In [PlayerAction]'s order, never empty. */
    data class Buttons(val actions: List<PlayerAction>) : BackTarget {
        override val id get() = "button:" + actions.joinToString("+") { it.name }
        /** The joypad bits they press. */
        val mask get() = actions.fold(0) { m, a -> m or (1 shl a.bit) }
    }
    data class Direct(val shortcut: Shortcut) : BackTarget { override val id get() = "shortcut:${shortcut.name}" }

    val label: String get() = when (this) { is Buttons -> actions.joinToString(" + ") { it.label }; is Direct -> shortcut.label }

    /** [label] with [core]'s names for its buttons. */
    fun labelOn(core: String?): String = if (this is Buttons) actions.joinToString(" + ") { it.labelOn(core) } else label

    companion object {
        fun buttons(actions: Collection<PlayerAction>): BackTarget? =
            PlayerAction.entries.filter { it in actions && !it.hotkey }.takeIf { it.isNotEmpty() }?.let { Buttons(it) }

        /** [now] with [a] added, or taken off when it's there already; null: none left. */
        fun toggled(now: BackTarget?, a: PlayerAction): BackTarget? {
            val had = (now as? Buttons)?.actions.orEmpty()
            return buttons(if (a in had) had - a else had + a)
        }

        fun from(id: String): BackTarget? = when (id.substringBefore(':')) {
            "button" -> id.substringAfter(':').split('+').let { names -> buttons(PlayerAction.entries.filter { it.name in names }) }
            "shortcut" -> Shortcut.entries.firstOrNull { it.name == id.substringAfter(':') }?.let { Direct(it) }
            else -> null
        }
    }
}
