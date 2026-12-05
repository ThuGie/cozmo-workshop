# Original versus Workshop feature matrix

All original evidence below is **configuration-derived** unless explicitly marked otherwise. Reachability and physical behavior are **unknown** until observed in the original app. “Source implemented” means code exists, not physically verified. Paths under `behaviorSystem/` are relative to `assets/cozmo_resources/config/engine/`; exact files and hashes are indexed in `stock-catalog.json`.

| Feature | Original evidence | Workshop before | Current source | Remaining difference/evidence |
|---|---|---|---|---|
| Pairing and firmware handshake | Existing transport analysis; original onboarding configs | Reusable | Retained; service-owned connection and explicit reconnect | Phone-native pairing and firmware variants unverified |
| Wake-up | Onboarding and driveOffCharger configurations | Incomplete, UI cue | Starts Freeplay after fresh safe telemetry following explicit Connect | Original wake choreography not copied |
| Charger departure | freeplay/driveOffCharger | Incomplete | Explicit bounded departure; manual lease | Full departure distance remains unverified |
| Locked-screen operation | Original companion architecture inferred | Missing | Foreground service, CPU/Wi-Fi locks, notification controls | Phone/OEM endurance unverified |
| Disconnect/process death | Runtime semantics inferred | Incomplete | Non-sticky service, cancellation, no automatic motor restart | Reconnection remains explicit |
| Freeplay activity selection | activities/freeplay; behavior_system_config | Incompatible screen-bound reactions | Persistent scored selection, cooldowns, repetition history, interruptible activities | Entire original hierarchy not ported |
| Looking, blinking, attention | NothingToDo, acknowledgeFace, interactWithFaces | Static moods with periodic blink | Animated gaze, openness, blinking, head motion, attention cues | Nineteen controls supported with newly authored shapes; original clips are not reproduced |
| Exploration | activities/freeplay/hiking | Missing | Closed-loop exploration, bounded local A* routes, temporal visual obstacles and visited cells | Local map only; physical calibration, drift and obstacle performance unverified |
| Pet reactions | reactionTrigger_behavior_map PetInitialDetection; ReactToPet; petdetection animation groups | Missing | Two fresh high-confidence offline cat/dog classifications trigger authored voice, eyes and lift response; no inferred pet position | Classifier and physical response unverified; original detection/choreography differs |
| Familiar greetings | interactWithFaces, face_events | Incomplete | Position-aware gaze, local identities, spoken familiar names | Recognition and name intelligibility unverified |
| Face enrollment/deletion | meetCozmo/enrollFace, respondToRenameFace | Reusable | Preserved in Meet Cozmo; profiles unchanged | Original face-album transfer not supported |
| Mood | mood_config and emotionevents | Missing | Event impulses, interpolation of stock decay curves, repetition penalty; social/excitement affect scores | Full stock event mapping not wired |
| Play invitations | requestGame behaviors | Missing | Autonomous Quick Tap, Memory Match, Keepaway invitations; accepted invitation is free | Original request animations and acceptance gestures differ |
| Boredom, fatigue and sleep | needs behaviors, NothingToDo | Incomplete | Rest selection, yawn/sleep voices, user sleep and explicit wake | Original sleep repertoire not complete |
| Cube discovery/identity | Existing transport; cube configs | Reusable | Discovery, persistent cube type, movement/stop/tap events | Cube radio/battery variation unverified |
| Camera calibration | Read-only factory NV CameraCalib; PyCozmo protocol | Missing | Reads factory intrinsics and eight distortion coefficients; native head/camera geometry included | Physical reprojection/calibration accuracy unverified |
| Cube marker detection | Stock native vision; implementation details unknown | Missing | Learned printed-face templates, quadrilateral matching, four rotations, ambiguity rejection | Automatic two-pulse LED association learns printed faces; built-in dictionary remains absent |
| Cube poses | Native vision inferred | Missing | Planar PnP, reprojection rejection, confidence and freshness | Geometric calibration unverified |
| Approach/alignment | Drive-to-object behaviors | Missing | Local route to observed face approach pose, then closed-loop bearing/range alignment with timeout and fresh pose requirement | Unknown space remains unverified; routing and manipulation require hardware acceptance |
| Pickup/carry/place | pickup, putDown, gathering behaviors | Missing | Lift feedback, bounded odometric movement, observed cube movement/placement | Reliable carrying evidence and tolerances unverified |
| Roll | rollBlockOnSide | Missing | Alignment, lift sequence and rotation/motion evidence | Cube-motion fallback is weaker than full pose confirmation |
| Stack | stackBlocks | Missing | Two-cube pickup/approach/place with height checks | Accuracy and occlusion handling unverified |
| Pyramid | buildPyramid | Missing | Automatic base arrangement followed by top placement and observed height checks | Second base is picked up and placed beside the first, with observed spacing checks; full construction accuracy unverified |
| Knock over | knockOverCubes | Missing | Bounded approach, push/lift and cube-motion confirmation | Full fallen-stack classification absent |
| Workout/wheelie | cubeLiftWorkout, popAWheelie | Missing | Lift cycles; bounded cube-supported wheelie and pitch evidence | Physical tolerances and recovery unverified |
| Fist bump | userInteractive/fistBump | Missing | Lift invitation and sensed perturbation, timeout, care reward | Original impact criteria unverified |
| Peekaboo | FPpeekAboo | Missing | Visible → absent → visible face sequence | Exact original timing differs |
| Guard dog/Bouncer | userInteractive/guardDog, bouncer | Missing | Cube movement/tap guarding; pose-based pushback interaction | Original scoring/choreography differs |
| Pickup/placement | reactToPickup, returnedToTreads | Incomplete | State-edge reactions; localization invalidation; latched motor pause | Auto resumption deliberately requires explicit action after hazard |
| Tilt/inversion/shaking | reaction configs | Missing | IMU-based orientation and shaking reactions, safe pause, needs effect | Thresholds inferred; self-righting absent |
| Cliffs/falls/stalls | cliff reactions, action_events | Incomplete watchdog | Existing <300 ms freshness interlock retained; motion timeout and hazard cancellation | No commanded cliff-retreat choreography |
| Unexpected/cube movement | reactToUnexpectedMovement, reactToCubeMoved | Missing | Dedicated events, expressive interruption, timestamps | Full reaction family not wired |
| Quick Tap | RequestSpeedTap and SpeedTap animation groups | Incompatible custom games | Physical matching/decoy rounds; robot lift turn; event-confirmed scores; adaptive latency; friend option | Exact original round rules and tuning unverified |
| Keepaway | requestKeepAway and Keepaway groups | Missing | Cube-movement arming, lift pounce, confirmed hit/withdrawal | Fresh pose gates baiting/pounce; withdrawal requires observed range/lateral movement; exact stock tuning unverified |
| Memory Match | requestMemoryMatch and MemoryMatch groups | Incomplete custom sequence game | Growing physical-cube pattern, input timeout, Cozmo replay/gaze, alternating friend turns, best score | Competitive fallible opponent and learned difficulty added; original model differs |
| Feed | needs_action Feed; needs UI assets | Incompatible tap-only treat | Shake-to-charge followed by sensed cube offer, eating animation, stock numeric delta | Tap acceptance additionally requires a close identified cube; original approach/eating choreography differs |
| Tune Up | RepairHead/Lift/Treads actions | Missing | Sensed head/lift positions and tread movement; repair increments | Original phone interaction and calibration flow differ |
| Needs persistence | needs_config, decay/action configs | Missing | Connected/offline decay, action deltas, fullness cooldowns, versioned storage | Some decay modifiers/ranges not ported |
| Sparks/rewards/unlocks | inventory and unlock configs | Missing | Capped inventory, free invitations, manual spending, care tokens, boxes and song unlocks | Reward distribution/costs are reconstruction defaults |
| Vocal language | Original audio catalog and prior audio analysis | Incompatible electronic chirps | Forty newly authored voiced families with contextual articulation, cadence and variation | Listening quality and original family timing parity unverified |
| Synchronized expression | Original animation keyframe metadata | Incomplete | Monotonic action timelines, faces/head/lift/voice/lights, epoch cancellation | No complete recreation of 1,035 original clips |
| Songs | singing configs and timeline catalog | Missing | 39 singing entries; ten preserved arrangements and 29 synthesized from reference MIDI note/timing data; no stock recordings | Exact stock arrangements, durations and physical playback remain unverified |
| Explorer | DroneMode references and previous transport | Reusable | Explicit manual takeover, hold-to-drive, head/lift and camera; Home returns to Freeplay | Automatic docking absent |
| Speech/AI chat | Original CozmoSays; Workshop local model | Reusable | Session-owned local chat, spontaneous grounded commentary and offline speech; AI never commands motors | Original speech engine replaced by installed Android voice |
| Extra Workshop games | Workshop source | Reusable | Retained; routine-building game hidden | Independent games, not stock parity |
| Code Lab/Robot Lab/routines | Deliberately excluded by user | Existing | Robot Lab removed; routine editor and entry points removed | Old stored routines left untouched; no data wipe |
| Specialized activities | Hiking beacons, laser tracking and remaining catalog IDs | Missing | Reference inventory available | Not implemented; presence/reachability must be established |

