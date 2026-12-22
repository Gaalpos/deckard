package app.deckard.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import org.json.JSONObject
import java.io.File

/** How the built-in player draws the picture: its shader. */
enum class ScreenFilter(val label: String, val about: String) {
    Sharp("Sharp", "Crisp pixels, evenly sized"),
    Smooth("Smooth", "Soft, blended pixels"),
    Crt("CRT", "Scanlines, like a tube TV"),
    Lcd("LCD", "A pixel grid, like a handheld's screen"),
    CurvedCrt("Curved CRT", "Scanlines on a curved tube, darker at the corners"),
    DotMatrix("Dot matrix", "The original Game Boy's green dots"),
    Pocket("Pocket", "The Game Boy Pocket's gray dots"),
    Vivid("Vivid", "Crisp pixels, richer color"),
}

/** How big the picture is. */
enum class Scaling(val label: String, val about: String) {
    Fit("Fit", "As big as it gets, in the game's shape"),
    Integer("Integer", "Whole multiples only: every pixel the same size"),
    Stretch("Stretch", "Fills the screen, out of shape"),
}

/** Artwork around the picture (from The Bezel Project, or your own in Deckard/bezels). */
enum class Bezel(val label: String, val about: String) {
    Off("Off", "Just the game"),
    Console("Console", "The console's artwork around the game"),
    Game("Game art", "Artwork for this game, or the console's"),
}

/** How the DS's two screens share the picture (melonDS DS's screen layouts). */
enum class DsLayout(val label: String, val about: String, val value: String) {
    Stacked("Stacked", "Top screen above the touch screen, like the DS", "top-bottom"),
    SideBySide("Side by side", "Top screen on the left, touch screen on the right", "left-right"),
    LargeTop("Large top", "The top screen big, the touch screen small beside it", "largescreen-top"),
    LargeBottom("Large touch", "The touch screen big, the top screen small beside it", "largescreen-bottom"),
    Hybrid("Hybrid", "The top screen big, both screens small beside it", "hybrid-top"),
    TopOnly("Top only", "Just the top screen; touch needs another layout", "top"),
    BottomOnly("Touch only", "Just the touch screen", "bottom"),
    /** Deckard draws the two screens itself, where [DsScreens] puts them (the core gives them stacked). */
    Custom("Custom 1", "Both screens where you put them", "top-bottom"),
    Custom2("Custom 2", "Your second placement of the screens", "top-bottom"),
    Custom3("Custom 3", "Your third placement of the screens", "top-bottom");

    /** 1, 2 or 3 for the custom layouts, else 0. */
    val slot: Int get() = when (this) { Custom -> 1; Custom2 -> 2; Custom3 -> 3; else -> 0 }
    val isCustom: Boolean get() = slot > 0

    companion object {
        fun custom(slot: Int) = when (slot) { 2 -> Custom2; 3 -> Custom3; else -> Custom }
    }
}

/**
 * One DS screen in the Custom layout: its left and top edges and its width,
 * as fractions of the player's view. The height follows from the width
 * (the DS's 4:3). A width of 0 hides it.
 */
data class ScreenRect(val x: Float, val y: Float, val w: Float) {
    fun toJson(): JSONObject = JSONObject().put("x", x.toDouble()).put("y", y.toDouble()).put("w", w.toDouble())

    companion object {
        fun from(o: JSONObject?): ScreenRect? = o?.let { ScreenRect(it.optDouble("x").toFloat(), it.optDouble("y").toFloat(), it.optDouble("w").toFloat()) }
            ?.takeIf { !it.x.isNaN() && !it.y.isNaN() && !it.w.isNaN() }
    }
}

/** The Custom DS layout: where the top screen and the touch screen go. */
data class DsScreens(val top: ScreenRect, val bottom: ScreenRect) {
    fun toJson(): JSONObject = JSONObject().put("top", top.toJson()).put("bottom", bottom.toJson())

