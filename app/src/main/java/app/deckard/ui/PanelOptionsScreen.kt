package app.deckard.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.deckard.data.GameRow
import app.deckard.data.PanelEntry
import app.deckard.data.PanelRow
import app.deckard.data.isHidden
import app.deckard.data.canHide
import app.deckard.data.panelOrder
import app.deckard.data.profileOrder
import app.deckard.tr

/** A quick settings row's icon, the same here and in the panels. */
fun panelIcon(row: PanelEntry): ImageVector = when (row) {
    PanelRow.Wifi -> Icons.Rounded.Wifi
    PanelRow.Bluetooth -> Icons.Rounded.Bluetooth
    PanelRow.Rotation -> Icons.Rounded.ScreenRotation
    PanelRow.Buttons -> Icons.Rounded.Gamepad
    PanelRow.Lights -> Icons.Rounded.Lightbulb
    PanelRow.Brightness -> Icons.Rounded.BrightnessMedium
    PanelRow.Volume -> Icons.AutoMirrored.Rounded.VolumeUp
    GameRow.Resolution -> Icons.Rounded.HighQuality
    GameRow.BlackFrames -> Icons.Rounded.Animation
    GameRow.Performance -> Icons.Rounded.Speed
    GameRow.Controls -> Icons.Rounded.Gamepad
    GameRow.Screenshot -> Icons.Rounded.PhotoCamera
    GameRow.ThisGame -> Icons.Rounded.Person
    GameRow.Speed -> Icons.Rounded.FastForward
    GameRow.Rewind -> Icons.Rounded.FastRewind
    is GameRow -> Icons.Rounded.SportsEsports
}

/**
 * Settings → Right panel: every row of the quick settings,
 * on home and in games. A shows or hides one, Y picks it up (up and down move
 * it), or hold it and drag it.
 */
@Composable
fun PanelOptionsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    // On the cards above the list, X puts one back to its default and Y does nothing.
    var onCards by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    DisposableEffect(Unit) { onDispose { vm.panelMoving = null } }
    BackHandler(enabled = vm.panelMoving != null) { vm.panelMoving = null }
    val moving = vm.panelMoving
    val drag = remember { DragState() }
    val gap = with(LocalDensity.current) { 10.dp.toPx() }
    val p = vm.player
    app.deckard.data.rememberStickLights()
    val rows: @Composable (List<PanelEntry>) -> Unit = { list ->
        list.forEachIndexed { at, row ->
            // Keyed, so the row keeps its focus while it moves.
            key(row) {
                val hidden = p.isHidden(row)
                val isMoving = moving == row
                val view = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                // The page follows it, a moment later: once it's in its new place.
                LaunchedEffect(at, isMoving) { if (isMoving) { kotlinx.coroutines.delay(32); view.bringIntoView() } }
                OptionCard(
                    title = row.label,
                    subtitle = when {
                        drag.dragging == row -> tr("Drag it up or down, then let go")
                        isMoving -> tr("Up and down to move · A to put it down")
                        row is GameRow && !row.ofProfile -> row.about + tr(" · only in games")
                        else -> row.about
                    },
                    icon = panelIcon(row), showCheck = false,
                    selected = isMoving,
                    modifier = Modifier
                        .bringIntoViewRequester(view)
                        .dragToReorder(row, drag, gap) { vm.movePanelRow(row, it) }
                        .onFocusChanged { if (it.isFocused) vm.panelFocus = row }
                        .onPreviewKeyEvent { e ->
                            if (!isMoving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionUp -> { vm.movePanelRow(row, -1); true }
                                Key.DirectionDown -> { vm.movePanelRow(row, 1); true }
                                Key.DirectionLeft, Key.DirectionRight -> true
                                else -> false
                            }
                        },
                    onClick = { if (isMoving) vm.panelMoving = null else vm.togglePanelRow(row) },
                    trailing = {
                        when {
                            isMoving -> Tag(tr("Moving"))
                            !row.canHide -> Tag(tr("Always shown"))
                            else -> SwitchMark(!hidden)
                        }
                    },
                )
            }
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Right panel"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("The quick settings, on Deckard's screens and in games. Below, A shows or hides a row; Y picks it up to move it with up and down, or hold it and drag it."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    Modifier.onFocusChanged { onCards = it.hasFocus; if (it.hasFocus) vm.panelFocus = null },
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { RightPanelCards(vm, first, Modifier.wrapFocus(up = last)) }
                Section(tr("What it shows"))
                rows(p.panelOrder)
                Section(tr("Under the Game profile, while it's on"))
                rows(p.profileOrder)
                Spacer(Modifier.height(4.dp))
                OptionCard(
                    title = tr("Default rows"),
                    subtitle = tr("Every row, shown, in the original order"),
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    requester = last,
                    modifier = Modifier.onFocusChanged { if (it.isFocused) vm.panelFocus = null }.wrapFocus(down = first),
                    onClick = { vm.resetPanelRows() },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (moving != null) HintBar("DPad" to tr("Move it"), "A" to tr("Put down"))
        else if (onCards) HintBar("DPad" to tr("Move"), "A" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
        else HintBar("DPad" to tr("Move"), "A" to tr("Show or hide"), "Y" to tr("Pick up"), "B" to tr("Back"))
    }
}
