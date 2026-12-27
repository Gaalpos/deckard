package app.deckard.data

import app.deckard.tr
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/** Reads .7z archives (cpp/sevenzip.cpp). Each throws an IOException whose message is one of [GameArchive.message]'s words. */
private object SevenZip {
    init {
        System.loadLibrary("deckard_player")
    }

    /** "<size>/<path inside>" for each file. */
    @JvmStatic external fun list(path: String): Array<String>
    @JvmStatic external fun extract(path: String, index: Int, to: String)
    @JvmStatic external fun read(path: String, index: Int): ByteArray
}

/** A game kept in a .zip or .7z: finding it inside, and unpacking it. */
object GameArchive {
    /** The game inside an archive: its file name and its size, unpacked. */
    class Inside internal constructor(
        val name: String, val size: Long,
        internal val write: (File) -> Unit, internal val bytes: () -> ByteArray,
    )

    private val notGames = setOf("txt", "nfo", "diz", "jpg", "png", "xml", "pdf")

    fun isArchive(file: File) = file.extension.lowercase() in setOf("zip", "7z")

    /** The game in [file]: the largest file that isn't a text or image; null when there's none. */
    fun find(file: File): Inside? {
        val all = if (file.extension.lowercase() == "7z") {
            SevenZip.list(file.path).mapIndexed { i, s ->
                Inside(s.substringAfter('/'), s.substringBefore('/').toLong(),
                    { SevenZip.extract(file.path, i, it.path) }, { SevenZip.read(file.path, i) })
            }
        } else ZipFile(file).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory }.map { e ->
                Inside(e.name, e.size,
                    { to -> ZipFile(file).use { z -> z.getInputStream(e).use { i -> to.outputStream().use { i.copyTo(it) } } } },
                    { ZipFile(file).use { z -> z.getInputStream(e).use { it.readBytes() } } })
            }.toList()
        }
        return all.filter { it.name.substringAfterLast('.').lowercase() !in notGames }.maxByOrNull { it.size }
    }

    /** Unpacks [game] into [dir], emptied first. */
    fun unpack(game: Inside, dir: File): File {
        dir.deleteRecursively()
        dir.mkdirs()
        if (game.size > dir.usableSpace) throw IOException("space")
        val out = File(dir, game.name.substringAfterLast('/').substringAfterLast('\\'))
        try {
            game.write(out)
        } catch (e: Throwable) {
            out.delete()
            throw e
        }
        return out
    }

    /** Why [file] couldn't be unpacked, for people. */
    fun message(file: File, why: Throwable): String {
        val kind = "." + file.extension.lowercase()
        return when (why.message) {
            "damaged" -> tr("This {0} is damaged or incomplete. Copy the game to the device again.", kind)
            "unsupported" -> tr("This {0} is packed in a way Deckard can't read. Pack the game again with 7-Zip's normal settings, or as a .zip.", kind)
            "password" -> tr("This {0} has a password. Deckard can only open archives without one.", kind)
            "memory" -> tr("This {0} needs too much memory to unpack. Unpack it on a computer, or pack it again as a .zip.", kind)
            "space" -> tr("There isn't enough free space on the device to unpack this game.")
            else -> tr("Couldn't open the {0}: {1}", kind, why.message ?: why.javaClass.simpleName)
        }
    }
}
