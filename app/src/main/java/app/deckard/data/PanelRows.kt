package app.deckard.data

import app.deckard.tr

/**
 * The right panel's (quick settings') own rows, the same on home and in
 * games (a game's own come after them there). Settings → Look and feel →
 * Right panel orders and hides them. Settings is the left panel's.
 */
enum class PanelRow(val label: String, val about: String) {
    Wifi("Wi-Fi", tr("Opens Android's Wi-Fi")),
    Bluetooth("Bluetooth", tr("Opens Android's Bluetooth")),
    Rotation(tr("Rotation"), tr("Android's auto-rotate")),
    Buttons(tr("Button layout"), tr("Which way A and B, X and Y are")),
    Lights(tr("Joystick lights"), tr("On or off, effect, brightness and colors")),
    Brightness(tr("Brightness"), tr("The screen's")),
    Volume(tr("Volume"), tr("For every app")),
}

/** The rows only games have, after the right panel's own; each can be hidden too. */
enum class GameRow(val label: String, val about: String) {
    Resolution(tr("Resolution"), tr("How sharp 3D games are drawn, for every game on that emulator")),
    Performance(tr("Performance overlay"), tr("Frames per second and more, in a corner")),
    BlackFrames(tr("Black frame insertion"), tr("Sharper movement, on a 120 Hz screen")),
    ThisGame(tr("Game profile"), tr("Gives a game its own settings, shown only while it's on")),
    DsLayout(tr("Screen layout (DS)"), tr("How the DS's two screens sit")),
    DsMove(tr("Move and resize screens (DS)"), tr("The custom layouts' editor")),
    Shader(tr("Shader"), tr("The picture's filter")),
    Scaling(tr("Scaling"), tr("Fit, fill or whole pixels")),
    Bezel(tr("Bezel"), tr("A frame around the picture")),
    Speed(tr("Fast-forward"), tr("Its speed, or off")),
    Rewind(tr("Rewind"), tr("On or off")),
    Controls(tr("Controls and shortcuts"), tr("Which button does what")),
}

fun PlayerSettings.isHidden(row: GameRow) = row.name in gameRowsHidden

fun PlayerSettings.toggleGameRow(row: GameRow): PlayerSettings =
    copy(gameRowsHidden = if (row.name in gameRowsHidden) gameRowsHidden - row.name else gameRowsHidden + row.name)

/** Whether this device has what [row] is for. */
private fun has(row: PanelRow) = row != PanelRow.Lights || StickLights.available

/** Every row in the chosen order; rows new in a later version go where they are by default. */
val PlayerSettings.panelOrder: List<PanelRow>
    get() {
        val saved = panelRowOrder.mapNotNull { n -> PanelRow.entries.firstOrNull { it.name == n } }.distinct()
        return PanelRow.entries.filter { it !in saved }.fold(saved) { order, row ->
            val after = PanelRow.entries.drop(row.ordinal + 1).firstOrNull { it in order }
            val at = after?.let { order.indexOf(it) } ?: order.size
            order.take(at) + row + order.drop(at)
        }.filter { has(it) }
    }

fun PlayerSettings.isHidden(row: PanelRow) = row.name in panelRowsHidden

/** The rows a panel shows, in order. */
val PlayerSettings.panelRows: List<PanelRow> get() = panelOrder.filter { !isHidden(it) }

/** [row] moved [by] places, or null when it can't go further. */
fun PlayerSettings.movePanelRow(row: PanelRow, by: Int): PlayerSettings? {
    val order = panelOrder
    val i = order.indexOf(row)
    val j = (i + by).coerceIn(0, order.lastIndex)
    if (i < 0 || i == j) return null
    return copy(panelRowOrder = order.toMutableList().apply { removeAt(i); add(j, row) }.map { it.name })
}

fun PlayerSettings.togglePanelRow(row: PanelRow): PlayerSettings =
    copy(panelRowsHidden = if (row.name in panelRowsHidden) panelRowsHidden - row.name else panelRowsHidden + row.name)
