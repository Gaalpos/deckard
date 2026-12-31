package app.deckard.ui

import app.deckard.data.panelOrder
import app.deckard.data.isHidden

import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Language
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
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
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
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapVert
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
import app.deckard.Lang
import app.deckard.tr
import kotlinx.coroutines.delay
import app.deckard.data.MediaSource
import app.deckard.data.PinnedPlace
import app.deckard.data.RaMode
import app.deckard.data.Storage

/** Settings' sections: each has its own page, listed on the first one with what's in it. */
private enum class SettingsPage(val title: String, val about: String) {
    Library(tr("Library"), tr("ROM folder, rescan, new games on start, collections and the Search keyboard")),
    Emulation(tr("Emulation"), tr("A page for each emulator, speed, controls, back buttons and the screen")),
    Look(tr("Look and feel"), tr("Home screen, the shelf's rows, rotation, accent color, effects and sounds")),
    LeftPanel(tr("Left panel"), tr("Home, Library, Settings…: look, how it opens, order and what shows")),
    RightPanel(tr("Right panel"), tr("The quick settings: look, how they open, order and what shows")),
    GameMenu(tr("Game menu"), tr("Resume, Save state…: look and how it opens")),
    Artwork(tr("Artwork"), tr("Where covers come from, and downloading missing ones")),
    Achievements("RetroAchievements", tr("Sign-in, Want to Play and achievements in the built-in player")),
    Sync(tr("Sync"), tr("Syncthing-Fork around play, and how your folders are doing")),
    Data(tr("Your data"), tr("Backups, play time and RetroShelf")),
    Deckard("Deckard", tr("Updates, the home app, running setup again, and links")),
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
        if (page == null) Text(tr("Settings"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp))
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
                    title = tr("ROM folder"),
                    subtitle = vm.romRoot?.let { Storage.pretty(it) } ?: tr("Not set"),
                    icon = Icons.Rounded.Folder, showCheck = false,
                    onClick = { runCatching { picker.launch(null) } },
                    requester = first,
                )
                val p = vm.scan
                val spinner: (@Composable () -> Unit)? = if (vm.scanning) { { ExpressiveLoading(30.dp) } } else null
                OptionCard(
                    title = if (vm.scanning) tr("Scanning…") else tr("Rescan library"),
                    subtitle = if (vm.scanning && p != null) tr("{0} · {1} games so far", p.current.ifEmpty { tr("Starting") }, p.games)
                    else tr("{0} on {1} systems", gameCount(vm.totalGames), vm.systems.size),
                    icon = Icons.Rounded.Refresh, showCheck = false,
                    onClick = { vm.rescan() },
                    trailing = spinner,
                )
                if (vm.scanning && p != null && p.total > 0) WavyProgress(p.done / p.total.toFloat())
                OptionCard(
                    title = tr("Look for new games on start"),
                    subtitle = if (vm.autoScan) tr("In the background, after the library you had shows")
                    else tr("Off: only Rescan library finds new games"),
                    icon = Icons.Rounded.Refresh, showCheck = false,
                    onClick = { vm.toggleAutoScan() },
                    onDefault = { vm.chooseAutoScan(true) },
                    trailing = { SwitchMark(vm.autoScan, default = vm.autoScan) },
                )
                OptionCard(
                    title = tr("D-pad keyboard on Search"),
                    subtitle = if (vm.searchKeys) tr("On-screen keys beside Android's keyboard") else tr("Off: Search types with Android's keyboard"),
                    icon = Icons.Rounded.Keyboard, showCheck = false,
                    onClick = { vm.toggleSearchKeys() },
                    onDefault = { vm.chooseSearchKeys(false) },
                    trailing = { SwitchMark(vm.searchKeys, default = !vm.searchKeys) },
                )

                Section(tr("Collections"))
                vm.collections.custom.forEach { c ->
                    OptionCard(
                        title = c.name,
                        subtitle = tr("{0} · A to rename or delete", gameCount(c.games.size)),
                        icon = Icons.Rounded.CollectionsBookmark, showCheck = false,
                        onClick = { go(Screen.EditCollection(c.id)) },
                    requester = req(Screen.EditCollection(c.id)),
                    )
                }
                OptionCard(
                    title = tr("New collection"),
                    subtitle = tr("Then press Start on games to add them"),
                    icon = Icons.Rounded.Add, showCheck = false,
                    onClick = { go(Screen.NewCollection()) },
                    requester = req(Screen.NewCollection()),
                )
                OptionCard(
                    title = tr("Import from ES-DE"),
                    subtitle = vm.importMessage ?: tr("ES-DE's favorites and custom collections"),
                    icon = Icons.Rounded.Download, showCheck = false,
                    onClick = { vm.importEsDeNow() },
                )

                }

                if (page == SettingsPage.Emulation) {
                    EmulationSystems(vm, first, ::req, ::go)
                    GamePlace(vm)
                    PlayerSection(
                        vm,
                        controlsRequester = req(Screen.Controls),
                        screenRequester = req(Screen.ScreenOptions),
                        openScreen = { go(Screen.ScreenOptions) },
                        openControls = { go(Screen.Controls) },
                        gamepadTestRequester = req(Screen.GamepadTest),
                        openGamepadTest = { go(Screen.GamepadTest) },
                        backButtonsRequester = req(Screen.BackButtons),
                        openBackButtons = { go(Screen.BackButtons) },
                    )
                }

                if (page == SettingsPage.Look) {
                OptionCard(
                    title = tr("Home screen"),
                    requester = first,
                    subtitle = when (vm.homeLayout) {
                        HomeLayout.Carousel -> tr("Systems side by side, like ES-DE")
                        HomeLayout.Grid -> tr("A grid of systems, like Onion OS")
                        HomeLayout.Shelf -> tr("Like a game console: your games in a row, ready to play. The menu button opens the library")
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
                if (vm.homeLayout == HomeLayout.Shelf) OptionCard(
                    title = if (vm.shelf.key == FAVORITES) tr("Recently played row") else tr("Favorites row"),
                    subtitle = if (vm.homeSecondRow) tr("The shelf's second row, when there's something in it") else tr("Hidden: the first row has its place"),
                    icon = Icons.Rounded.Star, showCheck = false,
                    onClick = { vm.showSecondRow(!vm.homeSecondRow) },
                    onDefault = { vm.showSecondRow(true) },
                    trailing = { SwitchMark(vm.homeSecondRow, default = vm.homeSecondRow) },
                )
                OptionCard(
                    title = tr("Pinned"),
                    subtitle = if (vm.pins.isEmpty()) tr("Nothing pinned: the shelf has no Pinned row")
                    else tr("What it shows and in which order: ") + vm.pins.joinToString(", ") { it.title },
                    icon = Icons.Rounded.PushPin, showCheck = false,
                    onClick = { go(Screen.PinOptions) },
                    requester = req(Screen.PinOptions),
                )
                if (vm.homeLayout == HomeLayout.Shelf && vm.pins.isNotEmpty()) OptionCard(
                    title = tr("Pinned row's place"),
                    subtitle = vm.pinnedPlace.about,
                    icon = Icons.Rounded.SwapVert, showCheck = false,
                    onClick = { vm.choosePinnedPlace(PinnedPlace.entries.let { it[(vm.pinnedPlace.ordinal + 1) % it.size] }) },
                    onDefault = { vm.choosePinnedPlace(PinnedPlace.Bottom) },
                    trailing = { Tag(vm.pinnedPlace.label, default = vm.pinnedPlace == PinnedPlace.Bottom) },
                )
                OptionCard(
                    title = tr("Start on"),
                    subtitle = if (vm.homeLayout == HomeLayout.Shelf) tr("The games in the shelf's row") else tr("The tile home opens on"),
                    icon = Icons.Rounded.Bookmark, showCheck = false,
                    onClick = { vm.cycleHomeCollection() },
                    onDefault = { vm.chooseHomeCollection(RECENT) },
                    trailing = { Tag(vm.startChoiceName(vm.homeCollection), default = vm.homeCollection == RECENT) },
                )
                val autoRotate = rememberAutoRotate()
                val context = androidx.compose.ui.platform.LocalContext.current
                OptionCard(
                    title = tr("Rotation"),
                    subtitle = if (autoRotate.value) tr("Android's auto-rotate: the screen turns with the device") else tr("Android's auto-rotate is off"),
                    icon = Icons.Rounded.ScreenRotation, showCheck = false,
                    onClick = { autoRotate.value = app.deckard.data.SystemRotation.toggle(context) },
                    trailing = { SwitchMark(autoRotate.value) },
                )
                val sticks = app.deckard.data.rememberStickLights()
                if (sticks.available) OptionCard(
                    title = tr("Joystick lights"),
                    subtitle = tr("On or off, rainbow and pulse, brightness, and any color for each joystick"),
                    icon = Icons.Rounded.Lightbulb, showCheck = false,
                    onClick = { go(Screen.StickLights) },
                    requester = req(Screen.StickLights),
                    trailing = {
                        when {
                            !sticks.state.on -> Tag(tr("Off"), Palette.Dim)
                            sticks.effect != app.deckard.data.StickLights.Effect.Steady -> Tag(sticks.effect.label)
                            else -> Tag(sticks.state.colorName)
                        }
                    },
                )
                OptionCard(
                    title = if (Lang.current == Lang.Language.English) "Language" else tr("Language") + " · Language",
                    subtitle = tr("Deckard's own · A changes it, and Deckard starts over. The games' is in Emulation"),
                    icon = Icons.Rounded.Language, showCheck = false,
                    onClick = {
                        val all = Lang.Language.entries
                        Lang.choose(context, all[(Lang.current.ordinal + 1) % all.size])
                    },
                    onDefault = { Lang.choose(context, null) },
                    trailing = { Tag(Lang.current.label, default = Lang.current == Lang.ofDevice()) },
                )
                OptionCard(
                    title = tr("Full screen"),
                    subtitle = if (vm.fullscreen) tr("Android's status bar is hidden · a swipe from the top shows it")
                    else tr("Android's status bar (time, battery) shows at the top"),
                    icon = Icons.Rounded.Fullscreen, showCheck = false,
                    onClick = { vm.toggleFullscreen() },
                    onDefault = { if (!vm.fullscreen) vm.toggleFullscreen() },
                    trailing = { SwitchMark(vm.fullscreen, default = vm.fullscreen) },
                )
                OptionCard(
                    title = tr("Button guide"),
                    subtitle = if (vm.player.buttonGuide) tr("What each button does, along the bottom · here and in the menus in games")
                    else tr("Hidden · every button still does the same"),
                    icon = Icons.Rounded.SportsEsports, showCheck = false,
                    onClick = { vm.toggleButtonGuide() },
                    onDefault = { vm.playerDefault { it.copy(buttonGuide = true) } },
                    trailing = { SwitchMark(vm.player.buttonGuide, default = vm.player.buttonGuide) },
                )
                OptionCard(
                    title = tr("Accent color"),
                    subtitle = tr("Tints the whole app"),
                    icon = Icons.Rounded.Palette, showCheck = false,
                    onClick = {
                        val all = AccentColor.entries
                        vm.chooseAccent(all[(Palette.accent.ordinal + 1) % all.size])
                    },
                    onDefault = { vm.chooseAccent(AccentColor.Deckard) },
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(Palette.accent.label + if (Palette.accent == AccentColor.Deckard) tr(" (default)") else "", style = Type.label, color = Palette.Text)
                            Box(Modifier.size(18.dp).clip(CircleShape).background(Palette.Accent))
                        }
                    },
                )
                OptionCard(
                    title = tr("Liquid glass"),
                    subtitle = tr("See-through cards and panels over a soft picture, here and in games"),
                    icon = Icons.Rounded.BlurOn, showCheck = false,
                    onClick = { vm.chooseGlass(!Glass.on) },
                    onDefault = { vm.chooseGlass(false) },
                    trailing = { SwitchMark(Glass.on, default = !Glass.on) },
                )
                if (Glass.on) {
                    val clear = Math.round(Glass.amount * 100)
                    app.deckard.player.SliderCard(
                        tr("Transparency"), Icons.Rounded.Opacity,
                        value = Glass.amount,
                        valueLabel = "$clear%" + if (clear == Glass.DEFAULT) tr(" (default)") else "",
                        subtitle = tr("How see-through the glass is · left and right change it"),
                        onStep = { vm.chooseGlassAmount((clear / 5 + it) * 5) },
                        onSet = { vm.chooseGlassAmount(Math.round(it * 20) * 5) },
                        onClick = {},
                        roomy = true,
                        onDefault = { vm.chooseGlassAmount(Glass.DEFAULT) },
                    )
                }
                if (LauncherCrt.supported) OptionCard(
                    title = tr("Screen effect"),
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
                    title = tr("Sounds"),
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
                    tr("Sound volume"), Icons.AutoMirrored.Rounded.VolumeUp,
                    value = vm.soundVolume / 100f,
                    valueLabel = "${vm.soundVolume}%" + if (vm.soundVolume == 50) tr(" (default)") else "",
                    subtitle = tr("Of the media volume · left and right change it, A plays a sound"),
                    onStep = { vm.chooseSoundVolume((vm.soundVolume / 5 + it) * 5) },
                    onSet = { vm.chooseSoundVolume(Math.round(it * 20) * 5) },
                    onClick = { vm.chooseSoundVolume(vm.soundVolume, sample = true) },
                    roomy = true,
                    onDefault = { vm.chooseSoundVolume(50, sample = true) },
                )
                }

                if (page == SettingsPage.Artwork) {
                OptionCard(
                    title = tr("Artwork"),
                    requester = first,
                    subtitle = when (vm.mediaSource) {
                        MediaSource.EsDe -> tr("ES-DE's artwork first, Deckard's downloads fill the gaps")
                        MediaSource.Scrape -> tr("Deckard's downloads, missing covers fetched after each rescan")
                        MediaSource.None -> tr("Off: just game names")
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
                        title = tr("Scrape covers"),
                        subtitle = tr("Pick systems, then every game or only the ones without a cover"),
                        icon = Icons.Rounded.CloudDownload, showCheck = false,
                        onClick = { vm.open(Screen.ScrapeCovers) },
                    )
                    OptionCard(
                        title = if (downloading) tr("Downloading covers… A to stop") else tr("Download missing covers"),
                        subtitle = when {
                            downloading && ap != null -> tr("{0} · {1} of {2} · {3} found", ap.system, ap.done, ap.total, ap.found)
                            downloading -> tr("Starting")
                            vm.artResult != null -> tr("{0} {1} games still without one.", vm.artResult, missing)
                            missing == 0 -> tr("Every game has a cover")
                            else -> tr("{0} games without a cover", missing)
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
                    title = vm.raUser ?: tr("Sign in"),
                    subtitle = when {
                        vm.raUser == null -> tr("See achievements for your games")
                        confirmOut == "web" -> tr("Press A again to sign out")
                        else -> tr("Signed in · details pages and achievement lists")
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
                    title = tr("Want to Play"),
                    subtitle = when {
                        confirmOut == "site" -> tr("Press A again to sign out of retroachievements.org")
                        vm.webSignedIn -> tr("Signed in on retroachievements.org · games can be added from their options (Start)")
                        else -> tr("To add games from their options, sign in on retroachievements.org once")
                    },
                    icon = Icons.Rounded.BookmarkAdded, showCheck = false,
                    onClick = {
                        when {
                            !vm.webSignedIn -> vm.openWebSignIn()
                            confirmOut == "site" -> { confirmOut = null; vm.webSignOut() }
                            else -> confirmOut = "site"
                        }
                    },
                    trailing = { Tag(if (vm.webSignedIn) tr("Signed in") else tr("Sign in"), if (vm.webSignedIn) Palette.Accent else Palette.Dim) },
                )
                LaunchedEffect(Unit) { vm.sendQueuedUnlocks(quiet = true) }
                OptionCard(
                    title = vm.raPlayUser?.let { tr("Earning as {0}", it) } ?: tr("Earn achievements in Deckard"),
                    subtitle = when {
                        vm.raPlayUser == null -> tr("For games in the built-in player. Needs your password once")
                        confirmOut == "play" -> tr("Press A again to sign out")
                        else -> tr("Signed in · unlocks from the built-in player")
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
                        title = tr("Mode"),
                        subtitle = when (vm.raMode) {
                            RaMode.Off -> tr("No achievements in the built-in player")
                            RaMode.Casual -> tr("Save states allowed; works offline, unlocks sent later")
                            RaMode.Hardcore -> tr("No save states; needs a connection. Counts once RetroAchievements approves Deckard")
                        },
                        icon = Icons.Rounded.Tune, showCheck = false,
                        onClick = { vm.cycleRaMode() },
                        onDefault = { vm.chooseRaMode(RaMode.Casual) },
                        trailing = { Tag(vm.raMode.label, default = vm.raMode == RaMode.Casual) },
                    )
                    if (vm.raUser != null) OptionCard(
                        title = tr("Games ready offline"),
                        subtitle = tr("The ones that earn achievements without a connection"),
                        icon = Icons.Rounded.CloudOff, showCheck = false,
                        onClick = { vm.openOfflineGames() },
                    )
                    if (vm.raWaiting > 0 || vm.raSendResult != null) {
                        OptionCard(
                            title = if (vm.raSending) tr("Sending…") else when (vm.raWaiting) {
                                0 -> tr("Unlocks sent")
                                1 -> tr("1 unlock waiting to be sent")
                                else -> tr("{0} unlocks waiting to be sent", vm.raWaiting)
                            },
                            subtitle = vm.raSendResult ?: tr("Earned offline · press A to send now"),
                            icon = Icons.Rounded.CloudUpload, showCheck = false,
                            onClick = { vm.sendQueuedUnlocks() },
                        )
                    }
                }
                val sound = vm.player.unlockSound
                val ctx = androidx.compose.ui.platform.LocalContext.current
                fun choose(s: app.deckard.data.UnlockSound) { vm.playerDefault { it.copy(unlockSound = s) }; s.play(ctx) }
                OptionCard(
                    title = tr("Achievement sound"),
                    subtitle = if (sound == app.deckard.data.UnlockSound.Off) tr("Earning one makes no sound") else tr("Played when you earn one in the built-in player"),
                    icon = Icons.AutoMirrored.Rounded.VolumeUp, showCheck = false,
                    onClick = { choose(app.deckard.data.UnlockSound.entries.let { it[(sound.ordinal + 1) % it.size] }) },
                    onDefault = { choose(app.deckard.data.UnlockSound.Chime) },
                    trailing = { Tag(sound.label, if (sound == app.deckard.data.UnlockSound.Off) Palette.Dim else Palette.Accent, default = sound == app.deckard.data.UnlockSound.Chime) },
                )
                val place = vm.player.noticePlace
                OptionCard(
                    title = tr("Where notifications appear"),
                    subtitle = tr("Achievements and the player's other messages, over the game"),
                    icon = Icons.Rounded.PictureInPictureAlt, showCheck = false,
                    onClick = { vm.playerDefault { it.copy(noticePlace = app.deckard.data.NoticePlace.entries.let { all -> all[(place.ordinal + 1) % all.size] }) } },
                    onDefault = { vm.playerDefault { it.copy(noticePlace = app.deckard.data.NoticePlace.Top) } },
                    trailing = { Tag(place.label, default = place == app.deckard.data.NoticePlace.Top) },
                )

                }

                if (page == SettingsPage.Sync) SyncSection(vm, first)

                if (page == SettingsPage.Data) {
                OptionCard(
                    title = tr("Backups"),
                    subtitle = vm.backupDir?.let { d ->
                        Storage.pretty(d) + if (vm.backupAuto) tr(" · automatic") else tr(" · by hand")
                    } ?: tr("Settings, collections and play time to a folder"),
                    icon = Icons.Rounded.Backup, showCheck = false,
                    onClick = { go(Screen.Backups) },
                    requester = req(Screen.Backups) ?: first,
                )
                OptionCard(
                    title = tr("Play time"),
                    subtitle = if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) + tr(" in all") +
                        (if (vm.otherDevices.isNotEmpty()) tr(" · with your other devices") else "") else tr("Counted for every game started from Deckard"),
                    icon = Icons.Rounded.Timer, showCheck = false,
                    onClick = { go(Screen.PlayTime) },
                    requester = req(Screen.PlayTime),
                )
                if (app.deckard.data.RetroShelf.available) OptionCard(
                    title = "RetroShelf",
                    subtitle = vm.rsLink?.let { l ->
                        tr("Linked as ") + (l.deviceName ?: tr("this handheld")) + if (vm.rsQueued > 0) tr(" · {0} waiting", vm.rsQueued) else ""
                    } ?: tr("Your play time on retroshelf.org · A to link"),
                    icon = Icons.Rounded.Public, showCheck = false,
                    onClick = { go(Screen.RetroShelfLink) },
                    requester = req(Screen.RetroShelfLink),
                    trailing = if (vm.rsLink != null) { { Tag(tr("Linked")) } } else null,
                )

                }

                if (page == SettingsPage.Deckard) {
                UpdateSection(vm, version, open = { go(Screen.Update) }, requester = req(Screen.Update) ?: first)
                val ctx = androidx.compose.ui.platform.LocalContext.current
                var isHome by remember { mutableStateOf(isHomeApp(ctx)) }
                LaunchedEffect(vm.resumeTick) { isHome = isHomeApp(ctx) }
                val askHome = rememberHomeAppRequest { isHome = isHomeApp(ctx) }
                OptionCard(
                    title = tr("Home app"),
                    subtitle = if (isHome) tr("Deckard: the Home button opens it · A to change") else tr("A makes Deckard the home app, so the Home button opens it"),
                    icon = Icons.Rounded.Home, showCheck = false,
                    onClick = askHome,
                    trailing = { if (isHome) Tag("Deckard") else Tag(tr("Other"), Palette.Dim) },
                )
                OptionCard(
                    title = tr("Run setup again"),
                    subtitle = tr("Storage, ROM folder, artwork, achievements and home screen"),
                    icon = Icons.Rounded.RestartAlt, showCheck = false,
                    onClick = { vm.restartSetup() },
                )
                val newCrashes = vm.crashes.count { it.unread }
                OptionCard(
                    title = tr("Crash reports"),
                    subtitle = if (vm.crashes.isEmpty()) tr("None: nothing has crashed.") else tr("What happened when Deckard or a game closed by an error"),
                    icon = Icons.Rounded.BugReport, showCheck = false,
                    onClick = { go(Screen.Crashes) },
                    requester = req(Screen.Crashes),
                    trailing = if (newCrashes > 0) { { Tag(tr("{0} new", newCrashes)) } } else null,
                )
                Section(tr("About"))
                AboutSection(last = last, first = first)
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (DefaultAction.action != null) HintBar("DPad" to tr("Move"), "A" to if (page == null) tr("Open") else tr("Change"), "X" to tr("Default"), "B" to tr("Back"))
        else HintBar("DPad" to tr("Move"), "A" to if (page == null) tr("Open") else tr("Change"), "B" to tr("Back"))
    }
}

/**
 * Settings → Emulation's first part: each system's emulator (A changes it), and each
 * built-in emulator's page, with everything about its games.
 */
@Composable
private fun EmulationSystems(vm: AppViewModel, first: FocusRequester, req: (Screen) -> FocusRequester?, go: (Screen) -> Unit) {
    val systems = vm.systems
    Section(tr("Systems"))
    if (systems.isEmpty()) Text(tr("No systems yet: pick a ROM folder in Library."), style = Type.body, color = Palette.Dim)
    systems.forEachIndexed { i, sg ->
        val o = remember(sg.system.id, vm.emulatorTick, vm.resumeTick) { vm.launchOption(sg.system.id) }
        val isDefault = remember(sg.system.id, vm.emulatorTick, vm.resumeTick) { o != null && vm.defaultLaunchOption(sg.system.id)?.id == o.id }
        val builtIn = o?.builtIn != null
        OptionCard(
            title = sg.system.name,
            onDefault = { vm.resetEmulator(sg.system.id) },
            subtitle = (o?.label?.let { if (isDefault) withDefault(it) else it } ?: tr("No emulator installed")) +
                if (builtIn) " · " + vm.systemSettings(sg.system.id).let { s -> s.filter(sg.system.id).label + " · " + s.scaling(sg.system.id).label } else "",
            system = sg.system, showCheck = false,
            requester = req(Screen.Emulator(sg.system.id)) ?: if (i == 0) first else null,
            onClick = { vm.emulatorFocus = sg.system.id; go(Screen.Emulator(sg.system.id)) },
            trailing = if (o == null) { { Tag(tr("Missing"), Palette.Error) } } else null,
        )
    }
    Section(tr("Emulator settings"))
    val used = remember(systems, vm.emulatorTick, vm.resumeTick) {
        // Every one that plays something here, in use or not: choosing another emulator on its page mustn't take the page away.
        val ids = systems.flatMap { s -> app.deckard.data.Emulators.options(s.system.id).mapNotNull { it.builtIn } }.toSet()
        app.deckard.player.BuiltInCores.all.filter { it.id in ids }.ifEmpty { app.deckard.player.BuiltInCores.all }
    }
    used.forEachIndexed { i, core ->
        val changed = vm.player.coreOptions[core.id]?.size ?: 0
        val known = remember(core.id, vm.player) { vm.coreOptionList(core.id) != null }
        OptionCard(
            title = core.name,
            subtitle = core.plays + (if (app.deckard.player.BuiltInCores.isBeta(core)) " (beta)" else "") + tr(" · emulator, screen, speed, controls") + if (known) tr(" and its own options") else "",
            icon = Icons.Rounded.Tune, showCheck = false,
            requester = req(Screen.CoreOptions(core.id)) ?: if (systems.isEmpty() && i == 0) first else null,
            onClick = { vm.corePageReturn = null; go(Screen.CoreOptions(core.id)) },
            trailing = if (changed > 0) { { Tag(tr("{0} changed", changed)) } } else if (vm.player.hasCoreProfile(core.id)) { { Tag(tr("Its own")) } } else null,
        )
    }
}

/** The first page: each section with what's in it. */
@Composable
private fun SectionList(vm: AppViewModel, first: FocusRequester, last: FocusRequester, returning: FocusRequester, returnTo: Screen?) {
    fun open(p: SettingsPage) { vm.settingsSectionReturn = p.name; vm.open(
        when (p) {
            SettingsPage.LeftPanel -> Screen.MenuOptions
            SettingsPage.RightPanel -> Screen.PanelOptions
            SettingsPage.GameMenu -> Screen.GameMenuOptions
            else -> Screen.SettingsSection(p.name)
        },
    ) }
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
    card(SettingsPage.Emulation, Icons.Rounded.SportsEsports, trailing = if (missing > 0) { { Tag(tr("{0} missing", missing), Palette.Error) } } else null)
    card(SettingsPage.Look, Icons.Rounded.Palette)
    card(SettingsPage.LeftPanel, Icons.Rounded.Menu)
    card(SettingsPage.RightPanel, Icons.Rounded.Tune)
    card(SettingsPage.GameMenu, Icons.Rounded.Gamepad)
    card(SettingsPage.Artwork, Icons.Rounded.Image)
    card(SettingsPage.Achievements, Icons.Rounded.EmojiEvents, trailing = vm.raUser?.let { u -> { Tag(u) } })
    card(SettingsPage.Sync, Icons.Rounded.Sync)
    card(SettingsPage.Data, Icons.Rounded.Backup)
    card(
        SettingsPage.Deckard, Icons.Rounded.Info, last, Modifier.wrapFocus(down = first),
        trailing = vm.newRelease?.let { r -> { Tag(tr("{0} is out", r.version)) } },
    )
}

@Composable
internal fun Section(title: String) {
    Text(
        title.uppercase(), style = Type.label, color = Palette.Accent,
        modifier = Modifier.padding(start = 6.dp, top = 12.dp, bottom = 2.dp),
    )
}

/** Settings → Emulation: the language and the region games start with. */
@Composable
private fun GamePlace(vm: AppViewModel) {
    Section(tr("Games' language and region"))
    val languages = listOf<app.deckard.data.GameLanguage?>(null) + app.deckard.data.GameLanguage.entries
    val l = vm.gameLanguage
    OptionCard(
        title = tr("Games' language"),
        subtitle = tr("For games in several languages, on DS, PSP and GameCube (and Japanese on Neo Geo Pocket and WonderSwan) · from their next start"),
        icon = Icons.Rounded.Language, showCheck = false,
        onClick = { vm.chooseGameLanguage(languages[(languages.indexOf(l) + 1) % languages.size]) },
        onDefault = { vm.chooseGameLanguage(null) },
        trailing = { Tag(l?.label ?: tr("Deckard's · {0}", app.deckard.data.GameLanguage.ofDeckard.label), default = l == null) },
    )
    val regions = app.deckard.data.GameRegion.entries
    OptionCard(
        title = tr("Games' region"),
        subtitle = tr("For Sega games made for several, and NES ones whose name doesn't say. The rest run as where they're from"),
        icon = Icons.Rounded.Public, showCheck = false,
        onClick = { vm.chooseGameRegion(regions[(vm.gameRegion.ordinal + 1) % regions.size]) },
        onDefault = { vm.chooseGameRegion(app.deckard.data.GameRegion.Auto) },
        trailing = { Tag(vm.gameRegion.label, default = vm.gameRegion == app.deckard.data.GameRegion.Auto) },
    )
}

/** Settings → RetroAchievements sign-in, reusing the setup step. */
@Composable
fun RaSignInScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f)) { AchievementsStep(vm, onNext = { vm.back() }) }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

