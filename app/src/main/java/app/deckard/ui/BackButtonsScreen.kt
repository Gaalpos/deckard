package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.deckard.data.BackButtons
import app.deckard.data.BackTarget
import app.deckard.data.PlayerAction
import app.deckard.data.Shortcut
import app.deckard.tr

@Composable
private fun ColumnScope.Page(title: String, about: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
    Text(
        about, style = Type.body, color = Palette.Dim,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
    )
    // The title stays put; the rows scroll, centered like the rest of Settings.
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** Settings → Emulation → Back buttons: the ones added, and adding one by pressing it. */
@Composable
fun BackButtonsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val buttons = vm.player.backButtons
    LaunchedEffect(buttons.size) { requestFocusWhenReady(first) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
            Page(
                tr("Back buttons and combinations"),
                tr("Add a button by pressing it, then choose what it does in every game in the built-in player: one game button, several at once (L + R), or a shortcut without holding the menu button."),
            ) {
                OptionCard(
                    title = tr("Add a back button"),
                    subtitle = if (vm.capturingBack && !vm.capturingAny) tr("Press it now…") else vm.backNote?.takeIf { !vm.capturingAny } ?: tr("For handhelds and pads with extra buttons: A, then press the button"),
                    icon = Icons.Rounded.Add, showCheck = false, requester = first,
                    onClick = { vm.startBackCapture() },
                    trailing = { if (vm.capturingBack && !vm.capturingAny) Tag("…") },
                )
                OptionCard(
                    title = tr("Combination on an ordinary button"),
                    subtitle = if (vm.capturingBack && vm.capturingAny) tr("Press it now…") else vm.backNote?.takeIf { vm.capturingAny }
                        ?: tr("R2 as L + R, say: in games it then does only that"),
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    onClick = { vm.startBackCapture(any = true) },
                    trailing = { if (vm.capturingBack && vm.capturingAny) Tag("…") },
                )
                buttons.forEach { (code, target) ->
                    key(code) {
                        OptionCard(
                            title = BackButtons.name(code),
                            subtitle = tr("A to change what it does · X to forget it"),
                            icon = Icons.Rounded.Gamepad, showCheck = false,
                            onClick = { vm.open(Screen.BackButtonPick(code)) },
                            onDefault = { vm.forgetBackButton(code) },
                            trailing = { if (target == null) Tag(tr("Nothing"), Palette.Dim) else Tag(target.label) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (buttons.isEmpty()) HintBar("A" to tr("Select"), "B" to tr("Back"))
        else HintBar("A" to tr("Select"), "X" to tr("Forget"), "B" to tr("Back"))
    }
}

/** What one back button does. */
@Composable
fun BackButtonPickScreen(vm: AppViewModel, code: Int) {
    val chosen = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(chosen) }
    val now = vm.player.backButtons[code]
    // Where the focus starts: on what it did when the page opened.
    val opened = remember { now }
    val start = (opened as? BackTarget.Buttons)?.actions?.first()
    fun pick(t: BackTarget?) { vm.setBackButton(code, t); vm.back() }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.weight(1f).fillMaxWidth()) {
            Page(BackButtons.name(code), tr("In games it presses: {0}. A adds a game button or takes it off; all of them are pressed together.", now?.label ?: tr("nothing"))) {
                OptionCard(tr("Nothing"), { pick(null) }, icon = Icons.Rounded.Block, selected = now == null, requester = if (opened == null) chosen else null)
                Text(tr("GAME BUTTONS"), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp))
                PlayerAction.entries.filter { !it.hotkey }.forEach { a ->
                    val on = a in (now as? BackTarget.Buttons)?.actions.orEmpty()
                    OptionCard(
                        a.label, { vm.setBackButton(code, BackTarget.toggled(now, a)) }, icon = Icons.Rounded.SportsEsports, selected = on,
                        requester = if (a == start) chosen else null,
                    )
                }
                Text(tr("SHORTCUTS"), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp))
                Shortcut.entries.forEach { s ->
                    val t = BackTarget.Direct(s)
                    OptionCard(
                        s.label, { pick(t) }, subtitle = if (s == Shortcut.Rewind) tr("While it's held") else s.about,
                        icon = Icons.Rounded.RadioButtonChecked, selected = now == t, requester = if (opened == t) chosen else null,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Choose"), "B" to tr("Done"))
    }
}
