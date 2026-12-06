# Native 3.6.6 reconciliation: recognition and useful exploration

## Method and evidence boundary

The supplied ARM64 `libcozmoEngine.so` was imported into Ghidra 11.0.3. Native routines were decompiled, with decisions below checked against ARM64 instruction flow, ELF read-only tables and the supplied behavior configurations. `native-audit.json` indexes 111 selected functions with original virtual addresses, sizes and code hashes. This is a focused audit of the reported failures, not a claim that the whole engine or all original features have been understood. Ghidra produced PIC/call-flow warnings in some routines; raw disassembly and data tables take precedence over questionable reconstructed C types or control flow. Stock decompiled C and recordings are not bundled in the app.

Reproduce the native index with `python scripts/Analyze-Native.py PATH_TO_LIBCOZMOENGINE_SO`. `scripts/DecompileNative.java` accepts the generated TSV and an output directory through Ghidra's headless `-postScript` option. Add the imported program's image base to original ELF virtual addresses. Keep decompilation output outside this repository.

## Confirmed detector differences

| Original evidence | Workshop defect | Implemented correction |
|---|---|---|
| `VisionMarker::ProbeCenters_X` at `0x5faae8` holds X=7149 for the first 32 probes; Y at `0x5fb2e8` advances 7149..25619. | Native dictionary vectors were treated as row-major images. Camera patches were therefore compared with transposed descriptors. | Transpose native vectors at dictionary load. Preserve the existing binary data and make its actual layout explicit in provenance. |
| `VisionMarker::GetProbeValues` at `0x10d123c` averages five nearest-pixel samples. Offsets at `0x5faa70`/`0x5faa7a` are a Q15 center/cross with radius 205. | One interpolated sample per probe; hard binary comparisons discarded grayscale evidence. | Use the five native sample positions, then grayscale comparison. |
| `NearestNeighborLibrary::GetNearestNeighbor` at `0x10c52d0` calls `cv::normalize` with NORM_MINMAX and alpha=255 (literal at `0x51d808`), then `cv::absdiff` and `cv::sum`, divided by probe count. | Otsu/Hamming was used for the final score. | Normalize 0..255 and score mean absolute grayscale error. The coarse shortlist and confidence/margin cutoffs remain Workshop choices, not verified original thresholds. |
| `VisionMarker::Extract` at `0x10d20c4` uses orientation tables `0x6949c8` and `0x695328`. Labels 73..76 map to 0/90/180/270 degrees and native corner permutations. | Canonical cube corners were rotated in the opposite direction. | Correct the native orientation conversion for cube pose estimation. Physical yaw/pose acceptance remains required. |
| Native marker name table identifies types 4..9 as LIGHTCUBEI, 10..15 as LIGHTCUBEJ, and 16..21 as LIGHTCUBEK. | Earlier diagnostic preview showed the first generic/SDK descriptors rather than selecting cube entries. | Do not use that preview as cube acceptance evidence. Marker identity mapping itself remains these native types. |
| Original detector runs marker processing per enabled frame; native code includes connected components and corner refinement. | Largest 50 raw contours could discard small cube faces in clutter before any quad was accepted. | Bound accepted quad candidates rather than the first 50 raw contours; expose candidate, decoded-marker, pose and stable-track counts separately. Exact original connected-component/corner-refinement parity remains open. |

## Confirmed exploration/search differences

Original `Hiking_LookInPlaceForUnknown` uses a memory map, three priority sectors, 30 mm location separation, three previous locations, 180 degrees/s body and 90 degrees/s head profiles. `hiking` scores visiting an interesting edge above looking in place (1.25 versus 1.1); its activity duration/cooldown are 60/15 seconds. `Hiking_VisitInterestingEdge` has bounded edge-approach and observation distances; these establish purposeful travel toward mapped boundaries, not endless circles. Reachability and released timing remain configuration-derived until stock-app observation.

Workshop previously used a 42-second ten-view circle, repeated after a short cooldown. It now remembers examined sectors at each position, checks at most three unexamined directions per search, uses a faster bounded turn profile and short near/far glances, and relocates through exploration before rescanning already examined views. Existing tracked cubes and reliable remembered bearings bypass broad searching. Exploration gets precedence over low-priority stretches and solo songs while cube play, care, people and safety can still take priority. Actual original scoring scales are not directly interchangeable with Workshop's policy scores.

The physical trace also exposed a false motion-completion failure: target head -0.410 rad, stable measured -0.382133 rad, state age 27 ms. The old 0.025 rad tolerance rejected this and abandoned exploration. Completion now permits 0.035 rad while retaining three fresh settled readings. Floor survey poses avoid the lower mechanical limit. Geometry still uses measured head position rather than substituting the requested angle.

