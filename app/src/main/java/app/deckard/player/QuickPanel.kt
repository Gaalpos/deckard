package app.deckard.player

import androidx.compose.ui.focus.onFocusChanged
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.deckard.data.Bezel
import app.deckard.data.panelOrder
import app.deckard.data.profileOrder
import app.deckard.data.isHidden
import app.deckard.data.Scaling
import app.deckard.data.ScreenFilter
import app.deckard.data.DsLayout
import app.deckard.data.PlayerAction
import app.deckard.data.keyNames
import app.deckard.data.Shortcut
import app.deckard.data.step
import app.deckard.data.keyName
import app.deckard.tr
import app.deckard.ui.FocusCard
import app.deckard.ui.HintBar
import app.deckard.ui.OptionCard
import app.deckard.ui.Palette
import app.deckard.ui.Tag
import app.deckard.ui.Type
import app.deckard.ui.frosted
import app.deckard.ui.glassEdge
import app.deckard.ui.requestFocusWhenReady
import kotlinx.coroutines.delay

/**
 * The quick settings: a panel on the right over the paused game, like
 * SteamOS's quick access menu. The device's Wi-Fi, Bluetooth, brightness and
 * volume, then the Game profile switch and, while it's on, the game's own
 * settings under it.
 */
@Composable
internal fun QuickPanel(a: PlayerActivity) {
    Box(Modifier.fillMaxSize()) {
        // The game stays in view on the left; a touch there closes the panel. Beside the menu, that's the menu.
        if (!a.menuOpen) Box(
            Modifier.fillMaxSize().background(app.deckard.ui.Glass.dim(0.35f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { a.closePanel() },
        )
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.5f).widthIn(min = 300.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                .frosted(a.behind)
                .background(app.deckard.ui.Glass.panel(blurred = a.behind != null))
                .glassEdge(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalPanelLeft provides if (a.menuOpen) { { a.menuFirst?.let { runCatching { it.requestFocus() } }; Unit } } else null,
                // Half of a small screen has no room for a setting's name and its value side by side.
                app.deckard.ui.LocalNarrow provides
                    (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 2 < 400),
            ) {
                when {
                    a.panelCustom -> a.customKeys?.let { CustomPickPage(a, it) } ?: CustomPage(a)
                    a.panelControls -> ControlsPage(a)
                    a.panelCore -> CorePage(a)
                    a.cheats.page != null -> CheatsPage(a)
                    a.panelSlots != null -> SlotsPage(a, a.panelSlots == true)
                    a.panelSaves -> SavesPage(a)
                    a.panelAch -> AchievementsPage(a)
                    a.panelLights -> LightsPage(a)
                    else -> MainPage(a)
                }
            }
        }
    }
}

/**
 * Beside a menu: what left on the panel's left edge does (go to the menu).
 * Rows and the first tile of a row use it; sliders keep left for themselves.
 */
internal val LocalPanelLeft = androidx.compose.runtime.compositionLocalOf<(() -> Unit)?> { null }

/** Left with the panel beside a menu: to the menu. */
@Composable
internal fun Modifier.leftToMenu(): Modifier {
    val toMenu = LocalPanelLeft.current ?: return this
    return onPreviewKeyEvent {
        if (it.key.nativeKeyCode != KeyEvent.KEYCODE_DPAD_LEFT) false
        else { if (it.type == KeyEventType.KeyDown) toMenu(); true }
    }
}

/** One of the panel's buttons, drawn as a list row or a tile. */
internal class PanelItem(
    val title: String,
    val tile: String,
    val value: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    /** Shown lit as a tile: on. */
    val lit: Boolean = false,
    val dim: Boolean = false,
    /** [value] as a tile has room for it. */
    val tileValue: String = value,
    /** [value] is the default one: shown with "(default)". */
    val isDefault: Boolean = false,
    /** X: back to the default. */
    val onDefault: (() -> Unit)? = null,
    /** Right and left on its row: the next value and the one before (beside a menu, left goes there). */
    val step: ((Int) -> Unit)? = null,
    /** Just on or off: in the list, a switch instead of [value]. */
    val on: Boolean? = null,
)

@Composable
private fun ColumnScope.MainPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    // Beside the menu, it takes focus only when it was asked for (R1, or the shortcut).
    LaunchedEffect(Unit) { if (!a.menuOpen || a.startSide == 1) requestFocusWhenReady(first) }
    androidx.compose.runtime.DisposableEffect(first) {
        a.panelFirst = first
        onDispose { if (a.panelFirst === first) a.panelFirst = null }
    }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    val s = a.settings
    val tiles = s.panelTiles
    // The panel is half the screen (see QuickPanel).
    val columns = tileColumns(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp / 2)

    val wifi = PanelItem("Wi-Fi", "Wi-Fi", a.wifiState, a.wifiState, Icons.Rounded.Wifi, { a.openWifi() }, lit = a.wifiState != tr("Off"))
    val bluetooth = PanelItem(
        "Bluetooth", "Bluetooth", a.bluetoothState, a.bluetoothState + tr(" · A opens its settings"),
        Icons.Rounded.Bluetooth, { a.openBluetooth() }, lit = a.bluetoothState == tr("On"),
    )
    val rotation = PanelItem(
        tr("Rotation"), tr("Rotation"), if (a.autoRotate) tr("On") else tr("Off"),
        if (a.autoRotate) tr("Android's auto-rotate: the screen turns with the device") else tr("Android's auto-rotate is off"),
        Icons.Rounded.ScreenRotation, { a.toggleRotation() }, on = a.autoRotate, lit = a.autoRotate, dim = !a.autoRotate,
    )
    val profile = PanelItem(
        tr("Game profile"), tr("Game profile"), if (a.profileOn) tr("On") else tr("Off"),
        when {
            a.profileOn -> tr("This game plays with its own settings")
            a.coreProfileOn -> tr("Off: it plays like every {0} game. A gives it its own settings", a.coreName)
            else -> tr("Off: it plays like every game. A gives it its own settings")
        },
        Icons.Rounded.Person, { a.toggleProfile() }, on = a.profileOn, lit = a.profileOn, dim = !a.profileOn,
    )
    val system = app.deckard.data.rememberControllerStyle()
    val buttons = if (system.available) PanelItem(
        tr("Button layout"), tr("Button layout"), system.style.label, app.deckard.data.ControllerStyle.ABOUT,
        Icons.Rounded.Gamepad, { system.toggle() }, lit = system.style == app.deckard.data.ControllerStyle.Style.Xbox,
        dim = system.style != app.deckard.data.ControllerStyle.Style.Xbox,
    ) else PanelItem(
        tr("Button layout"), tr("Button layout"), if (a.settings.xboxLayout) "Xbox" else "Retro",
        if (a.settings.xboxLayout) app.deckard.data.ButtonSwap.ABOUT_XBOX else app.deckard.data.ButtonSwap.ABOUT_RETRO,
        Icons.Rounded.Gamepad, { a.toggleXboxLayout() }, lit = a.settings.xboxLayout, dim = !a.settings.xboxLayout,
        isDefault = !a.settings.xboxLayout, onDefault = { if (a.settings.xboxLayout) a.toggleXboxLayout() },
    )
    val sticks = app.deckard.data.rememberStickLights()
    val lights = PanelItem(
        tr("Joystick lights"), tr("Stick lights"),
        if (!sticks.state.on) tr("Off") else if (sticks.effect == app.deckard.data.StickLights.Effect.Steady) sticks.state.colorName else sticks.effect.label,
        if (s.lights != null) tr("Only for this game") else tr("On or off, effect, brightness and colors"),
        Icons.Rounded.Lightbulb, { a.panelLights = true }, lit = sticks.state.on, dim = !sticks.state.on,
        onDefault = if (s.lights == null) null else { { a.change { it.copy(lights = null) } } },
    )
    // The emulator's own, so for every game on it: with or without a game profile.
    LaunchedEffect(Unit) { a.readCoreOptions() }
    val resolution = a.coreOptions.resolution?.takeIf { !s.isHidden(app.deckard.data.GameRow.Resolution) }?.let { o ->
        val console = app.deckard.player.BuiltInCores.byId(a.coreId)?.plays ?: a.coreName
        PanelItem(
            tr("Resolution"), tr("Resolution"), app.deckard.data.CoreOptions.resolutionLabel(o),
            tr("For every {0} game", console) + if (o.key.startsWith("mupen64plus")) tr(" · from the next start") else "",
            Icons.Rounded.HighQuality, { a.cycleCoreOption(o) }, tileValue = app.deckard.data.CoreOptions.resolutionLabel(o).substringAfter(" · "),
            isDefault = o.value == o.def, onDefault = { if (o.value != o.def) a.cycleCoreOptionTo(o, o.def) },
        )
    }
    // How the game is running: every game's too.
    val perf = if (s.isHidden(app.deckard.data.GameRow.Performance)) emptyList() else listOfNotNull(
        PanelItem(
            tr("Performance overlay"), tr("Performance overlay"), if (s.perfOverlay) tr("Shown") else tr("Hidden"),
            if (s.perfOverlay) tr("Shown in a corner while you play") else tr("Frames per second and more while you play"),
            Icons.Rounded.Speed, { a.changePerf { it.copy(perfOverlay = !it.perfOverlay) } }, on = s.perfOverlay, lit = s.perfOverlay, dim = !s.perfOverlay,
            step = { a.changePerf { it.copy(perfOverlay = !it.perfOverlay) } },
            isDefault = !s.perfOverlay, onDefault = { a.changePerf { it.copy(perfOverlay = false) } },
        ),
        if (!s.perfOverlay) null else PanelItem(
            tr("Overlay detail"), tr("Detail"), s.perfLevel.label, s.perfLevel.about,
            Icons.Rounded.Tune, { a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.entries.step(it.perfLevel, 1)) } },
            step = { by -> a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.entries.step(it.perfLevel, by)) } },
            isDefault = s.perfLevel == app.deckard.data.PerfLevel.Fps, onDefault = { a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.Fps) } },
        ),
        if (!s.perfOverlay) null else PanelItem(
            tr("Overlay position"), tr("Position"), if (s.perfRight) tr("Top right") else tr("Top left"), tr("The corner it's in, for every game"),
            Icons.Rounded.PictureInPictureAlt, { a.changePerf { it.copy(perfRight = !it.perfRight) } },
            step = { a.changePerf { it.copy(perfRight = !it.perfRight) } },
            isDefault = !s.perfRight, onDefault = { a.changePerf { it.copy(perfRight = false) } },
        ),
    )
    val blackFit = remember { a.blackFramesFit }
    val black = if (s.isHidden(app.deckard.data.GameRow.BlackFrames) || a.blackFramesMode == null) null else PanelItem(
        tr("Black frame insertion"), tr("Black frames"), if (!s.blackFrames) tr("Off") else if (blackFit) tr("On") else tr("Not at 50 Hz"),
        if (blackFit) app.deckard.data.BlackFrames.ABOUT else app.deckard.data.BlackFrames.NOT_AT_50,
        Icons.Rounded.Animation, { a.changePerf { it.copy(blackFrames = !it.blackFrames) } }, on = s.blackFrames.takeIf { !it || blackFit }, lit = s.blackFrames, dim = !s.blackFrames,
        step = { a.changePerf { it.copy(blackFrames = !it.blackFrames) } },
        isDefault = !s.blackFrames, onDefault = { a.changePerf { it.copy(blackFrames = false) } },
    )
    // One place for the buttons, with a game profile or without: whose they are, the page says.
    val controls = if (s.isHidden(app.deckard.data.GameRow.Controls)) null else controlsItem(a)
    val shot = PanelItem(
        tr("Screenshot"), tr("Screenshot"), "", tr("Closes this and takes one of the game"),
        Icons.Rounded.PhotoCamera, { a.screenshotFromPanel() },
    )
    // The game profile's settings, in the order chosen in Settings → Right panel.
    val inProfile = buildList {
        screenItems(a).forEach { (row, item) -> if (!s.isHidden(row)) add(row to item) }
        if (!s.isHidden(app.deckard.data.GameRow.Speed)) add(app.deckard.data.GameRow.Speed to PanelItem(
            tr("Fast-forward"), tr("Speed"), if (s.fastForward) "${s.fastForwardSpeed}×" else tr("Off"),
            if (s.fastForward) tr("Speed while it's on") else tr("Off: its button and shortcut do nothing"),
            Icons.Rounded.FastForward, { a.cycleFastForward() }, lit = s.fastForward, dim = !s.fastForward,
            isDefault = s.fastForward && s.fastForwardSpeed == 3,
            onDefault = { a.change { it.copy(fastForward = true, fastForwardSpeed = 3) } },
        ))
        if (!s.isHidden(app.deckard.data.GameRow.Rewind) && PlayerAction.canRewind(a.coreId)) add(app.deckard.data.GameRow.Rewind to PanelItem(
            tr("Rewind"), tr("Rewind"), if (s.rewind) tr("On") else tr("Off"),
            if (s.rewind) tr("Hold {0} to go back · not in hardcore", keyNames(s.keysFor(PlayerAction.Rewind))) else tr("Off"),
            Icons.Rounded.FastRewind, { a.toggleRewind() }, on = s.rewind, lit = s.rewind, dim = !s.rewind,
            isDefault = s.rewind, onDefault = { if (!s.rewind) a.toggleRewind() },
        ))
    }
    val game = buildList {
        val order = s.profileOrder
        addAll(inProfile.sortedBy { (row, _) -> order.indexOf(row) }.map { it.second })
        // Start again: copied from the settings it would play with without a profile.
        val from = if (a.coreProfileOn) tr("{0} games'", a.coreName) else tr("every game's")
        add(PanelItem(
            tr("Start again from {0}", from), tr("Start again"), if (confirmReset) tr("A again") else "",
            if (confirmReset) tr("Press A again: this game's settings become a copy of {0}", from) else tr("This game's settings, copied from {0}", from),
            Icons.Rounded.RestartAlt,
            { if (confirmReset) { confirmReset = false; a.resetProfile() } else confirmReset = true },
        ))
    }

    Text(
        a.title, style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 6.dp),
    )
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The first row showing takes the focus. (Load a save is in the game's menu, by Save state and Load state.)
        // As Settings → Right panel orders them: always here, whether the profile is on or not.
        val order = s.panelOrder.filter { !s.isHidden(it) }
        PanelRows(
            order, tiles, columns, first,
            item = {
                when (it) {
                    app.deckard.data.PanelRow.Wifi -> listOf(wifi)
                    app.deckard.data.PanelRow.Bluetooth -> listOf(bluetooth)
                    app.deckard.data.PanelRow.Rotation -> listOf(rotation)
                    app.deckard.data.PanelRow.Buttons -> listOf(buttons)
                    app.deckard.data.PanelRow.Lights -> listOf(lights)
                    app.deckard.data.PanelRow.Brightness, app.deckard.data.PanelRow.Volume, app.deckard.data.GameRow.ThisGame -> null
                    app.deckard.data.GameRow.Resolution -> listOfNotNull(resolution)
                    app.deckard.data.GameRow.BlackFrames -> listOfNotNull(black)
                    app.deckard.data.GameRow.Performance -> perf
                    app.deckard.data.GameRow.Controls -> listOfNotNull(controls)
                    app.deckard.data.GameRow.Screenshot -> listOf(shot)
                    is app.deckard.data.GameRow -> emptyList()   // the profile's, under its switch
                }
            },
        ) { row, rq ->
            if (row == app.deckard.data.GameRow.ThisGame) {
                // A whole row with a switch, tiles or not, and right under it the settings it brings out.
                androidx.compose.runtime.CompositionLocalProvider(app.deckard.ui.LocalNarrow provides false) {
                    OptionCard(
                        profile.title, profile.onClick, subtitle = profile.subtitle, icon = profile.icon,
                        showCheck = false, compact = true, requester = rq, modifier = Modifier.leftToMenu(),
                        trailing = { app.deckard.ui.SwitchMark(a.profileOn) },
                    )
                }
                // They show only with the profile on: they can't be mistaken for every game's.
                if (a.profileOn) {
                    ProfileNote(a.title)
                    if (tiles) game.chunked(columns).forEach { TileRow(it, columns, null) }
                    else game.forEach { ListRow(it, null) }
                    // A line where they end, with other rows after them.
                    if (row != order.last()) androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).height(2.dp).background(Palette.Accent.copy(alpha = 0.5f)),
                    )
                }
            } else if (row == app.deckard.data.PanelRow.Brightness) SliderCard(
                tr("Brightness"), Icons.Rounded.BrightnessMedium,
                value = a.shownBrightness ?: a.systemBrightness,
                valueLabel = a.shownBrightness?.let { "${Math.round(it * 100)}%" } ?: tr("System (default)"),
                subtitle = when {
                    s.gameBrightness != null -> tr("Only for this game · A as in every game")
                    a.profileOn -> tr("As in every game")
                    else -> tr("While playing, every game") + if (s.brightness == null) tr(" · follows the system's") else tr(" · A follows the system's")
                },
                onStep = { a.stepBrightness(it) },
                onSet = { a.setBrightness(it) },
                onClick = { a.followSystemBrightness() },
                requester = rq,
            ) else SliderCard(
                tr("Volume"), Icons.AutoMirrored.Rounded.VolumeUp,
                value = if (a.volumeMax > 0) a.volume.toFloat() / a.volumeMax else 0f,
                valueLabel = if (a.volumeMax > 0) "${a.volume * 100 / a.volumeMax}%" else "",
                subtitle = when {
                    !a.profileOn -> tr("For every app")
                    !a.ownVolumeFits -> tr("For every app · this game's own is for the speaker")
                    s.gameVolume != null -> tr("Only for this game · A as in every game")
                    else -> tr("As in every game")
                },
                onClick = { a.usualVolume() }, onDefault = { a.usualVolume() },
                onStep = { a.changeVolume(a.volume + it) },
                onSet = { a.changeVolume(Math.round(it * a.volumeMax)) },
                requester = rq,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    if (a.menuOpen) HintBar("A" to tr("Change"), "X" to tr("Default"), "L1" to tr("Menu"), "B" to tr("Close"))
    else HintBar("A" to tr("Change"), "←→" to tr("Adjust"), "X" to tr("Default"), "B" to tr("Close"))
}

