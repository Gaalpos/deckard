package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.deckard.data.MenuButtons
import app.deckard.data.Shortcut
import app.deckard.data.keyName
import app.deckard.tr

/*
 * Settings → Left panel, Right panel and Game menu: how each looks and opens.
 * An option about two of them (opening together) is on both pages.
 */

/** Left panel: everything but its items. */
@Composable
internal fun LeftPanelCards(vm: AppViewModel, first: FocusRequester, firstModifier: Modifier) {
    val p = vm.player
    LookCard(tr("Look"), tr("Its buttons on home and over a game"), p.menuTiles, tilesDefault = false, first, firstModifier) { on -> vm.playerDefault { it.copy(menuTiles = on) } }
    Section(tr("How it opens"))
    MenuButtonsCard(vm)
    HomeTogetherCards(vm, other = tr("right panel"))
    if (!vm.twoMenuButtons) OptionCard(
        title = tr("In games: hold the menu button"),
        subtitle = if (p.holdForMenu) tr("Opens the left panel over the game, which waits · a press still opens the game menu")
        else tr("Off: holding it is only for its shortcuts"),
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleHoldForMenu() },
        onDefault = { vm.playerDefault { it.copy(holdForMenu = true) } },
        trailing = { if (p.holdForMenu) Tag(tr("On"), default = true) else Tag(tr("Off"), Palette.Dim) },
    )
}

/** Right panel (the quick settings): everything but its rows. */
@Composable
internal fun RightPanelCards(vm: AppViewModel, first: FocusRequester, firstModifier: Modifier) {
    val p = vm.player
    val quickKey = p.shortcutKey(Shortcut.QuickSettings)
    val waiting = vm.capturingShortcut == Shortcut.QuickSettings
    LookCard(tr("Look on home"), tr("The quick settings on Deckard's screens"), p.homeTiles, tilesDefault = true, first, firstModifier) { on -> vm.playerDefault { it.copy(homeTiles = on) } }
    LookCard(tr("Look in games"), tr("The quick settings over a game"), p.panelTiles, tilesDefault = true) { on -> vm.playerDefault { it.copy(panelTiles = on) } }
    Section(tr("How it opens"))
    MenuButtonsCard(vm)
    HomeTogetherCards(vm, other = tr("left panel"))
    GameTogetherCard(vm, other = tr("game menu"))
    OptionCard(
        title = tr("Shortcut"),
        subtitle = when {
            waiting -> tr("Press the button to hold with the menu button…")
            quickKey == null -> tr("Off · A to give it a button")
            else -> tr("Hold the menu button and press {0} · A to change it", keyName(quickKey))
        },
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.startShortcutCapture(Shortcut.QuickSettings) },
        onDefault = { vm.playerDefault { it.defaultShortcut(Shortcut.QuickSettings) } },
        trailing = {
            if (waiting) Tag("…") else if (quickKey == null) Tag(tr("Off"), Palette.Dim)
            else Tag(tr("Menu + {0}", keyName(quickKey)), default = quickKey == Shortcut.QuickSettings.defaultKey)
        },
    )
    if (!p.homeTogether && !vm.twoMenuButtons) OptionCard(
        title = tr("Shortcut on home"),
        subtitle = when {
            quickKey == null -> tr("Give the shortcut a button first")
            p.quickOnHome -> tr("It opens the right panel on Deckard's screens too")
            else -> tr("Off: the shortcut is only for games")
        },
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleQuickOnHome() },
        onDefault = { vm.playerDefault { it.copy(quickOnHome = false) } },
        trailing = { if (p.quickOnHome) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
    )
}

/** Settings → Game menu: Resume, Save state, Emulator settings… */
@Composable
fun GameMenuOptionsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val p = vm.player
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Game menu"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("The menu in a game: Resume, Save state, Load state, Emulator settings, Reset, Quit…"),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LookCard(tr("Look"), tr("Its buttons"), p.gameMenuTiles, tilesDefault = false, first) { on -> vm.playerDefault { it.copy(gameMenuTiles = on) } }
                Section(tr("How it opens"))
                MenuButtonsCard(vm)
                GameTogetherCard(vm, other = tr("right panel"))
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
    }
}

