package app.deckard.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.deckard.player.BuiltInCores
import app.deckard.Lang
import app.deckard.tr
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** One save a game can go back to: a save state, or the game's own (in-game) save. */
data class GameSave(val file: File, val state: Boolean, val label: String, val from: String, val inUse: Boolean = false) {
    /** "Dec 19, 8:45 PM · Deckard" */
    val about: String get() = GameSaves.date(file.lastModified()) + " · " + from
}

/** One of a game's places for a save state (from 1); [at] is null while it's empty. */
data class StateSlot(val number: Int, val file: File, val at: Long?)

/**
 * The saves found for a game in the built-in player: its save states and where
 * it was left, the save in use, the copies in Deckard/backups, and saves other
 * emulators keep under the game's name. Whatever a chosen save replaces goes
 * to Deckard/backups, never away.
 */
object GameSaves {
    private val storage = File("/storage/emulated/0")
    private val backups = File(storage, "Deckard/backups")
    private val stamp = DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
    private val shown = DateTimeFormatter.ofPattern(tr("MMM d, h:mm a"), Lang.locale)
    private val shownYear = DateTimeFormatter.ofPattern(tr("MMM d yyyy, h:mm a"), Lang.locale)
    private const val MAX_IMPORT = 256L * 1024 * 1024

    fun sram(system: String, base: String) = File(BuiltInCores.saveDir(system), "$base.srm")
    const val SLOTS = 5
    private const val TWICE = 10_000L
    /** What goes with a state: the achievements' progress, the disc that was in, its picture (not an image's name, or the gallery shows it). */
    private val parts = listOf("", ".ach", ".disc", ".pic")

    /** Slot 1 is the name from when there was only one (up to 0.53). */
    private fun slotName(base: String, slot: Int) = if (slot == 1) "$base.state" else "$base.state$slot"
    fun state(system: String, base: String, slot: Int = 1) = File(BuiltInCores.stateDir(system), slotName(base, slot))
    /** The state the last save over a slot replaced. */
    private fun replaced(system: String, base: String, slot: Int) = File(state(system, base, slot).path + "-undo")
    fun picture(state: File) = File(state.path + ".pic")
    private fun isState(f: File) = f.isFile && f.length() > 0 && !ofPackedGame(f)

    fun slots(system: String, base: String): List<StateSlot> = (1..SLOTS).map { n ->
        val f = state(system, base, n)
        StateSlot(n, f, if (isState(f)) f.lastModified() else null)
    }

    /** The slot whose last save can be undone, with the state that would come back: one for each game. */
    fun undoable(system: String, base: String): StateSlot? = (1..SLOTS).firstNotNullOfOrNull { n ->
        replaced(system, base, n).takeIf(::isState)?.let { StateSlot(n, it, it.lastModified()) }
    }

    /** A state with what goes with it, to another name; what was there goes. */
    private fun move(from: File, to: File): Boolean {
        if (!from.renameTo(to)) return false
        parts.drop(1).forEach { p ->
            val part = File(from.path + p)
            if (!part.isFile || !part.renameTo(File(to.path + p))) File(to.path + p).delete()
        }
        return true
    }

    private fun drop(state: File) = parts.forEach { File(state.path + it).delete() }

    /** [save] writes a state to the path it's given; once it's whole it goes in [slot], and the one there is kept for [undo]. */
    fun saveIn(system: String, base: String, slot: Int, save: (String) -> Boolean): Boolean {
        val to = state(system, base, slot)
        val new = File(to.path + "-new")
        if (!save(new.path)) { drop(new); return false }
        // Saved twice in a row by mistake: what the first one replaced is still what undo should bring back.
        val again = isState(replaced(system, base, slot)) && System.currentTimeMillis() - to.lastModified() in 0..TWICE
        if (isState(to) && !again) {
            if (!move(to, replaced(system, base, slot))) { drop(new); return false }
            (1..SLOTS).filter { it != slot }.forEach { drop(replaced(system, base, it)) }
        }
        if (move(new, to)) return true
        if (!to.isFile) move(replaced(system, base, slot), to)
        drop(new)
        return false
    }

    /** Changes places between a slot's state and the one its last save replaced: again, and they change back. */
    fun undo(system: String, base: String, slot: Int): Boolean {
        val now = state(system, base, slot)
        val before = replaced(system, base, slot)
        if (!isState(before)) return false
        if (!now.isFile) return move(before, now)
        val aside = File(now.path + "-new")
        if (!move(now, aside)) return false
        if (!move(before, now)) { move(aside, now); return false }
        return move(aside, before)
    }

    fun resumeState(system: String, base: String) = File(BuiltInCores.stateDir(system), "$base.resume.state")

    fun date(millis: Long): String {
        val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return t.format(if (t.year == LocalDateTime.now().year) shown else shownYear)
    }

