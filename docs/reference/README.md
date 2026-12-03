# Cozmo 3.6.6 reference audit

The supplied local XAPK is the primary reference. Run `python scripts/Analyze-Stock.py Cozmo_3.6.6_APKPure.xapk` to regenerate the catalogs. This reads the package without installing it or distributing its media.

## Evidence

- `stock-catalog.json`: 219 behavior, reaction, emotion and mood configurations, their package paths, SHA-256 hashes, parameters, and extracted trigger/prerequisite/priority/timing/cooldown/variation/interruption/recovery/movement/expression/sound/persistence/sensor fields. A missing field is **unknown**, never an invented stock behavior.
- `stock-index.csv`: compact provenance index for the same configurations.
- `reaction-catalog.json`: 540 animation groups and 1,035 decoded animation clips. Group metadata includes selection weights, cooldowns, mood and head-angle constraints. Clip metadata includes track trigger/duration times and audio event IDs. No animation keyframe artwork or original recordings are included.
- `audio-catalog.json`: 2,215 recording IDs and six banks, with sample rates and durations where the WEM container exposes them. Null duration means decoding is still needed. Audio routing and listening quality are not established by metadata.
- `feature-matrix.md`: comparison of the previous Workshop and the current source implementation.

**Configuration-derived** establishes package content, not whether a feature is reachable in the released app. **Observed** is reserved for an actual measured session. **Inferred** describes a reconstruction decision. **Unknown** marks absent evidence. No new physical observations were performed for this change. Previous physical findings remain in the main README.

## Runtime rules and intentional differences

`personality/care-rules.json` normalizes numeric stock action deltas, cooldowns, connected/offline decay rates, inventory defaults and non-Code-Lab default unlocks. `personality/mood-rules.json` normalizes emotion impulses and decay curves. Replacement sound, face and song rendering is original code; stock audio and animation binaries are not packaged.

The reconstruction currently uses one Spark per manually requested game/trick/song, five Sparks per bonus box, one Spark per eligible reward action, three full-need tokens per bonus box, and deterministic song unlocking. These are explicit reconstruction defaults; exact released-app reward distribution, request prices and progression are **not verified**. Initial Spark balance is five. Songs use new arrangements of traditional melodies; six start unlocked and two unlock through boxes.

Cube markers are learned from the user's real cubes, with a measured printed-square width and factory camera intrinsics. This supports original cubes without substituting Workshop course QR codes, but differs from the original's built-in marker dictionary. Camera distortion and precise camera-to-body extrinsics are not yet modeled. Pose and manipulation accuracy therefore remain unverified.

Exploration takes bounded turns and short forward steps with odometry, camera-change interruption and the existing firmware/watchdog interlocks. Image change is not a depth sensor. There is no full obstacle map, SLAM, path planning, or charger homing.

## Architecture

A user-started, non-sticky connected-device foreground service owns the application session. It holds CPU/Wi-Fi locks while active, exposes Stop/Disconnect notification actions, and never restarts after process death or reboot. The declaration follows the Android [connected-device foreground service requirements](https://developer.android.com/about/versions/14/changes/fgs-types-required).

Compose renders session state; navigation alone does not reset Freeplay. Explicit manual actions acquire control and invalidate the previous action epoch. Safety and Stop cancel activities, clear pending movement/audio, and latch motor output off until an explicit new control action. All behavior timings use elapsed realtime. Care persistence/offline decay uses wall time, capped to 30 days of elapsed offline time.

## Completion status

This is a substantial reconstruction, **not completed original-app parity**. Software now covers the main session, personality, games, care, cube actions, social tricks, speech, songs and progression paths. The matrix lists important deviations and missing reference coverage. Full original choreography, the remaining stock song catalog, some specialized Freeplay activities, robust mapping/manipulation geometry and physical acceptance remain open. Testing was deferred at the user's request; no additional tests are added.
