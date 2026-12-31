package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.BackTarget
import app.deckard.data.PlayerSettings
import app.deckard.data.Shortcut
import app.deckard.data.keyName
import app.deckard.tr
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** The pictures the Screenshot shortcut saved, newest first. */
@Composable
fun ScreenshotsScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.loadScreenshots() }
    val shots = vm.screenshots
    AskOnce(vm)
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(Modifier.weight(1f)) {
                Text(tr("Screenshots"), style = Type.headline, color = Palette.Text)
                Text(screenshotHow(vm.player), style = Type.body, color = Palette.Dim)
            }
            if (!shots.isNullOrEmpty()) Text("${shots.size}", color = Palette.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (shots == null) return@Box
            if (shots.isEmpty()) {
                val here = remember { FocusRequester() }
                LaunchedEffect(Unit) { requestFocusWhenReady(here) }
                Text(
                    tr("None yet. The ones you take show up here."), style = Type.body, color = Palette.Dim,
                    modifier = Modifier.padding(24.dp).focusRequester(here).focusable(),
                )
                return@Box
            }
            // Where it was: the picture just looked at, or the one that took a deleted one's place.
            val at = vm.screenshotIndex.coerceIn(0, shots.lastIndex)
            val state = rememberLazyGridState(initialFirstVisibleItemIndex = at)
            val target = remember { FocusRequester() }
            LaunchedEffect(shots.size) { requestFocusWhenReady(target) }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(210.dp),
                state = state,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(shots, key = { _, it -> it.file.path }) { i, shot ->
                    FocusCard(
                        onClick = { vm.screenshotIndex = i; vm.open(Screen.ScreenshotView) },
                        modifier = if (i == at) Modifier.focusRequester(target) else Modifier,
                        padding = PaddingValues(8.dp),
                        onFocus = {
                            vm.screenshotIndex = i
                            if (vm.screenshotArmed != shot.file.path) vm.screenshotArmed = null
                        },
                    ) {
                        AsyncImage(
                            model = shot.file, contentDescription = shot.title, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(Color.Black),
                        )
                        Text(
                            shot.title, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                        )
                        // In from the card's round corners.
                        val inset = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 4.dp)
                        if (vm.screenshotArmed == shot.file.path) {
                            Text(tr("X again deletes it"), modifier = inset, color = Palette.Error, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        } else Text(shot.taken, modifier = inset, style = Type.label, color = Palette.Dim, maxLines = 1)
                    }
                }
            }
        }
        if (shots.isNullOrEmpty()) HintBar("B" to tr("Back"))
        else HintBar("A" to tr("Open"), "Y" to tr("Share"), "X" to tr("Delete"), "B" to tr("Back"))
    }
}

/** One screenshot over the whole screen; left and right (or L1 and R1) for the next ones. */
@Composable
fun ScreenshotViewScreen(vm: AppViewModel) {
    val shots = vm.screenshots.orEmpty()
    val here = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(here) }
    LaunchedEffect(shots.isEmpty()) { if (shots.isEmpty()) vm.back() }   // the last one was deleted
    AskOnce(vm)
    val shot = shots.getOrNull(vm.screenshotIndex.coerceAtMost(shots.lastIndex)) ?: return
    Column(
        Modifier.fillMaxSize().background(Color.Black).focusRequester(here)
            .onPreviewKeyEvent { e ->
                val dir = when (e.key) { Key.DirectionLeft -> -1; Key.DirectionRight -> 1; else -> return@onPreviewKeyEvent false }
                if (e.type == KeyEventType.KeyDown) vm.nextScreenshot(dir)
                true
            }
            .focusable(),
    ) {
        AsyncImage(
            model = shot.file, contentDescription = shot.title, contentScale = ContentScale.Fit,
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().background(Palette.Bg).padding(horizontal = 24.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(shot.title, color = Palette.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (vm.screenshotArmed == shot.file.path) Text(tr("X again deletes it"), color = Palette.Error, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            else Text(tr("{0} · {1} of {2}", shot.taken, vm.screenshotIndex + 1, shots.size), style = Type.label, color = Palette.Dim)
        }
        HintBar("DPad" to tr("Next"), "Y" to tr("Share"), "X" to tr("Delete"), "B" to tr("Back"))
    }
}

/** The question after the first X goes after a few seconds, or on leaving. */
@Composable
private fun AskOnce(vm: AppViewModel) {
    LaunchedEffect(vm.screenshotArmed) { if (vm.screenshotArmed != null) { delay(4_000); vm.screenshotArmed = null } }
    DisposableEffect(Unit) { onDispose { vm.screenshotArmed = null } }
}

/** How to take one, with the buttons as they're set now. */
private fun screenshotHow(p: PlayerSettings): String {
    val direct = p.backButtons.values.firstOrNull { (it as? BackTarget.Direct)?.shortcut == Shortcut.Screenshot }
    val key = p.shortcutKey(Shortcut.Screenshot)
    val where = if (app.deckard.data.Screenshots.byAndroid) "Pictures/Screenshots" else "Pictures/Deckard"
    return when {
        direct != null -> tr("Your extra button takes one in a game, and so does Screenshot in the right panel. They're also in {0}.", where)
        key != null -> tr("In a game, hold the menu button and press {0}, or use Screenshot in the right panel. They're also in {1}.", keyName(key), where)
        else -> tr("In a game, Screenshot in the right panel takes one. To give it a button: Controls, Custom shortcuts. They're also in {0}.", where)
    }
}
