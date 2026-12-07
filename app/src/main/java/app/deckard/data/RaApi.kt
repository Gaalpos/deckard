package app.deckard.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

const val RA_MEDIA = "https://media.retroachievements.org"
const val RA_SITE = "https://retroachievements.org"

data class Achievement(
    val id: Int,
    val title: String,
    val description: String,
    val points: Int,
    val badge: String,
    val order: Int,
    val type: String?,
    val earnedAt: String?,
    val earnedHcAt: String?,
    val numAwarded: Int,
    val numAwardedHc: Int,
    /** RetroPoints: points weighted by how rare the achievement is. */
    val trueRatio: Int,
    val author: String?,
) {
    val missable get() = type == "missable"
    val unlocked get() = earnedAt != null || earnedHcAt != null
    val hardcore get() = earnedHcAt != null
    val unlockedAt get() = earnedHcAt ?: earnedAt
    val badgeUrl get() = if (unlocked) "$RA_MEDIA/Badge/$badge.png" else "$RA_MEDIA/Badge/${badge}_lock.png"
}

data class RaGame(
    val id: Int,
    val title: String,
    val console: String,
    val iconUrl: String?,
    val players: Int,
    val playersHardcore: Int,
    val award: String?,
    val achievements: List<Achievement>,
    val titleImageUrl: String?,
    val ingameImageUrl: String?,
    val boxArtUrl: String?,
    val developer: String?,
    val publisher: String?,
    val genre: String?,
    val released: String?,
    val releasedPrecision: String?,
    val playtimeSeconds: Long,
) {
    val total get() = achievements.size
    val earned get() = achievements.count { it.unlocked }
    val earnedHc get() = achievements.count { it.hardcore }
    val shown get() = maxOf(earned, earnedHc)
    val fraction get() = if (total > 0) shown.toFloat() / total else 0f
    val isHardcore get() = earnedHc > 0 && earnedHc >= earned
    val points get() = achievements.sumOf { it.points }
    val pointsEarned get() = achievements.filter { it.unlocked }.sumOf { it.points }
    val retroPoints get() = achievements.sumOf { it.trueRatio }
    val missableCount get() = achievements.count { it.missable }
    val authors get() = achievements.mapNotNull { it.author }.distinct()

    /** (url, label) for the title screen, in-game shot and box art RA has. */
    val images: List<Pair<String, String>>
        get() = listOfNotNull(
            titleImageUrl?.let { it to "Title screen" },
            ingameImageUrl?.let { it to "In game" },
            boxArtUrl?.let { it to "Box art" },
        )
}

/** One entry of a console's game list: its id, title and known ROM hashes. */
data class RaListGame(val id: Int, val title: String, val achievements: Int, val hashes: List<String>)

data class HubRef(val id: Int, val title: String, val games: Int)

data class RelatedGame(
    val id: Int,
    val title: String,
    val iconUrl: String?,
    val console: String?,
    val achievements: Int,
    val points: Int,
    val released: String? = null,
)

/** What only the website's game page has: series, hubs, similar games, time to beat. */
data class GameExtras(
    val timeToBeat: Int?,
    val timeToBeatHardcore: Int?,
    val series: HubRef?,
    val hubs: List<HubRef>,
    val similar: List<RelatedGame>,
    val seriesGames: List<RelatedGame>?,
    val seriesStatus: Int?,
)

data class CompareEntry(val user: String, val avatarUrl: String?, val earned: Int, val earnedHc: Int, val total: Int, val isMe: Boolean = false) {
    val shown get() = maxOf(earned, earnedHc)
    val fraction get() = if (total > 0) shown.toFloat() / total else 0f
}

data class LeaderboardRow(
    val id: Int,
    val title: String,
    val description: String,
    val leader: String?,
    val leaderScore: String?,
    val myRank: Int?,
    val myScore: String?,
)

data class AchievementUnlock(val user: String, val date: String?, val hardcore: Boolean)
data class Comment(val user: String, val date: String?, val text: String)
data class AchievementInfo(val unlocks: Int, val unlocksHardcore: Int, val players: Int, val recent: List<AchievementUnlock>, val comments: List<Comment>)

/** The signed-in user: points, every game with progress, and the last month's unlocks. */
data class RaOverview(
    val user: String,
    val avatarUrl: String?,
    val points: Int,
    val softcorePoints: Int,
    val retroPoints: Int,
    val games: List<RaProgress>,
    val recent: List<RaUnlock>,
)

data class RaProgress(
    val id: Int, val title: String, val console: String, val consoleId: Int, val iconUrl: String?,
    val total: Int, val earned: Int, val earnedHardcore: Int, val award: String?, val lastUnlock: String?,
) {
    val fraction get() = if (total <= 0) 0f else maxOf(earned, earnedHardcore).toFloat() / total
}

