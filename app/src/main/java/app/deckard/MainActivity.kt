package app.deckard

import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.deckard.ui.AchievementScreen
import app.deckard.ui.AppViewModel
import app.deckard.data.Shortcut
import app.deckard.data.isMenuButton
import app.deckard.ui.ControlsScreen
import app.deckard.ui.ScreenOptionsScreen
import app.deckard.ui.UpdateScreen
import app.deckard.ui.MenuOptionsScreen
import app.deckard.ui.PinOptionsScreen
import app.deckard.ui.SearchScreen
import app.deckard.ui.LibraryScreen
import app.deckard.ui.DetailsScreen
import app.deckard.ui.RaCheckScreen
import app.deckard.ui.RaWebSignInScreen
import app.deckard.ui.RaPageWorker
import app.deckard.ui.DeckardTheme
import app.deckard.ui.glassBlur
import app.deckard.ui.launcherCrt
import app.deckard.ui.UiSound
import app.deckard.ui.UiSounds
import app.deckard.ui.EditCollectionScreen
import app.deckard.ui.EmulatorScreen
import app.deckard.ui.PlayTimeScreen
import app.deckard.ui.BackupScreen
import app.deckard.ui.GameMenuScreen
import app.deckard.ui.NewCollectionScreen
import app.deckard.ui.GamesScreen
import app.deckard.ui.HomeScreen
import app.deckard.ui.Motion
import app.deckard.ui.Palette
import app.deckard.ui.RaSignInScreen
import app.deckard.ui.RaPlaySignInScreen
import app.deckard.ui.SyncKeyScreen
import app.deckard.ui.ConflictsScreen
import app.deckard.ui.Screen
import app.deckard.ui.SettingsScreen
import app.deckard.ui.SetupScreen

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    companion object {
        /** The Home button pressed in a game: the side menu, with the game waiting. */
        const val EXTRA_FROM_GAME = "app.deckard.FROM_GAME"
        /** From the player, about to open the side menu: show the game's picture under it (see [holdPicture]). */
        const val ACTION_HOLD_PICTURE = "app.deckard.HOLD_PICTURE"
    }

    /** Wasabi, shown as the Achievements page. */
    private val wasabi: app.deckard.wasabi.ui.AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFormat(android.graphics.PixelFormat.TRANSLUCENT)   // see cover
        androidx.core.content.ContextCompat.registerReceiver(
            this, holdPicture, android.content.IntentFilter(ACTION_HOLD_PICTURE),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        UiSounds.use(this, vm.soundPack, vm.soundVolume / 100f)
        setContent {
            DeckardTheme {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.fillMaxSize().onFocusChanged { keyFocus.anyFocused = it.hasFocus },
                ) { App(vm, wasabi) }
            }
            // Full screen turned on or off in Settings: the status bar follows at once.
            androidx.compose.runtime.LaunchedEffect(vm.fullscreen) { hideNavigationBar() }
            androidx.compose.runtime.LaunchedEffect(vm.player.steamController) { steamAsSet() }
            // A backup was restored: start over, so every setting is read again.
            androidx.compose.runtime.LaunchedEffect(vm.restartRequested) {
                if (vm.restartRequested) {
                    startActivity(
                        android.content.Intent(this@MainActivity, MainActivity::class.java)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    )
                    finish()
                }
            }
        }
        hideNavigationBar()
        // Android had closed Deckard behind a game, and Home was pressed there.
        if (savedInstanceState == null && fromGame(intent)) vm.openMenuOverGame()
    }

    /** Home (the left of two buttons) pressed in a game, rather than Deckard started or Home pressed elsewhere. */
    private fun fromGame(intent: android.content.Intent): Boolean {
        // Read either way: it's forgotten once read. Deckard under the game hears of Home before the player does.
        val left = app.deckard.data.MenuButtons.leftJustNow(this) || covered ||
            !resumed && app.deckard.data.RunningGame.inFront(this)
        return intent.getBooleanExtra(EXTRA_FROM_GAME, false) ||
            left && intent.hasCategory(android.content.Intent.CATEGORY_HOME) && app.deckard.data.MenuButtons.two(vm.player)
    }

    /** Deckard is on the screen: from onResume, not onStart, which comes before the intent that brings it back. */
    private var shown = false
    private var resumed = false

    // ---- under a game ----
    //
    // Android slides from one task to another, and no app can turn that off. It only does it for a task that
    // was hidden, though: so Deckard stays visible under the player (whose theme lets it), drawing nothing.
    // Home then puts it on top at once, with the game still showing through until its side menu has the picture.

    private var covered = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var coverTries = 0

    /** Deckard was paused: once a game is on the screen, nothing more is drawn under it. */
    private val cover = object : Runnable {
        override fun run() {
            if (resumed || covered || isFinishing) return
            if (!app.deckard.data.RunningGame.inFront(this@MainActivity)) {
                if (++coverTries < 30) handler.postDelayed(this, 500)
                return
            }
            vm.dropHeldShot()
            covered = true
            shown = false
            findViewById<android.view.View>(android.R.id.content).alpha = 0f
            windowBackground(android.graphics.Color.TRANSPARENT)
            leftScreen()
        }
    }

    private fun uncover() {
        handler.removeCallbacks(cover)
        if (!covered) return
        covered = false
        findViewById<android.view.View>(android.R.id.content).alpha = 1f
    }

    /** Still under the game: its picture, so the player can go out of sight before Deckard comes up, with nothing changing on the screen. */
    private val holdPicture = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            if (resumed || isFinishing || !vm.holdGameShot()) return
            uncover()
            notePictureShown()
            // The menu didn't open after all: nothing is drawn under the game again.
            coverTries = 0
            handler.postDelayed(cover, 2_000)
        }
    }

    /** Two frames on, the picture has been drawn. */
    private fun notePictureShown() {
        val view = window.decorView
        view.postOnAnimation { view.postOnAnimation { view.postOnAnimation { app.deckard.data.GameShot.noteShown(this) } } }
    }

    override fun onDestroy() {
        unregisterReceiver(holdPicture)
        handler.removeCallbacks(cover)
        super.onDestroy()
    }

    private var shotTries = 0

    /** The menu is open over the game, which is still leaving: its picture as soon as it's there, and the player is told. */
    private val awaitShot = object : Runnable {
        override fun run() {
            if (!vm.menuIsOverGame) return
            if (!vm.readGameShot()) {
                if (++shotTries < 60) handler.postDelayed(this, 5)
                return
            }
            notePictureShown()
        }
    }

    private fun windowBackground(color: Int) = window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(color))

    /** Deckard is out of sight: behind a game, or stopped. Told once for each time. */
    private var told = false
    private fun leftScreen() {
        if (told) return
        told = true
        vm.onHidden()
    }

    // With Deckard as the home app, the Home button comes here: go to home. With two
    // menu buttons, Home is the left one: the left side menu, over a game too (which stays open behind it).
    override fun onNewIntent(intent: android.content.Intent) {
        val wasShown = shown
        super.onNewIntent(intent)
        if (fromGame(intent)) {
            vm.openMenuOverGame()
            uncover()
            shotTries = 0
            handler.post(awaitShot)
            return
        }
        if (!intent.hasCategory(android.content.Intent.CATEGORY_HOME)) return
        // The system's Home button on the gamepad test: it shows there instead.
        if (wasShown && vm.screen == Screen.GamepadTest) { app.deckard.ui.GamepadTest.home(); return }
        val two = app.deckard.data.MenuButtons.two(vm.player)
        when {
            two && wasShown -> vm.onHomeButton()
            else -> vm.goHome()
        }
    }

    private val rotationKeeper by lazy { app.deckard.data.SystemRotation.Keeper(this) }

    /** A 2026 Steam Controller, while Deckard is in front. */
    private val steam by lazy { app.deckard.data.SteamControllers(this, needsBluetooth = ::askBluetooth) }
    private val bluetoothAnswer = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}

    /** Android's question, the first time a Steam Controller is there by Bluetooth; after that it's in Settings. */
    private fun askBluetooth() {
        val asked = java.io.File(filesDir, "asked-bluetooth")
        if (android.os.Build.VERSION.SDK_INT < 31 || vm.screen == Screen.Setup || asked.exists()) return
        runCatching { asked.createNewFile() }
        bluetoothAnswer.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
    }
    private fun steamAsSet() { if (resumed && vm.player.steamController) steam.start() else steam.stop() }

    override fun onPause() {
        super.onPause()
        resumed = false
        steamAsSet()
        rotationKeeper.stop()
        app.deckard.data.StickLights.stop()
        coverTries = 0
        handler.postDelayed(cover, 600)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        told = false
        // The player has been left by now, so its picture is there.
        app.deckard.data.MenuButtons.leftJustNow(this)
        vm.readGameShot()
        uncover()
        windowBackground(android.graphics.Color.BLACK)
        shown = true
        rotationKeeper.start()
        app.deckard.data.ControllerStyle.read(this)
        app.deckard.data.StickLights.start(this)
        app.deckard.data.Controllers.learn(this)
        // A game's own volume left behind: the usual one back.
        if (!app.deckard.data.RunningGame.inFront(this)) app.deckard.data.GameVolume.takeOff(this)
        hideNavigationBar()
        vm.onResume()
        steamAsSet()
        if (vm.screen == Screen.Achievements) wasabi.onResume()
    }

    override fun onStop() {
        super.onStop()
        shown = false
        leftScreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideNavigationBar()
    }

    /**
     * Hides Android's navigation bar (B goes back), and in full screen (the default)
     * the status bar too. A swipe from the edge shows them briefly.
     */
    private fun hideNavigationBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.navigationBars())
            if (vm.fullscreen) hide(WindowInsetsCompat.Type.statusBars()) else show(WindowInsetsCompat.Type.statusBars())
        }
    }

    private var closingKeyboard = false
    /** The menu button is down (quick settings on home): another button with it is a shortcut. */
    private var menuHeld = false
    private var comboUsed = false
    private var lastKey = 0
    private var lastKeyTime = 0L
    private var capturedKey = 0
    private var capturedAt = 0L

    private fun keyboardVisible(): Boolean =
        ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true

    /**
     * Controller buttons that aren't plain navigation are handled here, before
     * any view sees them. A and B keep Android's default handling (select,
     * back). Only the first press counts; the duplicate some handhelds send
     * (the pad shows up as two devices) is dropped.
     */
    /** The Xbox button layout, when it's on (Settings → Controls, or the quick settings). */
    private val buttonSwap = app.deckard.data.ButtonSwap()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The gamepad test takes every key as Android sends it, before the Xbox swap (volume stays the system's).
        if (vm.screen == Screen.GamepadTest && event.keyCode != KeyEvent.KEYCODE_VOLUME_UP && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            app.deckard.ui.GamepadTest.key(event)
            return true
        }
        // After a touch, Compose is in touch mode: buttons bring the focus back (and with it the highlight).
        val pad = event.action == KeyEvent.ACTION_DOWN && event.keyCode in padKeys
        val afterTouch = pad && (keyFocus.takeTouched() || keyFocus.inputMode?.inputMode != InputMode.Keyboard)
        if (pad) keyFocus.inputMode?.let { if (it.inputMode != InputMode.Keyboard) it.requestInputMode(InputMode.Keyboard) }
        // Nothing focused, or a touch before: the D-pad's first press brings the highlight back, on the page's first item.
        if (pad && (afterTouch || !keyFocus.anyFocused)) dpadDirection(event.keyCode)?.let { d -> if (keyFocus.recover(d, afterTouch)) return true }
        val handled = buttonSwap.dispatch(event, vm.player.xboxLayout && !app.deckard.data.ControllerStyle.available, ::handleKey)
        // Nothing had the focus (a menu closed by touch took it along): the D-pad puts it on the screen again.
        if (pad && !handled) dpadDirection(event.keyCode)?.let { d ->
            if (keyFocus.focus?.moveFocus(d) == true) return true
        }
        return handled
    }

    /** What the Compose side hands over for [dispatchKeyEvent]: its input mode and focus. */
    internal val keyFocus = KeyFocus()

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        keyFocus.touch(ev)
        return super.dispatchTouchEvent(ev)
    }

    private val padKeys = setOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_ENTER,
    )

    private fun dpadDirection(code: Int) = when (code) {
        KeyEvent.KEYCODE_DPAD_UP -> androidx.compose.ui.focus.FocusDirection.Up
        KeyEvent.KEYCODE_DPAD_DOWN -> androidx.compose.ui.focus.FocusDirection.Down
        KeyEvent.KEYCODE_DPAD_LEFT -> androidx.compose.ui.focus.FocusDirection.Left
        KeyEvent.KEYCODE_DPAD_RIGHT -> androidx.compose.ui.focus.FocusDirection.Right
        else -> null
    }

    override fun dispatchGenericMotionEvent(event: android.view.MotionEvent): Boolean {
        if (vm.screen == Screen.GamepadTest && app.deckard.ui.GamepadTest.motion(event)) return true
        return super.dispatchGenericMotionEvent(event)
    }

    private fun handleKey(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) uiSoundFor(event)?.let { UiSounds.play(it) }
        // Moving the DS's screens: every button is the editor's; the menu button (like B) is done.
        if (vm.screen is Screen.DsLayoutEdit) {
            if (isMenuButton(event)) {
                if (event.action == KeyEvent.ACTION_UP) vm.back()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        // A shortcut waiting for its button (Settings → Emulation → Controls).
        if (vm.captureShortcut(event)) {
            if (!isMenuButton(event)) { capturedKey = event.keyCode; capturedAt = event.eventTime }
            return true
        }
        // The round menu button sends Android's Back: here it opens the shelf's menu (or Settings), not B.
        // With quick settings on home, it's held with another button for them, so a press
        // on its own counts when it's let go.
        // (With two buttons, "together" is Back's only when Back is the one that opens both.)
        val together = vm.player.homeTogether && (!vm.twoMenuButtons || !vm.player.togetherOnHome)
        // Two buttons under the screen: Home opens the left side menu.
        if (app.deckard.data.MenuButtons.isHomeButton(event)) {
            if (vm.twoMenuButtons && event.action == KeyEvent.ACTION_UP) vm.onHomeButton()
            return true
        }
        // The Steam Controller's three dots: the quick settings (unless a button is being chosen, which it can be).
        if (event.keyCode == app.deckard.data.SteamReport.QUICK && app.deckard.data.SteamControllers.isOne(event.deviceId) &&
            !vm.capturingBack && vm.capturing == null && vm.screen != Screen.Setup
        ) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) vm.onQuickButton()
            return true
        }
        // And its Steam button: the left side menu, however many menu buttons the device has.
        if (isMenuButton(event) && app.deckard.data.SteamControllers.isOne(event.deviceId)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) vm.onHomeButton(both = false)
            return true
        }
        val quickKey = vm.player.takeIf { it.quickOnHome && !together }?.shortcutKey(Shortcut.QuickSettings)
        if (isMenuButton(event)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val duplicate = event.keyCode == lastKey && event.eventTime - lastKeyTime < 150
                lastKey = event.keyCode
                lastKeyTime = event.eventTime
                if (!duplicate) when {
                    together -> vm.onMenuButton()
                    vm.homePanel -> vm.homePanel = false
                    quickKey == null -> vm.onMenuButton()
                    else -> { menuHeld = true; comboUsed = false }
                }
            }
            if (event.action == KeyEvent.ACTION_UP && menuHeld) {
                menuHeld = false
                if (!comboUsed) vm.onMenuButton()
            }
            return true
        }
        if (menuHeld && quickKey != null && event.keyCode == quickKey) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && !comboUsed) {
                comboUsed = true
                vm.homeMenu = false
                vm.homePanel = vm.screen != Screen.Setup
            }
            return true
        }
        // The side menu on its own takes A, B and the D-pad; the screen under it gets nothing.
        if (vm.homeMenu && !vm.homePanel) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> true
                else -> super.dispatchKeyEvent(event)
            }
        }
        // The panel takes the buttons it uses (A, B, the D-pad) and nothing else reaches the screen under it.
        if (vm.homePanel) {
            // Menu and quick settings side by side: L1 and R1 go from one to the other.
            if (vm.homeMenu && (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1 || event.keyCode == KeyEvent.KEYCODE_BUTTON_R1)) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    val target = if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L1) vm.menuFirst else vm.panelFirst
                    target?.let { runCatching { it.requestFocus() } }
                }
                return true
            }
            return when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 -> true
                else -> super.dispatchKeyEvent(event)
            }
        }
        // A real keyboard on Search types (letters, digits, space, Delete); the D-pad and buttons don't.
        if (vm.screen == Screen.Search && event.action == KeyEvent.ACTION_DOWN) {
            val ch = event.unicodeChar.toChar()
            when {
                event.keyCode == KeyEvent.KEYCODE_DEL -> { vm.searchDelete(); return true }
                event.keyCode == KeyEvent.KEYCODE_SPACE -> { vm.searchType(" "); return true }
                ch.isLetterOrDigit() && !KeyEvent.isGamepadButton(event.keyCode) -> { vm.searchType(ch.lowercase()); return true }
            }
        }
        // Settings → Emulation → Controls waiting for a button: the next one pressed is it.
        val code = event.keyCode
        if (vm.capturingBack && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && vm.captureBack(event)) {
            capturedKey = code
            capturedAt = event.eventTime
            return true
        }
        // A fresh press only: A acts as it goes down, so its own repeats (still held) mustn't be taken.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && KeyEvent.isGamepadButton(code) && code !in vm.player.backButtons &&
            !(code == lastKey && event.eventTime - lastKeyTime < 150) && vm.captureKey(code)   // not the second report of the press that asked
        ) {
            capturedKey = code
            capturedAt = event.eventTime
            return true
        }
        if (code == capturedKey) {
            // Its release (and the twin press some handhelds send) mustn't also click the row.
            if (event.action == KeyEvent.ACTION_UP || event.eventTime - capturedAt < 300) return true
            capturedKey = 0
        }
        // B with the on-screen keyboard open just closes the keyboard.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_B) {
            if (event.action == KeyEvent.ACTION_DOWN && keyboardVisible()) {
                if (event.repeatCount == 0) WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.ime())
                closingKeyboard = true
                return true
            }
            if (event.action == KeyEvent.ACTION_UP && closingKeyboard) {
                closingKeyboard = false
                return true
            }
        }
        // The Achievements page is Wasabi: its buttons (tabs, Want to Play, sort, refresh, its settings) come first.
        if (vm.screen == Screen.Achievements && !vm.homeMenu && !vm.homePanel && app.deckard.wasabi.WasabiHost.key(wasabi, event)) return true
        val action: (() -> Unit)? = when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_START -> vm::onStart
            KeyEvent.KEYCODE_BUTTON_SELECT -> vm::onSelect
            KeyEvent.KEYCODE_BUTTON_X -> vm::onX
            KeyEvent.KEYCODE_BUTTON_Y -> vm::onY
            KeyEvent.KEYCODE_BUTTON_L1 -> { { vm.onShoulder(-1) } }
            KeyEvent.KEYCODE_BUTTON_R1 -> { { vm.onShoulder(1) } }
            else -> null
        }
        if (action == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val duplicate = event.keyCode == lastKey && event.eventTime - lastKeyTime < 150
            lastKey = event.keyCode
            lastKeyTime = event.eventTime
            if (!duplicate) action()
        }
        return true
    }

    /** The interface sound for a press: the D-pad and shoulders move, A selects, B goes back, the menu button opens. */
    private fun uiSoundFor(e: KeyEvent): UiSound? = when {
        isMenuButton(e) -> if (e.repeatCount == 0) UiSound.Menu else null
        e.keyCode == KeyEvent.KEYCODE_DPAD_UP || e.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
            e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
            e.keyCode == KeyEvent.KEYCODE_BUTTON_L1 || e.keyCode == KeyEvent.KEYCODE_BUTTON_R1 -> UiSound.Move
        e.repeatCount != 0 -> null
        e.keyCode == KeyEvent.KEYCODE_BUTTON_A || e.keyCode == KeyEvent.KEYCODE_DPAD_CENTER -> UiSound.Select
        e.keyCode == KeyEvent.KEYCODE_BUTTON_B -> UiSound.Back
        else -> null
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun App(vm: AppViewModel, wasabi: app.deckard.wasabi.ui.AppViewModel) {
    // Start in keyboard mode so focus shows at once and the first A press
    // selects, instead of only waking up focus as it would in touch mode.
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(Unit) { inputMode.requestInputMode(InputMode.Keyboard) }
    (LocalContext.current as? MainActivity)?.keyFocus?.let { k ->
        k.inputMode = inputMode
        k.focus = androidx.compose.ui.platform.LocalFocusManager.current
    }
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    // On the first screen, B only exits on a second press within 2 seconds;
    // as the home app there's nothing to exit to, so B does nothing there.
    val activity = LocalContext.current as? android.app.Activity
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = vm.stack.size <= 1) {
        if (activity != null && app.deckard.ui.isHomeApp(activity)) return@BackHandler
        val now = System.currentTimeMillis()
        if (now - lastBack < 2000) {
            activity?.finish()
        } else {
            lastBack = now
            activity?.let { Toast.makeText(it, tr("Press B again to exit"), Toast.LENGTH_SHORT).show() }
        }
    }
    // Last, so it comes first: B closes the quick settings.
    BackHandler(enabled = vm.homePanel) { vm.homePanel = false }
    // With the side menu over a game, the game is what shows behind it: none of Deckard's own screen.
    val overGame = vm.menuIsOverGame || vm.shotHeld
    val screenAlpha = if (overGame) 0f else 1f
    Box(
        Modifier.fillMaxSize().background(if (overGame) androidx.compose.ui.graphics.Color.Transparent else Palette.Solid)
            .systemBarsPadding().launcherCrt(vm.launcherCrt),
    ) {
        // Under the screens, which cover it: it has to be a real, drawn page to pass the site's browser check.
        if (!overGame) RaPageWorker(vm)
        if (!overGame && app.deckard.ui.Glass.on) app.deckard.ui.GlassBackdrop(vm)
        AnimatedContent(
            modifier = Modifier.graphicsLayer { alpha = screenAlpha }.glassBlur(vm.homePanel || vm.homeMenu),
            targetState = vm.screen,
            transitionSpec = { (fadeIn(Motion.enter()) + scaleIn(Motion.enter(), initialScale = 0.98f)) togetherWith fadeOut(Motion.exit()) },
            label = tr("screen"),
        ) { s ->
            when (s) {
                Screen.Setup -> SetupScreen(vm)
                Screen.Home -> HomeScreen(vm)
                is Screen.Games -> GamesScreen(vm, s)
                Screen.Settings -> SettingsScreen(vm)
                is Screen.SettingsSection -> SettingsScreen(vm, s.id)
                Screen.Library -> LibraryScreen(vm)
                Screen.RaSignIn -> RaSignInScreen(vm)
                Screen.RaPlaySignIn -> RaPlaySignInScreen(vm)
                Screen.SyncKey -> SyncKeyScreen(vm)
                Screen.Controls -> ControlsScreen(vm)
                is Screen.GameSaves -> app.deckard.ui.GameSavesScreen(vm, s)
                is Screen.CoreControls -> ControlsScreen(vm, s.core)
                Screen.BackButtons -> app.deckard.ui.BackButtonsScreen(vm)
                is Screen.BackButtonPick -> app.deckard.ui.BackButtonPickScreen(vm, s.code)
                Screen.GamepadTest -> app.deckard.ui.GamepadTestScreen(vm)
                Screen.RetroShelfLink -> app.deckard.ui.RetroShelfScreen(vm)
                Screen.ScreenOptions -> ScreenOptionsScreen(vm)
                Screen.GameProfiles -> app.deckard.ui.GameProfilesScreen(vm)
                Screen.BiosFiles -> app.deckard.ui.BiosScreen(vm)
                Screen.Crashes -> app.deckard.ui.CrashesScreen(vm)
                is Screen.CrashReport -> app.deckard.ui.CrashReportScreen(vm, s.name)
                Screen.Update -> UpdateScreen(vm)
                Screen.MenuOptions -> MenuOptionsScreen(vm)
                Screen.PanelOptions -> app.deckard.ui.PanelOptionsScreen(vm)
                Screen.GameMenuOptions -> app.deckard.ui.GameMenuOptionsScreen(vm)
                Screen.StickLights -> app.deckard.ui.StickLightsScreen()
                Screen.PinOptions -> PinOptionsScreen(vm)
                Screen.Search -> SearchScreen(vm)
                is Screen.Conflicts -> ConflictsScreen(vm, s)
                is Screen.Emulator -> EmulatorScreen(vm, s)
                is Screen.CoreOptions -> app.deckard.ui.CoreOptionsScreen(vm, s)
                Screen.ScrapeCovers -> app.deckard.ui.ScrapeCoversScreen(vm)
                is Screen.DsLayoutEdit -> app.deckard.ui.DsLayoutEditScreen(vm, s.slot)
                Screen.Achievements -> {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        wasabi.onWebSignedIn = { vm.followWasabiWebSignIn(it) }
                        app.deckard.wasabi.WasabiHost.findLocal = { id, title, console -> vm.localForRa(id, title, console)?.path }
                        app.deckard.wasabi.WasabiHost.play = { path -> vm.gameAt(path)?.let(vm::play) }
                        wasabi.followWebSignIn(vm.webSignedIn)
                        app.deckard.wasabi.OfflineGames.load = { done -> vm.loadOfflineGames(done) }
                        app.deckard.wasabi.OfflineGames.prepare = { vm.cacheForOffline(now = true) }
                        app.deckard.wasabi.OfflineGames.openDetails = { path -> vm.gameAt(path)?.let(vm::openDetails) }
                        wasabi.start(vm.raUser, vm.raKey)
                        vm.achievementsUser?.let { vm.achievementsUser = null; if (vm.raUser != null) wasabi.openUser(it) }
                        wasabi.showOfflineIfAsked()
                    }
                    app.deckard.wasabi.WasabiApp(wasabi, Palette.Accent, backEnabled = !vm.homeMenu && !vm.homePanel, onExit = { vm.back() })
                }
                Screen.PlayTime -> PlayTimeScreen(vm)
                is Screen.GameSessions -> app.deckard.ui.GameSessionsScreen(vm, s.path)
                Screen.Profile -> app.deckard.ui.ProfileScreen(vm)
                Screen.ProfileEdit -> app.deckard.ui.ProfileEditScreen(vm)
                is Screen.ProfileText -> app.deckard.ui.ProfileTextScreen(vm, s.shelf)
                is Screen.ProfileGames -> app.deckard.ui.ProfileGamesScreen(vm, s.shelf)
                Screen.Screenshots -> app.deckard.ui.ScreenshotsScreen(vm)
                Screen.ScreenshotView -> app.deckard.ui.ScreenshotViewScreen(vm)
                Screen.Clubs -> app.deckard.ui.ClubsScreen(vm)
                Screen.Apps -> app.deckard.ui.AppsScreen(vm)
                Screen.Backups -> BackupScreen(vm)
                is Screen.GameMenu -> GameMenuScreen(vm, s)
                is Screen.Together -> app.deckard.ui.TogetherScreen(vm, s)
                is Screen.CoverSearch -> app.deckard.ui.CoverSearchScreen(vm, s)
                is Screen.NewCollection -> NewCollectionScreen(vm, s)
                is Screen.EditCollection -> EditCollectionScreen(vm, s)
                is Screen.Details -> DetailsScreen(vm, s)
                is Screen.AchievementPage -> AchievementScreen(vm, s)
                is Screen.RaCheck -> RaCheckScreen(vm, s)
                Screen.RaWebSignIn -> RaWebSignInScreen(vm)
            }
        }
        // Opened from a game: the menu is over the game's picture, as it was left, not over Deckard's screen.
        vm.gameBehindMenu?.let {
            androidx.compose.foundation.Image(
                it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black),
            )
        }
        // The side menu, over whichever screen is showing.
        if (vm.screen != Screen.Setup) app.deckard.ui.ShelfMenu(vm)
        androidx.compose.animation.AnimatedVisibility(
            visible = vm.homePanel,
            enter = androidx.compose.animation.slideInHorizontally(Motion.settle()) { it / 3 } + fadeIn(Motion.enter()),
            exit = androidx.compose.animation.slideOutHorizontally(Motion.exit()) { it / 3 } + fadeOut(Motion.exit()),
        ) { app.deckard.ui.HomeQuickPanel(vm) }
    }
}

