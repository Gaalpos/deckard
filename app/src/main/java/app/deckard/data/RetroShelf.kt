package app.deckard.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * retroshelf.org: play sessions from Deckard on the player's retroshelf profile.
 *
 * Linking uses OAuth's device flow: Deckard shows a code, the player approves it on
 * a phone or computer at retroshelf.org/link, and Deckard gets a token. Each game
 * started from Deckard is queued when Deckard is back, and the queue is sent until
 * retroshelf has acknowledged every session (retries are safe: retroshelf drops
 * duplicates by path, start time and length).
 *
 * The token and the link live in their own file, never in a backup.
 */
object RetroShelf {
    /** Deckard's approved client ID (gradle property retroshelfClientId); empty in builds without one. */
    val clientId: String get() = app.deckard.BuildConfig.RETROSHELF_CLIENT_ID
    val available: Boolean get() = clientId.isNotBlank()

    private const val BASE = "https://www.retroshelf.org"
    /** Big ROMs (disc images) aren't hashed: too slow on a handheld; their name and path still match. */
    private const val HASH_LIMIT = 256L * 1024 * 1024
    private const val BATCH = 100

    data class Link(val token: String, val syncClientId: String, val deviceName: String?)

    data class DeviceCode(val deviceCode: String, val userCode: String, val uri: String, val uriComplete: String, val interval: Int, val expiresAt: Long)

    /** One finished play, kept until retroshelf acknowledges it. Times in Unix seconds. */
    data class Session(val path: String, val name: String, val systemId: String, val start: Long, val duration: Long, val hash: String?)

    sealed interface Poll {
        data object Pending : Poll
        data object SlowDown : Poll
        data object Denied : Poll
        data object Expired : Poll
        data class Linked(val link: Link) : Poll
        data class Failed(val message: String) : Poll
    }

    /** retroshelf answered, and said no (as opposed to no connection). */
    class Refused(message: String) : Exception(message)

    /** 401: the player revoked the link (or Deckard's access was suspended), so it's forgotten. */
    class Unlinked : Exception(tr("The link was removed on retroshelf"))

    // ---- stored state ----

    private fun linkFile(c: Context) = File(c.filesDir, "retroshelf.json")
    private fun queueFile(c: Context) = File(c.filesDir, "retroshelf-queue.json")

    fun link(c: Context): Link? = runCatching {
        val j = JSONObject(linkFile(c).readText())
        Link(j.getString("token"), j.getString("syncClientId"), j.optString("device").ifBlank { null })
    }.getOrNull()

    private fun saveLink(c: Context, l: Link?) {
        if (l == null) { linkFile(c).delete(); return }
        linkFile(c).writeText(JSONObject().put("token", l.token).put("syncClientId", l.syncClientId).put("device", l.deviceName ?: "").toString())
    }

    /** The last sync's time (ms) and how it went, for Settings. */
    fun lastSync(c: Context): Pair<Long, String?> = runCatching {
        val j = JSONObject(linkFile(c).readText())
        j.optLong("lastSync") to j.optString("lastError").ifBlank { null }
    }.getOrDefault(0L to null)

    private fun noteSync(c: Context, error: String?) = runCatching {
        val j = JSONObject(linkFile(c).readText())
        j.put("lastSync", System.currentTimeMillis()).put("lastError", error ?: "")
        linkFile(c).writeText(j.toString())
    }

