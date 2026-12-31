package app.deckard.data

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Process
import app.deckard.player.PlayerActivity
import org.json.JSONObject
import java.io.File

/**
 * The game open in the built-in player, for Deckard's own screens: it waits
 * there while Deckard is used, and the side menu's first item goes back to
 * it. The player runs in a process of its own, so it leaves a note in a file;
 * the note counts only while that process lives.
 */
object RunningGame {
    data class Info(val pid: Int, val path: String, val title: String, val systemId: String, val core: String)

    private fun file(c: Context) = File(c.filesDir, "player-now")

    /** The player has a game running. */
    fun note(c: Context, path: String, title: String, systemId: String, core: String) {
        runCatching {
            file(c).writeText(
                JSONObject().put("pid", Process.myPid()).put("path", path).put("title", title).put("system", systemId).put("core", core).toString(),
            )
        }
    }

    /** The player is closing. */
    fun clear(c: Context) { file(c).delete(); frontFile(c).delete() }

    private fun frontFile(c: Context) = File(c.filesDir, "player-front")

    /** The player's side: the game is on the screen, or was left. */
    fun noteFront(c: Context, front: Boolean) {
        runCatching { if (front) frontFile(c).writeText(Process.myPid().toString()) else frontFile(c).delete() }
    }

    /** A game is on the screen, in front of whatever else is open. */
    fun inFront(c: Context): Boolean {
        val pid = runCatching { frontFile(c).readText().trim().toInt() }.getOrNull() ?: return false
        return alive(c, pid)
    }

    fun current(c: Context): Info? {
        val o = runCatching { JSONObject(file(c).readText()) }.getOrNull() ?: return null
        val info = Info(o.optInt("pid"), o.optString("path"), o.optString("title"), o.optString("system"), o.optString("core"))
        return info.takeIf { alive(c, it.pid) }
    }

    /** Asked of Android: in a release build one of an app's processes can't see another in /proc. */
    private fun alive(c: Context, pid: Int): Boolean = pid > 0 &&
        c.getSystemService(ActivityManager::class.java)?.runningAppProcesses.orEmpty()
            .any { it.pid == pid && it.processName == c.packageName + ":player" }

    /** Back to the game; [panel]: with its quick settings open. */
    fun show(c: Context, panel: Boolean = false) = send(c, if (panel) PlayerActivity.EXTRA_PANEL else PlayerActivity.EXTRA_RESUME)

    private fun send(c: Context, extra: String): Boolean = runCatching {
        c.startActivity(
            Intent(c, PlayerActivity::class.java).putExtra(extra, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            ActivityOptions.makeCustomAnimation(c, 0, 0).toBundle(),
        )
    }.isSuccess

    /**
     * Closes the open game, as its Quit does (its save and its place are kept), and waits
     * until its process is gone: another game needs a fresh one. Not for the main thread.
     */
    fun close(c: Context) {
        val pid = current(c)?.pid ?: return
        send(c, PlayerActivity.EXTRA_CLOSE)
        val until = System.currentTimeMillis() + 5_000
        while (alive(c, pid) && System.currentTimeMillis() < until) Thread.sleep(40)
        if (alive(c, pid)) { Process.killProcess(pid); Thread.sleep(200) }
        clear(c)
    }
}
