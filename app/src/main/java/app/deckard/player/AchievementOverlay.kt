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
import app.deckard.data.NoticePlace
import app.deckard.ui.Palette
import app.deckard.ui.Type
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

/** One of the game's achievements, as the player's RetroAchievements client has it. */
data class RaAchievement(
    val id: Int,
    val title: String,
    val description: String,
    val badge: String,
    val lockedBadge: String,
    val points: Int,
    val unlocked: Boolean,
    /** "3/10" and so on, when the achievement counts something; else empty. */
    val progress: String,
    val percent: Float,
) {
    companion object {
        fun parse(json: String): List<RaAchievement> = runCatching {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                RaAchievement(
                    o.getInt("id"), o.optString("title"), o.optString("description"), o.optString("badge"),
                    o.optString("locked"), o.optInt("points"), o.optBoolean("unlocked"), o.optString("progress"),
                    o.optDouble("percent", 0.0).toFloat(),
                )
            }
        }.getOrDefault(emptyList())
    }
}

/** One message over the game: an unlock, the game's start, a leaderboard, an error. */
data class Popup(
    val badge: String?,
    val heading: String,
    val title: String,
    val detail: String?,
    val short: Boolean = false,
    /** Drawn when there's no [badge]. */
    val icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.EmojiEvents,
    /** An achievement earned: it has a sound. */
    val earned: Boolean = false,
)

/**
 * What achievements show over the game: popups one at a time where [place]
 * says (what else is in that corner makes room), leaderboard trackers at the bottom left. Challenge badges and progress
 * counters stay off the screen, so they don't cover the game.
 */
@Composable
fun AchievementOverlay(
    popup: Popup?,
    onPopupDone: () -> Unit,
    trackers: List<String>,
    /** Achievements pinned to stay on screen while playing (top left). */
    pinned: List<RaAchievement> = emptyList(),
    /** The top left is taken (the performance overlay): the pinned ones go on the right, under the speed note. */
    pinnedRight: Boolean = false,
    place: NoticePlace = NoticePlace.Top,
) {
    val notice: @Composable (Modifier) -> Unit = { m ->
        val from: (Int) -> Int = { if (place.bottom) it else -it }
        AnimatedVisibility(
            popup != null, m,
            enter = slideInVertically(initialOffsetY = from) + fadeIn(), exit = slideOutVertically(targetOffsetY = from) + fadeOut(),
        ) {
            popup?.let { PopupCard(it) }
        }
    }
    val pinnedPlace = if (pinnedRight) NoticePlace.TopRight else NoticePlace.TopLeft
    Box(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 36.dp)) {
        if (place != pinnedPlace && place != NoticePlace.BottomLeft) notice(
            Modifier.align(
                when (place) {
                    NoticePlace.Top -> Alignment.TopCenter
                    NoticePlace.TopLeft -> Alignment.TopStart
                    NoticePlace.TopRight -> Alignment.TopEnd
                    NoticePlace.Bottom -> Alignment.BottomCenter
                    NoticePlace.BottomLeft -> Alignment.BottomStart
                    NoticePlace.BottomRight -> Alignment.BottomEnd
                },
            ).padding(top = if (place == NoticePlace.TopRight) 12.dp else 0.dp),
        )
        LaunchedEffect(popup) {
            if (popup != null) {
                delay(if (popup.short) 2_500 else 4_500)
                onPopupDone()
            }
        }

        Column(
            Modifier.align(if (pinnedRight) Alignment.TopEnd else Alignment.TopStart).padding(top = if (pinnedRight) 12.dp else 0.dp),
            horizontalAlignment = if (pinnedRight) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (place == pinnedPlace) notice(Modifier)
            // As wide as the widest card, so they line up.
            Column(Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pinned.forEach { PinnedCard(it) }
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
            if (place == NoticePlace.BottomLeft) notice(Modifier)
        }
    }
}

@Composable
private fun PopupCard(p: Popup) {
    Row(
        Modifier.widthIn(max = 560.dp).clip(RoundedCornerShape(22.dp)).background(Palette.Surface.copy(alpha = 0.95f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Badge(p.badge, 56, p.icon)
        Column(Modifier.padding(end = 8.dp)) {
            Text(p.heading, style = Type.label, color = Palette.Accent)
            Text(p.title, style = Type.title, color = Palette.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            p.detail?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = Type.body, color = Palette.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A pinned achievement: small, see-through, with its progress when it counts something. */
@Composable
private fun PinnedCard(a: RaAchievement) {
    Row(
        Modifier.widthIn(max = 300.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.Surface.copy(alpha = 0.78f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Badge(if (a.unlocked) a.badge else a.lockedBadge.ifBlank { a.badge }, 36)
        Column {
            Text(a.title, style = Type.label, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                a.description, style = Type.label, color = Palette.Dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (a.progress.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.width(110.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Palette.Track)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((a.percent / 100f).coerceIn(0f, 1f)).background(Palette.Accent))
                    }
                    Text(a.progress, style = Type.label, color = Palette.Accent)
                }
            }
        }
    }
}

@Composable
internal fun Badge(url: String?, size: Int, icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.EmojiEvents) {
    val m = Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp))
    if (url.isNullOrBlank()) {
        Box(m.background(Palette.SurfaceHi), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size((size / 2).dp))
        }
    } else {
        AsyncImage(model = url, contentDescription = null, modifier = m.background(Palette.SurfaceHi))
    }
}
