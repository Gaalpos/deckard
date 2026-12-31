package app.deckard.ui

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wallpaper
import app.deckard.data.Bezel
import app.deckard.data.CoreOption
import app.deckard.data.DsLayout
import app.deckard.data.PlayerAction
import app.deckard.data.Scaling
import app.deckard.data.ScreenFilter
import app.deckard.data.keyNames
import app.deckard.data.step
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import app.deckard.data.DsScreens
import app.deckard.player.BuiltInCores
import app.deckard.player.DsLayoutEditor
import app.deckard.tr
import kotlinx.coroutines.delay

/**
 * Settings → Emulation → a built-in emulator: everything about its games on
 * one page. What runs them, how they look (shader, scaling, bezel, resolution, the DS's
 * screens), speed, controls, then the emulator's own options, known once a
 * game has run on it (the emulator says what they are when it starts).
 * A or right: the next value; left: the one before; X: the default.
 */
@Composable
fun CoreOptionsScreen(vm: AppViewModel, s: Screen.CoreOptions) {
    val core = BuiltInCores.byId(s.core)
    val name = core?.name ?: s.core
    val list = remember(s.core, vm.player) { vm.coreOptionList(s.core) }
    // A core with a basics list: those here, the rest on their own page (Advanced)
    val split = list?.basics(s.core).orEmpty().isNotEmpty()
    val res = list?.resolution.takeIf { !s.advanced }
    val groups = when {
        list == null -> emptyList()
        split && !s.advanced -> list.basicsGrouped(s.core)
        else -> list.grouped(s.core, advanced = split)
    }.map { (title, opts) -> title to opts.filter { it.key != res?.key } }.filter { it.second.isNotEmpty() }
    val first = remember { FocusRequester() }
    // Back from a page opened here: on the row that opened it.
    val returning = remember { if (s.advanced) null else vm.corePageReturn.also { vm.corePageReturn = null } }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    fun focusOn(row: String) = first.takeIf { row == returning }
    fun go(row: String, to: Screen) { vm.corePageReturn = row; vm.open(to) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(name + if (s.advanced) tr(" · Advanced") else "", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            if (s.advanced) tr("{0}'s other options, for every game on it.", name)
            else tr("Everything about {0} games, also while playing: a game's menu, Emulator settings.", core?.plays ?: tr("its")),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!s.advanced) {
                    CoreScreenRows(vm, s.core, res, if (returning == null) first else null, ::focusOn, ::go)
                    CoreSpeedRows(vm, s.core)
                    Section(tr("Controls"))
                    OptionCard(
                        title = tr("Controls and shortcuts"),
                        subtitle = tr("Which button does what in {0}'s games", name),
                        icon = Icons.Rounded.Gamepad, showCheck = false, requester = focusOn("controls"),
                        onClick = { go("controls", Screen.CoreControls(s.core)) },
                    )
                    val own = vm.player.hasCoreProfile(s.core)
                    OptionCard(
                        title = tr("Own settings"),
                        subtitle = if (own) tr("{0}'s games keep their own speed, controls and screen, apart from every emulator's", name)
                        else tr("Off: speed and controls are every emulator's · changing one here turns this on"),
                        icon = Icons.Rounded.Person, showCheck = false,
                        onClick = { vm.toggleCoreProfile(s.core) },
                        trailing = { SwitchMark(own, default = !own) },
                    )
                    Section(tr("{0}'s options", name))
                    if (list == null) Text(
                        tr("Start a game on {0} once: its own options show here from then on.", name),
                        style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 6.dp),
                    )
                    if (s.core == "ppsspp") PlayerNameCard(vm)
                }
                var firstDone = !s.advanced
                groups.forEach { (title, opts) ->
                    if (title.isNotEmpty()) Section(title)
                    opts.forEach { o -> CoreOptionCard(vm, s.core, o, if (!firstDone) first.also { firstDone = true } else null) }
                }
                if (split && !s.advanced) OptionCard(
                    title = tr("Advanced settings"),
                    subtitle = tr("{0} more: accuracy, timing, textures, controllers", list?.grouped(s.core, advanced = true)?.sumOf { it.second.size } ?: 0),
                    icon = Icons.Rounded.Tune, showCheck = false, requester = focusOn("advanced"),
                    onClick = { go("advanced", Screen.CoreOptions(s.core, advanced = true)) },
                )
                if (groups.isNotEmpty() || !s.advanced) OptionCard(
                    title = tr("Back to the defaults"),
                    subtitle = when {
                        confirmReset -> tr("Press A again: they all go back")
                        s.advanced -> tr("All of {0}'s own options", name)
                        else -> tr("Everything about {0}: screen, speed, controls and its own options", name)
                    },
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    onClick = {
                        if (!confirmReset) confirmReset = true
                        else { confirmReset = false; if (s.advanced) vm.resetCoreOptions(s.core) else vm.resetCore(s.core) }
                    },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A/←→" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
    }
}

