package app.deckard.ui

import app.deckard.data.CoverCandidate
import app.deckard.data.PinnedPlace
import app.deckard.data.RetroShelf
import app.deckard.data.CoverSearch

import app.deckard.data.movePanelRow
import app.deckard.data.togglePanelRow

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.deckard.data.ArtProgress
import app.deckard.data.Artwork
import app.deckard.data.Clubs
import app.deckard.data.Collections
import app.deckard.data.CollectionsData
import app.deckard.data.Emulators
import app.deckard.data.Systems
import app.deckard.data.ScreenFilter
import app.deckard.data.DsLayout
import app.deckard.data.Scaling
import app.deckard.data.GameCollection
import app.deckard.data.GameSystem
import app.deckard.data.esDeEmulatorChoices
import app.deckard.data.Game
import app.deckard.data.HomeLayout
import app.deckard.data.LaunchOption
import app.deckard.tr
import app.deckard.wasabi.OfflineGames
import java.io.File
import app.deckard.data.Library
import app.deckard.data.MediaSource
import app.deckard.data.PlayerAction
import app.deckard.data.PlayerSettings
import app.deckard.data.Shortcut
import androidx.compose.runtime.mutableLongStateOf
import app.deckard.data.Backup
import app.deckard.data.Prefs
import app.deckard.data.SyncthingApp
import app.deckard.data.SyncthingApi
import app.deckard.data.SyncStatus
import app.deckard.data.SyncFolder
import app.deckard.data.SyncAround
import app.deckard.data.SaveConflicts
import app.deckard.data.SaveConflict
import app.deckard.data.RaConnect
import app.deckard.data.RaMode
import app.deckard.data.RaAccount
import app.deckard.data.RaApi
import app.deckard.data.GameLanguage
import app.deckard.data.GameRegion
import app.deckard.data.RaMatcher
import app.deckard.data.RaProfile
import app.deckard.data.RaWeb
import app.deckard.data.RaWant
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import app.deckard.data.ScanProgress
import app.deckard.data.Storage
import app.deckard.data.SystemGames
import app.deckard.data.Release
import app.deckard.data.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

sealed interface Screen {
    /** retroachievements.org's own sign-in page, once, so Deckard can edit Want to Play. */
    data object RaWebSignIn : Screen
    data object Setup : Screen
    data object Home : Screen
    /** A list of games: a system id, or a collection key from [AppViewModel.listFor]. */
    data class Games(val systemId: String) : Screen
    /** Options for one game (Select): favorite, collections, emulator. */
    data class GameMenu(val path: String) : Screen
    /** A game's Options → Find a cover: pictures from libretro-thumbnails, RetroAchievements and Wikipedia. */
    data class CoverSearch(val path: String) : Screen
    /** Name a new collection, optionally adding a game to it right away. */
    data class NewCollection(val addPath: String? = null) : Screen
    /** Rename or delete a collection. */
    data class EditCollection(val id: String) : Screen
    data object Settings : Screen
    /** Settings → Artwork → Scrape covers: which systems, and every game or the ones without a cover. */
    data object ScrapeCovers : Screen
    /** One section of Settings ([SettingsScreen]'s pages, by name). */
    data class SettingsSection(val id: String) : Screen
    /** Every collection and system, from the shelf's menu. */
    data object Library : Screen
    data object RaSignIn : Screen
    /** Settings → sign in to earn achievements in the built-in player (password → token). */
    data object RaPlaySignIn : Screen
    /** Settings → Syncthing's API key. */
    data object SyncKey : Screen
    /** Settings → Emulation → Controls: remap the built-in player's buttons. */
    data object Controls : Screen
    /** A game's saves, to start it with one (its options → Load a save). */
    data class GameSaves(val path: String) : Screen
    /** The same for one built-in emulator's games (its own settings). */
    data class CoreControls(val core: String) : Screen
    /** Settings → Your data → RetroShelf: linking (the code to approve) and the link's state. */
    data object RetroShelfLink : Screen
    /** Settings → Emulation → Gamepad test: every press, stick and trigger, live. */
    data object GamepadTest : Screen
    /** Settings → Emulation → Back buttons, and what one of them ([code]) does. */
    data object BackButtons : Screen
    data class BackButtonPick(val code: Int) : Screen
    /** Find a game by name. */
    data object Search : Screen
    /** Settings → Emulation → Screen: filter and scaling per system, brightness, rotation, the DS's layout. */
    data object ScreenOptions : Screen
    /** Settings → Emulation → Games with their own settings. */
    data object GameProfiles : Screen
    /** Settings → Emulation → BIOS files. */
    data object BiosFiles : Screen
    /** What happened when Deckard or a game crashed, and one of them. */
    data object Crashes : Screen
    data class CrashReport(val name: String) : Screen
    /** Settings → Left panel, Right panel and Game menu: look, how each opens, order and what shows. */
    data object MenuOptions : Screen
    data object PanelOptions : Screen
    data object GameMenuOptions : Screen
    /** Settings → Look and feel → Joystick lights. */
    data object StickLights : Screen
    /** Settings → Look → Pinned: what the shelf's Pinned row shows, in order. */
    data object PinOptions : Screen
    /** A new Deckard: its release notes, download and install. */
    data object Update : Screen
    /** Pick which version of a save to keep: one game's ([path]) before playing, or all (null). */
    data class Conflicts(val path: String?) : Screen
    /** Pick the emulator for a system. */
    data class Emulator(val systemId: String) : Screen
    /** Settings → Emulation: every system and how it runs. */
    /** A built-in emulator's own settings. */
    data class CoreOptions(val core: String, val advanced: Boolean = false) : Screen
    /** Moving and resizing the DS's screens for the Custom layout, without a game. */
    data class DsLayoutEdit(val slot: Int) : Screen
    /** The signed-in user's achievements across every game. */
    data object Achievements : Screen
    /** Time played, per game, most first. */
    data object PlayTime : Screen
    /** Every play of one game. */
    data class GameSessions(val path: String) : Screen
    /** Your page: name, picture and shelves; and changing it. */
    data object Profile : Screen
    data object ProfileEdit : Screen
    /** The name and line under it, or (with [shelf]) a shelf's title. */
    data class ProfileText(val shelf: String? = null) : Screen
    /** Picking a shelf's games. */
    data class ProfileGames(val shelf: String) : Screen
    /** The game clubs: what people are playing together now. */
    data object Clubs : Screen
    /** The pictures the Screenshot shortcut saved, and one of them full screen. */
    data object Screenshots : Screen
    data object ScreenshotView : Screen
    /** The device's apps, and making Deckard the home app. */
    data object Apps : Screen
    /** Playing together on the same Wi-Fi: hosting [path], or (null) the games hosted nearby. */
    data class Together(val path: String?) : Screen
    /** Backups: where to, how often, and restoring one. */
    data object Backups : Screen
    /** A game's details (Y): achievements, info, series, similar games, friends, leaderboards. */
    data class Details(val path: String) : Screen
    /** One achievement of a game on its details page. */
    data class AchievementPage(val path: String, val id: Int) : Screen
    /** retroachievements.org on screen, to pass its browser check once. */
    data class RaCheck(val path: String, val url: String) : Screen
}

/** When a game was last played and how often (Deckard's own launches). */
/**
 * A game's play history: last start, how many starts, the time played
 * (seconds) and whether it's been taken off Recently played (until it's
 * played again).
 */
data class PlayRecord(
    val last: Long, val count: Int, val seconds: Long = 0, val hiddenAt: Long = 0,
    /** Other devices' time and starts when it was removed here: only what they add after that counts. */
    val othersSeconds: Long = 0, val othersCount: Int = 0,
) {
    /** Off Recently played: taken off after its last start. */
    val hidden get() = hiddenAt >= last && hiddenAt > 0
}

const val FAVORITES = "fav"
const val RECENT = "recent"
/** Every game in the library, A to Z. */
const val ALL = "all"
/** [AppViewModel.profileFocus] for a built-in core, not a game: this, then its id. */
const val CORE_FOCUS = "core:"
/** The signed-in user's RetroAchievements Want to Play list (the games of it that are in the library). */
const val WANT = "want"

/** Tile colors for custom collections, in turn. */
private val collectionColors = listOf(0xFF8E5BD6, 0xFF2BA59A, 0xFFD2563E, 0xFF4E7BD9, 0xFFC0438A, 0xFF6C9A2F)

/** The Clubs section's lists: the followed ones from everywhere, then every club of each [source]. */
enum class ClubTab(val source: app.deckard.data.Clubs.Source?) {
    Following(null), Prgc(app.deckard.data.Clubs.Source.Prgc), Shelf(app.deckard.data.Clubs.Source.Shelf);

    val label: String get() = source?.label ?: tr("Following")
}

/** The shelf's side menu items, in their default order. */
enum class MenuItem(val label: String) {
    Home(tr("Home")),
    Search(tr("Search")),
    Library(tr("Library")),
    Favorites(tr("Favorites")),
    Recent(tr("Recently played")),
    Achievements(tr("Achievements")),
    Profile(tr("Profile")),
    PlayTime(tr("Play time")),
    Screenshots(tr("Screenshots")),
    Together(tr("Play together")),
    Clubs(tr("Clubs")),
    Apps(tr("Apps")),
    Settings(tr("Settings")),
    Power(tr("Turn off")),
}

/** Pins that open a part of Deckard rather than a list of games. */
const val PIN_ACHIEVEMENTS = "go:achievements"
const val PIN_PLAYTIME = "go:playtime"
const val PIN_PROFILE = "go:profile"
const val PIN_SEARCH = "go:search"
const val PIN_LIBRARY = "go:library"
const val PIN_SETTINGS = "go:settings"
const val PIN_APPS = "go:apps"
const val PIN_CLUBS = "go:clubs"
const val PIN_SCREENSHOTS = "go:screenshots"
private val shortcutPins = listOf(PIN_PROFILE, PIN_ACHIEVEMENTS, PIN_PLAYTIME, PIN_SCREENSHOTS, PIN_CLUBS, PIN_SEARCH, PIN_LIBRARY, PIN_APPS, PIN_SETTINGS)

/** Pinned until the user changes them. */
private val defaultPins = listOf(PIN_ACHIEVEMENTS, PIN_PLAYTIME, ALL)

/**
 * A pin on the shelf: a collection or system ([item]), or a shortcut to a
 * part of Deckard ([item] null). [color] tints its tile; null is the accent.
 */
data class Pin(val key: String, val title: String, val detail: String, val color: Long?, val item: AppViewModel.HomeItem?)

/** At most this many search results: past that, more letters narrow it down. */
const val SEARCH_LIMIT = 200

/** Lowercase, accents gone ("Pokémon" → "pokemon"), anything but letters and digits a space. */
fun searchNormal(s: String): String =
    java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(accents, "")
        .replace(nonWord, " ")
        .trim()