## Still not established

Corrected close/distant cube recognition and pose accuracy; meaningful forward exploration and obstacle accuracy; manipulation and game rounds; visual docking; all original reachable activities; complete authored audio/facial choreography; reward/progression rules; speaker listening; and 30-minute Freeplay/locked-screen acceptance remain unresolved. The original host exposure/CLAHE, edge extraction, possible-marker approach and fine tracking paths are present in the native reference and are not yet equivalent in Workshop. A successful build or an in-place scan does not close these gaps. No new tests or simulations were added.

## 0.3.15: captured-frame extraction and exposure correction

Hardware capture `native-live-camera.jpg` contained a close cube but the previous 15-pixel adaptive window split its border into strips. Analysis of that real image found an outer quad with a 31-pixel window. Extraction now combines 15/31/61-pixel windows, deduplicates equivalent quads, and retains bounded candidate processing. These windows are Workshop choices, not verified original parameters.

The original ARM64 `DetectFiducialMarkers` instruction at 0x10b3468 passes 50 to `VisionMarker::Extract`: the maximum mean absolute grayscale error. Matching now uses that cutoff rather than Workshop's previous 33.15 cutoff, compares every template orientation instead of a binary shortlist, and retains the additional identity separation gate and stable-frame pose requirement. The captured frame's closest offline match was approximately 50.19, so the threshold correction alone does not establish recognition.

Host exposure metering now targets median 115 with changes bounded to a factor of 1.8, following reference vision configuration. Exposure/gain remain within 1–67 ms and 0.1–3.984375 respectively; the controller prefers exposure up to 32 ms before increasing gain to limit motion blur. The deadband, sampling grid, cadence and blur preference are deliberate Workshop choices. Protocol 0x57 stays inside transport. A real stationary command at gain 3 / exposure 32 improved the captured image earlier; the new adaptive loop has not yet been physically accepted.

No synthetic session or new tests were added. Compile success does not establish cube localization, manipulation, exploration or original-app parity.

## 0.3.16: camera modes, stable cube tracks, detection overlay, exploration

Physical camera-mode requests on firmware 2457 asked for resolution enum 3 (QQVGA), 6 (VGA), then 4 (QVGA). Received ImageChunk metadata remained encoding 8 / resolution 4. Color flags changed successfully: color produced a 160×240 native JPEG and monochrome produced 320×240. No higher resolution was established. Freeplay and physical activities now prefer full-width monochrome without overwriting the user's saved camera preference; colored-light tracking explicitly requests color. Manual viewing uses the saved preference. Camera recovery budgets reset after healthy decoded/calibrated frames.

A subsequent actual captured cube ROI produced mean descriptor errors approximately 46.29 (color) and 43.87 (mono). The latter's next identity scored approximately 74.05. These are captured-frame analyses, not proof of moving tracking or approach. A remaining downstream .85 similarity gate rejected otherwise native-accepted descriptors. CubePose now keeps the raw similarity and exposes an explicit reliability rule: native error below 50 plus three consecutive metrically consistent poses; learned fallback markers retain their previous .85 rule. The gate is shared by play selection, freshCube and world ingestion. High-quality visual-anchor correction retains its stricter threshold. Radio movement invalidates the metric landmark but retains a short-lived look-only search hint. Pickup/localization reset clears hints.

The camera overlay draws fresh recognized cube marker bounds, measured face boxes, hand landmark bounds and model object bounds. It uses the same fit/letterbox transform as the image and expires outlines without requiring another frame. Kids' Freeplay exposes the view directly. No outline is derived from a whole-frame scene label.

Offline object detection uses Google's EfficientDet-Lite0 int8 v1 model, bundled with the app, through MediaPipe Tasks CPU inference on a separate bounded worker. Source: https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/1/efficientdet_lite0.tflite ; SHA256 0720bf247bd76e6594ea28fa9c6f7c5242be774818997dbbeffc4da460c723bb. Existing MediaPipe Apache 2.0 notice is retained in assets. Person/cat/dog boxes are actual detector outputs; whole-frame image labeling remains separate. Object labels can inform the optional local personality model, never motor commands.

Exploration now attempts up to three measured routes in one activity, up to eight seconds per drive leg, with proportional bounded turning. Existing unknown-floor scouting cap, measured obstacle veto, progress watchdog, telemetry freshness, action leases and cliff protection remain. This is an implementation change, not physical exploration acceptance.

### Follow-up reports during the 0.3.16 physical run

