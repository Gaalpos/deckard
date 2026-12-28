package app.deckard.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.core.content.FileProvider
import app.deckard.tr
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

/**
 * The Screenshot shortcut: the game's picture as it's on the screen (shader
 * and bezel too, without Deckard's messages), as a PNG in Pictures/Deckard,
 * where the gallery and Deckard's own Screenshots page find it.
 */
object Screenshots {
    /** One picture: the game's name and when it was taken, as its file's name says. */
    data class Shot(val file: File, val title: String, val taken: String)

    private val named = Regex("""^(.*) (\d{4}-\d{2}-\d{2} \d{2}-\d{2}-\d{2})-\d{3}$""")

    /** Every picture in the folder, newest first. */
    fun all(): List<Shot> = folder.listFiles { f -> f.extension.lowercase() == "png" && f.length() > 0 }.orEmpty()
        .map { f ->
            val m = named.find(f.nameWithoutExtension)
            val at = m?.let { runCatching { SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).parse(it.groupValues[2]) }.getOrNull() } ?: Date(f.lastModified())
            at to Shot(f, m?.groupValues?.get(1) ?: f.nameWithoutExtension, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(at))
        }
        .sortedWith(compareByDescending<Pair<Date, Shot>> { it.first }.thenByDescending { it.second.file.name })
        .map { it.second }

    /** Deletes a picture, from the gallery too. */
    fun delete(c: Context, shot: Shot): Boolean {
        val gone = shot.file.delete()
        if (gone) MediaScannerConnection.scanFile(c.applicationContext, arrayOf(shot.file.path), null, null)
        return gone
    }

    /** Android's own sheet to send a picture to another app. */
    fun share(c: Context, shot: Shot) {
        val uri = FileProvider.getUriForFile(c, c.packageName + ".roms", shot.file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        c.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    private val folder: File
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Deckard")

    /** Copies [view]'s picture now and writes it on [io]; [done] says on the main thread whether it's kept. */
    fun take(c: Context, view: SurfaceView, title: String, io: Executor, done: (Boolean) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        runCatching {
            val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(view, shot, { result ->
                if (result != PixelCopy.SUCCESS) done(false)
                else io.execute {
                    val ok = runCatching { save(c.applicationContext, shot, title) }.isSuccess
                    main.post { done(ok) }
                }
            }, main)
        }.onFailure { done(false) }
    }

    /** A small copy of [view]'s picture now, for a save state; [done] gets it on the main thread, or null. */
    fun small(view: SurfaceView, done: (Bitmap?) -> Unit) {
        runCatching {
            val shot = Bitmap.createBitmap(480, (480L * view.height / view.width).toInt().coerceIn(1, 1080), Bitmap.Config.ARGB_8888)
            PixelCopy.request(view, shot, { done(if (it == PixelCopy.SUCCESS) shot.apply { setHasAlpha(false) } else null) }, Handler(Looper.getMainLooper()))
        }.onFailure { done(null) }
    }

    private fun save(c: Context, shot: Bitmap, title: String) {
        // The game's picture can leave see-through pixels behind: what's on the screen has none.
        shot.setHasAlpha(false)
        val name = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().take(100).ifEmpty { tr("Game") }
        val time = SimpleDateFormat("yyyy-MM-dd HH-mm-ss-SSS", Locale.US).format(Date())
        val dir = folder.apply { mkdirs() }
        val file = File(dir, "$name $time.png")
        try {
            file.outputStream().use { check(shot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        MediaScannerConnection.scanFile(c, arrayOf(file.path), arrayOf("image/png"), null)
    }
}
