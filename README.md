# Deckard

A retro game launcher for Android handhelds, built for the Retroid Pocket
Classic first. Material 3 Expressive, controller-first, free software
(GPL-3.0).

Download the APK from [Releases](https://github.com/Gaalpos/deckard/releases).

> [!IMPORTANT]
> **Have 0.44 or earlier? You'll need to reinstall Deckard once to get 0.45 or later.**
> I lost the key that signed Deckard up to 0.44, and Android only updates an app when the
> new version is signed with the same key. The update will download, but Android won't
> install it. Sorry about that! See [how to reinstall and keep your settings](#reinstalling-for-045).

## Screenshots

| | |
|---|---|
| ![Shelf home](screenshots/home.webp) | ![Favorites row on the shelf](screenshots/home-favorites.webp) |
| Shelf home: your games, the focused one's art behind | Move down and Favorites becomes the big row |
| ![Shelf menu](screenshots/menu.webp) | ![Search](screenshots/search.webp) |
| The shelf's menu | Search across every system |
| ![Search with the system keyboard](screenshots/search-system-keyboard.webp) | ![Search with the D-pad keyboard](screenshots/search-dpad-keyboard.webp) |
| Type with the system keyboard… | …or the optional D-pad keyboard |
| ![Details page, Achievements tab](screenshots/details-achievements.webp) | ![Details page, Similar tab](screenshots/details-similar.webp) |
| Details page (Y): achievements | Similar games |
| ![Library](screenshots/library.webp) | ![A game list](screenshots/favorites.webp) |
| Library: collections and systems | A game list with the focused game's cover |
| ![Play time as a list](screenshots/play-time-list.webp) | ![Play time as a grid](screenshots/play-time-grid.webp) |
| Play time as a list… | …or a grid (Y switches) |
| ![Achievements overview](screenshots/achievements.webp) | ![Player settings](screenshots/settings-player.webp) |
| Your RetroAchievements | Emulation settings |
| ![Screen settings per system](screenshots/settings-screen.webp) | ![Pinned row settings](screenshots/pinned.webp) |
| Shader, scaling and bezel for each system | |

## Status

Phases 1–10: setup wizard, ROM folder scan, three home screens (system
carousel like ES-DE, grid like Onion OS, a shelf of your games like
SteamOS), game lists, Settings, launching games with
RetroArch cores or standalone emulators, box art, Favorites, Recently
played, custom collections, each game's details page with its
RetroAchievements and a built-in player for Nintendo's consoles and
handhelds up to the N64 and DS, and the PSP, that earns achievements, offline too, with
fast-forward, rewind, shaders, each emulator's own settings, remappable buttons and menu-button
shortcuts, saves synced between devices with Syncthing-Fork, play time
for every game, a full RetroAchievements companion (Wasabi) as the Achievements page, and backups to a folder that
also share play time between devices, and Search. Emulator choices and favorites
made in ES-DE are picked up automatically.

In a game list: A plays, Y opens the game's details, X favorites, Start
opens the game's options (Favorites, collections, Remove from Recently
played, the system's emulator), B goes back. With no game focused, Start
opens Settings. Select opens Search from anywhere. On a Retroid Pocket
Classic the round button under the screen opens the shelf's menu (on the
other home screens and elsewhere, Settings).

A game taken off Recently played comes back the next time it's played.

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
  item goes to the bottom one. Settings → Look and feel → Left side menu reorders the
  menu (hold an item and drag it, or Y picks it up and up and down move it)
  and hides items (A); Settings always stays, and only the left side menu
  has it. Left side menu look shows its buttons as tiles instead of a list,
  here and over a game; a game's own menu has its look in Settings → Emulation. On a Retroid its last item is Turn off: hold A (or a
  finger) on it for 2 seconds and the device turns off; letting go earlier
  cancels it. Settings → Look and feel → Right side menu does the same for the
  quick settings on the right (Wi-Fi, Bluetooth, Rotation, Button layout,
  Brightness, Volume), on home and in games. The menu button opens the side
  menu on every one of Deckard's screens, not just home (Home in it goes
  back to home).
- **Two buttons under the screen** (Retroid Pocket 6): each opens the menu
  on its side. Home (left) opens the left side menu and the menu button
  (right) the quick settings; in a game, the right one opens the game's menu
  and the quick settings side by side. Home in a game keeps it running: it's
  the left side menu's first item, and B or Home again goes back to it.
  Starting another game closes it, keeping its place. Deckard finds them on
  its own; Settings → Emulation or Look and feel → Menu buttons sets One or
  Two by hand.
