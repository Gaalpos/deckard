package app.deckard.data

import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import app.deckard.tr
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Playing together on the same Wi-Fi. One device hosts a game, the others
 * find it (a broadcast every second), take a seat in its lobby, and all start
 * when the host says so.
 *
 * - N64: Joey64's core joins a Mupen64Plus netplay room; the host runs that
 *   room here ([N64Room]) and its own game joins it as player 1.
 * - PSP: PPSSPP's ad hoc play; the host's game runs PPSSPP's own ad hoc
 *   server, the others' games are pointed at the host's address.
 */
object Together {
    const val DISCOVERY_PORT = 47640
    const val LOBBY_PORT = 47641
    const val N64_PORT = 47642
    private const val TAG = "DeckardTogether"

    /** Systems with a built-in core that can play together. */
    val SYSTEMS = setOf("n64", "psp")
    fun supports(systemId: String) = systemId in SYSTEMS
    fun maxPlayers(systemId: String) = when (systemId) { "n64" -> 4; "psp" -> 4; else -> 1 }

    /** This device in a lobby: its name in Android's settings, else its model. */
    fun deviceName(context: Context): String =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() }
            ?: Build.MODEL.ifBlank { tr("Android device") }

    /** This device's own IPv4 address on the Wi-Fi (or any network), for the host's lobby. */
    fun ownAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .sortedBy { if (it.name.startsWith("wlan")) 0 else 1 }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
    }.getOrNull()

    /** Where a broadcast reaches every device on the network. */
    private fun broadcastAddresses(): List<InetAddress> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.interfaceAddresses.mapNotNull { a -> a.broadcast } }
    }.getOrDefault(emptyList()) + InetAddress.getByName("255.255.255.255")

    /** The built-in player, started for a game played together ([extraKey]: the player's netplay or ad hoc extra). */
    fun playerIntent(context: Context, game: Game, extraKey: String, extraValue: String): Intent {
        val core = when (game.systemId) { "n64" -> app.deckard.player.BuiltInCores.joey64; else -> app.deckard.player.BuiltInCores.ppsspp }
        return Intent(context, app.deckard.player.PlayerActivity::class.java)
            .putExtra(app.deckard.player.PlayerActivity.EXTRA_CORE, core.id)
            .putExtra(app.deckard.player.PlayerActivity.EXTRA_ROM, game.path)
            .putExtra(app.deckard.player.PlayerActivity.EXTRA_TITLE, game.title)
            .putExtra(app.deckard.player.PlayerActivity.EXTRA_SYSTEM, game.systemId)
            .putExtra(extraKey, extraValue)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    /** A hosted game as a joiner sees it. */
    data class Room(
        val address: String, val host: String, val systemId: String, val title: String,
        val file: String, val size: Long, val players: Int, val max: Int, val started: Boolean, val seen: Long,
    )

    /** One device in a lobby. Seat 1 is the host. */
    data class Seat(val seat: Int, val name: String)

    // ---- the host's lobby ----

    /**
     * The host's lobby: announces the game, seats whoever joins, and starts
     * everyone. [onChange] runs on a background thread.
     */
    class Lobby(private val context: Context, val game: Game, private val onChange: () -> Unit) {
        private val name = deviceName(context)
        val max = maxPlayers(game.systemId)
        @Volatile var seats: List<Seat> = listOf(Seat(1, name)); private set
        @Volatile var error: String? = null; private set
        @Volatile var started = false; private set
        @Volatile private var open = true
        private val guests = CopyOnWriteArrayList<Guest>()
        private var server: ServerSocket? = null
        private var room: N64Room? = null

        private class Guest(val socket: Socket, val out: OutputStream, var seat: Int, val name: String)

        fun open() {
            try {
                server = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(LOBBY_PORT)) }
            } catch (e: Exception) {
                error = tr("Couldn't open the room: {0}", e.message)
                onChange()
                return
            }
            Thread({ acceptLoop() }, "together-lobby").apply { isDaemon = true }.start()
            Thread({ announceLoop() }, "together-announce").apply { isDaemon = true }.start()
        }

        private fun announceLoop() {
            val socket = runCatching { DatagramSocket().apply { broadcast = true } }.getOrNull() ?: return
            socket.use {
                while (open) {
                    val json = JSONObject()
                        .put("deckard", 1).put("host", name).put("system", game.systemId).put("title", game.title)
                        .put("file", game.file.name).put("size", game.size)
                        .put("players", seats.size).put("max", max).put("started", started)
                        .toString().toByteArray()
                    broadcastAddresses().forEach { a -> runCatching { socket.send(DatagramPacket(json, json.size, a, DISCOVERY_PORT)) } }
                    Thread.sleep(1000)
                }
            }
        }

        private fun acceptLoop() {
            val s = server ?: return
            while (open) {
                val socket = runCatching { s.accept() }.getOrNull() ?: break
                Thread({ serveGuest(socket) }, "together-guest").apply { isDaemon = true }.start()
            }
        }

        private fun serveGuest(socket: Socket) {
            var guest: Guest? = null
            try {
                socket.tcpNoDelay = true
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val out = socket.getOutputStream()
                val hello = JSONObject(reader.readLine() ?: return)
                val seat = synchronized(this) {
                    if (started || seats.size >= max) null
                    else ((2..max).first { n -> seats.none { it.seat == n } }).also { n ->
                        seats = (seats + Seat(n, hello.optString("name", tr("Player {0}", n)))).sortedBy { it.seat }
                    }
                }
                if (seat == null) {
                    send(out, JSONObject().put("full", true))
                    socket.close()
                    return
                }
                guest = Guest(socket, out, seat, hello.optString("name"))
                guests.add(guest)
                send(out, JSONObject().put("seat", seat))
                tellSeats()
                onChange()
                while (reader.readLine() != null) { /* a guest only says goodbye by closing */ }
            } catch (_: Exception) {
            } finally {
                guest?.let { g ->
                    guests.remove(g)
                    if (!started) {
                        synchronized(this) { seats = seats.filter { it.seat != g.seat } }
                        tellSeats()
                        onChange()
                    }
                }
                runCatching { socket.close() }
            }
        }

        private fun tellSeats() {
            val list = JSONArray().apply { seats.forEach { put(JSONObject().put("seat", it.seat).put("name", it.name)) } }
            guests.forEach { g -> runCatching { send(g.out, JSONObject().put("seats", list)) } }
        }

        /** Starts everyone: the N64 room first, the host's game, then the others (who wait for the room). */
        fun start() {
            if (started) return
            started = true
            val self = ownAddress()
            RunningGame.close(context)   // another game still open in the player
            when (game.systemId) {
                "n64" -> {
                    room = N64Room(seats.size) { stopRoom() }.also { it.open() }
                    context.startActivity(playerIntent(context, game, app.deckard.player.PlayerActivity.EXTRA_NETPLAY, "127.0.0.1:$N64_PORT:1"))
                    guests.forEach { g -> runCatching { send(g.out, JSONObject().put("start", true).put("port", N64_PORT)) } }
                }
                "psp" -> {
                    context.startActivity(playerIntent(context, game, app.deckard.player.PlayerActivity.EXTRA_ADHOC, "host"))
                    guests.forEach { g -> runCatching { send(g.out, JSONObject().put("start", true).put("adhoc", self ?: "")) } }
                }
            }
            onChange()
            // The lobby's work is done; an N64 room stays up until its game ends.
            Thread.sleep(2000)
            closeLobby()
        }

        private fun closeLobby() {
            open = false
            guests.forEach { runCatching { it.socket.close() } }
            runCatching { server?.close() }
        }

        private fun stopRoom() { room = null }

        /** The host left the lobby before starting. */
        fun close() {
            closeLobby()
            if (!started) room?.close()
        }
    }

    // ---- joining ----

    /** Listens for hosted games on the network; [onRooms] runs on a background thread. */
    class Finder(context: Context, private val onRooms: (List<Room>) -> Unit) {
        private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        private val lock = wifi.createMulticastLock("deckard-together").apply { setReferenceCounted(false) }
        @Volatile private var open = true
        private var socket: DatagramSocket? = null
        private val rooms = LinkedHashMap<String, Room>()

        fun open() {
            runCatching { lock.acquire() }
            Thread({ listen() }, "together-find").apply { isDaemon = true }.start()
        }

        private fun listen() {
            val s = runCatching {
                DatagramSocket(null).apply { reuseAddress = true; broadcast = true; soTimeout = 1000; bind(InetSocketAddress(DISCOVERY_PORT)) }
            }.getOrNull() ?: return
            socket = s
            val buf = ByteArray(2048)
            while (open) {
                val p = DatagramPacket(buf, buf.size)
                val got = runCatching { s.receive(p); true }.getOrDefault(false)
                val now = System.currentTimeMillis()
                var changed = false
                if (got) runCatching {
                    val j = JSONObject(String(p.data, 0, p.length))
                    if (j.optInt("deckard") == 1) {
                        val address = p.address.hostAddress ?: return@runCatching
                        rooms[address] = Room(
                            address, j.optString("host"), j.optString("system"), j.optString("title"),
                            j.optString("file"), j.optLong("size"), j.optInt("players"), j.optInt("max"), j.optBoolean("started"), now,
                        )
                        changed = true
                    }
                }
                if (rooms.values.removeAll { now - it.seen > 4000 }) changed = true
                if (changed) onRooms(rooms.values.toList())
            }
            runCatching { s.close() }
        }

        fun close() {
            open = false
            runCatching { socket?.close() }
            runCatching { lock.release() }
        }
    }

    /**
     * A seat in a host's lobby. [onSeats] gets the lobby's players, [onStart]
     * the host's go (the N64 room's port, or the PSP host's address), [onGone]
     * a lobby that closed or was full. All run on a background thread.
     */
    class Guest(
        private val context: Context, val room: Room,
        private val onSeats: (seat: Int, List<Seat>) -> Unit,
        private val onStart: (JSONObject) -> Unit,
        private val onGone: (String) -> Unit,
    ) {
        private var socket: Socket? = null
        @Volatile private var leaving = false

        fun join() {
            Thread({
                try {
                    val s = Socket()
                    socket = s
                    s.connect(InetSocketAddress(room.address, LOBBY_PORT), 4000)
                    s.tcpNoDelay = true
                    send(s.getOutputStream(), JSONObject().put("name", deviceName(context)))
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    var seat = 0
                    while (true) {
                        val j = JSONObject(reader.readLine() ?: break)
                        when {
                            j.optBoolean("full") -> { onGone(tr("The room is full, or its game has started.")); return@Thread }
                            j.has("seat") -> seat = j.getInt("seat")
                            j.has("seats") -> {
                                val a = j.getJSONArray("seats")
                                onSeats(seat, (0 until a.length()).map { a.getJSONObject(it).let { o -> Seat(o.getInt("seat"), o.getString("name")) } })
                            }
                            j.optBoolean("start") -> { onStart(j.put("yourSeat", seat)); return@Thread }
                        }
                    }
                    if (!leaving) onGone(tr("The host closed the room."))
                } catch (e: Exception) {
                    if (!leaving) onGone(tr("Couldn't reach the host: {0}", e.message ?: tr("no answer")))
                } finally {
                    runCatching { socket?.close() }
                }
            }, "together-join").apply { isDaemon = true }.start()
        }

        fun leave() {
            leaving = true
            runCatching { socket?.close() }
        }
    }

    /** The joiner's copy of the room's game: the same file, else the same size, else the same title. */
    fun findGame(systems: List<SystemGames>, room: Room): Game? {
        val games = systems.filter { it.system.id == room.systemId }.flatMap { it.games }
        return games.firstOrNull { it.file.name == room.file }
            ?: games.firstOrNull { room.size > 0 && it.size == room.size }
            ?: games.firstOrNull { it.title.equals(room.title, ignoreCase = true) }
    }

    /** Waits until the host's N64 room takes connections (its game starts it a moment after the go). */
    fun waitForRoom(address: String, port: Int, timeoutMs: Long = 15_000): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            val ok = runCatching { Socket().use { it.connect(InetSocketAddress(address, port), 1000) }; true }.getOrDefault(false)
            if (ok) return true
            Thread.sleep(300)
        }
        return false
    }

    private fun send(out: OutputStream, j: JSONObject) {
        synchronized(out) {
            out.write((j.toString() + "\n").toByteArray())
            out.flush()
        }
    }

    internal fun log(msg: String) = Log.i(TAG, msg)
}

