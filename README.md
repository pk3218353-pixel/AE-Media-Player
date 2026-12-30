# AE Media Player

An open-source, universal Android **media player & creative audio studio** for **Phone, Tablet, Foldable, and Android TV** built with **Kotlin, Jetpack Compose, Material 3, and AndroidX Media3 (ExoPlayer)**.

Play local audio, local video, and network streams (`HTTP`/`HTTPS`/`HLS`/`DASH`) with seamless **Video ↔ Audio switching**, **PiP**, uninterrupted **background & lock-screen audio**, and **Dynamic Island / notification controls** — plus a built-in **4-Deck Audio-Only DJ Studio**, **13-Engine Dubstep Generator**, **Landscape Acoustic Piano**, and **Lossless Audio Extractor (`M4A` / `WAV`)**.

---

## Download Test APK

Grab the latest signed universal APK (`com.ae.mediaplayer`, **v3.8.1**, Android 8.0+ / API 26–35, Phone • Tablet • Foldable • Android TV):

- **[Download AE-Media-Player-v3.8.1-Universal-Signed-Release.apk](releases/AE-Media-Player-v3.8.1-Universal-Signed-Release.apk)** (~15.6 MB)

> **Direct GitHub raw link:** `https://github.com/pk3218353-pixel/AE-Media-Player/raw/main/releases/AE-Media-Player-v3.8.1-Universal-Signed-Release.apk`

---

## Screenshots

| Home Dashboard | Dubstep Generator | Audio Extractor |
|:---:|:---:|:---:|
| ![Home Dashboard](docs/screenshots/home.png) | ![Dubstep Generator](docs/screenshots/dubstep_generator.png) | ![Audio Extractor](docs/screenshots/audio_extractor.png) |

| 4-Deck DJ Studio | Settings |
|:---:|:---:|
| ![4-Deck DJ Studio](docs/screenshots/dj_studio_4deck.png) | ![Settings](docs/screenshots/settings.png) |

| Landscape Real Acoustic Piano (25-Key Multi-Touch + Pitch Bend Wheel) |
|:---:|
| ![Real Acoustic Piano](docs/screenshots/acoustic_piano.png) |

*(All screenshots are captured with no personal media titles or user files displayed.)*

---

## Key Features

### 1. Universal Audio & Video Player
- **Media3 Playback Engine**: Plays local audio, local video, `HTTP`/`HTTPS`/`HLS`/`DASH` streams, and external `ACTION_VIEW` intents (including loopback streams from **AEFiles**).
- **Seamless Video ↔ Audio Switch**: Toggles video track decoding on the fly without reloading, buffering, or losing position.
- **Background & Lock-Screen Play**: Foreground `MediaSessionService` (`mediaPlayback`) with `WAKE_MODE_NETWORK`, lock-screen & Bluetooth/headset controls, and smooth `SINGLE_TOP` return.
- **Picture-in-Picture (PiP)**: Dynamic aspect ratio with `-10s`, `Play/Pause`, and `+10s` `RemoteAction`s. Configurable Home button behavior: **Continue in Background Audio** (default) or **Auto PiP**.
- **Notification & Dynamic Island Integration**: Standard Android `MediaSession` metadata, artwork, controls, and custom Video/Audio toggle — works seamlessly with **AELauncherClean**'s Dynamic Island.
- **Touch Gestures & Android TV D-Pad**: Double-tap seek (`±10s`), vertical swipe brightness/volume, pinch-to-zoom (`1×–4×`), and full D-pad focus rings for TV remotes.
- **Playback Extras**: `0.25×`–`4.0×` speed, embedded/external subtitles (`.srt`/`.vtt`/`.ass`/`.ttml`), audio track picker, aspect modes (`Fit`/`Zoom`/`Stretch`), Sleep Timer (`5m`–`120m`), A-B Loop, Android `AudioEffect` **Equalizer**, Queue drawer, Favorites, Playlists, working Recent Playback **Clear** button, **Stop ■** button, and **double-back to exit**.

