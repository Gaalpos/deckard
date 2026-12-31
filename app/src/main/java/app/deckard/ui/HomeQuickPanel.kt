package app.deckard.ui

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Lightbulb
import app.deckard.data.PanelRow
import app.deckard.data.panelRows
import app.deckard.player.PanelRows
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.deckard.data.SystemRotation
import app.deckard.player.ListRow
import app.deckard.player.PanelItem
import app.deckard.player.PanelLabel
import app.deckard.player.SliderCard
import app.deckard.player.TileRow
import app.deckard.tr
import kotlinx.coroutines.delay

/**
 * The device's own controls for the home panel: Wi-Fi and Bluetooth (which
 * apps can only open Android's pages for), the screen's brightness (once
 * Android allows Deckard to change it) and the volume.
 */
private class DeviceControls(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    var volume by mutableIntStateOf(0)
    var volumeMax by mutableIntStateOf(15)
    var brightness by mutableFloatStateOf(0.5f)
    var canWrite by mutableStateOf(false)
    var wifi by mutableStateOf("")
    var bluetooth by mutableStateOf("")
    var rotation by mutableStateOf(false)

    fun read() {
        volumeMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        brightness = runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
        canWrite = Settings.System.canWrite(context)
        val wifiOn = runCatching { context.getSystemService(WifiManager::class.java).isWifiEnabled }.getOrDefault(false)
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val onWifi = cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        wifi = when { onWifi -> tr("Connected"); wifiOn -> tr("On, not connected"); else -> tr("Off") }
        val bt = runCatching { context.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull()
        bluetooth = when (bt) { true -> tr("On"); false -> tr("Off"); null -> tr("Not available") }
        rotation = SystemRotation.isOn(context)
    }

    fun toggleRotation() { rotation = SystemRotation.toggle(context) }

    fun changeVolume(v: Int) {
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, volumeMax), 0)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    /** The system's brightness, in 5% steps; without the permission, Android's page that grants it. */
    fun changeBrightness(v: Float) {
        if (!Settings.System.canWrite(context)) { askToWrite(); return }
        val b = Math.round(v.coerceIn(0.05f, 1f) * 20) / 20f
        runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, Math.round(b * 255)) }
        brightness = b
    }

    fun askToWrite() = open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName)))
    fun openWifi() = open(Intent(Settings.Panel.ACTION_WIFI))
    fun openBluetooth() = open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))

    private fun open(i: Intent) = runCatching { context.startActivity(i) }
}

