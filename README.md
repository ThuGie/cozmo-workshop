# Cozmo Workshop

[![Build Android APK](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml/badge.svg)](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml)

An independent Android app that connects directly to Anki Cozmo over his local Wi-Fi. Pair with the robot to use the live camera, controls, companion, and arcade. Optional Demo Mode is available for trying the interface without hardware.

## Install and pair

1. Download the [latest automatic APK](https://github.com/ThuGie/cozmo-workshop/releases/latest/download/cozmo-workshop-debug.apk) and open it on Android 10 or later. An ARM64 Android phone is recommended for the optional local model.
2. Power on Cozmo and close the stock app. Open **Wi-Fi settings** from Cozmo Workshop and join the network shown on Cozmo’s display. Keep the connection if Android says the network has no internet.
3. Return to Workshop and tap **Connect**. The pairing screen shows firmware and cube status. **Find cubes** retries discovery and reconnects remembered cubes. On a clear, level floor, open **Explorer** and start with short steering inputs.

Every successful build on main posts a new APK under [GitHub Releases](https://github.com/ThuGie/cozmo-workshop/releases). The [Actions workflow](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml) also retains its test and build details.

The APK uses a debug signing key. APKs from different build machines or CI runs may use different keys. Uninstalling to switch keys also clears saved scores, profiles, models, and routines.

## What you can do

| Area | Features |
| --- | --- |
| Arcade | Twelve games with practice, difficulty, and personal bests. Connected sessions use real cube taps and game cues. Driving and course games use robot controls, telemetry, and [printable QR markers](course-markers.html). |
| Explorer | Live camera, battery voltage and cube status, hold-to-drive steering, head and lift controls, a bounded Leave charger action, and a Stop control. |
| Companion | Happy, sad, angry, surprised, sleepy, curious, and excited OLED expressions, with blinking and distinct, synthesized chirps and a 14-cue soundboard. Adjust the robot speaker from either the pairing or Companion screen. Chat or ask Cozmo to repeat your words. Word playback uses an installed offline Android voice and levels speech before sending it in the stock firmware sample format. |
| Vision | Face detection, optional local profiles for familiar faces, QR course markers, and broad scene labels. Labels describe the image as a whole. Face profiles store descriptors locally and can be removed in Companion. |
| Play and care | Scripted Freeplay reacts to charging, pickup, and familiar faces. The care station offers a cube treat activity and a status checkup. Robot Lab saves and plays short programs with waits, cube events, lights, gestures, and expressions. |

## Local AI

In **Companion**, import a compatible LiteRT-LM `.litertlm` file from the phone and tap **Use model**. Start with a small text model. The app copies it into private storage and uses short prompts with recent camera facts. Models are supplied separately, and startup and response times depend on the phone and model. The app uses scripted replies when the model is unavailable or takes longer than its response window. The language model does not drive the robot or process camera frames. [LiteRT-LM model and Android documentation](https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md)

## Screenshots

Captured on the Android emulator. The arcade and Explorer screenshots show Demo Mode. [See a game in progress](docs/screenshots/signal-shift.png).

| Pairing | Arcade | Explorer | Companion |
| --- | --- | --- | --- |
| <img src="docs/screenshots/pairing.png" width="210" alt="Cozmo Wi-Fi pairing and optional Demo Mode"> | <img src="docs/screenshots/arcade.png" width="210" alt="Cozmo Workshop arcade"> | <img src="docs/screenshots/explorer.png" width="210" alt="Explorer steering controls in Demo Mode"> | <img src="docs/screenshots/companion.png" width="210" alt="Companion expression controls and chat"> |

## Verification and compatibility

- **Physical Cozmo firmware 2457:** Direct protocol handshake, telemetry, and camera verified via a PC Wi-Fi relay to the Android emulator. The app decoded 438 frames at 320×240 during a 30-second run. The robot reported an active accessory radio and three remembered cube IDs during the initial test. A later silent cube check confirmed three live cube connections, and acknowledgements for all three LED commands. A hands-off baseline reproduced two filtered tap reports during pairing and one while idle. There were no reports during the five seconds after the LED acknowledgements. Deliberate-tap recognition still needs verification. In later tests, wheel telemetry showed a 24 mm/s peak, 6 mm of forward odometry, and a stop. The head reached its target. The charger contacts cleared, then further departure stopped when a movement interlock activated. The lift target remains unverified. A synthesized sentence advanced the physical speaker playback counter, and live camera frames produced scene labels.
- **Emulator peer:** Exercised the Android UDP client through handshake, image assembly, telemetry, wheel output, stop on pickup, cube discovery and tap events, LED and speaker packets, and disconnect. Confirmed both face models load and accept a frame.
- **Pending physical checks:** Phone-native Wi-Fi pairing, lift positioning, distance to fully leave the charger, cube taps and LEDs, robot speaker intelligibility, and end-to-end play on a full physical course. Face matching accuracy and local model response times need tests on real inputs. Stock app progress, animation assets, and the original Code Lab project format are separate from Workshop.

## Play all chirps

On Windows, join Cozmo's Wi-Fi on the PC if using the emulator, or join it on the phone if using a phone connected to ADB. Close the stock app and Workshop before running the script. It builds and installs the debug APKs, then plays all seven expression chirps and fourteen soundboard cues in order. The wheels stay idle.

```powershell
.\scripts\Play-Chirps.ps1 -Volume 90
```

Add -PreviewPath followed by a WAV path to export the decoded frames locally without sending sound to Cozmo. Use -CheckCubes for a silent cube check that flashes the connected cubes and listens for a tap. See the [stock audio analysis](docs/audio-design.md) for what Workshop learned from the supplied app. Use the optional -Serial argument when multiple Android devices are attached. A released APK and a locally built APK may use different debug signing keys.

## Build from source

Use JDK 17 and Android SDK Platform 35. The Gradle wrapper is included.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

On Windows use `.\gradlew.bat`. The app APK is at `app/build/outputs/apk/debug/app-debug.apk`. To run the UDP and vision smoke test on an attached emulator, build `:app:assembleDebugAndroidTest`, install the app and test APKs, then run:

```sh
adb shell am instrument -w workshop.cozmo.arcade.test/workshop.cozmo.arcade.TransportInstrumentation
```

Workshop uses the published [PyCozmo protocol](https://pycozmo.readthedocs.io/en/stable/external/protocol.html). See [third-party notices](THIRD_PARTY_NOTICES.md) and the [vision model licenses](app/src/main/assets/vision/). The stock APK and OBB are separate from this project.
