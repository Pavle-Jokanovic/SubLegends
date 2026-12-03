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

## Running

Start the desktop app with `./gradlew :desktopApp:run` (or `gradlew.bat` on
Windows). It starts the game server on TCP port `8765` and LAN discovery on UDP
port `8766`; the desktop window shows the host's LAN addresses and listening
port. On each Android phone, scan for the desktop host or enter its LAN address
and port manually. Both phones must be connected before the match begins.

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