    companion object {
        fun from(o: JSONObject?): DsScreens? {
            val t = ScreenRect.from(o?.optJSONObject("top")) ?: return null
            val b = ScreenRect.from(o?.optJSONObject("bottom")) ?: return null
            return DsScreens(t, b)
        }

        /** Stacked, as big as fits, for a view [w] × [h] pixels: where the Custom layout starts. */
        fun stacked(w: Float, h: Float): DsScreens {
            val sh = minOf(h / 2, w * 0.75f)
            val sw = sh / 0.75f
            val x = (w - sw) / 2 / w
            val top = (h - 2 * sh) / 2
            return DsScreens(ScreenRect(x, top / h, sw / w), ScreenRect(x, (top + sh) / h, sw / w))
        }
    }
}

/**
 * A game's (or a built-in core's) own settings: when [on], they replace the
 * all-games ones for that game (or every game that core plays). Kept while
 * off, so turning them back on brings them back. [s] holds only what they
 * can change (see [PlayerSettings.forGame] and [PlayerSettings.forCore]).
 */
data class GameProfile(val on: Boolean, val s: PlayerSettings)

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

    /**
     * Its button in [core]'s games until another is chosen. A GameCube's L and
     * R are triggers its games can't do without: they get the handheld's, and
     * fast-forward and rewind stay on the menu button's shortcuts.
     */
    fun defaultKeyOn(core: String?): Int? = if (!ownDefaults(core)) defaultKey else when (this) {
        L2 -> KeyEvent.KEYCODE_BUTTON_L2
        R2 -> KeyEvent.KEYCODE_BUTTON_R2
        FastForward, Rewind -> null
        else -> defaultKey
    }

    /** The button's name on the console [core] plays: a PlayStation's shapes, a GameCube's L, R and Z. */
    fun labelOn(core: String?): String = if (core == "dolphin") when (this) {
        L2 -> "L"
        R2 -> "R"
        R -> "Z"
        L3 -> "L without its click"
        R3 -> "R without its click"
        else -> label
    } else if (core != "ppsspp" && core != "pcsx") label else when (this) {
        A -> "Circle"
        B -> "Cross"
        X -> "Triangle"
        Y -> "Square"
        L -> if (core == "pcsx") "L1" else label
        R -> if (core == "pcsx") "R1" else label
        else -> label
    }

    /** Whether [core]'s console has it: a PSP has no L2, R2, L3 or R3; a GameCube no Select and just the three on its shoulders. */
    fun usedBy(core: String?): Boolean = when (core) {
        "ppsspp" -> this !in setOf(L2, R2, L3, R3)
        "dolphin" -> this != L && this != Select
        else -> true
    }

    companion object {
        /** Cores whose usual buttons aren't every core's (see [defaultKeyOn]). */
        fun ownDefaults(core: String?) = core == "dolphin"
    }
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
    ScreenFilter("Next shader", "Sharp, Smooth, CRT, LCD and the rest", KeyEvent.KEYCODE_BUTTON_X),
    SwapScreens("Swap the DS's screens", "The top and touch screens trade places", KeyEvent.KEYCODE_BUTTON_SELECT),
    NextLayout("Next custom DS layout", "Custom 1, 2 and 3 in turn", KeyEvent.KEYCODE_BUTTON_START),
    QuickSettings("Quick settings", "Brightness, volume and the game's profile", KeyEvent.KEYCODE_BUTTON_Y),
    Reset("Reset", "Restarts the game", null),
    Quit("Quit", "Back to Deckard", null),
    // Last: where someone already gave its button to another shortcut, that one keeps it.
    Screenshot("Screenshot", "Saves the game's picture in Pictures/Deckard", KeyEvent.KEYCODE_BUTTON_THUMBR),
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
 * Whether the button guide shows, for every guide on screen: as in the
 * settings last read or written ([PlayerSettings.buttonGuide]), in Deckard
 * and in the player alike.
 */
