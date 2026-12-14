# Zeo: Single Source of Truth

This file is the reference for what Zeo is, how it works, and the rules the code follows.
If the code and this file disagree, one of them is a bug: fix whichever is wrong in the same change.

Current version: **0.5.0** (versionCode 5) · License: **GPL-3.0** · Package: `dev.amarox.zeo`

---

## 1. What Zeo is

Zeo is a free, open source music player for Android by AmaroX. It plays the music files already on the phone.

**Principles**
- **Phone first.** The library is whatever Android's MediaStore has indexed. There is no account, server, sync or cloud.
- **Private by default.** Nothing leaves the phone unless the user opens lyrics or song info (see §9). No analytics, ads or tracking.
- **FOSS only.** Every dependency must be open source, so Zeo can be published on F-Droid. No Google Play Services or Firebase.
- **Premium but light.** Small APK, no heavy libraries, smooth scrolling on big libraries.
- **Bilingual.** Every string exists in English (`values/`) and Spanish (`values-es/`).

**Supported:** Android 8.0+ (minSdk 26), target and compile SDK 37.
**Formats:** MP3, M4A/MP4 audio, FLAC, and anything else Media3 ExoPlayer can decode.

---

## 2. Version history

| Version | What changed |
|---|---|
| 0.1 | First MVP: library, playback, neumorphic UI, light/dark, EN/ES |
| 0.2 | AmaroX Inox brand, animated splash ("Zeo" + "by AmaroX"), the AmaroX Music viewer's features (tabs, playlists, favorites, queue, shuffle/repeat, session resume), lyrics (file tags + LRCLIB) |
| 0.3 | Five designs, smoother scrolling, most/least played and top rated orders, list/grid view, tap the logo for "Zeo by AmaroX", Features section, full titles in Now Playing, reorder Then, 0–10 ratings, song info (Wikipedia + MusicBrainz), media-button receiver for watches |
| 0.4 | Delete songs from the device, Rating section, title cleaning, drag-to-reorder queue, A–Z fast scroller, notification permission request |
| 0.5 | Decimal ratings (0.1 steps), Instagram Story sharing, Feedback section (email) in Settings |

---

## 3. Features (behavior spec)

### 3.1 Library (`ui/LibraryScreen.kt`, `Library.kt`)
- **Tabs:** Songs, Artists, Albums, Favorites, Playlists. The selected tab is saved.
- **Search:** matches title, artist and album (and artist, album or playlist names on those tabs), ignoring case. Accents must match.
- **Song orders** (Songs tab only, saved): Title A–Z, Title Z–A, Artist, Shortest, Longest, Most played, Least played, Top rated, Random.
  Text sorting uses a `Collator` (ignores case and accents).
- **List or grid** (saved in prefs `ui`/`grid`). The grid uses adaptive 150dp cells.
- **Fast scroller:** shown in A–Z, Z–A and Artist order when the list has 12+ songs. Dragging the bar on the right jumps through the list, and a bubble shows the index letter.
  The letter is the first letter or digit with accents removed ("Árbol" → A); anything that isn't a letter → `#`.
- **Row menu (⋮):** Play next, Add to queue, Add to/Remove from favorites, Add to playlist, + New playlist, Remove from this playlist (inside a playlist), and **Delete from device** (in red).
- **Row subtitle:** artist · length · rating (`8.5/10`) when rated.
- **Artists / Albums:** grouped from the loaded songs; opening one shows its songs (an album shows its cover in the header).
- **Playlists:** create, open, rename, delete (with a confirm). **Favorites** is a special playlist; new favorites go first.
- **Logo:** tapping the Zeo mark slides in "by AmaroX" for 2.5 s.

### 3.2 Title cleaning (`cleanTitle` in `Library.kt`)
Runs on every song when the library loads.
1. Trailing noise in `()` or `[]` is removed repeatedly: official, oficial, music, lyric(s), letra, audio, video, vídeo, visualizer, hd, hq, 4k, clip.
   `Song (Official Music Video)` → `Song`.
