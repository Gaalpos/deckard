package app.deckard.player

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
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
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
import app.deckard.data.PlayerSettings
import app.deckard.data.Prefs
import app.deckard.data.Scaling
import app.deckard.data.ScreenFilter
import app.deckard.data.Shortcut
import app.deckard.data.isMenuButton
import app.deckard.data.keyName
import app.deckard.data.RaConnect
import app.deckard.data.RaMode
import app.deckard.data.Systems
import app.deckard.ui.AccentColor
import app.deckard.ui.DeckardTheme
import app.deckard.ui.HintBar
import app.deckard.ui.OptionCard
import app.deckard.ui.Palette
import app.deckard.ui.PillButton
import app.deckard.ui.Tag
import app.deckard.ui.Type
import app.deckard.ui.requestFocusWhenReady
import java.io.File
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Deckard's built-in player: one game on one libretro core, in its own
 * process (":player") so every game starts from a clean slate. Select + Start
 * (or Android's back gesture) opens the menu: resume, save or load the
 * state, screen filter, scaling, reset, quit. Buttons follow Settings →
 * Player → Controls; R2 fast-forwards and L2 rewinds unless remapped. The cartridge save is written every 10 seconds when it
 * changed, and on pause and quit.
 *
 * With a RetroAchievements sign-in (Settings), achievements run here too:
 * casual works offline (see RaConnect), hardcore needs a connection and turns
 * off save states.
 */
class PlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_CORE = "app.deckard.player.CORE"
        const val EXTRA_ROM = "app.deckard.player.ROM"
        const val EXTRA_TITLE = "app.deckard.player.TITLE"
        const val EXTRA_SYSTEM = "app.deckard.player.SYSTEM"

        /** The D-pad, which isn't remappable: Android key → RETRO_DEVICE_ID_JOYPAD_* bit. */
        private val dpadBits = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to 4, KeyEvent.KEYCODE_DPAD_DOWN to 5,
            KeyEvent.KEYCODE_DPAD_LEFT to 6, KeyEvent.KEYCODE_DPAD_RIGHT to 7,
        )
        private const val SELECT = 2
        private const val START = 3
        private const val DPAD_BITS = (1 shl 4) or (1 shl 5) or (1 shl 6) or (1 shl 7)
    }

    private val io = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private var title = ""
    private var statePath = ""
    /** Where the game was when it was last closed: written on close, loaded at start. Apart from the save state. */
    private var resumePath = ""
    private var loadError by mutableStateOf<String?>(null)
    private var menuOpen by mutableStateOf(false)
    private var stateSavedAt by mutableStateOf<Long?>(null)
    private var note by mutableStateOf<String?>(null)

    // RetroAchievements
    private var raMode = RaMode.Off
    private var raHardcore by mutableStateOf(false)
    private var raGame by mutableStateOf<String?>(null)
    private var raUnlocked by mutableStateOf(0)
    private var raTotal by mutableStateOf(0)
    private val popups = mutableStateListOf<Popup>()
    private val trackers = mutableStateMapOf<Int, String>()

    /** Read by the GL thread: run the core or hold the picture. */
    @Volatile private var running = false
    private var glView: GLSurfaceView? = null
    private var keyMask = 0
    private var stickMask = 0

    // Controls, speed and screen (Settings → Player, and this menu)
    private var settings = PlayerSettings()
    private var keyBits: Map<Int, Int> = dpadBits
    private var system = "other"
    private var filter by mutableStateOf(ScreenFilter.Sharp)
    private var scaling by mutableStateOf(Scaling.Fit)
    /** Shown at the top while it lasts: fast-forward or rewind. */
    private var speedNote by mutableStateOf<String?>(null)
    private var fastForwardOn = false
    private var lastHotkey = 0
    private var lastHotkeyTime = 0L

    // The menu button: a press opens the menu, held with another button it's a shortcut.
    private var menuHeld = false
    private var comboUsed = false
    private var menuUpAt = 0L
    /** The key holding rewind on through a shortcut, so letting go of it stops rewinding. */
    private var rewindShortcutKey = 0

    private val autosave = object : Runnable {
        override fun run() {
            if (running) io.execute { Native.saveSram() }
            handler.postDelayed(this, 10_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        Prefs(this).accent?.let { n -> AccentColor.entries.firstOrNull { it.name == n }?.let { Palette.accent = it } }

        title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        system = intent.getStringExtra(EXTRA_SYSTEM) ?: "other"
        settings = PlayerSettings.load(this)
        keyBits = dpadBits + settings.keyBits()
        filter = settings.filter(system)
        scaling = settings.scaling(system)
        Native.setScreen(filter.ordinal, scaling.ordinal)
        // mGBA draws a Super Game Boy border around SGB games unless told not to.
        Native.setOption("mgba_sgb_borders", if (settings.sgbBorders) "ON" else "OFF")
        loadError = start()
        Native.setRewindEnabled(loadError == null && settings.rewind)
        if (loadError == null) resume()
        if (loadError == null) startAchievements()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    loadError != null -> quit()
                    menuOpen -> closeMenu()
                    else -> openMenu()
                }
            }
        })
        setContent { DeckardTheme { PlayerScreen() } }
    }

    /** Loads the core and the game; returns what went wrong, or null. */
    private fun start(): String? {
        val core = BuiltInCores.byId(intent.getStringExtra(EXTRA_CORE)) ?: return "Unknown built-in core."
        val rom = intent.getStringExtra(EXTRA_ROM)?.let(::File) ?: return "No game was given."
        if (!rom.isFile) return "The game file isn't there anymore:\n${rom.path}"
        val content = runCatching { unpack(rom) }.getOrElse { return "Couldn't open the .zip: ${it.message}" }
            ?: return "There's no game inside this .zip."
        val saves = BuiltInCores.saveDir(system).apply { mkdirs() }
        val states = BuiltInCores.stateDir(system).apply { mkdirs() }
        val base = rom.nameWithoutExtension
        statePath = File(states, "$base.state").path
        resumePath = File(states, "$base.resume.state").path
        File(statePath).takeIf { it.isFile }?.let { stateSavedAt = it.lastModified() }
        gamePath = content.path
        consoleId = Systems.byId(system)?.raConsole ?: 0
        return Native.load(core.lib, content.path, BuiltInCores.systemDir().path, saves.path, File(saves, "$base.srm").path)
    }

    private var gamePath = ""
    private var consoleId = 0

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
        val file = File(resumePath)
        if (!settings.resume || !file.isFile) return
        val prefs = Prefs(this)
        val hardcore = prefs.raMode == RaMode.Hardcore && prefs.raPlayUser != null && prefs.raToken != null && consoleId != 0
        if (hardcore) return
        if (Native.loadState(resumePath)) {
            show(Popup(null, "Picked up where you left off", title, "Reset in the menu starts over", short = true))
        }
    }

    /** Keeps where the game is now, for [resume] next time; in hardcore there's nothing to keep. */
    private fun keepResumePoint() {
        if (!settings.resume) return
        val path = resumePath
        if (raHardcore) { io.execute { File(path).delete() }; return }
        io.execute { Native.saveState(path) }
    }

    private fun startAchievements() {
        val prefs = Prefs(this)
        val user = prefs.raPlayUser
        val token = prefs.raToken
        raMode = prefs.raMode
        if (raMode == RaMode.Off || user == null || token == null || consoleId == 0) return
        val connect = RaConnect(this).apply { clientClause = Native.raUserAgentClause() }
        RaBridge.connect = connect
        RaBridge.listener = ::onRaEvent
        io.execute {
            val online = connect.online()
            val hardcore = raMode == RaMode.Hardcore && online
            if (online) connect.flush(user, token)
            runOnUiThread {
                raHardcore = hardcore
                if (raMode == RaMode.Hardcore && !online) {
                    show(Popup(null, "Offline", "Playing in casual this time", "Hardcore needs a connection"))
                }
            }
            Native.raStart(user, token, hardcore, consoleId, gamePath)
        }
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
                        of == 0 -> "No achievements for this game yet"
                        got == of -> "Every achievement earned"
                        else -> "$got of $of achievements earned"
                    },
                ))
            }
            RaEvent.LOAD_FAILED -> show(Popup(null, "RetroAchievements", loadFailure(e.description), null))
            RaEvent.LOGIN_FAILED -> show(Popup(null, "RetroAchievements", "Couldn't sign in", e.description))
            RaEvent.UNLOCKED -> {
                // The server's notices come as made-up achievements worth 0 points (e.g. "Warning: Unknown Emulator").
                if (e.extra == "0" && e.title.orEmpty().startsWith("Warning", ignoreCase = true)) {
                    if (raHardcore && e.description.orEmpty().contains("hardcore", ignoreCase = true)) {
                        // RetroAchievements hasn't approved Deckard for hardcore yet: keep playing, as casual.
                        Native.raLeaveHardcore()
                        raHardcore = false
                        show(Popup(null, "Hardcore isn't available yet", "Playing in casual",
                            "RetroAchievements hasn't approved Deckard for hardcore"))
                    } else {
                        show(Popup(null, "RetroAchievements", e.title.orEmpty().removePrefix("Warning: "), e.description))
                    }
                    return
                }
                raUnlocked += 1
                val pts = e.extra?.toIntOrNull()
                show(Popup(e.badge, "Achievement unlocked", e.title.orEmpty(),
                    listOfNotNull(pts?.let { if (it == 1) "1 point" else "$it points" }, e.description).joinToString(" · ")))
            }
            RaEvent.GAME_COMPLETED -> show(Popup(
                e.badge, if (e.extra == "hardcore") "Mastered" else "Completed", e.title ?: title, "Every achievement earned",
            ))
            RaEvent.TRACKER_SHOW, RaEvent.TRACKER_UPDATE -> trackers[e.id] = e.extra.orEmpty()
            RaEvent.TRACKER_HIDE -> trackers.remove(e.id)
            RaEvent.LEADERBOARD_STARTED -> show(Popup(null, "Leaderboard attempt", e.title.orEmpty(), e.description, short = true))
            RaEvent.LEADERBOARD_FAILED -> show(Popup(null, "Leaderboard attempt failed", e.title.orEmpty(), null, short = true))
            RaEvent.LEADERBOARD_SUBMITTED -> show(Popup(null, "Leaderboard score sent", e.title.orEmpty(), e.extra, short = true))
            RaEvent.SERVER_ERROR -> show(Popup(null, "RetroAchievements", e.description ?: "The server refused a request", null))
            RaEvent.DISCONNECTED -> show(Popup(null, "Connection lost", "Unlocks are kept", "They're sent when the connection is back", short = true))
            RaEvent.RECONNECTED -> show(Popup(null, "Back online", "Unlocks sent", null, short = true))
        }
    }

    private fun loadFailure(why: String?): String = when {
        why == null -> "Couldn't load the achievements"
        why.contains("unknown game", ignoreCase = true) || why.contains("not recognized", ignoreCase = true) ->
            "This version of the game has no achievements"
        else -> why
    }

    private fun show(p: Popup) {
        popups.add(p)
    }

    /** A .zip's game, unpacked to the cache (the largest file that isn't a text or image). */
    private fun unpack(rom: File): File? {
        if (rom.extension.lowercase() != "zip") return rom
        ZipFile(rom).use { zip ->
            val skip = setOf("txt", "nfo", "diz", "jpg", "png", "xml", "pdf")
            val entry = zip.entries().asSequence()
                .filter { !it.isDirectory && it.name.substringAfterLast('.').lowercase() !in skip }
                .maxByOrNull { it.size } ?: return null
            val dir = File(cacheDir, "player").apply { deleteRecursively(); mkdirs() }
            val out = File(dir, entry.name.substringAfterLast('/'))
            zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
            return out
        }
    }

    override fun onResume() {
        super.onResume()
        if (loadError != null) return
        glView?.onResume()
        Native.audioStart()
        running = !menuOpen
        handler.postDelayed(autosave, 10_000)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(autosave)
        if (loadError != null) return
        running = false
        Native.audioStop()
        glView?.onPause()
        io.execute { Native.saveSram() }
        keepResumePoint()
    }

    override fun onDestroy() {
        super.onDestroy()
        RaBridge.listener = null
        if (isFinishing) {
            // Saves the cartridge, then ends the player's process for a clean next start.
            io.execute {
                Native.unload()
                Process.killProcess(Process.myPid())
            }
        }
    }

    private fun quit() {
        running = false
        finishAndRemoveTask()
    }

    private fun openMenu() {
        if (loadError != null) return
        menuOpen = true
        running = false
        note = null
        Native.clearButtons()
        stopSpeed()
        io.execute { Native.saveSram() }
    }

    private fun closeMenu() {
        menuOpen = false
        keyMask = 0
        stickMask = 0
        Native.clearButtons()
        running = true
    }

    // ---- controls ----

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isMenuButton(event)) {
            menuButton(event)
            return true
        }
        if (rewindShortcutKey != 0 && event.keyCode == rewindShortcutKey && event.action == KeyEvent.ACTION_UP) {
            rewindShortcutKey = 0
            hotkey(BIT_REWIND, false)
            return true
        }
        if (loadError != null || menuOpen) return super.dispatchKeyEvent(event)
        if (menuHeld) {
            // Menu button held: this button is a shortcut, and the game doesn't see it.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                settings.shortcutFor(event.keyCode)?.let {
                    comboUsed = true
                    shortcut(it, event.keyCode)
                }
            }
            return true
        }
        val bit = keyBits[event.keyCode] ?: return super.dispatchKeyEvent(event)   // volume etc. stay Android's
        if (bit >= 16) {
            val down = event.action == KeyEvent.ACTION_DOWN
            // Some handhelds report the pad twice: a second press within 150 ms is the same one.
            val duplicate = down && event.keyCode == lastHotkey && event.eventTime - lastHotkeyTime < 150
            if (down) { lastHotkey = event.keyCode; lastHotkeyTime = event.eventTime }
            if (event.repeatCount == 0 && !duplicate) hotkey(bit, down)
            return true
        }
        when (event.action) {
            KeyEvent.ACTION_DOWN -> keyMask = keyMask or (1 shl bit)
            KeyEvent.ACTION_UP -> keyMask = keyMask and (1 shl bit).inv()
        }
        // Select + Start together: the menu (the game doesn't see the pair).
        if (keyMask and (1 shl SELECT) != 0 && keyMask and (1 shl START) != 0) {
            openMenu()
            return true
        }
        Native.setButtons(keyMask or stickMask)
        return true
    }

    private fun menuButton(e: KeyEvent) {
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                // The second report some handhelds send for one press comes right after: skip it.
                if (e.repeatCount > 0 || menuHeld || e.eventTime - menuUpAt < 150) return
                menuHeld = true
                comboUsed = false
                keyMask = 0
                Native.setButtons(stickMask)
            }
            KeyEvent.ACTION_UP -> {
                if (!menuHeld) return
                menuHeld = false
                menuUpAt = e.eventTime
                if (comboUsed) return
                when {
                    loadError != null -> quit()
                    menuOpen -> closeMenu()
                    else -> openMenu()
                }
            }
        }
    }

    /** A menu-button shortcut, pressed with [key]. */
    private fun shortcut(s: Shortcut, key: Int) {
        when (s) {
            Shortcut.SaveState -> saveState(fromMenu = false)
            Shortcut.LoadState -> loadState(fromMenu = false)
            Shortcut.FastForward -> if (!settings.fastForward) fastForwardIsOff() else {
                fastForwardOn = !fastForwardOn
                Native.setFastForward(if (fastForwardOn) settings.fastForwardSpeed else 1)
                speedNote = if (fastForwardOn) "Fast-forward ${settings.fastForwardSpeed}×" else null
            }
            Shortcut.Rewind -> {
                hotkey(BIT_REWIND, true)
                rewindShortcutKey = key
            }
            Shortcut.ScreenFilter -> {
                cycleFilter()
                show(Popup(null, "Screen filter", filter.label, filter.about, short = true))
            }
            Shortcut.Reset -> {
                Native.reset()
                show(Popup(null, "Reset", title, null, short = true))
            }
            Shortcut.Quit -> quit()
        }
    }

    private fun saveState(fromMenu: Boolean) {
        if (raHardcore) {
            if (!fromMenu) show(Popup(null, "No save states in hardcore", "RetroAchievements' rules", null, short = true))
            return
        }
        io.execute {
            val ok = Native.saveState(statePath)
            runOnUiThread {
                if (ok) stateSavedAt = System.currentTimeMillis()
                if (fromMenu) note = if (ok) "State saved." else "Couldn't save the state."
                else show(Popup(null, "Save state", if (ok) "Saved" else "Couldn't save it", null, short = true))
            }
        }
    }

    private fun loadState(fromMenu: Boolean) {
        if (raHardcore) {
            if (!fromMenu) show(Popup(null, "No save states in hardcore", "RetroAchievements' rules", null, short = true))
            return
        }
        if (stateSavedAt == null) {
            if (!fromMenu) show(Popup(null, "Load state", "No saved state yet", "Menu button + ${keyName(settings.shortcutKey(Shortcut.SaveState))} saves one", short = true))
            return
        }
        io.execute {
            val ok = Native.loadState(statePath)
            runOnUiThread {
                when {
                    ok && fromMenu -> closeMenu()
                    ok -> show(Popup(null, "Load state", "Loaded", null, short = true))
                    fromMenu -> note = "Couldn't load the state."
                    else -> show(Popup(null, "Load state", "Couldn't load it", null, short = true))
                }
            }
        }
    }

    /** Fast-forward (held or switched) and rewind (held). */
    private fun hotkey(bit: Int, down: Boolean) {
        when (bit) {
            BIT_FAST_FORWARD -> if (!settings.fastForward) { if (down) fastForwardIsOff() } else {
                val on = if (settings.fastForwardToggle) (if (down) !fastForwardOn else fastForwardOn) else down
                if (on == fastForwardOn) return
                fastForwardOn = on
                Native.setFastForward(if (on) settings.fastForwardSpeed else 1)
                speedNote = if (on) "Fast-forward ${settings.fastForwardSpeed}×" else null
            }
            BIT_REWIND -> when {
                !down -> {
                    Native.setRewinding(false)
                    if (speedNote == "Rewind") speedNote = if (fastForwardOn) "Fast-forward ${settings.fastForwardSpeed}×" else null
                }
                !settings.rewind -> show(Popup(null, "Rewind is off", "Settings → Player turns it on", null, short = true))
                raHardcore -> show(Popup(null, "No rewind in hardcore", "RetroAchievements' rules", null, short = true))
                else -> {
                    Native.setRewinding(true)
                    speedNote = "Rewind"
                }
            }
        }
    }

    private fun fastForwardIsOff() =
        show(Popup(null, "Fast-forward is off", "Settings → Player turns it on", null, short = true))

    private fun stopSpeed() {
        fastForwardOn = false
        Native.setFastForward(1)
        Native.setRewinding(false)
        speedNote = null
    }

    private fun cycleFilter() {
        filter = ScreenFilter.entries[(filter.ordinal + 1) % ScreenFilter.entries.size]
        Native.setScreen(filter.ordinal, scaling.ordinal)
        val f = filter
        io.execute { PlayerSettings.update(this) { it.copy(filters = it.filters + (system to f)) } }
    }

    private fun cycleScaling() {
        scaling = Scaling.entries[(scaling.ordinal + 1) % Scaling.entries.size]
        Native.setScreen(filter.ordinal, scaling.ordinal)
        val sc = scaling
        io.execute { PlayerSettings.update(this) { it.copy(scalings = it.scalings + (system to sc)) } }
    }

    /** Hat and left stick work as the D-pad. */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (loadError != null || menuOpen || event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) {
            return super.dispatchGenericMotionEvent(event)
        }
        val x = event.getAxisValue(MotionEvent.AXIS_HAT_X).takeIf { it != 0f } ?: event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_HAT_Y).takeIf { it != 0f } ?: event.getAxisValue(MotionEvent.AXIS_Y)
        var m = 0
        if (y < -0.5f) m = m or (1 shl 4)
        if (y > 0.5f) m = m or (1 shl 5)
        if (x < -0.5f) m = m or (1 shl 6)
        if (x > 0.5f) m = m or (1 shl 7)
        stickMask = m and DPAD_BITS
        Native.setButtons(keyMask or stickMask)
        return true
    }

    // ---- screen ----

    @Composable
    private fun PlayerScreen() {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (loadError == null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val refresh = ctx.display?.refreshRate ?: 60f
                        GLSurfaceView(ctx).apply {
                            setEGLContextClientVersion(2)
                            setRenderer(object : GLSurfaceView.Renderer {
                                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = Native.surfaceCreated()
                                override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = Native.surfaceChanged(width, height)
                                override fun onDrawFrame(gl: GL10?) = Native.drawFrame(System.nanoTime(), refresh, !running)
                            })
                            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                            isFocusable = false
                            glView = this
                        }
                    },
                )
            } else {
                LoadErrorView(loadError!!)
            }
            if (loadError == null) AchievementOverlay(
                popup = popups.firstOrNull(),
                onPopupDone = { if (popups.isNotEmpty()) popups.removeAt(0) },
                trackers = trackers.values.toList(),
            )
            speedNote?.let {
                Text(
                    it, style = Type.label, color = Palette.Text,
                    modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                        .clip(RoundedCornerShape(10.dp)).background(Palette.Surface.copy(alpha = 0.85f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            AnimatedVisibility(menuOpen, enter = fadeIn() + scaleIn(initialScale = 0.96f), exit = fadeOut()) {
                PauseMenu()
            }
        }
    }

    @Composable
    private fun LoadErrorView(message: String) {
        val back = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(back) }
        Column(
            Modifier.fillMaxSize().background(Palette.Bg).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        ) {
            Text("Couldn't start the game", style = Type.headline, color = Palette.Text)
            Text(message, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Center)
            PillButton("Back to Deckard", { quit() }, requester = back)
        }
    }

    @Composable
    private fun PauseMenu() {
        val first = remember { FocusRequester() }
        val last = remember { FocusRequester() }
        LaunchedEffect(Unit) { requestFocusWhenReady(first) }
        Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(title, style = Type.headline, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    raGame?.let {
                        Text(
                            (if (raHardcore) "Hardcore" else "Casual") +
                                (if (raTotal > 0) " · $raUnlocked of $raTotal achievements" else " · no achievements yet"),
                            style = Type.body, color = Palette.Dim,
                        )
                    }
                    // Always takes its line, so the cards don't move when a note shows.
                    Text(note ?: "", style = Type.label, color = Palette.Accent, maxLines = 1)
                    OptionCard(
                        "Resume", { closeMenu() }, icon = Icons.Rounded.PlayArrow, showCheck = false, requester = first,
                        modifier = Modifier.wrapFocus(up = last),
                    )
                    OptionCard(
                        "Save state", { saveState(fromMenu = true) },
                        subtitle = when {
                            raHardcore -> "Off in hardcore"
                            else -> stateSavedAt?.let { "Replaces the one from ${ago(it)}" } ?: "Saves exactly where you are"
                        },
                        icon = Icons.Rounded.Save, showCheck = false, enabled = !raHardcore,
                    )
                    OptionCard(
                        "Load state", { loadState(fromMenu = true) },
                        subtitle = when {
                            raHardcore -> "Off in hardcore"
                            else -> stateSavedAt?.let { "From ${ago(it)}" } ?: "No saved state yet"
                        },
                        icon = Icons.Rounded.Download, showCheck = false, enabled = stateSavedAt != null && !raHardcore,
                    )
                    OptionCard(
                        "Screen filter", { cycleFilter() }, subtitle = filter.about,
                        icon = Icons.Rounded.Tv, showCheck = false, trailing = { Tag(filter.label) },
                    )
                    OptionCard(
                        "Scaling", { cycleScaling() }, subtitle = scaling.about,
                        icon = Icons.Rounded.AspectRatio, showCheck = false, trailing = { Tag(scaling.label) },
                    )
                    OptionCard("Reset", { Native.reset(); closeMenu() }, subtitle = "Restarts the game", icon = Icons.Rounded.RestartAlt, showCheck = false)
                    OptionCard(
                        "Quit", { quit() }, subtitle = "The game's own save is kept",
                        icon = Icons.AutoMirrored.Rounded.ExitToApp, showCheck = false,
                        requester = last, modifier = Modifier.wrapFocus(down = first),
                    )
                }
            }
            HintBar("A" to "Select", "B" to "Resume", "Menu" to "Resume")
        }
    }

    private fun ago(millis: Long): String {
        val d = Duration.between(Instant.ofEpochMilli(millis), Instant.now())
        return when {
            d.toMinutes() < 1 -> "just now"
            d.toHours() < 1 -> "${d.toMinutes()}m ago"
            d.toDays() < 1 -> "${d.toHours()}h ago"
            else -> "${d.toDays()}d ago"
        }
    }
}
