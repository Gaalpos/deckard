package app.deckard.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.deckard.ui.Palette
import app.deckard.ui.Type
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** One message at the top of the game: an unlock, the game's start, a leaderboard, an error. */
data class Popup(
    val badge: String?,
    val heading: String,
    val title: String,
    val detail: String?,
    val short: Boolean = false,
)

/**
 * What achievements show over the game: popups one at a time at the top,
 * leaderboard trackers at the bottom left. Challenge badges and progress
 * counters stay off the screen, so they don't cover the game.
 */
@Composable
fun AchievementOverlay(
    popup: Popup?,
    onPopupDone: () -> Unit,
    trackers: List<String>,
) {
    Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 36.dp)) {
        AnimatedVisibility(
            popup != null, Modifier.align(Alignment.TopCenter),
            enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut(),
        ) {
            popup?.let { PopupCard(it) }
        }
        LaunchedEffect(popup) {
            if (popup != null) {
                delay(if (popup.short) 2_500 else 4_500)
                onPopupDone()
            }
        }

        Column(Modifier.align(Alignment.BottomStart), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            trackers.forEach {
                Text(
                    it, style = Type.title, color = Palette.Text,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Palette.Surface.copy(alpha = 0.9f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PopupCard(p: Popup) {
    Row(
        Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(22.dp)).background(Palette.Surface.copy(alpha = 0.95f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(p.badge, 56)
        Column(Modifier.padding(end = 8.dp)) {
            Text(p.heading, style = Type.label, color = Palette.Accent)
            Text(p.title, style = Type.title, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            p.detail?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = Type.body, color = Palette.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Badge(url: String?, size: Int) {
    val m = Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
    if (url.isNullOrBlank()) {
        Box(m.background(Palette.SurfaceHi), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size((size / 2).dp))
        }
    } else {
        AsyncImage(model = url, contentDescription = null, modifier = m.background(Palette.SurfaceHi))
    }
}
