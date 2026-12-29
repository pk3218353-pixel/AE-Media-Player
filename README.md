# AE Media Player

An open-source, universal Android media player for **Phone, Tablet, Foldable, and Android TV** built with **Kotlin, Jetpack Compose, Material 3, and AndroidX Media3 (ExoPlayer)**.

Plays local audio, local video, network streams (HTTP/HTTPS/HLS/DASH), and external `ACTION_VIEW` intents (including loopback streams from **AEFiles**), with seamless **Video ↔ Audio Mode** switching, **Picture-in-Picture (PiP)**, uninterrupted **background & lock-screen audio**, **Dynamic Island / notification controls**, and a **4-Deck DJ Mixer (A–D)**.

---

## Key Features

### Single Player (v1.0.0)
- **Audio & Video Playback**: Powered by AndroidX Media3 `1.5.0` (`exoplayer`, `exoplayer-hls`, `exoplayer-dash`, `session`, `ui`).
- **Seamless Video ↔ Audio Switch**: Toggles `C.TRACK_TYPE_VIDEO` without reloading media, buffering glitches, or position jumps.
- **Background & Lock-Screen Play**: Runs inside a foreground `MediaSessionService` (`mediaPlayback`) with `WAKE_MODE_NETWORK`.
- **Rich Notification & Dynamic Island Integration**: Publishes full `MediaSession` metadata, artwork, playback state, transport controls, and a custom Audio/Video toggle button. Works automatically with **AELauncherClean**'s Dynamic Island, lock screen, Bluetooth/headset buttons, and TV remotes. Tapping returns smoothly via `SINGLE_TOP` without pausing playback.
- **Picture-in-Picture (PiP)**: Dynamic video aspect ratio with `-10s`, `Play/Pause`, and `+10s` `RemoteAction`s. Configurable Home button behavior: **Continue in Background Audio** (default) or **Auto Picture-in-Picture**.
- **Touch Gestures & TV D-Pad**:
  - Double-tap left/right to seek `-10s` / `+10s`
  - Vertical swipe left for brightness, right for volume
  - Pinch-to-zoom (`1×–4×`) with pan & double-tap center reset
  - Full D-pad focus rings and media key handling for Android TV
- **Tracks & Subtitles**: Embedded audio/subtitle track picker + external `.srt` / `.vtt` / `.ass` / `.ttml` loader.
- **Playback Extras**:
  - Speed control (`0.25×`–`4.0×`)
  - Aspect modes (`Fit`, `Zoom`, `Stretch`)
  - Sleep Timer (`5m`–`120m`) with live countdown
  - A-B Loop
  - Android `AudioEffect` **Equalizer** with presets & per-band sliders
  - Queue drawer, Favorites, Resume History, and Playlists (Room DB)
- **Media Sources**: Local `MediaStore` scanner (Videos, Audio, Folders), system file picker, Stream URL dialog (HTTP/HTTPS/HLS/DASH), and `ACTION_VIEW` intents.

### 4-Deck DJ Mixer (v2.0.0)
- **Up to 4 Simultaneous Decks (`Deck A` – `Deck D`)**: Mix any combination of audio and video files at the same time with independent controls.
- **Equal-Power Crossfader (`A/C ←——●——→ B/D`)**: Smooth cosine/sine transition curve with zero center volume dip (`MixerMath`).
- **Per-Deck Controls**:
  - Bus assignment (`A` / `THRU` / `B`)
  - Live Video preview + per-deck **Video ↔ Audio Only** toggle (frees hardware video decoders on demand to prevent lag)
  - `-150ms` / `+150ms` beat nudge, Loop, Mute, Volume fader, Speed/Pitch slider (`0.5×`–`2.0×`)
  - Live effective mixed output gain (`out %`)
- **Master Controls**: Master Volume + Mute, **Play All**, **Stop All**, and **Sync A** (matches loaded deck speeds to Deck A).
- **Adaptive Layout**: Stacked console on phones, **2×2 grid** on tablets, foldables, and Android TV.

---

## Architecture & Modules

