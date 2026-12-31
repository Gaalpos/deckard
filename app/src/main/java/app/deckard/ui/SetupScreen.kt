package app.deckard.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HideImage
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.Lang
import app.deckard.data.HomeLayout
import app.deckard.data.MediaSource
import app.deckard.data.Storage
import app.deckard.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step(val title: String) {
    Welcome(tr("Welcome")),
    Access(tr("Storage")),
    Folder(tr("ROM folder")),
    Artwork(tr("Artwork")),
    Achievements(tr("Achievements")),
    Earning(tr("Earning achievements")),
    Layout(tr("Home screen")),
    Shortcuts(tr("Shortcuts")),
    Scan(tr("Library")),
}

/**
 * First-run setup: storage access → ROM folder → artwork → RetroAchievements
 * (seeing achievements, then earning them) → home layout → shortcuts in games
 * → scan. B goes back a step; every choice can be changed later in Settings.
 */
@Composable
fun SetupScreen(vm: AppViewModel) {
    var step by rememberSaveable { mutableStateOf(Step.Welcome) }
    val esde = remember { vm.findEsDe() }
    BackHandler(enabled = step != Step.Welcome && step != Step.Scan) { step = Step.entries[step.ordinal - 1] }

    fun next() {
        var n = Step.entries[step.ordinal + 1]
        // Skip the access step when Android already allows it.
        if (n == Step.Access && Storage.hasAllFilesAccess()) n = Step.Folder
        step = n
    }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        if (step != Step.Welcome) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(tr("{0} of {1}", step.ordinal, Step.entries.size - 1), style = Type.label, color = Palette.Dim)
                WavyProgress(step.ordinal / (Step.entries.size - 1f), Modifier.weight(1f))
            }
        }
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(Motion.settle()) { it / 4 * dir } + fadeIn()) togetherWith
                    (slideOutHorizontally(Motion.settle()) { -it / 4 * dir } + fadeOut())
            },
            modifier = Modifier.weight(1f),
            label = "setupStep",
        ) { s ->
            when (s) {
                Step.Welcome -> WelcomeStep(::next)
                Step.Access -> AccessStep(vm, ::next)
                Step.Folder -> FolderStep(vm, esde, ::next)
                Step.Artwork -> ArtworkStep(vm, esde, ::next)
                Step.Achievements -> AchievementsStep(vm, ::next)
                Step.Earning -> EarningStep(vm, ::next)
                Step.Layout -> LayoutStep(vm, ::next)
                Step.Shortcuts -> ShortcutsStep(vm, ::next)
                Step.Scan -> ScanStep(vm)
            }
        }
        HintBar("DPad" to tr("Move"), "A" to tr("Select"), "B" to tr("Back"))
    }
}

