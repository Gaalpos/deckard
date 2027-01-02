package app.deckard.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.pm.ActivityInfo
import android.view.KeyEvent
import app.deckard.tr
import org.json.JSONObject
import java.io.File

/** How the built-in player draws the picture: its shader. In the same order as kFilters in player.cpp. */
enum class ScreenFilter(val label: String, val about: String) {
    Sharp(tr("Sharp"), tr("Crisp pixels, evenly sized")),
    Smooth(tr("Smooth"), tr("Soft, blended pixels")),
    Crt("CRT", tr("Scanlines, like a tube TV")),
    Lcd("LCD", tr("A pixel grid, like a handheld's screen")),
    CurvedCrt(tr("Curved CRT"), tr("Scanlines on a curved tube, darker at the corners")),
    DotMatrix(tr("Dot matrix"), tr("The original Game Boy's green dots")),
    Pocket("Pocket", tr("The Game Boy Pocket's gray dots")),
    Vivid(tr("Vivid"), tr("Crisp pixels, richer color")),
    Scanlines(tr("Scanlines"), tr("Dark lines only, with no color mask")),
    Trinitron("Trinitron", tr("Unbroken stripes of color and thin lines, like Sony's tubes")),
    Arcade(tr("Arcade"), tr("An arcade monitor's short stripes, strong lines and glow")),
    Composite(tr("Composite"), tr("The yellow cable: smeared color, blended dithering")),
    Rounded(tr("Rounded"), tr("Pixel art with its corners smoothed")),
    Sharpen(tr("Sharpen"), tr("More detail in 3D games")),
    Gba("GBA", tr("The first Game Boy Advance's muted colors and grid")),
    Gbc("GBC", tr("The Game Boy Color's softer colors and grid")),
}

/** Systems whose games read an analog stick: there the left stick is a stick, not the D-pad. */
val ANALOG_SYSTEMS = setOf("n64", "psp", "psx", "gc")

/** How big the picture is. */
enum class Scaling(val label: String, val about: String) {
    Fit(tr("Fit"), tr("As big as it gets, in the game's shape")),
    Integer(tr("Integer"), tr("Whole multiples only: every pixel the same size")),
    Stretch(tr("Stretch"), tr("Fills the screen, out of shape")),
}

/** Artwork around the picture (from The Bezel Project, or your own in Deckard/bezels). */
enum class Bezel(val label: String, val about: String) {
    Off(tr("Off"), tr("Just the game")),
    Console(tr("Console"), tr("The console's artwork around the game")),
    Game(tr("Game art"), tr("Artwork for this game, or the console's")),
}

