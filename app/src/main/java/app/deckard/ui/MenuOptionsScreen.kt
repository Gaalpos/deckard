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
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Timer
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
import androidx.compose.ui.unit.dp
import app.deckard.tr

/** A side menu item's icon, the same here and in the menu. */
fun menuIcon(item: MenuItem): ImageVector = when (item) {
    MenuItem.Home -> Icons.Rounded.Home
    MenuItem.Search -> Icons.Rounded.Search
    MenuItem.Library -> Icons.Rounded.Apps
    MenuItem.Favorites -> Icons.Rounded.Star
    MenuItem.Recent -> Icons.Rounded.History
    MenuItem.Achievements -> Icons.Rounded.EmojiEvents
    MenuItem.Profile -> Icons.Rounded.AccountCircle
    MenuItem.PlayTime -> Icons.Rounded.Timer
    MenuItem.Together -> Icons.Rounded.Groups
    MenuItem.Screenshots -> Icons.Rounded.PhotoLibrary
    MenuItem.Clubs -> Icons.Rounded.Forum
    MenuItem.Apps -> Icons.Rounded.Android
    MenuItem.Settings -> Icons.Rounded.Settings
    MenuItem.Power -> Icons.Rounded.PowerSettingsNew
}

/**
 * Settings → Left panel: A shows or hides an item, Y picks it up,
 * up and down move it, A, Y or B put it down.
 */
@Composable
fun MenuOptionsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    // On the cards above the list, X puts one back to its default and Y does nothing.
    var onCards by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    // Leaving with an item still picked up just puts it down.
    DisposableEffect(Unit) { onDispose { vm.menuMoving = null } }
    BackHandler(enabled = vm.menuMoving != null) { vm.menuMoving = null }
    val moving = vm.menuMoving
    val drag = remember { DragState() }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text(tr("Left panel"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Home, Library, Settings…, on Deckard's screens and over a game. Below, A shows or hides an item; Y picks it up to move it with up and down, or hold it and drag it. Favorites or Recently played stays out while it's the shelf's own row."),
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    Modifier.onFocusChanged { onCards = it.hasFocus; if (it.hasFocus) vm.menuFocus = null },
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) { LeftPanelCards(vm, first, Modifier.wrapFocus(up = last)) }
                Section(tr("What it shows"))
                vm.menuOrder.filter { it != MenuItem.Power || app.deckard.data.RetroidService.available }.forEach { item ->
                    // Keyed, so the row keeps its focus while it moves.
                    key(item) {
                        val hidden = item in vm.menuHidden
                        val isMoving = moving == item
                        OptionCard(
                            title = item.label,
                            subtitle = when {
                                drag.dragging == item -> tr("Drag it up or down, then let go")
                                isMoving -> tr("Up and down to move · A to put it down")
                                item == MenuItem.Settings -> tr("Always shown · Start opens it too")
                                item == MenuItem.Power -> tr("Turns the device off · hold A on it for 2 seconds")
                                else -> null
                            },
                            icon = menuIcon(item), showCheck = false,
                            selected = isMoving,
                            modifier = Modifier
                                .dragToReorder(item, drag, gap) { vm.moveMenuItem(item, it) }
                                .onFocusChanged { if (it.isFocused) vm.menuFocus = item }
                                .onPreviewKeyEvent { e ->
                                    if (!isMoving || e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (e.key) {
                                        Key.DirectionUp -> { vm.moveMenuItem(item, -1); true }
                                        Key.DirectionDown -> { vm.moveMenuItem(item, 1); true }
                                        Key.DirectionLeft, Key.DirectionRight -> true
                                        else -> false
                                    }
                                },
                            onClick = { if (isMoving) vm.menuMoving = null else vm.toggleMenuItem(item) },
                            trailing = {
                                when {
                                    isMoving -> Tag(tr("Moving"))
                                    else -> SwitchMark(!hidden)
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                OptionCard(
                    title = tr("Default items"),
                    subtitle = tr("Every item, in the original order"),
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    requester = last,
                    modifier = Modifier.onFocusChanged { if (it.isFocused) vm.menuFocus = null }.wrapFocus(down = first),
                    onClick = { vm.resetMenu() },
                )
                Spacer(Modifier.height(12.dp))
            }
        }
        if (moving != null) HintBar("DPad" to tr("Move it"), "A" to tr("Put down"))
        else if (onCards) HintBar("DPad" to tr("Move"), "A" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
        else HintBar("DPad" to tr("Move"), "A" to tr("Show or hide"), "Y" to tr("Pick up"), "B" to tr("Back"))
    }
}