private val accents = Regex("\\p{Mn}+")
private val nonWord = Regex("[^a-z0-9]+")

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val prefs = Prefs(app)
    private val library = Library(app)
    private val artwork = Artwork(app)
    private val collectionsStore = Collections(app)

    var stack by mutableStateOf(listOf<Screen>(if (prefs.setupDone) Screen.Home else Screen.Setup))
        private set
    val screen: Screen get() = stack.last()

    /** The screen last opened from Settings, so focus goes back to its row. */
    var settingsReturn: Screen? = null
    /** The Settings section [settingsReturn] was opened from, and the section last opened from the list. */
    var settingsReturnIn: String? = null
    var settingsSectionReturn: String? = null

    fun open(s: Screen) {
        menuOverGame = false
        if (s is Screen.Games) launchError = null
        if (s == Screen.Games(WANT)) loadWant()
        if (s == Screen.Clubs) {
            clubFocus = null; clubNote = null
            clubTab = if (clubsFollowed.isEmpty()) ClubTab.Prgc else ClubTab.Following
        }
        if (s == Screen.Settings) { settingsReturn = null; settingsSectionReturn = null }
        // Search opened anew starts ready to type; only coming back (from a game's details) returns to a result.
        if (s == Screen.Search) { searchOnKeys = true; searchResultIndex = 0 }
        stack = stack + s
    }
    fun back() { capturingBack = false; if (stack.size > 1) stack = stack.dropLast(1) }
    private fun reset(s: Screen) { stack = listOf(s) }
    /** The Home button, with Deckard as the home app: back to home, menus and panels closed. */
    fun goHome() {
        if (stack.first() != Screen.Home) return
        menuOverGame = false
        homeMenu = false
        homePanel = false
        reset(Screen.Home)
    }

    // ---- library ----

    var systems by mutableStateOf<List<SystemGames>>(emptyList())
        private set
    var scan by mutableStateOf<ScanProgress?>(null)
        private set
    val scanning: Boolean get() = scan != null && scan!!.total.let { it == 0 || scan!!.done < it }
    /** The saved library has been read (until then home shows nothing rather than "No games found"). */
    var libraryLoaded by mutableStateOf(false)
        private set
    /** Looks for new and removed games in the background at every start. */
    var autoScan by mutableStateOf(prefs.autoScan)
        private set
    fun toggleAutoScan() { autoScan = !autoScan; prefs.autoScan = autoScan }
    val totalGames: Int get() = systems.sumOf { it.games.size }

    /** Home focus: the system the carousel or grid was on, kept when coming back. Starts on the chosen collection. */
    var homeKey: String? = prefs.homeCollection

    /** Where home focus goes back to: the same tile, even when collections were added or removed. */
    fun homeStart(items: List<HomeItem>): Int = items.indexOfFirst { it.key == homeKey }.coerceAtLeast(0)

    /** Each system's focused game, kept when coming back to its list. */
    val gameIndex = mutableMapOf<String, Int>()

    // ---- settings that redraw the UI ----

    var pinnedPlace by mutableStateOf(prefs.pinnedPlace)
        private set
    var homeSecondRow by mutableStateOf(prefs.homeSecondRow)
        private set
    var homeLayout by mutableStateOf(prefs.homeLayout)
        private set
    var mediaSource by mutableStateOf(prefs.mediaSource)
        private set
    var romRoot by mutableStateOf(prefs.romRoot)
        private set
    var raUser by mutableStateOf(prefs.raUser)
        private set

    /** Bumped on resume so screens re-check things like "All files access". */
    var resumeTick by mutableIntStateOf(0)
        private set

    init {
        Glass.read(prefs)
        prefs.accent?.let { name -> AccentColor.entries.firstOrNull { it.name == name }?.let { Palette.accent = it } }
        viewModelScope.launch {
            // What the last start knew, at once: the library and its covers, read side by side.
            val (lib, art) = withContext(Dispatchers.IO) {
                val a = async { if (mediaSource == MediaSource.None) null else artwork.loadIndex() }
                library.load() to a.await()
            }
            systems = lib.orEmpty()
            art?.let { covers = it }
            libraryLoaded = true
            launch { matchWant() }
            warmSearch()
            loadWant()
            // Then the same again, looked up fresh, in the background: after the covers on screen have been read
            // (looking through the folders at the same time slows them down).
            if (art != null) delay(2_500)
            // Not before the storage is there (the device just started): everything would look gone.
            withContext(Dispatchers.IO) {
                Storage.awaitReady(romRoot)
                prefs.esdeMedia?.let { Storage.awaitReady(it) }
            }
            reindexArt()
            importEsDeOnce()
            esDeChoices = withContext(Dispatchers.IO) { esDeEmulatorChoices(Storage.findEsDe()?.gamelistsDir) }
            emulatorTick++
            when {
                // First start after setup with an empty cache (e.g. app data cleared): scan again.
                systems.isEmpty() && prefs.setupDone && romRoot != null -> rescan()
                // New or removed games, found without holding anything up.
                autoScan && prefs.setupDone && romRoot != null -> { delay(2_000); rescan() }
            }
        }
        // Each start asks once, so a new version shows even when today's check already ran.
        if (prefs.updateAuto) checkUpdate(quiet = true)
    }

    /** The crash reports on this device, newest first. */
    var crashes by mutableStateOf<List<app.deckard.data.Crashes.Report>>(emptyList())
        private set
    /** The one last opened, for its place in the list. */
    var crashReturn: String? = null

    fun refreshCrashes() { crashes = app.deckard.data.Crashes.all(getApplication()) }

    /** New reports, said once. Looked at again a while later: Android takes a moment to write its record of a crash. */
    private fun lookForCrashes() {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            for (wait in longArrayOf(0, 4_000, 14_000)) {
                delay(wait)
                val new = withContext(Dispatchers.IO) { app.deckard.data.Crashes.collect(ctx) }
                crashes = withContext(Dispatchers.IO) { app.deckard.data.Crashes.all(ctx) }
                new.firstOrNull()?.let {
                    android.widget.Toast.makeText(ctx, tr("{0} closed by an error: see Settings → Deckard", it.title), android.widget.Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun onResume() {
        lookForCrashes()
        player = PlayerSettings.load(getApplication())
        refreshRunning()
        endSession()
        refreshOthers()
        autoBackup()
        resumeTick++
        sendQueuedUnlocks(quiet = true)
        // Sessions that couldn't be sent yet (no connection): tried again, at most every 10 minutes.
        if (System.currentTimeMillis() - rsTried > 10 * 60_000L) syncRetroShelf()
        if (System.currentTimeMillis() - wantLoaded > 30 * 60_000L) loadWant()
        cacheForOffline()
        if (prefs.updateAuto && System.currentTimeMillis() - prefs.updateChecked > 20 * 60 * 60_000L) checkUpdate(quiet = true)
        // Back from Android's "Install unknown apps" page: carry on with the install.
        if (update is UpdateState.NeedsPermission && screen == Screen.Update && Updates.canInstall(getApplication())) installUpdate()
        val app = getApplication<Application>()
        syncInstalled = SyncthingApp.version(app)
        if (prefs.syncAroundPlay) SyncAround.onShown(app)
        // Back from a game: send its saves now instead of at Syncthing's next scan.
        refreshSync(rescanSaves = System.currentTimeMillis() - lastLaunch < 6 * 60 * 60_000L && lastLaunch > 0)
    }

    /** Deckard left the screen: for a game it started, or for something else. */
    fun onHidden() {
        // Gone to the game from the side menu: closed now that it's out of sight.
        if (goingToGame) { goingToGame = false; menuOverGame = false; homeMenu = false; homePanel = false; bothOpen = false }
        autoBackup()
        if (prefs.syncAroundPlay) SyncAround.onHidden(getApplication(), playing = System.currentTimeMillis() - lastLaunch < 20_000)
    }

    // ---- launching ----

    /** Bumped when an emulator choice changes, so screens showing it redraw. */
    var emulatorTick by mutableIntStateOf(0)
        private set

    /** A short message after a failed launch, shown until the next one. */
    var launchError by mutableStateOf<String?>(null)
        private set

    /** This device's own play history (what its backups carry). */
    private var ownPlayed: Map<String, PlayRecord> = loadPlayed()

    /** Other devices' play history, from their newest backup in the backup folder: device → (path → record). */
    private var otherPlayed: Map<String, Map<String, PlayRecord>> = emptyMap()

    /** The devices counted in [played] besides this one: id → name. */
    var otherDevices by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** Play history as shown: this device's and the others' together (latest start, starts and time added up). */
    var played by mutableStateOf<Map<String, PlayRecord>>(ownPlayed)
        private set

    private fun mergePlayed() {
        if (otherPlayed.isEmpty()) { played = ownPlayed; return }
        val others = othersTotals()
        val out = ownPlayed.toMutableMap()
        others.forEach { (path, r) ->
            val o = out[path]
            out[path] = if (o == null) r else o.copy(
                last = maxOf(o.last, r.last),
                count = o.count + maxOf(0, r.count - o.othersCount),
                seconds = o.seconds + maxOf(0L, r.seconds - o.othersSeconds),
            )
        }
        played = out
    }

    /** Every other device's history added up, per game. */
    private fun othersTotals(): Map<String, PlayRecord> {
        val out = mutableMapOf<String, PlayRecord>()
        otherPlayed.values.forEach { m ->
            m.forEach { (path, r) ->
                val o = out[path]
                out[path] = if (o == null) PlayRecord(r.last, r.count, r.seconds)
                else PlayRecord(maxOf(o.last, r.last), o.count + r.count, o.seconds + r.seconds)
            }
        }
        return out
    }

    /**
     * Removes [path]'s time played and its starts, this device's and the
     * others' so far (what they play later still counts). It stays in
     * Recently played.
     */
    fun removePlayTime(path: String) {
        val shown = played[path] ?: return
        plays.forget(path)
        val others = othersTotals()[path]
        val own = ownPlayed[path] ?: PlayRecord(shown.last, 0)
        setOwn(path, own.copy(count = 0, seconds = 0, othersSeconds = others?.seconds ?: 0, othersCount = others?.count ?: 0))
    }

    /** [removePlayTime] for every game. */
    fun removeAllPlayTime() {
        plays.forget(null)
        val others = othersTotals()
        val out = ownPlayed.toMutableMap()
        played.forEach { (path, shown) ->
            val own = out[path] ?: PlayRecord(shown.last, 0)
            out[path] = own.copy(count = 0, seconds = 0, othersSeconds = others[path]?.seconds ?: 0, othersCount = others[path]?.count ?: 0)
        }
        ownPlayed = out
        prefs.playedJson = ownPlayedJson().toString()
        mergePlayed()
    }

    /** The app focused on the Apps screen (Y opens its App info). */
    var appsFocus: DeviceApp? = null

    /** The game focused on Play time, and what X or Start is waiting to remove (a game's path, or [ALL]). */
    var playTimeFocus: String? = null
    var playTimeArmed by mutableStateOf<String?>(null)

    private fun recordFrom(r: org.json.JSONObject) = PlayRecord(r.getLong("t"), r.getInt("n"), r.optLong("s"), r.optLong("h"), r.optLong("os"), r.optInt("on"))

    private fun loadPlayed(): Map<String, PlayRecord> = runCatching {
        val j = org.json.JSONObject(prefs.playedJson ?: return emptyMap())
        j.keys().asSequence().associateWith { k -> recordFrom(j.getJSONObject(k)) }
    }.getOrDefault(emptyMap())

    private fun ownPlayedJson(): org.json.JSONObject {
        val j = org.json.JSONObject()
        ownPlayed.forEach { (k, r) ->
            j.put(k, org.json.JSONObject().put("t", r.last).put("n", r.count).apply {
                if (r.seconds > 0) put("s", r.seconds)
                if (r.hiddenAt > 0) put("h", r.hiddenAt)
                if (r.othersSeconds > 0) put("os", r.othersSeconds)
                if (r.othersCount > 0) put("on", r.othersCount)
            })
        }
        return j
    }

    private fun setOwn(path: String, r: PlayRecord) {
        ownPlayed = ownPlayed + (path to r)
        prefs.playedJson = ownPlayedJson().toString()
        mergePlayed()
    }

    /**
     * Back in Deckard after a game: its time is added. The clock runs from the
     * start to Deckard showing again, so leaving a game running in the
     * background counts too; sessions over 12 hours are taken as forgotten
     * and count as 12.
     */
    private fun endSession(): Boolean {
        // The built-in player says itself when its game was on the screen.
        val shown = app.deckard.data.PlaySessions.of(app.deckard.data.PlayMarks.take(getApplication()))
        shown.forEach { countPlay(it) }
        if (shown.any { it.path == prefs.sessionPath }) { prefs.sessionPath = null; return true }
        val path = prefs.sessionPath ?: return false
        val now = System.currentTimeMillis()
        val secs = (prefs.sessionAwake(now) / 1000).coerceIn(0, 12 * 3600)
        // Back within seconds: Deckard showing for a moment while the emulator opens, so the session goes on.
        if (secs < 5) return false
        prefs.sessionPath = null
        if (ownPlayed[path] == null) return false
        val start = prefs.sessionStart
        countPlay(app.deckard.data.PlaySession(path, start, minOf(now, start + 12 * 3600_000L), secs))
        return true
    }

    /** A play that ended: into the game's total, the sessions and RetroShelf's queue. */
    private fun countPlay(s: app.deckard.data.PlaySession) {
        val old = ownPlayed[s.path] ?: PlayRecord(s.start, 1)
        setOwn(s.path, old.copy(seconds = old.seconds + s.seconds))
        plays.add(s)
        gameAt(s.path)?.let { g ->
            viewModelScope.launch {
                RetroShelf.enqueue(getApplication(), g, s.start, s.seconds)
                refreshRetroShelf()
                syncRetroShelf()
            }
        }
    }

    // ---- retroshelf ----

    var rsLink by mutableStateOf(RetroShelf.link(getApplication()))
        private set
    /** Sessions waiting to be sent, and the last sync (ms) with its error, if any. */
    var rsQueued by mutableStateOf(RetroShelf.queue(getApplication()).size)
        private set
    var rsLastSync by mutableStateOf(RetroShelf.lastSync(getApplication()))
        private set
    var rsSyncing by mutableStateOf(false)
        private set
    /** Linking: the code being shown, and what went wrong (denied, expired, no connection). */
    var rsCode by mutableStateOf<RetroShelf.DeviceCode?>(null)
        private set
    var rsMessage by mutableStateOf<String?>(null)
        private set
    private var rsPolling: kotlinx.coroutines.Job? = null
    private var rsTried = 0L

    private fun refreshRetroShelf() {
        val c = getApplication<android.app.Application>()
        rsLink = RetroShelf.link(c)
        rsQueued = RetroShelf.queue(c).size
        rsLastSync = RetroShelf.lastSync(c)
    }

    /** Asks retroshelf for a code and waits (polling at its pace) until the player approves it. */
    fun startRetroShelfLink() {
        if (!RetroShelf.available || rsPolling?.isActive == true) return
        rsMessage = null
        rsCode = null
        rsPolling = viewModelScope.launch {
            val code = RetroShelf.requestCode().getOrElse {
                rsMessage = if (it is RetroShelf.Refused) tr("retroshelf said no: {0}", it.message) else tr("Couldn't reach retroshelf · check the Wi-Fi and press A again")
                return@launch
            }
            rsCode = code
            var interval = code.interval * 1000L
            while (System.currentTimeMillis() < code.expiresAt) {
                delay(interval)
                when (val p = RetroShelf.poll(getApplication(), code)) {
                    RetroShelf.Poll.Pending -> Unit
                    RetroShelf.Poll.SlowDown -> interval += 5_000
                    RetroShelf.Poll.Denied -> { rsCode = null; rsMessage = tr("The link was declined on retroshelf"); return@launch }
                    RetroShelf.Poll.Expired -> { rsCode = null; rsMessage = tr("The code expired · A for a new one"); return@launch }
                    is RetroShelf.Poll.Failed -> { rsMessage = p.message; interval = maxOf(interval, 15_000) }
                    is RetroShelf.Poll.Linked -> { rsCode = null; rsMessage = null; refreshRetroShelf(); return@launch }
                }
            }
            rsCode = null
            rsMessage = tr("The code expired · A for a new one")
        }
    }

    /** Leaving the link page stops waiting for approval (the code stays valid on retroshelf for a day). */
    fun stopRetroShelfLink() {
        rsPolling?.cancel()
        rsPolling = null
        rsCode = null
        rsMessage = null
    }

    fun syncRetroShelf() {
        if (rsLink == null || rsSyncing) return
        rsTried = System.currentTimeMillis()
        rsSyncing = true
        viewModelScope.launch {
            RetroShelf.sync(getApplication())
            rsSyncing = false
            refreshRetroShelf()
        }
    }

    fun unlinkRetroShelf() {
        viewModelScope.launch {
            RetroShelf.unlink(getApplication())
            refreshRetroShelf()
        }
    }

    // ---- backups ----

    var backupDir by mutableStateOf(prefs.backupDir)
        private set
    var backupAuto by mutableStateOf(prefs.backupAuto)
        private set
    var backupSyncPlay by mutableStateOf(prefs.backupSyncPlay)
        private set
    var backupLast by mutableLongStateOf(prefs.backupLast)
        private set
    var backups by mutableStateOf<List<Backup.Info>>(emptyList())
        private set
    var backupMessage by mutableStateOf<String?>(null)
        private set
    /** Set once a restore is done: MainActivity starts Deckard over, so everything is read again. */
    var restartRequested by mutableStateOf(false)
        private set
    private var backupBusy = false

    val deviceId get() = prefs.deviceId

    fun chooseBackupDir(path: String) {
        prefs.backupDir = path
        backupDir = path
        prefs.backupHash = null
        backupNow()
    }

    fun toggleBackupAuto() { backupAuto = !backupAuto; prefs.backupAuto = backupAuto }

    fun toggleBackupSyncPlay() {
        backupSyncPlay = !backupSyncPlay
        prefs.backupSyncPlay = backupSyncPlay
        refreshOthers()
    }

    /** A backup now (A in Settings), or only if something changed ([quiet], the automatic one). */
    fun backupNow(quiet: Boolean = false) {
        val dir = backupDir?.let(::File) ?: return
        if (backupBusy) return
        backupBusy = true
        val played = ownPlayedJson()
        val root = romRoot
        val last = if (quiet) prefs.backupHash else null
        val mine = plays.own
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Backup.write(getApplication(), dir, prefs.deviceId, played, root, last, mine) }
            }
            result.onSuccess { (file, hash) ->
                prefs.backupHash = hash
                if (file != null) {
                    backupLast = System.currentTimeMillis()
                    prefs.backupLast = backupLast
                    if (!quiet) backupMessage = tr("Saved {0}", file.name)
                }
            }.onFailure { if (!quiet) backupMessage = tr("Couldn't write there: {0}", it.message ?: tr("unknown error")) }
            backupBusy = false
            listBackups()
        }
    }

    /** The automatic backup: on leaving Deckard or coming back to it, when on and something changed. */
    private fun autoBackup() { if (backupAuto && backupDir != null) backupNow(quiet = true) }

    fun listBackups() {
        val dir = backupDir?.let(::File) ?: return
        viewModelScope.launch { backups = withContext(Dispatchers.IO) { Backup.list(dir) } }
    }

    /** Reads other devices' newest backups for their play history. */
    fun refreshOthers() {
        val dir = backupDir?.let(::File)
        if (dir == null || !backupSyncPlay) {
            otherPlayed = emptyMap(); otherDevices = emptyMap(); plays.others = emptyList(); mergePlayed(); return
        }
        val root = romRoot
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { runCatching { Backup.othersIn(dir, prefs.deviceId, root) }.getOrDefault(emptyMap()) }
            otherDevices = found.mapValues { it.value.device }
            plays.others = found.values.flatMap { it.sessions }
            otherPlayed = found.mapValues { (_, v) ->
                val j = v.played
                j.keys().asSequence().mapNotNull { k -> runCatching { k to recordFrom(j.getJSONObject(k)) }.getOrNull() }.toMap()
            }
            mergePlayed()
        }
    }

    fun restoreBackup(info: Backup.Info) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Backup.restore(getApplication(), info.file) } }
            r.onSuccess { restartRequested = true }
                .onFailure { backupMessage = tr("Couldn't restore: {0}", it.message ?: tr("unknown error")) }
        }
    }

    /** Every play one by one, and what they add up to. */
    val plays by lazy { PlayModel(this) }
    /** Your page. */
    val profile by lazy { ProfileModel(this) }

    /** Total time played, every game together. */
    val totalPlaySeconds: Long get() = totalPlayState.value
    private val totalPlayState = derivedStateOf { played.values.sumOf { it.seconds } }

    /** Takes a game off Recently played; playing it (here or on another device) puts it back. */
    fun hideFromRecent(path: String) {
        val r = played[path] ?: return
        val own = ownPlayed[path] ?: PlayRecord(0, 0)
        setOwn(path, own.copy(hiddenAt = maxOf(r.last, System.currentTimeMillis())))
    }

    fun inRecent(path: String) = played[path]?.let { !it.hidden } == true

    /** Emulators picked per system in ES-DE, used until one is picked in Deckard. */
    private var esDeChoices: Map<String, String> = emptyMap()

    fun launchOption(systemId: String): LaunchOption? =
        Emulators.resolve(getApplication(), systemId, prefs.emulator(systemId), esDeChoices[systemId])

    /** The system last opened from Settings → Emulation, focused again on the way back. */
    var emulatorFocus: String? = null

    fun chooseEmulator(systemId: String, option: LaunchOption) {
        prefs.setEmulator(systemId, option.id)
        emulatorTick++
    }

    private var lastLaunch = 0L

    /** A: starts the game, after asking which save to keep when Syncthing found two. */
    fun play(game: Game) {
        viewModelScope.launch {
            val found = withContext(Dispatchers.IO) { SaveConflicts.forGame(game) }
            if (found.isNotEmpty()) {
                conflicts = found
                pendingPlay = game
                loadDeviceNames()
                open(Screen.Conflicts(game.path))
            } else {
                startGame(game)
            }
        }
    }

    /** Starts the game with the system's emulator, or explains why it can't. */
    private fun startGame(game: Game, state: String? = null, fresh: Boolean = false) {
        lastLaunch = System.currentTimeMillis()
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return
        val option = launchOption(game.systemId)
        if (option == null) {
            launchError = tr("No emulator for {0} is installed. Install RetroArch or a standalone emulator.", sg.system.name)
            open(Screen.Emulator(game.systemId))
            return
        }
        if (startingGame) return
        refreshRunning()
        val open = runningGame
        // It's the one already open: back to it.
        if (option.builtIn != null && open?.path == File(game.path).path && open.core == option.builtIn && state == null && !fresh) { toRunningGame(); return }
        viewModelScope.launch {
            // One game at a time in the player: the open one closes first, its save and its place kept.
            if (option.builtIn != null && open != null) {
                startingGame = true
                withContext(Dispatchers.IO) { app.deckard.data.RunningGame.close(getApplication()) }
                startingGame = false
                runningGame = null
            }
            when (val r = Emulators.launch(getApplication(), option, game, File(sg.folder), state)) {
                is Emulators.LaunchResult.Started -> noteLaunch(game)
                is Emulators.LaunchResult.Failed -> launchError = r.message
            }
        }
    }

    // ---- loading a save ----

    /** Why the last save picked couldn't be loaded, on that screen. */
    var saveError by mutableStateOf<String?>(null)
        private set

    fun openSaves(game: Game) { saveError = null; open(Screen.GameSaves(game.path)) }

    /** Starts [game] with [save]: a state right where it was, or the in-game save from the title screen. */
    fun playWithSave(game: Game, save: app.deckard.data.GameSave) {
        if (startingGame) return
        saveError = null
        if (save.state) { startGame(game, state = save.file.path); return }
        viewModelScope.launch {
            startingGame = true
            val ok = withContext(Dispatchers.IO) {
                // Open in the player, it would write its own save over the new one.
                app.deckard.data.RunningGame.close(getApplication())
                app.deckard.data.GameSaves.use(save.file, game.systemId, game.baseName)
            }
            startingGame = false
            if (ok) startGame(game, fresh = true) else saveError = tr("Couldn't put that save in place. The one in use is unchanged.")
        }
    }

    fun importSave(game: Game, uri: android.net.Uri) {
        viewModelScope.launch {
            val save = withContext(Dispatchers.IO) { app.deckard.data.GameSaves.import(getApplication(), uri) }
            if (save == null) saveError = tr("That file couldn't be read as a save.") else playWithSave(game, save)
        }
    }

    // ---- the game open in the player ----

    /** The game waiting in the built-in player: the side menu's first item. */
    var runningGame by mutableStateOf<app.deckard.data.RunningGame.Info?>(null)
        private set
    /** The side menu was opened from that game, and nothing was picked yet: closing it goes back to the game. */
    private var menuOverGame by mutableStateOf(false)
    private var gameShot by mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    /** The side menu is over a game: Deckard's own screen isn't drawn behind it. */
    val menuIsOverGame get() = menuOverGame && homeMenu
    /** That game's picture, to show behind the side menu; null when the menu isn't over a game, or it isn't there yet. */
    val gameBehindMenu get() = gameShot.takeIf { menuIsOverGame || shotHeld }
    /** The menu is about to open over the game: its picture is already up, under the player. */
    var shotHeld by mutableStateOf(false)
        private set

    /** Shows the picture the player just took, ahead of the menu. False: there's none. */
    fun holdGameShot(): Boolean {
        if (screen == Screen.Setup) return false
        gameShot = app.deckard.data.GameShot.read(getApplication())?.asImageBitmap() ?: return false
        shotHeld = true
        return true
    }

    fun dropHeldShot() { if (shotHeld) { shotHeld = false; gameShot = null } }
    private var goingToGame = false
    /** A game is about to start, once the one before has closed: another press doesn't start it twice. */
    private var startingGame = false

    fun refreshRunning() { runningGame = app.deckard.data.RunningGame.current(getApplication()) }

    /** Home pressed in a game (two menu buttons): the side menu, with the game first in it. */
    fun openMenuOverGame() {
        if (screen == Screen.Setup) return
        refreshRunning()
        menuPending = 0
        homePanel = false
        homeMenu = false
        bothOpen = false
        if (bothOnHome) toggleBoth() else homeMenu = true
        if (!shotHeld) gameShot = null
        menuOverGame = runningGame != null
        shotHeld = false
        readGameShot()
    }

    /** The game's picture, once the player has left it. Until then the game itself shows through the window. */
    fun readGameShot(): Boolean {
        if (menuIsOverGame && gameShot == null) gameShot = app.deckard.data.GameShot.read(getApplication())?.asImageBitmap()
        return gameShot != null
    }

    /** Back to the open game; [panel]: to its quick settings. Its play time counts on. */
    fun toRunningGame(panel: Boolean = false) {
        refreshRunning()
        val g = runningGame
        if (g == null || !app.deckard.data.RunningGame.show(getApplication(), panel)) { menuOverGame = false; homeMenu = false; return }
        goingToGame = true
        lastLaunch = System.currentTimeMillis()
        if (prefs.sessionPath == null) { prefs.sessionPath = g.path; prefs.sessionStart = lastLaunch }
    }

    /** The side menu closed without picking anything: back to the game, when it was opened from one. */
    fun dismissMenu() { if (menuOverGame) toRunningGame() else homeMenu = false }

    /** A game just started: the sound, its play count, and the session whose time is counted on return. */
    fun noteLaunch(game: Game) {
        UiSounds.play(UiSound.Launch)
        launchError = null
        endSession()
        val old = ownPlayed[game.path]
        val now = System.currentTimeMillis()
        setOwn(game.path, old?.copy(last = now, count = old.count + 1) ?: PlayRecord(now, 1))
        prefs.sessionPath = game.path
        prefs.sessionStart = now
    }

    /** Playing together on the same Wi-Fi (Play together in the side menu, or a game's options). */
    val together = TogetherModel(this)

    fun clearLaunchError() { launchError = null }

    fun chooseHomeLayout(l: HomeLayout) { prefs.homeLayout = l; homeLayout = l }
    fun choosePinnedPlace(p: PinnedPlace) { prefs.pinnedPlace = p; pinnedPlace = p }
    fun showSecondRow(on: Boolean) { prefs.homeSecondRow = on; homeSecondRow = on }
    fun chooseMediaSource(m: MediaSource) {
        prefs.mediaSource = m
        mediaSource = m
        viewModelScope.launch { reindexArt() }
    }
    /** Interface sounds: the pack and its volume (percent). */
    var soundPack by mutableStateOf(prefs.soundPack?.let { n -> SoundPack.entries.firstOrNull { it.name == n } } ?: SoundPack.Off)
        private set
    var soundVolume by mutableStateOf(prefs.soundVolume)
        private set
    fun chooseSoundPack(p: SoundPack) {
        soundPack = p
        prefs.soundPack = p.name
        UiSounds.use(getApplication(), p, soundVolume / 100f, UiSound.Menu)
    }
    /** [sample]: play a sound at the new level (A on the slider; a press or drag doesn't, it has its own). */
    fun chooseSoundVolume(v: Int, sample: Boolean = false) {
        soundVolume = v.coerceIn(0, 100)
        prefs.soundVolume = soundVolume
        UiSounds.use(getApplication(), soundPack, soundVolume / 100f, if (sample) UiSound.Select else null)
    }

    /** The CRT shader over Deckard's own screens. */
    var launcherCrt by mutableStateOf(prefs.launcherCrt?.let { n -> LauncherCrt.entries.firstOrNull { it.name == n } } ?: LauncherCrt.Off)
        private set
    fun chooseLauncherCrt(c: LauncherCrt) { launcherCrt = c; prefs.launcherCrt = c.name }

    /** The games' language (null: Deckard's) and region, apart from Deckard's own. */
    var gameLanguage by mutableStateOf(GameLanguage.chosen(getApplication()))
        private set
    var gameRegion by mutableStateOf(GameRegion.now(getApplication()))
        private set
    fun chooseGameLanguage(l: GameLanguage?) { gameLanguage = l; prefs.gameLanguage = l?.name }
    fun chooseGameRegion(r: GameRegion) { gameRegion = r; prefs.gameRegion = r.name.takeIf { r != GameRegion.Auto } }

    fun chooseGlass(on: Boolean) { Glass.on = on; prefs.glass = on }
    fun chooseGlassAmount(v: Int) { val to = v.coerceIn(5, 100); Glass.amount = to / 100f; prefs.glassAmount = to }
    fun chooseAccent(a: AccentColor) { prefs.accent = a.name; Palette.accent = a }
    fun chooseRomRoot(path: String) { prefs.romRoot = path; romRoot = path }

    fun rescan(onDone: () -> Unit = {}) {
        val root = romRoot ?: return
        if (scanning) return
        scan = ScanProgress(0, 0, "", 0)
        viewModelScope.launch {
            val result = runCatching { library.scan(root) { p -> scan = p } }
            // Unchanged: the screens keep their place.
            result.getOrNull()?.takeIf { it != systems }?.let { systems = it }
            warmSearch()
            scan = null
            reindexArt()
            if (mediaSource == MediaSource.Scrape) downloadArtwork()
            onDone()
        }
    }

    // ---- collections ----

    var collections by mutableStateOf(collectionsStore.load())
        private set

    private fun updateCollections(d: CollectionsData) {
        collections = d
        viewModelScope.launch(Dispatchers.IO) { collectionsStore.save(d) }
    }

    private var pathIndexFor: List<SystemGames>? = null
    private var pathIndex: Map<String, Game> = emptyMap()

    /** Every game by path, rebuilt when the library changes. */
    fun gameAt(path: String): Game? {
        if (pathIndexFor !== systems) {
            pathIndex = systems.flatMap { it.games }.associateBy { it.path }
            pathIndexFor = systems
        }
        return pathIndex[path]
    }

    fun isFavorite(path: String) = path in collections.favorites

    fun toggleFavorite(path: String) {
        val f = collections.favorites
        updateCollections(collections.copy(favorites = if (path in f) f - path else f + path))
        // A new favorite: ready for offline play now.
        if (path !in f) cacheForOffline()
    }

    fun inCollection(id: String, path: String) = collections.custom.firstOrNull { it.id == id }?.games?.contains(path) == true

    fun toggleInCollection(id: String, path: String) {
        updateCollections(collections.copy(custom = collections.custom.map { c ->
            if (c.id != id) c else c.copy(games = if (path in c.games) c.games - path else c.games + path)
        }))
    }

    /** Creates a collection (with [firstGame] in it, if given); returns its id. */
    fun createCollection(name: String, firstGame: String?): String {
        val c = GameCollection(Collections.newId(), name.trim(), listOfNotNull(firstGame))
        updateCollections(collections.copy(custom = collections.custom + c))
        return c.id
    }

    fun renameCollection(id: String, name: String) {
        updateCollections(collections.copy(custom = collections.custom.map { if (it.id == id) it.copy(name = name.trim()) else it }))
    }

    fun deleteCollection(id: String) {
        updateCollections(collections.copy(custom = collections.custom.filterNot { it.id == id }))
    }

    /** Adds ES-DE's favorites and custom collections; returns a short summary. */
    suspend fun importEsDe(): String {
        val esde = withContext(Dispatchers.IO) { Storage.findEsDe() } ?: return tr("ES-DE wasn't found on this device.")
        val favs = withContext(Dispatchers.IO) { Collections.esDeFavorites(esde.gamelistsDir, systems) }.filter { gameAt(it) != null }
        val custom = withContext(Dispatchers.IO) { Collections.esDeCustom(esde.collectionsDir, esde.romDir ?: romRoot) }
        val names = collections.custom.map { it.name.lowercase() }.toSet()
        val newCustom = custom.filter { it.name.lowercase() !in names }
        val addedFavs = favs.filter { it !in collections.favorites }
        updateCollections(collections.copy(
            favorites = collections.favorites + addedFavs,
            custom = collections.custom + newCustom,
            esDeImported = true,
        ))
        return tr("Added {0} favorites and {1} collections from ES-DE.", addedFavs.size, newCustom.size)
    }

    var importMessage by mutableStateOf<String?>(null)
        private set

    fun importEsDeNow() { viewModelScope.launch { importMessage = importEsDe() } }

    /** On the first start with a library, ES-DE's favorites come along by themselves. */
    private suspend fun importEsDeOnce() {
        if (!collections.esDeImported && systems.isNotEmpty()) importEsDe()
    }

    /** What a games screen shows: a system, Favorites, Recently played or a custom collection. */
    data class GameList(
        val key: String,
        val title: String,
        val games: List<Game>,
        /** The system, for a system's own list; null for collections (mixed systems). */
        val system: SystemGames?,
        val collectionId: String? = null,
    )

    fun listFor(key: String): GameList? = when {
        key == FAVORITES -> GameList(key, tr("Favorites"), collections.favorites.mapNotNull(::gameAt).sortedBy { it.title.lowercase() }, null)
        key == RECENT -> GameList(
            key, tr("Recently played"),
            played.entries.filter { !it.value.hidden }.sortedByDescending { it.value.last }.mapNotNull { gameAt(it.key) }.take(50), null,
        )
        key == ALL -> GameList(key, tr("All games"), allGames(), null)
        key == WANT -> raWant?.let { GameList(key, tr("Want to Play"), wantGames, null) }
        key.startsWith("c:") -> collections.custom.firstOrNull { it.id == key.removePrefix("c:") }?.let { c ->
            GameList(key, c.name, c.games.mapNotNull(::gameAt).sortedBy { it.title.lowercase() }, null, c.id)
        }
        else -> systems.firstOrNull { it.system.id == key }?.let { GameList(key, it.system.name, it.games, it) }
    }

    /** A tile on the home screen: a collection or a system. */
    data class HomeItem(
        val key: String,
        val label: String,
        val short: String,
        val name: String,
        val detail: String,
        val color: Long,
        val games: List<Game>,
        val system: SystemGames?,
    )

    /**
     * Collections first (Favorites and Recently played when they have games, then custom ones), then systems.
     * Worked out again only when the library, collections or play history change (not on every redraw).
     */
    val homeItems: List<HomeItem> get() = homeItemsState.value
    private val homeItemsState = derivedStateOf { buildHomeItems() }
    private fun buildHomeItems(): List<HomeItem> {
        run {
            val out = mutableListOf<HomeItem>()
            listFor(FAVORITES)?.takeIf { it.games.isNotEmpty() }?.let {
                out += HomeItem(it.key, tr("Collection"), tr("Favorites"), tr("Favorites"), gameCount(it.games.size), 0xFFD9A21B, it.games, null)
            }
            listFor(RECENT)?.takeIf { it.games.isNotEmpty() }?.let {
                out += HomeItem(it.key, tr("Collection"), tr("Recent"), tr("Recently played"), gameCount(it.games.size), 0xFF2F7FD0, it.games, null)
            }
            raWant?.takeIf { raUser != null && it.isNotEmpty() }?.let { list ->
                out += HomeItem(WANT, tr("Collection"), tr("Want to Play"), tr("Want to Play"),
                    if (wantMatched) tr("{0} of {1} in your library", wantGames.size, list.size) else gameCount(list.size), 0xFF3F9E6B, wantGames, null)
            }
            collections.custom.forEachIndexed { i, c ->
                val games = c.games.mapNotNull(::gameAt)
                out += HomeItem("c:${c.id}", tr("Collection"), c.name, c.name, gameCount(games.size), collectionColors[i % collectionColors.size], games, null)
            }
            systems.forEach { sg ->
                out += HomeItem(sg.system.id, sg.system.maker, sg.system.short, sg.system.name,
                    "${sg.system.maker} · ${sg.system.year} · ${gameCount(sg.games.size)}", sg.system.color, sg.games, sg)
            }
            return out
        }
    }

    private var allCache: Pair<List<SystemGames>, List<Game>>? = null

    /** Every game, A to Z (worked out once per library). */
    private fun allGames(): List<Game> {
        allCache?.takeIf { it.first === systems }?.let { return it.second }
        val all = systems.flatMap { it.games }.sortedBy { it.title.lowercase() }
        allCache = systems to all
        return all
    }

    /** The Library screen: All games, then everything home shows. */
    val libraryItems: List<HomeItem> get() = libraryItemsState.value
    private val libraryItemsState = derivedStateOf {
        listOf(HomeItem(ALL, tr("Library"), tr("All games"), tr("All games"), gameCount(totalGames), 0xFF5B6B7F, allGames(), null)) + homeItems
    }

    // ---- the shelf home and the collection the app starts on ----

    var homeCollection by mutableStateOf(prefs.homeCollection ?: RECENT)
        private set

    /** What the app can start on: Recently played, Favorites, each custom collection, All games. */
    val startChoices: List<Pair<String, String>>
        get() = listOf(RECENT to tr("Recently played"), FAVORITES to tr("Favorites")) +
            collections.custom.map { "c:${it.id}" to it.name } + (ALL to tr("All games"))

    fun startChoiceName(key: String) = startChoices.firstOrNull { it.first == key }?.second ?: tr("Recently played")

    fun cycleHomeCollection() {
        val keys = startChoices.map { it.first }
        val next = keys[(keys.indexOf(homeCollection) + 1).mod(keys.size)]
        homeCollection = next
        prefs.homeCollection = next
        homeKey = next
    }

    /** The shelf's main row: the chosen collection (Recently played when it's gone). */
    val shelf: GameList get() = shelfState.value
    private val shelfState = derivedStateOf { listFor(homeCollection) ?: listFor(RECENT)!! }

    /** The row under it, unless hidden: Favorites, or Recently played when Favorites is already the main row. */
    val secondShelf: GameList? get() = secondShelfState.value
    private val secondShelfState = derivedStateOf {
        listFor(if (shelf.key == FAVORITES) RECENT else FAVORITES)?.takeIf { homeSecondRow && it.games.isNotEmpty() }
    }

    /** The shelf's focused game: its picture fills the background. */
    var shelfGame by mutableStateOf<Game?>(null)

    /** The shelf's side menu (Start). */
    var homeMenu by mutableStateOf(false)
    /** The quick settings panel over Deckard's own screens (menu button + its shortcut, when that's on). */
    var homePanel by mutableStateOf(false)
    /** The home panel's first row, and whether focus is in the panel (the menu and the panel side by side: L1 and R1 move between them). */
    var panelFirst: androidx.compose.ui.focus.FocusRequester? = null
    var panelHasFocus by mutableStateOf(false)
    /** The side menu's first item, so a press that reaches the shelf while the menu opens can go there. */
    var menuFirst: androidx.compose.ui.focus.FocusRequester? = null
    /** Presses that came before the menu could take them: up (-1) or down (+1), applied once it has focus. */
    var menuPending = 0

    /** Where the shelf's focus was: row and position, kept when coming back. */
    var shelfFocus: Pair<Int, Int> = 0 to 0

    /**
     * A big picture for the shelf's background: ES-DE's fanart, screenshot or
     * title screen when there is one, otherwise the cover.
     */
    suspend fun heroFor(game: Game): File? = withContext(Dispatchers.IO) {
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return@withContext null
        val esde = prefs.esdeMedia
        if (esde != null && mediaSource != MediaSource.None) {
            Storage.awaitReady(esde)
            val rel = game.path.removePrefix(sg.folder + "/").substringBeforeLast('.')
            val folder = File(sg.folder).name
            for (type in listOf("fanart", "screenshots", "titlescreens")) for (ext in listOf("png", "jpg", "jpeg", "webp")) {
                val f = File(esde, "$folder/$type/$rel.$ext")
                if (f.isFile) return@withContext f
            }
        }
        coverFor(game)?.also { Storage.awaitReady(it.path) }
    }

    /** The game focused in the open list: X favorites it, Start opens its menu. */
    var focusedGame: Game? = null

    // ---- artwork ----

    /** Covers per system id: game key → image file. Empty when artwork is off. */
    var covers by mutableStateOf<Map<String, Map<String, File>>>(emptyMap())
        private set

    private suspend fun reindexArt() {
        val list = systems
        val own = mediaSource == MediaSource.Scrape
        if (mediaSource == MediaSource.None) {
            covers = emptyMap()
            withContext(Dispatchers.IO) { artwork.clearIndex() }
            return
        }
        val fresh = withContext(Dispatchers.IO) {
            val esde = prefs.esdeMedia ?: Storage.findEsDe()?.mediaDir?.also { prefs.esdeMedia = it }
            list.associate { it.system.id to artwork.index(it, esde, own) }
        }
        // The same as the saved one (the usual case): nothing to redraw.
        if (fresh != covers) {
            covers = fresh
            withContext(Dispatchers.IO) { artwork.saveIndex(fresh) }
        }
    }

    /** A game's cover, or null when it has none (or artwork is off). */
    fun coverFor(game: Game): File? {
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return null
        return covers[game.systemId]?.get(artwork.key(game, sg))
    }

    /** Up to [n] covers for a home tile: recently played games first. */
    fun tileCovers(item: HomeItem, n: Int = 3): List<File> {
        if (covers.isEmpty()) return emptyList()
        val games = item.games
        val recent = if (item.key == RECENT) games else games.filter { played.containsKey(it.path) }.sortedByDescending { played[it.path]!!.last }
        val step = (games.size / 7).coerceAtLeast(1)
        val spread = games.filterIndexed { i, _ -> i % step == 0 }
        return (recent + spread).asSequence().mapNotNull { coverFor(it) }.distinct().take(n).toList()
    }

    /** Games of a system without a cover. */
    fun missingCovers(sg: SystemGames): Int {
        val map = covers[sg.system.id].orEmpty()
        return sg.games.count { map[artwork.key(it, sg)] == null }
    }

    var artProgress by mutableStateOf<ArtProgress?>(null)
        private set
    /** Message after the last download: how many covers were found. */
    var artResult by mutableStateOf<String?>(null)
        private set
    private var artJob: Job? = null
    var downloadingArt by mutableStateOf(false)
        private set

    /** The Scrape covers page's choices: its systems (null: all of them), and every game or the coverless. */
    var scrapeSystems by mutableStateOf<Set<String>?>(null)
    var scrapeEveryGame by mutableStateOf(false)

    /** The systems Deckard can fetch covers for, in the library's order. */
    val scrapable: List<SystemGames> get() = systems.filter { artwork.canDownload(it.system.id) }

    /**
     * Covers for [systemIds] (null: every system), system by system: for each game without one,
     * or with [everyGame] for every game, again (replacing the covers Deckard fetched before).
     */
    fun downloadArtwork(systemIds: Set<String>? = null, everyGame: Boolean = false) {
        if (downloadingArt || mediaSource == MediaSource.None) return
        artResult = null
        downloadingArt = true
        artJob = viewModelScope.launch {
            var found = 0
            var tried = 0
            try {
                scrapable.filter { systemIds == null || it.system.id in systemIds }.forEach { sg ->
                    val map = covers[sg.system.id].orEmpty()
                    val missing = if (everyGame) sg.games else sg.games.filter { map[artwork.key(it, sg)] == null }
                    if (missing.isEmpty()) return@forEach
                    artProgress = ArtProgress(sg.system.name, 0, missing.size, 0)
                    found += artwork.download(sg, missing) { d, f -> artProgress = ArtProgress(sg.system.name, d, missing.size, f) }
                    tried += missing.size
                    reindexArt()
                }
                artResult = when {
                    tried == 0 -> tr("Every game already has a cover.")
                    everyGame -> tr("Found {0} of {1} covers.", found, tried)
                    else -> tr("Found {0} of {1} missing covers.", found, tried)
                }
            } finally {
                artProgress = null
                withContext(NonCancellable) { reindexArt() }
                downloadingArt = false
            }
        }
    }

    fun stopArtwork() {
        artJob?.cancel()
        artResult = tr("Download stopped.")
    }

    // ---- finding a cover by hand ----

    private val coverSearcher by lazy { CoverSearch(artwork) }

    /** The open Find a cover page: what's searched for, and what each source found. */
    class CoverSearchState(val path: String, query: String) {
        var query by mutableStateOf(query)
        var libretro by mutableStateOf<List<CoverCandidate>?>(null)
        var ra by mutableStateOf<List<CoverCandidate>?>(null)
        var wikipedia by mutableStateOf<List<CoverCandidate>?>(null)
        /** The picture being saved, and what went wrong with the last one. */
        var saving by mutableStateOf<String?>(null)
        var error by mutableStateOf<String?>(null)
        val busy get() = libretro == null || ra == null || wikipedia == null
    }

    var coverSearch by mutableStateOf<CoverSearchState?>(null)
        private set
    private var coverJob: Job? = null

    fun openCoverSearch(game: Game) {
        coverSearch = CoverSearchState(game.path, game.title)
        open(Screen.CoverSearch(game.path))
        searchCovers()
    }

    /** Looks in every source again, for the page's current words. */
    fun searchCovers(query: String? = null) {
        val st = coverSearch ?: return
        val game = gameAt(st.path) ?: return
        val system = systemOf(game)
        if (query != null) st.query = query.trim().ifEmpty { game.title }
        val q = st.query
        st.libretro = null; st.ra = null; st.wikipedia = null; st.error = null
        coverJob?.cancel()
        coverJob = viewModelScope.launch {
            launch { st.libretro = runCatching { coverSearcher.libretro(game.systemId, q, game.file.nameWithoutExtension) }.getOrDefault(emptyList()) }
            launch { st.wikipedia = runCatching { coverSearcher.wikipedia(q, system?.name) }.getOrDefault(emptyList()) }
            launch {
                // RetroAchievements knows the game by its ROM, not by the words searched.
                st.ra = runCatching {
                    val a = api ?: return@runCatching emptyList()
                    val id = raIdFor(game) ?: return@runCatching emptyList()
                    val g = a.game(id)
                    listOfNotNull(
                        g.boxArtUrl?.let { CoverCandidate(it, "RetroAchievements", tr("Box art · {0}", g.title)) },
                        g.titleImageUrl?.let { CoverCandidate(it, "RetroAchievements", tr("Title screen · {0}", g.title)) },
                        g.ingameImageUrl?.let { CoverCandidate(it, "RetroAchievements", tr("In game · {0}", g.title)) },
                    )
                }.getOrDefault(emptyList())
            }
        }
    }

    /** A game has a cover picked by hand. */
    fun hasPickedCover(game: Game): Boolean {
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return false
        return artwork.picked(sg, game) != null
    }

    /** Saves [c] as the game's cover and goes back. */
    fun pickCover(c: CoverCandidate) {
        val st = coverSearch ?: return
        val game = gameAt(st.path) ?: return
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return
        if (st.saving != null) return
        st.saving = c.url
        st.error = null
        viewModelScope.launch {
            val old = artwork.picked(sg, game)
            val ok = artwork.pick(sg, game, c.url)
            st.saving = null
            if (!ok) { st.error = tr("That picture couldn't be downloaded. Try another one."); return@launch }
            // The same file name may now hold another picture.
            old?.let { CoverTrim.forget(it) }
            artwork.picked(sg, game)?.let { CoverTrim.forget(it) }
            reindexArt()
            if (screen == Screen.CoverSearch(game.path)) back()
        }
    }

    /** Back to the cover found by itself. */
    fun unpickCover(game: Game) {
        val sg = systems.firstOrNull { it.system.id == game.systemId } ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { artwork.picked(sg, game)?.let { CoverTrim.forget(it) }; artwork.unpick(sg, game) }
            reindexArt()
        }
    }

    // ---- RetroAchievements ----

    var raBusy by mutableStateOf(false)
        private set
    var raError by mutableStateOf<String?>(null)
        private set
    var raProfile by mutableStateOf<RaProfile?>(null)
        private set

    fun signInRa(user: String, key: String, onDone: () -> Unit = {}) {
        if (raBusy) return
        raBusy = true
        raError = null
        viewModelScope.launch {
            RaAccount.verify(user.trim(), key.trim())
                .onSuccess {
                    prefs.saveRa(it.user, key.trim())
                    raUser = it.user
                    loadWant()
                    raProfile = it
                    raApi = null
                    // Pages opened while signed out load their achievements now.
                    details.values.filter { d -> d.ra is RaStatus.SignedOut }.forEach { d -> d.ra = RaStatus.Loading; loadRa(d) }
                    onDone()
                }
                .onFailure { raError = it.message ?: tr("Couldn't sign in.") }
            raBusy = false
        }
    }

    fun signOutRa() {
        prefs.clearRa()
        raUser = null
        raProfile = null
        raApi = null
        details.clear()
        raWant = null
        wantFile.delete()
        webSignOut()
    }

    fun clearRaError() { raError = null }

    /** Whose page the Achievements page opens on, once. */
    var achievementsUser: String? = null

    fun openAchievements() {
        open(Screen.Achievements)
    }

    /**
     * A RetroAchievements game in the library, for the Achievements page's Play
     * button: the ROM already matched to it, else one of the same title on that console.
     */
    fun localForRa(id: Int, title: String, consoleId: Int): Game? {
        raMatcher.pathFor(id)?.let(::gameAt)?.let { return it }
        val name = RaMatcher.norm(title)
        val ids = systems.map { it.system }.filter { it.raConsole == consoleId }.map { it.id }.toSet()
        if (ids.isEmpty()) return null
        return allGames().firstOrNull { it.systemId in ids && RaMatcher.norm(it.title) == name }
    }

    // ---- clubs ----

    /** The game clubs by source; empty until first opened (the last lists are kept for offline). */
    var clubs by mutableStateOf<Map<Clubs.Source, Clubs.Answer>>(emptyMap())
        private set
    var clubsLoading by mutableStateOf(false)
        private set
    /** Club games found in the library, by [Clubs.Pick.key]. */
    var clubLocal by mutableStateOf<Map<String, Game>>(emptyMap())
        private set
    /** The focused club, to come back to from a game's details. */
    var clubFocus: String? = null
    /** What went wrong opening a page. */
    var clubNote by mutableStateOf<String?>(null)

    /** The clubs followed, by [Clubs.Pick.key]. Only in Deckard: RetroShelf's own memberships aren't touched. */
    var clubsFollowed by mutableStateOf(prefs.clubsFollowed)
        private set
    /** Opens on the followed ones, when there are any. */
    var clubTab by mutableStateOf(ClubTab.Prgc)
        private set

    /** The clubs [clubTab] shows from [source]. */
    fun clubsShown(source: Clubs.Source): List<Clubs.Pick> =
        clubs[source]?.picks.orEmpty().filter { if (clubTab == ClubTab.Following) it.key in clubsFollowed else clubTab.source == source }

    private fun clubsShown() = Clubs.Source.entries.flatMap { clubsShown(it) }

    fun pickClubTab(t: ClubTab) {
        if (t == clubTab) return
        clubFocus = null
        clubTab = t
    }

    private fun toggleFollow(key: String) {
        // Unfollowed in Following, it leaves the list: the one after it takes the focus.
        if (clubTab == ClubTab.Following) {
            val keys = clubsShown().map { it.key }
            val i = keys.indexOf(key)
            clubFocus = keys.getOrNull(i + 1) ?: keys.getOrNull(i - 1)
        }
        clubsFollowed = if (key in clubsFollowed) clubsFollowed - key else clubsFollowed + key
        prefs.clubsFollowed = clubsFollowed
    }

    /** The kept lists right away, then new ones when those are old (or [force]). */
    fun loadClubs(force: Boolean = false) {
        if (clubsLoading) return
        clubsLoading = true
        clubNote = null
        viewModelScope.launch {
            try {
                if (clubs.isEmpty()) clubs = Clubs.kept(getApplication())
                clubs = Clubs.load(getApplication(), force)
            } finally {
                clubsLoading = false
            }
        }
    }

    /** Finds the clubs' games in the library: by RetroAchievements id, then by title on that console (on any, when the club doesn't say). */
    suspend fun matchClubs() {
        val picks = clubs.values.flatMap { it.picks }
        val sys = systems
        clubLocal = withContext(Dispatchers.Default) {
            val games = sys.flatMap { it.games }
            val byPath = games.associateBy { it.path }
            val byTitle = games.groupBy { RaMatcher.norm(it.title) }
            val consoles = sys.associate { it.system.id to it.system.raConsole }
            picks.mapNotNull { p ->
                val name = RaMatcher.norm(p.title ?: return@mapNotNull null)
                val game = p.raId.takeIf { it != 0 }?.let(raMatcher::pathFor)?.let(byPath::get)
                    ?: byTitle[name]?.firstOrNull { p.consoleId == 0 || consoles[it.systemId] == p.consoleId }
                game?.let { p.key to it }
            }.toMap()
        }
    }

    /** A club's page in the browser. */
    fun openClubPage(p: Clubs.Pick) {
        val ok = runCatching {
            getApplication<Application>().startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(p.page)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
        clubNote = if (ok) null else tr("No browser to open it: {0}", p.page)
    }

    // ---- Want to Play ----

    private val wantFile = File(app.filesDir, "want_to_play.json")

    /** The Want to Play list, in the site's order; null until first loaded (kept on the device for offline). */
    var raWant by mutableStateOf(readWant())
        private set
    private var wantLoaded = 0L
    private var wantLoading = false

    private fun readWant(): List<RaWant>? = runCatching {
        val a = org.json.JSONArray(wantFile.readText())
        (0 until a.length()).map { i ->
            val j = a.getJSONObject(i)
            RaWant(j.getInt("id"), j.optString("title"), j.optString("console"), j.optInt("consoleId"),
                j.optString("icon").ifEmpty { null }, j.optInt("achievements"), j.optInt("points"))
        }
    }.getOrNull()

    private fun writeWant(list: List<RaWant>) = runCatching {
        val a = org.json.JSONArray()
        list.forEach {
            a.put(org.json.JSONObject().put("id", it.id).put("title", it.title).put("console", it.console).put("consoleId", it.consoleId)
                .put("icon", it.iconUrl.orEmpty()).put("achievements", it.achievements).put("points", it.points))
        }
        wantFile.writeText(a.toString())
    }

    /** Reloads Want to Play from RetroAchievements (signed in only); the saved list stays up meanwhile. */
    fun loadWant() {
        val a = api ?: return
        if (wantLoading) return
        wantLoading = true
        viewModelScope.launch {
            runCatching { a.wantToPlay() }.onSuccess {
                raWant = it
                wantLoaded = System.currentTimeMillis()
                withContext(Dispatchers.IO) { writeWant(it) }
            }
            wantLoading = false
        }
    }

    /** RA game id → its game in the library: a file already matched to it, else the same title on that console. */
    /**
     * Want to Play games found in the library, by RetroAchievements id. Worked out in the background
     * (it takes a moment with a big library) whenever the list or the library changes.
     */
    var wantLocal by mutableStateOf<Map<Int, Game>>(emptyMap())
        private set
    /** [wantLocal] has been worked out at least once. */
    private var wantMatched by mutableStateOf(false)

    private suspend fun matchWant() {
        androidx.compose.runtime.snapshotFlow { raWant.orEmpty() to systems }.collectLatest { (list, sys) ->
            wantLocal = if (list.isEmpty() || sys.isEmpty()) emptyMap() else withContext(Dispatchers.Default) {
                val games = sys.flatMap { it.games }
                val byPath = games.associateBy { it.path }
                val bySystemTitle = games.sortedBy { it.title.lowercase() }.groupBy { it.systemId to RaMatcher.norm(it.title) }
                val consoles = sys.map { it.system }.groupBy({ it.raConsole }, { it.id })
                list.mapNotNull { w ->
                    val game = raMatcher.pathFor(w.id)?.let(byPath::get)
                        ?: consoles[w.consoleId]?.firstNotNullOfOrNull { id -> bySystemTitle[id to RaMatcher.norm(w.title)]?.firstOrNull() }
                    game?.let { w.id to it }
                }.toMap()
            }
            wantMatched = true
            // Only now are the library and the list both known: at a start, or after a change to either.
            cacheForOffline()
        }
    }

    /** The list's games you have, in the list's order: what the collection plays. */
    val wantGames: List<Game> get() = wantGamesState.value
    private val wantGamesState = derivedStateOf { raWant.orEmpty().mapNotNull { wantLocal[it.id] }.distinctBy { it.path } }

    /** The list's games that aren't in the library. */
    val wantMissing: List<RaWant> get() = wantMissingState.value
    private val wantMissingState = derivedStateOf { raWant.orEmpty().filter { it.id !in wantLocal } }

    /** A library game's RetroAchievements id: from Want to Play, or matched now (hash, then title). Null: no match. */
    suspend fun raIdFor(game: Game): Int? {
        wantLocal.entries.firstOrNull { it.value.path == game.path }?.let { return it.key }
        val a = api ?: return null
        val system = systemOf(game)?.takeIf { it.raConsole != 0 } ?: return null
        return runCatching { raMatcher.match(a, game, system) }.getOrNull()?.gameId
    }

    fun isWanted(id: Int): Boolean = raWant.orEmpty().any { it.id == id }

    /** A game being added or removed (its RA id), while the website answers. */
    var wantBusy by mutableStateOf<Int?>(null)
        private set
    /** What went wrong with the last change, for the options page. */
    var wantError by mutableStateOf<String?>(null)
    var webSignedIn by mutableStateOf(prefs.raWebSignedIn)
        private set

    private data class WantJob(val id: Int, val add: Boolean, val game: Game?)
    private var afterSignIn: WantJob? = null

    /** Adds the game to Want to Play, or takes it off. The first time, the website's sign-in comes first. */
    fun toggleWant(id: Int, game: Game?) {
        if (wantBusy != null) return
        wantError = null
        val job = WantJob(id, add = !isWanted(id), game)
        if (!webSignedIn) {
            afterSignIn = job
            open(Screen.RaWebSignIn)
            return
        }
        runWant(job)
    }

    private fun runWant(job: WantJob) {
        wantBusy = job.id
        pageJob?.let { onPageData(it.nonce, null) }
        val nonce = System.nanoTime().toString()
        pageCallbacks[nonce] = { json ->
            val status = json?.let { runCatching { org.json.JSONObject(it).optInt("status", -1) }.getOrNull() } ?: -2
            wantBusy = null
            when {
                status in 200..299 -> applyWant(job)
                status == 401 || status == 419 -> {
                    // The website session ended: sign in again, then carry on.
                    saveWebSignedIn(false)
                    afterSignIn = job
                    if (screen != Screen.RaWebSignIn) open(Screen.RaWebSignIn)
                }
                status == -2 -> wantError = tr("retroachievements.org didn't answer. Try again.")
                status < 0 -> wantError = tr("Couldn't reach retroachievements.org.")
                else -> wantError = tr("Couldn't change Want to Play (error {0}).", status)
            }
        }
        // A tiny page on the site, so the script's requests carry its cookies.
        pageJob = PageJob("${RaWeb.ORIGIN}/robots.txt", nonce, RaWeb.wantToPlayScript(job.id, job.add, nonce))
        viewModelScope.launch {
            delay(25_000)
            if (pageCallbacks.containsKey(nonce)) onPageData(nonce, null)
        }
    }

    /** Shows the change right away, then checks with RetroAchievements (keeping it if the reload lags behind). */
    private fun applyWant(job: WantJob) {
        val list = raWant.orEmpty()
        val known = job.game?.let { g ->
            val sys = systemOf(g)
            RaWant(job.id, g.title, sys?.name.orEmpty(), sys?.raConsole ?: 0, null, 0, 0)
        } ?: RaWant(job.id, tr("Game {0}", job.id), "", 0, null, 0, 0)
        val changed = if (job.add) (if (list.any { it.id == job.id }) list else listOf(known) + list) else list.filterNot { it.id == job.id }
        raWant = changed
        val a = api ?: return
        viewModelScope.launch {
            val fresh = runCatching { a.wantToPlay() }.getOrNull() ?: return@launch
            val inFresh = fresh.any { it.id == job.id }
            val merged = when {
                job.add && !inFresh -> listOf(known) + fresh
                !job.add && inFresh -> fresh.filterNot { it.id == job.id }
                else -> fresh
            }
            raWant = merged
            wantLoaded = System.currentTimeMillis()
            withContext(Dispatchers.IO) { writeWant(merged) }
        }
    }

    /** The sign-in page reached a signed-in page. */
    fun onWebSignedIn() {
        saveWebSignedIn(true)
        if (screen == Screen.RaWebSignIn) back()
        afterSignIn?.let { runWant(it) }
        afterSignIn = null
    }

    /** Left the sign-in page without signing in: a press waiting for it is dropped, not run later. */
    fun leftWebSignIn() { if (!webSignedIn) afterSignIn = null }

    fun openWebSignIn() { if (screen != Screen.RaWebSignIn) open(Screen.RaWebSignIn) }

    fun webSignOut() {
        RaWeb.signOut()
        saveWebSignedIn(false)
    }

    private fun saveWebSignedIn(v: Boolean) {
        webSignedIn = v
        prefs.raWebSignedIn = v
    }

    /** Signed in or out of the website from the Achievements page (Wasabi): same cookies, same flag. */
    fun followWasabiWebSignIn(v: Boolean) = saveWebSignedIn(v)

    /** The Web API key, for the Achievements page (Wasabi). */
    val raKey: String? get() = prefs.raKey

    // ---- Syncthing ----

    var syncInstalled by mutableStateOf<String?>(null)
        private set
    var syncAroundPlay by mutableStateOf(prefs.syncAroundPlay)
        private set
    var syncHasKey by mutableStateOf(prefs.syncKey != null)
        private set
    /** Folders Syncthing shares, with their status; null until connected. */
    var syncFolders by mutableStateOf<List<Pair<SyncFolder, SyncStatus?>>?>(null)
        private set
    var syncError by mutableStateOf<String?>(null)
        private set
    var syncBusy by mutableStateOf(false)
        private set
    var syncDevices by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** Save conflicts on screen (one game's or all), and the game waiting for the choice. */
    var conflicts by mutableStateOf<List<SaveConflict>>(emptyList())
        private set
    var conflictCount by mutableIntStateOf(0)
        private set
    private var pendingPlay: Game? = null

    fun toggleSyncAroundPlay() {
        syncAroundPlay = !syncAroundPlay
        prefs.syncAroundPlay = syncAroundPlay
        val app = getApplication<Application>()
        if (syncAroundPlay) SyncAround.onShown(app) else SyncAround.stop(app)
    }

    fun openSyncthing() {
        val app = getApplication<Application>()
        if (!SyncthingApp.open(app)) SyncthingApp.openStore(app)
    }

    /** Checks [key] against Syncthing and keeps it. */
    fun saveSyncKey(key: String, onDone: () -> Unit) {
        if (syncBusy) return
        syncBusy = true
        syncError = null
        viewModelScope.launch {
            val api = SyncthingApi(key.trim())
            api.connect()
                .onSuccess {
                    prefs.syncKey = key.trim()
                    syncHasKey = true
                    refreshSync(rescanSaves = false)
                    onDone()
                }
                .onFailure { syncError = it.message ?: tr("Couldn't reach Syncthing.") }
            syncBusy = false
        }
    }

    fun forgetSyncKey() {
        prefs.syncKey = null
        syncHasKey = false
        syncFolders = null
        syncError = null
    }

    fun clearSyncError() { syncError = null }

    /** Folder status (with a key), and when [rescanSaves], a rescan of the folders that hold saves. */
    fun refreshSync(rescanSaves: Boolean = false) {
        viewModelScope.launch {
            conflictCount = withContext(Dispatchers.IO) { SaveConflicts.all().size }
            val key = prefs.syncKey ?: return@launch
            val api = SyncthingApi(key)
            if (api.connect().isFailure) {
                syncFolders = null
                return@launch
            }
            val folders = runCatching { api.folders() }.getOrDefault(emptyList())
            if (rescanSaves) {
                val saveRoots = SaveConflicts.roots().map { norm(it.path) }
                folders.filter { f -> saveRoots.any { it.startsWith(norm(f.path)) || norm(f.path).startsWith(it) } }
                    .forEach { api.scan(it.id) }
            }
            syncFolders = folders.map { it to runCatching { api.status(it.id) }.getOrNull() }
            syncDevices = runCatching { api.deviceNames() }.getOrDefault(syncDevices)
        }
    }

    /** What's worth sharing, and whether a Syncthing folder covers it yet. */
    fun suggestedSyncFolders(): List<Triple<String, String, Boolean>> {
        val shared = syncFolders?.map { norm(it.first.path) }
        return listOfNotNull(
            tr("Deckard saves and states") to "/storage/emulated/0/Deckard",
            tr("RetroArch saves") to "/storage/emulated/0/RetroArch/saves",
            tr("RetroArch states") to "/storage/emulated/0/RetroArch/states",
            romRoot?.let { "ROMs" to it },
        ).filter { File(it.second).isDirectory }.map { (label, path) ->
            Triple(label, path, shared?.any { norm(path).startsWith(it) } ?: false)
        }
    }

    private fun norm(p: String) = p.replace(Regex("^/sdcard"), "/storage/emulated/0").trimEnd('/') + "/"

    private fun loadDeviceNames() {
        val key = prefs.syncKey ?: return
        viewModelScope.launch {
            val api = SyncthingApi(key)
            if (api.connect().isSuccess) syncDevices = runCatching { api.deviceNames() }.getOrDefault(syncDevices)
        }
    }

    /** Settings → save conflicts: every one found. */
    fun openConflicts() {
        viewModelScope.launch {
            conflicts = withContext(Dispatchers.IO) { SaveConflicts.all() }
            pendingPlay = null
            loadDeviceNames()
            open(Screen.Conflicts(null))
        }
    }

    /** Keeps [keep] for [conflict]; once none are left, plays the game that was waiting. */
    fun resolveConflict(conflict: SaveConflict, keep: File) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { SaveConflicts.resolve(conflict, keep) }
            r.onFailure { syncError = tr("Couldn't keep that save: {0}", it.message) }
            conflicts = conflicts.filter { it.current != conflict.current }
            conflictCount = withContext(Dispatchers.IO) { SaveConflicts.all().size }
            if (conflicts.isEmpty()) finishConflicts(play = true)
        }
    }

    /** Leaves the conflicts for later; still plays the game when one was waiting. */
    fun finishConflicts(play: Boolean) {
        back()
        val g = pendingPlay
        pendingPlay = null
        if (play && g != null) startGame(g)
    }

    // ---- RetroAchievements in the built-in player ----

    private val raConnect = RaConnect(app)
    var raPlayUser by mutableStateOf(prefs.raPlayUser)
        private set
    var raMode by mutableStateOf(prefs.raMode)
        private set
    /** Casual unlocks earned offline, not sent yet. */
    var raWaiting by mutableIntStateOf(0)
        private set
    var raSending by mutableStateOf(false)
        private set
    var raSendResult by mutableStateOf<String?>(null)
        private set

    // ---- built-in player: speed, rewind, controls ----

    var player by mutableStateOf(PlayerSettings.load(app))
        private set

    /** The action waiting for its new button, on the Controls screen. */
    var capturing by mutableStateOf<PlayerAction?>(null)
        private set
    private var captureTimeout: Job? = null

    private fun updatePlayer(change: (PlayerSettings) -> PlayerSettings) {
        player = PlayerSettings.update(getApplication(), change)
    }

    /** A button changed on a Controls screen: every game's, or on an emulator's the own settings of its games. */
    private fun updateControls(change: (PlayerSettings) -> PlayerSettings) = updatePlayer { p ->
        val core = (screen as? Screen.CoreControls)?.core ?: return@updatePlayer change(p)
        val on = p.withOwnCore(core)
        val own = on.coreProfiles.getValue(core)
        on.copy(coreProfiles = on.coreProfiles + (core to own.copy(s = change(own.s.keysOn(core)))))
    }

    /** 2× → 3× → 4× → off → 2×. */
    fun cycleFastForwardSpeed() = updatePlayer {
        when {
            !it.fastForward -> it.copy(fastForward = true, fastForwardSpeed = 2)
            it.fastForwardSpeed >= 4 -> it.copy(fastForward = false)
            else -> it.copy(fastForwardSpeed = it.fastForwardSpeed + 1)
        }
    }
    fun toggleFastForwardMode() = updatePlayer { it.copy(fastForwardToggle = !it.fastForwardToggle) }
    fun toggleRewind() = updatePlayer { it.copy(rewind = !it.rewind) }
    fun toggleResume() = updatePlayer { it.copy(resume = !it.resume) }
    fun toggleSgbBorders() = updatePlayer { it.copy(sgbBorders = !it.sgbBorders) }

    /** A built-in emulator's own settings as last seen in a game, with Deckard's choices; null before any game ran on it. */
    fun coreOptionList(core: String) = app.deckard.data.CoreOptions.cached(getApplication(), core, player.coreOptions[core].orEmpty())
        ?.cappedTo(if (player.resolutionToScreen) app.deckard.data.CoreOptions.screenSize(getApplication()) else null)

    fun toggleResolutionToScreen() = updatePlayer { it.copy(resolutionToScreen = !it.resolutionToScreen) }
    fun setPlayerName(name: String) = updatePlayer { it.copy(playerName = name.trim()) }
    fun setCoreOption(core: String, o: app.deckard.data.CoreOption, value: String) =
        updatePlayer { it.withCoreOption(core, o.key, value, o.def) }
    fun resetCoreOptions(core: String) = updatePlayer { it.copy(coreOptions = it.coreOptions - core) }

    /** Custom DS layout [slot] from Settings: for wide or tall views ([tall]), and the layout in use from now on. */
    fun saveDsScreens(slot: Int, d: app.deckard.data.DsScreens, tall: Boolean) =
        editSystem("nds", DS_CORE) { it.withCustomScreens(slot, tall, d).copy(dsLayout = app.deckard.data.DsLayout.custom(slot)) }

    /**
     * [change] on how [id]'s games look: on its emulator's own settings when they're on, else
     * on every game's, so the Screen page and the emulator's own page always show the same.
     */
    fun editSystem(id: String, core: String? = coreInUse(id), change: (PlayerSettings) -> PlayerSettings) =
        updatePlayer { it.edit("", "", change, core) }

    /** The settings [id]'s games play with. */
    fun systemSettings(id: String, core: String? = coreInUse(id)): PlayerSettings = player.forCore(core)

    /** The built-in emulator [id]'s games run on: the one chosen, or its usual one when they run on another app. */
    fun coreInUse(id: String): String? = launchOption(id)?.builtIn ?: Emulators.coreOf(id)

    /** The emulator Deckard's DS layouts are for. */
    val DS_CORE = "melondsds"

    /** Speed for one built-in emulator's games: turns on its own settings. */
    fun editCore(core: String, change: (PlayerSettings) -> PlayerSettings) = updatePlayer { it.editCore(core, change) }

    /** The systems [core] plays: the library's, or all of them when it has none. */
    fun coreSystems(core: String): List<GameSystem> {
        val all = Emulators.systemsOn(core)
        return all.filter { s -> systems.any { it.system.id == s.id } }.ifEmpty { all }
    }

    /** Everything on [core]'s page back to the defaults. */
    fun resetCore(core: String) = updatePlayer { it.resetCore(core, Emulators.systemsOn(core).map { s -> s.id }) }

    /** The row of an emulator's page that opened another page: focused again on coming back. */
    var corePageReturn: String? = null

    fun cycleSystemFilter(id: String) = editSystem(id) {
        val f = it.filter(id)
        it.copy(filters = it.filters + (id to ScreenFilter.entries[(f.ordinal + 1) % ScreenFilter.entries.size]))
    }
    fun cycleSystemBezel(id: String) = editSystem(id) {
        val b = it.bezel(id)
        it.copy(bezels = it.bezels + (id to app.deckard.data.Bezel.entries[(b.ordinal + 1) % app.deckard.data.Bezel.entries.size]))
    }
    fun cycleSystemScaling(id: String) = editSystem(id) {
        val s = it.scaling(id)
        it.copy(scalings = it.scalings + (id to Scaling.entries[(s.ordinal + 1) % Scaling.entries.size]))
    }

    /** The player's brightness for every game: the system's, then 30% to 100%. */
    fun cyclePlayerBrightness() = updatePlayer {
        val steps = listOf(null, 0.3f, 0.5f, 0.7f, 1f)
        val i = steps.indexOfFirst { s -> s == it.brightness }.let { i -> if (i < 0) 0 else i }
        it.copy(brightness = steps[(i + 1) % steps.size])
    }
    fun toggleXboxLayout() = updatePlayer { it.copy(xboxLayout = !it.xboxLayout) }

    /** The left stick as the D-pad: every game's, or [core]'s. */
    fun setLeftStickDpad(core: String?, on: Boolean) {
        if (core == null) playerDefault { it.copy(leftStickDpad = on) } else editCore(core) { it.copy(leftStickDpad = on) }
    }

    /** Rumble: every game's, or [core]'s. */
    fun setRumble(core: String?, on: Boolean) {
        if (core == null) playerDefault { it.copy(rumble = on) } else editCore(core) { it.copy(rumble = on) }
    }

    /** PSP games' right stick as the D-pad: on PPSSPP's own settings when they're on. */
    fun setPspRightStick(on: Boolean) = updatePlayer { it.setRightStickDpad("ppsspp", on) }
    fun toggleButtonGuide() = updatePlayer { it.copy(buttonGuide = !it.buttonGuide) }
    fun toggleQuickOnHome() = updatePlayer { it.copy(quickOnHome = !it.quickOnHome) }
    fun toggleMenuTogether() = updatePlayer { it.copy(menuTogether = !it.menuTogether) }
    fun toggleHoldForMenu() = updatePlayer { it.copy(holdForMenu = !it.holdForMenu) }
    fun toggleHomeTogether() = updatePlayer { it.copy(homeTogether = !it.homeTogether) }
    fun toggleTogetherOnHome() = updatePlayer { it.copy(togetherOnHome = !it.togetherOnHome) }

    /** Menu buttons: as found → one → two → as found. */
    fun cycleMenuButtons() = updatePlayer {
        it.copy(twoMenuButtons = when (it.twoMenuButtons) { null -> false; false -> true; true -> null })
    }

    /** Android's status bar hidden on Deckard's screens (Settings → Look and feel → Full screen). */
    var fullscreen by mutableStateOf(prefs.fullscreen)
        private set
    fun toggleFullscreen() { fullscreen = !fullscreen; prefs.fullscreen = fullscreen }
    fun cycleDsLayout() = editSystem("nds", DS_CORE) { it.copy(dsLayout = DsLayout.entries[(it.dsLayout.ordinal + 1) % DsLayout.entries.size]) }

    /** A game's own settings on or off (they're kept while off). */
    fun toggleGameProfile(key: String) = updatePlayer { p ->
        p.profiles[key]?.let { p.copy(profiles = p.profiles + (key to it.copy(on = !it.on))) } ?: p
    }

    /** A game's own settings gone: it goes back to every game's. */
    fun forgetGameProfile(key: String) = updatePlayer { it.copy(profiles = it.profiles - key) }

    /** A built-in core's own settings on or off (the first time: a copy of every game's). */
    fun toggleCoreProfile(core: String) = updatePlayer { it.withCoreProfile(core, !it.hasCoreProfile(core)) }

    /** A core's own settings gone: its games go back to every game's. */
    fun forgetCoreProfile(core: String) = updatePlayer { it.copy(coreProfiles = it.coreProfiles - core) }

    /** The game (or "core:" and a core id) focused on Settings → Emulation → Own settings (X forgets it). */
    var profileFocus: String? = null

    /** The system focused on Settings → Emulation → Screen (X changes its scaling). */
    var screenFocus: String? = null

    /** Systems the built-in player can run: the library's, or all of them before a scan. */
    fun screenSystems(): List<GameSystem> {
        val all = Systems.all.filter { s -> Emulators.options(s.id).any { it.builtIn != null } }
        val mine = all.filter { s -> systems.any { it.system.id == s.id } }
        return mine.ifEmpty { all }
    }
    fun resetControls() = updateControls { it.copy(keys = emptyMap(), extraKeys = emptyMap(), shortcuts = emptyMap(), custom = it.custom.filterNot { c -> c.key.size == 1 && c.value is app.deckard.data.BackTarget.Direct }) }

    /** The menu-button shortcut waiting for its button, if any. */
    var capturingShortcut by mutableStateOf<Shortcut?>(null)
        private set

    /** The next button pressed does [s] alone, or with the menu button if that's held; [pairOnly]: always with it. */
    fun startShortcutCapture(s: Shortcut, pairOnly: Boolean = false) {
        capturing = null
        shortcutPairOnly = pairOnly
        shortcutPair = false
        shortcutAsked = android.os.SystemClock.uptimeMillis()
        capturingShortcut = s
        captureTimeout?.cancel()
        captureTimeout = viewModelScope.launch { delay(6_000); capturingShortcut = null }
    }

    private var shortcutPairOnly = false
    private var shortcutPair = false
    private var shortcutAsked = 0L

    /** Called by MainActivity with every key while [capturingShortcut], or the menu button is still down after; true when it was taken. */
    fun captureShortcut(e: android.view.KeyEvent): Boolean {
        val down = e.action == android.view.KeyEvent.ACTION_DOWN
        if (app.deckard.data.isMenuButton(e)) {
            val s = capturingShortcut
            if (s == null && !shortcutPair) return false
            if (down) shortcutPair = true
            else {
                // Let go without another button: nothing is chosen.
                shortcutPair = false
                if (s != null) { captureTimeout?.cancel(); capturingShortcut = null }
            }
            return true
        }
        val s = capturingShortcut ?: return false
        val code = app.deckard.data.BackButtons.code(e) ?: e.keyCode.takeIf { android.view.KeyEvent.isGamepadButton(it) } ?: return false
        if (!down || e.repeatCount > 0) return false
        if (e.eventTime - shortcutAsked < 150) return true   // the press that asked, reported twice
        captureTimeout?.cancel()
        capturingShortcut = null
        // Only an ordinary button can go with the menu button: pairs are kept by its key.
        if ((shortcutPairOnly || shortcutPair) && code > 0) updateControls { it.assignShortcut(s, code) }
        else if (!shortcutPairOnly) updateControls { it.assignAlone(s, code) }
        return true
    }

    /** The shortcut row with focus on the Controls screen, for X. */
    var shortcutFocus by mutableStateOf<Shortcut?>(null)

    /** The focused row on Controls (any button). */
    var controlFocus by mutableStateOf<PlayerAction?>(null)

    /** X: takes [a]'s last added button off, or a hotkey off its only one (off until one is set again). */
    fun removeKey(a: PlayerAction) = updateControls { it.removeKey(a) }

    /** Takes a shortcut off its button. */
    fun clearShortcut(s: Shortcut) = updateControls { it.clearShortcut(s) }

    /** The button chosen is added to [capturing]'s, instead of taking its button's place. */
    var capturingMore by mutableStateOf(false)
        private set

    /** The next controller button pressed becomes [a]'s, or with [more] one more of its (gives up after 6 seconds). */
    fun startCapture(a: PlayerAction, more: Boolean = false) {
        capturingShortcut = null
        capturingMore = more
        capturing = a
        captureTimeout?.cancel()
        captureTimeout = viewModelScope.launch { delay(6_000); capturing = null }
    }

    /** Called by MainActivity with the button pressed; false when nothing was waiting for one. */
    fun captureKey(code: Int): Boolean {
        val a = capturing ?: return false
        captureTimeout?.cancel()
        capturing = null
        updateControls { if (capturingMore) it.addKey(a, code) else it.assign(a, code) }
        return true
    }

    /** Fast-forward, rewind and the menu button's shortcuts: all on their usual buttons, or none. */
    fun setShortcuts(on: Boolean) = updatePlayer { it.withShortcuts(on) }

    // ---- back buttons ----

    /** Settings → Back buttons waits for the press of the one to add. */
    var capturingBack by mutableStateOf(false)
        private set
    /** Why the last press couldn't be added. */
    var backNote by mutableStateOf<String?>(null)
        private set
    private var backAsked = 0L

    /** Waiting for an ordinary button, to give it a combination, rather than for a spare one. */
    var capturingAny by mutableStateOf(false)
        private set

    fun startBackCapture(any: Boolean = false) {
        backNote = null
        capturingAny = any
        capturingBack = true
        backAsked = android.os.SystemClock.uptimeMillis()
        captureTimeout?.cancel()
        captureTimeout = viewModelScope.launch {
            delay(8_000)
            if (capturingBack) { capturingBack = false; backNote = if (capturingAny) tr("Nothing was pressed") else tr("Nothing came through: Android doesn't pass that button on, or it needs turning on in the device's settings") }
        }
    }

    /** Called by MainActivity with every key while [capturingBack]; true when it was taken. */
    fun captureBack(e: android.view.KeyEvent): Boolean {
        if (e.eventTime - backAsked < 200) return true   // the press that asked, reported twice
        val code = app.deckard.data.BackButtons.code(e) ?: e.keyCode.takeIf { capturingAny && android.view.KeyEvent.isGamepadButton(it) && !app.deckard.data.isMenuButton(e) }
        if (code == null && !android.view.KeyEvent.isGamepadButton(e.keyCode)) return false
        captureTimeout?.cancel()
        capturingBack = false
        if (code == null) {
            backNote = tr("That came through as {0}, an ordinary button. If it's on the back, the device's own settings decide what it does. Combination on an ordinary button, below, changes it anyway", app.deckard.data.keyName(e.keyCode))
            return true
        }
        // An ordinary one starts as what it does now, so nothing changes until something is picked.
        if (code !in player.backButtons) setBackButton(code, app.deckard.data.BackTarget.buttons(app.deckard.data.PlayerAction.entries.filter { code in player.keysFor(it) }))
        open(Screen.BackButtonPick(code))
        return true
    }

    fun setBackButton(code: Int, t: app.deckard.data.BackTarget?) = updatePlayer { it.copy(backButtons = it.backButtons + (code to t)) }
    fun forgetBackButton(code: Int) = updatePlayer { it.copy(backButtons = it.backButtons - code) }

    fun chooseRaMode(m: RaMode) { raMode = m; prefs.raMode = m }
    fun chooseHomeCollection(key: String) { homeCollection = key; prefs.homeCollection = key; homeKey = key }
    fun chooseSearchKeys(on: Boolean) { searchKeys = on; prefs.searchKeys = on }
    fun chooseAutoScan(on: Boolean) { autoScan = on; prefs.autoScan = on }
    /** A player setting back to its default ([f] puts it there). */
    fun playerDefault(f: (PlayerSettings) -> PlayerSettings) = updatePlayer(f)
    /** A system's emulator back to Deckard's pick (or ES-DE's). */
    fun resetEmulator(systemId: String) { prefs.setEmulator(systemId, null); emulatorTick++ }
    /** What the system would run on without a choice made in Deckard. */
    fun defaultLaunchOption(systemId: String): LaunchOption? =
        Emulators.resolve(getApplication(), systemId, null, esDeChoices[systemId])
    /** A system's shader, scaling and bezel back to the defaults. */
    fun resetSystemScreen(id: String) = editSystem(id) { it.copy(filters = it.filters + (id to ScreenFilter.Sharp), scalings = it.scalings + (id to Scaling.Fit), bezels = it.bezels + (id to app.deckard.data.Bezel.Off)) }

    fun cycleRaMode() {
        val all = RaMode.entries
        raMode = all[(raMode.ordinal + 1) % all.size]
        prefs.raMode = raMode
    }

    fun signInPlay(user: String, password: String, onDone: () -> Unit = {}) {
        if (raBusy) return
        raBusy = true
        raError = null
        viewModelScope.launch {
            raConnect.login(user.trim(), password)
                .onSuccess { (name, token) ->
                    prefs.savePlayToken(name, token)
                    raPlayUser = name
                    sendQueuedUnlocks(quiet = true)
                    onDone()
                }
                .onFailure { raError = it.message ?: tr("Couldn't sign in.") }
            raBusy = false
        }
    }

    fun signOutPlay() {
        prefs.clearPlayToken()
        raPlayUser = null
        raWaiting = 0
        prefs.raOfflinePaths = emptySet()
        prefs.raOfflineAt = 0
        OfflineGames.lists = null
        viewModelScope.launch(Dispatchers.IO) { raConnect.forget() }
    }

    /** Sends unlocks earned offline; [quiet] skips the result line (on resume). */
    fun sendQueuedUnlocks(quiet: Boolean = false) {
        val user = prefs.raPlayUser ?: return
        val token = prefs.raToken ?: return
        if (raSending) return
        raSending = true
        viewModelScope.launch {
            val before = withContext(Dispatchers.IO) { raConnect.waiting(user) }
            val left = withContext(Dispatchers.IO) {
                if (before > 0 && raConnect.online()) raConnect.flush(user, token) else before
            }
            raWaiting = left
            if (!quiet) raSendResult = when {
                before == 0 -> tr("Nothing waiting.")
                left == 0 -> if (before == 1) tr("1 unlock sent.") else tr("{0} unlocks sent.", before)
                left == before -> tr("No connection. They'll be sent later.")
                else -> tr("{0} sent, {1} still waiting.", before - left, left)
            }
            raSending = false
        }
    }

    private var offlineCaching = false
    private var offlineAgain = false
    /** Games that couldn't be made ready, not tried again until all are; true: the ROM couldn't be identified. */
    private val offlineNo = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    /**
     * Gets Favorites and Want to Play ready to start with achievements
     * offline (casual): each game's achievements and your unlocks go into the
     * player's offline cache. All of them twice a day; a game new to either
     * list on the next return to Deckard. Signed in for the player, online only.
     */
    fun cacheForOffline(now: Boolean = false) {
        if (raMode == RaMode.Off) return
        if (offlineCaching) { offlineAgain = true; return }   // what's new is looked at when this one ends
        val user = prefs.raPlayUser ?: return
        val token = prefs.raToken ?: return
        val a = api ?: return
        val games = offlineWanted()
        val due = now || System.currentTimeMillis() - prefs.raOfflineAt > 12 * 60 * 60_000L
        val done = prefs.raOfflinePaths
        if (due) offlineNo.clear()
        val todo = if (due) games else games.filter { it.first.path !in done && !offlineNo.containsKey(it.first.path) }
        if (todo.isEmpty()) return
        offlineCaching = true
        OfflineGames.preparing = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!raConnect.online()) { if (now) OfflineGames.note = tr("No connection. Try again when there's one."); return@launch }
                val ok = mutableSetOf<String>()
                var ready = 0   // the ones with something to earn
                for ((g, console) in todo) {
                    val hash = runCatching { RaMatcher.hashFor(g.file, console) }.getOrNull()
                    if (hash == null) { offlineNo[g.path] = true; continue }
                    val id = raConnect.cacheGame(user, token, hash, g.path)
                    if (id == null) { if (raConnect.answered(hash)) offlineNo[g.path] = false; continue }
                    val info = runCatching { a.game(id) }.getOrNull() ?: continue
                    val hard = info.achievements.mapNotNull { x -> raTime(x.earnedHcAt)?.let { x.id to it } }.toMap()
                    val soft = info.achievements.mapNotNull { x -> raTime(x.earnedAt)?.let { x.id to it } }.toMap()
                    raConnect.cacheSession(user, id, hash, soft, hard)
                    ok += g.path
                    if (info.achievements.isNotEmpty()) ready++
                }
                prefs.raOfflinePaths = (if (due) emptySet() else done) + ok
                if (due) prefs.raOfflineAt = System.currentTimeMillis()
                if (now) OfflineGames.note = tr("Done: {0} of {1} ready", ready, todo.size)
            } finally {
                offlineCaching = false
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                    OfflineGames.preparing = false
                    if (OfflineGames.lists != null) loadOfflineGames()
                    if (offlineAgain) { offlineAgain = false; cacheForOffline() }
                }
            }
        }
    }

    /** Favorites and Want to Play that a built-in emulator plays and RetroAchievements covers, with their console there. */
    private fun offlineWanted(): List<Pair<Game, Int>> = (collections.favorites.mapNotNull(::gameAt) + wantGames).distinctBy { it.path }
        .mapNotNull { g -> systemOf(g)?.raConsole?.takeIf { it != 0 && playsBuiltIn(g.systemId) }?.let { g to it } }

    private fun playsBuiltIn(systemId: String) = Emulators.options(systemId).any { it.builtIn != null }

    /** The Achievements page's Offline tab: what's kept for the player, and the wanted games that aren't. */
    fun loadOfflineGames(onDone: () -> Unit = {}) {
        val user = prefs.raPlayUser?.takeIf { prefs.raToken != null }
        val wanted = offlineWanted()
        val problem = when {
            user == null -> tr("Sign in in Settings → RetroAchievements → Earn achievements in Deckard to earn them offline.")
            raMode == RaMode.Off -> tr("Achievements are off: choose Casual in Settings → RetroAchievements → Mode.")
            else -> null
        }
        viewModelScope.launch {
            val kept = withContext(Dispatchers.IO) { user?.let { raConnect.offlineGames(it) }.orEmpty() }
            // Kept before the ROM was written down: found by the game's name.
            val local = kept.filter { it.id > 0 }.associate { k -> k.hash to (k.path?.let(::gameAt) ?: if (k.path == null) localForRa(k.id, k.title, k.consoleId) else null) }
            val ready = kept.filter { it.ready }.mapNotNull { k ->
                val g = local[k.hash]?.takeIf { playsBuiltIn(it.systemId) } ?: return@mapNotNull null   // no ROM here, nothing to play
                g.path to OfflineGames.Ready(k.hash, k.id, k.title.ifBlank { g.title }, systemOf(g)?.name.orEmpty(), k.iconUrl, k.total, k.earned, k.waiting)
            }.distinctBy { it.first }
            val have = ready.map { it.first }.toSet()
            val byPath = kept.filter { it.path != null }.associateBy { it.path }
            val missing = if (user == null) emptyList() else wanted.map { it.first }.filter { it.path !in have }.map { g ->
                val k = byPath[g.path]
                OfflineGames.NotReady(g.path, g.title, systemOf(g)?.name.orEmpty(), when {
                    k == null -> if (offlineNo[g.path] == true) tr("Deckard couldn't identify this file") else tr("Not ready yet")
                    k.id == 0 -> tr("RetroAchievements doesn't know this version of the game")
                    k.id >= app.deckard.data.RaConnect.UNSUPPORTED -> tr("RetroAchievements doesn't support this version of the game")
                    k.total == 0 -> tr("No achievements yet")
                    else -> tr("Not ready yet")
                })
            }
            OfflineGames.lists = OfflineGames.Lists(ready.map { it.second }.sortedBy { it.title.lowercase() }, missing.sortedBy { it.title.lowercase() },
                problem, canPrepare = problem == null && wanted.isNotEmpty() && raUser != null)
            onDone()
        }
    }

    /** Settings → RetroAchievements → Games ready offline. */
    fun openOfflineGames() { OfflineGames.show = true; open(Screen.Achievements) }

    /** "2024-11-01 12:34:56" (the Web API's UTC time) in seconds. */
    private fun raTime(s: String?): Long? = s?.let {
        runCatching {
            java.time.LocalDateTime.parse(it.trim(), java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                .toEpochSecond(java.time.ZoneOffset.UTC)
        }.getOrNull()
    }

    // ---- setup ----

    /** Ends setup: saves the choices and shows Home. */
    fun finishSetup() {
        updatePlayer { it }   // written even if nothing was changed: see PlayerSettings.load
        prefs.setupDone = true
        reset(Screen.Home)
    }

    /** Settings → "Run setup again". */
    fun restartSetup() { reset(Screen.Setup) }

    /** ES-DE install found on the device, looked up once per setup. */
    fun findEsDe(): Storage.EsDe? = Storage.findEsDe().also { prefs.esdeMedia = it?.mediaDir }

    // ---- details page (Y) ----

    private val raMatcher = RaMatcher(app)

    /** A game's genre on RetroAchievements; null when signed out or its system isn't there. */
    suspend fun raGenre(game: Game): Result<String?>? {
        val a = api ?: return null
        val system = systemOf(game)?.takeIf { it.raConsole > 0 } ?: return null
        return runCatching { raMatcher.match(a, game, system)?.let { a.game(it.gameId).genre } }
    }
    private var raApi: RaApi? = null

    /** The Web API client for the signed-in user, or null when signed out. */
    private val api: RaApi?
        get() {
            val u = raUser ?: return null
            val k = prefs.raKey ?: return null
            raApi?.takeIf { it.user == u }?.let { return it }
            return RaApi(u, k, getApplication<Application>().cacheDir).also { raApi = it }
        }

    private val details = mutableMapOf<String, DetailsState>()

    fun detailsState(path: String): DetailsState = details.getOrPut(path) { DetailsState(path) }

    /** Opens a game's details and (re)loads its RetroAchievements side; old data stays up meanwhile. */
    fun openDetails(game: Game) {
        val st = detailsState(game.path)
        if (st.ra !is RaStatus.Ok) st.tab = DetailTab.Achievements
        loadRa(st)
        open(Screen.Details(game.path))
    }

    fun tabsFor(st: DetailsState): List<DetailTab> =
        if (st.ra is RaStatus.Ok) DetailTab.entries else listOf(DetailTab.Achievements, DetailTab.Info)

    fun selectTab(st: DetailsState, t: DetailTab) {
        st.tab = t
        when (t) {
            DetailTab.Info, DetailTab.Series, DetailTab.Similar -> if (st.extras == null || st.extras is Load.Err) loadExtras(st)
            DetailTab.Compare -> if (st.compare == null || st.compare is Load.Err) loadCompare(st)
            DetailTab.Leaderboards -> if (st.leaderboards == null || st.leaderboards is Load.Err) loadLeaderboards(st)
            DetailTab.Achievements -> Unit
        }
    }

    fun cycleFilter(st: DetailsState) { st.filter = AchFilter.entries[(st.filter.ordinal + 1) % AchFilter.entries.size] }
    fun toggleSort(st: DetailsState) { st.byDate = !st.byDate }

    /** The achievements the filter and sort let through. */
    fun shownAchievements(st: DetailsState): List<app.deckard.data.Achievement> {
        val g = (st.ra as? RaStatus.Ok)?.game ?: return emptyList()
        val list = when (st.filter) {
            AchFilter.All -> g.achievements
            AchFilter.Locked -> g.achievements.filter { !it.unlocked }
            AchFilter.Unlocked -> g.achievements.filter { it.unlocked }
            AchFilter.Missable -> g.achievements.filter { it.missable }
        }
        return if (st.byDate) list.sortedWith(compareByDescending<app.deckard.data.Achievement> { it.unlockedAt.orEmpty() }) else list
    }

    /** Looks the file up again from scratch (after "no match"). */
    fun rematch(st: DetailsState) {
        raMatcher.forget(st.path)
        st.ra = RaStatus.Loading
        loadRa(st)
    }

    fun retryRa(st: DetailsState) {
        if (st.ra !is RaStatus.Ok) st.ra = RaStatus.Loading
        loadRa(st)
    }

    /** The library file matched to an RA game, so series and similar games can open it. */
    fun localGameForRa(id: Int): Game? = raMatcher.pathFor(id)?.let(::gameAt)

    private fun loadRa(st: DetailsState) {
        val game = gameAt(st.path) ?: return
        val system = systemOf(game)
        val api = api
        when {
            api == null -> { st.ra = RaStatus.SignedOut; return }
            system == null || system.raConsole == 0 -> { st.ra = RaStatus.NoSupport; return }
        }
        if (st.loading) return
        st.loading = true
        viewModelScope.launch {
            try {
                val m = runCatching { raMatcher.match(api!!, game, system!!) }
                    .getOrElse { e -> if (st.ra !is RaStatus.Ok) st.ra = RaStatus.Err(RaApi.friendly(e)); return@launch }
                if (m == null) { st.ra = RaStatus.NoMatch; return@launch }
                st.match = m
                runCatching { api!!.game(m.gameId) }
                    .onSuccess { st.ra = RaStatus.Ok(it) }
                    .onFailure { e -> if (st.ra !is RaStatus.Ok) st.ra = RaStatus.Err(RaApi.friendly(e)) }
            } finally {
                st.loading = false
            }
        }
    }

    private fun raGameId(st: DetailsState): Int? = (st.ra as? RaStatus.Ok)?.game?.id

    private fun loadCompare(st: DetailsState) {
        val api = api ?: return
        val g = (st.ra as? RaStatus.Ok)?.game ?: return
        st.compare = Load.Loading
        viewModelScope.launch {
            st.compare = runCatching { api.compare(g.id, g.total) }.fold({ Load.Ok(it) }, { Load.Err(RaApi.friendly(it)) })
        }
    }

    private fun loadLeaderboards(st: DetailsState) {
        val api = api ?: return
        val id = raGameId(st) ?: return
        st.leaderboards = Load.Loading
        viewModelScope.launch {
            st.leaderboards = runCatching { api.leaderboards(id) }.fold({ Load.Ok(it) }, { Load.Err(RaApi.friendly(it)) })
        }
    }

    fun achievementInfo(st: DetailsState, id: Int) {
        val api = api ?: return
        if (st.achInfo[id] is Load.Ok || st.achInfo[id] == Load.Loading) return
        st.achInfo[id] = Load.Loading
        viewModelScope.launch {
            st.achInfo[id] = runCatching { api.achievementInfo(id) }.fold({ Load.Ok(it) }, { Load.Err(RaApi.friendly(it)) })
        }
    }

    // The website's game page, read by a hidden WebView (RaPageWorker): one page at a time.

    data class PageJob(val url: String, val nonce: String, val script: String)

    var pageJob by mutableStateOf<PageJob?>(null)
        private set
    private val pageCallbacks = mutableMapOf<String, (String?) -> Unit>()

    fun openCheck(st: DetailsState) {
        val id = raGameId(st) ?: return
        open(Screen.RaCheck(st.path, "${RaWeb.ORIGIN}/game/$id"))
    }

    private fun loadExtras(st: DetailsState) {
        val id = raGameId(st) ?: return
        st.extras = Load.Loading
        pageJob?.let { onPageData(it.nonce, null) }
        val nonce = System.nanoTime().toString()
        pageCallbacks[nonce] = { json ->
            st.needsCheck = json == null && pageChecked.remove(nonce)
            st.extras = runCatching { Load.Ok(RaApi.parseExtras(json!!)) }
                .getOrElse { Load.Err(tr("Couldn't read this game's page on retroachievements.org.")) }
        }
        pageJob = PageJob("${RaWeb.ORIGIN}/game/$id", nonce, RaWeb.gamePageScript(nonce))
        viewModelScope.launch {
            delay(20_000)
            if (pageCallbacks.containsKey(nonce)) onPageData(nonce, null)
        }
    }

    /** Page reads that landed on the site's browser check instead of the game page. */
    private val pageChecked = mutableSetOf<String>()

    /** The hidden reader hit the browser check: give it a moment to clear by itself, then stop. */
    fun onPageCheck(nonce: String) {
        if (!pageChecked.add(nonce)) return
        viewModelScope.launch {
            delay(8_000)
            if (pageCallbacks.containsKey(nonce)) onPageData(nonce, null)
        }
    }

    /**
     * The browser check was passed on the on-screen page (RaCheckScreen): its
     * cookie is shared with the hidden reader, so the page loads now.
     */
    fun onCheckPassed(path: String) {
        if (screen is Screen.RaCheck) back()
        val st = details[path] ?: return
        st.needsCheck = false
        st.extras = null
        selectTab(st, st.tab)
        if (st.tab == DetailTab.Achievements) loadExtras(st)
    }

    /** Result from the hidden WebView (null or "" on failure). */
    fun onPageData(nonce: String, json: String?) {
        if (pageJob?.nonce == nonce) pageJob = null
        pageCallbacks.remove(nonce)?.invoke(json?.takeIf { it.isNotBlank() })
    }

    // ---- controller buttons the activity routes here ----

    /** The shelf's focused game, when the shelf is home and its menu is closed. */
    private val shelfTarget: Game?
        get() = shelfGame.takeIf { screen == Screen.Home && homeLayout == HomeLayout.Shelf && !homeMenu && !onPins }

    /** Select: Search, from anywhere. */
    fun onSelect() {
        if (screen == Screen.Setup || screen == Screen.Search) return
        homeMenu = false
        open(Screen.Search)
    }

    /** The game Start acts on: the focused one in a list, on the shelf, in Search's results or on its details page. */
    private val startTarget: String?
        get() = when (val s = screen) {
            Screen.Search -> if (!searchOnKeys) focusedGame?.path else null
            is Screen.Games -> focusedGame?.path
            Screen.Home -> shelfTarget?.path
            is Screen.Details -> s.path
            else -> null
        }

    fun onX() {
        // The focused option back to its default, where it has one.
        DefaultAction.action?.let { it(); return }
        when (val s = screen) {
            is Screen.Games -> focusedGame?.let { toggleFavorite(it.path) }
            Screen.Home -> shelfTarget?.let { toggleFavorite(it.path) }
            is Screen.Details -> toggleFavorite(s.path)
            Screen.Controls, is Screen.CoreControls -> shortcutFocus?.let { clearShortcut(it) } ?: controlFocus?.let { removeKey(it) }
            Screen.ScreenOptions -> screenFocus?.let { cycleSystemScaling(it) }
            Screen.GameProfiles -> profileFocus?.let { if (it.startsWith(CORE_FOCUS)) forgetCoreProfile(it.removePrefix(CORE_FOCUS)) else forgetGameProfile(it) }
            Screen.Search -> if (searchOnKeys) searchDelete() else focusedGame?.let { toggleFavorite(it.path) }
            Screen.Update -> cancelUpdate()
            Screen.Clubs -> clubFocus?.takeIf { k -> clubsShown().any { it.key == k } }?.let { toggleFollow(it) }
            // Twice: the first press asks.
            Screen.Screenshots, Screen.ScreenshotView -> shotNow()?.let { shot ->
                if (screenshotArmed == shot.file.path) { screenshotArmed = null; deleteScreenshot(shot) } else screenshotArmed = shot.file.path
            }
            Screen.PlayTime -> if (plays.tab == PlayTab.Games) playTimeFocus?.let { p ->
                if (playTimeArmed == p) { playTimeArmed = null; removePlayTime(p) } else playTimeArmed = p
            }
            else -> Unit
        }
    }

    // ---- updates ----

    /** What the updater is doing; [newRelease] is the newer release found, if any. */
    var update by mutableStateOf<UpdateState>(UpdateState.Idle)
        private set
    var newRelease by mutableStateOf<Release?>(null)
        private set
    var updateAuto by mutableStateOf(prefs.updateAuto)
        private set
    var updateChecked by mutableLongStateOf(prefs.updateChecked)
        private set
    private var updateJob: Job? = null

    fun toggleUpdateAuto() { updateAuto = !updateAuto; prefs.updateAuto = updateAuto }

    /** Asks GitHub for the newest release. [quiet]: in the background, errors not shown. */
    fun checkUpdate(quiet: Boolean = false) {
        if (!app.deckard.BuildConfig.SELF_UPDATE) return
        if (updateJob?.isActive == true) return
        val app = getApplication<Application>()
        updateJob = viewModelScope.launch {
            if (!quiet) update = UpdateState.Checking
            val r = runCatching { Updates.latest() }
            r.onSuccess { rel ->
                prefs.updateChecked = System.currentTimeMillis(); updateChecked = prefs.updateChecked
                if (Updates.newer(rel.version, Updates.currentVersion(app))) {
                    newRelease = rel
                    update = Updates.downloaded(app, rel)?.let { UpdateState.Ready(it) } ?: UpdateState.Idle
                } else {
                    newRelease = null
                    update = UpdateState.Idle
                    withContext(Dispatchers.IO) { Updates.clean(app) }
                }
            }.onFailure { e ->
                if (!quiet) update = UpdateState.Failed(e.message ?: tr("Couldn't reach GitHub"))
            }
        }
    }

    /** A: download the new version, then open Android's installer. */
    fun installUpdate() {
        if (!app.deckard.BuildConfig.SELF_UPDATE) return
        val rel = newRelease ?: return
        if (updateJob?.isActive == true) return
        val app = getApplication<Application>()
        val have = (update as? UpdateState.Ready)?.file ?: (update as? UpdateState.NeedsPermission)?.file
        have?.takeIf { it.isFile }?.let { return openInstaller(it) }
        updateJob = viewModelScope.launch {
            update = UpdateState.Downloading(0f)
            runCatching { Updates.download(app, rel) { f -> viewModelScope.launch { if (update is UpdateState.Downloading) update = UpdateState.Downloading(f) } } }
                // Only while the update page is showing: never over a game or another screen.
                .onSuccess { if (screen == Screen.Update) openInstaller(it) else update = UpdateState.Ready(it) }
                .onFailure { update = UpdateState.Failed(it.message ?: tr("The download failed")) }
        }
    }

    /** B while downloading: stop. */
    fun cancelUpdate() {
        if (update !is UpdateState.Downloading) return
        updateJob?.cancel()
        update = UpdateState.Idle
    }

    private fun openInstaller(apk: java.io.File) {
        val app = getApplication<Application>()
        update = UpdateState.Ready(apk)
        if (!Updates.canInstall(app)) {
            update = UpdateState.NeedsPermission(apk)
            return
        }
        runCatching { app.startActivity(Updates.installIntent(app, apk)) }
            .onFailure { update = UpdateState.Failed(tr("Android's installer didn't open: {0}", it.message)) }
    }

    /** Opens Android's "Install unknown apps" page for Deckard. */
    fun openInstallPermission() {
        val app = getApplication<Application>()
        runCatching { app.startActivity(Updates.permissionIntent(app)) }
    }

    // ---- screenshots ----

    /** Newest first; null until they're read. */
    var screenshots by mutableStateOf<List<app.deckard.data.Screenshots.Shot>?>(null)
        private set
    /** The one with focus, or full screen. */
    var screenshotIndex by mutableStateOf(0)
    /** X was pressed once on this one: again deletes it. */
    var screenshotArmed by mutableStateOf<String?>(null)

    fun loadScreenshots() {
        viewModelScope.launch {
            val now = withContext(Dispatchers.IO) { app.deckard.data.Screenshots.all(getApplication()) }
            // Still on the same picture when newer ones came before it.
            val was = shotNow()?.file
            screenshots = now
            screenshotIndex = now.indexOfFirst { it.file == was }.takeIf { it >= 0 } ?: screenshotIndex.coerceIn(0, maxOf(0, now.lastIndex))
        }
    }

    private fun shotNow() = screenshots?.getOrNull(screenshotIndex)

    fun nextScreenshot(by: Int) {
        val n = screenshots?.size ?: return
        screenshotArmed = null
        screenshotIndex = (screenshotIndex + by).coerceIn(0, maxOf(0, n - 1))
    }

    private fun deleteScreenshot(shot: app.deckard.data.Screenshots.Shot) {
        viewModelScope.launch {
            if (!withContext(Dispatchers.IO) { app.deckard.data.Screenshots.delete(getApplication(), shot) }) return@launch
            val left = screenshots.orEmpty() - shot
            screenshotIndex = screenshotIndex.coerceIn(0, maxOf(0, left.lastIndex))
            screenshots = left
        }
    }

    // ---- pins on the shelf ----

    /** Pinned keys in order (some may point at a collection that's gone; [pins] skips those). */
    var pinKeys by mutableStateOf(prefs.pins?.split(',')?.filter { it.isNotEmpty() } ?: defaultPins)
        private set

    private fun savePins() { prefs.pins = pinKeys.joinToString(",") }

    /** Everything that can be pinned: shortcuts first, then All games, collections and systems. */
    val pinnable: List<Pin> get() = pinnableState.value
    private val pinnableState = derivedStateOf {
        run {
            val shortcuts = shortcutPins.map { key ->
                when (key) {
                    PIN_ACHIEVEMENTS -> Pin(key, tr("Achievements"), raUser ?: tr("Sign in to RetroAchievements"), null, null)
                    PIN_PROFILE -> Pin(key, tr("Profile"), profile.shownName, null, null)
                    PIN_PLAYTIME -> Pin(key, tr("Play time"), if (totalPlaySeconds > 0) playtime(totalPlaySeconds) + tr(" in all") else tr("Time per game"), null, null)
                    PIN_SCREENSHOTS -> Pin(key, tr("Screenshots"), tr("The ones you took in games"), null, null)
                    PIN_CLUBS -> Pin(key, tr("Clubs"), tr("Games played together now"), null, null)
                    PIN_SEARCH -> Pin(key, tr("Search"), tr("Every game, every system"), null, null)
                    PIN_LIBRARY -> Pin(key, tr("Library"), tr("Collections and systems"), null, null)
                    PIN_APPS -> Pin(key, tr("Apps"), tr("Every app on the device"), null, null)
                    else -> Pin(key, tr("Settings"), newRelease?.let { tr("Deckard {0} is out", it.version) } ?: tr("Deckard's options"), null, null)
                }
            }
            shortcuts + libraryItems.map { Pin(it.key, it.name, it.detail.substringAfterLast(" · "), it.color, it) }
        }
    }

    /** The Pinned row, in order. */
    val pins: List<Pin> get() = pinsState.value
    private val pinsState = derivedStateOf {
        val all = pinnable.associateBy { it.key }
        pinKeys.mapNotNull { all[it] }
    }

    fun togglePin(key: String) {
        pinKeys = if (key in pinKeys) pinKeys - key else pinKeys + key
        savePins()
    }

    fun movePin(key: String, by: Int) {
        val i = pinKeys.indexOf(key)
        val j = (i + by).coerceIn(0, pinKeys.lastIndex)
        if (i < 0 || i == j) return
        pinKeys = pinKeys.toMutableList().apply { removeAt(i); add(j, key) }
        savePins()
    }

    fun resetPins() { pinKeys = defaultPins; pinMoving = null; prefs.pins = null }

    /** A on a pin. */
    fun openPin(pin: Pin) {
        when (pin.key) {
            PIN_ACHIEVEMENTS -> openAchievements()
            PIN_PLAYTIME -> open(Screen.PlayTime)
            PIN_PROFILE -> open(Screen.Profile)
            PIN_CLUBS -> open(Screen.Clubs)
            PIN_SCREENSHOTS -> open(Screen.Screenshots)
            PIN_SEARCH -> open(Screen.Search)
            PIN_LIBRARY -> open(Screen.Library)
            PIN_SETTINGS -> open(Screen.Settings)
            PIN_APPS -> open(Screen.Apps)
            else -> open(Screen.Games(pin.key))
        }
    }

    /** Focus is on the shelf's Pinned row: game buttons (X, Y, Start) don't apply to the last game. */
    var onPins by mutableStateOf(false)
    /** Settings → Pinned: the focused row and the pin picked up to move. */
    var pinFocus: String? = null
    var pinMoving by mutableStateOf<String?>(null)

    // ---- side menu ----

    /** The shelf menu's items in the chosen order; items added in later versions go at the end. */
    var menuOrder by mutableStateOf(
        prefs.menuOrder?.split(',')?.mapNotNull { id -> MenuItem.entries.firstOrNull { it.name == id } }
            ?.let { saved ->
                // An item new in this version goes where it is by default: before the next one that's there.
                MenuItem.entries.filter { it !in saved }.fold(saved) { order, item ->
                    val after = MenuItem.entries.drop(item.ordinal + 1).firstOrNull { it in order }
                    val at = after?.let { order.indexOf(it) } ?: order.size
                    order.take(at) + item + order.drop(at)
                }
            }
            ?: MenuItem.entries.toList(),
    )
        private set
    var menuHidden by mutableStateOf(prefs.menuHidden.mapNotNull { id -> MenuItem.entries.firstOrNull { it.name == id } }.toSet())
        private set
    /** Settings → Side menu: the focused row, and the one picked up to move. */
    var menuFocus: MenuItem? = null
    var menuMoving by mutableStateOf<MenuItem?>(null)

    /** Settings can't be hidden: it's the way back to this page. */
    fun toggleMenuItem(item: MenuItem) {
        if (item == MenuItem.Settings) return
        menuHidden = if (item in menuHidden) menuHidden - item else menuHidden + item
        prefs.menuHidden = menuHidden.map { it.name }.toSet()
    }

    fun moveMenuItem(item: MenuItem, by: Int): Boolean {
        val i = menuOrder.indexOf(item)
        val j = (i + by).coerceIn(0, menuOrder.lastIndex)
        if (i < 0 || i == j) return false
        menuOrder = menuOrder.toMutableList().apply { removeAt(i); add(j, item) }
        prefs.menuOrder = menuOrder.joinToString(",") { it.name }
        return true
    }

    // ---- quick settings' rows (home's and games') ----

    /** Settings → Quick settings: the focused row, and the one picked up to move. */
    var panelFocus: app.deckard.data.PanelEntry? = null
    var panelMoving by mutableStateOf<app.deckard.data.PanelEntry?>(null)

    fun togglePanelRow(row: app.deckard.data.PanelEntry) = updatePlayer { it.togglePanelRow(row) }

    fun movePanelRow(row: app.deckard.data.PanelEntry, by: Int): Boolean {
        val moved = player.movePanelRow(row, by) ?: return false
        updatePlayer { moved }
        return true
    }

    fun resetPanelRows() {
        panelMoving = null
        updatePlayer { it.copy(panelRowOrder = emptyList(), panelRowsHidden = emptySet(), gameRowsHidden = emptySet()) }
    }

    fun resetMenu() {
        menuOrder = MenuItem.entries.toList(); menuHidden = emptySet(); menuMoving = null
        prefs.menuOrder = null; prefs.menuHidden = emptySet()
    }

    /** Play time as a grid of covers (else a list); Y switches. */
    var playTimeGrid by mutableStateOf(prefs.playTimeGrid)
        private set
    fun togglePlayTimeView() { playTimeGrid = !playTimeGrid; prefs.playTimeGrid = playTimeGrid }

    // Search: what's typed, and where focus was (on the keyboard or a result), kept while Deckard runs.
    var searchQuery by mutableStateOf("")
        private set
    var searchOnKeys by mutableStateOf(true)
    /** On-screen keys for the D-pad on Search (Android's keyboard is always there). */
    var searchKeys by mutableStateOf(prefs.searchKeys)
        private set
    fun toggleSearchKeys() { searchKeys = !searchKeys; prefs.searchKeys = searchKeys }
    var searchKeyIndex = 0
    var searchResultIndex = 0

    fun searchType(s: String) {
        if (s == " " && (searchQuery.isEmpty() || searchQuery.endsWith(" "))) return
        if (searchQuery.length < 40) { searchQuery += s; searchResultIndex = 0 }
    }
    /** From the system keyboard: the whole text at once. */
    fun searchSet(s: String) { val t = s.trimStart().take(40); if (t != searchQuery) { searchQuery = t; searchResultIndex = 0 } }
    fun searchDelete() { searchQuery = searchQuery.dropLast(1); searchResultIndex = 0 }
    fun searchClear() { searchQuery = ""; searchResultIndex = 0 }

    /** Every game with its name (and its system's names) made plain for matching; built once per library. */
    @Volatile private var searchIndex: Pair<List<SystemGames>, List<Pair<Game, String>>>? = null

    private fun searchIndexFor(lib: List<SystemGames>): List<Pair<Game, String>> =
        searchIndex?.takeIf { it.first === lib }?.second ?: lib.flatMap { sg ->
            val sys = searchNormal("${sg.system.name} ${sg.system.short} ${sg.system.id}")
            sg.games.map { g -> g to "${searchNormal(g.title)}\u0000$sys" }
        }.also { searchIndex = lib to it }

    /** Builds the search index in the background after the library loads, so the first search doesn't stall. */
    private fun warmSearch() {
        val lib = systems
        viewModelScope.launch(Dispatchers.Default) { searchIndexFor(lib) }
    }

    /**
     * Games matching every word of [query], in the name or the system ("gba",
     * "game boy"). Names that start with the query come first, then a word in
     * the name that does, then the rest; alphabetical within each.
     */
    fun search(query: String): List<Game> {
        val words = searchNormal(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val index = searchIndexFor(systems)
        val whole = words.joinToString(" ")
        return index.asSequence()
            .filter { (_, text) -> words.all { it in text } }
            .map { (g, text) ->
                val name = text.substringBefore('\u0000')
                val rank = when {
                    name.startsWith(whole) -> 0
                    name.split(' ').any { it.startsWith(words[0]) } -> 1
                    words.any { it in name } -> 2
                    else -> 3
                }
                Triple(g, rank, name)
            }
            .sortedWith(compareBy({ it.second }, { it.third }))
            .take(SEARCH_LIMIT)
            .map { it.first }
            .toList()
    }

    /** Y: a game's details from a list; on the achievements tab, the next filter. */
    fun onY() {
        when (val s = screen) {
            Screen.Search -> if (searchOnKeys) searchType(" ") else focusedGame?.let { openDetails(it) }
            Screen.Library -> open(Screen.Search)
            Screen.PlayTime -> when (plays.tab) { PlayTab.Games -> togglePlayTimeView(); PlayTab.Stats -> plays.nextPeriod(); PlayTab.Sessions -> Unit }
            Screen.ProfileEdit -> profile.pickUp()
            Screen.Screenshots, Screen.ScreenshotView -> shotNow()?.let { shot -> runCatching { app.deckard.data.Screenshots.share(getApplication(), shot) } }
            Screen.Clubs -> clubsShown().firstOrNull { it.key == clubFocus }?.let { openClubPage(it) }
            Screen.Apps -> appsFocus?.let { openAppInfo(getApplication(), it) }
            Screen.ScreenOptions -> screenFocus?.let { cycleSystemBezel(it) }
            Screen.Controls, is Screen.CoreControls -> shortcutFocus?.let { s -> updateControls { it.defaultShortcut(s) } }
                ?: controlFocus?.let { a -> updateControls { it.assignDefault(a, (screen as? Screen.CoreControls)?.core) } }
            Screen.MenuOptions -> menuFocus?.let { menuMoving = if (menuMoving == it) null else it }
            Screen.PanelOptions -> panelFocus?.let { panelMoving = if (panelMoving == it) null else it }
            Screen.PinOptions -> pinFocus?.takeIf { it in pinKeys }?.let { pinMoving = if (pinMoving == it) null else it }
            is Screen.Games -> focusedGame?.let { openDetails(it) }
            Screen.Home -> shelfTarget?.let { openDetails(it) }
            is Screen.Details -> details[s.path]?.let { st ->
                if (st.tab == DetailTab.Achievements && st.ra is RaStatus.Ok) cycleFilter(st)
            }
            else -> Unit
        }
    }

    /** L1 / R1: the previous or next tab on a details page, or the other one in Clubs. */
    fun onShoulder(dir: Int) {
        if (screen == Screen.Clubs) { pickClubTab(ClubTab.entries[(clubTab.ordinal + dir).mod(ClubTab.entries.size)]); return }
        if (screen == Screen.ScreenshotView) { nextScreenshot(dir); return }
        if (screen == Screen.PlayTime) { plays.pick(PlayTab.entries[(plays.tab.ordinal + dir).mod(PlayTab.entries.size)]); return }
        val s = screen as? Screen.Details ?: return
        val st = details[s.path] ?: return
        val tabs = tabsFor(st)
        val i = tabs.indexOf(st.tab).coerceAtLeast(0)
        selectTab(st, tabs[(i + dir + tabs.size) % tabs.size])
    }

    fun gameByPath(path: String): Game? = gameAt(path)

    fun systemOf(game: Game): GameSystem? = systems.firstOrNull { it.system.id == game.systemId }?.system

    /** Start: the focused game's options; with no game focused, Settings. */
    fun onStart() {
        // Settings → Shaders and scaling: the focused system back to the defaults.
        if (screen == Screen.ScreenOptions) { screenFocus?.let { resetSystemScreen(it) }; return }
        // Controls: one more button for the focused row.
        if (screen == Screen.Controls || screen is Screen.CoreControls) { controlFocus?.let { startCapture(it, more = true) }; return }
        // Clubs: the lists again, from the web.
        if (screen == Screen.Clubs) { loadClubs(force = true); return }
        // On the shelf's Pinned row: what's pinned.
        if (screen == Screen.Home && homeLayout == HomeLayout.Shelf && !homeMenu && onPins) { open(Screen.PinOptions); return }
        startTarget?.let { open(Screen.GameMenu(it)); return }
        // Play time: Start twice removes all of it.
        if (screen == Screen.Profile) { open(Screen.ProfileEdit); return }
        if (screen == Screen.PlayTime && plays.tab == PlayTab.Games && totalPlaySeconds > 0) {
            if (playTimeArmed == ALL) { playTimeArmed = null; removeAllPlayTime() } else playTimeArmed = ALL
            return
        }
        if (screen == Screen.Setup || screen == Screen.Settings) return
        homeMenu = false
        open(Screen.Settings)
    }

    /** Two buttons under the screen (Retroid Pocket 6): Home opens the left side menu, the menu button (Back) the right one. */
    val twoMenuButtons: Boolean get() = app.deckard.data.MenuButtons.two(player)

    /** Both side menus are open because one press opened them: they close together. */
    var bothOpen by mutableStateOf(false)

    /** One press: the side menu and the quick settings side by side, or both closed. */
    private fun toggleBoth() {
        if (homeMenu || homePanel) { homeMenu = false; homePanel = false; bothOpen = false; return }
        menuPending = 0
        homeMenu = true
        homePanel = true
        bothOpen = true
    }

    /** With two menu buttons and "Together": the button that opens both. */
    private val bothOnHome get() = player.homeTogether && player.togetherOnHome
    private val bothOnBack get() = player.homeTogether && !player.togetherOnHome

    /** Home, with two menu buttons: the left side menu (the quick settings close), or both if it's the one for both. */
    fun onHomeButton(both: Boolean = bothOnHome) {
        if (screen == Screen.Setup) return
        if (homeMenu && menuOverGame) { dismissMenu(); return }
        menuOverGame = false
        refreshRunning()
        if (both) { toggleBoth(); return }
        bothOpen = false
        menuPending = 0
        homePanel = false
        homeMenu = !homeMenu
    }

    /** A button for the quick settings alone (the Steam Controller's three dots): the right side menu, the game's own over a game. */
    fun onQuickButton() {
        if (screen == Screen.Setup) return
        if (homeMenu && menuOverGame) { toRunningGame(panel = true); return }
        menuOverGame = false
        refreshRunning()
        bothOpen = false
        menuPending = 0
        val open = !homePanel
        homeMenu = false
        homePanel = open
    }

    /** The round menu button under a Retroid Classic's screen: the side menu, on any of Deckard's screens. */
    fun onMenuButton() {
        if (screen == Screen.Setup) return
        // Over a game, the right button is the game's: its quick settings. The only button closes the menu it opened.
        if (homeMenu && menuOverGame) { toRunningGame(panel = twoMenuButtons); return }
        menuOverGame = false
        refreshRunning()
        if (twoMenuButtons && bothOnBack) { toggleBoth(); return }
        bothOpen = false
        if (twoMenuButtons) {
            // The right button of two: the right side menu, the quick settings.
            menuPending = 0
            if (homePanel) { homePanel = false; return }
            homeMenu = false
            homePanel = true
            return
        }
        if (player.homeTogether) { toggleBoth(); return }   // the menu and the quick settings side by side
        menuPending = 0
        homeMenu = !homeMenu
    }
}

/** The updater's progress. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Downloading(val fraction: Float) : UpdateState
    /** Downloaded; Android's installer was opened (or can be again). */
    data class Ready(val file: java.io.File) : UpdateState
    /** Downloaded, but Deckard isn't allowed to open the installer yet. */
    data class NeedsPermission(val file: java.io.File) : UpdateState
    data class Failed(val message: String) : UpdateState
}