### 2. Zero-Scroll 2/4-Deck Audio-Only DJ Studio
- **Audio-Only Decks (`A`–`D`)**: Switch between **2-Deck (`2D`)** and **4-Deck (`4D`)** views on a single zero-scroll screen sized for phones, tablets, foldables, and TVs.
- **CueCraft-Inspired Console**: Color-coded decks (Terracotta / Blue / Teal / Amber), stacked phase beatgrid bars, spinning vinyl discs, beat nudge, loop, mute, volume faders, and speed/pitch controls.
- **Individual Per-Deck Transitions**: Tap any target deck (`→ A`, `→ B`, `→ C`, `→ D`) to smoothly crossfade with an S-curve transition (`NOW` / `3s` / `5s` / `8s`, default `5s`).
- **`CUE` Preview & Master Controls**: Muted cue preview, `ALL`, `STOP`, `SYNC`, and Master gain slider.
- **Live Mic Studio & Mix Recorder**: Built-in microphone strip with live VU meter, gain, monitoring, and **talkover ducking**. Records mixes as 44.1 kHz 16-bit PCM WAV (`AudioPlaybackCapture` + Android 14+ `mediaProjection` foreground service, with mic-only fallback) to `Music/AE Media Player/Mixes/`.
- **Always-Visible Dubstep FX Bar**: Bottom 8-pad royalty-free soundboard playable on top of any deck, plus a quick **`GEN`** button to open the Dubstep Generator.

### 3. 13-Engine Dubstep Generator *(100% Original Royalty-Free DSP)*
Every dubstep sound and drum loop is **synthesized locally in pure Kotlin DSP** — zero copyrighted samples, zero licensing issues for public or commercial use.
- **13 Synth Engines**: `Wobble Bass`, `Growl Stab`, `Reese Drone`, `Sub Drop`, `Riser Sweep`, `Laser Horn`, `Half-Time Drums`, `Riddim Beat`, `Trap Hat Rolls`, `DnB Break`, `Tribal Dub Perc`, `Heavy Drop Drums`, and `Vinyl Brake`.
- **Live Controls**: `BPM` (`80`–`180`), Length (`1` / `2` / `4` / `8` bars), Root Key (`C1`–`C2`), LFO Rate (`1/4`–`1/32`), Filter Cutoff, Grit / Drive, Sub Bass, and BPM-synced Delay / Echo.
- **Live Waveform Preview & Instant Actions**: Real-time PCM waveform canvas, `PREVIEW`, `RANDOM`, load directly into Deck **`→ A` / `B` / `C` / `D`**, `SAVE WAV` to `Music/AE Media Player/Dubstep/`, and `SHARE`.

### 4. Landscape Real Acoustic Piano
- **Full 25-Key 2-Octave Keyboard**: Auto-locks to `SENSOR_LANDSCAPE` with an ultra-slim single control bar using compact dropdowns for maximum key height.
- **6 Realistic Physics-Inspired Voices**: `Concert Grand`, `Bright Grand`, `String Piano`, `Warm Upright`, `Mellow Felt`, and `Warm Rhodes` — synthesized with string inharmonicity, triple-unison detuning, felt hammer thump, frequency-dependent decay, fixed headroom, and a transparent soft-knee limiter (no sustain distortion).
- **Expressive Touch Controls**: Full multi-touch polyphony, **horizontal glissando/glide**, **vertical per-key pitch bend (`±2 st`)**, and a spring-back left **Pitch Bend Wheel (`±3 st`)**.
- **Built-In Performance Flow**: Default subtle sustain (`SUS`), `REC` performance capture, `SAVE` WAV, and instant load to DJ Deck `A` / `B` / `C` / `D`.

### 5. Lossless Audio Extractor (`M4A` & `WAV`)
- **Entry Points**: Launch from the **Home card** or directly inside the **Video Player**.
- **Two Clean Formats (No MP3 bloat)**:
  - **`M4A`**: Fast **lossless stream copy** for AAC tracks (zero quality loss, smallest size, instant extraction).
  - **`WAV`**: Universal **16-bit PCM** (uncompressed, studio/DJ-ready).
- **Full Control**: Multi-audio track picker, **`Start → End` trim sliders**, live progress & cancel, saves to `Music/AE Media Player/Extracted/`, with instant `PLAY`, `SHARE`, and `→ A / B / C / D` buttons.

---

