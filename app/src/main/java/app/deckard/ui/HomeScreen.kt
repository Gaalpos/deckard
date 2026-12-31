package app.deckard.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Battery1Bar
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.Battery3Bar
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery5Bar
import androidx.compose.material.icons.rounded.Battery6Bar
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.data.HomeLayout
import app.deckard.tr
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HomeScreen(vm: AppViewModel) {
    // A moment at start, while the saved library is read: just the background, rather than an empty home.
    if (!vm.libraryLoaded) { Box(Modifier.fillMaxSize().background(Palette.Bg)); return }
    val shelf = vm.homeLayout == HomeLayout.Shelf && vm.systems.isNotEmpty()
    Box(Modifier.fillMaxSize().background(Palette.Bg)) {
        if (shelf && !Glass.on) Backdrop(vm)   // the glass has its own, behind every page
        Column(Modifier.fillMaxSize()) {
            // The shelf puts the status items on its own header line instead, leaving the covers more room.
            if (!shelf) TopBar(vm)
            Box(Modifier.weight(1f)) {
                when {
                    vm.systems.isEmpty() && vm.scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveLoading() }
                    vm.systems.isEmpty() -> EmptyView(tr("No games found.\nPress Start for Settings to pick your ROM folder or rescan."))
                    shelf -> ShelfHome(vm)
                    vm.homeLayout == HomeLayout.Carousel -> SystemCarousel(vm)
                    else -> SystemGrid(vm, vm.homeItems)
                }
            }
            if (shelf && vm.onPins) HintBar("A" to tr("Open"), "Start" to tr("Edit pins"), "Select" to tr("Search"), "Menu" to tr("Menu"))
            else if (shelf) HintBar("A" to tr("Play"), "Y" to tr("Details"), "X" to tr("Favorite"), "Start" to tr("Options"), "Select" to tr("Search"), "Menu" to tr("Menu"))
            else HintBar("DPad" to tr("Move"), "A" to tr("Open"), "Select" to tr("Search"), "Start" to tr("Settings"))
        }
    }
}

/** Every collection and system, opened from the shelf's menu. */
@Composable
fun LibraryScreen(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(tr("Library"), style = Type.headline, color = Palette.Text)
            Text(gameCount(vm.totalGames), style = Type.label, color = Palette.Dim)
        }
        Box(Modifier.weight(1f)) { SystemGrid(vm, vm.libraryItems, remember = false) }
        HintBar("DPad" to tr("Move"), "A" to tr("Open"), "Y" to tr("Search"), "B" to tr("Back"))
    }
}

@Composable
private fun TopBar(vm: AppViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Deckard", style = Type.headline, color = Palette.Text)
        Text(gameCount(vm.totalGames), style = Type.label, color = Palette.Dim, modifier = Modifier.weight(1f))
        StatusCluster(vm)
    }
}

/** Top right of home: the RetroAchievements user, the time and the Settings gear (with a dot when an update is out). */
@Composable
fun StatusCluster(vm: AppViewModel) {
    // The time, again every half minute (and on coming back to Deckard).
    var now by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(vm.resumeTick) {
        while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(30_000) }
    }
    val time = remember(now) { LocalTime.now().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        vm.raUser?.let { user ->
            Row(
                Modifier.clip(Shape.chip).background(Palette.Surface).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(15.dp))
                Text(user, style = Type.label, color = Palette.Text, maxLines = 1)
            }
        }
        BatteryIndicator()
        Text(time, style = Type.label, color = Palette.Dim)
        Box {
            Icon(
                Icons.Rounded.Settings, contentDescription = tr("Settings"), tint = Palette.Dim,
                // Touch only: on the D-pad it would take focus with nothing showing it (Start opens Settings).
                modifier = Modifier.size(34.dp).clip(Shape.chip).focusProperties { canFocus = false }
                    .clickable { vm.open(Screen.Settings) }.padding(6.dp),
            )
            // A new Deckard is out: a dot on the gear, the details in Settings.
            if (vm.newRelease != null) {
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(9.dp).clip(CircleShape).background(Palette.Accent))
            }
        }
    }
}

/** A system's color, pulled slightly toward the accent so tiles sit in the theme. */
fun tileColor(color: Long): Color = lerp(Color(color), Palette.SolidSurface, 0.35f)