    @Synchronized
    fun queue(c: Context): List<Session> = runCatching {
        val a = JSONArray(queueFile(c).readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Session(o.getString("path"), o.optString("name"), o.optString("system"), o.getLong("start"), o.getLong("duration"), o.optString("hash").ifBlank { null })
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun saveQueue(c: Context, q: List<Session>) {
        val a = JSONArray()
        q.forEach { s ->
            a.put(JSONObject().put("path", s.path).put("name", s.name).put("system", s.systemId)
                .put("start", s.start).put("duration", s.duration).apply { s.hash?.let { put("hash", it) } })
        }
        queueFile(c).writeText(a.toString())
    }

    /** A game that was just played, queued while linked (nothing is kept for later otherwise). */
    suspend fun enqueue(c: Context, game: Game, startMs: Long, seconds: Long) {
        if (link(c) == null || seconds <= 0) return
        val hash = withContext(Dispatchers.IO) { md5(File(game.path)) }
        val s = Session(game.path, game.title, game.systemId, startMs / 1000, seconds, hash)
        synchronized(this) { saveQueue(c, queue(c) + s) }
    }

    private fun md5(f: File): String? = runCatching {
        if (!f.isFile || f.length() > HASH_LIMIT) return null
        val md = MessageDigest.getInstance("MD5")
        f.inputStream().buffered(1 shl 16).use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    // ---- the API ----

    private val clientVersion get() = "Deckard/" + app.deckard.BuildConfig.VERSION_NAME

    private class Reply(val code: Int, val body: JSONObject)

    private fun post(path: String, body: JSONObject, token: String? = null): Reply {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", Artwork.USER_AGENT)
            if (token != null) {
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("X-RetroShelf-Client-Version", clientVersion)
            }
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Reply(code, runCatching { JSONObject(text) }.getOrDefault(JSONObject()))
        } finally {
            c.disconnect()
        }
    }

    private fun Reply.error(): String =
        body.optString("error_description").ifBlank { body.optString("message").ifBlank { body.optString("error").ifBlank { tr("retroshelf answered {0}", code) } } }

    /** Step 1: a code for the player to approve. */
    suspend fun requestCode(): Result<DeviceCode> = withContext(Dispatchers.IO) {
        runCatching {
            val r = post("/api/auth/device/code", JSONObject().put("client_id", clientId))
            if (r.code !in 200..299) throw Refused(r.error())
            val b = r.body
            DeviceCode(
                b.getString("device_code"), b.getString("user_code"),
                b.optString("verification_uri", "https://retroshelf.org/link"),
                b.optString("verification_uri_complete", "https://retroshelf.org/link?user_code=" + b.getString("user_code")),
                b.optInt("interval", 5).coerceAtLeast(1),
                System.currentTimeMillis() + b.optLong("expires_in", 86_400) * 1000,
            )
        }
    }

    /** Step 3 (one poll), and once approved step 4: registering this handheld. */
    suspend fun poll(c: Context, code: DeviceCode): Poll = withContext(Dispatchers.IO) {
        runCatching {
            val r = post(
                "/api/auth/device/token",
                JSONObject().put("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                    .put("device_code", code.deviceCode).put("client_id", clientId),
            )
            if (r.code !in 200..299) {
                return@runCatching when (r.body.optString("error")) {
                    "authorization_pending" -> Poll.Pending
                    "slow_down" -> Poll.SlowDown
                    "access_denied" -> Poll.Denied
                    "expired_token", "invalid_grant" -> Poll.Expired
                    else -> Poll.Failed(r.error())
                }
            }
            val token = r.body.getString("access_token")
            val l = post(
                "/api/syncClient/completeLink",
                JSONObject().put("fingerprint", fingerprint(c)).put("deviceHint", deviceHint())
                    .put("metadata", JSONObject().put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL).put("android", Build.VERSION.RELEASE)),
                token,
            )
            if (l.code !in 200..299) return@runCatching Poll.Failed(l.error())
            val device = l.body.optJSONObject("device")?.let { d ->
                listOfNotNull(d.optString("manufacturer").takeIf { it.isNotBlank() && it != "null" }, d.optString("name").takeIf { it.isNotBlank() && it != "null" })
                    .joinToString(" ").ifBlank { null }
            }
            val link = Link(token, l.body.getString("syncClientId"), device)
            saveLink(c, link)
            Poll.Linked(link)
        }.getOrElse { Poll.Failed(it.message ?: tr("No connection")) }
    }

    /**
     * Sends the queue, 100 at a time, keeping what isn't acknowledged. Returns how
     * many were sent; a 401 forgets the link.
     */
    suspend fun sync(c: Context): Result<Int> = withContext(Dispatchers.IO) {
        val link = link(c) ?: return@withContext Result.success(0)
        runCatching {
            var sent = 0
            while (true) {
                val q = queue(c)
                if (q.isEmpty()) break
                val batch = q.take(BATCH)
                val sessions = JSONArray()
                batch.forEach { s ->
                    sessions.put(JSONObject().put("romPath", s.path).put("duration", s.duration).put("devicePlayedAt", s.start)
                        .apply {
                            if (s.name.isNotBlank()) put("romName", s.name)
                            s.hash?.let { put("romHash", it) }
                            if (s.systemId.isNotBlank()) put("platformHint", s.systemId)
                        })
                }
                val r = post(
                    "/api/syncClient/syncSessions",
                    JSONObject().put("syncClientId", link.syncClientId).put("deviceNow", System.currentTimeMillis() / 1000)
                        .put("hasMore", q.size > batch.size).put("sessions", sessions),
                    link.token,
                )
                if (r.code == 401) { forget(c); throw Unlinked() }
                if (r.code !in 200..299) error(r.error())
                // A 2xx means every session in the batch is stored (resolved retries are left out of results).
                synchronized(this@RetroShelf) { saveQueue(c, queue(c).filterNot { it in batch }) }
                sent += batch.size
            }
            sent
        }.also { r -> if (link(c) != null) noteSync(c, r.exceptionOrNull()?.message) }
    }

    /** Unlink on retroshelf too (best effort), then forget the token here. */
    suspend fun unlink(c: Context) = withContext(Dispatchers.IO) {
        link(c)?.let { l -> runCatching { post("/api/syncClient/unlink", JSONObject().put("syncClientId", l.syncClientId), l.token) } }
        forget(c)
    }

    private fun forget(c: Context) {
        saveLink(c, null)
        saveQueue(c, emptyList())
    }

    /** This unit, across reinstalls: ANDROID_ID (per device and signing key), hashed. */
    @SuppressLint("HardwareIds")
    private fun fingerprint(c: Context): String {
        val id = Settings.Secure.getString(c.contentResolver, Settings.Secure.ANDROID_ID) ?: Build.MODEL
        return MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** The raw hardware name, as Android reports it; retroshelf maps it to a handheld. */
    private fun deviceHint(): String = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})".take(200)
}
