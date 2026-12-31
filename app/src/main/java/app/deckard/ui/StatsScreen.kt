package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.Lang
import app.deckard.data.PlayStats
import app.deckard.data.StatsPeriod
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** The plays of [period] added up, worked out off the main thread. */
@Composable
fun rememberStats(vm: AppViewModel, period: StatsPeriod): PlayStats? {
    val all = vm.plays.all
    return produceState<PlayStats?>(null, all, period) {
        val zone = ZoneId.systemDefault()
        value = withContext(Dispatchers.Default) { PlayStats.of(all, period.since(LocalDate.now(), zone), zone) }
    }.value
}

/** Play time → Stats: when, how long and what you play. Y changes how far back. */
@Composable
fun StatsTab(vm: AppViewModel) {
    val period = vm.plays.period
    val stats = rememberStats(vm, period) ?: return
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { vm.plays.loadGenres(); requestFocusWhenReady(first) }
    // Totals from before plays were kept one by one count too, for all time.
    val everything = period == StatsPeriod.All
    val byGame = if (everything) vm.played.mapValues { it.value.seconds }.filterValues { it > 0 } else stats.byGame
    val total = if (everything) vm.totalPlaySeconds else stats.seconds
    fun top(key: (String) -> String?): List<Pair<String, Long>> =
        byGame.entries.groupBy({ key(it.key) }, { it.value }).mapNotNull { (k, v) -> k?.let { it to v.sum() } }.sortedByDescending { it.second }
    val genres = top { vm.plays.genres[it] ?: tr("Not known") }.sortedBy { it.first == tr("Not known") }
    val systems = top { p -> vm.gameByPath(p)?.let { vm.systemOf(it)?.name } ?: tr("Not known") }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 980.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FocusCard(onClick = { vm.plays.nextPeriod() }, modifier = Modifier.fillMaxWidth(), requester = first, lift = 1.008f) {
                Text(period.label.uppercase(), style = Type.label, color = Palette.Accent)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Figure(tr("Time played"), if (total > 0) playtime(total) else "0m")
                    Figure(tr("Sessions"), "${stats.sessions}")
                    Figure(tr("Each session, about"), if (stats.sessions > 0) playtime(stats.average) else "–")
                    Figure(tr("Days in a row"), "${remember(stats) { stats.streak(LocalDate.now()) }}")
                }
                val since = vm.plays.all.lastOrNull()
                if (everything) Text(
                    if (since == null) tr("Hours and days are counted from your next game on.")
                    else tr("Sessions, hours and days are counted since {0}; time and games, since the start.", dayName(sessionDay(since)).lowercase(Lang.locale)),
                    style = Type.label, color = Palette.Dim, modifier = Modifier.padding(top = 8.dp),
                )
            }
            if (stats.sessions > 0) {
                val peak = stats.hours.indices.maxBy { stats.hours[it] }
                Chart(
                    tr("Hours you play most"), tr("Most around {0} · {1}", hourName(peak), playtime(stats.hours[peak])),
                    stats.hours, { h -> if (h % 6 == 0) hourName(h) else null }, Modifier.fillMaxWidth(),
                )
                val bars = remember(stats, period) { overTime(stats, period) }
                val best = bars.maxBy { it.second }
                Chart(
                    if (period == StatsPeriod.Year || everything) tr("Month by month") else tr("Day by day"), tr("Most: {0} · {1}", best.third, playtime(best.second)),
                    bars.map { it.second }, { i -> bars[i].first }, Modifier.fillMaxWidth(),
                )
                Pair {
                    val day = stats.weekdays.indices.maxBy { stats.weekdays[it] }
                    Chart(
                        tr("Days of the week"),
                        tr("Most on {0} · {1}", DayOfWeek.of(day + 1).getDisplayName(TextStyle.FULL_STANDALONE, Lang.locale), playtime(stats.weekdays[day])),
                        stats.weekdays, { DayOfWeek.of(it + 1).getDisplayName(TextStyle.SHORT_STANDALONE, Lang.locale) }, Modifier.weight(1f).fillMaxHeight(),
                    )
                    val names = listOf("<15m", "15–30m", "30–60m", "1–2h", "2h+")
                    Chart(
                        tr("How long each time"),
                        stats.longest?.let { s -> tr("Longest: {0}", playtime(s.seconds)) + (vm.gameByPath(s.path)?.let { " · " + it.title } ?: "") }.orEmpty(),
                        stats.lengths.map { it.toLong() }, { names[it] }, Modifier.weight(1f).fillMaxHeight(), tall = { "$it" },
                    )
                }
            }
            if (byGame.isNotEmpty()) {
                Pair {
                    Ranking(
                        tr("Genres"),
                        when {
                            vm.plays.genresBusy -> tr("Looking up genres…")
                            genres.any { it.first == tr("Not known") } && vm.raUser == null -> tr("From ES-DE and, signed in, from RetroAchievements")
                            else -> null
                        },
                        genres, total, Modifier.weight(1f).fillMaxHeight(),
                    )
                    Ranking(tr("Systems"), null, systems, total, Modifier.weight(1f).fillMaxHeight())
                }
                Text(tr("Most played").uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 8.dp, top = 6.dp))
                byGame.entries.sortedByDescending { it.value }.mapNotNull { (p, s) -> vm.gameByPath(p)?.let { it to s } }.take(5).forEach { (game, secs) ->
                    FocusCard(onClick = { vm.openDetails(game) }, modifier = Modifier.fillMaxWidth(), lift = 1.008f, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Cover(vm.coverFor(game), vm.systemOf(game), Modifier.size(40.dp), radius = 8.dp)
                            Text(game.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(playtime(secs), color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else Text(
                if (everything) tr("Play something and its time shows up here.") else tr("Nothing played in this time. Y looks further back."),
                style = Type.body, color = Palette.Dim, modifier = Modifier.padding(8.dp),
            )
        }
    }
}

/** (label under the bar or null, seconds, full name) for each day, or each of the last 12 months. */
private fun overTime(stats: PlayStats, period: StatsPeriod): List<Triple<String?, Long, String>> {
    val today = LocalDate.now()
    if (period == StatsPeriod.Week || period == StatsPeriod.Month) {
        val n = if (period == StatsPeriod.Week) 7 else 30
        return (n - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            val label = if (n == 7) d.dayOfWeek.getDisplayName(TextStyle.SHORT_STANDALONE, Lang.locale) else if (back % 7 == 0) d.format(DateTimeFormatter.ofPattern("d MMM", Lang.locale)) else null
            Triple(label, stats.days[d] ?: 0L, dayName(d).lowercase(Lang.locale))
        }
    }
    val months = stats.days.entries.groupBy({ YearMonth.from(it.key) }, { it.value }).mapValues { it.value.sum() }
    return (11 downTo 0).map { back ->
        val m = YearMonth.from(today).minusMonths(back.toLong())
        Triple(
            m.month.getDisplayName(TextStyle.SHORT_STANDALONE, Lang.locale), months[m] ?: 0L,
            m.format(DateTimeFormatter.ofPattern("LLLL yyyy", Lang.locale)),
        )
    }
}

/** Two cards side by side, as tall as the taller one. */
@Composable
private fun Pair(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
private fun RowScope.Figure(label: String, value: String) {
    Column(Modifier.weight(1f)) {
        Text(value, color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        Text(label, style = Type.label, color = Palette.Dim, maxLines = 2)
    }
}

/**
 * Bars of one measure: the accent, brightest on the highest, which [says] names.
 * [label]: what goes under bar i; [tall]: a number over each bar, when there are few.
 */
@Composable
private fun Chart(title: String, says: String, values: List<Long>, label: (Int) -> String?, modifier: Modifier, tall: ((Long) -> String)? = null) {
    val most = values.max().coerceAtLeast(1)
    FocusCard(onClick = {}, modifier = modifier.clearAndSetSemantics { contentDescription = "$title. $says" }, lift = 1.008f) {
        Text(title, style = Type.title, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(says, style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            values.forEachIndexed { i, v ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.height(if (tall != null) 88.dp else 76.dp).fillMaxWidth(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                        if (tall != null && v > 0) Text(tall(v), style = Type.label, color = Palette.Text, maxLines = 1)
                        if (v > 0) Box(
                            Modifier.widthIn(max = 44.dp).fillMaxWidth().height((70f * v / most).coerceAtLeast(3f).dp)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(Palette.Accent.copy(alpha = if (v == most) 1f else 0.5f)),
                        )
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.Faint))
                    Text(
                        label(i).orEmpty(), color = Palette.Dim, fontSize = 11.sp, maxLines = 1, softWrap = false,
                        modifier = Modifier.padding(top = 3.dp).wrapContentWidth(if (i == 0 && values.size > 12) Alignment.Start else if (i == values.lastIndex && values.size > 12) Alignment.End else Alignment.CenterHorizontally, unbounded = true),
                    )
                }
            }
        }
    }
}

/** The first five of [rows] by time, the rest together. */
@Composable
private fun Ranking(title: String, note: String?, rows: List<Pair<String, Long>>, total: Long, modifier: Modifier) {
    val shown = if (rows.size <= 6) rows else rows.take(5) + (tr("Others") to rows.drop(5).sumOf { it.second })
    val most = shown.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    FocusCard(onClick = {}, modifier = modifier, lift = 1.008f) {
        Text(title, style = Type.title, color = Palette.Text)
        if (note != null) Text(note, style = Type.label, color = Palette.Dim, maxLines = 2)
        shown.forEach { (name, secs) ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text(name, color = Palette.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(playtime(secs) + if (total > 0) " · ${Math.round(secs * 100.0 / total)}%" else "", style = Type.label, color = Palette.Dim, maxLines = 1)
            }
            Spacer(Modifier.height(3.dp))
            Box(Modifier.fillMaxWidth((secs.toFloat() / most).coerceIn(0.01f, 1f)).height(6.dp).clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(Palette.Accent))
        }
    }
}
