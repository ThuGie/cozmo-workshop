# Cozmo recreation work list

Goal: an autonomous, fast, playful, interactive robot companion. Do not mark this finished from compilation or simulated behavior. No simulated-room tests; use implementation review and actual hardware observations when the robot is available.

## Core behavior

- Finish coherent Freeplay activities with interruption priorities and useful motion, rather than tiny timed nudges.
- Recognize and identify real cubes automatically, approach them, pick them up, carry, roll, place, stack, knock over and play.
- Remember observed cubes after looking away; reacquire them before manipulation and recover when tracking or a physical action fails.
- React to a hand entering view, follow it with eyes/head, interact with the lift, and respond appropriately to people, pickup, placement, charging and obstacles.
- Preserve the music the user liked. Suppress meaningless repeated noises and radio-event chatter.

## Fix audio in general

- Audit and correct native sample format, resampling, packet cadence, buffering, playback levels, peak limiting and audible distortion.
- Prevent OLED/motion traffic from starving audio. Prevent low-priority reactions from cutting off speech, songs or an ongoing meaningful vocalization.
- Provide explicit audio priorities, cancellation, mute/volume behavior, fades and context-specific variation.
- Compare original recordings and native engine behavior with exported replacement PCM and actual speaker playback. Packet counts alone do not establish sound quality.

## Complete original audio feature coverage

- Inventory every original voice/effect/music/UI event and its bank/routing, variants, duration and triggering context from the supplied 3.6.6 package.
- Implement the full original vocal repertoire: greetings, curiosity, effort, anticipation, delight, laughter/giggles, surprise, frustration, anger, disappointment, sighs, yawns, sleep/snoring, requests, refusals and contextual reactions.
- Cover original cube, movement, care, game, trick, reward, connection and interface sound events.
- Restore complete song coverage and speech/name playback behavior, including timing and output routing.
- Use original media only as the reference. The user's chosen deliverables remain newly created replacement audio/artwork; do not silently substitute bundled stock assets.

## Complete original facial feature coverage

- Inventory all original procedural-eye controls, authored face animations, trigger maps, selection weights, mood/head-angle variants and timelines.
- Implement more than seven static moods: expressive eye shape, position, scale, angle, eyelids, asymmetry, gaze tracking and transitions.
- Cover idle, social, surprise, effort, play, win/loss, care, needs, sleep, frustration, failure and recovery expression families, plus non-eye face animations.
- Synchronize face, voice, head, lift, body and cube/backpack light cues using one interruptible timeline.
- Track each original trigger family as implemented, incomplete or missing, with source evidence and observed physical results kept distinct.

## Delivery

- Keep Code Lab, Robot Lab and routine building excluded.
- Keep useful custom games/chat secondary.
- Preserve existing user data.
- Finish the implementation and publish the corrected source/APK; do not describe partial feature coverage as original-app parity.

## Current delivery boundary

The 0.3.1 source contains startup/departure race fixes, lift angle-to-height decoding, explicit service shutdown, faster sustained movement, quiet idle reactions, offline hand detection with a motion fallback, automatic LED/marker association, cube memory/reacquisition and a nineteen-control procedural-eye renderer. The original complete audio repertoire, full authored facial repertoire, and physical acceptance of the latest interaction changes remain unfinished. Earlier simulated-room work was removed at the user's request; it is not acceptance evidence.


## December 5 source progress

The active source pass adds original functional cube/charger markers, camera/pose timestamp history, separate perception workers, observed-floor mapping, velocity steering, wake retry/error states, measured stack geometry, first-audio-frame expression timing, Fire Truck, grounded subject-specific local comments and exportable health diagnostics. Download/setup and proper release signing are committed separately.

Latest changes remain uncompiled, without new tests or a published APK. Hardware acceptance and original-animation/reachable-feature gaps remain in `reference/feature-matrix.md`. Tailscale support remains excluded.


Additional source corrections: intentional cube approaches exclude only the identified cube footprint from obstacle blocking; Quick Tap/Guard Dog can align to a visible tapping cube; placement, Bouncer, Guard Dog and Peekaboo require fresh sensed outcomes. Face enrollment invalidates in-flight old frames after reset. Songs use first-packet timing and higher audio priority, and never decorate by lowering a held cube. Diagnostics include real head/lift/wheel values, raw edge readings and map runway.

