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
import app.deckard.tr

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
        Text(tr("Scrape covers"), style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            tr("Box art from the libretro thumbnails collection, for the systems you pick."),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionCard(
                    title = when {
                        downloading -> tr("Scraping… A to stop")
                        count == 0 -> tr("Nothing to scrape")
                        else -> tr("Scrape {0} {1}", count, if (count == 1) tr("game") else tr("games"))
                    },
                    subtitle = when {
                        downloading && ap != null -> tr("{0} · {1} of {2} · {3} found", ap.system, ap.done, ap.total, ap.found)
                        downloading -> tr("Starting")
                        vm.artResult != null -> vm.artResult!!
                        picked.isEmpty() -> tr("Pick a system below")
                        else -> tr("{0} of {1} systems · ", picked.size, systems.size) + if (everyGame) tr("every game") else tr("only games without a cover")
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
                    title = tr("Games"),
                    subtitle = if (everyGame) tr("Every game, again: replaces the covers Deckard fetched before")
                    else tr("Only the ones without a cover"),
                    icon = Icons.Rounded.Image, showCheck = false,
                    onClick = { if (!downloading) vm.scrapeEveryGame = !everyGame },
                    trailing = { Tag(if (everyGame) tr("All games") else tr("Without a cover"), default = !everyGame) },
                )
                Section(tr("Systems"))
                val all = picked.size == systems.size
                OptionCard(
                    title = tr("All systems"),
                    subtitle = if (all) tr("A: pick none, then the ones you want") else tr("A: pick every system"),
                    icon = Icons.Rounded.DoneAll, showCheck = false,
                    onClick = { if (!downloading) vm.scrapeSystems = if (all) emptySet() else null },
                    trailing = { Tag(if (all) tr("All") else tr("{0} picked", picked.size), if (all) Palette.Accent else Palette.Dim) },
                )
                systems.forEach { sg ->
                    val id = sg.system.id
                    val on = id in picked
                    val m = missing[id] ?: 0
                    OptionCard(
                        title = sg.system.name,
                        subtitle = tr("{0} games · ", sg.games.size) + if (m == 0) tr("every one has a cover") else tr("{0} without a cover", m),
                        icon = Icons.Rounded.SportsEsports, showCheck = false,
                        onClick = { if (!downloading) toggle(id) },
                        trailing = { Tag(if (on) tr("Picked") else tr("Skipped"), if (on) Palette.Accent else Palette.Dim) },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("A" to tr("Pick / Start"), "B" to tr("Back"))
    }
}
