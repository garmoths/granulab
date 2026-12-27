# Granulab

Granulab is a granular synthesizer for Android. It cuts a sound into tiny
pieces called grains and plays them back overlapped, stretched, reversed or
scattered, so a guitar chord can become a pad and a drum loop can become a
texture. The audio engine is written in C++; the interface is Kotlin and
Jetpack Compose, in English and Turkish.

<p>
  <img src="docs/screenshots/sound.png" width="24%" alt="Sound screen: waveform with a selected region and sliders for grain size, density and pitch">
  <img src="docs/screenshots/pad.png" width="24%" alt="Pad screen: an XY pad that controls grain size and density">
  <img src="docs/screenshots/effects.png" width="24%" alt="Effects screen: a parametric EQ with its curve and sliders">
  <img src="docs/screenshots/library.png" width="24%" alt="Library screen: list of presets">
</p>

## What it does

- **Sounds:** six built-in sounds, or your own WAV, MP3, FLAC, M4A, AAC, OGG
  and OPUS files. Which formats open depends on the phone's codecs.
- **Grains:** size, density, pitch, position, spray, reverse chance and stereo
  spread, with up to 128 grains at once. Five grain shapes, one of which you
  draw yourself.
- **Region:** drag the two handles on the waveform to choose the part to play,
  scan through it or freeze on one spot.
- **Effects:** 36 types, from EQ, delay and reverb to a bitcrusher and a trance
  gate. Chain up to 32 and change their order.
- **Movement:** an LFO, tempo sync with swing, an XY pad and four macros that
  each move several settings.
- **Voices:** up to four layers, each with its own sound, level, pan and pitch.
- **MIDI:** play notes from a MIDI keyboard and assign its knobs to settings.
- **Presets:** save them and share them as `.granulab` files. Undo and redo
  cover every setting a preset stores.
- **Recording:** record what you hear, effects included, and save it as WAV.

## Build it

There is no ready-made APK yet, so you need to build it. You will need:

- JDK 17 or newer
- Android SDK 35, NDK `27.1.12297006` and CMake `3.22.1`
- a phone or emulator with Android 7.0 (API 24) or newer

```bash
git clone https://github.com/garmoths/granulab.git
cd granulab
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. With a phone connected,
`./gradlew installDebug` builds and installs it in one step. You can also open
the folder in Android Studio and run the `app` configuration.

Firebase analytics and crash reports are only active in builds that include a
`google-services.json`. The repository does not contain one.

## Tests

```bash
./gradlew testDebugUnitTest lintDebug    # on your computer
./gradlew connectedDebugAndroidTest      # on a connected phone or emulator
```

The first command covers settings, undo, presets, macros and MIDI messages. The
second one checks the screens, decodes a real file, plays it through the engine
and records the result.

## How it works

| Part | Where | What it does |
| --- | --- | --- |
| Screens | `ui/screens`, `ui/components` | Compose interface |
| State | `ui/GranularViewModel.kt` | settings, presets, undo, playback |
| Bridge | `cpp/native-lib.cpp` | passes settings and sound data to C++ |
| Engine | `cpp/AudioEngine.cpp` | grain scheduling, envelopes, mixing |
| Effects | `cpp/FxChain.h` | the effect chain |

The Kotlin code is in `app/src/main/java/com/example/granularreport/` and the
C++ code in `app/src/main/cpp/`. Sound goes out through
[Oboe](https://github.com/google/oboe). The audio callback does not allocate
memory, and settings are smoothed so moving a slider does not click.

Bluetooth headphones add their own delay, so use a cable or the speaker when
you play live.

<details>
<summary>Release builds and signing</summary>

`./gradlew assembleRelease` works without a keystore: it signs the APK with the
Android debug certificate. That is fine for trying it out, but Google Play will
not accept it.

For a real release, copy `keystore.properties.example` to
`keystore.properties`, fill in the path, alias and passwords of your own
keystore, and run `./gradlew bundleRelease`. Git ignores keystores and that
file, so they stay on your computer.

The native libraries are aligned for 16 KB memory pages. To check an APK, use
`zipalign` from build-tools 35 or newer:

```bash
zipalign -c -P 16 4 app/build/outputs/apk/release/app-release.apk
```

</details>

## Credits

- Interface font: [National Park](https://github.com/benhoepner/National-Park),
  under the SIL Open Font License
- WAV writing: `dr_wav` by David Reid
- Built-in sounds: from the [Sonic Pi](https://github.com/sonic-pi-net/sonic-pi)
  sample library
