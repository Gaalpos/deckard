package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.deckard.data.Artwork
import app.deckard.data.CoverCandidate
import app.deckard.tr
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * A game's Options → Find a cover: every picture the sources have for it,
 * grouped by source. A on one makes it the game's cover (picked covers come
 * before ES-DE's and the automatic download); "Search for" tries other words.
 */
@Composable
fun CoverSearchScreen(vm: AppViewModel, s: Screen.CoverSearch) {
    val st = vm.coverSearch?.takeIf { it.path == s.path }
    val game = vm.gameByPath(s.path)
    if (st == null || game == null) {
        LaunchedEffect(Unit) { if (vm.screen == s) vm.back() }
        return
    }
    val system = vm.systemOf(game)
    val first = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(st.query) }
    LaunchedEffect(Unit) { requestFocusWhenReady(first) }
    LaunchedEffect(editing) { if (editing) runCatching { field.requestFocus() } }
    val picked = vm.hasPickedCover(game)

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text(tr("Find a cover"), style = Type.headline, color = Palette.Text)
            Text(
                listOfNotNull(game.title, system?.name).joinToString(" · "),
                style = Type.body, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(170.dp),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (editing) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.take(80) },
                        label = { Text(tr("Search for")) }, singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Palette.Accent, unfocusedBorderColor = Palette.Faint,
                            focusedLabelColor = Palette.Accent, unfocusedLabelColor = Palette.Dim,
                            cursorColor = Palette.Accent, focusedTextColor = Palette.Text, unfocusedTextColor = Palette.Text,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { editing = false; vm.searchCovers(text) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(field),
                    )
                } else {
                    OptionCard(
                        title = tr("Search for “{0}”", st.query),
                        subtitle = tr("A to look for other words (another title, or its name in another region)"),
                        icon = Icons.Rounded.Search, showCheck = false,
                        requester = first,
                        onClick = { text = st.query; editing = true },
                    )
                }
            }
            if (picked) item(span = { GridItemSpan(maxLineSpan) }) {
                OptionCard(
                    title = tr("Automatic cover"),
                    subtitle = tr("Stop using the one you picked: back to ES-DE's or the downloaded one"),
                    icon = Icons.Rounded.AutoAwesome, showCheck = false,
                    onClick = { vm.unpickCover(game) },
                )
            }
            st.error?.let { e ->
                item(span = { GridItemSpan(maxLineSpan) }) { Text(e, style = Type.body, color = Palette.Accent, modifier = Modifier.padding(start = 6.dp)) }
            }
            section("libretro-thumbnails", st.libretro, tr("No close names in the collection"), vm, st.saving)
            section("RetroAchievements", st.ra, if (vm.raUser == null) tr("Sign in to RetroAchievements to see its pictures") else tr("Not found on RetroAchievements"), vm, st.saving)
            section("Wikipedia", st.wikipedia, tr("No article with a picture"), vm, st.saving)
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(12.dp)) }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Use as cover"), "B" to tr("Back"))
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.section(
    title: String,
    list: List<CoverCandidate>?,
    none: String,
    vm: AppViewModel,
    saving: String?,
) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        Column(Modifier.padding(start = 6.dp, top = 10.dp)) {
            Text(title.uppercase(), style = Type.label, color = Palette.Accent)
            when {
                list == null -> Text(tr("Looking…"), style = Type.body, color = Palette.Dim)
                list.isEmpty() -> Text(none, style = Type.body, color = Palette.Dim)
            }
        }
    }
    if (list != null) items(list, key = { title + it.url }) { c -> CandidateCard(c, saving == c.url) { vm.pickCover(c) } }
}

@Composable
private fun CandidateCard(c: CoverCandidate, saving: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val request = remember(c.url) {
        ImageRequest.Builder(context).data(c.url).crossfade(true)
            .httpHeaders(NetworkHeaders.Builder().set("User-Agent", Artwork.USER_AGENT).build())
            .build()
    }
    FocusCard(onClick, Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) { _ ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(10.dp)).background(Palette.Track),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(model = request, contentDescription = c.label, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                if (saving) Text(tr("Saving…"), style = Type.label, color = Palette.Text, modifier = Modifier.background(Palette.Bg.copy(alpha = 0.8f)).padding(6.dp))
            }
            Text(c.label, style = Type.label, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
