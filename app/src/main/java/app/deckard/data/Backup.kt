package app.deckard.data

import android.content.Context
import android.os.Build
import app.deckard.tr
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Backups: one JSON file with Deckard's settings, collections, controls and
 * this device's play history, written to a folder of the user's choosing.
 *
 * Put that folder somewhere Syncthing syncs and it's also how devices share
 * play time: each device writes only its own history, and reads the newest
 * backup of every other device (see [othersIn]), so nothing counts twice.
 *
 * Sign-in keys and tokens are never written: after a restore, RetroAchievements
 * and Syncthing need signing in again.
 */
object Backup {
    const val PREFIX = "deckard-"
    /** 2: lists of words too (the side menu's hidden items); an older Deckard still reads the rest. */
    private const val FORMAT = 2

    /** Prefs left out: secrets, and what belongs to this device or this run. */
    private val skipped = setOf(
        "raKey", "raToken", "syncKey", "deviceId", "sessionPath", "sessionStart", "sessionAwake", "sessionClock",
        "played", "raOfflinePaths",
    )

    /** Files in Deckard's own folder that go in a backup. */
    private val files = listOf("collections.json", "player.json", ProfilePage.FILE)

    /** What a backup file says about itself, read without restoring it. */
    data class Info(val file: File, val deviceId: String, val device: String, val made: Long, val games: Int)

    /**
     * Writes a backup to [dir] and keeps the newest [keep] of this device's;
     * skipped (null file) when its contents hash to [lastHash].
     * [played] is this device's own history, keys as library paths; paths
     * under [romRoot] are written relative to it, so another device with its
     * games elsewhere still finds them. [sessions]: its plays one by one, the same way.
     */
    fun write(context: Context, dir: File, deviceId: String, played: JSONObject, romRoot: String?, lastHash: String?, sessions: List<PlaySession> = emptyList(), keep: Int = 10): Pair<File?, String> {
        val sp = context.getSharedPreferences("deckard", Context.MODE_PRIVATE)
        val prefs = JSONObject()
        sp.all.toSortedMap().forEach { (k, v) ->
            if (k in skipped || k.startsWith("backup") || v == null) return@forEach
            val typed = when (v) {
                is Boolean -> JSONObject().put("b", v)
                is Int -> JSONObject().put("i", v)
                is Long -> JSONObject().put("l", v)
                is Float -> JSONObject().put("f", v.toDouble())
                is String -> JSONObject().put("s", v)
                // Sorted: the same list always hashes the same.
                is Set<*> -> JSONObject().put("ss", JSONArray(v.map { it.toString() }.sorted()))
                else -> null
            }
            typed?.let { prefs.put(k, it) }
        }
        val fileData = JSONObject()
        files.forEach { name -> File(context.filesDir, name).takeIf { it.isFile }?.let { fileData.put(name, it.readText()) } }
        val root = romRoot?.trimEnd('/')
        val history = JSONObject()
        played.keys().forEach { p ->
            val key = if (root != null && p.startsWith("$root/")) "rom:" + p.removePrefix("$root/") else p
            history.put(key, played.get(p))
        }
        val plays = PlaySessions.lines(sessions.map { s ->
            if (root != null && s.path.startsWith("$root/")) s.copy(path = "rom:" + s.path.removePrefix("$root/")) else s
        }).joinToString("\n")
        val body = JSONObject().put("prefs", prefs).put("files", fileData).put("played", history).put("sessions", plays).toString()
        val hash = java.security.MessageDigest.getInstance("SHA-1").digest(body.toByteArray()).joinToString("") { "%02x".format(it) }
        // Nothing changed since the last one (when that's what the caller asks about).
        if (hash == lastHash) return null to hash
        dir.mkdirs()
        val now = System.currentTimeMillis()
        val j = JSONObject()
            .put("deckardBackup", FORMAT)
            .put("deviceId", deviceId)
            .put("device", deviceName())
            .put("made", now)
            .put("prefs", prefs)
            .put("files", fileData)
            .put("played", history)
            .put("sessions", plays)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val out = File(dir, "$PREFIX${safe(deviceName())}-${deviceId.take(6)}-$stamp.json")
        val tmp = File(dir, ".${out.name}.tmp")
        tmp.writeText(j.toString(1))
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        // Only this device's own older backups go.
        list(dir).filter { it.deviceId == deviceId }.drop(keep).forEach { it.file.delete() }
        return out to hash
    }