/** Shared frame for a step: big title, explanation, content, and the Next button. */
@Composable
private fun StepFrame(
    title: String,
    body: String,
    nextLabel: String = tr("Next"),
    nextEnabled: Boolean = true,
    onNext: (() -> Unit)?,
    firstFocus: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val nextFocus = remember { FocusRequester() }
    // Again when Skip becomes Next: signing in took away the field that had the focus.
    LaunchedEffect(nextLabel) { requestFocusWhenReady(firstFocus ?: nextFocus) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight * 1.2f
        val column = Modifier.widthIn(max = if (wide) 720.dp else 560.dp).fillMaxWidth()
        // Title and explanation stay put; only the choices scroll.
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(column.padding(top = 18.dp, bottom = 16.dp)) {
                Text(title, style = Type.display, color = Palette.Text)
                Spacer(Modifier.height(8.dp))
                Text(body, style = Type.body, color = Palette.Dim)
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Room for the focused card to grow without clipping.
                Column(column.padding(horizontal = 6.dp, vertical = 6.dp)) {
                    content()
                    if (onNext != null) {
                        Spacer(Modifier.height(20.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            PillButton(
                                nextLabel, onNext,
                                icon = Icons.AutoMirrored.Rounded.ArrowForward,
                                primary = true, enabled = nextEnabled, requester = nextFocus,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { requestFocusWhenReady(focus) }
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(88.dp).clip(RoundedCornerShape(30.dp)).background(Palette.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = Palette.OnAccent, modifier = Modifier.size(48.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Deckard", style = Type.display.copy(fontSize = 44.sp), color = Palette.Text)
            Spacer(Modifier.height(6.dp))
            Text(tr("Your games, your systems, your achievements."), style = Type.body, color = Palette.Dim)
            Spacer(Modifier.height(28.dp))
            PillButton(tr("Get started"), onNext, icon = Icons.AutoMirrored.Rounded.ArrowForward, primary = true, requester = focus)
            Spacer(Modifier.height(10.dp))
            Text(tr("Takes about a minute"), style = Type.label, color = Palette.Faint)
            Spacer(Modifier.height(26.dp))
            LanguageRow()
        }
    }
}

/** Deckard's language, each by its own name so anyone finds theirs: choosing one shows this page in it. */
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    Text(tr("Language · games start in it too, until you choose another in Settings"), style = Type.label, color = Palette.Dim)
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Lang.Language.entries.forEach { l ->
            PillButton(
                l.label, { if (l != Lang.current || Lang.chosen(context) == null) Lang.choose(context, l) },
                icon = if (l == Lang.current) Icons.Rounded.Check else null,
            )
        }
    }
}

@Composable
private fun AccessStep(vm: AppViewModel, onNext: () -> Unit) {
    val context = LocalContext.current
    // Re-checked whenever Deckard comes back from Android's settings page.
    val granted = remember(vm.resumeTick) { Storage.hasAllFilesAccess() }
    val focus = remember { FocusRequester() }
    LaunchedEffect(granted) { if (granted) onNext() }
    StepFrame(
        title = tr("Storage access"),
        body = tr("Deckard and your emulators open games straight from your ROM folder, so Android needs to let Deckard read your files. On the next page, turn on \"Allow access to manage all files\", then press B to come back."),
        nextEnabled = granted,
        onNext = onNext,
        firstFocus = focus,
    ) {
        OptionCard(
            title = if (granted) tr("Access allowed") else tr("Allow access"),
            subtitle = if (granted) tr("Deckard can read your games.") else tr("Opens Android's settings for Deckard."),
            icon = if (granted) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
            selected = granted,
            onClick = { Storage.requestAllFilesAccess(context) },
            requester = focus,
        )
    }
}

@Composable
private fun FolderStep(vm: AppViewModel, esde: Storage.EsDe?, onNext: () -> Unit) {
    val scope = rememberCoroutineScope()
    var suggestions by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    LaunchedEffect(Unit) {
        suggestions = withContext(Dispatchers.IO) {
            Storage.suggestRomFolders(esde).map { it to Storage.systemFolderCount(it) }
        }
        // Preselect the best guess so setup is a single A press for most people.
        if (vm.romRoot == null) suggestions?.firstOrNull()?.let { vm.chooseRomRoot(it.first) }
    }
    var picked by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val path = uri?.let { Storage.treeUriToPath(it) } ?: return@rememberLauncherForActivityResult
        scope.launch {
            val n = withContext(Dispatchers.IO) { Storage.systemFolderCount(path) }
            picked = path to n
            vm.chooseRomRoot(path)
        }
    }
    val first = remember { FocusRequester() }
    val list = (suggestions.orEmpty() + listOfNotNull(picked)).distinctBy { it.first }
    val current = vm.romRoot
    val currentCount = list.firstOrNull { it.first == current }?.second
    StepFrame(
        title = tr("Where are your games?"),
        body = tr("Pick the folder that holds one folder per system, like ROMs/snes and ROMs/psx. ES-DE's folder names work as they are."),
        nextEnabled = current != null && (currentCount ?: 1) > 0,
        onNext = onNext,
        firstFocus = first,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (suggestions == null) {
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { ExpressiveLoading(40.dp) }
            }
            list.forEachIndexed { i, (path, count) ->
                OptionCard(
                    title = Storage.pretty(path),
                    subtitle = when {
                        path == esde?.romDir -> tr("ES-DE's ROM folder · {0} systems", count)
                        count == 0 -> tr("No system folders found here")
                        else -> tr("{0} systems found", count)
                    },
                    icon = Icons.Rounded.Folder,
                    selected = path == current,
                    onClick = { vm.chooseRomRoot(path) },
                    requester = if (i == 0) first else null,
                    trailing = { if (path == esde?.romDir) Tag("ES-DE") },
                )
            }
            OptionCard(
                title = tr("Choose another folder"),
                subtitle = tr("Browse internal storage or an SD card"),
                icon = Icons.Rounded.CreateNewFolder,
                showCheck = false,
                onClick = { runCatching { picker.launch(null) } },
                requester = if (list.isEmpty() && suggestions != null) first else null,
            )
            if (current != null && list.none { it.first == current }) {
                Text(tr("Current: {0}", Storage.pretty(current)), style = Type.label, color = Palette.Dim)
            }
        }
    }
}

@Composable
private fun ArtworkStep(vm: AppViewModel, esde: Storage.EsDe?, onNext: () -> Unit) {
    val hasEsDe = esde?.mediaDir != null
    LaunchedEffect(Unit) {
        // Default to ES-DE's media when it's there, otherwise to downloading.
        if (!hasEsDe && vm.mediaSource == MediaSource.EsDe) vm.chooseMediaSource(MediaSource.Scrape)
    }
    val first = remember { FocusRequester() }
    StepFrame(
        title = tr("Box art"),
        body = tr("Use the artwork ES-DE has already downloaded, or let Deckard find covers online. You can change this in Settings later."),
        onNext = onNext,
        firstFocus = first,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OptionCard(
                title = tr("Use ES-DE's artwork"),
                subtitle = if (hasEsDe) tr("Found at {0}", Storage.pretty(esde!!.mediaDir!!)) else tr("No ES-DE media folder on this device"),
                icon = Icons.Rounded.Image,
                enabled = hasEsDe,
                selected = vm.mediaSource == MediaSource.EsDe,
                onClick = { vm.chooseMediaSource(MediaSource.EsDe) },
                requester = if (hasEsDe) first else null,
            )
            OptionCard(
                title = tr("Download artwork"),
                subtitle = tr("Covers from the free libretro-thumbnails collection, matched by file name; no account needed"),
                icon = Icons.Rounded.CloudDownload,
                selected = vm.mediaSource == MediaSource.Scrape,
                onClick = { vm.chooseMediaSource(MediaSource.Scrape) },
                requester = if (!hasEsDe) first else null,
            )
            OptionCard(
                title = tr("No artwork for now"),
                subtitle = tr("Just names; you can add artwork later"),
                icon = Icons.Rounded.HideImage,
                selected = vm.mediaSource == MediaSource.None,
                onClick = { vm.chooseMediaSource(MediaSource.None) },
            )
        }
    }
}

@Composable
fun AchievementsStep(vm: AppViewModel, onNext: () -> Unit) {
    var user by rememberSaveable { mutableStateOf(vm.raUser.orEmpty()) }
    var key by rememberSaveable { mutableStateOf("") }
    val signedIn = vm.raUser != null
    LaunchedEffect(Unit) { vm.clearRaError() }
    StepFrame(
        title = tr("See your achievements"),
        body = if (signedIn) tr("Signed in. Press Y on any game to see its achievements.")
        else tr("Sign in to RetroAchievements to see the achievements of your games. You need your username and your Web API key (retroachievements.org → Settings → Authentication), not your password. You can skip this."),
        nextLabel = if (signedIn) tr("Next") else tr("Skip"),
        onNext = onNext,
        firstFocus = null,   // focus Skip/Next, so the keyboard doesn't pop up on its own
    ) {
        if (signedIn) {
            OptionCard(
                title = vm.raUser.orEmpty(),
                subtitle = vm.raProfile?.let { tr("{0} points", it.points) } ?: tr("Signed in"),
                icon = Icons.Rounded.EmojiEvents,
                selected = true,
                onClick = {},
            )
            Spacer(Modifier.height(10.dp))
            PillButton(tr("Sign out"), { vm.signOutRa() })
            return@StepFrame
        }
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Accent,
            unfocusedBorderColor = Palette.Faint,
            focusedLabelColor = Palette.Accent,
            unfocusedLabelColor = Palette.Dim,
            cursorColor = Palette.Accent,
            focusedTextColor = Palette.Text,
            unfocusedTextColor = Palette.Text,
        )
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = user, onValueChange = { user = it },
                label = { Text(tr("Username")) }, singleLine = true,
                shape = RoundedCornerShape(18.dp), colors = fieldColors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = key, onValueChange = { key = it },
                label = { Text(tr("Web API key")) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(18.dp), colors = fieldColors,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            vm.raError?.let { Text(it, style = Type.body, color = Palette.Error) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    if (vm.raBusy) tr("Checking…") else tr("Sign in"),
                    { vm.signInRa(user, key) },
                    icon = Icons.Rounded.EmojiEvents,
                    primary = true,
                    // Stays on while it checks: turned off, it would lose the focus to a field, and the keyboard would cover the error.
                    enabled = user.isNotBlank() && key.isNotBlank(),
                )
                if (vm.raBusy) ExpressiveLoading(32.dp)
            }
        }
    }
}

