package app.deckard.data

import android.content.Context
import android.os.Build
import android.view.InputDevice
import app.deckard.tr
import java.io.File

/** Who plays with what, in games for two here ([PlayerSettings.players]). Every game's, never a game's own. */
enum class Players(val label: String, val about: String) {
    Auto(tr("By gamepad"), tr("One gamepad connected: it's player 1, and the handheld's buttons too. With two, they're players 1 and 2")),
    Handheld(tr("Handheld too"), tr("The handheld's buttons are a controller too: with one gamepad connected, that's player 1 and the handheld is player 2")),
    One(tr("All player 1"), tr("Every controller is player 1")),
}

/**
 * Which controllers are the handheld's own buttons and which are gamepads connected
 * to it. Android's word isn't enough: a Retroid Pocket 6 calls its buttons "Xbox
 * Wireless Controller", connected from outside, and gives a connected gamepad its own maker's
 * number. So on a handheld, the one that's there when nothing else is gets remembered, and
 * before that the first to appear is its own.
 */
object Controllers {
    class Pad(val id: Int, val descriptor: String, val external: Boolean)

    /** The handheld's own among [pads] (by id); [known]: descriptors seen alone; [handheld]: this device has buttons of its own. */
    fun own(pads: List<Pad>, known: Set<String>, handheld: Boolean): Set<Int> {
        val inside = pads.filter { !it.external }
        if (inside.isNotEmpty()) return inside.map { it.id }.toSet()
        if (!handheld) return emptySet()
        val one = pads.filter { it.descriptor in known }.minByOrNull { it.id } ?: pads.minByOrNull { it.id }
        return setOfNotNull(one?.id)
    }

    fun isPad(d: InputDevice) = !d.isVirtual && (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK))

    private fun connected(): List<Pad> = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }.filter(::isPad)
        .map { Pad(it.id, it.descriptor.orEmpty(), it.isExternal) }

    private val makers = listOf("retroid", "moorechip", "ayn", "ayaneo", "anbernic", "powkiddy", "gpd", "trimui", "miyoo", "abxylute", "mangmi", "konkr", "logitech")
    private val handheld by lazy {
        RetroidService.available || listOf(Build.MANUFACTURER, Build.BRAND, Build.MODEL).any { b -> b.lowercase().split(' ', '_', '-').any { it in makers } }
    }

    private fun file(c: Context) = File(c.filesDir, "own-pads")
    private fun known(c: Context): Set<String> = runCatching { file(c).readLines().filter { it.isNotBlank() }.toSet() }.getOrDefault(emptySet())

    /** The gamepads connected to the device now, by id. */
    fun gamepads(c: Context): Set<Int> {
        val pads = connected()
        return pads.map { it.id }.toSet() - own(pads, known(c), handheld) + SteamControllers.connected
    }

    /** With only one there, a handheld's is its own: remembered for when there are more. */
    fun learn(c: Context) {
        val one = connected().singleOrNull()?.takeIf { it.external && it.descriptor.isNotEmpty() } ?: return
        if (!handheld) return
        val known = known(c)
        if (one.descriptor !in known) runCatching { file(c).writeText((known + one.descriptor).joinToString("\n")) }
    }
}
