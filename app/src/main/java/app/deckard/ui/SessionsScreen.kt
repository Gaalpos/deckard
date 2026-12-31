package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.PlaySession
import app.deckard.tr

/** Every play, newest first, day by day: two on the same day are two rows. */
@Composable
fun SessionList(vm: AppViewModel, sessions: List<PlaySession>, modifier: Modifier = Modifier, named: Boolean = true) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    if (sessions.isEmpty()) {
        Text(
            tr("Each time you play is kept here from now on, with its hours. What you played before only has a total."),
            style = Type.body, color = Palette.Dim, modifier = Modifier.padding(24.dp).focusRequester(first).focusable(),
        )
        return
    }
    val days = remember(sessions) { sessions.groupBy(::sessionDay).toList() }
    LazyColumn(
        modifier.widthIn(max = 820.dp).fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        days.forEachIndexed { d, (day, list) ->
            item(key = "day:$day") {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = if (d == 0) 0.dp else 8.dp)) {
                    Text(dayName(day).uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.weight(1f))
                    Text(sessionCount(list.size) + " · " + playtime(list.sumOf { it.seconds }), style = Type.label, color = Palette.Dim)
                }
            }
            items(list, key = { "${it.start}:${it.other}:${it.path}" }) { s ->
                val game = vm.gameByPath(s.path)
                FocusCard(
                    onClick = { game?.let { vm.openDetails(it) } },
                    modifier = Modifier.fillMaxWidth().then(if (s === sessions.first()) Modifier.focusRequester(first) else Modifier),
                    lift = 1.012f, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        val system = game?.let { vm.systemOf(it) }
                        if (named) Cover(game?.let { vm.coverFor(it) }, system, Modifier.size(44.dp), radius = 8.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (named) game?.title ?: java.io.File(s.path).nameWithoutExtension else sessionTimes(s),
                                color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val note = listOfNotNull(sessionTimes(s).takeIf { named }, system?.name?.takeIf { named }, tr("Another device").takeIf { s.other })
                            if (note.isNotEmpty()) Text(note.joinToString(" · "), style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(playtime(s.seconds), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** One game's plays (from its options). */
@Composable
fun GameSessionsScreen(vm: AppViewModel, path: String) {
    val list = vm.plays.of(path)
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Play sessions"), style = Type.headline, color = Palette.Text)
            Text(
                listOfNotNull(vm.gameByPath(path)?.title, sessionCount(list.size), playtime(list.sumOf { it.seconds })).joinToString(" · "),
                style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) { SessionList(vm, list, named = false) }
        HintBar("DPad" to tr("Move"), "A" to tr("Details"), "B" to tr("Back"))
    }
}