/**
 * ES-DE-style home: systems side by side, the focused one big and centered,
 * with its name and game count underneath.
 */
@Composable
private fun SystemCarousel(vm: AppViewModel) {
    val systems = vm.homeItems
    val state = rememberLazyListState()
    val start = vm.homeStart(systems)
    val requesters = remember(systems.size) { List(systems.size) { FocusRequester() } }
    var focused by remember { mutableStateOf(start) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val tile: Dp = minOf(maxHeight * 0.52f, maxWidth * 0.42f)
        val side = (maxWidth - tile) / 2
        LaunchedEffect(systems.size) {
            state.scrollToItem(start)
            requestFocusWhenReady(requesters[start])
        }
        LaunchedEffect(focused) {
            // Keep the focused system centered.
            state.animateScrollToItem(focused)
        }
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.weight(0.4f))
            LazyRow(
                state = state,
                contentPadding = PaddingValues(horizontal = side),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().height(tile + 24.dp),
            ) {
                itemsIndexed(systems, key = { _, s -> s.key }) { i, item ->
                    SystemTile(
                        item, big = true, covers = vm.tileCovers(item),
                        modifier = Modifier.size(tile).focusRequester(requesters[i]),
                        onFocus = { focused = i; vm.homeKey = item.key },
                        onClick = { vm.open(Screen.Games(item.key)) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            val sg = systems.getOrNull(focused)
            AnimatedContent(
                targetState = sg,
                contentKey = { it?.key },
                transitionSpec = { (slideInVertically(Motion.settle()) { it / 3 } + fadeIn()) togetherWith fadeOut() },
                modifier = Modifier.fillMaxWidth(),
                label = "systemInfo",
            ) { s ->
                if (s != null) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(s.name, style = Type.headline, color = Palette.Text, maxLines = 1)
                        Text(s.detail, style = Type.body, color = Palette.Dim)
                    }
                }
            }
            Spacer(Modifier.weight(0.6f))
        }
    }
}

/** Onion-style home (and the Library): a grid of collections and systems. */
@Composable
private fun SystemGrid(vm: AppViewModel, systems: List<AppViewModel.HomeItem>, remember: Boolean = true) {
    val start = if (remember) vm.homeStart(systems) else 0
    val state = rememberLazyGridState(initialFirstVisibleItemIndex = start)
    val requesters = remember(systems.size) { List(systems.size) { FocusRequester() } }
    LaunchedEffect(systems.size) { if (systems.isNotEmpty()) requestFocusWhenReady(requesters[start]) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = state,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(systems, key = { _, s -> s.key }) { i, item ->
            SystemTile(
                item, big = false, covers = vm.tileCovers(item),
                modifier = Modifier.fillMaxWidth().aspectRatio(1.15f).focusRequester(requesters[i]),
                onFocus = { if (remember) vm.homeKey = item.key },
                onClick = { vm.open(Screen.Games(item.key)) },
            )
        }
    }
}

/**
 * A system tile: the system's color as a soft gradient, its short name big
 * and its game count. Focus morphs the corners, scales it up and outlines it.
 */
