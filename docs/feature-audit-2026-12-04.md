# Feature audit — 2026-12-04

This is source review, not physical acceptance. Full original-app parity is not complete.

| Area | Source integration | Remaining gap |
|---|---|---|
| Autonomous operation | Session/service owns Freeplay, wake/departure, scored activities, needs and interruption handling | Latest sustained movement and 30-minute unlocked/locked sessions unverified |
| Exploration | Odometry, cube memory, local routes, temporal visual obstacles and progress watchdogs | Calibration, drift and obstacle reliability unverified; no global room map |
| Cube play | Association, approach, pickup, carry, place, roll, stack, knock and scene-driven trick selection | Learned templates instead of built-in original marker dictionary; physical success rates unknown |
| Interaction | Hand tracking, face/name recognition, pet reactions, sensed cube invitations | Phone detector performance and physical responses unverified |
| Games/care/progression | Original game round logic, Feed, Tune Up, rewards and needs persist | Complete stock timing/reward/reachability equivalence not established |
| Audio/face | 40 contextual voice intents, 39 song scores, 19 procedural eye controls and contextual overlays | Full original event/clip coverage absent; actual latest speaker quality/synchronization unverified |
| Find home | Session-local charger anchor, local route/alignment, bounded reversing and contact/charge confirmation; optional automatic return for rest | No visual charger reacquisition after localization loss; docking and ramp safety require physical acceptance |
| Local LLM | Session-owned imported LiteRT-LM model powers chat plus spontaneous observation/activity commentary through offline TTS | No model bundled; supported device/model speed, speech quality and semantic reliability require phone verification |

## LLM corrections made during review

The previous 2.8-second generation limit silently caused scripted fallback. Generation now has a 30-second budget and explicit generated/failed/empty/timed-out status. Two recent exchanges are retained in memory, cleared when replacing or closing the model. Reopening the Companion screen recognizes an already loaded engine. Unaged scene labels are excluded from the model context. Prompts constrain output to speech and distinguish past dialogue from current observations; generated text never enters motor control.

Leaving Companion now returns to prior Freeplay only when its activity lease still belongs to that screen. Stop, hazards or a later takeover invalidate the lease and prevent this return. The runtime is now session-owned, so Activity destruction does not remove its personality. A persistent Spontaneous personality switch controls asynchronous comments during Freeplay (enabled by default when an imported model is available). Comments use the current behavior, invitation, held cube, fresh faces/cubes, and high-confidence object labels present in two consecutive label results. Stale labels expire after 2.5 seconds. The speaker rechecks the context and control lease after generation and synthesis; changed scenes, Stop, takeover or hazards discard output. Requests are at least 25 seconds apart and identical contexts have a three-minute cooldown. Speech has low audio priority and never controls motors. No imported model means no LLM comments; physical autonomy continues.

The prompt supplies a consistent curious, mischievous identity and asks for short spontaneous exclamations or intentions grounded in chosen activities. Vision labels are estimates: football-specific remarks cannot be guaranteed from generic ball labels. Text grounding is prompt-based and must still be reviewed on the phone; no claim of perfect semantic accuracy or tested inference performance is made.

## Delivery boundary

Previous successful APK/CI compilation does not verify physical behavior. This audit adds no tests or simulations. Find home is an implementation awaiting physical acceptance; global charger search remains missing. Full sound and facial coverage remains an explicit work item in RECREATION-TODO.md.

## Subsequent implementation pass

- Pyramid play now arranges a second base before top placement; placement and spacing must be observed. Cube reacquisition uses remembered position plus bounded turning/head search before translation.
- Keepaway uses repeated fresh cube poses within reach, adaptive anticipation/fakeouts, physical tap evidence and visually confirmed withdrawal. Incomplete games fail rather than crediting timed-out rounds.
- Forty vocal families, animated charging/low-battery overlays, declarative win/loss/pride/repair performances and reference-configured hiccup episodes extend expression.
- Face enrollment requires four consistent frames; ambiguity margins apply to named tracks. Rename preserves the face vector and enrollment/rename can pronounce the saved name.
- LLM identity is a system message with a 2048-token context budget; streaming is stopped once the short output limit is reached, with native inference cancellation before conversation deletion. Spontaneous remarks have separate repetition history and do not pollute chat dialogue.

No source audit can close hardware calibration, reliable manipulation, actual speaker listening, locked-screen endurance, stock-app reachability, original timing equivalence or full authored clip coverage. These remain open; the application is not claimed to be 100% equivalent.

Generic motion and hand identity are now separate. The moving-cube pounce implementation is reachable manually and through Freeplay, with a global deadline and actual tap confirmation. Arbitrary ground-object pouncing, built-in original cube marker dictionaries, visual charger reacquisition, complete authored original clip coverage and exact released-app progression/reachability equivalence remain incomplete. These are distinct from implemented features awaiting physical verification.

## Interface and live-robot follow-up

Home now presents Cozmo's actual activity/expression, labelled needs, rewards and free invitations. Games show prerequisites; the 39-song library has direct navigation, search and locked/unlocked filtering. Settings are available online/offline and include sound, volume, screen motion, autonomous movement, local-model personality and charger memory. Compact windows use bottom navigation; wide windows use a rail. Native launcher/splash artwork is independently authored. Actual emulator renders were reviewed at normal/1.3 text scale and a wide window without mock robot observations.

The movement preference now persists and is honored at startup. Manual Explorer control is interrupted by hazard/stale-state ownership changes, and leaving Explorer restores only previously active Freeplay while manual ownership remains. Stop/disconnect do not silently restore it.

A live session through a transparent emulator-to-PC-to-robot UDP relay confirmed firmware 2457, actual charger contact state, automatic departure to about 66 mm of odometric travel, lift position changes to about 49 mm, and transmission of replacement song/vocal frames. These are narrow observations, not full acceptance. The camera stream arrived but did not decode: comparison with the primary protocol reference exposed malformed color JPEG SOF/SOS lengths (332-byte header instead of 334). The header was corrected; the grayscale header already matched. The Wi-Fi link dropped before physical confirmation of the camera fix, so decoded live color images and resulting autonomous exploration remain unverified. Sound packet traffic does not establish audible quality.

## Kids / Advanced design — 0.3.2

Kids view is now the persisted default: six original generated illustrations, a warm cream theme, large Play/Snack/Care/Tricks picture choices, and just Home/Play/Music navigation. Instructions are short; each music page shows four unlocked songs. Adult-oriented camera controls, model import, numeric needs/currency, diagnostics, scores and the full catalogs remain in Advanced. Both views keep explicit Stop and the same session-owned behavior; changing views does not cancel activities or reset personality. Existing scores, settings and profiles are preserved.

Artwork is original UI illustration, not observed robot imagery or a stock-app copy. All assets are bundled for offline use. The update adds no test files or simulated robot state.


Kids/Advanced screens were visually reviewed in the actual Android app on an emulator without mock robot state: Home, Play, Music, the Advanced round-trip, 1.3 text scaling and a wide navigation-rail layout. Android build passed. No test files were added or run for this design pass. Hardware behavior was not reverified by these UI captures.