/** The quick settings on Deckard's own screens: the device's controls, like in a game but without the game's. */
@Composable
fun HomeQuickPanel(vm: AppViewModel) {
    val context = LocalContext.current
    val d = remember { DeviceControls(context) }
    // Read now, and again while it's open (Wi-Fi, Bluetooth and the permission change in Android's pages).
    LaunchedEffect(Unit) { while (true) { d.read(); delay(1_000) } }
    val first = remember { FocusRequester() }
    // Beside the side menu, the menu has focus first (R1 comes here); on its own, the panel has it.
    val beside = vm.homeMenu
    LaunchedEffect(Unit) { if (!beside) requestFocusWhenReady(first) }
    // The joystick lights' page, in the panel's place; B comes back to it.
    var lightsPage by remember { mutableStateOf(false) }
    var lightsBefore by remember { mutableStateOf(false) }
    LaunchedEffect(lightsPage) { if (lightsPage != lightsBefore) { lightsBefore = lightsPage; requestFocusWhenReady(first) } }
    androidx.activity.compose.BackHandler(enabled = lightsPage) { lightsPage = false }
    androidx.compose.runtime.DisposableEffect(first) {
        vm.panelFirst = first
        onDispose { if (vm.panelFirst === first) vm.panelFirst = null; vm.panelHasFocus = false }
    }
    val tiles = vm.player.homeTiles

    val wifi = PanelItem("Wi-Fi", "Wi-Fi", d.wifi, d.wifi, Icons.Rounded.Wifi, { d.openWifi() }, lit = d.wifi != tr("Off"))
    val bluetooth = PanelItem(
        "Bluetooth", "Bluetooth", d.bluetooth, d.bluetooth + tr(" · A opens its settings"),
        Icons.Rounded.Bluetooth, { d.openBluetooth() }, lit = d.bluetooth == tr("On"),
    )
    val rotation = PanelItem(
        tr("Rotation"), tr("Rotation"), if (d.rotation) tr("On") else tr("Off"),
        if (d.rotation) tr("Android's auto-rotate: the screen turns with the device") else tr("Android's auto-rotate is off"),
        Icons.Rounded.ScreenRotation, { d.toggleRotation() }, on = d.rotation, lit = d.rotation, dim = !d.rotation,
    )
    val xbox = vm.player.xboxLayout
    val system = app.deckard.data.rememberControllerStyle()
    val buttons = if (system.available) PanelItem(
        tr("Button layout"), tr("Button layout"), system.style.label, app.deckard.data.ControllerStyle.ABOUT,
        Icons.Rounded.Gamepad, { system.toggle() }, lit = system.style == app.deckard.data.ControllerStyle.Style.Xbox,
        dim = system.style != app.deckard.data.ControllerStyle.Style.Xbox,
    ) else PanelItem(
        tr("Button layout"), tr("Button layout"), if (xbox) "Xbox" else "Retro",
        if (xbox) app.deckard.data.ButtonSwap.ABOUT_XBOX else app.deckard.data.ButtonSwap.ABOUT_RETRO,
        Icons.Rounded.Gamepad, { vm.toggleXboxLayout() }, lit = xbox, dim = !xbox,
        isDefault = !xbox, onDefault = { if (xbox) vm.toggleXboxLayout() },
    )

    val sticks = app.deckard.data.rememberStickLights()
    val lights = PanelItem(
        tr("Joystick lights"), tr("Stick lights"),
        if (!sticks.state.on) tr("Off") else if (sticks.effect == app.deckard.data.StickLights.Effect.Steady) sticks.state.colorName else sticks.effect.label,
        tr("On or off, effect, brightness and colors"),
        Icons.Rounded.Lightbulb, { lightsPage = true }, lit = sticks.state.on, dim = !sticks.state.on,
    )

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        // Beside the side menu (300dp), the panel takes what's left of a narrow screen.
        val width = if (beside) minOf(maxOf(maxWidth * 0.5f, 300.dp), maxWidth - 300.dp) else maxOf(maxWidth * 0.5f, 300.dp)
        val narrow = width < 280.dp
        // Beside the side menu, its own dimming is under both.
        if (!vm.homeMenu) Box(
            Modifier.fillMaxSize().background(Glass.dim(0.35f))
                .clickable(remember { MutableInteractionSource() }, indication = null) { vm.homePanel = false },
        )
        val soft = rememberSoft(vm.gameBehindMenu)
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(width)
                .clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                .frosted(soft)
                .background(app.deckard.ui.Glass.panel(blurred = soft != null || app.deckard.ui.Glass.blurs && !vm.menuIsOverGame))
                .glassEdge(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp))
                .onFocusChanged { vm.panelHasFocus = it.hasFocus },
        ) {
            Spacer(Modifier.height(14.dp))
            androidx.compose.runtime.CompositionLocalProvider(
                app.deckard.player.LocalPanelLeft provides if (vm.homeMenu) { { vm.menuFirst?.let { runCatching { it.requestFocus() } }; Unit } } else null,
            ) {
            if (lightsPage) {
                app.deckard.player.PanelHeader(tr("Joystick lights"), tr("The joysticks show each change as you make it"))
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StickLightRows(sticks, first, roomy = false)
                    Spacer(Modifier.height(8.dp))
                }
            } else Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // As Settings → Right panel orders them. Settings is in the left panel.
                PanelRows(
                    vm.player.panelRows, tiles, app.deckard.player.tileColumns(width), first,
                    item = {
                        when (it) {
                            PanelRow.Wifi -> listOf(wifi)
                            PanelRow.Bluetooth -> listOf(bluetooth)
                            PanelRow.Rotation -> listOf(rotation)
                            PanelRow.Buttons -> listOf(buttons)
                            PanelRow.Lights -> listOf(lights)
                            else -> null
                        }
                    },
                ) { row, rq ->
                    if (row == PanelRow.Brightness) SliderCard(
                        tr("Brightness"), Icons.Rounded.BrightnessMedium,
                        value = d.brightness,
                        valueLabel = "${Math.round(d.brightness * 100)}%",
                        subtitle = if (d.canWrite) tr("The screen's, everywhere") else tr("A lets Deckard change it"),
                        onStep = { d.changeBrightness(d.brightness + it * 0.05f) },
                        onSet = { d.changeBrightness(it) },
                        onClick = { if (!d.canWrite) d.askToWrite() },
                        requester = rq,
                    ) else SliderCard(
                        tr("Volume"), Icons.AutoMirrored.Rounded.VolumeUp,
                        value = if (d.volumeMax > 0) d.volume.toFloat() / d.volumeMax else 0f,
                        valueLabel = if (d.volumeMax > 0) "${d.volume * 100 / d.volumeMax}%" else "",
                        subtitle = tr("For every app"),
                        onStep = { d.changeVolume(d.volume + it) },
                        onSet = { d.changeVolume(Math.round(it * d.volumeMax)) },
                        requester = rq,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            }
            // Narrow, the menu's own hints already say B closes.
            if (lightsPage) HintBar("A" to tr("Choose"), "←→" to tr("Adjust"), "B" to tr("Back"))
            else if (vm.homeMenu && narrow) HintBar("A" to tr("Change"), "L1" to tr("Menu"))
            else if (vm.homeMenu) HintBar("A" to tr("Change"), "←→" to tr("Adjust"), "L1" to tr("Menu"), "B" to tr("Close"))
            else HintBar("A" to tr("Change"), "←→" to tr("Adjust"), "B" to tr("Close"))
        }
    }
}

/** Android's auto-rotate for a settings row, read again every second (it also changes in Android's quick settings). */
@Composable
internal fun rememberAutoRotate(): androidx.compose.runtime.MutableState<Boolean> {
    val context = LocalContext.current
    val on = remember { mutableStateOf(SystemRotation.isOn(context)) }
    LaunchedEffect(Unit) { while (true) { on.value = SystemRotation.isOn(context); delay(1_000) } }
    return on
}
