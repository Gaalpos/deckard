package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.RaProgress
import app.deckard.data.RaUnlock

/** Shelf menu → Achievements: your points, the last month's unlocks, and every game you've earned in. */
@Composable
fun AchievementsScreen(vm: AppViewModel) {
    val first = remember { FocusRequester() }
    val o = vm.raOverview
    LaunchedEffect(o != null, vm.raOverviewError) { requestFocusWhenReady(first) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        when {
            vm.raUser == null -> Message(
                "Achievements", "Sign in to RetroAchievements to see your points and progress for every game.",
                "Sign in", Icons.AutoMirrored.Rounded.Login, first,
            ) { vm.open(Screen.RaSignIn) }
            o == null && vm.raOverviewError != null -> Message(
                "Couldn't load your achievements", vm.raOverviewError!!, "Try again", Icons.Rounded.Refresh, first,
            ) { vm.loadOverview() }
            o == null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                ExpressiveLoading(44.dp)
                Spacer(Modifier.height(12.dp))
                Text("Loading your achievements…", style = Type.body, color = Palette.Dim)
            }
            else -> {
                val games = remember(o) { o.games.sortedByDescending { it.lastUnlock.orEmpty() } }
                val mastered = games.count { it.award == "mastered" }
                val beaten = games.count { it.award?.startsWith("beaten") == true || it.award == "completed" }
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Thumb(o.avatarUrl, 56.dp, shape = CircleShape)
                    Column(Modifier.weight(1f)) {
                        Text(o.user, style = Type.headline, color = Palette.Text, maxLines = 1)
                        Text(
                            listOfNotNull(
                                "${num(o.points)} points",
                                o.softcorePoints.takeIf { it > 0 }?.let { "${num(it)} softcore" },
                                o.retroPoints.takeIf { it > 0 }?.let { "${num(it)} RetroPoints" },
                            ).joinToString(" · "),
                            style = Type.body, color = Palette.Dim, maxLines = 1,
                        )
                    }
                    Stat("${games.size}", "games")
                    Stat("$beaten", "beaten")
                    Stat("$mastered", "mastered")
                }
                if (vm.raOverviewLoading) Text("Updating…", style = Type.label, color = Palette.Faint, modifier = Modifier.padding(start = 24.dp))
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        Modifier.widthIn(max = 820.dp).fillMaxSize(),
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (o.recent.isNotEmpty()) {
                            item { Label("Unlocked in the last 30 days · ${o.recent.size}") }
                            items(o.recent.take(8), key = { "u${it.id}${it.date}" }) { u ->
                                val game = vm.raLocal[u.gameId]
                                UnlockRow(u, if (u === o.recent.first()) first else null) { game?.let { vm.openDetails(it) } }
                            }
                        }
                        item { Label("Your games · newest unlock first") }
                        if (games.isEmpty()) item { Text("No achievements yet. Play a game with some to start.", style = Type.body, color = Palette.Dim) }
                        items(games, key = { "g${it.id}" }) { g ->
                            val game = vm.raLocal[g.id]
                            GameProgressRow(g, game != null, if (o.recent.isEmpty() && g === games.first()) first else null) {
                                game?.let { vm.openDetails(it) }
                            }
                        }
                    }
                }
            }
        }
        HintBar("A" to "Details", "B" to "Back")
    }
}

@Composable
private fun Message(title: String, body: String, action: String, icon: androidx.compose.ui.graphics.vector.ImageVector, first: FocusRequester, onAction: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(title, style = Type.title, color = Palette.Text, textAlign = TextAlign.Center)
        Text(body, style = Type.body, color = Palette.Dim, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 480.dp))
        Spacer(Modifier.height(4.dp))
        PillButton(action, onAction, icon = icon, requester = first)
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 6.dp)) {
        Text(value, color = Palette.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, style = Type.label, color = Palette.Dim)
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = Type.label, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 2.dp))
}

@Composable
private fun TapRow(first: FocusRequester?, onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    FocusCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().then(if (first != null) Modifier.focusRequester(first) else Modifier),
        lift = 1.012f,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun UnlockRow(u: RaUnlock, first: FocusRequester?, onClick: () -> Unit) {
    TapRow(first, onClick) {
        Thumb(u.badgeUrl, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(u.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(u.description, color = Palette.Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "${u.gameTitle} · ${ago(u.date)}" + if (u.hardcore) "" else " · softcore",
                color = if (u.hardcore) Palette.Accent else Palette.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text("${u.points}", color = if (u.hardcore) Palette.Accent else Palette.Soft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun GameProgressRow(g: RaProgress, inLibrary: Boolean, first: FocusRequester?, onClick: () -> Unit) {
    TapRow(first, onClick) {
        Thumb(g.iconUrl, 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    g.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                g.award?.let { awardLabel(it) }?.let { Tag(it, Palette.Accent) }
                if (!inLibrary) Tag("Not in library", Palette.Dim)
            }
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WavyProgress(g.fraction, Modifier.weight(1f), color = if (g.earnedHardcore >= g.earned) Palette.Accent else Palette.Soft)
                Text("${maxOf(g.earned, g.earnedHardcore)}/${g.total}", style = Type.label, color = Palette.Dim, maxLines = 1)
            }
            Text(
                listOfNotNull(g.console, g.lastUnlock?.let { "last unlock ${ago(it)}" }).joinToString(" · "),
                color = Palette.Faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