Remaining completion gates are substantive: full original release reachability/timing observations; complete original reaction-family routing/choreography reconciliation; reliable blank-surface perception and manipulation geometry under real lighting; verified departure, charger calibration/reacquisition/docking; full model download/install/inference; speaker listening; and the long Freeplay/locked-screen sessions. The source checkpoint must not be presented as a completed recreation or shipped as a verified release.


Backpack expression transport and cancellation cleanup are now wired to the reaction timeline. Five vocal families use measured reference duration ranges rather than near-identical lengths. These are additional uncompiled source changes, not physical acceptance evidence.


## Active goal: exploration and lift follow-up (0.3.8)

Source inspection identified a floor-evidence deadlock: the old exploration path required 65 mm of triangulated floor but offered one 12 mm probe per cell before a long delay. The new implementation uses real head-camera parallax with rotation-compensated optical-flow seeds, an active floor survey, longer observed-floor walks and explicitly unconfirmed scouting capped at 100 mm per pass at 40 mm/s. Fresh telemetry/camera, pickup/cliff/Stop interlocks, obstacle checks and progress checks remain active. Scouting does not label unknown cells as observed clear floor. Route selection penalizes repeated visits more strongly so it can leave a familiar patch.

Stretch and Tune Up now request the supported 92 mm lift maximum. Lift/head completion requires multiple fresh, settled readings. Rejected lift commands and actual-versus-requested height are exposed instead of treating command submission as completion. SDK/PyCozmo reference still supports 32..92 mm; no unverified mechanical overdrive was added.

Physical evidence is pending: the user's robot battery is empty and charging. The user has not yet tried Explorer's full-height command. These source changes and compilation do not close the active finishing goal, the exploration acceptance session, the lift-range question or the earlier parity matrix.


Carrying follow-up (0.3.9 source): positively identified carried-cube panels are masked out of static obstacle triangulation; the known original cube volume is removed after visually confirmed pickup, and fresh carried-cube volume is excluded from path blocking. This does not certify obscured ground as clear. Freeplay now displays the actual activity/detail rather than always claiming exploration. Physical evidence remains pending while the robot charges.


## Exploration interruption follow-up (0.3.10–0.3.11)

Raw image quadrilaterals no longer veto driving under an assumed cube size/distance. Measured cube poses and obstacle mapping still block routes, alongside cliff, freshness and progress interlocks. A positively identified held cube does not block itself. Optional LED association now skips currently tracked cubes and runs only when a radio cube is missing a fresh visual pose. An unsuccessful association backs off for five minutes instead of repeatedly interrupting Freeplay on unrelated rectangles; native cube-marker recognition continues on each geometry frame. This cooldown is a deliberate Workshop tuning choice, not a verified original-app value.

0.3.10 compiled and signed locally; its GitHub build is being tracked separately. These changes do not prove physical exploration or lift performance. The robot remains unavailable for current physical observation while charging.


## Automatic cube search (0.3.13 source)

The former SEEK_CUBE required an already remembered cube, then made one turn and forgot it on a miss. Freeplay now schedules search whenever connected cubes lack fresh visual poses and camera navigation is available. The shared bounded search checks remembered bearings, then overlapping headings around the robot with near/far head angles. It uses actual native marker poses and measured head/turn completion, not radio-derived bearings. A miss defers another scan so exploration can relocate; exploration yields to freshly discovered cubes for autonomous play. Search/reacquisition is also used by requested cube tricks, Quick Tap, Keepaway, Guard Dog, Bouncer, Pounce and Feed. Feed waits for the charged cube to stop moving, searches for that specific cube and uses floor-height/stability evidence before approaching. No requirement to manually arrange a cube inside the current camera view is used as the search implementation.

These are Workshop search-policy choices, not verified original search timings. Compilation and publication are tracked separately; full-room discovery, distant marker accuracy and physical approach/manipulation remain unverified. The PC Wi-Fi was disconnected before the new physical search check. No new tests or simulations were added.
