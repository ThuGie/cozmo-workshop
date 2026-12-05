# Signed release builds

`./gradlew :app:assembleRelease` builds the non-debuggable release APK. Then run `python scripts/sign_release.py` to sign `app/build/outputs/apk/release/cozmo-workshop.apk` and verify its signatures. The signer refuses debuggable APKs.

Signing requires a private release keystore/password and the certificate lineage from the persistent review signing key. CI restores these from GitHub Actions secrets; no private key/password is stored in this repository. Local Windows signing metadata lives under `%LOCALAPPDATA%/CozmoWorkshop/signing/release-signing.json`.

The release key uses Android v3 rotation starting at API 28. Workshop supports API 29+, so installations signed with the persistent review key can update using that lineage. Older disposable signing keys cannot update in place. Keep the release key, password and lineage backed up privately. Once updated, older APKs without this lineage should not be used for downgrades.

Release has `debuggable=false`; the emulator host-relay path is disabled. Code shrinking remains disabled because the native camera/perception and local model integrations require complete verified JNI/reflection keep rules. Release compilation, resource optimization and signing still apply.

## Android EPERM connection report

The reported `binding socket to network 194 failed: EPERM` occurred before the robot handshake, at Android network/socket binding. The user confirmed Tailscale was running and the app connects with Tailscale stopped. VPN support is outside this change, as requested. The proposed Wi-Fi request/fallback changes were removed; transport behavior remains unchanged.

Signing reference: https://developer.android.com/tools/apksigner

## Perception and feeding corrections included in 0.3.5

Feeding previously charged after three movement packets and required a tap before its visual check, with no approach movement. Charging now accumulates 3 seconds of fresh movement intervals, then waits for stable visual placement, learns an unknown printed face through the existing LED association, approaches a tracked cube and checks head/lift movement before rewarding energy. No pose means no approach or energy reward. Cube stop events are retained alongside moving events. These timing values are implementation choices, not verified stock timings.

Cube/obstacle scanner exceptions no longer discard successful hand observations. Hand model errors retry after five seconds instead of permanently disabling the detector after one exception. Exploration checks fresh decoded camera observations, calibration and scanner health before turning as well as while advancing. Activity diagnostics now expose packet/decode counts, freshness, calibration, hand detections and cube markers/poses.

The user's reported collisions and missing hand/cube reactions are not yet reproduced on the affected phone. Sparse monocular obstacle reconstruction is not complete collision avoidance, especially on blank surfaces; these changes do not establish original-app parity. The camera/status observations requested from the user are still needed to determine which perception stage fails. No physical success is claimed for the revised feeding sequence.


## Current source pass (not yet a published release)

- Direct recognition of original cube faces and the charger from the supplied 3.6.6 functional marker dictionary. Two-frame cube pose consistency and three-frame charger recognition are required. Learned replacement-marker templates remain available as a fallback.
- Charger default geometry is 27 x 20 mm, derived from the native Charger constructor, replacing the early photo estimate. Prototype dock offsets are invalidated with a calibration-schema migration; unrelated profiles, scores and settings remain intact.
- Camera frame timestamps are associated with RobotState pose history. Navigation, hand inference and face recognition use separate bounded workers. The real source resolution is exposed; monochrome preserves 320-pixel horizontal detail while the firmware color stream supplies 160 pixels before display expansion.
- Fresh calibrated vision, observed floor regions, bounded low-speed probes and camera/odometry disagreement stops constrain exploration. Empty obstacle output does not certify clear floor. Sparse textured-floor reconstruction remains a physical verification risk.
- Velocity-based heading correction replaces coarse steering in approaches and docking. Head/lift/wheel commands share the supported range constants. Wake retries now work in an already-connected session, and sensor waits end with explicit feedback.
- Stack placement derives its lift target from the measured grasp height and aligns measured cube centers. Visual pickup evidence and repeated fresh stack observations are mandatory. An uncertain carried cube holds movement rather than being lowered automatically following failure.
- Expression timelines start when the first audio frame is dispatched. Greeting, invitation, boredom and rest have separate authored motion; Fire Truck adds an original synthesized siren. Actual acoustic onset includes firmware buffering and still requires speaker review.
- Grounded AI comments retain their specific observation subject across unrelated activity changes and are discarded if that subject disappears. Offline speech requests are serialized and wait for voice initialization. Companion setup links to Android offline voice installation.
- Advanced health diagnostics show current camera, pose matching, hand/face/cube tracking, home and behavior selection, with a user-saved text export.

No new tests or simulated robot sessions were added. This source pass has not been compiled yet, respecting the instruction to complete code first. Hardware acceptance, full original feature reachability and complete authored-animation parity remain open in the reference matrix.


## 0.3.6 startup recovery

The reported camera-loading stall is addressed with automatic stream/calibration retries, a color-stream fallback when sharper mono produces no decoded images, timestamp unit conversion only when the converted clock fits measured robot history, and a stationary-history fallback that requires at least 600 ms of stable real telemetry. Moving-state observations are not manufactured by this fallback. Wake retry now goes through the foreground service, and errors distinguish no packets, decode failure, missing calibration and unmatched pose. Diagnostics include both raw clocks. The affected phone's exact failure mode still requires its camera/status evidence.

New source also adds real red-spot tracking, shared measured stack/pyramid placement, head positioning for grasp/placement observations, floor acquisition before route rejection and exception recovery around autonomous actions. No new tests or simulated sessions were added. Work now goes directly to main, following the user's instruction; PR #1 was merged.
