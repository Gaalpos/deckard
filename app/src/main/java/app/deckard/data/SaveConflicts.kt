package app.deckard.data

import app.deckard.tr
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** One version of a save: the file in use, or a copy Syncthing kept from another device. */
data class SaveVersion(
    val file: File,
    val modified: Long,
    val size: Long,
    /** Syncthing's short id of the device that made it (from the file name); null for the file in use. */
    val device: String?,
)

/**
 * Two or more versions of one save file. When two devices change the same
 * save before syncing, Syncthing keeps the newer one under the real name
 * and the other as `<name>.sync-conflict-<date>-<time>-<device>.<ext>`.
 */
data class SaveConflict(val current: File, val others: List<SaveVersion>) {
    /** "Save" for cartridge saves, "Save state" for states. */
    val kind: String
        get() = current.extension.lowercase().let { if (it.startsWith("state") || it == "ach") tr("Save state") else tr("Save") }

    val versions: List<SaveVersion>
        get() = listOf(SaveVersion(current, current.lastModified(), current.length(), null)).filter { current.isFile } + others
}

object SaveConflicts {
    private val pattern = Regex("""^(.*)\.sync-conflict-(\d{8})-(\d{6})-([A-Z0-9]{7})(\.[^/]*)?$""")
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")

    private val storage = File("/storage/emulated/0")

    /** Where emulators keep saves: Deckard's player, and RetroArch's default folders. */
    fun roots(): List<File> = listOf(
        File(storage, "Deckard/saves"), File(storage, "Deckard/states"),
        File(storage, "RetroArch/saves"), File(storage, "RetroArch/states"),
    ).filter { it.isDirectory }

    /** Every conflict in [roots] (a few levels deep: RetroArch can sort by core and game folder). */
    fun all(): List<SaveConflict> = group(roots().flatMap { scan(it, 3) })

    /** The conflicts for one game: files named after its ROM (e.g. "Advance Wars.srm", "Advance Wars.state1"). */
    fun forGame(game: Game): List<SaveConflict> = all().filter { it.current.nameWithoutExtension.substringBefore(".state").removeSuffix("." + app.deckard.player.BuiltInCores.wideds.id) == game.baseName }

    /**
     * Keeps [keep] under the save's real name. The other versions go to
     * Deckard/backups/<now>/ (not deleted), and the conflict copies leave the
     * synced folder, so the choice reaches the other devices.
     */
    fun resolve(conflict: SaveConflict, keep: File): Result<Unit> = runCatching {
        val backup = File(storage, "Deckard/backups/" + LocalDateTime.now().format(stamp)).apply { mkdirs() }
        val current = conflict.current
        if (keep != current) {
            if (current.isFile) moveTo(current, File(backup, current.name))
            if (!keep.renameTo(current)) {
                keep.copyTo(current, overwrite = true)
                keep.delete()
            }
        }
        conflict.others.map { it.file }.filter { it != keep && it.exists() }.forEach { moveTo(it, File(backup, it.name)) }
    }

    private fun moveTo(from: File, to: File) {
        if (!from.renameTo(to)) {
            from.copyTo(to, overwrite = true)
            from.delete()
        }
    }

    private fun scan(dir: File, depth: Int): List<Pair<File, SaveVersion>> {
        val out = mutableListOf<Pair<File, SaveVersion>>()
        dir.listFiles()?.forEach { f ->
            if (f.isDirectory) {
                if (depth > 0) out += scan(f, depth - 1)
            } else {
                val m = pattern.matchEntire(f.name) ?: return@forEach
                if (m.groupValues[5].endsWith(".pic")) return@forEach   // a save state's picture: nothing to choose
                val original = File(f.parentFile, m.groupValues[1] + m.groupValues[5])
                // Syncthing keeps each version's own modification time: when that device saved it.
                out += original to SaveVersion(f, f.lastModified(), f.length(), m.groupValues[4])
            }
        }
        return out
    }

    private fun group(found: List<Pair<File, SaveVersion>>): List<SaveConflict> =
        found.groupBy({ it.first.path }, { it.second }).map { (path, versions) ->
            SaveConflict(File(path), versions.sortedByDescending { it.modified })
        }.sortedBy { it.current.name.lowercase() }
}