object ButtonGuide {
    var shown by androidx.compose.runtime.mutableStateOf(true)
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
    /** Artwork around the picture, by system. */
    val bezels: Map<String, Bezel> = emptyMap(),
    /** Physical key for each menu-button shortcut; a missing entry means its default, null means none. */
    val shortcuts: Map<Shortcut, Int?> = emptyMap(),
    /** The DS's screen layout in the built-in melonDS DS. */
    val dsLayout: DsLayout = DsLayout.Stacked,
    /** Where the Custom DS layout puts the screens on a wide view; null until it's first set up. */
    val dsScreens: DsScreens? = null,
    /** The same for a tall view (portrait). */
    val dsScreensTall: DsScreens? = null,
    /** Custom 2 and 3: "2", "2t" (tall), "3", "3t". Custom 1 is [dsScreens] and [dsScreensTall]. */
    val dsMore: Map<String, DsScreens> = emptyMap(),
    /** The player's screen brightness, 0..1; null follows the system's. Every game's: never a game's or an emulator's own. */
    val brightness: Float? = null,
    /** The picture turns with the device (portrait suits the DS's stacked screens). */
    val rotate: Boolean = false,
    /** Two menu buttons (left: the side menu, Home: the quick settings); null follows the controller (see [MenuButtons]). */
    val twoMenuButtons: Boolean? = null,
    /** The face buttons in Deckard: Xbox swaps A with B and X with Y (see [ButtonSwap]). Every game's, never a game's own. */
    val xboxLayout: Boolean = false,
    /** The quick settings' own rows in the chosen order, by [PanelRow] name (see [panelOrder]). Every game's. */
    val panelRowOrder: List<String> = emptyList(),
    /** The quick settings' rows that are hidden, by [PanelRow] name. Every game's. */
    val panelRowsHidden: Set<String> = emptySet(),
    /** The in-game rows ([GameRow]) hidden from the right side menu. */
    val gameRowsHidden: Set<String> = emptySet(),
    /** The emulators' resolution choices stop at the first that fills the screen. */
    val resolutionToScreen: Boolean = true,
    /** The name games show (PSP's nickname); blank: the device's name. */
    val playerName: String = "",
    /** The quick settings panel as square tiles instead of a list. Every game's, never a game's own. */
    val panelTiles: Boolean = true,
    /** The quick settings shortcut also works on Deckard's own screens (Wi-Fi, Bluetooth, brightness, volume). */
    val quickOnHome: Boolean = false,
    /** The button guide along the bottom of Deckard's screens and the menus in games (see [ButtonGuide]). */
    val buttonGuide: Boolean = true,
    /** The left side menu's buttons as tiles instead of a list, on Deckard's screens and in games. */
    val menuTiles: Boolean = false,
    /**
     * The menu button opens the menu and the quick settings together, side by
     * side (L1 and R1 switch between them), instead of the quick settings on
     * their own shortcut. In games and on Deckard's screens.
     */
    val menuTogether: Boolean = true,
    /** With one menu button: holding it in a game opens Deckard's left side menu, as Home does with two. Every game's, never a game's own. */
    val holdForMenu: Boolean = true,
    /** The same two on Deckard's own screens (Settings → Look and feel), apart from games'. */
    val homeTogether: Boolean = false,
    /** With two menu buttons and [homeTogether]: Home (left) opens both instead of Back (right); the other keeps its own side. */
    val togetherOnHome: Boolean = false,
    val homeTiles: Boolean = true,
    /** Games with their own settings, by [gameKey]. */
    val profiles: Map<String, GameProfile> = emptyMap(),
    /** Built-in cores with their own settings (every game they play), by core id. A game's own come before them. */
    val coreProfiles: Map<String, GameProfile> = emptyMap(),
    /** Each built-in core's own options that were changed from the core's default: core id → key → value. */
    val coreOptions: Map<String, Map<String, String>> = emptyMap(),
    /** Achievements pinned over each game while playing: game key → achievement ids (up to 3). */
    val raPins: Map<String, List<Int>> = emptyMap(),
) {
    /** [core]'s option [key] set to [value] (the default [def] isn't kept). */
    fun withCoreOption(core: String, key: String, value: String, def: String): PlayerSettings {
        val m = coreOptions[core].orEmpty().let { if (value == def) it - key else it + (key to value) }
        return copy(coreOptions = if (m.isEmpty()) coreOptions - core else coreOptions + (core to m))
    }

    /** These settings with [core]'s own in place of the all-games ones, when it has them switched on. */
    fun forCore(core: String?): PlayerSettings {
        val p = core?.let { coreProfiles[it] }?.takeIf { it.on }?.s?.keysOn(core) ?: return keysFromAll(core)
        return copy(
            fastForward = p.fastForward, fastForwardSpeed = p.fastForwardSpeed, fastForwardToggle = p.fastForwardToggle,
            rewind = p.rewind, keys = p.keys, shortcuts = p.shortcuts,
            // A core plays several systems (mGBA: Game Boy and GBA): each keeps its own.
            filters = filters + p.filters, scalings = scalings + p.scalings, bezels = bezels + p.bezels,
            dsLayout = p.dsLayout, dsScreens = p.dsScreens, dsScreensTall = p.dsScreensTall, dsMore = p.dsMore,
        )
    }

    /** [core]'s (or its game's) own settings with every button filled in, where [core] has usual ones of its own. */
    fun keysOn(core: String?): PlayerSettings =
        if (!PlayerAction.ownDefaults(core)) this
        else copy(keys = PlayerAction.entries.associateWith { if (keys.containsKey(it)) keys[it] else it.defaultKeyOn(core) })

    /**
     * The all-games buttons for [core]: the ones that were changed, and its
     * own usual ones for the rest. Changing one button writes all of them
     * down, so those still on every core's default don't count as chosen.
     */
    private fun keysFromAll(core: String?): PlayerSettings {
        if (!PlayerAction.ownDefaults(core)) return this
        val s = copy(keys = keys.filter { (a, k) -> k != a.defaultKey }).keysOn(core)
        // The console's own buttons keep theirs before anything it doesn't use.
        return s.copy(keys = oneEach(s.keys, PlayerAction.entries.sortedBy { !it.usedBy(core) }, s::key) { it.defaultKeyOn(core) })
    }

    fun hasCoreProfile(core: String?) = core != null && coreProfiles[core]?.on == true

    /**
     * The settings [game] plays with: its own when it has them on, else its
     * [core]'s when that has them on, else every game's.
     */
    fun forGame(system: String, game: String, core: String? = null): PlayerSettings {
        val base = forCore(core)
        val p = profiles[game]?.takeIf { it.on }?.s?.keysOn(core) ?: return base
        return base.copy(
            fastForward = p.fastForward, fastForwardSpeed = p.fastForwardSpeed, fastForwardToggle = p.fastForwardToggle,
            rewind = p.rewind, keys = p.keys, shortcuts = p.shortcuts,
            filters = base.filters + (system to p.filter(system)), scalings = base.scalings + (system to p.scaling(system)),
            bezels = base.bezels + (system to p.bezel(system)),
            dsLayout = p.dsLayout, dsScreens = p.dsScreens, dsScreensTall = p.dsScreensTall, dsMore = p.dsMore,
        )
    }

    fun hasProfile(game: String) = profiles[game]?.on == true

    /**
     * [change] applied where it belongs: to [game]'s own settings when they're
     * on, else to its [core]'s when those are on, otherwise to the all-games
     * ones. [change] sees the settings in effect.
     */
    fun edit(system: String, game: String, change: (PlayerSettings) -> PlayerSettings, core: String? = null): PlayerSettings {
        val p = profiles[game]
        if (p != null && p.on) return copy(profiles = profiles + (game to p.copy(s = change(forGame(system, game, core)).trimmed(system))))
        val c = core?.let { coreProfiles[it] }
        if (core != null && c != null && c.on) return copy(coreProfiles = coreProfiles + (core to c.copy(s = change(forCore(core)).trimmedCore())))
        return change(this)
    }

    /** [game]'s own settings on or off; the first time, they start as a copy of the ones it plays with now. */
    fun withProfile(system: String, game: String, on: Boolean, core: String? = null): PlayerSettings {
        val p = profiles[game] ?: if (on) GameProfile(true, forCore(core).trimmed(system)) else return this
        return copy(profiles = profiles + (game to p.copy(on = on)))
    }

    /** [game]'s own settings back to a copy of its [core]'s (when on) or every game's. */
    fun resetProfile(system: String, game: String, core: String? = null): PlayerSettings =
        if (profiles.containsKey(game)) copy(profiles = profiles + (game to GameProfile(true, forCore(core).trimmed(system)))) else this

    /** [core]'s own settings on or off; the first time, they start as a copy of the all-games ones. */
    fun withCoreProfile(core: String, on: Boolean): PlayerSettings {
        val p = coreProfiles[core] ?: if (on) GameProfile(true, forCore(core).trimmedCore()) else return this
        return copy(coreProfiles = coreProfiles + (core to p.copy(on = on)))
    }

    /** Just what a game's own settings keep. */
    private fun trimmed(system: String) = copy(
        filters = mapOf(system to filter(system)), scalings = mapOf(system to scaling(system)),
        bezels = mapOf(system to bezel(system)), profiles = emptyMap(), coreProfiles = emptyMap(), coreOptions = emptyMap(), raPins = emptyMap(),
    )

    /** Just what a core's own settings keep (the screen settings of every system, as a core may play several). */
    private fun trimmedCore() = copy(profiles = emptyMap(), coreProfiles = emptyMap(), coreOptions = emptyMap(), raPins = emptyMap())


    fun shortcutKey(s: Shortcut): Int? = if (shortcuts.containsKey(s)) shortcuts[s] else s.defaultKey

    /** The shortcut on [code], if any. */
    fun shortcutFor(code: Int): Shortcut? = Shortcut.entries.firstOrNull { shortcutKey(it) == code }

    /** Where custom layout [slot] (1–3) puts the screens, for a wide or [tall] view; null until it's set up. */
    fun customScreens(slot: Int, tall: Boolean): DsScreens? =
        if (slot <= 1) (if (tall) dsScreensTall else dsScreens) else dsMore["$slot" + if (tall) "t" else ""]

    fun withCustomScreens(slot: Int, tall: Boolean, d: DsScreens): PlayerSettings =
        if (slot <= 1) (if (tall) copy(dsScreensTall = d) else copy(dsScreens = d))
        else copy(dsMore = dsMore + (("$slot" + if (tall) "t" else "") to d))

    /** [s] on [code]; the shortcut that had [code] takes [s]'s old button. */
    fun assignShortcut(s: Shortcut, code: Int): PlayerSettings =
        copy(shortcuts = moved(Shortcut.entries.associateWith { shortcutKey(it) }, s, code))

    /** [s] back on its usual button; the shortcut that had it takes [s]'s old one. */
    fun defaultShortcut(s: Shortcut): PlayerSettings =
        s.defaultKey?.let { assignShortcut(s, it) } ?: copy(shortcuts = shortcuts - s)

    fun key(a: PlayerAction): Int? = if (keys.containsKey(a)) keys[a] else a.defaultKey

    /** Physical key code → bit (a libretro joypad bit, or a hotkey's). Rewind and fast-forward hold no button while they're off. */
    fun keyBits(): Map<Int, Int> = PlayerAction.entries
        .filter { it != PlayerAction.Rewind || rewind }
        .filter { it != PlayerAction.FastForward || fastForward }
        .mapNotNull { a -> key(a)?.let { it to a.bit } }.toMap()

    fun filter(system: String) = filters[system] ?: ScreenFilter.Sharp
    fun scaling(system: String) = scalings[system] ?: Scaling.Fit
    fun bezel(system: String) = bezels[system] ?: Bezel.Off

    /** [a] on [code]; whatever had [code] before takes [a]'s old button, so nothing ends up on two. */
    fun assign(a: PlayerAction, code: Int): PlayerSettings =
        copy(keys = moved(PlayerAction.entries.associateWith { key(it) }, a, code))

    /** [a] back on its usual button; whatever had it takes [a]'s old one. */
    fun assignDefault(a: PlayerAction, core: String? = null): PlayerSettings =
        a.defaultKeyOn(core)?.let { assign(a, it) } ?: copy(keys = keys + (a to null))

    private fun <T> moved(keys: Map<T, Int?>, to: T, code: Int): Map<T, Int?> {
        val old = keys[to]
        return keys.mapValues { (x, k) -> if (x == to) code else if (k == code) old else k }
    }

    /**
     * These settings with no button on two things. Putting a button back on its
     * default used to leave it on whatever else had it too (Circle and Rewind
     * both on A, and the game never saw A). The game's buttons come first; the
     * other gets its usual button if that's free, or none.
     */
    private fun untangled(): PlayerSettings = copy(
        keys = oneEach(keys, PlayerAction.entries, ::key) { it.defaultKey },
        shortcuts = oneEach(shortcuts, Shortcut.entries, ::shortcutKey) { it.defaultKey },
    )

    private fun <T> oneEach(set: Map<T, Int?>, all: List<T>, key: (T) -> Int?, usual: (T) -> Int?): Map<T, Int?> {
        val taken = all.mapNotNull(key).toMutableSet()
        val seen = mutableSetOf<Int>()
        val fixed = all.filter { x -> key(x)?.let { !seen.add(it) } == true }
            .associateWith { x -> usual(x)?.takeIf { taken.add(it) } }
        return set + fixed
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
        .put("bezels", JSONObject().apply { bezels.forEach { (s, b) -> put(s, b.name) } })
        .put("shortcuts", JSONObject().apply { shortcuts.forEach { (a, c) -> put(a.name, c ?: -1) } })
        .put("dsLayout", dsLayout.name)
        .apply { dsScreens?.let { put("dsScreens", it.toJson()) } }
        .apply { dsScreensTall?.let { put("dsScreensTall", it.toJson()) } }
        .put("dsMore", JSONObject().apply { dsMore.forEach { (k, d) -> put(k, d.toJson()) } })
        .apply { brightness?.let { put("brightness", it.toDouble()) } }
        .put("rotate", rotate)
        .put("xbox", xboxLayout)
        .apply { twoMenuButtons?.let { put("twoButtons", it) } }
        .put("panelOrder", org.json.JSONArray(panelRowOrder))
        .put("panelHidden", org.json.JSONArray(panelRowsHidden.toList()))
        .put("gameRowsHidden", org.json.JSONArray(gameRowsHidden.toList()))
        .put("resolutionToScreen", resolutionToScreen)
        .put("playerName", playerName)
        // Saved under new names since tiles became the default (0.17): the old "false" was the old default, not a choice.
        .put("tilesGame", panelTiles)
        .put("quickOnHome", quickOnHome)
        .put("buttonGuide", buttonGuide)
        .put("menuTiles", menuTiles)
        .put("gameMenusTogether", menuTogether)
        .put("holdForMenu", holdForMenu)
        .put("homeTogether", homeTogether)
        .put("togetherOnHome", togetherOnHome)
        .put("tilesHome", homeTiles)
        .put("profiles", JSONObject().apply { profiles.forEach { (g, p) -> put(g, JSONObject().put("on", p.on).put("s", p.s.toJson())) } })
        .put("coreProfiles", JSONObject().apply { coreProfiles.forEach { (c, p) -> put(c, JSONObject().put("on", p.on).put("s", p.s.toJson())) } })
        .put("raPins", JSONObject().apply { raPins.forEach { (g, ids) -> put(g, org.json.JSONArray(ids)) } })
        .put("coreOptions", JSONObject().apply { coreOptions.forEach { (c, m) -> put(c, JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }) } })

    companion object {
        private fun file(context: Context) = File(context.filesDir, "player.json")

        fun load(context: Context): PlayerSettings = runCatching { parse(JSONObject(file(context).readText())) }.getOrDefault(PlayerSettings())
            .also { ButtonGuide.shown = it.buttonGuide }

        private fun parse(j: JSONObject): PlayerSettings =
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
                bezels = enumMap(j.optJSONObject("bezels")) { n -> Bezel.entries.firstOrNull { it.name == n } },
                shortcuts = j.optJSONObject("shortcuts")?.let { o ->
                    o.keys().asSequence().mapNotNull { n ->
                        Shortcut.entries.firstOrNull { it.name == n }?.let { it to o.optInt(n, -1).takeIf { c -> c > 0 } }
                    }.toMap()
                } ?: emptyMap(),
                dsLayout = DsLayout.entries.firstOrNull { it.name == j.optString("dsLayout") } ?: DsLayout.Stacked,
                dsScreens = DsScreens.from(j.optJSONObject("dsScreens")),
                dsScreensTall = DsScreens.from(j.optJSONObject("dsScreensTall")),
                dsMore = j.optJSONObject("dsMore")?.let { o ->
                    o.keys().asSequence().mapNotNull { k -> DsScreens.from(o.optJSONObject(k))?.let { k to it } }.toMap()
                } ?: emptyMap(),
                brightness = j.optDouble("brightness").takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.02f, 1f),
                rotate = j.optBoolean("rotate", false),
                xboxLayout = j.optBoolean("xbox", false),
                twoMenuButtons = if (j.has("twoButtons")) j.optBoolean("twoButtons") else null,
                panelRowOrder = j.optJSONArray("panelOrder")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                panelRowsHidden = j.optJSONArray("panelHidden")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                resolutionToScreen = j.optBoolean("resolutionToScreen", true),
                playerName = j.optString("playerName", ""),
                gameRowsHidden = j.optJSONArray("gameRowsHidden")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                panelTiles = j.optBoolean("tilesGame", true),
                quickOnHome = j.optBoolean("quickOnHome", false),
                buttonGuide = j.optBoolean("buttonGuide", true),
                menuTiles = j.optBoolean("menuTiles", false),
                // Not the old "menuTogether": it was always written, so its false says nothing of what was chosen.
                menuTogether = j.optBoolean("gameMenusTogether", true),
                // Until home had its own: as games had them.
                holdForMenu = j.optBoolean("holdForMenu", true),
                homeTogether = j.optBoolean("homeTogether", j.optBoolean("menuTogether", false)),
                homeTiles = j.optBoolean("tilesHome", true),
                togetherOnHome = j.optBoolean("togetherOnHome", false),
                profiles = j.optJSONObject("profiles")?.let { o ->
                    o.keys().asSequence().mapNotNull { g ->
                        o.optJSONObject(g)?.let { p -> g to GameProfile(p.optBoolean("on", true), parse(p.optJSONObject("s") ?: JSONObject())) }
                    }.toMap()
                } ?: emptyMap(),
                coreProfiles = j.optJSONObject("coreProfiles")?.let { o ->
                    o.keys().asSequence().mapNotNull { c ->
                        o.optJSONObject(c)?.let { p -> c to GameProfile(p.optBoolean("on", true), parse(p.optJSONObject("s") ?: JSONObject())) }
                    }.toMap()
                } ?: emptyMap(),
                raPins = j.optJSONObject("raPins")?.let { o ->
                    o.keys().asSequence().mapNotNull { g ->
                        o.optJSONArray(g)?.let { a -> g to (0 until a.length()).map { a.optInt(it) }.filter { it > 0 } }
                    }.filter { it.second.isNotEmpty() }.toMap()
                } ?: emptyMap(),
                coreOptions = j.optJSONObject("coreOptions")?.let { o ->
                    o.keys().asSequence().mapNotNull { c ->
                        o.optJSONObject(c)?.let { m -> c to m.keys().asSequence().associateWith { m.optString(it) } }
                    }.toMap()
                } ?: emptyMap(),
            ).untangled()

        /** A game's key for [PlayerSettings.profiles]: its system and file name. */
        fun gameKey(system: String, rom: String) = "$system/" + File(rom).nameWithoutExtension

        /** Reads, changes and writes back in one go (through a temporary file, so it's never half written). */
        @Synchronized
        fun update(context: Context, change: (PlayerSettings) -> PlayerSettings): PlayerSettings {
            val next = change(load(context))
            val f = file(context)
            val tmp = File(f.path + ".tmp")
            tmp.writeText(next.toJson().toString())
            tmp.renameTo(f)
            ButtonGuide.shown = next.buttonGuide
            return next
        }

        private fun <T> enumMap(o: JSONObject?, parse: (String) -> T?): Map<String, T> =
            o?.keys()?.asSequence()?.mapNotNull { s -> parse(o.optString(s))?.let { s to it } }?.toMap() ?: emptyMap()
    }
}
