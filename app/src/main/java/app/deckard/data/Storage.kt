package app.deckard.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import app.deckard.tr
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** File access: "All files access", folder picks, ES-DE detection. */
object Storage {

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    /** Opens Android's "All files access" page for Deckard (or the general list if that fails). */
    fun requestAllFilesAccess(context: Context) {
        val own = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        val general = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
        runCatching { context.startActivity(own) }.onFailure { runCatching { context.startActivity(general) } }
    }

    /**
     * Whether the storage [path] is on (null: the internal one) can be read yet.
     * When the device starts, Deckard, as the home app, is up about a second
     * before Android has shared storage ready, and SD cards can take longer.
     */
    fun ready(path: String?): Boolean {
        val internal = Environment.getExternalStorageDirectory()
        val volume = when {
            path == null || path.startsWith("/storage/emulated/") -> internal
            path.startsWith("/storage/") -> File("/storage/" + path.removePrefix("/storage/").substringBefore('/'))
            else -> return true   // Deckard's own files
        }
        // The apps' own folders (Deckard's covers) come last, just before Android calls it mounted.
        if (volume == internal && Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) return false
        return volume.list()?.isNotEmpty() == true
    }

    /** Waits until [path]'s storage is [ready], or a minute at most (a card that isn't in). Off the main thread. */
    suspend fun awaitReady(path: String?) {
        withTimeoutOrNull(60_000) { while (!ready(path)) delay(200) }
    }

    /** Internal storage plus any SD cards: /storage/emulated/0, /storage/XXXX-XXXX. */
    fun volumes(): List<File> {
        val list = mutableListOf(Environment.getExternalStorageDirectory())
        File("/storage").listFiles()?.filter { it.isDirectory && it.name != "emulated" && it.name != "self" && it.canRead() }
            ?.sortedBy { it.name }?.let { list += it }
        return list
    }

    /**
     * Turns a folder picked with Android's folder picker into a file path:
     * "primary:ROMs" is internal storage, "1234-ABCD:ROMs" an SD card.
     */
    fun treeUriToPath(uri: Uri): String? {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
        val volume = docId.substringBefore(':')
        val rel = docId.substringAfter(':', "")
        val base = if (volume.equals("primary", ignoreCase = true)) Environment.getExternalStorageDirectory().path
        else "/storage/$volume"
        return if (rel.isEmpty()) base else "$base/$rel"
    }

    /** Shortens a path for display: "/storage/emulated/0/ROMs" → "Internal › ROMs". */
    fun pretty(path: String): String {
        val internal = Environment.getExternalStorageDirectory().path
        return when {
            path == internal -> tr("Internal storage")
            path.startsWith("$internal/") -> tr("Internal › ") + path.removePrefix("$internal/").replace("/", " › ")
            path.startsWith("/storage/") -> {
                val rest = path.removePrefix("/storage/")
                "SD card › " + rest.substringAfter('/', "").replace("/", " › ").ifEmpty { rest }
            }
            else -> path
        }
    }

    /** What we found of an ES-DE install. */
    data class EsDe(
        val home: File,
        /** ROM folder from ES-DE's settings, when it exists. */
        val romDir: String?,
        /** downloaded_media, when it exists and has something in it. */
        val mediaDir: String?,
        val gamelistsDir: String?,
        val collectionsDir: String?,
    )

