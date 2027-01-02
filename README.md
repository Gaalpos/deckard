# Deckard

A retro game launcher for Android handhelds, made to be used with the buttons. It
shows your games like a console would, and plays many of them itself, with nothing
else to install. Free software (GPL-3.0).

**[Download the APK](https://github.com/Gaalpos/deckard/releases)** · [Full guide](docs/GUIDE.md) · [Building it](docs/DEVELOPING.md)

> [!IMPORTANT]
> **Have 0.44 or earlier? You need to reinstall Deckard once.** I lost the key that signed
> those versions, so Android can't update them. Sorry about that! Here's
> [how to reinstall and keep your settings](#reinstalling-for-045).

| | |
|---|---|
| ![Home](screenshots/home.webp) | ![The Favorites row](screenshots/home-favorites.webp) |
| Home: your games in a row | Move down for your favorites |
| ![Search](screenshots/search.webp) | ![A game's details](screenshots/details-achievements.webp) |
| Search every system at once | A game's details and achievements |
| ![Library](screenshots/library.webp) | ![The menu in a game](screenshots/game-menu.webp) |
| Library: collections and systems | The menu while you play |

## Getting started

1. Install the APK and open Deckard. It asks for access to your files and where your
   games are.
2. Keep each system's games in its own folder, named as in ES-DE: `ROMs/snes`,
   `ROMs/gba`, `ROMs/psx`… (`PS`, `PS1` and `PlayStation` work too).
3. Pick a game and press **A**.

| Button | What it does |
|---|---|
| A / B | Play or open / go back |
| Y | The game's details |
| X | Add to Favorites, or take it off |
| Start | The game's options |
| Select | Search |
| Menu button | The left panel |

In a game, the menu button (or Select + Start) opens the game's menu: save, load,
quick settings, quit.

## What it does

- **Home your way:** a row of games, a carousel or a grid. On the row of games you can
  hide the Favorites row, choose what's pinned and move the Pinned row.
- **Plays your games:** with its built-in emulators, RetroArch or other emulator apps.
  You choose for each system.
- **Remembers your place:** close a game and it continues from there next time.
- **Shaders, bezels, fast-forward and rewind**, for every game, one system or just one game.
- **Your buttons:** change any of them, use the ones on the back, or make your own
  shortcuts: one button that presses L + R, or two held together that save the state.
- **Screenshots:** take them while you play and look through them in Deckard.
- **Achievements:** earn RetroAchievements in the built-in emulators, offline too.
- **Covers and play time** for every game, with each session and charts of when and what you play.
- **Your profile:** a page with your favorite games, latest achievements and the people you follow.
- **In English and Spanish:** choose on the first page of setup or in Settings.
- **Saves on all your devices** with [Syncthing-Fork](docs/GUIDE.md#sync-syncthing-fork).
- **External gamepads:** connect one and it's player 1; connect two and play together.
- **Steam Controller (2026, beta):** works by cable, puck or Bluetooth in Deckard and its built-in emulators.
- **Two players:** a second controller joins in NES, SNES, N64, GameCube, PS1, Sega and PC Engine games.
- **Cheats:** find your game's inside the app, or type a code (not for GameCube or Neo Geo Pocket).
- **Play together (beta):** N64 and PSP games over the same Wi-Fi.

The [full guide](docs/GUIDE.md) explains each one, and every setting.

## Built-in emulators

| Systems | Emulator | License |
|---|---|---|
| NES, Famicom Disk System (beta) | [FCEUmm](https://github.com/libretro/libretro-fceumm) | GPL-2.0 |
| SNES | [Mesen-S](https://github.com/libretro/Mesen-S) | GPL-3.0 |
| Game Boy, Color, Advance | [mGBA](https://github.com/libretro/mgba) | MPL-2.0 |
| Nintendo DS | [melonDS DS](https://github.com/JesseTG/melonds-ds), from [melonDS ES3](https://github.com/Rodrigo14090/melonds-es3) | GPL-3.0 |
| Nintendo DS in 16:9 (beta) | [WideDS](https://github.com/Gaalpos/WideDS), a fork of [melonDS](https://github.com/melonDS-emu/melonDS) | GPL-3.0-or-later |
| Nintendo 64 | [joey64-core](https://github.com/JoeysRetroHandhelds/joey64-core) | GPL-2.0-or-later |
| PlayStation | [PCSX-ReARMed](https://github.com/libretro/pcsx_rearmed) | GPL-2.0-or-later |
| PSP | [PPSSPP](https://github.com/hrydgard/ppsspp) | GPL-2.0-or-later |
| GameCube (experimental) | [Dolphin](https://github.com/libretro/dolphin) | GPL-2.0-or-later |
| Mega Drive, Sega CD, 32X, Master System, Game Gear, SG-1000 (all beta) | [BlastEm](https://github.com/libretro/blastem) | GPL-3.0 |
| PC Engine / TurboGrafx-16 and CD (beta) | [Beetle PCE Fast](https://github.com/libretro/beetle-pce-fast-libretro) | GPL-2.0 |
| Neo Geo Pocket and Color (beta) | [Beetle NeoPop](https://github.com/libretro/beetle-ngp-libretro) | GPL-2.0 |
| WonderSwan and Color (beta) | [Beetle Cygne](https://github.com/libretro/beetle-wswan-libretro) | GPL-2.0 |

**Beta** means it hasn't been tried with real games of that system yet. Sega CD, 32X, PC Engine CD and Famicom Disk System games
need the console's [BIOS files](docs/GUIDE.md#bios).

Other systems open in RetroArch or their own app.

The systems' icons are RetroArch's [Monochrome](https://github.com/libretro/retroarch-assets/tree/master/xmb/monochrome)
icons, by the libretro team and contributors, under
[CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) (converted to WebP).

## Achievements

Sign in with your [RetroAchievements](https://retroachievements.org) account during
setup, or in Settings → RetroAchievements → **Earn achievements in Deckard**. They then
unlock while you play in the built-in emulators, and what you earn offline is sent later.

No achievements in a game? RetroAchievements only knows some versions of each one, so
another region's may work.

## Common questions

- **A game doesn't show up.** Check its folder's name, then Settings → Library →
  Rescan library.
- **It has no cover.** Settings → Artwork downloads them, or press Start on the game →
  Find a cover.
- **How do I put a setting back?** Press X on it. The normal value says "(default)".
- **How do I update?** Deckard tells you when there's a new version and installs it if
  you say so.
- **Where are my saves?** In the `Deckard` folder of the device's storage.
  Uninstalling doesn't touch it.

## Reinstalling for 0.45

Only needed once, if you have 0.44 or earlier.

1. Played offline? Connect to the internet and open Deckard, so achievements still
   waiting are sent.
2. In Settings → Your data → Backups, pick a folder and choose **Back up now**. Check
   that a `deckard-….json` file is in it.
3. Uninstall Deckard and install the new APK from
   [Releases](https://github.com/Gaalpos/deckard/releases).
4. In Settings → Your data → Backups, pick the same folder and restore the backup you
   made, marked "Other device". Don't pick the newest one: that's the new, empty install.
   Leave "Play time from other devices" on to keep your play time.

Your settings, collections and play time come back, and your saves never left. You'll have
to sign in again (RetroAchievements, Syncthing, RetroShelf) and download covers again.

## Thanks

Deckard is built on the emulators above, [rcheevos](https://github.com/RetroAchievements/rcheevos)
(MIT) for achievements and [libchdr](https://github.com/rtissera/libchdr) (BSD-3-Clause, with
lzma, miniz and zstd) to read packed discs and .7z games. Covers come from
[libretro-thumbnails](https://github.com/libretro-thumbnails), cheats from
[libretro-database](https://github.com/libretro/libretro-database)
([CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)) and bezels from
[The Bezel Project](https://github.com/thebezelproject). How to talk to the 2026 Steam Controller
comes from [SteamlessController](https://github.com/ddeverill/SteamlessController) (MIT) and
[SDL](https://github.com/libsdl-org/SDL) (zlib).
