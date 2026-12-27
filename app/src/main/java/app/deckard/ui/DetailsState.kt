package app.deckard.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.deckard.data.AchievementInfo
import app.deckard.data.CompareEntry
import app.deckard.data.GameExtras
import app.deckard.data.LeaderboardRow
import app.deckard.data.RaGame
import app.deckard.data.RaMatch
import app.deckard.tr

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val data: T) : Load<T>
    data class Err(val message: String) : Load<Nothing>
}

/** Where a game stands with RetroAchievements on its details page. */
sealed interface RaStatus {
    data object Loading : RaStatus
    /** Not signed in to RetroAchievements. */
    data object SignedOut : RaStatus
    /** RetroAchievements doesn't cover this system. */
    data object NoSupport : RaStatus
    /** Neither the file's hash nor its title is on RetroAchievements. */
    data object NoMatch : RaStatus
    data class Ok(val game: RaGame) : RaStatus
    data class Err(val message: String) : RaStatus
}

enum class DetailTab(val label: String) {
    Achievements(tr("Achievements")),
    Info(tr("Info")),
    Series(tr("Series")),
    Similar(tr("Similar")),
    Compare(tr("Compare")),
    Leaderboards(tr("Leaderboards")),
}

enum class AchFilter(val label: String) { All(tr("All")), Locked(tr("Locked")), Unlocked(tr("Unlocked")), Missable(tr("Missable")) }

/** One game's details page, kept while the app runs so coming back is instant. */
class DetailsState(val path: String) {
    var ra by mutableStateOf<RaStatus>(RaStatus.Loading)
    var match by mutableStateOf<RaMatch?>(null)
    var loading = false
    var tab by mutableStateOf(DetailTab.Achievements)
    var filter by mutableStateOf(AchFilter.All)
    var byDate by mutableStateOf(false)
    var extras by mutableStateOf<Load<GameExtras>?>(null)
    /** The last page read stopped at retroachievements.org's browser check. */
    var needsCheck by mutableStateOf(false)
    var compare by mutableStateOf<Load<List<CompareEntry>>?>(null)
    var leaderboards by mutableStateOf<Load<List<LeaderboardRow>>?>(null)
    val achInfo = mutableStateMapOf<Int, Load<AchievementInfo>>()
}
