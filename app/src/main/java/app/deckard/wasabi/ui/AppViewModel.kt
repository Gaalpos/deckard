package app.deckard.wasabi.ui

import app.deckard.tr
import app.deckard.wasabi.OfflineGames
import kotlinx.coroutines.sync.withPermit
import android.app.Application
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.deckard.wasabi.data.Catalog
import app.deckard.wasabi.data.CompareEntry
import app.deckard.wasabi.data.Achievement
import app.deckard.wasabi.data.AchievementInfo
import app.deckard.wasabi.data.Awards
import app.deckard.wasabi.data.Console
import app.deckard.wasabi.data.FeedItem
import app.deckard.wasabi.data.LeaderboardRow
import app.deckard.wasabi.data.WeeklyAchievement
import app.deckard.wasabi.data.ConsoleGame
import app.deckard.wasabi.data.FollowedUser
import app.deckard.wasabi.data.GameExtras
import app.deckard.wasabi.data.GameDetail
import app.deckard.wasabi.data.LibraryGame
import app.deckard.wasabi.data.Prefs
import app.deckard.wasabi.data.Profile
import app.deckard.wasabi.data.RaApi
import app.deckard.wasabi.data.RaWeb
import app.deckard.wasabi.data.RecentGame
import app.deckard.wasabi.data.RelatedGame
import app.deckard.wasabi.data.compare
import app.deckard.wasabi.data.Suggestions
import app.deckard.wasabi.data.Unlock
import app.deckard.wasabi.data.UserView
import app.deckard.wasabi.data.WantGame
import app.deckard.wasabi.data.suggestions
import app.deckard.wasabi.data.userView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

sealed interface Screen {
    data object Login : Screen
    data object Home : Screen
    /** A game's achievements, with the progress of [user] (null = you). */
    data class Game(val id: Int, val title: String, val user: String? = null, val key: Long = System.nanoTime()) : Screen
    /** Someone you follow. */
    data class User(val name: String) : Screen
    /** All games with achievements on one console. */
    data class ConsoleGames(val id: Int, val name: String) : Screen
    /** One-time sign-in on retroachievements.org, for Want to Play. */
    data object WebSignIn : Screen
    /** A website game list: most played, hacks. */
    data class GameList(val kind: GameListKind) : Screen
    /** Your awards wall. */
    data object Awards : Screen
    /** Your unlock stats for the last 90 days. */
    data object Stats : Screen
    /** One achievement: recent unlockers and comments. */
    data class AchievementDetail(val achievement: Achievement, val gameTitle: String, val players: Int) : Screen
    /** Community feeds: sets in development, recent masteries. */
    data class Community(val kind: CommunityKind) : Screen
    /** A game's images full screen, as (url, label), starting at [index]. */
    data class Images(val images: List<Pair<String, String>>, val index: Int) : Screen
}

/** One add/remove request for the hidden website session. */
data class WebJob(val gameId: Int, val add: Boolean, val nonce: String = System.nanoTime().toString())

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val data: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

/** Kept with the chosen tabs, to tell that they were chosen with the Offline one there. */
private const val TABS_WITH_OFFLINE = "+offline"

enum class HomeTab(val label: String) {
    Playing(tr("Playing")),
    ForYou(tr("For You")),
    WantToPlay(tr("Want to Play")),
    Library(tr("Library")),
    Unlocks(tr("Unlocks")),
    /** Games whose achievements are kept on the device: see [OfflineGames]. */
    Offline(tr("Offline")),
    Following(tr("Following")),
    Browse(tr("Browse")),
    Profile(tr("Profile")),
    /** Always shown, last in the strip; Menu (Start) jumps here. */
    Settings(tr("Settings")),
}
enum class LibrarySort(val label: String) { Recent(tr("Recent")), Progress(tr("Progress")), Name("A–Z") }
/** Tabs on a game's screen. */
enum class GameTab(val label: String) {
    Achievements(tr("Achievements")),
    Info(tr("Info")),
    Series(tr("Series")),
    Similar(tr("Similar")),
    Compare(tr("Compare")),
    Leaderboards(tr("Leaderboards")),
}

/** Everything one game screen shows; each open game screen has its own. */
class GameState {
    var detail by mutableStateOf<Load<GameDetail>>(Load.Loading)
    var tab by mutableStateOf(GameTab.Achievements)
    var filter by mutableStateOf(AchFilter.All)
    var extras by mutableStateOf<Load<GameExtras>?>(null)
    var series by mutableStateOf<Load<List<RelatedGame>>?>(null)
    var compare by mutableStateOf<Load<List<CompareEntry>>?>(null)
    var leaderboards by mutableStateOf<Load<List<LeaderboardRow>>?>(null)
    val listStates = GameTab.entries.associateWith { LazyGridState() }
}

/** A website page to read in the hidden browser. */
data class PageJob(val url: String, val nonce: String, val script: String)

/** Website game lists reachable from Browse. */
enum class GameListKind(val title: String, val subtitle: String, val query: String, val pages: Int) {
    MostPlayed(
        tr("Most played games"), tr("The 200 games with the most players"),
        "sort=-playersTotal&page%5Bsize%5D=100", 2,
    ),
    Hacks(
        "Hacks", tr("ROM hacks with achievements, most played first"),
        "sort=-playersTotal&page%5Bsize%5D=100&filter%5Bgame-type%5D=hack", 5,
    ),
}

/** Community lists reachable from Browse. */
enum class CommunityKind(val title: String, val subtitle: String) {
    ComingSoon(tr("Coming soon"), tr("New achievement sets being made right now")),
    RecentMasteries(tr("Recent masteries"), tr("Who just mastered or beat what, across RetroAchievements")),
}

/** Following tab: who you follow, or who follows you. */
enum class FollowMode(val label: String) { Following(tr("Following")), Followers(tr("Followers")) }

/** Awards wall filter. */
enum class AwardFilter(val label: String) { All(tr("All")), Mastered(tr("Mastered")), Beaten(tr("Beaten")), Events(tr("Events & site")) }

/** Sort orders for a system's game list. */
enum class ConsoleSort(val label: String) {
    Name("A–Z"),
    Players(tr("Most players")),
    Achievements(tr("Most achievements")),
    Points(tr("Most points")),
    Updated(tr("Recently updated")),
}

/** Sort orders for the Most played / Hacks lists. */
enum class ListSort(val label: String) {
    Players(tr("Most players")),
    Name("A–Z"),
    Achievements(tr("Most achievements")),
    Points(tr("Most points")),
    System(tr("System")),
}

/** Which sign-out is waiting for confirmation. */
enum class SignOutKind { App, Website }

enum class AchFilter(val label: String) { All(tr("All")), Locked(tr("Locked")), Unlocked(tr("Unlocked")), Missable(tr("Missable")) }

