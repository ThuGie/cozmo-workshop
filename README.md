# Cozmo Workshop

[![Build Android APK](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml/badge.svg)](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml)

An independent Android app that connects directly to Anki Cozmo over his local Wi-Fi. Pair with the robot to use the live camera, controls, companion, and arcade.

## Install and pair

1. Download the [latest automatic APK](https://github.com/ThuGie/cozmo-workshop/releases/latest/download/cozmo-workshop-debug.apk) and open it on Android 10 or later. An ARM64 Android phone is recommended for the optional local model.
2. Power on Cozmo and close the stock app. Open **Wi-Fi settings** from Cozmo Workshop and join the network shown on Cozmo’s display. Keep the connection if Android says the network has no internet.
3. Return to Workshop and tap **Connect**. The pairing screen shows firmware and cube status. **Find cubes** retries discovery and reconnects remembered cubes. On a clear, level floor, open **Explorer** and start with short steering inputs.

Every successful build on main posts a new APK under [GitHub Releases](https://github.com/ThuGie/cozmo-workshop/releases). The [Actions workflow](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml) also retains its build details.

Published builds now use a persistent Workshop development signing key. CI restores it from the repository secret `ANDROID_DEBUG_KEYSTORE`; local packaging uses `WORKSHOP_DEBUG_KEYSTORE`. Older releases used disposable CI keys, so an existing installation signed with one of those cannot be updated in place. Uninstalling clears saved app data; the old release signing keys are unavailable.

## What you can do

Version 0.3.1 fixes connection-time wake-up, automatic charger departure, lift feedback and background-session shutdown. Connecting starts Freeplay; the header has a visible **Disconnect** control, and **Disconnect and close app** ends the foreground service. Swiping the app away stops the service; locking the screen keeps it running.

Freeplay now uses longer movements at up to 100 mm/s, quieter idle behavior, a bundled offline hand detector, a grayscale nearby-motion fallback, automatic cube identification through paired LED pulses, remembered cube locations and recovery when tracking is lost. Cube approaches use reduced speed. These latest interaction changes have not yet been verified on the physical robot after the user disconnected Wi-Fi; compilation is not treated as physical acceptance.

| Area | Features |
| --- | --- |
| Home | Current activity, needs, Sparks, care tokens, bonus boxes, invitations and activity log. Freeplay chooses greetings, cube reactions, rest, songs, attention requests and exploration. Freeplay movement starts automatically; use a clear, level floor and the persistent Stop control. |
| Play | Reconstructed Quick Tap, Keepaway and Memory Match using physical cube events. Quick Tap and Memory Match support a friend. Quick Tap identifies the robot/player cubes with lights and waits for a ready tap. These are new implementations; exact original-game parity remains unverified. |
| Care | Shake a cube to charge a snack, offer it with a tap and a nearby identified cube, and restore simulated Energy. Tune Up uses reported head/lift positions and tread movement. Simulated needs are separate from physical battery and hardware condition. |
| Cube setup | Read factory camera intrinsics and learn the printed faces of your real cubes locally. Enter the measured marker-square width. Cozmo first attempts to identify visible cubes himself using LED pulses. Manual face capture remains an optional fallback. Clear learned templates at any time. No course QR markers are used as original cube poses. |
| Tricks | Fist bump, peekaboo, Guard dog, Bouncer, cube pickup/carry/place/roll/stack, pyramid placement, workout and wheelie. Cube-directed actions need fresh learned-marker poses; failures end with feedback. Pyramid placement currently needs a prearranged pair of base cubes. |
| Songs and expression | All 39 referenced singing entries, with the ten existing arrangements preserved and 29 rendered from reference MIDI note/timing metadata through a newly synthesized instrument. No original recordings are bundled. Twenty-four authored vocal families, nineteen eye controls, gaze, transitions, care/reward effects and synchronized playback. Familiar-face greetings can say a saved name using an installed offline Android voice. |
| Explorer | Live camera, telemetry, hold-to-drive, head/lift controls and explicit manual takeover. Returning Home resumes Freeplay. |
| Extras | Eleven custom Workshop games, optional local AI chat, speech and soundboard. Code Lab, Robot Lab and routine-building entry points are removed. |

Manually requested games, tricks and songs cost one Spark. Accepting a Freeplay game invitation is free even with no Sparks. Costs, reward distribution and some behavior timings are reconstruction defaults, not verified stock-app values. Existing profiles, settings, scores and imported models are preserved.

See the [reference audit](docs/reference/README.md) and [feature matrix](docs/reference/feature-matrix.md) for what was extracted from the supplied 3.6.6 package, what changed, and what remains incomplete. **This release does not establish full original-app parity.** Physical testing of this implementation is deferred. Physical calibration of camera-derived obstacle observations, visual localization corrections and routed cube approach remains open, alongside stock-app reachability of specialized activities and exact original choreography.

## Local AI

In **Companion**, import a compatible LiteRT-LM `.litertlm` file from the phone and tap **Use model**. Start with a small text model. The app copies it into private storage and uses short prompts with recent camera facts. Models are supplied separately, and startup and response times depend on the phone and model. The app uses scripted replies when the model is unavailable or takes longer than its response window. The language model does not drive the robot or process camera frames. [LiteRT-LM model and Android documentation](https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md)

## Screenshots

<img src="docs/screenshots/pairing.png" width="260" alt="Cozmo Wi-Fi pairing">

Pairing opens Home. Cozmo shows a wake-up expression, and you can use **Drive off charger** once the floor ahead is clear. Arcade cues and taps use the physical cubes. Camera games use Cozmo’s live feed.

## Verification and compatibility

- **Physical Cozmo firmware 2457:** Direct protocol handshake, telemetry, and camera verified via a PC Wi-Fi relay to the Android emulator. The app decoded 438 frames at 320×240 during a 30-second run. The robot reported an active accessory radio and three remembered cube IDs during the initial test. A later silent cube check confirmed three live cube connections, and acknowledgements for all three LED commands. A hands-off baseline reproduced two filtered tap reports during pairing and one while idle. There were no reports during the five seconds after the LED acknowledgements. Deliberate-tap recognition still needs verification. In later tests, wheel telemetry showed a 24 mm/s peak, 6 mm of forward odometry, and a stop. The head reached its target. The charger contacts cleared, then further departure stopped when a movement interlock activated. The lift target remains unverified. A synthesized sentence advanced the physical speaker playback counter, and live camera frames produced scene labels.
- **Emulator peer:** Exercised the Android UDP client through handshake, image assembly, telemetry, wheel output, stop on pickup, cube discovery and tap events, LED and speaker packets, and disconnect. Confirmed both face models load and accept a frame.
- **Pending physical checks:** Phone-native Wi-Fi pairing, lift positioning, distance to fully leave the charger, cube taps and LEDs, robot speaker intelligibility, and end-to-end play on a full physical course. Face matching accuracy and local model response times need tests on real inputs. Stock app progress, animation assets, and the original Code Lab project format are separate from Workshop.

## Play all voices

On Windows, join Cozmo's Wi-Fi on the PC if using the emulator, or join it on the phone if using a phone connected to ADB. Close the stock app and Workshop before running the script. It builds and installs the debug APKs, then plays all seven expression voices and fourteen soundboard cues in order. The wheels stay idle.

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
