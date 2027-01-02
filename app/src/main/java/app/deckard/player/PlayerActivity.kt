package app.deckard.player

import app.deckard.data.Bezel
import app.deckard.data.DsLayout
import app.deckard.data.DsScreens
import app.deckard.data.PlayerAction
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.bluetooth.BluetoothManager
import android.provider.Settings
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material.icons.rounded.Tune
import app.deckard.tr
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.OpenWith
import app.deckard.ui.wrapFocus
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.deckard.data.BIT_FAST_FORWARD
import app.deckard.data.BIT_REWIND
import app.deckard.data.GameArchive
import app.deckard.data.GameSaves
import app.deckard.data.PlayerSettings
import app.deckard.data.Bios
import app.deckard.data.Prefs
import app.deckard.data.Scaling
import app.deckard.data.step
import app.deckard.data.ScreenFilter
import app.deckard.data.Shortcut
import app.deckard.data.isMenuButton
import app.deckard.data.keyName
import app.deckard.data.RaConnect
import app.deckard.data.RaMode
import app.deckard.data.Systems
import kotlin.concurrent.thread
import kotlin.math.abs
import app.deckard.ui.AccentColor
import app.deckard.ui.DeckardTheme
import app.deckard.ui.HintBar
import app.deckard.ui.MenuTile
import app.deckard.ui.TileMenu
import app.deckard.ui.OptionCard
import app.deckard.ui.Palette
import app.deckard.ui.frosted
import app.deckard.ui.PillButton
import app.deckard.ui.Tag
import app.deckard.ui.Type
import app.deckard.ui.requestFocusWhenReady
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Deckard's built-in player: one game on one libretro core, in its own
 * process (":player") so every game starts from a clean slate. Select + Start
 * (or Android's back gesture) opens the menu: resume, save or load the
 * state, screen filter, scaling, reset, quit. Buttons follow Settings →
 * Player → Controls; with shortcuts on, R2 fast-forwards and L2 rewinds unless remapped. The cartridge save is written every 10 seconds when it
 * changed, and on pause and quit.
 *
 * With a RetroAchievements sign-in (Settings), achievements run here too:
 * casual works offline (see RaConnect), hardcore needs a connection and turns
 * off save states.
 */
class PlayerActivity : ComponentActivity() {
    companion object {
        /** Games this big, unpacked, take long enough that the player says what it's doing. */
        private const val BIG = 24L * 1024 * 1024
        /** How unpacking a big game went, for the player that opens next (the process plays one game). */
        private var unpacked: Result<File>? = null
        const val EXTRA_CORE = "app.deckard.player.CORE"
        const val EXTRA_ROM = "app.deckard.player.ROM"
        /** Brought back from Deckard's own screens (see [app.deckard.data.RunningGame]): to play on, with the quick settings, or to close. */
        const val EXTRA_RESUME = "app.deckard.player.RESUME"
        /** A save state to start at, instead of where the game was left. */
        const val EXTRA_STATE = "app.deckard.player.STATE"
        const val EXTRA_PANEL = "app.deckard.player.PANEL"
        const val EXTRA_CLOSE = "app.deckard.player.CLOSE"
        const val EXTRA_TITLE = "app.deckard.player.TITLE"
        const val EXTRA_SYSTEM = "app.deckard.player.SYSTEM"
        /** Playing together, N64: the room as host:port:player (1-4), for Joey64's core. */
        const val EXTRA_NETPLAY = "app.deckard.player.NETPLAY"
        /** Playing together, PSP: "host" (this device runs PPSSPP's ad hoc server) or the host's IPv4 address. */
        const val EXTRA_ADHOC = "app.deckard.player.ADHOC"

        /** The D-pad, which isn't remappable: Android key → RETRO_DEVICE_ID_JOYPAD_* bit. */
        private val dpadBits = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to 4, KeyEvent.KEYCODE_DPAD_DOWN to 5,
            KeyEvent.KEYCODE_DPAD_LEFT to 6, KeyEvent.KEYCODE_DPAD_RIGHT to 7,
        )
        private const val SELECT = 2
        private const val START = 3
        private const val NO_DEVICE = Int.MIN_VALUE
        /** What counts as moving a controller: its sticks, its D-pad and its triggers. */
        private val MOVES = intArrayOf(
            MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS,
        )
        private const val DPAD_BITS = (1 shl 4) or (1 shl 5) or (1 shl 6) or (1 shl 7)
        /** Systems whose games read the left stick as an analog stick. */
    }

    private val io = Executors.newSingleThreadExecutor()
    /** In a room with other devices: no resume, save states, rewind, fast-forward or reset (the games must stay in step). */
    private var playingTogether = false
    private val handler = Handler(Looper.getMainLooper())

    internal var title = ""
    /** The game's save states, and the one that can be undone: read at the start and after each change. */
    internal var slots by mutableStateOf<List<app.deckard.data.StateSlot>>(emptyList())
    internal var undoSlot by mutableStateOf<app.deckard.data.StateSlot?>(null)
    /** The slot the shortcuts save and load: the last one used, or the newest at the start. */
    internal var slot by mutableStateOf(1)
    /** Where the game was when it was last closed: written on close, loaded at start. Apart from the save state. */
    private var resumePath = ""
    private var loadError by mutableStateOf<String?>(null)
    /** A big game is being unpacked; until it's done [loadError] says so, and there's no game to play or save. */
    private var unpacking by mutableStateOf(false)
    internal var menuOpen by mutableStateOf(false)
    /** The quick settings panel on the right (like SteamOS's quick access menu). */
    internal var panelOpen by mutableStateOf(false)
    /** The panel's Controls page instead of its main one. */
    internal var panelControls by mutableStateOf(false)
    /** The quick settings show the core's own options (Emulator settings). */
    internal var panelCore by mutableStateOf(false)
    /** The emulator settings' Advanced page (a core with a basics list). */
    internal var panelCoreAdvanced by mutableStateOf(false)
    /** The quick settings show the game's achievements (pin one to keep it over the game). */
    internal var panelAch by mutableStateOf(false)
    /** The quick settings show the game's saves, to load one. */
    internal var panelSaves by mutableStateOf(false)
    /** The quick settings show the save states' slots: to save in one (true), to load one (false), or not at all. */
    internal var panelSlots by mutableStateOf<Boolean?>(null)
    /** The game's cheats and their page in the panel. */
    internal val cheats = GameCheats(this)
    /** The quick settings show the joystick lights' page. */
    internal var panelLights by mutableStateOf(false)
    internal var saves by mutableStateOf<List<app.deckard.data.GameSave>>(emptyList())
    /** How loading one went, when it didn't. */
    internal var savesNote by mutableStateOf<String?>(null)
    /** The game's achievements, read when that page opens, and every moment while one is pinned. */
    internal var raList by mutableStateOf<List<RaAchievement>>(emptyList())
    /** This game's pinned achievements. */
    internal var raPins by mutableStateOf<List<Int>>(emptyList())
    /** The core's options, read from it when that page opens and after each change. */
    internal var coreOptions by mutableStateOf(app.deckard.data.CoreOptionList(emptyList(), emptyMap()))
    internal val coreId: String get() = intent.getStringExtra(EXTRA_CORE).orEmpty()
    internal val coreName: String get() = BuiltInCores.byId(coreId)?.name ?: tr("Emulator")
    /** Moving and resizing the DS's screens (the Custom layout). */
    internal var editingScreens by mutableStateOf(false)
    /** The game waits while any of these is open. */
    private val paused get() = menuOpen || panelOpen || editingScreens
    /** When the newest save state is from. */
    private val stateSavedAt: Long? get() = slots.mapNotNull { it.at }.maxOrNull()
    internal val gameBase get() = File(intent.getStringExtra(EXTRA_ROM).orEmpty()).nameWithoutExtension
    /** What this game's states are called on this emulator. */
    private val stateBase get() = BuiltInCores.stateName(coreId, gameBase)
    private var note by mutableStateOf<String?>(null)

    // RetroAchievements
    private var raMode = RaMode.Off
    private var raHardcore by mutableStateOf(false)
    internal var raGame by mutableStateOf<String?>(null)
    internal var raUnlocked by mutableStateOf(0)
    internal var raTotal by mutableStateOf(0)
    private val popups = mutableStateListOf<Popup>()
    private val trackers = mutableStateMapOf<Int, String>()

    /** Read by the GL thread: run the core or hold the picture. */
    @Volatile private var running = false
    private var glView: GLSurfaceView? = null
    /** The paused game, blurred, for the menu's and the panel's glass; null with that look off. */
    internal var behind by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        private set

    private fun lookBehind() {
        val view = glView ?: return
        val take = Runnable {
            app.deckard.data.Screenshots.small(view) { shot -> behind = shot?.let { app.deckard.ui.Glass.soften(it) } }
        }
        if (Native.steady()) handler.postDelayed(take, 40) else take.run()   // not one of the black frames
    }
    private val rumble by lazy { Rumble(this) }
    private val rumble2 by lazy { Rumble(this, second = true) }
    /** How many discs the game has, and which is in (from 0): read when the menu opens. */
    private var discs by mutableStateOf(0 to 0)

    /** One player: the controller they play with, and what they hold on it. */
    private class Pad {
        /** Its input device, or [NO_DEVICE] until one is used. */
        var device = NO_DEVICE
        var keyMask = 0
        /** The buttons held now: two can be on the same action, which lasts until both are let go. */
        val keysHeld = mutableSetOf<Int>()
        var stickMask = 0
        /** The last button pressed and when, to know a second report of it. */
        var lastKey = 0
        var lastKeyAt = 0L
        /** The device its sticks are read from: another one takes over once it really moves. */
        var stickFrom = NO_DEVICE
        /** When [stickMask] last changed, for the same. */
        var stickAt = 0L

        /** Buttons held now that are part of a custom shortcut of several, whether it's on or not. */
        val down = mutableSetOf<Int>()
        /** The held ones that went into such a shortcut: they do nothing else until let go. */
        val spent = mutableSetOf<Int>()
        /** The shortcuts on now, and the joypad bits each presses. */
        val combos = mutableMapOf<List<Int>, Int>()
        /** The one that's rewinding. */
        var rewinding: List<Int>? = null

        fun releaseKeys() {
            keyMask = 0
            keysHeld.clear()
            down.clear()
            spent.clear()
            combos.clear()
            rewinding = null
        }

        fun release() {
            releaseKeys()
            stickMask = 0
        }
    }

    /** Player 1 and player 2 (see [playerOf]). */
    private val pads = arrayOf(Pad(), Pad())
    /** A second player is in. */
    internal var secondIn by mutableStateOf(false)
        private set

    // Controls, speed and screen (Settings → Emulation, the quick settings, this menu)
    /** Everything in player.json: the all-games settings and every game's own. */
    private var raw = PlayerSettings()
    /** The settings in effect for this game: its own when they're on, otherwise the all-games ones. */
    internal var settings by mutableStateOf(PlayerSettings())
    /** This game's key for its own settings. */
    private var gameKey = ""
    internal var profileOn by mutableStateOf(false)
    /** The core has its own settings switched on (a game's own still come first). */
    internal var coreProfileOn by mutableStateOf(false)

    /** Physical key code → what it presses: joypad bits (several for a combination), or one hotkey's. */
    private var keyMasks: Map<Int, Int> = dpadBits.mapValues { 1 shl it.value }
    internal var system = "other"
    internal var filter by mutableStateOf(ScreenFilter.Sharp)
    internal var scaling by mutableStateOf(Scaling.Fit)
    internal var bezel by mutableStateOf(Bezel.Off)
    /** How getting the bezel went, for the quick settings: "" when it's showing (or off). */
    internal var bezelNote by mutableStateOf("")
    /** The bezel asked for last (kind, and whether the DS's layout allows one), so it's only fetched again when that changes. */
    private var bezelWanted: Pair<Bezel, Boolean>? = null
    private var bezelRequest = 0
    internal var dsLayout by mutableStateOf(DsLayout.Stacked)
    /** The DS on melonDS DS, whose two screens Deckard places. WideDS places its own. */
    internal val isDs get() = coreId == BuiltInCores.melondsds.id
    /** The Custom DS layout's screens as they are now (while editing, before they're kept). */
    internal var dsScreens by mutableStateOf<DsScreens?>(null)
    /** The player's view in pixels. */
    internal var viewW by mutableStateOf(0f)
    internal var viewH by mutableStateOf(0f)
    internal val tallView get() = viewH > viewW

    // The panel's device rows
    internal var volume by mutableStateOf(0)
    internal var volumeMax by mutableStateOf(15)
    internal var systemBrightness by mutableStateOf(0.5f)
    internal var wifiState by mutableStateOf("")
    internal var bluetoothState by mutableStateOf("")
    internal var autoRotate by mutableStateOf(false)

    // Choosing a button in the panel's Controls page: the next button pressed.
    internal var capturing by mutableStateOf<PlayerAction?>(null)
    internal var capturingShortcut by mutableStateOf<Shortcut?>(null)
    /** The menu button is down while a shortcut waits: the next button goes with it, instead of working alone. */
    private var capturingPair = false
    /** The button chosen is added to [capturing]'s, instead of taking its button's place. */
    internal var capturingMore by mutableStateOf(false)
    private var captureAsked = 0L

    /** The panel's Custom shortcuts page, over the page it was opened from. */
    internal var panelCustom by mutableStateOf(false)
    /** The shortcut whose page is open, by its buttons; null: the list. */
    internal var customKeys by mutableStateOf<List<Int>?>(null)
    /** A new shortcut waits for its buttons: the ones held together until the first is let go. */
    internal var capturingCustom by mutableStateOf(false)
    internal var customHeld by mutableStateOf<List<Int>>(emptyList())
    /** Buttons just chosen for it and still down: their release mustn't reach the panel. */
    private val customSwallow = mutableSetOf<Int>()

    internal fun captureCustom() {
        capturing = null
        capturingShortcut = null
        captureAsked = android.os.SystemClock.uptimeMillis()
        customHeld = emptyList()
        capturingCustom = true
    }

    /** The next button pressed does [s] on its own, or with the menu button if that's held. */
    internal fun captureShortcut(s: Shortcut) {
        capturing = null
        capturingPair = false
        captureAsked = android.os.SystemClock.uptimeMillis()
        capturingShortcut = s
    }

    /** A page of the panel waits for a button. */
    private val waitingForButton get() = capturing != null || capturingShortcut != null || capturingCustom

    private fun stopWaiting() {
        capturing = null
        capturingShortcut = null
        capturingCustom = false
        customHeld = emptyList()
    }

    /** What a custom shortcut's buttons do: null for nothing at all. */
    internal fun setCustom(keys: List<Int>, t: app.deckard.data.BackTarget?) = changeControls { it.copy(custom = it.custom + (keys to t)) }
    internal fun forgetCustom(keys: List<Int>) = changeControls { it.copy(custom = it.custom - setOf(keys)) }

    internal fun openCustom() {
        customKeys = null
        panelCustom = true
    }

    /** The next button pressed is [act]'s, or with [more] one more of its. */
    internal fun capture(act: PlayerAction, more: Boolean = false) {
        capturingShortcut = null
        capturingMore = more
        captureAsked = android.os.SystemClock.uptimeMillis()
        capturing = act
    }
    /** The button just chosen: its release mustn't reach the panel. */
    private var swallowUp = 0
    /** Shown at the top while it lasts: fast-forward or rewind. */
    private var speedNote by mutableStateOf<String?>(null)
    private var fastForwardOn = false
    private var lastHotkey = 0
    private var lastHotkeyTime = 0L

    // The menu button: a press opens the menu, held with another button it's a shortcut.
    private var menuHeld = false
    private var comboUsed = false
    private var menuUpAt = 0L
    /** Whose menu button is held: only their buttons are its shortcuts. */
    private var menuPlayer = 0
    /** The only menu button, held on its own: Deckard's left side menu. Letting go of it then does nothing more. */
    private val menuHold = Runnable {
        if (!menuHeld || comboUsed || loadError != null || isFinishing) return@Runnable
        menuHeld = false
        homeButton()
    }
    /** Deckard's side menu was asked for here, and the game's picture for it hasn't been taken yet. */
    private var openingDeckard = false
    /** Deckard already shows that picture under this window, which is see-through: nothing left to do on leaving. */
    private var pictureUnder = false
    /** The key holding rewind on through a shortcut, so letting go of it stops rewinding. */
    private var rewindShortcutKey = 0

    private val autosave = object : Runnable {
        override fun run() {
            if (running) io.execute { Native.saveSram() }
            handler.postDelayed(this, 10_000)
        }
    }

    /** The game is on the screen, for the play sessions; every minute it says so again. */
    private val stillPlaying = object : Runnable {
        override fun run() {
            markPlay(app.deckard.data.PlayMarks.STILL)
            handler.postDelayed(this, app.deckard.data.PlayMarks.EVERY_MS)
        }
    }

    private fun markPlay(what: Char) = app.deckard.data.PlayMarks.note(this, what, intent.getStringExtra(EXTRA_ROM).orEmpty())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refresh = display?.refreshRate ?: 60f
        getSystemService(android.hardware.display.DisplayManager::class.java).registerDisplayListener(watchDisplay, handler)
        getSystemService(android.hardware.input.InputManager::class.java).registerInputDeviceListener(watchPads, handler)
        app.deckard.data.Controllers.learn(this)
        readGamepads()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        app.deckard.ui.Glass.read(Prefs(this))
        Prefs(this).accent?.let { n -> AccentColor.entries.firstOrNull { it.name == n }?.let { Palette.accent = it } }

        title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        system = intent.getStringExtra(EXTRA_SYSTEM) ?: "other"
        gameKey = PlayerSettings.gameKey(system, intent.getStringExtra(EXTRA_ROM).orEmpty())
        windowManager.currentWindowMetrics.bounds.let { viewW = it.width().toFloat(); viewH = it.height().toFloat() }
        raw = PlayerSettings.load(this)
        raPins = raw.raPins[gameKey].orEmpty()
        Native.setLanguage(app.deckard.data.GameLanguage.now(this).retro, app.deckard.Lang.current.retro)
        // Deckard's defaults (the resolution that fills the screen), the core's options as chosen in Deckard, then the ones Deckard sets itself.
        app.deckard.data.CoreOptions.defaults(this, coreId).forEach { (k, v) -> Native.setOption(k, v) }
        // The region of a game whose name doesn't say it.
        app.deckard.data.GameRegion.options(coreId, app.deckard.data.GameRegion.now(this), File(intent.getStringExtra(EXTRA_ROM).orEmpty()).name).forEach { (k, v) -> Native.setOption(k, v) }
        raw.coreOptions[coreId]?.forEach { (k, v) -> if (!app.deckard.data.CoreOptions.managed(k)) Native.setOption(k, v) }
        raw.gameOptions[gameKey]?.forEach { (k, v) -> Native.setOption(k, v) }
        // mGBA draws a Super Game Boy border around SGB games unless told not to.
        Native.setOption("mgba_sgb_borders", if (raw.sgbBorders) "ON" else "OFF")
        // N64: GLideN64 on the player's OpenGL ES (parallel-RDP needs Vulkan, which the player doesn't give cores).
        Native.setOption("mupen64plus-rdp-plugin", "gliden64")
        // PSP: OpenGL ES too (the player gives cores no Vulkan), with its assets in place first.
        Native.setOption("ppsspp_backend", "opengl")
        // Sega: which console, where the file alone could be mistaken for another's.
        if (coreId == BuiltInCores.blastem.id) BuiltInCores.blastemSystem(system)?.let { Native.setOption("blastem_system_type", it) }
        if (coreId == BuiltInCores.pcefast.id) Native.setOption("pce_fast_cdbios", Bios.systemCard())
        // PS1: a DualShock in port 1 (RETRO_DEVICE_SUBCLASS(ANALOG, 1)): sticks for games that use them, buttons for the rest.
        Native.setPortDevice(if (coreId == app.deckard.player.BuiltInCores.pcsx.id) 0x205 else 1)
        if (coreId == app.deckard.player.BuiltInCores.ppsspp.id) app.deckard.player.BuiltInCores.ensurePpssppAssets(this)
        if (coreId == app.deckard.player.BuiltInCores.dolphin.id) app.deckard.player.BuiltInCores.ensureDolphinAssets(this)
        if (isDs) dsOptions()
        setUpTogether()
        Native.setUsername(raw.playerName.ifBlank { app.deckard.data.Together.deviceName(this) })
        applySettings()
        open()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                back()
            }
        })
        setContent {
            DeckardTheme {
                Box(Modifier.fillMaxSize().onFocusChanged { keyFocus.anyFocused = it.hasFocus }) { PlayerScreen() }
            }
        }
    }

    /** Starts the game: at once, or for a big one in an archive after unpacking it out of the way, with a note on the screen. */
    private fun open() {
        val rom = File(intent.getStringExtra(EXTRA_ROM).orEmpty())
        val ready = unpacked
        unpacked = null
        if (ready != null) { ready.onSuccess(::begin).onFailure { loadError = GameArchive.message(rom, it) }; return }
        if (!rom.isFile || !GameArchive.isArchive(rom)) { begin(rom); return }
        val inside = runCatching { GameArchive.find(rom) }.getOrElse { loadError = GameArchive.message(rom, it); return }
        if (inside == null) { loadError = tr("There's no game inside this {0}.", "." + rom.extension.lowercase()); return }
        val dir = File(cacheDir, "player")
        if (inside.size < BIG) {
            runCatching { GameArchive.unpack(inside, dir) }.onSuccess(::begin).onFailure { loadError = GameArchive.message(rom, it) }
            return
        }
        unpacking = true
        loadError = tr("Unpacking the game…")
        kotlin.concurrent.thread(name = "unpack") {
            val done = runCatching { GameArchive.unpack(inside, dir) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                // Opened anew, as if it had been ready all along: the game's picture never shows in a window that was there before it.
                unpacked = done
                recreate()
            }
        }
    }

    /** Loads the game from [content] (the game's file, or what was in its archive) and gets everything around it going. */
    private fun begin(content: File) {
        app.deckard.data.Crashes.playing(this, coreId, system, title)
        loadError = start(content)
        Native.setRewindEnabled(loadError == null && settings.rewind && !playingTogether)
        if (loadError == null && !playingTogether) resume()
        if (loadError == null && playingTogether) handler.postDelayed(watchRoom, 500)
        if (loadError == null) startCheats(hardcoreAsked())
        if (loadError == null) startAchievements()
        if (loadError == null) app.deckard.data.RunningGame.note(this, intent.getStringExtra(EXTRA_ROM).orEmpty(), title, system, coreId)
        // What the core's options are, for Settings → Emulation when no game is running.
        if (loadError == null) Native.coreOptions().let { json -> io.execute { app.deckard.data.CoreOptions.saveList(this, coreId, json) } }
    }

    /** Back (B, or Android's back): one step out of whatever is open. */
    private fun back() {
        when {
            loadError != null -> quit()
            waitingForButton -> stopWaiting()
            editingScreens -> finishEditingScreens()
            panelOpen && panelCustom && customKeys != null -> customKeys = null
            panelOpen && panelCustom -> panelCustom = false   // Controls, where it was opened, is under it
            panelOpen && panelControls -> { startSide = 1; panelControls = false }
            panelOpen && panelCore && panelCoreAdvanced -> panelCoreAdvanced = false
            panelOpen && panelCore -> { panelCore = false; if (menuOpen) menuFirst?.let { runCatching { it.requestFocus() } } }
            panelOpen && cheats.page == GameCheats.Page.Found -> { cheats.note = null; cheats.page = GameCheats.Page.Mine }
            panelOpen && cheats.page != null -> closeSlots()
            panelOpen && panelSlots != null -> closeSlots()
            panelOpen && panelSaves -> { panelSaves = false; if (menuOpen) menuFirst?.let { runCatching { it.requestFocus() } } }
            panelOpen && panelAch -> { panelAch = false; panelSaves = false; if (menuOpen) menuFirst?.let { runCatching { it.requestFocus() } } }
            panelOpen && panelLights -> { startSide = 1; panelLights = false }   // the quick settings take the focus again
            panelOpen -> closePanel()
            menuOpen -> closeMenu()
            else -> openMenu()
        }
    }

    /**
     * melonDS DS: one layout at a time (the quick settings change it),
     * touches from the screen or a cursor on the right stick, and the cursor
     * only while it's being used. The layout itself comes with [apply].
     */
    private fun dsOptions() {
        Native.setOption("melonds_number_of_screen_layouts", "1")
        Native.setOption("melonds_touch_mode", "auto")
        Native.setOption("melonds_show_cursor", "timeout")
    }

    /** The screen's refresh rate now, for the drawing thread. */
    @Volatile private var refresh = 60f

    private val watchDisplay = object : android.hardware.display.DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { display?.let { if (it.displayId == id) refresh = it.refreshRate } }
    }

    /** Whether the open game's pictures come at a rate black frames can follow (a European game's 50 a second don't, at 120 Hz). */
    internal val blackFramesFit: Boolean get() = Native.perf().getOrNull(4)?.let { it <= 0 || kotlin.math.abs(it - 60) < 1.2 } ?: true

    internal val blackFramesMode by lazy { app.deckard.data.BlackFrames.mode(display) }

    /** Black frame insertion on or off, asking for a fast enough refresh rate while it's on. */
    private fun applyBlackFrames() {
        val on = settings.blackFrames && blackFramesMode != null
        Native.setBlackFrames(on)
        val mode = if (on) blackFramesMode?.modeId ?: 0 else 0
        if (window.attributes.preferredDisplayModeId != mode) window.attributes = window.attributes.apply { preferredDisplayModeId = mode }
    }

    /** The settings in effect, worked out again and put to use: after loading and after every change. */
    private fun applySettings() {
        settings = raw.forGame(system, gameKey, coreId)
        profileOn = raw.hasProfile(gameKey)
        coreProfileOn = raw.hasCoreProfile(coreId)
        readKeys()
        if (secondIn && !twoPlayers) secondLeaves()
        filter = settings.filter(system)
        scaling = settings.scaling(system)
        Native.setScreen(filter.ordinal, scaling.ordinal)
        applyBlackFrames()
        bezel = settings.bezel(system)
        window.attributes = window.attributes.apply {
            screenBrightness = shownBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        // The game turns the way Android's auto-rotate says.
        if (requestedOrientation != android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        if (isDs && !editingScreens) applyDsLayout()
        applyBezel()
        applyLights()
        applyVolume()
    }

    /** This game's own brightness, else the one for every game; null follows the system's. */
    internal val shownBrightness: Float? get() = settings.gameBrightness ?: settings.brightness

    /** The game's own volume counts only on the device's speaker (see [app.deckard.data.GameVolume]). */
    internal val ownVolumeFits: Boolean get() = app.deckard.data.GameVolume.onSpeaker(this)

    /** What this game's own volume was put on as: only a real change goes to its settings. */
    private var wornVolume: Float? = null
    private var onScreen = false

    /** This game's volume while it's on the screen, or the usual one again. */
    private fun applyVolume() {
        if (!onScreen) return
        val own = settings.gameVolume
        if (own == wornVolume) return
        wornVolume = own
        if (own != null) app.deckard.data.GameVolume.wear(this, own) else app.deckard.data.GameVolume.takeOff(this)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    /** Leaving the screen: what the volume buttons changed is the game's too, and the usual one is back. */
    private fun leaveVolume() {
        onScreen = false
        val own = wornVolume ?: return
        wornVolume = null
        if (!ownVolumeFits || !app.deckard.data.GameVolume.isOn(this)) return
        val now = app.deckard.data.GameVolume.now(this)
        if (volumeMax > 0 && Math.round(now * volumeMax) != Math.round(own * volumeMax)) change { it.copy(gameVolume = now) }
        app.deckard.data.GameVolume.takeOff(this)
    }

    /** The joystick lights as this game has them, when it does. */
    private fun applyLights() {
        app.deckard.data.StickLights.own = profileOn
        app.deckard.data.StickLights.wear(settings.lights)
    }

    /** Buttons with something of their own to do, and shortcuts of several buttons held together ([PlayerSettings.custom]). */
    private var ownButtons: Map<Int, app.deckard.data.BackTarget?> = emptyMap()
    private var combos: Map<List<Int>, app.deckard.data.BackTarget?> = emptyMap()

    /** What each button does: a back button's own comes before anything else on it. */
    private fun readKeys() {
        val back = settings.ownButtons
        ownButtons = back
        combos = settings.custom.filterKeys { it.size > 1 }
        keyMasks = (dpadBits + settings.keyBits().filterKeys { it !in back }).mapValues { 1 shl it.value } +
            back.mapNotNull { (c, t) -> (t as? app.deckard.data.BackTarget.Buttons)?.let { c to it.mask } }
    }

    /**
     * The bezel for this game, fetched (and downloaded the first time) away
     * from the main thread. The DS's bezels fit its stacked screens only.
     */
    private fun applyBezel() {
        val wide = coreId == BuiltInCores.wideds.id
        val fits = !wide && (!isDs || settings.dsLayout == DsLayout.Stacked)
        val want = bezel to fits
        if (want == bezelWanted) return
        bezelWanted = want
        val request = ++bezelRequest
        if (bezel == Bezel.Off || !fits) {
            Native.setBezel(null, 0, 0, 0, 0, 0, 0)
            bezelNote = if (bezel == Bezel.Off) "" else if (wide) tr("Not with WideDS: its picture is wider") else tr("Only with the Stacked layout")
            return
        }
        bezelNote = tr("Getting the artwork…")
        val kind = bezel
        val rom = intent.getStringExtra(EXTRA_ROM).orEmpty()
        thread(name = "bezel") {
            val art = runCatching { Bezels.find(kind, system, rom, cacheDir) }.getOrNull()
            runOnUiThread {
                if (request != bezelRequest) return@runOnUiThread
                if (art == null) Native.setBezel(null, 0, 0, 0, 0, 0, 0)
                else Native.setBezel(art.pixels, art.w, art.h, art.holeX, art.holeY, art.holeW, art.holeH)
                bezelNote = when {
                    art == null -> tr("None found for this game")
                    kind == Bezel.Game && !art.game -> tr("No art for this game: the console's instead")
                    else -> ""
                }
            }
        }
    }

    internal fun cycleBezel(by: Int = 1) {
        val b = Bezel.entries.step(bezel, by)
        val sys = system
        change { it.copy(bezels = it.bezels + (sys to b)) }
    }

    /** The DS's screens swapped (the Swap shortcut): for this time playing only. */
    private var dsSwapped = false

    /** [dsLayout] as the core draws it: swapped, Large top and Large touch (and Top only and Touch only) trade. */
    private fun coreLayout(): DsLayout = if (!dsSwapped) dsLayout else when (dsLayout) {
        DsLayout.LargeTop -> DsLayout.LargeBottom
        DsLayout.LargeBottom -> DsLayout.LargeTop
        DsLayout.TopOnly -> DsLayout.BottomOnly
        DsLayout.BottomOnly -> DsLayout.TopOnly
        else -> dsLayout
    }

    /** Deckard draws the screens itself: the custom layouts, and Stacked or Side by side swapped. */
    private val selfDrawn get() = dsLayout.isCustom || (dsSwapped && (dsLayout == DsLayout.Stacked || dsLayout == DsLayout.SideBySide))

    private fun applyDsLayout() {
        val changed = dsLayout != settings.dsLayout
        dsLayout = settings.dsLayout
        Native.setOption("melonds_screen_layout1", if (selfDrawn) "top-bottom" else coreLayout().value)
        if (selfDrawn) Native.setOption("melonds_screen_gap", "0")
        val base = when {
            dsLayout.isCustom -> settings.customScreens(dsLayout.slot, tallView) ?: DsScreens.stacked(viewW, viewH)
            dsLayout == DsLayout.SideBySide -> sideBySide(viewW, viewH)
            else -> DsScreens.stacked(viewW, viewH)
        }
        dsScreens = if (dsSwapped && selfDrawn) DsScreens(base.bottom, base.top) else base
        sendDsScreens()
        // Paused, the core hasn't drawn the new layout yet: a few frames show it.
        if (changed && paused) nudge()
    }

    /** Side by side, as big as fits, for the swapped view (the core's own does the usual one). */
    private fun sideBySide(w: Float, h: Float): DsScreens {
        val sw = minOf(w / 2, h / 0.75f)
        val sh = sw * 0.75f
        val x = (w - 2 * sw) / 2
        val y = (h - sh) / 2 / h
        return DsScreens(app.deckard.data.ScreenRect(x / w, y, sw / w), app.deckard.data.ScreenRect((x + sw) / w, y, sw / w))
    }

    internal fun sendDsScreens() {
        val d = dsScreens
        if (!selfDrawn || d == null) Native.setDsScreens(false, 0f, 0f, 0f, 0f, 0f, 0f)
        else Native.setDsScreens(true, d.top.x, d.top.y, d.top.w, d.bottom.x, d.bottom.y, d.bottom.w)
    }

    /** The Swap shortcut: the top and touch screens trade places (not for Hybrid). */
    internal fun swapScreens() {
        if (!isDs) return
        if (dsLayout == DsLayout.Hybrid) {
            show(Popup(null, tr("Swap screens"), tr("Not for the Hybrid layout"), null, short = true))
            return
        }
        dsSwapped = !dsSwapped
        val was = dsLayout
        applyDsLayout()
        if (paused || was == dsLayout) nudge()
        show(Popup(null, tr("Swap screens"), if (dsSwapped) tr("Swapped") else tr("Back as they were"), null, short = true))
    }

    /** The Next layout shortcut: Custom 1, 2 and 3 in turn (from any other layout, Custom 1). */
    internal fun nextCustomLayout() {
        if (!isDs) return
        val next = DsLayout.custom(if (dsLayout.isCustom) dsLayout.slot % 3 + 1 else 1)
        change { it.copy(dsLayout = next) }
        nudge()
        val set = settings.customScreens(next.slot, tallView) != null
        show(Popup(null, tr("Screen layout"), next.label, if (set) null else tr("Not placed yet: as Stacked until it is"), short = true))
    }

    /** Runs the game for a moment, so a paused picture shows a change only the core can draw. */
    private fun nudge() {
        running = true
        handler.postDelayed({ if (paused) running = false }, 80)
    }

    /**
     * [f] on this game's own settings when they're on, else on the core's own
     * when those are on, otherwise on the all-games ones; kept in player.json.
     */
    internal fun change(f: (PlayerSettings) -> PlayerSettings) {
        val game = gameKey
        val sys = system
        val core = coreId
        raw = raw.edit(sys, game, f, core)
        applySettings()
        io.execute { PlayerSettings.update(this) { it.edit(sys, game, f, core) } }
    }

    /**
     * [change] for the buttons and the speed: on this game's own settings when they're on,
     * else on its emulator's, turned on for it (as on the emulator's page in Settings).
     */
    internal fun changeControls(f: (PlayerSettings) -> PlayerSettings) {
        val core = coreId
        if (!profileOn && !coreProfileOn) {
            raw = raw.withOwnCore(core)
            io.execute { PlayerSettings.update(this) { it.withOwnCore(core) } }
        }
        change(f)
    }

    /** The core's options, as it has them now. */
    internal fun readCoreOptions() {
        coreOptions = app.deckard.data.CoreOptions.parse(Native.coreOptions(), app.deckard.data.CoreOptions.defaults(this, coreId))
            .cappedTo(if (raw.resolutionToScreen) app.deckard.data.CoreOptions.screenSize(this) else null)
    }

    /** One of the core's options to its next value ([step] -1: the one before). Kept for every game on this core. */
    internal fun cycleCoreOption(o: app.deckard.data.CoreOption, step: Int = 1) = cycleCoreOptionTo(o, o.next(step))

    internal fun cycleCoreOptionTo(o: app.deckard.data.CoreOption, v: String) {
        Native.setOption(o.key, v)
        val core = coreId
        val game = gameKey
        val keep = { s: PlayerSettings ->
            if (app.deckard.data.CoreOptions.perGame(o.key)) s.withGameOption(game, o.key, v, o.def) else s.withCoreOption(core, o.key, v, o.def)
        }
        raw = keep(raw)
        io.execute { PlayerSettings.update(this, keep) }
        readCoreOptions()
        // Paused, the picture only shows the change once the core runs a little.
        if (paused) nudge()
    }

    /** The name games show (PPSSPP's nickname): kept, and used from the next start. */
    internal fun setPlayerName(name: String) {
        val n = name.trim()
        raw = raw.copy(playerName = n)
        settings = settings.copy(playerName = n)
        io.execute { PlayerSettings.update(this) { it.copy(playerName = n) } }
    }

    /** The performance overlay's settings and black frames: every game's, even with a game's or an emulator's own on. */
    internal fun changePerf(f: (PlayerSettings) -> PlayerSettings) {
        raw = f(raw)
        settings = settings.copy(perfOverlay = raw.perfOverlay, perfLevel = raw.perfLevel, perfRight = raw.perfRight, blackFrames = raw.blackFrames)
        applyBlackFrames()
        io.execute { PlayerSettings.update(this, f) }
    }

    /** The resolution choices up to the screen's, or all of them; kept for every core. */
    internal fun toggleResolutionToScreen() {
        raw = raw.copy(resolutionToScreen = !raw.resolutionToScreen)
        settings = settings.copy(resolutionToScreen = raw.resolutionToScreen)
        io.execute { PlayerSettings.update(this) { it.copy(resolutionToScreen = !it.resolutionToScreen) } }
        readCoreOptions()
    }

    /** Every one of the core's options back to its default, with the ones only this game has. */
    internal fun resetCoreOptions() {
        coreOptions.options.filter { !app.deckard.data.CoreOptions.managed(it.key) && it.value != it.def }.forEach { Native.setOption(it.key, it.def) }
        val core = coreId
        val game = gameKey
        val drop = { s: PlayerSettings -> s.copy(coreOptions = s.coreOptions - core, gameOptions = s.gameOptions - game) }
        raw = drop(raw)
        io.execute { PlayerSettings.update(this, drop) }
        readCoreOptions()
        if (paused) nudge()
    }

    /** The Emulator settings page's Controls was opened: coming back lands on its row. */
    internal var coreFromControls = false

    /** Everything about the emulator back to the defaults, as on its page in Settings. A game's own settings stay. */
    internal fun resetCore() {
        val core = coreId
        val systems = app.deckard.data.Emulators.systemsOn(core).map { it.id }
        raw = raw.resetCore(core, systems)
        applySettings()
        Native.setRewindEnabled(settings.rewind)
        io.execute { PlayerSettings.update(this) { it.resetCore(core, systems) } }
        resetCoreOptions()
    }

    /** The quick settings on the Emulator settings page. */
    internal fun openCoreOptions() {
        coreFromControls = false
        readCoreOptions()
        panelControls = false; panelCustom = false; panelSlots = null; cheats.page = null
        panelCore = true; panelCoreAdvanced = false
        if (!panelOpen) openPanel(core = true) else panelFirst?.let { runCatching { it.requestFocus() } }
    }

    internal fun readAchievements() {
        raList = RaAchievement.parse(Native.raAchievements())
    }

    internal val canLoadSaves get() = !playingTogether

    /** The saves page (the game menu's Load a save), where the quick settings are. */
    internal fun openSaves() {
        val rom = File(intent.getStringExtra(EXTRA_ROM).orEmpty())
        savesNote = if (raHardcore) tr("Hardcore: save states are off, in-game saves aren't.") else null
        val sys = system
        io.execute {
            Native.saveSram()
            // The save in use is what's playing: nothing to load.
            val list = app.deckard.data.GameSaves.list(rom, sys, coreId).filter { !it.inUse }
            runOnUiThread {
                saves = list
                panelControls = false; panelCustom = false; panelCore = false; panelAch = false; panelLights = false
                panelSaves = true; panelSlots = null; cheats.page = null
                if (!panelOpen) openPanel()
            }
        }
    }

    /** Loads [save] into the running game: a state at once; an in-game save after a reset, keeping the one it replaces. */
    internal fun loadSave(save: app.deckard.data.GameSave) {
        if (playingTogether) return
        if (save.state && raHardcore) { savesNote = tr("No save states in hardcore."); return }
        val sys = system
        val base = File(intent.getStringExtra(EXTRA_ROM).orEmpty()).nameWithoutExtension
        io.execute {
            val ok = if (save.state) !GameSaves.ofPackedGame(save.file) && Native.loadState(save.file.path) else {
                Native.saveSram()
                app.deckard.data.GameSaves.backUp(sys, listOf(app.deckard.data.GameSaves.sram(sys, base))) && Native.loadSram(save.file.path)
            }
            runOnUiThread {
                if (ok) {
                    slots.find { it.file == save.file }?.let { slot = it.number }
                    closePanel()
                    show(Popup(null, tr("Loaded"), save.label, save.about, short = true))
                } else savesNote = if (save.state) tr("That state doesn't fit this game or emulator.") else tr("{0} can't take that save while it runs.", coreName)
            }
        }
    }

    internal fun importSave(uri: android.net.Uri) {
        io.execute {
            val save = app.deckard.data.GameSaves.import(this, uri)
            runOnUiThread { if (save == null) savesNote = tr("That file couldn't be read as a save.") else loadSave(save) }
        }
    }

    /** The quick settings on the Achievements page. */
    internal fun openAchievements() {
        readAchievements()
        panelControls = false; panelCustom = false
        panelCore = false
        panelAch = true; panelSaves = false; panelSlots = null; cheats.page = null
        if (!panelOpen) openPanel(ach = true) else panelFirst?.let { runCatching { it.requestFocus() } }
    }

    /** Pins [id] over the game, or unpins it. Up to three; a fourth replaces the oldest. */
    internal fun togglePin(id: Int) {
        val next = if (id in raPins) raPins - id else (raPins + id).takeLast(3)
        setPins(next)
    }

    private fun setPins(next: List<Int>) {
        raPins = next
        val game = gameKey
        raw = raw.copy(raPins = if (next.isEmpty()) raw.raPins - game else raw.raPins + (game to next))
        io.execute { PlayerSettings.update(this) { it.copy(raPins = if (next.isEmpty()) it.raPins - game else it.raPins + (game to next)) } }
    }

    /** [f] on the whole of player.json (this game's settings on or off, or reset). */
    private fun changeAll(f: (PlayerSettings) -> PlayerSettings) {
        changeShared(f)
        Native.setRewindEnabled(settings.rewind)
    }

    /** [f] on what every game shares, whatever profile is on (brightness). */
    private fun changeShared(f: (PlayerSettings) -> PlayerSettings) {
        raw = f(raw)
        applySettings()
        io.execute { PlayerSettings.update(this, f) }
    }

    internal fun toggleProfile() {
        val sys = system
        val game = gameKey
        val on = !profileOn
        val core = coreId
        changeAll { it.withProfile(sys, game, on, core) }
    }

    /** This game's own settings back to a copy of its core's (when on) or every game's. */
    internal fun resetProfile() {
        val sys = system
        val game = gameKey
        val core = coreId
        changeAll { it.resetProfile(sys, game, core) }
    }

    /** The Xbox button layout on or off (for Deckard as a whole, not a game's own). */
    internal fun setPlayers(p: app.deckard.data.Players) {
        if (p == settings.players) return
        if (secondIn) secondLeaves()
        // Who's who is worked out again from the next press on.
        pads[0].device = NO_DEVICE
        changeShared { it.copy(players = p) }
    }
    internal fun toggleXboxLayout() = changeAll { it.copy(xboxLayout = !it.xboxLayout) }

    internal fun cycleDsLayout(by: Int = 1) {
        val next = DsLayout.entries.step(dsLayout, by)
        change { it.copy(dsLayout = next) }
    }

    /** Opens the Custom layout's editor, switching to Custom first. */
    internal fun editScreens() {
        if (dsSwapped) dsSwapped = false
        if (!dsLayout.isCustom) change { it.copy(dsLayout = DsLayout.Custom) } else applyDsLayout()
        panelOpen = false
        editingScreens = true
    }

    /** Leaves the editor, keeping where the screens are (for wide or tall views, whichever this is). */
    internal fun finishEditingScreens() {
        editingScreens = false
        val d = dsScreens ?: return
        val slot = dsLayout.slot.coerceAtLeast(1)
        val tall = tallView
        change { it.withCustomScreens(slot, tall, d) }
        resumeGame()
    }

    /** Android's auto-rotate, for every app (the game follows it). */
    internal fun toggleRotation() { autoRotate = app.deckard.data.SystemRotation.toggle(this) }

    /** Brightness up or down a step ([dir] ±1), starting from the system's when it follows it. */
    internal fun stepBrightness(dir: Int) = setBrightness((shownBrightness ?: systemBrightness) + dir * 0.05f)

    internal fun setBrightness(v: Float) {
        val b = (Math.round(v.coerceIn(0.05f, 1f) * 20) / 20f)
        if (profileOn) change { it.copy(gameBrightness = b) } else changeShared { it.copy(brightness = b) }
    }

    /** Back a step: from this game's own to every game's, and from that to the system's. */
    internal fun followSystemBrightness() =
        if (profileOn) change { it.copy(gameBrightness = null) } else changeShared { it.copy(brightness = null) }

    private val audio by lazy { getSystemService(AudioManager::class.java) }

    internal fun changeVolume(v: Int) {
        if (profileOn && volumeMax > 0 && ownVolumeFits) {
            val own = v.coerceIn(0, volumeMax).toFloat() / volumeMax
            change { it.copy(gameVolume = own) }
            return
        }
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, volumeMax), 0)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    /** This game's own volume off: the usual one again. */
    internal fun usualVolume() { if (profileOn && settings.gameVolume != null) change { it.copy(gameVolume = null) } }

    /** Fast-forward: off, then 2×, 3×, 4×. */
    internal fun cycleFastForward(by: Int = 1) = changeControls { it.stepFastForward(by) }

    internal fun toggleRewind() {
        changeControls { it.copy(rewind = !it.rewind) }
        Native.setRewindEnabled(settings.rewind)
    }

    /** Volume, brightness, Wi-Fi and Bluetooth as they are now, for the panel. */
    private fun readDevice() {
        volumeMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        systemBrightness = runCatching { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
        val wifiOn = runCatching { getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
        val cm = getSystemService(ConnectivityManager::class.java)
        val onWifi = cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        wifiState = when { onWifi -> tr("Connected"); wifiOn -> tr("On, not connected"); else -> tr("Off") }
        val bt = runCatching { getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull()
        bluetoothState = when (bt) { true -> tr("On"); false -> tr("Off"); null -> tr("Not available") }
        autoRotate = app.deckard.data.SystemRotation.isOn(this)
    }

    /** Android's own Wi-Fi panel, over the game. */
    internal fun openWifi() = runCatching { startActivity(Intent(Settings.Panel.ACTION_WIFI)) }

    /** Android's Bluetooth settings (apps can't switch it themselves); Back comes back here. */
    internal fun openBluetooth() = runCatching { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }

    /** Loads the core and the game; returns what went wrong, or null. */
    private fun start(content: File): String? {
        val core = BuiltInCores.byId(intent.getStringExtra(EXTRA_CORE)) ?: return tr("Unknown built-in core.")
        val rom = intent.getStringExtra(EXTRA_ROM)?.let(::File) ?: return tr("No game was given.")
        if (!rom.isFile) return tr("The game file isn't there anymore:\n{0}", rom.path)
        val saves = BuiltInCores.saveDir(system).apply { mkdirs() }
        BuiltInCores.stateDir(system).mkdirs()
        val base = rom.nameWithoutExtension
        resumePath = GameSaves.resumeState(system, stateBase).path
        readSlots()
        slot = slots.filter { it.at != null }.maxByOrNull { it.at!! }?.number ?: 1
        gamePath = content.path
        consoleId = Systems.byId(system)?.raConsole ?: 0
        val sram = File(saves, "$base.srm")
        // First time here: start from the .sav another emulator left next to the game.
        // A copy, so that emulator keeps its own.
        if (!sram.exists()) {
            File(rom.parentFile, "$base.sav").takeIf { it.isFile && it.length() > 0 }
                ?.let { runCatching { it.copyTo(sram) } }
        }
        // Known before starting: FCEUmm plays on with a file that's another one.
        if (core == BuiltInCores.fceumm || core == BuiltInCores.blastem || core == BuiltInCores.pcefast) if (!Bios.ready(system)) return Bios.problem(system)
        if (core == BuiltInCores.pcefast && content.extension.lowercase() == "sgx")
            return tr("This is a SuperGrafx game, which {0} can't play. Choose another emulator in the game's options.", core.name)
        fun load() = Native.load(core.lib, content.path, BuiltInCores.systemDir().path, saves.path, sram.path)
        var failed = load()
        // Mesen-S starts a game without its chip's file all the same, and the game hangs. For the DSP-1
        // (Super Mario Kart, Pilotwings) it has a stand-in that needs none.
        val chip = Native.missingChip()
        if (chip != null && chip.startsWith("dsp1")) {
            Native.setOption("mesen-s_hle_coprocessor", "enabled")
            failed = load()
        } else if (chip != null) {
            Native.unload()
            return Bios.chipProblem(chip)
        }
        // A Sega CD game from another region than the BIOS there.
        return if (failed == null) null else Bios.problem(system) ?: failed
    }

    private var gamePath = ""
    private var consoleId = 0

    /** Whether the game is to be played in hardcore; the server may still say no. */
    private fun hardcoreAsked(): Boolean {
        val prefs = Prefs(this)
        // WideDS writes to the game's memory (its camera, for the wider view), which hardcore's rules don't allow.
        return coreId != BuiltInCores.wideds.id && prefs.raMode == RaMode.Hardcore && prefs.raPlayUser != null && prefs.raToken != null && consoleId != 0
    }

    /**
     * Signs in and loads the game's achievements, when there's a sign-in and
     * RetroAchievements knows the system. Hardcore without a connection
     * plays casual this time.
     */
    /**
     * Back to where the game was when it was closed. Not in hardcore, which
     * doesn't allow loading states (decided from the setting: the connection
     * check comes later).
     */
    private fun resume() {
        val picked = intent.getStringExtra(EXTRA_STATE)
        val file = File(picked ?: resumePath)
        // One from before Deckard unpacked .7z games (0.50): there's no game in it to go back to.
        if (picked == null && (!settings.resume || GameSaves.ofPackedGame(file)) || !file.isFile) return
        if (hardcoreAsked()) {
            if (picked != null) show(Popup(null, tr("No save states in hardcore"), tr("RetroAchievements' rules"), null, short = true))
            return
        }
        // The DS has two emulators with one in-game save: a save made since on the other one would be lost
        // under the older one in this state. The game starts from it, and the state goes to the backups.
        val sram = GameSaves.sram(system, gameBase)
        if (picked == null && system == "nds" && sram.lastModified() > file.lastModified() + 5_000) {
            if (GameSaves.backUp(system, listOf(file))) file.delete()
            show(Popup(null, tr("Starts from the in-game save"), title, tr("It's newer than where you left off here, which is in Load a save")))
            return
        }
        if (picked != null) {
            val ok = !GameSaves.ofPackedGame(file) && Native.loadState(picked)
            if (ok) slots.find { it.file == file }?.let { slot = it.number }
            show(Popup(null, tr("Save state"), if (ok) tr("Loaded") else tr("It doesn't fit this game or emulator"), null, short = true))
        } else if (Native.loadState(resumePath)) {
            show(Popup(null, tr("Picked up where you left off"), title, tr("Reset in the menu starts over"), short = true))
        }
    }

    /** Keeps where the game is now, for [resume] next time; in hardcore there's nothing to keep. */
    private fun keepResumePoint() {
        if (!settings.resume || playingTogether) return
        val path = resumePath
        if (raHardcore) { io.execute { File(path).delete() }; return }
        io.execute { Native.saveState(path) }
    }

    private fun startAchievements() {
        val prefs = Prefs(this)
        val user = prefs.raPlayUser
        val token = prefs.raToken
        raMode = prefs.raMode
        if (raMode == RaMode.Off || consoleId == 0) return
        if (user == null || token == null) {
            if (prefs.raUser != null && !prefs.raPlayLeft) remindToSignIn()
            return
        }
        val connect = RaConnect(this).apply {
            clientClause = Native.raUserAgentClause()
            romPath = intent.getStringExtra(EXTRA_ROM)
        }
        RaBridge.connect = connect
        RaBridge.listener = ::onRaEvent
        io.execute {
            val online = connect.online()
            val hardcore = raMode == RaMode.Hardcore && online
            if (online) connect.flush(user, token)
            runOnUiThread {
                raHardcore = hardcore
                if (hardcore) cheats.apply()   // none, even one turned on just before this was known
                if (raMode == RaMode.Hardcore && !online) {
                    show(Popup(null, tr("Offline"), tr("Playing in casual this time"), tr("Hardcore needs a connection")))
                    giveCheats()
                }
            }
            Native.raStart(user, token, hardcore, consoleId, gamePath)
        }
    }

    /**
     * With a RetroAchievements profile but no sign-in for playing (a reinstall loses it), nothing
     * can be earned: said once a day. Kept as a file's date: Deckard's settings belong to its other process.
     */
    private fun remindToSignIn() {
        val said = File(filesDir, "ra/sign-in-reminder")
        val today = java.time.LocalDate.now()
        val last = said.lastModified()
        if (last > 0 && Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today) return
        runCatching { said.parentFile?.mkdirs(); said.writeText("") }
        show(Popup(null, "RetroAchievements", tr("You're not signed in to earn achievements"),
            tr("Settings → RetroAchievements → Earn achievements in Deckard")))
    }

    private fun onRaEvent(e: RaEvent) {
        when (e.type) {
            RaEvent.LOADED -> {
                raGame = e.title
                val (got, of) = e.description.orEmpty().split('/').map { it.toIntOrNull() ?: 0 } + listOf(0, 0)
                raUnlocked = got
                raTotal = of
                show(Popup(
                    e.badge, if (raHardcore) "Hardcore" else "Casual", e.title ?: title,
                    when {
                        of == 0 -> tr("No achievements for this game yet")
                        got == of -> tr("Every achievement earned")
                        else -> tr("{0} of {1} achievements earned", got, of)
                    },
                ))
            }
            RaEvent.LOAD_FAILED -> show(Popup(null, "RetroAchievements", loadFailure(e.description), null))
            RaEvent.LOGIN_FAILED -> show(Popup(null, "RetroAchievements", tr("Couldn't sign in"), e.description))
            RaEvent.UNLOCKED -> {
                // The server's notices come as made-up achievements worth 0 points (e.g. "Warning: Unknown Emulator").
                if (e.extra == "0" && e.title.orEmpty().startsWith("Warning", ignoreCase = true)) {
                    if (raHardcore && e.description.orEmpty().contains("hardcore", ignoreCase = true)) {
                        // RetroAchievements hasn't approved Deckard for hardcore yet: keep playing, as casual.
                        Native.raLeaveHardcore()
                        raHardcore = false
                        giveCheats()
                        show(Popup(null, tr("Hardcore isn't available yet"), tr("Playing in casual"),
                            tr("RetroAchievements hasn't approved Deckard for hardcore")))
                    } else {
                        show(Popup(null, "RetroAchievements", e.title.orEmpty().removePrefix("Warning: "), e.description))
                    }
                    return
                }
                raUnlocked += 1
                // Pinned and now earned: its job is done.
                if (e.id in raPins) setPins(raPins - e.id)
                if (raList.isNotEmpty()) readAchievements()
                val pts = e.extra?.toIntOrNull()
                show(Popup(e.badge, tr("Achievement unlocked"), e.title.orEmpty(),
                    listOfNotNull(pts?.let { if (it == 1) tr("1 point") else tr("{0} points", it) }, e.description).joinToString(" · "), earned = true))
            }
            RaEvent.GAME_COMPLETED -> show(Popup(
                e.badge, if (e.extra == "hardcore") tr("Mastered") else tr("Completed"), e.title ?: title, tr("Every achievement earned"), earned = true,
            ))
            RaEvent.TRACKER_SHOW, RaEvent.TRACKER_UPDATE -> trackers[e.id] = e.extra.orEmpty()
            RaEvent.TRACKER_HIDE -> trackers.remove(e.id)
            RaEvent.LEADERBOARD_STARTED -> show(Popup(null, tr("Leaderboard attempt"), e.title.orEmpty(), e.description, short = true))
            RaEvent.LEADERBOARD_FAILED -> show(Popup(null, tr("Leaderboard attempt failed"), e.title.orEmpty(), null, short = true))
            RaEvent.LEADERBOARD_SUBMITTED -> show(Popup(null, tr("Leaderboard score sent"), e.title.orEmpty(), e.extra, short = true))
            RaEvent.SERVER_ERROR -> show(Popup(null, "RetroAchievements", e.description ?: tr("The server refused a request"), null))
            RaEvent.DISCONNECTED -> show(Popup(null, tr("Connection lost"), tr("Unlocks are kept"), tr("They're sent when the connection is back"), short = true))
            RaEvent.RECONNECTED -> show(Popup(null, tr("Back online"), tr("Unlocks sent"), null, short = true))
        }
    }

    private fun loadFailure(why: String?): String = when {
        why == null -> tr("Couldn't load the achievements")
        why.contains("unknown game", ignoreCase = true) || why.contains("not recognized", ignoreCase = true) ->
            tr("This version of the game has no achievements")
        else -> why
    }

    private fun show(p: Popup) {
        // Said already, and still showing or next in line (a button pressed twice).
        if (popups.lastOrNull() == p) return
        popups.add(p)
    }

    /** Playing together: the N64 core's room (an environment variable its emulation thread reads), or PSP ad hoc. */
    private fun setUpTogether() {
        val room = intent.getStringExtra(EXTRA_NETPLAY)
        val adhoc = intent.getStringExtra(EXTRA_ADHOC)
        runCatching {
            if (room != null) android.system.Os.setenv("N64_NETPLAY", room, true)
            else android.system.Os.unsetenv("N64_NETPLAY")
        }
        if (adhoc != null) {
            Native.setOption("ppsspp_enable_wlan", "enabled")
            // A MAC address of this device's own, the same every time, so games tell the players apart.
            val id = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.ANDROID_ID).orEmpty()
            val hex = String.format("%012x", (id.hashCode().toLong() shl 16 xor id.reversed().hashCode().toLong()) and 0xFFFFFFFFFFFFL)
            hex.forEachIndexed { i, c ->
                // The first byte: a locally made, single-device address (its low bits 1 0)
                val d = if (i == 1) "26ae"[c.digitToInt(16) % 4] else c
                Native.setOption("ppsspp_change_mac_address%02d".format(i + 1), d.toString())
            }
            if (adhoc == "host") {
                Native.setOption("ppsspp_enable_builtin_pro_ad_hoc_server", "enabled")
                Native.setOption("ppsspp_change_pro_ad_hoc_server_address", "localhost")
            } else {
                Native.setOption("ppsspp_enable_builtin_pro_ad_hoc_server", "disabled")
                Native.setOption("ppsspp_change_pro_ad_hoc_server_address", "IP address")
                val digits = adhoc.split('.').joinToString("") { it.padStart(3, '0') }
                digits.forEachIndexed { i, c -> Native.setOption("ppsspp_pro_ad_hoc_server_address%02d".format(i + 1), c.toString()) }
            }
        }
        playingTogether = room != null || adhoc != null
    }

    /** The room's news while playing together: a player gone, the games apart, or the core giving up. */
    private val watchRoom = object : Runnable {
        override fun run() {
            Native.netplayNote()?.let { show(Popup(null, tr("Playing together"), roomNote(it), null, short = true)) }
            if (Native.shutdownAsked()) {
                running = false
                loadError = tr("Couldn't play together.\n") + (lastRoomNote ?: tr("The room closed."))
                return
            }
            handler.postDelayed(this, 500)
        }
    }
    private var lastRoomNote: String? = null

    /** The core's netplay line, in Deckard's words. */
    private fun roomNote(line: String): String {
        val text = when {
            line.startsWith("can't join (4)") -> tr("The host's game can't be reached. Is it still open, on the same Wi-Fi?")
            line.startsWith("can't join (5)") -> tr("That player is taken, or the room is full.")
            line.startsWith("can't join (6)") -> tr("Your copy of the game isn't the same as the host's.")
            line.contains("de-synced") -> tr("The games went out of step. Start again from Play together.")
            line.contains("has disconnected") -> tr("Player ") + line.substringAfter("player ").substringBefore(' ') + tr(" left")
            line.contains("lost connection") || line.contains("connection lost") -> tr("Lost the connection to the host")
            line.contains("waiting for player") -> tr("Waiting for player ") + line.substringAfter("player ").trim()
            line.contains("is back") -> tr("Player ") + line.substringAfter("player ").substringBefore(' ') + tr(" is back")
            else -> line
        }
        lastRoomNote = text
        return text
    }

    private fun notTogether(what: String) =
        show(Popup(null, tr("{0} is off", what), tr("Not while playing together"), null, short = true))

    private val rotationKeeper by lazy { app.deckard.data.SystemRotation.Keeper(this) }

    override fun onResume() {
        super.onResume()
        seeThrough(false)
        openingDeckard = false
        pictureUnder = false
        app.deckard.data.RunningGame.noteFront(this, true)
        rotationKeeper.start()
        app.deckard.data.ControllerStyle.read(this)
        app.deckard.data.StickLights.start(this)
        if (raw.steamController) steam.start()
        app.deckard.data.StickLights.onOwn = { l -> if (profileOn) change { it.copy(lights = l) } }
        applyLights()
        // Deckard's Settings may have been used meanwhile, with the game waiting (loading also sets the button guide).
        val now = PlayerSettings.load(this)
        raw = raw.copy(gameMenuTiles = now.gameMenuTiles, holdForMenu = now.holdForMenu, backButtons = now.backButtons)
        settings = settings.copy(gameMenuTiles = now.gameMenuTiles, backButtons = now.backButtons)
        readKeys()
        if (loadError != null || isFinishing) return
        glView?.onResume()
        Native.audioStart()
        running = !paused
        app.deckard.data.GameVolume.takeOff(this)   // one left behind by a game that ended without a goodbye
        readDevice()
        onScreen = true
        applyVolume()
        handler.postDelayed(autosave, 10_000)
        markPlay(app.deckard.data.PlayMarks.SHOWN)
        handler.postDelayed(stillPlaying, app.deckard.data.PlayMarks.EVERY_MS)
    }

    override fun onPause() {
        super.onPause()
        steam.stop()
        handler.removeCallbacks(menuHold)
        menuHeld = false
        if (openingDeckard && loadError == null && !isFinishing) leaveUnderMenu()
        app.deckard.data.RunningGame.noteFront(this, false)
        rotationKeeper.stop()
        app.deckard.data.StickLights.stop()
        handler.removeCallbacks(autosave)
        handler.removeCallbacks(stillPlaying)
        if (loadError != null) return
        markPlay(app.deckard.data.PlayMarks.LEFT)
        leaveVolume()
        running = false
        Native.audioStop()
        rumble.want(0)
        rumble2.want(0)
        if (settings.resume && !playingTogether && !raHardcore) Native.captureState()
        glView?.onPause()
        io.execute { Native.saveSram() }
        keepResumePoint()
    }

    override fun onDestroy() {
        super.onDestroy()
        rumble.end()
        rumble2.end()
        RaBridge.listener = null
        handler.removeCallbacks(watchRoom)
        getSystemService(android.hardware.display.DisplayManager::class.java).unregisterDisplayListener(watchDisplay)
        getSystemService(android.hardware.input.InputManager::class.java).unregisterInputDeviceListener(watchPads)
        if (isFinishing) {
            if (playingTogether) Native.netplayAbort()   // a wait on the room ends at once
            // Saves the cartridge, then ends the player's process for a clean next start.
            io.execute {
                Native.unload()
                Process.killProcess(Process.myPid())
            }
        }
    }

    private fun quit() {
        running = false
        app.deckard.data.RunningGame.clear(this)
        finishAndRemoveTask()
    }

    /** Stops the game for a menu or the panel: buttons let go, normal speed, the save written. */
    private fun pauseGame() {
        running = false
        Native.clearButtons()
        stopSpeed()
        io.execute { Native.saveSram() }
    }

    private fun resumeGame() {
        if (paused) return
        pads.forEach { it.release() }
        Native.clearButtons()
        running = true
    }

    /** The menu and the quick settings side by side: always with two buttons, else as set (Settings → Emulation → Menu button). */
    internal val together get() = twoButtons || settings.menuTogether
    /** Two buttons under the screen: Home opens Deckard's side menu, the menu button (Back) the game's menu and quick settings (see [app.deckard.data.MenuButtons]). */
    internal val twoButtons get() = app.deckard.data.MenuButtons.two(raw)

    // Home leaves the game: with two menu buttons, Deckard brings it back with the menu open.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!twoButtons && !openingDeckard || loadError != null || isFinishing) return
        leaveUnderMenu()
    }

    private fun leaveUnderMenu() {
        openingDeckard = false
        app.deckard.data.MenuButtons.noteLeft(this)
        // Before Deckard comes up, which waits for this: its side menu opens over this picture.
        running = false
        if (pictureUnder) { pictureUnder = false; return }
        glView?.let { app.deckard.data.GameShot.take(this, it) }
        // Android slides a task that's left off the screen, over the one that comes. Deckard shows the picture
        // by now, so the player goes out of sight first, and there's nothing to see sliding.
        if (app.deckard.data.GameShot.waitShown(this)) seeThrough(true)
    }

    private fun seeThrough(on: Boolean) {
        val alpha = if (on) 0f else 1f
        if (window.attributes.alpha != alpha) window.attributes = window.attributes.apply { this.alpha = alpha }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        when {
            intent.getBooleanExtra(EXTRA_CLOSE, false) -> quit()
            loadError != null -> {}
            intent.getBooleanExtra(EXTRA_PANEL, false) -> {
                if (editingScreens) finishEditingScreens()
                if (!panelOpen) openMenu()
            }
            intent.getBooleanExtra(EXTRA_RESUME, false) -> if (!editingScreens) closePanel()
        }
    }

    /** Home, the left of two buttons, where Android hands it over, or the only button held: Deckard's side menu, with the game waiting here. */
    private fun homeButton() {
        if (loadError != null || openingDeckard) return
        openingDeckard = true
        // Android 14 puts this window over Deckard for a frame when it goes from one to the other: going see-through
        // only then was a frame too late, and the game flashed over the menu. So Deckard, under this window, shows the
        // game's picture first; then this goes out of sight, which can't be seen, and only then Deckard comes up.
        running = false
        glView?.let { app.deckard.data.GameShot.take(this, it) }
        sendBroadcast(
            android.content.Intent(app.deckard.MainActivity.ACTION_HOLD_PICTURE).setPackage(packageName)
                .addFlags(android.content.Intent.FLAG_RECEIVER_FOREGROUND),
        )
        awaitPictureUnder(android.os.SystemClock.uptimeMillis() + 250)
    }

    /** Without an answer (Android closed Deckard behind the game), Deckard is opened all the same. */
    private fun awaitPictureUnder(until: Long) {
        if (!openingDeckard || isFinishing) return
        when {
            app.deckard.data.GameShot.takeShown(this) -> {
                pictureUnder = true
                seeThrough(true)
                // Once Android has applied it.
                val view = window.decorView
                view.postOnAnimation { view.postOnAnimation { view.postOnAnimation { openDeckard() } } }
            }
            android.os.SystemClock.uptimeMillis() > until -> openDeckard()
            else -> handler.postDelayed({ awaitPictureUnder(until) }, 4)
        }
    }

    private fun openDeckard() {
        if (!openingDeckard || isFinishing) return
        runCatching {
            startActivity(
                android.content.Intent(this, app.deckard.MainActivity::class.java)
                    .putExtra(app.deckard.MainActivity.EXTRA_FROM_GAME, true)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                android.app.ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle(),
            )
        }.onFailure {
            openingDeckard = false
            pictureUnder = false
            seeThrough(false)
            running = !paused
        }
    }

    /** Side by side, which one takes focus when they open: 0 the menu, 1 the quick settings. */
    internal var startSide by mutableStateOf(0)
    internal var menuFirst: FocusRequester? = null
    internal var panelFirst: FocusRequester? = null

    private fun openMenu(side: Int = 0) {
        if (loadError != null) return
        note = null
        if (together) {
            startSide = side
            panelControls = false; panelCustom = false
            panelCore = false
            panelAch = false; panelSaves = false; panelLights = false; panelSlots = null; cheats.page = null
            readDevice()
            panelOpen = true
        }
        menuOpen = true
        pauseGame()
        discs = Native.discs().let { it[0] to it[1] }
    }

    private fun closeMenu() {
        menuOpen = false
        if (together) closePanel() else resumeGame()
    }

    internal fun openPanel(core: Boolean = false, ach: Boolean = false) {
        if (loadError != null) return
        panelCore = core; panelCoreAdvanced = false
        panelAch = ach
        if (together) {
            // Already beside the menu: just go there.
            if (menuOpen) panelFirst?.let { runCatching { it.requestFocus() } } else openMenu(side = 1)
            return
        }
        menuOpen = false
        panelControls = false; panelCustom = false
        readDevice()
        panelOpen = true
        pauseGame()
    }

    internal fun closePanel() {
        panelOpen = false
        panelCore = false
        panelAch = false; panelSaves = false; panelLights = false; panelSlots = null; cheats.page = null
        menuOpen = false
        panelCustom = false
        stopWaiting()
        resumeGame()
    }

    // ---- controls ----

    /** The Xbox button layout, when it's on: the game and the menus get A and B, X and Y swapped. */
    private val buttonSwap = app.deckard.data.ButtonSwap()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // In the menu or the panel after a touch: buttons bring the focus (and its highlight) back.
        val pad = paused && event.action == KeyEvent.ACTION_DOWN && (KeyEvent.isGamepadButton(event.keyCode) || event.keyCode in dpadBits)
        val afterTouch = pad && (keyFocus.takeTouched() || keyFocus.inputMode?.inputMode != androidx.compose.ui.input.InputMode.Keyboard)
        if (pad) keyFocus.inputMode?.let { if (it.inputMode != androidx.compose.ui.input.InputMode.Keyboard) it.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard) }
        if (pad && !editingScreens && recoverFocus(event, afterTouch)) return true
        val handled = buttonSwap.dispatch(event, raw.xboxLayout && !app.deckard.data.ControllerStyle.available, ::handleKey)
        if (pad && !handled) {
            val d = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> androidx.compose.ui.focus.FocusDirection.Up
                KeyEvent.KEYCODE_DPAD_DOWN -> androidx.compose.ui.focus.FocusDirection.Down
                KeyEvent.KEYCODE_DPAD_LEFT -> androidx.compose.ui.focus.FocusDirection.Left
                KeyEvent.KEYCODE_DPAD_RIGHT -> androidx.compose.ui.focus.FocusDirection.Right
                else -> null
            }
            if (d != null && keyFocus.focus?.moveFocus(d) == true) return true
        }
        return handled
    }

    /** Nothing focused in the menu or the panel after a touch: the D-pad's first press brings the highlight back. */
    private fun recoverFocus(event: KeyEvent, afterTouch: Boolean): Boolean {
        if (!paused || event.action != KeyEvent.ACTION_DOWN) return false
        val d = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> androidx.compose.ui.focus.FocusDirection.Up
            KeyEvent.KEYCODE_DPAD_DOWN -> androidx.compose.ui.focus.FocusDirection.Down
            KeyEvent.KEYCODE_DPAD_LEFT -> androidx.compose.ui.focus.FocusDirection.Left
            KeyEvent.KEYCODE_DPAD_RIGHT -> androidx.compose.ui.focus.FocusDirection.Right
            else -> return false
        }
        return keyFocus.recover(d, afterTouch)
    }

    internal val keyFocus = app.deckard.KeyFocus()

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        keyFocus.touch(ev)
        return super.dispatchTouchEvent(ev)
    }

    // ---- two players ----

    /** This game can be played by two here: a second controller is player 2. */
    internal val canBeTwo get() = !playingTogether && BuiltInCores.secondPort(coreId, system) != null
    private val twoPlayers get() = settings.players != app.deckard.data.Players.One && canBeTwo

    /** The gamepads connected to the device; the rest are its own buttons (see [app.deckard.data.Controllers]). */
    private var gamepads = emptySet<Int>()

    /**
     * Who [e] comes from: 0 or 1. The first gamepad used in the game is player 1's, and
     * the next one a [press] comes from is player 2's. The handheld's own buttons are player 1's
     * as well; with [app.deckard.data.Players.Handheld] they're a controller like the others, and
     * give player 1 up to a gamepad. A third one counts as player 1's.
     * [twin] tells a press player 1's controller made at the same moment: some handhelds
     * report their own under two devices, and that's nobody new.
     */
    private fun playerOf(e: android.view.InputEvent, press: Boolean, twin: (Pad) -> Boolean): Int {
        val (one, two) = pads
        if (!twoPlayers) return 0
        if (e.deviceId == two.device) return 1
        if (!press || e.deviceId == one.device) return 0
        if (!app.deckard.data.SteamControllers.isOne(e.deviceId) && e.device?.let(app.deckard.data.Controllers::isPad) != true) return 0
        val own = e.deviceId !in gamepads
        if (own && settings.players == app.deckard.data.Players.Auto) return 0
        if (one.device == NO_DEVICE) { one.device = e.deviceId; return 0 }
        if (two.device != NO_DEVICE || twin(one)) return 0
        // The first gamepad is player 1, whoever was playing on the handheld.
        val takesOver = !own && one.device !in gamepads
        two.device = if (takesOver) one.device else e.deviceId
        if (takesOver) { one.device = e.deviceId; letGo(0) }
        rumble2.controller = two.device
        rumble2.handheld = two.device !in gamepads
        secondIn = true
        // Its sticks were player 1's until now.
        one.stickMask = 0
        Native.setButtons(0, one.keyMask)
        Native.setLeftStick(0, 0f, 0f)
        Native.setRightStick(0, 0f, 0f)
        val port = BuiltInCores.secondPort(coreId, system) ?: 1
        io.execute { Native.setSecondPort(port) }
        show(Popup(null, tr("Second controller"), if (takesOver) tr("The handheld is player 2 now") else tr("Player 2 is in"), tr("Swap them in the game's menu. Emulator settings, Controls: who each one is"), icon = Icons.Rounded.Group))
        return if (takesOver) 0 else 1
    }

    /** Everything let go on player [p]'s controller. */
    private fun letGo(p: Int) {
        pads[p].release()
        Native.setButtons(p, 0)
        Native.setTriggers(p, 0f, 0f)
        Native.setLeftStick(p, 0f, 0f)
        Native.setRightStick(p, 0f, 0f)
    }

    private fun secondLeaves() {
        pads[1].device = NO_DEVICE
        secondIn = false
        letGo(1)
        rumble2.want(0)
        if (BuiltInCores.emptySecondPort(coreId)) io.execute { Native.setSecondPort(0) }
    }

    /** Player 1's controller becomes player 2's, and the other way round. */
    private fun swapPlayers() {
        val (one, two) = pads
        if (two.device == NO_DEVICE) return
        if (one.device == NO_DEVICE) {
            // Player 1's went away: the one left takes its place, alone.
            one.device = two.device
            rumble.controller = one.device
            secondLeaves()
            return
        }
        one.device = two.device.also { two.device = one.device }
        rumble.controller = one.device
        rumble2.controller = two.device
        rumble2.handheld = two.device !in gamepads
        letGo(0)
        letGo(1)
    }

    private fun swapAndPlay() {
        swapPlayers()
        show(Popup(null, tr("Second controller"), tr("Controllers swapped"), null, short = true, icon = Icons.Rounded.SwapHoriz))
        closeMenu()
    }

    private fun readGamepads() {
        gamepads = app.deckard.data.Controllers.gamepads(this)
    }

    /** A controller went away: nothing stays pressed, and its place is free for the next one. */
    private val watchPads = object : android.hardware.input.InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(id: Int) = readGamepads()
        override fun onInputDeviceChanged(id: Int) = readGamepads()
        override fun onInputDeviceRemoved(id: Int) {
            readGamepads()
            pads.forEach { if (it.stickFrom == id) it.stickFrom = NO_DEVICE }
            if (id == pads[1].device) {
                secondLeaves()
                show(Popup(null, tr("Second controller"), tr("Player 2 left"), null, short = true, icon = Icons.Rounded.Group))
            } else if (id == pads[0].device) {
                pads[0].device = NO_DEVICE
                letGo(0)
                // Player 2's is the only one left: it's player 1's now.
                if (secondIn) {
                    letGo(1)
                    swapPlayers()
                    show(Popup(null, tr("Second controller"), tr("The one left is player 1"), null, short = true, icon = Icons.Rounded.Group))
                }
            } else {
                // One that shared player 1 with another: nothing of it stays pressed.
                letGo(0)
            }
        }
    }

    /** A 2026 Steam Controller, which Android doesn't count among its own. */
    private val steam by lazy {
        app.deckard.data.SteamControllers(this) { id, there -> if (there) watchPads.onInputDeviceAdded(id) else watchPads.onInputDeviceRemoved(id) }
    }

    private fun handleKey(event: KeyEvent): Boolean {
        if (event.deviceId != pads[1].device) rumble.controller = event.deviceId
        if (isMenuButton(event)) {
            // Choosing a shortcut's button: held, it's half of the pair; let go without another, nothing is chosen.
            if (capturingShortcut != null) {
                if (event.action == KeyEvent.ACTION_DOWN) capturingPair = true
                else if (capturingPair) { capturingPair = false; stopWaiting() }
                return true
            }
            // Let go after the pair was chosen.
            if (capturingPair) {
                if (event.action == KeyEvent.ACTION_UP) capturingPair = false
                return true
            }
            menuButton(event)
            return true
        }
        // Home under the screen (two buttons): the menu, or closes whatever is open.
        if (app.deckard.data.MenuButtons.isHomeButton(event)) {
            if (twoButtons && event.action == KeyEvent.ACTION_UP) homeButton()
            return true
        }
        val code = app.deckard.data.BackButtons.code(event) ?: event.keyCode
        if (rewindShortcutKey != 0 && code == rewindShortcutKey && event.action == KeyEvent.ACTION_UP) {
            rewindShortcutKey = 0
            hotkey(BIT_REWIND, false)
            return true
        }
        if (event.action == KeyEvent.ACTION_UP && customSwallow.remove(code)) return true
        if (capturingCustom && captureCustomKey(event, code)) return true
        if (swallowUp != 0 && event.keyCode == swallowUp && event.action == KeyEvent.ACTION_UP) {
            swallowUp = 0
            return true
        }
        capturingShortcut?.let { sc ->
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
                (KeyEvent.isGamepadButton(event.keyCode) || app.deckard.data.BackButtons.code(event) != null)
            ) {
                // A, which asked for it, reported a second time.
                if (event.eventTime - captureAsked < 150) return true
                // With the menu button only an ordinary one can go: pairs are kept by its key.
                val pair = capturingPair && code > 0
                changeControls { if (pair) it.assignShortcut(sc, code) else it.assignAlone(sc, code) }
                capturingShortcut = null
                customSwallow.add(code)
                return true
            }
        }
        // The panel's Controls page is waiting for a button: this one.
        if (capturing != null && event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0 && KeyEvent.isGamepadButton(event.keyCode) && code !in ownButtons
        ) {
            // Start, which asked for it, reported a second time.
            if (capturing != null && capturingMore && code == KeyEvent.KEYCODE_BUTTON_START && event.eventTime - captureAsked < 150) return true
            val more = capturingMore
            capturing?.let { a -> changeControls { if (more) it.addKey(a, code) else it.assign(a, code) } }
            capturing = null
            swallowUp = code
            return true
        }
        // The Steam Controller's three dots: the quick settings, unless it has something else to do.
        if (code == app.deckard.data.SteamReport.QUICK && app.deckard.data.SteamControllers.isOne(event.deviceId) &&
            loadError == null && code !in ownButtons && code !in keyMasks && !editingScreens
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) { if (panelOpen) closePanel() else openPanel() }
            return true
        }
        // Side by side: L1 and R1 go from the menu to the quick settings and back.
        if (menuOpen && panelOpen && (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 || event.keyCode == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1) { panelControls = false; panelCustom = false; menuFirst?.let { runCatching { it.requestFocus() } } }
                else panelFirst?.let { runCatching { it.requestFocus() } }
            }
            return true
        }
        // Y in the menu: the quick settings (wherever the menu's focus is, or with none). Open already, Y is their rows'.
        if (menuOpen && !panelOpen && event.keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) openPanel()
            return true
        }
        if (loadError != null || paused) return super.dispatchKeyEvent(event)
        val press = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && (KeyEvent.isGamepadButton(event.keyCode) || event.keyCode in dpadBits)
        val player = playerOf(event, press) { one -> code == one.lastKey && event.eventTime - one.lastKeyAt < 150 }
        val pad = pads[player]
        if (press) { pad.lastKey = code; pad.lastKeyAt = event.eventTime }
        if (!menuHeld && comboKey(event, code, pad, player)) return true
        // A button with a shortcut of its own: no menu button needed.
        (ownButtons[code] as? app.deckard.data.BackTarget.Direct)?.let { t ->
            if (player != 0) return true
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val duplicate = code == lastHotkey && event.eventTime - lastHotkeyTime < 150
                lastHotkey = code
                lastHotkeyTime = event.eventTime
                if (menuHeld) { handler.removeCallbacks(menuHold); comboUsed = true }
                if (!duplicate) shortcut(t.shortcut, code)
            }
            return true
        }
        if (menuHeld && player == menuPlayer) {
            // Menu button held: this button is a shortcut, and the game doesn't see it.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                handler.removeCallbacks(menuHold)
                settings.shortcutFor(event.keyCode)?.let {
                    comboUsed = true
                    shortcut(it, event.keyCode)
                }
            }
            return true
        }
        // Made to do nothing: Android mustn't turn it into something else (B into Back).
        if (code in ownButtons && ownButtons[code] == null) return true
        val mask = keyMasks[code] ?: return super.dispatchKeyEvent(event)   // volume etc. stay Android's
        if (event.action == KeyEvent.ACTION_DOWN) pad.keysHeld.add(code)
        else if (event.action == KeyEvent.ACTION_UP) pad.keysHeld.remove(code)
        if (mask >= 1 shl 16) {
            if (player != 0) return true   // the game's speed is player 1's
            // Another button on the same action is still down.
            if (event.action == KeyEvent.ACTION_UP && pad.keysHeld.any { keyMasks[it] == mask }) return true
            val down = event.action == KeyEvent.ACTION_DOWN
            // Some handhelds report the pad twice: a second press within 150 ms is the same one.
            val duplicate = down && code == lastHotkey && event.eventTime - lastHotkeyTime < 150
            if (down) { lastHotkey = code; lastHotkeyTime = event.eventTime }
            if (event.repeatCount == 0 && !duplicate) hotkey(Integer.numberOfTrailingZeros(mask), down)
            return true
        }
        // Everything held, so letting go of a combination leaves what another button still presses.
        val keys = heldMask(pad)
        pad.keyMask = keys or comboMask(pad)
        // Select + Start together: the menu (the game doesn't see the pair), unless one button was made to press both.
        val pair = (1 shl SELECT) or (1 shl START)
        if (keys and pair == pair && pad.keysHeld.none { (keyMasks[it] ?: 0) and pair == pair }) {
            openMenu()
            return true
        }
        Native.setButtons(player, pad.keyMask or pad.stickMask)
        return true
    }

    private fun heldMask(pad: Pad) = pad.keysHeld.fold(0) { m, k -> m or (keyMasks[k] ?: 0) } and 0xFFFF
    private fun comboMask(pad: Pad) = pad.combos.values.fold(0) { m, x -> m or x }

    /**
     * The custom shortcuts of several buttons: on when the last of them goes down, off when any is let go.
     * True when this button is busy with one, so nothing else sees it. The first one pressed does its usual
     * thing until the others join: waiting for them would delay every press.
     */
    private fun comboKey(event: KeyEvent, code: Int, pad: Pad, player: Int): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            pad.down.remove(code)
            if (!pad.spent.remove(code)) return false
            pad.combos.keys.removeAll { code in it }
            if (pad.rewinding?.contains(code) == true) { pad.rewinding = null; hotkey(BIT_REWIND, false) }
        } else {
            if (event.action != KeyEvent.ACTION_DOWN) return false
            if (code in pad.spent) return true
            if (event.repeatCount > 0 || combos.none { code in it.key }) return false
            pad.down.add(code)
            val (keys, does) = combos.entries.filter { code in it.key && pad.down.containsAll(it.key) }.maxByOrNull { it.key.size } ?: return false
            keys.forEach { k ->
                // A hotkey that was one of them: as if let go.
                if (pad.keysHeld.remove(k)) keyMasks[k]?.takeIf { it >= 1 shl 16 && player == 0 }?.let { hotkey(Integer.numberOfTrailingZeros(it), false) }
            }
            pad.spent.addAll(keys)
            pad.combos.keys.removeAll { keys.containsAll(it) }   // a longer one takes over
            when (does) {
                is app.deckard.data.BackTarget.Buttons -> pad.combos[keys] = does.mask
                is app.deckard.data.BackTarget.Direct -> if (player == 0) {
                    pad.keyMask = heldMask(pad) or comboMask(pad)
                    Native.setButtons(player, pad.keyMask or pad.stickMask)
                    if (does.shortcut == Shortcut.Rewind) { pad.rewinding = keys; hotkey(BIT_REWIND, true) }
                    else shortcut(does.shortcut, code)
                    return true
                }
                null -> {}
            }
        }
        pad.keyMask = heldMask(pad) or comboMask(pad)
        Native.setButtons(player, pad.keyMask or pad.stickMask)
        return true
    }

    /** A new custom shortcut's buttons: every one held when the first is let go. True when it took [event]. */
    private fun captureCustomKey(event: KeyEvent, code: Int): Boolean {
        val button = KeyEvent.isGamepadButton(event.keyCode) || app.deckard.data.BackButtons.code(event) != null
        if (!button) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            // A, which asked for it, reported a second time.
            if (event.repeatCount == 0 && event.eventTime - captureAsked > 150 && code !in customHeld && customHeld.size < 4) customHeld = customHeld + code
            return true
        }
        if (event.action != KeyEvent.ACTION_UP || code !in customHeld) return true
        val keys = customHeld.sorted()
        customSwallow.addAll(customHeld - code)
        stopWaiting()
        customKeys = keys
        return true
    }

    private fun menuButton(e: KeyEvent) {
        val player = if (e.deviceId == pads[1].device) 1 else 0
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                // The second report some handhelds send for one press comes right after: skip it.
                if (e.repeatCount > 0 || menuHeld || e.eventTime - menuUpAt < 150) return
                menuHeld = true
                menuPlayer = player
                comboUsed = false
                if (pads[player].rewinding != null) hotkey(BIT_REWIND, false)
                pads[player].releaseKeys()
                Native.setButtons(player, pads[player].stickMask)
                if (!twoButtons && raw.holdForMenu && loadError == null && !editingScreens && !waitingForButton) {
                    handler.postDelayed(menuHold, app.deckard.data.MenuButtons.HOLD_MS)
                }
            }
            KeyEvent.ACTION_UP -> {
                if (menuHeld && player != menuPlayer) return
                handler.removeCallbacks(menuHold)
                if (!menuHeld) return
                menuHeld = false
                menuUpAt = e.eventTime
                if (comboUsed) return
                when {
                    loadError != null -> quit()
                    waitingForButton -> stopWaiting()
                    editingScreens -> finishEditingScreens()
                    // The Steam button is the left side menu's; the quick settings have one of their own beside it.
                    app.deckard.data.SteamControllers.isOne(e.deviceId) -> homeButton()
                    panelOpen -> closePanel()
                    menuOpen -> closeMenu()
                    else -> openMenu()
                }
            }
        }
    }

    /** A menu-button shortcut, pressed with [key]. */
    private fun shortcut(s: Shortcut, key: Int) {
        when (s) {
            Shortcut.SaveState -> saveState()
            Shortcut.LoadState -> loadState()
            Shortcut.FastForward -> if (!playingTogether && settings.fastForward) {
                fastForwardOn = !fastForwardOn
                Native.setFastForward(if (fastForwardOn) settings.fastForwardSpeed else 1)
                speedNote = if (fastForwardOn) tr("Fast-forward {0}×", settings.fastForwardSpeed) else null
            }
            Shortcut.Rewind -> {
                hotkey(BIT_REWIND, true)
                rewindShortcutKey = key
            }
            Shortcut.ScreenFilter -> {
                cycleFilter()
                show(Popup(null, tr("Shader"), filter.label, filter.about, short = true))
            }
            Shortcut.QuickSettings -> openPanel()
            Shortcut.SwapScreens -> swapScreens()
            Shortcut.NextLayout -> nextCustomLayout()
            Shortcut.Reset -> if (playingTogether) notTogether(tr("Reset")) else {
                Native.reset()
                show(Popup(null, tr("Reset"), title, null, short = true))
            }
            Shortcut.Quit -> quit()
            Shortcut.Screenshot -> screenshot()
            Shortcut.Performance -> changePerf { it.copy(perfOverlay = !it.perfOverlay) }
        }
    }

    private var takingShot = false

    /** The panel's Screenshot button: of the game, once the panel is out of the way. */
    internal fun screenshotFromPanel() {
        closePanel()
        handler.postDelayed({ screenshot() }, 500)
    }

    private fun screenshot() {
        if (!app.deckard.data.Screenshots.byAndroid) return ownScreenshot()
        if (takingShot) return
        takingShot = true
        // Pictures only, no black frames, until Android has it.
        app.deckard.data.Screenshots.android(this, title, waiting = { Native.steady() }) { ok ->
            takingShot = false
            if (!ok && !isDestroyed) ownScreenshot()
        }
    }

    /** The game's picture, copied by Deckard. */
    private fun ownScreenshot() {
        val view = glView ?: return
        val take = Runnable {
            app.deckard.data.Screenshots.take(this, view, title, io) { ok ->
                show(Popup(null, tr("Screenshot"), if (ok) tr("Saved") else tr("Couldn't save it"), if (ok) tr("See it in Deckard's Screenshots") else null, short = true))
            }
        }
        if (Native.steady()) handler.postDelayed(take, 40) else take.run()   // not one of the black frames
    }

    /** Reads the slots' files: off the main thread, but for the start. */
    private fun readSlots() {
        slots = GameSaves.slots(system, stateBase)
        undoSlot = GameSaves.undoable(system, stateBase)
    }

    /** No save states now, and why, on the screen. */
    private fun statesOff(what: String): Boolean {
        if (playingTogether) notTogether(what)
        else if (raHardcore) show(Popup(null, tr("No save states in hardcore"), tr("RetroAchievements' rules"), null, short = true))
        return playingTogether || raHardcore
    }

    /** The game menu's Save state and Load state: the slots, where the quick settings are. */
    private fun openSlots(save: Boolean) {
        if (playingTogether) { note = tr("No save states while playing together."); return }
        if (raHardcore) return
        savesNote = null
        note = null
        panelControls = false; panelCustom = false; panelCore = false; panelAch = false; panelLights = false; panelSaves = false
        panelSlots = save; cheats.page = null
        if (!panelOpen) openPanel()
    }

    /** Whether cheats don't count now: in hardcore, and playing together (the others' games would come apart). */
    internal val cheatsOff get() = playingTogether || raHardcore
    internal val canCheat get() = !playingTogether && app.deckard.data.Cheats.supported(coreId)
    internal val gameTitle get() = title
    internal fun inBackground(f: () -> Unit) = io.execute(f)

    /** The game menu's Cheats, where the quick settings are. */
    private fun openCheats() {
        if (cheatsOff) return
        note = null
        cheats.note = null
        panelControls = false; panelCustom = false; panelCore = false; panelAch = false; panelLights = false; panelSaves = false; panelSlots = null
        cheats.page = GameCheats.Page.Mine
        if (!panelOpen) openPanel()
    }

    /** The game's cheats as it starts. In hardcore there are none: whether it is comes from the server (see [startAchievements]). */
    private fun startCheats(hardcoreAsked: Boolean) {
        if (!canCheat) return
        cheats.read()
        if (!hardcoreAsked) giveCheats() else if (coreId == BuiltInCores.ppsspp.id) Native.setOption("ppsspp_cheats", "disabled")
    }

    private fun giveCheats() {
        if (!canCheat) return
        cheats.apply()
        if (!cheatsOff && cheats.on > 0) show(Popup(null, tr("Cheats"), tr("{0} on", cheats.on), null, short = true, icon = Icons.Rounded.AutoFixHigh))
    }

    /** Back from the slots, or the cheats, to the game's menu, saying [done] there. */
    private fun closeSlots(done: String? = null) {
        panelSlots = null; cheats.page = null
        if (!menuOpen) { panelOpen = false; menuOpen = true }
        note = done
        menuFirst?.let { runCatching { it.requestFocus() } }
    }

    private var savingState = false

    /** Saves in slot [n], with a picture of the game; [done] says on the main thread how it went. */
    private fun saveIn(n: Int, done: (Boolean) -> Unit) {
        if (savingState) return
        savingState = true
        val sys = system
        val base = stateBase
        val saved = java.util.concurrent.atomic.AtomicBoolean()
        io.execute {
            val ok = GameSaves.saveIn(sys, base, n) { Native.saveState(it) }
            saved.set(ok)
            readSlots()
            runOnUiThread {
                savingState = false
                if (ok) slot = n
                done(ok)
            }
        }
        // After the state on the same thread, so it's in its place by then.
        val view = glView ?: return
        val take = Runnable {
            app.deckard.data.Screenshots.small(view) { shot ->
                if (shot != null) io.execute {
                    if (saved.get()) runCatching {
                        GameSaves.picture(GameSaves.state(sys, base, n)).outputStream().use { shot.compress(android.graphics.Bitmap.CompressFormat.WEBP_LOSSY, 80, it) }
                    }
                }
            }
        }
        if (Native.steady()) handler.postDelayed(take, 40) else take.run()   // not one of the black frames
    }

    /** A slot picked in the menu's slots: saved in, or loaded. */
    internal fun pickSlot(n: Int) {
        if (panelSlots == true) {
            saveIn(n) { ok -> if (ok) closeSlots(tr("Saved in slot {0}.", n)) else savesNote = tr("Couldn't save the state.") }
            return
        }
        val file = slots.find { it.number == n && it.at != null }?.file ?: return
        io.execute {
            val ok = Native.loadState(file.path)
            runOnUiThread {
                if (ok) { slot = n; closePanel() } else savesNote = tr("Couldn't load the state.")
            }
        }
    }

    /** Puts back what the last save replaced. The newer one takes its place there, so doing it again brings it back. */
    internal fun undoSave() {
        val n = undoSlot?.number ?: return
        io.execute {
            val ok = GameSaves.undo(system, stateBase, n)
            readSlots()
            runOnUiThread { savesNote = if (ok) tr("Slot {0} has its other state back.", n) else tr("Couldn't undo it.") }
        }
    }

    /** The Save state shortcut: in the slot last used. */
    private fun saveState() {
        if (statesOff(tr("Save state"))) return
        val n = slot
        saveIn(n) { ok -> show(Popup(null, tr("Save state"), if (ok) tr("Saved in slot {0}", n) else tr("Couldn't save it"), null, short = true)) }
    }

    /** The Load state shortcut: the slot last used. */
    private fun loadState() {
        if (statesOff(tr("Load state"))) return
        val from = slots.find { it.number == slot && it.at != null }
        if (from == null) {
            show(Popup(null, tr("Load state"), tr("No saved state yet"), settings.shortcutKey(Shortcut.SaveState)?.let { tr("Menu button + {0} saves one", keyName(it)) } ?: tr("Save state is in the game's menu"), short = true))
            return
        }
        io.execute {
            val ok = Native.loadState(from.file.path)
            runOnUiThread { show(Popup(null, tr("Load state"), if (ok) tr("Loaded slot {0}", from.number) else tr("Couldn't load it"), null, short = true)) }
        }
    }

    /** The next disc goes in, after the last one the first (a game that comes on several, as an .m3u). */
    private fun nextDisc() {
        val next = (discs.second + 1) % discs.first
        closeMenu()
        io.execute {
            val ok = Native.setDisc(next)
            runOnUiThread { show(Popup(null, tr("Change disc"), if (ok) tr("Disc {0} of {1} is in", next + 1, discs.first) else tr("Couldn't change it"), null, short = true)) }
        }
    }

    /** Fast-forward (held or switched) and rewind (held). Turned off, or not allowed now, their buttons do nothing and say nothing. */
    private fun hotkey(bit: Int, down: Boolean) {
        when (bit) {
            BIT_FAST_FORWARD -> if (!playingTogether && settings.fastForward) {
                val on = if (settings.fastForwardToggle) (if (down) !fastForwardOn else fastForwardOn) else down
                if (on == fastForwardOn) return
                fastForwardOn = on
                Native.setFastForward(if (on) settings.fastForwardSpeed else 1)
                speedNote = if (on) tr("Fast-forward {0}×", settings.fastForwardSpeed) else null
            }
            BIT_REWIND -> when {
                playingTogether -> {}
                !down -> {
                    Native.setRewinding(false)
                    if (speedNote == tr("Rewind")) speedNote = if (fastForwardOn) tr("Fast-forward {0}×", settings.fastForwardSpeed) else null
                }
                !settings.rewind || raHardcore -> {}
                else -> {
                    Native.setRewinding(true)
                    speedNote = tr("Rewind")
                }
            }
        }
    }

    private fun stopSpeed() {
        fastForwardOn = false
        Native.setFastForward(1)
        Native.setRewinding(false)
        speedNote = null
    }

    internal fun cycleFilter(by: Int = 1) {
        val f = ScreenFilter.entries.step(filter, by)
        val sys = system
        change { it.copy(filters = it.filters + (sys to f)) }
    }

    internal fun cycleScaling(by: Int = 1) {
        val sc = Scaling.entries.step(scaling, by)
        val sys = system
        change { it.copy(scalings = it.scalings + (sys to sc)) }
    }

    /** Systems whose games read an analog stick: there the left stick is a stick, not the D-pad. */
    internal val analogStick get() = system in app.deckard.data.ANALOG_SYSTEMS

    /** The hat is the D-pad, and so is the left stick unless it's a stick of its own or turned off for that. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (loadError != null || paused || event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) {
            return super.dispatchGenericMotionEvent(event)
        }
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val player = playerOf(event, maxOf(abs(hatX), abs(hatY)) > 0.5f) { one -> one.stickMask != 0 && event.eventTime - one.stickAt < 150 }
        val pad = pads[player]
        // Two on one player: the one lying still doesn't undo what the other's sticks do.
        if (pad.stickFrom != event.deviceId) {
            if (pad.stickFrom != NO_DEVICE && MOVES.none { abs(event.getAxisValue(it)) > 0.3f }) return true
            pad.stickFrom = event.deviceId
        }
        val analog = analogStick
        if (analog) Native.setLeftStick(player, event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y))
        val hatOnly = analog || !settings.leftStickDpad
        val x = hatX.takeIf { it != 0f || hatOnly } ?: event.getAxisValue(MotionEvent.AXIS_X)
        val y = hatY.takeIf { it != 0f || hatOnly } ?: event.getAxisValue(MotionEvent.AXIS_Y)
        var m = 0
        if (y < -0.5f) m = m or (1 shl 4)
        if (y > 0.5f) m = m or (1 shl 5)
        if (x < -0.5f) m = m or (1 shl 6)
        if (x > 0.5f) m = m or (1 shl 7)
        val rx = event.getAxisValue(MotionEvent.AXIS_Z)
        val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
        val rightDpad = system == "psp" && settings.rightStickDpad
        if (rightDpad) {
            if (ry < -0.5f) m = m or (1 shl 4)
            if (ry > 0.5f) m = m or (1 shl 5)
            if (rx < -0.5f) m = m or (1 shl 6)
            if (rx > 0.5f) m = m or (1 shl 7)
        }
        if (pad.stickMask != m and DPAD_BITS) pad.stickAt = event.eventTime
        pad.stickMask = m and DPAD_BITS
        Native.setButtons(player, pad.keyMask or pad.stickMask)
        if (system == "gc") {
            // Pads name their triggers' axes one way or the other. With the menu button held they're a shortcut's.
            fun axis(a: Int, b: Int) = if (menuHeld && player == menuPlayer) 0f else maxOf(event.getAxisValue(a), event.getAxisValue(b))
            fun travel(a: PlayerAction) = settings.keysFor(a).filter { it !in ownButtons && it !in pads[player].spent }.maxOfOrNull {
                when (it) {
                    KeyEvent.KEYCODE_BUTTON_L2 -> axis(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_BRAKE)
                    KeyEvent.KEYCODE_BUTTON_R2 -> axis(MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_GAS)
                    else -> 0f
                }
            } ?: 0f
            Native.setTriggers(player, travel(PlayerAction.L2), travel(PlayerAction.R2))
        }
        // The right stick: the DS's touch cursor, the N64's C buttons, the GameCube's C stick (cores without one ignore it).
        Native.setRightStick(player, if (rightDpad) 0f else rx, if (rightDpad) 0f else ry)
        return true
    }

    // ---- screen ----

    @Composable
    private fun PlayerScreen() {
        keyFocus.inputMode = androidx.compose.ui.platform.LocalInputModeManager.current
        keyFocus.focus = androidx.compose.ui.platform.LocalFocusManager.current
        Box(
            Modifier.fillMaxSize().background(Color.Black).onSizeChanged {
                val tallBefore = tallView
                viewW = it.width.toFloat()
                viewH = it.height.toFloat()
                // Turned between wide and tall: the Custom layout kept for this shape.
                if (isDs && tallBefore != tallView && !editingScreens) applyDsLayout()
            },
        ) {
            if (loadError == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        GLSurfaceView(ctx).apply {
                            // OpenGL ES 3: a core may draw with it (melonDS's upscaling); keep it while paused.
                            setEGLContextClientVersion(3)
                            preserveEGLContextOnPause = true
                            setRenderer(object : GLSurfaceView.Renderer {
                                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = Native.surfaceCreated()
                                override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = Native.surfaceChanged(width, height)
                                override fun onDrawFrame(gl: GL10?) {
                                    Native.drawFrame(System.nanoTime(), refresh, !running)
                                    rumble.on = settings.rumble
                                    rumble.want(if (running) Native.rumble(0) else 0)
                                    if (secondIn) {
                                        rumble2.on = settings.rumble
                                        rumble2.want(if (running) Native.rumble(1) else 0)
                                    }
                                }
                            })
                            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                            isFocusable = false
                            // Touches on the picture: the DS's touch screen (other cores ignore them).
                            setOnTouchListener { _, e ->
                                when (e.actionMasked) {
                                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> Native.setPointer(e.getX(0), e.getY(0), true)
                                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> Native.setPointer(e.getX(0), e.getY(0), false)
                                }
                                true
                            }
                            glView = this
                        }
                    },
                )
            } else {
                LoadErrorView(loadError!!)
            }
            // Under an open menu or panel only where it can be seen, holding its last numbers.
            val notice = popups.firstOrNull()
            LaunchedEffect(notice) { if (notice?.earned == true) raw.unlockSound.play(this@PlayerActivity) }
            // A notice in its corner takes its place while it shows.
            val covered = notice != null && raw.noticePlace == if (settings.perfRight) app.deckard.data.NoticePlace.TopRight else app.deckard.data.NoticePlace.TopLeft
            val perf = loadError == null && settings.perfOverlay && !covered && !menuOpen && !editingScreens && !(panelOpen && settings.perfRight)
            if (loadError == null) AchievementOverlay(
                pinnedRight = perf && !settings.perfRight,
                popup = notice,
                place = raw.noticePlace,
                onPopupDone = { if (popups.isNotEmpty()) popups.removeAt(0) },
                trackers = trackers.values.toList(),
                pinned = if (menuOpen || panelOpen || editingScreens) emptyList()
                else raPins.mapNotNull { id -> raList.firstOrNull { it.id == id } },
            )
            // Pinned achievements keep their progress up to date.
            if (loadError == null && raGame != null && raPins.isNotEmpty()) LaunchedEffect(raPins) {
                while (true) {
                    readAchievements()
                    delay(1_500)
                }
            }
            if (perf && !settings.perfRight) PerfOverlay(settings.perfLevel, coreName, !panelOpen, Modifier.align(Alignment.TopStart).padding(12.dp))
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (perf && settings.perfRight) PerfOverlay(settings.perfLevel, coreName, true)
            speedNote?.let {
                Text(
                    it, style = Type.label, color = Palette.Text,
                    modifier = Modifier.padding(4.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Palette.over(0.85f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            }
            val covering = menuOpen || panelOpen
            LaunchedEffect(covering) {
                if (!app.deckard.ui.Glass.on) return@LaunchedEffect
                if (covering) lookBehind() else { delay(400); behind = null }
            }
            AnimatedVisibility(menuOpen, enter = fadeIn(app.deckard.ui.Motion.enter()), exit = fadeOut(app.deckard.ui.Motion.exit())) {
                Box(Modifier.fillMaxSize().frosted(behind).background(app.deckard.ui.Glass.dim(0.72f)))
            }
            // With the quick settings coming in on the right, the menu comes in on the left.
            val sides = together
            AnimatedVisibility(
                menuOpen,
                enter = fadeIn(app.deckard.ui.Motion.enter()) +
                    if (sides) slideInHorizontally(app.deckard.ui.Motion.settle()) { -it / 6 } else scaleIn(app.deckard.ui.Motion.enter(), initialScale = 0.98f),
                exit = if (sides) fadeOut(app.deckard.ui.Motion.exit()) + slideOutHorizontally(app.deckard.ui.Motion.exit()) { -it / 6 } else fadeOut(app.deckard.ui.Motion.exit()),
            ) {
                PauseMenu()
            }
            AnimatedVisibility(panelOpen, enter = fadeIn(app.deckard.ui.Motion.enter()) + slideInHorizontally(app.deckard.ui.Motion.settle()) { it / 3 }, exit = fadeOut(app.deckard.ui.Motion.exit()) + slideOutHorizontally(app.deckard.ui.Motion.exit()) { it / 3 }) {
                QuickPanel(this@PlayerActivity)
            }
            if (editingScreens) DsScreenEditor(this@PlayerActivity)
        }
    }

    @Composable
    private fun LoadErrorView(message: String) {
        val back = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(back) }
        Column(
            Modifier.fillMaxSize().background(Palette.Solid).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            if (unpacking) app.deckard.ui.ExpressiveLoading()
            Text(if (unpacking) title else tr("Couldn't start the game"), style = Type.headline, color = Palette.Text, textAlign = TextAlign.Center)
            Text(message, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Center)
            PillButton(tr("Back to Deckard"), { quit() }, requester = back)
        }
    }

    @Composable
    private fun PauseMenu() {
        val first = remember { FocusRequester() }
        val last = remember { FocusRequester() }
        // Kept while it closes, or it would jump to the middle as it goes.
        val beside = remember { together }
        LaunchedEffect(Unit) { if (!beside || startSide == 0) requestFocusWhenReady(first) }
        DisposableEffect(first) {
            menuFirst = first
            onDispose { if (menuFirst === first) menuFirst = null }
        }
        // Beside the quick settings: the room they leave on the left.
        BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelW = if (beside) maxOf(maxWidth / 2, 300.dp) else 0.dp
        val menuW = minOf(maxWidth - panelW, 520.dp) - 48.dp
        Column(Modifier.fillMaxSize().padding(end = panelW)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth()
                        // Beside the quick settings: right goes there (from tiles, at the end of a row).
                        .onPreviewKeyEvent { e ->
                            if (settings.gameMenuTiles || !beside || e.key.nativeKeyCode != KeyEvent.KEYCODE_DPAD_RIGHT) return@onPreviewKeyEvent false
                            if (e.type == KeyEventType.KeyDown) panelFirst?.let { runCatching { it.requestFocus() } }
                            true
                        }
                        .verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(title, style = Type.headline, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    raGame?.let {
                        Text(
                            (if (raHardcore) "Hardcore" else "Casual") +
                                (if (raTotal > 0) tr(" · {0} of {1} achievements", raUnlocked, raTotal) else tr(" · no achievements yet")),
                            style = Type.body, color = Palette.Dim,
                        )
                    }
                    // Always takes its line, so the cards don't move when a note shows.
                    Text(note ?: "", style = Type.label, color = Palette.Accent, maxLines = 1)
                    if (settings.gameMenuTiles) TileMenu(
                        head = MenuTile(tr("Resume"), Icons.Rounded.PlayArrow, { closeMenu() }),
                        tiles = listOfNotNull(
                            MenuTile(
                                tr("Save state"), Icons.Rounded.Save, { openSlots(save = true) },
                                note = if (raHardcore) tr("Off in hardcore") else null, enabled = !raHardcore,
                            ),
                            MenuTile(
                                tr("Load state"), Icons.Rounded.Download, { openSlots(save = false) },
                                note = if (raHardcore) tr("Off in hardcore") else stateSavedAt?.let { ago(it) } ?: tr("None yet"),
                                enabled = stateSavedAt != null && !raHardcore,
                            ),
                            if (canCheat) MenuTile(
                                tr("Cheats"), Icons.Rounded.AutoFixHigh, { openCheats() },
                                note = if (raHardcore) tr("Off in hardcore") else if (cheats.on > 0) tr("{0} on", cheats.on) else null, enabled = !raHardcore,
                            ) else null,
                            if (canLoadSaves) MenuTile(tr("Load a save"), Icons.Rounded.FolderOpen, { openSaves() }) else null,
                            if (raGame != null) MenuTile(
                                tr("Achievements"), Icons.Rounded.EmojiEvents, { openAchievements() },
                                note = if (raTotal > 0) tr("{0} of {1}", raUnlocked, raTotal) else tr("None yet"),
                            ) else null,
                            if (discs.first > 1) MenuTile(tr("Change disc"), Icons.Rounded.Album, { nextDisc() }, note = tr("Disc {0} of {1}", discs.second + 1, discs.first)) else null,
                            if (isDs) MenuTile(tr("Move screens"), Icons.Rounded.OpenWith, { menuOpen = false; editScreens() }) else null,
                            if (secondIn) MenuTile(tr("Swap controllers"), Icons.Rounded.SwapHoriz, { swapAndPlay() }) else null,
                            MenuTile(tr("Emulator"), Icons.Rounded.Tune, { openCoreOptions() }, note = coreName),
                            MenuTile(tr("Reset"), Icons.Rounded.RestartAlt, { if (playingTogether) notTogether(tr("Reset")) else { Native.reset(); closeMenu() } }),
                            MenuTile(tr("Quit"), Icons.AutoMirrored.Rounded.ExitToApp, { quit() }),
                        ),
                        columns = if (menuW < 330.dp) 2 else 3, first = first,
                        onRight = if (beside) { { panelFirst?.let { runCatching { it.requestFocus() } }; Unit } } else null,
                    ) else {
                        OptionCard(
                            tr("Resume"), { closeMenu() }, icon = Icons.Rounded.PlayArrow, showCheck = false, requester = first,
                            modifier = Modifier.wrapFocus(up = last),
                        )
                        OptionCard(
                            tr("Save state"), { openSlots(save = true) },
                            subtitle = when {
                                raHardcore -> tr("Off in hardcore")
                                else -> tr("Saves exactly where you are, in one of {0} slots", GameSaves.SLOTS)
                            },
                            icon = Icons.Rounded.Save, showCheck = false, enabled = !raHardcore,
                        )
                        OptionCard(
                            tr("Load state"), { openSlots(save = false) },
                            subtitle = when {
                                raHardcore -> tr("Off in hardcore")
                                else -> stateSavedAt?.let { tr("The newest is from {0}", ago(it)) } ?: tr("No saved state yet")
                            },
                            icon = Icons.Rounded.Download, showCheck = false, enabled = stateSavedAt != null && !raHardcore,
                        )
                        if (canLoadSaves) OptionCard(
                            tr("Load a save"), { openSaves() }, subtitle = tr("Save states, in-game saves, backups or a file"),
                            icon = Icons.Rounded.FolderOpen, showCheck = false,
                        )
                        if (canCheat) OptionCard(
                            tr("Cheats"), { openCheats() },
                            subtitle = if (raHardcore) tr("Off in hardcore") else if (cheats.on > 0) tr("{0} on", cheats.on) else tr("Find this game's, or type a code"),
                            icon = Icons.Rounded.AutoFixHigh, showCheck = false, enabled = !raHardcore,
                        )
                        if (discs.first > 1) OptionCard(
                            tr("Change disc"), { nextDisc() },
                            subtitle = tr("Disc {0} of {1} is in · A puts in disc {2}", discs.second + 1, discs.first, (discs.second + 1) % discs.first + 1),
                            icon = Icons.Rounded.Album, showCheck = false,
                        )
                        // No Quick settings card: Y (or R1 beside it) opens the right side menu, as the hints say.
                        if (isDs) OptionCard(
                            tr("Move and resize screens"), { menuOpen = false; editScreens() },
                            subtitle = if (dsLayout.isCustom) tr("Where {0} puts the DS's screens", dsLayout.label) else tr("Switches to Custom 1"),
                            icon = Icons.Rounded.OpenWith, showCheck = false,
                        )
                        if (raGame != null) OptionCard(
                            tr("Achievements"), { openAchievements() },
                            subtitle = (if (raTotal > 0) tr("{0} of {1}", raUnlocked, raTotal) else tr("None yet")) +
                                if (raPins.isNotEmpty()) tr(" · {0} pinned over the game", raPins.size) else tr(" · pin one to see it while playing"),
                            icon = Icons.Rounded.EmojiEvents, showCheck = false,
                        )
                        if (secondIn) OptionCard(
                            tr("Swap controllers"), { swapAndPlay() },
                            subtitle = tr("Player 1 becomes player 2, and the other way round"),
                            icon = Icons.Rounded.SwapHoriz, showCheck = false,
                        )
                        OptionCard(
                            tr("Emulator settings"), { openCoreOptions() },
                            subtitle = tr("Screen, speed, controls and {0}'s options", coreName),
                            icon = Icons.Rounded.Tune, showCheck = false,
                        )
                        OptionCard(tr("Reset"), { if (playingTogether) notTogether(tr("Reset")) else { Native.reset(); closeMenu() } }, subtitle = tr("Restarts the game"), icon = Icons.Rounded.RestartAlt, showCheck = false)
                        OptionCard(
                            tr("Quit"), { quit() }, subtitle = tr("The game's own save is kept"),
                            icon = Icons.AutoMirrored.Rounded.ExitToApp, showCheck = false,
                            requester = last, modifier = Modifier.wrapFocus(down = first),
                        )
                    }
                }
            }
            if (beside) HintBar("A" to tr("Select"), "R1" to tr("Quick settings"), "B" to tr("Resume"))
            else HintBar("A" to tr("Select"), "Y" to tr("Quick settings"), "B" to tr("Resume"))
        }
        }
    }

    internal fun ago(millis: Long): String {
        val d = Duration.between(Instant.ofEpochMilli(millis), Instant.now())
        return when {
            d.toMinutes() < 1 -> tr("just now")
            d.toHours() < 1 -> tr("{0}m ago", d.toMinutes())
            d.toDays() < 1 -> tr("{0}h ago", d.toHours())
            else -> tr("{0}d ago", d.toDays())
        }
    }
}
