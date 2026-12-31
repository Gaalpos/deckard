package app.deckard.data

import android.content.Context
import app.deckard.tr

/** Where game artwork comes from. Set in setup, changeable per system later. */
enum class MediaSource(val label: String) {
    EsDe("ES-DE media"),
    Scrape(tr("Download artwork")),
    None(tr("No artwork")),
}

/** The home screen's look. */
enum class HomeLayout(val label: String) {
    Carousel(tr("Carousel")),
    Grid(tr("Grid")),
    /** One collection's games in a row (Recently played unless chosen), the library a menu away. */
    Shelf(tr("Shelf")),
}

/** Where the shelf shows its Pinned row. */
enum class PinnedPlace(val label: String, val about: String) {
    Top(tr("Top"), tr("Above your games")),
    Middle(tr("Middle"), tr("Between your games and the second row")),
    Bottom(tr("Bottom"), tr("Under your games")),
}

/** RetroAchievements in the built-in player. */
enum class RaMode(val label: String) {
    Off(tr("Off")),
    Casual("Casual"),
    Hardcore("Hardcore"),
}

/** Settings kept on the device (app-private, no backup). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("deckard", Context.MODE_PRIVATE)

    var setupDone: Boolean
        get() = sp.getBoolean("setupDone", false)
        set(v) = sp.edit().putBoolean("setupDone", v).apply()

    var romRoot: String?
        get() = sp.getString("romRoot", null)
        set(v) = sp.edit().putString("romRoot", v).apply()

    var mediaSource: MediaSource
        get() = sp.getString("mediaSource", null)?.let { runCatching { MediaSource.valueOf(it) }.getOrNull() } ?: MediaSource.EsDe
        set(v) = sp.edit().putString("mediaSource", v.name).apply()

    /** ES-DE's downloaded_media folder, when it was found. */
    var esdeMedia: String?
        get() = sp.getString("esdeMedia", null)
        set(v) = sp.edit().putString("esdeMedia", v).apply()

    var homeLayout: HomeLayout
        get() = sp.getString("homeLayout", null)?.let { runCatching { HomeLayout.valueOf(it) }.getOrNull() } ?: HomeLayout.Shelf
        set(v) = sp.edit().putString("homeLayout", v.name).apply()

    var pinnedPlace: PinnedPlace
        get() = PinnedPlace.entries.firstOrNull { it.name == sp.getString("pinnedPlace", null) } ?: PinnedPlace.Bottom
        set(v) = sp.edit().putString("pinnedPlace", v.name).apply()

    /** The shelf's second row: Favorites, or Recently played when Favorites is the first. */
    var homeSecondRow: Boolean
        get() = sp.getBoolean("homeSecondRow", true)
        set(v) = sp.edit().putBoolean("homeSecondRow", v).apply()

    /** The collection the app starts on: the shelf's games, or the tile focused first (Favorites, Recent, "c:<id>", "all"). */
    var homeCollection: String?
        get() = sp.getString("homeCollection", null)
        set(v) = sp.edit().putString("homeCollection", v).apply()

    var soundPack: String?
        get() = sp.getString("soundPack", null)
        set(v) = sp.edit().putString("soundPack", v).apply()

    /** Interface sounds' volume, percent of the media volume. */
    var soundVolume: Int
        get() = sp.getInt("soundVolume", 50)
        set(v) = sp.edit().putInt("soundVolume", v).apply()

    var launcherCrt: String?
        get() = sp.getString("launcherCrt", null)
        set(v) = sp.edit().putString("launcherCrt", v).apply()

    /** The liquid glass look, and how see-through it is, 0 to 100. */
    var glass: Boolean
        get() = sp.getBoolean("glass", false)
        set(v) = sp.edit().putBoolean("glass", v).apply()
    var glassAmount: Int
        get() = sp.getInt("glassAmount", app.deckard.ui.Glass.DEFAULT)
        set(v) = sp.edit().putInt("glassAmount", v).apply()

    var accent: String?
        get() = sp.getString("accent", null)
        set(v) = sp.edit().putString("accent", v).apply()

    // RetroAchievements: username and Web API key (for the game details page).
    val raUser: String? get() = sp.getString("raUser", null)
    val raKey: String? get() = sp.getString("raKey", null)
    fun saveRa(user: String, key: String) = sp.edit().putString("raUser", user).putString("raKey", key).apply()
    fun clearRa() = sp.edit().remove("raUser").remove("raKey").apply()

    // RetroAchievements in the built-in player: the token from a password sign-in (never the password).
    val raPlayUser: String? get() = sp.getString("raPlayUser", null)
    val raToken: String? get() = sp.getString("raToken", null)
    fun savePlayToken(user: String, token: String) = sp.edit().putString("raPlayUser", user).putString("raToken", token).remove("raPlayLeft").apply()
    fun clearPlayToken() = sp.edit().remove("raPlayUser").remove("raToken").putBoolean("raPlayLeft", true).apply()
    /** Signed out by hand: the player doesn't bring it up. */
    val raPlayLeft: Boolean get() = sp.getBoolean("raPlayLeft", false)

    /** When Favorites and Want to Play were last made ready for offline play, and which games that was. */
    var raOfflineAt: Long
        get() = sp.getLong("raOfflineAt", 0)
        set(v) = sp.edit().putLong("raOfflineAt", v).apply()
    var raOfflinePaths: Set<String>
        get() = sp.getStringSet("raOfflinePaths", null).orEmpty()
        set(v) = sp.edit().putStringSet("raOfflinePaths", v).apply()

    var raMode: RaMode
        get() = sp.getString("raMode", null)?.let { runCatching { RaMode.valueOf(it) }.getOrNull() } ?: RaMode.Casual
        set(v) = sp.edit().putString("raMode", v.name).apply()

    // Syncthing
    var syncAroundPlay: Boolean
        get() = sp.getBoolean("syncAroundPlay", true)
        set(v) = sp.edit().putBoolean("syncAroundPlay", v).apply()
    var syncKey: String?
        get() = sp.getString("syncKey", null)
        set(v) = sp.edit().putString("syncKey", v).apply()

    /** The chosen launch option for a system (an id from Emulators), or null for the default. */
    fun emulator(systemId: String): String? = sp.getString("emu.$systemId", null)
    fun setEmulator(systemId: String, optionId: String?) = sp.edit().putString("emu.$systemId", optionId).apply()

    /** Play history: path → last played time and play count, saved as JSON. */
    var playedJson: String?
        get() = sp.getString("played", null)
        set(v) = sp.edit().putString("played", v).apply()

    /** This install's id, for telling its backups (and play time) from other devices'. */
    val deviceId: String
        get() = sp.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString("deviceId", it).apply() }

    /** The folder backups go to; null until one is chosen. */
    var backupDir: String?
        get() = sp.getString("backupDir", null)
        set(v) = sp.edit().putString("backupDir", v).apply()

    /** A backup after every game (and on leaving Deckard after a settings change). */
    var backupAuto: Boolean
        get() = sp.getBoolean("backupAuto", true)
        set(v) = sp.edit().putBoolean("backupAuto", v).apply()

    var backupLast: Long
        get() = sp.getLong("backupLast", 0L)
        set(v) = sp.edit().putLong("backupLast", v).apply()

    /** The last backup's contents, hashed: an automatic backup is only made when they've changed. */
    var backupHash: String?
        get() = sp.getString("backupHash", null)
        set(v) = sp.edit().putString("backupHash", v).apply()

    /** Counts play time from other devices' backups in the backup folder. */
    /** Search shows on-screen keys for the D-pad, next to Android's keyboard. */
    var searchKeys: Boolean
        get() = sp.getBoolean("searchKeys", false)
        set(v) = sp.edit().putBoolean("searchKeys", v).apply()

    /** Looks for new and removed games in the background at every start. */
    var autoScan: Boolean
        get() = sp.getBoolean("autoScan", true)
        set(v) = sp.edit().putBoolean("autoScan", v).apply()

    /** Play time as a grid of covers instead of a list. */
    /** Deckard's screens without Android's status bar (a swipe from the top shows it). */
    var fullscreen: Boolean
        get() = sp.getBoolean("fullscreen", true)
        set(v) = sp.edit().putBoolean("fullscreen", v).apply()

    /** The language games start in ([GameLanguage]; null: Deckard's) and the region of those that don't say theirs ([GameRegion]). */
    var gameLanguage: String?
        get() = sp.getString("gameLanguage", null)
        set(v) = sp.edit().putString("gameLanguage", v).apply()
    var gameRegion: String?
        get() = sp.getString("gameRegion", null)
        set(v) = sp.edit().putString("gameRegion", v).apply()

    var playTimeGrid: Boolean
        get() = sp.getBoolean("playTimeGrid", false)
        set(v) = sp.edit().putBoolean("playTimeGrid", v).apply()

    var backupSyncPlay: Boolean
        get() = sp.getBoolean("backupSyncPlay", true)
        set(v) = sp.edit().putBoolean("backupSyncPlay", v).apply()

    /** The game started last and when, until Deckard is back and counts the time (kept in case Deckard was closed meanwhile). */
    var sessionPath: String?
        get() = sp.getString("sessionPath", null)
        set(v) = sp.edit().putString("sessionPath", v).apply()
    /** Setting it also notes the device's own clocks, to leave out the time it sleeps. */
    var sessionStart: Long
        get() = sp.getLong("sessionStart", 0L)
        set(v) = sp.edit().putLong("sessionStart", v)
            .putLong("sessionAwake", android.os.SystemClock.uptimeMillis())
            .putLong("sessionClock", android.os.SystemClock.elapsedRealtime()).apply()

    /** Milliseconds since [sessionStart] with the device awake; all of them when it was restarted meanwhile. */
    fun sessionAwake(now: Long): Long {
        val wall = now - sessionStart
        val clock = android.os.SystemClock.elapsedRealtime() - sp.getLong("sessionClock", 0L)
        val sameRun = sp.contains("sessionClock") && kotlin.math.abs(clock - wall) < 2 * 60_000L
        return if (sameRun) minOf(wall, android.os.SystemClock.uptimeMillis() - sp.getLong("sessionAwake", 0L)) else wall
    }

    /** Looks for a new Deckard on GitHub about once a day. */
    var updateAuto: Boolean
        get() = sp.getBoolean("updateAuto", true)
        set(v) = sp.edit().putBoolean("updateAuto", v).apply()

    /** When Deckard last asked GitHub for a new version (ms). */
    var updateChecked: Long
        get() = sp.getLong("updateChecked", 0L)
        set(v) = sp.edit().putLong("updateChecked", v).apply()

    /** The shelf menu's items in order (ids, comma-separated); null: the default order. */
    var menuOrder: String?
        get() = sp.getString("menuOrder", null)
        set(v) = sp.edit().putString("menuOrder", v).apply()

    /** The shelf menu's hidden items (ids). */
    var menuHidden: Set<String>
        get() = sp.getStringSet("menuHidden", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("menuHidden", v).apply()

    /** The clubs followed ([Clubs.Pick.key]), one to a line: text, so it goes in backups. */
    var clubsFollowed: Set<String>
        get() = sp.getString("clubsFollowed", null).orEmpty().lines().filter { it.isNotEmpty() }.toSet()
        set(v) = sp.edit().putString("clubsFollowed", v.joinToString("\n")).apply()

    /** What's pinned on the shelf, in order (comma-separated keys); null: the default pins. */
    var pins: String?
        get() = sp.getString("pins", null)
        set(v) = sp.edit().putString("pins", v).apply()

    /** Signed in on retroachievements.org's website (its cookies), for editing Want to Play. */
    var raWebSignedIn: Boolean
        get() = sp.getBoolean("raWebSignedIn", false)
        set(v) = sp.edit().putBoolean("raWebSignedIn", v).apply()
}