- **One button under the screen** (Retroid Pocket Classic): in a game, a
  press opens the game's menu on the left and the quick settings on the
  right, and holding it (under a second) opens the
  left side menu over the game, as Home does with two. For a shortcut, press
  the other button before that. Settings → Emulation → Side panels in games →
  Hold the menu button turns it off. On Deckard's own screens a press already
  opens the left side menu.
- **Pinned** is the shelf's bottom row: collections, systems and parts of
  Deckard (Achievements, Play time, Search, Library, Apps, Settings) a press
  away. Its tiles keep one size; the game rows share the rest of the
  screen. Settings → Look and feel → Pinned, or Start on the row, picks what's
  pinned (A) and the order (Y picks a pin up, up and down move it).

## Settings

Settings opens on a list of sections, each with a line on what's inside:
Library, Emulation, Look and feel, Artwork, RetroAchievements,
Sync, Your data and Deckard (updates, the home app, setup and links). A opens one, B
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
  Super Game Boy borders and that switch); some options take effect after
  Reset or the next start. A game with its own profile keeps its own screen,
  speed and controls.
- **Every emulator:** resume, fast-forward and rewind, controls, back
  buttons, Screen (every system's shader, scaling and bezel at a glance, the
  same ones as on the emulators' pages, with brightness and rotation), the
  menu button and quick settings, and emulators and games with their own
  settings.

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
are in. The others open **Play together** in the left side menu and pick the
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

**Clubs** in the left side menu (it can also be pinned to the shelf) shows the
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

A ROM is matched to its RetroAchievements game by its hash, computed like
RetroArch does for cartridge systems (also inside .zip files), and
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
Advance, Nintendo DS, Nintendo 64, PlayStation and PSP games can run inside Deckard, with no other app installed. Each of
these systems offers a "(Built-in)" choice in its emulator list; it's the
default unless you picked another emulator for that system in Deckard
(ES-DE's choice doesn't override it).

| Systems | Core | License |
|---|---|---|
| NES, FDS | [FCEUmm](https://github.com/libretro/libretro-fceumm) | GPL-2.0 |
| SNES | [Mesen-S](https://github.com/libretro/Mesen-S) | GPL-3.0 |
| GB, GBC, GBA | [mGBA](https://github.com/libretro/mgba) | MPL-2.0 |
| DS | [melonDS DS](https://github.com/JesseTG/melonds-ds), built from [melonDS ES3](https://github.com/Rodrigo14090/melonds-es3) for OpenGL ES rendering | GPL-3.0 |
| N64 | [joey64-core](https://github.com/JoeysRetroHandhelds/joey64-core), Joey64's Mupen64Plus-Next fork, drawn with GLideN64 on OpenGL ES | GPL-2.0-or-later |
| PSP | [PPSSPP](https://github.com/hrydgard/ppsspp), on OpenGL ES | GPL-2.0-or-later |
| PS1 | [PCSX-ReARMed](https://github.com/libretro/pcsx_rearmed) | GPL-2.0-or-later |
| GameCube (experimental) | [Dolphin](https://github.com/libretro/dolphin), libretro's build, on OpenGL ES 3.2 | GPL-2.0-or-later |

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

In a game, the menu button (the round button under a Retroid Pocket
Classic's screen, or a pad's Home button) or Select + Start opens the menu: Resume, Save
state, Load state, Quick settings, Reset and Quit. The game's own saves go to
`Deckard/saves/<system>/` and save states to `Deckard/states/<system>/` in
the device's storage. BIOS files (e.g. `disksys.rom` for the FDS, or the
optional `gba_bios.bin`) are read from `Bios/` when that folder exists,
otherwise from RetroArch's `system` folder.

**Resume where you left off** (on by default, Settings → Emulation):
closing a game, or leaving it with the Home button, keeps its exact place
in `<game>.resume.state`, and starting the game again picks up from there.
Not in hardcore, where save states aren't allowed.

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
  left and right change them, or touch the bar.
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
  the lights' three settings, the controller style's three and turning
  the device off (see `data/RetroidService.kt`). An effect changes
  the color setting several times a second.
- **Resolution** (3D consoles): how big the emulator draws the picture, for
  every game on it. A picks the next one, X goes back to the default (the one
  that fills the screen), marked "(default)". An N64 game takes it from its
  next start. The Resolution row in Settings → Right side menu hides it.
- **Game profile**, below those: off, the game plays like every other one.
  On, it has its own settings, shown right under the switch with a note
  saying they're only for this game (they start as a copy of the ones it
  plays with and are kept if it's turned off again): the DS's screen layout
  and screens, shader, scaling, bezel, fast-forward, rewind, and **controls
  and shortcuts**. The rest of the panel stays as it is: brightness and
  volume are the same for every game. The settings for every game are in
  Settings → Emulation.

Settings → Emulation → Side panels in games picks how they open in
a game, and Settings → Look and feel → Side panels on home on Deckard's own
screens, each on its own. Menu button: Separate (the default on home) is as
above. Together (the default in games): the menu button opens the menu and the quick settings side by
side, the menu on the left and the quick settings on the right; L1 and R1
switch between them, and so does the D-pad (right from the menu, left from
the quick settings' left edge). In a game that's the pause menu; on the
Deckard's screens it's the side menu.
The quick settings shortcut then opens both, with the quick settings first.

Quick settings button (in the game page) changes the button held with the
menu button to open it (Y at first; the same as its shortcut in Controls).
On home, Quick settings turns that shortcut on for Deckard's own screens
(Together doesn't need it): Wi-Fi, Bluetooth, rotation, the screen's
brightness and the volume, plus a way into Settings. There the menu button
on its own counts when it's let go, so it can be held for the shortcut.
Rotation is Android's auto-rotate there too (and in Settings → Look and
feel → Rotation): every Rotation switch in Deckard is that one. Brightness
and rotation need Android's "Modify system settings" for Deckard once: A
on either opens that page. Quick settings
look, on each page, shows the panel as tiles (the default), the text beside the icon, or as a list.
Brightness and Volume are sliders in both.
Game menu look (in the game page) does the same for the game's own menu (Resume, Save state,
Emulator settings…), a list at first, apart from the left side menu's.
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
- **Menu button shortcuts** (with shortcuts on): hold the menu button and press another
  button: R1 save state, L1 load state, R2 fast-forward on/off, L2 rewind
  (while held), X next shader, Y quick settings, R3 (the right stick pressed
  in) screenshot, and for the DS Select swap
  screens and Start next custom layout; Reset and Quit can be given a
  button too. Change them in Settings → Emulation → Controls and shortcuts
  (A to set, X to turn a shortcut off, Y back to its default). The game never
  sees the second button.
- **Back buttons** (Settings → Emulation → Back buttons), for handhelds and
  pads with extra ones: Add a back button, press it, then choose what it does
  in every game, a game button or any shortcut, without holding the menu
  button. X on one forgets it. This needs the button to reach Android as one of its
  own; one the device's own software already turned into A, L1 and so on
  can't be told apart from it, and Deckard says so.
- **Screenshots** are PNGs in `Pictures/Deckard`, named after the game, with
  the picture as it's on the screen (shader and bezel too).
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

Settings → RetroAchievements → Earn achievements in Deckard signs in with
your password once; Deckard keeps only the token RetroAchievements sends
back. Then pick a mode:

- **Casual** (default): save states allowed. Works offline: the first time
  you play a game online, its achievements are kept on the device. Games in
  Favorites and Want to Play don't wait for that: while online, Deckard
  keeps their achievements and your unlocks ready (twice a day, and right
  away for a game newly added to either list), without showing them as
  played on the site. Disc images and `.7z` files can't be prepared this
  way. Offline
  unlocks wait in a queue and are sent with their real unlock time once
  there's a connection (on the next game start, when Deckard comes back to
  the front, or from Settings).
- **Hardcore**: no save states, and it needs a connection. Deckard
  introduces itself to RetroAchievements as Deckard, and RetroAchievements
  only accepts hardcore from emulators it has approved, so for now a
  hardcore session says so and carries on in casual.

Unlocks, leaderboards, challenge and progress indicators show over the
game; the pause menu shows the mode and your count. **Achievements** in the
pause menu lists the game's: pinned first, then the ones still to earn
(with their progress), then the earned. A pins one (up to three) so it stays
in the top-left corner while playing, with its progress kept up to date;
it unpins itself once earned. Achievements use
[rcheevos](https://github.com/RetroAchievements/rcheevos) (MIT), bundled
in `app/src/main/cpp/rcheevos/`.

The cores are built from source with the NDK and ship inside the APK:

```bash
native/build-cores.sh            # all cores; or name one: fceumm, mgba, mesens, melondsds, joey64, ppsspp, pcsx, dolphin
```

Each core's source is a git submodule in `native/cores/` at a pinned commit,
and so are the libraries melonDS DS would otherwise download while configuring
(`native/cores/melonds-deps/`), so the build needs no network. Clone with
`git clone --recurse-submodules` (the script also checks out missing ones). It
copies the stripped libraries to
`app/src/main/jniLibs/arm64-v8a/libcore_<name>.so`. It needs the Android NDK
and the SDK's CMake.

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

Settings → About links here (Source code), along with the maker's website,
Bluesky, Codeberg and Ko-fi.

### Reinstalling for 0.45

Versions from 0.45 on are signed with a new key, because the old one was lost. Android
can't update 0.44 or earlier to them, so Deckard has to be uninstalled and installed again,
once. Later updates work as usual.

1. Played offline? Connect to the internet and open Deckard, so achievements still waiting
   are sent (Settings → RetroAchievements).
2. In Settings → Your data → Backups, pick a folder and choose **Back up now**.
   Check that the `deckard-….json` file is in it.
3. Uninstall Deckard, then install the new APK from
   [Releases](https://github.com/Gaalpos/deckard/releases).
4. After the setup, pick the same folder in Settings → Your data → Backups and restore the
   backup you made, marked "Other device". Not the newest one: picking the folder makes a new
   backup of the empty install. Leave "Play time from other devices" on: your earlier play time is counted that way.

Settings, collections and play time come back with the backup. Game saves and save states
are in the `Deckard` folder in the device's storage, which uninstalling doesn't touch. You'll need to sign in
again (RetroAchievements, Syncthing, RetroShelf), and covers downloaded or picked in Deckard
have to be downloaded or picked again.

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

## Build

```bash
JAVA_HOME=~/Android/jdk ./gradlew assembleDebug
```

The APK lands in `app/build/outputs/deckard/` as `deckard-<version>[-debug].apk`.

Release builds (`assembleRelease`) need Deckard's signing key in `~/Keys/deckard/`
(or `-PdeckardKeys=<folder>`): `signing.properties`, with `storeFile`, `storePassword`,
`keyAlias` and `keyPassword`, and the key store it names. Android only updates an app
with an APK signed by the same key. Debug builds use it when it's there, and `-Pfdroid`
builds are left unsigned.

## Layout

```
app/src/main/java/app/deckard/
  MainActivity.kt        entry point, controller buttons, screen switching
  ui/WantScreens.kt      retroachievements.org sign-in for Want to Play
  data/Systems.kt        system catalog (ES-DE folder names, extensions, RA console ids)
  data/Library.kt        ROM scanner and library cache
  ui/AppsScreen.kt       the device's apps, and asking to be the home app
  data/Storage.kt        all-files access, folder picker paths, ES-DE detection
  data/Prefs.kt          settings
  data/RaAccount.kt      RetroAchievements username + Web API key check
  data/Emulators.kt      emulator catalog (after ES-DE's Android rules) and launching
  data/Artwork.kt        covers: ES-DE media, libretro-thumbnails downloads, picked covers
  data/CoverSearch.kt    Find a cover: libretro-thumbnails and Wikipedia lookups
  data/MenuButtons.kt    one or two buttons under the screen (Retroid Pocket 6's Home)
  data/BackButtons.kt    buttons on the back: telling them apart, and what each does
  data/Screenshots.kt    the Screenshot shortcut: the game's picture as a PNG
  ui/StickLightsScreen.kt the joystick lights' page, in Settings and the quick settings
  data/RetroidService.kt Retroid's system service: the few settings Deckard may change through it, and turning off
  ui/HoldPress.kt        a button that acts once it's been held (Turn off)
  data/ControllerStyle.kt Retroid's controller style (Xbox or Standard), for every app
  data/StickLights.kt    the joystick lights (Retroid Pocket 6), through Retroid's system service
  data/Collections.kt    favorites and custom collections, ES-DE import
  data/RaApi.kt          RetroAchievements Web API (game, leaderboards, friends, unlocks)
  data/RaMatch.kt        ROM → RetroAchievements game: RA hash, then title
  data/RaWeb.kt          retroachievements.org scripts: a game's page, Want to Play changes
  data/Clubs.kt          the game clubs: Play Retro Games Club's API and retroshelf's clubs page
  data/RetroShelf.kt     retroshelf.org: linking with a code, the play session queue and sending it
  data/RaConnect.kt      player's RetroAchievements connection, offline cache and unlock queue
  data/Syncthing.kt      Syncthing-Fork: start/follow broadcasts, local REST API
  data/SyncAround.kt     Sync around play (start on show, hand back later)
  data/SaveConflicts.kt  finds .sync-conflict saves, keeps the chosen one
  data/PlayerSettings.kt player speed, rewind, controls, shortcuts, shader, scaling and bezel per system, emulators' own settings
  data/Updates.kt        GitHub releases: newest version, APK download and checks
  data/Backup.kt         backup files: write, list, restore, other devices' play time
  ui/Theme.kt            palette, motion, shapes, type
  ui/Components.kt       focus cards, pill buttons, wavy progress, loading, hint bar
  ui/Art.kt              cover image with a system-colored placeholder
  ui/BrandIcons.kt       the About links' logos (Simple Icons, CC0)
  ui/CoverSearchScreen.kt a game's Find a cover page
  ui/GamepadTestScreen.kt Settings → Emulation → Gamepad test
  ui/BackButtonsScreen.kt Settings → Emulation → Back buttons
  ui/SetupScreen.kt      first-run wizard
  ui/HomeScreen.kt       system carousel and grid, Library screen
  ui/ShelfScreen.kt      shelf home: game rows, backdrop, side menu
  ui/GamesScreen.kt      a system's games with the focused game's cover
  ui/EmulatorScreen.kt   pick a system's emulator
  ui/EmulationScreens.kt an emulator's page (screen, speed, controls, its own options), the DS layout editor without a game
  data/CoreOptions.kt    the built-in emulators' own settings (what they are, kept between games)
  ui/CollectionScreens.kt game options (Start), new and edit collection
  ui/DetailsState.kt     details page state, tabs and filters
  ui/DetailsScreen.kt    details page (Y), achievement page, hidden page reader
  ui/SettingsScreen.kt   settings, emulators per system, RetroAchievements sign-in
  ui/SyncScreens.kt      Settings → Sync, API key, save conflict picker
  ui/RetroShelfScreen.kt Settings → Your data → RetroShelf: the code, QR code and link
  wasabi/                the Achievements page: Wasabi (screens, view model, RA client), hosted by WasabiHost.kt
  ui/PlayerScreens.kt    Settings → Emulation, Controls (remapping, menu-button shortcuts), Screen,
                         games with their own settings
  ui/ClubsScreen.kt      Clubs: what people are playing together now
  ui/PlayTimeScreen.kt   time played per game, as a list or a grid
  ui/UpdateScreen.kt     new version page, Settings' update row and About links
  ui/MenuOptionsScreen.kt Settings → Left side menu: order and hidden items
  ui/PanelOptionsScreen.kt Settings → Right side menu: the quick settings' order and hidden rows
  ui/PinOptionsScreen.kt Settings → Pinned: what the shelf's Pinned row shows
  ui/SearchScreen.kt     Search: query field, optional D-pad keyboard, results
  ui/BackupScreen.kt     Settings → Backups: folder, automatic backups, restore
  player/PlayerActivity.kt built-in player: controls, pause menu, saves (own process)
  player/PerfOverlay.kt  the performance overlay: what it measures and shows
  player/QuickPanel.kt   the quick settings panel (list or tiles) and its Controls page
  ui/HomeQuickPanel.kt   the quick settings on Deckard's own screens
  player/DsScreenEditor.kt moving and resizing the DS's screens (Custom layout)
  player/Bezels.kt       bezels: your own or The Bezel Project's, matched and downloaded
  player/Native.kt       bridge to the native player
  player/BuiltInCores.kt bundled cores and where saves, states and BIOS live
  player/RaBridge.kt     native ↔ Kotlin for achievements: server requests, events
  player/AchievementOverlay.kt popups and indicators over the game
app/src/main/cpp/
  player.cpp             libretro frontend: core loading, GLES video, filters and
                         bezels, AAudio sound, fast-forward, rewind
  achievements.cpp       RetroAchievements through rcheevos' rc_client
  rcheevos/              rcheevos v12.5.0 (MIT), unmodified
native/build-cores.sh    builds the bundled cores from source
```
