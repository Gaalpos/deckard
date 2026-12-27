package app.deckard.data

import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A signed-in RetroAchievements user, as shown in setup and Settings. */
data class RaProfile(val user: String, val points: Int, val avatarUrl: String?)

/**
 * Checks a RetroAchievements username and Web API key with the Web API
 * (https://api-docs.retroachievements.org). The details page uses the
 * same key later.
 */
object RaAccount {
    suspend fun verify(user: String, key: String): Result<RaProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val q = "u=${enc(user)}&y=${enc(key)}"
            val conn = URL("https://retroachievements.org/API/API_GetUserProfile.php?$q").openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "Deckard/0.1")
            try {
                when (conn.responseCode) {
                    401, 403 -> throw IOException(tr("That username and Web API key don't match."))
                    in 200..299 -> Unit
                    else -> throw IOException(tr("RetroAchievements answered {0}. Try again in a moment.", conn.responseCode))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val j = runCatching { JSONObject(body) }.getOrNull()
                    ?: throw IOException(tr("That username and Web API key don't match."))
                val name = j.optString("User").takeIf { it.isNotBlank() }
                    ?: throw IOException(tr("No RetroAchievements user called \"{0}\".", user))
                RaProfile(
                    user = name,
                    points = j.optInt("TotalPoints"),
                    avatarUrl = j.optString("UserPic").takeIf { it.isNotBlank() }?.let { "https://media.retroachievements.org$it" },
                )
            } finally {
                conn.disconnect()
            }
        }.recoverCatching { e ->
            throw if (e is java.net.UnknownHostException || e is java.net.SocketTimeoutException)
                IOException(tr("Can't reach RetroAchievements. Check the Wi-Fi and try again."))
            else e
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
