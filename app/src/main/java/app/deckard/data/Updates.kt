package app.deckard.data

import app.deckard.tr
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A Deckard release on GitHub with its APK. */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val size: Long,
    val published: String,
)

/**
 * Updates from Deckard's GitHub releases: the newest release is compared
 * with this version, its APK downloaded to the app's cache, checked to be
 * Deckard and newer, then handed to Android's installer. Android itself
 * refuses an APK signed by someone else.
 */
object Updates {
    const val REPO = "Gaalpos/deckard"

    fun currentVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    private fun currentCode(context: Context): Long =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode }.getOrDefault(0L)

    /** "v0.10.1" → [0, 10, 1]; anything after the numbers ("-beta") is ignored. */
    private fun parts(v: String): List<Int> =
        v.trim().removePrefix("v").substringBefore('-').split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    /** True when [a] is a later version than [b]. */
    fun newer(a: String, b: String): Boolean {
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** The newest release with an APK, or an exception saying why there isn't one. */
    suspend fun latest(): Release = withContext(Dispatchers.IO) {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Deckard")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (c.responseCode) {
                200 -> Unit
                404 -> error(tr("No releases yet"))
                403, 429 -> error(tr("GitHub is busy, try again later"))
                else -> error(tr("GitHub answered {0}", c.responseCode))
            }
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val assets = j.optJSONArray("assets")
            var apk: JSONObject? = null
            for (i in 0 until (assets?.length() ?: 0)) {
                val a = assets!!.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) { apk = a; break }
            }
            apk ?: error(tr("The newest release has no APK"))
            Release(
                version = j.optString("tag_name").removePrefix("v"),
                notes = j.optString("body"),
                apkUrl = apk.getString("browser_download_url"),
                apkName = apk.getString("name"),
                size = apk.optLong("size"),
                published = j.optString("published_at"),
            )
        } finally {
            c.disconnect()
        }
    }

    private fun dir(context: Context) = File(context.cacheDir, "updates")

    /** The APK already downloaded for [r], if it's complete. */
    fun downloaded(context: Context, r: Release): File? =
        File(dir(context), r.apkName).takeIf { it.isFile && (r.size <= 0 || it.length() == r.size) }

    /** Deletes downloaded APKs (after an update, or when they're stale). */
    fun clean(context: Context) { dir(context).listFiles()?.forEach { it.delete() } }

    /** Downloads [r]'s APK, reporting the fraction done; checks it's a newer Deckard. */
    suspend fun download(context: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        downloaded(context, r)?.let { return@withContext check(context, it) }
        clean(context)
        val d = dir(context).apply { mkdirs() }
        val part = File(d, r.apkName + ".part")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Deckard")
        try {
            if (c.responseCode != 200) error(tr("Download failed ({0})", c.responseCode))
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != shown) { shown = pct; progress(done / total.toFloat()) }
                        }
                    }
                }
            }
            if (r.size > 0 && part.length() != r.size) error(tr("The download was cut short"))
            val apk = File(d, r.apkName)
            if (!part.renameTo(apk)) error(tr("Couldn't save the download"))
            check(context, apk)
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }

    /** The file must be Deckard and newer than what's installed. */
    private fun check(context: Context, apk: File): File {
        val info = context.packageManager.getPackageArchiveInfo(apk.path, 0)
        if (info == null) { apk.delete(); error(tr("The download isn't a valid APK")) }
        if (info.packageName != context.packageName) { apk.delete(); error(tr("The download isn't Deckard")) }
        if (info.longVersionCode <= currentCode(context)) { apk.delete(); error(tr("The download isn't newer than this version")) }
        return apk
    }

    /** Whether Android lets Deckard open its installer ("Install unknown apps"). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Android's "Install unknown apps" page for Deckard. */
    fun permissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Android's installer for [apk]; it asks before installing. */
    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.roms", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Release notes as plain paragraphs: headings, bullets and text, without
     * images, links' addresses or bold marks.
     */
    fun noteLines(md: String): List<Pair<String, Boolean>> =
        md.replace("\r", "").lines()
            .map { it.trim() }
            // Images and the release page's own install line ("download the APK below") don't apply here.
            .filter { it.isNotEmpty() && !it.startsWith("![") && !it.startsWith("**Install:**") }
            .map { line ->
                val heading = line.startsWith("#")
                var t = line.trimStart('#').trim()
                if (t.startsWith("- ") || t.startsWith("* ")) t = "•  " + t.drop(2)
                t = t.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1").replace("**", "").replace("`", "")
                t to heading
            }
}
