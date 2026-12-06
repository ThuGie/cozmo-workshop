# Original game and emotion reconciliation — 0.3.20

The supplied stock APK contains IL2CPP metadata version 31 and an ARM64 `libil2cpp.so`. Il2CppDumper 6.7.46 recovered class/field definitions and method addresses; it did not recover C# method bodies. Selected constructor instructions were independently disassembled. UnityPy read the actual serialized game configurations from `assets/AssetBundles/minigame_metadata`, plus game data prefabs. Private dumps remain outside the repository. `scripts/Analyze-UnityGames.py` reproduces the functional numerical export. No new robot tests, test files or simulated sessions were added.

## Configuration-derived original rules

| Feature | Original evidence | Workshop change / remaining limits |
|---|---|---|
| Quick Tap match | `SpeedTapGameChallenge_Config`, path ID 6558253871041720496: 3 rounds, first to 5 points per round | Full match and round scores; recorded outcomes use rounds won |
| Quick Tap rhythm | Four difficulty pacing groups; 5 skill levels with TapDelayMin/Max and WrongTapChance; 100 ms tap-resolution delay | Reads the exported settings, waits for actual taps; no robot point from a lift command alone |
| Matching/fakeouts | BaseMatchChance .4, MatchChanceIncrease .1, CozmoFakeoutChance .2; original rules include the red no-tap condition | Rising match probability, red no-tap hands and false-tap consequences; per-LED transport added. 1/2/4 pattern complexity across rounds is a Workshop variation pending exact native rule reconciliation |
| Quick Tap multiplayer | Original UI metadata contains HvC and HvHvC choices | Two humans plus Cozmo available from both app interfaces; false taps can award other players |
| Memory Match modes | `MemoryMatchMode` VS=0 and SOLO=1; original UI keys for both | Separate modes, replacing the unsupported friend/shared-score variant |
| Memory lives and patterns | `MemoryMatchGameChallenge_Config`, path ID -4767815538053018308: 3 lives each; lengths 2–30; 60 s idle timeout; 200 ms tap buffer | Separate lives, Solo high scores and Versus results; no arbitrary 18-round cutoff |
| Memory pacing/skill | Serialized Unity curves for beat interval and four correctness skill curves | Cubic Hermite curve evaluation; independently synthesized cube-specific notes synchronized from first speaker packet |
| Keepaway | `CubePounceGame_Config`, path ID -4815205246403914344: 1 round, 5 points; .5–1.5 s attempt delay; .33 base pounce chance, +.15 after hesitation; 10 mm moved threshold | Setup searches and approaches the cube; fakeouts use original chance settings; no point without a tap or observed withdrawal; no arbitrary 16-attempt completion |

Serialized configuration supersedes constructor defaults: Memory's constructor uses lengths 1–20, but the shipped configuration sets 2–30. This is why class/field presence alone was insufficient. Exact original sequence-growth/turn ordering, all LED pattern rules, Keepaway creep/impact mechanics, achievements and presentation choreography remain incompletely reconciled. Full physical game rounds remain unverified. These changes do not close every original-app parity row.

## Emotion and IMU findings

The existing six-axis emotion model imported 33 named events. The reference has 34; `MotionReact` was a standalone JSON event and was omitted by the old import. It is now included and emitted for actual motion reactions. Face verification, route retries and completed minor frustration now emit their corresponding original events. Bravery and confidence also affect resting expression. Events for unimplemented beacon/OCD activities remain deliberately unwired rather than invented.

Pickup used to stop Freeplay correctly, but that also disabled subsequent non-upright reactions because they required autonomous/manual activity. Held-robot posture reactions are now independent of movement ownership. Fresh accelerometer/pitch states classify inversion, side, back, face and slope with a 180 ms persistence gate; gyro plus normalized acceleration changes support shake detection across multiple samples. Pickup/fall flags remain authoritative. Responses use face and sound, never wheel movement while held. Axes, thresholds and posture classification are Workshop choices requiring physical verification, not claims about exact stock thresholds. Diagnostics expose the actual IMU state. No automatic driving resume follows pickup or shaking.

## Small depth model

Bundled MiDaS v2.1 small ONNX, MIT licensed, source https://github.com/isl-org/MiDaS/releases/download/v2_1/model-small.onnx, 66,764,249 bytes, SHA256 `2d8c6cb8f415229daf1eb041024208e2608c9f98e17c81cc7c6ecb449c56fd58`.

The model outputs relative inverse depth. The implementation fits scale/offset only to at least two fresh positively tracked cube faces at ranges separated by 100 mm. It requires a positive fit, bounded residual and two consistent nearby-obstacle estimates. Known cube image regions are excluded from this additional Freeplay obstruction cue. It does not replace cliff protection or turn relative values directly into millimetres. Without anchors it reports relative-only depth and provides no metric motor veto. Scale estimates are inferences, not verified wall measurements.

An actual captured Cozmo frame ran through the model on the host in about 54 ms. The Android emulator subsequently processed the real robot stream and reported live relative depth with geometry ages around 78–128 ms. This is emulator runtime evidence, not phone performance or wall-distance acceptance. An initial OpenCV initialization race caused a local diagnostic crash; native initialization and linkage failure handling were corrected before publication. No completed physical game or calibrated wall-approach result is claimed.

## 0.3.21 reach correction

Keepaway's previous generic 65–160 mm ready window was incompatible with the short lift reach. Its setup and ready gate now use the shipped CubePounce configuration: desired distance 55 mm, too-close threshold 35 mm and facing tolerance 8 degrees. The pre-pounce withdrawal window was updated consistently. These are source/configuration corrections; reliable deliberate physical taps remain an acceptance blocker.

## 0.3.22 neural face detection

Ordinary face detection now uses the bundled YuNet model even with no enrolled profiles. SFace descriptor inference is loaded only for enrollment or recognition. A failed YuNet result no longer silently falls back to the legacy Android eye-pair detector when corroborating person boxes. Face profiles and their storage remain unchanged. This corrects the implementation path behind potentially weak person corroboration; it is not proof that all reported hand/person false positives are eliminated.
