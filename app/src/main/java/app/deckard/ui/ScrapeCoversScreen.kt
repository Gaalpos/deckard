package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp

/**
 * Settings → Artwork → Scrape covers: the systems to fetch covers for (each, or all),
 * every game or only the ones without a cover, and the download itself.
 */
@Composable
fun ScrapeCoversScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    val systems = vm.scrapable
    val ids = systems.map { it.system.id }.toSet()
    // Not chosen yet: every system.
    val picked = vm.scrapeSystems?.intersect(ids) ?: ids
    val everyGame = vm.scrapeEveryGame
    val missing = remember(vm.covers, vm.systems) { systems.associate { it.system.id to vm.missingCovers(it) } }
    val count = systems.filter { it.system.id in picked }.sumOf { if (everyGame) it.games.size else missing[it.system.id] ?: 0 }
    val downloading = vm.downloadingArt
    val ap = vm.artProgress
    fun toggle(id: String) {
        vm.scrapeSystems = if (id in picked) picked - id else picked + id
    }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("Scrape covers", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "Box art from the libretro thumbnails collection, for the systems you pick.",
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionCard(
                    title = when {
                        downloading -> "Scraping… A to stop"
                        count == 0 -> "Nothing to scrape"
                        else -> "Scrape $count ${if (count == 1) "game" else "games"}"
                    },
                    subtitle = when {
                        downloading && ap != null -> "${ap.system} · ${ap.done} of ${ap.total} · ${ap.found} found"
                        downloading -> "Starting"
                        vm.artResult != null -> vm.artResult!!
                        picked.isEmpty() -> "Pick a system below"
                        else -> "${picked.size} of ${systems.size} systems · " + if (everyGame) "every game" else "only games without a cover"
                    },
                    icon = Icons.Rounded.CloudDownload, showCheck = false, requester = first,
                    onClick = {
                        when {
                            downloading -> vm.stopArtwork()
                            count > 0 -> vm.downloadArtwork(picked, everyGame)
                        }
                    },
                    trailing = if (downloading) { { ExpressiveLoading(30.dp) } } else null,
                )
                if (downloading && ap != null && ap.total > 0) WavyProgress(ap.done / ap.total.toFloat())
                OptionCard(
                    title = "Games",
                    subtitle = if (everyGame) "Every game, again: replaces the covers Deckard fetched before"
                    else "Only the ones without a cover",
                    icon = Icons.Rounded.Image, showCheck = false,
                    onClick = { if (!downloading) vm.scrapeEveryGame = !everyGame },
                    trailing = { Tag(if (everyGame) "All games" else "Without a cover", default = !everyGame) },
                )
                Section("Systems")
                val all = picked.size == systems.size
                OptionCard(
                    title = "All systems",
                    subtitle = if (all) "A: pick none, then the ones you want" else "A: pick every system",
                    icon = Icons.Rounded.DoneAll, showCheck = false,
                    onClick = { if (!downloading) vm.scrapeSystems = if (all) emptySet() else null },
                    trailing = { Tag(if (all) "All" else "${picked.size} picked", if (all) Palette.Accent else Palette.Dim) },
                )
                systems.forEach { sg ->
                    val id = sg.system.id
                    val on = id in picked
                    val m = missing[id] ?: 0
                    OptionCard(
                        title = sg.system.name,
                        subtitle = "${sg.games.size} games · " + if (m == 0) "every one has a cover" else "$m without a cover",
                        icon = Icons.Rounded.SportsEsports, showCheck = false,
                        onClick = { if (!downloading) toggle(id) },
                        trailing = { Tag(if (on) "Picked" else "Skipped", if (on) Palette.Accent else Palette.Dim) },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to "Pick / Start", "B" to "Back")
    }
}