## Why `M4A` & `WAV` (No `MP3`)?
- **`M4A`** copies AAC audio straight out of the video container with **zero re-encoding** — faster, smaller, and better fidelity than MP3.
- **`WAV`** is **uncompressed lossless PCM** — ideal for editing, resampling, and loading directly into the DJ Studio decks without lossy artifacts or extra native encoder libraries.

---

## Architecture & Modules

```text
AEMediaPlayer/
├── app/                   # Universal APK shell (Phone/Tablet/TV), MainActivity (PiP, singleTop,
│                          # double-back exit, ACTION_VIEW intents), adaptive BottomBar/Rail, Home & Settings
├── core-ui/               # AE frosted-glass dark Material 3 theme, glass cards, TV D-pad focus helpers
├── core-media-library/    # MediaStore scanner, Room DB (history, favorites, playlists), DataStore prefs
├── core-engine/           # AePlaybackService (MediaSessionService), DeckEngine (4 decks), MixerMath,
│                          # DubstepSynthLibrary, DubstepSynthEngine (13 engines), RealPianoSynth,
│                          # StudioRecorder + RecordingCaptureService, AudioExtractorEngine, EqualizerController
├── feature-player/        # Unified Video/Audio player, gestures, sheets, AeMiniPlayerBar,
│                          # AeDjMixerScreen, DubstepGeneratorScreen, InstrumentsScreen + RealPianoKeyboard,
│                          # AudioExtractorScreen
├── docs/screenshots/      # Privacy-safe app screenshots (no personal song titles)
└── releases/              # Latest signed universal test APK
```

---

## Open-Source Tech Stack

All dependencies use permissive open-source licenses (Apache 2.0 / MIT / BSD):

| Layer | Library | Version |
|---|---|---|
| Language | Kotlin | `2.0.21` |
| Build | Android Gradle Plugin / Gradle | `8.7.3` / `9.5.0` |
| UI | Jetpack Compose BOM + Material 3 + `WindowSizeClass` | `2024.10.01` |
| Android TV | `androidx.tv:tv-material` | `1.0.0` |
| Media Engine | AndroidX Media3 (`exoplayer`, `hls`, `dash`, `session`, `ui`) | `1.5.0` |
| DI | Hilt / Dagger | `2.51.1` |
| Persistence | Room / DataStore Preferences | `2.6.1` / `1.1.1` |
| Async | Kotlin Coroutines | `1.9.0` |
| Images / Thumbs | Coil (`coil-compose`, `coil-video`) | `2.7.0` |
| Audio Synth / DSP | Pure Kotlin (`AudioTrack`, `SoundPool`, `MediaExtractor`, `MediaMuxer`, `MediaCodec`) | Built-in |
| Unit Testing | JUnit 4 | `4.13.2` |

- `minSdk`: `26` (Android 8.0+) • `targetSdk` / `compileSdk`: `35` (Android 15)
- Adaptive vector launcher icon + Android TV banner (`LEANBACK_LAUNCHER` + `LAUNCHER` in one universal APK)

---

## Ecosystem Integration

- **AELauncherClean (Dynamic Island)**: Standard Android `MediaSession` publishing (`title`, `artist`, `artworkUri`, `duration`, playback state, transport controls, and package launch intent).
- **AEFiles**: Accepts `ACTION_VIEW` intents for `audio/*`, `video/*`, HLS (`.m3u8`), and DASH (`.mpd`) across `content://`, `file://`, `http://`, and `https://` — including loopback stream proxies.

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
2. Or pass environment variables: `AEMEDIA_KEYSTORE_PATH`, `AEMEDIA_KEYSTORE_PASSWORD`, `AEMEDIA_KEY_ALIAS`, `AEMEDIA_KEY_PASSWORD`.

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

Install on a connected phone, tablet, or Android TV:
```powershell
adb install -r -g releases\AE-Media-Player-v3.8.1-Universal-Signed-Release.apk
adb shell am start -n com.ae.mediaplayer/.MainActivity
```

---

## Roadmap

- Add/remove/reorder tracks inside Playlists UI
- Real-time waveform display & BPM detection on loaded DJ deck tracks
- Optional FFmpeg software decoder extension for AC3/DTS/extra codecs
- Custom MIDI keyboard input support for the Acoustic Piano
