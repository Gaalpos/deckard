package app.deckard.data

import app.deckard.tr

/** A row of the right panel, that can be moved and hidden: a [PanelRow] or a [GameRow]. */
sealed interface PanelEntry {
    val name: String
    val label: String
    val about: String
}

/**
 * The right panel's (quick settings') own rows, the same on home and in
 * games (a game's own come after them there). Settings → Look and feel →
 * Right panel orders and hides them. Settings is the left panel's.
 */
enum class PanelRow(override val label: String, override val about: String) : PanelEntry {
    Wifi("Wi-Fi", tr("Opens Android's Wi-Fi")),
    Bluetooth("Bluetooth", tr("Opens Android's Bluetooth")),
    Rotation(tr("Rotation"), tr("Android's auto-rotate")),
    Buttons(tr("Button layout"), tr("Which way A and B, X and Y are")),
    Lights(tr("Joystick lights"), tr("On or off, effect, brightness and colors")),
    Brightness(tr("Brightness"), tr("The screen's")),
    Volume(tr("Volume"), tr("For every app")),
}

/** The rows only games have, by default after the right panel's own. The ones [ofProfile] show under the Game profile's switch. */
enum class GameRow(override val label: String, override val about: String, val ofProfile: Boolean = false) : PanelEntry {
    Resolution(tr("Resolution"), tr("How sharp 3D games are drawn, for every game on that emulator")),
    BlackFrames(tr("Black frame insertion"), tr("Sharper movement, on a 120 Hz screen")),
    Performance(tr("Performance overlay"), tr("Frames per second and more, in a corner")),
    Controls(tr("Controls and shortcuts"), tr("Which button does what")),
    Screenshot(tr("Screenshot"), tr("Takes one of the game")),
    ThisGame(tr("Game profile"), tr("Gives a game its own settings, shown only while it's on. Always in the panel")),
    DsLayout(tr("Screen layout (DS)"), tr("How the DS's two screens sit"), ofProfile = true),
    DsMove(tr("Move and resize screens (DS)"), tr("The custom layouts' editor"), ofProfile = true),
    Shader(tr("Shader"), tr("The picture's filter"), ofProfile = true),
    Scaling(tr("Scaling"), tr("Fit, fill or whole pixels"), ofProfile = true),
    Bezel(tr("Bezel"), tr("A frame around the picture"), ofProfile = true),
    Speed(tr("Fast-forward"), tr("Its speed, or off"), ofProfile = true),
    Rewind(tr("Rewind"), tr("On or off"), ofProfile = true),
}

/** Whether this device has what [row] is for. */
private fun has(row: PanelRow) = row != PanelRow.Lights || StickLights.available

/** The rows [entries] in the chosen order; ones new in a later version go where they are by default. */
private fun PlayerSettings.ordered(entries: List<PanelEntry>): List<PanelEntry> {
    val saved = panelRowOrder.mapNotNull { n -> entries.firstOrNull { it.name == n } }.distinct()
    return entries.filter { it !in saved }.fold(saved) { order, row ->
        val after = entries.drop(entries.indexOf(row) + 1).firstOrNull { it in order }
        val at = after?.let { order.indexOf(it) } ?: order.size
        order.take(at) + row + order.drop(at)
    }.filter { it !is PanelRow || has(it) }
}

/** Every row of the panel in a game, but the ones under its Game profile ([profileOrder]). Home shows the [PanelRow]s. */
val PlayerSettings.panelOrder: List<PanelEntry>
    get() = ordered(PanelRow.entries + GameRow.entries.filter { !it.ofProfile })

/** The rows under the Game profile's switch, which go where it goes. */
val PlayerSettings.profileOrder: List<GameRow>
    get() = ordered(GameRow.entries.filter { it.ofProfile }).filterIsInstance<GameRow>()

/** The Game profile's switch can't be hidden: without it, a game with its own settings has no way back. */
val PanelEntry.canHide: Boolean get() = this != GameRow.ThisGame

fun PlayerSettings.isHidden(row: PanelEntry) = row.canHide && row.name in if (row is GameRow) gameRowsHidden else panelRowsHidden

/** The rows home's panel shows, in order. */
val PlayerSettings.panelRows: List<PanelRow> get() = panelOrder.filterIsInstance<PanelRow>().filter { !isHidden(it) }

/** [row] moved [by] places among its own, or null when it can't go further. */
fun PlayerSettings.movePanelRow(row: PanelEntry, by: Int): PlayerSettings? {
    val inProfile = row is GameRow && row.ofProfile
    val order = if (inProfile) profileOrder else panelOrder
    val i = order.indexOf(row)
    val j = (i + by).coerceIn(0, order.lastIndex)
    if (i < 0 || i == j) return null
    val moved = order.toMutableList().apply { removeAt(i); add(j, row) }
    return copy(panelRowOrder = (moved + if (inProfile) panelOrder else profileOrder).map { it.name })
}

fun PlayerSettings.togglePanelRow(row: PanelEntry): PlayerSettings {
    if (!row.canHide) return this
    fun Set<String>.toggled() = if (row.name in this) this - row.name else this + row.name
    return if (row is GameRow) copy(gameRowsHidden = gameRowsHidden.toggled()) else copy(panelRowsHidden = panelRowsHidden.toggled())
}
