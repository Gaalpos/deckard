package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import app.deckard.data.Game
import app.deckard.data.Together
import app.deckard.data.RunningGame
import app.deckard.player.PlayerActivity
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Play together's state: the lobby this device hosts, or the rooms nearby
 * and the seat taken in one. Network callbacks come on background threads
 * and are posted to the main one.
 */
class TogetherModel(private val vm: AppViewModel) {
    private val app get() = vm.getApplication<android.app.Application>()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    // hosting
    var lobby by mutableStateOf<Together.Lobby?>(null); private set
    var seats by mutableStateOf<List<Together.Seat>>(emptyList()); private set
    var hostError by mutableStateOf<String?>(null); private set
    var hostStarted by mutableStateOf(false); private set

    // joining
    var rooms by mutableStateOf<List<Together.Room>>(emptyList()); private set
    var joined by mutableStateOf<Together.Room?>(null); private set
    var mySeat by mutableStateOf(0); private set
    var note by mutableStateOf<String?>(null); private set
    private var finder: Together.Finder? = null
    private var guest: Together.Guest? = null

    fun host(game: Game) {
        if (lobby?.game?.path == game.path && !hostStarted) return
        stopHosting()
        hostError = null
        hostStarted = false
        val l = Together.Lobby(app, game) { main.post { refreshLobby() } }
        lobby = l
        refreshLobby()
        vm.viewModelScope.launch(Dispatchers.IO) { l.open() }
    }

    private fun refreshLobby() {
        val l = lobby ?: return
        seats = l.seats
        hostError = l.error
        hostStarted = l.started
    }

    fun startHosted() {
        val l = lobby ?: return
        vm.noteLaunch(l.game)
        vm.viewModelScope.launch(Dispatchers.IO) { l.start() }
    }

    fun stopHosting() {
        lobby?.close()
        lobby = null
        seats = emptyList()
    }

    fun find() {
        if (finder != null) return
        note = null
        finder = Together.Finder(app) { list -> main.post { rooms = list.sortedBy { it.title } } }.also { it.open() }
    }

    fun stopFinding() {
        finder?.close()
        finder = null
        rooms = emptyList()
    }

    fun gameFor(room: Together.Room): Game? = Together.findGame(vm.systems, room)

    fun join(room: Together.Room) {
        val game = gameFor(room) ?: return
        leave()
        note = null
        joined = room
        mySeat = 0
        seats = emptyList()
        guest = Together.Guest(
            app, room,
            onSeats = { seat, list -> main.post { mySeat = seat; seats = list } },
            onStart = { go -> main.post { startJoined(room, game, go) } },
            onGone = { why -> main.post { if (joined == room) { joined = null; note = why } } },
        ).also { it.join() }
    }

    private fun startJoined(room: Together.Room, game: Game, go: org.json.JSONObject) {
        val seat = go.optInt("yourSeat", mySeat)
        note = tr("Starting…")
        vm.viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                RunningGame.close(app)   // another game still open in the player
                when (room.systemId) {
                    "n64" -> {
                        val port = go.optInt("port", Together.N64_PORT)
                        if (!Together.waitForRoom(room.address, port)) null
                        else Together.playerIntent(app, game, PlayerActivity.EXTRA_NETPLAY, "${room.address}:$port:$seat")
                    }
                    else -> Together.playerIntent(app, game, PlayerActivity.EXTRA_ADHOC, go.optString("adhoc").ifEmpty { room.address })
                }
            }
            joined = null
            if (intent == null) { note = tr("The host's game didn't open its room. Try again."); return@launch }
            note = null
            vm.noteLaunch(game)
            runCatching { app.startActivity(intent) }.onFailure { note = tr("Couldn't start the game: {0}", it.message) }
        }
    }

    fun leave() {
        guest?.leave()
        guest = null
        joined = null
    }
}

/** Play together: host [Screen.Together.path], or (null) pick a game hosted nearby. */
@Composable
fun TogetherScreen(vm: AppViewModel, s: Screen.Together) {
    val t = vm.together
    val game = s.path?.let { vm.gameByPath(it) }
    LaunchedEffect(s.path) { if (game != null) t.host(game) else t.find() }
    DisposableEffect(s.path) {
        onDispose {
            if (game != null) { if (!t.hostStarted) t.stopHosting() } else { t.stopFinding(); t.leave() }
        }
    }
    val first = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Play together"), style = Type.headline, color = Palette.Text)
            Text(
                if (game != null) "${game.title} · ${vm.systemOf(game)?.name.orEmpty()}"
                else tr("Games hosted on this Wi-Fi by other devices with Deckard"),
                style = Type.body, color = Palette.Dim,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (game != null) HostPart(vm, t, game, first) else JoinPart(vm, t, first)
            Spacer(Modifier.height(12.dp))
        }
        HintBar("A" to tr("Select"), "B" to tr("Back"))
    }
}

