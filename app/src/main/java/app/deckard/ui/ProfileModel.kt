package app.deckard.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.deckard.data.ProfilePage
import app.deckard.data.ProfileShelf
import app.deckard.data.ShelfKind
import app.deckard.tr
import app.deckard.wasabi.data.Awards
import app.deckard.wasabi.data.FollowedUser
import app.deckard.wasabi.data.Profile
import app.deckard.wasabi.data.RaApi
import app.deckard.wasabi.data.Unlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A shelf's name on the page. */
fun shelfTitle(s: ProfileShelf): String = s.title.ifBlank {
    when (s.kind) {
        ShelfKind.Games -> if (s.id == ProfilePage.FAVORITES_SHELF) tr("Favorite games") else tr("My games")
        ShelfKind.Recent -> tr("Recently played")
        ShelfKind.MostPlayed -> tr("Most played")
        ShelfKind.Stats -> tr("How I play")
        ShelfKind.Unlocks -> tr("Latest achievements")
        ShelfKind.Awards -> tr("Games mastered and beaten")
        ShelfKind.Following -> tr("People I follow")
        ShelfKind.Screenshots -> tr("Screenshots")
    }
}

/** Your page: what's on it, and the RetroAchievements side of it. Only on this device. */
class ProfileModel(private val vm: AppViewModel) {
    private val app get() = vm.getApplication<android.app.Application>()

    var page by mutableStateOf(ProfilePage.load(app))
        private set

    fun change(f: (ProfilePage) -> ProfilePage) {
        page = f(page).copy(changed = System.currentTimeMillis())
        ProfilePage.save(app, page)
    }

    val shownName: String get() = page.name.ifBlank { vm.raUser ?: tr("Gamer") }

    // ---- shelves ----

    fun toggleGame(shelf: String, path: String) = change { p ->
        val s = p.shelf(shelf) ?: return@change p
        p.with(s.copy(games = if (path in s.games) s.games - path else s.games + path))
    }

    fun toggleShelf(id: String) = change { p -> p.shelf(id)?.let { p.with(it.copy(shown = !it.shown)) } ?: p }

    fun moveShelf(id: String, by: Int) = change { p ->
        val i = p.shelves.indexOfFirst { it.id == id }
        val j = (i + by).coerceIn(0, p.shelves.lastIndex)
        if (i < 0 || i == j) p else p.copy(shelves = p.shelves.toMutableList().apply { add(j, removeAt(i)) })
    }

    val canAddShelf: Boolean get() = page.shelves.count { it.kind == ShelfKind.Games } < ProfilePage.MOST_GAME_SHELVES

    /** A new shelf of games, first on the page; its id. */
    fun addShelf(): String {
        val id = "g" + java.util.UUID.randomUUID().toString().take(8)
        change { it.with(ProfileShelf(id, ShelfKind.Games)) }
        return id
    }

    fun deleteShelf(id: String) = change { p -> p.copy(shelves = p.shelves.filter { it.id != id }) }

    /** The edit page: the focused shelf, and the one picked up to move. */
    var shelfFocus: String? = null
    var shelfMoving by mutableStateOf<String?>(null)
    fun pickUp() { shelfFocus?.let { shelfMoving = if (shelfMoving == it) null else it } }

    /** The card last opened from the page, focused again on the way back. */
    var focus: String? = null

    // ---- the picture ----

    /** RetroAchievements' picture, a game's cover or the letter, one after another. */
    fun nextPicture() {
        val games = page.shelves.filter { it.kind == ShelfKind.Games }.flatMap { it.games }.distinct()
            .filter { p -> vm.gameByPath(p)?.let { vm.coverFor(it) } != null }.map { ProfilePage.PICTURE_GAME + it }
        val all = listOfNotNull(ProfilePage.PICTURE_AUTO.takeIf { vm.raUser != null }, ProfilePage.PICTURE_LETTER) + games
        change { it.copy(picture = all[(all.indexOf(it.picture) + 1).mod(all.size)]) }
    }

    // ---- RetroAchievements ----

    var ra by mutableStateOf<Profile?>(null); private set
    var unlocks by mutableStateOf<List<Unlock>?>(null); private set
    var awards by mutableStateOf<Awards?>(null); private set
    var following by mutableStateOf<List<FollowedUser>?>(null); private set
    var raError by mutableStateOf<String?>(null); private set
    private var loadedFor: String? = null
    private var loadedAt = 0L

    fun loadRa() {
        val user = vm.raUser
        val key = vm.raKey
        if (user != loadedFor) { ra = null; unlocks = null; awards = null; following = null; raError = null; loadedAt = 0 }
        if (user == null || key == null) { loadedFor = null; return }
        if (System.currentTimeMillis() - loadedAt < 10 * 60_000L) return
        loadedFor = user
        loadedAt = System.currentTimeMillis()
        val api = RaApi(user, key)
        raError = null
        fun <T> ask(put: (T) -> Unit, get: suspend () -> T) = vm.viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { get() } }
            if (loadedFor != user) return@launch   // signed out, or someone else, meanwhile
            r.onSuccess(put).onFailure { raError = it.message ?: tr("No connection"); loadedAt = 0 }
        }
        ask({ ra = it }) { api.profile() }
        ask({ unlocks = it }) { api.recentUnlocks() }
        ask({ awards = it }) { api.awards() }
        ask({ following = it }) { api.following() }
    }
}
