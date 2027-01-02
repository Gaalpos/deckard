# Building Deckard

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

## The built-in emulators

The cores are built from source with the NDK and ship inside the APK:

```bash
native/build-cores.sh            # all cores; or name one: fceumm, mgba, mesens, melondsds, joey64, ppsspp, pcsx, dolphin, blastem, pcefast, ngp, wswan, wideds
```

Each core's source is a git submodule in `native/cores/` at a pinned commit,
and so are the libraries melonDS DS would otherwise download while configuring
(`native/cores/melonds-deps/`), so the build needs no network. Clone with
`git clone --recurse-submodules` (the script also checks out missing ones). It
copies the stripped libraries to
`app/src/main/jniLibs/arm64-v8a/libcore_<name>.so`. It needs the Android NDK
and the SDK's CMake, and Python 3 for BlastEm: it generates its CPU cores while
building, in files so large that this one takes about five minutes.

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
  data/Cheats.kt         cheats: a game's own, libretro-database's, and each core's way of writing codes
  data/CoverSearch.kt    Find a cover: libretro-thumbnails and Wikipedia lookups
  data/MenuButtons.kt    one or two buttons under the screen (Retroid Pocket 6's Home)
  data/BackButtons.kt    buttons on the back: telling them apart, and what each does
  data/Screenshots.kt    the Screenshot shortcut: Android's own (Retroid) or the game's picture as a PNG, and listing them
  ui/Glass.kt            the liquid glass look: backdrop, blur and edges (its colors are in Theme.kt's Palette)
  data/Notices.kt        where a game's notices show, and the achievement sounds (tools/make_unlock_sounds.py)
  ui/ScreenshotsScreen.kt Screenshots: the grid and one full screen
  ui/StickLightsScreen.kt the joystick lights' page, in Settings and the quick settings
  data/RetroidService.kt Retroid's system service: the few settings Deckard may change through it, turning off and Android's screenshot
  ui/HoldPress.kt        a button that acts once it's been held (Turn off)
  data/ControllerStyle.kt Retroid's controller style (Xbox or Standard), for every app
  data/StickLights.kt    the joystick lights (Retroid Pocket 6), through Retroid's system service
  data/Collections.kt    favorites and custom collections, ES-DE import
  data/RaApi.kt          RetroAchievements Web API (game, leaderboards, friends, unlocks)
  data/GameArchive.kt    games in a .zip or .7z: finding and unpacking them
  data/RaMatch.kt        ROM or disc → RetroAchievements game: RA hash, then title
  data/RaWeb.kt          retroachievements.org scripts: a game's page, Want to Play changes
  data/Clubs.kt          the game clubs: Play Retro Games Club's API and retroshelf's clubs page
  data/RetroShelf.kt     retroshelf.org: linking with a code, the play session queue and sending it
  data/RaConnect.kt      player's RetroAchievements connection, offline cache and unlock queue
  data/Syncthing.kt      Syncthing-Fork: start/follow broadcasts, local REST API
  data/SyncAround.kt     Sync around play (start on show, hand back later)
  data/SaveConflicts.kt  finds .sync-conflict saves, keeps the chosen one
  data/PlayerSettings.kt player speed, rewind, controls, shortcuts, shader, scaling and bezel per system, emulators' own settings
  data/Updates.kt        GitHub releases: newest version, APK download and checks
  data/Crashes.kt        Crash reports, from Android's record of why each process ended. A release's line
                         numbers: retrace app/build/outputs/mapping/release/mapping.txt report.txt
                         (the same commit's build makes the same mapping)
  data/Backup.kt         backup files: write, list, restore, other devices' play time
  data/Controllers.kt    which controllers are the handheld's own buttons, and which are gamepads
  data/SteamControllers.kt the 2026 Steam Controller (USB, puck, Bluetooth), as a gamepad's events
  data/SteamReport.kt    its reports and commands, in bytes
  data/PlaySessions.kt   each play: the player's own notes of it (PlayMarks) and the list made from them
  data/PlayStats.kt      the numbers behind the stats' charts, with no Android in it
  data/GameGenres.kt     a game's genre, from ES-DE's lists or RetroAchievements
  data/ProfilePage.kt    the Profile's name, picture and shelves (profile.json)
  data/GameLanguage.kt   the language and region games start with, as each emulator takes them
  data/GameVolume.kt     a game's own volume, and putting the usual one back
  ui/Theme.kt            palette, motion, shapes, type
  ui/Components.kt       focus cards, pill buttons, wavy progress, loading, hint bar
  ui/Art.kt              cover image with a system-colored placeholder
  ui/BrandIcons.kt       the About links' logos (Simple Icons, CC0)
  ui/CoverSearchScreen.kt a game's Find a cover page
  ui/GamepadTestScreen.kt Settings → Emulation → Gamepad test
  ui/BackButtonsScreen.kt Settings → Emulation → Back buttons and combinations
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
  wasabi/                the Achievements page: Wasabi (screens, view model, RA client), hosted by WasabiHost.kt; OfflineGames.kt is its Offline tab, filled in by Deckard
  ui/PlayerScreens.kt    Settings → Emulation, Controls (remapping, menu-button shortcuts), Screen,
                         games with their own settings
  ui/ClubsScreen.kt      Clubs: what people are playing together now
  ui/PlayTimeScreen.kt   Play time: its three pages and the time per game, as a list or a grid
  ui/SessionsScreen.kt   its Sessions page, and one game's own
  ui/StatsScreen.kt      its Stats page: the charts
  ui/ProfileScreen.kt    the Profile and its edit pages
  ui/UpdateScreen.kt     new version page, Settings' update row and About links
  ui/MenuOptionsScreen.kt Settings → Left panel: options, order and hidden items
  ui/PanelOptionsScreen.kt Settings → Right panel: the quick settings' options, order and hidden rows
  ui/PanelCards.kt       how the panels and the game menu look and open, and Settings → Game menu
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
  player/Rumble.kt       each player's rumble, on the controller's motors or the device's
  player/CheatsPanel.kt  the Cheats page in the game's menu
  data/Bios.kt           the BIOS files the bundled cores read, their sizes, and adding them
  player/BuiltInCores.kt bundled cores and where saves, states and BIOS live
  player/RaBridge.kt     native ↔ Kotlin for achievements: server requests, events
  player/AchievementOverlay.kt popups and indicators over the game
app/src/main/cpp/
  player.cpp             libretro frontend: core loading, GLES video, filters and
                         bezels, AAudio sound, fast-forward, rewind
  achievements.cpp       RetroAchievements through rcheevos' rc_client
  discs.cpp              reads packed discs (CHD, PBP, CSO, RVZ, GCZ, CISO) for their hash
  sevenzip.cpp           reads .7z games (LZMA, LZMA2 or stored), with libchdr's lzma
  libchdr/               libchdr (BSD) with its lzma, miniz and zstd, unmodified
  rcheevos/              rcheevos v12.5.0 (MIT), unmodified
native/build-cores.sh    builds the bundled cores from source
```

## Texts and languages

Every text people read is written in English inside `tr("…")`, with the parts that change as `{0}`, `{1}`…: `tr("{0} games", n)`. `app/src/main/assets/lang/es.tsv` has the Spanish, one text a line: the English, a tab, the Spanish (`\n` for a line break). A text missing there shows in English. Another language is a new `.tsv` and a line in `Lang.Language` (`Lang.kt`). Don't put `tr` around keys, file names, or a button's name in a `HintBar`.
