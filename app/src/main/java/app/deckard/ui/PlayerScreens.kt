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
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.deckard.data.PlayerAction
import app.deckard.data.keyName
import app.deckard.data.Shortcut
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.rounded.RadioButtonChecked
import kotlinx.coroutines.delay

/** Settings → Emulation: fast-forward, rewind, controls, and where the screen options are. */
@Composable
fun PlayerSection(
    vm: AppViewModel,
    controlsRequester: FocusRequester? = null,
    firstRequester: FocusRequester? = null,
    screenRequester: FocusRequester? = null,
    openScreen: () -> Unit = { vm.open(Screen.ScreenOptions) },
    openControls: () -> Unit = { vm.open(Screen.Controls) },
    gamepadTestRequester: FocusRequester? = null,
    openGamepadTest: () -> Unit = { vm.open(Screen.GamepadTest) },
) {
    val p = vm.player
    val ffKey = p.key(PlayerAction.FastForward)
    val rwKey = p.key(PlayerAction.Rewind)
    Section("Playing")
    OptionCard(
        title = "Resume where you left off",
        requester = firstRequester,
        subtitle = if (p.resume) "Closing a game keeps its place · not in hardcore" else "Off: games start from the beginning",
        icon = Icons.Rounded.History, showCheck = false,
        onClick = { vm.toggleResume() },
        onDefault = { vm.playerDefault { it.copy(resume = true) } },
        trailing = { if (p.resume) Tag("On", default = true) else Tag("Off", Palette.Dim) },
    )
    OptionCard(
        title = "Fast-forward",
        subtitle = when {
            !p.fastForward -> "Off: its button and shortcut do nothing · A turns it on"
            ffKey == null -> "No button set · choose one in Controls"
            p.fastForwardToggle -> "${keyName(ffKey)} switches it on and off · A changes the speed or turns it off"
            else -> "Hold ${keyName(ffKey)} · A changes the speed or turns it off"
        },
        icon = Icons.Rounded.FastForward, showCheck = false,
        onClick = { vm.cycleFastForwardSpeed() },
        onDefault = { vm.playerDefault { it.copy(fastForward = true, fastForwardSpeed = 3) } },
        trailing = { if (p.fastForward) Tag("${p.fastForwardSpeed}×", default = p.fastForwardSpeed == 3) else Tag("Off", Palette.Dim) },
    )
    OptionCard(
        title = "Fast-forward button",
        subtitle = if (p.fastForwardToggle) "Press once to start, again to stop" else "Fast only while it's held",
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleFastForwardMode() },
        onDefault = { vm.playerDefault { it.copy(fastForwardToggle = false) } },
        trailing = { Tag(if (p.fastForwardToggle) "Toggle" else "Hold", default = !p.fastForwardToggle) },
    )
    OptionCard(
        title = "Rewind",
        subtitle = when {
            !p.rewind -> "Off: no memory set aside for it"
            rwKey == null -> "No button set · choose one in Controls"
            else -> "Hold ${keyName(rwKey)} to go back up to 20 seconds · not in hardcore"
        },
        icon = Icons.Rounded.FastRewind, showCheck = false,
        onClick = { vm.toggleRewind() },
        onDefault = { vm.playerDefault { it.copy(rewind = true) } },
        trailing = { if (p.rewind) Tag("On", default = true) else Tag("Off", Palette.Dim) },
    )
    Section("Controls and screen")
    OptionCard(
        title = "Controls and shortcuts",
        subtitle = "Which button does what, and the menu button's shortcuts",
        icon = Icons.Rounded.Gamepad, showCheck = false,
        onClick = openControls,
        requester = controlsRequester,
    )
    OptionCard(
        title = "Gamepad test",
        subtitle = "Check every button, stick and trigger: each lights up as you press it",
        icon = Icons.Rounded.SportsEsports, showCheck = false,
        onClick = openGamepadTest,
        requester = gamepadTestRequester,
    )
    OptionCard(
        title = "Screen",
        subtitle = "Shader, scaling and bezel for each system, brightness, rotation, the DS's screens and the Super Game Boy border",
        icon = Icons.Rounded.AspectRatio, showCheck = false,
        onClick = openScreen,
        requester = screenRequester,
    )
    val quickKey = p.shortcutKey(app.deckard.data.Shortcut.QuickSettings)
    val quickWaiting = vm.capturingShortcut == app.deckard.data.Shortcut.QuickSettings
    Section("Side panels in games")
    MenuButtonsCard(vm)
    if (!vm.twoMenuButtons) OptionCard(
        title = "Menu button",
        subtitle = if (p.menuTogether) "Opens the pause menu on the left and the quick settings on the right · L1 R1 or the D-pad switch"
        else "Opens the pause menu; the quick settings have their own button",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleMenuTogether() },
        onDefault = { vm.playerDefault { it.copy(menuTogether = true) } },
        trailing = { Tag(if (p.menuTogether) "Together" else "Separate", default = p.menuTogether) },
    )
    if (!vm.twoMenuButtons) OptionCard(
        title = "Hold the menu button",
        subtitle = if (p.holdForMenu) "Opens the left side menu over the game, which waits · a press still opens the pause menu"
        else "Off: holding it is only for its shortcuts",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleHoldForMenu() },
        onDefault = { vm.playerDefault { it.copy(holdForMenu = true) } },
        trailing = { if (p.holdForMenu) Tag("Left side menu", default = true) else Tag("Off", Palette.Dim) },
    )
    OptionCard(
        title = "Quick settings button",
        subtitle = when {
            quickWaiting -> "Press the button to hold with the menu button…"
            quickKey == null -> "Off · A to give it a button"
            else -> "Hold the menu button and press ${keyName(quickKey)}, in games and on home · A to change it"
        },
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.startShortcutCapture(app.deckard.data.Shortcut.QuickSettings) },
        onDefault = { vm.playerDefault { it.defaultShortcut(app.deckard.data.Shortcut.QuickSettings) } },
        trailing = {
            if (quickWaiting) Tag("…") else if (quickKey == null) Tag("Off", Palette.Dim)
            else Tag("Menu + ${keyName(quickKey)}", default = quickKey == app.deckard.data.Shortcut.QuickSettings.defaultKey)
        },
    )
    OptionCard(
        title = "Quick settings look",
        subtitle = "A game's quick settings as " + if (p.panelTiles) "square tiles" else "a list",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.togglePanelTiles() },
        onDefault = { vm.playerDefault { it.copy(panelTiles = true) } },
        trailing = { Tag(if (p.panelTiles) "Tiles" else "List", default = p.panelTiles) },
    )
    val own = p.profiles.size
    val cores = p.coreProfiles.count { it.value.on }
    OptionCard(
        title = "Game and emulator profiles",
        subtitle = listOfNotNull(
            cores.takeIf { it > 0 }?.let { if (it == 1) "1 emulator" else "$it emulators" },
            own.takeIf { it > 0 }?.let { gameCount(it) },
        ).joinToString(", ").ifEmpty { "None yet · in a game, turn on Game profile in the quick settings (menu button + Y)" } +
            if (own + cores > 0) " · instead of these, while they're on" else "",
        icon = Icons.Rounded.Person, showCheck = false,
        onClick = { vm.open(Screen.GameProfiles) },
    )
}