```text
AEMediaPlayer/
├── app/                   # Universal APK shell (Phone/Tablet/TV), MainActivity (PiP, singleTop, intents),
│                          # adaptive BottomBar / NavigationRail UI, LibraryViewModel, Playlists
├── core-ui/               # AE frosted-glass dark Material 3 theme, glass cards, D-pad focus helpers
├── core-media-library/    # MediaStore scanner, Room DB (history, favorites, playlists), DataStore prefs
├── core-engine/           # MediaSessionService (AePlaybackService), DeckEngine (4 decks),
│                          # EqualizerController, equal-power MixerMath + unit tests
└── feature-player/        # Unified Video/Audio player, touch gestures, modal sheets (speed/EQ/subs/A-B/sleep),
                           # docked mini-player bar, and 4-Deck DJ Mixer screen
```

---

## Open-Source Tech Stack

All dependencies use permissive open-source licenses (Apache 2.0 / MIT / BSD):

| Layer | Library | Version |
|---|---|---|
| Language | Kotlin | `2.0.21` |
| Build | Android Gradle Plugin / Gradle Wrapper | `8.7.3` / `9.5.0` |
| UI | Jetpack Compose BOM + Material 3 + `WindowSizeClass` | `2024.10.01` |
| Android TV | `androidx.tv:tv-material` | `1.0.0` |
| Media Engine | AndroidX Media3 (`exoplayer`, `hls`, `dash`, `session`, `ui`, `datasource`) | `1.5.0` |
| DI | Hilt / Dagger | `2.51.1` |
| Persistence | Room / DataStore Preferences | `2.6.1` / `1.1.1` |
| Async | Kotlin Coroutines | `1.9.0` |
| Images / Video Thumbs | Coil (`coil-compose`, `coil-video`) | `2.7.0` |
| Unit Testing | JUnit 4 | `4.13.2` |

- `minSdk`: `26` (Android 8.0+)
- `targetSdk` / `compileSdk`: `35` (Android 15)
- Single universal APK (`com.ae.mediaplayer`) declaring both `LAUNCHER` and `LEANBACK_LAUNCHER` with `touchscreen` and `leanback` marked optional.

---

## Ecosystem Integration

- **AELauncherClean (Dynamic Island)**: Works out of the box via standard Android `MediaSession` publishing (`title`, `artist`, `artworkUri`, `duration`, playback state, transport controls, and package launch intent).
- **AEFiles**: Accepts `ACTION_VIEW` intents for `audio/*`, `video/*`, HLS (`m3u8`), and DASH (`mpd`) across `content://`, `file://`, `http://`, and `https://` — including AEFiles' `127.0.0.1` loopback stream proxy.

---

## Release Signing Setup

Signing keys and credentials are **never committed** to Git.

1. Copy `keystore.properties.example` to `keystore.properties` (gitignored):
   ```properties
   storeFile=C:/path/to/your/ae-media-player-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=aemediaplayer
   keyPassword=YOUR_KEY_PASSWORD
   ```
2. Or provide environment variables instead:
   - `AEMEDIA_KEYSTORE_PATH`
   - `AEMEDIA_KEYSTORE_PASSWORD`
   - `AEMEDIA_KEY_ALIAS`
   - `AEMEDIA_KEY_PASSWORD`

If neither is present, Gradle builds an unsigned release APK without failing.

---

## Building & Testing

Prerequisites: Android SDK (API 35) and JDK 17+ (or Android Studio's bundled JBR).

```powershell
# Run unit tests
.\gradlew.bat testDebugUnitTest

# Build debug APK
.\gradlew.bat assembleDebug

# Build signed universal release APK
.\gradlew.bat assembleRelease
```

Release APK output:
`app\build\outputs\apk\release\app-release.apk`

Install on a connected device or Android TV:
```powershell
adb install -r -g app\build\outputs\apk\release\app-release.apk
adb shell am start -n com.ae.mediaplayer/.MainActivity
```

---

## Roadmap Ideas

- Add/remove/reorder tracks inside Playlists UI
- Audio waveform preview & beat-grid BPM detection for the 4-deck DJ mixer
- Built-in SMB / FTP / WebDAV network browser (optional module)
- Optional open-source FFmpeg software decoder extension for AC3/DTS/extra codecs