    /**
     * Looks for ES-DE's folder (ES-DE/ on internal storage or an SD card) and
     * reads its ROM and media folders from settings/es_settings.xml.
     */
    fun findEsDe(): EsDe? {
        val home = volumes().map { File(it, "ES-DE") }.firstOrNull { it.isDirectory } ?: return null
        val settings = File(home, "settings/es_settings.xml").takeIf { it.isFile }?.readTextOrNull().orEmpty()
        fun setting(name: String) = Regex("""<string\s+name="$name"\s+value="([^"]*)"""").find(settings)?.groupValues?.get(1)
            ?.replace("%ESPATH%", home.path)?.replace("~", Environment.getExternalStorageDirectory().path)
            ?.trimEnd('/')?.takeIf { it.isNotBlank() }
        val romDir = setting("ROMDirectory")?.takeIf { File(it).isDirectory }
        val media = (setting("MediaDirectory") ?: File(home, "downloaded_media").path)
            .takeIf { File(it).listFiles()?.isNotEmpty() == true }
        return EsDe(
            home = home,
            romDir = romDir,
            mediaDir = media,
            gamelistsDir = File(home, "gamelists").takeIf { it.isDirectory }?.path,
            collectionsDir = File(home, "collections").takeIf { it.isDirectory }?.path,
        )
    }

    /**
     * Likely ROM folders: ES-DE's, then common names at the top of each
     * storage volume. Shared storage ignores case, so the real folder name
     * is taken from its parent's listing and each folder is offered once.
     * Only folders with at least one system that has games are offered.
     */
    fun suggestRomFolders(esde: EsDe?): List<String> {
        val names = listOf("roms", "emulation/roms", "games")
        val found = linkedMapOf<String, String>()   // lowercase path → real path
        fun add(path: String) { found.putIfAbsent(path.lowercase().trimEnd('/'), path.trimEnd('/')) }
        esde?.romDir?.let { add(realPath(File(it))) }
        volumes().forEach { v ->
            names.forEach { n ->
                var dir: File? = v
                n.split('/').forEach { part ->
                    dir = dir?.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(part, ignoreCase = true) }
                }
                dir?.let { add(it.path) }
            }
        }
        return found.values.filter { systemFolderCount(it) > 0 }
    }

    /** [f] with each part spelled as it is on disk (shared storage ignores case). */
    private fun realPath(f: File): String {
        val parent = f.parentFile ?: return f.path
        val name = parent.listFiles()?.firstOrNull { it.name.equals(f.name, ignoreCase = true) }?.name ?: f.name
        return File(realPath(parent), name).path
    }

    /**
     * How many subfolders of [path] are known systems with at least one game
     * file in them (one level deep, so it stays quick). ES-DE creates empty
     * folders for every system, so plain folders don't count.
     */
    fun systemFolderCount(path: String): Int =
        File(path).listFiles()?.count { dir ->
            if (!dir.isDirectory) return@count false
            val sys = Systems.forFolder(dir.name) ?: return@count false
            dir.listFiles()?.any { f ->
                (f.isFile && f.extension.lowercase() in sys.exts) ||
                    (f.isDirectory && !f.name.startsWith(".") && f.listFiles()?.any { it.isFile && it.extension.lowercase() in sys.exts } == true)
            } == true
        } ?: 0
}

/**
 * The emulator ES-DE uses per system, when it was changed there
 * (<alternativeEmulator><label>FCEUmm</label> at the top of each
 * gamelist.xml). Labels look like "FCEUmm" (RetroArch core) or
 * "DuckStation (Standalone)".
 */
fun esDeEmulatorChoices(gamelistsDir: String?): Map<String, String> {
    val dir = gamelistsDir?.let { File(it) } ?: return emptyMap()
    val label = Regex("""<alternativeEmulator>\s*<label>([^<]+)</label>""")
    return dir.listFiles()?.mapNotNull { sys ->
        val xml = File(sys, "gamelist.xml").takeIf { it.isFile } ?: return@mapNotNull null
        val head = runCatching { xml.bufferedReader().use { r -> CharArray(2048).let { b -> String(b, 0, maxOf(0, r.read(b))) } } }.getOrNull()
            ?: return@mapNotNull null
        label.find(head)?.groupValues?.get(1)?.trim()?.let { sys.name to it }
    }?.toMap().orEmpty()
}

private fun File.readTextOrNull(): String? = runCatching { readText() }.getOrNull()
