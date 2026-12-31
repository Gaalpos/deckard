package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import app.deckard.tr
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Every game's time played from Deckard, most first: a list, or a grid of covers (Y switches). */
@Composable
fun PlayTimeScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    // On arrival, and on the first game after switching between list and grid.
    val tab = vm.plays.tab
    LaunchedEffect(vm.playTimeGrid, tab) { if (tab == PlayTab.Games) requestFocusWhenReady(first) }
    val rows = remember(vm.played, vm.totalGames) {
        vm.played.entries.filter { it.value.seconds > 0 }.sortedByDescending { it.value.seconds }
            .mapNotNull { (path, r) -> vm.gameByPath(path)?.let { it to r } }
    }
    // X or Start asks first; the question goes after a few seconds, or when focus moves on.
    LaunchedEffect(vm.playTimeArmed) { if (vm.playTimeArmed != null) { delay(4_000); vm.playTimeArmed = null } }
    androidx.compose.runtime.DisposableEffect(tab) { onDispose { vm.playTimeArmed = null; vm.playTimeFocus = null } }
    // After a game's time goes, focus stays where it was: on the game that took its place.
    var focusedIndex by remember { mutableIntStateOf(0) }
    val again = remember { FocusRequester() }
    var count by remember { mutableIntStateOf(rows.size) }
    LaunchedEffect(rows.size) {
        if (rows.size < count && rows.isNotEmpty()) { focusedIndex = focusedIndex.coerceAtMost(rows.size - 1); requestFocusWhenReady(again) }
        else if (rows.isEmpty()) requestFocusWhenReady(first)
        count = rows.size
    }
    fun focusMods(i: Int, path: String) = Modifier
        .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
        .then(if (i == focusedIndex) Modifier.focusRequester(again) else Modifier)
    fun onFocus(i: Int, path: String) {
        focusedIndex = i
        vm.playTimeFocus = path
        if (vm.playTimeArmed != null && vm.playTimeArmed != path) vm.playTimeArmed = null
    }
    val allArmed = vm.playTimeArmed == ALL
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Play time"), style = Type.headline, color = Palette.Text)
                Text(
                    when (tab) {
                        PlayTab.Games -> tr("The time each game was on the screen, played from Deckard.")
                        PlayTab.Sessions -> tr("Each time you played. Back in the same game within 10 minutes is the same session.")
                        PlayTab.Stats -> tr("When, how long and what you play.")
                    },
                    style = Type.body, color = Palette.Dim,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                if (allArmed) {
                    Text(tr("Start again"), color = Palette.Error, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(tr("removes all play time"), style = Type.label, color = Palette.Error)
                } else {
                    Text(if (vm.totalPlaySeconds > 0) playtime(vm.totalPlaySeconds) else tr("None yet"), color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(tr("in {0}", gameCount(rows.size)), style = Type.label, color = Palette.Dim)
                }
            }
        }
        TabStrip(PlayTab.entries, tab, { it.label }) { vm.plays.pick(it) }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (tab == PlayTab.Sessions) SessionList(vm, vm.plays.all)
            else if (tab == PlayTab.Stats) StatsTab(vm)
            else if (rows.isEmpty()) {
                Text(
                    tr("Play something and its time shows up here."), style = Type.body, color = Palette.Dim,
                    modifier = Modifier.padding(24.dp).focusRequester(first),
                )
            } else if (vm.playTimeGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(132.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(rows, key = { _, it -> it.first.path }) { i, (game, r) ->
                        FocusCard(
                            onClick = { vm.openDetails(game) },
                            modifier = focusMods(i, game.path),
                            padding = PaddingValues(8.dp),
                            onFocus = { onFocus(i, game.path) },
                        ) {
                            val system = vm.systemOf(game)
                            Box {
                                Cover(vm.coverFor(game), system, Modifier.fillMaxWidth().aspectRatio(0.75f), radius = 10.dp)
                                Text(
                                    "${i + 1}", style = Type.label, color = Palette.Text,
                                    modifier = Modifier.padding(6.dp).clip(Shape.chip).background(Palette.Bg.copy(alpha = 0.8f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                game.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp),
                            )
                            if (vm.playTimeArmed == game.path) {
                                Text(tr("X again removes it"), color = Palette.Error, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            } else Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (r.seconds < 60) "< 1m" else playtime(r.seconds), color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(" · ${r.count}×", style = Type.label, color = Palette.Dim, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    Modifier.widthIn(max = 820.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(rows, key = { _, it -> it.first.path }) { i, (game, r) ->
                        FocusCard(
                            onClick = { vm.openDetails(game) },
                            modifier = Modifier.fillMaxWidth().then(focusMods(i, game.path)),
                            lift = 1.012f,
                            padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            onFocus = { onFocus(i, game.path) },
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("${i + 1}", style = Type.label, color = Palette.Faint, modifier = Modifier.widthIn(min = 22.dp))
                                val system = vm.systemOf(game)
                                Cover(vm.coverFor(game), system, Modifier.size(44.dp), radius = 8.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(game.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(system?.name, playedAgo(r.last), "${r.count}×").joinToString(" · "),
                                        style = Type.label, color = Palette.Dim, maxLines = 1,
                                    )
                                }
                                if (vm.playTimeArmed == game.path) Text(tr("X again removes its time"), color = Palette.Error, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                else Text(playtime(r.seconds), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        if (tab == PlayTab.Sessions) HintBar("A" to tr("Details"), "L1/R1" to tr("Tabs"), "B" to tr("Back"))
        else if (tab == PlayTab.Stats) HintBar("Y" to tr("Last 7 days, 30 days, year or all"), "L1/R1" to tr("Tabs"), "B" to tr("Back"))
        else if (rows.isEmpty()) HintBar("Y" to if (vm.playTimeGrid) tr("List") else tr("Grid"), "B" to tr("Back"))
        else HintBar("A" to tr("Details"), "Y" to if (vm.playTimeGrid) tr("List") else tr("Grid"), "X" to tr("Remove"), "Start" to tr("Remove all"), "B" to tr("Back"))
    }
}
