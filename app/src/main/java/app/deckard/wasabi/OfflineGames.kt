package app.deckard.wasabi

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The Achievements page's Offline tab: which games can earn achievements without a connection. Filled in by Deckard. */
object OfflineGames {
    /** A game whose achievements and unlocks are kept on the device. */
    class Ready(
        /** The ROM's hash: the same game can be there twice, as two ROMs. */
        val hash: String, val id: Int, val title: String, val system: String, val iconUrl: String?,
        val total: Int, val earned: Int,
        /** Unlocks earned offline, not sent yet. */
        val waiting: Int,
    )

    /** A game in Favorites or Want to Play that isn't ready, and why. */
    class NotReady(val path: String, val title: String, val system: String, val why: String)

    class Lists(
        val ready: List<Ready>,
        val notReady: List<NotReady>,
        /** Why nothing can be earned offline as things are (not signed in for playing, achievements off), or null. */
        val problem: String?,
        /** Whether there are Favorites or Want to Play games to get ready. */
        val canPrepare: Boolean,
    )

    /** Null until first read. */
    var lists by mutableStateOf<Lists?>(null)
    /** Favorites and Want to Play are being made ready. */
    var preparing by mutableStateOf(false)
    /** How the last "Get them ready now" went. */
    var note by mutableStateOf<String?>(null)

    /** Reads [lists] again, then calls back. */
    var load: ((() -> Unit) -> Unit)? = null
    /** Makes Favorites and Want to Play ready now. */
    var prepare: (() -> Unit)? = null
    /** Opens a ROM's details in Deckard. */
    var openDetails: ((String) -> Unit)? = null
    /** Settings asked for this tab: shown when the page opens. */
    var show = false
}
