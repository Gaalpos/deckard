package app.deckard.wasabi

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr
import app.deckard.wasabi.ui.AchievementScreen
import app.deckard.wasabi.ui.AppViewModel
import app.deckard.wasabi.ui.AwardsScreen
import app.deckard.wasabi.ui.CommunityScreen
import app.deckard.wasabi.ui.ConsoleScreen
import app.deckard.wasabi.ui.Controls
import app.deckard.wasabi.ui.GameListScreen
import app.deckard.wasabi.ui.GameScreen
import app.deckard.wasabi.ui.HomeScreen
import app.deckard.wasabi.ui.ImageViewer
import app.deckard.wasabi.ui.OfflineBanner
import app.deckard.wasabi.ui.Palette
import app.deckard.wasabi.ui.RaPageWorker
import app.deckard.wasabi.ui.RaWebWorker
import app.deckard.wasabi.ui.Screen
import app.deckard.wasabi.ui.SignOutDialog
import app.deckard.wasabi.ui.StatsScreen
import app.deckard.wasabi.ui.UserScreen
import app.deckard.wasabi.ui.WasabiTheme
import app.deckard.wasabi.ui.WebSignInScreen

/**
 * Wasabi (the RetroAchievements companion app) as Deckard's Achievements
 * page: every tab, game page, profile and list, with Deckard's account and
 * accent color. B on Wasabi's first screen goes back to Deckard.
 */
object WasabiHost {
    /** Deckard's library: the ROM path for a RetroAchievements game (id, title, console id), if it's there. */
    var findLocal: ((Int, String, Int) -> String?)? = null
    /** Starts the ROM at this path in Deckard. */
    var play: ((String) -> Unit)? = null

    // Last handled button press, to drop the duplicate some handhelds send
    // when the built-in controller shows up as two input devices.
    private var lastKey = 0
    private var lastKeyTime = 0L

    /**
     * Wasabi's controller buttons, before any view sees them: L1/R1 tabs,
     * X Want to Play, Y the screen's option, Start Wasabi's settings and the
     * refresh button. Only the first press counts; the release is swallowed
     * too. A, B and the D-pad keep their usual handling. True: handled.
     */
    fun key(vm: AppViewModel, event: KeyEvent): Boolean {
        if (vm.screen == Screen.Login) return false
        val action: (() -> Unit)? = when (event.keyCode) {
            Controls.refresh.keyCode -> vm::refresh
            KeyEvent.KEYCODE_BUTTON_L1 -> { { vm.cycleTab(-1) } }
            KeyEvent.KEYCODE_BUTTON_R1 -> { { vm.cycleTab(1) } }
            KeyEvent.KEYCODE_BUTTON_X -> vm::wantToPlayShortcut
            KeyEvent.KEYCODE_BUTTON_Y -> vm::option
            KeyEvent.KEYCODE_BUTTON_START -> vm::openSettings
            else -> null
        }
        if (action == null) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val duplicate = event.keyCode == lastKey && event.eventTime - lastKeyTime < 150
            lastKey = event.keyCode
            lastKeyTime = event.eventTime
            if (!duplicate) action()
        }
        return true
    }
}

/**
 * Wasabi's screens, in Deckard's accent color. [onExit]: B on the first screen.
 * [backEnabled] false while Deckard's side menu or quick settings are open, so B closes those.
 */
@Composable
fun WasabiApp(vm: AppViewModel, accent: Color, backEnabled: Boolean, onExit: () -> Unit) {
    Palette.accentColor = accent
    BackHandler(enabled = backEnabled && vm.stack.size > 1) { vm.back() }
    BackHandler(enabled = backEnabled && vm.stack.size <= 1) { onExit() }
    WasabiTheme {
        Box(Modifier.fillMaxSize().background(Palette.Bg)) {
            Column(Modifier.fillMaxSize()) {
                OfflineBanner()
                Box(Modifier.weight(1f)) {
                    when (val s = vm.screen) {
                        Screen.Login -> SignInFirst()
                        Screen.Home -> HomeScreen(vm)
                        is Screen.Game -> GameScreen(vm, s)
                        is Screen.User -> UserScreen(vm, s)
                        is Screen.ConsoleGames -> ConsoleScreen(vm, s)
                        Screen.WebSignIn -> WebSignInScreen(vm)
                        is Screen.Images -> ImageViewer(vm, s)
                        is Screen.GameList -> GameListScreen(vm, s)
                        Screen.Awards -> AwardsScreen(vm)
                        Screen.Stats -> StatsScreen(vm)
                        is Screen.AchievementDetail -> AchievementScreen(vm, s)
                        is Screen.Community -> CommunityScreen(vm, s)
                    }
                }
            }
            // Hidden browsers for Want to Play changes and the game pages' extras.
            RaWebWorker(vm)
            RaPageWorker(vm)
            SignOutDialog(vm)
        }
    }
}

/** Shown when no RetroAchievements account is signed in in Deckard. */
@Composable
private fun SignInFirst() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(tr("Sign in to RetroAchievements"), color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            tr("Settings → RetroAchievements, with your username and Web API key. Then your games, unlocks, friends and awards show here."),
            color = Palette.Dim, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
    }
}
