package app.deckard.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Syncthing-Fork (com.github.catfriend1.syncthingfork), the companion that
 * syncs saves between devices. Deckard talks to it two ways:
 *
 *  - Broadcasts START (run now, whatever its run conditions say) and FOLLOW
 *    (back to its own run conditions). Syncthing-Fork only obeys them with
 *    Settings → Behaviour → Service Control by Broadcast turned on.
 *  - Its local REST API (127.0.0.1:8384) with the API key you copy from its
 *    web GUI, for folder status and rescans. Without a key there's no status.
 */
object SyncthingApp {
    const val PACKAGE = "com.github.catfriend1.syncthingfork"
    const val GET_URL = "https://f-droid.org/packages/com.github.catfriend1.syncthingfork/"

    fun version(context: Context): String? = try {
        context.packageManager.getPackageInfo(PACKAGE, 0).versionName ?: "?"
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun installed(context: Context) = version(context) != null

    fun open(context: Context): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(PACKAGE) ?: return false
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }

    fun openStore(context: Context) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GET_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Run now, whatever Syncthing's own run conditions say. */
    fun start(context: Context) = send(context, "start")

    /** Back to Syncthing's own run conditions (Wi-Fi only, charging, and so on). */
    fun follow(context: Context) = send(context, "follow")

    private fun send(context: Context, action: String) {
        if (!installed(context)) return
        // Reaches it even after it was force-stopped (Android skips stopped apps otherwise).
        context.sendBroadcast(
            Intent("$PACKAGE.action.${action.uppercase()}").setPackage(PACKAGE).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES),
        )
    }
}

/** A folder Syncthing shares. */
data class SyncFolder(val id: String, val label: String, val path: String, val paused: Boolean)

/** Where a folder stands. [state]: idle, scanning, syncing, sync-preparing, error, … */
data class SyncStatus(val state: String, val needBytes: Long, val globalBytes: Long, val error: String?) {
    val upToDate get() = state == "idle" && needBytes == 0L
    val percent: Int get() = if (globalBytes <= 0) 100 else (100 - needBytes * 100 / globalBytes).toInt().coerceIn(0, 100)
}

/** Syncthing's REST API on this device. */
class SyncthingApi(private val apiKey: String) {
    private var base: String? = null

    /** Checks the key; finds whether the GUI speaks HTTPS (Syncthing-Fork's default) or HTTP. */
    suspend fun connect(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            var lastError: IOException? = null
            for (b in listOf("https://127.0.0.1:8384", "http://127.0.0.1:8384")) {
                try {
                    val (code, _) = call("GET", "$b/rest/system/ping")
                    when (code) {
                        200 -> { base = b; return@runCatching }
                        401, 403 -> throw IOException(tr("Syncthing doesn't accept that API key."))
                    }
                } catch (e: IOException) {
                    if (e.message?.contains("API key") == true) throw e
                    lastError = e
                }
            }
            throw IOException(tr("Syncthing isn't running. Open Syncthing-Fork and try again."), lastError)
        }
    }

    suspend fun folders(): List<SyncFolder> = get("/rest/config/folders") { body ->
        val a = JSONArray(body)
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            SyncFolder(it.optString("id"), it.optString("label").ifBlank { it.optString("id") }, it.optString("path"), it.optBoolean("paused"))
        }
    }

    suspend fun status(folderId: String): SyncStatus = get("/rest/db/status?folder=${enc(folderId)}") { body ->
        val j = JSONObject(body)
        SyncStatus(
            state = j.optString("state"),
            needBytes = j.optLong("needBytes"),
            globalBytes = j.optLong("globalBytes"),
            error = j.optString("error").ifBlank { null },
        )
    }

    /** Device names by the 7-character short id Syncthing puts in conflict file names. */
    suspend fun deviceNames(): Map<String, String> = get("/rest/config/devices") { body ->
        val a = JSONArray(body)
        (0 until a.length()).map { a.getJSONObject(it) }.associate {
            it.optString("deviceID").take(7) to it.optString("name").ifBlank { it.optString("deviceID").take(7) }
        }
    }

    /** Looks for changes in a folder now, instead of at the next periodic scan. */
    suspend fun scan(folderId: String) = withContext(Dispatchers.IO) {
        runCatching { call("POST", "${ensureBase()}/rest/db/scan?folder=${enc(folderId)}") }
    }

    private suspend fun <T> get(path: String, parse: (String) -> T): T = withContext(Dispatchers.IO) {
        val (code, body) = call("GET", ensureBase() + path)
        if (code !in 200..299 || body == null) throw IOException(tr("Syncthing answered {0}.", code))
        parse(body)
    }

    private fun ensureBase(): String = base ?: throw IOException(tr("Not connected to Syncthing."))

    private fun call(method: String, url: String): Pair<Int, String?> {
        val conn = URL(url).openConnection() as HttpURLConnection
        if (conn is HttpsURLConnection) localTls(conn)
        conn.requestMethod = method
        conn.connectTimeout = 3_000
        conn.readTimeout = 8_000
        conn.setRequestProperty("X-API-Key", apiKey)
        try {
            val code = conn.responseCode
            val body = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }
            return code to body
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")

    companion object {
        /**
         * Syncthing's GUI on this device uses a self-signed certificate. These
         * connections only ever go to 127.0.0.1, so it's accepted there and
         * nowhere else.
         */
        @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager", "BadHostnameVerifier")
        private fun localTls(conn: HttpsURLConnection) {
            require(conn.url.host == "127.0.0.1")
            val trustLocal = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(trustLocal), null) }
            conn.sslSocketFactory = ctx.socketFactory
            conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { host, _ -> host == "127.0.0.1" }
        }
    }
}
