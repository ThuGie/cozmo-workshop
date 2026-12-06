# Cozmo stock audio analysis

I inspected the supplied Android 3.6.6 APK and OBB and compared the native engine’s audio messages with a Cozmo running firmware 2457. Workshop uses the findings for compatible playback and original sound design.

## How the stock app produces sound

- **Recorded voices, effects, and music.** The OBB’s nested Wwise archive has 2,215 WEM media files and six banks. The banks separate Cozmo voice, effects, music, and UI. The stock event map calls up named reactions such as yawns, laughs, sighs, and sleep sounds. Individual families have multiple recorded media IDs.
- **Animation timing and routing.** The stock animation data includes audio event IDs and millisecond trigger times. The engine exposes distinct audio-event, audio-routing, and robot animation-streaming paths. That supports synchronizing reactions with faces and movement, and separating device audio from the frames sent to the robot. The exact stock mix and output routing for every event were not measured.
- **Spoken words.** The APK includes an Acapela speech library. Its speech configuration exposes pitch, speed, and voice shaping. This is separate from the recorded yawn, giggle, and sigh media.
- **Robot speaker transport.** The native encoder emits a sign-and-magnitude companded byte with silence at zero. The engine sends 744 samples per robot audio message and a separate 16-bit hardware volume value. I followed the native output tick through the encoder and AudioSample serializer, rather than relying on the function name alone. All three native encoder tables match the same calculation, and the serializer writes the bytes directly with command ID 0x8E. The source files examined below are 48 kHz mono. The robot packets carry the rendered and resampled audio. Workshop sends roughly 30 audio messages per second.

## Measured stock recordings

The table covers distinct media IDs whose names in the supplied archive match each family. Durations and levels come from decoding those local files. Levels describe the digital recordings before mixing and speaker gain.

| Family | Clips | Duration range | Median peak | Median RMS |
| --- | ---: | ---: | ---: | ---: |
| Yawn | 3 | 3.13–3.18 s | −1.2 dBFS | −13.4 dBFS |
| Sigh | 6 | 0.89–1.77 s | −0.4 dBFS | −14.6 dBFS |
| Giggle | 29 | 0.43–1.33 s | −0.0 dBFS | −12.7 dBFS |
| Snore | 36 | 0.51–2.60 s | −0.0 dBFS | −15.2 dBFS |
| Laugh | 10 | 0.43–0.82 s | −0.1 dBFS | −14.5 dBFS |

## Workshop implementation

- **Electronic cues.** Greetings, game results, cube events, and similar UI feedback also have original electronic motifs. The soundboard pairs every sound with a face expression. Arcade and Freeplay trigger cues from their relevant events.
- **Audio level and timing.** Workshop levels speech, soft-limits peaks, applies the robot’s hardware volume setting, and schedules audio on a fixed cadence. On firmware 2457, a 55-frame spoken line took 1.79 seconds to send after the timing fix, down from 2.44 seconds. The robot’s playback counter confirms consumption of frames. It does not measure sound pressure or intelligibility. The chirp script can also export the exact outgoing companded frames as a local WAV. This bypasses the robot speaker and gives a comparison for separating synthesis and hardware playback.

The stock samples and sound banks stay in the supplied package. The public source contains the electronic chirps and the measured characteristics above. The experimental vocal effects were removed after the listening test.

## Reconstruction update (0.3)

The runtime now uses sixteen original formant-synthesized vocal intents: greeting, curiosity, anticipation, effort, surprise, delight, frustration, disappointment, laugh, giggle, sigh, yawn, snore, sleep, snack and checkup. Legacy expression chirps and soundboard/game cues route to these new voices. Each voice combines harmonic excitation, moving formants, breath and syllable envelopes with small seeded duration/pitch variations. These are replacement sounds, not stock recordings or a claim of matched listening quality.

Eight traditional melodies have new synthesized arrangements; six begin unlocked and two unlock from care bonus boxes. Robot voice and motion sequences share elapsed-realtime scheduling and cancel with their owning activity. The detailed original animation/audio timing metadata is in `docs/reference/reaction-catalog.json`; WEM container metadata is in `audio-catalog.json`. Original media remains outside the APK.

No listening or physical speaker verification has been performed for the new voice library. Existing measurements above describe the previous transport work and source recordings, not acceptance of these replacements.

## Current expression implementation

The authored library now has forty intents, including distinct wake, connection, farewell, win/loss, pride, fear/impact, dizzy, pickup/placement, thinking, charger, low-battery, hiccup and sneeze variants. Each has a separate vowel/melody/cadence definition and procedural eye performance. Charging and low battery add a non-eye battery overlay. Win/loss, trick pride and repair completion have declarative head/lift/gaze/cube-light beats on the owning monotonic timeline; held cubes prevent decorative lift lowering.

All 39 original singing IDs have replacement scores. Ten existing arrangements remain; the remaining scores use reference MIDI note/timing metadata with new synthesized instrumentation. Original sound recordings are not bundled. These additions are still awaiting actual speaker listening and do not recreate every original clip or establish complete event routing parity.


## Current source timing changes

The library now has 41 intents including an independently synthesized Fire Truck siren. Greeting, invitation, boredom and yawning/rest have distinct head/lift/gaze timelines. Transport calls the timeline start callback when dispatching the first 744-sample frame; synthesis completion no longer starts the expression clock. Firmware buffering and real speaker latency remain unmeasured. Equal-priority interruption and higher-priority rejection retain their existing rules. Offline speech synthesis is serialized so simultaneous name/chat requests cannot consume each other's completion callbacks.


The current source also varies yawn, sigh, giggle, laugh and snore durations across the measured reference-family ranges, with independently synthesized syllable articulation. This changes neither the preserved song arrangements nor the native companding formula. The same reaction clock now drives backpack-light cues through the documented five-color 0x98 packet, and restores charger/status lighting after a reaction or cancellation. These new variants and lights remain uncompiled and unobserved on hardware.

## 0.3.25 reference dynamics

Using the media IDs in English(US)/Cozmo.txt, the decoded local WAVs were divided into twelve equal time windows per clip. Each window RMS was divided by the loudest window of that clip. Taking the median per window across each family gave the envelopes in RobotVocals.kt (3 yawns, 6 sighs, 29 giggles, 10 laughs, 36 snores). Workshop applies smoothly interpolated, bounded gain to its own synthesized voices. Wake uses the yawn family as a design choice. This comparison measures loudness over time. Timbre and physical speaker reproduction remain listening checks.