@Composable
private fun LookCard(
    title: String, about: String, tiles: Boolean, tilesDefault: Boolean,
    requester: FocusRequester? = null, modifier: Modifier = Modifier, set: (Boolean) -> Unit,
) = OptionCard(
    title = title,
    subtitle = tr("{0}, as ", about) + if (tiles) tr("square tiles") else tr("a list"),
    icon = Icons.Rounded.GridView, showCheck = false,
    requester = requester, modifier = modifier,
    onClick = { set(!tiles) },
    onDefault = { set(tilesDefault) },
    trailing = { Tag(if (tiles) tr("Tiles") else tr("List"), default = tiles == tilesDefault) },
)

/** On Deckard's screens, one press for both panels; with two buttons, also which of them. */
@Composable
private fun HomeTogetherCards(vm: AppViewModel, other: String) {
    val p = vm.player
    OptionCard(
        title = tr("On home, with the {0}", other),
        subtitle = when {
            p.homeTogether -> tr("One press opens both, side by side · L1 R1 or the D-pad switch")
            vm.twoMenuButtons -> tr("Each panel has its own button")
            else -> tr("The menu button opens only the left panel")
        },
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleHomeTogether() },
        onDefault = { vm.playerDefault { it.copy(homeTogether = false) } },
        trailing = { Tag(if (p.homeTogether) tr("Together") else tr("Separate"), default = !p.homeTogether) },
    )
    // Two buttons, both panels on one: which one (the other keeps its own side).
    if (vm.twoMenuButtons && p.homeTogether) OptionCard(
        title = tr("Button for both"),
        subtitle = if (p.togetherOnHome) tr("Home (left) opens both · Back (right) still opens the right panel alone")
        else tr("Back (right) opens both · Home (left) still opens the left panel alone"),
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleTogetherOnHome() },
        onDefault = { vm.playerDefault { it.copy(togetherOnHome = false) } },
        trailing = { Tag(if (p.togetherOnHome) tr("Home") else tr("Back"), default = !p.togetherOnHome) },
    )
}

/** In games with one menu button: the game menu and the right panel on one press. With two they always are. */
@Composable
private fun GameTogetherCard(vm: AppViewModel, other: String) {
    val p = vm.player
    if (vm.twoMenuButtons) return
    OptionCard(
        title = tr("In games, with the {0}", other),
        subtitle = if (p.menuTogether) tr("The menu button opens both, side by side · L1 R1 or the D-pad switch")
        else tr("The menu button opens only the game menu; the right panel has its shortcut"),
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleMenuTogether() },
        onDefault = { vm.playerDefault { it.copy(menuTogether = true) } },
        trailing = { Tag(if (p.menuTogether) tr("Together") else tr("Separate"), default = p.menuTogether) },
    )
}

/**
 * One or two buttons under the screen. Two (the Retroid Pocket 6's Home on the
 * left, Back on the right): each opens the panel on its side. Found from the
 * controller unless set here. All three pages have it: it's the same setting.
 */
@Composable
private fun MenuButtonsCard(vm: AppViewModel) {
    val set = vm.player.twoMenuButtons
    val found = MenuButtons.detected()
    OptionCard(
        title = tr("Menu buttons"),
        subtitle = (if (vm.twoMenuButtons) tr("Two: Home (left) opens the left panel, Back (right) the right panel, with the game menu in a game")
        else tr("One: the menu button opens the left panel, or the game menu in a game")) +
            if (set == null) tr(" · found on this device") else tr(" · found: ") + if (found) tr("two") else tr("one"),
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.cycleMenuButtons() },
        onDefault = { vm.playerDefault { it.copy(twoMenuButtons = null) } },
        trailing = {
            when (set) {
                null -> Tag(if (found) tr("Two") else tr("One"), default = true)
                true -> Tag(tr("Two"))
                false -> Tag(tr("One"))
            }
        },
    )
}
