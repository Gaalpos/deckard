package app.deckard.ui

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import app.deckard.Lang
import app.deckard.data.GameGenres
import app.deckard.data.PlaySession
import app.deckard.data.PlaySessions
import app.deckard.data.StatsPeriod
import app.deckard.data.Storage
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The Play time page's tabs. */
enum class PlayTab(val label: String) { Games(tr("Games")), Sessions(tr("Sessions")), Stats(tr("Stats")) }

val StatsPeriod.label: String get() = when (this) {
    StatsPeriod.Week -> tr("Last 7 days")
    StatsPeriod.Month -> tr("Last 30 days")
    StatsPeriod.Year -> tr("Last year")
    StatsPeriod.All -> tr("All time")
}

/** Every play one by one, this device's and the others', and the Play time page's state. */
class PlayModel(private val vm: AppViewModel) {
    private val app get() = vm.getApplication<android.app.Application>()
    private val store = PlaySessions(app)

    /** This device's, in the order they were played (what its backups carry). */
    var own by mutableStateOf(store.load())
        private set
    /** Other devices', from their backups. */
    var others by mutableStateOf<List<PlaySession>>(emptyList())

    /** Other devices' plays removed here, per game ("*": every game): the ones up to then don't show. */
    private val clearedFile = File(app.filesDir, "sessions-cleared.tsv")
    private var cleared by mutableStateOf(
        runCatching { clearedFile.readLines().mapNotNull { l -> l.split('\t', limit = 2).takeIf { it.size == 2 }?.let { it[1] to it[0].toLong() } }.toMap() }.getOrDefault(emptyMap()),
    )

    /** All of them, newest first. */
    val all: List<PlaySession> get() = allState.value
    private val allState = derivedStateOf {
        (own + others.filter { it.start > maxOf(cleared[it.path] ?: 0L, cleared["*"] ?: 0L) }).sortedByDescending { it.start }
    }
    private val byGame = derivedStateOf { all.groupBy { it.path } }

    fun of(path: String): List<PlaySession> = byGame.value[path].orEmpty()

    fun add(s: PlaySession) { own = PlaySessions.add(own, s); store.save(own) }

    /** Along with its play time: [path]'s sessions, or everyone's (null). */
    fun forget(path: String?) {
        own = if (path == null) emptyList() else own.filter { it.path != path }
        store.save(own)
        cleared = cleared + ((path ?: "*") to System.currentTimeMillis())
        runCatching { clearedFile.writeText(cleared.entries.joinToString("\n") { "${it.value}\t${it.key}" }) }
    }

    // ---- the page ----

    var tab by mutableStateOf(PlayTab.Games)
        private set
    fun pick(t: PlayTab) { tab = t }

    var period by mutableStateOf(StatsPeriod.Month)
    fun nextPeriod() { period = StatsPeriod.entries[(period.ordinal + 1) % StatsPeriod.entries.size] }

    /** Path → genre, as far as it's known. */
    var genres by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var genresBusy by mutableStateOf(false)
        private set
    private val genreStore = GameGenres(app)

    /** The played games' genres: the known ones at once, then a few more looked up. */
    fun loadGenres() {
        if (genresBusy) return
        genresBusy = true
        vm.viewModelScope.launch {
            try {
                genres = genreStore.known()
                val games = vm.played.entries.sortedByDescending { it.value.seconds }.mapNotNull { vm.gameByPath(it.key) }
                val lists = withContext(Dispatchers.IO) { runCatching { Storage.findEsDe()?.gamelistsDir }.getOrNull() }
                // RetroAchievements answers one at a time, and only so many per visit.
                var asked = 0
                genres = genreStore.find(games, lists, vm.systems.associate { it.system.id to it.folder }) { g ->
                    if (asked >= 40) null else { asked++; if (asked > 1) delay(250); vm.raGenre(g) }
                }
            } finally { genresBusy = false }
        }
    }
}

// ---- words for times ----

private val clock: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Lang.locale)

/** "Today", "Yesterday" or the date. */
fun dayName(d: LocalDate): String {
    val today = LocalDate.now()
    return when (d) {
        today -> tr("Today")
        today.minusDays(1) -> tr("Yesterday")
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == today.year) "EEEE d MMMM" else "d MMMM yyyy", Lang.locale))
            .replaceFirstChar { it.titlecase(Lang.locale) }
    }
}

fun sessionDay(s: PlaySession): LocalDate = Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault()).toLocalDate()

/** "14:05 – 14:50" */
fun sessionTimes(s: PlaySession): String {
    val z = ZoneId.systemDefault()
    return Instant.ofEpochMilli(s.start).atZone(z).format(clock) + " – " + Instant.ofEpochMilli(s.end).atZone(z).format(clock)
}

fun sessionWhen(s: PlaySession): String = dayName(sessionDay(s)) + ", " + sessionTimes(s)

fun sessionCount(n: Int): String = if (n == 1) tr("1 session") else tr("{0} sessions", n)

/** An hour of the day as the device writes it. */
fun hourName(h: Int): String = java.time.LocalTime.of(h, 0).format(clock)
