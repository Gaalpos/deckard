package app.deckard.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import app.deckard.R
import app.deckard.tr

/** Where a game's notices show: achievements, save states… */
enum class NoticePlace(val label: String, val bottom: Boolean = false) {
    Top(tr("Top middle")),
    TopLeft(tr("Top left")),
    TopRight(tr("Top right")),
    Bottom(tr("Bottom middle"), bottom = true),
    BottomLeft(tr("Bottom left"), bottom = true),
    BottomRight(tr("Bottom right"), bottom = true),
}

/** What an earned achievement sounds like (made by tools/make_unlock_sounds.py). */
enum class UnlockSound(val label: String, private val file: Int?) {
    Chime(tr("Chime"), R.raw.unlock_chime),
    Bells(tr("Bells"), R.raw.unlock_bells),
    Arcade(tr("Arcade"), R.raw.unlock_arcade),
    Fanfare(tr("Fanfare"), R.raw.unlock_fanfare),
    Off(tr("Off"), null);

    /** Plays it once, over the game's own sound. */
    fun play(c: Context) {
        val res = file ?: return
        ids[this]?.let { pool.play(it, 1f, 1f, 1, 0, 1f); return }
        pool.setOnLoadCompleteListener { p, id, status ->
            if (status != 0) return@setOnLoadCompleteListener
            entries.firstOrNull { loading[it] == id }?.let { ids[it] = id }
            p.play(id, 1f, 1f, 1, 0, 1f)
        }
        loading[this] = pool.load(c.applicationContext, res, 1)
    }

    private companion object {
        val pool: SoundPool by lazy {
            SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            ).build()
        }
        val loading = mutableMapOf<UnlockSound, Int>()
        val ids = mutableMapOf<UnlockSound, Int>()
    }
}