@Composable
private fun HostPart(vm: AppViewModel, t: TogetherModel, game: Game, first: FocusRequester) {
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val max = Together.maxPlayers(game.systemId)
    val ready = t.seats.size >= 2 && t.hostError == null && !t.hostStarted
    OptionCard(
        title = when {
            t.hostStarted -> tr("Started")
            t.seats.size < 2 -> tr("Waiting for players…")
            else -> tr("Start with {0} players", t.seats.size)
        },
        subtitle = t.hostError ?: if (t.hostStarted) tr("Everyone's game is starting") else
            tr("On the other devices: Play together in the left panel, then this game. Same Wi-Fi, same game file."),
        icon = Icons.Rounded.PlayArrow, showCheck = false, enabled = ready,
        onClick = { if (ready) t.startHosted() },
        requester = first,
    )
    Text(tr("PLAYERS {0}/{1}", t.seats.size, max), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
    t.seats.forEach { seat ->
        OptionCard(
            title = seat.name,
            subtitle = tr("Player {0}", seat.seat) + if (seat.seat == 1) tr(" · you, the host") else "",
            icon = Icons.Rounded.Person, showCheck = false, onClick = {},
        )
    }
    Text(
        tr("No save states, rewind or fast-forward while playing together: every game has to stay in step. ") +
            (if (game.systemId == "psp") tr("Pick the game's own multiplayer (Ad Hoc) once it's running.") else tr("Player 1's save is used by everyone.")),
        style = Type.body, color = Palette.Dim, modifier = Modifier.padding(6.dp),
    )
}

@Composable
private fun JoinPart(vm: AppViewModel, t: TogetherModel, first: FocusRequester) {
    val room = t.joined
    if (room != null) {
        LaunchedEffect(room.address) { requestFocusWhenReady(first) }
        OptionCard(
            title = tr("Waiting for {0} to start", room.host),
            subtitle = (if (t.mySeat > 0) tr("You're player {0} · ", t.mySeat) else "") + tr("{0} · A leaves", room.title),
            icon = Icons.Rounded.Groups, showCheck = false,
            onClick = { t.leave() }, requester = first,
        )
        t.seats.forEach { seat ->
            OptionCard(
                title = seat.name,
                subtitle = tr("Player {0}", seat.seat) + when (seat.seat) { 1 -> tr(" · host"); t.mySeat -> tr(" · you"); else -> "" },
                icon = Icons.Rounded.Person, showCheck = false, onClick = {},
            )
        }
        return
    }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(t.rooms.isNotEmpty()) { requestFocusWhenReady(first); focused = true }
    t.note?.let { Text(it, style = Type.body, color = Palette.Text, modifier = Modifier.padding(6.dp)) }
    if (t.rooms.isEmpty()) {
        OptionCard(
            title = tr("Looking for games nearby…"),
            subtitle = tr("On the host: a game's Options (Select) → Play together. N64 and PSP games, on the same Wi-Fi."),
            icon = Icons.Rounded.Wifi, showCheck = false, onClick = {}, requester = first,
        )
        return
    }
    t.rooms.forEachIndexed { i, r ->
        val mine = t.gameFor(r)
        val system = vm.systems.firstOrNull { it.system.id == r.systemId }?.system?.name ?: r.systemId
        OptionCard(
            title = r.title,
            subtitle = when {
                mine == null -> tr("{0} · hosted by {1} · you don't have this game", system, r.host)
                r.started -> tr("{0} · hosted by {1} · already started", system, r.host)
                r.players >= r.max -> tr("{0} · hosted by {1} · full", system, r.host)
                else -> tr("{0} · hosted by {1} · {2}/{3} players", system, r.host, r.players, r.max)
            },
            icon = Icons.Rounded.Groups, showCheck = false,
            enabled = mine != null && !r.started && r.players < r.max,
            onClick = { t.join(r) },
            requester = if (i == 0) first else null,
        )
    }
}
