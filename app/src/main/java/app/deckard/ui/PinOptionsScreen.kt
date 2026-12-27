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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import app.deckard.tr

/**
 * Settings → Look → Pinned (or Start on the shelf's Pinned row): what's
 * pinned, in order, then everything else that can be. A pins or unpins,
 * Y picks a pin up, up and down move it, A, Y or B put it down.
 */
@Composable
fun PinOptionsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    // The first row also answers to [first] (wrap-around from the bottom).
    DisposableEffect(Unit) { onDispose { vm.pinMoving = null } }
    BackHandler(enabled = vm.pinMoving != null) { vm.pinMoving = null }
    val all = vm.pinnable
    val byKey = all.associateBy { it.key }
    val pinned = vm.pinKeys.mapNotNull { byKey[it] }
    val rest = all.filter { it.key !in vm.pinKeys }
    val moving = vm.pinMoving
    // Focus by position: after pinning or unpinning it stays where it was (the next item slides in),
    // after a move it follows the moved pin.
    val count = pinned.size + rest.size
    val rowReq = remember(count) { List(count) { FocusRequester() } }
    var refocus by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(vm.pinKeys) {
        refocus?.let { i -> rowReq.getOrNull(i.coerceIn(0, count - 1))?.let { requestFocusWhenReady(it) } }
        refocus = null
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Pinned"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("The shelf's Pinned row: collections, systems and parts of Deckard you want a press away. A pins or unpins; Y picks a pin up to move it with up and down."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val rows = pinned + rest
                rows.forEachIndexed { i, pin ->
                    if (i == 0 && pinned.isNotEmpty()) PinSection(tr("On the shelf"))
                    if (i == pinned.size) PinSection(if (pinned.isEmpty()) tr("Nothing pinned yet: pick from these") else tr("Add"))
                    run {
                        val isPinned = i < pinned.size
                        val isMoving = moving == pin.key
                        OptionCard(
                            title = pin.title,
                            subtitle = if (isMoving) tr("Up and down to move · A to put it down") else pin.detail,
                            icon = pinIcon(pin), system = pin.item?.system?.system, showCheck = false,
                            selected = isMoving,
                            requester = rowReq[i],
                            modifier = Modifier
                                .onFocusChanged { if (it.isFocused) vm.pinFocus = pin.key }
                                .onPreviewKeyEvent { e ->
                                    if (!isMoving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionUp -> { refocus = (i - 1).coerceAtLeast(0); vm.movePin(pin.key, -1); true }
                                        Key.DirectionDown -> { refocus = (i + 1).coerceAtMost(pinned.size - 1); vm.movePin(pin.key, 1); true }
                                        Key.DirectionLeft, Key.DirectionRight -> true
                                        else -> false
                                    }
                                }
                                .then(if (i == 0) Modifier.focusRequester(first).wrapFocus(up = last) else Modifier),
                            onClick = {
                                if (isMoving) vm.pinMoving = null
                                // Pinning adds a row above (on the shelf), so the next item is one further down;
                                // unpinning takes this row out, so the next pin slides into its place.
                                else { refocus = if (isPinned) i else i + 1; vm.togglePin(pin.key) }
                            },
                            trailing = {
                                when {
                                    isMoving -> Tag(tr("Moving"))
                                    isPinned -> Tag(tr("Pinned"))
                                    else -> Tag(tr("Pin"), Palette.Dim)
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                OptionCard(
                    title = tr("Default pins"),
                    subtitle = tr("Achievements, Play time and All games"),
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    requester = last,
                    modifier = Modifier.onFocusChanged { if (it.isFocused) vm.pinFocus = null }.wrapFocus(down = first),
                    onClick = { vm.resetPins() },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (moving != null) HintBar("DPad" to tr("Move it"), "A" to tr("Put down"))
        else if (pinned.isNotEmpty()) HintBar("DPad" to tr("Move"), "A" to "Pin/Unpin", "Y" to tr("Pick up"), "B" to tr("Back"))
        else HintBar("DPad" to tr("Move"), "A" to tr("Pin"), "B" to tr("Back"))
    }
}

@Composable
private fun PinSection(title: String) {
    Text(title.uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
}
