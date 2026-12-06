# SubLegends

SubLegends is a two-player submarine game with a desktop judge and Android
controllers. The desktop app owns the match state and accepts both phone
connections over the local network. The Android apps show each player their
position, facing, and nearby grid walls, and let them choose a direction and
lock in a move, missile, or sonar action.

The judge resolves both locked turns together. Movement stays within the 9x9
grid, missiles travel in the selected direction and reveal their path, and
sonar reveals a 3x3 area and reports an opponent detected there. A missile hit
ends the match.

## Single-player

Select **Play vs AI** in the desktop app to start a single-player match. Connect
the phone as Player 1; Player 2 is reserved for the AI. The AI moves toward the
player, uses sonar every three turns to reveal its position, and fires a missile
whenever they are in the same row or column and its weapon is ready. Missiles
have a one-turn cooldown after firing. Switch back to two-player mode from the
desktop window to host a LAN match again.

## Running

Start the desktop app with `./gradlew :desktopApp:run`.
It starts the game server on TCP port `8765` and LAN discovery on UDP port
`8766`; the desktop window shows the host's LAN addresses and listening port.
In multiplayer mode, on each Android phone scan for the desktop host or enter
its LAN address and port manually. Both phones must be connected before the
match begins. In single-player mode, connect one phone as Player 1.

To set up the Android app from this GitHub repository, clone or download the
repository and open it in Android Studio. Let Gradle sync complete, then connect
your phone with USB debugging enabled and run `./gradlew
:androidApp:installDebug` from the repository root. Alternatively, build the APK
with `./gradlew :androidApp:assembleDebug`; find it at
`androidApp/build/outputs/apk/debug/androidApp-debug.apk`, transfer it to your
phone, and allow installation from that source when Android prompts you.

Allow the desktop app through the host computer's firewall for the private
network if the phones cannot connect.

## Tests

Run shared game/protocol tests and both app test suites with:

```shell
./gradlew :shared:jvmTest :androidApp:testDebugUnitTest :desktopApp:test
```

The shared tests cover turn resolution and protocol encoding. Android unit
tests cover controller input and turn locking; desktop tests exercise the
server over TCP with two connected players.
