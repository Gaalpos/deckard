package app.deckard.data

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import java.io.File

/**
 * Handhelds with two buttons under the screen, like the Retroid Pocket 6: the
 * left one sends the Linux Home key (Move Home in Android's key map, which the
 * Retroid's system turns into Android's own Home) and the right one Android's
 * Back (Deckard's menu button). With two, each opens the side menu on its
 * side: Home the left side menu, Back the right one (the quick settings), on
 * Deckard's screens and in games.
 *
 * Android never hands Home to an app, but Deckard is the home app: a Home press
 * while it's on the screen comes back to it as an intent. In a game, the player
 * notes the moment it was left, and Deckard opens its side menu over it: the game
 * waits (see [RunningGame]) and is the menu's first item. Where the key does reach apps, [isHomeButton] catches it.
 *
 * With one button (Retroid Pocket Classic), holding it in a game does what Home does
 * with two ([PlayerSettings.holdForMenu]); a press is still the game's menu.
 */
object MenuButtons {
    /** How long the only menu button is held for the left side menu: long enough to press a shortcut's button first. */
    const val HOLD_MS = 700L

    /** A real controller with both buttons. */
    fun detected(): Boolean = InputDevice.getDeviceIds().any { id ->
        val d = InputDevice.getDevice(id) ?: return@any false
        isPad(d) && d.hasKeys(KeyEvent.KEYCODE_BACK).all { it } &&
            d.hasKeys(KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_HOME).any { it }
    }

    /** Two menu buttons: as set in Settings, or else as found. */
    fun two(s: PlayerSettings): Boolean = s.twoMenuButtons ?: detected()

    /** The Home button under the screen, when Android passes it on (not a keyboard's Home key). */
    fun isHomeButton(e: KeyEvent): Boolean =
        e.keyCode == KeyEvent.KEYCODE_MOVE_HOME && e.flags and KeyEvent.FLAG_FALLBACK == 0 && e.device?.let(::isPad) == true

    private fun isPad(d: InputDevice) =
        !d.isVirtual && d.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD

    private fun leftFile(c: Context) = File(c.filesDir, "player-left")

    /** The player was just left by the user (Home, or another app). */
    fun noteLeft(c: Context) { runCatching { leftFile(c).writeText(System.currentTimeMillis().toString()) } }

    /** The player was left a moment ago: this Home press came from a game. Forgets it. */
    fun leftJustNow(c: Context): Boolean {
        val f = leftFile(c)
        val at = runCatching { f.readText().trim().toLong() }.getOrNull() ?: return false
        f.delete()
        return System.currentTimeMillis() - at in 0..2_000
    }
}
