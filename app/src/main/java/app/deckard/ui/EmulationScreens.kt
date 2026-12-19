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
import kotlinx.coroutines.delay

/**
 * Settings → Emulation → a built-in emulator: its own settings, for every
 * game on it. A or right: the next value; left: the one before; X: back to
 * the emulator's own. Known once a game has run on it (the emulator says
 * what they are when it starts).
 */
@Composable
fun CoreOptionsScreen(vm: AppViewModel, s: Screen.CoreOptions) {
    val core = BuiltInCores.byId(s.core)
    val list = remember(s.core, vm.player) { vm.coreOptionList(s.core) }
    val basics = list?.basics(s.core).orEmpty()
    // A core with a basics list: those first, the rest on their own page (Advanced)
    val split = basics.isNotEmpty()
    val groups = when {
        list == null -> emptyList()
        split && !s.advanced -> list.basicsGrouped(s.core)
        else -> list.grouped(s.core, advanced = split)
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text((core?.name ?: s.core) + if (s.advanced) " · Advanced" else "", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "Its own settings, for every game on it. In a game, its menu has them too (Emulator settings).",
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    list == null -> Text(
                        "Start a game on ${core?.name ?: "it"} once: its settings show here from then on.",
                        style = Type.body, color = Palette.Dim,
                    )
                    groups.isEmpty() -> Text("${core?.name ?: "It"} has no settings of its own to change.", style = Type.body, color = Palette.Dim)
                }
                var firstDone = false
                if (!s.advanced) OptionCard(
                    title = "Controls",
                    subtitle = "Which button does what, for ${core?.name ?: "its"} games",
                    icon = Icons.Rounded.Gamepad, showCheck = false, requester = first.also { firstDone = true },
                    onClick = { vm.open(Screen.CoreControls(s.core)) },
                )
                if (list?.hasResolution == true && !s.advanced) {
                    val screen = app.deckard.data.CoreOptions.screenSize(androidx.compose.ui.platform.LocalContext.current)
                    OptionCard(
                        title = "Resolution up to the screen",
                        subtitle = if (vm.player.resolutionToScreen) "For every emulator: choices stop at the first that fills the screen" + (screen?.let { " (${it.first}×${it.second})" } ?: "")
                        else "Every resolution the emulator has, even past the screen's",
                        icon = Icons.Rounded.Tune, showCheck = false,
                        onClick = { vm.toggleResolutionToScreen() },
                        trailing = { Tag(if (vm.player.resolutionToScreen) "On" else "Off", if (vm.player.resolutionToScreen) Palette.Accent else Palette.Dim, default = vm.player.resolutionToScreen) },
                    )
                }
                if (s.core == "ppsspp" && !s.advanced) PlayerNameCard(vm)
                groups.forEach { (name, opts) ->
                    if (name.isNotEmpty()) Section(name)
                    opts.forEach { o ->
                        val req = if (!firstDone) first.also { firstDone = true } else null
                        OptionCard(
                            title = o.label,
                            subtitle = o.info.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
                                ?: if (o.value == o.def) "As it comes" else "As it comes: ${o.labelOf(o.def)}",
                            icon = Icons.Rounded.Tune, showCheck = false, requester = req,
                            modifier = Modifier.onPreviewKeyEvent { e ->
                                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                when (e.key.nativeKeyCode) {
                                    KeyEvent.KEYCODE_DPAD_RIGHT -> { vm.setCoreOption(s.core, o, o.next(1)); true }
                                    KeyEvent.KEYCODE_DPAD_LEFT -> { vm.setCoreOption(s.core, o, o.next(-1)); true }
                                    KeyEvent.KEYCODE_BUTTON_X -> { vm.setCoreOption(s.core, o, o.def); true }
                                    else -> false
                                }
                            },
                            onClick = { vm.setCoreOption(s.core, o, o.next(1)) },
                            onDefault = { vm.setCoreOption(s.core, o, o.def) },
                            trailing = { Tag(o.valueLabel, if (o.value == o.def) Palette.Dim else Palette.Accent, default = o.value == o.def) },
                        )
                    }
                }
                if (split && !s.advanced) OptionCard(
                    title = "Advanced settings",
                    subtitle = "${list?.grouped(s.core, advanced = true)?.sumOf { it.second.size } ?: 0} more: accuracy, timing, textures, controllers",
                    icon = Icons.Rounded.Tune, showCheck = false,
                    onClick = { vm.open(Screen.CoreOptions(s.core, advanced = true)) },
                )
                if (groups.isNotEmpty()) OptionCard(
                    title = "Back to how it comes",
                    subtitle = if (confirmReset) "Press A again: every setting here goes back" else "Every setting on this page",
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    onClick = { if (confirmReset) { confirmReset = false; vm.resetCoreOptions(s.core) } else confirmReset = true },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to "Change", "←→" to "Change", "X" to "Default", "B" to "Back")
    }
}

/**
 * Settings → Emulation → Custom 1, 2 or 3: that custom DS layout, edited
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
        if (w > 0 && h > 0) screens = vm.player.customScreens(slot, tall) ?: DsScreens.stacked(w.toFloat(), h.toFloat())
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
        title = "Player name",
        subtitle = if (editing) "Type it, then Done · empty: this device's name" else "The nickname PSP games show you as, and other players see",
        icon = Icons.Rounded.Person, showCheck = false,
        onClick = { if (editing) { vm.setPlayerName(text); editing = false } else editing = true },
        trailing = { Tag(name.ifBlank { device }, if (name.isBlank()) Palette.Dim else Palette.Accent, default = name.isBlank()) },
    )
    if (editing) {
        val rq = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { rq.requestFocus() } }
        NameField(text, { text = it.take(32) }, { vm.setPlayerName(text); editing = false }, rq, label = "Player name")
    }
}
