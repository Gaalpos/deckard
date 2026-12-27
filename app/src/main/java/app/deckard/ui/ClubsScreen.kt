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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.Clubs
import app.deckard.tr
import coil3.compose.AsyncImage

/**
 * Clubs: the games people are playing together now, and whether each is in
 * the library. A tab for the followed ones, and one for each site.
 */
@Composable
fun ClubsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadClubs() }
    LaunchedEffect(vm.clubs, vm.systems) { vm.matchClubs() }
    val picks = Clubs.Source.entries.flatMap { vm.clubsShown(it) }
    val keys = picks.map { it.key }
    val requesters = remember(keys) { keys.associateWith { FocusRequester() } }
    var hasFocus by remember { mutableStateOf(false) }
    // On arrival, where it was when coming back, and again on the other tab or if the focused club went away.
    LaunchedEffect(keys, vm.clubTab) {
        val at = vm.clubFocus?.takeIf { it in requesters } ?: keys.firstOrNull()
        vm.clubFocus = at
        requesters[at]?.let { requestFocusWhenReady(it) { hasFocus } }
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Clubs"), style = Type.headline, color = Palette.Text)
            Text(
                vm.clubNote ?: if (vm.clubsLoading) tr("Loading…") else tr("What people are playing together now."),
                style = Type.body, color = if (vm.clubNote != null) Palette.Error else Palette.Dim,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        TabStrip(ClubTab.entries, vm.clubTab, { it.label }) { vm.pickClubTab(it) }
        Column(
            Modifier.weight(1f).fillMaxWidth().onFocusChanged { hasFocus = it.hasFocus }
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val following = vm.clubTab == ClubTab.Following
                if (following && picks.isEmpty() && !vm.clubsLoading) Text(
                    if (vm.clubsFollowed.isEmpty()) tr("You don't follow any clubs yet. On the other tabs, X on one follows it.")
                    else tr("The clubs you follow aren't on the lists right now."),
                    style = Type.body, color = Palette.Dim, modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
                )
                Clubs.Source.entries.forEach { source ->
                    val answer = vm.clubs[source] ?: return@forEach
                    val shown = vm.clubsShown(source)
                    // A site's own tab, or in Following only the sites with a followed club.
                    if (if (following) shown.isEmpty() else vm.clubTab.source != source) return@forEach
                    // Nothing yet and still asking: the line above says so.
                    if (answer.picks.isEmpty() && answer.error == null && vm.clubsLoading) return@forEach
                    // On its own tab, the tab already names it.
                    if (following) Section(source.label)
                    if (answer.error != null || answer.picks.isEmpty()) Text(
                        (answer.error ?: tr("Nothing running right now")) + if (answer.picks.isNotEmpty()) tr(" · this is the last list") else "",
                        style = Type.body, color = Palette.Dim, modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    shown.forEach { p ->
                        key(p.key) {
                            ClubRow(
                                vm, p, requesters[p.key],
                                if (keys.size < 2) Modifier else when (p.key) {
                                    keys.first() -> Modifier.wrapFocus(up = requesters[keys.last()])
                                    keys.last() -> Modifier.wrapFocus(down = requesters[keys.first()])
                                    else -> Modifier
                                },
                            )
                        }
                    }
                }
            }
        }
        if (picks.isEmpty()) HintBar("L1/R1" to tr("Tabs"), "Start" to tr("Reload"), "B" to tr("Back"))
        else HintBar(
            "A" to tr("Open"), "X" to if (vm.clubTab == ClubTab.Following) tr("Unfollow") else tr("Follow"), "Y" to tr("Web page"),
            "L1/R1" to tr("Tabs"), "Start" to tr("Reload"), "B" to tr("Back"),
        )
    }
}

@Composable
private fun ClubRow(vm: AppViewModel, p: Clubs.Pick, requester: FocusRequester?, modifier: Modifier) {
    val local = vm.clubLocal[p.key]
    FocusCard(
        onClick = { if (local != null) vm.openDetails(local) else vm.openClubPage(p) },
        modifier = modifier.fillMaxWidth(), requester = requester, lift = 1.012f,
        padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        onFocus = { vm.clubFocus = p.key },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Palette.Track),
                contentAlignment = Alignment.Center,
            ) {
                if (p.cover != null) AsyncImage(p.cover, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                else Icon(Icons.Rounded.Forum, contentDescription = null, tint = Palette.Dim, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f)) {
                if (p.title != null) Text(
                    listOfNotNull(p.name, p.period).joinToString(" · "), style = Type.label, color = Palette.Accent,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(p.title ?: p.name, style = Type.title, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                listOfNotNull(p.console, p.detail).joinToString(" · ").ifEmpty { null }?.let {
                    Text(it, style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                p.more?.let { Text(it, style = Type.label, color = Palette.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // In Following, every one is.
                if (vm.clubTab != ClubTab.Following && p.key in vm.clubsFollowed) Tag(tr("Following"))
                if (p.title == null) Text(tr("No game now"), style = Type.label, color = Palette.Dim)
                else {
                    timeLeft(p.ends)?.let { Text(it, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                    if (local != null) Tag(tr("In your library")) else Tag(tr("Not in your library"), Palette.Dim)
                }
            }
        }
    }
}

/** "5 days left", "7 h left"; null when the end isn't known. */
private fun timeLeft(ends: Long): String? {
    if (ends <= 0) return null
    val ms = ends - System.currentTimeMillis()
    val hours = ms / 3_600_000
    return when {
        ms <= 0 -> tr("Ended")
        hours < 1 -> tr("Ends soon")
        hours < 24 -> tr("{0} h left", hours)
        // Today counts, as the clubs' own pages say it.
        else -> tr("{0} days left", (ms + 86_399_999) / 86_400_000)
    }
}
