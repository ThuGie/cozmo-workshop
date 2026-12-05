# Physical diagnosis and 0.3.1 changes

## Observed on firmware 2457

The original full-session regression reproduced a false safety pause immediately after wake-up despite flags 0x1310 (safe, on charger). The controller sampled time before sound synthesis and compared it with telemetry arriving afterwards. Startup also explicitly disabled movement, charger departure could be erased by a pending Stop, head/lift commands could be dropped just after enabling control, and stopped-cube events cancelled running behaviors.

The physical ramp transition cleared charger contacts before the robot was fully off the pad and triggered the cliff flag. The correction starts only from known charger contacts, bounds departure to six seconds and 150 mm total, continues 60 mm beyond contact clearance (the stock behavior configuration uses an extra 60 mm), and restores normal firmware cliff stopping afterwards. Pickup, falling, stale telemetry and Stop remain active during departure. This is a charger-specific exception, not a general cliff override.

Physical checks confirmed head movement to approximately 0.30 radians, lift up/down with decoded feedback around 54/34 mm, advancing speaker playback counters, Freeplay remaining active in a two-minute observation and latched Stop. That observation also exposed the user's reported tiny movements and repetitive sound; those are not recorded as successful personality acceptance. A separate service lifecycle check confirmed background-session shutdown through the same stopService path used by Disconnect.

## Later implementation, still awaiting physical validation

- Wheel/control packets precede cosmetic updates; movement has useful distance targets and distinct exploration/approach speeds.
- Cube movement reports do not cancel every drive or play a repeated generic cue. Idle looking and cube notices are silent; songs are retained.
- Offline color hand detection and a grayscale nearby-motion fallback drive gaze/head/lift reactions. MPImage uses a private bitmap copy so closing it cannot recycle the shared robot camera frame.
- Cube identities can be associated with visible markers using two timed LED pulses. Coarse cube locations are remembered across looking away; manipulation requires fresh visual reacquisition.
- Original lift-angle telemetry is converted to millimetres. A procedural-eye renderer supports the nineteen native eye control categories with independently authored profiles.

Wi-Fi was disconnected by the user before these later interaction changes could be physically validated. No simulated-room results are acceptance evidence. Original audio and full facial feature coverage remain open in RECREATION-TODO.md.