2. If the title is `Left - Right` (hyphen, en dash or em dash with spaces around it), Zeo keeps `Right` as the title and `Left` as the artist.
   This only happens when the file has no artist tag, or its artist equals `Left`.
   `The Strokes - Dine N'Dash (Audio)` → title `Dine N'Dash`, artist `The Strokes`.

Tested in `CleanTitleTest`.

### 3.3 Playback & queue (`Queue.kt`, `PlaybackService.kt`)
- **Play from a list:** the tapped song starts, and the list it was in becomes the *context* (what plays after).
- **Up next:** "Play next" inserts right after the current song; "Add to queue" inserts after the last queued song. Queued songs carry the media extra `zeo.queued`.
- **Then:** the next 20 songs of the context after Up next. Tap one to jump to it.
- **Reorder:** drag a row by its ≡ handle, or long-press the row and drag. The rows in between slide aside, and the move happens on release (`moveMediaItem`).
  TalkBack gets "Move up" / "Move down" custom actions instead. Up next rows also have a remove (✕) button.
- **Shuffle** is Zeo's own (Media3's shuffle mode stays off). Turning it on or off replaces everything after Up next with a shuffled or original context, without interrupting the current song.
- **Repeat** cycles off → all → one.
- **Previous** restarts the song if it's past 3 s, otherwise goes back (Media3 `seekToPrevious`).
- **Session resume:** the queue, context, shuffle, repeat, index and position are saved (see §8). On launch they are restored paused.
  System media controls and media buttons can resume after the app was closed (`onPlaybackResumption`).

### 3.4 Now Playing (`ui/PlayerUi.kt`)
- **Top bar:** close (chevron) and share (Instagram Story, §3.8).
- **Main area:** cover, or **lyrics**, or **song info**, toggled by the buttons next to the title. The full title wraps; it is never cut.
- **Controls:** heart, seek bar with times, shuffle, previous, play/pause, next, repeat (a "1" badge for repeat one).
- **Rating section,** then Up next and Then.

### 3.5 Ratings & play counts (`Stats.kt`)
- **Range:** a rating is 0.1–10 with one decimal. **0 means not rated** and clears it ("Not rated" / "No calificada").
- **Rated view:** a big number with `/10` (`9/10`, `8.5/10`; Spanish uses a comma: `8,5`), ten rising bars (the bar the rating ends in is partly filled), and **Change**.
- **Editor:** a slider in 0.1 steps, **−0.1 / +0.1** buttons, and **Done** in the header row. Done sits in a fixed-height header so the buttons never move.
- **Play counts:** a listen counts once the song has actually played for half its length, capped at 30 s (`Stats.threshold`). Skips don't count. The service checks this every 5 s.
- **Storage:** ratings saved before 0.5 were whole numbers (Int); they load as Float, so old ratings keep working.

Tested in `StatsTest`.

### 3.6 Lyrics (`Lyrics.kt`)
- **When:** fetched only when the user opens the lyrics pane.
- **Order of sources:**
  1. Lyrics stored in the file: FLAC `LYRICS`/`UNSYNCEDLYRICS`, MP3 `USLT` or `TXXX` described LYRICS/UNSYNCEDLYRICS/USLT, M4A `©lyr`. Read from the tracks' metadata in the service.
  2. LRCLIB: `GET /api/get` with title, artist, album and duration. Otherwise `GET /api/search`, picking the hit with the closest duration within 5 s.
- **Display:** synced lyrics (`[mm:ss.xx]`) highlight and center the current line, and tapping a line seeks there. Plain lyrics just scroll. Otherwise it shows "Instrumental" or "No lyrics found".
- **Cache:** `filesDir/lyrics/<id hash>.json`. "Not found" is cached; network errors are not.
- **Not supported:** separate `.lrc` files. Android 13+ only gives music apps access to audio files.

Tested in `LyricsTest`.

