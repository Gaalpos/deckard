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
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TouchApp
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

/** Settings → Player: fast-forward, rewind, controls, and where the screen options are. */
@Composable
fun PlayerSection(vm: AppViewModel, controlsRequester: FocusRequester? = null, openControls: () -> Unit = { vm.open(Screen.Controls) }) {
    val p = vm.player
    val ffKey = p.key(PlayerAction.FastForward)
    val rwKey = p.key(PlayerAction.Rewind)
    OptionCard(
        title = "Fast-forward",
        subtitle = when {
            ffKey == null -> "No button set · choose one in Controls"
            p.fastForwardToggle -> "${keyName(ffKey)} switches it on and off · A changes the speed"
            else -> "Hold ${keyName(ffKey)} · A changes the speed"
        },
        icon = Icons.Rounded.FastForward, showCheck = false,
        onClick = { vm.cycleFastForwardSpeed() },
        trailing = { Tag("${p.fastForwardSpeed}×") },
    )
    OptionCard(
        title = "Fast-forward button",
        subtitle = if (p.fastForwardToggle) "Press once to start, again to stop" else "Fast only while it's held",
        icon = Icons.Rounded.TouchApp, showCheck = false,
        onClick = { vm.toggleFastForwardMode() },
        trailing = { Tag(if (p.fastForwardToggle) "Toggle" else "Hold") },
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
        trailing = { Tag(if (p.rewind) "On" else "Off") },
    )
    OptionCard(
        title = "Controls and shortcuts",
        subtitle = "Which button does what, and the menu button's shortcuts",
        icon = Icons.Rounded.Gamepad, showCheck = false,
        onClick = openControls,
        requester = controlsRequester,
    )
    OptionCard(
        title = "Screen filter and scaling",
        subtitle = "Set for each system in a game's menu: Select + Start",
        icon = Icons.Rounded.AspectRatio, showCheck = false,
        onClick = {},
    )
}

/** Settings → Player → Controls: press A on a row, then the button it should be. */
@Composable
fun ControlsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    val p = vm.player
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("Controls", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "For games in the built-in player. A on a row, then press the button you want. " +
                "A button that was already used by something else swaps over. The D-pad stays the D-pad.",
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ControlsLabel("Game buttons")
                PlayerAction.entries.filter { !it.hotkey }.forEachIndexed { i, a ->
                    ControlRow(vm, a, if (i == 0) first else null)
                }
                ControlsLabel("Player")
                PlayerAction.entries.filter { it.hotkey }.forEach { ControlRow(vm, it, null) }
                ControlsLabel("Menu button shortcuts")
                Text(
                    "A press of the round menu button opens the game's menu. Hold it and press another button for these. " +
                        "X on a row takes its button away.",
                    style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
                )
                Shortcut.entries.forEach { ShortcutRow(vm, it) }
                OptionCard(
                    title = "Back to the usual buttons",
                    subtitle = if (confirmReset) "Press A again to reset every button and shortcut" else "R2 fast-forward, L2 rewind, the rest as printed",
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    enabled = p.keys.isNotEmpty() || p.shortcuts.isNotEmpty(),
                    onClick = { if (confirmReset) { confirmReset = false; vm.resetControls() } else confirmReset = true },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to "Change", "X" to "Clear shortcut", "B" to "Back")
    }
}

@Composable
private fun ControlRow(vm: AppViewModel, a: PlayerAction, requester: FocusRequester?) {
    val waiting = vm.capturing == a
    val key = vm.player.key(a)
    OptionCard(
        title = a.label,
        subtitle = when {
            waiting -> "Press the button for ${a.label}…"
            a == PlayerAction.FastForward -> "Hold for faster play"
            a == PlayerAction.Rewind -> "Hold to go back in time"
            a == PlayerAction.L2 || a == PlayerAction.R2 -> "None of the built-in systems use it"
            else -> null
        },
        icon = if (a.hotkey) Icons.Rounded.Gamepad else Icons.Rounded.SportsEsports, showCheck = false,
        requester = requester,
        onClick = { vm.startCapture(a) },
        trailing = { Tag(if (waiting) "…" else keyName(key), if (key == null && !waiting) Palette.Dim else Palette.Accent) },
    )
}

@Composable
private fun ShortcutRow(vm: AppViewModel, s: Shortcut) {
    val waiting = vm.capturingShortcut == s
    val key = vm.player.shortcutKey(s)
    OptionCard(
        title = s.label,
        subtitle = if (waiting) "Press the button to hold with the menu button…" else s.about,
        icon = Icons.Rounded.RadioButtonChecked, showCheck = false,
        modifier = Modifier.onFocusChanged { if (it.isFocused) vm.shortcutFocus = s else if (vm.shortcutFocus == s) vm.shortcutFocus = null },
        onClick = { vm.startShortcutCapture(s) },
        trailing = { Tag(if (waiting) "…" else if (key == null) "Not set" else "Menu + ${keyName(key)}", if (key == null && !waiting) Palette.Dim else Palette.Accent) },
    )
}

@Composable
private fun ControlsLabel(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}
