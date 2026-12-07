# Deckard

A retro game launcher for Android handhelds, built for the Retroid Pocket
Classic first. Material 3 Expressive, controller-first, free software
(GPL-3.0).

Download the APK from [Releases](https://github.com/Gaalpos/deckard/releases).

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
| Your RetroAchievements | Built-in player settings |
| ![Screen settings per system](screenshots/settings-screen.webp) | ![Pinned row settings](screenshots/pinned.webp) |
| Filter and scaling for each system | |

## Status

Phases 1–10: setup wizard, ROM folder scan, three home screens (system
carousel like ES-DE, grid like Onion OS, a shelf of your games like
SteamOS), game lists, Settings, launching games with
RetroArch cores or standalone emulators, box art, Favorites, Recently
played, custom collections, each game's details page with its
RetroAchievements and a built-in player for Nintendo's 8- and 16-bit
consoles and handhelds that earns achievements, offline too, with
fast-forward, rewind, screen filters, remappable buttons and menu-button
shortcuts, saves synced between devices with Syncthing-Fork, play time
for every game, an Achievements overview, and backups to a folder that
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

Settings → Look → Home screen picks one of three. "Start on" picks the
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
  All games first. The menu (the round button) also has Achievements (your points, the
  last 30 days' unlocks and every game you've earned in, A for its
  details), Play time and Search. Menus wrap around: up from the top
  item goes to the bottom one. Settings → Look → Side menu reorders the
  menu (Y picks an item up, up and down move it) and hides items (A);
  Settings always stays.
- **Pinned** is the shelf's bottom row: collections, systems and parts of
  Deckard (Achievements, Play time, Search, Library, Settings) a press
  away. Its tiles keep one size; the game rows share the rest of the
  screen. Settings → Look → Pinned, or Start on the row, picks what's
  pinned (A) and the order (Y picks a pin up, up and down move it).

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
between a list and a grid of covers; the choice is remembered.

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

NES and Famicom Disk System, SNES, Game Boy, Game Boy Color and Game Boy
Advance games can run inside Deckard, with no other app installed. Each of
these systems offers a "(Built-in)" choice in its emulator list; it's the
default unless you picked another emulator for that system in Deckard
(ES-DE's choice doesn't override it).

| Systems | Core | License |
|---|---|---|
| NES, FDS | [FCEUmm](https://github.com/libretro/libretro-fceumm) | GPL-2.0 |
| SNES | [Mesen-S](https://github.com/libretro/Mesen-S) | GPL-3.0 |
| GB, GBC, GBA | [mGBA](https://github.com/libretro/mgba) | MPL-2.0 |

In a game, the menu button (the round button under a Retroid Pocket
Classic's screen, or a pad's Home button) or Select + Start opens the menu: Resume, Save
state, Load state, Screen filter, Scaling, Reset and Quit. The game's own saves go to
`Deckard/saves/<system>/` and save states to `Deckard/states/<system>/` in
the device's storage. BIOS files (e.g. `disksys.rom` for the FDS, or the
optional `gba_bios.bin`) are read from `Bios/` when that folder exists,
otherwise from RetroArch's `system` folder.

**Resume where you left off** (on by default, Settings → Player):
closing a game, or leaving it with the Home button, keeps its exact place
in `<game>.resume.state`, and starting the game again picks up from there.
Not in hardcore, where save states aren't allowed.

### Speed, screen and controls

- **Fast-forward:** hold R2 for 2×, 3× or 4× speed (Settings → Player).
  It can also switch on and off with one press instead, or be turned Off,
  so its button and shortcut do nothing.
- **Rewind:** hold L2 to go back up to about 20 seconds. The player keeps
  recent save states in up to 48 MB of memory: every frame on small
  consoles, less often for the GBA. Rewind is off in hardcore, as
  RetroAchievements requires.
- **Screen filter**, chosen for each system in the game's menu: Sharp
  (crisp, even pixels), Smooth, CRT (scanlines and a faint RGB mask) or
  LCD (a pixel grid).
- **Scaling**, also for each system: Fit (as big as the screen allows, in
  the game's shape), Integer (whole multiples only) or Stretch.
- **Settings → Player → Screen** lists every built-in system: A changes
  its filter, X its scaling, without starting a game.
- **Super Game Boy borders** are off by default, so Game Boy games that
  support the Super Game Boy fill the screen instead of sitting inside a
  decorative frame. Turn them on in Settings → Player → Screen.
- **Controls** (Settings → Player → Controls): press A on a game button or
  hotkey, then the button you want. A button already in use swaps over.
  The D-pad isn't remappable.
- **Menu button shortcuts:** hold the menu button and press another
  button: R1 save state, L1 load state, R2 fast-forward on/off, L2 rewind
  (while held), X next screen filter; Reset and Quit can be given a
  button too. Change them in Settings → Player → Controls and shortcuts
  (A to set, X to turn a shortcut off). The game never sees the second
  button.

These settings live in `files/player.json`. The player runs in its own
process and both processes write to the file, so it's read fresh each time.

### Achievements in the built-in player

Settings → RetroAchievements → Earn achievements in Deckard signs in with
your password once; Deckard keeps only the token RetroAchievements sends
back. Then pick a mode:

- **Casual** (default): save states allowed. Works offline: the first time
  you play a game online, its achievements are kept on the device; offline
  unlocks wait in a queue and are sent with their real unlock time once
  there's a connection (on the next game start, when Deckard comes back to
  the front, or from Settings).
- **Hardcore**: no save states, and it needs a connection. Deckard
  introduces itself to RetroAchievements as Deckard, and RetroAchievements
  only accepts hardcore from emulators it has approved, so for now a
  hardcore session says so and carries on in casual.

Unlocks, leaderboards, challenge and progress indicators show over the
game; the pause menu shows the mode and your count. Achievements use
[rcheevos](https://github.com/RetroAchievements/rcheevos) (MIT), bundled
in `app/src/main/cpp/rcheevos/`.

The cores are built from source with the NDK and ship inside the APK:

```bash
native/build-cores.sh            # all cores; or name one: fceumm, mgba, mesens
```

It clones each core's libretro repository into `native/cores/` (pinned
commits) and copies the stripped libraries to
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

## Artwork

Covers come from ES-DE's `downloaded_media` folder when ES-DE has scraped
the library, and from the [libretro-thumbnails](https://github.com/libretro-thumbnails)
collection otherwise (Settings → Download missing covers). Downloads are
matched by No-Intro file name, falling back to the title in the game's
region, and saved in Deckard's own app folder with the same layout as
ES-DE's.

## Build

```bash
JAVA_HOME=~/Android/jdk ./gradlew assembleDebug
```

The APK lands in `app/build/outputs/deckard/` as `deckard-<version>[-debug].apk`.

## Layout

```
app/src/main/java/app/deckard/
  MainActivity.kt        entry point, controller buttons, screen switching
  ui/WantScreens.kt      retroachievements.org sign-in for Want to Play
  data/Systems.kt        system catalog (ES-DE folder names, extensions, RA console ids)
  data/Library.kt        ROM scanner and library cache
  data/Storage.kt        all-files access, folder picker paths, ES-DE detection
  data/Prefs.kt          settings
  data/RaAccount.kt      RetroAchievements username + Web API key check
  data/Emulators.kt      emulator catalog (after ES-DE's Android rules) and launching
  data/Artwork.kt        covers: ES-DE media, libretro-thumbnails downloads
  data/Collections.kt    favorites and custom collections, ES-DE import
  data/RaApi.kt          RetroAchievements Web API (game, leaderboards, friends, unlocks)
  data/RaMatch.kt        ROM → RetroAchievements game: RA hash, then title
  data/RaWeb.kt          retroachievements.org scripts: a game's page, Want to Play changes
  data/RaConnect.kt      player's RetroAchievements connection, offline cache and unlock queue
  data/Syncthing.kt      Syncthing-Fork: start/follow broadcasts, local REST API
  data/SyncAround.kt     Sync around play (start on show, hand back later)
  data/SaveConflicts.kt  finds .sync-conflict saves, keeps the chosen one
  data/PlayerSettings.kt player speed, rewind, controls, shortcuts, filter and scaling per system
  data/Updates.kt        GitHub releases: newest version, APK download and checks
  data/Backup.kt         backup files: write, list, restore, other devices' play time
  ui/Theme.kt            palette, motion, shapes, type
  ui/Components.kt       focus cards, pill buttons, wavy progress, loading, hint bar
  ui/Art.kt              cover image with a system-colored placeholder
  ui/SetupScreen.kt      first-run wizard
  ui/HomeScreen.kt       system carousel and grid, Library screen
  ui/ShelfScreen.kt      shelf home: game rows, backdrop, side menu
  ui/GamesScreen.kt      a system's games with the focused game's cover
  ui/EmulatorScreen.kt   Settings → Emulators (every system), pick a system's emulator
  ui/CollectionScreens.kt game options (Start), new and edit collection
  ui/DetailsState.kt     details page state, tabs and filters
  ui/DetailsScreen.kt    details page (Y), achievement page, hidden page reader
  ui/SettingsScreen.kt   settings, emulators per system, RetroAchievements sign-in
  ui/SyncScreens.kt      Settings → Sync, API key, save conflict picker
  ui/PlayerScreens.kt    Settings → Player, Controls (remapping, menu-button shortcuts), Screen
  ui/AchievementsScreen.kt your RetroAchievements: points, recent unlocks, every game
  ui/PlayTimeScreen.kt   time played per game, as a list or a grid
  ui/UpdateScreen.kt     new version page, Settings' update row and About links
  ui/MenuOptionsScreen.kt Settings → Side menu: order and hidden items
  ui/PinOptionsScreen.kt Settings → Pinned: what the shelf's Pinned row shows
  ui/SearchScreen.kt     Search: query field, optional D-pad keyboard, results
  ui/BackupScreen.kt     Settings → Backups: folder, automatic backups, restore
  player/PlayerActivity.kt built-in player: controls, pause menu, saves (own process)
  player/Native.kt       bridge to the native player
  player/BuiltInCores.kt bundled cores and where saves, states and BIOS live
  player/RaBridge.kt     native ↔ Kotlin for achievements: server requests, events
  player/AchievementOverlay.kt popups and indicators over the game
app/src/main/cpp/
  player.cpp             libretro frontend: core loading, GLES video and filters,
                         AAudio sound, fast-forward, rewind
  achievements.cpp       RetroAchievements through rcheevos' rc_client
  rcheevos/              rcheevos v12.5.0 (MIT), unmodified
native/build-cores.sh    builds the bundled cores from source
```