    /** Every backup in [dir], newest first. */
    fun list(dir: File): List<Info> =
        dir.listFiles { f -> f.isFile && f.name.startsWith(PREFIX) && f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { f -> info(f) }
            .sortedByDescending { it.made }

    private fun info(f: File): Info? = runCatching {
        // The header is all that's needed, but the files are small: read it whole.
        val j = JSONObject(f.readText())
        if (j.optInt("deckardBackup") < 1) return null
        Info(f, j.getString("deviceId"), j.optString("device", tr("Another device")), j.optLong("made", f.lastModified()), j.optJSONObject("played")?.length() ?: 0)
    }.getOrNull()

    /**
     * The newest backup's play history of each device other than [deviceId],
     * keys turned back into paths under [romRoot]: deviceId → its records and plays.
     */
    fun othersIn(dir: File, deviceId: String, romRoot: String?): Map<String, Others> =
        list(dir).filter { it.deviceId != deviceId }.groupBy { it.deviceId }.mapNotNull { (id, infos) ->
            val newest = infos.first()
            val j = runCatching { JSONObject(newest.file.readText()) }.getOrNull() ?: return@mapNotNull null
            id to Others(newest.device, localPaths(j.optJSONObject("played") ?: JSONObject(), romRoot), localSessions(j.optString("sessions"), romRoot))
        }.toMap()

    /** What another device's newest backup says it played. */
    data class Others(val device: String, val played: JSONObject, val sessions: List<PlaySession>)

    private fun localSessions(text: String, romRoot: String?): List<PlaySession> {
        val root = romRoot?.trimEnd('/')
        return PlaySessions.parse(text.lines(), other = true).mapNotNull { s ->
            when {
                !s.path.startsWith("rom:") -> s
                root != null -> s.copy(path = "$root/" + s.path.removePrefix("rom:"))
                else -> null
            }
        }
    }

    private fun localPaths(played: JSONObject, romRoot: String?): JSONObject {
        val root = romRoot?.trimEnd('/')
        val out = JSONObject()
        played.keys().forEach { k ->
            val path = when {
                k.startsWith("rom:") && root != null -> "$root/" + k.removePrefix("rom:")
                k.startsWith("rom:") -> return@forEach
                else -> k
            }
            out.put(path, played.get(k))
        }
        return out
    }

    /**
     * Puts a backup's settings, collections and controls in place of this
     * device's. Sign-ins, this device's id and its play history stay; the
     * backup's play history is counted through [othersIn] when it's from
     * another device (or an earlier install). Deckard has to restart after.
     */
    fun restore(context: Context, file: File) {
        val j = JSONObject(file.readText())
        require(j.optInt("deckardBackup") >= 1) { tr("Not a Deckard backup.") }
        val sp = context.getSharedPreferences("deckard", Context.MODE_PRIVATE)
        val e = sp.edit()
        // Sign-ins and the backup settings themselves belong to this device.
        fun local(k: String) = k in skipped || k.startsWith("backup") || (k.startsWith("ra") && k != "raMode")
        // A backup from before lists were kept doesn't know about them: this device's stay.
        val lists = j.optInt("deckardBackup") >= 2
        sp.all.filter { (k, v) -> !local(k) && (lists || v !is Set<*>) }.keys.forEach { e.remove(it) }
        val prefs = j.optJSONObject("prefs") ?: JSONObject()
        prefs.keys().forEach { k ->
            if (local(k)) return@forEach
            val v = prefs.optJSONObject(k) ?: return@forEach
            when {
                v.has("b") -> e.putBoolean(k, v.getBoolean("b"))
                v.has("i") -> e.putInt(k, v.getInt("i"))
                v.has("l") -> e.putLong(k, v.getLong("l"))
                v.has("f") -> e.putFloat(k, v.getDouble("f").toFloat())
                v.has("s") -> e.putString(k, v.getString("s"))
                v.has("ss") -> v.getJSONArray("ss").let { a -> e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        e.commit()
        val fileData = j.optJSONObject("files") ?: JSONObject()
        files.forEach { name ->
            val target = File(context.filesDir, name)
            if (fileData.has(name)) {
                val tmp = File(target.path + ".tmp")
                tmp.writeText(fileData.getString(name))
                tmp.renameTo(target)
            } else if (name != ProfilePage.FILE) {   // a backup from before there were profiles: this one stays
                target.delete()
            }
        }
    }

    fun deviceName(): String = Build.MODEL.ifBlank { Build.MANUFACTURER }.ifBlank { tr("Android device") }

    private fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').lowercase().ifEmpty { "device" }
}