/** The other sign-in: with the password, for the achievements to unlock in the built-in emulators. */
@Composable
private fun EarningStep(vm: AppViewModel, onNext: () -> Unit) {
    val signedIn = vm.raPlayUser != null
    StepFrame(
        title = tr("Earn achievements in Deckard"),
        body = if (signedIn) tr("Signed in. Games in the built-in emulators unlock achievements on your account, offline too.")
        else tr("A separate sign-in, so games in the built-in emulators unlock achievements on your RetroAchievements account. This one takes your password, once: Deckard doesn't keep it, only the sign-in token RetroAchievements sends back. You can skip this."),
        nextLabel = if (signedIn) tr("Next") else tr("Skip"),
        onNext = onNext,
        firstFocus = null,   // focus Skip/Next, so the keyboard doesn't pop up on its own
    ) {
        if (signedIn) {
            OptionCard(
                title = tr("Earning as {0}", vm.raPlayUser.orEmpty()),
                subtitle = tr("Signed in · unlocks from the built-in player"),
                icon = Icons.Rounded.SportsEsports,
                selected = true,
                onClick = {},
            )
            Spacer(Modifier.height(10.dp))
            PillButton(tr("Sign out"), { vm.signOutPlay() })
        } else RaPlayFields(vm, onDone = {})
    }
}

