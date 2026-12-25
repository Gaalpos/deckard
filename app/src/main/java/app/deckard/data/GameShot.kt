package app.deckard.data

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.SurfaceView
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The game's picture as it was left, so Deckard's side menu (another activity, in
 * another process) opens over the game like the player's own menus. Handed over as raw
 * pixels in a cache file: quicker than any image format, and it lives for a moment only.
 */
object GameShot {
    private fun file(c: Context) = File(c.cacheDir, "game-shot")
    private fun shownFile(c: Context) = File(c.cacheDir, "game-shot-shown")

    /** Deckard's side: the picture is on the screen. */
    fun noteShown(c: Context) { runCatching { shownFile(c).writeText("") } }

    /** The player's side: whether it is, once. */
    fun takeShown(c: Context): Boolean = shownFile(c).delete()

    /** The player's side: waits a moment for that. False: it isn't (Deckard wasn't open under the game, or something else was opened). */
    fun waitShown(c: Context): Boolean {
        val until = android.os.SystemClock.uptimeMillis() + 250
        while (android.os.SystemClock.uptimeMillis() < until) {
            if (shownFile(c).delete()) return true
            Thread.sleep(4)
        }
        return false
    }

    /** The player's side, just before it leaves the screen. Waits for the copy, a frame or two; without one there's no picture. */
    fun take(c: Context, view: SurfaceView) {
        file(c).delete()
        shownFile(c).delete()
        runCatching {
            if (view.width <= 0 || view.height <= 0 || !view.holder.surface.isValid) return
            if (app.deckard.player.Native.steady()) Thread.sleep(40)   // not one of the black frames
            val shot = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val thread = HandlerThread("game-shot").apply { start() }
            val done = CountDownLatch(1)
            var ok = false
            PixelCopy.request(view, shot, { ok = it == PixelCopy.SUCCESS; done.countDown() }, Handler(thread.looper))
            val copied = done.await(150, TimeUnit.MILLISECONDS) && ok
            thread.quitSafely()
            if (!copied) return
            val pixels = ByteBuffer.allocateDirect(8 + shot.byteCount)
            pixels.putInt(shot.width).putInt(shot.height)
            shot.copyPixelsToBuffer(pixels)
            pixels.flip()
            val part = File(file(c).path + ".part")
            RandomAccessFile(part, "rw").use { f ->
                f.setLength(0)
                while (pixels.hasRemaining()) f.channel.write(pixels)
            }
            part.renameTo(file(c))
        }
    }

    /** Deckard's side: the picture just taken, once. */
    fun read(c: Context): Bitmap? {
        val f = file(c)
        val shot = runCatching {
            if (!f.isFile || System.currentTimeMillis() - f.lastModified() > 5_000) return@runCatching null
            RandomAccessFile(f, "r").use { r ->
                val pixels = r.channel.map(FileChannel.MapMode.READ_ONLY, 0, r.length())
                val w = pixels.int
                val h = pixels.int
                if (w !in 1..8192 || h !in 1..8192 || pixels.remaining() != w * h * 4) return@use null
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels); setHasAlpha(false) }
            }
        }.getOrNull()
        f.delete()
        return shot
    }
}
