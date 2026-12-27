package app.deckard.wasabi.ui

import androidx.compose.ui.platform.LocalContext
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr

/** The Settings tab: website sign-in, controls, design and which tabs show. (Deckard's accent color is used.) */
@Composable
fun SettingsTab(vm: AppViewModel) {
    CardGrid(vm.listState(HomeTab.Settings)) {
        fullWidthItem("h:web") { Heading(tr("RetroAchievements website"), tr("Only used to add and remove Want to Play games")) }
        fullWidthItem("web") {
            FocusRow("web", vm, onClick = { if (vm.webSignedIn) vm.askSignOut(SignOutKind.Website) else vm.openWebSignIn() }) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (vm.webSignedIn) tr("Signed in") else tr("Not signed in"),
                        color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (vm.webSignedIn) tr("Press A to sign out of the website") else tr("Press A to sign in once"),
                        color = Palette.Dim, fontSize = 11.sp,
                    )
                }
            }
        }
        if (vm.hiddenPlaying.isNotEmpty()) {
            fullWidthItem("h:hidden") { Heading(tr("Playing"), tr("Games you removed from the Playing tab")) }
            fullWidthItem("hidden") {
                FocusRow("hidden", vm, onClick = { vm.showHiddenPlaying() }) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("{0} hidden ", vm.hiddenPlaying.size) + if (vm.hiddenPlaying.size == 1) tr("game") else tr("games"),
                            color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        )
                        Text(tr("Press A to show them in Playing again"), color = Palette.Dim, fontSize = 11.sp)
                    }
                }
            }
        }
        fullWidthItem("h:controls") { Heading(tr("Controls"), tr("What each button does")) }
        controlsHelp().forEachIndexed { i, (button, what) ->
            item(key = "ctl:$i") {
                FocusRow("ctl:$i", vm) {
                    Row(Modifier.width(64.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        button.split('/').forEach { ButtonBadge(if (it == REFRESH) Controls.refresh.label else it) }
                    }
                    Text(what, color = Palette.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        fullWidthItem("h:browselists") { Heading(tr("Browse lists"), tr("Choose which community lists appear in Browse")) }
        items(CommunityKind.entries, key = { "bl:${it.name}" }) { kind ->
            val on = kind.name !in vm.hiddenBrowseLists
            FocusRow("bl:${kind.name}", vm, onClick = { vm.toggleBrowseList(kind) }) {
                Column(Modifier.weight(1f)) {
                    Text(kind.title, color = if (on) Palette.Text else Palette.Dim, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(kind.subtitle, color = Palette.Dim, fontSize = 11.sp)
                }
                Switch(on, dimmed = false)
            }
        }
        fullWidthItem("h:refresh") { Heading(tr("Refresh button"), tr("The button that reloads what you're looking at")) }
        items(RefreshButton.entries, key = { "rb:${it.name}" }) { b ->
            val on = Controls.refresh == b
            FocusRow("rb:${b.name}", vm, onClick = { vm.setRefreshButton(b) }) {
                ButtonBadge(b.label)
                Text(b.label, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (on) Text(tr("Selected"), color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        fullWidthItem("h:design") { Heading(tr("Design"), tr("How the Achievements page looks")) }
        items(DesignStyle.entries, key = { "ds:${it.name}" }) { d ->
            val on = Design.style == d
            FocusRow("ds:${d.name}", vm, onClick = { vm.setDesign(d) }) {
                Column(Modifier.weight(1f)) {
                    Text(d.label, color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(d.blurb, color = Palette.Dim, fontSize = 11.sp)
                }
                if (on) Text(tr("Selected"), color = Palette.Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        fullWidthItem("h:tabs") { Heading(tr("Tabs"), tr("A turns a tab on or off (at least one stays on). Y moves it up, or use the arrows.")) }
        items(vm.tabOrder, key = { "tab:${it.name}" }) { t ->
            val on = t in vm.enabledTabs
            val last = on && vm.enabledTabs.count { it != HomeTab.Settings } == 1
            FocusRow("tab:${t.name}", vm, onClick = { vm.toggleTab(t) }) {
                Text(
                    t.label, color = if (on) Palette.Text else Palette.Dim, fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                MoveArrow(Icons.Rounded.KeyboardArrowUp, tr("Move up")) { vm.moveTab(t, up = true) }
                MoveArrow(Icons.Rounded.KeyboardArrowDown, tr("Move down")) { vm.moveTab(t, up = false) }
                Switch(on, dimmed = last)
            }
        }
    }
}

/** A touch-only arrow for reordering (controllers use Y), kept out of D-pad focus. */
@Composable
private fun MoveArrow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Icon(
        icon, contentDescription = label, tint = Palette.Dim,
        modifier = Modifier.size(28.dp).clip(CircleShape).focusProperties { canFocus = false }
            .clickable(onClick = onClick).padding(3.dp),
    )
}

@Composable
private fun Heading(title: String, sub: String) {
    Column(Modifier.padding(start = 2.dp, top = 10.dp, bottom = 2.dp)) {
        Text(title, color = Palette.Text, fontSize = Type.title(15), fontWeight = Type.titleWeight)
        Text(sub, color = Palette.Dim, fontSize = 11.sp)
    }
}

/** A read-only on/off switch drawn to match the theme (the whole row toggles it). */
@Composable
private fun Switch(on: Boolean, dimmed: Boolean) {
    val track = if (on) Palette.Accent.copy(alpha = if (dimmed) 0.5f else 1f) else Palette.Track
    Box(
        Modifier.size(width = 36.dp, height = 20.dp).clip(RoundedCornerShape(50)).background(track).padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(if (on) Color.Black else Palette.Dim))
    }
}

/** Button → what it does, for the Controls section (keys as ButtonBadge names). */
fun controlsHelp(): List<Pair<String, String>> = listOf(
    "DPad" to tr("Move between items"),
    "A" to tr("Open, select or change"),
    "B" to tr("Go back (closes the keyboard first if it's open)"),
    "X" to tr("Add the game to Want to Play, or remove it (on a game, or the selected game in a list)"),
    "Y" to tr("Sort the library or a system's games, filter achievements, favorite a system, or remove a game from Playing"),
    "L1/R1" to tr("Previous / next tab (on a game: its tabs)"),
    REFRESH to tr("Refresh (pick the button below)"),
    "Start" to tr("Settings"),
)
