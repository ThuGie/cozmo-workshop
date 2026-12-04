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
| Pyramid | buildPyramid | Missing | Pickup/top placement on a visually aligned base pair | User must arrange base pair; automatic base construction absent |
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
| Keepaway | requestKeepAway and Keepaway groups | Missing | Cube-movement arming, lift pounce, confirmed hit/withdrawal | Adaptive delay added; original distance-based baiting incomplete |
| Memory Match | requestMemoryMatch and MemoryMatch groups | Incomplete custom sequence game | Growing physical-cube pattern, input timeout, Cozmo replay/gaze, alternating friend turns, best score | Competitive fallible opponent and learned difficulty added; original model differs |
| Feed | needs_action Feed; needs UI assets | Incompatible tap-only treat | Shake-to-charge followed by sensed cube offer, eating animation, stock numeric delta | Tap acceptance additionally requires a close identified cube; original approach/eating choreography differs |
| Tune Up | RepairHead/Lift/Treads actions | Missing | Sensed head/lift positions and tread movement; repair increments | Original phone interaction and calibration flow differ |
| Needs persistence | needs_config, decay/action configs | Missing | Connected/offline decay, action deltas, fullness cooldowns, versioned storage | Some decay modifiers/ranges not ported |
| Sparks/rewards/unlocks | inventory and unlock configs | Missing | Capped inventory, free invitations, manual spending, care tokens, boxes and song unlocks | Reward distribution/costs are reconstruction defaults |
| Vocal language | Original audio catalog and prior audio analysis | Incompatible electronic chirps | Twenty-four newly authored voiced families with contextual articulation, cadence and variation | Listening quality and original family timing parity unverified |
| Synchronized expression | Original animation keyframe metadata | Incomplete | Monotonic action timelines, faces/head/lift/voice/lights, epoch cancellation | No complete recreation of 1,035 original clips |
| Songs | singing configs and timeline catalog | Missing | 39 singing entries; ten preserved arrangements and 29 synthesized from reference MIDI note/timing data; no stock recordings | Exact stock arrangements, durations and physical playback remain unverified |
| Explorer | DroneMode references and previous transport | Reusable | Explicit manual takeover, hold-to-drive, head/lift and camera; Home returns to Freeplay | Automatic docking absent |
| Speech/AI chat | Original CozmoSays; Workshop local model | Reusable | Offline speech and optional local chat retained under Extras; AI never commands motors | Original speech engine replaced by installed Android voice |
| Extra Workshop games | Workshop source | Reusable | Retained; routine-building game hidden | Independent games, not stock parity |
| Code Lab/Robot Lab/routines | Deliberately excluded by user | Existing | Robot Lab removed; routine editor and entry points removed | Old stored routines left untouched; no data wipe |
| Specialized activities | Hiking beacons, laser tracking and remaining catalog IDs | Missing | Reference inventory available | Not implemented; presence/reachability must be established |

## Shared behavioral contract

Each runtime action requires a connected session and fresh safe robot state. Priority is safety/Stop, explicit manual control, active game/care, then Freeplay. An ownership epoch invalidates pending work on takeover or interruption. Motion watchdogs remain below 300 ms of stale telemetry. Cube-directed motion additionally requires a recent identified pose; feedback waits and odometry have deadlines. Failure ends the activity with feedback instead of reporting success from elapsed time.

Faces use nineteen procedural controls, seven base expressions, contextual animated shapes, transitions, gaze, blinking and authored care/reward/sleep effects. Twenty-four synthesized voice intents cover the listed expressive families plus request, refusal, boredom, confusion, reward, alarm, cat and dog reactions. Legacy expression/game/soundboard cues now route to these voices. Mute and hardware volume remain global.

Persistent state comprises existing scores/settings/profiles plus versioned needs, fullness timers, Sparks, tokens, boxes, unlocks, game skill/bests and learned cube templates. Stop/ownership state is never persisted as permission to restart motion. No old profile, score or model store is cleared.

Implementation defaults for reconstructed timing/thresholds live in the source; original configuration timings remain separately cataloged. Source similarity, successful compilation, and transport counters do not establish original-app behavior or physical acceptance.

## Expanded audio and facial requirements

The active work list is `docs/RECREATION-TODO.md`. General audio correction and complete original audio/facial feature coverage are required, not optional polish. The current twenty-four synthesized voice intents, nineteen-control renderer and contextual effects do not establish complete original clip coverage. Catalog entries must be mapped to implemented, incomplete or missing feature families; no claim of full parity is made from the current implementations.

## Charger homing audit — 2026-12-04

Find home is **missing**, distinct from implemented charger departure. There is no charger observation, stored dock pose, home route or contact-confirmed return action. Anki's SDK `backup_onto_charger` assumes the charger is directly behind the robot and reverses at 30 mm/s until contact or timeout; it is not charger search. Source: https://github.com/anki/cozmo-python-sdk/blob/master/src/cozmo/robot.py#L2000-L2016

A feasible implementation needs: record the dock pose during a confirmed charger session; preserve its relationship to the corrected local frame; navigate to a staging pose; reacquire charger alignment; reverse slowly with bounded distance/time and fresh hazard telemetry; stop on confirmed contacts; confirm charging separately. Cancel home localization after pickup, lost localization, reconnect or moved charger. Dead reckoning alone cannot support reliable homing after these events. A dedicated visual charger marker/detector would enable reacquisition. Charger-ramp cliff handling and final docking must be established on actual hardware before enabling automatic return. No working homing capability is claimed.
