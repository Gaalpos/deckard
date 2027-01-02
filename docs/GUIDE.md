# Deckard's guide

Everything Deckard does, in detail. New here? Start with the [README](../README.md).

- [Home screens](#home-screens)
- [Settings](#settings)
  - [Panels and the game menu](#panels-and-the-game-menu)
- [Starting up](#starting-up)
- [Apps and the home app](#apps-and-the-home-app)
- [Search](#search)
- [Play time and backups](#play-time-and-backups)
  - [Profile](#profile)
- [Achievements](#achievements)
- [Play together (beta)](#play-together-beta)
- [Clubs](#clubs)
- [DroidDeck](#droiddeck)
- [Want to Play](#want-to-play)
- [Details page (Y)](#details-page-y)
- [Built-in player](#built-in-player)
- [Sync (Syncthing-Fork)](#sync-syncthing-fork)
- [Updates](#updates)
- [Artwork](#artwork)

## Home screens

Settings → Look and feel → Home screen picks one of three: Shelf (the default,
a home like a game console's), Carousel or Grid. "Start on" picks the
collection the app opens on: Recently played (the default), Favorites,
any custom collection or All games.

- **Carousel** and **Grid** show collections and systems as tiles; home
  opens with the "Start on" collection focused.
- **Shelf** puts that collection's games in a row of covers. Each cover
  keeps its own shape and shows uncropped. ES-DE covers drawn inside a dark
  game case are trimmed to the art everywhere in Deckard: the case is
  translucent and the art opaque, so the cut is found from the file. The focused game's title,
  system and last play sit above the row, and its picture, blurred, fills
  the background. ES-DE's fanart, screenshot or title screen is used when
  there is one, otherwise the cover. Favorites (or Recently played, when
  Favorites is the main row) is the row underneath; moving down to it makes
  it the big row and the top one small, and moving up swaps them back. A plays, Y opens
  details, X favorites and Start opens the game's options. The row's
  last card, or the menu's Library, opens every collection and system, with
  All games first. The menu (the round button) also has Achievements (see
  [Achievements](#achievements)), Play time, Search and Apps. Menus wrap around: up from the top
  item goes to the bottom one. What it shows,
  and how it opens, is in Settings → Left panel (see [Panels and the game menu](#panels-and-the-game-menu)).
  On a Retroid its last item is Turn off: hold A (or a finger) on it for 2 seconds
  and the device turns off; letting go earlier cancels it. The menu button opens the
  left panel on every one of Deckard's screens, not just home (Home in it goes
  back to home).
- **Two buttons under the screen** (Retroid Pocket 6): each opens the menu
  on its side. Home (left) opens the left panel and the menu button
  (right) the quick settings; in a game, the right one opens the game's menu
  and the quick settings side by side. Home in a game keeps it running: it's
  the left panel's first item, and B or Home again goes back to it.
  Starting another game closes it, keeping its place. Deckard finds them on
  its own; Menu buttons, in any of the three panel sections, sets One or Two by hand.
- **One button under the screen** (Retroid Pocket Classic): in a game, a
  press opens the game's menu on the left and the quick settings on the
  right, and holding it (under a second) opens the
  left panel over the game, as Home does with two. For a shortcut, press
  the other button before that. Settings → Left panel → In games: hold the menu
  button turns it off. On Deckard's own screens a press already
  opens the left panel.
- **Pinned** is a row of tiles: collections, systems and parts of
  Deckard (Achievements, Play time, Screenshots, Clubs, Search, Library, Apps, Settings) a press
  away. Its tiles keep one size; the game rows share the rest of the
  screen. Settings → Look and feel → Pinned, or Start on the row, picks what's
  pinned (A) and the order (Y picks a pin up, up and down move it). Pinned row's
  place, below it, puts the row above your games, between the two rows or at the
  bottom (the default).
- **Favorites row**, in the same place, hides the shelf's second row.

## Settings

Settings opens on a list of sections, each with a line on what's inside:
Library, Emulation, Look and feel, Left panel, Right panel, Game menu, Artwork, RetroAchievements,
Sync, Your data and Deckard (updates, the home app, setup, crash reports and links). A opens one, B
comes back to the list with the same section focused.

**Emulation** has everything about running games, on one page:
- **Systems:** each system's emulator (A changes it: the built-in player,
  RetroArch or a standalone app), with its shader and scaling.
- **Emulator settings:** a page for each built-in emulator (mGBA, melonDS
  DS…) with everything about its games:
  - **Emulator:** what runs each system it plays, the same choice as under
    Systems (X: Deckard's pick).
  - **Screen:** shader, scaling and bezel for each system, the
    resolution, the Super Game Boy borders, and the DS's screen layout and
    Move and resize screens (below).
  - **Speed:** fast-forward, its button and rewind.
  - **Controls** and shortcuts.
  - **Its own options**, the everyday ones first and the rest under Advanced
    settings. They show once a game has run on it (the emulator says what
    they are when it starts).

  A or right picks the next value, left the one before, X the default, and
  "Back to the defaults" resets the whole page. Speed and controls are every
  game's until you change one on an emulator's page: from then on its games
  keep their own (Own settings, on the page, turns that off and on). In a game, the
  menu's Emulator settings has these too (all but the emulator choice, the
  Super Game Boy borders, that switch and the controls, which are in the quick settings); some options take effect after
  Reset or the next start. A game with its own profile keeps its own screen,
  speed and controls.
- **Every emulator:** resume, fast-forward and rewind, controls, back
  buttons, Screen (every system's shader, scaling and bezel at a glance, the
  same ones as on the emulators' pages, with brightness and rotation), and
  emulators and games with their own settings.

### Panels and the game menu

Each has its own section in Settings, with everything about it:

- **Left panel** (Home, Library, Settings…): its look (a list, or tiles), how it
  opens, and its items. A hides or shows one; Y picks it up and up and down move it, or
  hold it and drag it. Settings always stays.
- **Right panel** (the quick settings): its look on home and in games (tiles, or a
  list), how it opens, and its rows, moved and hidden the same way, the ones only
  games have too (Resolution, Controls, Game profile…). The settings under a Game profile have
  their own order, below, and go wherever its switch goes.
- **Game menu** (Resume, Save state, Emulator settings…): its look (a list, or tiles) and
  how it opens.

How they open:

- **Menu buttons:** one or two under the screen. Deckard finds out on its own. It's
  the same setting in all three sections.
- **On home, with the other panel:** Separate (the default), or Together: one press
  opens both, side by side, and L1 and R1 or the D-pad switch between them. With two
  menu buttons, Button for both picks which one does it.
- **In games** (one menu button): Together (the default) opens the game menu and the
  right panel side by side; Separate leaves the right panel to its shortcut. With two
  buttons they always open together.
- **Shortcut** (Right panel): the button that opens it while the menu button is held, Y
  at first. Shortcut on home makes it work on Deckard's screens too.

## Starting up

Deckard opens on the library it had last time: the games list and where
each cover is are kept in two small files (`library.txt`, `covers.txt`), so
home is up with its covers in about half a second, without looking through
the ROM folders. Then, in the background, it looks the covers up again and
(after two seconds) rescans for new or removed games; home only changes if
something did. Settings → Library → Look for new games on start turns the
rescan off: then only Rescan library finds new games.

## Apps and the home app

Apps (in the shelf's menu, or as a pin) lists every app on the device with
its icon: A opens one, Y its App info. Its first card, Home app, shows
whether Deckard is the home app and A asks Android to make it one (the
same as Settings → Deckard → Home app), so the Home button opens Deckard.
As the home app, Home goes back to Deckard's home screen from anywhere, and
B on home does nothing (there's nothing to exit to).

## Search

Select anywhere, Y in the Library, or Search in the shelf's menu, searches every game on
every system. Every word you type has to match, in any order, ignoring
case, accents and punctuation; the system's name counts too ("zelda gba").
Games whose name starts with what you typed come first, then names with a
word that starts with it, then the rest.

The system keyboard is used by default: A on the search field opens it,
Down goes to the results. Settings → Library → D-pad keyboard on Search
adds an on-screen keyboard you type on with the D-pad and A (Y adds a
space, X deletes). A physical keyboard types straight into the field. In
the results A plays, Y opens details, X favorites and Start opens the
game's options.

## Play time and backups

Deckard times every game it starts, from the start until Deckard is back
on screen (12 hours at most per session). It shows in the shelf header,
game lists, the details page and the shelf's menu → Play time (Settings → Your
data → Play time on the other home screens). Y switches Play time
between a list and a grid of covers; the choice is remembered. X on a
game removes its time (press X again to confirm), and Start removes all
play time (Start again). This covers time counted from other devices so
far too. What they play later still counts, and the games stay in
Recently played.

L1 and R1 go between Play time's three pages:

- **Games**: the total for each one.
- **Sessions**: each time you played, by day, with when it began and ended. Two
  plays on the same day are two sessions; back in the same game within 10 minutes, it's
  still the same one. A game's own are in its details page and its options (Start).
- **Stats**: the hours of the day, days of the week and days you play most, how long
  each session is, and your most played games and genres. Y picks the last 7 or 30 days,
  the last year or all of it. Genres come from ES-DE's game lists and, when you're
  signed in, RetroAchievements.

Sessions are kept from version 0.66 on: what was played before only has a total. They're
in the backups, so other devices' are here too, marked as theirs. In the built-in
emulators the time with the device asleep doesn't count.

Settings → Your data → Backups writes one JSON file
(`deckard-<device>-<id>-<date>.json`) with the settings, collections,
player settings and this device's play history. Automatic backups run
after each game and on leaving Deckard after a change; the newest 10 per
device are kept. Sign-in keys and tokens are never written. Restoring
replaces settings and collections and restarts Deckard.

Choose a folder Syncthing shares (`Deckard/data` is offered) and play time
syncs: every device writes only its own history and adds up the newest
backup of each other device, so nothing counts twice. Game paths under the
ROM folder are stored relative to it, so devices with their games in
different places still match.

### Profile
Side menu → Profile (or pin it): your name, a line about you, a picture and shelves of
what you choose. A or Start edits it: A shows or hides a shelf, Y picks it up to move it.
The shelves:

- **Favorite games** and up to five more of your own, each with its name and games.
- **Recently played**, **Most played** and **How I play** (your stats in short).
- From RetroAchievements, signed in: the **latest achievements**, the games you've
  **mastered and beaten**, and the **people you follow** there.

It's only on this device and in its backups: Deckard has no accounts, and nobody else
sees it.

### RetroShelf

Settings → Your data → RetroShelf links Deckard to a [retroshelf.org](https://www.retroshelf.org)
profile: A shows a six-letter code and a QR code, you approve it at
retroshelf.org/link on a phone or computer, and the handheld shows up there
(Deckard sends Android's maker and model, and a hashed `ANDROID_ID` so a
reinstall reconnects to the same entry). From then on, every game started
from Deckard is sent when Deckard is back on screen: the file's path and
name, the game's name and system, an MD5 of the file (up to 256 MB), when it
started and for how long. Sessions wait in a queue until retroshelf
acknowledges them, so playing offline loses nothing. Unlink there stops
sending and removes the handheld on retroshelf. The token stays in
Deckard's private files and is never backed up.

The row only shows in builds made with Deckard's retroshelf client ID
(`-PretroshelfClientId=…` or `retroshelfClientId` in
`~/.gradle/gradle.properties`).


## Achievements

The Achievements page is [Wasabi](https://github.com/Gaalpos/wasabi), the
RetroAchievements companion app, inside Deckard, with your Deckard sign-in
(Settings → RetroAchievements) and accent color. Tabs, switched with L1/R1:

- **Playing**: your 50 most recently played games, with progress (Y hides one)
- **For You**: the Achievement of the Week, games you're close to mastering,
  what people you follow are playing and picks from Want to Play
- **Want to Play**, **Library** (sort with Y) and **Unlocks** (the last 30 days)
- **Offline**: the games that earn achievements without a connection, with your
  progress and any unlocks waiting to be sent, and the games in Favorites and
  Want to Play that aren't ready, with the reason. "Get Favorites and Want to
  Play ready now" does it on the spot. Also in Settings → RetroAchievements →
  Games ready offline. RetroAchievements' sets are made for particular versions
  of a game, often the American one: another region's may not be supported
- **Following**: players you follow or (Y) your followers, with their games and progress
- **Browse**: search every game with achievements, the most played games, hacks
  and every system (Y sorts, favorites a system)
- **Profile**: rank, points, your Awards wall and Stats (points per week,
  streaks, an unlock calendar)
- **Settings** (Start): website sign-in, the refresh button, design, browse lists and tabs

A game opens with Play (when it's in your library), Want to Play (X) and your
progress, and tabs for Achievements (Y filters, A shows who unlocked one and
its comments), Info, Series, Similar, Compare and Leaderboards. R2 refreshes;
B on the first screen goes back to Deckard.

## Play together (beta)

Two to four devices on the same Wi-Fi can play one N64 or PSP game together.
One hosts: the game's menu → **Host this game**, then **Start** once the others
are in. The others open **Play together** in the left panel and pick the
room. Each device needs the same game (Deckard matches it by file name, then
size, then title).

- **N64**: Joey64's netplay, run by the host's Deckard. Every player is one of
  the game's controllers; save states, rewind and fast-forward are off while
  playing together.
- **PSP**: PPSSPP's Ad Hoc, with the host's Deckard as the Ad Hoc server, for
  games with local multiplayer (Game Sharing isn't supported).

The **Player name** in Settings → Emulation → PPSSPP is the nickname PSP games
show (the device's name when empty).

## Clubs

**Clubs** in the left panel (it can also be pinned to the shelf) shows the
games people are playing together now: each game, how long is left and whether
it's in your library. A opens the game's details, or the club's web page when
you don't have it; Y always opens the web page and Start reloads.

X follows a club, or stops following it. L1 and R1 switch between the tabs:
**Following**, with the followed ones from both sites, and one for each site,
**Play Retro Games Club** and **RetroShelf**. With clubs followed, the section
opens on Following. Following is only in Deckard (and its backups): it doesn't join the
club on its website.

- [Play Retro Games Club](https://www.playretrogamesclub.com): its game of the
  week, month and season, romhack of the month and special events, from the
  club's public API.
- [RetroShelf clubs](https://www.retroshelf.org/clubs): every club and the game
  it has running. RetroShelf's API doesn't cover clubs, so Deckard reads the
  public page; joining and posting happen on the website.

Nothing about you or your games is sent, and the last lists are kept for
offline.

## DroidDeck

[DroidDeck](https://github.com/Droid-Deck/DroidDeck) runs Steam and other PC
games on Android. Its games show in Deckard as the **DroidDeck** system: in
DroidDeck's Games page, turn on **Frontend files** and pick `ROMs/droiddeck`
(or `ROMs/steam`) as the folder. DroidDeck keeps one small file per installed
game there, and Deckard starts each one in DroidDeck. Settings → Artwork
downloads Steam's covers for Steam games.

## Want to Play

With a RetroAchievements sign-in, your RetroAchievements Want to Play list
is a collection like any other: in the Library, on the shelf, in Pinned
and as the "Start on" collection. Its games that are in your library come
first and play with A; below them, **Not in your library** lists the rest
with their achievements and points (add the ROM to play one). A list game is
found in the library by the file already matched to it, or by its title on
that console. The list is kept on the device, so it shows offline too.

Start on a game → **Add to Want to Play** (or A again to take it off) edits
the list on retroachievements.org. The Web API can only read the list, so
Deckard sends the website's own request from a hidden WebView with your
website session: the first time, retroachievements.org's sign-in page opens
in Deckard and your password goes to the site, never to Deckard. Settings →
RetroAchievements → Want to Play signs in or out of the website.

## Details page (Y)

Play and Favorite on top, then tabs switched with L1/R1: Achievements
(Y changes the filter), Info (the file, plus what RetroAchievements knows),
Series, Similar, Compare (you and the people you follow) and Leaderboards.
It needs a RetroAchievements sign-in (Settings → RetroAchievements).

A ROM is matched to its RetroAchievements game by its hash (cartridge systems,
also inside .zip and .7z files, and PlayStation, PSP, PC Engine CD and GameCube discs), and
otherwise by its title; a title match is marked "Other version", since
achievements may not unlock with that file. Series, Similar and time to
beat come from the game's public page on retroachievements.org, read by a
hidden WebView. When the site shows its Cloudflare browser check instead,
those tabs offer to open the page on screen so you can pass it once; the
hidden reader shares its cookies.

Standalone emulators that open ROMs through Android's storage access
(DuckStation, PPSSPP, NetherSX2, Dolphin, melonDS, …) need each system's
folder (e.g. `ROMs/psx`) added once in their own game-folder settings.

## Built-in player

NES and Famicom Disk System, SNES, Game Boy, Game Boy Color, Game Boy
Advance, Nintendo DS, Nintendo 64, PlayStation, PSP, GameCube, Sega (Mega Drive,
Sega CD, 32X, Master System, Game Gear, SG-1000), PC Engine (and CD), Neo Geo Pocket
and WonderSwan games can run inside Deckard, with no other app installed. Each of
these systems offers a "(Built-in)" choice in its emulator list; it's the
default unless you picked another emulator for that system in Deckard
(ES-DE's choice doesn't override it).

| Systems | Core | License |
|---|---|---|
| NES, FDS (beta) | [FCEUmm](https://github.com/libretro/libretro-fceumm) | GPL-2.0 |
| SNES | [Mesen-S](https://github.com/libretro/Mesen-S) | GPL-3.0 |
| GB, GBC, GBA | [mGBA](https://github.com/libretro/mgba) | MPL-2.0 |
| DS | [melonDS DS](https://github.com/JesseTG/melonds-ds), built from [melonDS ES3](https://github.com/Rodrigo14090/melonds-es3) for OpenGL ES rendering | GPL-3.0 |
| DS in 16:9 (beta) | [WideDS](https://github.com/Gaalpos/WideDS), an unofficial fork of [melonDS](https://github.com/melonDS-emu/melonDS) | GPL-3.0-or-later |
| N64 | [joey64-core](https://github.com/JoeysRetroHandhelds/joey64-core), Joey64's Mupen64Plus-Next fork, drawn with GLideN64 on OpenGL ES | GPL-2.0-or-later |
| PSP | [PPSSPP](https://github.com/hrydgard/ppsspp), on OpenGL ES | GPL-2.0-or-later |
| PS1 | [PCSX-ReARMed](https://github.com/libretro/pcsx_rearmed) | GPL-2.0-or-later |
| GameCube (experimental) | [Dolphin](https://github.com/libretro/dolphin), libretro's build, on OpenGL ES 3.2 | GPL-2.0-or-later |
| Mega Drive, Sega CD, 32X, Master System, Game Gear, SG-1000 (all beta) | [BlastEm](https://github.com/libretro/blastem), with [Deckard's changes](../native/patches/blastem-deckard.patch) | GPL-3.0 |
| PC Engine / TurboGrafx-16 and CD (beta) | [Beetle PCE Fast](https://github.com/libretro/beetle-pce-fast-libretro) | GPL-2.0 |
| Neo Geo Pocket and Color (beta) | [Beetle NeoPop](https://github.com/libretro/beetle-ngp-libretro), with [Deckard's change](../native/patches/ngp-saves.patch) | GPL-2.0 |
| WonderSwan and Color (beta) | [Beetle Cygne](https://github.com/libretro/beetle-wswan-libretro), with [Deckard's change](../native/patches/wswan-upright.patch) | GPL-2.0 |

**Beta** systems haven't been tried with real games yet; their emulator says
"(Built-in, beta)" in Deckard. If a game doesn't work, choose another emulator
for that system or that game.

N64, PS1 and PSP games read the left stick as an analog stick (on systems whose
controllers had none it works as the D-pad; Controls can turn that off, for every
game, one emulator or one game). PSP games have no right stick: Controls can make it the
D-pad there. On the N64 the right stick is the C buttons and L2 is
Z. GameCube games use both sticks (the right one is the C stick), L2 and R2 as
L and R, with how far they're pressed where the handheld reports it, and R1 as
Z; with shortcuts on, fast-forward and rewind are only on the menu button's there. The PSP core's fonts and data are copied to `<BIOS folder>/PPSSPP` the
first time a PSP game starts. Both use OpenGL ES: the player has no Vulkan
for cores, so Joey64's parallel-RDP renderer isn't used. PS1 games get a
DualShock (digital-only games still play on the D-pad) and need no BIOS: the
core's own HLE BIOS runs them, and a real one in the BIOS folder
(`scph5501.bin`, `scph1001.bin`, …) is used when it's there.

<a id="sega"></a>
**Sega:** a Mega Drive's A, B and C are Y, B and A, and its X, Y and Z are L, X
and R; a Master System's and Game Gear's 1 and 2 are B and A, and Start is the
Master System's Pause. Sega CD and 32X games need the console's own files in
the BIOS folder: one of `bios_CD_U.bin`, `bios_CD_E.bin` and `bios_CD_J.bin`
(the one for the game's region), and `32X_G_BIOS.bin`, `32X_M_BIOS.bin` and
`32X_S_BIOS.bin`; see [BIOS files](#bios). Until they're there, those two
systems open in another emulator when one is installed. A game played in RetroArch before keeps its
save there: Load a save, in the game's options, brings it over.

<a id="pcengine"></a>
**PC Engine:** I and II are A and B, and Run is Start. For the few games made for
the six-button pad (Street Fighter II), L2 changes between 2 and 6 buttons: then
III, IV, V and VI are Y, X, L and R. CD games need the console's System Card,
`syscard3.pce` (or the American `syscard3u.pce`); see [BIOS files](#bios).
SuperGrafx games (`.sgx`) need another emulator.

**Neo Geo Pocket:** the console's A is B, its B is A, and Option is Start. It needs
no BIOS. Its save is a file like any other system's (`.srm`); a `.flash` one from
RetroArch comes over with Load a save.

**WonderSwan:** the console has two D-pads. The second one is L and R (left and
right) and R2 and L2 (up and down). Games made to be played with the console
upright start that way: there the D-pad is the second one, the first is Y, X, A
and B, and the console's A and B are L and R. Select turns the screen.

<a id="two-players"></a>
**External gamepads:** connect one by Bluetooth or USB and play: it's player 1, and the
handheld's own buttons keep working as player 1 too. Its Home or Guide button (or Select +
Start) opens the game's menu.

**Steam Controller (2026, beta):** it doesn't work as a gamepad with Android by itself, so Deckard
talks to it directly.

- **By cable or with its puck:** plug it in with Deckard open and say yes when Android asks.
- **By Bluetooth:** pair it in Android's Bluetooth settings and open Deckard. The first time,
  Android asks to let it connect to nearby devices: say yes. If you said no, it's in Settings → Emulation →
  Controls and shortcuts → **Steam Controller by Bluetooth**.

The Steam button opens the left side menu, in games too, and the one with three dots opens the right
one, with the quick settings. Holding Steam with another button is a shortcut, as with the menu button. L4, L5, R4,
R5 and pressing each trackpad do nothing until you choose what, in Back buttons and combinations or
Controls. The trackpads don't move anything yet. It works in Deckard and its
built-in emulators, not in other apps or separate emulators. **Steam Controller** in Controls turns
it off.

It has been tried by Bluetooth with a Retroid Pocket 6; the cable and the puck haven't been tried yet.

**Two players:** with two gamepads connected, the first one used in a game is player 1 and the
next one is player 2. To play with one gamepad and the handheld, set Settings → Emulation →
Controls → **Players** to Handheld too: the gamepad is player 1, and the handheld player 2. All player 1
is for changing between controllers on your own. If one of the two leaves, the one left
is player 1.

It works for NES, SNES, N64, GameCube, PS1, Sega (not the Game Gear) and PC Engine games. While
two are in, the game's menu has **Swap controllers**. Both use the same button
settings, and either one can open the menu; fast-forward and rewind buttons are
player 1's. In Play together, each device has one player.

**Rumble** (on by default, in each emulator's Controls): GameCube and PS1 games
shake the controller, or the handheld itself when the controller has no motor;
so do N64 games with a Rumble Pak chosen in the emulator's settings, and Game Boy cartridges
that had a motor.

**Games on several discs** (PS1, GameCube, Sega CD, PC Engine CD): put them in one `.m3u`, a text file
with one disc's file name per line. The game's menu then has **Change disc**,
which puts in the next one. A save state remembers which disc was in.

**The DS's clock** follows the handheld's, also after picking up where you left
off, so games like Animal Crossing notice the days that went by. If you once
set the time inside the game to correct it, set it again. Time Mode in
melonDS DS's settings has the other ways.

**Language**: Deckard is in English and Spanish. It starts in the device's
language when it has it; choose the other on the first page of setup, or in
Settings → Look and feel → Language (Deckard starts over). Emulators' own advanced
options stay in English where the emulator has no translation.

**Games' language and region** (Settings → Emulation) are apart from Deckard's. The
language is Deckard's until you choose another, for games that come in several on
DS, PSP and GameCube, and Japanese on Neo Geo Pocket and WonderSwan; it counts from
the game's next start. The region (Automatic by default) is for Sega games that run on
several consoles, and for NES games whose name doesn't say theirs, where Europe means
50 Hz. Everything else runs as where it's from. An emulator's own option, changed on its
page, goes first.

In a game, the menu button (the round button under a Retroid Pocket
Classic's screen, or a pad's Home button) or Select + Start opens the menu: Resume, Save
state, Load state, Quick settings, Reset and Quit. The game's own saves go to
`Deckard/saves/<system>/` and save states to `Deckard/states/<system>/` in
the device's storage.

<a id="bios"></a>
**BIOS files** come from the consoles themselves, so Deckard can't include
them. Settings → Emulation → BIOS files lists the ones the built-in emulators
read, and which are there. A on one adds it from anywhere on the device and
gives it the right name; a file of the wrong size isn't taken, and one it
replaces is kept as `<name>.old`. They can also be put in the folder by hand:
`Bios/` when it exists, otherwise RetroArch's `system`, otherwise
`Deckard/bios`.

- **Needed:** `disksys.rom` for the FDS, the [Sega CD's and 32X's](#sega),
  and `syscard3.pce` for the PC Engine CD.
  Without them the game says which one is missing, or opens in another
  emulator when one is installed.
- **A few SNES games** have an extra chip whose file is needed: `dsp2.rom`
  (Dungeon Master), `dsp3.rom` (SD Gundam GX), `dsp4.rom` (Top Gear 3000),
  `st010.rom` (F1 ROC II) and `st011.rom` (Hayazashi Nidan Morita Shogi).
  Super Mario Kart, Pilotwings and the other DSP-1 games need none: the
  emulator's own stand-in for that chip is used, unless `dsp1.rom` or
  `dsp1b.rom` is there.
- **Optional:** a PlayStation's (`scph5501.bin`, …), `gba_bios.bin`,
  `gb_bios.bin` and `gbc_bios.bin`, in place of the emulators' own.

**Resume where you left off** (on by default, Settings → Emulation):
closing a game, or leaving it with the Home button, keeps its exact place
in `<game>.resume.state`, and starting the game again picks up from there.
Not in hardcore, where save states aren't allowed.

**Save states**: each game has five slots, with a picture and the date. Save
state and Load state in the game's menu show them; the shortcuts use the slot
you used last (when the game starts, the newest). What the last save replaced
is kept: **Undo**, under the slots, puts it back, and doing it again changes
them back. It's one for each game. Slot 1 is `<game>.state`, the others
`<game>.state2` to `<game>.state5`; next to them are the picture (`.pic`, a
WebP) and the replaced one (`-undo`).

<a id="cheats"></a>
**Cheats**, in the game's menu while playing: **Find cheats** looks for the game,
by its name, in libretro's collection
([libretro-database](https://github.com/libretro/libretro-database),
[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)) and lists what
there is for each version of it, your region's first: a code for another region's
version rarely works. A adds one, turned on, or takes it out again. **Type a code** adds
one of your own: Game Genie, GameShark, Action Replay, Code Breaker or
CWCheat, whichever that system had; Deckard shows what one looks like. Codes with
a "??" to fill in are left out. In the game's list, A turns a cheat on or off and X, twice, removes it.
The ones that are on stay on the next time you play.

- Some only show after a Reset, or stay until one once they're off. One can
  spoil a saved game, so keep a save state before trying it.
- They're off in hardcore achievements and in Play together. GameCube and
  Neo Geo Pocket games don't have them, WonderSwan ones only those you type in,
  and Sega CD games only take the codes for the
  console's memory (`FF….:….`).
- They're kept in `Deckard/cheats/<system>/<game>.json`. On PSP, PPSSPP's own cheat
  file for the game is replaced once you turn one on here; if you had
  made it yourself, a copy goes to `Deckard/backups/psp-cheats/`.

**Load a save**, in a game's options (Start) and in the game's own menu while
playing, lists the game's save states, its in-game save, the copies in
`Deckard/backups/`, same-named `.srm` and `.sav` files next to the ROM and
in `RetroArch/saves`, and opens any other file. An in-game save restarts the
game; the one it replaces goes to `Deckard/backups/`. PSP games' own saves
are folders in `Deckard/saves/psp/SAVEDATA`, loaded from the game.

The first time a game runs here, a `<game>.sav` next to it (left by
another emulator, e.g. DraStic or melonDS) becomes its starting save. It's
copied, so the other emulator keeps its own file.

### Quick settings and game profiles

Menu button + Y (or Y in the game's menu) opens a panel on the right over
the paused game, like SteamOS's quick access menu:

- **Button layout**: on a Retroid, its own Controller style (Xbox or
  Standard), the same switch as in Android's quick settings: it changes the
  buttons in every app. On other devices it's only for Deckard: Retro (the
  default) keeps the face buttons as the device sends them, and Xbox swaps A
  with B and X with Y in Deckard's menus and its games. Also on home's quick
  settings and in Settings → Emulation → Controls.
- **Wi-Fi** and **Bluetooth** with their state. Apps can't switch them
  on or off themselves, so A opens Android's Wi-Fi panel over the game, or
  the Bluetooth settings (Back comes back to the game).
- **Brightness** while playing (the system's until it's changed; A goes
  back to the system's) and **volume** (the device's, for every app):
  left and right change them, or touch the bar. With the Game profile on, a change is
  only for that game, and your usual levels come back when you leave it. A or X goes back
  to every game's. A game's own volume is for the device's speaker: with headphones,
  Bluetooth or a TV connected, the volume isn't touched.
- **Rotation**: Android's own auto-rotate, the same switch as in its
  quick settings (on: the screen turns with the device, and portrait suits
  the DS's stacked screens).
- **Joystick lights** (devices that have them, like the Retroid Pocket 6):
  a page with everything about them, also in Settings → Look and feel: on or
  off, an effect (Rainbow or Pulse) and its speed (from 4 times slower to 4
  times faster), brightness, and any color, from a few
  ready ones or with sliders, the same for both joysticks or one for each.
  The effects run on Deckard's screens and in its own games; elsewhere the
  chosen colors stay. Android doesn't let apps change the lights, so Deckard
  asks Retroid's own system service, which runs as root; it's only ever sent
  the lights' three settings, the controller style's three, turning
  the device off and the screenshot key (see `data/RetroidService.kt`). An effect changes
  the color setting several times a second. With the Game profile on,
  what you change here is that game's own: your usual lights come back when
  you leave it. "As in every game", or X on the button, drops them.
- **Resolution** (3D consoles): how big the emulator draws the picture, for
  every game on it. A picks the next one, X goes back to the default (the one
  that fills the screen), marked "(default)". An N64 game takes it from its
  next start. The Resolution row in Settings → Right panel hides it.
- **Controls**: which button does what, shortcuts and [custom ones](#custom-shortcuts), all on
  one page, for that emulator's games or, with its Game profile on, only this game.
  It lists just the buttons the console has. Hidden in Settings → Right panel, it moves to the game
  menu's Emulator settings.
- **Screenshot**: closes the panel and takes one of the game.
- **Game profile**, a switch: off, the game plays like every other one.
  On, it has its own settings, shown right under the switch with a note
  saying they're only for this game (they start as a copy of the ones it
  plays with and are kept if it's turned off again): the DS's screen layout
  and screens, shader, scaling, bezel, fast-forward, rewind, controls and
  shortcuts (on their own page) and, once changed, the brightness, the volume and the
  joystick lights. The switch always shows: it can be moved, not hidden. The settings for every game are in
  Settings → Emulation.

**Liquid glass** (Settings → Look and feel, off by default) makes the whole interface see-through:
cards with a lit edge over the focused game's picture, softened, and panels that blur what's
behind them, the paused game too. **Transparency**, under it, says how much, from 5 to 100%. On
Android 11, which can't blur the screen, Deckard's own panels are only a little see-through.

How the panel looks and opens is in Settings → Right panel, and the game menu's in
Settings → Game menu (see [Panels and the game menu](#panels-and-the-game-menu)).

On home it has Wi-Fi, Bluetooth, rotation, the screen's brightness and the volume.
Rotation is Android's auto-rotate there too (and in Settings → Look and
feel → Rotation): every Rotation switch in Deckard is that one. Brightness
and rotation need Android's "Modify system settings" for Deckard once: A
on either opens that page. Brightness and Volume are
sliders as tiles and as a list.
Deckard runs full screen, with Android's status bar hidden (a swipe from the
top shows it); Settings → Look and feel → Full screen turns that off. Button guide, next to it, hides the row at the bottom that
says what each button does, here and in the menus in games.

Settings → Emulation → Game and emulator profiles lists the games with a
profile, and the built-in emulators, which can have one for all their games:
A turns one on or off, X forgets it (a game's own still come first).

### Nintendo DS

- **Touch screen:** touch the DS's lower screen on the device's screen.
  A small cursor shows the last touch for a moment.
- **Screen layout**, in the quick settings (or Settings → Emulation →
  melonDS DS): Stacked (like the DS), Side by side, Large top,
  Large touch, Hybrid, Top only, Touch only, or Custom 1, 2 and 3.
- **Custom 1, 2 and 3:** three placements of your own, kept apart.
  "Move and resize screens" puts each screen where you want it,
  in a game (its menu, or the quick settings) over the game, or in
  Settings → Emulation → melonDS DS (a row for each of the three) on
  the whole screen with stand-ins for the two screens. A picks the other screen, the D-pad moves it, L1 and
  R1 snap it to the next whole multiple of the DS's 256 × 192 (1×, 2×, 3×…
  as far as it fits), L2 and R2 resize it a little, Select centers it
  across and Start up and down, X hides or shows it, Y hides or shows the
  button guide (held about a second: starts over), B (or the menu button)
  keeps it. By touch: drag a screen to move it, drag one of the selected
  screen's corner handles (or pinch) to resize it, snapping to whole
  multiples when close, and tap an empty spot to hide or show the guide.
  Each screen shows its size in pixels and as a multiple. Wide and tall (rotated) views each keep their
  own placement, and touches follow the touch screen wherever it is.
- **Swap screens** (menu button + Select) trades the top and touch screens
  in any layout but Hybrid, until it's pressed again or the game is closed.
  **Next custom layout** (menu button + Start) goes through Custom 1, 2 and 3;
  one not placed yet shows as Stacked.
- **Sharper 3D:** the 3D is drawn on the GPU (OpenGL), at the first
  Internal Resolution that fills the screen, so models and edges look smooth
  instead of blocky. Both are in the game's emulator settings (its menu, or
  Settings → Emulation) under Video: if a game runs slow or draws something
  wrong, lower the resolution or set Render Mode to Software. On a Retroid
  Pocket Classic, 2× runs at full speed in Mario Kart DS; 3× and up, and
  OpenGL (Compute), ask more of the GPU than it has.
- **No BIOS needed:** melonDS's own BIOS and firmware replacements are
  used, so games start straight away (no DS boot screen).

These are melonDS DS's, the emulator DS games use unless you choose another.

**WideDS (beta)** plays DS games on one screen in 16:9, showing more of the game's world
instead of stretching it. Choose it in Settings → Emulation → Nintendo DS. It
arranges the two screens by itself, so Deckard's screen layouts, Swap screens and bezels aren't for it:

- While you play, the second screen is small in a corner; **L2** makes it large, or shows it
  alone. In menus, and in 2D games, both screens are side by side.
- Touch the screen wherever it is in the picture, or move a pointer with the right stick and
  touch with **R2**. **L3** blows into the microphone. L2 and R2 stay the game's even with
  shortcuts on; fast-forward is still on the menu button + R2.
- Picture shape (16:9 or 4:3), resolution and the second screen are in its emulator settings.
- In a game's Emulator settings, **Only for this game** has where things go: the corner or side
  for the small second screen (Mario Kart's map), its size, and whether a 3D game's own
  elements at the left and right sit at the edges or where the game puts them. Each game keeps its own.
- The in-game save is the same one melonDS DS uses, but save states aren't: each emulator
  has its own. If you saved in the game on the other emulator since, it starts from that save, and where
  you had left off goes to Load a save.
- Achievements are earned in casual only, and there's no rewind, Play together or
  Wi-Fi. Games are in English whatever language you chose, unless the game itself asks.
- What has been tried is in [WideDS's list](https://github.com/Gaalpos/WideDS/blob/main/COMPATIBILITY.md).
  Report its problems [there](https://github.com/Gaalpos/WideDS/issues), not to melonDS.

### Speed, screen and controls

- **Resolution:** 3D consoles are drawn at the first resolution that fills
  the device's screen, or the next one up when none matches it. On a
  1920×1080 screen: N64 1440×1080, PSP 4×, DS 6×, GameCube 3×. The PS1 only
  has twice its own, which is on. Each emulator's settings change it.
- **Performance overlay** shows how a game is running, in the top left or top
  right corner. Off at first: turn it on in Settings → Emulation or in a game's
  quick settings (Performance overlay shows or hides it; Detail and Position appear
  beside it), or give it a menu-button shortcut or a back button. Its levels:
  - **FPS:** new pictures shown each second.
  - **Basic:** also the speed (100% is the console's own) and the time from
    one picture to the next, with the longest in the last second.
  - **Detailed:** also Deckard's share of the processor, the graphics chip's load
    (where Android lets apps read it), and the battery's charge and temperature.
  - **Full:** also the 1% low, battery power (not while charging), memory in use,
    the picture's size, the emulator, and a graph of the time between pictures.
- **Shortcuts** in games are off at first, so every button is the game's.
  Setup asks if you want them, and Settings → Emulation → Controls →
  Shortcuts in games turns them all on or off: fast-forward (R2), rewind (L2)
  and the menu button's, below. While R2 and L2 are theirs, the game's own R2
  and L2 (the PS1's, the N64's Z) need other buttons; off, they get them back.
  Quick settings (menu button + Y) always works. Updating from 0.45 or earlier
  keeps them on, as they were. A game or an emulator with its own settings
  keeps its own buttons.
- **Fast-forward:** with shortcuts on, hold R2 for 2×, 3× or 4× speed (Settings → Emulation).
  It can also switch on and off with one press instead, or be turned Off,
  so its button and shortcut do nothing.
- **Rewind:** with shortcuts on, hold L2 to go back up to about 20 seconds. The player keeps
  recent save states in up to 48 MB of memory: every frame on small
  consoles, less often for the GBA. Rewind is off in hardcore, as
  RetroAchievements requires.
- **Shader**, chosen for each system in the quick settings: Sharp
  (crisp, even pixels), Smooth, CRT (scanlines and a faint RGB mask), LCD
  (a pixel grid), Curved CRT (the CRT on a bulging tube, darker at the
  corners), Dot matrix (the original Game Boy's green dots), Pocket (the
  Game Boy Pocket's gray dots), Vivid (crisp pixels, richer color),
  Scanlines (dark lines only), Trinitron (unbroken stripes of color and thin
  lines), Arcade (an arcade monitor's short stripes, strong lines and glow),
  Composite (the yellow cable: smeared color, blended dithering), Rounded
  (pixel art with its corners smoothed), Sharpen (more detail in 3D games),
  GBA (the first Game Boy Advance's muted colors) or GBC (the Game Boy
  Color's softer ones), both with a pixel grid. Lines and grids follow the
  console's own pixels, also when a 3D game is drawn at a higher resolution.
- **Black frame insertion** (off by default, for every game): a black frame
  after each picture, so moving things smear less. It needs a 120 Hz screen
  (or a higher multiple of 60) and a game that runs at 60 pictures a second: European
  games that run at 50 play as usual, and the tile says so. The picture gets
  about half as bright, so turn the brightness up. **It flickers: leave it off if
  flashing light affects you**, and on an LCD screen it can leave a faint image
  behind for a while. Menus and screenshots aren't affected. It's in a
  game's quick settings and in Settings → Emulation → Screen.
- **Scaling**, also for each system: Fit (as big as the screen allows, in
  the game's shape), Integer (whole multiples only) or Stretch.
- **Bezel**, also for each system: Off, Console (the console's artwork
  around the game) or Game art (artwork for that game, or the console's
  when there's none). The art comes from [The Bezel Project](https://github.com/thebezelproject),
  downloaded the first time a game needs it and kept in `Deckard/bezels`.
  Your own PNGs go there too and come first: `<system>/<game's file
  name>.png` for one game, `<system>.png` for every game on a system. The
  game goes in the see-through window in the middle. Bezels are made for
  16:9 screens; on a squarer screen the game shrinks a little so the
  artwork shows. DS bezels fit the Stacked layout only.
- **Settings → Emulation → Screen** lists every built-in system: A changes
  its shader, X its scaling, Y its bezel, without starting a game. Brightness, rotation
  (Android's auto-rotate) and the DS's screens are there too. Each emulator's
  page has the same settings for its own systems.
- **Super Game Boy borders** are off by default, so Game Boy games that
  support the Super Game Boy fill the screen instead of sitting inside a
  decorative frame. Turn them on in Settings → Emulation → mGBA or Screen.
- **Controls** (Settings → Emulation → Controls): press A on a game button or
  hotkey, then the button you want. A button already in use swaps over. Start adds one
  more button to the same row ("A or R2"), taking it off whatever had it; X takes the last
  one off and Y goes back to the default. The game's quick settings have the same page;
  there, a change is for that emulator's games, or only that game with its profile on.
  The D-pad isn't remappable.
- **Shortcuts** do something with one press, or held with the menu button. In Settings →
  Emulation → Controls and shortcuts, or a game's right panel → Controls, press A on one (Screenshot,
  say) and then a button, such as one on the back: that button alone does it from then on, and
  the game no longer gets it. To keep the button for the game, hold the menu button while you
  press it: the shortcut is then both together. X turns a shortcut off, Y goes back to its default.
  Turning shortcuts on sets these, with the menu button: R1 save state, L1 load state, R2 fast-forward on/off, L2 rewind
  (while held), X next shader, Y quick settings, R3 (the right stick pressed
  in) screenshot, and for the DS Select swap
  screens and Start next custom layout; Reset and Quit can be given a
  button too. The game never sees the second button.
- **Back buttons** (Settings → Emulation → Back buttons and combinations), for handhelds and
  pads with extra ones: Add a back button, press it, then choose what it does
  in every game: a game button, several pressed together (L + R: A adds each
  one or takes it off), or any shortcut, without holding the menu
  button. X on one forgets it. **Combination on an ordinary button** does the
  same with one the game already uses, like R2 as L + R: it then does only that
  while playing (menus aren't affected), until X forgets it. A back button has to reach Android as one of its
  own; one the device's own software already turned into A, L1 and so on
  can't be told apart from it, and Deckard says so.
- <a id="custom-shortcuts"></a>**Custom shortcuts** (in a game: right panel → Controls, at the top): make your own. New shortcut, then press any button, or hold
  several together and let go, and choose what it does: a game button, several pressed
  together (R2 as L + R), an action (Select + X to save the state) or nothing. A changes one, X deletes
  it (so does Delete this shortcut, on its page). They're the game's own with its Game profile on, otherwise for every game of that
  emulator, and come before Back buttons. With several buttons, the first one you
  press still does its usual thing until the others join it.
- **Screenshots** (left panel, or pinned) shows the ones you took, newest
  first: A opens one (left and right for the next), Y shares it, X twice
  deletes it. In a game, the right panel's **Screenshot** button takes one, or give it a button
  (Controls → Shortcuts). On a Retroid it's Android's own screenshot, kept in
  `Pictures/Screenshots` with the rest; Deckard shows only the ones of its games. Other devices
  don't let an app ask for that, so Deckard saves the game's picture itself (shader and bezel
  too), as a PNG in `Pictures/Deckard` named after the game.
- **Gamepad test:** Settings → Emulation → Gamepad test shows every button,
  the D-pad, both sticks and the triggers as Android reports them (before the
  Xbox swap). Each part lights up while it's held and stays tinted once it has
  worked; analog L2 and R2 fill as far as they're pulled. The device's name and
  the last button's key and scan codes show at the bottom. Hold B to leave.

### Sounds

Settings → Look and feel → Sounds picks a pack of interface sounds (Off by
default): Classic, Futuristic, Robotic, Arcade, Neon Noir (Blade
Runner-inspired: warm synth brass, long echoes, rain under the game-start
sound), Fairy (tiny bells and sparkle dust), Princess (a music box, harp and
a gentle royal fanfare), Flowers (a soft kalimba, a breathy flute and a
breeze) or Frog (ribbits, tiny peepers, water drops and a splash). Each has a sound for moving (D-pad, L1, R1), A, B, the menu button
and starting a game; the Sound volume slider (5% steps, or touch the bar)
sets them against the media volume.
The sounds are synthesized by `tools/make_sounds.py` (no samples), which
writes `app/src/main/res/raw/ui_*.ogg`.

### Screen effect

Settings → Look and feel → Screen effect puts the built-in player's CRT
or Curved CRT shader over all of Deckard's own screens (Off by default):
a line every 4 pixels, the same color mask, and for Curved CRT the same
bulging tube and darker corners. It needs Android 13 or later.

### Defaults

Every setting with a choice of values marks the default one "(default)":
in Settings, the game's quick settings, the emulator settings and the
emulator picker. X on a setting puts it back to its default (Y on Controls
and shortcuts, where X turns a button off, and Start in Shaders and
scaling, where X changes the scaling).

These settings live in `files/player.json`. The player runs in its own
process and both processes write to the file, so it's read fresh each time.

### Achievements in the built-in player

Setup asks for it after the profile sign-in, and Settings → RetroAchievements
→ Earn achievements in Deckard does the same: it signs in with your password
once; Deckard keeps only the token RetroAchievements sends
back. It's separate from the profile sign-in, and reinstalling Deckard loses
it: with a profile but without this, the player says so once a day, unless
you signed out yourself. Then pick a mode:

- **Casual** (default): save states and cheats allowed. Works offline: the first time
  you play a game online, its achievements are kept on the device. Games in
  Favorites and Want to Play don't wait for that: while online, Deckard
  keeps their achievements and your unlocks ready (twice a day, and right
  away for a game newly added to either list; the Achievements page's Offline
  tab shows which are), without showing them as
  played on the site. Offline
  unlocks wait in a queue and are sent with their real unlock time once
  there's a connection (on the next game start, when Deckard comes back to
  the front, or from Settings).
- **Hardcore**: no save states or cheats, and it needs a connection. Deckard
  introduces itself to RetroAchievements as Deckard, and RetroAchievements
  only accepts hardcore from emulators it has approved, so for now a
  hardcore session says so and carries on in casual.

Earning one plays a sound and shows a notification. Settings → RetroAchievements has both:
**Achievement sound** (Chime, Bells, Arcade, Fanfare or off) and **Where notifications appear**
(top or bottom middle, or any corner), which is for all of the player's messages.

Unlocks, leaderboards, challenge and progress indicators show over the
game; the pause menu shows the mode and your count. **Achievements** in the
pause menu lists the game's: pinned first, then the ones still to earn
(with their progress), then the earned. A pins one (up to three) so it stays
in the top-left corner while playing, with its progress kept up to date;
it unpins itself once earned. Achievements use
[rcheevos](https://github.com/RetroAchievements/rcheevos) (MIT), bundled
in `app/src/main/cpp/rcheevos/`.

They work on every system the built-in player runs. Discs can be plain or
packed: `.chd`, `.pbp` and `.cso` for PlayStation and PSP; `.chd` for PC Engine CD; `.rvz` (as Dolphin
makes them), `.gcz` and `.ciso` for the GameCube. RetroAchievements only knows
some versions of each game: when it says this one has none, another region's
may.

## Sync (Syncthing-Fork)

Deckard works with [Syncthing-Fork](https://f-droid.org/packages/com.github.catfriend1.syncthingfork/)
to keep saves the same on all your devices. Share these folders in
Syncthing-Fork (Settings → Sync shows which aren't shared yet):
`Deckard` (the built-in player's saves and states), `RetroArch/saves`,
`RetroArch/states`, and your ROM folder if you like.

- **Sync around play** (on by default): Syncthing runs while Deckard or a
  game is on screen, and goes back to its own run conditions 5 minutes after
  you leave Deckard (3 hours after starting a game; coming back resets it).
  In Syncthing-Fork, turn on Settings → Behaviour → Service Control by
  broadcast for this to work.
- **Save conflicts**: when two devices changed the same save before
  syncing, Syncthing keeps both (`.sync-conflict-…` files). Before a game
  starts, Deckard asks which one to keep; the other moves to
  `Deckard/backups/`. Settings → Sync lists all of them too.
- **Sync status**: paste Syncthing's API key (its web GUI → Actions →
  Settings → General) in Settings → Sync → Show sync status to see each
  folder's state. With the key, Deckard also asks Syncthing to look for
  changed saves as soon as you come back from a game.

## Updates

Deckard checks this repository's releases each time it starts and about
once a day (Settings → Deckard → Check for updates automatically). When a
newer version is out, the gear on the home screen gets a dot and the
Deckard row in Settings shows it; A opens its release notes, then
downloads the APK, checks it's Deckard and newer, and opens Android's
installer, which asks before installing. The first time, Android asks you
to allow Deckard to install apps.

Settings → Deckard links here (Source code), along with the maker's website,
Bluesky, Codeberg and Ko-fi.

## Crash reports

When Deckard or a game closes by an error, or stops answering, Deckard says so
the next time it's on the screen and keeps a report in Settings → Deckard →
Crash reports: the version, the device, the game and its emulator, and where
it went wrong. Nothing is sent anywhere. Open one to read it, then Share or
Copy it into an [issue](https://github.com/Gaalpos/deckard/issues) if you want
it looked at. The last 10 stay on the device; what crashed inside an emulator
is only told by Android 12 and up.

## Artwork

Covers come from ES-DE's `downloaded_media` folder when ES-DE has scraped
the library, and from the [libretro-thumbnails](https://github.com/libretro-thumbnails)
collection otherwise (Settings → Artwork → Scrape covers: pick the systems,
then every game or only the ones without a cover). Downloads are
matched by No-Intro file name, falling back to the title in the game's
region, and saved in Deckard's own app folder with the same layout as
ES-DE's.

To choose a game's cover yourself, open its Options (Start) → **Find a
cover**. It shows every close match in libretro-thumbnails (box art, plus
the title screen and an in-game shot), RetroAchievements' box art, title
screen and in-game shot for that ROM (when signed in), and the lead picture
of matching Wikipedia articles. A on one makes it the cover, ahead of ES-DE's
and the downloaded one; "Search for" tries other words (another title, or
the name in another region), and **Automatic cover** goes back.

Bezels for the built-in player come from [The Bezel Project](https://github.com/thebezelproject)
(see Emulation → Bezel).