The robot autonomously decoded and tracked two cubes, chose a roll activity, and returned to Freeplay after `No route around the observed objects`. Another run recorded a hand reaction (`OTHER`), but neither observation establishes general hand reliability or a completed roll. All reported failures remain open until the corrected run demonstrates them. The real relay recorded a clean-session maximum incoming state gap of 227 ms during the second run.

Additional corrections: person overlays now require a contemporaneous face inside the upper body box and reject overlapping hand-sized detections; image-wide labels never supply bounding boxes. Hands use an additional padded-image inference pass when no landmarks are found. These are independent Workshop recognition choices, not claims about the original recognizing hand gestures. Original `fistBump.json` instead looks for a face for up to 3 seconds, and the original Hiking pounce behavior responds to ground motion (1.5-second idle / 3-second running boredom). Generic motion can attract attention without being falsely named a hand; it cannot interrupt a floor survey or cube search. Head-settle gating rejects camera motion during head gestures.

Short-lived optical-flow/homography tracking now maintains a previously decoded cube face when its outer square becomes clipped. It requires at least eight forward/backward-consistent feature tracks, RANSAC inliers, bounded scale/motion and a new full decode within 1.2 seconds. It never creates an identity from an unrecognized blob and never substitutes odometry for camera evidence. Close-range acquisition looks lower. This is not yet a complete equivalent of the stock fine-tracking path.

Weak-baseline triangulation now waits for 12 mm of actual camera displacement and propagates a 0.75-pixel bearing uncertainty before accepting a raised obstacle or ground sample. Uncertain floor remains unknown. Cruise may reach the supported 200 mm/s only on observed runway, with a 220 mm/s² wheel profile; close alignment, docking and unknown-floor scouting keep separate bounds. The wheel profile is a Workshop tuning choice. Stock request-game profiles distinguish 80 mm/s pickup from 120 mm/s placement, while severe low-energy behavior uses 40 mm/s and 50 mm/s². Simulated low needs now permit slow exploration between rest activities instead of excluding exploration altogether.

Kids' activity text no longer replaces every detail containing “checking” with “Give Cozmo room to move”; that hid actual cube-search progress. Trick failures remain visible with their specific reason. Freeplay status distinguishes temporary activity takeover from a pause. Safety pauses still revoke movement and require explicit resumption; no old movement is restarted.

## 0.3.17 follow-up

Head-parallax triangulation now excludes reconstructed samples inside the robot's own body footprint (rear -43 mm, front 32.1 mm, half-width 37 mm, height 0–90 mm). The front extent is consistent with the original VisitInterestingEdge configuration's ROBOT_FRONT=32.1 mm comment; the full exclusion volume is a Workshop geometric mask requiring physical review. This prevents the occupied body volume being inserted as a scene obstacle; it does not mark surrounding floor free. Intentional cube contact uses a 36 mm target footprint radius to include the 44 mm square cube's corners, retaining height and freshness gates. Blocked approach diagnostics report forward/side distance, height and distance to the target center.

The later live trace explicitly reported PickedUp at elapsed 867089, placement at 867165, pickup at 867382, placement at 871874, and another pickup at 885366. Freeplay paused on pickup. These events explain that pause, not every earlier reported pause. No automatic movement restart after pickup was attempted. Full manipulation, robust close tracking, hand reliability and smooth fast exploration still require physical acceptance.

## 0.3.18: travel intent and contextual Freeplay vocals

Exploration previously chose a fresh heading from a point only 180 mm ahead on every short leg. It now retains a 900 mm destination for up to three minutes, clears it on a blocked traversal or localization invalidation, and penalizes revisited cells at 150/350/600 mm. Destinations express intent only: they do not populate the floor map or bypass observed obstacles. Each activity allows four legs, each bounded to 12 seconds / 900 mm; the 100 mm total unknown-floor scouting cap per leg remains. These are Workshop choices, not verified original travel distances. Original hiking activity settings use a 60-second activity window; the new upper drive budget is 48 seconds plus observation/turn time. Longer confirmed travel still requires physical demonstration.

Freeplay now plays original replacement vocal intents at actual events: starting exploration, searching for cubes, finding a cube, moving another 180 mm, a blocked route, considering a new route and greeting a recognized hand. A shared 3.5-second gap, 14-second per-intent cooldown, current audio ownership and mute prevent repeated interruption/overlap. Sounds use the existing vocal/eye timeline and do not require the optional language model. Speaker quality and natural cadence remain listening checks, not compile evidence.

## 0.3.19: cliff-protected unknown ground and bounded retreat

