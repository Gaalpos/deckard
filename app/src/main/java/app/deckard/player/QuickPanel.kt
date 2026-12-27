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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Gamepad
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
import app.deckard.data.panelRows
import app.deckard.data.isHidden
import app.deckard.data.Scaling
import app.deckard.data.ScreenFilter
import app.deckard.data.DsLayout
import app.deckard.data.PlayerAction
import app.deckard.data.keyNames
import app.deckard.data.Shortcut
import app.deckard.data.step
import app.deckard.data.keyName
import app.deckard.ui.FocusCard
import app.deckard.ui.HintBar
import app.deckard.ui.OptionCard
import app.deckard.ui.Palette
import app.deckard.ui.Tag
import app.deckard.ui.Type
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
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { a.closePanel() },
        )
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.5f).widthIn(min = 300.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                .background(Palette.Bg.copy(alpha = 0.97f)),
        ) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalPanelLeft provides if (a.menuOpen) { { a.menuFirst?.let { runCatching { it.requestFocus() } }; Unit } } else null,
            ) {
                when {
                    a.panelControls -> ControlsPage(a)
                    a.panelCore -> CorePage(a)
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
private fun Modifier.leftToMenu(): Modifier {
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

    val wifi = PanelItem("Wi-Fi", "Wi-Fi", a.wifiState, a.wifiState, Icons.Rounded.Wifi, { a.openWifi() }, lit = a.wifiState != "Off")
    val bluetooth = PanelItem(
        "Bluetooth", "Bluetooth", a.bluetoothState, a.bluetoothState + " · A opens its settings",
        Icons.Rounded.Bluetooth, { a.openBluetooth() }, lit = a.bluetoothState == "On",
    )
    val rotation = PanelItem(
        "Rotation", "Rotation", if (a.autoRotate) "On" else "Off",
        if (a.autoRotate) "Android's auto-rotate: the screen turns with the device" else "Android's auto-rotate is off",
        Icons.Rounded.ScreenRotation, { a.toggleRotation() }, lit = a.autoRotate, dim = !a.autoRotate,
    )
    val profile = PanelItem(
        "Game profile", "Game profile", if (a.profileOn) "On" else "Off",
        when {
            a.profileOn -> "This game plays with its own settings"
            a.coreProfileOn -> "Off: it plays like every ${a.coreName} game. A gives it its own settings"
            else -> "Off: it plays like every game. A gives it its own settings"
        },
        Icons.Rounded.Person, { a.toggleProfile() }, lit = a.profileOn, dim = !a.profileOn,
    )
    val system = app.deckard.data.rememberControllerStyle()
    val buttons = if (system.available) PanelItem(
        "Button layout", "Button layout", system.style.label, app.deckard.data.ControllerStyle.ABOUT,
        Icons.Rounded.Gamepad, { system.toggle() }, lit = system.style == app.deckard.data.ControllerStyle.Style.Xbox,
        dim = system.style != app.deckard.data.ControllerStyle.Style.Xbox,
    ) else PanelItem(
        "Button layout", "Button layout", if (a.settings.xboxLayout) "Xbox" else "Retro",
        if (a.settings.xboxLayout) app.deckard.data.ButtonSwap.ABOUT_XBOX else app.deckard.data.ButtonSwap.ABOUT_RETRO,
        Icons.Rounded.Gamepad, { a.toggleXboxLayout() }, lit = a.settings.xboxLayout, dim = !a.settings.xboxLayout,
        isDefault = !a.settings.xboxLayout, onDefault = { if (a.settings.xboxLayout) a.toggleXboxLayout() },
    )
    val sticks = app.deckard.data.rememberStickLights()
    val lights = PanelItem(
        "Joystick lights", "Stick lights",
        if (!sticks.state.on) "Off" else if (sticks.effect == app.deckard.data.StickLights.Effect.Steady) sticks.state.colorName else sticks.effect.label,
        "On or off, effect, brightness and colors",
        Icons.Rounded.Lightbulb, { a.panelLights = true }, lit = sticks.state.on, dim = !sticks.state.on,
    )
    // The emulator's own, so for every game on it: with or without a game profile.
    LaunchedEffect(Unit) { a.readCoreOptions() }
    val resolution = a.coreOptions.resolution?.takeIf { !s.isHidden(app.deckard.data.GameRow.Resolution) }?.let { o ->
        val console = app.deckard.player.BuiltInCores.byId(a.coreId)?.plays ?: a.coreName
        PanelItem(
            "Resolution", "Resolution", app.deckard.data.CoreOptions.resolutionLabel(o),
            "For every $console game" + if (o.key.startsWith("mupen64plus")) " · from the next start" else "",
            Icons.Rounded.HighQuality, { a.cycleCoreOption(o) }, tileValue = app.deckard.data.CoreOptions.resolutionLabel(o).substringAfter(" · "),
            isDefault = o.value == o.def, onDefault = { if (o.value != o.def) a.cycleCoreOptionTo(o, o.def) },
        )
    }
    // How the game is running: every game's too.
    val perf = if (s.isHidden(app.deckard.data.GameRow.Performance)) emptyList() else listOfNotNull(
        PanelItem(
            "Performance overlay", "Performance overlay", if (s.perfOverlay) "Shown" else "Hidden",
            if (s.perfOverlay) "Shown in a corner while you play" else "Frames per second and more while you play",
            Icons.Rounded.Speed, { a.changePerf { it.copy(perfOverlay = !it.perfOverlay) } }, lit = s.perfOverlay, dim = !s.perfOverlay,
            step = { a.changePerf { it.copy(perfOverlay = !it.perfOverlay) } },
            isDefault = !s.perfOverlay, onDefault = { a.changePerf { it.copy(perfOverlay = false) } },
        ),
        if (!s.perfOverlay) null else PanelItem(
            "Overlay detail", "Detail", s.perfLevel.label, s.perfLevel.about,
            Icons.Rounded.Tune, { a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.entries.step(it.perfLevel, 1)) } },
            step = { by -> a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.entries.step(it.perfLevel, by)) } },
            isDefault = s.perfLevel == app.deckard.data.PerfLevel.Fps, onDefault = { a.changePerf { it.copy(perfLevel = app.deckard.data.PerfLevel.Fps) } },
        ),
        if (!s.perfOverlay) null else PanelItem(
            "Overlay position", "Position", if (s.perfRight) "Top right" else "Top left", "The corner it's in, for every game",
            Icons.Rounded.PictureInPictureAlt, { a.changePerf { it.copy(perfRight = !it.perfRight) } },
            step = { a.changePerf { it.copy(perfRight = !it.perfRight) } },
            isDefault = !s.perfRight, onDefault = { a.changePerf { it.copy(perfRight = false) } },
        ),
    )
    val blackFit = remember { a.blackFramesFit }
    val black = if (s.isHidden(app.deckard.data.GameRow.BlackFrames) || a.blackFramesMode == null) null else PanelItem(
        "Black frame insertion", "Black frames", if (!s.blackFrames) "Off" else if (blackFit) "On" else "Not at 50 Hz",
        if (blackFit) app.deckard.data.BlackFrames.ABOUT else app.deckard.data.BlackFrames.NOT_AT_50,
        Icons.Rounded.Animation, { a.changePerf { it.copy(blackFrames = !it.blackFrames) } }, lit = s.blackFrames, dim = !s.blackFrames,
        step = { a.changePerf { it.copy(blackFrames = !it.blackFrames) } },
        isDefault = !s.blackFrames, onDefault = { a.changePerf { it.copy(blackFrames = false) } },
    )
    // The game profile's settings.
    val game = buildList {
        screenItems(a).forEach { (row, item) -> if (!s.isHidden(row)) add(item) }
        if (!s.isHidden(app.deckard.data.GameRow.Speed)) add(PanelItem(
            "Fast-forward", "Speed", if (s.fastForward) "${s.fastForwardSpeed}×" else "Off",
            if (s.fastForward) "Speed while it's on" else "Off: its button and shortcut do nothing",
            Icons.Rounded.FastForward, { a.cycleFastForward() }, lit = s.fastForward, dim = !s.fastForward,
            isDefault = s.fastForward && s.fastForwardSpeed == 3,
            onDefault = { a.change { it.copy(fastForward = true, fastForwardSpeed = 3) } },
        ))
        if (!s.isHidden(app.deckard.data.GameRow.Rewind)) add(PanelItem(
            "Rewind", "Rewind", if (s.rewind) "On" else "Off",
            if (s.rewind) "Hold ${keyNames(s.keysFor(PlayerAction.Rewind))} to go back · not in hardcore" else "Off",
            Icons.Rounded.FastRewind, { a.toggleRewind() }, lit = s.rewind, dim = !s.rewind,
            isDefault = s.rewind, onDefault = { if (!s.rewind) a.toggleRewind() },
        ))
        if (!s.isHidden(app.deckard.data.GameRow.Controls)) add(PanelItem("Controls and shortcuts", "Controls", "", "Which button does what in this game", Icons.Rounded.Gamepad, { a.panelControls = true }))
        // Start again: copied from the settings it would play with without a profile.
        val from = if (a.coreProfileOn) "${a.coreName} games'" else "every game's"
        add(PanelItem(
            "Start again from $from", "Start again", if (confirmReset) "A again" else "",
            if (confirmReset) "Press A again: this game's settings become a copy of $from" else "This game's settings, copied from $from",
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
        val profileRow = !s.isHidden(app.deckard.data.GameRow.ThisGame)
        // Its own rows, as Settings → Right side menu orders them: always here, whether the profile is on or not.
        val after = listOfNotNull(resolution, black) + perf + listOfNotNull(profile.takeIf { profileRow })
        PanelRows(
            s.panelRows, tiles, columns, first, after = after,
            item = {
                when (it) {
                    app.deckard.data.PanelRow.Wifi -> wifi
                    app.deckard.data.PanelRow.Bluetooth -> bluetooth
                    app.deckard.data.PanelRow.Rotation -> rotation
                    app.deckard.data.PanelRow.Buttons -> buttons
                    app.deckard.data.PanelRow.Lights -> lights
                    else -> null
                }
            },
        ) { row, rq ->
            if (row == app.deckard.data.PanelRow.Brightness) SliderCard(
                "Brightness", Icons.Rounded.BrightnessMedium,
                value = s.brightness ?: a.systemBrightness,
                valueLabel = s.brightness?.let { "${Math.round(it * 100)}%" } ?: "System (default)",
                subtitle = "While playing, every game" + if (s.brightness == null) " · follows the system's" else " · A follows the system's",
                onStep = { a.stepBrightness(it) },
                onSet = { a.setBrightness(it) },
                onClick = { a.followSystemBrightness() },
                requester = rq,
            ) else SliderCard(
                "Volume", Icons.AutoMirrored.Rounded.VolumeUp,
                value = if (a.volumeMax > 0) a.volume.toFloat() / a.volumeMax else 0f,
                valueLabel = if (a.volumeMax > 0) "${a.volume * 100 / a.volumeMax}%" else "",
                subtitle = "For every app",
                onStep = { a.changeVolume(a.volume + it) },
                onSet = { a.changeVolume(Math.round(it * a.volumeMax)) },
                requester = rq,
            )
        }
        // The game's settings show only with its profile on: they can't be mistaken for every game's.
        if (a.profileOn) {
            val next = if (s.panelRows.isEmpty() && after.isEmpty()) first else null
            ProfileNote(a.title)
            if (tiles) game.chunked(columns).forEachIndexed { i, it -> TileRow(it, columns, if (i == 0) next else null) }
            else game.forEachIndexed { i, it -> ListRow(it, if (i == 0) next else null) }
        }
        Spacer(Modifier.height(8.dp))
    }
    if (a.menuOpen) HintBar("A" to "Change", "X" to "Default", "L1" to "Menu", "B" to "Close")
    else HintBar("A" to "Change", "←→" to "Adjust", "X" to "Default", "B" to "Close")
}

/** How the game looks: the same rows in a game's profile and on its emulator's page. */
private fun screenItems(a: PlayerActivity): List<Pair<app.deckard.data.GameRow, PanelItem>> = buildList {
    if (a.isDs) {
        add(app.deckard.data.GameRow.DsLayout to PanelItem(
            "Screen layout", "Layout", a.dsLayout.label, a.dsLayout.about, Icons.Rounded.ViewAgenda, { a.cycleDsLayout() }, step = { a.cycleDsLayout(it) },
            isDefault = a.dsLayout == DsLayout.Stacked, onDefault = { a.change { it.copy(dsLayout = DsLayout.Stacked) } },
        ))
        add(app.deckard.data.GameRow.DsMove to PanelItem(
            "Move and resize screens", "Move screens", "",
            if (a.dsLayout.isCustom) "Where ${a.dsLayout.label} puts them" else "Switches to Custom 1",
            Icons.Rounded.OpenWith, { a.editScreens() },
        ))
    }
    add(app.deckard.data.GameRow.Shader to PanelItem(
        "Shader", "Shader", a.filter.label, a.filter.about, Icons.Rounded.Tv, { a.cycleFilter() }, step = { a.cycleFilter(it) },
        isDefault = a.filter == ScreenFilter.Sharp, onDefault = { val sys = a.system; a.change { it.copy(filters = it.filters + (sys to ScreenFilter.Sharp)) } },
    ))
    add(app.deckard.data.GameRow.Scaling to PanelItem(
        "Scaling", "Scaling", a.scaling.label,
        if (a.isDs && a.dsLayout.isCustom) "Not for the custom layouts" else a.scaling.about,
        Icons.Rounded.AspectRatio, { a.cycleScaling() }, step = { a.cycleScaling(it) },
        isDefault = a.scaling == Scaling.Fit, onDefault = { val sys = a.system; a.change { it.copy(scalings = it.scalings + (sys to Scaling.Fit)) } },
    ))
    add(app.deckard.data.GameRow.Bezel to PanelItem(
        "Bezel", "Bezel", a.bezel.label, a.bezelNote.ifEmpty { a.bezel.about },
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
    PanelHeader("Joystick lights", "The joysticks show each change as you make it")
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        app.deckard.ui.StickLightRows(sticks, first, roomy = false)
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to "Choose", "←→" to "Adjust", "B" to "Back")
}

/** Above a game profile's settings: whose they are. */
@Composable
private fun ProfileNote(title: String) {
    Text(
        "These settings are only for $title. Other games don't change.",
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
        trailing = if (item.value.isEmpty() || item.subtitle.startsWith(item.value)) null else {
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
                        if (item.isDefault) "(default)" to Palette.Dim else null,
                    ),
                    tint = if (item.lit) Palette.Accent else Palette.Dim,
                )
            }
        }
        repeat(columns - items.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * The quick settings' own rows ([PanelRow]) in the chosen order: [item] gives
 * a row's button (null for the sliders, which [slider] draws). As tiles, the
 * buttons between two wide rows go [columns] to a row. [first] is the top one's.
 */
@Composable
internal fun PanelRows(
    rows: List<app.deckard.data.PanelRow>,
    tiles: Boolean,
    columns: Int,
    first: FocusRequester?,
    /** More buttons under those, in the same rows of tiles. */
    after: List<PanelItem> = emptyList(),
    item: (app.deckard.data.PanelRow) -> PanelItem?,
    slider: @Composable (app.deckard.data.PanelRow, FocusRequester?) -> Unit,
) {
    val blocks = buildList<Any> {
        var run = mutableListOf<PanelItem>()
        fun flush() { run.chunked(columns).forEach { add(it) }; run = mutableListOf() }
        for (r in rows) {
            val it = item(r)
            when {
                it == null -> { flush(); add(r) }
                tiles -> run.add(it)
                else -> { flush(); add(it) }
            }
        }
        if (tiles) run.addAll(after) else addAll(after)
        flush()
    }
    blocks.forEachIndexed { i, b ->
        val rq = if (i == 0) first else null
        @Suppress("UNCHECKED_CAST")
        when (b) {
            is List<*> -> TileRow(b as List<PanelItem>, columns, rq)
            is PanelItem -> ListRow(b, rq)
            is app.deckard.data.PanelRow -> slider(b, rq)
        }
    }
}

/** The panel's Controls page: A on a row, then the button for it. X turns a hotkey or shortcut off. */
@Composable
private fun ColumnScope.ControlsPage(a: PlayerActivity) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val s = a.settings
    PanelHeader("Controls", when { a.profileOn -> "Game profile · only for this game"; else -> "For ${a.coreName} games" })
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PanelLabel("Game buttons")
        PlayerAction.entries.filter { !it.hotkey && it.usedBy(a.coreId) }.forEachIndexed { i, act ->
            val waiting = a.capturing == act
            OptionCard(
                act.labelOn(a.coreId), { a.capture(act) },
                subtitle = if (waiting) "Press ${if (a.capturingMore) "another" else "the"} button for ${act.labelOn(a.coreId)}…" else s.replaced(act),
                icon = Icons.Rounded.SportsEsports, showCheck = false, compact = true,
                requester = if (i == 0) first else null,
                modifier = Modifier.onX { a.changeControls { it.removeKey(act) } }.onY { a.changeControls { it.assignDefault(act, a.coreId) } }.onStart { a.capture(act, more = true) },
                trailing = { Tag(if (waiting) "…" else keyNames(s.keysFor(act)), if (s.key(act) == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usual(act, a.coreId)) },
            )
        }
        if (!a.analogStick) OptionCard(
            "Left stick as the D-pad", { a.changeControls { it.copy(leftStickDpad = !it.leftStickDpad) } },
            subtitle = if (s.leftStickDpad) "Up, down, left and right, as the D-pad does" else "Off: only the D-pad moves",
            icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
            modifier = Modifier.onX { a.changeControls { it.copy(leftStickDpad = true) } }.onY { a.changeControls { it.copy(leftStickDpad = true) } },
            trailing = { if (s.leftStickDpad) Tag("On", default = true) else Tag("Off", Palette.Dim) },
        )
        if (a.system == "psp") OptionCard(
            "Right stick as the D-pad", { a.change { it.copy(rightStickDpad = !it.rightStickDpad) } },
            subtitle = if (s.rightStickDpad) "Up, down, left and right, as the D-pad does" else "Off: PSP games have no right stick",
            icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
            modifier = Modifier.onX { a.change { it.copy(rightStickDpad = false) } }.onY { a.change { it.copy(rightStickDpad = false) } },
            trailing = { if (s.rightStickDpad) Tag("On") else Tag("Off", Palette.Dim, default = true) },
        )
        PanelLabel("Player")
        PlayerAction.entries.filter { it.hotkey }.forEach { act ->
            val waiting = a.capturing == act
            val key = s.key(act)
            OptionCard(
                act.label, { a.capture(act) },
                subtitle = when {
                    waiting -> "Press ${if (a.capturingMore) "another" else "the"} button for ${act.label}…"
                    key == null -> "Off · A to give it a button"
                    s.replaced(act) != null -> s.replaced(act)
                    s.keysFor(act).size > 1 -> "X takes the last one off"
                    else -> "X turns it off"
                },
                icon = Icons.Rounded.Gamepad, showCheck = false, compact = true,
                modifier = Modifier.onX { a.changeControls { it.removeKey(act) } }.onY { a.changeControls { it.assignDefault(act, a.coreId) } }.onStart { a.capture(act, more = true) },
                trailing = { Tag(if (waiting) "…" else if (key == null) "Off" else keyNames(s.keysFor(act)), if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && s.usual(act, a.coreId)) },
            )
        }
        PanelLabel("Menu button shortcuts")
        Shortcut.entries.forEach { sc ->
            val waiting = a.capturingShortcut == sc
            val key = s.shortcutKey(sc)
            OptionCard(
                sc.label, { a.capturing = null; a.capturingShortcut = sc },
                subtitle = when {
                    waiting -> "Press the button to hold with the menu button…"
                    key == null -> "Off · A to give it a button"
                    else -> sc.about
                },
                icon = Icons.Rounded.RadioButtonChecked, showCheck = false, compact = true,
                modifier = Modifier.onX { a.changeControls { it.copy(shortcuts = it.shortcuts + (sc to null)) } }.onY { a.changeControls { it.defaultShortcut(sc) } },
                trailing = { Tag(if (waiting) "…" else if (key == null) "Off" else "Menu + ${keyName(key)}", if (key == null && !waiting) Palette.Dim else Palette.Accent, default = !waiting && key == sc.defaultKey) },
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to "Change", "Start" to "Add", "X" to "Remove", "Y" to "Default", "B" to "Back")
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
    PanelHeader(if (a.panelCoreAdvanced) "Advanced settings" else "Emulator settings", if (a.profileOn && !a.panelCoreAdvanced) "${a.coreName} · screen, speed and controls: only this game (its profile is on)" else "${a.coreName} · every game on it")
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (groups.isEmpty()) Text(
            "${a.coreName} has no settings of its own to change.",
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp),
        )
        var firstDone = false
        val res = a.coreOptions.resolution
        if (!a.panelCoreAdvanced) {
            val s = a.settings
            PanelLabel("Screen")
            ScreenRows(a, if (back) null else first)
            firstDone = true
            if (res != null) ListRow(PanelItem(
                "Resolution", "Resolution", app.deckard.data.CoreOptions.resolutionLabel(res),
                "How big the picture is drawn" + if (res.key.startsWith("mupen64plus")) " · from the next start" else "",
                Icons.Rounded.HighQuality, { a.cycleCoreOption(res) }, step = { a.cycleCoreOption(res, it) },
                isDefault = res.value == res.def, onDefault = { if (res.value != res.def) a.cycleCoreOptionTo(res, res.def) },
            ))
            PanelLabel("Speed")
            ListRow(PanelItem(
                "Fast-forward", "Speed", if (s.fastForward) "${s.fastForwardSpeed}×" else "Off",
                if (s.fastForward) "Speed while it's on" else "Its button and shortcut do nothing",
                Icons.Rounded.FastForward, { a.cycleFastForward() }, dim = !s.fastForward, step = { a.cycleFastForward(it) },
                isDefault = s.fastForward && s.fastForwardSpeed == 3,
                onDefault = { a.changeControls { it.copy(fastForward = true, fastForwardSpeed = 3) } },
            ))
            ListRow(PanelItem(
                "Fast-forward button", "Button", if (s.fastForwardToggle) "Toggle" else "Hold",
                if (s.fastForwardToggle) "Press once to start, again to stop" else "Fast only while it's held",
                Icons.Rounded.FastForward, { a.changeControls { it.copy(fastForwardToggle = !it.fastForwardToggle) } },
                step = { a.changeControls { it.copy(fastForwardToggle = !it.fastForwardToggle) } },
                isDefault = !s.fastForwardToggle, onDefault = { a.changeControls { it.copy(fastForwardToggle = false) } },
            ))
            ListRow(PanelItem(
                "Rewind", "Rewind", if (s.rewind) "On" else "Off",
                if (s.rewind) "Goes back up to 20 seconds · not in hardcore" else "No memory set aside for it",
                Icons.Rounded.FastRewind, { a.toggleRewind() }, dim = !s.rewind, step = { a.toggleRewind() },
                isDefault = s.rewind, onDefault = { if (!s.rewind) a.toggleRewind() },
            ))
            PanelLabel("Controls")
            ListRow(PanelItem(
                "Controls and shortcuts", "Controls", "", "Which button does what",
                Icons.Rounded.Gamepad, { a.coreFromControls = true; a.panelControls = true },
            ), if (back) first else null)
            PanelLabel(a.coreName)
        }
        if (a.coreId == "ppsspp" && !a.panelCoreAdvanced) {
            val device = remember { app.deckard.data.Together.deviceName(a) }
            var editing by remember { mutableStateOf(false) }
            var text by remember(a.settings.playerName) { mutableStateOf(a.settings.playerName) }
            val name = a.settings.playerName
            val rq = if (!firstDone) first.also { firstDone = true } else null
            OptionCard(
                "Player name", { if (editing) { a.setPlayerName(text); editing = false } else editing = true },
                subtitle = if (editing) "Type it, then Done · empty: this device's name" else "The nickname PSP games show · from the next start",
                icon = Icons.Rounded.Person, showCheck = false, compact = true, requester = rq, modifier = Modifier.leftToMenu(),
                trailing = { Tag(name.ifBlank { device }, if (name.isBlank()) Palette.Dim else Palette.Accent, default = name.isBlank()) },
            )
            if (editing) {
                val field = remember { FocusRequester() }
                LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
                app.deckard.ui.NameField(text, { text = it.take(32) }, { a.setPlayerName(text); editing = false }, field, label = "Player name")
            }
        }
        if (a.coreOptions.hasResolution && !a.panelCoreAdvanced) {
            val on = a.settings.resolutionToScreen
            OptionCard(
                "Resolution up to the screen", { a.toggleResolutionToScreen() },
                subtitle = if (on) "For every emulator: choices stop at the first that fills the screen" else "Every resolution, even past the screen's",
                icon = Icons.Rounded.Tune, showCheck = false, compact = true, requester = if (!firstDone) first.also { firstDone = true } else null,
                modifier = Modifier.leftToMenu(),
                trailing = { Tag(if (on) "On" else "Off", if (on) Palette.Accent else Palette.Dim, default = on) },
            )
        }
        groups.forEach { (name, opts) ->
            if (name.isNotEmpty()) PanelLabel(name)
            opts.filter { a.panelCoreAdvanced || it.key != res?.key }.forEach { o ->
                val req = if (!firstDone) first.also { firstDone = true } else null
                OptionCard(
                    o.label, { a.cycleCoreOption(o) },
                    subtitle = o.info.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }?.let { if (it.length > 120) it.take(117) + "…" else it }
                        ?: if (o.value == o.def) "The default" else "Default: ${o.labelOf(o.def)}",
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
                    trailing = { Tag(o.valueLabel, if (o.value == o.def) Palette.Dim else Palette.Accent, default = o.value == o.def) },
                )
            }
        }
        if (split && !a.panelCoreAdvanced) OptionCard(
            "Advanced settings", { a.panelCoreAdvanced = true },
            subtitle = "${a.coreOptions.grouped(a.coreId, advanced = true).sumOf { it.second.size }} more: accuracy, timing, textures, controllers",
            icon = Icons.Rounded.Tune, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
        )
        if (groups.isNotEmpty() || !a.panelCoreAdvanced) OptionCard(
            "Back to the defaults", {
                if (!confirmReset) confirmReset = true
                else { confirmReset = false; if (a.panelCoreAdvanced) a.resetCoreOptions() else a.resetCore() }
            },
            subtitle = when {
                !confirmReset && a.panelCoreAdvanced -> "All of ${a.coreName}'s own options"
                !confirmReset -> "Everything about ${a.coreName}: screen, speed, controls and its own options"
                else -> "Press A again: they all go back"
            },
            icon = Icons.Rounded.RestartAlt, showCheck = false, compact = true, modifier = Modifier.leftToMenu(),
        )
        Text(
            "Some take effect after Reset or the next start.",
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to "Change", "←→" to "Change", "X" to "Default", "B" to "Back")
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
    PanelHeader("Load a save", a.title)
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        a.savesNote?.let { Text(it, style = Type.body, color = Palette.Text, modifier = Modifier.padding(8.dp)) }
        if (a.saves.isEmpty()) Text("No other saves for this game yet.", style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp))
        a.saves.forEachIndexed { i, save ->
            if (i == 0 || a.saves[i - 1].state != save.state) PanelLabel(if (save.state) "Save states" else "In-game saves")
            OptionCard(
                save.label,
                { if (!save.state && confirm != save) confirm = save else { confirm = null; a.loadSave(save) } },
                subtitle = if (confirm == save) "Press A again: the game restarts with it" else save.about,
                icon = if (save.state) Icons.Rounded.Save else Icons.Rounded.SportsEsports, showCheck = false, compact = true,
                requester = if (i == 0) first else null, modifier = Modifier.leftToMenu(),
            )
        }
        PanelLabel("Another file")
        OptionCard(
            "Choose a file…", { runCatching { picker.launch(arrayOf("*/*")) } },
            subtitle = "An in-game save restarts the game with it",
            icon = Icons.Rounded.FolderOpen, showCheck = false, compact = true,
            requester = if (a.saves.isEmpty()) first else null, modifier = Modifier.leftToMenu(),
        )
        Text(
            if (a.system == "psp") "A PSP game's own saves load from the game's menu (Deckard/saves/psp/SAVEDATA)."
            else "The in-game save it replaces is kept in Deckard/backups.",
            style = Type.label, color = Palette.Dim, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to "Load", "B" to "Back")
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
    PanelHeader("Achievements", "${a.raUnlocked} of ${a.raTotal} · A pins one over the game")
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (list.isEmpty()) Text("No achievements for this game yet.", style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp))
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
                        pinned -> Tag("Pinned")
                        ach.unlocked -> Tag("Earned", Palette.Dim)
                        else -> Tag(if (ach.points == 1) "1 pt" else "${ach.points} pts", Palette.Dim)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
    HintBar("A" to "Pin or unpin", "B" to "Back")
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
                Text(title, style = if (roomy) Type.title else Type.body, color = Palette.Text)
                Text(subtitle, style = if (roomy) Type.body else Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(valueLabel, style = Type.label, color = if (focused) Palette.Accent else Palette.Dim)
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