/**
 * A Mupen64Plus netplay room for Joey64's core, as the host's Deckard runs it:
 * TCP and UDP on [Together.N64_PORT].
 *
 * Inputs are in lockstep with a fixed delay: an input a game sends for count c
 * is every game's input at c + [delay]. The first [delay] inputs of each player
 * are blank. Each game is told so (Joey64's own-plan packet) and places its own
 * inputs at once instead of waiting a round trip. No rollback: the room answers
 * a registration with 1, not 3. [expected] players must register before the
 * registration list goes out (a minute at most).
 */
class N64Room(private val expected: Int, private val delay: Int = 4, private val onEnded: () -> Unit) {
    private val lock = Object()
    private var tcp: ServerSocket? = null
    private var udp: DatagramSocket? = null
    @Volatile private var open = true

    private val regId = LongArray(4)
    private val plugin = IntArray(4)
    private val raw = IntArray(4)
    private val gone = BooleanArray(4)
    private val addr = arrayOfNulls<SocketAddress>(4)
    /** Inputs per player by count: keys << 8 | plugin. */
    private val inputs = Array(4) { HashMap<Long, Long>() }
    private var hostMd5: String? = null
    private var settings: ByteArray? = null
    private val saves = HashMap<String, ByteArray>()
    private var status = 0
    private val syncSeen = HashMap<Long, ByteArray>()
    private var connections = 0
    private var everStarted = false