    /**
     * A state from when Deckard gave Mesen-S a .7z as it was (up to 0.50): the archive's own bytes
     * running as if they were the game. Mesen-S writes the name of the file it was given after
     * "MSS", two numbers, forty letters and a zero; the other emulators refused a .7z.
     */
    fun ofPackedGame(state: File): Boolean = runCatching {
        java.io.RandomAccessFile(state, "r").use { f ->
            val head = ByteArray(0x38)
            f.readFully(head)
            if (String(head, 0, 3, Charsets.ISO_8859_1) != "MSS") return false
            val length = java.nio.ByteBuffer.wrap(head).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(0x34)
            if (length !in 1..1024) return false
            val name = ByteArray(length)
            f.readFully(name)
            String(name, Charsets.UTF_8).endsWith(".7z", ignoreCase = true)
        }
    }.getOrDefault(false)

    /** Every save of [rom]'s that [core] can use, newest first within states and in-game saves. Reads folders: not for the main thread. */
    fun list(rom: File, system: String, core: String?): List<GameSave> {
        val base = rom.nameWithoutExtension
        val states = BuiltInCores.stateName(core, base)
        val inUse = sram(system, base)
        val out = mutableListOf<GameSave>()
        fun add(f: File, state: Boolean, label: String, from: String, inUse: Boolean = false) {
            if (f.isFile && f.length() > 0 && out.none { it.file == f } && !(state && ofPackedGame(f))) out += GameSave(f, state, label, from, inUse)
        }
        for (n in 1..SLOTS) {
            add(state(system, states, n), true, tr("Slot {0}", n), "Deckard")
            add(replaced(system, states, n), true, tr("Slot {0}, the one it replaced", n), "Deckard")
        }
        add(resumeState(system, states), true, tr("Where you left off"), "Deckard")
        add(inUse, false, tr("In-game save"), tr("in use"), inUse = true)
        backups.listFiles()?.filter { it.isDirectory }?.forEach { d ->
            // Folders made here say the system; the ones from a sync conflict don't.
            val of = File(d, ".system").takeIf { it.isFile }?.readText()?.trim()
            if (of != null && of != system) return@forEach
            for (n in 1..SLOTS) add(File(d, slotName(states, n)), true, tr("Slot {0}", n), "backup")
            add(File(d, "$states.resume.state"), true, tr("Where you left off"), "backup")
            add(File(d, "$base.srm"), false, tr("In-game save"), "backup")
        }
        // A Neo Geo Pocket's .flash is what RetroArch keeps, and the same thing as Deckard's .srm.
        for (ext in listOf("srm", "sav") + if (system == "ngp" || system == "ngpc") listOf("flash") else emptyList()) {
            add(File(rom.parentFile, "$base.$ext"), false, tr("In-game save"), tr("next to the game"))
            retroArch(File(storage, "RetroArch/saves"), "$base.$ext", 3).forEach { add(it, false, tr("In-game save"), "RetroArch") }
        }
        return out.sortedWith(compareBy<GameSave> { !it.state }.thenByDescending { it.inUse }.thenByDescending { it.file.lastModified() })
    }

    private fun retroArch(dir: File, name: String, depth: Int): List<File> {
        val here = File(dir, name).takeIf { it.isFile }
        val below = if (depth == 0) emptyList() else dir.listFiles()?.filter { it.isDirectory }.orEmpty().flatMap { retroArch(it, name, depth - 1) }
        return listOfNotNull(here) + below
    }

    /** Copies what's there now of [files] to a new folder in Deckard/backups; false when one couldn't be. */
    fun backUp(system: String, files: List<File>): Boolean = runCatching {
        val there = files.filter { it.isFile && it.length() > 0 }
        if (there.isEmpty()) return true
        var dir = File(backups, LocalDateTime.now().format(stamp))
        while (dir.exists()) dir = File(backups, dir.name + "b")
        check(dir.mkdirs())
        File(dir, ".system").writeText(system)
        there.forEach { f -> File(dir, f.name).let { f.copyTo(it); it.setLastModified(f.lastModified()) } }
    }.isSuccess

    /**
     * [save] becomes the in-game save of the game named [base], for its next start: the one it
     * replaces and the place it was left at (which would come back over it) go to the backups.
     */
    fun use(save: File, system: String, base: String): Boolean {
        val to = sram(system, base)
        // On either emulator, where the system has two.
        val resumes = listOf(base, BuiltInCores.stateName(BuiltInCores.wideds.id, base)).map { resumeState(system, it) }
        if (!backUp(system, listOfNotNull(to.takeIf { it != save }) + resumes)) return false
        return runCatching {
            if (save != to) {
                to.parentFile?.mkdirs()
                val part = File(to.path + ".part")
                save.copyTo(part, overwrite = true)
                check(part.renameTo(to))
            }
            resumes.forEach(::drop)
        }.isSuccess
    }

    /** A file picked with Android's file picker, copied where the player can read it; null when it can't be a save. */
    fun import(c: Context, uri: Uri): GameSave? = runCatching {
        var name = "save"
        var size = 0L
        c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) { name = it.getString(0) ?: name; size = it.getLong(1) }
        }
        if (size > MAX_IMPORT) return null
        name = name.replace('/', '_')
        val dir = File(c.cacheDir, "picked-save").apply { deleteRecursively(); mkdirs() }
        val f = File(dir, name)
        c.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        if (f.length() == 0L) return null
        GameSave(f, state = f.extension.lowercase().startsWith("state"), label = name, from = tr("picked by you"))
    }.getOrNull()
}
