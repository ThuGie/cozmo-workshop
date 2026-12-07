# Cozmo Workshop

Turn an Android phone into a companion app for your **physical Anki Cozmo**. Tap **Wake up Cozmo** and he can leave his charger, explore the floor, look for his cubes and invite you to play. The phone runs his behavior and vision locally. His treads, lift, eyes, speaker and light cubes do the playing.

**[Download the signed Android APK](https://github.com/ThuGie/cozmo-workshop/releases/latest/download/cozmo-workshop-release.apk)** · [Release history](https://github.com/ThuGie/cozmo-workshop/releases)

## Your first wake-up

1. Install the APK on a phone running Android 10 or later. Have Cozmo, his powered charger and a light cube handy. Some games use multiple cubes.
2. Place Cozmo fully on his charger on a level floor with room to drive straight off. Close any other app connected to him.
3. Join the Wi-Fi network shown on Cozmo’s display. Choose to stay connected if Android reports that this network has no internet.
4. Open Workshop and tap **Wake up Cozmo**. For cube play, leave a cube upright where Cozmo can see a marked side and has room to line up his forks.

Freeplay runs through an Android foreground service, so you can switch screens or lock the phone. **Pause Freeplay** pauses play. Use **Stop** or **Disconnect** in the session controls or notification to end robot control.

## Pick something to do together

| In the app | With Cozmo |
| --- | --- |
| **Freeplay** | Give him space to explore, greet a face, react to a hand, sing, or choose a cube activity. Watch his eyes and listen for his reaction. |
| **Play** | Tap the physical cubes in Quick Tap and Memory Match, or pull a cube away in Keepaway. A Freeplay invitation lets you play even with zero Sparks. |
| **Tricks** | Ask him to pick up, carry, roll or stack a cube. He uses the camera to line up with a marked face. Seeing a cube and getting the forks under it are separate steps. |
| **Care and music** | Shake a cube to charge a snack, offer it to Cozmo, give him a Tune Up or choose a song. Feeding changes his in-game Energy. His charger supplies battery power. |
| **Advanced** | Use Explorer to see through his camera and drive by hand. Meet Cozmo manages familiar faces. Find Home uses charger observations and can attempt a return to the pad. |
| **Extras** | Try Workshop’s custom games, the soundboard and optional local AI chat. |

### On the phone and through his eyes

<table>
<tr><th>Choose a game</th><th>Choose a trick</th><th>Charger in the robot’s camera</th></tr>
<tr>
<td><img src="docs/screenshots/kids-play.png" width="220" alt="Workshop game selection on Android"></td>
<td><img src="docs/screenshots/kids-tricks.png" width="220" alt="Workshop trick selection on Android"></td>
<td><img src="docs/screenshots/charger-camera.png" width="220" alt="Explorer displaying a physical charger sticker through Cozmo’s camera"></td>
</tr>
</table>

## Optional personality and voices

Freeplay, games and robot sounds work offline. To add generated comments about what Cozmo sees and does, connect the phone to **ordinary internet Wi-Fi** before joining Cozmo’s network. In **Advanced → Set up personality**, tap **Download personality model**. The download is about 1.6 GB. You can also import a compatible LiteRT-LM file.

For spoken English or Dutch, choose **Download English & Dutch voices · 83 MB** in voice setup. The voice pack and the personality model are separate downloads. Once installed, both run on the phone. [Personality setup details](docs/personality-setup.md)

## If Cozmo needs a hand

- **He stays on the charger.** Check the connection and the activity message. A cliff reading on the ramp is handled during straight departure. A pickup, fall or interruption in telemetry stops movement.
- **He sees a cube but misses the trick.** Leave a clear approach to a side marker. In **Advanced → Home → Show activity log**, a rejected final docking pose can report the lateral offset, angle and measured fork height.
- **He loses his charger position.** Open Explorer to check whether the charger sticker is visible. Reliable autonomous docking after displacement and repeatable cube manipulation across lighting conditions are still open hardware checks.

## Project and hardware notes

Workshop is an independent reconstruction using the original 3.6.6 app as a behavior reference and newly authored sounds and expressions. Firmware 2457 is the primary hardware target. Physical sessions have confirmed camera reception and lift travel near 32–92 mm. The user confirmed the upper position visibly reached full height. The latest cube-alignment changes still need physical verification. [Physical observations](docs/physical-session-2026-12-05.md) · [Reference feature matrix](docs/reference/feature-matrix.md) · [Audio design](docs/audio-design.md)

GitHub Actions builds and signs the Android release from main. For local builds, use the included Gradle wrapper and the signing instructions. [Release build guide](docs/release-build.md) · [Build workflow](https://github.com/ThuGie/cozmo-workshop/actions/workflows/android.yml) · [Third-party notices](THIRD_PARTY_NOTICES.md)