/** Settings → Emulation → Game and emulator profiles: on or off, or forgotten. */
@Composable
fun GameProfilesScreen(vm: AppViewModel) {
    val p = vm.player
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val games = p.profiles.entries.sortedBy { it.key.substringAfter('/').lowercase() }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("Game and emulator profiles", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "While they're on, a game's or an emulator's own screen, controls and speed are used instead of every game's: " +
                "a game's own first, then its emulator's. A game's are changed while playing it: menu button + Y, then Game profile. An emulator's are turned on here.",
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ControlsLabel("Built-in emulators")
                app.deckard.player.BuiltInCores.all.forEachIndexed { i, core ->
                    val profile = p.coreProfiles[core.id]
                    val key = CORE_FOCUS + core.id
                    OptionCard(
                        title = core.name,
                        subtitle = core.plays + when {
                            profile == null -> " · plays with every game's settings"
                            profile.on -> " · its own settings"
                            else -> " · its own settings, kept while off"
                        },
                        icon = Icons.Rounded.SportsEsports, showCheck = false,
                        requester = if (i == 0) first else null,
                        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.profileFocus = key else if (vm.profileFocus == key) vm.profileFocus = null },
                        onClick = { vm.toggleCoreProfile(core.id) },
                        trailing = { if (profile?.on == true) Tag("On") else Tag("Off", Palette.Dim, default = profile == null) },
                    )
                }
                ControlsLabel("Games")
                if (games.isEmpty()) Text(
                    "No game has a profile yet", style = Type.body, color = Palette.Dim,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp),
                )
                games.forEachIndexed { i, (key, profile) ->
                    val sys = app.deckard.data.Systems.byId(key.substringBefore('/'))
                    val g = profile.s
                    OptionCard(
                        title = key.substringAfter('/'),
                        subtitle = listOfNotNull(
                            sys?.short,
                            g.filter(key.substringBefore('/')).label,
                            g.scaling(key.substringBefore('/')).label,
                            g.dsLayout.label.takeIf { key.startsWith("nds/") },
                        ).joinToString(" · "),
                        icon = Icons.Rounded.Person, showCheck = false,
                        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.profileFocus = key else if (vm.profileFocus == key) vm.profileFocus = null },
                        onClick = { vm.toggleGameProfile(key) },
                        trailing = { if (profile.on) Tag("On") else Tag("Off", Palette.Dim) },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to "On or off", "X" to "Forget", "B" to "Back")
    }
}