/** A game on the user's RetroAchievements Want to Play list. */
data class RaWant(
    val id: Int, val title: String, val console: String, val consoleId: Int, val iconUrl: String?,
    val achievements: Int, val points: Int,
)

data class RaUnlock(
    val id: Int, val title: String, val description: String, val points: Int, val badgeUrl: String?,
    val hardcore: Boolean, val date: String?, val gameId: Int, val gameTitle: String,
)

class RaException(message: String) : Exception(message)

/**
 * RetroAchievements Web API (https://api-docs.retroachievements.org), with
 * the user's name and Web API key. Answers are saved so the details page
 * still shows the last known state offline.
 */
class RaApi(val user: String, private val key: String, private val cacheDir: File) {

    /** All games with achievements on a console, with their ROM hashes. Kept a week. */
    suspend fun gameList(consoleId: Int): List<RaListGame> {
        val cache = File(cacheDir, "ra/list-$consoleId.json")
        val fresh = cache.isFile && System.currentTimeMillis() - cache.lastModified() < 7L * 24 * 3600 * 1000
        val body = if (fresh) cache.readText() else get("API_GetGameList.php", arrayOf("i" to "$consoleId", "f" to "1", "h" to "1"))
        return JSONArray(body).objects().map { g ->
            RaListGame(
                id = g.optInt("ID"),
                title = g.str("Title").orEmpty(),
                achievements = g.optInt("NumAchievements"),
                hashes = g.optJSONArray("Hashes")?.let { h -> (0 until h.length()).map { h.getString(it).lowercase() } }.orEmpty(),
            )
        }
    }

    suspend fun game(id: Int): RaGame {
        val j = obj("API_GetGameInfoAndUserProgress.php", "g" to "$id", "u" to user, "a" to "1")
        // "Achievements" is an object keyed by id, or an empty array when there are none.
        val achObj = j.optJSONObject("Achievements")
        val achievements = achObj?.keys()?.asSequence()?.mapNotNull { achObj.optJSONObject(it) }?.map { a ->
            Achievement(
                id = a.optInt("ID"),
                title = a.str("Title").orEmpty(),
                description = a.str("Description").orEmpty(),
                points = a.optInt("Points"),
                badge = a.str("BadgeName") ?: "00000",
                order = a.optInt("DisplayOrder"),
                type = a.str("Type"),
                earnedAt = a.str("DateEarned"),
                earnedHcAt = a.str("DateEarnedHardcore"),
                numAwarded = a.optInt("NumAwarded"),
                numAwardedHc = a.optInt("NumAwardedHardcore"),
                trueRatio = a.optInt("TrueRatio"),
                author = a.str("Author"),
            )
        }?.sortedWith(compareBy({ it.order }, { it.id }))?.toList().orEmpty()
        return RaGame(
            id = j.optInt("ID", id),
            title = j.str("Title").orEmpty(),
            console = j.str("ConsoleName").orEmpty(),
            iconUrl = media(j.str("ImageIcon")),
            players = j.optInt("NumDistinctPlayers"),
            playersHardcore = j.optInt("NumDistinctPlayersHardcore"),
            award = j.str("HighestAwardKind"),
            achievements = achievements,
            titleImageUrl = media(j.str("ImageTitle")),
            ingameImageUrl = media(j.str("ImageIngame")),
            boxArtUrl = media(j.str("ImageBoxArt")),
            developer = j.str("Developer"),
            publisher = j.str("Publisher"),
            genre = j.str("Genre"),
            released = j.str("Released"),
            releasedPrecision = j.str("ReleasedAtGranularity"),
            playtimeSeconds = j.optLong("UserTotalPlaytime"),
        )
    }

    suspend fun leaderboards(gameId: Int): List<LeaderboardRow> {
        val all = obj("API_GetGameLeaderboards.php", "i" to "$gameId", "c" to "500").optJSONArray("Results")?.objects().orEmpty()
        val mine = runCatching {
            obj("API_GetUserGameLeaderboards.php", "i" to "$gameId", "u" to user, "c" to "500").optJSONArray("Results")?.objects().orEmpty()
        }.getOrDefault(emptyList()).associateBy { it.optInt("ID") }
        return all.map { l ->
            val id = l.optInt("ID")
            val top = l.optJSONObject("TopEntry")
            val me = mine[id]?.optJSONObject("UserEntry")
            LeaderboardRow(
                id = id,
                title = l.str("Title").orEmpty(),
                description = l.str("Description").orEmpty(),
                leader = top?.str("User"),
                leaderScore = top?.str("FormattedScore"),
                myRank = me?.optInt("Rank")?.takeIf { it > 0 },
                myScore = me?.str("FormattedScore"),
            )
        }.filter { it.id > 0 }
    }

