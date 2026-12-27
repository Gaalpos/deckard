package app.deckard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.deckard.tr

/** The keyboard's letters and digits, six to a row; then Space, Delete, Clear and the system keyboard. */
private val keyRows = listOf("ABCDEF", "GHIJKL", "MNOPQR", "STUVWX", "YZ0123", "456789")
private const val COLS = 6
private const val KEY_SPACE = 36
private const val KEY_DELETE = 37
private const val KEY_CLEAR = 38
private const val KEY_SYSTEM = 39

/**
 * Search the library. Android's own keyboard types into the query box; with
 * "D-pad keyboard" on (Settings → Library) there are on-screen keys too, on
 * the left. The games that match show as you type. A plays, Y details,
 * X favorite, Select options, as in any list.
 */
@Composable
fun SearchScreen(vm: AppViewModel) {
    val query = vm.searchQuery
    val showKeys = vm.searchKeys
    val results = remember(query, vm.systems) { vm.search(query) }
    val keys = remember { List(KEY_SYSTEM + 1) { FocusRequester() } }
    val firstResult = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    val ime = LocalSoftwareKeyboardController.current
    // The system keyboard is up (or on its way): the query box has focus.
    var typing by remember { mutableStateOf(false) }
    var fieldFocused by remember { mutableStateOf(false) }
    LaunchedEffect(typing) {
        if (typing) { requestFocusWhenReady(field); ime?.show() }
    }
    fun doneTyping() {
        ime?.hide()
        if (results.isNotEmpty()) runCatching { firstResult.requestFocus() }
        else if (showKeys) runCatching { keys[KEY_SYSTEM].requestFocus() }
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (vm.searchResultIndex - 2).coerceAtLeast(0))
    // Coming in: back where focus was (after a game's details or menu), else ready to type.
    LaunchedEffect(Unit) {
        when {
            !vm.searchOnKeys && results.isNotEmpty() -> requestFocusWhenReady(firstResult)
            showKeys -> requestFocusWhenReady(keys[vm.searchKeyIndex.coerceIn(0, KEY_SYSTEM)])
            else -> typing = true
        }
    }
    val resultStart = vm.searchResultIndex.coerceIn(0, (results.size - 1).coerceAtLeast(0))

    val queryField: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            modifier.height(48.dp).clip(Shape.thumb).background(Palette.Surface)
                .border(2.dp, if (fieldFocused) Palette.Accent else Color.Transparent, Shape.thumb)
                .clickable { typing = true; ime?.show() }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = Palette.Accent, modifier = Modifier.size(22.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) Text(tr("Search games"), color = Palette.Faint, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                BasicTextField(
                    value = TextFieldValue(query, TextRange(query.length)),
                    onValueChange = { vm.searchSet(it.text) },
                    singleLine = true,
                    textStyle = TextStyle(color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold),
                    cursorBrush = SolidColor(Palette.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onSearch = { doneTyping() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field)
                        // Down: on to the results. A: the keyboard back up after B closed it.
                        .onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (e.key) {
                                Key.DirectionDown -> {
                                    if (results.isEmpty() && !showKeys) return@onPreviewKeyEvent false
                                    doneTyping(); true
                                }
                                Key.ButtonA, Key.DirectionCenter -> { ime?.show(); true }
                                else -> false
                            }
                        }
                        // With the D-pad keys, only while the system keyboard is wanted; without them it's
                        // where Up from the results goes, and the keyboard comes up there.
                        .focusProperties { canFocus = typing || !showKeys }
                        .onFocusChanged {
                            if (it.isFocused) {
                                vm.searchOnKeys = true
                                if (!typing) { typing = true; ime?.show() }
                            }
                            if (fieldFocused && !it.isFocused) typing = false
                            fieldFocused = it.isFocused
                        },
                )
            }
        }
    }

    val resultList: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(
                when {
                    query.isBlank() -> tr("Type a name: any part of it works, and a system too (\"gba advance\").")
                    results.isEmpty() -> tr("No games match \"{0}\".", query.trim())
                    results.size >= SEARCH_LIMIT -> tr("The first {0} games · keep typing to narrow it down", SEARCH_LIMIT)
                    else -> gameCount(results.size)
                },
                style = Type.label, color = Palette.Dim,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 8.dp),
            )
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(results, key = { _, g -> g.path }) { i, g ->
                    val system = vm.systemOf(g)
                    FocusCard(
                        onClick = { vm.play(g) },
                        modifier = Modifier.fillMaxWidth()
                            .then(if (i == resultStart) Modifier.focusRequester(firstResult) else Modifier)
                            // Up from the top result: back to the query box (without the D-pad keys).
                            .then(if (i == 0 && !showKeys) Modifier.focusProperties { up = field } else Modifier),
                        lift = 1.015f,
                        padding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        onFocus = { vm.searchOnKeys = false; vm.searchResultIndex = i; vm.focusedGame = g },
                    ) { focused ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Cover(vm.coverFor(g), system, Modifier.size(44.dp), radius = 8.dp, placeholderText = 10.sp)
                            Column(Modifier.weight(1f)) {
                                Text(g.title, style = Type.title, color = Palette.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = listOfNotNull(system?.name, g.tags.ifEmpty { null }).joinToString(" · ")
                                Text(sub, style = Type.label, color = Palette.Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (vm.isFavorite(g.path)) Icon(Icons.Rounded.Star, contentDescription = tr("Favorite"), tint = FavoriteColor, modifier = Modifier.size(18.dp))
                            if (focused) Icon(Icons.Rounded.PlayArrow, contentDescription = tr("Play"), tint = Palette.Accent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Palette.Bg)) {
        if (showKeys) {
            Row(Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp)) {
                Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    queryField(Modifier.fillMaxWidth())
                    Spacer6()
                    keyRows.forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEachIndexed { c, ch ->
                                val i = r * COLS + c
                                KeyButton(vm, i, keys[i], Modifier.weight(1f), onClick = { vm.searchType(ch.lowercase()) }) {
                                    Text(ch.toString(), color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KeyButton(vm, KEY_SPACE, keys[KEY_SPACE], Modifier.weight(1f), onClick = { vm.searchType(" ") }) {
                            Icon(Icons.Rounded.SpaceBar, contentDescription = tr("Space"), tint = Palette.Text, modifier = Modifier.size(22.dp))
                        }
                        KeyButton(vm, KEY_DELETE, keys[KEY_DELETE], Modifier.weight(1f), onClick = { vm.searchDelete() }) {
                            Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = tr("Delete"), tint = Palette.Text, modifier = Modifier.size(20.dp))
                        }
                        KeyButton(vm, KEY_CLEAR, keys[KEY_CLEAR], Modifier.weight(1f), onClick = { vm.searchClear() }) {
                            Text(tr("Clear"), color = Palette.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        KeyButton(vm, KEY_SYSTEM, keys[KEY_SYSTEM], Modifier.weight(1f), onClick = { typing = true }) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = tr("System keyboard"), tint = Palette.Text, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                resultList(Modifier.weight(1f).fillMaxHeight().padding(start = 16.dp))
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                queryField(Modifier.widthIn(max = 820.dp).fillMaxWidth())
                resultList(Modifier.widthIn(max = 820.dp).fillMaxWidth().weight(1f))
            }
        }
        when {
            fieldFocused -> HintBar("A" to tr("Keyboard"), "DPad" to tr("Down: games"), "B" to tr("Close the keyboard"))
            vm.searchOnKeys && showKeys -> HintBar("A" to tr("Type"), "Y" to tr("Space"), "X" to tr("Delete"), "B" to tr("Back"))
            else -> HintBar("A" to tr("Play"), "Y" to tr("Details"), "X" to tr("Favorite"), "Start" to tr("Options"), "B" to tr("Back"))
        }
    }
}

@Composable
private fun Spacer6() = Box(Modifier.height(2.dp))

/** One key: focus lifts it. */
@Composable
private fun KeyButton(
    vm: AppViewModel, index: Int, requester: FocusRequester, modifier: Modifier,
    onClick: () -> Unit, label: @Composable () -> Unit,
) {
    FocusCard(
        onClick = onClick,
        modifier = modifier.height(42.dp).focusRequester(requester),
        rest = 12.dp, focus = 14.dp, lift = 1.08f,
        padding = PaddingValues(0.dp),
        onFocus = { vm.searchOnKeys = true; vm.searchKeyIndex = index; vm.focusedGame = null },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { label() }
    }
}
