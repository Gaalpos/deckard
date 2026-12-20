package app.deckard.ui

import app.deckard.data.panelOrder
import app.deckard.data.isHidden

import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.BookmarkAdded
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.deckard.data.HomeLayout
import kotlinx.coroutines.delay
import app.deckard.data.MediaSource
import app.deckard.data.RaMode
import app.deckard.data.Storage

/** Settings' sections: each has its own page, listed on the first one with what's in it. */
private enum class SettingsPage(val title: String, val about: String) {
    Library("Library", "ROM folder, rescan, new games on start, collections and the Search keyboard"),
    Emulation("Emulation", "Each system's emulator and its settings, shaders, screen and bezels, the DS's screens, controls, the gamepad test and the menu button"),
    Look("Look and feel", "Home screen, the shelf's rows, side menu, rotation, accent color and side panels"),
    Artwork("Artwork", "Where covers come from, and downloading missing ones"),
    Achievements("RetroAchievements", "Sign-in, Want to Play and achievements in the built-in player"),
    Sync("Sync", "Syncthing-Fork around play, and how your folders are doing"),
    Data("Your data", "Backups, play time and RetroShelf"),
    Deckard("Deckard", "Updates, the home app, running setup again, and links"),
}

/** Settings: the list of sections ([section] null), or one section's page. */
@Composable
fun SettingsScreen(vm: AppViewModel, section: String? = null) {
    val page = SettingsPage.entries.firstOrNull { it.name == section }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val path = uri?.let { Storage.treeUriToPath(it) } ?: return@rememberLauncherForActivityResult
        vm.chooseRomRoot(path)
        vm.rescan()
    }
    val first = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    // Back from a screen opened here: focus on its row again, not the top.
    val returning = remember { FocusRequester() }
    val returnTo = remember {
        if (page == null) vm.settingsSectionReturn?.let { Screen.SettingsSection(it) }
        else vm.settingsReturn?.takeIf { r ->
            vm.settingsReturnIn == section && (r !is Screen.EditCollection || vm.collections.custom.any { it.id == r.id })
        }
    }
    LaunchedEffect(Unit) { requestFocusWhenReady(if (returnTo != null) returning else first) }
    fun req(s: Screen): FocusRequester? = if (s == returnTo) returning else null
    fun go(s: Screen) { vm.settingsReturn = s; vm.settingsReturnIn = section; vm.open(s) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        if (page == null) Text("Settings", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
        else {
            Text(page.title, style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
            Text(page.about, style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp))
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (page == null) SectionList(vm, first, last, returning, returnTo)
                if (page == SettingsPage.Library) {
                OptionCard(
                    title = "ROM folder",
                    subtitle = vm.romRoot?.let { Storage.pretty(it) } ?: "Not set",
                    icon = Icons.Rounded.Folder, showCheck = false,
                    onClick = { runCatching { picker.launch(null) } },
                    requester = first,
                )
                val p = vm.scan
                val spinner: (@Composable () -> Unit)? = if (vm.scanning) { { ExpressiveLoading(30.dp) } } else null
                OptionCard(
                    title = if (vm.scanning) "Scanning…" else "Rescan library",
                    subtitle = if (vm.scanning && p != null) "${p.current.ifEmpty { "Starting" }} · ${p.games} games so far"
                    else "${gameCount(vm.totalGames)} on ${vm.systems.size} systems",
                    icon = Icons.Rounded.Refresh, showCheck = false,
                    onClick = { vm.rescan() },
                    trailing = spinner,
                )
                if (vm.scanning && p != null && p.total > 0) WavyProgress(p.done / p.total.toFloat())
                OptionCard(
                    title = "Look for new games on start",
                    subtitle = if (vm.autoScan) "In the background, after the library you had shows"
                    else "Off: only Rescan library finds new games",
                    icon = Icons.Rounded.Refresh, showCheck = false,
                    onClick = { vm.toggleAutoScan() },
                    onDefault = { vm.chooseAutoScan(true) },
                    trailing = { if (vm.autoScan) Tag("On", default = true) else Tag("Off", Palette.Dim) },
                )
                OptionCard(
                    title = "D-pad keyboard on Search",
                    subtitle = if (vm.searchKeys) "On-screen keys beside Android's keyboard" else "Off: Search types with Android's keyboard",
                    icon = Icons.Rounded.Keyboard, showCheck = false,
                    onClick = { vm.toggleSearchKeys() },
                    onDefault = { vm.chooseSearchKeys(false) },
                    trailing = { if (vm.searchKeys) Tag("On") else Tag("Off", Palette.Dim, default = true) },
                )

                Section("Collections")
                vm.collections.custom.forEach { c ->
                    OptionCard(
                        title = c.name,
                        subtitle = "${gameCount(c.games.size)} · A to rename or delete",
                        icon = Icons.Rounded.CollectionsBookmark, showCheck = false,
                        onClick = { go(Screen.EditCollection(c.id)) },
                    requester = req(Screen.EditCollection(c.id)),
                    )
                }
                OptionCard(
                    title = "New collection",
                    subtitle = "Then press Start on games to add them",
                    icon = Icons.Rounded.Add, showCheck = false,
                    onClick = { go(Screen.NewCollection()) },
                    requester = req(Screen.NewCollection()),
                )
                OptionCard(
                    title = "Import from ES-DE",
                    subtitle = vm.importMessage ?: "ES-DE's favorites and custom collections",
                    icon = Icons.Rounded.Download, showCheck = false,
                    onClick = { vm.importEsDeNow() },
                )

                }

                if (page == SettingsPage.Emulation) {
                    EmulationSystems(vm, first, ::req, ::go)
                    PlayerSection(
                        vm,
                        controlsRequester = req(Screen.Controls),
                        screenRequester = req(Screen.ScreenOptions),
                        openScreen = { go(Screen.ScreenOptions) },
                        openControls = { go(Screen.Controls) },
                        gamepadTestRequester = req(Screen.GamepadTest),
                        openGamepadTest = { go(Screen.GamepadTest) },
                    )
                }

                if (page == SettingsPage.Look) {
                OptionCard(
                    title = "Home screen",
                    requester = first,
                    subtitle = when (vm.homeLayout) {
                        HomeLayout.Carousel -> "Systems side by side, like ES-DE"
                        HomeLayout.Grid -> "A grid of systems, like Onion OS"
                        HomeLayout.Shelf -> "Like a game console: your games in a row, ready to play. The menu button opens the library"
                    },
                    icon = when (vm.homeLayout) {
                        HomeLayout.Carousel -> Icons.Rounded.ViewCarousel
                        HomeLayout.Grid -> Icons.Rounded.GridView
                        HomeLayout.Shelf -> Icons.Rounded.ViewDay
                    },
                    showCheck = false,
                    onClick = {
                        val all = HomeLayout.entries
                        vm.chooseHomeLayout(all[(vm.homeLayout.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseHomeLayout(HomeLayout.Shelf) },
                    trailing = { Tag(vm.homeLayout.label, default = vm.homeLayout == HomeLayout.Shelf) },
                )
                OptionCard(
                    title = "Pinned",
                    subtitle = if (vm.pins.isEmpty()) "Nothing pinned: the shelf has no Pinned row"
                    else "The shelf's bottom row: " + vm.pins.joinToString(", ") { it.title },
                    icon = Icons.Rounded.PushPin, showCheck = false,
                    onClick = { go(Screen.PinOptions) },
                    requester = req(Screen.PinOptions),
                )
                OptionCard(
                    title = "Left side menu",
                    subtitle = run {
                        val hidden = vm.menuHidden.size
                        "Home, Library, Settings…: order and what shows" + if (hidden > 0) " · $hidden hidden" else ""
                    },
                    icon = Icons.Rounded.Menu, showCheck = false,
                    onClick = { go(Screen.MenuOptions) },
                    requester = req(Screen.MenuOptions),
                )
                OptionCard(
                    title = "Left side menu look",
                    subtitle = "Its buttons as " + (if (vm.player.menuTiles) "tiles" else "a list") + ", here and in games",
                    icon = Icons.Rounded.Menu, showCheck = false,
                    onClick = { vm.toggleMenuTiles() },
                    onDefault = { vm.playerDefault { it.copy(menuTiles = false) } },
                    trailing = { Tag(if (vm.player.menuTiles) "Tiles" else "List", default = !vm.player.menuTiles) },
                )
                OptionCard(
                    title = "Right side menu",
                    subtitle = run {
                        val hidden = vm.player.panelOrder.count { vm.player.isHidden(it) }
                        "Quick settings, on home and in games: order and what shows" + if (hidden > 0) " · $hidden hidden" else ""
                    },
                    icon = Icons.Rounded.Tune, showCheck = false,
                    onClick = { go(Screen.PanelOptions) },
                    requester = req(Screen.PanelOptions),
                )
                OptionCard(
                    title = "Start on",
                    subtitle = if (vm.homeLayout == HomeLayout.Shelf) "The games in the shelf's row" else "The tile home opens on",
                    icon = Icons.Rounded.Bookmark, showCheck = false,
                    onClick = { vm.cycleHomeCollection() },
                    onDefault = { vm.chooseHomeCollection(RECENT) },
                    trailing = { Tag(vm.startChoiceName(vm.homeCollection), default = vm.homeCollection == RECENT) },
                )
                val autoRotate = rememberAutoRotate()
                val context = androidx.compose.ui.platform.LocalContext.current
                OptionCard(
                    title = "Rotation",
                    subtitle = if (autoRotate.value) "Android's auto-rotate: the screen turns with the device" else "Android's auto-rotate is off",
                    icon = Icons.Rounded.ScreenRotation, showCheck = false,
                    onClick = { autoRotate.value = app.deckard.data.SystemRotation.toggle(context) },
                    trailing = { if (autoRotate.value) Tag("On") else Tag("Off", Palette.Dim) },
                )
                val sticks = app.deckard.data.rememberStickLights()
                if (sticks.available) {
                    val lit = sticks.state.on
                    OptionCard(
                        title = "Joystick lights",
                        subtitle = if (lit) "The lights around the joysticks, everywhere on the device" else "Off: the joysticks stay dark",
                        icon = Icons.Rounded.Lightbulb, showCheck = false,
                        onClick = { sticks.toggle() },
                        trailing = { if (lit) Tag("On") else Tag("Off", Palette.Dim) },
                    )
                    OptionCard(
                        title = "Joystick light color",
                        subtitle = if (sticks.split) "One for each joystick" else "Both joysticks the same · any color, or one for each",
                        icon = Icons.Rounded.ColorLens, showCheck = false,
                        onClick = { go(Screen.StickColors) },
                        requester = req(Screen.StickColors),
                        trailing = { Tag(sticks.state.colorName, if (lit) Palette.Accent else Palette.Dim) },
                    )
                    OptionCard(
                        title = "Joystick light brightness",
                        subtitle = "A for the next step",
                        icon = Icons.Rounded.BrightnessMedium, showCheck = false,
                        onClick = { sticks.nextLevel() },
                        trailing = { Tag("${Math.round(sticks.state.level * 100)}%", if (lit) Palette.Accent else Palette.Dim) },
                    )
                }
                OptionCard(
                    title = "Full screen",
                    subtitle = if (vm.fullscreen) "Android's status bar is hidden · a swipe from the top shows it"
                    else "Android's status bar (time, battery) shows at the top",
                    icon = Icons.Rounded.Fullscreen, showCheck = false,
                    onClick = { vm.toggleFullscreen() },
                    onDefault = { if (!vm.fullscreen) vm.toggleFullscreen() },
                    trailing = { if (vm.fullscreen) Tag("On", default = true) else Tag("Off", Palette.Dim) },
                )
                OptionCard(
                    title = "Button guide",
                    subtitle = if (vm.player.buttonGuide) "What each button does, along the bottom · here and in the menus in games"
                    else "Hidden · every button still does the same",
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    onClick = { vm.toggleButtonGuide() },
                    onDefault = { vm.playerDefault { it.copy(buttonGuide = true) } },
                    trailing = { if (vm.player.buttonGuide) Tag("On", default = true) else Tag("Off", Palette.Dim) },
                )
                OptionCard(
                    title = "Accent color",
                    subtitle = "Tints the whole app",
                    icon = Icons.Rounded.Palette, showCheck = false,
                    onClick = {
                        val all = AccentColor.entries
                        vm.chooseAccent(all[(Palette.accent.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseAccent(AccentColor.Deckard) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(Palette.accent.label + if (Palette.accent == AccentColor.Deckard) " (default)" else "", style = Type.label, color = Palette.Text)
                            Box(Modifier.size(18.dp).clip(CircleShape).background(Palette.Accent))
                        }
                    },
                )
                if (LauncherCrt.supported) OptionCard(
                    title = "Screen effect",
                    subtitle = vm.launcherCrt.about,
                    icon = Icons.Rounded.Tv, showCheck = false,
                    onClick = {
                        val all = LauncherCrt.entries
                        vm.chooseLauncherCrt(all[(vm.launcherCrt.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseLauncherCrt(LauncherCrt.Off) },
                    trailing = { Tag(vm.launcherCrt.label, if (vm.launcherCrt == LauncherCrt.Off) Palette.Dim else Palette.Accent, default = vm.launcherCrt == LauncherCrt.Off) },
                )
                OptionCard(
                    title = "Sounds",
                    subtitle = vm.soundPack.about,
                    icon = Icons.Rounded.MusicNote, showCheck = false,
                    onClick = {
                        val all = SoundPack.entries
                        vm.chooseSoundPack(all[(vm.soundPack.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseSoundPack(SoundPack.Off) },
                    trailing = { Tag(vm.soundPack.label, if (vm.soundPack == SoundPack.Off) Palette.Dim else Palette.Accent, default = vm.soundPack == SoundPack.Off) },
                )
                if (vm.soundPack != SoundPack.Off) app.deckard.player.SliderCard(
                    "Sound volume", Icons.AutoMirrored.Rounded.VolumeUp,
                    value = vm.soundVolume / 100f,
                    valueLabel = "${vm.soundVolume}%" + if (vm.soundVolume == 50) " (default)" else "",
                    subtitle = "Of the media volume · left and right change it, A plays a sound",
                    onStep = { vm.chooseSoundVolume((vm.soundVolume / 5 + it) * 5) },
                    onSet = { vm.chooseSoundVolume(Math.round(it * 20) * 5) },
                    onClick = { vm.chooseSoundVolume(vm.soundVolume, sample = true) },
                    roomy = true,
                    onDefault = { vm.chooseSoundVolume(50, sample = true) },
                )
                HomePanelSection(vm)

                }

                if (page == SettingsPage.Artwork) {
                OptionCard(
                    title = "Artwork",
                    requester = first,
                    subtitle = when (vm.mediaSource) {
                        MediaSource.EsDe -> "ES-DE's artwork first, Deckard's downloads fill the gaps"
                        MediaSource.Scrape -> "Deckard's downloads, missing covers fetched after each rescan"
                        MediaSource.None -> "Off: just game names"
                    },
                    icon = Icons.Rounded.Image, showCheck = false,
                    onClick = {
                        val all = MediaSource.entries
                        vm.chooseMediaSource(all[(vm.mediaSource.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseMediaSource(MediaSource.EsDe) },
                    trailing = { Tag(vm.mediaSource.label, default = vm.mediaSource == MediaSource.EsDe) },
                )
                if (vm.mediaSource != MediaSource.None) {
                    val ap = vm.artProgress
                    val missing = remember(vm.covers, vm.systems) { vm.systems.sumOf { vm.missingCovers(it) } }
                    val downloading = vm.downloadingArt
                    val artSpinner: (@Composable () -> Unit)? = if (downloading) { { ExpressiveLoading(30.dp) } } else null
                    OptionCard(
                        title = "Scrape covers",
                        subtitle = "Pick systems, then every game or only the ones without a cover",
                        icon = Icons.Rounded.CloudDownload, showCheck = false,
                        onClick = { vm.open(Screen.ScrapeCovers) },
                    )
                    OptionCard(
                        title = if (downloading) "Downloading covers… A to stop" else "Download missing covers",
                        subtitle = when {
                            downloading && ap != null -> "${ap.system} · ${ap.done} of ${ap.total} · ${ap.found} found"
                            downloading -> "Starting"
                            vm.artResult != null -> "${vm.artResult} $missing games still without one."
                            missing == 0 -> "Every game has a cover"
                            else -> "$missing games without a cover"
                        },
                        icon = Icons.Rounded.CloudDownload, showCheck = false,
                        onClick = { if (downloading) vm.stopArtwork() else vm.downloadArtwork() },
                        trailing = artSpinner,
                    )
                    if (downloading && ap != null && ap.total > 0) WavyProgress(ap.done / ap.total.toFloat())
                }

                }

                if (page == SettingsPage.Achievements) {
                // Signing out takes a second press, so scrolling past with A never signs anyone out.
                var confirmOut by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(confirmOut) { if (confirmOut != null) { delay(4_000); confirmOut = null } }
                OptionCard(
                    title = vm.raUser ?: "Sign in",
                    subtitle = when {
                        vm.raUser == null -> "See achievements for your games"
                        confirmOut == "web" -> "Press A again to sign out"
                        else -> "Signed in · details pages and achievement lists"
                    },
                    icon = Icons.Rounded.EmojiEvents, showCheck = false,
                    requester = first,
                    onClick = {
                        when {
                            vm.raUser == null -> vm.open(Screen.RaSignIn)
                            confirmOut == "web" -> { confirmOut = null; vm.signOutRa() }
                            else -> confirmOut = "web"
                        }
                    },
                )
                if (vm.raUser != null) OptionCard(
                    title = "Want to Play",
                    subtitle = when {
                        confirmOut == "site" -> "Press A again to sign out of retroachievements.org"
                        vm.webSignedIn -> "Signed in on retroachievements.org · games can be added from their options (Start)"
                        else -> "To add games from their options, sign in on retroachievements.org once"
                    },
                    icon = Icons.Rounded.BookmarkAdded, showCheck = false,
                    onClick = {
                        when {
                            !vm.webSignedIn -> vm.openWebSignIn()
                            confirmOut == "site" -> { confirmOut = null; vm.webSignOut() }
                            else -> confirmOut = "site"
                        }
                    },
                    trailing = { Tag(if (vm.webSignedIn) "Signed in" else "Sign in", if (vm.webSignedIn) Palette.Accent else Palette.Dim) },
                )
                LaunchedEffect(Unit) { vm.sendQueuedUnlocks(quiet = true) }
                OptionCard(
                    title = vm.raPlayUser?.let { "Earning as $it" } ?: "Earn achievements in Deckard",
                    subtitle = when {
                        vm.raPlayUser == null -> "For games in the built-in player. Needs your password once"
                        confirmOut == "play" -> "Press A again to sign out"
                        else -> "Signed in · unlocks from the built-in player"
                    },
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    onClick = {
                        when {
                            vm.raPlayUser == null -> vm.open(Screen.RaPlaySignIn)
                            confirmOut == "play" -> { confirmOut = null; vm.signOutPlay() }
                            else -> confirmOut = "play"
                        }
                    },
                )
                if (vm.raPlayUser != null) {
                    OptionCard(
                        title = "Mode",
                        subtitle = when (vm.raMode) {
                            RaMode.Off -> "No achievements in the built-in player"
                            RaMode.Casual -> "Save states allowed; works offline, unlocks sent later"
                            RaMode.Hardcore -> "No save states; needs a connection. Counts once RetroAchievements approves Deckard"
                        },
                        icon = Icons.Rounded.Tune, showCheck = false,
                        onClick = { vm.cycleRaMode() },
                        onDefault = { vm.chooseRaMode(RaMode.Casual) },
                        trailing = { Tag(vm.raMode.label, default = vm.raMode == RaMode.Casual) },
                    )
                    if (vm.raWaiting > 0 || vm.raSendResult != null) {
                        OptionCard(
                            title = if (vm.raSending) "Sending…" else when (vm.raWaiting) {
                                0 -> "Unlocks sent"
                                1 -> "1 unlock waiting to be sent"
                                else -> "${vm.raWaiting} unlocks waiting to be sent"
                            },
                            subtitle = vm.raSendResult ?: "Earned offline · press A to send now",
                            icon = Icons.Rounded.CloudUpload, showCheck = false,
                            onClick = { vm.sendQueuedUnlocks() },
                        )
                    }
                }

                }

                if (page == SettingsPage.Sync) SyncSection(vm, first)

                if (page == SettingsPage.Data) {
                OptionCard(
                    title = "Backups",
                    subtitle = vm.backupDir?.let { d ->
                        Storage.pretty(d) + if (vm.backupAuto) " · automatic" else " · by hand"
                    } ?: "Settings, collections and play time to a folder",
                    icon = Icons.Rounded.Backup, showCheck = false,
                    onClick = { go(Screen.Backups) },
                    requester = req(Screen.Backups) ?: first,
                )
                OptionCard(
                    title = "Play time",
                    subtitle = if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) + " in all" +
                        (if (vm.otherDevices.isNotEmpty()) " · with your other devices" else "") else "Counted for every game started from Deckard",
                    icon = Icons.Rounded.Timer, showCheck = false,
                    onClick = { go(Screen.PlayTime) },
                    requester = req(Screen.PlayTime),
                )
                if (app.deckard.data.RetroShelf.available) OptionCard(
                    title = "RetroShelf",
                    subtitle = vm.rsLink?.let { l ->
                        "Linked as " + (l.deviceName ?: "this handheld") + if (vm.rsQueued > 0) " · ${vm.rsQueued} waiting" else ""
                    } ?: "Your play time on retroshelf.org · A to link",
                    icon = Icons.Rounded.Public, showCheck = false,
                    onClick = { go(Screen.RetroShelfLink) },
                    requester = req(Screen.RetroShelfLink),
                    trailing = if (vm.rsLink != null) { { Tag("Linked") } } else null,
                )

                }

                if (page == SettingsPage.Deckard) {
                UpdateSection(vm, version, open = { go(Screen.Update) }, requester = req(Screen.Update) ?: first)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                var isHome by remember { mutableStateOf(isHomeApp(ctx)) }
                LaunchedEffect(vm.resumeTick) { isHome = isHomeApp(ctx) }
                val askHome = rememberHomeAppRequest { isHome = isHomeApp(ctx) }
                OptionCard(
                    title = "Home app",
                    subtitle = if (isHome) "Deckard: the Home button opens it · A to change" else "A makes Deckard the home app, so the Home button opens it",
                    icon = Icons.Rounded.Home, showCheck = false,
                    onClick = askHome,
                    trailing = { if (isHome) Tag("Deckard") else Tag("Other", Palette.Dim) },
                )
                OptionCard(
                    title = "Run setup again",
                    subtitle = "Storage, ROM folder, artwork, achievements and home screen",
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    onClick = { vm.restartSetup() },
                )
                Section("About")
                AboutSection(last = last, first = first)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (DefaultAction.action != null) HintBar("DPad" to "Move", "A" to if (page == null) "Open" else "Change", "X" to "Default", "B" to "Back")
        else HintBar("DPad" to "Move", "A" to if (page == null) "Open" else "Change", "B" to "Back")
    }
}

/**
 * Settings → Emulation's first part: each system's emulator (A changes it), each
 * built-in emulator's own settings, and the DS's screens.
 */
@Composable
private fun EmulationSystems(vm: AppViewModel, first: FocusRequester, req: (Screen) -> FocusRequester?, go: (Screen) -> Unit) {
    val systems = vm.systems
    Section("Systems")
    if (systems.isEmpty()) Text("No systems yet: pick a ROM folder in Library.", style = Type.body, color = Palette.Dim)
    systems.forEachIndexed { i, sg ->
        val o = remember(sg.system.id, vm.emulatorTick, vm.resumeTick) { vm.launchOption(sg.system.id) }
        val isDefault = remember(sg.system.id, vm.emulatorTick, vm.resumeTick) { o != null && vm.defaultLaunchOption(sg.system.id)?.id == o.id }
        val builtIn = o?.builtIn != null
        OptionCard(
            title = sg.system.name,
            onDefault = { vm.resetEmulator(sg.system.id) },
            subtitle = (o?.label?.let { if (isDefault) withDefault(it) else it } ?: "No emulator installed") +
                if (builtIn) " · " + vm.player.filter(sg.system.id).label + " · " + vm.player.scaling(sg.system.id).label else "",
            icon = Icons.Rounded.Memory, showCheck = false,
            requester = req(Screen.Emulator(sg.system.id)) ?: if (i == 0) first else null,
            onClick = { vm.emulatorFocus = sg.system.id; go(Screen.Emulator(sg.system.id)) },
            trailing = if (o == null) { { Tag("Missing", Palette.Error) } } else null,
        )
    }
    Section("Emulator settings")
    run {
        val on = vm.player.resolutionToScreen
        val ctx = LocalContext.current
        val screen = remember { app.deckard.data.CoreOptions.screenSize(ctx) }
        OptionCard(
            title = "Resolution up to the screen",
            subtitle = (if (on) "Every emulator's resolution choices stop at the first that fills the screen" +
                (screen?.let { " (${it.first}×${it.second})" } ?: "")
            else "Every resolution each emulator has, even past the screen's") + " · N64, PSP, DS and GameCube",
            icon = Icons.Rounded.AspectRatio, showCheck = false,
            onClick = { vm.toggleResolutionToScreen() },
            trailing = { Tag(if (on) "On" else "Off", if (on) Palette.Accent else Palette.Dim, default = on) },
        )
    }
    val used = remember(systems, vm.emulatorTick, vm.resumeTick) {
        val ids = systems.mapNotNull { vm.launchOption(it.system.id)?.builtIn }.toSet()
        app.deckard.player.BuiltInCores.all.filter { it.id in ids }.ifEmpty { app.deckard.player.BuiltInCores.all }
    }
    used.forEachIndexed { i, core ->
        val changed = vm.player.coreOptions[core.id]?.size ?: 0
        val known = remember(core.id, vm.player) { vm.coreOptionList(core.id) != null }
        OptionCard(
            title = core.name,
            subtitle = when {
                !known -> "Its own settings show here once a game has run on it"
                changed == 0 -> "Its own settings, all at their defaults"
                else -> "$changed changed from the defaults"
            },
            icon = Icons.Rounded.Tune, showCheck = false,
            requester = req(Screen.CoreOptions(core.id)) ?: if (systems.isEmpty() && i == 0) first else null,
            onClick = { go(Screen.CoreOptions(core.id)) },
            trailing = if (changed > 0) { { Tag("$changed changed") } } else null,
        )
    }
    if (systems.any { it.system.id == "nds" }) {
        Section("Nintendo DS screens")
        OptionCard(
            title = "Screen layout",
            subtitle = vm.player.dsLayout.about,
            icon = Icons.Rounded.ViewAgenda, showCheck = false,
            onClick = { vm.cycleDsLayout() },
            onDefault = { vm.playerDefault { it.copy(dsLayout = app.deckard.data.DsLayout.Stacked) } },
            trailing = { Tag(vm.player.dsLayout.label, default = vm.player.dsLayout == app.deckard.data.DsLayout.Stacked) },
        )
        for (slot in 1..3) {
            val layout = app.deckard.data.DsLayout.custom(slot)
            val placed = vm.player.customScreens(slot, false) != null || vm.player.customScreens(slot, true) != null
            OptionCard(
                title = "${layout.label}: move and resize screens",
                subtitle = (if (placed) "Your placement" else "Not placed yet") +
                    (if (vm.player.dsLayout == layout) " · in use" else " · A edits it and puts it in use") +
                    if (slot == 1) " · also in a game's menu" else "",
                icon = Icons.Rounded.OpenWith, showCheck = false,
                requester = req(Screen.DsLayoutEdit(slot)),
                onClick = { go(Screen.DsLayoutEdit(slot)) },
                trailing = if (vm.player.dsLayout == layout) { { Tag("In use") } } else null,
            )
        }
    }
}

/** The first page: each section with what's in it. */
@Composable
private fun SectionList(vm: AppViewModel, first: FocusRequester, last: FocusRequester, returning: FocusRequester, returnTo: Screen?) {
    fun open(p: SettingsPage) { vm.settingsSectionReturn = p.name; vm.open(Screen.SettingsSection(p.name)) }
    fun req(p: SettingsPage, default: FocusRequester?) = if (returnTo == Screen.SettingsSection(p.name)) returning else default
    val missing = remember(vm.systems, vm.emulatorTick, vm.resumeTick) {
        vm.systems.count { vm.launchOption(it.system.id) == null }
    }
    @Composable
    fun card(p: SettingsPage, icon: androidx.compose.ui.graphics.vector.ImageVector, requester: FocusRequester? = null,
             modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) =
        OptionCard(
            title = p.title, subtitle = p.about, icon = icon, showCheck = false,
            onClick = { open(p) }, requester = req(p, requester), modifier = modifier, trailing = trailing,
        )
    card(SettingsPage.Library, Icons.Rounded.Folder, first, Modifier.wrapFocus(up = last))
    card(SettingsPage.Emulation, Icons.Rounded.SportsEsports, trailing = if (missing > 0) { { Tag("$missing missing", Palette.Error) } } else null)
    card(SettingsPage.Look, Icons.Rounded.Palette)
    card(SettingsPage.Artwork, Icons.Rounded.Image)
    card(SettingsPage.Achievements, Icons.Rounded.EmojiEvents, trailing = vm.raUser?.let { u -> { Tag(u) } })
    card(SettingsPage.Sync, Icons.Rounded.Sync)
    card(SettingsPage.Data, Icons.Rounded.Backup)
    card(
        SettingsPage.Deckard, Icons.Rounded.Info, last, Modifier.wrapFocus(down = first),
        trailing = vm.newRelease?.let { r -> { Tag("${r.version} is out") } },
    )
}

@Composable
internal fun Section(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

/** Settings → RetroAchievements sign-in, reusing the setup step. */
@Composable
fun RaSignInScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f)) { AchievementsStep(vm, onNext = { vm.back() }) }
        HintBar("DPad" to "Move", "A" to "Select", "B" to "Back")
    }
}

/** Settings → earn achievements in the built-in player: username and password, traded once for a token. */
@Composable
fun RaPlaySignInScreen(vm: AppViewModel) {
    var user by rememberSaveable { mutableStateOf(vm.raPlayUser ?: vm.raUser.orEmpty()) }
    var password by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.clearRaError() }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Palette.Accent,
        unfocusedBorderColor = Palette.Faint,
        focusedLabelColor = Palette.Accent,
        unfocusedLabelColor = Palette.Dim,
        cursorColor = Palette.Accent,
        focusedTextColor = Palette.Text,
        unfocusedTextColor = Palette.Text,
    )
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Earn achievements in Deckard", style = Type.headline, color = Palette.Text)
                Text(
                    "Games in the built-in player unlock achievements on your RetroAchievements account. " +
                        "Sign in with your password once: Deckard keeps only the sign-in token RetroAchievements " +
                        "sends back, never the password.",
                    style = Type.body, color = Palette.Dim,
                )
                OutlinedTextField(
                    value = user, onValueChange = { user = it },
                    label = { Text("Username") }, singleLine = true,
                    shape = RoundedCornerShape(18.dp), colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(18.dp), colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                vm.raError?.let { Text(it, style = Type.body, color = Palette.Error) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(
                        if (vm.raBusy) "Signing in…" else "Sign in",
                        { vm.signInPlay(user, password) { password = ""; vm.back() } },
                        icon = Icons.Rounded.EmojiEvents,
                        primary = true,
                        enabled = !vm.raBusy && user.isNotBlank() && password.isNotEmpty(),
                    )
                    if (vm.raBusy) ExpressiveLoading(32.dp)
                }
            }
        }
        HintBar("DPad" to "Move", "A" to "Select", "B" to "Back")
    }
}
