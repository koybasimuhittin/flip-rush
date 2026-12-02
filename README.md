# Turnless Memory

A multiplayer memory game without turns: everyone flips cards on the same grid at the same time.
Android client (Kotlin, Jetpack Compose) + multithreaded Java server.

## Run the server (laptop)

```bash
cd server
./run.sh
```

It prints the laptop's IP addresses. Phones type one of them on the home screen.
Useful options:

| Option | Meaning |
| --- | --- |
| `--port 5050` | TCP port (default 5050) |
| `--min-players 1` | allow starting a match alone (for trying things out) |
| `--match-seconds 90` | match length |
| `--unsafe`, `--race-window-ms N`, `--direct-write` | experiment modes only, see PLAN.md |

## Build the APK

```bash
cd android
./gradlew assembleRelease
```

APK: `android/app/build/outputs/apk/release/app-release.apk` (signed with the debug key, installs directly).

## Play

1. Laptop and phones on the same network (phone hotspot).
2. Start the server, note the IP it prints.
3. Phone: enter name and server IP, "Create a room". Others enter the 4-letter code and "Join".
4. Host presses "Start match".

## Protocol

One text line per message over TCP. You can play by hand with `nc <ip> 5050`:

```
HELLO alice
CREATE
START
FLIP 7
```

Full list of messages: PLAN.md, section 5.