/** Settings → earn achievements in the built-in player: username and password, traded once for a token. */
@Composable
fun RaPlaySignInScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(tr("Earn achievements in Deckard"), style = Type.headline, color = Palette.Text)
                Text(
                    tr("Games in the built-in player unlock achievements on your RetroAchievements account. Sign in with your password once: Deckard keeps only the sign-in token RetroAchievements sends back, never the password."),
                    style = Type.body, color = Palette.Dim,
                )
                RaPlayFields(vm, onDone = { vm.back() })
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

/** Username, password and the button that trades them for the player's token: in Settings and in setup. */
@Composable
internal fun RaPlayFields(vm: AppViewModel, onDone: () -> Unit) {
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
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = user, onValueChange = { user = it },
            label = { Text(tr("Username")) }, singleLine = true,
            shape = RoundedCornerShape(18.dp), colors = fieldColors,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text(tr("Password")) }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(18.dp), colors = fieldColors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )
        vm.raError?.let { Text(it, style = Type.body, color = Palette.Error) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(
                if (vm.raBusy) tr("Signing in…") else tr("Sign in"),
                { vm.signInPlay(user, password) { password = ""; onDone() } },
                icon = Icons.Rounded.EmojiEvents,
                primary = true,
                // Stays on while it checks: turned off, it would lose the focus to a field, and the keyboard would cover the error.
                enabled = user.isNotBlank() && password.isNotEmpty(),
            )
            if (vm.raBusy) ExpressiveLoading(32.dp)
        }
    }
}