/** How the game looks: the same rows in a game's profile and on its emulator's page. */
private fun screenItems(a: PlayerActivity): List<Pair<app.deckard.data.GameRow, PanelItem>> = buildList {
    if (a.isDs) {
        add(app.deckard.data.GameRow.DsLayout to PanelItem(
            tr("Screen layout"), tr("Layout"), a.dsLayout.label, a.dsLayout.about, Icons.Rounded.ViewAgenda, { a.cycleDsLayout() }, step = { a.cycleDsLayout(it) },
            isDefault = a.dsLayout == DsLayout.Stacked, onDefault = { a.change { it.copy(dsLayout = DsLayout.Stacked) } },
        ))
        add(app.deckard.data.GameRow.DsMove to PanelItem(
            tr("Move and resize screens"), tr("Move screens"), "",
            if (a.dsLayout.isCustom) tr("Where {0} puts them", a.dsLayout.label) else tr("Switches to Custom 1"),
            Icons.Rounded.OpenWith, { a.editScreens() },
        ))
    }
    add(app.deckard.data.GameRow.Shader to PanelItem(
        tr("Shader"), tr("Shader"), a.filter.label, a.filter.about, Icons.Rounded.Tv, { a.cycleFilter() }, step = { a.cycleFilter(it) },
        isDefault = a.filter == ScreenFilter.Sharp, onDefault = { val sys = a.system; a.change { it.copy(filters = it.filters + (sys to ScreenFilter.Sharp)) } },
    ))
    add(app.deckard.data.GameRow.Scaling to PanelItem(
        tr("Scaling"), tr("Scaling"), a.scaling.label,
        if (a.isDs && a.dsLayout.isCustom) tr("Not for the custom layouts") else a.scaling.about,
        Icons.Rounded.AspectRatio, { a.cycleScaling() }, step = { a.cycleScaling(it) },
        isDefault = a.scaling == Scaling.Fit, onDefault = { val sys = a.system; a.change { it.copy(scalings = it.scalings + (sys to Scaling.Fit)) } },
    ))
    if (a.coreId != "wideds") add(app.deckard.data.GameRow.Bezel to PanelItem(
        tr("Bezel"), tr("Bezel"), a.bezel.label, a.bezelNote.ifEmpty { a.bezel.about },
        Icons.Rounded.Wallpaper, { a.cycleBezel() }, step = { a.cycleBezel(it) }, lit = a.bezel != Bezel.Off, dim = a.bezel == Bezel.Off,
        isDefault = a.bezel == Bezel.Off, onDefault = { val sys = a.system; a.change { it.copy(bezels = it.bezels + (sys to app.deckard.data.Bezel.Off)) } },
    ))
}

