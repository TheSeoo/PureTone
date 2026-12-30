# PureTone

**English** · [한국어](README.ko.md)

**Vibecoded local music player** for Android — focused on lossless local audio playback and synced lyrics.

## Features

- **Hi-Res Audio Engine**
  - Media3 ExoPlayer + FFmpeg software decoder (`FLAC`, `ALAC`, `WAV`, `OPUS`, `MP3`, `M4A`) with gapless playback
  - Per-device automatic output routing (`32-bit Float PCM`, `Android 14+ Bit-Perfect`, `USB DAC Exclusive UAC via libusbdac`, `Direct PCM`, `Offload`)
  - OEM equalizer & Spatializer bypass direct output option, plus one-tap silent audio driver probe & auto-optimization
  - Live audio signal path & codec / bit-depth / sample-rate / bitrate badge
- **Synced Lyrics & Customization**
  - Reads embedded tags (`FLAC` / `OGG` / `OPUS` / `MP3` / `M4A`), sibling `.lrc`, LRCLIB fallback, and optional experimental YouTube timed captions search, with direct FLAC tag embedding
  - Word-by-word highlight, right-aligned duet vocals (`v2:`), merged bilingual translations, true-interlude countdown dots, and SuperLyric status-bar publishing
  - Scale-independent spring lyrics scrolling, temporary blur clear on manual scroll (3s auto-refocus), and pull-down-to-dismiss anywhere at the top of the lyrics
- **Library & UI**
  - Songs, Albums, Artists, and Playlists with Room library caching, pull-to-refresh rescanning, excluded folders, and minimum track duration filter
  - Dynamic AGSL fluid artwork background, Material 3 Expressive wavy seekbar with song section markers, and uncropped 16:9 artwork support
  - Customizable bottom player action buttons (reorder & pick up to 6), crisp haptic feedback, adaptive phone & tablet 2-pane layouts, EN/KO system locale support, and embedded [Gyeol Flex](https://github.com/TheSeoo/gyeol-flex) variable font (SIL OFL 1.1)

## Screenshots

> Drop images with the matching filenames into `docs/screenshots/` to display them here automatically.

| Library | Now Playing | Fullscreen Lyrics | Settings |
| :---: | :---: | :---: | :---: |
| ![Library](docs/screenshots/library.png) | ![Now Playing](docs/screenshots/now_playing.png) | ![Lyrics](docs/screenshots/lyrics.png) | ![Settings](docs/screenshots/settings.png) |

<!-- Uncomment below and add docs/screenshots/tablet.png to showcase the tablet layout.
### Tablet Layout
![Tablet](docs/screenshots/tablet.png)
-->

## Building

- **Requirements**: JDK 21, Android SDK (`compileSdk 37.2`, `minSdk 28`, `targetSdk 36`)

```bash
./gradlew testDebugUnitTest assembleRelease
```

The built APK is output to `app/build/outputs/apk/release/app-release.apk`.

> **Note:** YouTube timed captions lookup is an optional, experimental feature that parses public web captions and may stop working if upstream page structures change.

## License & Open-Source Attribution

PureTone is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for the full text.

This project uses the following open-source libraries, services, and font software:

- **[nextlib (`nextlib-media3ext`)](https://github.com/anilbeesetti/nextlib)** — GPL-3.0 (FFmpeg Media3 decoder extension)
- **[libusbdac](https://github.com/ostrichbat2k/libusbdac)** — GPL-3.0 (Native USB Audio Class DAC driver)
- **[SuperLyricApi](https://github.com/HChenX/SuperLyricApi)** — LGPL-2.1 (Status-bar lyric publishing API)
- **[Gyeol Flex](https://github.com/TheSeoo/gyeol-flex)** — SIL Open Font License 1.1 (see [LICENSES/OFL-1.1.txt](LICENSES/OFL-1.1.txt); derived from Google Sans Flex & Pretendard GOV)
- **AndroidX, Jetpack Compose, Media3, Coil, OkHttp, Kotlin Coroutines & Serialization** — Apache-2.0
- **[LRCLIB](https://lrclib.net/)** — Public lyrics database API (optional fallback)