### 3.7 Song info (`SongInfo.kt`)
- **When:** fetched only when the user opens the info pane.
- **Wikipedia** (the language follows the app: es or en): page search, then the summary for the song and for the artist. Disambiguation pages are skipped.
- **MusicBrainz:** recording search, scoped to the album when it's known.
  - Keeps hits with score ≥ 60 and no disambiguation (to skip live versions), takes the **earliest** release date, and merges tag votes into genres.
  - A 503 is retried up to 3 times, 1.5 s apart.
- **Failures:** each source fails on its own. Partial results are shown but not cached.
- **Cache:** `filesDir/info/v2-<id hash>-<lang>.json`.

### 3.8 Instagram Story (`ui/Story.kt`)
- **The image:** a 1080×1920 PNG drawn with `android.graphics` in the current design's colors and fonts.
  - **Backdrop:** the cover blurred (scaled down to 8 px and back up) under a wash of the background color; without a cover, an accent glow.
  - **Content:** a "NOW PLAYING" label, a rating pill if rated, the 840 px cover with a shadow and the design's corner radius, the title (up to 2 lines), artist · album, and the progress bar with times.
  - **Footer:** the **Zeo mark · BY · AmaroX wordmark**. The wordmark uses its own theme variant and is never recolored.
  - **Safe area:** content stays between y≈250 and y≈1790, clear of Instagram's top and bottom controls.
- **Sharing:**
  - Saved to `cacheDir/story/zeo-story.png` and shared through `FileProvider` (`${applicationId}.files`).
  - If Instagram is installed, the share sheet is limited to Instagram's targets (the user picks **Stories**). Otherwise it shows the normal share sheet.
  - The direct "add to story" intent isn't used, because it needs a registered Facebook App ID.

### 3.9 Delete songs (`MainActivity.kt`)
- **Android 11+:** `MediaStore.createDeleteRequest`. The system shows its own confirmation and deletes the file.
- **Android 10:** Zeo shows its own confirm, then deletes. A `RecoverableSecurityException` asks the system for access, then Zeo deletes again.
- **Android 8–9:** Zeo shows its own confirm, then asks for `WRITE_EXTERNAL_STORAGE` (declared with maxSdk 28).
- **On success:** the song leaves the list, the player queue, every playlist and Favorites, and its rating is cleared. A toast says "Deleted from the device".

### 3.10 Settings (`ui/SettingsScreen.kt`)
- **Sections,** in order:
  - **Appearance:** System / Light / Dark.
  - **Design:** five designs, each row with an "Aa" preview and color swatches.
  - **Language:** System / English / Español, through AppCompat per-app locales.
  - **Features:** 12 titled paragraphs (`feature_titles` / `feature_bodies` arrays).
  - **Feedback** and **About** (described below).
- **Feedback:** "Suggest a feature" and "Report a bug" open the email app (`ACTION_SENDTO mailto:`) to **alan@amarox.dev**.
  - The email has the subject filled in, a short template, and below it Zeo's version, Android version and phone model.
  - With no email app, Zeo copies the address and shows a toast.
- **About:** the Zeo mark, version, license text, and "by AmaroX".

### 3.11 Splash (`ui/Splash.kt`)
- **On cold start:** the Zeo mark draws itself in about 1.6 s (steel diagonal, then the bars, then "eo"), then "by AmaroX" fades in.
- **Reduced motion:** with animations off, it shows a still frame instead.
- **Shared drawing:** the same paths draw the header logo (`ZeoWordmark`) and the story footer (`drawZeoWordmark`).

### 3.12 Outside the app
- **Media session:** Media3 provides the notification, lock screen, Bluetooth/headset and car controls, and the system media controls.
- **Media-button receiver:** `MediaButtonReceiver` lets a media button restart playback after the service was stopped.
- **Notifications permission:** asked for on Android 13+ right after music access, because watch companion apps find the player through the media notification.

---

## 4. Architecture

