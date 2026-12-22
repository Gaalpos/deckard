package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
import app.deckard.data.Updates
import kotlinx.coroutines.launch
import java.util.Locale

/** Deckard's maker, for Settings → About: title, address shown, link. */
private val aboutLinks = listOf(
    Triple("Source code", "Deckard on GitHub · github.com/Gaalpos/deckard", "https://github.com/Gaalpos/deckard"),
    Triple("Website", "gaalpos.dev", "https://gaalpos.dev"),
    Triple("Bluesky", "@gaalpos.com", "https://bsky.app/profile/gaalpos.com"),
    Triple("Codeberg", "codeberg.org/gaalpos", "https://codeberg.org/gaalpos"),
    Triple("Ko-fi", "Support Deckard · ko-fi.com/gaalpos", "https://ko-fi.com/gaalpos"),
)

/** Settings → About: where to follow Deckard's maker and support it. A opens the page. */
@Composable
fun AboutSection(last: FocusRequester, first: FocusRequester) {
    val context = LocalContext.current
    val opened = remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    aboutLinks.forEachIndexed { i, (title, shown, url) ->
        val isLast = i == aboutLinks.lastIndex
        OptionCard(
            title = title,
            subtitle = if (opened.value == url) "No browser to open it: $url" else shown,
            icon = when (title) {
                "Source code" -> BrandIcons.GitHub
                "Bluesky" -> BrandIcons.Bluesky
                "Codeberg" -> BrandIcons.Codeberg
                "Ko-fi" -> BrandIcons.KoFi
                else -> Icons.Rounded.Language
            },
            image = if (title == "Website") androidx.compose.ui.res.painterResource(app.deckard.R.drawable.about_website) else null,
            showCheck = false,
            onClick = {
                val ok = runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                opened.value = if (ok) null else url
            },
            requester = if (isLast) last else null,
            modifier = if (isLast) Modifier.wrapFocus(down = first) else Modifier,
        )
    }
}

/** "10.8 MB" */
private fun megabytes(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)

/** "Checked 3 h ago", "Checked just now", or null when never. */
private fun checkedAgo(ms: Long): String? {
    if (ms <= 0) return null
    val min = (System.currentTimeMillis() - ms) / 60_000
    return "checked " + when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 48 * 60 -> "${min / 60} h ago"
        else -> "${min / (24 * 60)} days ago"
    }
}

/** What the update card says about the new version, from its state. */
private fun stateLine(s: UpdateState, version: String): String = when (s) {
    UpdateState.Idle, UpdateState.Checking -> "Android asks before it installs"
    is UpdateState.Downloading -> "Downloading… ${(s.fraction * 100).toInt()}%"
    is UpdateState.Ready -> "Downloaded · A opens Android's installer"
    is UpdateState.NeedsPermission -> "Allow Deckard to install apps: A opens the setting, then come back"
    is UpdateState.Failed -> "${s.message} · A to try again"
}

/**
 * Settings → Deckard: the version card (A checks for a new one), the new
 * version when there is one, and automatic checks on or off.
 */
@Composable
fun UpdateSection(vm: AppViewModel, version: String, open: () -> Unit, requester: FocusRequester?) {
    if (!app.deckard.BuildConfig.SELF_UPDATE) {
        // F-Droid build: updates come through F-Droid.
        OptionCard(
            title = "Deckard $version", subtitle = "Installed from F-Droid, which keeps it up to date",
            icon = Icons.Rounded.Info, showCheck = false, onClick = {}, requester = requester,
        )
        return
    }
    val rel = vm.newRelease
    val u = vm.update
    // One row for the version and its updates: A checks, or opens the new version when there is one.
    OptionCard(
        title = "Deckard $version",
        subtitle = when {
            u is UpdateState.Checking -> "Checking for updates…"
            rel != null && u is UpdateState.Idle -> "${rel.version} is out · A for what's new and install"
            rel != null -> stateLine(u, rel.version)
            u is UpdateState.Failed -> "${u.message} · A to try again"
            else -> listOfNotNull("Up to date", checkedAgo(vm.updateChecked)).joinToString(", ") + " · A checks now"
        },
        icon = if (rel != null) Icons.Rounded.SystemUpdate else Icons.Rounded.Info, showCheck = false,
        onClick = { if (rel != null) open() else vm.checkUpdate() },
        requester = requester,
        trailing = when {
            u is UpdateState.Checking -> { { ExpressiveLoading(30.dp) } }
            rel != null -> { { Tag(rel.version) } }
            else -> null
        },
    )
    OptionCard(
        title = "Check for updates automatically",
        subtitle = "About once a day, from Deckard's releases on GitHub",
        icon = Icons.Rounded.Autorenew, showCheck = false,
        onClick = { vm.toggleUpdateAuto() },
        trailing = { Tag(if (vm.updateAuto) "On" else "Off", if (vm.updateAuto) Palette.Accent else Palette.Dim) },
    )
}

/** A new Deckard: what's new, then A downloads it and opens Android's installer. */
@Composable
fun UpdateScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val rel = vm.newRelease
    val action = remember { FocusRequester() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { requestFocusWhenReady(action) }
    if (rel == null) {
        Column(Modifier.fillMaxSize().background(Palette.Bg)) {
            EmptyView("Deckard is up to date.")
            HintBar("B" to "Back")
        }
        return
    }
    val current = remember { Updates.currentVersion(context) }
    val lines = remember(rel) { Updates.noteLines(rel.notes) }
    val s = vm.update
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Text("Deckard ${rel.version}", style = Type.headline, color = Palette.Text, modifier = Modifier.padding(start = 24.dp, top = 16.dp))
        Text(
            "You have $current · ${megabytes(rel.size)} · from github.com/${Updates.REPO}",
            style = Type.body, color = Palette.Dim,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
        )
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OptionCard(
                title = when (s) {
                    is UpdateState.Downloading -> "Downloading"
                    is UpdateState.Ready -> "Install"
                    is UpdateState.NeedsPermission -> "Allow installs"
                    else -> "Download and install"
                },
                subtitle = stateLine(s, rel.version),
                icon = Icons.Rounded.InstallMobile, showCheck = false,
                requester = action,
                // The notes below have nothing to focus: up and down scroll them.
                modifier = Modifier.widthIn(max = 720.dp).onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { scope.launch { scroll.animateScrollBy(260f) }; true }
                        Key.DirectionUp -> { scope.launch { scroll.animateScrollBy(-260f) }; true }
                        else -> false
                    }
                },
                onClick = { if (s is UpdateState.NeedsPermission) vm.openInstallPermission() else vm.installUpdate() },
                trailing = when (s) {
                    is UpdateState.Downloading -> { { Tag("${(s.fraction * 100).toInt()}%") } }
                    else -> null
                },
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (lines.isEmpty()) Text("No release notes.", style = Type.body, color = Palette.Dim)
                lines.forEach { (text, heading) ->
                    if (heading) {
                        Spacer(Modifier.height(6.dp))
                        Text(text.uppercase(), style = Type.label, color = Palette.Accent)
                    } else {
                        Text(text, style = Type.body, color = Palette.Text)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        if (s is UpdateState.Downloading) HintBar("DPad" to "Scroll", "X" to "Stop", "B" to "Back")
        else HintBar("DPad" to "Scroll", "A" to if (s is UpdateState.NeedsPermission) "Open setting" else "Install", "B" to "Back")
    }
}
