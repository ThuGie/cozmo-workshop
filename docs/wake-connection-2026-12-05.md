# Wake connection investigation, 5 December 2026

## Confirmed defects and changes

- Kids Home's Wake up Cozmo only navigated to setup; it did not start the service. It now starts connecting on that tap.
- Kids setup used a separate eight-second loading timer and did not display LiveRobot.status. Connection failures were invisible. It now uses transport connection state, displays errors, and provides Retry and Cancel/disconnect.
- A persisted disabled freeplay-movement setting prevents automatic departure. This was present in the emulator used for the physical check; the phone preference is unknown. Kids Wake now explicitly enables moving Freeplay. Advanced connection retains its saved movement choice.
- The second charger wake button could remain during departure. It is now replaced by progress while waking, then Take a break when autonomous play begins. Departure failure text is visible.
- Notifications now show connection progress/failure and current activity. Android notification permission still controls whether the notification appears in the notification drawer; in-app feedback does not depend on it.
- Robot state initialization has a bounded timeout. Network loss, unanswered connection, missing firmware, and missing state have separate messages. Connection status transitions are recorded in traces and Android logcat.

## Observed evidence

No test files were added or changed. assembleDebug passed after the final changes.

A real UDP probe received Cozmo's connection response. The PC subsequently lost Wi-Fi (adapter Disconnected, address Deprecated), which prevented the first emulator relay connection. The updated Kids page displayed its failure and Retry/Cancel. The phone's logs are unavailable, so its exact failed connection stage is not established.

After the user reconnected Wi-Fi, a transparent emulator-to-physical-robot UDP relay received firmware 2457, live RobotState, and camera packets. An initial run retained the emulator's freeplay-movement=false setting and stayed on charger. After the Kids wake correction, the app reached Home with Playing by myself / Take a break and live RobotState reported onCharger=false, pickedUp=false, cliff=false. This confirms connection and the charger contact transition; it is not evidence of full ramp clearance or sustained autonomous play. No camera decode, audio quality, manipulation, or docking claims are made here. Stop and Disconnect were pressed to end the PC session.
