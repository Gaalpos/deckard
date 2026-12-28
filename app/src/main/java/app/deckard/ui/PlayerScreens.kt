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
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import app.deckard.data.step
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
import app.deckard.data.keyNames
import app.deckard.data.Shortcut
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.rounded.RadioButtonChecked
import app.deckard.tr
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
    backButtonsRequester: FocusRequester? = null,
    openBackButtons: () -> Unit = { vm.open(Screen.BackButtons) },
) {
    val p = vm.player
    val ffKeys = p.keysFor(PlayerAction.FastForward)
    val rwKeys = p.keysFor(PlayerAction.Rewind)
    Section(tr("Every emulator"))
    OptionCard(
        title = tr("Resume where you left off"),
        requester = firstRequester,
        subtitle = if (p.resume) tr("Closing a game keeps its place · not in hardcore") else tr("Off: games start from the beginning"),
        icon = Icons.Rounded.History, showCheck = false,
        onClick = { vm.toggleResume() },
        onDefault = { vm.playerDefault { it.copy(resume = true) } },
        trailing = { if (p.resume) Tag(tr("On"), default = true) else Tag(tr("Off"), Palette.Dim) },
    )
    OptionCard(
        title = tr("Fast-forward"),
        subtitle = when {
            !p.fastForward -> tr("Off: its button and shortcut do nothing · A turns it on")
            ffKeys.isEmpty() -> tr("No button set · choose one in Controls")
            p.fastForwardToggle -> tr("{0} switches it on and off · A changes the speed or turns it off", keyNames(ffKeys))
            else -> tr("Hold {0} · A changes the speed or turns it off", keyNames(ffKeys))
        },
        icon = Icons.Rounded.FastForward, showCheck = false,
        onClick = { vm.cycleFastForwardSpeed() },
        onDefault = { vm.playerDefault { it.copy(fastForward = true, fastForwardSpeed = 3) } },
        trailing = { if (p.fastForward) Tag("${p.fastForwardSpeed}×", default = p.fastForwardSpeed == 3) else Tag(tr("Off"), Palette.Dim) },
    )
    OptionCard(
        title = tr("Fast-forward button"),
        subtitle = if (p.fastForwardToggle) tr("Press once to start, again to stop") else tr("Fast only while it's held"),
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleFastForwardMode() },
        onDefault = { vm.playerDefault { it.copy(fastForwardToggle = false) } },
        trailing = { Tag(if (p.fastForwardToggle) tr("Toggle") else tr("Hold"), default = !p.fastForwardToggle) },
    )
    OptionCard(
        title = tr("Rewind"),
        subtitle = when {
            !p.rewind -> tr("Off: no memory set aside for it")
            rwKeys.isEmpty() -> tr("No button set · choose one in Controls")
            else -> tr("Hold {0} to go back up to 20 seconds · not in hardcore", keyNames(rwKeys))
        },
        icon = Icons.Rounded.FastRewind, showCheck = false,
        onClick = { vm.toggleRewind() },
        onDefault = { vm.playerDefault { it.copy(rewind = true) } },
        trailing = { if (p.rewind) Tag(tr("On"), default = true) else Tag(tr("Off"), Palette.Dim) },
    )
    Section(tr("Performance overlay"))
    OptionCard(
        title = tr("Performance overlay"),
        subtitle = if (p.perfOverlay) tr("In a corner while you play · also in a game's quick settings") else tr("Off · on, it shows frames per second and more while you play"),
        icon = Icons.Rounded.Speed, showCheck = false,
        onClick = { vm.playerDefault { it.copy(perfOverlay = !it.perfOverlay) } },
        onDefault = { vm.playerDefault { it.copy(perfOverlay = false) } },
        trailing = { if (p.perfOverlay) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
    )
    OptionCard(
        title = tr("Detail"),
        subtitle = p.perfLevel.about,
        icon = Icons.Rounded.Tune, showCheck = false,
        onClick = { vm.playerDefault { it.copy(perfLevel = app.deckard.data.PerfLevel.entries.step(it.perfLevel, 1)) } },
        onDefault = { vm.playerDefault { it.copy(perfLevel = app.deckard.data.PerfLevel.Fps) } },
        trailing = { Tag(p.perfLevel.label, default = p.perfLevel == app.deckard.data.PerfLevel.Fps) },
    )
    OptionCard(
        title = tr("Position"),
        subtitle = tr("The corner of the screen it's in"),
        icon = Icons.Rounded.PictureInPictureAlt, showCheck = false,
        onClick = { vm.playerDefault { it.copy(perfRight = !it.perfRight) } },
        onDefault = { vm.playerDefault { it.copy(perfRight = false) } },
        trailing = { Tag(if (p.perfRight) tr("Top right") else tr("Top left"), default = !p.perfRight) },
    )
    Section(tr("Controls and screen"))
    OptionCard(
        title = tr("Controls and shortcuts"),
        subtitle = tr("Which button does what, and the menu button's shortcuts"),
        icon = Icons.Rounded.Gamepad, showCheck = false,
        onClick = openControls,
        requester = controlsRequester,
    )
    OptionCard(
        title = tr("Back buttons and combinations"),
        subtitle = if (p.backButtons.isEmpty()) tr("Make an extra button, or any other, press one game button, several at once or a shortcut")
        else p.backButtons.entries.joinToString(" · ") { (c, t) -> app.deckard.data.BackButtons.name(c) + ": " + (t?.label ?: tr("nothing")) },
        icon = Icons.Rounded.Gamepad, showCheck = false,
        onClick = openBackButtons,
        requester = backButtonsRequester,
    )
    OptionCard(
        title = tr("Gamepad test"),
        subtitle = tr("Check every button, stick and trigger: each lights up as you press it"),
        icon = Icons.Rounded.SportsEsports, showCheck = false,
        onClick = openGamepadTest,
        requester = gamepadTestRequester,
    )
    OptionCard(
        title = tr("Screen"),
        subtitle = tr("Every system's shader, scaling and bezel at a glance, brightness and rotation"),
        icon = Icons.Rounded.AspectRatio, showCheck = false,
        onClick = openScreen,
        requester = screenRequester,
    )
    val own = p.profiles.size
    val cores = p.coreProfiles.count { it.value.on }
    OptionCard(
        title = tr("Game and emulator profiles"),
        subtitle = listOfNotNull(
            cores.takeIf { it > 0 }?.let { if (it == 1) tr("1 emulator") else tr("{0} emulators", it) },
            own.takeIf { it > 0 }?.let { gameCount(it) },
        ).joinToString(", ").ifEmpty { tr("None yet · in a game, turn on Game profile in the quick settings (menu button + Y)") } +
            if (own + cores > 0) tr(" · instead of these, while they're on") else "",
        icon = Icons.Rounded.Person, showCheck = false,
        onClick = { vm.open(Screen.GameProfiles) },
    )
    OptionCard(
        title = tr("BIOS files"),
        subtitle = tr("The consoles' own files that some games need: which are there, and adding them"),
        icon = Icons.Rounded.Memory, showCheck = false,
        onClick = { vm.open(Screen.BiosFiles) },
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
        Text(tr("Game and emulator profiles"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("While they're on, a game's or an emulator's own screen, controls and speed are used instead of every game's: a game's own first, then its emulator's. A game's are changed while playing it: menu button + Y, then Game profile. An emulator's are turned on here."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ControlsLabel(tr("Built-in emulators"))
                app.deckard.player.BuiltInCores.all.forEachIndexed { i, core ->
                    val profile = p.coreProfiles[core.id]
                    val key = CORE_FOCUS + core.id
                    OptionCard(
                        title = core.name,
                        subtitle = core.plays + when {
                            profile == null -> tr(" · plays with every game's settings")
                            profile.on -> tr(" · its own settings")
                            else -> tr(" · its own settings, kept while off")
                        },
                        icon = Icons.Rounded.SportsEsports, showCheck = false,
                        requester = if (i == 0) first else null,
                        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.profileFocus = key else if (vm.profileFocus == key) vm.profileFocus = null },
                        onClick = { vm.toggleCoreProfile(core.id) },
                        trailing = { if (profile?.on == true) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = profile == null) },
                    )
                }
                ControlsLabel(tr("Games"))
                if (games.isEmpty()) Text(
                    tr("No game has a profile yet"), style = Type.body, color = Palette.Dim,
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
                        trailing = { if (profile.on) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim) },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("On or off"), "X" to tr("Forget"), "B" to tr("Back"))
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
        Text(tr("Screen"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Every system at a glance, the same as on each emulator's page. A changes a system's shader, X its scaling, Y its bezel. In a game, menu button + Y opens its quick settings, where Game profile gives a game its own."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                systems.forEachIndexed { i, sys ->
                    val own = vm.systemSettings(sys.id)
                    val f = own.filter(sys.id)
                    val sc = own.scaling(sys.id)
                    val bz = own.bezel(sys.id)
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
                    title = tr("Brightness"),
                    subtitle = p.brightness?.let { tr("While playing · A changes it") } ?: tr("The system's · A sets one for playing"),
                    icon = Icons.Rounded.BrightnessMedium, showCheck = false, modifier = focusNone,
                    onClick = { vm.cyclePlayerBrightness() },
                    onDefault = { vm.playerDefault { it.copy(brightness = null) } },
                    trailing = { Tag(p.brightness?.let { "${Math.round(it * 100)}%" } ?: tr("System"), default = p.brightness == null) },
                )
                val context = androidx.compose.ui.platform.LocalContext.current
                val canBlack = remember { app.deckard.data.BlackFrames.mode(context.display) != null }
                OptionCard(
                    title = tr("Black frame insertion"),
                    subtitle = if (canBlack) app.deckard.data.BlackFrames.ABOUT else app.deckard.data.BlackFrames.UNAVAILABLE,
                    icon = Icons.Rounded.Animation, showCheck = false, modifier = focusNone,
                    onClick = { if (canBlack) vm.playerDefault { it.copy(blackFrames = !it.blackFrames) } },
                    onDefault = { vm.playerDefault { it.copy(blackFrames = false) } },
                    trailing = { if (p.blackFrames && canBlack) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
                )
                val autoRotate = rememberAutoRotate()
                OptionCard(
                    title = tr("Rotation"),
                    subtitle = if (autoRotate.value) tr("Android's auto-rotate: the screen turns with the device") else tr("Android's auto-rotate is off"),
                    icon = Icons.Rounded.ScreenRotation, showCheck = false, modifier = focusNone,
                    onClick = { autoRotate.value = app.deckard.data.SystemRotation.toggle(context) },
                    trailing = { if (autoRotate.value) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim) },
                )
                val ds = vm.systemSettings("nds").dsLayout
                if (systems.any { it.id == "nds" }) OptionCard(
                    title = tr("Nintendo DS screens"),
                    subtitle = ds.about + if (ds.isCustom) tr(" · placed on melonDS DS's page") else "",
                    icon = Icons.Rounded.ViewAgenda, showCheck = false, modifier = focusNone,
                    onClick = { vm.cycleDsLayout() },
                    onDefault = { vm.editSystem("nds") { it.copy(dsLayout = app.deckard.data.DsLayout.Stacked) } },
                    trailing = { Tag(ds.label, default = ds == app.deckard.data.DsLayout.Stacked) },
                )
                OptionCard(
                    title = tr("Super Game Boy borders"),
                    subtitle = if (p.sgbBorders) tr("The frame some Game Boy games draw around the picture")
                    else tr("Off: no frame around Game Boy games"),
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    requester = last,
                    modifier = Modifier
                        .onFocusChanged { if (it.isFocused) vm.screenFocus = null }
                        .wrapFocus(down = if (systems.isEmpty()) null else first),
                    onClick = { vm.toggleSgbBorders() },
                    onDefault = { vm.playerDefault { it.copy(sgbBorders = false) } },
                    trailing = { if (p.sgbBorders) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (vm.screenFocus != null) HintBar("A" to tr("Shader"), "X" to tr("Scaling"), "Y" to tr("Bezel"), "Start" to tr("Default"), "B" to tr("Back"))
        else if (DefaultAction.action != null) HintBar("A" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
        else HintBar("A" to tr("Change"), "B" to tr("Back"))
    }
}

/** Settings → Emulation → Controls: press A on a row, then the button it should be. */
@Composable
fun ControlsScreen(vm: AppViewModel, core: String? = null) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    var confirmOff by remember { mutableStateOf(false) }
    LaunchedEffect(confirmOff) { if (confirmOff) { delay(4_000); confirmOff = false } }
    val p = vm.player.forCore(core)
    val name = core?.let { app.deckard.player.BuiltInCores.byId(it)?.name }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(if (name != null) tr("{0} · Controls", name) else tr("Controls"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            (if (name != null) tr("For {0} games: a change here turns on their own settings. ", name) else tr("For games in the built-in player. ")) + tr("A on a row, then press the button you want. A button that was already used by something else swaps over. Start adds one more button to a row, taking it off whatever had it; X takes the last one off. The D-pad stays the D-pad."),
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
                    title = tr("Button layout"),
                    subtitle = app.deckard.data.ControllerStyle.ABOUT + tr(" · the same as in Android's quick settings"),
                    icon = Icons.Rounded.SportsEsports, showCheck = false, requester = first,
                    onClick = { system.toggle() },
                    trailing = { Tag(system.style.label) },
                )
                else if (core == null) OptionCard(
                    title = tr("Button layout"),
                    subtitle = if (p.xboxLayout) app.deckard.data.ButtonSwap.ABOUT_XBOX + tr(" · the buttons below are after the swap")
                    else app.deckard.data.ButtonSwap.ABOUT_RETRO + tr(" · Xbox swaps A with B and X with Y in Deckard"),
                    icon = Icons.Rounded.SportsEsports, showCheck = false, requester = first,
                    onClick = { vm.toggleXboxLayout() },
                    onDefault = { vm.playerDefault { it.copy(xboxLayout = false) } },
                    trailing = { Tag(if (p.xboxLayout) "Xbox" else "Retro", default = !p.xboxLayout) },
                )
                ControlsLabel(tr("Game buttons"))
                PlayerAction.entries.filter { !it.hotkey && it.usedBy(core) }.forEachIndexed { i, a ->
                    ControlRow(vm, a, if (core != null && i == 0) first else null, core)
                }
                if (core == null || app.deckard.data.Emulators.systemsOn(core).any { it.id !in app.deckard.data.ANALOG_SYSTEMS }) OptionCard(
                    title = tr("Left stick as the D-pad"),
                    subtitle = if (!p.leftStickDpad) tr("Off: only the D-pad moves")
                    else if (core == null) tr("On systems without a stick: NES, SNES, Game Boy, Mega Drive, DS…")
                    else tr("Up, down, left and right, as the D-pad does"),
                    icon = Icons.Rounded.Gamepad, showCheck = false,
                    onClick = { vm.setLeftStickDpad(core, !p.leftStickDpad) },
                    onDefault = { vm.setLeftStickDpad(core, true) },
                    trailing = { if (p.leftStickDpad) Tag(tr("On"), default = true) else Tag(tr("Off"), Palette.Dim) },
                )
                if (core == null || core == "ppsspp") {
                    val on = vm.player.forCore("ppsspp").rightStickDpad
                    OptionCard(
                        title = if (core == null) tr("PSP: right stick as the D-pad") else tr("Right stick as the D-pad"),
                        subtitle = if (on) tr("Up, down, left and right, as the D-pad does") else tr("Off: PSP games have no right stick"),
                        icon = Icons.Rounded.Gamepad, showCheck = false,
                        onClick = { vm.setPspRightStick(!on) },
                        onDefault = { vm.setPspRightStick(false) },
                        trailing = { if (on) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
                    )
                }
                if (core == null || core in app.deckard.player.Rumble.CORES) OptionCard(
                    title = tr("Rumble"),
                    subtitle = if (!p.rumble) tr("Off: the controller stays still")
                    else if (core == null) tr("When a game asks for it: GameCube, PlayStation, N64, Game Boy")
                    else tr("When a game asks for it"),
                    icon = Icons.Rounded.Vibration, showCheck = false,
                    onClick = { vm.setRumble(core, !p.rumble) },
                    onDefault = { vm.setRumble(core, true) },
                    trailing = { if (p.rumble) Tag(tr("On"), default = true) else Tag(tr("Off"), Palette.Dim) },
                )
                if (core == null) OptionCard(
                    title = tr("Second controller"),
                    subtitle = if (p.secondPlayer) tr("The first one used in a game is player 1, the next is player 2: NES, SNES, N64, GameCube, PlayStation and Sega")
                    else tr("Every controller is player 1"),
                    icon = Icons.Rounded.Group, showCheck = false,
                    onClick = { vm.playerDefault { it.copy(secondPlayer = !it.secondPlayer) } },
                    onDefault = { vm.playerDefault { it.copy(secondPlayer = true) } },
                    trailing = { if (p.secondPlayer) Tag(tr("Player 2"), default = true) else Tag(tr("Player 1"), Palette.Dim) },
                )
                if (core == null) {
                    ControlsLabel(tr("Shortcuts"))
                    val on = p.shortcutsOn
                    OptionCard(
                        title = tr("Shortcuts in games"),
                        subtitle = when {
                            confirmOff -> tr("Press A again: the buttons you chose for them are forgotten")
                            on -> tr("Fast-forward, rewind and the menu button's shortcuts, below · A turns them all off")
                            else -> tr("Off · A turns on fast-forward (R2), rewind (L2) and the menu button's: save and load state, shader, screenshot…")
                        },
                        icon = Icons.Rounded.RadioButtonChecked, showCheck = false,
                        onClick = {
                            if (on && p.shortcutsChanged && !confirmOff) confirmOff = true
                            else { confirmOff = false; vm.setShortcuts(!on) }
                        },
                        trailing = { if (on) Tag(tr("On")) else Tag(tr("Off"), Palette.Dim, default = true) },
                    )
                }
                ControlsLabel(tr("Player"))
                PlayerAction.entries.filter { it.hotkey }.forEach { ControlRow(vm, it, null, core) }
                ControlsLabel(tr("Menu button shortcuts"))
                Text(
                    tr("A press of the round menu button opens the game's menu. Hold it and press another button for these. X on a row turns it off."),
                    style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                )
                Shortcut.entries.forEach { ShortcutRow(vm, it, core) }
                OptionCard(
                    title = tr("Back to the usual buttons"),
                    subtitle = if (confirmReset) tr("Press A again to reset every button and shortcut") else if (PlayerAction.ownDefaults(core)) tr("L2 and R2 are its triggers, R1 is Z, the rest as printed")
                    else tr("Every button as printed, and shortcuts off"),
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    enabled = PlayerAction.entries.any { !p.usual(it, core) } || Shortcut.entries.any { p.shortcutKey(it) != it.defaultKey },
                    onClick = { if (confirmReset) { confirmReset = false; vm.resetControls() } else confirmReset = true },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Change"), "Start" to tr("Add another"), "X" to tr("Remove"), "Y" to tr("Default"), "B" to tr("Back"))
    }
}

@Composable
private fun ControlRow(vm: AppViewModel, a: PlayerAction, requester: FocusRequester?, core: String?) {
    val waiting = vm.capturing == a
    val s = vm.player.forCore(core)
    val keys = s.keysFor(a)
    OptionCard(
        title = a.labelOn(core),
        subtitle = when {
            waiting -> tr("Press {0} button for {1}…", if (vm.capturingMore) tr("another") else tr("the"), a.labelOn(core))
            s.replaced(a) != null -> s.replaced(a)
            keys.size > 1 -> tr("Any of them · X takes the last one off")
            a.hotkey && keys.isEmpty() -> tr("Off · A to give it a button")
            a == PlayerAction.FastForward -> tr("Hold for faster play · X turns it off")
            a == PlayerAction.Rewind -> tr("Hold to go back in time · X turns it off")
            else -> null
        },
        icon = if (a.hotkey) Icons.Rounded.Gamepad else Icons.Rounded.SportsEsports, showCheck = false,
        requester = requester,
        modifier = Modifier.onFocusChanged {
            if (it.isFocused) vm.controlFocus = a else if (vm.controlFocus == a) vm.controlFocus = null
        },
        onClick = { vm.startCapture(a) },
        trailing = { Tag(if (waiting) "…" else if (keys.isEmpty() && a.hotkey) tr("Off") else keyNames(keys), if (keys.isEmpty() && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usual(a, core)) },
    )
}

@Composable
private fun ShortcutRow(vm: AppViewModel, s: Shortcut, core: String?) {
    val waiting = vm.capturingShortcut == s
    val key = vm.player.forCore(core).shortcutKey(s)
    OptionCard(
        title = s.label,
        subtitle = when {
            waiting -> tr("Press the button to hold with the menu button…")
            key == null -> tr("Off · A to give it a button")
            else -> s.about + tr(" · X turns it off")
        },
        icon = Icons.Rounded.RadioButtonChecked, showCheck = false,
        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.shortcutFocus = s else if (vm.shortcutFocus == s) vm.shortcutFocus = null },
        onClick = { vm.startShortcutCapture(s) },
        trailing = { Tag(if (waiting) "…" else if (key == null) tr("Off") else tr("Menu + {0}", keyName(key)), if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && key == s.defaultKey) },
    )
}

@Composable
private fun ControlsLabel(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}
