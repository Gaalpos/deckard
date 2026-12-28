package app.deckard.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import app.deckard.tr
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Crash reports. Android remembers why each of an app's processes ended; the crashes among
 * them become text files here, which stay on the device until someone shares or deletes them.
 * A crash in Kotlin leaves its trace in a file as it happens (Android doesn't give it back),
 * and one inside an emulator is read from Android's own record of it (Android 12 and up).
 */
object Crashes {
    enum class Kind { Crash, Emulator, Frozen, Memory }

    /** [game]: the one being played, null when it was Deckard itself. */
    data class Report(val file: File, val at: Long, val kind: Kind, val game: String?, val unread: Boolean) {
        val title: String get() = game ?: "Deckard"
        val about: String get() = when (kind) {
            Kind.Crash, Kind.Emulator -> tr("Closed by an error")
            Kind.Frozen -> tr("Stopped answering")
            Kind.Memory -> tr("Closed by Android: out of memory")
        } + " · " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
    }

    private const val KEEP = 10
    private const val MAX = 60_000
    private const val UNREAD = ".new"

    private fun dir(c: Context) = File(c.filesDir, "crashes").apply { mkdirs() }
    private fun trace(c: Context, pid: Int) = File(dir(c), "trace-$pid.tmp")

    private fun version(c: Context) = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull().orEmpty()

    /** In every process, as it starts. */
    fun watch(c: Context) {
        tag(c, version(c))
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching { trace(c, Process.myPid()).writeText("Thread: ${thread.name}\n" + e.stackTraceToString().take(MAX)) }
            before?.uncaughtException(thread, e)
        }
    }

    /** The player's side, before the game loads: what a report says was running. */
    fun playing(c: Context, core: String, system: String, title: String) =
        tag(c, listOf(version(c), core, system, title.replace('\n', ' ')).joinToString("\n"))

    /** Android keeps up to 128 bytes with its record of the process. */
    private fun tag(c: Context, text: String) {
        var t = text
        while (t.toByteArray().size > 128) t = t.dropLast(1)
        runCatching { c.getSystemService(ActivityManager::class.java).setProcessStateSummary(t.toByteArray()) }
    }

    /**
     * Writes a report for each crash since the last look, and gives back those from the last few
     * minutes. Not for the main thread.
     */
    @Synchronized
    fun collect(c: Context): List<Report> {
        val seenFile = File(dir(c), "seen")
        val seen = runCatching { seenFile.readText().trim().toLong() }.getOrDefault(0L)
        val now = System.currentTimeMillis()
        val exits = runCatching {
            c.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(c.packageName, 0, 0)
        }.getOrDefault(emptyList()).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        var last = seen
        val made = mutableListOf<String>()
        for (x in exits) {
            val kind = when (x.reason) {
                ApplicationExitInfo.REASON_CRASH -> Kind.Crash
                ApplicationExitInfo.REASON_CRASH_NATIVE -> Kind.Emulator
                ApplicationExitInfo.REASON_ANR -> Kind.Frozen
                // Closing what's out of sight for memory is Android's everyday work.
                ApplicationExitInfo.REASON_LOW_MEMORY ->
                    if (x.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) Kind.Memory else null
                else -> null
            }
            if (kind != null) {
                val details = when (kind) {
                    Kind.Crash -> runCatching { trace(c, x.pid).readText() }.getOrNull()
                    Kind.Emulator -> if (Build.VERSION.SDK_INT >= 31) native(x) else null
                    Kind.Frozen -> frozen(x)
                    Kind.Memory -> null
                }
                // Android is still writing its record: next time.
                if (kind == Kind.Emulator && details == null && Build.VERSION.SDK_INT >= 31 && now - x.timestamp < 15_000) break
                val tag = x.processStateSummary?.let { String(it) }.orEmpty().split("\n")
                val name = "${x.timestamp}-${kind.name}.txt"
                val ok = runCatching {
                    File(dir(c), name).writeText(clean(text(c, x, kind, tag, details)))
                    File(dir(c), name + UNREAD).writeText("")
                }.isSuccess
                if (ok && now - x.timestamp < 5 * 60_000L) made += name
            }
            last = x.timestamp
        }
        if (last != seen) runCatching { seenFile.writeText(last.toString()) }
        // Traces are used by now, and only the newest reports stay.
        dir(c).listFiles { f -> f.name.endsWith(".tmp") && now - f.lastModified() > 60_000 }.orEmpty().forEach { it.delete() }
        val all = all(c)
        all.drop(KEEP).forEach { delete(it) }
        return all.filter { it.file.name in made }
    }

    /** Newest first. */
    fun all(c: Context): List<Report> = dir(c).listFiles { f -> f.name.endsWith(".txt") }.orEmpty().mapNotNull { f ->
        val at = f.name.substringBefore('-').toLongOrNull() ?: return@mapNotNull null
        val kind = Kind.entries.firstOrNull { it.name == f.nameWithoutExtension.substringAfter('-') } ?: return@mapNotNull null
        val game = runCatching { f.useLines { l -> l.take(12).firstOrNull { it.startsWith(GAME) } } }.getOrNull()?.removePrefix(GAME)
        Report(f, at, kind, game, File(f.path + UNREAD).exists())
    }.sortedByDescending { it.at }

    fun read(r: Report): String {
        File(r.file.path + UNREAD).delete()
        return runCatching { r.file.readText() }.getOrDefault("")
    }

    fun delete(r: Report) { r.file.delete(); File(r.file.path + UNREAD).delete() }

    private const val GAME = "Game: "

    /** In English whatever Deckard's language is: it's for whoever fixes it. */
    private fun text(c: Context, x: ApplicationExitInfo, kind: Kind, tag: List<String>, details: String?) = buildString {
        appendLine("Deckard ${tag[0].ifBlank { version(c) + " or earlier" }}")
        appendLine("When: " + SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(x.timestamp)))
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        tag.getOrNull(3)?.takeIf { it.isNotBlank() }?.let { appendLine(GAME + it) }
        if (tag.size > 2) appendLine("Emulator: ${tag[1]} (${tag[2]})")
        appendLine(
            "What: " + when (kind) {
                Kind.Crash -> "error in Deckard"
                Kind.Emulator -> "error in native code"
                Kind.Frozen -> "not responding"
                Kind.Memory -> "out of memory"
            } + if (x.processName.endsWith(":player")) ", in the player" else "",
        )
        x.description?.takeIf { it.isNotBlank() }?.let { appendLine("Android says: ${it.take(500)}") }
        if (x.pss > 0) appendLine("Memory: ${x.pss / 1024} MB")
        appendLine()
        append(details ?: "No more details from Android.")
    }

    /** Web addresses lose what comes after the "?": it can hold a sign-in key. */
    private fun clean(s: String) = s.replace(Regex("""(https?://[^\s?"']+)\?[^\s"']*"""), "$1?…").take(MAX)

    /** Android's record of what every thread was doing: only the main one, which is what froze. */
    private fun frozen(x: ApplicationExitInfo): String? = runCatching {
        val lines = x.traceInputStream?.bufferedReader()?.useLines { it.take(20_000).toList() } ?: return null
        val at = lines.indexOfFirst { it.startsWith("\"main\"") }
        if (at < 0) null else lines.drop(at).takeWhile { it.isNotBlank() }.take(200).joinToString("\n")
    }.getOrNull()

    /** The parts that matter of Android's tombstone.proto: the signal, the message and the thread that crashed. */
    private fun native(x: ApplicationExitInfo): String? = runCatching {
        val all = Proto(x.traceInputStream?.use { it.readBytes() } ?: return null)
        val tid = all.number(6)
        buildString {
            all.part(10)?.let { s ->
                append("Signal: ${s.text(2)} (${s.text(4)})")
                if (s.number(8) != 0L) append(" at 0x" + s.number(9).toULong().toString(16))
                appendLine()
            }
            all.text(14).takeIf { it.isNotBlank() }?.let { appendLine("Message: ${it.take(1_000)}") }
            all.parts(15).forEach { appendLine("Cause: " + it.text(1)) }
            val thread = all.parts(16).firstOrNull { it.number(1) == tid }?.part(2)
            appendLine("Thread: " + thread?.text(2).orEmpty())
            thread?.parts(4)?.take(64)?.forEachIndexed { i, f ->
                append("#%02d %012x %s".format(Locale.US, i, f.number(1), f.text(6).substringAfterLast('/')))
                f.text(4).takeIf { it.isNotBlank() }?.let { append(" ($it+${f.number(5)})") }
                f.text(8).takeIf { it.isNotBlank() }?.let { append(" $it") }
                appendLine()
            }
        }
    }.getOrNull()

    /** Just enough of protocol buffers to read a message's fields by their numbers. */
    private class Proto(private val b: ByteArray, from: Int = 0, private val end: Int = b.size) {
        private class Field(val id: Int, val value: Long, val from: Int, val to: Int)
        private val fields = ArrayList<Field>()
        private var p = from

        init {
            while (p < end) {
                val key = varint().toInt()
                when (key and 7) {
                    0 -> fields += Field(key ushr 3, varint(), 0, 0)
                    1 -> p += 8
                    2 -> { val n = varint().toInt(); check(n >= 0 && p + n <= end); fields += Field(key ushr 3, 0, p, p + n); p += n }
                    5 -> p += 4
                    else -> error("wire type")
                }
            }
        }

        private fun varint(): Long {
            var v = 0L
            var shift = 0
            while (true) {
                val x = b[p++].toInt()
                v = v or ((x and 0x7f).toLong() shl shift)
                if (x >= 0) return v
                shift += 7
            }
        }

        fun number(id: Int) = fields.firstOrNull { it.id == id }?.value ?: 0L
        fun text(id: Int) = fields.firstOrNull { it.id == id }?.let { String(b, it.from, it.to - it.from) }.orEmpty()
        fun parts(id: Int) = fields.filter { it.id == id }.map { Proto(b, it.from, it.to) }
        fun part(id: Int) = parts(id).firstOrNull()
    }
}