@Composable
private fun LayoutStep(vm: AppViewModel, onNext: () -> Unit) {
    val first = remember { FocusRequester() }
    StepFrame(
        title = tr("Pick your home screen"),
        body = tr("Switch any time in Settings."),
        onNext = onNext,
        firstFocus = first,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LayoutChoice(
                tr("Shelf"), tr("Like a game console: your games in a row, ready to play"),
                Icons.Rounded.ViewDay, vm.homeLayout == HomeLayout.Shelf,
                { vm.chooseHomeLayout(HomeLayout.Shelf) }, Modifier.weight(1f), first,
            ) { ShelfPreview() }
            LayoutChoice(
                tr("Carousel"), tr("Systems side by side, like ES-DE"),
                Icons.Rounded.ViewCarousel, vm.homeLayout == HomeLayout.Carousel,
                { vm.chooseHomeLayout(HomeLayout.Carousel) }, Modifier.weight(1f), null,
            ) { CarouselPreview() }
            LayoutChoice(
                tr("Grid"), tr("A grid of systems, like Onion OS"),
                Icons.Rounded.GridView, vm.homeLayout == HomeLayout.Grid,
                { vm.chooseHomeLayout(HomeLayout.Grid) }, Modifier.weight(1f), null,
            ) { GridPreview() }
        }
    }
}

/** Fast-forward, rewind and the menu button's shortcuts: off unless wanted. */
@Composable
private fun ShortcutsStep(vm: AppViewModel, onNext: () -> Unit) {
    val first = remember { FocusRequester() }
    val on = vm.player.shortcutsOn
    StepFrame(
        title = tr("Shortcuts in games?"),
        body = tr("For the games Deckard runs itself. Everything they do is in the game's menu too, and you can change each one in Settings → Emulation → Controls."),
        onNext = onNext,
        firstFocus = first,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OptionCard(
                title = tr("No shortcuts"),
                subtitle = tr("Every button is the game's; the menu button opens the menus"),
                icon = Icons.Rounded.SportsEsports,
                selected = !on,
                onClick = { vm.setShortcuts(false) },
                requester = if (!on) first else null,
            )
            OptionCard(
                title = tr("Turn them on"),
                subtitle = tr("Hold R2 to fast-forward and L2 to rewind (games that use L2 and R2, like the PlayStation's, then need other buttons for them). Hold the menu button with another one to save or load a state, change the shader, take a screenshot and more"),
                icon = Icons.Rounded.FastForward,
                selected = on,
                onClick = { vm.setShortcuts(true) },
                requester = if (on) first else null,
            )
        }
    }
}