/** Settings → Emulation → Screen: each built-in system's filter, scaling and bezel, and the SGB borders. */
@Composable
fun ScreenOptionsScreen(vm: AppViewModel) {
    val p = vm.player
    val systems = vm.screenSystems()
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("Screen", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "For every game in the built-in player. A changes a system's shader, X its scaling, Y its bezel. " +
                "In a game, menu button + Y opens its quick settings, where Game profile gives a game its own.",
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                systems.forEachIndexed { i, sys ->
                    val f = p.filter(sys.id)
                    val sc = p.scaling(sys.id)
                    val bz = p.bezel(sys.id)
                    OptionCard(
                        title = sys.name,
                        subtitle = f.about,
                        icon = Icons.Rounded.AspectRatio, showCheck = false,
                        requester = if (i == 0) first else null,
                        modifier = Modifier
                            .onFocusChanged { if (it.isFocused) vm.screenFocus = sys.id }
                            .then(if (i == 0) Modifier.wrapFocus(up = last) else Modifier),
                        onClick = { vm.cycleSystemFilter(sys.id) },
                        trailing = {
                            Tag(
                                "${f.label} · ${sc.label}" + if (bz != app.deckard.data.Bezel.Off) " · ${bz.label}" else "",
                                default = f == app.deckard.data.ScreenFilter.Sharp && sc == app.deckard.data.Scaling.Fit && bz == app.deckard.data.Bezel.Off,
                            )
                        },
                    )
                }
                Spacer(Modifier.height(6.dp))
                val focusNone = Modifier.onFocusChanged { if (it.isFocused) vm.screenFocus = null }
                OptionCard(
                    title = "Brightness",
                    subtitle = p.brightness?.let { "While playing · A changes it" } ?: "The system's · A sets one for playing",
                    icon = Icons.Rounded.BrightnessMedium, showCheck = false, modifier = focusNone,
                    onClick = { vm.cyclePlayerBrightness() },
                    onDefault = { vm.playerDefault { it.copy(brightness = null) } },
                    trailing = { Tag(p.brightness?.let { "${Math.round(it * 100)}%" } ?: "System", default = p.brightness == null) },
                )
                val autoRotate = rememberAutoRotate()
                val context = androidx.compose.ui.platform.LocalContext.current
                OptionCard(
                    title = "Rotation",
                    subtitle = if (autoRotate.value) "Android's auto-rotate: the screen turns with the device" else "Android's auto-rotate is off",
                    icon = Icons.Rounded.ScreenRotation, showCheck = false, modifier = focusNone,
                    onClick = { autoRotate.value = app.deckard.data.SystemRotation.toggle(context) },
                    trailing = { if (autoRotate.value) Tag("On") else Tag("Off", Palette.Dim) },
                )
                if (systems.any { it.id == "nds" }) OptionCard(
                    title = "Nintendo DS screens",
                    subtitle = p.dsLayout.about + if (p.dsLayout.isCustom) " · placed in Emulation → Nintendo DS screens" else "",
                    icon = Icons.Rounded.ViewAgenda, showCheck = false, modifier = focusNone,
                    onClick = { vm.cycleDsLayout() },
                    onDefault = { vm.playerDefault { it.copy(dsLayout = app.deckard.data.DsLayout.Stacked) } },
                    trailing = { Tag(p.dsLayout.label, default = p.dsLayout == app.deckard.data.DsLayout.Stacked) },
                )
                OptionCard(
                    title = "Super Game Boy borders",
                    subtitle = if (p.sgbBorders) "The frame some Game Boy games draw around the picture"
                    else "Off: no frame around Game Boy games",
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    requester = last,
                    modifier = Modifier
                        .onFocusChanged { if (it.isFocused) vm.screenFocus = null }
                        .wrapFocus(down = if (systems.isEmpty()) null else first),
                    onClick = { vm.toggleSgbBorders() },
                    onDefault = { vm.playerDefault { it.copy(sgbBorders = false) } },
                    trailing = { if (p.sgbBorders) Tag("On") else Tag("Off", Palette.Dim, default = true) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (vm.screenFocus != null) HintBar("A" to "Shader", "X" to "Scaling", "Y" to "Bezel", "Start" to "Default", "B" to "Back")
        else if (DefaultAction.action != null) HintBar("A" to "Change", "X" to "Default", "B" to "Back")
        else HintBar("A" to "Change", "B" to "Back")
    }
}

/** Settings → Emulation → Controls: press A on a row, then the button it should be. */
@Composable
fun ControlsScreen(vm: AppViewModel, core: String? = null) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    val p = vm.player.forCore(core)
    val name = core?.let { app.deckard.player.BuiltInCores.byId(it)?.name }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(if (name != null) "$name · Controls" else "Controls", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            (if (name != null) "For $name games: a change here turns on their own settings. " else "For games in the built-in player. ") + "A on a row, then press the button you want. " +
                "A button that was already used by something else swaps over. The D-pad stays the D-pad.",
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val system = app.deckard.data.rememberControllerStyle()
                if (core == null && system.available) OptionCard(
                    title = "Button layout",
                    subtitle = app.deckard.data.ControllerStyle.ABOUT + " · the same as in Android's quick settings",
                    icon = Icons.Rounded.SportsEsports, showCheck = false, requester = first,
                    onClick = { system.toggle() },
                    trailing = { Tag(system.style.label) },
                )
                else if (core == null) OptionCard(
                    title = "Button layout",
                    subtitle = if (p.xboxLayout) app.deckard.data.ButtonSwap.ABOUT_XBOX + " · the buttons below are after the swap"
                    else app.deckard.data.ButtonSwap.ABOUT_RETRO + " · Xbox swaps A with B and X with Y in Deckard",
                    icon = Icons.Rounded.SportsEsports, showCheck = false, requester = first,
                    onClick = { vm.toggleXboxLayout() },
                    onDefault = { vm.playerDefault { it.copy(xboxLayout = false) } },
                    trailing = { Tag(if (p.xboxLayout) "Xbox" else "Retro", default = !p.xboxLayout) },
                )
                ControlsLabel("Game buttons")
                PlayerAction.entries.filter { !it.hotkey && it.usedBy(core) }.forEachIndexed { i, a ->
                    ControlRow(vm, a, if (core != null && i == 0) first else null, core)
                }
                ControlsLabel("Player")
                PlayerAction.entries.filter { it.hotkey }.forEach { ControlRow(vm, it, null, core) }
                ControlsLabel("Menu button shortcuts")
                Text(
                    "A press of the round menu button opens the game's menu. Hold it and press another button for these. " +
                        "X on a row turns it off.",
                    style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                )
                Shortcut.entries.forEach { ShortcutRow(vm, it, core) }
                OptionCard(
                    title = "Back to the usual buttons",
                    subtitle = if (confirmReset) "Press A again to reset every button and shortcut" else if (PlayerAction.ownDefaults(core)) "L2 and R2 are its triggers, R1 is Z, the rest as printed"
                    else "R2 fast-forward, L2 rewind, the rest as printed",
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    enabled = PlayerAction.entries.any { p.key(it) != it.defaultKeyOn(core) } || p.shortcuts.isNotEmpty(),
                    onClick = { if (confirmReset) { confirmReset = false; vm.resetControls() } else confirmReset = true },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to "Change", "X" to "Turn off", "Y" to "Default", "B" to "Back")
    }
}

@Composable
private fun ControlRow(vm: AppViewModel, a: PlayerAction, requester: FocusRequester?, core: String?) {
    val waiting = vm.capturing == a
    val key = vm.player.forCore(core).key(a)
    OptionCard(
        title = a.labelOn(core),
        subtitle = when {
            waiting -> "Press the button for ${a.labelOn(core)}…"
            a.hotkey && key == null -> "Off · A to give it a button"
            a == PlayerAction.FastForward -> "Hold for faster play · X turns it off"
            a == PlayerAction.Rewind -> "Hold to go back in time · X turns it off"
            else -> null
        },
        icon = if (a.hotkey) Icons.Rounded.Gamepad else Icons.Rounded.SportsEsports, showCheck = false,
        requester = requester,
        modifier = Modifier.onFocusChanged {
            if (it.isFocused) vm.controlFocus = a else if (vm.controlFocus == a) vm.controlFocus = null
            if (a.hotkey) { if (it.isFocused) vm.hotkeyFocus = a else if (vm.hotkeyFocus == a) vm.hotkeyFocus = null }
        },
        onClick = { vm.startCapture(a) },
        trailing = { Tag(if (waiting) "…" else if (key == null && a.hotkey) "Off" else keyName(key), if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && key == a.defaultKeyOn(core)) },
    )
}

@Composable
private fun ShortcutRow(vm: AppViewModel, s: Shortcut, core: String?) {
    val waiting = vm.capturingShortcut == s
    val key = vm.player.forCore(core).shortcutKey(s)
    OptionCard(
        title = s.label,
        subtitle = when {
            waiting -> "Press the button to hold with the menu button…"
            key == null -> "Off · A to give it a button"
            else -> s.about + " · X turns it off"
        },
        icon = Icons.Rounded.RadioButtonChecked, showCheck = false,
        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.shortcutFocus = s else if (vm.shortcutFocus == s) vm.shortcutFocus = null },
        onClick = { vm.startShortcutCapture(s) },
        trailing = { Tag(if (waiting) "…" else if (key == null) "Off" else "Menu + ${keyName(key)}", if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && key == s.defaultKey) },
    )
}