The user explicitly requested exploration beyond visually confirmed floor and reversing away from edges. Unknown ground is no longer treated as an impassable route cell. Routing prefers measured ground (cost 1 versus 1.4); live measured obstacles and recorded cliff positions still reject paths. Unknown-ground exploration travels at 80 mm/s (40 with low simulated needs), pauses for observation every 300 mm, and retains camera/telemetry freshness and progress gates. No synthetic ground polygon is inserted.

Original ARM64 `BehaviorReactToCliff::TransitionToBackingUp` at 0xc4c1cc constructs `DriveStraightAction` through PLT 0x133b520, with float arguments -60 mm and 100 mm/s, confirmed by instructions at 0xc4c210–0xc4c228 and symbol relocation. Its additional native component prerequisite is not yet fully reconciled.

Workshop's independent reverse-only recovery is smaller: up to 40 mm / 1.4 seconds at 60 mm/s, only after at least 45 mm of recent straight, positively measured forward travel. It requires fresh telemetry, upright pose, no pickup/fall/charger state, bounded yaw and measured reverse progress. Firmware stop-on-cliff remains enabled. If firmware refuses reverse or clearance is not positively measured (25 mm plus three clear sensor states), the session remains stopped. This path has not been physically accepted on an edge. No floor/table-edge trial was fabricated.

Recovery first revokes the old action epoch and all pending motion. A confirmed recovery selects a new activity; it never restarts the cancelled route. Cliff positions are retained in the current localization map and cleared on localization invalidation. Pickup, falling, Stop, stale telemetry and connection loss still cancel recovery. This user-requested bounded recovery supersedes the earlier requirement for manual resumption after every cliff signal; other safety pauses retain explicit resumption.

## 0.3.23 Freeplay and pickup

Stock 3.6.6 ARM64 MoveLiftToHeightAction::GetPresetHeight at 0xdc641c reads four enum/float pairs from 0x5e3ed8. They are (0,32), (1,76), (2,92), (3,-1). These are action presets. They do not establish the contact geometry or engagement distance on a physical robot.

Workshop now measures cube floor height before fork insertion, permits a temporarily occluded marker during insertion and requires two fresh elevated observations of the same cube after lifting. The target of 53 mm to the marker face and maximum 30 mm insertion are Workshop tuning. Real pickup success and minimum fork clearance remain unverified.

Exploration yields to playable cube tricks with eligible geometry and cooldowns. Color stays selected during travel by default. Camera-motion landmarks can scale relative depth when geometry and residual checks pass. Visual stall recovery uses a bounded reverse followed by a turn. After pickup, Freeplay waits for fresh navigation and stable upright placement before starting a new activity. Physical wall recovery, hand detection during travel, pickup and sustained Freeplay still require hardware observation on this release.

## 0.3.26 exploration and cube play

Stock 3.6.6 includes distinct Freeplay configurations for RollBlockOnSide, cubeLiftWorkout and popAWheelie. Hiking_LookInPlaceForUnknown describes inspecting unknown map sectors with a three-sector priority. This is reference evidence for directed search. It does not establish a universal floor inspection interval.

Workshop now searches last-seen stationary cube coordinates for the current localization session. Known cube motion downgrades a sighting to a short-lived search hint. Pickup and loss of localization invalidate the map. A search may drive toward a hint while checking for obstacles and fresh visual identity. A failed view briefly deprioritizes that cube. An eligible visible trick takes precedence over treating the cube as a travel obstruction. Roll verification captures the aligned face and checks again after lowering the forks. Freeplay cruising no longer requests floor surveys or waits for mapped floor cells. Cliff signals, fresh telemetry, collision handling and Stop remain active. Hardware outcomes on this release have not been observed.

## 0.3.30 everyday object interactions

Workshop bundles Google's EfficientDet-Lite2 int8 model (SHA-256 b3f50554cb0ea559e90328845f7d9ba4d13c8bff372914d24e06bc8bb72fa896). The label vocabulary includes sports balls, cups, bottles, chairs and backpacks. Its vocabulary is the same COCO family as Lite0. We accept weaker non-person boxes only when matching labels overlap on separate frames. Person boxes retain the additional face check. Phone latency and comparative recognition accuracy remain unmeasured. [Model artifact](https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite2/int8/1/efficientdet_lite2.tflite)

A fresh everyday object can interrupt roaming for a brief visual inspection offline. With a local personality model, the app requests a bounded choice to look, salute or continue roaming, plus a short remark. During ordinary activity the model can also suggest exploration, looking around, an invitation or a stretch. The behavior chooser validates availability and cooldowns. Motor commands remain in the session controller. Expiry, scene changes and control changes discard stale responses.