@Composable
private fun LayoutChoice(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    requester: FocusRequester?,
    preview: @Composable () -> Unit,
) {
    FocusCard(onClick, modifier, requester = requester, selected = selected) {
        Box(
            Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp)).background(Palette.Bg),
            contentAlignment = Alignment.Center,
        ) { preview() }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(20.dp))
            Text(title, style = Type.title, color = Palette.Text, modifier = Modifier.weight(1f))
            CheckDot(selected)
        }
        Text(subtitle, style = Type.body, color = Palette.Dim)
    }
}

@Composable
private fun CarouselPreview() {
    val accent = Palette.Accent
    val surface = Palette.SurfaceHi
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 10.dp, vertical = 18.dp)) {
        val h = size.height
        val big = h * 1.1f
        val small = h * 0.75f
        val cx = size.width / 2
        val r = CornerRadius(10.dp.toPx())
        drawRoundRect(surface, Offset(cx - big / 2 - small - 10.dp.toPx(), (h - small) / 2), Size(small, small), r)
        drawRoundRect(surface, Offset(cx + big / 2 + 10.dp.toPx(), (h - small) / 2), Size(small, small), r)
        drawRoundRect(accent, Offset(cx - big / 2, (h - big) / 2), Size(big, big), CornerRadius(14.dp.toPx()))
    }
}

@Composable
private fun GridPreview() {
    val accent = Palette.Accent
    val surface = Palette.SurfaceHi
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 18.dp, vertical = 12.dp)) {
        val cols = 4
        val rows = 2
        val gap = 6.dp.toPx()
        val w = (size.width - gap * (cols - 1)) / cols
        val h = (size.height - gap * (rows - 1)) / rows
        val r = CornerRadius(8.dp.toPx())
        for (row in 0 until rows) for (col in 0 until cols) {
            val c = if (row == 0 && col == 1) accent else surface
            drawRoundRect(c, Offset(col * (w + gap), row * (h + gap)), Size(w, h), r)
        }
    }
}

@Composable
private fun ShelfPreview() {
    val accent = Palette.Accent
    val surface = Palette.SurfaceHi
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 12.dp, vertical = 12.dp)) {
        val gap = 6.dp.toPx()
        val r = CornerRadius(6.dp.toPx())
        // A title line, then a row of tall cards running off the right edge.
        drawRoundRect(surface, Offset(0f, 0f), Size(size.width * 0.45f, 8.dp.toPx()), CornerRadius(4.dp.toPx()))
        val top = 16.dp.toPx()
        val h = size.height - top
        val w = h * 0.75f
        var x = 0f
        var i = 0
        while (x < size.width) {
            val cw = minOf(w, size.width - x)
            drawRoundRect(if (i == 0) accent else surface, Offset(x, top), Size(cw, h), r)
            x += w + gap
            i++
        }
    }
}

@Composable
private fun ScanStep(vm: AppViewModel) {
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!started) {
            started = true
            vm.rescan()
        }
    }
    val p = vm.scan
    val done = started && !vm.scanning
    val focus = remember { FocusRequester() }
    LaunchedEffect(done) { if (done) requestFocusWhenReady(focus) }
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 480.dp)) {
            if (!done) {
                ExpressiveLoading(64.dp)
                Spacer(Modifier.height(20.dp))
                Text(tr("Finding your games…"), style = Type.headline, color = Palette.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    if (p != null && p.current.isNotEmpty()) tr("{0} · {1} games so far", p.current, p.games) else tr("Looking through your ROM folder"),
                    style = Type.body, color = Palette.Dim,
                )
                Spacer(Modifier.height(16.dp))
                WavyProgress(if (p == null || p.total == 0) 0f else p.done / p.total.toFloat())
            } else {
                Text("${vm.totalGames}", style = Type.display.copy(fontSize = 56.sp, fontWeight = FontWeight.Black), color = Palette.Accent)
                Text(
                    tr("games on {0} systems", vm.systems.size),
                    style = Type.headline, color = Palette.Text,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (vm.totalGames == 0) tr("Nothing found. Check the ROM folder in Settings, or add games and rescan.")
                    else vm.systems.take(6).joinToString(" · ") { it.system.short } + if (vm.systems.size > 6) " …" else "",
                    style = Type.body, color = Palette.Dim,
                )
                Spacer(Modifier.height(24.dp))
                PillButton(tr("Start playing"), { vm.finishSetup() }, icon = Icons.Rounded.SportsEsports, primary = true, requester = focus)
            }
        }
    }
}
