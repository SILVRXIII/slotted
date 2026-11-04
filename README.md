# Slotted

An Android retro-game frontend that mixes a stylish, console-style home menu (in the spirit of iiSU) with a
library where every game and console is a slowly spinning 3D cube wrapped in its scraped art.

## What's in this version (0.1)

**Home menu**
- Bright, playful look: floating bubbles, stars, rings and plus shapes, rolling waves, a bouncing candy-coloured
  wordmark, and bouncy console tiles.
- Horizontal carousel of console "folders" with fanned box art, per-console colour,
  clock / date / battery, and Recently Played + Favorites tiles.
- Full controller support (d-pad, A/B/X/Y, L/R, Start/Select), touch, and optional A/B swap.
- Synthesised UI sounds (move, select, back, open, cartridge insert).

**Spinning art cubes**
- Every game and console is a slowly rotating 3D cube. Games show their icon (or box art) on the front and
  screenshot, box art and hero on the other sides; console cubes show the console name and covers of its games.
- Opening a console shows the focused game's hero art full-screen with a slow drift, its logo, an info strip,
  and a carousel of cubes along the bottom. The focused cube grows, bobs and spins faster.

**Scraping** (metadata + art)
- **ScreenScraper** (matched by CRC + file name; metadata, box, screenshot, wheel logo, fanart)
- **TheGamesDB** (metadata, box, fanart, clear logo, screenshot)
- **SteamGridDB** (grids, heroes, logos, icons)
- **libretro-thumbnails** (free, no key: box art + screenshot by No-Intro/Redump name)
- Batch scrape with progress, per-game rescrape with a custom name, and a manual art picker
  (box, icon, background, logo).

**Launching**
- Hands ROMs to external emulators via intents: RetroArch (with per-console core), Dolphin, PPSSPP, DuckStation,
  AetherSX2/NetherSX2, melonDS, Flycast, Azahar, Mupen64Plus FZ, or the system "Open with…" chooser.
- Per-console default emulator + per-game override; shows which emulators are installed.

## Building

1. Open the folder in **Android Studio** (Ladybug or newer), let Gradle sync, press Run.
   Or from a terminal: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.
2. **No Android Studio?** Push this folder to a GitHub repo. The included workflow
   (`.github/workflows/build.yml`) builds the APK on every push; download it from the run's *Artifacts*.

Requirements: Android 8.0+ (API 26), OpenGL ES 3.0. Target SDK 35.

> This project was written without access to an Android SDK, so it has not been compiled yet.
> Expect to fix a handful of small compile errors on the first build (Android Studio will point straight at them).

## Setting up your library

1. Open **Settings → Library**, grant **All files access** (needed so emulators like RetroArch get real file paths).
2. Add your ROM folder. Inside it, one sub-folder per console using common names:

   ```
   ROMs/
     snes/   Chrono Trigger (USA).sfc
     gba/    Metroid Fusion (USA).gba
     psx/    Final Fantasy VII (USA)/Final Fantasy VII (USA).m3u
     n64/  nes/  gb/  gbc/  genesis/  psp/  ps2/  gc/  wii/  nds/  3ds/  dreamcast/ …
   ```
   (Aliases such as `megadrive`, `ps1`, `gamecube`, `pcengine`, `mame` also work; see `data/Platforms.kt`.)
   Multi-disc `.m3u` / `.cue` sets show up once.
3. Tap **Scan library**. New games are scraped automatically from libretro-thumbnails; add keys for more:
   - ScreenScraper: needs your account **and developer credentials** (devid/devpassword, requested free on their forum).
   - TheGamesDB: request an API key at thegamesdb.net.
   - SteamGridDB: Preferences → API on steamgriddb.com.
4. **Settings → Emulators** to choose an app (and RetroArch core) per console.

## Code map

| Path | What it does |
|---|---|
| `data/Platforms.kt` | Console list: folder aliases, extensions, model, scraper IDs, default RetroArch core |
| `data/LibraryScanner.kt` | Walks ROM folders, de-duplicates disc sets, CRC32 |
| `data/db/Database.kt` | Room: games + per-console config |
| `scrape/` | ScreenScraper, TheGamesDB, SteamGridDB, libretro sources + `ScrapeManager` |
| `launch/Emulators.kt` | Emulator intent profiles and the launcher — edit here if an emulator changes its intent API |
| `ui/common/Cube.kt` | The spinning 3D art cube (perspective-mapped faces on a Canvas) |
| `ui/home`, `ui/shelf`, `ui/detail`, `ui/settings`, `ui/search` | Compose screens |
| `ui/common/Input.kt` | Gamepad mapping, UI sounds |

## Known gaps / next steps

- RetroAchievements (profile, per-game progress), Android apps tab, widgets, and theme packs are not built yet.
- Some emulator intents (Azahar, Mupen64Plus FZ, melonDS) vary between versions; verify them on your device.
- Not yet a home-screen launcher replacement (no `HOME` intent filter on purpose).

## Credits

Fonts: Cal Sans and Outfit, SIL Open Font License (see `licenses/`).
Data: ScreenScraper, TheGamesDB, SteamGridDB, libretro-thumbnails. Not affiliated with iiSU.