## Shared behavioral contract

Each runtime action requires a connected session and fresh safe robot state. Priority is safety/Stop, explicit manual control, active game/care, then Freeplay. An ownership epoch invalidates pending work on takeover or interruption. Motion watchdogs remain below 300 ms of stale telemetry. Cube-directed motion additionally requires a recent identified pose; feedback waits and odometry have deadlines. Failure ends the activity with feedback instead of reporting success from elapsed time.

Faces use nineteen procedural controls, seven base expressions, contextual animated shapes, transitions, gaze, blinking and authored care/reward/sleep effects. Forty synthesized voice intents cover the listed expressive families plus request, refusal, boredom, confusion, reward, alarm, cat and dog reactions. Legacy expression/game/soundboard cues now route to these voices. Mute and hardware volume remain global.

Persistent state comprises existing scores/settings/profiles plus versioned needs, fullness timers, Sparks, tokens, boxes, unlocks, game skill/bests and learned cube templates. Stop/ownership state is never persisted as permission to restart motion. No old profile, score or model store is cleared.

Implementation defaults for reconstructed timing/thresholds live in the source; original configuration timings remain separately cataloged. Source similarity, successful compilation, and transport counters do not establish original-app behavior or physical acceptance.

## Expanded audio and facial requirements

The active work list is `docs/RECREATION-TODO.md`. General audio correction and complete original audio/facial feature coverage are required, not optional polish. The current forty synthesized voice intents, nineteen-control renderer and contextual effects do not establish complete original clip coverage. Catalog entries must be mapped to implemented, incomplete or missing feature families; no claim of full parity is made from the current implementations.

