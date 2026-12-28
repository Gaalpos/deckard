package app.deckard.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * The built-in player's line to RetroAchievements (the "connect" API that
 * emulators use, at retroachievements.org/dorequest.php), with an offline
 * mode for casual play in the spirit of RAOfflineProxy:
 *
 *  - Online, requests go straight through, and what's needed to start a
 *    game again later (sign-in, the game's achievements, your unlocks) is
 *    kept in Deckard's private files.
 *  - Offline, those come from the cache; casual unlocks are written to a
 *    queue and answered as accepted, and sent with their real unlock time
 *    the next time there's a connection. Hardcore never runs offline.
 *
 * Deckard always introduces itself as Deckard (User-Agent), never as
 * another emulator; RetroAchievements decides what it accepts from it.
 */
class RaConnect(context: Context) {
    private val dir = File(context.filesDir, "ra").apply { mkdirs() }
    private val queueFile = File(dir, "queue.json")
    private val lockFile = File(dir, ".lock")
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val appVersion = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "dev"

    /** "rcheevos/x.y", added by the player once its library is loaded. */
    var clientClause: String? = null

    val userAgent: String
        get() = "Deckard/$appVersion (Android ${Build.VERSION.RELEASE})" + (clientClause?.let { " $it" } ?: "")

    /** The ROM the player has open, to know later which one a game's kept achievements are for. */
    var romPath: String? = null

    /** The answer to one request. [status] < 0: no answer (no connection). */
    class Reply(val status: Int, val body: String?)

    fun online(): Boolean = runCatching {
        val caps = connectivity?.getNetworkCapabilities(connectivity.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)   // can't tell: try, and let the requests find out

    // ---- sign-in ----

    /**
     * Trades a password for the token the player uses (login2). The password
     * is sent once, over HTTPS, and never stored.
     */
    suspend fun login(user: String, password: String): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val r = post(DOREQUEST, "r=login2&u=${enc(user)}&p=${enc(password)}")
            if (r.status < 0) throw IOException(tr("Can't reach RetroAchievements. Check the Wi-Fi and try again."))
            val j = r.body?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: throw IOException(tr("RetroAchievements answered {0}. Try again in a moment.", r.status))
            if (!j.optBoolean("Success")) throw IOException(j.optString("Error").ifBlank { tr("Couldn't sign in.") })
            val name = j.optString("User").ifBlank { user }
            val token = j.optString("Token").takeIf { it.isNotBlank() } ?: throw IOException(tr("RetroAchievements sent no token."))
            cache("login_${name.lowercase()}", r.body)
            name to token
        }
    }

    // ---- the player's requests ----

    /** Answers one of rc_client's requests: online when possible, else from the cache and queue. */
    fun request(url: String, postData: String?): Reply {
        val p = params(postData ?: url.substringAfter('?', ""))
        val api = p["r"].orEmpty()
        val user = p["u"].orEmpty().lowercase()
        val hardcore = p["h"] == "1"

        if (api == "awardachievement" && !hardcore) return award(url, postData, p)

        val reply = post(url, postData)
        val ok = reply.status in 200..299 && reply.body != null
        if (ok) {
            val key = cacheKey(api, user, p)
            if (key != null && runCatching { JSONObject(reply.body!!).optBoolean("Success") }.getOrDefault(false)) {
                cache(key, reply.body)
                if (api == "achievementsets") p["m"]?.let { m -> romPath?.let { noteRom(m, it) } }
                if (api == "startsession") lastGame = p["g"]
            }
            return reply
        }
        if (!offline(reply)) return reply

        // No connection: what can be answered without one.
        return when (api) {
            "ping" -> Reply(200, """{"Success":true}""")
            "login2", "achievementsets", "gameid", "patch" ->
                cacheKey(api, user, p)?.let(::cached)?.let { Reply(200, it) } ?: reply
            "startsession" -> {
                if (hardcore) return reply   // hardcore needs the server
                val g = p["g"].orEmpty()
                val body = cacheKey(api, user, p)?.let(::cached) ?: return reply
                lastGame = g
                Reply(200, withQueued(body, user))
            }
            else -> reply   // rc_client retries what it needs to
        }
    }

    private var lastGame: String? = null

    /** A casual unlock: written down first, so a lost connection or a closed player never loses it. */
    private fun award(url: String, postData: String?, p: Map<String, String>): Reply {
        val user = p["u"].orEmpty()
        val id = p["a"]?.toIntOrNull() ?: return post(url, postData)
        val entry = JSONObject().put("u", user).put("a", id).put("m", p["m"].orEmpty())
            .put("g", lastGame.orEmpty()).put("t", System.currentTimeMillis())
        enqueue(entry)
        val reply = post(url, postData)
        if (offline(reply)) {
            // Accepted for now; sent later with its unlock time.
            return Reply(200, """{"Success":true,"AchievementID":$id}""")
        }
        dequeue(user, id)
        if (reply.body != null && runCatching { JSONObject(reply.body).optBoolean("Success") }.getOrDefault(false)) {
            rememberUnlock(user, id)
        }
        return reply
    }

    /** Sends queued casual unlocks for [user]; returns how many are still waiting. */
    fun flush(user: String, token: String): Int {
        val pending = queue().filter { it.optString("u").equals(user, ignoreCase = true) }
        for (e in pending) {
            val id = e.getInt("a")
            val name = e.optString("u")   // as rcheevos sent it: the signature depends on it
            val seconds = ((System.currentTimeMillis() - e.getLong("t")) / 1000).coerceAtLeast(1)
            val m = e.optString("m")
            // Same request and signature rcheevos builds for a delayed unlock (rc_api_init_award_achievement_request).
            val v = md5("$id$name" + "0" + "$id$seconds")
            val body = buildString {
                append("r=awardachievement&u=${enc(name)}&t=${enc(token)}&a=$id&h=0")
                if (m.isNotBlank()) append("&m=${enc(m)}")
                append("&o=$seconds&v=$v")
            }
            val reply = post(DOREQUEST, body)
            if (offline(reply)) break
            // Sent, or refused for good (the server says why): either way it leaves the queue.
            dequeue(user, id)
            if (reply.body != null && runCatching { JSONObject(reply.body).optBoolean("Success") }.getOrDefault(false)) {
                rememberUnlock(user.lowercase(), id, e.optString("g").ifBlank { null })
            }
        }
        return waiting(user)
    }

    fun waiting(user: String): Int = queue().count { it.optString("u").equals(user, ignoreCase = true) }

    /** Signing out: the queue and cache belong to the account. */
    fun forget() {
        dir.listFiles()?.forEach { it.delete() }
    }

    // ---- filling the cache ahead of time ----

    /**
     * Makes sure the game with ROM hash [hash] can start offline: its
     * achievements (fetched again after a week) and its RA game id, or null
     * when RetroAchievements doesn't know the hash or can't be reached.
     * The same request rcheevos sends at a game's start, without starting a
     * session, so the site doesn't show the game as being played. [path] is
     * the ROM's, for [offlineGames].
     */
    fun cacheGame(user: String, token: String, hash: String, path: String): Int? {
        noteRom(hash, path)
        val key = "achievementsets_${safe(hash)}"
        val file = File(dir, "$key.json")
        val unknown = File(dir, "$UNKNOWN${safe(hash)}.txt")
        fun old(f: File) = !f.isFile || System.currentTimeMillis() - f.lastModified() > 7L * 24 * 3600 * 1000
        if (old(file) && old(unknown)) {
            val r = post(DOREQUEST, "r=achievementsets&u=${enc(user)}&t=${enc(token)}&m=${enc(hash)}")
            if (r.status in 200..299 && r.body != null &&
                runCatching { JSONObject(r.body).optBoolean("Success") }.getOrDefault(false)) {
                cache(key, r.body)
                unknown.delete()
            }
            // Not a ROM RetroAchievements knows: asked again in a week.
            else if (runCatching { JSONObject(r.body.orEmpty()).optString("Code") }.getOrNull() == "not_found") {
                runCatching { unknown.writeText("") }
            }
        }
        return cached(key)?.let { runCatching { JSONObject(it).optInt("GameId") }.getOrNull() }?.takeIf { it in 1 until UNSUPPORTED }
    }

    /** Whether RetroAchievements has said what the ROM with [hash] is, or that it doesn't know it. */
    fun answered(hash: String) = File(dir, "$SETS${safe(hash)}.json").isFile || File(dir, "$UNKNOWN${safe(hash)}.txt").isFile

    /**
     * The session an offline start answers with for [gameId]: [unlocks] and
     * [hardcore] (achievement id → unlock time, seconds), from the web API,
     * added to what's cached, plus the server's own entries (like its
     * unknown-emulator warning) from the last real session.
     */
    fun cacheSession(user: String, gameId: Int, hash: String, unlocks: Map<Int, Long>, hardcore: Map<Int, Long>) {
        val key = "session_${safe(user.lowercase())}_$gameId"
        runCatching {
            val old = cached(key)?.let { JSONObject(it) }
            fun read(name: String): MutableMap<Int, Long> {
                val a = old?.optJSONArray(name) ?: return mutableMapOf()
                return (0 until a.length()).map { a.getJSONObject(it) }.associate { it.optInt("ID") to it.optLong("When") }.toMutableMap()
            }
            val hard = read("HardcoreUnlocks").apply { putAll(hardcore) }
            val soft = read("Unlocks").apply { putAll(unlocks) }
            // Earned in hardcore counts for both; the server lists it once.
            hard.keys.forEach { soft.remove(it) }
            fun arr(m: Map<Int, Long>) = JSONArray().apply { m.forEach { (id, t) -> put(JSONObject().put("ID", id).put("When", t)) } }
            val now = System.currentTimeMillis() / 1000
            // A first session: the server marks its unknown-emulator warning as unlocked, so it never pops.
            if (old == null) achievementIds(hash).filter { it >= 101_000_000 }.forEach { soft.putIfAbsent(it, now) }
            val j = JSONObject().put("Success", true).put("ServerNow", now)
                .put("HardcoreUnlocks", arr(hard)).put("Unlocks", arr(soft))
            cache(key, j.toString())
        }
    }

    /** A ROM RetroAchievements was asked about; its answer is kept on the device. */
    class KeptGame(
        val hash: String,
        /** 0: RetroAchievements doesn't know this ROM. From [UNSUPPORTED] up: it does, but its achievements aren't for it. */
        val id: Int,
        val title: String, val consoleId: Int, val iconUrl: String?,
        /** The ROM's path; null when it was kept before Deckard wrote it down. */
        val path: String?,
        val total: Int, val earned: Int, val waiting: Int,
        /** Everything an offline start asks for is here. */
        val ready: Boolean,
    )

    /** What's kept for [user], read from the same files an offline start uses. */
    fun offlineGames(user: String): List<KeptGame> {
        val login = File(dir, "login_${user.lowercase()}.json").isFile
        val queued = queue().filter { it.optString("u").equals(user, ignoreCase = true) }.groupBy({ it.optString("g") }, { it.optInt("a") })
        fun rom(hash: String) = File(dir, "rom_$hash.txt").takeIf { it.isFile }?.readText()
        val unknown = dir.listFiles { f -> f.name.startsWith(UNKNOWN) }.orEmpty().map { f ->
            val hash = f.name.removePrefix(UNKNOWN).removeSuffix(".txt")
            KeptGame(hash, 0, "", 0, null, rom(hash), 0, 0, 0, false)
        }
        return unknown + dir.listFiles { f -> f.name.startsWith(SETS) && f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching {
                val hash = f.name.removePrefix(SETS).removeSuffix(".json")
                val j = JSONObject(f.readText())
                val id = j.optInt("GameId")
                val ids = officialIds(j)
                val session = cached("session_${safe(user.lowercase())}_$id")?.let { JSONObject(it) }
                val waiting = queued["$id"].orEmpty().filter { it in ids }.toSet()
                val earned = listOf("Unlocks", "HardcoreUnlocks").flatMap { n ->
                    val a = session?.optJSONArray(n) ?: JSONArray()
                    (0 until a.length()).map { a.getJSONObject(it).optInt("ID") }
                }.filter { it in ids }.toSet() + waiting
                KeptGame(
                    hash, id, j.optString("Title"), j.optInt("ConsoleId"), j.optString("ImageIconUrl").ifBlank { null },
                    rom(hash),
                    ids.size, earned.size, waiting.size, login && id in 1 until UNSUPPORTED && session != null && ids.isNotEmpty(),
                )
            }.getOrNull()
        }
    }

    /** The published achievements in an answer: not the unofficial ones, nor the server's own warnings. */
    private fun officialIds(j: JSONObject): Set<Int> {
        val sets = j.optJSONArray("Sets") ?: return emptySet()
        return (0 until sets.length()).flatMap { i ->
            val a = sets.getJSONObject(i).optJSONArray("Achievements") ?: JSONArray()
            (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optInt("Flags", 3) == 3 }.map { it.optInt("ID") }
        }.filter { it in 1 until 101_000_000 }.toSet()
    }

    private fun noteRom(hash: String, path: String) {
        runCatching {
            val f = File(dir, "rom_${safe(hash)}.txt")
            if (!f.isFile || f.readText() != path) f.writeText(path)
        }
    }

    /** Every achievement id in the cached sets for ROM hash [hash]. */
    private fun achievementIds(hash: String): List<Int> = cached("achievementsets_${safe(hash)}")
        ?.let { runCatching { JSONObject(it) }.getOrNull() }?.let { j ->
            val sets = j.optJSONArray("Sets") ?: return@let emptyList()
            (0 until sets.length()).flatMap { i ->
                val a = sets.getJSONObject(i).optJSONArray("Achievements") ?: return@flatMap emptyList<Int>()
                (0 until a.length()).map { a.getJSONObject(it).optInt("ID") }
            }
        }.orEmpty()

    // ---- cache ----

    private fun cacheKey(api: String, user: String, p: Map<String, String>): String? = when (api) {
        "login2" -> "login_$user"
        "achievementsets", "gameid" -> p["m"]?.let { "${api}_${safe(it)}" }
        "patch" -> p["g"]?.let { "patch_${safe(it)}" }
        "startsession" -> p["g"]?.let { "session_${safe(user)}_${safe(it)}" }
        else -> null
    }

    private fun cache(key: String, body: String?) {
        if (body == null) return
        runCatching {
            val tmp = File(dir, "$key.json.tmp")
            tmp.writeText(body)
            tmp.renameTo(File(dir, "$key.json"))
        }
    }

    private fun cached(key: String): String? = File(dir, "$key.json").takeIf { it.isFile }?.readText()

    /** A cached session's unlocks plus the ones still in the queue, so they don't fire again. */
    private fun withQueued(body: String, user: String): String = runCatching {
        val j = JSONObject(body)
        val unlocks = j.optJSONArray("Unlocks") ?: JSONArray().also { j.put("Unlocks", it) }
        val have = (0 until unlocks.length()).map { unlocks.getJSONObject(it).optInt("ID") }.toSet()
        queue().filter { it.optString("u").equals(user, ignoreCase = true) && it.getInt("a") !in have }.forEach {
            unlocks.put(JSONObject().put("ID", it.getInt("a")).put("When", it.getLong("t") / 1000))
        }
        j.put("ServerNow", System.currentTimeMillis() / 1000)
        j.toString()
    }.getOrDefault(body)

    /** An unlock the server took: add it to the cached session, for the next offline start. */
    private fun rememberUnlock(user: String, id: Int, game: String? = lastGame) {
        val g = game ?: return
        val key = "session_${safe(user.lowercase())}_${safe(g)}"
        val body = cached(key) ?: return
        runCatching {
            val j = JSONObject(body)
            val unlocks = j.optJSONArray("Unlocks") ?: JSONArray().also { j.put("Unlocks", it) }
            if ((0 until unlocks.length()).none { unlocks.getJSONObject(it).optInt("ID") == id }) {
                unlocks.put(JSONObject().put("ID", id).put("When", System.currentTimeMillis() / 1000))
                cache(key, j.toString())
            }
        }
    }

    // ---- queue (shared by both processes, so under a file lock) ----

    private fun <T> locked(block: () -> T): T =
        RandomAccessFile(lockFile, "rw").channel.use { ch -> ch.lock().use { block() } }

    private fun queue(): List<JSONObject> = locked { readQueue() }

    private fun readQueue(): List<JSONObject> = runCatching {
        val a = JSONArray(queueFile.readText())
        (0 until a.length()).map { a.getJSONObject(it) }
    }.getOrDefault(emptyList())

    private fun writeQueue(list: List<JSONObject>) {
        val tmp = File(dir, "queue.json.tmp")
        tmp.writeText(JSONArray(list).toString())
        tmp.renameTo(queueFile)
    }

    private fun enqueue(e: JSONObject) = locked {
        val list = readQueue().filterNot { it.optString("u").equals(e.optString("u"), true) && it.optInt("a") == e.optInt("a") }
        writeQueue(list + e)
    }

    private fun dequeue(user: String, id: Int) = locked {
        writeQueue(readQueue().filterNot { it.optString("u").equals(user, true) && it.optInt("a") == id })
    }

    // ---- HTTP ----

    private fun post(url: String, body: String?): Reply = try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", userAgent)
        if (body != null) {
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = conn.responseCode
            val text = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }
            Reply(code, text)
        } finally {
            conn.disconnect()
        }
    } catch (e: IOException) {
        Reply(-1, null)
    }

    /** No connection, or the server is down for now (worth trying again later). */
    private fun offline(r: Reply) = r.status < 0 || r.status >= 500 || r.status == 429

    companion object {
        const val DOREQUEST = "https://retroachievements.org/dorequest.php"
        private const val SETS = "achievementsets_"
        private const val UNKNOWN = "unknown_"
        /** The site's made-up game ids for versions its achievements don't work with, aren't tested with, or need a patch for. */
        const val UNSUPPORTED = 1_000_000_000

        private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9_.-]"), "_")

        private fun md5(s: String): String =
            MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        private fun params(q: String): Map<String, String> = q.split('&').mapNotNull {
            val k = it.substringBefore('=', "")
            if (k.isEmpty()) null else k to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
        }.toMap()
    }
}