```
┌──────────────────────────── one process ────────────────────────────┐
│                                                                      │
│  MainActivity (Compose UI)                PlaybackService            │
│  ├─ LibraryScreen ──┐                     ├─ ExoPlayer               │
│  ├─ NowPlaying/Mini ├─ MediaController ──▶├─ MediaSession ──▶ system │
│  └─ Settings        │   (Player API)      │   (notification, lock    │
│                     │                     │    screen, buttons, watch)│
│  Playback (Queue.kt) object: context, shuffle, queue math, save/restore
│  Stats object: plays + ratings (Compose state, SharedPreferences)    │
│  Playlists: playlists.json                                           │
└──────────────────────────────────────────────────────────────────────┘
        │ MediaStore (songs, covers)        │ HTTPS only on demand
        ▼                                   ▼
   the phone's music files          LRCLIB · Wikipedia · MusicBrainz
```

- **Who drives what:** the UI never owns the player. It connects a `MediaController` to the service and drives everything through the `Player` API. That is why the notification, watch and app always agree.
- **The service:** owns the `ExoPlayer` and the `MediaSession`, saves the session, counts plays every 5 s, and reads embedded lyrics from track metadata.
- **Media URIs:** items from a controller lose their URI on the way, so `onAddMediaItems` restores it from `requestMetadata.mediaUri`.
- **Shared objects:** `Playback`, `Stats` and `Playlists` live in the same process. `Stats` maps are Compose state, so ratings and counts update the UI live.
- **Threads:** MediaStore, the network and the story render run off the main thread (`Dispatchers.IO` / `Default`, or the service's single-thread executor).
- **Song IDs:** every song's id (`mediaId`) is its MediaStore content URI string. Playlists, stats, caches and the session all key on it.

---

## 5. Code map

| File | Responsibility |
|---|---|
| `MainActivity.kt` | Permissions (audio, notifications), splash → app navigation, controller connection, song list state, delete flow |
| `PlaybackService.kt` | ExoPlayer + MediaSession, session restore, play counting, embedded lyrics |
| `Queue.kt` | `Playback` object: play from list, play next / add to queue, shuffle, jump, repeat, save/restore; `shuffled()` |
| `Library.kt` | `loadSongs` from MediaStore, `cleanTitle`, `formatTime` |
| `Covers.kt` | Coil fetcher for each song's own embedded cover at the displayed size; remembers songs without art |
| `Playlists.kt` | Favorites and playlists in `playlists.json` (AtomicFile), `forget` for deleted songs |
| `Stats.kt` | Play counts, ratings, `threshold`, `round`, `format` |
| `Lyrics.kt` | LRC parsing, `lineAt`, embedded lyrics (incl. USLT parser), LRCLIB lookup + cache, shared HTTP `get` |
| `SongInfo.kt` | Wikipedia + MusicBrainz lookup + cache |
| `ui/Theme.kt` | `Design` enum and `Inox` colors, fonts, `Type`, `BrandShape`, `panel()`, shared components (`IconBtn`, `PlayBtn`, `Act`, `Label`, `Cover`, `Danger`) |
| `ui/LibraryScreen.kt` | Header, search, tabs, lists/grid, fast scroller, row menu, playlist pages, dialogs |
| `ui/PlayerUi.kt` | Mini player, Now Playing, Rating section, drag-to-reorder lists, lyrics and info views |
| `ui/SettingsScreen.kt` | Settings sections, feedback email, permission screen |
| `ui/Splash.kt` | Zeo mark paths, animated splash, `drawZeoWordmark` for bitmaps |
| `ui/Story.kt` | Instagram Story render + share |

**Resources**
- **Strings:** `values/strings.xml` (EN) and `values-es/strings.xml` (ES).
- **Icons:** vectors in `drawable/`, as Material paths.
- **AmaroX wordmark:** `amx_wordmark.xml` for the light theme and `drawable-night/` for the dark one.
- **Launcher icon:** `ic_launcher_foreground` plus `ic_launcher_mono` (white Gap-Z mark).
- **Fonts:** `font/` holds Inter, JetBrains Mono and Quicksand (variable TTFs).
- **File sharing:** `xml/file_paths.xml` exposes only `cache/story/`.

---

## 6. Design system

Each design fills the same color slots (`Inox`): `bg, surface, raised, line, text, muted, steel, accent, onAccent`, in a light and a dark set.

| Design | Fonts (head / body / label) | Radius | Notes |
|---|---|---|---|
| AmaroX Inox (default) | Inter / Inter / JetBrains Mono | 4dp | The AmaroX brand: powder black / bone, steel, crema accent |
| Neumorphism | Inter / Inter / JetBrains Mono | 16dp | Soft double shadows via `panel()` (Android 9+; flat on 8.x) |
| Girlie | Quicksand ×3 | 20dp | Pinks |
| Code | JetBrains Mono ×3 | 0dp | Terminal greens |
| Retro vinyl | Serif / Inter / JetBrains Mono | 6dp | Warm browns and orange |

**Rules**
- **One state source:** the global `design` (`mutableStateOf`) is the only source. `Type`, `BrandShape` and `panel()` read it, and colors come from `LocalInox`.
- **Accent:** used for the play button and the current state only. Toggles use the "on" dot.
- **Danger red:** destructive actions use `Danger` (`#E58A7A` dark / `#B3261E` light).
- **Logos:** never recolor the AmaroX wordmark. Use its light or dark variant.
- **Accessibility:**
  - Touch targets are 48dp or more, and every icon button has a label.
  - Text contrast is 4.5:1 or better.
  - Animations respect "remove animations".
  - Drag gestures always have a TalkBack alternative.
- **Performance:** list items are memoized (`remember` + `derivedStateOf`), and covers decode at the displayed size.

---

## 7. Permissions

| Permission | Why |
|---|---|
| `READ_MEDIA_AUDIO` (13+) / `READ_EXTERNAL_STORAGE` (≤12) | Read the music library |
| `POST_NOTIFICATIONS` (13+) | Playback notification; watch apps find the player through it |
| `INTERNET` | Lyrics and song info, only when opened |
| `WRITE_EXTERNAL_STORAGE` (≤9 only) | Delete a song on Android 8–9 |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Background playback |
| `<queries>` for `com.instagram.android` | Detect Instagram to target the story share |

---

## 8. Data stored on the phone

| Where | Keys / contents |
|---|---|
| prefs `zeo` | `theme` (night mode), `design` (Design name) |
| prefs `ui` | `tab`, `order`, `grid` |
| prefs `playback` | `items` (mediaId per line, `\tq` if queued), `context`, `shuffle`, `repeat`, `index`, `position` |
| prefs `stats` | `p:<mediaId>` play count (Int), `r:<mediaId>` rating (Float; Int before 0.5) |
| `filesDir/playlists.json` | `[{id, name, favorites, tracks:[mediaId…]}]` |
| `filesDir/lyrics/` | LRCLIB results per song (incl. "not found") |
| `filesDir/info/` | Song info per song and language (`v2-…`) |
| `cacheDir/story/` | The last story image |

Language is stored by AppCompat (`autoStoreLocales`).
Songs that are gone from MediaStore are skipped when the session restores.

---

## 9. Network

| Service | Endpoint | Sent | When |
|---|---|---|---|
| LRCLIB | `lrclib.net/api/get`, `/api/search` | title, artist, album, duration | Lyrics opened, none stored in the file, not cached |
| Wikipedia | `{es,en}.wikipedia.org/w/rest.php/v1/search/page`, `/api/rest_v1/page/summary/…` | song title, artist | Info opened, not cached |
| MusicBrainz | `musicbrainz.org/ws/2/recording` | title, artist, album | Info opened, not cached |

- **User-Agent:** `Zeo/0.3 (open source music player)`. It is generic on purpose: never put personal contact details in it.
- **Client:** plain `HttpURLConnection`, with no HTTP library.

---

## 10. Build, test, release

**Requirements**
- JDK 17+ and the Android SDK (compileSdk 37).
- AGP 9.5 with built-in Kotlin and the Compose compiler plugin 2.5.

**Dependencies** (all Apache-2.0)
- Compose BOM 2026.12.00, Material3, activity-compose 1.13, appcompat 1.8.
- Media3 1.11.1 (exoplayer, session), Coil 3.7.
- JUnit 4.13.2 (tests only).

```sh
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease         # minified + shrunk, app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest       # JVM unit tests
./gradlew lintDebug               # must stay at 0 errors
```

**Tests** (`app/src/test`): `FormatTimeTest`, `QueueTest` (shuffle and queue math), `LyricsTest` (LRC, `lineAt`, USLT), `StatsTest` (listen threshold, decimal ratings), `CleanTitleTest`.

**CI** (`.github/workflows/build.yml`): on every push and pull request, runs assembleDebug, unit tests and lint on JDK 21, and uploads the debug APK as an artifact.

**Release**
- **Before publishing:** bump `versionCode` and `versionName` in `app/build.gradle.kts`.
- **Signing:** the release build is currently signed with the local **debug key** (marked `shortcut:`). Set up a real keystore, kept out of git, before publishing to F-Droid or anywhere public.

---

## 11. Conventions

- **Smallest complete change.** Use what the codebase, the platform or an existing dependency already has before writing new code. Never add a dependency for a few lines.
- **`shortcut:` comments** mark known limits: `// shortcut: <the limit>, <when to upgrade>`. They are the tech-debt ledger (§12).
- **Tests:** new non-trivial logic (parsers, queue math, rating rules) comes with a small JVM test.
- **Strings:**
  - Every user-facing string goes in **both** `values/` and `values-es/`.
  - Escape `'` and `"` in XML strings.
  - Format numbers with the app locale (`LocalConfiguration.current.locales[0]`).
- **Dependencies:** FOSS only, no proprietary SDKs.
- **Privacy:** nothing goes online unless the user opens it. Never send personal data to outside services.
- **Accessibility and design:** follow §6. Check new screens in at least one light and one dark design.
- **Comments:** explain *why*, not what, in one line.

---

## 12. Known limits and open issues

**Shortcuts in the code**

| Where | Limit | Upgrade when |
|---|---|---|
| `Library.kt` | Reads the whole library at once | 10k+ song libraries feel slow → paging |
| `MainActivity.kt` | Library loads once per launch | Users expect live refresh → MediaStore `ContentObserver` |
| `Playlists.kt` | A song removed from MediaStore and copied back drops out of its playlists | Users hit it → match by title/artist |
| `SongInfo.kt` | Trusts the top Wikipedia hit | Wrong pages reported → "this isn't it" button |
| `ui/Theme.kt` | Neumorphic shadows need Android 9+ (flat on 8.x) | — |
| `ui/Story.kt` | No direct Instagram "add to story" intent | Zeo gets a Facebook App ID |
| `app/build.gradle.kts` | Release signed with the debug key | Before any public release |

**Open issues**
- **Redmi Watch 5 Lite (Mi Fitness):** next/previous from the watch doesn't work on the owner's phone.
  - Every control path works on the emulator: media keys, system media controls (MediaController transport controls) and the notification actions.
  - Likely causes on the phone: Mi Fitness notification access, HyperOS battery restrictions or autostart.
  - Waiting for device details: does the watch show the title, does play/pause work, does another player work?
- **Next at the end of a list:** with repeat off, the last song has no "next" (Media3 behavior), so watches and the notification hide or disable it.
- **Story covers on Android 8–9:** these versions use the album's art instead of each song's own cover.

---

## 13. Contact

Feature ideas and bug reports: **alan@amarox.dev**, the in-app Feedback section, or GitHub issues at
https://github.com/AlanAmaro13/zeo.
