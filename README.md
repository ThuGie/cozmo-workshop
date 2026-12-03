# Cozmo Workshop

[![Build Android APK](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml/badge.svg)](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml)

Cozmo Workshop is an unofficial Android arcade and companion app inspired by Anki Cozmo. The current build is an **offline simulator** for Android 10 and newer, with twelve playable games. You can try it without a robot.

## Screenshots

Captured from the app running on the Android 15 emulator.

| Arcade | Signal Shift | Explorer | Companion |
| --- | --- | --- | --- |
| <img src="docs/screenshots/arcade.png" width="210" alt="Arcade home with its game list"> | <img src="docs/screenshots/signal-shift.png" width="210" alt="Signal Shift with a lit target cube, timer, and score"> | <img src="docs/screenshots/explorer.png" width="210" alt="Explorer with a simulated course and steering controls"> | <img src="docs/screenshots/companion.png" width="210" alt="Companion face, scripted chat, and trick editor"> |

## Install

1. Sign in to GitHub and open the [Android build workflow](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml).
2. Open the latest successful run on `main` and download **cozmo-workshop-debug** under **Artifacts**.
3. Unzip the download and open `app-debug.apk` on your Android device, or run `adb install -r app-debug.apk` on a computer connected to the phone or emulator.

The APK uses a debug signing key. APKs from separate build machines or CI runs may have different keys. Android requires the original key for an in-place update. Uninstalling to switch keys also clears saved scores, preferences, and tricks.

## Play

- **Arcade.** Signal Shift, Beat Relay, Color Lock, Team Relay, Cozmo Bluff, Target Dash, Scout Hunt, Pit Stop, Cargo Run, Cube Tower, Red Light Rover, and Cozmo Director. Choose a difficulty or start an unranked practice round. Signal Shift, Beat Relay, and Cozmo Bluff offer a one-cube option.
- **Explorer.** Hold a direction to move through an illustrated course. Try two speeds, head and lift controls, and a Stop button.
- **Companion.** Trigger reactions, exchange scripted replies, and assemble, play, and save a trick. **Demo Mode** contains audio and reduced-motion preferences.

## Physical Cozmo status

The app includes an experimental Wi-Fi connection probe. To try it, close the stock app, open **Demo Mode → Open Wi-Fi settings**, and join the Wi-Fi network shown by your Cozmo. Return and tap **Check Cozmo connection**. The app checks for a protocol response and closes the session. The probe follows the published [PyCozmo protocol documentation](https://pycozmo.readthedocs.io/en/stable/external/protocol.html).

Physical driving, live camera streaming, cube controls, marker recognition, firmware compatibility, and physical stop behavior are pending. The [printable course templates](course-markers.html) are for human-readable course rehearsal. Companion replies are scripted, with an interface for a future on-device model.

## Build from source

Use JDK 17, Android SDK Platform 35, and Android SDK Build-Tools 34.0.0. The Gradle wrapper is included.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows, run `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug` in PowerShell. The APK lands at `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the unit tests and builds the APK on pushes to `main` and pull requests targeting it.

This project is independent of Anki and Digital Dream Labs. The stock Cozmo app and its asset bundle are separate from this project.
