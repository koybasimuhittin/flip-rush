# Flip Rush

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

## Experiments

Bots (`bots/src`) are fake phones that speak the same protocol. `Experiments.java`
runs the server and the bots in one program on a free port, so it does not disturb a
running game server.

```bash
./experiments/run_all.sh
```

Takes about 7 minutes and writes `experiments/*.csv` and `experiments/*.png`:

| File | Experiment |
| --- | --- |
| `e1_correctness.csv`, `e1_double_collected.png` | E1 + E3: 5 s of play with 1/10/50 rooms; cards collected twice, phones that disagree |
| `e2_contention.csv`, `e2_contention.png` | E2 + E3: 4 bots tap the same card at once, 5 × 1000 rounds |
| `e4_latency.csv`, `e4_latency.png`, `e4_throughput.png` | E4: response time with 4 … 400 bots (10 s each) |
| `e5_slow_client.csv`, `e5_slow_client.png` | E5: one phone stops reading; Outbox design vs writing inside the room lock |

"unsafe" rows run the server with `--unsafe`: the "is the card free?" check and
"take the card" are in two separate synchronized blocks (like HW1-B Bug3).