@Composable
private fun ControlsLabel(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

/** Settings → Look and feel: the menu button's side panels on Deckard's own screens (games have their own, in Emulation). */
@Composable
fun HomePanelSection(vm: AppViewModel) {
    val p = vm.player
    val quickKey = p.shortcutKey(app.deckard.data.Shortcut.QuickSettings)
    Section("Side panels on home")
    MenuButtonsCard(vm)
    OptionCard(
        title = if (vm.twoMenuButtons) "Side menus together" else "Menu button",
        subtitle = when {
            vm.twoMenuButtons && p.homeTogether -> "One button opens the side menu and the quick settings side by side · L1 R1 or the D-pad switch"
            vm.twoMenuButtons -> "Separate: Home opens the side menu, Back the quick settings"
            p.homeTogether -> "Opens the side menu and the quick settings side by side · L1 R1 or the D-pad switch"
            else -> "Opens the side menu; the quick settings have their own button"
        },
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleHomeTogether() },
        onDefault = { vm.playerDefault { it.copy(homeTogether = false) } },
        trailing = { Tag(if (p.homeTogether) "Together" else "Separate", default = !p.homeTogether) },
    )
    // Two buttons, both menus on one: which one (the other keeps its own side).
    if (vm.twoMenuButtons && p.homeTogether) OptionCard(
        title = "Button for both",
        subtitle = if (p.togetherOnHome) "Home (left) opens both · Back (right) still opens the quick settings alone"
        else "Back (right) opens both · Home (left) still opens the side menu alone",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleTogetherOnHome() },
        onDefault = { vm.playerDefault { it.copy(togetherOnHome = false) } },
        trailing = { Tag(if (p.togetherOnHome) "Home" else "Back", default = !p.togetherOnHome) },
    )
    if (!p.homeTogether && !vm.twoMenuButtons) OptionCard(
        title = "Quick settings",
        subtitle = when {
            quickKey == null -> "Give the quick settings a button first (Emulation)"
            p.quickOnHome -> "Menu button + ${keyName(quickKey)} opens them here too"
            else -> "Off: only in games"
        },
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleQuickOnHome() },
        onDefault = { vm.playerDefault { it.copy(quickOnHome = false) } },
        trailing = { if (p.quickOnHome) Tag("On") else Tag("Off", Palette.Dim, default = true) },
    )
    OptionCard(
        title = "Quick settings look",
        subtitle = "Wi-Fi, Bluetooth, rotation, brightness and volume as " + if (p.homeTiles) "square tiles" else "a list",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.toggleHomeTiles() },
        onDefault = { vm.playerDefault { it.copy(homeTiles = true) } },
        trailing = { Tag(if (p.homeTiles) "Tiles" else "List", default = p.homeTiles) },
    )
}

/**
 * One or two buttons under the screen. Two (the Retroid Pocket 6's Back-like
 * Home on the left, Back on the right): each opens the side menu on its side.
 * Found from the controller unless set here.
 */
@Composable
private fun MenuButtonsCard(vm: AppViewModel) {
    val set = vm.player.twoMenuButtons
    val found = app.deckard.data.MenuButtons.detected()
    val two = vm.twoMenuButtons
    OptionCard(
        title = "Menu buttons",
        subtitle = (if (two) "Two: Home (left) opens the left side menu, the menu button (right) the quick settings · in a game, its menu and the quick settings"
        else "One: the menu button opens the menus") +
            if (set == null) " · found on this device" else " · found: " + if (found) "two" else "one",
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.cycleMenuButtons() },
        onDefault = { vm.playerDefault { it.copy(twoMenuButtons = null) } },
        trailing = {
            when (set) {
                null -> Tag(if (found) "Two" else "One", default = true)
                true -> Tag("Two")
                false -> Tag("One")
            }
        },
    )
}