/** Achievement order on a game: the set's own order, or newest unlock first. */
enum class AchSort(val label: String) { Default(tr("Default")), Unlocked(tr("Date unlocked")) }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)
    private val catalogStore = Catalog(app)
    private var api: RaApi? = null
    private val jobs = mutableMapOf<String, Job>()

    val stack = mutableStateListOf<Screen>()
    val screen: Screen get() = stack.lastOrNull() ?: Screen.Login

    // Login
    var loginBusy by mutableStateOf(false); private set
    var loginError by mutableStateOf<String?>(null); private set
    val savedUser: String get() = prefs.user.orEmpty()

    // Home
    var profile by mutableStateOf<Load<Profile>>(Load.Loading); private set
    var tab by mutableStateOf(HomeTab.Playing); private set
    var recent by mutableStateOf<Load<List<RecentGame>>?>(null); private set
    var library by mutableStateOf<Load<List<LibraryGame>>?>(null); private set
    var unlocks by mutableStateOf<Load<List<Unlock>>?>(null); private set
    var wantToPlay by mutableStateOf<Load<List<WantGame>>?>(null); private set
    var suggested by mutableStateOf<Load<Suggestions>?>(null); private set
    var following by mutableStateOf<Load<List<FollowedUser>>?>(null); private set
    var consoles by mutableStateOf<Load<List<Console>>?>(null); private set
    var librarySort by mutableStateOf(LibrarySort.Recent); private set

    // Search: every game across all consoles, filtered by [searchQuery].
    var catalog by mutableStateOf<Load<List<ConsoleGame>>?>(null); private set
    var catalogProgress by mutableStateOf<Pair<Int, Int>?>(null); private set
    var searchQuery by mutableStateOf(""); private set
    val searchListState = LazyGridState()

    /** Browse's search box: the first search downloads the game catalog (cached for a week). */
    fun onSearchQueryChange(q: String) {
        searchQuery = q
        if (q.isNotBlank() && (catalog == null || catalog is Load.Err)) loadCatalog(force = false)
    }

    // Settings
    var enabledTabs by mutableStateOf(HomeTab.entries.toSet()); private set
    /** Every home tab except Settings (always last), in the order chosen in Settings. */
    var tabOrder by mutableStateOf(HomeTab.entries.filter { it != HomeTab.Settings }); private set
    val visibleTabs: List<HomeTab> get() = tabOrder.filter { it in enabledTabs } + HomeTab.Settings
    /** Games hidden from Playing, and the last one hidden (for Undo). */
    var hiddenPlaying by mutableStateOf(prefs.hiddenPlaying); private set   // id -> last played when hidden
    var lastHidden by mutableStateOf<RecentGame?>(null); private set

    // Profile extras
    var awards by mutableStateOf<Load<Awards>?>(null); private set
    var awardFilter by mutableStateOf(AwardFilter.All); private set
    val awardsListState = LazyGridState()
    var stats by mutableStateOf<Load<List<Unlock>>?>(null); private set
    val statsListState = LazyGridState()

    // Following tab: following or followers
    var followMode by mutableStateOf(FollowMode.Following); private set
    var followers by mutableStateOf<Load<List<FollowedUser>>?>(null); private set

    // Achievement details
    var achievementInfo by mutableStateOf<Load<AchievementInfo>?>(null); private set
    val achievementListState = LazyGridState()

    // For You: Achievement of the Week
    var weekly by mutableStateOf<Load<WeeklyAchievement>?>(null); private set

    // Community lists
    var feed by mutableStateOf<Load<List<FeedItem>>?>(null); private set
    val feedListState = LazyGridState()

    /** Browse lists (Coming soon, Recent masteries) shown in Browse; toggled in Settings. */
    var hiddenBrowseLists by mutableStateOf(prefs.hiddenBrowseLists); private set
    val visibleCommunity: List<CommunityKind> get() = CommunityKind.entries.filter { it.name !in hiddenBrowseLists }

    fun toggleBrowseList(kind: CommunityKind) {
        hiddenBrowseLists = if (kind.name in hiddenBrowseLists) hiddenBrowseLists - kind.name else hiddenBrowseLists + kind.name
        prefs.hiddenBrowseLists = hiddenBrowseLists
    }

    /** Favorite systems, listed first in Browse. */
    var favoriteConsoles by mutableStateOf(prefs.favoriteConsoles); private set

    /** Last tab-strip direction: +1 moving right, -1 moving left. */
    var tabDirection by mutableStateOf(1); private set


    // Want to Play edits through the website session (see RaWeb).
    var webSignedIn by mutableStateOf(prefs.webSignedIn); private set
    /** The request the hidden WebView should run now, if any. */
    var webJob by mutableStateOf<WebJob?>(null); private set
    /** Game whose Want to Play change is in flight. */
    var wantBusy by mutableStateOf<Int?>(null); private set
    var wantError by mutableStateOf<String?>(null); private set
    private var afterSignIn: WebJob? = null

    /** A sign-out waiting for confirmation in the popup, if any. */
    var confirmSignOut by mutableStateOf<SignOutKind?>(null); private set

    fun askSignOut(kind: SignOutKind) {
        confirmSignOut = kind
    }

    fun cancelSignOut() {
        confirmSignOut = null
    }

    /** The popup's Sign out button. */
    fun confirmSignOutNow() {
        val kind = confirmSignOut ?: return
        confirmSignOut = null
        when (kind) {
            SignOutKind.App -> signOut()
            SignOutKind.Website -> webSignOut()
        }
    }

    /** Set when the RA site was opened to edit Want to Play; refresh on return. */
    private var wantToPlayEdited = false
    private val listStates = HomeTab.entries.associateWith { LazyGridState() }
    fun listState(t: HomeTab) = listStates.getValue(t)

    // Game
    private val gameStates = mutableMapOf<Screen.Game, GameState>()
    fun gameState(s: Screen.Game): GameState = gameStates.getOrPut(s) { GameState() }
    private val currentGame: GameState? get() = (screen as? Screen.Game)?.let { gameState(it) }
    val game: Load<GameDetail>? get() = currentGame?.detail
    val achFilter: AchFilter get() = currentGame?.filter ?: AchFilter.All

    /** Website page the hidden browser should read now (series, similar games). */
    var pageJob by mutableStateOf<PageJob?>(null); private set
    private val pageCallbacks = mutableMapOf<String, (String?) -> Unit>()

    // Another user's page
    var user by mutableStateOf<Load<UserView>?>(null); private set
    val userListState = LazyGridState()

    // A website game list (most played, hacks), filtered by [listQuery]
    var gameList by mutableStateOf<Load<List<RelatedGame>>?>(null); private set
    var listQuery by mutableStateOf("")
    var listSort by mutableStateOf(ListSort.Players); private set
    val gameListState = LazyGridState()

    // One console's game list
    var consoleGames by mutableStateOf<Load<List<ConsoleGame>>?>(null); private set
    var consoleQuery by mutableStateOf("")
    var consoleSort by mutableStateOf(ConsoleSort.Name); private set

    /** Player counts for the open system's games (top 500), for the Most players sort. */
    var consolePlayers by mutableStateOf<Load<Map<Int, Int>>?>(null); private set
    private var consolePlayersFor = 0
    val consoleListState = LazyGridState()

    // D-pad focus: the key of the row that should grab focus next, and the
    // last focused row per list, so going back lands where you left off.
    var focusTarget by mutableStateOf<String?>(null)
    private val lastFocus = mutableMapOf<String, String>()

    /** True when [name] is the signed-in user. */
    fun isMe(name: String?) = name == null || name.equals(api?.user, ignoreCase = true)

    init {
        RaApi.cacheDir = java.io.File(app.cacheDir, "wasabi").apply { mkdirs() }   // offline mode: saved answers live here
        applySettings()
        tab = visibleTabs.first()
        stack.add(Screen.Login)
    }

    private var apiKey: String? = null

    /**
     * Deckard opens its Achievements page with the RetroAchievements account
     * signed in there (username and Web API key). Same account: back to the
     * tabs, where you were; another one (or none): starts over.
     */
    fun start(user: String?, key: String?) {
        if (user == null || key == null) {
            if (api != null) signOut()
            return
        }
        if (api?.user.equals(user, ignoreCase = true) && apiKey == key) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            restoreFocusHere()
            return
        }
        jobs.values.forEach { it.cancel() }
        api = RaApi(user, key)
        apiKey = key
        profile = Load.Loading
        clearLists()
        lastFocus.clear()
        tab = visibleTabs.first()
        stack.clear()
        stack.add(Screen.Home)
        loadProfile()
        ensureTab(tab)
        if (tab != HomeTab.WantToPlay) loadTab(HomeTab.WantToPlay)   // for the + / ✓ on game rows
    }

    fun signOut() {
        apiKey = null
        jobs.values.forEach { it.cancel() }
        webSignOut()
        api = null
        profile = Load.Loading
        clearLists()
        lastFocus.clear()
        stack.clear()
        stack.add(Screen.Login)
    }

    private fun clearLists() {
        recent = null; library = null; unlocks = null; wantToPlay = null
        suggested = null; following = null; consoles = null; catalog = null
        gameStates.clear(); user = null; consoleGames = null
    }

    // ---- navigation & controller actions ----

    fun selectTab(t: HomeTab) {
        if (t == tab) return
        lastHidden = null
        val all = visibleTabs
        tabDirection = if (all.indexOf(t) >= all.indexOf(tab)) 1 else -1
        tab = t
        ensureTab(t)
    }

    /** Deckard's settings opened the page for its Offline tab. */
    fun showOfflineIfAsked() {
        if (!OfflineGames.show) return
        OfflineGames.show = false
        if (screen == Screen.Login) return
        while (stack.size > 1) back()
        if (HomeTab.Offline !in enabledTabs) toggleTab(HomeTab.Offline)
        if (tab == HomeTab.Offline) ensureTab(tab) else selectTab(HomeTab.Offline)
    }

    fun cycleTab(delta: Int) {
        val s = screen
        if (s is Screen.Game) {
            val all = GameTab.entries
            val st = gameState(s)
            selectGameTab(all[(st.tab.ordinal + delta + all.size) % all.size])
            tabDirection = if (delta >= 0) 1 else -1
            return
        }
        if (s != Screen.Home) return
        val all = visibleTabs
        val i = all.indexOf(tab).coerceAtLeast(0)
        selectTab(all[(i + delta + all.size) % all.size])
        tabDirection = if (delta >= 0) 1 else -1
    }

    // ---- game tabs ----

    fun selectGameTab(t: GameTab) {
        val s = screen as? Screen.Game ?: return
        val st = gameState(s)
        if (st.tab == t) return
        tabDirection = if (t.ordinal >= st.tab.ordinal) 1 else -1
        st.tab = t
        when (t) {
            GameTab.Series -> if (st.extras !is Load.Ok) loadExtras(s)
            GameTab.Similar -> if (st.extras !is Load.Ok) loadExtras(s)
            GameTab.Compare -> if (st.compare == null || st.compare is Load.Err) loadCompare(s)
            GameTab.Leaderboards -> if (st.leaderboards == null || st.leaderboards is Load.Err) loadLeaderboards(s)
            GameTab.Info -> if (st.extras == null || st.extras is Load.Err) loadExtras(s)   // for time to beat
            else -> Unit
        }
        restoreFocusHere(preferContent = true)
    }

    /** Series hub, other hubs and similar games, read from the website's game page. */
    private fun loadExtras(s: Screen.Game) {
        val st = gameState(s)
        if (api == null) return
        st.extras = Load.Loading
        if (st.tab == GameTab.Series) st.series = Load.Loading
        val nonce = System.nanoTime().toString()
        val job = PageJob("${RaWeb.ORIGIN}/game/${s.id}", nonce, RaWeb.gamePageScript(nonce))
        pageCallbacks[job.nonce] = { json ->
            st.extras = runCatching { Load.Ok(RaApi.parseExtras(json!!)) }
                .getOrElse { Load.Err(tr("Couldn't read this game's page on retroachievements.org.")) }
            (st.extras as? Load.Ok)?.data?.seriesGames?.let { rememberBeatTimes(it) }
            when (val e = st.extras) {
                is Load.Ok -> st.series = when {
                    e.data.series == null -> Load.Ok(emptyList())
                    e.data.seriesGames != null -> Load.Ok(e.data.seriesGames)
                    else -> Load.Err(tr("Couldn't load the series' games (error {0}). Press {1} to retry.", e.data.seriesStatus ?: tr("unknown"), Controls.refresh.label))
                }
                is Load.Err -> st.series = Load.Err(e.message)
                else -> Unit
            }
            if (screen == s) restoreFocusHere(preferContent = true)
        }
        pageJob = job
        viewModelScope.launch {
            delay(30_000)
            if (pageCallbacks.containsKey(job.nonce)) onPageData(job.nonce, null)
        }
    }

    /** Result from the hidden browser's page read (null or "" on failure). */
    fun onPageData(nonce: String, json: String?) {
        if (pageJob?.nonce == nonce) pageJob = null
        pageCallbacks.remove(nonce)?.invoke(json?.takeIf { it.isNotBlank() })
    }

    private fun loadLeaderboards(s: Screen.Game) {
        val st = gameState(s)
        launchLoad("leaderboards:${s.key}", { st.leaderboards = it }, { if (screen == s) restoreFocusHere(preferContent = true) }) { leaderboards(s.id) }
    }

    private fun loadCompare(s: Screen.Game) {
        val st = gameState(s)
        launchLoad("compare:${s.key}", { st.compare = it }, { if (screen == s) restoreFocusHere(preferContent = true) }) {
            val total = ((st.detail as? Load.Ok)?.data?.total) ?: 0
            compare(s.id, total)
        }
    }

    // ---- settings ----

    /** Menu (Start): back to the home screen's Settings tab. */
    fun openSettings() {
        if (screen == Screen.Login) return
        while (stack.size > 1) back()
        selectTab(HomeTab.Settings)
        focusTarget = "web"
    }

    /** Reads the device-only settings (at start, and after importing a backup). */
    private fun applySettings(imported: Boolean = false) {
        Design.style = DesignStyle.entries.find { it.name == prefs.design } ?: DesignStyle.Expressive
        Controls.refresh = RefreshButton.entries.find { it.name == prefs.refreshButton } ?: RefreshButton.R2
        enabledTabs = prefs.tabs
            ?.split(',')?.mapNotNull { n -> HomeTab.entries.find { it.name == n } }?.toSet()
            ?.takeIf { s -> s.any { it != HomeTab.Settings } }
            // Tabs chosen before there was an Offline one: it starts on.
            ?.let { if (TABS_WITH_OFFLINE in prefs.tabs.orEmpty()) it else it + HomeTab.Offline }
            ?: HomeTab.entries.toSet()
        val default = HomeTab.entries.filter { it != HomeTab.Settings }
        val order = prefs.tabOrder.orEmpty().split(',')
            .mapNotNull { n -> default.find { it.name == n } }.distinct()
        tabOrder = order + default.filter { it !in order }
        hiddenPlaying = prefs.hiddenPlaying
        hiddenBrowseLists = prefs.hiddenBrowseLists
        if (imported) achSort = AchSort.entries.find { it.name == prefs.achSort } ?: AchSort.Default
        favoriteConsoles = prefs.favoriteConsoles
    }

    fun setDesign(d: DesignStyle) {
        Design.style = d
        prefs.design = d.name
    }

    fun setRefreshButton(b: RefreshButton) {
        Controls.refresh = b
        prefs.refreshButton = b.name
    }

    /**
     * X: on a game, add it to (or remove it from) Want to Play; on a game in
     * a list, add that game. A short message confirms it when not on the game.
     */
    fun wantToPlayShortcut() {
        val id = when (val s = screen) {
            is Screen.Game -> s.id
            Screen.Home, is Screen.User, is Screen.ConsoleGames, is Screen.GameList -> focusedGameId()
            is Screen.Community -> lastFocus[focusScope()]?.removePrefix("fd:")?.let { k -> (feed as? Load.Ok)?.data?.firstOrNull { it.key == k }?.gameId }
            Screen.Awards -> lastFocus[focusScope()]?.removePrefix("aw:")?.toIntOrNull()?.let { filteredAwards().getOrNull(it)?.gameId }
            is Screen.AchievementDetail -> null
            else -> null
        } ?: return
        toggleWantToPlay(id)
    }

    /** The game behind the focused list row, if it is one. */
    private fun focusedGameId(): Int? {
        val key = lastFocus[focusScope()] ?: return null
        val prefixes = listOf("s:a:", "s:f:", "s:w:", "g:", "w:", "sg:", "cg:", "ug:", "ser:", "sim:", "gl:")
        val p = prefixes.firstOrNull { key.startsWith(it) } ?: return null
        return key.removePrefix(p).toIntOrNull()
    }

    private fun toast(text: String) {
        android.widget.Toast.makeText(getApplication(), text, android.widget.Toast.LENGTH_SHORT).show()
    }

    /** Turns a home tab on or off. At least one tab always stays on. */
    fun toggleTab(t: HomeTab) {
        if (t == HomeTab.Settings) return
        val next = if (t in enabledTabs) enabledTabs - t else enabledTabs + t
        if (next.none { it != HomeTab.Settings }) return
        enabledTabs = next
        prefs.tabs = HomeTab.entries.filter { it in next }.joinToString(",") { it.name } + "," + TABS_WITH_OFFLINE
        if (tab !in next) {
            tab = visibleTabs.first()
            ensureTab(tab)
        }
    }

    /** Moves a home tab one place up ([up]) or down in the tab order (wraps around). */
    fun moveTab(t: HomeTab, up: Boolean) {
        val i = tabOrder.indexOf(t)
        if (i < 0) return
        val list = tabOrder.toMutableList()
        list.removeAt(i)
        val j = if (up) (if (i == 0) list.size else i - 1) else (if (i == list.size) 0 else i + 1)
        list.add(j, t)
        tabOrder = list
        prefs.tabOrder = list.joinToString(",") { it.name }
        focusTarget = "tab:${t.name}"
    }

    // ---- want to play ----

    /** Whether game [id] is on your Want to Play list, or null if unknown. */
    fun isWanted(id: Int): Boolean? = (wantToPlay as? Load.Ok)?.data?.any { it.id == id }

    /** Adds the game to Want to Play, or removes it if it's already there. */
    fun toggleWantToPlay(gameId: Int) {
        if (wantBusy != null) return
        wantError = null
        val job = WebJob(gameId, add = isWanted(gameId) != true)
        if (!webSignedIn) {
            afterSignIn = job
            stack.add(Screen.WebSignIn)
            return
        }
        runWebJob(job)
    }

    private fun runWebJob(job: WebJob) {
        wantBusy = job.gameId
        webJob = job
        viewModelScope.launch {
            delay(25_000)
            if (webJob?.nonce == job.nonce) onWebResult(job.nonce, -2)
        }
    }

    /** Result from the hidden WebView (status code, or -1/-2 for network/timeout). */
    fun onWebResult(nonce: String, status: Int) {
        val job = webJob?.takeIf { it.nonce == nonce } ?: return
        webJob = null
        wantBusy = null
        when {
            status in 200..299 -> {
                applyWantChange(job)
                if (screen !is Screen.Game) toast(if (job.add) tr("Added to Want to Play") else tr("Removed from Want to Play"))
            }
            status == 401 || status == 419 -> {
                // The website session ended: sign in again, then retry.
                saveWebSignedIn(false)
                afterSignIn = job.copy(nonce = System.nanoTime().toString())
                if (screen != Screen.WebSignIn) stack.add(Screen.WebSignIn)
            }
            status == -2 -> wantError = tr("retroachievements.org took too long. Try again.")
            status < 0 -> wantError = tr("Couldn't reach retroachievements.org.")
            else -> wantError = tr("Couldn't update Want to Play (error {0}).", status)
        }
        // Off the game screen the error has nowhere to show, so say it briefly.
        if (screen !is Screen.Game) wantError?.let { toast(it); wantError = null }
    }

    /** Update the local list right away instead of waiting for a reload. */
    private fun applyWantChange(job: WebJob) {
        val list = (wantToPlay as? Load.Ok)?.data.orEmpty()
        wantToPlay = Load.Ok(
            if (job.add) {
                if (list.any { it.id == job.gameId }) list
                else listOf(knownWantGame(job.gameId)) + list
            } else {
                list.filterNot { it.id == job.gameId }
            }
        )
        // Then confirm with RetroAchievements, keeping this change if the
        // reload doesn't include it yet.
        val a = api ?: return
        viewModelScope.launch {
            val fresh = runCatching { a.wantToPlay() }.getOrNull() ?: return@launch
            val inFresh = fresh.any { it.id == job.gameId }
            wantToPlay = Load.Ok(
                when {
                    job.add && !inFresh -> listOf(knownWantGame(job.gameId)) + fresh
                    !job.add && inFresh -> fresh.filterNot { it.id == job.gameId }
                    else -> fresh
                }
            )
        }
    }

    /**
     * The best details Wasabi already has for [id] (from an open game, any
     * loaded list or the search catalog), so a game added from a list shows
     * ✓ right away and appears on the Want to Play tab.
     */
    private fun knownWantGame(id: Int): WantGame {
        gameStates.values.firstNotNullOfOrNull { (it.detail as? Load.Ok)?.data?.takeIf { d -> d.id == id } }
            ?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, it.points) }
        (recent as? Load.Ok)?.data?.firstOrNull { it.id == id }
            ?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, 0) }
        (library as? Load.Ok)?.data?.firstOrNull { it.id == id }
            ?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, 0) }
        val related = listOfNotNull(
            (gameList as? Load.Ok)?.data,
            gameStates.values.flatMap { st -> (st.series as? Load.Ok)?.data.orEmpty() + (st.extras as? Load.Ok)?.data?.similar.orEmpty() },
        ).flatten()
        related.firstOrNull { it.id == id }
            ?.let { return WantGame(it.id, it.title, it.console.orEmpty(), it.iconUrl, it.achievements, it.points) }
        val consoleList = (consoleGames as? Load.Ok)?.data.orEmpty() + (catalog as? Load.Ok)?.data.orEmpty()
        consoleList.firstOrNull { it.id == id }
            ?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.achievements, it.points) }
        (suggested as? Load.Ok)?.data?.let { sug ->
            sug.almostDone.firstOrNull { it.id == id }?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, 0) }
            sug.friendsPlaying.firstOrNull { it.game.id == id }?.game?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, 0) }
        }
        (user as? Load.Ok)?.data?.recentGames?.firstOrNull { it.id == id }
            ?.let { return WantGame(it.id, it.title, it.console, it.iconUrl, it.total, 0) }
        return WantGame(id, tr("Game {0}", id), "", null, 0, 0)
    }

    /** The sign-in page reached a signed-in page. */
    fun onWebSignedIn() {
        saveWebSignedIn(true)
        if (screen == Screen.WebSignIn) {
            stack.removeAt(stack.lastIndex)
            restoreFocusHere()
        }
        afterSignIn?.let { runWebJob(it) }
        afterSignIn = null
    }

    fun openWebSignIn() {
        if (screen != Screen.WebSignIn) stack.add(Screen.WebSignIn)
    }

    fun webSignOut() {
        RaWeb.signOut()
        saveWebSignedIn(false)
    }

    /** Deckard's own website sign-in flag (same WebView cookies): told of every change here. */
    var onWebSignedIn: ((Boolean) -> Unit)? = null

    private fun saveWebSignedIn(v: Boolean) {
        webSignedIn = v
        prefs.webSignedIn = v
        onWebSignedIn?.invoke(v)
    }

    /** Deckard's website sign-in changed (or the page opened): follow it. */
    fun followWebSignIn(v: Boolean) {
        webSignedIn = v
        prefs.webSignedIn = v
    }

    /** Called before opening the game's RetroAchievements page to edit the list. */
    fun editingWantToPlay() {
        wantToPlayEdited = true
    }

    /** Back from the browser or a settings page. */
    fun onResume() {
        if (!wantToPlayEdited) return
        wantToPlayEdited = false
        loadTab(HomeTab.WantToPlay)
        if (suggested != null) loadTab(HomeTab.ForYou)
    }

    // ---- search ----

    /** Catalog games whose title contains every typed word (max 300 shown). */
    fun searchResults(): List<ConsoleGame> {
        val all = (catalog as? Load.Ok)?.data.orEmpty()
        val words = searchQuery.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return all.asSequence().filter { g -> val t = g.title.lowercase(); words.all { it in t } }.take(300).toList()
    }

    fun searchMatchCount(): Int {
        val all = (catalog as? Load.Ok)?.data.orEmpty()
        val words = searchQuery.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return 0
        return all.count { g -> val t = g.title.lowercase(); words.all { it in t } }
    }

    /** Opens a game; [of] shows someone else's progress in it. */
    fun openGame(id: Int, title: String, of: String? = null) {
        if (id <= 0) return
        val s = Screen.Game(id, title, of?.takeUnless { isMe(it) })
        stack.add(s)
        gameState(s)
        loadGame(s)
        // So the game screen can say whether it's on your Want to Play list.
        if (wantToPlay == null) launchLoad("want", { wantToPlay = it }) { wantToPlay() }
    }

    fun openImages(images: List<Pair<String, String>>, index: Int) {
        if (images.isEmpty()) return
        stack.add(Screen.Images(images, index.coerceIn(0, images.lastIndex)))
    }

    fun openUser(name: String) {
        if (name.isBlank()) return
        if (isMe(name)) {
            // Your own page is the Profile tab.
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            selectTab(HomeTab.Profile)
            return
        }
        stack.add(Screen.User(name))
        user = null
        viewModelScope.launch { userListState.scrollToItem(0) }
        loadUser(name)
    }

    fun openGameList(kind: GameListKind) {
        stack.add(Screen.GameList(kind))
        gameList = null
        listQuery = ""
        listSort = ListSort.Players
        viewModelScope.launch { gameListState.scrollToItem(0) }
        loadGameList(kind)
    }

    /** Reads the list in the hidden browser (the site's browser check blocks the app's own requests). */
    private fun loadGameList(kind: GameListKind) {
        if (api == null) return
        gameList = Load.Loading
        val nonce = System.nanoTime().toString()
        pageCallbacks[nonce] = { json ->
            val parsed = json?.let { runCatching { RaApi.parseGameList(it) }.getOrNull() }
            parsed?.first?.let { rememberBeatTimes(it) }
            gameList = when {
                parsed == null -> Load.Err(tr("Couldn't read the list from retroachievements.org. Press {0} to retry.", Controls.refresh.label))
                parsed.first != null -> Load.Ok(parsed.first!!)
                else -> Load.Err(tr("retroachievements.org returned an error ({0}). Press {1} to retry.", parsed.second, Controls.refresh.label))
            }
            if (screen == Screen.GameList(kind)) restoreFocusHere()
        }
        pageJob = PageJob("${RaWeb.ORIGIN}/robots.txt", nonce, RaWeb.gameListScript(nonce, kind.query, kind.pages))
        viewModelScope.launch {
            delay(45_000)
            if (pageCallbacks.containsKey(nonce)) onPageData(nonce, null)
        }
    }

    /** The list filtered by the search box (title words in any order), in the chosen order. */
    fun filteredGameList(): List<RelatedGame> {
        val all = (gameList as? Load.Ok)?.data.orEmpty()
        val words = listQuery.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val matches = if (words.isEmpty()) all else all.filter { g -> val t = g.title.lowercase(); words.all { it in t } }
        val byTitle = compareBy<RelatedGame> { it.title.lowercase() }
        return when (listSort) {
            ListSort.Players -> matches.sortedWith(compareByDescending<RelatedGame> { it.players }.then(byTitle))
            ListSort.Name -> matches.sortedWith(byTitle)
            ListSort.Achievements -> matches.sortedWith(compareByDescending<RelatedGame> { it.achievements }.then(byTitle))
            ListSort.Points -> matches.sortedWith(compareByDescending<RelatedGame> { it.points }.then(byTitle))
            ListSort.System -> matches.sortedWith(compareBy<RelatedGame> { it.console.orEmpty().lowercase() }.then(byTitle))
        }
    }

    /** Y on Most played / Hacks: next sort order, back to the top. */
    fun cycleListSort() {
        listSort = ListSort.entries[(listSort.ordinal + 1) % ListSort.entries.size]
        viewModelScope.launch { gameListState.scrollToItem(0) }
        focusTarget = filteredGameList().firstOrNull()?.let { "gl:${it.id}" } ?: "lsort"
    }

    /** Player counts of a system's game, if loaded. */
    // ---- time to beat ----

    /**
     * Median time to beat per game (seconds; 0 = not enough data), shown on
     * the game page and in game lists. Filled from the website's lists when
     * they include it, otherwise fetched per game (two at a time) and kept
     * on the device for a week.
     */
    val beatTimes = androidx.compose.runtime.mutableStateMapOf<Int, Int>()
    private val beatFetchedDay = mutableMapOf<Int, Long>()
    private val beatPending = mutableSetOf<Int>()
    private val beatGate = kotlinx.coroutines.sync.Semaphore(2)
    private val beatFile get() = java.io.File(getApplication<Application>().filesDir, "wasabi-beat-times.json")
    private fun today() = System.currentTimeMillis() / 86_400_000L

    private var beatLoaded = false

    /** Reads the saved times once (not in init: these properties are declared after it). */
    private fun loadBeatTimes() {
        if (beatLoaded) return
        beatLoaded = true
        runCatching {
            val j = org.json.JSONObject(beatFile.readText())
            val now = today()
            j.keys().forEach { k ->
                val a = j.getJSONArray(k)
                val day = a.getLong(1)
                if (now - day <= 7) {
                    beatTimes[k.toInt()] = a.getInt(0)
                    beatFetchedDay[k.toInt()] = day
                }
            }
        }
    }

    private fun saveBeatTimes() {
        val snapshot = beatTimes.toMap()
        val days = beatFetchedDay.toMap()
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val j = org.json.JSONObject()
                snapshot.forEach { (id, s) -> j.put("$id", org.json.JSONArray().put(s).put(days[id] ?: today())) }
                beatFile.writeText(j.toString())
            }
        }
    }

    /** Records times that came with a website list (no request needed). */
    fun rememberBeatTimes(games: List<RelatedGame>) {
        loadBeatTimes()
        var changed = false
        games.forEach { g ->
            val t = g.beatTime ?: return@forEach
            if (beatTimes[g.id] != t) { beatTimes[g.id] = t; beatFetchedDay[g.id] = today(); changed = true }
        }
        if (changed) saveBeatTimes()
    }

    /** Loads [id]'s time to beat if it isn't known yet. */
    fun ensureBeatTime(id: Int) {
        loadBeatTimes()
        if (id <= 0 || id in beatTimes || !beatPending.add(id)) return
        val a = api ?: return
        viewModelScope.launch {
            try {
                val t = beatGate.withPermit { a.beatTime(id) }
                beatTimes[id] = t
                beatFetchedDay[id] = today()
                saveBeatTimes()
            } catch (_: Exception) {
                // Try again next time the game shows up.
            } finally {
                beatPending.remove(id)
            }
        }
    }

    fun consolePlayersOf(id: Int): Int? = (consolePlayers as? Load.Ok)?.data?.get(id)

    /**
     * Loads the open system's player counts from the website's per-system
     * game list (/internal-api/system/{id}/games, most played first, top 500),
     * in the hidden browser.
     */
    private fun ensureConsolePlayers() {
        val s = screen as? Screen.ConsoleGames ?: return
        if (consolePlayersFor == s.id && (consolePlayers is Load.Ok || consolePlayers is Load.Loading)) return
        if (api == null) return
        consolePlayersFor = s.id
        consolePlayers = Load.Loading
        val nonce = System.nanoTime().toString()
        pageCallbacks[nonce] = { json ->
            val parsed = json?.let { runCatching { RaApi.parseGameList(it) }.getOrNull() }
            parsed?.first?.let { rememberBeatTimes(it) }
            if (consolePlayersFor == s.id) {
                consolePlayers = when {
                    parsed?.first != null -> Load.Ok(parsed.first!!.associate { it.id to it.players })
                    parsed != null -> Load.Err(tr("Couldn't load player counts (error {0}).", parsed.second))
                    else -> Load.Err(tr("Couldn't load player counts from retroachievements.org."))
                }
                if (screen == s && consoleSort == ConsoleSort.Players) {
                    viewModelScope.launch { consoleListState.scrollToItem(0) }
                    focusTarget = filteredConsoleGames().firstOrNull()?.let { "cg:${it.id}" }
                }
            }
        }
        pageJob = PageJob(
            "${RaWeb.ORIGIN}/robots.txt", nonce,
            RaWeb.gameListScript(nonce, "sort=-playersTotal&page%5Bsize%5D=100", 5, "/internal-api/system/${s.id}/games"),
        )
        viewModelScope.launch {
            delay(45_000)
            if (pageCallbacks.containsKey(nonce)) onPageData(nonce, null)
        }
    }

    fun openAwards() {
        stack.add(Screen.Awards)
        awardFilter = AwardFilter.All
        viewModelScope.launch { awardsListState.scrollToItem(0) }
        launchLoad("awards", { awards = it }, { if (screen == Screen.Awards) restoreFocusHere() }) { awards() }
    }

    fun openStats() {
        stack.add(Screen.Stats)
        viewModelScope.launch { statsListState.scrollToItem(0) }
        val now = System.currentTimeMillis() / 1000
        launchLoad("stats", { stats = it }, { if (screen == Screen.Stats) restoreFocusHere() }) { earnedBetween(now - 91L * 24 * 3600, now) }
    }

    fun openAchievement(a: Achievement, gameTitle: String, players: Int) {
        stack.add(Screen.AchievementDetail(a, gameTitle, players))
        achievementInfo = null
        viewModelScope.launch { achievementListState.scrollToItem(0) }
        launchLoad("achievement", { achievementInfo = it }) { achievementInfo(a.id) }
    }

    fun openCommunity(kind: CommunityKind) {
        stack.add(Screen.Community(kind))
        feed = null
        viewModelScope.launch { feedListState.scrollToItem(0) }
        loadFeed(kind)
    }

    private fun loadFeed(kind: CommunityKind) = launchLoad("feed", { feed = it }, { if (screen == Screen.Community(kind)) restoreFocusHere() }) {
        when (kind) {
            CommunityKind.ComingSoon -> comingSoon()
            CommunityKind.RecentMasteries -> recentGameAwards()
        }
    }

    /** Y on Following: switch between who you follow and who follows you. */
    fun toggleFollowMode() {
        followMode = if (followMode == FollowMode.Following) FollowMode.Followers else FollowMode.Following
        if (followMode == FollowMode.Followers && (followers == null || followers is Load.Err)) {
            launchLoad("followers", { followers = it }, { restoreFocus(HomeTab.Following) }) { followers() }
        } else {
            restoreFocus(HomeTab.Following)
        }
    }

    /** Awards shown with the current filter. */
    fun filteredAwards() = (awards as? Load.Ok)?.data?.items.orEmpty().filter {
        when (awardFilter) {
            AwardFilter.All -> true
            AwardFilter.Mastered -> it.kind == "mastered" || it.kind == "completed"
            AwardFilter.Beaten -> it.kind.startsWith("beaten")
            AwardFilter.Events -> it.kind == "event" || it.kind == "site"
        }
    }

    fun openConsole(c: Console) {
        stack.add(Screen.ConsoleGames(c.id, c.name))
        consoleGames = null
        consoleQuery = ""
        viewModelScope.launch { consoleListState.scrollToItem(0) }
        loadConsole(c.id)
        consolePlayers = null
        consolePlayersFor = 0
        if (consoleSort == ConsoleSort.Players) ensureConsolePlayers()
    }

    /** Returns true when a screen was popped. */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        when (val popped = stack.removeAt(stack.lastIndex)) {
            is Screen.Game -> {
                listOf("game", "series", "compare").forEach { jobs["$it:${popped.key}"]?.cancel() }
                gameStates.remove(popped)
            }
            is Screen.User -> { jobs["user"]?.cancel(); user = null }
            is Screen.ConsoleGames -> { jobs["console"]?.cancel(); consoleGames = null }
            is Screen.GameList -> gameList = null
            Screen.Awards -> awards = null
            Screen.Stats -> stats = null
            is Screen.AchievementDetail -> achievementInfo = null
            is Screen.Community -> feed = null
            Screen.WebSignIn -> afterSignIn = null
            else -> Unit
        }
        restoreFocusHere()
        return true
    }

    fun refresh() {
        when (val s = screen) {
            Screen.Home -> {
                // In Browse with a search typed, refresh downloads the game lists again.
                if (tab == HomeTab.Browse && searchQuery.isNotBlank()) loadCatalog(force = true) else loadTab(tab)
                if (tab != HomeTab.Profile && tab != HomeTab.Settings) loadProfile()
            }
            is Screen.Game -> {
                loadGame(s)
                val st = gameState(s)
                when (st.tab) {
                    GameTab.Series, GameTab.Similar -> loadExtras(s)
                    GameTab.Compare -> loadCompare(s)
                    GameTab.Leaderboards -> loadLeaderboards(s)
                    GameTab.Info -> loadExtras(s)
                    else -> Unit
                }
            }
            is Screen.User -> loadUser(s.name)
            is Screen.ConsoleGames -> {
                loadConsole(s.id)
                if (consoleSort == ConsoleSort.Players) {
                    consolePlayersFor = 0
                    ensureConsolePlayers()
                }
            }
            is Screen.GameList -> loadGameList(s.kind)
            Screen.Awards -> { stack.removeAt(stack.lastIndex); openAwards() }
            Screen.Stats -> { stack.removeAt(stack.lastIndex); openStats() }
            is Screen.AchievementDetail -> launchLoad("achievement", { achievementInfo = it }) { achievementInfo(s.achievement.id) }
            is Screen.Community -> loadFeed(s.kind)
            is Screen.Images, Screen.WebSignIn, Screen.Login -> Unit
        }
    }

    /** The Y button: sort the library, or filter a game's achievements. */
    fun option() {
        when (screen) {
            Screen.Home -> if (tab == HomeTab.Playing) {
                lastFocus[HomeTab.Playing.name]?.removePrefix("g:")?.toIntOrNull()?.let { hideFromPlaying(it) }
            } else if (tab == HomeTab.Browse) {
                // Star or unstar the focused system; focus follows it to its new spot.
                lastFocus[HomeTab.Browse.name]?.removePrefix("c:")?.toIntOrNull()?.let {
                    toggleFavoriteConsole(it)
                    focusTarget = "c:$it"
                }
            } else if (tab == HomeTab.Following) {
                toggleFollowMode()
            } else if (tab == HomeTab.Settings) {
                // Move the focused tab up in the order.
                lastFocus[HomeTab.Settings.name]?.removePrefix("tab:")
                    ?.let { n -> tabOrder.find { it.name == n } }?.let { moveTab(it, up = true) }
            } else if (tab == HomeTab.Library) {
                librarySort = LibrarySort.entries[(librarySort.ordinal + 1) % LibrarySort.entries.size]
                viewModelScope.launch { listState(HomeTab.Library).scrollToItem(0) }
                focusTarget = sortedLibrary().firstOrNull()?.let { "g:${it.id}" }
            }
            is Screen.ConsoleGames -> cycleConsoleSort()
            is Screen.GameList -> cycleListSort()
            Screen.Awards -> {
                awardFilter = AwardFilter.entries[(awardFilter.ordinal + 1) % AwardFilter.entries.size]
                viewModelScope.launch { awardsListState.scrollToItem(0) }
                focusTarget = if (filteredAwards().isNotEmpty()) "aw:0" else "afilter"
            }
            is Screen.Game -> currentGame?.takeIf { it.tab == GameTab.Achievements }?.let { st ->
                st.filter = AchFilter.entries[(st.filter.ordinal + 1) % AchFilter.entries.size]
                viewModelScope.launch { st.listStates.getValue(GameTab.Achievements).scrollToItem(0) }
                focusTarget = filteredAchievements(st).firstOrNull()?.let { "a:${it.id}" } ?: "filter"
            }
            else -> Unit
        }
    }

    fun rememberFocus(key: String) {
        lastFocus[focusScope()] = key
    }

    fun consumeFocus(key: String) {
        if (focusTarget == key) focusTarget = null
    }

    // ---- derived lists ----

    fun sortedLibrary(): List<LibraryGame> {
        val list = (library as? Load.Ok)?.data.orEmpty()
        return when (librarySort) {
            LibrarySort.Recent -> list.sortedByDescending { it.lastUnlock.orEmpty() }
            LibrarySort.Progress -> list.sortedWith(compareByDescending<LibraryGame> { it.fraction }.thenByDescending { it.shown })
            LibrarySort.Name -> list.sortedBy { it.title.lowercase() }
        }
    }

    fun filteredAchievements(st: GameState? = currentGame) = (st?.detail as? Load.Ok)?.data?.achievements.orEmpty().filter {
        when (st?.filter ?: AchFilter.All) {
            AchFilter.All -> true
            AchFilter.Locked -> !it.unlocked
            AchFilter.Unlocked -> it.unlocked
            AchFilter.Missable -> it.missable
        }
    }.let { list ->
        // Newest unlock first; locked ones keep the set's order after them.
        if (achSort == AchSort.Unlocked) list.sortedByDescending { it.unlockedAt.orEmpty() } else list
    }

    /** How achievements are ordered on every game (remembered). */
    var achSort by mutableStateOf(AchSort.entries.find { it.name == prefs.achSort } ?: AchSort.Default); private set

    fun toggleAchSort() {
        achSort = if (achSort == AchSort.Default) AchSort.Unlocked else AchSort.Default
        prefs.achSort = achSort.name
        currentGame?.let { st -> viewModelScope.launch { st.listStates.getValue(GameTab.Achievements).scrollToItem(0) } }
        focusTarget = "achsort"
    }

    /** Recently played games, minus the ones hidden in Wasabi. */
    fun visibleRecent(): List<RecentGame> = (recent as? Load.Ok)?.data.orEmpty().filter { it.id !in hiddenPlaying.keys }

    /** Unhides games played again since they were hidden. */
    private fun reconcileHidden() {
        val list = (recent as? Load.Ok)?.data ?: return
        val m = hiddenPlaying.toMutableMap()
        var changed = false
        for (g in list) {
            val hiddenAt = m[g.id] ?: continue
            val played = g.lastPlayed.orEmpty()
            when {
                hiddenAt.isEmpty() -> { m[g.id] = played; changed = true }   // from older versions: start tracking
                played > hiddenAt -> { m.remove(g.id); changed = true }       // played again: show it
            }
        }
        if (changed) {
            hiddenPlaying = m
            prefs.hiddenPlaying = m
        }
    }

    /**
     * Hides a game from Playing (RetroAchievements has no way to remove a
     * recently played game short of resetting its progress). Focus moves to
     * the next game, and [lastHidden] offers Undo.
     */
    fun hideFromPlaying(id: Int) {
        val list = visibleRecent()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        lastHidden = list[i]
        hiddenPlaying = hiddenPlaying + (id to list[i].lastPlayed.orEmpty())
        prefs.hiddenPlaying = hiddenPlaying
        playingWidget()
        val next = list.getOrNull(i + 1) ?: list.getOrNull(i - 1)
        focusTarget = next?.let { "g:${it.id}" } ?: "undo"
    }

    fun undoHide() {
        val g = lastHidden ?: return
        hiddenPlaying = hiddenPlaying - g.id
        prefs.hiddenPlaying = hiddenPlaying
        playingWidget()
        lastHidden = null
        focusTarget = "g:${g.id}"
    }

    private fun playingWidget() = Unit

    /** Brings every hidden game back to Playing. */
    fun showHiddenPlaying() {
        hiddenPlaying = emptyMap()
        prefs.hiddenPlaying = hiddenPlaying
        playingWidget()
        lastHidden = null
    }

    fun isFavoriteConsole(id: Int) = id in favoriteConsoles

    fun toggleFavoriteConsole(id: Int) {
        favoriteConsoles = if (id in favoriteConsoles) favoriteConsoles - id else favoriteConsoles + id
        prefs.favoriteConsoles = favoriteConsoles
    }

    /** Systems for Browse: favorites first, then the rest, each A–Z. */
    fun sortedConsoles(): Pair<List<Console>, List<Console>> =
        (consoles as? Load.Ok)?.data.orEmpty().partition { it.id in favoriteConsoles }

    /** Console games matching the search box (title words in any order). */
    /** The system's games matching the search box, in the chosen order. */
    fun filteredConsoleGames(): List<ConsoleGame> {
        val all = (consoleGames as? Load.Ok)?.data.orEmpty()
        val words = consoleQuery.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        val matches = if (words.isEmpty()) all else all.filter { g -> val t = g.title.lowercase(); words.all { it in t } }
        return when (consoleSort) {
            ConsoleSort.Name -> matches.sortedBy { it.title.lowercase() }
            ConsoleSort.Players -> {
                val players = (consolePlayers as? Load.Ok)?.data.orEmpty()
                matches.sortedWith(compareByDescending<ConsoleGame> { players[it.id] ?: 0 }.thenBy { it.title.lowercase() })
            }
            ConsoleSort.Achievements -> matches.sortedWith(compareByDescending<ConsoleGame> { it.achievements }.thenBy { it.title.lowercase() })
            ConsoleSort.Points -> matches.sortedWith(compareByDescending<ConsoleGame> { it.points }.thenBy { it.title.lowercase() })
            ConsoleSort.Updated -> matches.sortedWith(compareByDescending<ConsoleGame> { it.updated.orEmpty() }.thenBy { it.title.lowercase() })
        }
    }

    /** Y on a system's game list: next sort order, back to the top. */
    fun cycleConsoleSort() {
        consoleSort = ConsoleSort.entries[(consoleSort.ordinal + 1) % ConsoleSort.entries.size]
        if (consoleSort == ConsoleSort.Players) ensureConsolePlayers()
        viewModelScope.launch { consoleListState.scrollToItem(0) }
        focusTarget = filteredConsoleGames().firstOrNull()?.let { "cg:${it.id}" } ?: "csort"
    }

    // ---- focus bookkeeping ----

    private fun focusScope() = when (val s = screen) {
        is Screen.Game -> "game:${s.key}:${gameState(s).tab}"
        is Screen.User -> "user:${s.name}"
        is Screen.ConsoleGames -> "console:${s.id}"
        is Screen.GameList -> "list:${s.kind}"
        Screen.Awards -> "awards"
        Screen.Stats -> "stats"
        is Screen.AchievementDetail -> "ach:${s.achievement.id}"
        is Screen.Community -> "feed:${s.kind}"
        else -> tab.name
    }

    private fun keysFor(t: HomeTab): List<String> = when (t) {
        HomeTab.Playing -> visibleRecent().map { "g:${it.id}" }
        HomeTab.ForYou -> (if (weekly is Load.Ok) listOf("aotw") else emptyList()) + (suggested as? Load.Ok)?.data?.let { s ->
            s.almostDone.map { "s:a:${it.id}" } + s.friendsPlaying.map { "s:f:${it.game.id}" } + s.fromWantToPlay.map { "s:w:${it.id}" }
        }.orEmpty()
        HomeTab.WantToPlay -> (wantToPlay as? Load.Ok)?.data.orEmpty().map { "w:${it.id}" }
        HomeTab.Library -> sortedLibrary().map { "g:${it.id}" }
        HomeTab.Unlocks -> (unlocks as? Load.Ok)?.data.orEmpty().map { "u:${it.achievementId}:${it.date}" }
        HomeTab.Offline -> OfflineGames.lists?.let { l ->
            (if (l.canPrepare) listOf("o:prepare") else emptyList()) + l.ready.map { "o:${it.hash}" } + l.notReady.map { "on:${it.path}" }
        }.orEmpty()
        HomeTab.Following -> listOf("fmode") + (if (followMode == FollowMode.Following) following else followers)
            .let { (it as? Load.Ok)?.data.orEmpty().map { u -> "f:${u.user}" } }
        HomeTab.Browse -> if (searchQuery.isNotBlank()) searchResults().map { "sg:${it.id}" }
            else listOf("list:MostPlayed", "list:Hacks") + visibleCommunity.map { "community:${it.name}" } + sortedConsoles().let { (fav, rest) -> (fav + rest).map { "c:${it.id}" } }
        HomeTab.Profile -> listOf("p:awards", "p:stats")
        HomeTab.Settings -> listOf("web") + CommunityKind.entries.map { "bl:${it.name}" } + controlsHelp().indices.map { "ctl:$it" } + RefreshButton.entries.map { "rb:${it.name}" } + (if (hiddenPlaying.isNotEmpty()) listOf("hidden") else emptyList()) + DesignStyle.entries.map { "ds:${it.name}" } +
            tabOrder.map { "tab:${it.name}" }
    }

    private fun keysHere(): List<String> = when (val s = screen) {
        Screen.Home -> keysFor(tab)
        // Want to Play first (focused when the game opens), then the tab's content.
        is Screen.Game -> {
            val st = gameState(s)
            val g = (st.detail as? Load.Ok)?.data
            listOf("want") + when (st.tab) {
                GameTab.Achievements -> listOf("filter", "achsort") + filteredAchievements(st).map { "a:${it.id}" }
                GameTab.Info -> g?.let { d -> d.images.indices.map { "img:$it" } + gameFacts(d, (st.extras as? Load.Ok)?.data).indices.map { "fact:$it" } }.orEmpty()
                GameTab.Series -> (st.series as? Load.Ok)?.data.orEmpty().map { "ser:${it.id}" } +
                    (st.extras as? Load.Ok)?.data?.hubs.orEmpty().map { "hub:${it.id}" }
                GameTab.Similar -> (st.extras as? Load.Ok)?.data?.similar.orEmpty().map { "sim:${it.id}" }
                GameTab.Compare -> (st.compare as? Load.Ok)?.data.orEmpty().map { "cmp:${it.user}" }
                GameTab.Leaderboards -> (st.leaderboards as? Load.Ok)?.data.orEmpty().map { "lb:${it.id}" }
            }
        }
        is Screen.User -> (user as? Load.Ok)?.data?.let { v ->
            v.recentGames.map { "ug:${it.id}" } + v.unlocks.map { "uu:${it.achievementId}:${it.date}" }
        }.orEmpty()
        is Screen.ConsoleGames -> filteredConsoleGames().map { "cg:${it.id}" }
        is Screen.GameList -> filteredGameList().map { "gl:${it.id}" }
        Screen.Awards -> listOf("afilter") + filteredAwards().indices.map { "aw:$it" }
        Screen.Stats -> listOf("st:0")
        is Screen.AchievementDetail -> (achievementInfo as? Load.Ok)?.data?.let { i -> i.recent.indices.map { "au:$it" } + i.comments.indices.map { "cm:$it" } }.orEmpty()
        is Screen.Community -> (feed as? Load.Ok)?.data.orEmpty().map { "fd:${it.key}" }
        is Screen.Images, Screen.WebSignIn, Screen.Login -> emptyList()
    }

    /** Focus the row you last used on this screen, or its first row. */
    /** Focus the row last used here, else the first row (skipping the top button when [preferContent]). */
    private fun restoreFocusHere(preferContent: Boolean = false) {
        val keys = keysHere()
        val last = lastFocus[focusScope()]
        focusTarget = when {
            // On a tab switch, go into the tab's content rather than back to the top button.
            last != null && last in keys && !(preferContent && last == "want") -> last
            preferContent -> keys.firstOrNull { it != "want" } ?: keys.firstOrNull()
            else -> keys.firstOrNull()
        }
    }

    private fun restoreFocus(t: HomeTab) {
        if (screen == Screen.Home && tab == t) restoreFocusHere()
    }

    // ---- loading ----

    private fun ensureTab(t: HomeTab) {
        val state = when (t) {
            HomeTab.Playing -> recent
            HomeTab.ForYou -> suggested
            HomeTab.WantToPlay -> wantToPlay
            HomeTab.Library -> library
            HomeTab.Unlocks -> unlocks
            HomeTab.Offline -> { loadTab(t); return }   // from the device: always read again
            HomeTab.Following -> following
            HomeTab.Browse -> consoles
            HomeTab.Profile -> profile
            HomeTab.Settings -> {
                restoreFocus(t)
                return
            }
        }
        if (state == null || state is Load.Err) loadTab(t) else restoreFocus(t)
    }

    private fun loadTab(t: HomeTab) = when (t) {
        HomeTab.Playing -> launchLoad("recent", { recent = it }, {
            reconcileHidden()
            restoreFocus(t)
        }) { recentGames() }
        HomeTab.ForYou -> {
            launchLoad("weekly", { weekly = it }) { achievementOfTheWeek() }
            launchLoad("suggested", { suggested = it }, { restoreFocus(t) }) { suggestions() }
        }
        HomeTab.WantToPlay -> launchLoad("want", { wantToPlay = it }, { restoreFocus(t) }) { wantToPlay() }
        HomeTab.Library -> launchLoad("library", { library = it }, { restoreFocus(t) }) { library() }
        HomeTab.Unlocks -> launchLoad("unlocks", { unlocks = it }, { restoreFocus(t) }) { recentUnlocks() }
        HomeTab.Offline -> OfflineGames.load?.invoke { restoreFocus(t) } ?: Unit
        HomeTab.Following -> launchLoad("following", { following = it }, { list ->
            prefs.followingNames = list.map { it.user.lowercase() }.toSet()   // for mastery notifications
            restoreFocus(t)
        }) { following() }
        HomeTab.Browse -> launchLoad("consoles", { consoles = it }, { restoreFocus(t) }) { consoles() }
        HomeTab.Profile -> loadProfile()
        HomeTab.Settings -> Unit
    }

    private fun loadProfile() = launchLoad("profile", { profile = it }) { profile() }

    private fun loadGame(s: Screen.Game) = launchLoad("game:${s.key}", { gameState(s).detail = it }, { if (screen == s) restoreFocusHere() }) {
        if (s.user != null) game(s.id, s.user) else game(s.id)
    }

    // No focus change when the catalog arrives: you're still typing in the search box.
    private fun loadCatalog(force: Boolean) = launchLoad("catalog", { catalog = it }, { catalogProgress = null }) {
        catalogStore.load(this, force) { done, total -> catalogProgress = done to total }
    }

    private fun loadUser(name: String) = launchLoad("user", { user = it }, { restoreFocusHere() }) { userView(name) }

    private fun loadConsole(id: Int) = launchLoad("console", { consoleGames = it }, { restoreFocusHere() }) { consoleGames(id) }

    private fun <T> launchLoad(
        slot: String,
        set: (Load<T>) -> Unit,
        onOk: (T) -> Unit = {},
        block: suspend RaApi.() -> T,
    ) {
        val a = api ?: return
        jobs[slot]?.cancel()
        set(Load.Loading)
        jobs[slot] = viewModelScope.launch {
            val result: Load<T> = try {
                Load.Ok(a.block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Load.Err(RaApi.friendly(e))
            }
            set(result)
            if (result is Load.Ok) onOk(result.data)
        }
    }
}
