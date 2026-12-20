package app.deckard.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

/**
 * The Screenshot shortcut: the game's picture as it's on the screen (shader
 * and bezel too, without Deckard's messages), as a PNG in Pictures/Deckard,
 * where the gallery finds it.
 */
object Screenshots {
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

    private fun save(c: Context, shot: Bitmap, title: String) {
        // The game's picture can leave see-through pixels behind: what's on the screen has none.
        shot.setHasAlpha(false)
        val name = title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().take(100).ifEmpty { "Game" }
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