@Composable
private fun ScreenRows(a: PlayerActivity, first: FocusRequester?) =
    screenItems(a).forEachIndexed { i, (_, item) -> ListRow(item, if (i == 0) first else null) }

/** The joystick lights: everything about them. */
@Composable
private fun ColumnScope.LightsPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    androidx.compose.runtime.DisposableEffect(first) {
        a.panelFirst = first
        onDispose { if (a.panelFirst === first) a.panelFirst = null }
    }
    val sticks = app.deckard.data.rememberStickLights()
    PanelHeader(tr("Joystick lights"), if (a.profileOn) tr("Game profile · only for this game") else tr("The joysticks show each change as you make it"))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        app.deckard.ui.StickLightRows(sticks, first, roomy = false)
        if (a.profileOn) {
            val mine = a.settings.lights != null
            OptionCard(
                tr("As in every game"), { a.change { it.copy(lights = null) } },
                subtitle = if (mine) tr("Back to your usual lights: this game has its own") else tr("Your usual lights. Change anything above and this game keeps its own"),
                icon = Icons.Rounded.RestartAlt, compact = true, selected = !mine,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("Choose"), "←→" to tr("Adjust"), "B" to tr("Back"))
}

/** Above a game profile's settings: whose they are. */
@Composable
private fun ProfileNote(title: String) {
    Text(
        tr("These settings are only for {0}. Other games don't change.", title),
        style = Type.body, color = Palette.Text,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Palette.Accent.copy(alpha = 0.16f)).padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
internal fun ListRow(item: PanelItem, requester: FocusRequester? = null) {
    OptionCard(
        item.title, item.onClick, subtitle = item.subtitle,
        icon = item.icon, showCheck = false, compact = true, requester = requester,
        modifier = Modifier.leftToMenu().then(item.step?.let { step ->
            Modifier.onPreviewKeyEvent { e ->
                val by = when (e.key.nativeKeyCode) { KeyEvent.KEYCODE_DPAD_RIGHT -> 1; KeyEvent.KEYCODE_DPAD_LEFT -> -1; else -> return@onPreviewKeyEvent false }
                if (e.type == KeyEventType.KeyDown) step(by)
                true
            }
        } ?: Modifier),
        onDefault = item.onDefault,
        trailing = if (item.on != null) { { app.deckard.ui.SwitchMark(item.on, default = item.isDefault) } } else if (item.value.isEmpty() || item.subtitle.startsWith(item.value)) null else {
            { Tag(item.value, if (item.dim) Palette.Dim else Palette.Accent, default = item.isDefault) }
        },
    )
}

/** How many tiles fit side by side in a panel [width] wide: three, or two in a narrow one. */
internal fun tileColumns(width: androidx.compose.ui.unit.Dp) = if (width >= 400.dp) 3 else 2

/** Up to [columns] tiles side by side, all as tall as the tallest. */
@Composable
internal fun TileRow(items: List<PanelItem>, columns: Int, firstRequester: FocusRequester? = null) {
    Row(
        Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { i, item ->
            FocusCard(
                item.onClick,
                Modifier.weight(1f).fillMaxHeight().heightIn(min = app.deckard.ui.TILE_HEIGHT)
                    .then(if (i == 0) Modifier.leftToMenu() else Modifier)
                    .then(item.onDefault?.let { d -> Modifier.onX(d) } ?: Modifier),
                requester = if (i == 0) firstRequester else null,
                selected = item.lit, focus = 24.dp,
                padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 9.dp, vertical = 6.dp),
            ) {
                app.deckard.ui.TileContent(
                    item.icon, item.tile,
                    listOfNotNull(
                        item.tileValue.takeIf { it.isNotEmpty() }?.let { it to if (item.lit) Palette.Accent else Palette.Dim },
                        if (item.isDefault) tr(" (default)").trim() to Palette.Dim else null,
                    ),
                    tint = if (item.lit) Palette.Accent else Palette.Dim,
                )
            }
        }
        repeat(columns - items.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * The quick settings' rows in the chosen order: [item] gives a row's buttons
 * (none if it isn't for this game; null for the wide ones, which [wide] draws). As tiles, the
 * buttons between two wide rows go [columns] to a row. [first] is the top one's.
 */
@Composable
internal fun <T : app.deckard.data.PanelEntry> PanelRows(
    rows: List<T>,
    tiles: Boolean,
    columns: Int,
    first: FocusRequester?,
    item: (T) -> List<PanelItem>?,
    wide: @Composable (T, FocusRequester?) -> Unit,
) {
    val blocks = buildList<Any> {
        var run = mutableListOf<PanelItem>()
        fun flush() { run.chunked(columns).forEach { add(it) }; run = mutableListOf() }
        for (r in rows) {
            val it = item(r)
            when {
                it == null -> { flush(); add(r) }
                tiles -> run.addAll(it)
                else -> addAll(it)
            }
        }
        flush()
    }
    blocks.forEachIndexed { i, b ->
        val rq = if (i == 0) first else null
        @Suppress("UNCHECKED_CAST")
        when (b) {
            is List<*> -> TileRow(b as List<PanelItem>, columns, rq)
            is PanelItem -> ListRow(b, rq)
            else -> wide(b as T, rq)
        }
    }
}

/** The panel's button for [ControlsPage], which has the custom shortcuts too. */
private fun controlsItem(a: PlayerActivity, before: () -> Unit = {}) = PanelItem(
    tr("Controls and shortcuts"), tr("Controls"), "",
    if (a.profileOn) tr("Which button does what in this game") else tr("Which button does what in {0} games", a.coreName),
    Icons.Rounded.Gamepad, { before(); a.panelControls = true },
)

private fun customScope(a: PlayerActivity) = if (a.profileOn) tr("Game profile · only for this game") else tr("For {0} games", a.coreName)

/** The shortcuts someone made: a button, or several held together, and what it does instead. */
@Composable
private fun ColumnScope.CustomPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    val custom = a.settings.custom
    LaunchedEffect(custom.size) { requestFocusWhenReady(first) }
    PanelHeader(tr("Custom shortcuts"), customScope(a))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OptionCard(
            tr("New shortcut"), { a.captureCustom() },
            subtitle = when {
                !a.capturingCustom -> tr("A, then press a button, or hold several together")
                a.customHeld.isEmpty() -> tr("Press it now, or hold several together…")
                else -> tr("{0} · let go to choose what it does", app.deckard.data.BackButtons.names(a.customHeld))
            },
            icon = Icons.Rounded.Add, showCheck = false, compact = true, requester = first,
        )
        custom.forEach { (keys, does) ->
            androidx.compose.runtime.key(keys) {
                OptionCard(
                    app.deckard.data.BackButtons.names(keys), { a.customKeys = keys },
                    subtitle = tr("A changes or deletes it · X deletes it"),
                    icon = Icons.Rounded.Bolt, showCheck = false, compact = true,
                    modifier = Modifier.onX { a.forgetCustom(keys) },
                    trailing = { if (does == null) Tag(tr("Nothing"), Palette.Dim) else Tag(does.labelOn(a.coreId)) },
                )
            }
        }
        if (custom.isEmpty()) Text(
            tr("Say, R2 presses L + R, or Select + X saves the state. While you play, the buttons then do only that."),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    if (custom.isEmpty()) HintBar("A" to tr("Choose"), "B" to tr("Back"))
    else HintBar("A" to tr("Change"), "X" to tr("Delete"), "B" to tr("Back"))
}

/** What the shortcut on [keys] does: game buttons, all pressed together, or one of the player's actions. Kept once something is chosen. */
@Composable
private fun ColumnScope.CustomPickPage(a: PlayerActivity, keys: List<Int>) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val s = a.settings
    val exists = keys in a.settings.custom
    // Not for one being made now: it isn't kept until something is chosen.
    val had = remember { exists }
    val now = a.settings.custom[keys]
    PanelHeader(app.deckard.data.BackButtons.names(keys), now?.let { tr("Does: {0}", it.labelOn(a.coreId)) } ?: if (exists) tr("Does nothing") else tr("Choose what it does"))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (had && exists) OptionCard(
            tr("Delete this shortcut"), { a.forgetCustom(keys); a.customKeys = null },
            subtitle = tr("{0} goes back to what it usually does", app.deckard.data.BackButtons.names(keys)),
            icon = Icons.Rounded.Delete, showCheck = false, compact = true,
        )
        PanelLabel(tr("Game buttons, pressed together"))
        s.gameButtons(a.coreId, a.system).forEachIndexed { i, act ->
            OptionCard(
                act.labelOn(a.coreId), {
                    val next = app.deckard.data.BackTarget.toggled(now, act)
                    // The last one taken off: no shortcut, rather than one that does nothing.
                    if (next == null) a.forgetCustom(keys) else a.setCustom(keys, next)
                },
                icon = Icons.Rounded.SportsEsports, compact = true, requester = if (i == 0) first else null,
                selected = act in (now as? app.deckard.data.BackTarget.Buttons)?.actions.orEmpty(),
            )
        }
        PanelLabel(tr("Or an action"))
        Shortcut.entries.filter { it.usedBy(a.coreId) }.forEach { sc ->
            val t = app.deckard.data.BackTarget.Direct(sc)
            OptionCard(
                sc.label, { a.setCustom(keys, t); a.customKeys = null },
                subtitle = if (sc == Shortcut.Rewind) tr("While it's held") else sc.about,
                icon = Icons.Rounded.RadioButtonChecked, compact = true, selected = now == t,
            )
        }
        OptionCard(
            tr("Nothing"), { a.setCustom(keys, null); a.customKeys = null }, subtitle = tr("The game never sees it"),
            icon = Icons.Rounded.Block, compact = true, selected = exists && now == null,
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("Choose"), "B" to tr("Done"))
}

/** The panel's Controls page: A on a row, then the button for it. X turns a hotkey or shortcut off. */
@Composable
private fun ColumnScope.ControlsPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val s = a.settings
    PanelHeader(tr("Controls"), when { a.profileOn -> tr("Game profile · only for this game"); else -> tr("For {0} games", a.coreName) })
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val made = s.custom.size
        OptionCard(
            tr("Custom shortcuts"), { a.openCustom() },
            subtitle = tr("Any button, or several held together, does what you choose"),
            icon = Icons.Rounded.Bolt, showCheck = false, compact = true, requester = first, modifier = Modifier.leftToMenu(),
            trailing = if (made == 0) null else { { Tag("$made") } },
        )
        PanelLabel(tr("Game buttons"))
        s.gameButtons(a.coreId, a.system).forEach { act ->
            val waiting = a.capturing == act
            OptionCard(
                act.labelOn(a.coreId), { a.capture(act) },
                subtitle = if (waiting) tr("Press {0} button for {1}…", if (a.capturingMore) tr("another") else tr("the"), act.labelOn(a.coreId)) else s.replaced(act, a.coreId),
                icon = Icons.Rounded.SportsEsports, showCheck = false, compact = true,
                modifier = Modifier.onX { a.changeControls { it.removeKey(act) } }.onY { a.changeControls { it.assignDefault(act, a.coreId) } }.onStart { a.capture(act, more = true) },
                trailing = { Tag(if (waiting) "…" else keyNames(s.keysFor(act)), if (s.key(act) == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usual(act, a.coreId)) },
            )
        }
        if (!a.analogStick) OptionCard(
            tr("Left stick as the D-pad"), { a.changeControls { it.copy(leftStickDpad = !it.leftStickDpad) } },
            subtitle = if (s.leftStickDpad) tr("Up, down, left and right, as the D-pad does") else tr("Off: only the D-pad moves"),
            icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
            modifier = Modifier.onX { a.changeControls { it.copy(leftStickDpad = true) } }.onY { a.changeControls { it.copy(leftStickDpad = true) } },
            trailing = { app.deckard.ui.SwitchMark(s.leftStickDpad, default = s.leftStickDpad) },
        )
        if (a.system == "psp") OptionCard(
            tr("Right stick as the D-pad"), { a.change { it.copy(rightStickDpad = !it.rightStickDpad) } },
            subtitle = if (s.rightStickDpad) tr("Up, down, left and right, as the D-pad does") else tr("Off: PSP games have no right stick"),
            icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
            modifier = Modifier.onX { a.change { it.copy(rightStickDpad = false) } }.onY { a.change { it.copy(rightStickDpad = false) } },
            trailing = { app.deckard.ui.SwitchMark(s.rightStickDpad, default = !s.rightStickDpad) },
        )
        if (a.coreId in Rumble.CORES) OptionCard(
            tr("Rumble"), { a.changeControls { it.copy(rumble = !it.rumble) } },
            subtitle = if (s.rumble) tr("When the game asks for it") else tr("Off: the controller stays still"),
            icon = Icons.Rounded.Vibration, showCheck = false, compact = true,
            modifier = Modifier.onX { a.changeControls { it.copy(rumble = true) } }.onY { a.changeControls { it.copy(rumble = true) } },
            trailing = { app.deckard.ui.SwitchMark(s.rumble, default = s.rumble) },
        )
        if (a.canBeTwo) OptionCard(
            tr("Players"), { a.setPlayers(app.deckard.data.Players.entries.let { it[(s.players.ordinal + 1) % it.size] }) },
            subtitle = if (a.secondIn) tr("Player 2 is in") else s.players.about,
            icon = Icons.Rounded.Group, showCheck = false, compact = true,
            modifier = Modifier.onX { a.setPlayers(app.deckard.data.Players.Auto) }.onY { a.setPlayers(app.deckard.data.Players.Auto) },
            trailing = { Tag(s.players.label, default = s.players == app.deckard.data.Players.Auto) },
        )
        PanelLabel(tr("Player"))
        PlayerAction.entries.filter { it.hotkey && (it != PlayerAction.Rewind || PlayerAction.canRewind(a.coreId)) }.forEach { act ->
            val waiting = a.capturing == act
            val key = s.key(act)
            OptionCard(
                act.label, { a.capture(act) },
                subtitle = when {
                    waiting -> tr("Press {0} button for {1}…", if (a.capturingMore) tr("another") else tr("the"), act.label)
                    key == null -> tr("Off · A to give it a button")
                    s.replaced(act, a.coreId) != null -> s.replaced(act, a.coreId)
                    s.keysFor(act).size > 1 -> tr("X takes the last one off")
                    else -> tr("X turns it off")
                },
                icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
                modifier = Modifier.onX { a.changeControls { it.removeKey(act) } }.onY { a.changeControls { it.assignDefault(act, a.coreId) } }.onStart { a.capture(act, more = true) },
                trailing = { Tag(if (waiting) "…" else if (key == null) tr("Off") else keyNames(s.keysFor(act)), if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usual(act, a.coreId)) },
            )
        }
        PanelLabel(tr("Shortcuts"))
        Shortcut.entries.filter { it.usedBy(a.coreId) }.forEach { sc ->
            val waiting = a.capturingShortcut == sc
            val on = s.shortcutButtons(sc)
            OptionCard(
                sc.label, { a.captureShortcut(sc) },
                subtitle = when {
                    waiting -> tr("Press a button for it alone, or hold the menu button and press one…")
                    on == null -> tr("Off · A to give it a button")
                    else -> sc.about
                },
                icon = Icons.Rounded.RadioButtonChecked, showCheck = false, compact = true,
                modifier = Modifier.onX { a.changeControls { it.clearShortcut(sc) } }.onY { a.changeControls { it.defaultShortcut(sc) } },
                trailing = { Tag(if (waiting) "…" else on ?: tr("Off"), if (on == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usualShortcut(sc)) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("Change"), "Start" to tr("Add"), "X" to tr("Remove"), "Y" to tr("Default"), "B" to tr("Back"))
}

/**
 * The core's own options (mGBA's, melonDS DS's…), for every game on it.
 * A or right: the next value; left: the one before; X: back to the core's own.
 */
@Composable
private fun ColumnScope.CorePage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    val back = remember { a.coreFromControls.also { a.coreFromControls = false } }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(confirmReset) { if (confirmReset) { delay(4_000); confirmReset = false } }
    val basics = a.coreOptions.basics(a.coreId)
    val split = basics.isNotEmpty()
    val groups = if (split && !a.panelCoreAdvanced) a.coreOptions.basicsGrouped(a.coreId) else a.coreOptions.grouped(a.coreId, advanced = split)
    LaunchedEffect(a.panelCoreAdvanced) { requestFocusWhenReady(first) }
    PanelHeader(if (a.panelCoreAdvanced) tr("Advanced settings") else tr("Emulator settings"), if (a.profileOn && !a.panelCoreAdvanced) tr("{0} · screen and speed: only this game (its profile is on)", a.coreName) else tr("{0} · every game on it", a.coreName))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (groups.isEmpty()) Text(
            tr("{0} has no settings of its own to change.", a.coreName),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp),
        )
        var firstDone = false
        val res = a.coreOptions.resolution
        if (!a.panelCoreAdvanced) {
            val s = a.settings
            PanelLabel(tr("Screen"))
            ScreenRows(a, if (back) null else first)
            firstDone = true
            if (res != null) ListRow(PanelItem(
                tr("Resolution"), tr("Resolution"), app.deckard.data.CoreOptions.resolutionLabel(res),
                tr("How big the picture is drawn") + if (res.key.startsWith("mupen64plus")) tr(" · from the next start") else "",
                Icons.Rounded.HighQuality, { a.cycleCoreOption(res) }, step = { a.cycleCoreOption(res, it) },
                isDefault = res.value == res.def, onDefault = { if (res.value != res.def) a.cycleCoreOptionTo(res, res.def) },
            ))
            PanelLabel(tr("Speed"))
            ListRow(PanelItem(
                tr("Fast-forward"), tr("Speed"), if (s.fastForward) "${s.fastForwardSpeed}×" else tr("Off"),
                if (s.fastForward) tr("Speed while it's on") else tr("Its button and shortcut do nothing"),
                Icons.Rounded.FastForward, { a.cycleFastForward() }, dim = !s.fastForward, step = { a.cycleFastForward(it) },
                isDefault = s.fastForward && s.fastForwardSpeed == 3,
                onDefault = { a.changeControls { it.copy(fastForward = true, fastForwardSpeed = 3) } },
            ))
            ListRow(PanelItem(
                tr("Fast-forward button"), tr("Button"), if (s.fastForwardToggle) tr("Toggle") else tr("Hold"),
                if (s.fastForwardToggle) tr("Press once to start, again to stop") else tr("Fast only while it's held"),
                Icons.Rounded.FastForward, { a.changeControls { it.copy(fastForwardToggle = !it.fastForwardToggle) } },
                step = { a.changeControls { it.copy(fastForwardToggle = !it.fastForwardToggle) } },
                isDefault = !s.fastForwardToggle, onDefault = { a.changeControls { it.copy(fastForwardToggle = false) } },
            ))
            if (PlayerAction.canRewind(a.coreId)) ListRow(PanelItem(
                tr("Rewind"), tr("Rewind"), if (s.rewind) tr("On") else tr("Off"),
                if (s.rewind) tr("Goes back up to 20 seconds · not in hardcore") else tr("No memory set aside for it"),
                Icons.Rounded.FastRewind, { a.toggleRewind() }, on = s.rewind, dim = !s.rewind, step = { a.toggleRewind() },
                isDefault = s.rewind, onDefault = { if (!s.rewind) a.toggleRewind() },
            ))
            // In the quick settings; here only when it's hidden there.
            if (s.isHidden(app.deckard.data.GameRow.Controls)) {
                PanelLabel(tr("Controls"))
                ListRow(controlsItem(a) { a.coreFromControls = true }, if (back) first else null)
            }
            PanelLabel(a.coreName)
        }
        if (a.coreId == "ppsspp" && !a.panelCoreAdvanced) {
            val device = remember { app.deckard.data.Together.deviceName(a) }
            var editing by remember { mutableStateOf(false) }
            var text by remember(a.settings.playerName) { mutableStateOf(a.settings.playerName) }
            val name = a.settings.playerName
            val rq = if (!firstDone) first.also { firstDone = true } else null
            OptionCard(
                tr("Player name"), { if (editing) { a.setPlayerName(text); editing = false } else editing = true },
                subtitle = if (editing) tr("Type it, then Done · empty: this device's name") else tr("The nickname PSP games show · from the next start"),
                icon = Icons.Rounded.Person, showCheck = false, compact = true, requester = rq, modifier = Modifier.leftToMenu(),
                trailing = { Tag(name.ifBlank { device }, if (name.isBlank()) Palette.Dim else Palette.Accent, default = name.isBlank()) },
            )
            if (editing) {
                val field = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
                app.deckard.ui.NameField(text, { text = it.take(32) }, { a.setPlayerName(text); editing = false }, field, label = tr("Player name"))
            }
        }
        if (a.coreOptions.hasResolution && !a.panelCoreAdvanced) {
            val on = a.settings.resolutionToScreen
            OptionCard(
                tr("Resolution up to the screen"), { a.toggleResolutionToScreen() },
                subtitle = if (on) tr("For every emulator: choices stop at the first that fills the screen") else tr("Every resolution, even past the screen's"),
                icon = Icons.Rounded.Tune, showCheck = false, compact = true, requester = if (!firstDone) first.also { firstDone = true } else null,
                modifier = Modifier.leftToMenu(),
                trailing = { app.deckard.ui.SwitchMark(on, default = on) },
            )
        }
        groups.forEach { (name, opts) ->
            if (opts.all { app.deckard.data.CoreOptions.perGame(it.key) }) PanelLabel(tr("Only for this game"))
            else if (name.isNotEmpty()) PanelLabel(name)
            opts.filter { a.panelCoreAdvanced || it.key != res?.key }.forEach { o ->
                val req = if (!firstDone) first.also { firstDone = true } else null
                OptionCard(
                    o.label, { a.cycleCoreOption(o) },
                    subtitle = o.info.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }?.let { if (it.length > 120) it.take(117) + "…" else it }
                        ?: if (o.value == o.def) tr("The default") else tr("Default: {0}", o.labelOf(o.def)),
                    icon = Icons.Rounded.Tune, showCheck = false, compact = true, requester = req,
                    modifier = Modifier.leftToMenu().onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key.nativeKeyCode) {
                            KeyEvent.KEYCODE_DPAD_RIGHT -> { a.cycleCoreOption(o, 1); true }
                            KeyEvent.KEYCODE_DPAD_LEFT -> { a.cycleCoreOption(o, -1); true }   // beside the menu, left goes there first
                            KeyEvent.KEYCODE_BUTTON_X -> { if (o.value != o.def) a.cycleCoreOptionTo(o, o.def); true }
                            else -> false
                        }
                    },
                    trailing = { val on = o.on; if (on != null) app.deckard.ui.SwitchMark(on, default = o.value == o.def) else Tag(o.valueLabel, if (o.value == o.def) Palette.Dim else Palette.Accent, default = o.value == o.def) },
                )
            }
        }
        if (split && !a.panelCoreAdvanced) OptionCard(
            tr("Advanced settings"), { a.panelCoreAdvanced = true },
            subtitle = tr("{0} more: accuracy, timing, textures, controllers", a.coreOptions.grouped(a.coreId, advanced = true).sumOf { it.second.size }),
            icon = Icons.Rounded.Tune, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
        )
        if (groups.isNotEmpty() || !a.panelCoreAdvanced) OptionCard(
            tr("Back to the defaults"), {
                if (!confirmReset) confirmReset = true
                else { confirmReset = false; if (a.panelCoreAdvanced) a.resetCoreOptions() else a.resetCore() }
            },
            subtitle = when {
                !confirmReset && a.panelCoreAdvanced -> tr("All of {0}'s own options", a.coreName)
                !confirmReset -> tr("Everything about {0}: screen, speed, controls and its own options", a.coreName)
                else -> tr("Press A again: they all go back")
            },
            icon = Icons.Rounded.RestartAlt, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
        )
        Text(
            tr("Some take effect after Reset or the next start."),
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A/←→" to tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
}

/** The save states' slots: A saves in one or loads it. The last one used comes first under the buttons. */
@Composable
private fun ColumnScope.SlotsPage(a: PlayerActivity, saving: Boolean) {
    val first = remember { FocusRequester() }
    LaunchedEffect(saving) { requestFocusWhenReady(first) }
    // To load, only those with something in them (the menu's Load state is off without any).
    val shown = a.slots.filter { saving || it.at != null }
    val start = shown.find { it.number == a.slot } ?: shown.firstOrNull()
    PanelHeader(if (saving) tr("Save state") else tr("Load state"), a.title)
    // Always takes its line, so the rows don't move when a note shows.
    Text(a.savesNote ?: "", style = Type.label, color = Palette.Accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 22.dp))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        shown.forEach { s ->
            OptionCard(
                tr("Slot {0}", s.number), { a.pickSlot(s.number) },
                subtitle = s.at?.let { app.deckard.data.GameSaves.date(it) + " · " + a.ago(it) } ?: tr("Empty"),
                icon = if (saving) Icons.Rounded.Save else Icons.Rounded.Download, showCheck = false, compact = true,
                requester = if (s == start) first else null, modifier = Modifier.leftToMenu(),
                trailing = if (s.at != null) { { app.deckard.ui.StatePicture(s.file, s.at) } } else null,
            )
        }
        a.undoSlot?.let { u ->
            PanelLabel(tr("Undo"))
            OptionCard(
                tr("Slot {0}, the one it replaced", u.number), { a.undoSave() },
                subtitle = tr("Puts back the one from {0}. Again, and they change back", a.ago(u.at ?: 0)),
                icon = Icons.AutoMirrored.Rounded.Undo, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
                trailing = { app.deckard.ui.StatePicture(u.file, u.at ?: 0) },
            )
        }
        Text(
            tr("The shortcuts save and load the slot you used last."),
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to if (saving) tr("Save here") else tr("Load"), "B" to tr("Back"))
}

/** The game's saves: A loads one. An in-game save restarts the game, so it asks first. */
@Composable
private fun ColumnScope.SavesPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    var confirm by remember { mutableStateOf<app.deckard.data.GameSave?>(null) }
    LaunchedEffect(confirm) { if (confirm != null) { delay(4_000); confirm = null } }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) a.importSave(uri) }
    PanelHeader(tr("Load a save"), a.title)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        a.savesNote?.let { Text(it, style = Type.body, color = Palette.Text, modifier = Modifier.padding(8.dp)) }
        if (a.saves.isEmpty()) Text(tr("No other saves for this game yet."), style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp))
        a.saves.forEachIndexed { i, save ->
            if (i == 0 || a.saves[i - 1].state != save.state) PanelLabel(if (save.state) tr("Save states") else tr("In-game saves"))
            OptionCard(
                save.label,
                { if (!save.state && confirm != save) confirm = save else { confirm = null; a.loadSave(save) } },
                subtitle = if (confirm == save) tr("Press A again: the game restarts with it") else save.about,
                icon = if (save.state) Icons.Rounded.Save else Icons.Rounded.SportsEsports, showCheck = false, compact = true,
                requester = if (i == 0) first else null, modifier = Modifier.leftToMenu(),
                trailing = if (save.state) { { app.deckard.ui.StatePicture(save.file) } } else null,
            )
        }
        PanelLabel(tr("Another file"))
        OptionCard(
            tr("Choose a file…"), { runCatching { picker.launch(arrayOf("*/*")) } },
            subtitle = tr("An in-game save restarts the game with it"),
            icon = Icons.Rounded.FolderOpen, showCheck = false, compact = true,
            requester = if (a.saves.isEmpty()) first else null, modifier = Modifier.leftToMenu(),
        )
        Text(
            if (a.system == "psp") tr("A PSP game's own saves load from the game's menu (Deckard/saves/psp/SAVEDATA).")
            else tr("The in-game save it replaces is kept in Deckard/backups."),
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("Load"), "B" to tr("Back"))
}