@Composable
private fun SystemTile(
    sg: AppViewModel.HomeItem,
    big: Boolean,
    covers: List<File>,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val radius by animateDpAsState(if (focused) (if (big) 44.dp else 30.dp) else (if (big) 28.dp else 20.dp), Motion.bouncy(Dp.VisibilityThreshold), label = "tileRadius")
    val scale by animateFloatAsState(if (focused) (if (big) 1.08f else 1.05f) else (if (big) 0.86f else 1f), Motion.bouncy(0.001f), label = "tileScale")
    val dim by animateFloatAsState(if (focused || !big) 1f else 0.55f, Motion.settle(0.001f), label = "tileDim")
    val outline by animateColorAsState(if (focused) Palette.Accent else Color.Transparent, label = "tileOutline")
    val shape = RoundedCornerShape(radius)
    val base = tileColor(sg.color)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = dim }
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    if (it.isFocused) onFocus()
                }
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(base, Color.White, 0.12f), lerp(base, Color.Black, 0.35f))))
            .border(3.dp, outline, shape)
            .pressable(onClick = onClick)
            .padding(if (big) 20.dp else 14.dp),
    ) {
        // A small fan of covers behind the text, top right.
        if (covers.isNotEmpty()) {
            val h = if (big) 0.46f else 0.42f
            BoxWithConstraints(Modifier.matchParentSize()) {
                val coverH = maxHeight * h
                val coverW = coverH * 0.78f
                val step = coverW * 0.42f
                covers.asReversed().forEachIndexed { j, file ->
                    // j counts from the back of the fan; the newest cover ends up in front.
                    val k = covers.size - 1 - j
                    Cover(
                        file, sg.system?.system,
                        Modifier.align(Alignment.TopEnd)
                            .offset(x = -(step * k), y = if (focused) 0.dp else 4.dp)
                            .size(coverW, coverH)
                            .graphicsLayer {
                                rotationZ = (k - (covers.size - 1) / 2f) * -7f
                                alpha = if (k == 0) 0.95f else 0.8f
                            },
                        radius = if (big) 10.dp else 6.dp,
                        fit = false,
                    )
                }
            }
        }
        // The system's icon, over the name.
        sg.system?.system?.let {
            Icon(
                systemIcon(it), contentDescription = null, tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.TopStart).size(if (big) 50.dp else 42.dp),
            )
        }
        // With something above them, maker and name sit together bottom left.
        val withCovers = covers.isNotEmpty() || sg.system != null
        Column(
            Modifier.align(if (withCovers) Alignment.BottomStart else Alignment.TopStart)
                .padding(end = if (withCovers) (if (big) 64.dp else 48.dp) else 0.dp),
        ) {
            Text(
                sg.label.uppercase(),
                color = Color.White.copy(alpha = 0.7f),
                fontSize = if (big) 12.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                maxLines = 1,
            )
            if (withCovers) SystemName(sg, big)
        }
        if (!withCovers) Box(Modifier.align(Alignment.CenterStart)) { SystemName(sg, big) }
        Text(
            "${sg.games.size}",
            color = Color.White,
            fontSize = if (big) 14.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomEnd)
                .clip(Shape.chip).background(Color.Black.copy(alpha = 0.3f))
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun SystemName(sg: AppViewModel.HomeItem, big: Boolean) {
    // Smaller for a long word ("Recientes"), which would be cut in two.
    val longest = sg.short.split(' ').maxOf { it.length }
    val size = when {
        longest > 8 -> if (big) 19 else 18
        !big -> 24
        longest > 4 -> 26
        longest > 3 -> 32
        else -> 40
    }
    Text(
        sg.short,
        color = Color.White,
        fontSize = size.sp,
        lineHeight = (size + 2).sp,
        fontWeight = FontWeight.Black,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The battery's level, from Android's battery broadcast: an icon and the percentage (red when low, green when charging). */
@Composable
fun BatteryIndicator() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var level by remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    var charging by remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(context) {
        fun read(i: android.content.Intent?) {
            i ?: return
            val l = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            level = if (l < 0) -1 else l * 100 / scale
            val st = i.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1)
            charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING || st == android.os.BatteryManager.BATTERY_STATUS_FULL
        }
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) = read(i)
        }
        read(context.registerReceiver(receiver, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    if (level < 0) return
    val icon = when {
        charging -> Icons.Rounded.BatteryChargingFull
        level >= 95 -> Icons.Rounded.BatteryFull
        level >= 80 -> Icons.Rounded.Battery6Bar
        level >= 65 -> Icons.Rounded.Battery5Bar
        level >= 50 -> Icons.Rounded.Battery4Bar
        level >= 35 -> Icons.Rounded.Battery3Bar
        level >= 20 -> Icons.Rounded.Battery2Bar
        level >= 10 -> Icons.Rounded.Battery1Bar
        else -> Icons.Rounded.BatteryAlert
    }
    val tint = when {
        charging -> Palette.Good
        level <= 15 -> Palette.Error
        else -> Palette.Dim
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, contentDescription = tr("Battery"), tint = tint, modifier = Modifier.size(16.dp).rotate(90f))
        Text("$level%", style = Type.label, color = if (level <= 15 && !charging) Palette.Error else Palette.Dim)
    }
}
