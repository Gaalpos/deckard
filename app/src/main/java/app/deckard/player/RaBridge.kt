package app.deckard.player

import android.os.Handler
import android.os.Looper
import app.deckard.data.RaConnect
import java.util.concurrent.Executors

/** Something the achievements runtime reported, for the player's popups. */
data class RaEvent(
    val type: Int,
    val id: Int,
    val title: String?,
    val description: String?,
    val badge: String?,
    val extra: String?,
) {
    companion object {
        // rc_client's events (rc_client.h)
        const val UNLOCKED = 1
        const val LEADERBOARD_STARTED = 2
        const val LEADERBOARD_FAILED = 3
        const val LEADERBOARD_SUBMITTED = 4
        const val CHALLENGE_SHOW = 5
        const val CHALLENGE_HIDE = 6
        const val PROGRESS_SHOW = 7
        const val PROGRESS_HIDE = 8
        const val PROGRESS_UPDATE = 9
        const val TRACKER_SHOW = 10
        const val TRACKER_HIDE = 11
        const val TRACKER_UPDATE = 12
        const val GAME_COMPLETED = 15
        const val SERVER_ERROR = 16
        const val DISCONNECTED = 17
        const val RECONNECTED = 18
        // Deckard's own (achievements.cpp)
        const val LOADED = 100
        const val LOAD_FAILED = 101
        const val LOGIN_FAILED = 102
    }
}

/**
 * Where achievements.cpp reaches Kotlin: server requests (answered on a
 * background thread by [RaConnect]) and events (delivered on the main thread).
 */
object RaBridge {
    @Volatile var connect: RaConnect? = null
    @Volatile var listener: ((RaEvent) -> Unit)? = null

    private val net = Executors.newSingleThreadExecutor()   // in order, like the server expects
    private val main = Handler(Looper.getMainLooper())

    /** RC_API_SERVER_RESPONSE_RETRYABLE_CLIENT_ERROR: no answer, rc_client tries again later. */
    private const val NO_ANSWER = -2

    @JvmStatic
    fun request(id: Int, url: String?, post: String?) {
        val c = connect
        if (c == null || url == null) {
            Native.raResponse(id, null, NO_ANSWER)
            return
        }
        net.execute {
            val r = runCatching { c.request(url, post) }.getOrNull()
            if (r == null || r.status < 0) Native.raResponse(id, null, NO_ANSWER)
            else Native.raResponse(id, r.body?.toByteArray(), r.status)
        }
    }

    @JvmStatic
    fun event(type: Int, id: Int, title: String?, description: String?, badge: String?, extra: String?) {
        val e = RaEvent(type, id, title, description, badge, extra)
        main.post { listener?.invoke(e) }
    }
}