/** How the DS's two screens share the picture (melonDS DS's screen layouts). */
enum class DsLayout(val label: String, val about: String, val value: String) {
    Stacked(tr("Stacked"), tr("Top screen above the touch screen, like the DS"), "top-bottom"),
    SideBySide(tr("Side by side"), tr("Top screen on the left, touch screen on the right"), "left-right"),
    LargeTop(tr("Large top"), tr("The top screen big, the touch screen small beside it"), "largescreen-top"),
    LargeBottom(tr("Large touch"), tr("The touch screen big, the top screen small beside it"), "largescreen-bottom"),
    Hybrid(tr("Hybrid"), tr("The top screen big, both screens small beside it"), "hybrid-top"),
    TopOnly(tr("Top only"), tr("Just the top screen; touch needs another layout"), "top"),
    BottomOnly(tr("Touch only"), tr("Just the touch screen"), "bottom"),
    /** Deckard draws the two screens itself, where [DsScreens] puts them (the core gives them stacked). */
    Custom(tr("Custom 1"), tr("Both screens where you put them"), "top-bottom"),
    Custom2(tr("Custom 2"), tr("Your second placement of the screens"), "top-bottom"),
    Custom3(tr("Custom 3"), tr("Your third placement of the screens"), "top-bottom");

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
enum class PlayerAction(
    val label: String,
    val bit: Int,
    val defaultKey: Int?,
    /** Its button once shortcuts are turned on ([PlayerSettings.withShortcuts]). */
    val suggestedKey: Int? = defaultKey,
) {
    A("A", 8, KeyEvent.KEYCODE_BUTTON_A),
    B("B", 0, KeyEvent.KEYCODE_BUTTON_B),
    X("X", 9, KeyEvent.KEYCODE_BUTTON_X),
    Y("Y", 1, KeyEvent.KEYCODE_BUTTON_Y),
    L("L", 10, KeyEvent.KEYCODE_BUTTON_L1),
    R("R", 11, KeyEvent.KEYCODE_BUTTON_R1),
    Select("Select", 2, KeyEvent.KEYCODE_BUTTON_SELECT),
    Start("Start", 3, KeyEvent.KEYCODE_BUTTON_START),
    L2("L2", 12, KeyEvent.KEYCODE_BUTTON_L2),
    R2("R2", 13, KeyEvent.KEYCODE_BUTTON_R2),
    L3("L3", 14, KeyEvent.KEYCODE_BUTTON_THUMBL),
    R3("R3", 15, KeyEvent.KEYCODE_BUTTON_THUMBR),
    FastForward(tr("Fast-forward"), BIT_FAST_FORWARD, null, KeyEvent.KEYCODE_BUTTON_R2),
    Rewind(tr("Rewind"), BIT_REWIND, null, KeyEvent.KEYCODE_BUTTON_L2);

    val hotkey get() = bit >= 16

    /**
     * Its button in [core]'s games until another is chosen. A GameCube's L and
     * R are triggers its games can't do without: they keep the handheld's even with
     * shortcuts on, and fast-forward and rewind stay on the menu button's.
     * WideDS has the touch screen and the second screen on them.
     */
    fun defaultKeyOn(core: String?): Int? = if (!ownDefaults(core)) defaultKey else when (this) {
        L2 -> KeyEvent.KEYCODE_BUTTON_L2
        R2 -> KeyEvent.KEYCODE_BUTTON_R2
        FastForward, Rewind -> null
        else -> defaultKey
    }

    /** The button's name on the console [core] plays: a PlayStation's shapes, a GameCube's L, R and Z, a Mega Drive's six (and a Master System's 1 and 2), a PC Engine's I to VI, a WonderSwan's second pad. */
    fun labelOn(core: String?): String = if (core == "dolphin") when (this) {
        L2 -> "L"
        R2 -> "R"
        R -> "Z"
        L3 -> tr("L without its click")
        R3 -> tr("R without its click")
        else -> label
    } else if (core == "blastem") when (this) {
        Y -> "A"
        B -> "B / 1"
        A -> "C / 2"
        L -> "X"
        X -> "Y"
        R -> "Z"
        Select -> "Mode"
        Start -> tr("Start / Pause")
        else -> label
    } else if (core == "pcefast") when (this) {
        A -> "I"
        B -> "II"
        Y -> "III"
        X -> "IV"
        L -> "V"
        R -> "VI"
        L2 -> tr("2 or 6 buttons")
        Start -> "Run"
        else -> label
    } else if (core == "ngp") when (this) {
        A -> "B"
        B -> "A"
        Start -> "Option"
        else -> label
    } else if (core == "wswan") when (this) {
        R2 -> "Y ▲"
        R -> "Y ▶"
        L2 -> "Y ▼"
        L -> "Y ◀"
        Select -> tr("Turn the screen")
        else -> label
    } else if (core == "mgba") when (this) {
        X -> "Turbo A"
        Y -> "Turbo B"
        L2 -> "Turbo L"
        R2 -> "Turbo R"
        else -> label
    } else if (core == "fceumm") when (this) {
        X -> "Turbo A"
        Y -> "Turbo B"
        L -> tr("Turn the disk over")
        R -> tr("Take the disk out or put it in")
        else -> label
    } else if (core == "melondsds") when (this) {
        L2 -> tr("Slower or faster pointer")
        R2 -> tr("Touch at the pointer")
        L3 -> tr("Microphone")
        else -> label
    } else if (core == "wideds") when (this) {
        L2 -> tr("Second screen: small, large or alone")
        R2 -> tr("Touch at the pointer")
        L3 -> tr("Microphone")
        else -> label
    } else if (core == "joey64") when (this) {
        L2 -> "Z"
        else -> label
    } else if (core != "ppsspp" && core != "pcsx") label else when (this) {
        A -> tr("Circle")
        B -> tr("Cross")
        X -> tr("Triangle")
        Y -> tr("Square")
        L -> if (core == "pcsx") "L1" else label
        R -> if (core == "pcsx") "R1" else label
        else -> label
    }

    /**
     * Whether [core] does something with it, in [system]'s games when it's known (a core may play several): a PSP has
     * no L2, R2, L3 or R3; a GameCube no Select and just the three on its shoulders; a Game Boy no L or R.
     */
    fun usedBy(core: String?, system: String? = null): Boolean = when (core) {
        "fceumm" -> this in setOf(A, B, X, Y, Select, Start) || system != "nes" && (this == L || this == R)   // the FDS's disk
        "mgba" -> this !in setOf(L3, R3) && (system != "gb" && system != "gbc" || this !in setOf(L, R, L2, R2))
        "mesens" -> this !in setOf(L2, R2, L3, R3)
        "melondsds", "wideds" -> this != R3
        "joey64" -> this != L3 && this != R3
        "ppsspp" -> this !in setOf(L2, R2, L3, R3)
        "dolphin" -> this != L && this != Select
        "blastem" -> if (system in setOf("mastersystem", "gamegear", "sg-1000")) this in setOf(A, B, Start) else this !in setOf(L2, R2, L3, R3)
        "pcefast" -> this !in setOf(R2, L3, R3)
        "ngp" -> this in setOf(A, B, Start)
        "wswan" -> this !in setOf(L3, R3)   // X and Y in the games played upright
        else -> true
    }

    companion object {
        /** Cores whose usual buttons aren't every core's (see [defaultKeyOn]). */
        fun ownDefaults(core: String?) = core == "dolphin" || core == "wideds"

        /** Whether [core]'s states are small enough to keep the last seconds in memory. */
        fun canRewind(core: String?) = core != "wideds"
    }
}

/**
 * What the menu button (the round button under a Retroid Classic's screen)
 * does when held with another button. A press on its own opens the menu. Only the
 * quick settings have a button at first; the rest get [suggestedKey] when
 * shortcuts are turned on (at setup, or in Settings → Emulation → Controls).
 */
enum class Shortcut(val label: String, val about: String, val suggestedKey: Int?) {
    SaveState(tr("Save state"), tr("Saves exactly where you are"), KeyEvent.KEYCODE_BUTTON_R1),
    LoadState(tr("Load state"), tr("Back to the saved state"), KeyEvent.KEYCODE_BUTTON_L1),
    FastForward(tr("Fast-forward"), tr("On, and again for off"), KeyEvent.KEYCODE_BUTTON_R2),
    Rewind(tr("Rewind"), tr("While both are held"), KeyEvent.KEYCODE_BUTTON_L2),
    ScreenFilter(tr("Next shader"), tr("Sharp, Smooth, CRT, LCD and the rest"), KeyEvent.KEYCODE_BUTTON_X),
    SwapScreens(tr("Swap the DS's screens"), tr("The top and touch screens trade places"), KeyEvent.KEYCODE_BUTTON_SELECT),
    NextLayout(tr("Next custom DS layout"), tr("Custom 1, 2 and 3 in turn"), KeyEvent.KEYCODE_BUTTON_START),
    QuickSettings(tr("Quick settings"), tr("Brightness, volume and the game's profile"), KeyEvent.KEYCODE_BUTTON_Y),
    Reset(tr("Reset"), tr("Restarts the game"), null),
    Quit(tr("Quit"), tr("Back to Deckard"), null),
    // Last: where someone already gave its button to another shortcut, that one keeps it.
    Screenshot(tr("Screenshot"), tr("Saves the game's picture: see it in Deckard's Screenshots"), KeyEvent.KEYCODE_BUTTON_THUMBR),
    Performance(tr("Performance overlay"), tr("Frames per second and more: on, and again for off"), null);

