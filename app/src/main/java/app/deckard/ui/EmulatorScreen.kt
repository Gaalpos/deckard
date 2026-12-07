package app.deckard.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.deckard.data.Emulators
import app.deckard.data.Storage
import app.deckard.data.Systems

/** Settings → Emulators: every system with the emulator it uses; A on one to change it. */
@Composable
fun EmulatorsScreen(vm: AppViewModel) {
    val systems = vm.systems
    val requesters = remember(systems.size) { List(systems.size) { FocusRequester() } }
    // Back from a system's choice, focus returns to that system.
    LaunchedEffect(systems.size) {
        if (systems.isNotEmpty()) {
            val i = systems.indexOfFirst { it.system.id == vm.emulatorFocus }.coerceAtLeast(0)
            requestFocusWhenReady(requesters[i])
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text("Emulators", style = Type.headline, color = Palette.Text)
            Text("How each system's games run: Deckard's built-in player, RetroArch or a standalone app", style = Type.body, color = Palette.Dim)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (systems.isEmpty()) Text("No systems yet: pick a ROM folder in Settings.", style = Type.body, color = Palette.Dim)
                systems.forEachIndexed { i, sg ->
                    val o = remember(sg.system.id, vm.emulatorTick, vm.resumeTick) { vm.launchOption(sg.system.id) }
                    OptionCard(
                        title = sg.system.name,
                        subtitle = o?.label ?: "No emulator installed",
                        icon = Icons.Rounded.Memory, showCheck = false,
                        requester = requesters[i],
                        onClick = {
                            vm.emulatorFocus = sg.system.id
                            vm.open(Screen.Emulator(sg.system.id))
                        },
                        trailing = if (o == null) { { Tag("Missing", Palette.Error) } } else null,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("DPad" to "Move", "A" to "Change", "B" to "Back")
    }
}

/** Pick how a system's games run: a RetroArch core or a standalone emulator. */
@Composable
fun EmulatorScreen(vm: AppViewModel, s: Screen.Emulator) {
    val context = LocalContext.current
    val system = Systems.byId(s.systemId)
    val options = remember(s.systemId) { Emulators.options(s.systemId) }
    // Re-checked on resume, in case an emulator was just installed.
    val installed = remember(s.systemId, vm.resumeTick) { options.associate { it.id to Emulators.isInstalled(context, it) } }
    val current = remember(s.systemId, vm.emulatorTick, vm.resumeTick) { vm.launchOption(s.systemId) }
    // Installed first, keeping the catalog order within each group.
    val sorted = options.sortedBy { if (installed[it.id] == true) 0 else 1 }
    val first = remember { FocusRequester() }
    LaunchedEffect(s.systemId) { requestFocusWhenReady(first) }
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)) {
            Text("Emulator", style = Type.headline, color = Palette.Text)
            Text(system?.name ?: s.systemId, style = Type.body, color = Palette.Dim)
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                vm.launchError?.let { Text(it, style = Type.body, color = Palette.Error, modifier = Modifier.padding(horizontal = 6.dp)) }
                if (options.isEmpty()) {
                    Text("Deckard doesn't know an emulator for this system yet.", style = Type.body, color = Palette.Dim)
                }
                sorted.forEachIndexed { i, o ->
                    val ok = installed[o.id] == true
                    OptionCard(
                        title = o.label,
                        subtitle = when {
                            !ok -> "Not installed"
                            o.builtIn != null -> "Runs inside Deckard: no other app needed, earns achievements here"
                            o.isRetroArch -> "Core: ${o.core}. RetroArch must have this core downloaded."
                            o.needsFolderAccess -> "Standalone app. Once, in ${o.app.name}'s settings, add this system's folder " +
                                "(${vm.systems.firstOrNull { it.system.id == s.systemId }?.folder?.let { Storage.pretty(it) } ?: "ROMs"}) to its game folders."
                            else -> "Standalone app"
                        },
                        icon = when {
                            o.builtIn != null -> Icons.Rounded.SportsEsports
                            o.isRetroArch -> Icons.Rounded.Memory
                            else -> Icons.Rounded.Apps
                        },
                        selected = o.id == current?.id,
                        enabled = ok,
                        onClick = {
                            vm.chooseEmulator(s.systemId, o)
                            vm.clearLaunchError()
                            vm.back()
                        },
                        requester = if (i == 0) first else null,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        HintBar("DPad" to "Move", "A" to "Use", "B" to "Back")
    }
}