/** A setting with a few values: A or right the next, left the one before, X the default. */
@Composable
private fun StepCard(
    title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String, isDefault: Boolean, requester: FocusRequester? = null, dim: Boolean = false,
    /** Just on or off: a switch instead of [value]. */
    on: Boolean? = null,
    onDefault: () -> Unit, step: (Int) -> Unit,
) = OptionCard(
    title = title, subtitle = subtitle, icon = icon, showCheck = false, requester = requester,
    modifier = Modifier.onPreviewKeyEvent { e ->
        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (e.key.nativeKeyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> { step(1); true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { step(-1); true }
            else -> false
        }
    },
    onClick = { step(1) },
    onDefault = onDefault,
    trailing = { if (on != null) SwitchMark(on, default = isDefault) else Tag(value, if (dim) Palette.Dim else Palette.Accent, default = isDefault) },
)

/** One of an emulator's own options. */
@Composable
private fun CoreOptionCard(vm: AppViewModel, core: String, o: CoreOption, requester: FocusRequester?) = StepCard(
    title = o.label,
    subtitle = o.info.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
        ?: if (o.value == o.def) tr("The default") else tr("Default: {0}", o.labelOf(o.def)),
    icon = Icons.Rounded.Tune, value = o.valueLabel, isDefault = o.value == o.def, dim = o.value == o.def, requester = requester, on = o.on,
    onDefault = { vm.setCoreOption(core, o, o.def) },
) { vm.setCoreOption(core, o, o.next(it)) }

/** Per system it plays (mGBA has three), what runs it and how its games look; then its resolution and the DS's screens. */
@Composable
private fun CoreScreenRows(
    vm: AppViewModel, core: String, res: CoreOption?, first: FocusRequester?,
    focusOn: (String) -> FocusRequester?, go: (String, Screen) -> Unit,
) {
    val p = vm.player.forCore(core)
    val systems = vm.coreSystems(core)
    systems.forEachIndexed { i, sys ->
        val id = sys.id
        Section(sys.name)
        val o = remember(id, vm.emulatorTick, vm.resumeTick) { vm.launchOption(id) }
        val usual = remember(id, vm.emulatorTick, vm.resumeTick) { vm.defaultLaunchOption(id)?.id }
        OptionCard(
            title = tr("Emulator"),
            subtitle = when {
                o == null -> tr("None installed: A to see the choices")
                o.builtIn == core -> tr("What runs {0} games: built in, RetroArch's cores or another app", sys.name)
                else -> tr("{0} games run on this now, so the settings here aren't used for them", sys.name)
            },
            icon = Icons.Rounded.Memory, showCheck = false,
            requester = if (i == 0 && first != null) first else focusOn("emu-$id"),
            onClick = { go("emu-$id", Screen.Emulator(id)) },
            onDefault = { vm.resetEmulator(id) },
            trailing = { if (o == null) Tag(tr("Missing"), Palette.Error) else Tag(o.label, if (o.builtIn == core) Palette.Accent else Palette.Dim, default = o.id == usual) },
        )
        val f = p.filter(id)
        StepCard(
            tr("Shader"), f.about, Icons.Rounded.Tv, f.label, f == ScreenFilter.Sharp,
            onDefault = { vm.editSystem(id, core) { it.copy(filters = it.filters + (id to ScreenFilter.Sharp)) } },
        ) { by -> vm.editSystem(id, core) { it.copy(filters = it.filters + (id to ScreenFilter.entries.step(it.filter(id), by))) } }
        val sc = p.scaling(id)
        StepCard(
            tr("Scaling"), sc.about, Icons.Rounded.AspectRatio, sc.label, sc == Scaling.Fit,
            onDefault = { vm.editSystem(id, core) { it.copy(scalings = it.scalings + (id to Scaling.Fit)) } },
        ) { by -> vm.editSystem(id, core) { it.copy(scalings = it.scalings + (id to Scaling.entries.step(it.scaling(id), by))) } }
        val b = p.bezel(id)
        // They're drawn for the console's own picture, not a wider one.
        if (core != "wideds") StepCard(
            tr("Bezel"), b.about, Icons.Rounded.Wallpaper, b.label, b == Bezel.Off, dim = b == Bezel.Off,
            onDefault = { vm.editSystem(id, core) { it.copy(bezels = it.bezels + (id to app.deckard.data.Bezel.Off)) } },
        ) { by -> vm.editSystem(id, core) { it.copy(bezels = it.bezels + (id to Bezel.entries.step(it.bezel(id), by))) } }
    }
    if (core == "mgba" && systems.any { it.id == "gb" || it.id == "gbc" }) OptionCard(
        title = tr("Super Game Boy borders"),
        subtitle = if (p.sgbBorders) tr("The frame some Game Boy games draw around the picture") else tr("Off: no frame around Game Boy games"),
        icon = Icons.Rounded.SportsEsports, showCheck = false,
        onClick = { vm.toggleSgbBorders() },
        onDefault = { vm.playerDefault { it.copy(sgbBorders = false) } },
        trailing = { SwitchMark(p.sgbBorders, default = !p.sgbBorders) },
    )
    if (res != null) StepCard(
        tr("Resolution"), tr("How big the picture is drawn"), Icons.Rounded.HighQuality,
        app.deckard.data.CoreOptions.resolutionLabel(res), res.value == res.def,
        onDefault = { vm.setCoreOption(core, res, res.def) },
    ) { vm.setCoreOption(core, res, res.next(it)) }
    if (vm.coreOptionList(core)?.hasResolution == true) {
        val on = vm.player.resolutionToScreen
        val screen = app.deckard.data.CoreOptions.screenSize(LocalContext.current)
        OptionCard(
            title = tr("Resolution up to the screen"),
            subtitle = if (on) tr("For every emulator: choices stop at the first that fills the screen") + (screen?.let { " (${it.first}×${it.second})" } ?: "")
            else tr("Every resolution the emulator has, even past the screen's"),
            icon = Icons.Rounded.AspectRatio, showCheck = false,
            onClick = { vm.toggleResolutionToScreen() },
            onDefault = { vm.playerDefault { it.copy(resolutionToScreen = true) } },
            trailing = { SwitchMark(on, default = on) },
        )
    }
    if (core == "melondsds") {
        Section(tr("The DS's two screens"))
        StepCard(
            tr("Screen layout"), p.dsLayout.about, Icons.Rounded.ViewAgenda, p.dsLayout.label, p.dsLayout == DsLayout.Stacked,
            onDefault = { vm.editSystem("nds", vm.DS_CORE) { it.copy(dsLayout = DsLayout.Stacked) } },
        ) { by -> vm.editSystem("nds", vm.DS_CORE) { it.copy(dsLayout = DsLayout.entries.step(it.dsLayout, by)) } }
        for (slot in 1..3) {
            val layout = DsLayout.custom(slot)
            val placed = p.customScreens(slot, false) != null || p.customScreens(slot, true) != null
            OptionCard(
                title = tr("{0}: move and resize screens", layout.label),
                subtitle = (if (placed) tr("Your placement") else tr("Not placed yet")) +
                    if (p.dsLayout == layout) tr(" · in use") else tr(" · A edits it and puts it in use"),
                icon = Icons.Rounded.OpenWith, showCheck = false, requester = focusOn("ds$slot"),
                onClick = { go("ds$slot", Screen.DsLayoutEdit(slot)) },
                trailing = if (p.dsLayout == layout) { { Tag(tr("In use")) } } else null,
            )
        }
    }
}

/** An emulator's games' speed: changing it gives them their own settings. */
@Composable
private fun CoreSpeedRows(vm: AppViewModel, core: String) {
    val p = vm.player.forCore(core)
    val ff = p.keysFor(PlayerAction.FastForward)
    val rw = p.keysFor(PlayerAction.Rewind)
    Section(tr("Speed"))
    StepCard(
        tr("Fast-forward"),
        when {
            !p.fastForward -> tr("Off: its button and shortcut do nothing")
            ff.isEmpty() -> tr("No button set · choose one in Controls and shortcuts")
            p.fastForwardToggle -> tr("{0} switches it on and off", keyNames(ff))
            else -> tr("Hold {0}", keyNames(ff))
        },
        Icons.Rounded.FastForward, if (p.fastForward) "${p.fastForwardSpeed}×" else tr("Off"),
        p.fastForward && p.fastForwardSpeed == 3, dim = !p.fastForward,
        onDefault = { vm.editCore(core) { it.copy(fastForward = true, fastForwardSpeed = 3) } },
    ) { by -> vm.editCore(core) { it.stepFastForward(by) } }
    StepCard(
        tr("Fast-forward button"), if (p.fastForwardToggle) tr("Press once to start, again to stop") else tr("Fast only while it's held"),
        Icons.Rounded.TouchApp, if (p.fastForwardToggle) tr("Toggle") else tr("Hold"), !p.fastForwardToggle,
        onDefault = { vm.editCore(core) { it.copy(fastForwardToggle = false) } },
    ) { vm.editCore(core) { it.copy(fastForwardToggle = !it.fastForwardToggle) } }
    if (PlayerAction.canRewind(core)) StepCard(
        tr("Rewind"),
        when {
            !p.rewind -> tr("Off: no memory set aside for it")
            rw.isEmpty() -> tr("No button set · choose one in Controls and shortcuts")
            else -> tr("Hold {0} to go back up to 20 seconds · not in hardcore", keyNames(rw))
        },
        Icons.Rounded.FastRewind, if (p.rewind) tr("On") else tr("Off"), p.rewind, dim = !p.rewind, on = p.rewind,
        onDefault = { vm.editCore(core) { it.copy(rewind = true) } },
    ) { vm.editCore(core) { it.copy(rewind = !it.rewind) } }
}

/**
 * melonDS DS's page → Custom 1, 2 or 3: that custom DS layout, edited
 * on the whole screen without a game (placeholders stand in for the DS's
 * screens). Wide and tall views each keep their own; this edits the one the
 * device is in. Kept on leaving (B or the menu button).
 */
@Composable
fun DsLayoutEditScreen(vm: AppViewModel, slot: Int) {
    val activity = LocalContext.current as? android.app.Activity
    // The whole screen, as in a game.
    DisposableEffect(activity) {
        val c = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        c?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { c?.show(WindowInsetsCompat.Type.statusBars()) }
    }
    var size by remember { mutableStateOf(0 to 0) }
    var screens by remember { mutableStateOf<DsScreens?>(null) }
    val (w, h) = size
    val tall = h > w
    LaunchedEffect(size) {
        if (w > 0 && h > 0) screens = vm.systemSettings("nds", vm.DS_CORE).customScreens(slot, tall) ?: DsScreens.stacked(w.toFloat(), h.toFloat())
    }
    DisposableEffect(Unit) {
        onDispose { screens?.let { vm.saveDsScreens(slot, it, size.second > size.first) } }
    }
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).onSizeChanged { size = it.width to it.height }) {
        val d = screens
        if (d != null && w > 0 && h > 0) DsLayoutEditor(w.toFloat(), h.toFloat(), d, onChange = { screens = it }, preview = true)
    }
}

/** The name games show (the PSP's nickname): A opens a field for it; blank is the device's name. */
@Composable
private fun PlayerNameCard(vm: AppViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val device = remember { app.deckard.data.Together.deviceName(ctx) }
    var editing by remember { mutableStateOf(false) }
    var text by remember(vm.player.playerName) { mutableStateOf(vm.player.playerName) }
    val name = vm.player.playerName
    OptionCard(
        title = tr("Player name"),
        subtitle = if (editing) tr("Type it, then Done · empty: this device's name") else tr("The nickname PSP games show you as, and other players see"),
        icon = Icons.Rounded.Person, showCheck = false,
        onClick = { if (editing) { vm.setPlayerName(text); editing = false } else editing = true },
        trailing = { Tag(name.ifBlank { device }, if (name.isBlank()) Palette.Dim else Palette.Accent, default = name.isBlank()) },
    )
    if (editing) {
        val rq = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { rq.requestFocus() } }
        NameField(text, { text = it.take(32) }, { vm.setPlayerName(text); editing = false }, rq, label = tr("Player name"))
    }
}
