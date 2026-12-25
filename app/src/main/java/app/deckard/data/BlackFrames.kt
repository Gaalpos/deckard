package app.deckard.data

import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Black frame insertion: each picture followed by a black one, so moving
 * things look sharper. It takes a screen at twice the game's 60 pictures a
 * second, or more.
 */
object BlackFrames {
    const val ABOUT = "Sharper movement, but darker, and it flickers"
    const val NOT_AT_50 = "This game runs at 50 pictures a second (a European version), which a 120 Hz screen can't alternate evenly"
    const val UNAVAILABLE = "Needs a 120 Hz screen"

    /** The slowest of [d]'s modes that's fast enough, at the resolution it's in now; null: it has none. */
    fun mode(d: Display?): Display.Mode? {
        val now = d?.mode ?: return null
        return d.supportedModes
            .filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight && suits(it.refreshRate) }
            .minByOrNull { it.refreshRate }
    }

    /** Twice 60, three times, and so on. */
    fun suits(rate: Float): Boolean {
        val times = (rate / 60f).roundToInt()
        return times >= 2 && abs(rate / times - 60f) < 1f
    }
}
