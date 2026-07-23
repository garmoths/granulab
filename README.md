# Granulab

Granulab is a native Android granular synthesizer built with Kotlin, Jetpack
Compose, C++17, JNI, and Oboe. It loads an audio sample, transforms it through
a real-time granular engine, applies stereo effects, and records the final
post-FX output as a WAV file.

## Features

- Low-latency native audio playback through Oboe
- Sample import through Android's system document picker
- WAV, MP3, FLAC, M4A, AAC, OGG, and OPUS input support when the device codec
  stack supports the selected file
- Loop and granular playback modes
- Up to 128 user-selectable simultaneous grains backed by a 256-grain native
  object pool
- Hann, Gaussian, Triangle, and Tukey grain windows
- Grain size, density, pitch, position, spray, randomization, reverse
  probability, stereo spread, and multi-playhead controls
- Scan and Freeze transport modes
- Uniform and Gaussian position distributions
- Filter, delay, reverb, and chorus with wet/dry mix controls
- Attack and release envelopes, DC blocking, and transparent peak limiting
- Real native-grain visualization synchronized with the audio callback
- XY performance pad and jitter visualizer
- Preset save/load support
- Post-FX stereo WAV recording and export
- Audio-focus, lifecycle, and noisy-output handling
- Android 15+ 16 KB page-size compatible native libraries

## Architecture

| Layer | Technology | Responsibility |
| --- | --- | --- |
| UI | Jetpack Compose | Synth controls, waveform, grain display, FX rack |
| State | Kotlin ViewModel + StateFlow | Parameters, presets, lifecycle, import/export |
| Bridge | JNI | Lock-free parameter and audio-data transfer |
| DSP | C++17 | Grain scheduling, interpolation, envelopes, mixing, FX |
| Audio I/O | Oboe | Low-latency Android output stream and recovery |

The audio callback performs no dynamic allocation. Grain windows are
precomputed, parameters are smoothed to prevent zipper noise, source reads use
circular Hermite interpolation, and grain-count normalization is slewed to
avoid clicks.

## Requirements

- Android Studio with JDK 11 or newer
- Android SDK 35
- Android NDK `27.1.12297006`
- CMake `3.22.1`
- Android device or emulator running API 24+

The Gradle wrapper and all project dependency declarations are included.

## Build and run

Clone the repository:

```bash
git clone https://github.com/garmoths/granulab.git
cd granulab
```

Build a debug APK:

```bash
./gradlew assembleDebug
```

Build an installable local release APK:

```bash
./gradlew assembleRelease
```

Generated APKs are placed under:

```text
app/build/outputs/apk/
```

In Android Studio, select either `debug` or `release` from **Build Variants**
and run the `app` configuration.

## Production signing

Without a production keystore, the local `release` variant uses Android's
standard development certificate so it can be installed and profiled. Do not
upload that build to Google Play.

For a production release:

1. Create and securely back up an upload keystore.
2. Copy `keystore.properties.example` to `keystore.properties`.
3. Fill in the keystore path, alias, and passwords.
4. Run `./gradlew bundleRelease`.

`keystore.properties`, `*.jks`, and `*.keystore` are excluded from Git.

## Tests

Run JVM tests and Android lint:

```bash
./gradlew testDebugUnitTest lintDebug
```

Run the complete instrumentation suite on a connected device:

```bash
./gradlew connectedDebugAndroidTest
```

The device suite covers:

- Primary screen controls and navigation
- Real sample decoding
- Native granular playback
- All grain-window modes
- FX processing
- Native grain-position snapshots
- Post-FX WAV recording and finalization

## 16 KB page-size support

The project uses NDK r27 and explicit 16 KB ELF linker alignment. Verify a
release APK with:

```bash
$ANDROID_HOME/build-tools/35.0.0/zipalign \
  -c -P 16 -v 4 app/build/outputs/apk/release/app-release.apk
```

## Main source locations

```text
app/src/main/java/com/example/granularreport/   Kotlin and Compose
app/src/main/cpp/AudioEngine.cpp                Native DSP engine
app/src/main/cpp/native-lib.cpp                 JNI bridge
app/src/androidTest/                            Physical-device tests
app/src/test/                                   JVM and native test sources
```

## Notes

- Input format availability ultimately depends on Android's installed media
  codecs.
- Bluetooth output can add device-controlled latency even when the native
  engine is running in low-latency mode.
- No production signing credentials are stored in this repository.