    suspend fun achievementInfo(id: Int): AchievementInfo {
        val j = obj("API_GetAchievementUnlocks.php", "a" to "$id", "c" to "50")
        val comments = runCatching {
            obj("API_GetComments.php", "i" to "$id", "t" to "2", "c" to "50", "sort" to "-submitted")
                .optJSONArray("Results")?.objects().orEmpty().map { c ->
                    Comment(c.str("User").orEmpty(), c.str("Submitted"), c.str("CommentText").orEmpty())
                }
        }.getOrDefault(emptyList())
        return AchievementInfo(
            unlocks = j.optInt("UnlocksCount"),
            unlocksHardcore = j.optInt("UnlocksHardcoreCount"),
            players = j.optInt("TotalPlayers"),
            recent = j.optJSONArray("Unlocks")?.objects().orEmpty().map { u ->
                AchievementUnlock(u.str("User").orEmpty(), u.str("DateAwarded"), u.opt("HardcoreMode").let { it == true || it == 1 || it == "1" })
            }.sortedByDescending { it.date.orEmpty() },
            comments = comments,
        )
    }

    /** Your progress in a game next to the people you follow (up to 60), most progress first. */
    suspend fun compare(gameId: Int, total: Int): List<CompareEntry> = coroutineScope {
        val gate = Semaphore(4)
        val friends = runCatching { following() }.getOrDefault(emptyList()).take(60)
        val me = async { runCatching { progressIn(user, gameId) }.getOrDefault(0 to 0) }
        val others = friends.map { f ->
            async {
                gate.withPermit {
                    runCatching { progressIn(f, gameId) }.getOrNull()
                        ?.takeIf { (soft, hard) -> soft > 0 || hard > 0 }
                        ?.let { (soft, hard) -> CompareEntry(f, "$RA_MEDIA/UserPic/$f.png", soft, hard, total) }
                }
            }
        }.awaitAll().filterNotNull()
        val (soft, hard) = me.await()
        val mine = CompareEntry(user, "$RA_MEDIA/UserPic/$user.png", soft, hard, total, isMe = true)
        (others + mine).sortedWith(compareByDescending<CompareEntry> { it.shown }.thenByDescending { it.earnedHc })
    }

    private suspend fun following(): List<String> {
        val out = mutableListOf<String>()
        var offset = 0
        while (true) {
            val page = obj("API_GetUsersIFollow.php", "c" to "500", "o" to "$offset")
            val results = page.optJSONArray("Results")?.objects().orEmpty()
            out += results.mapNotNull { it.str("User") }
            offset += results.size
            if (results.isEmpty() || offset >= page.optInt("Total")) break
        }
        return out
    }

    private suspend fun progressIn(who: String, gameId: Int): Pair<Int, Int> {
        val body = get("API_GetUserProgress.php", arrayOf("u" to who, "i" to "$gameId")).trim()
        val p = JSONObject(body).optJSONObject("$gameId") ?: return 0 to 0
        return p.optInt("NumAchieved") to p.optInt("NumAchievedHardcore")
    }

    // ---- the signed-in user's own overview ----

    suspend fun overview(): RaOverview = coroutineScope {
        val profile = async { obj("API_GetUserProfile.php", "u" to user) }
        val progress = async { obj("API_GetUserCompletionProgress.php", "u" to user, "c" to "500") }
        val recent = async { JSONArray(get("API_GetUserRecentAchievements.php", arrayOf("u" to user, "m" to "${60 * 24 * 30}"))) }
        val p = profile.await()
        RaOverview(
            user = p.str("User") ?: user,
            avatarUrl = media(p.str("UserPic")),
            points = p.optInt("TotalPoints"),
            softcorePoints = p.optInt("TotalSoftcorePoints"),
            retroPoints = p.optInt("TotalTruePoints"),
            games = progress.await().optJSONArray("Results")?.objects().orEmpty().map { g ->
                RaProgress(
                    id = g.optInt("GameID"),
                    title = g.str("Title").orEmpty(),
                    console = g.str("ConsoleName").orEmpty(),
                    consoleId = g.optInt("ConsoleID"),
                    iconUrl = media(g.str("ImageIcon")),
                    total = g.optInt("MaxPossible"),
                    earned = g.optInt("NumAwarded"),
                    earnedHardcore = g.optInt("NumAwardedHardcore"),
                    award = g.str("HighestAwardKind"),
                    lastUnlock = g.str("MostRecentAwardedDate"),
                )
            },
            recent = recent.await().objects().map { a ->
                RaUnlock(
                    id = a.optInt("AchievementID"),
                    title = a.str("Title").orEmpty(),
                    description = a.str("Description").orEmpty(),
                    points = a.optInt("Points"),
                    badgeUrl = media(a.str("BadgeURL")),
                    hardcore = a.optInt("HardcoreMode") == 1,
                    date = a.str("Date"),
                    gameId = a.optInt("GameID"),
                    gameTitle = a.str("GameTitle").orEmpty(),
                )
            }.sortedByDescending { it.date },
        )
    }

