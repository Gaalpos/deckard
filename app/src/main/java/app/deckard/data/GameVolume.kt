package app.deckard.data

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import java.io.File

/**
 * A game's own volume, on while the game is on the screen: the usual one is kept in a
 * file and put back when the game leaves, or by Deckard if the game's process ended
 * without a goodbye. Only for the device's own speaker: with headphones (or a TV) the
 * volume stays as it is, so a level meant for the speaker is never put on them.
 */
object GameVolume {
    private fun file(c: Context) = File(c.filesDir, "volume-usual")
    private fun audio(c: Context) = c.getSystemService(AudioManager::class.java)

    private val speakers = setOf(
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE, AudioDeviceInfo.TYPE_TELEPHONY,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_REMOTE_SUBMIX,
    )

    /** Nothing but the device's own speaker is connected. */
    fun onSpeaker(c: Context): Boolean =
        audio(c).getDevices(AudioManager.GET_DEVICES_OUTPUTS).all { it.type in speakers }

    /** The level now, 0..1. */
    fun now(c: Context): Float = audio(c).run {
        val most = getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (most > 0) getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / most else 0f
    }

    private fun set(c: Context, step: Int) = runCatching { audio(c).setStreamVolume(AudioManager.STREAM_MUSIC, step, 0) }

    /** The game's own is on now. */
    fun isOn(c: Context) = file(c).exists()

    /** The usual level put aside, unless one is already. */
    fun keepUsual(c: Context) {
        if (!isOn(c)) runCatching { file(c).writeText("${audio(c).getStreamVolume(AudioManager.STREAM_MUSIC)}") }
    }

    /** [level] (0..1) while the game shows. */
    fun wear(c: Context, level: Float) {
        if (!onSpeaker(c)) return
        keepUsual(c)
        set(c, Math.round(level.coerceIn(0f, 1f) * audio(c).getStreamMaxVolume(AudioManager.STREAM_MUSIC)))
    }

    /** The usual level again; with headphones in, it waits until they're out. */
    fun takeOff(c: Context) {
        if (!isOn(c) || !onSpeaker(c)) return
        runCatching { file(c).readText().trim().toInt() }.getOrNull()?.let { set(c, it) }
        file(c).delete()
    }
}