## Charger homing audit — 2026-12-04

Find home now has a **source implementation**, not physical acceptance. A confirmed charger state records a session-local odometry anchor. A bounded local route reaches a staging pose, aligns, and reverses at 25 mm/s until contacts or a distance/time limit. Contacts and charging are reported separately. The normal cliff, pickup and telemetry interlocks remain active; this may prevent docking on a ramp, and is preferable to silently bypassing an unverified hazard. The anchor expires after fifteen minutes or three metres of measured travel and is invalidated on pickup, placement, localization loss and disconnect. The default-enabled Return home when resting setting also uses this action when Freeplay selects rest. It never substitutes simulated Energy for measured battery charge.

Anki's SDK `backup_onto_charger` itself assumes the charger is directly behind the robot and reverses until contact or timeout: https://github.com/anki/cozmo-python-sdk/blob/master/src/cozmo/robot.py#L2000-L2016 . The supplied native library also names `MARKER_CHARGER`; this establishes a reference marker type, not a working charger detector in Workshop or universal physical charger compatibility. Workshop currently has no visual charger reacquisition, so it cannot home after its anchor has been invalidated. Reliable global homing remains incomplete.

## Additional personality and expression integration

The forty authored voices now include wake, connection, goodbye, win/loss, pride, fear, impact, dizziness, pickup/putdown, thinking, charging, low battery, hiccup and sneeze. All are available in the soundboard; runtime wiring includes wake, pickup/placement, dizziness, original-game results, charging/rest, trick success and Tune Up. Declarative reaction beats synchronize head/lift/gaze/cube lights with accepted vocal playback using a monotonic clock and the current action lease. They do not lower a known carried cube to express an emotion.

