package app.deckard.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Sync around play: Syncthing runs while Deckard (or a game started from
 * it) is on screen, so saves go out as soon as you're done, and goes back
 * to its own run conditions a while after that instead of running all day.
 */
object SyncAround {
    /** After leaving Deckard for something else. */
    private const val IDLE_MS = 5 * 60_000L
    /** After starting a game: long enough for a session; coming back to Deckard resets it. */
    private const val PLAYING_MS = 3 * 60 * 60_000L

    fun onShown(context: Context) {
        cancel(context)
        SyncthingApp.start(context)
    }

    fun onHidden(context: Context, playing: Boolean) {
        if (!SyncthingApp.installed(context)) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + if (playing) PLAYING_MS else IDLE_MS, pending(context))
    }

    /** Sync around play turned off: hand Syncthing back now. */
    fun stop(context: Context) {
        cancel(context)
        SyncthingApp.follow(context)
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context))
    }

    private fun pending(context: Context) = PendingIntent.getBroadcast(
        context, 0, Intent(context, SyncFollowReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** The delayed hand-back (see [SyncAround]). */
class SyncFollowReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = SyncthingApp.follow(context)
}
