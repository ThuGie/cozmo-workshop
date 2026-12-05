# Physical session: camera timing, lift and exploration

Observed on the user's actual firmware-2457 Cozmo over PC Wi-Fi on December 5. A transparent UDP relay connected the current Android app code running locally in an emulator to the physical robot. No simulated sensor/camera data or new tests were used. This path does not prove phone lifecycle or locked-screen acceptance.

## Observed lift range

A direct safe stationary request raised the head to approximately 0.661 rad and the lift from 32 mm to 92.442 mm after requesting 92 mm with the same position payload as Workshop. Fresh telemetry reported charger contacts and charging, without pickup/cliff/fall. The user explicitly confirmed the lift visibly reached full height. A subsequent 32 mm request returned the lift to approximately 32 mm. This establishes the functional supported range on this robot; it does not validate every choreography or mechanical overdrive.

## Confirmed camera timestamp bug

A saved live app report showed image clock 0 despite live images and a changing robot clock. Raw packets established that the first two chunks carried timestamp/count 0; the final chunk carried the actual timestamp and count. Example consecutive headers (timestamp, image ID, debug, encoding, resolution, count, index, status, payload length):

- `(0, 8074, 0, 8, 4, 0, 0, 2, 1080)`
- `(0, 8074, 0, 8, 4, 0, 1, 2, 1080)`
- `(11180, 8074, 0, 8, 4, 3, 2, 2, 232)`

The assembler previously retained the first chunk's zero. It now takes nonzero capture timestamps from validated subsequent chunks as well. This permits matching against real state history instead of losing navigation pose as soon as the stationary fallback becomes invalid.

With this change, the wake sequence cleared charger contacts and telemetry reached approximately x=135.9 mm, y=2.0 mm before turning. This demonstrates measured departure travel/contact clearance, not visually confirmed ramp geometry or successful docking.

## Confirmed behavioral interference

Live logs showed an unclassified MOTION reaction cancelling an active full STRETCH before completion. Unclassified pixel motion now enters ordinary policy selection rather than preempting ongoing choreography. Recognized hands retain immediate interruption; an OPEN_PALM was detected and a hand response was logged during this session. Exploration lowers a known empty lift before surveying so interrupted stretches do not leave it occluding the view.

## Remaining physical limits

The session repeatedly paused at the required 300 ms telemetry freshness ceiling. Measured RobotState gaps included 379 and 527 ms while camera decoding consumed 0–1 ms; later gaps reached approximately a second. Host raw camera packet capture independently contained 17 gaps over 300 ms in an 80-second sample, maximum approximately 1037 ms. These demonstrate incoming stream interruption on this diagnostic path. They do not isolate its network cause or establish that a phone-native connection has the same behavior. The watchdog was not weakened and cancelled motion is not automatically resumed.

The camera view inspected in Explorer showed floor and no complete printed cube face. Three cubes were connected on radio but zero were visually tracked. Cube recognition/manipulation therefore remains unverified, pending a visible cube. Floor surveying produced an obstacle stop; sustained exploration, obstacle accuracy, Find home/docking, full audio quality, original feature parity, and 30-minute Freeplay/locked-screen acceptance remain open. No complete-goal claim follows from this session.
