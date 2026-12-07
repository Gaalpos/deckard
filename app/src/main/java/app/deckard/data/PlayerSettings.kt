package app.deckard.data

import android.content.Context
import android.view.KeyEvent
import org.json.JSONObject
import java.io.File

/** How the built-in player draws the picture. */
enum class ScreenFilter(val label: String, val about: String) {
    Sharp("Sharp", "Crisp pixels, evenly sized"),
    Smooth("Smooth", "Soft, blended pixels"),
    Crt("CRT", "Scanlines, like a tube TV"),
    Lcd("LCD", "A pixel grid, like a handheld's screen"),
}

/** How big the picture is. */
enum class Scaling(val label: String, val about: String) {
    Fit("Fit", "As big as it gets, in the game's shape"),
    Integer("Integer", "Whole multiples only: every pixel the same size"),
    Stretch("Stretch", "Fills the screen, out of shape"),
}

/**
 * What a button does in the built-in player: a game button (a libretro
 * joypad bit) or one of the player's hotkeys. The D-pad isn't remappable.
 */
enum class PlayerAction(val label: String, val bit: Int, val defaultKey: Int?) {
    A("A", 8, KeyEvent.KEYCODE_BUTTON_A),
    B("B", 0, KeyEvent.KEYCODE_BUTTON_B),
    X("X", 9, KeyEvent.KEYCODE_BUTTON_X),
    Y("Y", 1, KeyEvent.KEYCODE_BUTTON_Y),
    L("L", 10, KeyEvent.KEYCODE_BUTTON_L1),
    R("R", 11, KeyEvent.KEYCODE_BUTTON_R1),
    Select("Select", 2, KeyEvent.KEYCODE_BUTTON_SELECT),
    Start("Start", 3, KeyEvent.KEYCODE_BUTTON_START),
    L2("L2", 12, null),
    R2("R2", 13, null),
    L3("L3", 14, KeyEvent.KEYCODE_BUTTON_THUMBL),
    R3("R3", 15, KeyEvent.KEYCODE_BUTTON_THUMBR),
    FastForward("Fast-forward", BIT_FAST_FORWARD, KeyEvent.KEYCODE_BUTTON_R2),
    Rewind("Rewind", BIT_REWIND, KeyEvent.KEYCODE_BUTTON_L2);

    val hotkey get() = bit >= 16
}

/**
 * What the menu button (the round button under a Retroid Classic's screen)
 * does when held with another button. A press on its own opens the menu.
 */
enum class Shortcut(val label: String, val about: String, val defaultKey: Int?) {
    SaveState("Save state", "Saves exactly where you are", KeyEvent.KEYCODE_BUTTON_R1),
    LoadState("Load state", "Back to the saved state", KeyEvent.KEYCODE_BUTTON_L1),
    FastForward("Fast-forward", "On, and again for off", KeyEvent.KEYCODE_BUTTON_R2),
    Rewind("Rewind", "While both are held", KeyEvent.KEYCODE_BUTTON_L2),
    ScreenFilter("Next screen filter", "Sharp, Smooth, CRT, LCD", KeyEvent.KEYCODE_BUTTON_X),
    Reset("Reset", "Restarts the game", null),
    Quit("Quit", "Back to Deckard", null),
}

/**
 * The menu button: Android's Back key coming from the handheld's own
 * controller (not a swipe, and not the Back that B also makes), or a pad's
 * Mode button.
 */
fun isMenuButton(e: KeyEvent): Boolean = when (e.keyCode) {
    KeyEvent.KEYCODE_BUTTON_MODE -> true
    KeyEvent.KEYCODE_BACK -> e.scanCode == 158 && e.flags and KeyEvent.FLAG_FALLBACK == 0 &&
        e.device?.let { !it.isVirtual && it.sources and android.view.InputDevice.SOURCE_GAMEPAD == android.view.InputDevice.SOURCE_GAMEPAD } == true
    else -> false
}

const val BIT_FAST_FORWARD = 16
const val BIT_REWIND = 17

/** A controller button's name, as printed on a Retroid-style pad. */
fun keyName(code: Int?): String = when (code) {
    null -> "Not set"
    KeyEvent.KEYCODE_BUTTON_A -> "A"
    KeyEvent.KEYCODE_BUTTON_B -> "B"
    KeyEvent.KEYCODE_BUTTON_X -> "X"
    KeyEvent.KEYCODE_BUTTON_Y -> "Y"
    KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
    KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
    KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
    KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
    KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
    KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
    KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
    KeyEvent.KEYCODE_BUTTON_START -> "Start"
    KeyEvent.KEYCODE_BUTTON_MODE -> "Home"
    else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").removePrefix("BUTTON_").lowercase().replaceFirstChar { it.uppercase() }
}

/**
 * The built-in player's settings. They live in their own file, read fresh
 * every time, because two processes use them: the player (which changes
 * the screen filter from its menu) and Deckard's Settings. SharedPreferences
 * would keep a copy in each and one would overwrite the other.
 */