/**
 * The game's achievements: pinned first, then the ones still to earn, then
 * the earned. A pins one over the game (up to three) or unpins it.
 */
@Composable
private fun ColumnScope.AchievementsPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val pins = a.raPins
    // The order is set when the page opens, so pinning or unpinning doesn't move the rows under the cursor.
    val order = remember { a.raList.sortedWith(compareBy({ it.id !in a.raPins }, { it.unlocked })).map { it.id } }
    val byId = a.raList.associateBy { it.id }
    val list = order.mapNotNull { byId[it] } + a.raList.filter { it.id !in order }
    PanelHeader(tr("Achievements"), tr("{0} of {1} · A pins one over the game", a.raUnlocked, a.raTotal))
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (list.isEmpty()) Text(tr("No achievements for this game yet."), style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp))
        list.forEachIndexed { i, ach ->
            val pinned = ach.id in pins
            FocusCard(
                { a.togglePin(ach.id) },
                Modifier.fillMaxWidth().leftToMenu(),
                requester = if (i == 0) first else null,
                selected = pinned,
                padding = androidx.compose.foundation.layout.PaddingValues(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Badge(if (ach.unlocked) ach.badge else ach.lockedBadge.ifBlank { ach.badge }, 48)
                    Column(Modifier.weight(1f)) {
                        Text(ach.title, style = Type.title, color = if (ach.unlocked) Palette.Dim else Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(ach.description, style = Type.label, color = Palette.Dim, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (ach.progress.isNotBlank() && !ach.unlocked) Text(ach.progress, style = Type.label, color = Palette.Accent)
                    }
                    when {
                        pinned -> Tag(tr("Pinned"))
                        ach.unlocked -> Tag(tr("Earned"), Palette.Dim)
                        else -> Tag(if (ach.points == 1) tr("1 pt") else tr("{0} pts", ach.points), Palette.Dim)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to tr("Pin or unpin"), "B" to tr("Back"))
}

/** X on this row. */
private fun Modifier.onX(action: () -> Unit) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyDown && it.key.nativeKeyCode == KeyEvent.KEYCODE_BUTTON_X) { action(); true } else false
}

private fun Modifier.onY(action: () -> Unit) = onPreviewKeyEvent {
    if (it.type == KeyEventType.KeyDown && it.key.nativeKeyCode == KeyEvent.KEYCODE_BUTTON_Y) { action(); true } else false
}

private fun Modifier.onStart(action: () -> Unit) = onPreviewKeyEvent {
    if (it.key.nativeKeyCode != KeyEvent.KEYCODE_BUTTON_START) return@onPreviewKeyEvent false
    if (it.type == KeyEventType.KeyDown && it.nativeKeyEvent.repeatCount == 0) action()
    true
}

@Composable
internal fun PanelHeader(title: String, subtitle: String) {
    Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 6.dp)) {
        Text(title, style = Type.headline, color = Palette.Text)
        Text(subtitle, style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun PanelLabel(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 8.dp),
    )
}

/**
 * A row with a level: left and right change it a step ([onStep] ±1), a
 * touch or a drag on the bar sets it ([onSet], 0..1). A runs [onClick].
 */
@Composable
internal fun SliderCard(
    title: String,
    icon: ImageVector,
    value: Float,
    valueLabel: String,
    subtitle: String,
    onStep: (Int) -> Unit,
    onSet: (Float) -> Unit,
    onClick: () -> Unit = {},
    /** Settings' size, like an OptionCard (the panels use the compact one). */
    roomy: Boolean = false,
    /** Back to the default level: X while it's focused. */
    onDefault: (() -> Unit)? = null,
    requester: FocusRequester? = null,
    /** The bar's own colors, with a mark at the level, instead of one that fills up. */
    track: androidx.compose.ui.graphics.Brush? = null,
) {
    val narrow = app.deckard.ui.LocalNarrow.current
    val latest by androidx.compose.runtime.rememberUpdatedState(onDefault)
    val token = remember { Any() }
    androidx.compose.runtime.DisposableEffect(token) { onDispose { app.deckard.ui.DefaultAction.withdraw(token) } }
    FocusCard(
        onClick,
        Modifier.fillMaxWidth().then(
            if (onDefault == null) Modifier else Modifier.onFocusChanged { f ->
                if (f.isFocused) app.deckard.ui.DefaultAction.offer(token) { latest?.invoke() } else app.deckard.ui.DefaultAction.withdraw(token)
            },
        ).onPreviewKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (it.key.nativeKeyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { onStep(-1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { onStep(1); true }
                else -> false
            }
        },
        requester = requester,
        padding = if (roomy) androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)
        else androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) { focused ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (roomy) 14.dp else 12.dp)) {
            Box(
                Modifier.size(if (roomy) 40.dp else 34.dp).clip(RoundedCornerShape(if (roomy) 12.dp else 10.dp)).background(Palette.Track),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(if (roomy) 22.dp else 19.dp)) }
            Column(Modifier.weight(1f)) {
                // In a narrow panel the value is beside the title, so the line under them is whole.
                if (narrow) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = Type.body, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(valueLabel, style = Type.label, color = if (focused) Palette.Accent else Palette.Dim, maxLines = 1)
                } else Text(title, style = if (roomy) Type.title else Type.body, color = Palette.Text)
                Text(subtitle, style = if (roomy) Type.body else Type.label, color = Palette.Dim, maxLines = if (narrow) 2 else 1, overflow = TextOverflow.Ellipsis)
            }
            if (!narrow) Text(valueLabel, style = Type.label, color = if (focused) Palette.Accent else Palette.Dim)
        }
        Spacer(Modifier.height(10.dp))
        var barW by remember { mutableStateOf(1) }
        Box(
            Modifier.fillMaxWidth().height(22.dp).onSizeChanged { barW = it.width.coerceAtLeast(1) }
                .pointerInput(Unit) { detectTapGestures { onSet((it.x / barW).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSet((change.position.x / barW).coerceIn(0f, 1f)) } },
            contentAlignment = Alignment.CenterStart,
        ) {
            if (track != null) Box(
                Modifier.fillMaxWidth().height(22.dp).drawWithContent {
                    val r = size.height / 2
                    val at = androidx.compose.ui.geometry.Offset(r + (size.width - 2 * r) * value.coerceIn(0f, 1f), r)
                    drawContent()
                    drawCircle(Color.Black.copy(alpha = 0.6f), r, at)
                    drawCircle(Color.White, r - 2.dp.toPx(), at)
                },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(track)) }
            else Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Palette.Track))
            if (track == null) Box(
                Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (focused) Palette.Accent else Palette.Accent.copy(alpha = 0.7f)),
            )
        }
    }
}