    fun open() {
        try {
            tcp = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(Together.N64_PORT)) }
            udp = DatagramSocket(null).apply { reuseAddress = true; bind(InetSocketAddress(Together.N64_PORT)) }
        } catch (e: Exception) {
            Together.log("N64 room couldn't open: ${e.message}")
            close()
            return
        }
        Thread({ acceptLoop() }, "n64room-tcp").apply { isDaemon = true }.start()
        Thread({ udpLoop() }, "n64room-udp").apply { isDaemon = true; priority = Thread.MAX_PRIORITY }.start()
        Together.log("N64 room open for $expected players, delay $delay")
    }

    fun close() {
        if (!open) return
        open = false
        runCatching { tcp?.close() }
        runCatching { udp?.close() }
        onEnded()
    }

    private fun acceptLoop() {
        val s = tcp ?: return
        while (open) {
            val c = runCatching { s.accept() }.getOrNull() ?: break
            Thread({ serve(c) }, "n64room-client").apply { isDaemon = true }.start()
        }
    }

    // ---- TCP: the ROM check, seats, settings, saves ----

    private fun serve(socket: Socket) {
        var player = -1
        synchronized(lock) { connections++ }
        try {
            socket.tcpNoDelay = true
            val input = DataInputStream(socket.getInputStream())
            val out = socket.getOutputStream()
            val local = socket.inetAddress.isLoopbackAddress
            while (open) {
                val cmd = input.read()
                if (cmd < 0) break
                when (cmd) {
                    0x40 -> {   // the ROM check: the host's own game (on this device) sets the ROM
                        val md5 = ByteArray(32).also { input.readFully(it) }.toString(Charsets.US_ASCII)
                        val answer = synchronized(lock) {
                            if (local && hostMd5 == null) { hostMd5 = md5; lock.notifyAll() }
                            waitFor(20_000) { hostMd5 != null }
                            if (hostMd5 == md5) 2 else 1
                        }
                        out.write(answer); out.flush()
                    }
                    5 -> {      // register for a player
                        val p = input.read(); val pl = input.read(); val r = input.read()
                        val id = input.readInt().toLong() and 0xFFFFFFFFL
                        val ok = synchronized(lock) {
                            if (p !in 0..3 || (regId[p] != 0L && regId[p] != id)) false
                            else { regId[p] = id; plugin[p] = pl; raw[p] = r; player = p; lock.notifyAll(); true }
                        }
                        out.write(byteArrayOf(if (ok) 1 else 0, delay.toByte())); out.flush()
                    }
                    6 -> {      // the registration list, once everyone is in
                        val data = ByteArray(24)
                        synchronized(lock) {
                            waitFor(60_000) { regId.count { it != 0L } >= expected }
                            for (p in 0..3) {
                                val o = p * 6
                                val id = regId[p]
                                data[o] = (id shr 24).toByte(); data[o + 1] = (id shr 16).toByte()
                                data[o + 2] = (id shr 8).toByte(); data[o + 3] = id.toByte()
                                data[o + 4] = plugin[p].toByte(); data[o + 5] = raw[p].toByte()
                                // the first [delay] inputs: none pressed
                                if (id != 0L) for (c in 0 until delay) inputs[p].putIfAbsent(c.toLong(), plugin[p].toLong())
                            }
                            everStarted = true
                        }
                        out.write(data); out.flush()
                    }
                    3 -> {      // player 1's settings
                        val d = ByteArray(24).also { input.readFully(it) }
                        synchronized(lock) { settings = d; lock.notifyAll() }
                    }
                    4 -> {
                        val d = synchronized(lock) { waitFor(60_000) { settings != null }; settings } ?: ByteArray(24)
                        out.write(d); out.flush()
                    }
                    1 -> {      // player 1's save of one kind
                        val ext = readCString(input)
                        val size = input.readInt()
                        val d = ByteArray(size).also { input.readFully(it) }
                        synchronized(lock) { saves[ext] = d; lock.notifyAll() }
                    }
                    2 -> {
                        val ext = readCString(input)
                        val d = synchronized(lock) { waitFor(60_000) { saves.containsKey(ext) }; saves[ext] }
                        if (d != null) { out.write(d); out.flush() } else break
                    }
                    7 -> {      // leaving
                        input.readInt()
                        break
                    }
                    0x42 -> { out.write(0); out.flush() }   // rollback's window: none (not offered)
                    else -> { Together.log("N64 room: unknown command $cmd"); break }
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket.close() }
            val last = synchronized(lock) {
                if (player >= 0 && everStarted) { gone[player] = true; status = status or (1 shl (player + 1)) }
                connections--
                everStarted && connections <= 0
            }
            if (last) close()
        }
    }

    private fun readCString(input: DataInputStream): String {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b <= 0) break
            sb.append(b.toChar())
        }
        return sb.toString()
    }

    /** Waits on [lock] (held) until [ok] or the time is up. */
    private inline fun waitFor(ms: Long, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!ok() && open) {
            val left = end - System.currentTimeMillis()
            if (left <= 0) return
            lock.wait(left)
        }
    }

    // ---- UDP: inputs ----

    private fun udpLoop() {
        val s = udp ?: return
        val buf = ByteArray(1500)
        while (open) {
            val p = DatagramPacket(buf, buf.size)
            if (runCatching { s.receive(p) }.isFailure) break
            val d = p.data
            val n = p.length
            if (n < 1) continue
            runCatching {
                when (d[0].toInt()) {
                    0 -> if (n >= 11) {         // an input
                        val pl = d[1].toInt()
                        if (pl in 0..3) {
                            val count = r32(d, 2)
                            put(pl, count, r32(d, 6), d[10].toInt() and 0xFF)
                            plan(s, p.socketAddress, pl, count)
                            gratuitous(s, pl, count + delay)
                        }
                    }
                    8 -> if (n >= 3) {          // several inputs (resent)
                        val pl = d[1].toInt()
                        val k = d[2].toInt() and 0xFF
                        if (pl in 0..3 && n >= 3 + k * 9) for (i in 0 until k) {
                            val o = 3 + i * 9
                            put(pl, r32(d, o), r32(d, o + 4), d[o + 8].toInt() and 0xFF)
                        }
                    }
                    2 -> if (n >= 12) {         // a request for a player's inputs
                        val pl = d[1].toInt()
                        val id = r32(d, 2)
                        val from = r32(d, 6)
                        synchronized(lock) { for (q in 0..3) if (regId[q] == id && id != 0L) addr[q] = p.socketAddress }
                        if (pl in 0..3) answer(s, p.socketAddress, pl, from)
                    }
                    4 -> if (n >= 5) {          // the desync check
                        val vi = r32(d, 1)
                        val body = d.copyOfRange(5, n)
                        synchronized(lock) {
                            val seen = syncSeen[vi]
                            if (seen == null) {
                                syncSeen[vi] = body
                                if (syncSeen.size > 20) syncSeen.keys.minOrNull()?.let { syncSeen.remove(it) }
                            } else if (!seen.contentEquals(body)) {
                                status = status or 1
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    private fun put(p: Int, count: Long, keys: Long, plugin: Int) {
        synchronized(lock) { inputs[p].putIfAbsent((count + delay) and 0xFFFFFFFFL, (keys shl 8) or plugin.toLong()) }
    }

    /** Tells a game where its own inputs go: [delay] counts later, with no changes (Joey64's own-plan packet). */
    private fun plan(s: DatagramSocket, to: SocketAddress, p: Int, count: Long) {
        val out = ByteArray(12)
        out[0] = 9; out[1] = p.toByte()
        w32(out, 2, 0)
        out[6] = delay.toByte()
        w32(out, 7, count + 100_000)
        out[11] = 0
        runCatching { s.send(DatagramPacket(out, out.size, to)) }
    }

    /** Sends a new input to the other games at once, before they ask. */
    private fun gratuitous(s: DatagramSocket, p: Int, slot: Long) {
        val (st, value, targets) = synchronized(lock) {
            Triple(status, inputs[p][slot], (0..3).filter { it != p && addr[it] != null }.map { addr[it]!! })
        }
        value ?: return
        val out = ByteArray(14)
        out[0] = 3; out[1] = p.toByte(); out[2] = st.toByte(); out[3] = 0; out[4] = 1
        w32(out, 5, slot); w32(out, 9, value shr 8); out[13] = (value and 0xFF).toByte()
        targets.forEach { runCatching { s.send(DatagramPacket(out, out.size, it)) } }
    }

    /** A player's inputs from [from] on, as many as are here (none is an answer too: the room is alive). */
    private fun answer(s: DatagramSocket, to: SocketAddress, p: Int, from: Long) {
        val out = ByteArray(5 + 60 * 9)
        var k = 0
        val st: Int
        synchronized(lock) {
            st = status
            var c = from
            while (k < 60) {
                var v = inputs[p][c]
                if (v == null && gone[p]) { v = plugin[p].toLong(); inputs[p][c] = v }   // a player who left: nothing pressed
                if (v == null) break
                val o = 5 + k * 9
                w32(out, o, c); w32(out, o + 4, v shr 8); out[o + 8] = (v and 0xFF).toByte()
                k++; c = (c + 1) and 0xFFFFFFFFL
            }
            // what every game has used is no longer needed
            if (inputs[p].size > 2000) inputs[p].keys.removeAll { it < from - 600 }
        }
        out[0] = 1; out[1] = p.toByte(); out[2] = st.toByte(); out[3] = 0; out[4] = k.toByte()
        runCatching { s.send(DatagramPacket(out, 5 + k * 9, to)) }
    }

    private fun r32(d: ByteArray, o: Int): Long =
        ((d[o].toLong() and 0xFF) shl 24) or ((d[o + 1].toLong() and 0xFF) shl 16) or
            ((d[o + 2].toLong() and 0xFF) shl 8) or (d[o + 3].toLong() and 0xFF)

    private fun w32(d: ByteArray, o: Int, v: Long) {
        d[o] = (v shr 24).toByte(); d[o + 1] = (v shr 16).toByte(); d[o + 2] = (v shr 8).toByte(); d[o + 3] = v.toByte()
    }
}