/** The Compose side's input mode and focus, for the activity's key handling. */
class KeyFocus {
    var inputMode: androidx.compose.ui.input.InputModeManager? = null
    var focus: androidx.compose.ui.focus.FocusManager? = null
    /** Whether anything on screen has the focus (set by the root's onFocusChanged). */
    var anyFocused = false
    /** A touch since the last button press (Compose's input mode doesn't always say). */
    var touched = false

    /** For dispatchTouchEvent. */
    fun touch(e: android.view.MotionEvent) { if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) touched = true }

    /** For a pad key: whether a touch came before it (and from now on, none has). */
    fun takeTouched(): Boolean = touched.also { touched = false }

    /**
     * A D-pad press [d] with nothing focused (a page opened by touch couldn't take it):
     * the focus goes back to the page's first item, or failing that the first in [d]'s way.
     */
    fun recover(d: androidx.compose.ui.focus.FocusDirection, afterTouch: Boolean): Boolean {
        // After a touch, whatever had the focus (the game's view, a card off screen) isn't where the eye is.
        if (anyFocused && !afterTouch) return false
        if (runCatching { last?.requestFocus() }.isSuccess && anyFocused) return true
        return focus?.moveFocus(d) == true || focus?.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) == true
    }

    companion object {
        /** The last page's first item, as requestFocusWhenReady asked for it. */
        var last: androidx.compose.ui.focus.FocusRequester? = null
    }
}
