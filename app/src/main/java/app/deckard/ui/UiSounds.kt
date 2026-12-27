package app.deckard.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import app.deckard.R
import app.deckard.tr

/** Deckard's interface sounds (made by tools/make_sounds.py). */
enum class SoundPack(val label: String, val about: String) {
    Off(tr("Off"), tr("No sounds")),
    Classic(tr("Classic"), tr("Soft, clean ticks and chimes")),
    Futuristic(tr("Futuristic"), tr("Glassy sci-fi blips and sweeps")),
    Robotic(tr("Robotic"), tr("Bit-crushed beeps and servo whirs")),
    Arcade(tr("Arcade"), tr("8-bit chiptune blips and a power-up")),
    Noir("Neon Noir", tr("Blade Runner-inspired: warm synth brass, long echoes, rain")),
    Fairy(tr("Fairy"), tr("Tiny bells, sparkle dust and glittering runs")),
    Princess(tr("Princess"), tr("A music box, harp plucks and a gentle royal fanfare")),
    Flowers(tr("Flowers"), tr("A soft kalimba, a breathy flute and a breeze that blooms")),
    Frog(tr("Frog"), tr("A pond at dusk: ribbits, tiny peepers, water drops and a splash"));
}

/** What a sound is for; the order matches each pack's list. */
enum class UiSound { Move, Select, Back, Menu, Launch }

/** Plays the chosen pack's sounds. Loaded once per pack; volume 0–1 on top of the media volume. */
object UiSounds {
    private val files: Map<SoundPack, List<Int>> = mapOf(
        SoundPack.Classic to listOf(R.raw.ui_classic_move, R.raw.ui_classic_select, R.raw.ui_classic_back, R.raw.ui_classic_menu, R.raw.ui_classic_launch),
        SoundPack.Futuristic to listOf(R.raw.ui_futuristic_move, R.raw.ui_futuristic_select, R.raw.ui_futuristic_back, R.raw.ui_futuristic_menu, R.raw.ui_futuristic_launch),
        SoundPack.Robotic to listOf(R.raw.ui_robotic_move, R.raw.ui_robotic_select, R.raw.ui_robotic_back, R.raw.ui_robotic_menu, R.raw.ui_robotic_launch),
        SoundPack.Arcade to listOf(R.raw.ui_arcade_move, R.raw.ui_arcade_select, R.raw.ui_arcade_back, R.raw.ui_arcade_menu, R.raw.ui_arcade_launch),
        SoundPack.Noir to listOf(R.raw.ui_noir_move, R.raw.ui_noir_select, R.raw.ui_noir_back, R.raw.ui_noir_menu, R.raw.ui_noir_launch),
        SoundPack.Fairy to listOf(R.raw.ui_fairy_move, R.raw.ui_fairy_select, R.raw.ui_fairy_back, R.raw.ui_fairy_menu, R.raw.ui_fairy_launch),
        SoundPack.Princess to listOf(R.raw.ui_princess_move, R.raw.ui_princess_select, R.raw.ui_princess_back, R.raw.ui_princess_menu, R.raw.ui_princess_launch),
        SoundPack.Flowers to listOf(R.raw.ui_flowers_move, R.raw.ui_flowers_select, R.raw.ui_flowers_back, R.raw.ui_flowers_menu, R.raw.ui_flowers_launch),
        SoundPack.Frog to listOf(R.raw.ui_frog_move, R.raw.ui_frog_select, R.raw.ui_frog_back, R.raw.ui_frog_menu, R.raw.ui_frog_launch),
    )

    private var pool: SoundPool? = null
    private var ids: List<Int> = emptyList()
    private var loaded = mutableSetOf<Int>()
    private var pack = SoundPack.Off
    private var volume = 0.5f
    private var lastMove = 0L

    /** Played once it has loaded: a newly picked pack's sample. */
    private var preview: UiSound? = null

    fun use(context: Context, p: SoundPack, vol: Float, sample: UiSound? = null) {
        volume = vol
        if (p == pack) { sample?.let { play(it) }; return }
        preview = sample
        pack = p
        pool?.release()
        pool = null
        ids = emptyList()
        loaded = mutableSetOf()
        val res = files[p] ?: return
        val sp = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        val done = loaded
        sp.setOnLoadCompleteListener { pool, id, status ->
            if (status != 0) return@setOnLoadCompleteListener
            done += id
            val want = preview
            if (want != null && ids.getOrNull(want.ordinal) == id) {
                preview = null
                pool.play(id, volume, volume, 1, 0, 1f)
            }
        }
        ids = res.map { sp.load(context.applicationContext, it, 1) }
        pool = sp
    }

    fun play(s: UiSound) {
        val sp = pool ?: return
        val id = ids.getOrNull(s.ordinal) ?: return
        if (id !in loaded || volume <= 0f) return
        // Held D-pad repeats: no more than one move sound every 70 ms.
        if (s == UiSound.Move) {
            val now = SystemClock.uptimeMillis()
            if (now - lastMove < 70) return
            lastMove = now
        }
        sp.play(id, volume, volume, 1, 0, 1f)
    }
}