    val defaultKey: Int? get() = if (this == QuickSettings) suggestedKey else null

    /** Whether it does anything in [core]'s games: two are only for the DS's screens on melonDS DS. */
    fun usedBy(core: String?) = core == null || (core == "melondsds" || this != SwapScreens && this != NextLayout) && (this != Rewind || PlayerAction.canRewind(core))
}

/** How much the performance overlay shows; each has everything the one before has. */
enum class PerfLevel(val label: String, val about: String) {
    Fps("FPS", tr("Just the frames per second")),
    Basic(tr("Basic"), tr("FPS, the game's speed and the time between frames")),
    Detailed(tr("Detailed"), tr("Basic, with processor, graphics, battery and temperature")),
    Full(tr("Full"), tr("Detailed, with 1% low, power, memory, picture size and a graph")),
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
    null -> tr("Not set")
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
    KeyEvent.KEYCODE_BUTTON_MODE -> tr("Home")
    else -> SteamControllers.nameOf(code) ?: KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").removePrefix("BUTTON_").lowercase().replaceFirstChar { it.uppercase() }
}

/** Several buttons that do the same: "A or R2". */
fun keyNames(codes: List<Int>): String = if (codes.isEmpty()) keyName(null) else codes.joinToString(" or ") { keyName(it) }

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
    /** More buttons that do the same as an action's own ([keys]). No button is ever on two actions. */
    val extraKeys: Map<PlayerAction, List<Int>> = emptyMap(),
    /** PSP: the right stick, which its games don't have, works as the D-pad. */
    val rightStickDpad: Boolean = false,
    /** The left stick works as the D-pad too, on systems whose controllers had no stick ([ANALOG_SYSTEMS] are the others). */
    val leftStickDpad: Boolean = true,
    /** The controller shakes when the game says so ([app.deckard.player.Rumble]). */
    val rumble: Boolean = true,
    /** Which controller is whose, in games for two. Every game's, never a game's own. */
    val players: Players = Players.Auto,
    /** Talk to a 2026 Steam Controller ([SteamControllers]). Every game's, never a game's own. */
    val steamController: Boolean = true,
    /** Buttons on the back, by [BackButtons.code], and what each does (null: nothing). Every game's, never a game's own. */
    val backButtons: Map<Int, BackTarget?> = emptyMap(),
    /**
     * Shortcuts someone made: a button, or several held together (sorted, by [BackButtons.code] or key code),
     * and what it does instead (null: nothing). A game's own or its emulator's, before [backButtons].
     */
    val custom: Map<List<Int>, BackTarget?> = emptyMap(),
    /** The joystick lights while the game plays: only ever a game's own; null follows the usual ones. */
    val lights: StickLights.Look? = null,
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
    /** The screen's brightness and the volume (0..1) while the game plays: only ever a game's own; null follows the usual ones. */
    val gameBrightness: Float? = null,
    val gameVolume: Float? = null,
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
    /** How the game is running, in a corner while it plays: on or off, how much, and which corner. Every game's. */
    val perfOverlay: Boolean = false,
    val perfLevel: PerfLevel = PerfLevel.Fps,
    val perfRight: Boolean = false,
    /** Where notices show over a game, and an earned achievement's sound. Every game's. */
    val noticePlace: NoticePlace = NoticePlace.Top,
    val unlockSound: UnlockSound = UnlockSound.Chime,
    /** Black between pictures, on a screen fast enough for it ([BlackFrames]). Every game's. */
    val blackFrames: Boolean = false,
    /** The name games show (PSP's nickname); blank: the device's name. */
    val playerName: String = "",
    /** The quick settings panel as square tiles instead of a list. Every game's, never a game's own. */
    val panelTiles: Boolean = true,
    /** The quick settings shortcut also works on Deckard's own screens (Wi-Fi, Bluetooth, brightness, volume). */
    val quickOnHome: Boolean = false,
    /** The button guide along the bottom of Deckard's screens and the menus in games (see [ButtonGuide]). */
    val buttonGuide: Boolean = true,
    /** The left side menu's buttons as tiles instead of a list, on Deckard's screens and over a game. */
    val menuTiles: Boolean = false,
    /** The same for a game's own menu (Resume, Save state, Emulator settings…). Every game's, never a game's own. */
    val gameMenuTiles: Boolean = false,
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
    /** The emulators' options that each game keeps for itself ([CoreOptions.perGame]): [gameKey] → key → value. */
    val gameOptions: Map<String, Map<String, String>> = emptyMap(),
    /** Achievements pinned over each game while playing: game key → achievement ids (up to 3). */
    val raPins: Map<String, List<Int>> = emptyMap(),
) {
    /** [core]'s option [key] set to [value] (the default [def] isn't kept). */
    fun withCoreOption(core: String, key: String, value: String, def: String): PlayerSettings {
        val m = coreOptions[core].orEmpty().let { if (value == def) it - key else it + (key to value) }
        return copy(coreOptions = if (m.isEmpty()) coreOptions - core else coreOptions + (core to m))
    }

    /** [game]'s own option [key] set to [value] (the default [def] isn't kept). */
    fun withGameOption(game: String, key: String, value: String, def: String): PlayerSettings {
        val m = gameOptions[game].orEmpty().let { if (value == def) it - key else it + (key to value) }
        return copy(gameOptions = if (m.isEmpty()) gameOptions - game else gameOptions + (game to m))
    }

    /** These settings with [core]'s own in place of the all-games ones, when it has them switched on. */
    fun forCore(core: String?): PlayerSettings {
        val p = core?.let { coreProfiles[it] }?.takeIf { it.on }?.s?.keysOn(core) ?: return keysFromAll(core)
        return copy(
            fastForward = p.fastForward, fastForwardSpeed = p.fastForwardSpeed, fastForwardToggle = p.fastForwardToggle,
            rewind = p.rewind, keys = p.keys, extraKeys = p.extraKeys, rightStickDpad = p.rightStickDpad, leftStickDpad = p.leftStickDpad, rumble = p.rumble, shortcuts = p.shortcuts, custom = p.custom,
            // A core plays several systems (mGBA: Game Boy and GBA): each keeps its own.
            filters = filters + p.filters, scalings = scalings + p.scalings, bezels = bezels + p.bezels,
            dsLayout = p.dsLayout, dsScreens = p.dsScreens, dsScreensTall = p.dsScreensTall, dsMore = p.dsMore,
        )
    }

    /** [core]'s (or its game's) own settings with every button filled in, where [core] has usual ones of its own. */
    fun keysOn(core: String?): PlayerSettings =
        if (!PlayerAction.ownDefaults(core)) this
        else copy(keys = PlayerAction.entries.associateWith { if (keys.containsKey(it)) keys[it] else it.defaultKeyOn(core) }).tidied()

    /**
     * The all-games buttons for [core]: the ones that were changed, and its
     * own usual ones for the rest. Changing one button writes all of them
     * down, so those still on every core's default don't count as chosen.
     */
    private fun keysFromAll(core: String?): PlayerSettings {
        if (!PlayerAction.ownDefaults(core)) return this
        val s = copy(keys = keys.filter { (a, k) ->
            // L2 and R2 without a button gave it to rewind and fast-forward: not here.
            k != a.defaultKey && k != a.suggestedKey && !(k == null && (a == PlayerAction.L2 || a == PlayerAction.R2))
        }).keysOn(core)
        // The console's own buttons keep theirs before anything it doesn't use.
        return s.copy(keys = oneEach(s.keys, PlayerAction.entries.sortedBy { !it.usedBy(core) }, s::key) { it.defaultKeyOn(core) }).tidied()
    }

    /** [rightStickDpad] on [core]'s own settings when they're on, else on every game's. */
    fun setRightStickDpad(core: String, on: Boolean): PlayerSettings {
        val p = coreProfiles[core]?.takeIf { it.on } ?: return copy(rightStickDpad = on)
        return copy(coreProfiles = coreProfiles + (core to p.copy(s = p.s.copy(rightStickDpad = on))))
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
            rewind = p.rewind, keys = p.keys, extraKeys = p.extraKeys, rightStickDpad = p.rightStickDpad, leftStickDpad = p.leftStickDpad, rumble = p.rumble, shortcuts = p.shortcuts, custom = p.custom, lights = p.lights,
            gameBrightness = p.gameBrightness, gameVolume = p.gameVolume,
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

    /** [change] on [core]'s own settings, turned on for it if they weren't: speed and buttons, which are else every game's. */
    fun editCore(core: String, change: (PlayerSettings) -> PlayerSettings): PlayerSettings =
        withOwnCore(core).edit("", "", change, core)

    /**
     * [core]'s own settings on because one of them is about to change: they start as the ones its
     * games play with now, not as an older copy switched off before, so nothing else changes.
     */
    fun withOwnCore(core: String): PlayerSettings =
        if (hasCoreProfile(core)) this else copy(coreProfiles = coreProfiles + (core to GameProfile(true, forCore(core).trimmedCore())))

    /** Everything about [core] back to the defaults: its options, its own settings and the screen of [systems], the ones it plays. */
    fun resetCore(core: String, systems: List<String>): PlayerSettings = copy(
        coreOptions = coreOptions - core, coreProfiles = coreProfiles - core,
        filters = filters - systems.toSet(), scalings = scalings - systems.toSet(), bezels = bezels - systems.toSet(),
        dsLayout = if (core == "melondsds") DsLayout.Stacked else dsLayout,
        sgbBorders = if ("gb" in systems) false else sgbBorders,
        rightStickDpad = if ("psp" in systems) false else rightStickDpad,
    )

    /** Fast-forward's choices, [by] steps on: off, 2×, 3×, 4×. */
    fun stepFastForward(by: Int): PlayerSettings {
        val now = if (fastForward) fastForwardSpeed - 1 else 0
        val next = Math.floorMod(now + by, 4)
        return if (next == 0) copy(fastForward = false) else copy(fastForward = true, fastForwardSpeed = next + 1)
    }

    /** Just what a game's own settings keep. */
    private fun trimmed(system: String) = copy(
        filters = mapOf(system to filter(system)), scalings = mapOf(system to scaling(system)),
        bezels = mapOf(system to bezel(system)), profiles = emptyMap(), coreProfiles = emptyMap(), coreOptions = emptyMap(), gameOptions = emptyMap(), raPins = emptyMap(),
    )

    /** Just what a core's own settings keep (the screen settings of every system, as a core may play several). */
    private fun trimmedCore() = copy(profiles = emptyMap(), coreProfiles = emptyMap(), coreOptions = emptyMap(), gameOptions = emptyMap(), raPins = emptyMap())


    /** Fast-forward, rewind or a menu-button shortcut (besides the quick settings') has a button. */
    val shortcutsOn: Boolean
        get() = PlayerAction.entries.any { it.hotkey && key(it) != null } || Shortcut.entries.any { it.defaultKey == null && shortcutKey(it) != null }

    /** Some of them aren't where turning them on puts them. */
    val shortcutsChanged: Boolean
        get() = PlayerAction.entries.any { it.hotkey && keysFor(it) != listOfNotNull(it.suggestedKey) } ||
            Shortcut.entries.any { it.defaultKey == null && shortcutKey(it) != it.suggestedKey }

    /**
     * On: each one without a button gets its suggested one, where that's free;
     * fast-forward and rewind take R2 and L2 from the game's own R2 and L2. Off: none has one, and those two go back.
     */
    fun withShortcuts(on: Boolean): PlayerSettings {
        val own = PlayerAction.entries.associateWith { key(it) }
        val cuts = Shortcut.entries.associateWith { shortcutKey(it) }
        val shoulders = setOf(PlayerAction.L2, PlayerAction.R2)
        if (!on) return copy(
            keys = PlayerAction.entries.filter { !it.hotkey }.flatMap { keysFor(it) }.toMutableSet().let { used ->
                own.mapValues { (a, k) -> if (a.hotkey) null else k ?: a.defaultKey?.takeIf { a in shoulders && used.add(it) } }
            },
            extraKeys = extraKeys.filterKeys { !it.hotkey },
            shortcuts = cuts.mapValues { (s, k) -> k.takeIf { s.defaultKey != null } },
        )
        fun gives(a: PlayerAction) = a in shoulders && own[a] == a.defaultKey &&
            PlayerAction.entries.any { it.hotkey && own[it] == null && it.suggestedKey == a.defaultKey }
        val taken = PlayerAction.entries.flatMap { a -> keysFor(a).filterNot { gives(a) && it == own[a] } }.toMutableSet()
        val cutsTaken = cuts.values.filterNotNull().toMutableSet()
        return copy(
            keys = own.mapValues { (a, k) -> if (gives(a)) null else k ?: a.suggestedKey?.takeIf { a.hotkey && taken.add(it) } },
            shortcuts = cuts.mapValues { (s, k) -> k ?: s.suggestedKey?.takeIf { cutsTaken.add(it) } },
        )
    }

    /**
     * Settings from before shortcuts were off at first (0.45): those never changed stay on the
     * buttons they had. A GameCube's own ([gc]) already had L2 and R2 for the game.
     */
    private fun withOldShortcuts(gc: Boolean): PlayerSettings = copy(
        keys = if (gc) keys else PlayerAction.entries.filter { it.hotkey }.associateWith { it.suggestedKey } +
            mapOf(PlayerAction.L2 to null, PlayerAction.R2 to null) + keys,
        shortcuts = Shortcut.entries.filter { it.suggestedKey != null }.associateWith { it.suggestedKey } + shortcuts,
    )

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

    /** The buttons that do [s] on their own, without the menu button: one chosen for it, or a back button. */
    fun aloneKeys(s: Shortcut): List<Int> = ownButtons.filterValues { it == BackTarget.Direct(s) }.keys.toList()

    /** [s] with one press of [code], which then does only that. Its pair with the menu button, if any, stays. */
    fun assignAlone(s: Shortcut, code: Int): PlayerSettings =
        withoutAlone(s).let { it.copy(custom = it.custom + (listOf(code) to BackTarget.Direct(s))) }

    private fun withoutAlone(s: Shortcut) = copy(custom = custom.filterNot { it.key.size == 1 && it.value == BackTarget.Direct(s) })

    /** No button does [s] (a back button of every game's stays: it's set on its own page). */
    fun clearShortcut(s: Shortcut): PlayerSettings = withoutAlone(s).let { it.copy(shortcuts = it.shortcuts + (s to null)) }

    /** What [s] is on, for its row: "M1", "Menu + R1", both, or null. */
    fun shortcutButtons(s: Shortcut): String? =
        (aloneKeys(s).map { BackButtons.names(listOf(it)) } + listOfNotNull(shortcutKey(s)?.let { tr("Menu + {0}", keyName(it)) }))
            .reduceOrNull { a, b -> tr("{0} or {1}", a, b) }

    /** [s] is on its usual button, and only that. */
    fun usualShortcut(s: Shortcut) = shortcutKey(s) == s.defaultKey && aloneKeys(s).isEmpty()

    /** [s] back on its usual button; the shortcut that had it takes [s]'s old one. */
    fun defaultShortcut(s: Shortcut): PlayerSettings = withoutAlone(s).let { p ->
        s.defaultKey?.let { p.assignShortcut(s, it) } ?: p.copy(shortcuts = p.shortcuts - s)
    }

    fun key(a: PlayerAction): Int? = if (keys.containsKey(a)) keys[a] else a.defaultKey

    /** Every button on [a]: its own first, then the ones added to it. */
    fun keysFor(a: PlayerAction): List<Int> = listOfNotNull(key(a)) + extraKeys[a].orEmpty()

    /** [a] on its usual button in [core]'s games, and only that. */
    fun usual(a: PlayerAction, core: String?) = keysFor(a) == listOfNotNull(a.defaultKeyOn(core))

    /** Physical key code → bit (a libretro joypad bit, or a hotkey's). Rewind and fast-forward hold no button while they're off. */
    fun keyBits(): Map<Int, Int> = PlayerAction.entries
        .filter { it != PlayerAction.Rewind || rewind }
        .filter { it != PlayerAction.FastForward || fastForward }
        .flatMap { a -> keysFor(a).map { it to a.bit } }.toMap()

    /** The game buttons worth showing for [core], in [system]'s games when it's known. The NES's turbo ones only once turbo is on. */
    fun gameButtons(core: String?, system: String? = null): List<PlayerAction> {
        val noTurbo = core == "fceumm" && coreOptions[core]?.get("fceumm_turbo_enable").let { it == null || it == "None" }
        return PlayerAction.entries.filter {
            !it.hotkey && it.usedBy(core, system) && !(noTurbo && (it == PlayerAction.X || it == PlayerAction.Y))
        }
    }

    /** What single buttons do on their own terms: the shortcuts made for this game or emulator, then every game's back buttons. */
    val ownButtons: Map<Int, BackTarget?> get() = backButtons + custom.filterKeys { it.size == 1 }.mapKeys { it.key.first() }

    /** What one of [a]'s buttons does instead, when it was given something of its own ([ownButtons]). */
    fun replaced(a: PlayerAction, core: String? = null): String? =
        keysFor(a).firstOrNull { listOf(it) in custom }
            ?.let { tr("{0} does {1} instead (Custom shortcuts)", keyName(it), custom[listOf(it)]?.labelOn(core) ?: tr("nothing")) }
            ?: keysFor(a).firstOrNull { it in backButtons }
                ?.let { tr("{0} does {1} instead (Back buttons)", keyName(it), backButtons[it]?.label ?: tr("nothing")) }

    fun filter(system: String) = filters[system] ?: ScreenFilter.Sharp
    fun scaling(system: String) = scalings[system] ?: Scaling.Fit
    fun bezel(system: String) = bezels[system] ?: Bezel.Off

    /**
     * [a]'s own button is [code]; whatever had it as its own takes [a]'s old one, so
     * nothing ends up on two. The buttons added to [a] stay.
     */
    fun assign(a: PlayerAction, code: Int): PlayerSettings {
        val old = key(a)
        // One of its added ones becomes its own: they trade places.
        val traded = if (old != null && code in extraKeys[a].orEmpty()) mapOf(a to extraKeys[a].orEmpty().map { if (it == code) old else it }) else emptyMap()
        return copy(
            keys = moved(PlayerAction.entries.associateWith { key(it) }, a, code),
            extraKeys = extrasWithout(code) + traded,
        )
    }

    /** [code] does [a] too, besides the buttons it has. Taken off whatever had it, which may be left with none. */
    fun addKey(a: PlayerAction, code: Int): PlayerSettings {
        if (code in keysFor(a)) return this
        val own = PlayerAction.entries.associateWith { x -> key(x)?.takeIf { it != code } }
        return copy(keys = own, extraKeys = extrasWithout(code).let { it + (a to it[a].orEmpty() + code) }).tidied()
    }

    /** Takes off the button added to [a] last; with none added, a hotkey's own (a game button keeps its one). */
    fun removeKey(a: PlayerAction): PlayerSettings {
        val more = extraKeys[a].orEmpty()
        return when {
            more.isNotEmpty() -> copy(extraKeys = (extraKeys + (a to more.dropLast(1))).filterValues { it.isNotEmpty() })
            a.hotkey -> copy(keys = PlayerAction.entries.associateWith { key(it) } + (a to null))
            else -> this
        }
    }

    private fun extrasWithout(code: Int) = extraKeys.mapValues { (_, l) -> l - code }.filterValues { it.isNotEmpty() }

    /** Added buttons only where they're nothing else's; an action without its own takes the first of them. */
    private fun tidied(): PlayerSettings {
        if (extraKeys.isEmpty()) return this
        val taken = PlayerAction.entries.mapNotNull { key(it) }.toMutableSet()
        val own = keys.toMutableMap()
        val more = mutableMapOf<PlayerAction, List<Int>>()
        PlayerAction.entries.forEach { a ->
            var l = extraKeys[a].orEmpty().filter { taken.add(it) }
            if (key(a) == null && l.isNotEmpty()) { own[a] = l.first(); l = l.drop(1) }
            if (l.isNotEmpty()) more[a] = l
        }
        return copy(keys = own, extraKeys = more)
    }

    /** [a] back on just its usual button; whatever had it takes [a]'s old one. */
    fun assignDefault(a: PlayerAction, core: String? = null): PlayerSettings =
        copy(extraKeys = extraKeys - a).let { s -> a.defaultKeyOn(core)?.let { s.assign(a, it) } ?: s.copy(keys = keys + (a to null)) }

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
    ).tidied()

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
        .put("extraKeys", JSONObject().apply { extraKeys.forEach { (a, l) -> put(a.name, org.json.JSONArray(l)) } })
        .put("rightStickDpad", rightStickDpad)
        .put("leftStickDpad", leftStickDpad)
        .put("rumble", rumble)
        .put("backButtons", JSONObject().apply { backButtons.forEach { (c, t) -> put("$c", t?.id ?: "") } })
        .put("custom", JSONObject().apply { custom.forEach { (k, t) -> put(k.joinToString(","), t?.id ?: "") } })
        .apply { lights?.let { put("lights", it.toJson()) } }
        // Shortcuts are off unless given a button; a file without this is from when they were on.
        .put("shortcutsOptIn", true)
        .put("filters", JSONObject().apply { filters.forEach { (s, f) -> put(s, f.name) } })
        .put("scalings", JSONObject().apply { scalings.forEach { (s, f) -> put(s, f.name) } })
        .put("bezels", JSONObject().apply { bezels.forEach { (s, b) -> put(s, b.name) } })
        .put("shortcuts", JSONObject().apply { shortcuts.forEach { (a, c) -> put(a.name, c ?: -1) } })
        .put("dsLayout", dsLayout.name)
        .apply { dsScreens?.let { put("dsScreens", it.toJson()) } }
        .apply { dsScreensTall?.let { put("dsScreensTall", it.toJson()) } }
        .put("dsMore", JSONObject().apply { dsMore.forEach { (k, d) -> put(k, d.toJson()) } })
        .apply { brightness?.let { put("brightness", it.toDouble()) } }
        .apply { gameBrightness?.let { put("gameBrightness", it.toDouble()) } }
        .apply { gameVolume?.let { put("gameVolume", it.toDouble()) } }
        .put("rotate", rotate)
        .put("xbox", xboxLayout)
        .apply { twoMenuButtons?.let { put("twoButtons", it) } }
        .put("panelOrder", org.json.JSONArray(panelRowOrder))
        .put("panelHidden", org.json.JSONArray(panelRowsHidden.toList()))
        .put("gameRowsHidden", org.json.JSONArray(gameRowsHidden.toList()))
        .put("resolutionToScreen", resolutionToScreen)
        .put("perf", perfOverlay).put("perfLevel", perfLevel.name).put("perfRight", perfRight)
        .put("noticePlace", noticePlace.name).put("unlockSound", unlockSound.name)
        .put("blackFrames", blackFrames)
        .put("playerName", playerName)
        .put("players", players.name)
        .put("steamController", steamController)
        // Saved under new names since tiles became the default (0.17): the old "false" was the old default, not a choice.
        .put("tilesGame", panelTiles)
        .put("quickOnHome", quickOnHome)
        .put("buttonGuide", buttonGuide)
        .put("menuTiles", menuTiles)
        .put("gameMenuTiles", gameMenuTiles)
        .put("gameMenusTogether", menuTogether)
        .put("holdForMenu", holdForMenu)
        .put("homeTogether", homeTogether)
        .put("togetherOnHome", togetherOnHome)
        .put("tilesHome", homeTiles)
        .put("profiles", JSONObject().apply { profiles.forEach { (g, p) -> put(g, JSONObject().put("on", p.on).put("s", p.s.toJson())) } })
        .put("coreProfiles", JSONObject().apply { coreProfiles.forEach { (c, p) -> put(c, JSONObject().put("on", p.on).put("s", p.s.toJson())) } })
        .put("raPins", JSONObject().apply { raPins.forEach { (g, ids) -> put(g, org.json.JSONArray(ids)) } })
        .put("gameOptions", JSONObject().apply { gameOptions.forEach { (g, m) -> put(g, JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }) } })
        .put("coreOptions", JSONObject().apply { coreOptions.forEach { (c, m) -> put(c, JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }) } })

    companion object {
        private fun file(context: Context) = File(context.filesDir, "player.json")

        fun load(context: Context): PlayerSettings = runCatching { parse(JSONObject(file(context).readText())) }.getOrElse {
                // Never changed a thing before shortcuts were off at first: as they were. Setup writes the file.
                val before = !file(context).exists() && Prefs(context).setupDone
                if (before) PlayerSettings().withShortcuts(true) else PlayerSettings()
            }
            .also { ButtonGuide.shown = it.buttonGuide }

        private fun parse(j: JSONObject, gc: Boolean = false): PlayerSettings =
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
                extraKeys = j.optJSONObject("extraKeys")?.let { o ->
                    o.keys().asSequence().mapNotNull { n ->
                        val a = PlayerAction.entries.firstOrNull { it.name == n } ?: return@mapNotNull null
                        o.optJSONArray(n)?.let { l -> a to (0 until l.length()).map { l.optInt(it) }.filter { it > 0 } }
                    }.filter { it.second.isNotEmpty() }.toMap()
                } ?: emptyMap(),
                rightStickDpad = j.optBoolean("rightStickDpad", false),
                leftStickDpad = j.optBoolean("leftStickDpad", true),
                rumble = j.optBoolean("rumble", true),
                backButtons = j.optJSONObject("backButtons")?.let { o ->
                    o.keys().asSequence().mapNotNull { c -> c.toIntOrNull()?.let { it to BackTarget.from(o.optString(c)) } }.toMap()
                } ?: emptyMap(),
                custom = j.optJSONObject("custom")?.let { o ->
                    o.keys().asSequence().map { k -> k.split(',').mapNotNull { it.toIntOrNull() }.sorted() to BackTarget.from(o.optString(k)) }
                        .filter { it.first.isNotEmpty() }.toMap()
                } ?: emptyMap(),
                lights = j.optJSONObject("lights")?.let { StickLights.Look.from(it) },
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
                gameBrightness = j.optDouble("gameBrightness").takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.02f, 1f),
                gameVolume = j.optDouble("gameVolume").takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 1f),
                brightness = j.optDouble("brightness").takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.02f, 1f),
                rotate = j.optBoolean("rotate", false),
                xboxLayout = j.optBoolean("xbox", false),
                twoMenuButtons = if (j.has("twoButtons")) j.optBoolean("twoButtons") else null,
                panelRowOrder = j.optJSONArray("panelOrder")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList(),
                panelRowsHidden = j.optJSONArray("panelHidden")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                resolutionToScreen = j.optBoolean("resolutionToScreen", true),
                perfOverlay = j.optBoolean("perf", false),
                perfLevel = PerfLevel.entries.firstOrNull { it.name == j.optString("perfLevel") } ?: PerfLevel.Fps,
                perfRight = j.optBoolean("perfRight", false),
                noticePlace = NoticePlace.entries.firstOrNull { it.name == j.optString("noticePlace") } ?: NoticePlace.Top,
                unlockSound = UnlockSound.entries.firstOrNull { it.name == j.optString("unlockSound") } ?: UnlockSound.Chime,
                blackFrames = j.optBoolean("blackFrames", false),
                playerName = j.optString("playerName", ""),
                // Up to 0.67 it was on or off: off is everyone as player 1.
                players = Players.entries.firstOrNull { it.name == j.optString("players") }
                    ?: if (j.optBoolean("secondPlayer", true)) Players.Auto else Players.One,
                steamController = j.optBoolean("steamController", true),
                gameRowsHidden = j.optJSONArray("gameRowsHidden")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: emptySet(),
                panelTiles = j.optBoolean("tilesGame", true),
                quickOnHome = j.optBoolean("quickOnHome", false),
                buttonGuide = j.optBoolean("buttonGuide", true),
                menuTiles = j.optBoolean("menuTiles", false),
                // Until it had its own: as the side menu looked.
                gameMenuTiles = j.optBoolean("gameMenuTiles", j.optBoolean("menuTiles", false)),
                // Not the old "menuTogether": it was always written, so its false says nothing of what was chosen.
                menuTogether = j.optBoolean("gameMenusTogether", true),
                // Until home had its own: as games had them.
                holdForMenu = j.optBoolean("holdForMenu", true),
                homeTogether = j.optBoolean("homeTogether", j.optBoolean("menuTogether", false)),
                homeTiles = j.optBoolean("tilesHome", true),
                togetherOnHome = j.optBoolean("togetherOnHome", false),
                profiles = j.optJSONObject("profiles")?.let { o ->
                    o.keys().asSequence().mapNotNull { g ->
                        o.optJSONObject(g)?.let { p -> g to GameProfile(p.optBoolean("on", true), parse(p.optJSONObject("s") ?: JSONObject(), gc = g.startsWith("gc/"))) }
                    }.toMap()
                } ?: emptyMap(),
                coreProfiles = j.optJSONObject("coreProfiles")?.let { o ->
                    o.keys().asSequence().mapNotNull { c ->
                        o.optJSONObject(c)?.let { p -> c to GameProfile(p.optBoolean("on", true), parse(p.optJSONObject("s") ?: JSONObject(), gc = PlayerAction.ownDefaults(c))) }
                    }.toMap()
                } ?: emptyMap(),
                raPins = j.optJSONObject("raPins")?.let { o ->
                    o.keys().asSequence().mapNotNull { g ->
                        o.optJSONArray(g)?.let { a -> g to (0 until a.length()).map { a.optInt(it) }.filter { it > 0 } }
                    }.filter { it.second.isNotEmpty() }.toMap()
                } ?: emptyMap(),
                gameOptions = j.optJSONObject("gameOptions")?.let { o ->
                    o.keys().asSequence().mapNotNull { g ->
                        o.optJSONObject(g)?.let { m -> g to m.keys().asSequence().associateWith { m.optString(it) } }
                    }.toMap()
                } ?: emptyMap(),
                coreOptions = j.optJSONObject("coreOptions")?.let { o ->
                    o.keys().asSequence().mapNotNull { c ->
                        o.optJSONObject(c)?.let { m -> c to m.keys().asSequence().associateWith { m.optString(it) } }
                    }.toMap()
                } ?: emptyMap(),
            ).let { if (j.optBoolean("shortcutsOptIn", false)) it else it.withOldShortcuts(gc) }.untangled()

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

/** The value [by] steps on from [now], going around. */
fun <T> List<T>.step(now: T, by: Int): T = this[Math.floorMod(indexOf(now).coerceAtLeast(0) + by, size)]