    /** The user's Want to Play list (paged, 500 per call), in the site's order. */
    suspend fun wantToPlay(): List<RaWant> {
        val out = mutableListOf<RaWant>()
        var offset = 0
        while (offset < 5000) {
            val page = obj("API_GetUserWantToPlayList.php", "u" to user, "c" to "500", "o" to "$offset")
            val results = page.optJSONArray("Results")?.objects().orEmpty()
            results.mapTo(out) { j ->
                RaWant(
                    id = j.optInt("ID"),
                    title = j.str("Title").orEmpty(),
                    console = j.str("ConsoleName").orEmpty(),
                    consoleId = j.optInt("ConsoleID"),
                    iconUrl = media(j.str("ImageIcon")),
                    achievements = j.optInt("AchievementsPublished"),
                    points = j.optInt("PointsTotal"),
                )
            }
            offset += results.size
            if (results.size < 500 || offset >= page.optInt("Total")) break
        }
        return out.distinctBy { it.id }
    }

    // ---- plumbing ----

    private suspend fun obj(endpoint: String, vararg params: Pair<String, String>): JSONObject {
        val j = JSONObject(get(endpoint, params))
        if (j.length() <= 2 && j.has("message") && !j.has("User") && !j.has("ID")) throw RaException(j.optString("message"))
        return j
    }

    private suspend fun get(endpoint: String, params: Array<out Pair<String, String>>): String = withContext(Dispatchers.IO) {
        val query = (params.toList() + ("y" to key)).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val cacheFile = File(cacheDir, "ra/" + cacheName(endpoint, params))
        val conn = URL("$RA_SITE/API/$endpoint?$query").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "Deckard/0.1 (Android)")
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            when (code) {
                in 200..299 -> {
                    runCatching { cacheFile.parentFile?.mkdirs(); cacheFile.writeText(body) }
                    body
                }
                401, 403 -> throw RaException("Your RetroAchievements username or Web API key wasn't accepted.")
                404 -> throw RaException("Not found on RetroAchievements.")
                429 -> throw RaException("Too many requests. Wait a moment and try again.")
                else -> throw RaException("RetroAchievements returned an error ($code).")
            }
        } catch (e: IOException) {
            cacheFile.takeIf { it.isFile }?.readText() ?: throw e
        } finally {
            conn.disconnect()
        }
    }

    private fun cacheName(endpoint: String, params: Array<out Pair<String, String>>): String {
        val id = endpoint + "?" + params.joinToString("&") { "${it.first}=${it.second}" }
        val hash = java.security.MessageDigest.getInstance("SHA-1").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
        return "$hash.json"
    }

    companion object {
        fun media(path: String?): String? = when {
            path.isNullOrBlank() -> null
            path.startsWith("http") -> path
            else -> RA_MEDIA + (if (path.startsWith("/")) path else "/$path")
        }

        fun friendly(e: Throwable): String = when (e) {
            is RaException -> e.message ?: "Something went wrong."
            is UnknownHostException -> "No connection. Check the Wi-Fi."
            is SocketTimeoutException -> "RetroAchievements took too long. Try again."
            is IOException -> "Network error: ${e.message ?: "unknown"}"
            is JSONException -> "Unexpected answer from RetroAchievements."
            else -> e.message ?: "Something went wrong."
        }

        /** Parses what [RaWeb.gamePageScript] reports. */
        fun parseExtras(json: String): GameExtras {
            val j = JSONObject(json)
            fun hub(h: JSONObject) = HubRef(h.optInt("id"), h.str("title").orEmpty(), h.optInt("games"))
            fun game(g: JSONObject) = RelatedGame(
                id = g.optInt("id"), title = g.str("title").orEmpty(), iconUrl = media(g.str("badgeUrl")),
                console = g.str("system"), achievements = g.optInt("achievements"), points = g.optInt("points"),
                released = g.str("released"),
            )
            return GameExtras(
                timeToBeat = j.optInt("timeToBeat").takeIf { it > 0 },
                timeToBeatHardcore = j.optInt("timeToBeatHardcore").takeIf { it > 0 },
                series = j.optJSONObject("series")?.let(::hub)?.takeIf { it.id > 0 },
                hubs = j.optJSONArray("hubs")?.objects().orEmpty().map(::hub).filter { it.id > 0 },
                similar = j.optJSONArray("similar")?.objects().orEmpty().map(::game).filter { it.id > 0 },
                seriesGames = j.optJSONArray("seriesGames")?.objects()?.map(::game)?.filter { it.id > 0 },
                seriesStatus = if (j.has("seriesStatus")) j.optInt("seriesStatus") else null,
            )
        }
    }
}

private fun JSONObject.str(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() && it != "null" }

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
