<div align="center">

# 🎧 Zeo

**A tiny, pretty, free music player for Android.**<br>
Your songs, your phone, no account, no ads, no tracking. Just music. ✨

[![Build](https://github.com/AlanAmaro13/zeo/actions/workflows/build.yml/badge.svg)](https://github.com/AlanAmaro13/zeo/actions/workflows/build.yml)
![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)
![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white)
![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Compose-7f52ff?logo=kotlin&logoColor=white)
![English · Español](https://img.shields.io/badge/lang-EN%20%C2%B7%20ES-ff69b4)

<img src="docs/screenshots/library-code.png" width="200" alt="Zeo's song list in the Code design, dark">&nbsp;
<img src="docs/screenshots/now-playing.png" width="200" alt="Now Playing with cover, controls and rating">&nbsp;
<img src="docs/screenshots/library-girlie.png" width="200" alt="Zeo's song list in the Girlie design, light">

</div>

---

## 💖 What Zeo does

| | |
|---|---|
| 🎵 **Plays your music** | MP3, M4A/MP4, FLAC and anything else Android can decode, straight from your phone |
| 📚 **Library** | Songs, Artists, Albums, Favorites and Playlists, with search, as a list or a grid of covers |
| 🔤 **Fast scroll** | In A–Z order, drag the bar on the right and a bubble shows the letter you're at |
| 🧹 **Tidy titles** | `The Strokes - Dine N'Dash (Audio)` becomes **Dine N'Dash** by The Strokes |
| 🎚️ **Your queue** | Play next, Add to queue, and drag songs with your finger to reorder what's coming |
| 🔀 **Shuffle & repeat** | Shuffle without cutting the song that's playing; repeat all or one |
| 🎤 **Lyrics** | Synced lyrics that follow the song (tap a line to jump there), from the file or [LRCLIB](https://lrclib.net) |
| ℹ️ **Song info** | Release date, genres and the story behind the song, from Wikipedia and MusicBrainz |
| ⭐ **Ratings** | Rate songs from 0.1 to 10 (yes, 8.7 is allowed) and sort by your favorites |
| 📊 **Play counts** | Most and least played orders, counted on your phone |
| 📸 **Instagram Stories** | Share the song you're listening to as a story, signed *Zeo by AmaroX* |
| 🗑️ **Delete songs** | Remove a song from your phone (Android asks you first) |
| 💾 **Remembers** | Close it, reopen it: same song, same second, same queue |
| ⌚ **Controls everywhere** | Notification, lock screen, headphones, Bluetooth, car and watch buttons |
| 🎨 **Five looks** | AmaroX Inox, Neumorphism, Girlie, Code and Retro vinyl, each in light and dark |
| 🌎 **Two languages** | English and Español |

<div align="center">
<img src="docs/screenshots/designs.png" width="220" alt="The design picker with the five designs">&nbsp;&nbsp;
<img src="docs/screenshots/story.png" width="220" alt="An Instagram Story made by Zeo">
</div>

## 🔒 Privacy, pinky promise

Your library never leaves your phone. Zeo only goes online when **you** open something:

- **Lyrics** for a song that has none in its file: its title, artist, album and length go to [LRCLIB](https://lrclib.net).
- **Song info**: the song's title and artist go to [Wikipedia](https://www.wikipedia.org) and [MusicBrainz](https://musicbrainz.org).

Answers are kept on the phone, so each song is looked up at most once.
Play counts, ratings and playlists stay on your phone. No ads, no tracking, no account. 🫶

## 📦 Get it

Grab a debug APK from the [Actions tab](https://github.com/AlanAmaro13/zeo/actions) (every build uploads one), or build it yourself:

```sh
git clone https://github.com/AlanAmaro13/zeo.git
cd zeo
./gradlew assembleRelease      # → app/build/outputs/apk/release/app-release.apk
```

You need JDK 17+ and the Android SDK (Android Studio brings both).

```sh
./gradlew assembleDebug        # debug APK
./gradlew testDebugUnitTest    # unit tests
./gradlew lintDebug            # lint
```

## 🎤 Lyrics inside your files

Zeo reads lyrics stored in the song first: FLAC `LYRICS` / `UNSYNCEDLYRICS`, MP3 `USLT` (or `TXXX:LYRICS`) and M4A `©lyr`.
Lyrics with `[mm:ss.xx]` timestamps scroll along with the song.
Separate `.lrc` files can't be read, because Android 13+ only lets music apps open audio files.

## 🤝 Contributing

Ideas, bugs and pull requests are all welcome!

- 💡 **Suggest a feature** or 🐞 **report a bug**: from the app (Settings → Feedback), an [issue](https://github.com/AlanAmaro13/zeo/issues), or email **alan@amarox.dev**.
- 🌍 **Translate Zeo**: copy `app/src/main/res/values-es/strings.xml` into `values-<your language>/` and translate it.
- 🛠️ **Code**: read [SSOT.md](SSOT.md) first. It explains how everything fits together and the rules the code follows.

## 📜 License

Zeo is free software under the [GPL-3.0](LICENSE): use it, study it, share it, improve it. 💚
Fonts: Inter, JetBrains Mono and Quicksand, under the SIL Open Font License 1.1.
The Zeo and AmaroX names and logos belong to AmaroX.

<div align="center">
<sub>Made with 🎶 by <b>AmaroX</b></sub>
</div>
