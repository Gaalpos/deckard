package app.deckard.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import app.deckard.R
import app.deckard.data.GameSystem

/**
 * A system's icon, in one color (tint it): its controller, or the machine when it's a handheld.
 * They're RetroArch's Monochrome icons (CC BY 4.0, see the README's credits), white on nothing.
 */
@Composable
fun systemIcon(system: GameSystem): Painter = systemDrawable(system.id)?.let { painterResource(it) }
    ?: rememberVectorPainter(if (system.id == "droiddeck") Icons.Rounded.Computer else Icons.Rounded.SportsEsports)

private fun systemDrawable(id: String): Int? = when (id) {
    "nes" -> R.drawable.system_nes
    "fds" -> R.drawable.system_fds
    "snes" -> R.drawable.system_snes
    "n64" -> R.drawable.system_n64
    "gc" -> R.drawable.system_gc
    "wii" -> R.drawable.system_wii
    "wiiu" -> R.drawable.system_wiiu
    "switch" -> R.drawable.system_switch
    "gb" -> R.drawable.system_gb
    "gbc" -> R.drawable.system_gbc
    "gba" -> R.drawable.system_gba
    "nds" -> R.drawable.system_nds
    "n3ds" -> R.drawable.system_n3ds
    "virtualboy" -> R.drawable.system_virtualboy
    "pokemini" -> R.drawable.system_pokemini
    "gw" -> R.drawable.system_gw
    "sg-1000" -> R.drawable.system_sg1000
    "mastersystem" -> R.drawable.system_mastersystem
    "genesis", "megadrive", "segacd", "sega32x" -> R.drawable.system_genesis
    "gamegear" -> R.drawable.system_gamegear
    "saturn" -> R.drawable.system_saturn
    "dreamcast" -> R.drawable.system_dreamcast
    "psx" -> R.drawable.system_psx
    "ps2" -> R.drawable.system_ps2
    "psp" -> R.drawable.system_psp
    "psvita" -> R.drawable.system_psvita
    "pcengine", "pcenginecd" -> R.drawable.system_pcengine
    "ngp", "ngpc" -> R.drawable.system_ngp
    "neogeo" -> R.drawable.system_neogeo
    "wonderswan" -> R.drawable.system_wonderswan
    "wonderswancolor" -> R.drawable.system_wonderswancolor
    "atari2600" -> R.drawable.system_atari2600
    "atari5200" -> R.drawable.system_atari5200
    "atari7800" -> R.drawable.system_atari7800
    "atarilynx" -> R.drawable.system_atarilynx
    "atarijaguar" -> R.drawable.system_atarijaguar
    "colecovision" -> R.drawable.system_colecovision
    "intellivision" -> R.drawable.system_intellivision
    "vectrex" -> R.drawable.system_vectrex
    "3do" -> R.drawable.system_3do
    "msx" -> R.drawable.system_msx
    "c64" -> R.drawable.system_c64
    "amiga" -> R.drawable.system_amiga
    "dos" -> R.drawable.system_dos
    "pico8" -> R.drawable.system_pico8
    "arcade" -> R.drawable.system_arcade
    else -> null
}