data class PlayerSettings(
    /** Off: the fast-forward button and shortcut do nothing. */
    val fastForward: Boolean = true,
    /** Speed while fast-forwarding: 2, 3 or 4 times. */
    val fastForwardSpeed: Int = 3,
    /** The button switches fast-forward on and off, instead of only while held. */
    val fastForwardToggle: Boolean = false,
    val rewind: Boolean = true,
    /** Closing a game keeps where it was, and starting it again goes back there. */
    val resume: Boolean = true,
    /** The frame Super Game Boy games draw around the picture (Game Boy, in mGBA). */
    val sgbBorders: Boolean = false,
    /** Physical key code for each action; a missing entry means its default, null means none. */
    val keys: Map<PlayerAction, Int?> = emptyMap(),
    val filters: Map<String, ScreenFilter> = emptyMap(),
    val scalings: Map<String, Scaling> = emptyMap(),
    /** Physical key for each menu-button shortcut; a missing entry means its default, null means none. */
    val shortcuts: Map<Shortcut, Int?> = emptyMap(),
) {
    fun shortcutKey(s: Shortcut): Int? = if (shortcuts.containsKey(s)) shortcuts[s] else s.defaultKey

    /** The shortcut on [code], if any. */
    fun shortcutFor(code: Int): Shortcut? = Shortcut.entries.firstOrNull { shortcutKey(it) == code }

    /** [s] on [code]; the shortcut that had [code] takes [s]'s old button. */
    fun assignShortcut(s: Shortcut, code: Int): PlayerSettings {
        val old = shortcutKey(s)
        val m = Shortcut.entries.associateWith { shortcutKey(it) }.toMutableMap()
        Shortcut.entries.filter { it != s && m[it] == code }.forEach { m[it] = old }
        m[s] = code
        return copy(shortcuts = m)
    }

    fun key(a: PlayerAction): Int? = if (keys.containsKey(a)) keys[a] else a.defaultKey

    /** Physical key code → bit (a libretro joypad bit, or a hotkey's). */
    fun keyBits(): Map<Int, Int> = PlayerAction.entries.mapNotNull { a -> key(a)?.let { it to a.bit } }.toMap()

    fun filter(system: String) = filters[system] ?: ScreenFilter.Sharp
    fun scaling(system: String) = scalings[system] ?: Scaling.Fit

    /** [a] on [code]; whatever had [code] before takes [a]'s old button, so nothing ends up on two. */
    fun assign(a: PlayerAction, code: Int): PlayerSettings {
        val old = key(a)
        val m = PlayerAction.entries.associateWith { key(it) }.toMutableMap()
        PlayerAction.entries.filter { it != a && m[it] == code }.forEach { m[it] = old }
        m[a] = code
        return copy(keys = m)
    }

    fun toJson(): JSONObject = JSONObject()
        .put("ff", fastForward)
        .put("ffSpeed", fastForwardSpeed)
        .put("ffToggle", fastForwardToggle)
        .put("rewind", rewind)
        .put("resume", resume)
        .put("sgb", sgbBorders)
        .put("keys", JSONObject().apply { keys.forEach { (a, c) -> put(a.name, c ?: -1) } })
        .put("filters", JSONObject().apply { filters.forEach { (s, f) -> put(s, f.name) } })
        .put("scalings", JSONObject().apply { scalings.forEach { (s, f) -> put(s, f.name) } })
        .put("shortcuts", JSONObject().apply { shortcuts.forEach { (a, c) -> put(a.name, c ?: -1) } })

    companion object {
        private fun file(context: Context) = File(context.filesDir, "player.json")

        fun load(context: Context): PlayerSettings = runCatching {
            val j = JSONObject(file(context).readText())
            PlayerSettings(
                fastForward = j.optBoolean("ff", true),
                fastForwardSpeed = j.optInt("ffSpeed", 3).coerceIn(2, 4),
                fastForwardToggle = j.optBoolean("ffToggle", false),
                rewind = j.optBoolean("rewind", true),
                resume = j.optBoolean("resume", true),
                sgbBorders = j.optBoolean("sgb", false),
                keys = j.optJSONObject("keys")?.let { o ->
                    o.keys().asSequence().mapNotNull { n ->
                        PlayerAction.entries.firstOrNull { it.name == n }?.let { it to o.optInt(n, -1).takeIf { c -> c > 0 } }
                    }.toMap()
                } ?: emptyMap(),
                filters = enumMap(j.optJSONObject("filters")) { n -> ScreenFilter.entries.firstOrNull { it.name == n } },
                scalings = enumMap(j.optJSONObject("scalings")) { n -> Scaling.entries.firstOrNull { it.name == n } },
                shortcuts = j.optJSONObject("shortcuts")?.let { o ->
                    o.keys().asSequence().mapNotNull { n ->
                        Shortcut.entries.firstOrNull { it.name == n }?.let { it to o.optInt(n, -1).takeIf { c -> c > 0 } }
                    }.toMap()
                } ?: emptyMap(),
            )
        }.getOrDefault(PlayerSettings())

        /** Reads, changes and writes back in one go (through a temporary file, so it's never half written). */
        @Synchronized
        fun update(context: Context, change: (PlayerSettings) -> PlayerSettings): PlayerSettings {
            val next = change(load(context))
            val f = file(context)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(next.toJson().toString())
            tmp.renameTo(f)
            return next
        }

        private fun <T> enumMap(o: JSONObject?, parse: (String) -> T?): Map<String, T> =
            o?.keys()?.asSequence()?.mapNotNull { s -> parse(o.optString(s))?.let { s to it } }?.toMap() ?: emptyMap()
    }
}