Hiccup occurrence (300–3300 seconds), episode length (5–10), spacing (4500–8000 ms), cure protection (600 seconds) and Explorer unlock prerequisite come from `reactionTrigger_behavior_map`. The runtime uses Explorer usage as the replacement unlock event; actual released-app reachability remains unobserved. Pickup cures an active episode without resuming cancelled motors.

## Motion and pounce follow-up

Generic image motion is no longer converted into a HandObservation. Actual hand detections drive gestures and hand-play; anonymous motion gets a lower-priority looking response. Moving-cube pounce has a sensed implementation under Tricks and a Freeplay candidate: a fresh identified ground-level cube plus its radio movement selects a target; approach uses visual alignment; the short final pounce is bounded by odometry and fresh safety/camera state; only actual cube taps confirm a catch. It has a sixty-second overall deadline. This is a deliberate moving-cube subset of reference PounceOnMotion, not a claim of arbitrary ground-object motion tracking parity. The original configuration lists PounceOnMotionAction among default unlocks; released-app observation remains pending.


## December 5 implementation pass (uncompiled source)

These updates describe source coverage, not observed physical success.

| Feature | Added source behavior | Evidence and remaining limit |
| --- | --- | --- |
| Cube recognition | All six printed faces per original cube, native dictionary classification, separate radio mapping and two consistent world-space observations | Native-data derived. Live identity/range accuracy pending |
| Charger recognition | Rectangular native marker class, upright orientation, three-frame confirmation and stale-result invalidation | Native Charger constructor gives 27 x 20 mm. Physical measurement and docking pending |
| Perception | Camera/RobotState timestamp association; independent geometry, hand and face workers; real source resolution shown | Protocol/configuration derived; clock association and exposure behavior need hardware evidence |
| Hands | Monotonic detector clock, retryable model errors, hand results independent of navigation; anonymous motion fallback | Inferred thresholds; affected-phone gesture acceptance pending |
| Wake | Connected-session retries, explicit stages and bounded sensor/camera waits with visible failure reasons | Full charger departure remains unverified |
| Exploration | Observed-floor map, bounded 12 mm probes, smooth velocity profiles and camera/odometry disagreement stops | Blank surfaces remain a monocular perception limitation |
| Manipulation | Visually confirmed elevation; measured stack lift height/center alignment; repeated fresh placement observations; uncertain loads hold movement | Grasp geometry, occlusion handling and repeatability remain hardware blockers |
| Find home | Contact-derived sticker calibration, schema migration, visual search after pickup, corrected map/body heading and contact/charging feedback | Docking not demonstrated; incomplete floor coverage can reject a route |
| Expression/audio | 41 replacement intents; added greeting, invitation, boredom and yawn motion; first audio dispatch starts expression clock; Fire Truck siren/overlay/lights | Newly authored replacements, not all 1,035 clips; speaker listening pending |
| Local personality | Downloadable model, subject-specific current-scene checks, serialized offline speech and voice-install shortcut | Partial real download/resume observed earlier; complete install/inference pending |
| Diagnostics | Current perception/sensor health, behavior reasons and local plain-text export without camera images | Source implementation; final app review pending |

No new tests or simulated sessions were added. Compilation is deferred until code completion, as requested. Original feature reachability observations, long autonomous/locked-screen sessions, manipulation repeatability and speaker listening remain required before parity can be claimed.
